#!/usr/bin/env python3
"""发布隐私与敏感信息门禁：扫描 git 跟踪文件中的真实个人信息、凭据、私有路径与图片元数据。

与 ``check-content-hygiene.py`` 分工：
- ``check-content-hygiene.py`` 关注硬编码日期 / 第三方品牌词；
- 本脚本关注隐私与凭据：手机号、身份证号、邮箱、私钥、Token/口令赋值、内网 IP、
  个人绝对路径，以及图片内嵌的 EXIF / GPS / 软件 / 文本元数据。

用法：
    python3 scripts/check-release-privacy.py             # 从仓库根目录运行
    python3 scripts/check-release-privacy.py --verbose   # 打印通过统计
    python3 scripts/check-release-privacy.py --root DIR   # 指定仓库根目录
    python3 scripts/check-release-privacy.py --help       # 帮助

退出码：
    0 = 无命中；1 = 有命中（或图片携带非必要元数据 / Git 元数据不合规）；2 = 运行环境错误。

Git 元数据门禁：
- 全部仓库分支 / 远程分支 / 标签可达提交的 author / committer email 必须命中允许名单
  （``*@users.noreply.github.com`` 或 ``noreply@github.com``），annotated tag tagger 同理；
  平台生成的 PR 临时合并 ref（``refs/pull/*`` / ``refs/remotes/pull/*``）不属于仓库历史，跳过，
  避免 GitHub 自动生成的合并提交（作者邮箱由平台生成）导致误报；
- 提交信息 / tag 信息中的邮箱同样必须命中该名单，避免合并提交或标签把个人邮箱带入公开历史；
- 可选 ``RELEASE_PRIVACY_EXTRA_TERMS``（逗号或换行分隔）用于发布前手工校验额外私密词，
  不把具体地域 / 地址词硬编码进仓库；命中只输出脱敏编号与路径行号。

判定口径（避免误报）：
- 只扫描 git 跟踪文件；上游 MIT 模块、第三方构建产物、运行数据、二进制依赖跳过。
- 示例占位值放行：``13800138000``、掩码 ``138****8000`` / ``138****0000``、
  ``*.example.com``、``127.0.0.1``、``CHANGE_ME``、``REPLACE_WITH_*``、``${ENV_VAR}`` 引用。
- 文档 / 脚本中说明性的模式字符串（如脱敏示例、规则说明）所在文件按白名单放行。
- 超长行（压缩 bundle / base64 内嵌文档）跳过凭据规则，避免把编码串误判为密钥。
- 图片元数据仅在 Pillow 可用时检查；不可用时打印跳过说明并视为通过（不阻断）。
"""
from __future__ import annotations

import argparse
import os
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

# 不参与扫描的路径前缀（上游 MIT 代码 / 第三方产物 / 运行数据）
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
# 白名单文件：许可证 / 第三方声明 / 核对记录本身 / 本脚本与既有门禁
SKIP_FILES = {
    "LICENSE",
    "NOTICE",
    "CHANGELOG.md",
    "THIRD-PARTY-NOTICES.md",
    "docs/license-audit.md",
    "docs/content-audit.md",
    "backend/LICENSE",
    "frontend/admin/LICENSE",
    "frontend/admin/README.md",
    "scripts/check-content-hygiene.py",
    "scripts/check-release-privacy.py",
    "frontend/admin/src/utils/constants.ts",
    "frontend/admin/src/utils/social.ts",
    "frontend/admin/src/views/Profile/components/UserSocial.vue",
    "frontend/admin/src/views/Login/components/LoginForm.vue",
}
SKIP_SUFFIXES = (
    ".png", ".jpg", ".jpeg", ".gif", ".webp", ".ico", ".svg", ".ttf", ".otf",
    ".woff", ".woff2", ".glb", ".gltf", ".bin", ".zip", ".jar", ".pdf",
    ".mp4", ".webm", ".DS_Store",
)
# 锁文件由包管理器生成，其中的长数字 / 哈希不属于手工编写内容
SKIP_FILE_NAMES = {"pnpm-lock.yaml", "package-lock.json", "yarn.lock"}

