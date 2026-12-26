#!/usr/bin/env bash
# 生产库初始化 / 升级：导入 backend/sql/init 与幂等迁移 migrations/*.sql。
# 幂等：表已存在则跳过初始化，迁移每次都会按文件名顺序重放（脚本自带 IF NOT EXISTS / WHERE NOT EXISTS 守卫）。
# 用法：bash deploy/prod/init-db.sh
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
ENV_FILE="$HERE/.env"
[ -f "$ENV_FILE" ] || { echo "missing ${ENV_FILE}（先 cp deploy/.env.example deploy/prod/.env）"; exit 1; }
set -a
# shellcheck disable=SC1090
. "$ENV_FILE"
set +a

PG_DB="${PG_DATABASE:-saas}"
PG_USER="${PG_USERNAME:-saas}"
DC="docker compose -f "$HERE/docker-compose.yml" --env-file "$ENV_FILE""
PSQL="$DC exec -T postgres psql -U $PG_USER -d $PG_DB -v ON_ERROR_STOP=1"

echo "[1/3] start postgres & wait healthy"
$DC up -d postgres
i=0
while [ "$i" -lt 90 ]; do
  if $DC exec -T postgres pg_isready -U "$PG_USER" -d "$PG_DB" >/dev/null 2>&1; then break; fi
  i=$((i + 2)); sleep 2
done

has_table() {
  local n
  n=$($DC exec -T postgres psql -U "$PG_USER" -d "$PG_DB" -t -A \
      -c "select count(*) from information_schema.tables where table_schema='public' and table_name='$1';" 2>/dev/null | tr -d '[:space:]')
  [ "${n:-0}" -ge 1 ]
}
run_sql() {
  local f="$1" label="$2"
  [ -f "$f" ] || { echo "  missing SQL: $f"; exit 1; }
  $DC exec -T postgres psql -U "$PG_USER" -d "$PG_DB" -q -v ON_ERROR_STOP=1 -f - < "$f" > /dev/null
  echo "  imported $label"
}

echo "[2/3] schema init"
INIT="$ROOT/backend/sql/init"
if ! has_table system_users; then run_sql "$INIT/01-upstream.sql" "01-upstream.sql"; else echo "  base schema exists, skip 01"; fi
if ! has_table qrtz_job_details && ! has_table QRTZ_JOB_DETAILS; then run_sql "$INIT/02-quartz.sql" "02-quartz.sql"; fi
if ! has_table brand_config; then
  run_sql "$INIT/03-schema.sql" "03-schema.sql"
  run_sql "$INIT/04-seed.sql" "04-seed.sql"
elif ! has_table mkt_campaign; then
  # 03-schema 中途失败会留下 brand_config 等前段表：不能当成「已初始化」跳过，否则库结构不完整
  echo "  ERROR: business schema is incomplete (brand_config exists but mkt_campaign missing)."
  echo "         请清空 deploy/prod/data/postgres 后重新执行（该目录为本次部署新建的库）"
  exit 1
else
  echo "  business schema exists, skip 03/04"
fi

echo "[3/3] migrations (idempotent replay)"
for f in "$ROOT"/backend/sql/migrations/*.sql; do
  [ -f "$f" ] || continue
  run_sql "$f" "migrations/$(basename "$f")"
done

TABLES=$($DC exec -T postgres psql -U "$PG_USER" -d "$PG_DB" -t -A -c "select count(*) from information_schema.tables where table_schema='public';" | tr -d '[:space:]')
echo "done. public tables: ${TABLES}（预期 241）"