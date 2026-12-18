#!/usr/bin/env bash
set -euo pipefail
//ls
MYSQL_HOST="${MYSQL_HOST:-192.168.85.128}"
MYSQL_PORT="${MYSQL_PORT:-3306}"
MYSQL_DATABASE="${MYSQL_DATABASE:-library}"
MYSQL_USER="${MYSQL_USER:-root}"
SQOOP_BIN="${SQOOP_BIN:-sqoop}"
EXPORT_DIR="${EXPORT_DIR:-/user/hive/warehouse/library.db/ads_library_stats}"
SQOOP_PASSWORD_FILE="${SQOOP_PASSWORD_FILE:-}"
HADOOP_MAPRED_HOME="${HADOOP_MAPRED_HOME:-${HADOOP_HOME:-}}"

if [[ "$SQOOP_BIN" == */* ]]; then
    if [[ ! -x "$SQOOP_BIN" ]]; then
        echo "SQOOP_BIN 不可执行：${SQOOP_BIN}" >&2
        exit 1
    fi
elif ! command -v "$SQOOP_BIN" >/dev/null 2>&1; then
    echo "未找到 sqoop 命令，请设置 SQOOP_HOME 或 SQOOP_BIN。" >&2
    exit 1
fi

JDBC_URL="jdbc:mysql://${MYSQL_HOST}:${MYSQL_PORT}/${MYSQL_DATABASE}?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true"

SQOOP_JOB_OPTS=()
if [[ -n "$HADOOP_MAPRED_HOME" ]]; then
    SQOOP_JOB_OPTS+=(
        -D "yarn.app.mapreduce.am.env=HADOOP_MAPRED_HOME=${HADOOP_MAPRED_HOME}"
        -D "mapreduce.map.env=HADOOP_MAPRED_HOME=${HADOOP_MAPRED_HOME}"
        -D "mapreduce.reduce.env=HADOOP_MAPRED_HOME=${HADOOP_MAPRED_HOME}"
    )
fi

echo "准备将 ${EXPORT_DIR} 追加导出到 ${MYSQL_HOST}:${MYSQL_PORT}/${MYSQL_DATABASE}.library_stats。"
AUTH_OPTS=()
if [[ -n "$SQOOP_PASSWORD_FILE" ]]; then
    echo "使用 HDFS 密码文件 ${SQOOP_PASSWORD_FILE} 执行无人值守导出。"
    AUTH_OPTS=(--password-file "$SQOOP_PASSWORD_FILE")
else
    echo "Sqoop 会交互式提示输入 MySQL 密码；脚本与配置中不保存密码。"
    AUTH_OPTS=(-P)
fi

"$SQOOP_BIN" export \
    "${SQOOP_JOB_OPTS[@]}" \
    --connect "$JDBC_URL" \
    --username "$MYSQL_USER" \
    "${AUTH_OPTS[@]}" \
    --table library_stats \
    --export-dir "$EXPORT_DIR" \
    --input-fields-terminated-by '\t' \
    --columns metric,biz_key,biz_value,stat_time \
    --batch

echo "导出完成。library_stats 已按新批次追加快照，users 表未改动。"
