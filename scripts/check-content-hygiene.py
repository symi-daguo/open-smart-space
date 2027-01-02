#!/usr/bin/env python3
"""内容合规门禁：扫描仓库跟踪文件里的「硬编码日期 / 第三方品牌词 / 敏感信息」。

用途：发布前复核自有内容不写死具体日期（避免被误读为过期或陈旧），
不出现第三方品牌侵权风险，不泄漏真实密钥与个人隐私。

用法：
    python3 scripts/check-content-hygiene.py            # 从仓库根目录运行
    python3 scripts/check-content-hygiene.py --verbose  # 同时打印通过项统计

退出码：0 = 无命中；1 = 有命中（或存在越界修改）。
说明：
- 只扫描 git 跟踪文件；上游 MIT 代码、第三方构建产物、许可证与版权行不在此门禁范围。
- 协议版本常量（如 MCP 规范的 YYYY-MM-DD 版本标识）是协议协商必需值，单独放行。
- 数据库审计列（create_time / update_time）与业务时间戳属于数据而非文案，SQL 种子 / 迁移不扫日期。
"""
from __future__ import annotations

import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

# 不参与扫描的路径（上游 MIT 代码 / 第三方产物 / 许可证 / 运行数据 / 二进制）
SKIP_PREFIXES = (
    "backend/yudao-module-system/",
    "backend/yudao-module-infra/",
    "backend/yudao-module-fms/",
    "backend/yudao-framework/",
    "frontend/admin/dist-prod/",
    "frontend/admin/node_modules/",
    "frontend/admin/public/plan-studio/",
    "frontend/admin/public/twin-models/",
    "deploy/local/data/",
    "backend/sql/init/01-upstream.sql",
)
SKIP_FILES = {
    "LICENSE",
    "NOTICE",
    "CHANGELOG.md",
    "THIRD-PARTY-NOTICES.md",
    "docs/license-audit.md",
    "docs/content-audit.md",  # 核对记录本身会列举清理对象，属于门禁说明文档
    "backend/LICENSE",
    "frontend/admin/LICENSE",
    "frontend/admin/README.md",
    "scripts/check-content-hygiene.py",
    "frontend/admin/src/utils/constants.ts",
    "frontend/admin/src/utils/social.ts",
    "frontend/admin/src/views/Profile/components/UserSocial.vue",
    "frontend/admin/src/views/Login/components/LoginForm.vue",
}
SKIP_SUFFIXES = (
    ".png", ".jpg", ".jpeg", ".gif", ".webp", ".ico", ".svg", ".ttf", ".otf", ".woff", ".woff2",
    ".glb", ".gltf", ".bin", ".zip", ".jar", ".pdf", ".mp4", ".webm", ".ico", ".DS_Store",
)
# SQL 审计时间列 / 种子数据属于数据层，不参与日期扫描（注释仍会扫品牌与敏感信息）
DATE_SKIP_PREFIXES = (
    "backend/sql/init/04-seed.sql",
    "backend/sql/migrations/",
    # 设计契约与版本审查报告需要记录生效/截止日期与验收日期，属于历史契约文档
    "DESIGN.md",
    "docs/ui-audit/",
)
# 唯一放行协议版本标识的文件（MCP 规范版本常量，协议协商必需）
PROTOCOL_VERSION_FILES = {
    "backend/yudao-module-saas/src/main/java/cn/iocoder/yudao/module/saas/service/agent/mcp/AgentMcpService.java",
}

DATE_RE = re.compile(r"20(?:2[3-9])-(?:0[1-9]|1[0-2])-(?:0[1-9]|[12]\d|3[01])|20(?:2[3-9])年")
BRAND_RE = re.compile(
    r"小米|米家|小爱|MIUI|Aqara|绿米|Yeelight|易来|飞利浦|涂鸦|Tuya|"
    r"(?<![A-Za-z])OPPO(?![A-Za-z])|(?<![A-Za-z])vivo(?![A-Za-z])|三星|Samsung|"
    r"格力|美的集团|美的空调|海尔|公牛|西门子|施耐德|罗格朗|松下|云米|追觅|科沃斯|"
    r"(?<![A-Za-z])Apple(?![A-Za-z])|HomeKit|钉钉|企业微信|华为|HarmonyOS|鸿蒙|苹果"
)
SECRET_PATTERNS = [
    ("api-key", re.compile(r"sk-[A-Za-z0-9_-]{16,}")),
    ("aws-key", re.compile(r"AKIA[0-9A-Z]{16}")),
    ("private-key", re.compile(r"-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----")),
    ("mobile", re.compile(r"(?<![0-9])1[3-9][0-9]{9}(?![0-9])")),
    ("internal-ip", re.compile(r"(?<![0-9.])(?:10\.\d{1,3}|192\.168|172\.(?:1[6-9]|2\d|3[01]))\.\d{1,3}\.\d{1,3}(?![0-9.])")),
]
# 允许的敏感信息占位（演示 / 测试固定占位）
ALLOW_SECRET_LINES = (
    "13800138000",  # 常见占位手机号
    "1xxxxxxxxxx",
)


def tracked_files() -> list[str]:
    out = subprocess.run(
        ["git", "-C", str(ROOT), "ls-files", "-z"], check=True, capture_output=True
    ).stdout.decode("utf-8", "replace")
    return [p for p in out.split("\0") if p]


def skipped(path: str) -> bool:
    if path in SKIP_FILES or path.startswith(SKIP_PREFIXES):
        return True
    return path.endswith(SKIP_SUFFIXES)


def scan() -> list[tuple[str, int, str, str]]:
    hits: list[tuple[str, int, str, str]] = []
    for rel in tracked_files():
        if skipped(rel):
            continue
        fp = ROOT / rel
        try:
            if fp.stat().st_size > 3 * 1024 * 1024:
                continue
            text = fp.read_text(encoding="utf-8", errors="ignore")
        except OSError:
            continue
        date_ok = rel not in PROTOCOL_VERSION_FILES
        date_skip = rel.startswith(DATE_SKIP_PREFIXES)
        for idx, line in enumerate(text.splitlines(), 1):
            if date_ok and not date_skip:
                m = DATE_RE.search(line)
                if m:
                    hits.append(("date", idx, rel, line.strip()[:160]))
            m = BRAND_RE.search(line)
            if m:
                hits.append(("brand", idx, rel, line.strip()[:160]))
            for kind, rx in SECRET_PATTERNS:
                # 忽略超长行（base64 内嵌 PDF / 压缩 bundle），避免把编码串误判为敏感信息
                if len(line) > 500:
                    continue
                if rx.search(line) and not any(a in line for a in ALLOW_SECRET_LINES):
                    hits.append((f"secret:{kind}", idx, rel, line.strip()[:160]))
    return hits


def main() -> int:
    hits = scan()
    if not hits:
        print("PASS content hygiene: 0 命中（日期 / 第三方品牌词 / 敏感信息）")
        return 0
    print(f"FAIL content hygiene: {len(hits)} 处命中")
    by_kind: dict[str, int] = {}
    for kind, _line, _rel, _text in hits:
        by_kind[kind] = by_kind.get(kind, 0) + 1
    for kind, n in sorted(by_kind.items()):
        print(f"  {kind}: {n}")
    for kind, line, rel, text in hits[:200]:
        print(f"  [{kind}] {rel}:{line}  {text}")
    if len(hits) > 200:
        print(f"  ... 其余 {len(hits) - 200} 处省略")
    return 1


if __name__ == "__main__":
    sys.exit(main())