#!/usr/bin/env python3
"""库表与代码的一致性校验（只读，不改任何数据）

为什么需要这个脚本：前端点开板块就弹「服务器错误，请联系管理员」，绝大多数是
代码与库表对不上，而不是业务逻辑错。报错信息被全局异常处理器吞成一句「系统异常」，
从界面根本看不出是哪张表哪一列。这个脚本把这类问题在开页面之前就找出来。

三类判据：
  1. **DO 指向的表必须存在**；
  2. **DO 的每个字段（按 @TableField 或驼峰转下划线）必须在表里有一列**，
     @TableField(exist = false) 除外；
  3. **表里没有 tenant_id 列的，必须登记进 yudao.tenant.ignore-tables** ——
     TenantLineInnerInterceptor 是按表名决定要不要拼 `tenant_id = ?` 的，
     没这列又没登记，任何 select 都会 `column "tenant_id" does not exist`。

用法（仓库根目录）：
    python3 scripts/verify-schema.py

退出码：0 全部一致；1 有不一致；2 环境不可用（连不上库）。

依赖：本机 docker 里有运行中的 PostgreSQL 容器（默认 oss-local-postgres）。
"""
import os
import re
import subprocess
import sys

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DO_ROOT = os.path.join(REPO, 'backend/yudao-module-saas/src/main/java')
APP_YAML = os.path.join(REPO, 'backend/yudao-server/src/main/resources/application.yaml')
PG_CONTAINER = os.environ.get('PG_CONTAINER', 'oss-local-postgres')
PG_USER = os.environ.get('PG_USER', 'saas')
PG_DB = os.environ.get('PG_DB', 'saas')

FIELD_RX = re.compile(r'((?:@[\w.]+(?:\([^)]*\))?\s*)*)private\s+(?!static)[\w<>,\[\]\.\s]+?\s+(\w+)\s*;')


def snake(name: str) -> str:
    return re.sub(r'([A-Z])', lambda m: '_' + m.group(1).lower(), name).lstrip('_')


def psql(sql: str) -> str:
    r = subprocess.run(['docker', 'exec', PG_CONTAINER, 'psql', '-U', PG_USER, '-d', PG_DB,
                        '-t', '-A', '-F', '\t', '-c', sql], capture_output=True, text=True)
    if r.returncode != 0:
        print(f'连不上数据库（容器 {PG_CONTAINER}）：{r.stderr.strip()[:200]}', file=sys.stderr)
        sys.exit(2)
    return r.stdout


def load_schema():
    out = psql("select table_name, column_name from information_schema.columns "
               "where table_schema='public' order by table_name, ordinal_position;")
    schema = {}
    for line in out.splitlines():
        if '\t' not in line:
            continue
        t, c = line.split('\t', 1)
        schema.setdefault(t.strip(), set()).add(c.strip())
    return schema


def load_ignore_tables():
    """从内置 application.yaml 读 yudao.tenant.ignore-tables（最后一份含该键的文档生效）。

    有 PyYAML 就正规解析；没有就退化成逐行扫 —— 不能因为缺库就返回空集合，
    那会把所有「本来就该忽略」的表全报成缺陷，比不检查更误导。
    """
    try:
        import yaml
    except ImportError:
        yaml = None
    if os.environ.get('SCHEMA_NO_YAML') == '1':
        yaml = None  # 排障用：强制走兜底解析，确认两条路径结果一致

    if yaml is not None:
        with open(APP_YAML, encoding='utf-8') as f:
            for doc in yaml.safe_load_all(f):
                if isinstance(doc, dict) and isinstance(doc.get('yudao'), dict):
                    tenant = doc['yudao'].get('tenant') or {}
                    if 'ignore-tables' in tenant:
                        ignore = tenant['ignore-tables'] or []
                        if isinstance(ignore, list):
                            return {str(x) for x in ignore}
        return set()

    # 兜底：找 `ignore-tables:` 之后连续的 `- xxx` 行
    result, in_block = set(), False
    with open(APP_YAML, encoding='utf-8') as f:
        for line in f:
            if re.match(r'^\s{4}ignore-tables:\s*$', line):
                in_block = True
                continue
            if in_block:
                m = re.match(r'^\s{6}-\s*(\S+)', line)
                if m:
                    result.add(m.group(1))
                elif line.strip():
                    break
    return result


def main() -> int:
    schema = load_schema()
    ignore_tables = load_ignore_tables()
    problems = []
    do_count = 0

    for dirpath, _, files in os.walk(DO_ROOT):
        if '/dal/dataobject/' not in dirpath.replace('\\', '/'):
            continue
        for fn in files:
            if not fn.endswith('DO.java'):
                continue
            src = open(os.path.join(dirpath, fn), encoding='utf-8').read()
            m = re.search(r'@TableName\(\s*(?:value\s*=\s*)?"([a-z0-9_]+)"', src)
            if not m:
                continue
            table, do_count = m.group(1), do_count + 1

            if table not in schema:
                problems.append(('表不存在', table, '-', fn))
                continue

            # 判据 3：无 tenant_id 且没登记忽略 → select 必炸
            if 'tenant_id' not in schema[table] and table not in ignore_tables:
                problems.append(('缺tenant_id未忽略', table, 'tenant_id', fn))

            # 判据 2：字段 → 列
            for fm in FIELD_RX.finditer(src):
                ann, field = fm.group(1) or '', fm.group(2)
                if re.search(r'exist\s*=\s*false', ann) or field == 'serialVersionUID':
                    continue
                tf = re.search(r'@TableField\(\s*(?:value\s*=\s*)?"([a-z0-9_]+)"', ann)
                col = tf.group(1) if tf else snake(field)
                if col not in schema[table]:
                    problems.append(('缺列', table, col, fn))

    print(f'扫描 DO {do_count} 个，库表 {len(schema)} 张，忽略表 {len(ignore_tables)} 张')
    if not problems:
        print('PASS：DO 与库表完全一致，租户忽略表登记完整')
        return 0

    for kind, table, col, fn in problems:
        print(f'  [{kind}] {table}.{col}  ({fn})')
    print(f'\nFAIL：{len(problems)} 处不一致')
    return 1


if __name__ == '__main__':
    sys.exit(main())
