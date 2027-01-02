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

# ---------- Palette 单一来源与零裸色值 ----------
palette_ts = read("frontend/admin/src/styles/palette.ts")
palette_pairs = dict(re.findall(r"'([0-9a-f]{6,8})':\s*'(#[0-9a-f]{6,8})'", palette_ts))
token_pairs = dict(re.findall(r"--color-palette-([0-9a-f]{6,8}):\s*(#[0-9a-f]{6,8});", tokens))
require(len(palette_pairs) >= 400, f"palette.ts 登记历史颜色（{len(palette_pairs)} 个）")
require(palette_pairs == token_pairs,
        f"palette.ts 与 tokens.css 一一对应（palette {len(palette_pairs)} / tokens {len(token_pairs)}）")
require("--layout-content-max-width: 2080px" in tokens,
        "tokens.css 定义超宽屏内容最大宽度 --layout-content-max-width: 2080px")

hex_hits: list[str] = []
admin_src = ROOT / "frontend/admin/src"
for vue in sorted(admin_src.rglob("*.vue")):
    text = vue.read_text(encoding="utf-8", errors="ignore")
    for hit in re.findall(r"#[0-9a-fA-F]{3,8}\b", text):
        hex_hits.append(f"{vue.relative_to(ROOT)}:{hit}")
require(not hex_hits, f"src/**/*.vue 无裸 hex 颜色（命中 {len(hex_hits)}）")

missing_empty: list[str] = []
table_slots = 0
for vue in sorted(admin_src.rglob("*.vue")):
    text = vue.read_text(encoding="utf-8", errors="ignore")
    if re.search(r"<el-table(?![-\w])", text):
        if "TableEmptyState" not in text:
            missing_empty.append(str(vue.relative_to(ROOT)))
        table_slots += len(re.findall(r"<template #empty>", text))
require(not missing_empty,
        f"全部 el-table 页面注入 TableEmptyState 五态（空插槽 {table_slots} 个；未覆盖 {len(missing_empty)} 个）")

# ---------- 五态与响应式实现契约 ----------
for rel, needle, label in (
    ("frontend/admin/src/utils/uiFeedback.ts", "reportUiError", "全局 UI 反馈状态"),
    ("frontend/admin/src/components/AppFeedback/NetworkStatusBar.vue", "offline", "全局网络/错误状态条"),
    ("frontend/admin/src/components/AppFeedback/RouteErrorBoundary.vue", "onErrorCaptured", "路由渲染错误边界"),
    ("frontend/admin/src/components/TableEmptyState/index.vue", "forbidden", "表格五态组件"),
    ("frontend/admin/src/hooks/web/useMediaQuery.ts", "matchMedia", "响应式媒体查询 Hook"),
):
    body = read(rel)
    require(needle in body, f"存在{label}（{rel}）")

app_view = read("frontend/admin/src/layout/components/AppView.vue")
tool_header = read("frontend/admin/src/layout/components/ToolHeader.vue")
fms_switch = read("frontend/admin/src/views/fms/components/account-set/FmsAccountSetSwitch.vue")
require("variant=\"filter\"" in app_view and "useMediaQuery" in app_view,
        "FMS ≤1024px 在页面筛选行渲染账套选择器")
require("useMediaQuery" in tool_header and "variant" in fms_switch and "'filter'" in fms_switch,
        "FMS 账套选择器支持 header/filter 双形态")
require(".v-app-view__inner" in app_view and "max-width: var(--layout-content-max-width" in app_view,
        "AppView 内容区接入 2080px 最大宽居中")
axios_service = read("frontend/admin/src/config/axios/service.ts")
permission_ts = read("frontend/admin/src/permission.ts")
require("reportUiError" in axios_service and "timeout" in axios_service,
        "axios 服务上报 offline/timeout/forbidden/error 状态")
require("path: '/403'" in permission_ts and "from: to.fullPath" in permission_ts,
        "已注册模块缺权限路径重定向 /403")
require((ROOT / "docs/ui-audit/v1.2.7-five-state-matrix.md").is_file(),
        "存在全量路由五态覆盖矩阵 v1.2.7-five-state-matrix.md")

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
require(f'"version": "{version}"' in read("frontend/admin/package.json"),
        f"frontend/admin/package.json 版本为 {version}")
require(f'<revision>{version}</revision>' in read("backend/pom.xml"),
        f"backend/pom.xml revision 为 {version}")
require(f"server-version: {version}" in read("backend/yudao-server/src/main/resources/application.yaml"),
        f"application.yaml server-version 为 {version}")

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
require("#2157ac" in showcase and "--focus-ring-on-dark:#9bc0ff" in showcase,
        "展示页强调色统一品牌主色 #2157ac 且保留暗色区焦点环")
require(not re.search(r"#2f5bea|rgba\(47,91,234|#4f7dff", showcase),
        "展示页不再残留旧强调色 #2f5bea / #4f7dff")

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