RASTER_SUFFIXES = (".png", ".jpg", ".jpeg", ".webp", ".bmp")

# 示例 / 掩码放行值（整行包含即视为占位，不判命中）
ALLOW_LINE_SUBSTRINGS = (
    "13800138000",        # 国内常见示例手机号
    "138****0000",
    "138****8000",
    "138****0001",
    "CHANGE_ME",
    "REPLACE_WITH",
    "example.com",
    "example.org",
    "1@email.com",
    "127.0.0.1",
    "localhost",
)

# 规则定义：名称 -> 正则
RULES: list[tuple[str, re.Pattern[str]]] = [
    (
        "mobile",
        re.compile(r"(?<![0-9])1[3-9][0-9]{9}(?![0-9])"),
    ),
    (
        "id-card",
        re.compile(r"(?<![0-9])\d{17}[0-9Xx](?![0-9])"),
    ),
    (
        "email",
        re.compile(r"[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}"),
    ),
    (
        "private-key",
        re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----"),
    ),
    (
        "secret-assignment",
        re.compile(
            r"(?i)(?:token|secret|password|api[_-]?key|appsecret|access[_-]?key)"
            r"\s*[:=]\s*[\"']([^\"'\s(){}]{8,})[\"']"
        ),
    ),
    (
        "internal-ip",
        re.compile(
            r"(?<![0-9.])(?:10\.\d{1,3}|192\.168|172\.(?:1[6-9]|2\d|3[01]))"
            r"\.\d{1,3}\.\d{1,3}(?![0-9.])"
        ),
    ),
    (
        "abs-path",
        re.compile(
            r"(?:^|[\s\"'(])(/home/[^\s\"'`)]+|/" + "Us" + r"ers/[^\s\"'`)]+|/root/[^\s\"'`)]+)"
        ),
    ),
]

# 身份证规则额外放行的示例值（业务类型号 / 上游示例，按精确字符串匹配）
ALLOW_IDCARD_EXACT = {
    "920000000000000001",
}

# 私钥 / 口令赋值规则中允许的占位形态（整行包含即放行）
ALLOW_SECRET_PLACEHOLDERS = ("${", "env.", "getenv", "CHANGE_ME", "REPLACE_WITH", "placeholder", "TOKEN_PLACEHOLDER")
# 口令规则中属于 UI 文案 / 常量名的取值（不是凭据字面量）
ALLOW_SECRET_VALUES = {"password", "secret", "token", "passwords", "TOKEN_PLACEHOLDER"}

# Git 元数据门禁允许的邮箱形态（公开 noreply 身份；拒绝任何个人邮箱）
ALLOWED_GIT_EMAIL_SUFFIXES = ("@users.noreply.github.com",)
ALLOWED_GIT_EMAIL_EXACT = {"noreply@github.com"}

# 公共地理基础数据：包含标准行政区划 / 城市名，不是个人信息或业务地址示例。
# 额外私密词扫描不把这些公开数据集当泄露（其余文件均要求 0 命中）。
PUBLIC_GEO_DATA_FILES = {
    "backend/yudao-framework/yudao-spring-boot-starter-biz-ip/src/main/resources/area.csv",
    "frontend/admin/public/plan-studio/index.html",
    "frontend/admin/src/assets/map/json/china.json",
}


def tracked_files(root: Path) -> list[str]:
    out = subprocess.run(
        ["git", "-C", str(root), "ls-files", "-z"],
        check=True, capture_output=True,
    ).stdout.decode("utf-8", "replace")
    return [p for p in out.split("\0") if p]


def skipped(rel: str) -> bool:
    if rel in SKIP_FILES or rel.split("/")[-1] in SKIP_FILE_NAMES:
        return True
    if rel.startswith(SKIP_PREFIXES):
        return True
    return rel.endswith(SKIP_SUFFIXES)


