#!/usr/bin/env bash
# setup-mqtt.sh — 创建 MQTT 用户、密码文件与 broker 配置。
#
# 生成:
#   $STACK_DIR/mosquitto/config/.ha_mqtt_password   (0600，随机密码)
#   $STACK_DIR/mosquitto/config/passwd              (0640，mosquitto 密码哈希)
#   $STACK_DIR/mosquitto/config/mosquitto.conf      (0644，broker 配置)
#
# 首启前运行一次。重复执行是空操作——除非先删除密码文件。
# 重置密码意味着 HA MQTT 集成也要同步更新。
set -euo pipefail

STACK_DIR="${STACK_DIR:-/opt/ha-stack}"
MQTT_USER="${MQTT_USER:-ha_user}"
case "${1:-}" in
  -h|--help) sed -n '2,12p' "$0"; exit 0 ;;
esac
CFG="$STACK_DIR/mosquitto/config"

mkdir -p "$CFG" "$STACK_DIR/mosquitto/data" "$STACK_DIR/mosquitto/log"

# ── 探测可用 Docker 端点 ─────────────────────────────────────────────────────
# socket 路径各处不同：标准 Docker 用 /var/run/docker.sock，snap Docker 用版本化路径，
# 可选轻量引擎用 /run/kiri/docker.sock。探测而非假设，失败时给出可操作提示。
DOCKER_BIN="${DOCKER_BIN:-docker}"
DOCKER_ENDPOINT="${DOCKER_ENDPOINT:-}"
KIRI_DOCKER="${KIRI_DOCKER:-}"

CLIS=("$DOCKER_BIN")
[ -n "$KIRI_DOCKER" ] && CLIS+=("$KIRI_DOCKER")
REAL_HOME="${REAL_HOME:-$(getent passwd "$(id -u)" 2>/dev/null | cut -d: -f6)}"
[ -n "$REAL_HOME" ] || REAL_HOME="$HOME"
for c in /usr/local/bin/docker-kiri "$REAL_HOME/.local/bin/docker-kiri" \
         "$HOME/.local/bin/docker-kiri"; do
  [ -x "$c" ] && CLIS+=("$c")
done

# 探测一组 (cli, endpoint)。成功时设置 CLI_OK 并导出 DOCKER_HOST，
# 让后续 docker run 调用走同一引擎。
CLI_OK=""
try_endpoint() {
  local cli=$1 ep=$2
  if [ -n "$ep" ]; then
    DOCKER_HOST="$ep" "$cli" info >/dev/null 2>&1 || return 1
    export DOCKER_HOST="$ep"
  else
    env -u DOCKER_HOST "$cli" info >/dev/null 2>&1 || return 1
    unset DOCKER_HOST
  fi
  CLI_OK=$cli
  return 0
}

find_docker() {
  local cli sock
  if [ -n "$DOCKER_ENDPOINT" ]; then
    for cli in "${CLIS[@]}"; do
      try_endpoint "$cli" "$DOCKER_ENDPOINT" && return 0
    done
    return 1
  fi
  for cli in "${CLIS[@]}"; do
    try_endpoint "$cli" "" && return 0
  done
  for sock in /var/run/docker.sock \
              /var/snap/docker/common/run/docker.sock \
              /var/snap/docker/current/run/docker.sock \
              /run/snap.docker.sock \
              /run/kiri/docker.sock; do
    [ -S "$sock" ] || continue
    for cli in "${CLIS[@]}"; do
      try_endpoint "$cli" "unix://$sock" && return 0
    done
  done
  return 1
}

if ! find_docker; then
  cat >&2 <<EOF
错误: 找不到可用的 Docker 端点，无法生成 MQTT 凭据。

已尝试的端点:
  - \$DOCKER_HOST / \$DOCKER_ENDPOINT
  - /var/run/docker.sock                    (标准 Docker)
  - /var/snap/docker/common/run/docker.sock  (snap Docker)
  - /run/kiri/docker.sock                  (可选轻量引擎)

已尝试的客户端:
$(printf '  - %s\n' "${CLIS[@]}")

如果报 permission denied，说明用户没有该 socket 的访问权限:
  - 标准 Docker: 把用户加入 docker 组 (sudo usermod -aG docker \$USER)
  - 可选引擎:    把用户加入对应组 (sudo usermod -aG kiri   \$USER)
然后重新登录（或 newgrp docker / newgrp kiri）使组生效。

也可以显式指定端点和客户端:
  DOCKER_ENDPOINT=unix:///var/run/docker.sock \\
  DOCKER_BIN=docker ./scripts/setup-mqtt.sh
EOF
  exit 1
