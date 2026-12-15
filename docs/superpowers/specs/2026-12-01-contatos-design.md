# Contatos: design

- **Cartão:** #274
- **Estado:** aprovada pelo usuário em 2026-12-01; checada por uma leitora no papel de builder (Marina)

## 1. Intenção
O cliente transfere quase sempre para as mesmas pessoas. Hoje ele digita o telefone toda vez. Contatos dá a ele uma lista de pessoas salvas, com o nome que ele escolher, e mostra na Home as pessoas com quem transacionou por último, para começar uma transferência com um toque.

Para o portfólio, a feature mostra duas escolhas de armazenamento pelo custo de perder o dado: os contatos salvos ficam no PostgreSQL e as sugestões ficam numa lista ordenada (sorted set) do Redis, alimentada por eventos com consumo idempotente.

## 2. Comportamento (decidido pelo usuário, 2026-11-26 e 2026-12-01)
- **Contato:** nome dado pelo cliente, telefone e id do cliente que recebe. Fica no serviço `customer`.
- **Sugestões:** pessoas para quem o cliente enviou e de quem recebeu, a mais recente primeiro. A Home mostra as sugestões.
- **Salvar como contato:** no fluxo de transferência, depois de digitar o telefone e tocar em "Avançar", o app mostra de quem é o número com a opção "Salvar como contato". O cliente decide.
- **Aba "Contatos":** lista, edição do nome e exclusão.
- **Conta bloqueada** (`AccountStatus.BLOCKED`) e **cliente bloqueado** (`CustomerStatus.BLOCKED`): continuam nos contatos e nas sugestões, porque ainda recebem (hoje o `transfers` só recusa quando o cliente de **origem** está bloqueado).
- **Conta encerrada** (`AccountStatus.CLOSED`): some dos contatos e das sugestões.
- **Frontend:** telas em React (etapa 11). Backend e BFF podem começar antes do merge da etapa 11.

## 3. Abordagens consideradas
1. **O `customer` aprende pelos eventos (escolhida):** consome os eventos de conta e de transferência, mantém o dono de cada conta, as sugestões e a remoção por conta encerrada. Leitura local e barata; mensageria confiável, como no `notification`.
2. **Consulta na hora:** sugestões por uma rota nova no `transfers` e filtro de conta encerrada pelo BFF. Descartada: o `transfers` não sabe o dono da conta de destino, a Home faria várias chamadas e o contato de conta encerrada só ficaria escondido.
3. **Misto:** sugestões consultadas, remoção por evento. Descartada: metade do custo de cada lado, sem resolver bem nenhum dos dois.

Para as sugestões (decisão do usuário, 2026-12-01):
- **(a) Tabela no PostgreSQL**, sem cache: o mais simples.
- **(b) Sorted set no Redis, escolhida:** a estrutura certa para "mais recentes", idempotente por natureza e diferente dos usos do Redis que o projeto já tem (cache-aside do extrato, contador com Lua do limite diário).
- **(c) Cache na frente do PostgreSQL:** descartada; a lista muda a cada transferência, o cache só somaria invalidação e dado velho.

## 4. Desenho
### 4.1 Dados no `customer`
- **Dono da conta** (PostgreSQL): `account_owner(account_id, customer_id, closed_at)`, chave `account_id`, preenchida por `AccountOpened` e marcada por `AccountClosed`. O cliente tem no máximo uma conta não encerrada, mas pode encerrar e abrir outra (`OpenAccountUseCase`), então um cliente pode ter várias linhas. "Cliente com conta aberta" = existe linha dele com `closed_at` nulo; como cada evento mexe só na linha da própria conta, a ordem entre o `AccountClosed` da conta velha e o `AccountOpened` da nova não importa.
- **Contatos** (PostgreSQL): `contact(id, owner_customer_id, recipient_customer_id, name, created_at, updated_at)`, único por `(owner_customer_id, recipient_customer_id)`. O telefone e o nome cadastrado do destinatário não são copiados: vêm da tabela `customer`, no mesmo serviço, na hora da leitura (o telefone pode mudar).
- **Sugestões** (Redis): um sorted set por cliente, chave `customer:recent:v1:{customerId}`, membro = id do outro cliente, score = instante da transferência concluída (do envelope do evento, nunca da hora do consumo).

