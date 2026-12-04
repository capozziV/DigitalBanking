# 0030 — Sugestões de contato num sorted set do Redis

- **Status:** aceito ([spec](../superpowers/specs/2026-12-01-contatos-design.md))
- **Data:** 2026-12-01

## Contexto
A Home mostra as pessoas com quem o cliente transferiu por último, enviando ou recebendo. A lista muda a cada transferência concluída e o `customer` a alimenta consumindo `TransferCompleted`. Os contatos salvos, ao contrário, são dado do cliente e ficam no PostgreSQL.

## Decisão
- **Fonte, não cache:** as sugestões vivem só num sorted set do Redis por cliente, chave `customer:recent:v1:{customerId}`; membro = id do outro cliente, score = instante do evento (do envelope, nunca a hora do consumo).
- **Idempotência e ordem:** `ZADD GT`. Reprocessar o evento, ou receber um mais antigo, não muda nada nem faz a pessoa descer.
- **Corte em 20** por cliente, aplicado a cada escrita; a Home mostra 5.
- **Conta encerrada sai na leitura:** a leitura descarta quem ficou sem conta aberta e a remoção é condicional: um script Lua tira o membro só se o score ainda é o lido (score ≤ o lido), para não apagar quem reabriu a conta e transferiu entre a leitura e a remoção. Remover no evento exigiria um índice reverso (em quais sets a pessoa aparece).
- **Redis fora:** no consumo, a mensagem falha e volta pela retentativa; na leitura, a lista vem vazia e a Home abre normalmente.

## Consequências
- Positivas: estrutura certa para "mais recentes"; idempotente por natureza, sem tabela de controle; leitura barata; sem índice reverso.
- Negativas: se o Redis perder os dados, as sugestões ficam vazias até as próximas transferências (não são reconstruídas do histórico); conta encerrada ocupa vaga no corte até a próxima leitura; o consumo depende do Redis no ar.
- Contatos salvos não dependem do Redis.

## Alternativas consideradas
- **Tabela no PostgreSQL, sem cache:** a mais simples. Descartada: o sorted set é a estrutura certa para "mais recentes", é idempotente por natureza (`ZADD GT`, sem tabela de controle) e dá um uso do Redis diferente dos que o projeto já tem (cache-aside do extrato, contador com Lua do limite diário).
- **Cache na frente do PostgreSQL:** descartada; a lista muda a cada transferência, então o cache só somaria invalidação e dado velho.
