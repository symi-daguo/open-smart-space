#!/usr/bin/env bash
# 本地验收门：只读采集 + 断言，任一不达标 exit 1。
set -u

HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
ENV="$HERE/.env.local"
DC="docker compose -f $HERE/compose.local.yml --env-file $ENV"
BASE="http://127.0.0.1:28081"
FAIL=0
fail() { echo "  [FAIL] $*"; FAIL=$((FAIL + 1)); }
pass() { echo "  [PASS] $*"; }

echo "==================== 1. containers ===================="
$DC ps 2>&1
for s in postgres redis saas-server nginx; do
  cid=$($DC ps -q "$s" 2>/dev/null)
  if [ -z "$cid" ]; then fail "$s not running"; continue; fi
  st=$(docker inspect -f '{{.State.Status}}' "$cid" 2>/dev/null)
  [ "$st" = "running" ] || { fail "$s status=$st"; continue; }
  if [ "$s" != "nginx" ]; then
    h=$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}' "$cid" 2>/dev/null)
    [ "$h" = "healthy" ] || fail "$s health=$h"
  fi
done
echo "  containers checked"

echo "==================== 2. resources / logs ===================="
docker stats --no-stream --format '  {{.Name}}  mem={{.MemUsage}}  cpu={{.CPUPerc}}' oss-local-postgres oss-local-redis oss-local-server oss-local-nginx 2>/dev/null
ERRS=$($DC logs --since 5m --no-log-prefix saas-server 2>&1 | grep -cE ' ERROR ' || true)
echo "  backend ERROR lines (last 5m): $ERRS"
[ "$ERRS" -le 2 ] || fail "backend ERROR lines=$ERRS"

echo "==================== 3. http / auth / brand ===================="
HOME_CODE=$(curl -s -o /dev/null -w '%{http_code}' --max-time 8 "$BASE/")
echo "  GET / -> $HOME_CODE"
[ "$HOME_CODE" = "200" ] || fail "home http $HOME_CODE"
TITLE=$(curl -s --max-time 8 "$BASE/" | grep -o '<title>[^<]*</title>' | head -1)
echo "  title: $TITLE"
echo "$TITLE" | grep -q '智能空间平台' || fail "title mismatch: $TITLE"

DIAG_CODE=$(curl -s -o /dev/null -w '%{http_code}' --max-time 8 "$BASE/diagnosis/")
PROMO_CODE=$(curl -s -o /dev/null -w '%{http_code}' --max-time 8 "$BASE/promo/")
echo "  /diagnosis/ -> $DIAG_CODE, /promo/ -> $PROMO_CODE"
[ "$DIAG_CODE" = "200" ] || fail "diagnosis http $DIAG_CODE"
[ "$PROMO_CODE" = "200" ] || fail "promo http $PROMO_CODE"

LOGIN=$(curl -s --max-time 12 -X POST "$BASE/admin-api/system/auth/login" \
  -H 'Content-Type: application/json' -H 'tenant-id: 1' \
  -d '{"username":"admin","password":"admin123"}' 2>/dev/null)
if echo "$LOGIN" | grep -q '"code":0'; then pass "login admin returns code:0"; else fail "login failed: $(printf '%s' "$LOGIN" | head -c 160)"; fi

MOCK=$(curl -s --max-time 8 -H 'tenant-id: 1' -H 'Authorization: Bearer test1' \
  "$BASE/admin-api/system/auth/get-permission-info" 2>/dev/null)
if echo "$MOCK" | grep -q '"code":0'; then fail "mock auth bypass is open"; else pass "mock bypass blocked"; fi

BRAND=$(curl -s --max-time 8 -H 'tenant-id: 1' "$BASE/admin-api/saas/brand/get" 2>/dev/null)
echo "$BRAND" | grep -q '"code":0' || fail "brand api not code:0"
echo "$BRAND" | grep -q '"brandName":"智能空间平台"' || fail "brandName mismatch"
echo "$BRAND" | grep -q '"brandShort":"平台"' || fail "brandShort mismatch"
pass "brand api returns neutral defaults"

echo "==================== 4. database / cache ===================="
TABLES=$($DC exec -T postgres psql -U saas -d saas -t -A -c "select count(*) from information_schema.tables where table_schema='public';" 2>/dev/null | tr -d ' ')
echo "  public tables: $TABLES"
[ "${TABLES:-0}" -ge 150 ] || fail "too few tables: $TABLES"
$DC exec -T redis redis-cli -a "$(grep REDIS_PASSWORD "$ENV" | cut -d= -f2)" --no-auth-warning ping 2>/dev/null | grep -q PONG && pass "redis ping PONG" || fail "redis ping failed"
if command -v python3 >/dev/null 2>&1; then
  PG_CONTAINER=oss-local-postgres python3 "$ROOT/scripts/verify-schema.py" >/tmp/oss-schema-check.txt 2>&1 && pass "schema vs code: 0 diff" || { fail "schema vs code mismatch (see /tmp/oss-schema-check.txt)"; tail -8 /tmp/oss-schema-check.txt; }
fi

echo "==================== 5. content hygiene ===================="
if command -v python3 >/dev/null 2>&1; then
  HYG=$(python3 "$ROOT/scripts/check-content-hygiene.py" 2>&1) && pass "$HYG" || { fail "content hygiene: $(printf '%s' "$HYG" | head -3)"; }
fi

echo
if [ "$FAIL" -eq 0 ]; then
  echo "PASS: local stack verified (containers / http / auth / brand / db / hygiene)"
  exit 0
fi
echo "FAIL: $FAIL check(s) failed"
exit 1
