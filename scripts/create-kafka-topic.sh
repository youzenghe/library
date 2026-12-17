#!/usr/bin/env bash
set -euo pipefail

BOOTSTRAP="${LIBRARY_KAFKA_BOOTSTRAP:-192.168.85.128:9092}"
TOPIC="library"
KAFKA_TOPICS_BIN="${KAFKA_TOPICS_BIN:-}"

if [[ -z "$KAFKA_TOPICS_BIN" ]]; then
    if [[ -n "${KAFKA_HOME:-}" && -x "${KAFKA_HOME}/bin/kafka-topics.sh" ]]; then
        KAFKA_TOPICS_BIN="${KAFKA_HOME}/bin/kafka-topics.sh"
    elif command -v kafka-topics.sh >/dev/null 2>&1; then
        KAFKA_TOPICS_BIN="$(command -v kafka-topics.sh)"
    else
        echo "未找到 kafka-topics.sh，请设置 KAFKA_HOME 或 KAFKA_TOPICS_BIN。" >&2
        exit 1
    fi
fi

if "$KAFKA_TOPICS_BIN" --bootstrap-server "$BOOTSTRAP" --list | grep -qx "$TOPIC"; then
    echo "Kafka 主题 ${TOPIC} 已存在。"
else
    "$KAFKA_TOPICS_BIN" --bootstrap-server "$BOOTSTRAP" \
        --create --topic "$TOPIC" --partitions 1 --replication-factor 1
    echo "已创建 Kafka 主题 ${TOPIC}。"
fi
