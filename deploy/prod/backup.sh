#!/usr/bin/env bash
# 生产备份：PostgreSQL 逻辑备份 + 本地上传文件 / 3D 空间包目录打包。
# 用法：bash deploy/prod/backup.sh（需已按 deploy/prod/README.md 部署并存在 deploy/prod/.env）
# 定时：crontab -e 加一行，例如每天 03:30：
#   30 3 * * * cd /opt/open-smart-space && bash deploy/prod/backup.sh >> deploy/prod/backups/backup.log 2>&1
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ENV_FILE="$HERE/.env"
[ -f "$ENV_FILE" ] || { echo "missing ${ENV_FILE}（先 cp deploy/.env.example deploy/prod/.env）"; exit 1; }
set -a
# shellcheck disable=SC1090
. "$ENV_FILE"
set +a

STAMP="$(date +%Y%m%d-%H%M%S)"
RETENTION_DAYS="${BACKUP_RETENTION_DAYS:-14}"
OUT="$HERE/backups"
mkdir -p "$OUT"
umask 077

DC="docker compose -f "$HERE/docker-compose.yml" --env-file "$ENV_FILE""
umask 077

echo "[1/2] pg_dump -> $OUT/db-$STAMP.sql.gz"
$DC exec -T postgres pg_dump -U "${PG_USERNAME:-saas}" -d "${PG_DATABASE:-saas}" --no-owner | gzip -9 > "$OUT/db-$STAMP.sql.gz"

echo "[2/2] files -> $OUT/files-$STAMP.tar.gz"
if [ -d "$HERE/data" ]; then
  tar -czf "$OUT/files-$STAMP.tar.gz" -C "$HERE" --exclude='./data/postgres' --exclude='./data/redis' data
else
  echo "  (no $HERE/data, skip)"
fi

find "$OUT" -maxdepth 1 -type f \( -name 'db-*.sql.gz' -o -name 'files-*.tar.gz' \) -mtime "+$RETENTION_DAYS" -delete
echo "done. 备份文件（保留 ${RETENTION_DAYS} 天）："
ls -lh "$OUT" | tail -5
echo "提示：请将备份文件同步到异地存储；归档含业务数据，权限保持 600。"