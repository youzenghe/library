#!/usr/bin/env bash
set -euo pipefail

usage() {
    cat <<'EOF'
用法：scripts/run-analysis.sh [<yyyy-MM-dd> <HH>]

示例：
  scripts/run-analysis.sh
  scripts/run-analysis.sh 2026-12-17 10

参数说明：
  不传参数时默认使用虚拟机当前日期与两位小时。
  yyyy-MM-dd  业务日期
  HH          统计截止的两位小时（00～23，不能写成 9）

可选环境变量：
  HIVE_BIN            hive 命令或绝对路径，默认 hive
  BATCH_END_TIME      19 位统计截止时间；当天运行默认取当前时间（yyyy-MM-dd HH:mm:ss），
                      补跑历史日期默认取 "<日期> <HH>:59:59"
  HADOOP_HEAPSIZE_MAX Hive 客户端堆上限（MB），默认 1536
EOF
}

if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
    usage
    exit 0
fi

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TODAY="$(date '+%Y-%m-%d')"
CURRENT_HOUR="$(date '+%H')"
if [[ "$#" -eq 0 ]]; then
    BIZ_DATE="${BIZ_DATE:-$TODAY}"
    CLOSED_HOUR="${CLOSED_HOUR:-$CURRENT_HOUR}"
elif [[ "$#" -eq 2 ]]; then
    BIZ_DATE="$1"
    CLOSED_HOUR="$2"
else
    usage >&2
    exit 2
fi
BATCH_END_TIME="${BATCH_END_TIME:-}"
HIVE_BIN="${HIVE_BIN:-hive}"
export HADOOP_HEAPSIZE_MAX="${HADOOP_HEAPSIZE_MAX:-1536}"

if [[ ! "$BIZ_DATE" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]]; then
    echo "业务日期必须为 yyyy-MM-dd 格式：${BIZ_DATE}" >&2
    exit 2
fi

if [[ ! "$CLOSED_HOUR" =~ ^([01][0-9]|2[0-3])$ ]]; then
    echo "关闭小时必须为两位 HH（00～23），例如 09：${CLOSED_HOUR}" >&2
    exit 2
fi

if [[ -z "$BATCH_END_TIME" ]]; then
    if [[ "$BIZ_DATE" == "$TODAY" && "$CLOSED_HOUR" == "$CURRENT_HOUR" ]]; then
        BATCH_END_TIME="$(date '+%Y-%m-%d %H:%M:%S')"
    else
        BATCH_END_TIME="${BIZ_DATE} ${CLOSED_HOUR}:59:59"
    fi
fi

if [[ ! "$BATCH_END_TIME" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}\ [0-9]{2}:[0-9]{2}:[0-9]{2}$ ]]; then
    echo "BATCH_END_TIME 必须为 19 位 yyyy-MM-dd HH:mm:ss：${BATCH_END_TIME}" >&2
    exit 2
fi

if [[ "$HIVE_BIN" == */* ]]; then
    if [[ ! -x "$HIVE_BIN" ]]; then
        echo "HIVE_BIN 不可执行：${HIVE_BIN}" >&2
        exit 1
    fi
elif ! command -v "$HIVE_BIN" >/dev/null 2>&1; then
    echo "未找到 hive 命令，请设置 HIVE_HOME 或 HIVE_BIN。" >&2
    exit 1
fi

cd "$PROJECT_ROOT"
HIVE_LOCAL_CONF=(
    --hiveconf hive.exec.mode.local.auto=true
    --hiveconf hive.exec.mode.local.auto.input.files.max=32
    --hiveconf hive.exec.mode.local.auto.inputbytes.max=268435456
    --hiveconf mapreduce.task.io.sort.mb=32
)
HIVE_VARS=(
    --hivevar "biz_date=${BIZ_DATE}"
    --hivevar "closed_hour=${CLOSED_HOUR}"
    --hivevar "batch_end_time=${BATCH_END_TIME}"
)

echo "[1/5] 检查并创建 Hive 表..."
"$HIVE_BIN" "${HIVE_LOCAL_CONF[@]}" -f hive/01-create-tables.sql

echo "[2/5] 修复 Flume 原始分区..."
"$HIVE_BIN" -e "MSCK REPAIR TABLE library.ods_library_raw;"

echo "[3/5] 清洗并写入 ORC 表 ods_library（dt=${BIZ_DATE}, hour<=${CLOSED_HOUR}）..."
"$HIVE_BIN" "${HIVE_LOCAL_CONF[@]}" "${HIVE_VARS[@]}" -f hive/02-load-ods.sql

echo "[4/5] 修复 ORC 分区..."
"$HIVE_BIN" -e "MSCK REPAIR TABLE library.ods_library;"

echo "[5/5] 写入 ads_library_stats（stat_time=${BATCH_END_TIME}）..."
"$HIVE_BIN" "${HIVE_LOCAL_CONF[@]}" "${HIVE_VARS[@]}" -f hive/03-analysis.sql

echo "Hive 分析完成。下一步执行 scripts/sqoop-export.sh 追加导出到 MySQL。"
