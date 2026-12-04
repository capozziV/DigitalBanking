#!/usr/bin/env bash
# Smoke da API pelo nginx, com os servicos accounts, transfers, notification, statement e customer de pe, e
# tokens do mock-oauth2-server (auth/token.sh): cada cliente se cadastra no customer e opera com o proprio token;
# creditos e debitos de preparo vao com o token de admin do usuario de teste do dono.
# 0. identidade: sem token -> 401; conta de outro cliente -> 404; GET /customers/me do cliente.
# 1. accounts: abre conta (bonus de boas-vindas de 10000 no lancamento 1), credita 1000, debita 300 e confere saldo 10700;
#    le a fila de inspecao do LocalStack e confere os eventos da conta, em ordem: AccountOpened e
#    LedgerEntryRecorded das sequences 1 (bonus), 2 e 3.
# 2. transfers: abre duas contas, credita 1000 na origem (alem do bonus de 10000 de cada conta), transfere 400, espera
#    COMPLETED, confere saldos 10600 (origem) e 10400 (destino) e o evento TransferCompleted na fila transfers-events-inspection.fifo.
#    Depois confere o limite diario da origem em GET /accounts/{id}/daily-limit (500000:400:499600).
# 3. notification: espera ate 45 s (45 tentativas de 1 s) e confere TRANSFER_SENT para o remetente e TRANSFER_RECEIVED para o
#    destinatario em GET /notifications, cada um com o proprio token.
# 4. statement: espera ate 30 s e confere, em GET /accounts/{id}/statement, os lancamentos da conta do passo 1:
#    sequence 3 (debito de 300, saldo 10700), sequence 2 (credito de 1000, saldo 11000) e sequence 1 (bonus de 10000), do mais novo para o mais antigo;
#    o mesmo extrato pedido por outro cliente responde 404 account-not-found.
# 5. status da conta: o admin bloqueia (PUT /admin/accounts/{id}/status), o debito e recusado (422), o admin desbloqueia
#    e o encerramento com saldo e recusado (POST /accounts/{id}/close, 422). Com saldo zero e sem transferencias pendentes
#    (o accounts consulta o transfers), o encerramento responde 200 e a conta fica CLOSED; depois, debito e credito
#    sao recusados (422). A recusa por transferencia pendente (422 pending-transfers) fica nos testes do accounts e do
#    transfers: a saga conclui rapido demais para o smoke prender uma transferencia em PENDING.
#    No --remote o admin e um usuario do grupo admin criado no Cognito (cognito-user.sh token <email> admin).
# 6. observabilidade (so local; exige o compose com --profile apps --profile observability; sem Tempo ou BFF imprime
#    AVISO e sai com 0, salvo SMOKE_REQUIRE_OBSERVABILITY=1, que o CI define): um cliente novo se cadastra, abre a conta
#    e transfere 100 ao destinatario do passo 2 pelo BFF (/bff/auth, /bff/customers, /bff/accounts, /bff/transfers), para
#    o trace ter a raiz no bff; espera COMPLETED e roda observability-check.sh com o id: o Tempo tem um trace com spans
#    de bff, transfers, accounts, notification e statement, e o Prometheus tem transfers_finished_total.
# Modo --remote (ambiente na AWS, workflow aws-up): tokens do Cognito por AdminInitiateAuth (infra/aws/cognito-user.sh),
# com usuarios smoke-*@example.test criados aqui e apagados na saida; sem filas de inspecao (o Terraform nao as cria),
# os eventos sao conferidos pelos efeitos nas APIs: WELCOME do AccountOpened e o extrato do passo 4 no lugar da fila
# de contas, TRANSFER_SENT e TRANSFER_RECEIVED do passo 3 no lugar da fila de transferencias.
# Uso: infra/local/smoke.sh [--remote] [url-base]   (padrao http://127.0.0.1; exige o compose de pe)
#      no --remote: COGNITO_USER_POOL_ID, COGNITO_CLIENT_ID, AWS_REGION e credenciais da AWS (ver cognito-user.sh).
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
compose_file="$here/docker-compose.yml"
queue_name=accounts-events-inspection.fifo
transfers_queue_name=transfers-events-inspection.fifo

remote=false
if [ "${1:-}" = "--remote" ]; then
  remote=true
  shift
