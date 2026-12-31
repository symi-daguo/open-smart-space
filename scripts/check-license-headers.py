#!/usr/bin/env python3
"""许可证头检查门禁（AGPL 头，B-2 / v1.2.0）。

扫描项目自有源码文件（.java / .vue / .ts），要求文件头部带 SPDX 与版权行：

  - Java / TS：顶部块注释
        /*
         * Copyright (c) 2026 安徽肆米智能科技有限公司
         * SPDX-License-Identifier: AGPL-3.0-only
         */

  - Vue SFC：文件最顶部 HTML 注释（必须在 <template> / <script> 之前）
        <!--
          Copyright (c) 2026 安徽肆米智能科技有限公司
          SPDX-License-Identifier: AGPL-3.0-only
        -->

扫描范围（递归；仅 git 已跟踪或未被 gitignore 排除的文件）：
  - backend/yudao-module-saas/
  - backend/yudao-server/
  - frontend/admin/src/views/saas/
  - frontend/admin/src/api/saas/
  - frontend/apps/diagnosis/src/

上游 MIT 代码（backend/yudao-framework、backend/yudao-module-system、
backend/yudao-module-infra、backend/yudao-module-fms、frontend/admin/src 下其它目录）
不在本门禁范围内，保持原样、不加头。

用法（仓库根目录）：
    python3 scripts/check-license-headers.py            # 检查模式：列出缺失文件，exit 1
    python3 scripts/check-license-headers.py --fix       # 幂等补齐缺失头部（已有 SPDX 的不重复添加）

纯标准库，无新增依赖。
"""
from __future__ import annotations

import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

# 自有源码目录（相对仓库根，递归）。结尾 "/" 用于前缀匹配。
SCOPE_PREFIXES = (
    "backend/yudao-module-saas/",
    "backend/yudao-server/",
    "frontend/admin/src/views/saas/",
    "frontend/admin/src/api/saas/",
    "frontend/apps/diagnosis/src/",
)
EXTENSIONS = (".java", ".vue", ".ts")

COMPANY = "安徽肆米智能科技有限公司"
SPDX_IDENTIFIER = "SPDX-License-Identifier: AGPL-3.0-only"
COPYRIGHT_LINE = f"Copyright (c) 2026 {COMPANY}"

JAVA_TS_HEADER = (
    "/*\n"
    f" * {COPYRIGHT_LINE}\n"
    f" * {SPDX_IDENTIFIER}\n"
    " */"
)
VUE_HEADER = (
    "<!--\n"
    f"  {COPYRIGHT_LINE}\n"
    f"  {SPDX_IDENTIFIER}\n"
    "-->"
)


def source_files() -> list[str]:
    """枚举范围内的源码文件：git 跟踪文件 ∪ 未被忽略的未跟踪文件。"""
    tracked = subprocess.run(
        ["git", "-C", str(ROOT), "ls-files", "-z"],
        check=True, capture_output=True,
    ).stdout.decode("utf-8", "replace")
    untracked = subprocess.run(
        ["git", "-C", str(ROOT), "ls-files", "--others", "--exclude-standard", "-z"],
        check=True, capture_output=True,
    ).stdout.decode("utf-8", "replace")

    files = {p for p in tracked.split("\0") if p}
    files |= {p for p in untracked.split("\0") if p}

    result = [
        p for p in sorted(files)
        if p.endswith(EXTENSIONS) and any(p.startswith(pre) for pre in SCOPE_PREFIXES)
    ]
    return result


def leading_comment(text: str) -> str | None:
    """返回文件最顶部（跳过 BOM / 前导空白）的首个注释块；无则返回 None。"""
    s = text.lstrip("\ufeff").lstrip()
    if s.startswith("/*"):
        end = s.find("*/")
        return s[:end + 2] if end != -1 else s
    if s.startswith("<!--"):
        end = s.find("-->")
        return s[:end + 3] if end != -1 else s
    return None


def has_header(text: str) -> bool:
    """头部首个注释块同时含 SPDX 标识与本公司版权行才算合规。"""
    comment = leading_comment(text)
    if comment is None:
        return False
    return SPDX_IDENTIFIER in comment and COPYRIGHT_LINE in comment


def already_has_spdx(text: str) -> bool:
    """幂等判断：顶部已有 SPDX 标识即视为已有头部，不重复添加。"""
    comment = leading_comment(text)
    return comment is not None and SPDX_IDENTIFIER in comment


def add_header(text: str, suffix: str) -> str:
    """在文件顶部补头部；保留 shebang（如有）在最前。"""
    header = VUE_HEADER if suffix == ".vue" else JAVA_TS_HEADER

    # 保留 shebang 行：脚本类文件的首行必须仍是解释器路径
    if text.startswith("#!"):
        newline = "\r\n" if "\r\n" in text.split("\n", 1)[0] else "\n"
        first, _, rest = text.partition(newline)
        return first + newline + header + "\n\n" + rest

    return header + "\n\n" + text


def main() -> int:
    args = sys.argv[1:]
    fix = "--fix" in args

    missing: list[str] = []
    fixed = 0
    skipped_spdx = 0

    for rel in source_files():
        fp = ROOT / rel
        text = fp.read_text(encoding="utf-8")
        if has_header(text):
            continue
        if already_has_spdx(text):
            # 已有 SPDX 头部（格式可能不同），按幂等约定不重复添加，也不计缺失
            skipped_spdx += 1
            continue
        if fix:
            fp.write_text(add_header(text, fp.suffix), encoding="utf-8")
            fixed += 1
        else:
            missing.append(rel)

    if fix:
        print(f"License header fix: 补齐 {fixed} 个文件；跳过已有 SPDX {skipped_spdx} 个。")
        return 0

    if not missing:
        print(f"PASS license headers: 0 缺失（自有源码全部带 AGPL-3.0-only 头部）。")
        return 0

    print(f"FAIL license headers: {len(missing)} 个文件缺少许可证头。")
    for rel in missing:
        print(f"  - {rel}")
    print("可运行 `python3 scripts/check-license-headers.py --fix` 幂等补齐。")
    return 1


if __name__ == "__main__":
    sys.exit(main())
