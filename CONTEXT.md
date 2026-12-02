# capzzPay

Banco digital simulado. Linguagem do domínio do capzzPay. Use o termo em português em docs, ADRs e conversas, e o nome de código (em inglês) no código, testes e eventos. Glossário apenas: decisões técnicas ficam em `docs/arquitetura.md` e nos ADRs.

## Clientes e contas

**Cliente**:
Pessoa cadastrada no banco, com um status que indica se pode operar.
_Código_: `Customer`
_Evite_: usuário (identidade de login), correntista, titular

**Status do cliente**:
Indica se o cliente pode operar; valores Ativo e Bloqueado.
_Código_: `CustomerStatus` (valores `ACTIVE`, `BLOCKED`)
_Evite_: estado

**Ativo**:
O cliente pode operar; valor de Status do cliente.
_Código_: `CustomerStatus.ACTIVE`

**Bloqueado**:
O cliente não pode abrir conta nem transferir; valor de Status do cliente.
_Código_: `CustomerStatus.BLOCKED`

**Telefone**:
Celular brasileiro do cliente, único entre clientes, usado para achar o destino da transferência.
_Código_: `PhoneNumber`
_Evite_: contato, número

**Usuário**:
Identidade de login usada para autenticar um cliente; o cliente tem o mesmo id do seu usuário.
_Código_: `User`
_Evite_: cliente, conta

**Administrador**:
Usuário do grupo `admin`, que opera qualquer conta.
_Código_: `Admin`
_Evite_: gerente, superusuário

**Conta**:
Conta de um cliente que guarda valores e possui um saldo.
_Código_: `Account`
_Evite_: carteira, wallet

**Tipo de conta**:
Categoria da conta que define o limite de cheque especial; valores Free, Standard, Gold, Black e Diamond.
_Código_: `AccountType`
_Evite_: plano, categoria, nível

**Status da conta**:
Indica o que a conta pode fazer; valores Ativa, Bloqueada e Encerrada. O ledger fica guardado em qualquer status.
_Código_: `AccountStatus` (valores `ACTIVE`, `BLOCKED`, `CLOSED`)
_Evite_: estado, situação

**Ativa**:
A conta envia e recebe valores; valor de Status da conta.
_Código_: `AccountStatus.ACTIVE`

**Bloqueada**:
A conta não envia valores, mas recebe; valor de Status da conta.
_Código_: `AccountStatus.BLOCKED`
_Evite_: congelada, suspensa

**Encerrada**:
A conta não envia nem recebe valores, sem volta; valor de Status da conta.
_Código_: `AccountStatus.CLOSED`
_Evite_: cancelada, fechada, excluída

## Ledger

**Lançamento**:
Registro imutável de um crédito ou débito numa conta, com o saldo resultante.
_Código_: `LedgerEntry`
_Evite_: transação, movimentação, entrada

**Valor**:
Número de centavos, sempre positivo, de um lançamento.
_Código_: `Money`
_Evite_: quantia, montante

**Tipo de lançamento**:
Indica se o lançamento é um crédito ou um débito; valores `CREDIT` e `DEBIT`.
_Código_: `EntryKind`

**Crédito**:
Lançamento que aumenta o saldo da conta; valor de Tipo de lançamento.
_Código_: `EntryKind.CREDIT`

**Débito**:
Lançamento que diminui o saldo da conta; valor de Tipo de lançamento.
_Código_: `EntryKind.DEBIT`

**Bônus de boas-vindas**:
Crédito de R$ 100 lançado uma única vez por cliente, ao abrir a primeira conta.
_Código_: `WelcomeBonus`
_Evite_: cashback, promoção, depósito inicial

**Ledger**:
Sequência imutável de lançamentos de uma conta; a fonte da verdade do saldo.
_Código_: `Ledger`
_Evite_: histórico, livro

**Saldo**:
Resultado dos lançamentos da conta; pode ser negativo.
_Código_: `Balance`
_Evite_: balanço

