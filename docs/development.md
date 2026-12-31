# 开发指南

## 环境要求

- JDK 25（后端编译与运行）
- Node.js >= 26（`.nvmrc` 固定 26.13.0）、pnpm >= 12.18（`packageManager` 指定 12.18.0）
- Docker Desktop（本地 PostgreSQL 18 + Redis）
- Python 3（可选，用于 `scripts/verify-schema.py`）

## 常用命令

```bash
# 后端编译（跳过测试）
cd backend && mvn -B -DskipTests -Dmaven.test.skip=true package

# 只编译 saas 模块（更快）
cd backend && mvn -B -DskipTests -pl yudao-module-saas -am compile

# 前端管理端开发 / 生产构建
cd frontend/admin && pnpm install && pnpm dev        # 本地开发服务
cd frontend/admin && pnpm build:prod                 # 输出 dist-prod

# 诊断 H5
cd frontend/apps/diagnosis && pnpm install && pnpm build

# 库表一致性
python3 scripts/verify-schema.py --help 2>/dev/null || python3 scripts/verify-schema.py

# 本地验收
cd deploy/local && bash verify.sh
```

## 数据库变更

- 结构变更直接更新 `backend/sql/init/03-schema.sql`（开发库可用本地 PostgreSQL 导出的 schema 对齐）。
- 已发布版本的增量变更另写一份幂等脚本 `backend/sql/migrations/<版本>.sql`（如 `1.0.6.sql` 建 `saas_linkage_rule`：`CREATE TABLE IF NOT EXISTS` + `DO $$ ... pg_constraint` 兜底约束；`1.0.7.sql` 补菜单 / 文件存储 / 合同模板与底稿印章 / 售后解决方式 / FMS 序列与账套科目 / IoT 演示数据；`1.0.8.sql` 补 `pur_order.received_qty` 列、演示售后类型/联动规则、合同演示模板与带水印底稿、大屏默认卡片与 902702 按钮权限；`1.0.12.sql` 给 `plan_main` / `plan_floorplan` / `prj_project` / `prd_product` 增 `revision` 列并新建 `plan_share_activity` / `ai_usage_record` / `saas_idempotency_record` / `ai_capability_config` 四张表，均带 `to_regclass` 守卫；`1.0.13.sql` 给 `plan_room` 增 `room_type`、`plan_item` 增 `params_json`、`plan_main` 增 `analysis_json`、`prd_product` 增四个照明默认字段，均带 `to_regclass` + `ADD COLUMN IF NOT EXISTS` 守卫；`1.0.14.sql` 新建 `iot_space_package` / `iot_space_object_binding` / `iot_space_object_transform` / `iot_space_scene_binding` 四张 3D 空间包表（`CREATE TABLE IF NOT EXISTS` + 列级 `to_regclass` 守卫 + 菜单 `INSERT ... SELECT ... WHERE NOT EXISTS`）；`1.0.10.sql` 建 `plan_share_receipt`；`1.0.11.sql` 关闭既有租户教务板块并调整菜单排序；`1.0.18.sql` 建产品中心四表并补拼音列；`1.0.19.sql` 建接待三表；`1.0.20.sql` 建接待复盘 / 提成 / OCR 五表；`1.0.21.sql` 建 `prj_delivery_check`；`1.0.22.sql` 建 `mkt_campaign`（1.0.23 无新表）；`1.0.25.sql` 建 `crm_qa_archive` 并补接待 / 会话标签列；`1.1.8.sql` 补 `crm_requirement.plan_id` 与索引、扩 `plan_main.description`；`1.2.0.sql` 补 `plan_main.ai_ext_plan_id` / `ai_cover_url` / `ai_synced_at`；全部 `WHERE NOT EXISTS` / 条件判断 / `ON CONFLICT DO NOTHING` 守卫，整文件可反复重放），`deploy/local/up.sh` 每次启动按文件名顺序执行，新装与老库升级走同一份脚本。新增 PostgreSQL 序列（如 FMS 的 `fms_*_seq`）需同时写入 `03-schema.sql`（`CREATE SEQUENCE IF NOT EXISTS`）与对应迁移。
- 菜单 / 角色 / 默认品牌属于种子数据，维护在 `backend/sql/init/04-seed.sql`。
- 不要提交只适用于某一台服务器的临时修复 SQL 或个人账号数据。

## 代码规范

- 后端：分层 Controller → Service → Mapper/DO；包名沿用 `cn.iocoder.yudao.module.saas.*`（上游框架命名空间）。
- 前端：业务页在 `frontend/admin/src/views/saas/`；API 在 `src/api/saas/`；颜色与品牌变量走 `brand.css` 与 `brand_config`，不要硬编码品牌名。
- 提交前确认未新增任何品牌字面量、真实域名/IP、个人账号或密钥；图片/字体/图标需在 `NOTICE` 登记来源与许可。
- 不提交 `node_modules/`、`target/`、`dist*`、`.env.local`。
