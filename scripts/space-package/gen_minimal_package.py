#!/usr/bin/env python3
"""生成一个最小可导入的 3D 空间包（Home Package 1.0）样例 ZIP。

用途：给客户自有 Agent / 实施人员一个可直接导入「设备管理 → 3D 空间」的参考包，
说明 manifest.json 的最小字段、zones[].bounds 墙体自动生成、checksums.sha256 格式，
以及导入后 package.get / workspace.guide 的 handoff 接管链路。

用法：
    python3 scripts/space-package/gen_minimal_package.py
    python3 scripts/space-package/gen_minimal_package.py --out /tmp/minimal-space-1.0.0.zip
    python3 scripts/space-package/gen_minimal_package.py --package-id living-demo --version 1.1.0 --title "示例：两居室"

说明：
- 默认输出「标记模式」最小包（不含 GLB 模型，assets.count = 0），导入后对象以轻量标记显示；
- 如需带模型：把模型放到 assets/models/*.glb 并在 manifest.objects[].asset_ref 写包内相对路径，
  同时把 stats.model_count / assets.count 改为实际模型数量，再重新计算 checksums.sha256；
- 导入动作在管理端「设备管理 → 3D 空间」完成（MCP 只负责导入后的检查、绑定、变换与场景接管）。
"""
from __future__ import annotations

import argparse
import hashlib
import json
import sys
import zipfile
from datetime import datetime, timezone
from pathlib import Path

FIXED_ZIP_TIME = (2000, 1, 1, 0, 0, 0)


def build_manifest(package_id: str, version: str, title: str, created_at: str) -> dict:
    zones = [
        {
            "zone_id": "living",
            "name": "客厅",
            "floor_id": "f1",
            "floor_name": "一层",
            "bounds": {"x0": 0.0, "z0": 0.0, "x1": 4.0, "z1": 3.2},
            "area_m2": 12.8,
        },
        {
            "zone_id": "bedroom",
            "name": "主卧",
            "floor_id": "f1",
            "floor_name": "一层",
            "bounds": {"x0": 4.0, "z0": 0.0, "x1": 7.2, "z1": 3.2},
            "area_m2": 10.2,
        },
    ]
    rooms = [
        {"room_id": "room_living", "name": "客厅", "zone_id": "living", "object_count": 2},
        {"room_id": "room_bedroom", "name": "主卧", "zone_id": "bedroom", "object_count": 1},
    ]
    objects = [
        {
            "object_id": "obj_living_main_light",
            "device_uid": "demo_living_light_01",
            "name": "客厅主灯",
            "zone_id": "living",
            "room": "客厅",
            "semantic_class": "light.light",
            "suggested_domains": ["light", "switch"],
            "capabilities": ["on_off", "brightness", "color_temp"],
            "anchor": {"x": 2.0, "y": 2.75, "z": 1.6},
            "rot_y_deg": 0,
        },
        {
            "object_id": "obj_living_curtain",
            "device_uid": "demo_living_curtain_01",
            "name": "客厅窗帘",
            "zone_id": "living",
            "room": "客厅",
            "semantic_class": "cover.curtain",
            "suggested_domains": ["cover"],
            "capabilities": ["open_close", "position"],
            "anchor": {"x": 3.9, "y": 1.6, "z": 1.6},
            "rot_y_deg": 90,
        },
        {
            "object_id": "obj_bedroom_main_light",
            "device_uid": "demo_bedroom_light_01",
            "name": "主卧主灯",
            "zone_id": "bedroom",
            "room": "主卧",
            "semantic_class": "light.light",
            "suggested_domains": ["light", "switch"],
            "capabilities": ["on_off", "brightness"],
            "anchor": {"x": 5.6, "y": 2.75, "z": 1.6},
            "rot_y_deg": 0,
        },
    ]
    scenes = [
        {
            "scene_key": "homecoming",
            "name": "回家",
            "desc": "客厅主灯 80%、主卧主灯关闭、客厅窗帘打开",
            "actions": [
                {"action": "set", "object_id": "obj_living_main_light", "params": {"on": True, "brightness": 80}},
                {"action": "set", "object_id": "obj_bedroom_main_light", "params": {"on": False}},
                {"action": "set", "object_id": "obj_living_curtain", "params": {"position": 100}},
            ],
        },
        {
            "scene_key": "sleep",
            "name": "晚安",
            "desc": "客厅主灯关闭、主卧主灯 20%、客厅窗帘关闭",
            "actions": [
                {"action": "set", "object_id": "obj_living_main_light", "params": {"on": False}},
                {"action": "set", "object_id": "obj_bedroom_main_light", "params": {"on": True, "brightness": 20}},
                {"action": "set", "object_id": "obj_living_curtain", "params": {"position": 0}},
            ],
        },
    ]
    return {
        "schema_version": "1.0",
        "package_id": package_id,
        "version": version,
        "kind": "generated",
        "title": title,
        "units": "meter",
        "coordinate_system": "three.js-y-up",
        "scale_mode": "real",
        "created_at": created_at,
        "stats": {
            "room_count": len(rooms),
            "zone_count": len(zones),
            "object_count": len(objects),
            "scene_count": len(scenes),
            "model_count": 0,
        },
        "rooms": rooms,
        "zones": zones,
        "objects": objects,
        "scenes": scenes,
        "assets": {"root": "assets/", "count": 0},
        "docs": {"agent_guide": "docs/AGENTS.md"},
    }