**Limite de cheque especial**:
Quanto o saldo pode ficar abaixo de zero; definido pelo tipo de conta.
_Código_: `OverdraftLimit`
_Evite_: crédito, limite (sem qualificador, para não confundir com limite diário)

**Saldo disponível**:
Saldo somado ao limite de cheque especial; o máximo que um débito pode tirar agora.
_Código_: `AvailableBalance`

## Transferências

**Transferência**:
Envio de um valor de uma conta de origem para uma conta de destino.
_Código_: `Transfer`
_Evite_: pagamento, PIX, TED, transação

**Saga de transferência**:
Sequência de etapas que conclui uma transferência ou a desfaz por compensação.
_Código_: `TransferSaga`
_Evite_: fluxo, workflow

**Compensação**:
Etapa da saga que desfaz o efeito de uma etapa anterior quando a transferência não pode ser concluída.
_Código_: `Compensation`
_Evite_: rollback, estorno

**Status da transferência**:
Situação da transferência; valores `PENDING`, `COMPLETED`, `FAILED` e `COMPENSATED`.
_Código_: `TransferStatus`
_Evite_: estado (sem qualificador, para não confundir com o passo)

**Pendente**:
A transferência ainda não terminou; valor de Status da transferência.
_Código_: `TransferStatus.PENDING`

**Concluída**:
O valor saiu da origem e chegou ao destino; valor de Status da transferência.
_Código_: `TransferStatus.COMPLETED`

**Falhou**:
A transferência foi recusada antes de tirar valor da origem; valor de Status da transferência.
_Código_: `TransferStatus.FAILED`

**Compensada**:
O valor chegou a sair da origem, não pôde chegar ao destino e voltou para a origem; valor de Status da transferência.
_Código_: `TransferStatus.COMPENSATED`

**Passo da saga**:
Etapa da saga de transferência em andamento (reserva de limite, débito, crédito, consulta, compensação) ou terminal; define o status da transferência.
_Código_: `TransferStep`
_Evite_: estágio, fase

**Limite diário**:
Valor máximo que uma conta pode transferir num mesmo dia.
_Código_: `DailyLimit`

**Reserva de limite**:
Parte do limite diário separada para uma transferência em andamento; consumida quando ela conclui e liberada quando ela falha ou é compensada.
_Código_: `LimitReservation`
_Evite_: bloqueio, hold

## Consulta e avisos

**Extrato**:
Lista dos lançamentos de uma conta em ordem cronológica, para consulta do cliente.
_Código_: `Statement`
_Evite_: histórico

**Lançamento do extrato**:
Lançamento como aparece no extrato, cópia de leitura do lançamento do ledger.
_Código_: `StatementEntry`
_Evite_: item, linha

**Notificação**:
Aviso enviado ao cliente sobre algo que aconteceu na conta.
_Código_: `Notification`
_Evite_: alerta, mensagem

**Tipo de notificação**:
Categoria da notificação, que define o texto mostrado ao cliente; valores Boas-vindas, Tipo de conta alterado, Transferência enviada, Transferência recebida, Transferência recusada, Transferência devolvida, Conta bloqueada, Conta desbloqueada e Conta encerrada.
_Código_: `NotificationKind` (valores `WELCOME`, `ACCOUNT_TYPE_CHANGED`, `TRANSFER_SENT`, `TRANSFER_RECEIVED`, `TRANSFER_FAILED`, `TRANSFER_COMPENSATED`, `ACCOUNT_BLOCKED`, `ACCOUNT_UNBLOCKED`, `ACCOUNT_CLOSED`)

## Contatos

**Contato**:
Pessoa que o cliente salvou, com um nome que ele escolhe, para transferir para ela de novo.
_Código_: `Contact`
_Evite_: favorito, agenda, beneficiário

**Sugestão de contato**:
Pessoa com quem o cliente transferiu por último, enviando ou recebendo, mostrada na Home para começar uma transferência.
_Código_: `ContactSuggestion`
_Evite_: recente, favorito, histórico
