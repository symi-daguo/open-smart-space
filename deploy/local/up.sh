#!/usr/bin/env bash
# 本地开发 / 验证：一键初始化 + 启动（PostgreSQL + Redis + 后端 + nginx）。
# 只做幂等操作：口令文件复用、卷复用、表已存在则跳过导入；不删任何数据。
set -u

HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
ENV="$HERE/.env.local"
DC="docker compose -f $HERE/compose.local.yml --env-file $ENV"

wait_healthy() {
  svc="$1"; limit="$2"; i=0
  while [ "$i" -lt "$limit" ]; do
    cid=$($DC ps -q "$svc" 2>/dev/null)
    if [ -n "$cid" ]; then
      st=$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}' "$cid" 2>/dev/null)
      if [ "$st" = "healthy" ]; then echo "  $svc healthy (${i}s)"; return 0; fi
      if [ "$st" = "unhealthy" ]; then
        echo "  $svc unhealthy, logs:"
        docker logs --tail 30 "$cid" 2>&1
        return 1
      fi
    fi
    i=$((i + 2)); sleep 2
  done
  echo "  $svc not healthy in ${limit}s"
  return 1
}

echo "[1/5] env"
if [ ! -f "$ENV" ]; then
  printf 'PG_PASSWORD=%s\nREDIS_PASSWORD=%s\nSAAS_SECRET_KEY=%s\n' "$(openssl rand -hex 24)" "$(openssl rand -hex 24)" "$(openssl rand -hex 24)" > "$ENV"
  echo "  generated $ENV"
else
  echo "  reusing $ENV"
fi
# 老的 .env.local 可能没有 SAAS_SECRET_KEY：缺失则补一个本地随机值（敏感字段加密兜底密钥）。
if ! grep -q '^SAAS_SECRET_KEY=' "$ENV"; then
  printf 'SAAS_SECRET_KEY=%s\n' "$(openssl rand -hex 24)" >> "$ENV"
  echo "  appended SAAS_SECRET_KEY to $ENV"
fi

JAR="$ROOT/backend/yudao-server/target/yudao-server.jar"
DIST="$ROOT/frontend/admin/dist-prod/index.html"
DIAG="$ROOT/frontend/apps/diagnosis/dist/index.html"
echo "[2/5] build artifacts"
[ -f "$JAR" ] || { echo "  missing backend jar: $JAR (mvn -pl yudao-server -am package -DskipTests)"; exit 1; }
[ -f "$DIST" ] || { echo "  missing admin dist: $DIST (cd frontend/admin && pnpm build:prod)"; exit 1; }
[ -f "$DIAG" ] || { echo "  missing diagnosis dist: $DIAG (cd frontend/apps/diagnosis && pnpm build)"; exit 1; }
echo "  jar $(du -h "$JAR" | cut -f1) / admin dist / diagnosis dist ready"

echo "[3/5] compose config"
$DC config -q || exit 1
$DC up -d postgres redis || exit 1
wait_healthy postgres 90 || exit 1
wait_healthy redis 90 || exit 1

PSQL="$DC exec -T postgres psql -U saas -d saas -v ON_ERROR_STOP=1"
run_sql() {
  local f="$1" label="$2"
  [ -f "$f" ] || { echo "  missing SQL: $f"; exit 1; }
  $DC exec -T postgres psql -U saas -d saas -q -v ON_ERROR_STOP=1 -f - < "$f" > /dev/null || {
    echo "  import failed: $label"; exit 1; }
  echo "  imported $label"
}
has_table() {
  local n
  n=$($PSQL -t -A -c "select count(*) from information_schema.tables where table_schema='public' and table_name='$1';" 2>/dev/null)
  [ "${n:-0}" -ge 1 ]
}

echo "[4/5] database init"
INIT="$ROOT/backend/sql/init"
if ! has_table system_users; then
  run_sql "$INIT/01-upstream.sql" "01-upstream.sql"
else
  echo "  base schema exists, skip 01"
fi
if ! has_table qrtz_job_details && ! has_table QRTZ_JOB_DETAILS; then
  run_sql "$INIT/02-quartz.sql" "02-quartz.sql"
fi
if ! has_table brand_config; then
  run_sql "$INIT/03-schema.sql" "03-schema.sql"
  run_sql "$INIT/04-seed.sql" "04-seed.sql"
else
  echo "  business schema exists, skip 03/04"
fi
# 增量迁移：每次启动都跑，脚本自身必须幂等（CREATE IF NOT EXISTS / 条件 UPDATE）
MIG_DIR="$ROOT/backend/sql/migrations"
if [ -d "$MIG_DIR" ]; then
  for f in "$MIG_DIR"/*.sql; do
    [ -f "$f" ] || continue
    run_sql "$f" "migrations/$(basename "$f")"
  done
fi
TABLES=$($PSQL -t -A -c "select count(*) from information_schema.tables where table_schema='public';" 2>/dev/null)
echo "  public tables: $TABLES"

echo "[5/5] app + nginx"
$DC up -d saas-server nginx || exit 1
wait_healthy saas-server 240 || { $DC logs --tail 50 saas-server 2>&1; exit 1; }

if command -v python3 >/dev/null 2>&1; then
  echo
  echo "[check] schema vs code"
  PG_CONTAINER=oss-local-postgres python3 "$ROOT/scripts/verify-schema.py" || echo "  (schema check reported differences)"
fi

echo
echo "ready: http://127.0.0.1:28081/  (admin login: admin / admin123)"
echo "verify: bash $HERE/verify.sh"
echo "stop:   docker compose -f $HERE/compose.local.yml --env-file $ENV stop"