def line_allowed(rule: str, line: str, match: re.Match[str] | None = None) -> bool:
    if any(a in line for a in ALLOW_LINE_SUBSTRINGS):
        return True
    if rule == "id-card":
        for token in re.findall(r"\d{17}[\dXx]", line):
            if token in ALLOW_IDCARD_EXACT:
                return True
    if rule in ("secret-assignment", "private-key"):
        if any(p in line for p in ALLOW_SECRET_PLACEHOLDERS):
            return True
        if rule == "secret-assignment" and match is not None:
            value = match.group(1) if match.lastindex else ""
            if value.lower() in ALLOW_SECRET_VALUES:
                return True
    return False


def scan_text(root: Path, files: list[str]) -> list[tuple[str, int, str, str]]:
    hits: list[tuple[str, int, str, str]] = []
    for rel in files:
        if skipped(rel):
            continue
        fp = root / rel
        try:
            if fp.stat().st_size > 3 * 1024 * 1024:
                continue
            text = fp.read_text(encoding="utf-8", errors="ignore")
        except OSError:
            continue
        for idx, line in enumerate(text.splitlines(), 1):
            if len(line) > 500:
                continue
            for kind, rx in RULES:
                m = rx.search(line)
                if not m:
                    continue
                if line_allowed(kind, line, m):
                    continue
                hits.append((kind, idx, rel, line.strip()[:160]))
    return hits


def scan_image_metadata(root: Path, files: list[str]) -> tuple[list[str], str]:
    """检查栅格图片是否携带 EXIF / GPS / 软件 / 文本元数据。返回 (问题清单, 状态说明)。"""
    try:
        from PIL import Image  # type: ignore
    except ImportError:
        return [], "Pillow 不可用，图片元数据检查已跳过（不阻断）"

    issues: list[str] = []
    for rel in files:
        if not rel.lower().endswith(RASTER_SUFFIXES):
            continue
        if rel.startswith(SKIP_PREFIXES):
            continue
        fp = root / rel
        try:
            im = Image.open(fp)
        except Exception:
            continue
        exif = im.getexif()
        if exif:
            tags = {str(k): str(v)[:40] for k, v in exif.items()}
            issues.append(f"{rel}: EXIF {tags}")
        # GPS IFD 1 为 GPS 信息
        gps = exif.get_ifd(0x8825) if exif else {}
        if gps:
            issues.append(f"{rel}: GPS { {str(k): str(v)[:40] for k, v in gps.items()} }")
        info_keys = [k for k in im.info if k.lower() in ("software", "artist", "description",
                                                           "copyright", "comment", "title", "author")]
        for k in info_keys:
            issues.append(f"{rel}: 文本元数据 {k}={str(im.info[k])[:60]}")
    return issues, "Pillow 可用，已检查全部栅格图片"


def git_output(root: Path, args: list[str]) -> str:
    proc = subprocess.run(["git", "-C", str(root), *args], capture_output=True, text=True)
    if proc.returncode != 0:
        raise RuntimeError(f"git {' '.join(args)} failed: {proc.stderr.strip()[:200]}")
    return proc.stdout


def email_allowed(email: str) -> bool:
    e = email.strip().lower()
    if not e:
        return False
    if e in ALLOWED_GIT_EMAIL_EXACT:
        return True
    return any(e.endswith(suffix) for suffix in ALLOWED_GIT_EMAIL_SUFFIXES)


def split_extra_terms(raw: str) -> list[str]:
    terms: list[str] = []
    for token in re.split(r"[,\n]", raw or ""):
        t = token.strip()
        if t and t not in terms:
            terms.append(t)
    return terms


EMAIL_RX = re.compile(r"[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}")
TAGGER_RX = re.compile(r"^tagger\s+.+?<([^>]*)>\s+\d+\s+[+-]\d{4}$", re.M)


