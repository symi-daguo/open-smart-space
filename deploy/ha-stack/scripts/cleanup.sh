#!/usr/bin/env bash
# cleanup.sh — 清理本栈的容器与运行时数据（仅限本 compose 项目）。
#
#   ./cleanup.sh                # 交互式确认后停止容器并删除数据目录（保留备份）
#   ./cleanup.sh --yes          # 不交互确认
#   ./cleanup.sh --include-backup  # 连同 backup/ 下的归档一起删除
#   ./cleanup.sh --dry-run      # 只打印将执行的动作，不改动任何东西
#
# 范围约束:
#   - 只操作 compose 项目 ha-stack 的容器；不停止、不删除其他容器与卷。
#   - 默认保留 $STACK_DIR/backup/ 下的归档；归档含密钥，单独妥善保管。
#   - 不会删除 .env（除非手工处理）；删除数据目录前请确认已备份。
set -euo pipefail

STACK_DIR="${STACK_DIR:-/opt/ha-stack}"
ASSUME_YES=0
INCLUDE_BACKUP=0
DRY_RUN=0

while [ $# -gt 0 ]; do
  case "$1" in
    --yes|-y)        ASSUME_YES=1 ;;
    --include-backup) INCLUDE_BACKUP=1 ;;
    --dry-run)       DRY_RUN=1 ;;
    -h|--help)       sed -n '2,16p' "$0"; exit 0 ;;
    *) echo "未知参数: $1" >&2; exit 1 ;;
  esac
  shift
done

say() { printf '\n\033[1m==> %s\033[0m\n' "$*"; }
warn() { printf '\033[33m警告: %s\033[0m\n' "$*"; }

run() {
  if [ "$DRY_RUN" = "1" ]; then
    echo "  [dry-run] $*"
  else
    "$@"
  fi
}

if [ ! -f "$STACK_DIR/docker-compose.yml" ]; then
  echo "错误: 找不到 $STACK_DIR/docker-compose.yml（STACK_DIR=$STACK_DIR）" >&2
  exit 1
fi

DATA_DIRS=(ha-config matter-hub-data nodered-data mosquitto/config mosquitto/data mosquitto/log)

say "清理范围（仅本 compose 项目 ha-stack）"
echo "  compose 文件: $STACK_DIR/docker-compose.yml"
echo "  数据目录:"
for d in "${DATA_DIRS[@]}"; do
  [ -d "$STACK_DIR/$d" ] && echo "    - $STACK_DIR/$d"
done
if [ "$INCLUDE_BACKUP" = "1" ]; then
  warn "将连同 $STACK_DIR/backup/ 归档一起删除"
else
  echo "  备份目录: $STACK_DIR/backup/（保留）"
fi

if [ "$ASSUME_YES" != "1" ]; then
  if [ "$DRY_RUN" = "1" ]; then
    :
  else
    read -r -p "  确认停止本栈并删除上述数据目录？[y/N] " a
    [ "${a,,}" = "y" ] || { echo "已取消。"; exit 0; }
  fi
fi

say "停止本栈容器"
( cd "$STACK_DIR" && run docker compose down --remove-orphans )

say "删除运行时数据目录"
for d in "${DATA_DIRS[@]}"; do
  if [ -d "$STACK_DIR/$d" ]; then
    run rm -rf "$STACK_DIR/$d"
  fi
done

if [ "$INCLUDE_BACKUP" = "1" ]; then
  if [ -d "$STACK_DIR/backup" ]; then
    run rm -rf "$STACK_DIR/backup"
  fi
fi

say "完成"
if [ "$DRY_RUN" = "1" ]; then
  echo "  dry-run 未做任何改动。"
else
  echo "  容器与运行时数据已清理。.env 保留在 $STACK_DIR/.env（含凭据，按需手工删除）。"
fi
