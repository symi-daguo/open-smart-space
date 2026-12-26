#!/usr/bin/env bash
# engine.sh — 在 Docker 与可选轻量引擎之间切换本 HA 栈。
#
#   engine.sh status   查看当前引擎与容器状态
#   engine.sh docker   在 Docker 上运行栈
#   engine.sh kiri     在可选轻量引擎上运行栈（未安装时明确报错）
#
# 环境变量:
#   STACK_DIR   栈所在目录（默认 /opt/ha-stack）
#   KIRI_SOCK   可选引擎 socket 路径（默认 /run/kiri/docker.sock）
#   KIRI_DOCKER 兼容可选引擎的 docker CLI（默认: docker）
set -uo pipefail

STACK_DIR="${STACK_DIR:-/opt/ha-stack}"
KIRI_SOCK="${KIRI_SOCK:-unix:///run/kiri/docker.sock}"
KIRI_DOCKER="${KIRI_DOCKER:-docker}"
COMPOSE="$STACK_DIR/docker-compose.yml"
LOG="$STACK_DIR/engine.log"

log() { printf '%s %s\n' "$(date '+%Y-%m-%d %H:%M:%S')" "$*" | tee -a "$LOG"; }

# 本栈每个服务在宿主上绑定的端口（host 网络模式）。
PORTS='1883|9001|8123|1880|8482|5540'

wait_ports_free() {
  # host 网络容器直接绑定宿主端口。compose down 返回后 docker-proxy 可能还没完全释放，
  # 中断运行遗留的容器仍占着端口。不等这个等待，新栈会启动、绑定失败并 crash-loop。
  local limit=${1:-30} busy
  for _ in $(seq 1 "$limit"); do
    busy=$(ss -tln 2>/dev/null | grep -cE ":($PORTS)\s" || true)
    [ "$busy" -eq 0 ] && return 0
    sleep 2
  done
  log "  警告: 端口仍被占用"
  return 1
}

stop_stray_containers() {
  # compose down 只动本 compose 项目容器。调试遗留与中断运行的容器用 host 网络、
  # 占用同样端口，down 看不到。按镜像过滤停掉它们。
  # 只 stop——绝不 remove——让游离容器保留数据。
  local engine=$1
  local docker_cmd=()
  [ "$engine" = "kiri" ] && docker_cmd=(env "DOCKER_HOST=$KIRI_SOCK" "$KIRI_DOCKER")
  [ "$engine" = "docker" ] && docker_cmd=(env -u DOCKER_HOST docker)

  local img c name
  for img in \
    ghcr.io/home-assistant/home-assistant:2026.11.1 \
    eclipse-mosquitto:2.0 \
    nodered/node-red:4.1.19 \
    ghcr.io/riddix/home-assistant-matter-hub; do
    for c in $("${docker_cmd[@]}" ps -aq --filter "ancestor=$img" 2>/dev/null); do
      name=$("${docker_cmd[@]}" inspect -f '{{.Name}}' "$c" 2>/dev/null | tr -d /)
      case "$name" in
        ha-stack*|"") continue ;;   # 真正的栈——compose 已处理
      esac
      log "  停止游离容器 $name (镜像 $img)"
      "${docker_cmd[@]}" stop "$c" >/dev/null 2>&1 || true
    done
  done
}

cmd_status() {
  if [ -S "$KIRI_SOCK" ] && \
     env "DOCKER_HOST=$KIRI_SOCK" "$KIRI_DOCKER" ps --format '{{.Names}}' 2>/dev/null | grep -qx homeassistant; then
    echo "当前引擎: kiri"
  elif docker ps --filter name=^/homeassistant$ --format '{{.Names}}' 2>/dev/null | grep -qx homeassistant; then
    echo "当前引擎: docker"
  else
    echo "当前引擎: 无（栈未运行）"
  fi
  env "DOCKER_HOST=$KIRI_SOCK" "$KIRI_DOCKER" ps --format '  {{.Names}}\t{{.Status}}' 2>/dev/null
  local mem
  mem=$(ps -eo rss,args --no-headers | grep -E '/usr/bin/kiri daemon' | grep -v grep \
        | awk '{s+=$1} END {printf "%.1f", s/1024}')
  [ -n "$mem" ] && echo "  引擎内存: ${mem} MB"
}

