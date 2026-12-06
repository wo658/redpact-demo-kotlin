#!/bin/sh
set -eu

: "${PORT:?Redpact must supply the host port}"

# Broker metadata must return the same host port that clients bootstrap on.
exec docker run --rm --init \
    --label io.redpact.demo.service=kafka \
    --publish "127.0.0.1:${PORT}:9092" \
    --env KAFKA_NODE_ID=1 \
    --env KAFKA_PROCESS_ROLES=broker,controller \
    --env KAFKA_CONTROLLER_QUORUM_VOTERS=1@127.0.0.1:9093 \
    --env KAFKA_CONTROLLER_LISTENER_NAMES=CONTROLLER \
    --env KAFKA_INTER_BROKER_LISTENER_NAME=INTERNAL \
    --env KAFKA_LISTENER_SECURITY_PROTOCOL_MAP=INTERNAL:PLAINTEXT,EXTERNAL:PLAINTEXT,CONTROLLER:PLAINTEXT \
    --env KAFKA_LISTENERS=EXTERNAL://0.0.0.0:9092,INTERNAL://127.0.0.1:9094,CONTROLLER://127.0.0.1:9093 \
    --env "KAFKA_ADVERTISED_LISTENERS=EXTERNAL://127.0.0.1:${PORT},INTERNAL://127.0.0.1:9094" \
    --env KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR=1 \
    --env KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR=1 \
    --env KAFKA_TRANSACTION_STATE_LOG_MIN_ISR=1 \
    apache/kafka:4.1.1
