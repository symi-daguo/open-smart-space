#!/usr/bin/env bash
# watch.sh — 健康巡检，连续不健康时自动回落到 Docker。
#
# 每 WATCH_INTERVAL 秒（默认 300）巡检一次:
#   - 记录引擎内存、HA 容器内存、可用内存、swap
#   - 栈连续 WATCH_MAX_BAD 次（默认 3）不健康 → 切回 Docker
#
# 回落机制保证可选轻量引擎出现回归时，栈能在约 15 分钟内回到 Docker，
# 无需人工介入。安装为 systemd user unit（见 systemd/ha-stack-watch.service）。
set -uo pipefail

STACK_DIR="${STACK_DIR:-/opt/ha-stack}"
LOG="${WATCH_LOG:-$STACK_DIR/watch.log}"
KIRI_SOCK="${KIRI_SOCK:-unix:///run/kiri/docker.sock}"
KIRI_DOCKER="${KIRI_DOCKER:-docker}"
INTERVAL="${WATCH_INTERVAL:-300}"
MAXBAD="${WATCH_MAX_BAD:-3}"

BAD=0
case "${1:-}" in
  -h|--help) sed -n '2,16p' "$0"; exit 0 ;;
esac
ts() { date '+%Y-%m-%d %H:%M:%S'; }

# 容器内存从 cgroup 读取，而非 .State.Pid。
# 不同引擎的 .State.Pid 语义不同（一个指向 s6-init，一个指向真实进程），
# cgroup memory.current 是引擎无关的真实占用。
# cgroup 路径取自 /proc/PID/cgroup（权威）；不要 glob 引擎目录，
# 那里面有历史残留 cgroup，glob 会挑错。
container_mem_mb() {
  local name=$1 pid cg
  pid=$(env "DOCKER_HOST=$KIRI_SOCK" "$KIRI_DOCKER" inspect "$name" \
        --format '{{.State.Pid}}' 2>/dev/null)
  [ -z "$pid" ] || [ "$pid" = "0" ] && { echo ""; return; }
  cg=$(awk -F: '/^0::/{print $3}' "/proc/$pid/cgroup" 2>/dev/null)
  [ -z "$cg" ] && { echo ""; return; }
  [ -r "/sys/fs/cgroup$cg/memory.current" ] || { echo ""; return; }
  awk '{printf "%.0f", $1/1048576}' "/sys/fs/cgroup$cg/memory.current"
}

while true; do
  # 引擎在位有三种不同情况，混在一起是坑:
  #   a) 可选引擎上有容器 → 引擎在位，正常巡检。
  #   b) 可选引擎上没有、Docker 上有 → 已回落，待命。
  #   c) 两边都没有 → 引擎故障，必须计为不健康，否则监控永远等下去、栈回不来。
  ha_on_kiri=$(env "DOCKER_HOST=$KIRI_SOCK" "$KIRI_DOCKER" ps --format '{{.Names}}' 2>/dev/null | grep -cx homeassistant)
  # 这里 unset DOCKER_HOST：脚本若在可选引擎上下文运行，普通 docker CLI 会去打 kiri socket 并失败。
  ha_on_docker=$(env -u DOCKER_HOST docker ps --filter name=^/homeassistant$ \
                 --format '{{.Names}}' 2>/dev/null | grep -cx homeassistant)

  if [ "$ha_on_kiri" -eq 0 ]; then
    if [ "$ha_on_docker" -gt 0 ]; then
      echo "$(ts) 引擎不在可选引擎上（已回落 Docker），监控待命" >> "$LOG"
      BAD=0
      sleep "$INTERVAL"
      continue
    fi
    unhealthy=" 引擎故障(可选引擎无容器+Docker无容器)"
  else
    unhealthy=""
    for c in homeassistant nodered matter-hub mosquitto; do
      st=$(env "DOCKER_HOST=$KIRI_SOCK" "$KIRI_DOCKER" inspect "$c" \
           --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' 2>/dev/null)
      [ "$st" = "healthy" ] || unhealthy="$unhealthy $c($st)"
    done
  fi

  eng=$(ps -eo rss,args --no-headers | grep -E '/usr/bin/kiri daemon' | grep -v grep \
        | awk '{s+=$1} END {printf "%.0f", s/1024}')
  har=$(container_mem_mb homeassistant)

  # free 输出标题受 locale 影响，按行号取值，不匹配 /^Mem:/。
  memline=$(free -m | sed -n '2p')
  swapline=$(free -m | sed -n '3p')
  avail=$(echo "$memline"  | awk '{print $7}')
  swap=$(echo "$swapline" | awk '{print $3}')

  if [ -z "$unhealthy" ]; then
    BAD=0
    echo "$(ts) OK 引擎=${eng}MB HA=${har}MB 剩avail=${avail}MB swap=${swap}MB" >> "$LOG"
  else
    BAD=$((BAD+1))
    echo "$(ts) BAD($BAD/$MAXBAD)$unhealthy 引擎=${eng}MB HA=${har}MB avail=${avail}MB swap=${swap}MB" >> "$LOG"
    if [ "$BAD" -ge "$MAXBAD" ]; then
      echo "$(ts) === 连续 $MAXBAD 次不健康，自动切回 Docker ===" >> "$LOG"
      # 引擎脚本位于栈目录；回落必须成功，所以两个候选位置都试一遍。
      engine=""
      for cand in "$STACK_DIR/bin/engine.sh" "$STACK_DIR/scripts/engine.sh"; do
        [ -x "$cand" ] && { engine="$cand"; break; }
      done
      if [ -z "$engine" ]; then
        echo "$(ts) === 找不到 engine.sh（试过 \$STACK_DIR/bin 与 \$STACK_DIR/scripts），无法自动回落 ===" >> "$LOG"
      else
        echo "$(ts) === 使用 $engine 切回 Docker ===" >> "$LOG"
        "$engine" docker >> "$LOG" 2>&1
      fi
      BAD=0
      sleep "$INTERVAL"
    fi
  fi
  sleep "$INTERVAL"
done