fi
base="${1:-http://127.0.0.1}"
token_sh="$here/auth/token.sh"
cognito_sh="$here/../aws/cognito-user.sh"
# Usuario de teste do dono (grupo admin); so o papel de admin e usado aqui, sem depender do seed.
admin_sub=00000000-0000-7000-8000-000000000001
corr="smoke-$(date +%s)"
out=$(mktemp)
# E-mails dos usuarios do Cognito criados no modo --remote, um por linha, apagados na saida.
created_users=$(mktemp)
# Cookies da sessao do BFF (sessao e CSRF) do passo 6.
bff_cookies=$(mktemp)
cleanup() {
  if [ "$remote" = true ]; then
    while read -r email; do
      [ -z "$email" ] || "$cognito_sh" delete "$email" || echo "AVISO: usuario $email nao apagado" >&2
    done < "$created_users"
  fi
  rm -f "$out" "$created_users" "$bff_cookies"
}
trap cleanup EXIT

# UUID aleatorio em minusculas: /proc no Linux, uuidgen no macOS (que imprime em maiusculas).
uuid() { { cat /proc/sys/kernel/random/uuid 2>/dev/null || uuidgen; } | tr '[:upper:]' '[:lower:]'; }

# Faz a requisicao com o token, confere o status e imprime o corpo. O status esperado pode ser uma lista
# separada por barra vertical (ex.: 201|202). Token "-" manda a requisicao sem Authorization. Todo POST leva
# uma Idempotency-Key nova.
call() {
  local expected="$1" token="$2" method="$3" path="$4" body="${5:-}"
  local args=(-sS -o "$out" -w '%{http_code}' -X "$method" -H "X-Correlation-Id: $corr")
  if [ "$token" != "-" ]; then
    args+=(-H "Authorization: Bearer $token")
  fi
  if [ "$method" = "POST" ]; then
    args+=(-H "Idempotency-Key: $(uuid)")
  fi
  if [ -n "$body" ]; then
    args+=(-H 'Content-Type: application/json' -d "$body")
  fi
  local status
  : > "$out"
  # Falha de transporte (sem conexao) vira status 000, em vez de derrubar o script pelo set -e.
  status=$(curl "${args[@]}" "$base$path") || status="000"
  case "|$expected|" in
    *"|$status|"*) ;;
    *)
      echo "FALHA: $method $path -> $status (esperado $expected)" >&2
      cat "$out" >&2
      echo >&2
      exit 1
      ;;
  esac
  echo "$method $path -> $status" >&2
  cat "$out"
}

# Usuario novo e o seu token; imprime "<sub> <token>". Local: sub aleatorio e token do mock-oauth2-server. Remoto:
# usuario smoke-<uuid>@example.test no Cognito (o sub e o que o Cognito der), anotado para ser apagado na saida.
# Uso: new_user [admin]
new_user() {
  local id sub token pair email
  id=$(uuid)
  if [ "$remote" = true ]; then
    email="smoke-$id@example.test"
    echo "$email" >> "$created_users"
    pair=$("$cognito_sh" token "$email" ${1:+"$1"}) || exit 1
    echo "$pair"
  else
    token=$("$token_sh" user "$id" ${1:+"$1"}) || exit 1
    echo "$id $token"
  fi
}

if [ "$remote" = true ]; then
  pair=$(new_user admin)
  read -r _ admin <<< "$pair"
else
  admin=$("$token_sh" user "$admin_sub" admin)
fi

# Telefone ficticio e unico derivado do sub: +55 11 9 e oito digitos tirados dos digitos do uuid.
phone_of() {
  local digits
  digits=$(printf '%s' "$1" | tr -dc '0-9')00000000
  printf '+55119%s' "${digits:0:8}"
}

# Cliente novo: usuario novo, cadastro no customer com o proprio token. Imprime "<sub> <token>"; use com
# pair=$(new_customer), para o set -e valer (numa substituicao de processo a falha passaria em silencio).
new_customer() {
  local pair sub token
  pair=$(new_user) || exit 1
  read -r sub token <<< "$pair"
  call 201 "$token" POST /customers "{\"name\":\"Smoke Customer\",\"email\":\"smoke-$sub@example.test\",\"phone\":\"$(phone_of "$sub")\"}" > /dev/null
  echo "$sub $token"
}