def repository_commit_shas(root: Path) -> list[str]:
    """返回全部仓库分支 / 远程分支 / 标签可达的提交（排除平台 PR 临时合并 ref）。"""
    refs = git_output(
        root,
        ["for-each-ref", "--format=%(refname) %(objectname)", "refs/heads", "refs/remotes", "refs/tags"],
    ).splitlines()
    objects: list[str] = []
    for ref in refs:
        parts = ref.split(" ", 1)
        if len(parts) != 2:
            continue
        name, obj = parts
        if name.startswith("refs/pull/") or name.startswith("refs/remotes/pull/"):
            continue
        objects.append(obj)
    if not objects:
        return []
    proc = subprocess.run(
        ["git", "-C", str(root), "rev-list", "--stdin"],
        input="\n".join(objects) + "\n",
        capture_output=True,
        text=True,
    )
    if proc.returncode != 0:
        raise RuntimeError(f"git rev-list failed: {proc.stderr.strip()[:200]}")
    return sorted(set(proc.stdout.split()))


def scan_git_metadata(root: Path) -> tuple[list[str], int, int]:
    """检查仓库分支 / 标签可达提交与 annotated tag 的 author/committer/tagger 邮箱及消息邮箱。"""
    issues: list[str] = []
    commits = 0
    tags = 0
    commit_shas = repository_commit_shas(root)
    out = (
        git_output(
            root,
            ["log", "--no-walk=unsorted", "--format=%H%x00%an%x00%ae%x00%cn%x00%ce%x00%B%x1e", *commit_shas],
        )
        if commit_shas
        else ""
    )
    for rec in out.split("\x1e"):
        rec = rec.strip("\n")
        if not rec:
            continue
        parts = rec.split("\x00")
        if len(parts) < 6:
            continue
        sha, _an, ae, _cn, ce, msg = parts[:6]
        commits += 1
        for role, email in (("author", ae), ("committer", ce)):
            if not email_allowed(email):
                issues.append(f"commit {sha[:12]} {role} email 不在 noreply 允许名单")
        for email in EMAIL_RX.findall(msg):
            if not email_allowed(email):
                issues.append(f"commit {sha[:12]} message 含非 noreply 邮箱")

    refs = git_output(
        root, ["for-each-ref", "--format=%(refname) %(objecttype) %(objectname)", "refs/tags"]
    ).splitlines()
    for line in refs:
        parts = line.split(" ")
        if len(parts) < 3 or parts[1] != "tag":
            continue
        ref, _typ, obj = parts
        tag_name = ref.removeprefix("refs/tags/")
        tags += 1
        body = git_output(root, ["cat-file", "-p", obj])
        for m in TAGGER_RX.finditer(body):
            if not email_allowed(m.group(1)):
                issues.append(f"tag {tag_name} tagger email 不在 noreply 允许名单")
        msg = body.split("\n\n", 1)[1] if "\n\n" in body else ""
        for email in EMAIL_RX.findall(msg):
            if not email_allowed(email):
                issues.append(f"tag {tag_name} message 含非 noreply 邮箱")
    return issues, commits, tags


def scan_extra_terms_current(root: Path, files: list[str], terms: list[str]) -> list[tuple[int, str, int]]:
    hits: list[tuple[int, str, int]] = []
    for rel in files:
        if rel in PUBLIC_GEO_DATA_FILES:
            continue
        fp = root / rel
        try:
            if fp.stat().st_size > 3 * 1024 * 1024:
                continue
            text = fp.read_text(encoding="utf-8", errors="ignore")
        except OSError:
            continue
        for idx, line in enumerate(text.splitlines(), 1):
            for i, term in enumerate(terms):
                if term in line:
                    hits.append((i, rel, idx))
    return hits


