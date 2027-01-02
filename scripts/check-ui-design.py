#!/usr/bin/env python3
"""设计契约门禁：校验 DESIGN.md / tokens.css / 版本与展示页的关键一致性。

对应 DESIGN.md §13 工程质量与 §15 交付文档。只读检查，不修改文件。

用法：
    python3 scripts/check-ui-design.py
    python3 scripts/check-ui-design.py --verbose

退出码：0 = 全部通过；1 = 存在不符合项。
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
VERBOSE = "--verbose" in sys.argv

errors: list[str] = []
checks: list[str] = []


def ok(msg: str) -> None:
    checks.append(msg)


def fail(msg: str) -> None:
    errors.append(msg)


def read(rel: str) -> str:
    path = ROOT / rel
    if not path.is_file():
        fail(f"缺少文件：{rel}")
        return ""
    return path.read_text(encoding="utf-8")


def require(cond: bool, msg: str) -> None:
    if cond:
        ok(msg)
    else:
        fail(msg)


version = read("VERSION").strip()
require(bool(re.fullmatch(r"\d+\.\d+\.\d+", version)), f"VERSION 为语义化版本：{version or '<空>'}")

# ---------- DESIGN.md ----------
design = read("DESIGN.md")
require(bool(design), "存在根目录 DESIGN.md")
for heading in ("## 1. 设计原则", "## 2. 设计 Token", "## 4. 响应式与设备矩阵",
                "## 5. 组件规范", "## 7. 状态与数据", "## 9. 可访问性",
                "## 14. 审查与验收", "## 16. 例外登记", "## 17. 变更记录"):
    require(heading in design, f"DESIGN.md 含章节：{heading}")
require("tokens.css" in design, "DESIGN.md 声明 tokens.css 为 token 单一来源")
require("WCAG 2.2 AA" in design, "DESIGN.md 声明 WCAG 2.2 AA 可访问性基线")

# ---------- tokens.css ----------
tokens_rel = "frontend/admin/src/styles/tokens.css"
tokens = read(tokens_rel)
required_tokens = (
    "--color-bg", "--color-surface", "--color-surface-2", "--color-text",
    "--color-text-secondary", "--color-border", "--color-primary",
    "--color-primary-foreground", "--color-success", "--color-warning",
    "--color-danger", "--color-info", "--color-focus-ring",
    "--text-xs", "--text-base", "--text-2xl", "--font-sans", "--font-mono",
    "--space-1", "--space-4", "--space-8", "--radius-sm", "--radius-md",
    "--radius-full", "--shadow-1", "--shadow-2", "--duration-fast",
    "--ease-standard", "--z-base", "--z-modal", "--z-tooltip", "--touch-min",
)
missing_tokens = [t for t in required_tokens if f"{t}:" not in tokens]
require(not missing_tokens, f"tokens.css 含全部语义 token（缺失：{', '.join(missing_tokens) or '无'}）")

index_scss = read("frontend/admin/src/styles/index.scss")
require("@use './tokens.css';" in index_scss, "index.scss 引入 tokens.css")
require("symi-tokens.css" not in index_scss, "index.scss 不再引入旧 symi-tokens.css")
require(not (ROOT / "frontend/admin/src/styles/symi-tokens.css").exists(),
        "旧 symi-tokens.css 已移除（token 单一来源）")

# ---------- 版本一致性 ----------
readme = read("README.md")
changelog = read("CHANGELOG.md")
showcase = read("docs/showcase/index.html")
require(f"**版本 {version}**" in readme, f"README 当前版本为 {version}")
require(f"version-{version}-informational" in readme, f"README 版本徽章为 {version}")
require(bool(re.search(rf"^## {re.escape(version)} \(\d{{4}}-\d{{2}}-\d{{2}}\)", changelog, re.M)),
        f"CHANGELOG 含 {version} 条目")
require(f"v{version}" in showcase, f"展示页版本标记含 v{version}")
require("v1.2.5" not in showcase, "展示页不再残留上一版本号 v1.2.5")

# ---------- 后台首屏 index.html ----------
admin_html = read("frontend/admin/index.html")
require('<html lang="zh-CN">' in admin_html, "后台 index.html 文档语言为 zh-CN")
require('role="status"' in admin_html and 'aria-live="polite"' in admin_html,
        "后台首屏加载态有 role=status 与 aria-live")
require("prefers-reduced-motion: reduce" in admin_html, "后台首屏加载态尊重 reduced-motion")
require("#2d8cf0" not in admin_html and "#87bdff" not in admin_html,
        "后台首屏加载态不再使用旧硬编码蓝色")
require('name="theme-color" content="#2157ac"' in admin_html,
        "后台 theme-color 与品牌主色一致")

# ---------- 展示页无障碍与数据口径 ----------
require('<html lang="zh-CN">' in showcase, "展示页文档语言为 zh-CN")
require('class="skip"' in showcase, "展示页含跳到主内容链接")
require("prefers-reduced-motion:reduce" in showcase, "展示页尊重 reduced-motion")
require('aria-live="polite"' in showcase, "展示页复制反馈有 aria-live")
require('aria-modal="true"' in showcase and 'aria-labelledby="lbTitle"' in showcase,
        "展示页灯箱为语义化 dialog")
require('aria-orientation="vertical"' in showcase, "展示页 Tablist 声明方向")

# 展示页指标中的表数量与 README 最新版本段落一致
readme_tables = re.findall(r"全库\s*\*\*?(\d+)\*\*?\s*张表", readme[:6000])
showcase_tables = re.findall(r"<b>(\d+)</b><span>张数据表</span>", showcase)
if readme_tables and showcase_tables:
    require(readme_tables[0] == showcase_tables[0],
            f"展示页数据表口径 {showcase_tables[0]} 与 README 最新版本 {readme_tables[0]} 一致")
else:
    fail("无法从 README / 展示页解析数据表口径")

require("241 张表" not in showcase and "<b>241</b>" not in showcase,
        "展示页不再残留旧表数量 241")

# ---------- 输出 ----------
if VERBOSE:
    for line in checks:
        print(f"  [PASS] {line}")
if errors:
    print("FAIL: 设计契约门禁未通过：")
    for line in errors:
        print(f"  [FAIL] {line}")
    sys.exit(1)

print(f"PASS: 设计契约门禁通过（{len(checks)} 项；DESIGN.md / tokens.css / 版本 {version} / 展示页一致性）")
