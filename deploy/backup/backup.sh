#!/usr/bin/env bash
# M6 / T-059 / C-09：数据库定时备份脚本。
# - mysqldump 逻辑备份（含向量表 skill_embedding，ADR-05 数据在 MySQL 内）；
# - 生成 SHA-256 校验文件（备份文件可校验）；
# - Redis 持久化卷（刷新令牌）由 RDB/AOF 落盘，随卷快照纳入备份；
# - 日志卷由 docker compose 挂载，纳入备份范围。
# 用法：source deploy/backup/backup.conf && bash deploy/backup/backup.sh
set -euo pipefail

CONF_DIR="$(cd "$(dirname "$0")" && pwd)"
# 允许外部注入，默认读同目录 backup.conf（真实口令不入库）
: "${BACKUP_DIR:=${CONF_DIR}/output}"
: "${MYSQL_HOST:=127.0.0.1}"
: "${MYSQL_PORT:=3306}"
: "${MYSQL_USER:=talent}"
: "${MYSQL_PASSWORD:=}"
: "${DB_NAME:=talent_db}"
: "${RETENTION_DAYS:=30}"

if [ -f "${CONF_DIR}/backup.conf" ]; then
  # shellcheck disable=SC1090
  source "${CONF_DIR}/backup.conf"
fi

mkdir -p "${BACKUP_DIR}"
STAMP="$(date +%Y%m%d_%H%M%S)"
SQL_FILE="${BACKUP_DIR}/${DB_NAME}_${STAMP}.sql"
GZ_FILE="${SQL_FILE}.gz"
CHECKSUM_FILE="${GZ_FILE}.sha256"

echo "[backup] 开始 mysqldump: ${DB_NAME} @ ${MYSQL_HOST}:${MYSQL_PORT}"
mysqldump -h "${MYSQL_HOST}" -P "${MYSQL_PORT}" -u "${MYSQL_USER}" \
  -p"${MYSQL_PASSWORD}" --single-transaction --routines --triggers \
  --default-character-set=utf8mb4 "${DB_NAME}" > "${SQL_FILE}"
gzip -f "${SQL_FILE}"

sha256sum "${GZ_FILE}" > "${CHECKSUM_FILE}"
echo "[backup] 备份完成: ${GZ_FILE}"
echo "[backup] 校验文件: ${CHECKSUM_FILE}"

# 清理超过保留期的备份（显式列出，不做跨目录删除）
find "${BACKUP_DIR}" -maxdepth 1 -type f -name "${DB_NAME}_*.sql.gz*" -mtime +"${RETENTION_DAYS}" -print
find "${BACKUP_DIR}" -maxdepth 1 -type f -name "${DB_NAME}_*.sql.gz*" -mtime +"${RETENTION_DAYS}" -delete

echo "[backup] Redis 持久化与日志卷：由部署编排的卷快照纳入（见 deploy/docker-compose.yml volumes）"
