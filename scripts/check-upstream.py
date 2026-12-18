#!/usr/bin/env python3
"""芋道上游同步检查（只读，不改代码）

本项目基于 ruoyi-vue-pro + yudao-ui-admin-vue3 二次开发，只构建
system / infra / saas / fms 四个业务模块。上游每周都有提交，但其中大部分是
我们不构建的模块（AI、商城、ERP、CRM…）。这个脚本回答三个问题：

  1. 我们记录的基线是不是最新正式版？
  2. 上游主干比基线多出哪些提交？
  3. 这些提交里，有多少动到了我们保留的模块（framework/system/infra/fms/server）？

用法（仓库根目录）：
    python3 scripts/check-upstream.py
    python3 scripts/check-upstream.py --strict   # 保留模块有新区间提交时退出码 1

依赖：优先用已登录的 gh CLI，其次走 GitHub 公开 REST（未登录 60 次/小时）。
"""
from __future__ import annotations

import json
import os
import shutil
import subprocess
import sys
import urllib.error
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BASELINE_FILE = os.path.join(ROOT, 'docs', 'upstream-baseline.json')

# 我们真正构建、需要跟进的目录。其余模块（ai/mall/erp/crm/bpm/pay/...）不构建，
# 上游改得再多也与本项目无关。
RETAINED_PREFIXES = (
    'yudao-framework/',
    'yudao-module-system/',
    'yudao-module-infra/',
    'yudao-module-fms/',
    'yudao-server/',
    'yudao-dependencies/',
    'pom.xml',
)


def find_gh() -> str | None:
    found = shutil.which('gh')
    if found:
        return found
    for candidate in ('/opt/homebrew/bin/gh', '/usr/local/bin/gh', '/usr/bin/gh'):
        if os.path.exists(candidate):
            return candidate
    return None


def gh_api(path: str):
    """优先 gh CLI（带登录态），失败回退到公开 REST。"""
    gh = find_gh()
    try:
        if not gh:
            raise FileNotFoundError('gh not found')
        out = subprocess.run(
            [gh, 'api', path],
            capture_output=True, text=True, timeout=60, check=True,
        )
        return json.loads(out.stdout)
    except (FileNotFoundError, subprocess.CalledProcessError, subprocess.TimeoutExpired):
        url = f'https://api.github.com/{path.lstrip("/")}'
        req = urllib.request.Request(url, headers={
            'Accept': 'application/vnd.github+json',
            'User-Agent': 'open-smart-space-upstream-check',
        })
        token = os.environ.get('GITHUB_TOKEN')
        if token:
            req.add_header('Authorization', f'Bearer {token}')
        try:
            with urllib.request.urlopen(req, timeout=120) as resp:
                raw = resp.read()
            return json.loads(raw)
        except urllib.error.HTTPError as exc:
            print(f'  GitHub API 失败：{exc.code} {url}', file=sys.stderr)
            return None
        except Exception as exc:  # 网络抖动 / 大响应分块读取失败
            print(f'  GitHub API 读取失败：{exc} {url}', file=sys.stderr)
            return None


def latest_release(repo: str):
    data = gh_api(f'repos/{repo}/releases/latest')
    if not data:
        return None
    return {'tag': data.get('tag_name'), 'publishedAt': (data.get('published_at') or '')[:10]}


def branch_head(repo: str, branch: str):
    data = gh_api(f'repos/{repo}/commits/{branch}')
    if not data:
        return None
    return {'sha': data.get('sha'), 'date': ((data.get('commit') or {}).get('committer') or {}).get('date', '')[:10]}


def compare(repo: str, base: str, head: str):
    data = gh_api(f'repos/{repo}/compare/{base}...{head}')
    if not data:
        return None
    return {
        'ahead': data.get('ahead_by', 0),
        'commits': data.get('commits', []),
        'files': [f.get('filename', '') for f in (data.get('files') or [])],
    }


def is_retained(path: str) -> bool:
    return any(path == p or path.startswith(p) for p in RETAINED_PREFIXES)


def check_backend(baseline: dict, strict: bool) -> int:
    repo = baseline['repo']
    print(f"[后端] 基线 {baseline['ref']} @ {baseline['commit'][:8]}（{baseline['releasedAt']} 发布）")
    release = latest_release(repo)
    if release:
        flag = '已是最新正式版' if release['tag'] == baseline['ref'] else '有更新正式版'
        print(f"       最新 release：{release['tag']}（{release['publishedAt']}）—— {flag}")
    head = branch_head(repo, baseline['branch'])
    if not head:
        print('       主干状态读取失败，跳过区间对比')
        return 0
    if head['sha'] == baseline['commit']:
        print('       主干与基线一致，无需同步')
        return 0
    print(f"       主干 {baseline['branch']} @ {head['sha'][:8]}（{head['date']}）")
    diff = compare(repo, baseline['commit'], head['sha'])
    if not diff:
        print('       区间对比失败')
        return 0
    retained = sorted({f for f in diff['files'] if is_retained(f)})
    print(f"       领先 {diff['ahead']} 个提交，改动 {len(diff['files'])} 个文件；"
          f"其中保留模块 {len(retained)} 个文件")
    if retained:
        for path in retained[:12]:
            print(f'         - {path}')
        if len(retained) > 12:
            print(f'         … 另 {len(retained) - 12} 个文件')
        print('       处理方式：按模块审阅后手工移植，不要整包覆盖 backend/sql/init 与 saas 模块')
        if strict:
            return 1
    else:
        print('       保留模块无变更，本次无需跟进')
    return 0


def check_frontend(baseline: dict) -> int:
    repo = baseline['repo']
    print(f"[前端] 基线 {baseline['ref']} @ {baseline['commit'][:8]}（{baseline['releasedAt']} 发布）")
    release = latest_release(repo)
    if release:
        flag = '已是最新正式版' if release['tag'] == baseline['ref'] else '有更新正式版'
        print(f"       最新 release：{release['tag']}（{release['publishedAt']}）—— {flag}")
    head = branch_head(repo, baseline['branch'])
    if head:
        if head['sha'] == baseline['commit']:
            print('       主干与基线一致，无需同步')
        else:
            print(f"       主干有新提交：{head['sha'][:8]}（{head['date']}），请对比 src/ 与 package.json")
    return 0


def main() -> int:
    strict = '--strict' in sys.argv[1:]
    with open(BASELINE_FILE, encoding='utf-8') as fp:
        baseline = json.load(fp)
    print('=' * 68)
    print('芋道上游同步检查（只读）')
    print('=' * 68)
    code = check_backend(baseline['backend'], strict)
    print('-' * 68)
    code |= check_frontend(baseline['frontend'])
    print('=' * 68)
    print('结论只是「有没有新东西」，是否合并要按 docs/upstream-sync.md 的流程人工审阅。')
    return code


if __name__ == '__main__':
    sys.exit(main())