# O notification consome as filas notification-accounts.fifo, notification-transfers.fifo e notification-customer.fifo; espera ate 45 s (se o evento chegar antes da conta conhecida, a mensagem so volta apos 30 s de visibilidade).
# Uso: check_notification <customerId> <token-do-cliente> <kind-esperado>
check_notification() {
  local customer="$1" token="$2" expected="$3" kinds=""
  for _ in $(seq 1 45); do
    kinds=$(call 200 "$token" GET /notifications | jq -r '[.items[].kind] | join(" ")')
    case " $kinds " in
      *" $expected "*) echo "OK: cliente $customer recebeu $expected"; return 0 ;;
    esac
    sleep 1
  done
  echo "FALHA: notificacoes do cliente $customer: '$kinds' (esperado $expected)" >&2
  exit 1
}

# --- identidade ---
call 401 - GET /customers/me > /dev/null
pair=$(new_customer)
read -r customer customer_token <<< "$pair"
me_status=$(call 200 "$customer_token" GET /customers/me | jq -r .status)
if [ "$me_status" != "ACTIVE" ]; then
  echo "FALHA: cadastro do cliente $customer em $me_status (esperado ACTIVE)" >&2
  exit 1
fi
echo "OK: cliente $customer cadastrado e ACTIVE"

account=$(call 201 "$customer_token" POST /accounts)
id=$(echo "$account" | jq -r .id)

pair=$(new_customer)
read -r _ intruder_token <<< "$pair"
call 401 - GET "/accounts/$id" > /dev/null
call 404 "$intruder_token" GET "/accounts/$id" > /dev/null
echo "OK: conta $id sem token 401 e de outro cliente 404"

call 201 "$admin" POST "/accounts/$id/credits" '{"amount":1000,"description":"smoke credito"}' > /dev/null
call 201 "$admin" POST "/accounts/$id/debits" '{"amount":300,"description":"smoke debito"}' > /dev/null

balance=$(call 200 "$customer_token" GET "/accounts/$id" | jq -r .balance)
if [ "$balance" != "10700" ]; then
  echo "FALHA: saldo $balance (esperado 10700)" >&2
  exit 1
fi
echo "OK: conta $id com saldo $balance"

# CLI da AWS de dentro do conteiner do LocalStack, sem exigir a CLI na maquina.
aws_local() {
  docker compose -f "$compose_file" exec -T \
    -e AWS_ACCESS_KEY_ID=test -e AWS_SECRET_ACCESS_KEY=test -e AWS_DEFAULT_REGION=us-east-1 \
    localstack aws --endpoint-url http://127.0.0.1:4566 "$@"
}