DOCS_AGENT_MD = """# 最小示例空间包 · 外部 Agent 接管说明

本包由 `scripts/space-package/gen_minimal_package.py` 生成，用于演示 Home Package 1.0 的最小结构与
「导入 → package.get 读 handoff → 绑定 → 变换 → 场景绑定 / 激活 → 导出」闭环。

- 3 个对象（2 个物理灯 + 1 个窗帘），2 个场景（回家 / 晚安），2 个带 `bounds` 的分区（客厅 / 主卧）。
- 未包含 GLB 模型（`assets.count = 0`），对象以轻量标记显示；导入后可先看 `package.get.shell.source = zone_bounds`。
- 外部 Agent 接入步骤见仓库 `AGENTS.md` §3 与 `docs/3d-space-package.md`，或直接以 MCP 调用 `workspace.guide`。
"""


def sha256_hex(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def build_zip(out_path: Path, package_id: str, version: str, title: str, created_at: str) -> Path:
    manifest = build_manifest(package_id, version, title, created_at)
    manifest_bytes = (json.dumps(manifest, ensure_ascii=False, indent=2, sort_keys=True) + "\n").encode("utf-8")
    docs_bytes = DOCS_AGENT_MD.encode("utf-8")

    files: dict[str, bytes] = {
        "manifest.json": manifest_bytes,
        "docs/AGENTS.md": docs_bytes,
    }
    checksum_lines = [
        f"{sha256_hex(files[rel])}  {rel}" for rel in sorted(files.keys())
    ]
    checksum_bytes = ("\n".join(checksum_lines) + "\n").encode("utf-8")
    files["checksums.sha256"] = checksum_bytes

    top_dir = f"{package_id}-{version}"
    out_path.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(out_path, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        for rel in sorted(files.keys()):
            info = zipfile.ZipInfo(filename=f"{top_dir}/{rel}", date_time=FIXED_ZIP_TIME)
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            zf.writestr(info, files[rel])
    return out_path


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="生成最小可导入 3D 空间包（Home Package 1.0）样例 ZIP")
    parser.add_argument("--out", default="minimal-space-1.0.0.zip", help="输出 ZIP 路径（默认当前目录）")
    parser.add_argument("--package-id", default="minimal-demo", help="package_id（^[a-z0-9][a-z0-9._-]*$）")
    parser.add_argument("--version", default="1.0.0", help="版本号（semver 风格）")
    parser.add_argument("--title", default="最小示例空间", help="包标题（≤128 字）")
    parser.add_argument(
        "--created-at",
        default="",
        help="created_at 时间戳（省略时使用当前 UTC 时间，保证每次生成内容不同但格式合法）",
    )
    args = parser.parse_args(argv)

    created_at = args.created_at or datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    out = build_zip(Path(args.out), args.package_id, args.version, args.title, created_at)
    print(f"已生成样例空间包：{out.resolve()}")
    print("导入方式：管理端「设备管理 → 3D 空间 → 导入空间包」选择该 ZIP；导入后用 MCP 调 package.get 读取 handoff。")
    return 0


if __name__ == "__main__":
    sys.exit(main())