cmd_docker() {
  log "=== 切换到 Docker ==="

  # Docker daemon 通常不开机自启，避免与可选引擎抢宿主端口；按需启动。
  if ! docker info >/dev/null 2>&1; then
    log "  Docker daemon 未运行，尝试启动…"
    if command -v systemctl >/dev/null 2>&1; then
      systemctl start snap.docker.dockerd.service 2>/dev/null \
        || systemctl start docker.service 2>/dev/null || true
    fi
    for _ in $(seq 1 30); do
      docker info >/dev/null 2>&1 && { log "  Docker 就绪"; break; }
      sleep 2
    done
  fi
  docker info >/dev/null 2>&1 || { log "  Docker 不可用，中止"; return 1; }

  log "[1/3] 停可选引擎上的栈…"
  env "DOCKER_HOST=$KIRI_SOCK" "$KIRI_DOCKER" compose -f "$COMPOSE" \
    --project-name ha-stack --project-directory "$STACK_DIR" down 2>/dev/null
  stop_stray_containers kiri
  log "  等端口释放…"
  wait_ports_free 30

  log "[2/3] 起 Docker…"
  ( cd "$STACK_DIR" && docker compose up -d --no-build ) || return 1

  log "[3/3] 等待健康…"
  local n
  for _ in $(seq 1 30); do
    n=$(docker ps --filter health=healthy --format '{{.Names}}' 2>/dev/null | wc -l)
    [ "$n" -ge 4 ] && break
    sleep 10
  done
  docker ps --format '  {{.Names}}\t{{.Status}}'
}

cmd_kiri() {
  log "=== 切换到可选轻量引擎 ==="

  log "[0/5] 检查前置条件…"
  if [ ! -S "$KIRI_SOCK" ]; then
    log "  找不到 $KIRI_SOCK"
    log "  可选轻量引擎未安装或未启动；本栈默认使用 Docker，无需切换到该引擎。"
    return 1
  fi
  if ! systemctl is-active --quiet kiri.service 2>/dev/null; then
    log "  kiri.service 未运行，尝试启动…"
    systemctl start kiri.service 2>/dev/null || true
    sleep 3
  fi
  systemctl is-active --quiet kiri.service 2>/dev/null \
    || { log "  kiri.service 启动失败，中止"; return 1; }

  log "[1/5] 停 Docker 上的栈…"
  ( cd "$STACK_DIR" && docker compose down ) 2>/dev/null
  stop_stray_containers docker
  log "  等端口释放…"
  wait_ports_free 30

  log "[2/5] 检查镜像是否齐…"
  local img missing=0
  for img in \
    ghcr.io/home-assistant/home-assistant:2026.11.1 \
    eclipse-mosquitto:2.0 \
    nodered/node-red:4.1.19 \
    ghcr.io/riddix/home-assistant-matter-hub; do
    if env "DOCKER_HOST=$KIRI_SOCK" "$KIRI_DOCKER" images --format '{{.Repository}}:{{.Tag}}' 2>/dev/null \
         | grep -qx "$img"; then
      log "  ok  $img"
    else
      log "  缺  $img  → docker save | $KIRI_DOCKER load"
      missing=1
    fi
  done
  if [ "$missing" -eq 1 ]; then
    log "  把镜像同步到可选引擎后重试（参考 README 的镜像同步说明）"
    return 1
  fi

  log "[3/5] 起可选引擎…"
  ( cd "$STACK_DIR" && env "DOCKER_HOST=$KIRI_SOCK" "$KIRI_DOCKER" compose up -d --no-build ) || return 1

  log "[4/5] 等待健康…"
  local n
  for _ in $(seq 1 30); do
    n=$(env "DOCKER_HOST=$KIRI_SOCK" "$KIRI_DOCKER" ps --filter health=healthy \
         --format '{{.Names}}' 2>/dev/null | wc -l)
    [ "$n" -ge 4 ] && break
    sleep 10
  done
  env "DOCKER_HOST=$KIRI_SOCK" "$KIRI_DOCKER" ps --format '  {{.Names}}\t{{.Status}}'

  log "[5/5] Docker 侧已空 → 停掉空转的 dockerd（省内存）…"
  if [ "$(docker ps -aq 2>/dev/null | wc -l)" -eq 0 ]; then
    systemctl stop snap.docker.dockerd.service 2>/dev/null || true
    systemctl stop docker.service 2>/dev/null || true
    log "  dockerd: $(systemctl is-active snap.docker.dockerd.service 2>/dev/null || echo stopped)"
  fi
}

case "${1:-status}" in
  status) cmd_status ;;
  docker) cmd_docker ;;
  kiri)   cmd_kiri ;;
  -h|--help)
    echo "用法: $0 {status|docker|kiri}" ;;
  *)
    echo "用法: $0 {status|docker|kiri}" >&2
    exit 1
    ;;
esac
