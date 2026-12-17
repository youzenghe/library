#!/usr/bin/env bash
set -euo pipefail

usage() {
    cat <<'EOF'
用法：scripts/realtime-sync.sh

说明：
  准实时自动同步守护脚本。周期性检测 HDFS 原始目录中已关闭的 .tsv 文件，
  只要发现新落盘数据，就自动触发：
    1) scripts/run-analysis.sh（当天最新分区 Hive 清洗与 ADS 统计）
    2) scripts/sqoop-export.sh（追加导出新快照到 MySQL library_stats）

可选环境变量：
  SYNC_INTERVAL_SEC    检测间隔秒数，默认 15
  RAW_BASE_DIR         HDFS 原始表目录，默认 /user/hive/warehouse/library.db/ods_library_raw
  SQOOP_PASSWORD_FILE  HDFS 上的 Sqoop 密码文件路径（例如 /user/root/.sqoop_mysql.pwd，权限 600）；
                       设置后可无人值守自动导出，未设置时每次导出仍通过 -P 交互输入密码。
  MYSQL_HOST           MySQL 主机，虚拟机本地建议设为 127.0.0.1
EOF
}

if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
    usage
    exit 0
fi

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SYNC_INTERVAL_SEC="${SYNC_INTERVAL_SEC:-15}"
RAW_BASE_DIR="${RAW_BASE_DIR:-/user/hive/warehouse/library.db/ods_library_raw}"
HDFS_BIN="${HDFS_BIN:-hdfs}"

if [[ ! "$SYNC_INTERVAL_SEC" =~ ^[0-9]+$ || "$SYNC_INTERVAL_SEC" -lt 5 ]]; then
    echo "SYNC_INTERVAL_SEC 必须是大于等于 5 的整数：${SYNC_INTERVAL_SEC}" >&2
    exit 2
fi

if ! command -v "$HDFS_BIN" >/dev/null 2>&1; then
    echo "未找到 hdfs 命令，请确认已加载 Hadoop 环境变量。" >&2
    exit 1
fi

trap 'echo ""; echo "已停止准实时自动同步。"; exit 0' INT TERM

last_signature=""
echo "启动准实时自动同步：每 ${SYNC_INTERVAL_SEC} 秒检测一次 ${RAW_BASE_DIR} 新落盘文件（按 Ctrl+C 退出）。"
if [[ -z "${SQOOP_PASSWORD_FILE:-}" ]]; then
    echo "提示：未设置 SQOOP_PASSWORD_FILE，每次发现新批次导出时会通过 -P 提示输入 MySQL 密码。"
fi

while true; do
    today="$(date '+%Y-%m-%d')"
    current_hour="$(date '+%H')"
    day_dir="${RAW_BASE_DIR}/dt=${today}"

    if "$HDFS_BIN" dfs -test -d "$day_dir" 2>/dev/null; then
        # 仅统计已关闭的 .tsv 数据文件，排除 Flume 正在写入的 .tmp 临时文件。
        signature="$("$HDFS_BIN" dfs -ls -R "$day_dir" 2>/dev/null \
            | awk '$1 ~ /^-/ && $8 ~ /\.tsv$/ {print $5 ":" $8}' \
            | sort || true)"

        if [[ -n "$signature" && "$signature" != "$last_signature" ]]; then
            echo "[$(date '+%Y-%m-%d %H:%M:%S')] 检测到 HDFS 新落盘数据，开始执行准实时 Hive 分析与 Sqoop 导出..."
            if bash "${PROJECT_ROOT}/scripts/run-analysis.sh" "$today" "$current_hour" \
                && bash "${PROJECT_ROOT}/scripts/sqoop-export.sh"; then
                last_signature="$signature"
                echo "[$(date '+%Y-%m-%d %H:%M:%S')] 本批快照已同步到 MySQL，Web 看板将在下一次 10 秒轮询内自动刷新。"
            else
                echo "[$(date '+%Y-%m-%d %H:%M:%S')] 同步失败，将在 ${SYNC_INTERVAL_SEC} 秒后重试。" >&2
            fi
        fi
    fi

    sleep "$SYNC_INTERVAL_SEC"
done
