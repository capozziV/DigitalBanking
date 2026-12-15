#!/bin/bash
# Recursos do customer no LocalStack (contatos e sugestoes, #274): duas filas FIFO (com DLQ FIFO), assinadas nos
# topicos accounts-events.fifo e transfers-events.fifo (criados pelos scripts 01 e 02, que rodam antes deste; o
# create-topic aqui, com os mesmos atributos, devolve o existente) com filtro pelo atributo eventType:
# - customer-accounts.fifo recebe so AccountOpened e AccountClosed (dono de cada conta);
# - customer-transfers.fifo recebe so TransferCompleted (sugestoes de contato).
# Idempotente: create-queue e subscribe com os mesmos parametros devolvem o recurso existente.
# Raw message delivery: o corpo e o envelope do evento e eventType/correlationId chegam como atributos SQS.
# Configuravel por variavel de ambiente do conteiner: CUSTOMER_MAX_RECEIVE_COUNT (padrao 120) e
# CUSTOMER_VISIBILITY_TIMEOUT_SECONDS (padrao 30). 120 recebimentos x 30 s deixam cerca de 1 h de retentativa antes
# da DLQ: um TransferCompleted que chega antes do AccountOpened do destinatario (filas diferentes) volta ate ele chegar.
set -euo pipefail

export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_DEFAULT_REGION=us-east-1
aws_local() {
  aws --endpoint-url http://127.0.0.1:4566 "$@"
}

max_receive_count="${CUSTOMER_MAX_RECEIVE_COUNT:-120}"
visibility_timeout="${CUSTOMER_VISIBILITY_TIMEOUT_SECONDS:-30}"

# queue_arn <queue-url>
queue_arn() {
  aws_local sqs get-queue-attributes --queue-url "$1" \
    --attribute-names QueueArn --query Attributes.QueueArn --output text
}

# create_consumer_queue <queue-name> <dlq-name> <topic-name> <subscription-attributes>
create_consumer_queue() {
  local queue_name="$1" dlq_name="$2" topic_name="$3" subscription_attributes="$4"
  local dlq_url dlq_arn queue_url arn topic_arn policy attributes

  dlq_url=$(aws_local sqs create-queue \
    --queue-name "$dlq_name" \
    --attributes FifoQueue=true,ContentBasedDeduplication=false \
    --query QueueUrl --output text)
  dlq_arn=$(queue_arn "$dlq_url")

  # RedrivePolicy e um JSON dentro do JSON de atributos, por isso as aspas escapadas.
  policy="{\\\"deadLetterTargetArn\\\":\\\"$dlq_arn\\\",\\\"maxReceiveCount\\\":\\\"$max_receive_count\\\"}"
  attributes="{\"FifoQueue\":\"true\",\"ContentBasedDeduplication\":\"false\",\"VisibilityTimeout\":\"$visibility_timeout\",\"RedrivePolicy\":\"$policy\"}"
  queue_url=$(aws_local sqs create-queue \
    --queue-name "$queue_name" \
    --attributes "$attributes" \
    --query QueueUrl --output text)
  arn=$(queue_arn "$queue_url")

  topic_arn=$(aws_local sns create-topic \
    --name "$topic_name" \
    --attributes FifoTopic=true,ContentBasedDeduplication=false \
    --query TopicArn --output text)
  aws_local sns subscribe \
    --topic-arn "$topic_arn" \
    --protocol sqs \
    --notification-endpoint "$arn" \
    --attributes "$subscription_attributes" > /dev/null

  echo "customer: fila $queue_url (DLQ $dlq_url) assinada em $topic_arn"
}

# FilterPolicy e um JSON dentro do JSON de atributos da assinatura (aspas escapadas, entre aspas simples).
create_consumer_queue customer-accounts.fifo customer-accounts-dlq.fifo accounts-events.fifo \
  '{"RawMessageDelivery":"true","FilterPolicy":"{\"eventType\":[\"AccountOpened\",\"AccountClosed\"]}"}'
create_consumer_queue customer-transfers.fifo customer-transfers-dlq.fifo transfers-events.fifo \
  '{"RawMessageDelivery":"true","FilterPolicy":"{\"eventType\":[\"TransferCompleted\"]}"}'
