#!/usr/bin/env bash
# fix-permissions.sh — 让 bind mount 数据目录可被各容器运行 uid 写入。
#
# 为什么需要:
# 本栈把宿主机目录 bind mount 进容器。容器以固定非 root uid 运行
# （mosquitto 1883、node-red 1000），无法写入属主为其他人的宿主机目录。
# 症状具有迷惑性——容器在一个明显存在的路径上报权限错误退出:
#
#   Error: EACCES: permission denied, lstat '/data/settings.js'
#   Error: Unable to open config file /mosquitto/config/mosquitto.conf.
#
# 第二个尤其误导：看起来像缺文件，实际是权限问题（在无 DAC_OVERRIDE 的
# 运行时上是致命的，见 TROUBLESHOOTING.md）。
#
# 用法:
#   ./fix-permissions.sh              # 修正所有已知目录
#   ./fix-permissions.sh mosquitto    # 只修正一个
set -euo pipefail

STACK_DIR="${STACK_DIR:-/opt/ha-stack}"
case "${1:-}" in
  -h|--help) sed -n '2,18p' "$0"; exit 0 ;;
esac
# 每个服务对应的 uid:gid。mosquitto 与 node-red 是非 root uid；
# HA 与 Matter Hub 以 root 运行，无需调整。
# 只改容器实际写入的目录；父目录保留安装者属主，因为安装者要继续从里面读明文密码文件。
declare -A OWNERS=(
  [mosquitto/config]="1883:1883"
  [mosquitto/data]="1883:1883"
  [mosquitto/log]="1883:1883"
  [nodered-data]="1000:1000"
)

fix_one() {
  local name=$1 owner=$2
  local dir="$STACK_DIR/$name"
  [ -d "$dir" ] || { echo "  跳过 $name（$dir 不存在）"; return 0; }
  local cur
  cur=$(stat -c '%u:%g' "$dir")
  if [ "$cur" = "$owner" ]; then
    echo "  $name 已是 $owner"
    return 0
  fi
  chown -R "$owner" "$dir" 2>/dev/null \
    && echo "  $name: $cur → $owner" \
    || { echo "  $name: 修改失败（需要 root）" >&2; return 1; }
}

if [ $# -gt 0 ]; then
  for name in "$@"; do
    [ -n "${OWNERS[$name]:-}" ] || { echo "未知服务: $name" >&2; exit 1; }
    fix_one "$name" "${OWNERS[$name]}"
  done
else
  for name in "${!OWNERS[@]}"; do
    fix_one "$name" "${OWNERS[$name]}"
  done
fi

echo
echo "完成。如果容器仍在报权限错误，确认 compose 里的 user: 与这里一致。"