### 4.2 Consumo de eventos
- Fila nova `customer-accounts.fifo` (assina `accounts-events.fifo`, filtrando `AccountOpened` e `AccountClosed`) e fila nova `customer-transfers.fifo` (assina `transfers-events.fifo`, filtrando `TransferCompleted`), cada uma com DLQ, no mesmo padrão das filas do `notification` (ADR 0017) e do `statement`.
- Idempotência: as tabelas são escritas com chaves naturais (`account_owner` por `account_id`; exclusão de contato é idempotente). No Redis, `ZADD GT` com o instante da transferência: reprocessar o mesmo evento ou um evento mais antigo não muda nada nem faz a pessoa "descer".
- `TransferCompleted`: resolve os donos das duas contas em `account_owner` e grava nas duas direções (o remetente ganha o destinatário; o destinatário ganha o remetente). Depois corta o sorted set para os 20 mais recentes.
- **Dono ainda desconhecido** (o `TransferCompleted` chegou antes do `AccountOpened`, filas diferentes): a mensagem falha e volta pela retentativa da fila, sem perder a sugestão; se insistir, cai na DLQ com a métrica de DLQ do serviço.
- `AccountClosed`: marca `closed_at` e apaga os contatos cujo destinatário é aquele cliente, se ele ficou sem conta aberta. Contato apagado não volta se a pessoa abrir conta nova; o cliente pode salvá-la de novo (call da coordenadora). Nas sugestões, a remoção é na leitura (abaixo), porque descobrir em quais sorted sets a pessoa aparece exigiria um índice reverso.
- **Redis fora no consumo:** a mensagem falha e volta pela retentativa (o Redis é a fonte das sugestões, não um cache).

### 4.3 Leitura das sugestões
- Lê os 20 do sorted set, descarta quem está sem conta aberta e os remove do set, mas só se o score ainda for o lido (script Lua: `ZREM` se score ≤ o lido), para não apagar quem reabriu a conta e transferiu entre a leitura e a remoção; devolve os 5 primeiros com o nome cadastrado e se já é contato, **sem telefone** (§4.5).
- **Redis fora na leitura:** devolve lista vazia e registra métrica; a Home abre normalmente.
- **Trade-off aceito:** se o Redis perder os dados, as sugestões ficam vazias até as próximas transferências. Os contatos salvos não dependem do Redis.

### 4.4 API do `customer` (JWT, regra de dono)
- `GET /customers/me/contacts`, `POST /customers/me/contacts` (por `recipientCustomerId` e `name`; repetir o mesmo destinatário devolve o contato existente, sem duplicar), `PATCH /customers/me/contacts/{id}` (nome), `DELETE /customers/me/contacts/{id}`. Contato de outro cliente → `404`. Salvar a si mesmo ou um cliente sem conta aberta (nunca abriu ou encerrou) → `422`.
- `GET /customers/me/suggestions`.
- DTOs em `adapters/web/dto/`, Problem Details, OpenAPI e coleção Bruno atualizados.