# Le a fila por ate 60 s e confere, em ordem, os eventos de um agregado; apaga so as mensagens dele
# (as de outros voltam para a fila). Uso: check_events <fila> <caminho-jq> <id> "<esperado>" <total>
# O caminho jq aponta o id do agregado no envelope: .aggregateId (accounts) ou .payload.transferId (transfers).
check_events() {
  local queue="$1" key="$2" aggregate="$3" expected="$4" total="$5"
  local queue_url events="" batch handle event
  queue_url=$(aws_local sqs get-queue-url --queue-name "$queue" --query QueueUrl --output text)
  for _ in $(seq 1 30); do
    batch=$(aws_local sqs receive-message --queue-url "$queue_url" \
      --max-number-of-messages 10 --wait-time-seconds 2 --visibility-timeout 120 \
      --message-attribute-names All)
    [ -n "$batch" ] || continue
    while IFS=$'\t' read -r handle event; do
      events="${events:+$events }$event"
      aws_local sqs delete-message --queue-url "$queue_url" --receipt-handle "$handle" < /dev/null
    done < <(echo "$batch" | jq -r --arg id "$aggregate" "
      .Messages[]?
      | (.Body | fromjson) as \$e
      | select((\$e | $key) == \$id)
      | [.ReceiptHandle, ((.MessageAttributes.eventType.StringValue // \"sem-atributo-eventType\") + (if \$e.payload.sequence then \":\" + (\$e.payload.sequence | tostring) else \"\" end))]
      | @tsv")
    # Para no ultimo evento esperado: uma duplicata que chegasse depois nao seria vista. Aceitavel porque a
    # deduplicacao do FIFO (MessageDeduplicationId = eventId) e a exclusividade do relay ja sao testadas
    # nos testes de integracao do relay; o smoke so confere a entrega ponta a ponta e a ordem.
    [ "$(echo "$events" | wc -w)" -lt "$total" ] || break
  done
  if [ "$events" != "$expected" ]; then
    echo "FALHA: eventos de $aggregate na fila $queue: '$events' (esperado '$expected')" >&2
    exit 1
  fi
  echo "OK: eventos de $aggregate na fila $queue: $events"
}

if [ "$remote" = true ]; then
  # Sem fila de inspecao na AWS: o AccountOpened aparece como WELCOME; os dois LedgerEntryRecorded, no extrato (passo 4).
  check_notification "$customer" "$customer_token" WELCOME
else
  check_events "$queue_name" .aggregateId "$id" \
    "AccountOpened LedgerEntryRecorded:1 LedgerEntryRecorded:2 LedgerEntryRecorded:3" 4
fi

# --- transfers ---
pair=$(new_customer)
read -r source_customer source_token <<< "$pair"
pair=$(new_customer)
read -r destination_customer destination_token <<< "$pair"
source_id=$(call 201 "$source_token" POST /accounts | jq -r .id)
destination_id=$(call 201 "$destination_token" POST /accounts | jq -r .id)
call 201 "$admin" POST "/accounts/$source_id/credits" '{"amount":1000,"description":"smoke credito"}' > /dev/null

# 201 concluida na hora, 202 ainda em andamento (a saga termina em segundo plano).
transfer=$(call "201|202" "$source_token" POST /transfers \
  "{\"sourceAccountId\":\"$source_id\",\"destinationAccountId\":\"$destination_id\",\"amount\":400,\"description\":\"smoke transferencia\"}")
transfer_id=$(echo "$transfer" | jq -r .id)

transfer_status=""
for _ in $(seq 1 30); do
  transfer_status=$(call 200 "$source_token" GET "/transfers/$transfer_id" | jq -r .status)
  [ "$transfer_status" != "COMPLETED" ] || break
  sleep 1
done
if [ "$transfer_status" != "COMPLETED" ]; then
  echo "FALHA: transferencia $transfer_id em $transfer_status (esperado COMPLETED)" >&2
  exit 1
fi

source_balance=$(call 200 "$source_token" GET "/accounts/$source_id" | jq -r .balance)
destination_balance=$(call 200 "$destination_token" GET "/accounts/$destination_id" | jq -r .balance)
if [ "$source_balance" != "10600" ] || [ "$destination_balance" != "10400" ]; then
  echo "FALHA: saldos origem $source_balance e destino $destination_balance (esperado 10600 e 10400)" >&2
  exit 1
fi
echo "OK: transferencia $transfer_id concluida (origem $source_balance, destino $destination_balance)"

# Na AWS, o TransferCompleted e conferido pelas notificacoes TRANSFER_SENT e TRANSFER_RECEIVED (passo 3).
[ "$remote" = true ] || check_events "$transfers_queue_name" .payload.transferId "$transfer_id" "TransferCompleted" 1

# O limite diario da origem (padrao 500000) mostra so a transferencia de 400. A rota e do transfers.
daily_limit=$(call 200 "$source_token" GET "/accounts/$source_id/daily-limit" | jq -r '"\(.limitCents):\(.usedCents):\(.availableCents)"')
if [ "$daily_limit" != "500000:400:499600" ]; then
  echo "FALHA: limite diario da conta $source_id: '$daily_limit' (esperado '500000:400:499600')" >&2
  exit 1
fi
echo "OK: limite diario da conta $source_id (limite:usado:disponivel): $daily_limit"

# --- notification ---
check_notification "$source_customer" "$source_token" TRANSFER_SENT
check_notification "$destination_customer" "$destination_token" TRANSFER_RECEIVED

# --- sugestoes de contato (customer) ---
# O customer consome TransferCompleted (fila customer-transfers.fifo) e grava a contraparte no Redis; espera ate 30 s.
suggested=""
for _ in $(seq 1 30); do
  suggested=$(call 200 "$source_token" GET /customers/me/suggestions 2>/dev/null | jq -r --arg c "$destination_customer" '[.[] | select(.customerId == $c)] | length') || suggested=""
  [ "$suggested" != "1" ] || break
  sleep 1
done
if [ "$suggested" != "1" ]; then
  echo "FALHA: sugestao do destinatario $destination_customer ausente para o remetente $source_customer" >&2
  call 200 "$source_token" GET /customers/me/suggestions >&2 || true
  exit 1
fi
call 200 "$source_token" GET /customers/me/suggestions > /dev/null
echo "OK: sugestao de contato do remetente traz o destinatario da transferencia $transfer_id"

# --- statement ---
# O statement consome a fila statement-accounts.fifo; espera ate 30 s pelos tres lancamentos da conta do passo 1.
statement=""
for _ in $(seq 1 30); do
  statement=$(call "200|404" "$customer_token" GET "/accounts/$id/statement?limit=10" | jq -r '[.entries[]? | "\(.sequence):\(.kind):\(.amount):\(.balanceAfter)"] | join(" ")')
  [ "$statement" != "3:DEBIT:300:10700 2:CREDIT:1000:11000 1:CREDIT:10000:10000" ] || break
  sleep 1
done
if [ "$statement" != "3:DEBIT:300:10700 2:CREDIT:1000:11000 1:CREDIT:10000:10000" ]; then
  echo "FALHA: extrato da conta $id: '$statement' (esperado '3:DEBIT:300:10700 2:CREDIT:1000:11000 1:CREDIT:10000:10000')" >&2
  exit 1
fi
echo "OK: extrato da conta $id: $statement"

# O extrato de outro cliente responde 404 account-not-found, como uma conta desconhecida (sem revelar que existe).
stranger_type=$(call 404 "$intruder_token" GET "/accounts/$id/statement?limit=10" | jq -r .type)
case "$stranger_type" in
  *account-not-found*) echo "OK: extrato da conta $id para outro cliente: 404 $stranger_type" ;;
  *)
    echo "FALHA: extrato da conta $id para outro cliente com type '$stranger_type' (esperado account-not-found)" >&2
    exit 1
    ;;
esac

# --- status da conta ---
# Conta nova, depois da conferencia de eventos da conta do passo 1 (bloquear emite eventos novos).
pair=$(new_customer)
read -r _ status_token <<< "$pair"
status_id=$(call 201 "$status_token" POST /accounts | jq -r .id)
call 201 "$admin" POST "/accounts/$status_id/credits" '{"amount":100,"description":"smoke credito"}' > /dev/null
call 403 "$status_token" PUT "/admin/accounts/$status_id/status" '{"status":"BLOCKED"}' > /dev/null
blocked=$(call 200 "$admin" PUT "/admin/accounts/$status_id/status" '{"status":"BLOCKED"}' | jq -r .status)
call 422 "$admin" POST "/accounts/$status_id/debits" '{"amount":1,"description":"conta bloqueada"}' > /dev/null
unblocked=$(call 200 "$admin" PUT "/admin/accounts/$status_id/status" '{"status":"ACTIVE"}' | jq -r .status)
# Com saldo, o encerramento e recusado antes de consultar o transfers (422 balance-not-zero).
call 422 "$status_token" POST "/accounts/$status_id/close" > /dev/null
if [ "$blocked:$unblocked" != "BLOCKED:ACTIVE" ]; then
  echo "FALHA: status da conta $status_id: '$blocked:$unblocked' (esperado 'BLOCKED:ACTIVE')" >&2
  exit 1
fi
echo "OK: conta $status_id bloqueada, desbloqueada e encerramento com saldo recusado"

# Esvazia a conta (bonus de 10000 + credito de 100) e encerra: saldo zero e sem pendentes -> 200 CLOSED; conta encerrada recusa debito e credito.
call 201 "$admin" POST "/accounts/$status_id/debits" '{"amount":10100,"description":"smoke esvaziar"}' > /dev/null
closed=$(call 200 "$status_token" POST "/accounts/$status_id/close" | jq -r .status)
closed_read=$(call 200 "$status_token" GET "/accounts/$status_id" | jq -r .status)
call 422 "$admin" POST "/accounts/$status_id/debits" '{"amount":1,"description":"conta encerrada"}' > /dev/null
call 422 "$admin" POST "/accounts/$status_id/credits" '{"amount":1,"description":"conta encerrada"}' > /dev/null
if [ "$closed:$closed_read" != "CLOSED:CLOSED" ]; then
  echo "FALHA: encerramento da conta $status_id: '$closed:$closed_read' (esperado 'CLOSED:CLOSED')" >&2
  exit 1
fi
echo "OK: conta $status_id encerrada com saldo zero (CLOSED); debito e credito recusados"

# --- observabilidade ---
# Na AWS o trace vai para o X-Ray, sem Tempo nem Prometheus: o passo 6 e so local.
[ "$remote" = false ] || exit 0
tempo_url="${TEMPO_URL:-http://127.0.0.1:3200}"
# Sem Tempo ou sem BFF (servicos em bootRun, compose sem --profile apps --profile observability) o passo 6 nao tem
# o que conferir: avisa e sai com 0. SMOKE_REQUIRE_OBSERVABILITY=1 (CI) torna a ausencia uma falha.
bff_probe=$(curl -sS -o /dev/null -w '%{http_code}' "$base/bff/" 2> /dev/null) || bff_probe="000"
missing=""
curl -fsS -o /dev/null "$tempo_url/ready" 2> /dev/null || missing="Tempo fora em $tempo_url"
case "$bff_probe" in
  000|502|503|504) missing="${missing:+$missing; }BFF fora em $base/bff/ (HTTP $bff_probe)" ;;
esac
if [ -n "$missing" ]; then
  if [ "${SMOKE_REQUIRE_OBSERVABILITY:-0}" = "1" ]; then
    echo "FALHA: $missing; suba o compose com --profile apps --profile observability" >&2
    exit 1
  fi
  echo "AVISO: passo 6 (observabilidade) pulado: $missing. Para conferi-lo, suba o compose com --profile apps --profile observability (ou use SMOKE_REQUIRE_OBSERVABILITY=1 para exigir)." >&2
  exit 0
fi

# Requisicao ao BFF com a sessao em cookies (curl -b/-c), o cabecalho CSRF (double submit, lido do cookie bank_csrf)
# e uma Idempotency-Key nova em todo POST. Confere o status e imprime o corpo. Uso: bff_call <esperado> <metodo> <caminho> [corpo]
bff_call() {
  local expected="$1" method="$2" path="$3" body="${4:-}" csrf status
  local args=(-sS -o "$out" -w '%{http_code}' -b "$bff_cookies" -c "$bff_cookies" -X "$method" -H "X-Correlation-Id: $corr")
  csrf=$(awk '$6 == "bank_csrf" { print $7 }' "$bff_cookies")
  [ -z "$csrf" ] || args+=(-H "X-CSRF-Token: $csrf")
  [ "$method" != "POST" ] || args+=(-H "Idempotency-Key: $(uuid)")
  [ -z "$body" ] || args+=(-H 'Content-Type: application/json' -d "$body")
  : > "$out"
  status=$(curl "${args[@]}" "$base$path") || status="000"
  case "|$expected|" in
    *"|$status|"*) ;;
    *)
      echo "FALHA: $method $path -> $status (esperado $expected)" >&2
      cat "$out" >&2
      echo >&2
      exit 1
      ;;
  esac
  echo "$method $path -> $status" >&2
  cat "$out"
}

