# 本地开发栈（Docker Compose）

用 4 个容器在本地跑通 Open Smart Space：PostgreSQL 18（pgvector）、Redis 8.2、后端（JDK 25）、nginx。
适合开发、联调与验收，**不要直接用于生产**（本地配置为低内存做了关 fsync / 关持久化等取舍）。

## 端口

| 服务 | 容器名 | 宿主地址 | 说明 |
|---|---|---|---|
| nginx | `oss-local-nginx` | `127.0.0.1:28081` | 管理端静态资源 + `/admin-api` 反向代理 + `/diagnosis/`、`/promo/` |
| 后端 | `oss-local-server` | `127.0.0.1:28080` | Spring Boot，健康检查走 TCP |
| PostgreSQL | `oss-local-postgres` | `127.0.0.1:25432` | 库 `saas` / 用户 `saas` |
| Redis | `oss-local-redis` | `127.0.0.1:26379` | 口令由 `up.sh` 随机生成 |

## 使用

```bash
# 构建产物（up.sh 启动前必须有）
cd backend && mvn -B -DskipTests -Dmaven.test.skip=true package && cd ..
cd frontend/admin && pnpm install && pnpm build:prod && cd ../..
cd frontend/apps/diagnosis && pnpm install && pnpm build && cd ../../..

cd deploy/local
bash up.sh        # 生成 .env.local、初始化数据库、启动四服务
bash verify.sh    # 只读验收：容器 / 资源 / 日志 / HTTP / 登录 / 品牌 / 库表一致
```

停止（保留数据卷）：

```bash
docker compose -f deploy/local/compose.local.yml --env-file deploy/local/.env.local stop
```

再次启动直接 `bash up.sh`，卷与口令复用，不会重复初始化数据库。

日志：本地验收默认只打 INFO，`system` / `infra` 的 Mapper SQL DEBUG 已在 `config/application-local.yaml` 关闭，避免一次页面加载刷几十行；排查 SQL 时把这两行临时改回 `debug`。容器日志由 Docker `local` 驱动限制为 10MB × 2，不会撑满磁盘。

## 数据库初始化

`backend/sql/init/` 四个文件按顺序导入：

1. `01-upstream.sql`：上游 ruoyi-vue-pro 基线表与系统数据
2. `02-quartz.sql`：Quartz 表
3. `03-schema.sql`：业务表结构（157 张表）
4. `04-seed.sql`：本项目的菜单、角色、租户、中性默认品牌与 1.0.7/1.0.8 基础主数据种子（含演示管理员 `admin / admin123`、演示售后类型 107151、联动规则 107161/107162、合同演示模板 107001 与演示印章 107201、11 张大屏默认卡片、IoT 中性演示数据）

`backend/sql/migrations/` 下的增量迁移每次启动都会用 `psql -v ON_ERROR_STOP=1` 整文件重放，脚本自身幂等；1.0.7 迁移补齐孤儿菜单父级与超管授权、文件存储主配置（DB 存储 + `@class` 多态 JSON）、合同模板与内置 PDF 底稿 / 演示印章、售后解决方式、FMS 序列 / 账套 / 凭证字 / 标准科目、IoT 中性演示数据（虚拟网关实例 + 严重级告警规则）；1.0.8 迁移新增 `pur_order.received_qty` 并回填、演示售后类型 107151 与联动规则 107161（启用）/107162（关闭）、合同演示模板更名与中文水印 PDF 底稿（148316B）、演示印章更名、11 张大屏默认卡片（107301~107311）、大屏菜单 900336/900337 与按钮权限 902702 的角色授权；全部语句带 `WHERE NOT EXISTS`、条件 UPDATE 或 `ON CONFLICT DO NOTHING` 守卫，可安全重复重放。

`up.sh` 结束前会执行 `python3 scripts/verify-schema.py` 校验 DO 与库表一致。

## 禁止复制到生产

- `fsync=off`、`synchronous_commit=off`、`archive_mode=off`、Redis 不持久化：仅本地。
- 生产请参考 `docs/deployment.md`，使用独立密钥、HTTPS、定期备份，并修改默认管理员口令。
