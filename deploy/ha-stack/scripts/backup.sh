#!/usr/bin/env bash
# backup.sh — 把栈状态备份为带时间戳的归档。
#
#   ./backup.sh                 # 备份到 $STACK_DIR/backup/
#   ./backup.sh /mnt/nas/ha     # 备份到其他位置
#   ./backup.sh --keep 14       # 保留最近 14 份归档
#
# 备份内容:
#   ha-config/          Home Assistant 配置与实体注册表
#   matter-hub-data/    Matter 桥接状态（Bridge ID、PIN、配对码）
#   nodered-data/       Node-RED 流程与凭据
#   mosquitto/config/   Broker 配置与密码文件
#   docker-compose.yml  compose 文件
#   .env                配置（含 HA 令牌，妥善保管）
#
# 不备份:
#   nodered-data/node_modules （Node-RED 启动时重装）
#   mosquitto/data             （运行时持久化，可重建）
#
# 归档包含密钥，权限 600。
set -euo pipefail

STACK_DIR="${STACK_DIR:-/opt/ha-stack}"
DEST="${1:-$STACK_DIR/backup}"
KEEP="${KEEP:-7}"
if [ "${1:-}" = "--keep" ]; then KEEP="${2:-7}"; DEST="$STACK_DIR/backup"; fi

case "${1:-}" in
  --keep) ;;
  -h|--help) sed -n '2,22p' "$0"; exit 0 ;;
esac

mkdir -p "$DEST"
STAMP=$(date '+%Y%m%d-%H%M%S')
ARCHIVE="$DEST/ha-stack-$STAMP.tar.gz"

ITEMS=()
for item in ha-config matter-hub-data nodered-data mosquitto/config \
            docker-compose.yml .env; do
  [ -e "$STACK_DIR/$item" ] && ITEMS+=("$item")
done

if [ ${#ITEMS[@]} -eq 0 ]; then
  echo "错误: $STACK_DIR 下没有可备份的内容" >&2
  exit 1
fi

echo "==> 打包 ${#ITEMS[@]} 项到 $ARCHIVE"
tar czf "$ARCHIVE" -C "$STACK_DIR" "${ITEMS[@]}"
chmod 600 "$ARCHIVE"

SIZE=$(du -h "$ARCHIVE" | cut -f1)
echo "    完成: $ARCHIVE ($SIZE)"

# ── 清理旧归档 ────────────────────────────────────────────────────────────────
COUNT=$(find "$DEST" -maxdepth 1 -name 'ha-stack-*.tar.gz' -type f | wc -l)
if [ "$COUNT" -gt "$KEEP" ]; then
  echo "==> 清理旧备份（保留最近 $KEEP 份）"
  find "$DEST" -maxdepth 1 -name 'ha-stack-*.tar.gz' -type f -printf '%T@ %p\n' \
    | sort -rn | tail -n +$((KEEP+1)) | cut -d' ' -f2- \
    | while read -r old; do
        echo "    删除 $old"
        rm -f "$old"
      done
fi

echo
echo "恢复方法:"
echo "  cd $STACK_DIR && docker compose down"
echo "  tar xzf $ARCHIVE -C $STACK_DIR"
echo "  docker compose up -d"