### 4.5 BFF e web
- BFF: endpoints por tela para listar, salvar, renomear e apagar contatos; a Home passa a trazer as sugestões; o "Avançar" da transferência devolve também o id opaco do destinatário para salvar como contato, sem expor o id do cliente ao navegador (mesmo cuidado do token do destinatário).
- **O que aparece (decisão do usuário, 2026-12-01):** nas sugestões, só o nome; o telefone de quem só te enviou dinheiro nunca chega ao navegador. Nos contatos, que o cliente salvou digitando o número, nome do contato e telefone completo.
- Transferir a partir de um contato reusa o fluxo atual pelo telefone (`/customers/lookup` e token do destinatário). A partir de uma sugestão, o BFF recebe um identificador opaco da sugestão, pede ao `customer` a conta aberta daquela pessoa (rota interna nova, só para o BFF) e emite o mesmo token do destinatário, sem passar pelo telefone. A regra da chave da transferência (uma intenção, uma chave) não muda.
- Salvar como contato acontece quando o cliente confirma a transferência com a opção marcada; falha ao salvar não falha a transferência (o app avisa).
- **Só pelo telefone digitado (decisão do usuário, 2026-12-02):** "Salvar como contato" só existe quando o destinatário foi buscado pelo telefone. A partir de uma sugestão a opção some e o BFF recusa `saveContact` (`400`), senão salvar uma sugestão revelaria o telefone de quem só te enviou dinheiro.
- Web (React, depois do merge da etapa 11): aba "Contatos", sugestões na Home, opção "Salvar como contato" no passo de confirmação, onde o BFF recebe `saveContact` (revisão da Task 8, 2026-12-03); Playwright cobrindo salvar, transferir a partir do contato e a remoção por conta encerrada.

### 4.6 Infraestrutura e observabilidade
- Redis no `customer` (local, testes com `libs/testing-redis`, values do Helm, ElastiCache existente na AWS com prefixo de chave próprio).
- Filas e assinaturas no LocalStack (script novo em `ready.d`, com o build completo rodado, conforme a convenção) e no Terraform `envs/aws`, com as permissões do Pod Identity do `customer`; validado sem aplicar.
- Spans de consumo e métricas no padrão da etapa 10.

### 4.7 Contas que já existem (backfill)
A fila nova não recebe os `AccountOpened` antigos. Antes de ligar o consumo de transferências, o `account_owner` é preenchido republicando no outbox do `accounts` os `AccountOpened` e `AccountClosed` existentes (o mesmo caminho usado para recuperar o extrato da stack `capzzpay`); os consumidores atuais são idempotentes pelo id do evento, então ninguém reprocessa. Vira task própria do plano, com prova na stack local. Sugestões de transferências anteriores ao deploy não são reconstruídas (fora do escopo).

## 5. Objetivos, fora do escopo e anti-objetivos
- **Objetivos:** salvar, listar, renomear e apagar contatos; sugestões corretas e ordenadas na Home; conta encerrada some das duas listas; transferir a partir de um contato com um toque.
- **Fora do escopo:** reconstruir as sugestões a partir do histórico depois de perda do Redis; importar contatos da agenda do celular; busca dentro dos contatos; favoritos.
- **Anti-objetivos:** dado pessoal real; id de cliente ou de conta exposto ao navegador; transferência falhar porque o salvamento do contato falhou; sugestão de conta encerrada aparecendo na Home; classe de domínio compartilhada entre serviços.

## 6. Documentação
- `CONTEXT.md`: **Contato** (`Contact`) e **Sugestão de contato** (nome de código a definir com a Clara).
- ADR curto: sugestões num sorted set do Redis como fonte (não cache), com o trade-off da perda.
- `docs/arquitetura.md`: o `customer` passa a consumir eventos e a usar Redis.

## 7. Calls da coordenadora (o usuário pode mudar)
- 5 sugestões na Home; 20 guardadas por cliente.
- Remoção de conta encerrada nas sugestões feita na leitura.
- Até 100 contatos por cliente (`422` acima disso); nome do contato de 1 a 40 caracteres.
- Reabertura de conta: o cliente volta às sugestões com as transferências novas e pode ser salvo de novo; contatos apagados não voltam.
- Cliente que nunca abriu conta não pode ser salvo (`422`).
- Backfill do dono da conta pelo outbox do `accounts` (§4.7).

## 8. Fica para o builder
- Nomes exatos das filas, das métricas e do termo de código da sugestão.
- Formato da resposta dos endpoints do BFF, seguindo os que já existem.