fi
DOCKER_BIN="$CLI_OK"
echo "  Docker 端点: ${DOCKER_HOST:-默认}  (客户端: $DOCKER_BIN)"

# ── 密码 ────────────────────────────────────────────────────────────────────
if [ -f "$CFG/.ha_mqtt_password" ]; then
  echo "密码文件已存在: $CFG/.ha_mqtt_password"
  echo "如需重置，删除该文件后重跑本脚本。"
  exit 0
fi

PASS=$(head -c 24 /dev/urandom | base64 | tr -d '/+=' | head -c 24)
printf '%s' "$PASS" > "$CFG/.ha_mqtt_password"
chmod 600 "$CFG/.ha_mqtt_password"

# ── mosquitto 密码文件 ──────────────────────────────────────────────────────
# mosquitto_passwd 用 -c 写入指定哈希文件。
#
# 规避三个坑:
#   * 空密码文件会让 broker 拒绝启动，所以先写临时文件，非空后再落位。
#   * 文件必须可被 broker 的 uid（1883）读取：在容器内以 uid 1883 生成，
#     属主直接正确——root 创建的文件会是 0600 root:root，broker 读不到。
#   * 容器 uid 需要对目标目录写权限；目录通常属安装者，临时放宽后恢复。
TMP_PASSWD=$(mktemp)
trap 'rm -f "$TMP_PASSWD"' EXIT
: > "$TMP_PASSWD"

DIR_MODE_BEFORE=$(stat -c '%a' "$CFG" 2>/dev/null || echo 755)
chmod 777 "$CFG" 2>/dev/null || true

"$DOCKER_BIN" run --rm \
  -e MQTT_USER="$MQTT_USER" -e MQTT_PASS="$PASS" \
  -v "$CFG:/out" \
  --user 1883:1883 \
  eclipse-mosquitto:2.0 \
  sh -c 'mosquitto_passwd -b -c /out/passwd.tmp "$MQTT_USER" "$MQTT_PASS"' >/dev/null 2>&1 || true

if [ -s "$CFG/passwd.tmp" ]; then
  mv "$CFG/passwd.tmp" "$CFG/passwd"
else
  rm -f "$CFG/passwd.tmp"
  # bind mount 可能不可写；改为捕获 stdout。
  "$DOCKER_BIN" run --rm -i \
    -e MQTT_USER="$MQTT_USER" -e MQTT_PASS="$PASS" \
    eclipse-mosquitto:2.0 \
    sh -c 'mosquitto_passwd -b -c /dev/stdout "$MQTT_USER" "$MQTT_PASS"' > "$TMP_PASSWD" 2>/dev/null || true
  if [ ! -s "$TMP_PASSWD" ]; then
    chmod "$DIR_MODE_BEFORE" "$CFG" 2>/dev/null || true
    echo "错误: mosquitto_passwd 没能生成密码文件" >&2
    echo "提示: 如果 $CFG 目录不可写，用 sudo 重新运行本脚本" >&2
    exit 1
  fi
  cp "$TMP_PASSWD" "$CFG/passwd"
fi

chmod "$DIR_MODE_BEFORE" "$CFG" 2>/dev/null || true

if [ ! -s "$CFG/passwd" ]; then
  echo "错误: 生成的 passwd 文件为空" >&2
  exit 1
fi

# ── broker 配置 ──────────────────────────────────────────────────────────────
cat > "$CFG/mosquitto.conf" <<'EOF'
# Eclipse Mosquitto broker config — managed by ha-stack.
# Regenerate with scripts/setup-mqtt.sh

persistence true
persistence_location /mosquitto/data/

# Only loopback. To let LAN devices connect, change this AND the compose
# file's port mapping.
listener 1883 127.0.0.1
protocol mqtt

# WebSocket, used by the HA Mosquitto integration.
listener 9001 127.0.0.1
protocol websockets

allow_anonymous false
password_file /mosquitto/config/passwd

log_dest stdout
log_type error
log_type warning
log_type notice
log_type information

# Raise the limit — a busy HA instance opens many short-lived connections.
max_connections -1
EOF
chmod 644 "$CFG/mosquitto.conf"

# mosquitto 在容器内以 uid 1883 运行；bind mount 文件必须可被它读取。
chown -R 1883:1883 "$STACK_DIR/mosquitto" 2>/dev/null || true

echo "✓ MQTT broker 配置完成"
echo "  用户名  : $MQTT_USER"
echo "  密码    : $PASS"
echo "  密码文件: $CFG/.ha_mqtt_password"
echo
echo "请在 HA 的 Mosquitto 集成里填入同样的用户名和密码。"
