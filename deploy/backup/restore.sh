#!/usr/bin/env bash
# M6 / T-059 / C-09：数据库恢复脚本（恢复演练使用）。
# 高危操作：恢复会覆盖目标库当前数据，执行前须显式确认。
# 用法：source backup.conf && bash restore.sh /path/to/backup.sql.gz
set -euo pipefail

CONF_DIR="$(cd "$(dirname "$0")" && pwd)"
: "${MYSQL_HOST:=127.0.0.1}"
: "${MYSQL_PORT:=3306}"
: "${MYSQL_USER:=talent}"
: "${MYSQL_PASSWORD:=}"
: "${DB_NAME:=talent_db}"

if [ -f "${CONF_DIR}/backup.conf" ]; then
  # shellcheck disable=SC1090
  source "${CONF_DIR}/backup.conf"
fi

BACKUP_FILE="${1:-}"
if [ -z "${BACKUP_FILE}" ] || [ ! -f "${BACKUP_FILE}" ]; then
  echo "[restore] 用法: bash restore.sh <备份文件.sql.gz>" >&2
  exit 2
fi

# 校验完整性（存在 .sha256 时）
if [ -f "${BACKUP_FILE}.sha256" ]; then
  echo "[restore] 校验备份完整性..."
  (cd "$(dirname "${BACKUP_FILE}")" && sha256sum -c "$(basename "${BACKUP_FILE}.sha256")")
else
  echo "[restore] 警告：无校验文件，跳过完整性校验" >&2
fi

echo "⚠️ 此操作将覆盖数据库 ${DB_NAME} 的当前数据，且不可逆！"
read -r -p "确认恢复请输入 YES: " CONFIRM
if [ "${CONFIRM}" != "YES" ]; then
  echo "[restore] 已取消"
  exit 0
fi

echo "[restore] 开始恢复: ${BACKUP_FILE} -> ${DB_NAME}"
gunzip -c "${BACKUP_FILE}" | mysql -h "${MYSQL_HOST}" -P "${MYSQL_PORT}" \
  -u "${MYSQL_USER}" -p"${MYSQL_PASSWORD}" --default-character-set=utf8mb4 "${DB_NAME}"
echo "[restore] 恢复完成，请执行恢复演练核对清单（deploy/backup/RESTORE_DRILL.md）"