def scan_extra_terms_history(root: Path, terms: list[str]) -> list[tuple[int, str, str]]:
    commits = repository_commit_shas(root)
    if not commits:
        return []
    hits: list[tuple[int, str, str]] = []
    for i, term in enumerate(terms):
        proc = subprocess.run(
            ["git", "-C", str(root), "grep", "-l", "-I", "-F", "-e", term, *commits, "--"],
            capture_output=True, text=True,
        )
        if proc.returncode not in (0, 1):
            raise RuntimeError(f"git grep history failed: {proc.stderr.strip()[:200]}")
        for line in proc.stdout.splitlines():
            if ":" not in line:
                continue
            sha, path = line.split(":", 1)
            if path in PUBLIC_GEO_DATA_FILES:
                continue
            hits.append((i, path, sha[:12]))
    return hits


def main() -> int:
    parser = argparse.ArgumentParser(description="发布隐私与敏感信息门禁")
    parser.add_argument("--root", default=str(ROOT), help="仓库根目录（默认脚本上级目录）")
    parser.add_argument("--verbose", action="store_true", help="打印通过统计")
    args = parser.parse_args()

    root = Path(args.root).resolve()
    if not (root / ".git").exists():
        print(f"ERROR: {root} 不是 git 仓库", file=sys.stderr)
        return 2

    files = tracked_files(root)
    text_hits = scan_text(root, files)
    img_issues, img_note = scan_image_metadata(root, files)
    meta_issues, commit_count, tag_count = scan_git_metadata(root)
    extra_terms = split_extra_terms(os.environ.get("RELEASE_PRIVACY_EXTRA_TERMS", ""))
    extra_current = scan_extra_terms_current(root, files, extra_terms) if extra_terms else []
    extra_history = scan_extra_terms_history(root, extra_terms) if extra_terms else []

    if args.verbose:
        print(
            f"跟踪文件 {len(files)}；文本规则 {len(RULES)} 条；{img_note}；"
            f"Git 元数据 {commit_count} 提交 / {tag_count} annotated 标签；"
            f"额外私密词 {len(extra_terms)} 个"
        )

    if text_hits:
        print(f"FAIL privacy scan: {len(text_hits)} 处文本命中")
        by_kind: dict[str, int] = {}
        for kind, _line, _rel, _text in text_hits:
            by_kind[kind] = by_kind.get(kind, 0) + 1
        for kind, n in sorted(by_kind.items()):
            print(f"  {kind}: {n}")
        for kind, line, rel, text in text_hits[:200]:
            print(f"  [{kind}] {rel}:{line}  {text}")
        if len(text_hits) > 200:
            print(f"  ... 其余 {len(text_hits) - 200} 处省略")
    if img_issues:
        print(f"FAIL privacy scan: {len(img_issues)} 张图片携带非必要元数据")
        for issue in img_issues[:200]:
            print(f"  [image-meta] {issue}")

    if meta_issues:
        print(f"FAIL privacy scan: {len(meta_issues)} 处 Git 元数据不合规")
        for issue in meta_issues[:200]:
            print(f"  [git-meta] {issue}")
        if len(meta_issues) > 200:
            print(f"  ... 其余 {len(meta_issues) - 200} 处省略")
    if extra_current:
        print(f"FAIL privacy scan: 额外私密词在当前跟踪文件命中 {len(extra_current)} 处")
        for i, rel, line_no in extra_current[:200]:
            print(f"  [extra-term-#{i + 1}] {rel}:{line_no}")
    if extra_history:
        print(f"FAIL privacy scan: 额外私密词在历史树命中 {len(extra_history)} 处")
        for i, path, short_sha in extra_history[:200]:
            print(f"  [extra-term-#{i + 1}-history] {path} @ {short_sha}")
        if len(extra_history) > 200:
            print(f"  ... 其余 {len(extra_history) - 200} 处省略")

    if text_hits or img_issues or meta_issues or extra_current or extra_history:
        return 1

    extra_note = f"；额外私密词 {len(extra_terms)} 个当前/历史 0 命中" if extra_terms else ""
    print(
        f"PASS privacy scan: 0 文本命中，0 图片元数据问题，"
        f"{commit_count} 提交/{tag_count} 标签 Git 元数据合规（{img_note}）{extra_note}"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