# Login local do BFF (IDENTITY_PROVIDER=local): o cadastro ja ativa o usuario. Senha de teste de 6 digitos, so desta execucao.
bff_id=$(uuid)
bff_login="{\"email\":\"smoke-bff-$bff_id@example.test\",\"password\":\"$(printf '%06d' $((RANDOM % 1000000)))\"}"
bff_call "200|201" POST /bff/auth/sign-up "$bff_login" > /dev/null
bff_call 200 POST /bff/auth/sign-in "$bff_login" > /dev/null
bff_call "200|201" POST /bff/customers "{\"name\":\"Smoke BFF\",\"phone\":\"$(phone_of "$bff_id")\"}" > /dev/null
bff_call "200|201" POST /bff/accounts > /dev/null

# O destinatario do passo 2, achado pelo telefone (o + vai codificado na query).
recipient_phone=$(phone_of "$destination_customer")
recipient_token=$(bff_call 200 GET "/bff/transfers/recipient?phone=%2B${recipient_phone#+}" | jq -er .recipientToken)
bff_transfer_id=$(bff_call "200|201" POST /bff/transfers "{\"recipientToken\":\"$recipient_token\",\"amount\":100}" | jq -er .id)

bff_transfer_status=""
for _ in $(seq 1 30); do
  bff_transfer_status=$(bff_call 200 GET "/bff/transfers/$bff_transfer_id" | jq -r .status)
  [ "$bff_transfer_status" != "COMPLETED" ] || break
  sleep 1
done
if [ "$bff_transfer_status" != "COMPLETED" ]; then
  echo "FALHA: transferencia $bff_transfer_id pelo BFF em $bff_transfer_status (esperado COMPLETED)" >&2
  exit 1
fi
echo "OK: transferencia $bff_transfer_id pelo BFF concluida"

TEMPO_URL="$tempo_url" "$here/observability-check.sh" "$bff_transfer_id"
echo "OK: observability check ok (transferencia $bff_transfer_id)"
