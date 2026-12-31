# 架构说明

## 总览

Open Smart Space 采用前后端分离 + 单库多租户（PostgreSQL `tenant_id`）架构：

```
浏览器（管理后台 / 客户演示页 / 诊断 H5 / 大屏）
        │  HTTPS
        ▼
      nginx ── 静态资源（Vue 3 管理端 + 独立 H5 应用）
        │  /admin-api 反向代理
        ▼
  Spring Boot 4（JDK 25，端口 48080）
    ├── yudao-framework          公共框架（Web / Security / MyBatis / Redis / 多租户 / 数据权限 / Excel / 定时任务）
    ├── yudao-module-system      用户 / 角色 / 菜单 / 租户 / 字典 / 日志
    ├── yudao-module-infra       文件 / 代码生成 / 定时任务 / 配置
    ├── yudao-module-saas        ★ 自研业务域（见下）
    └── yudao-module-fms         财务（凭证 / 账簿 / 报表 / 结账）
        │
        ├── PostgreSQL 18 + pgvector（业务库，多租户）
        ├── Redis 8.2（缓存 / 令牌 / Redisson）
        ├── MCP 服务端（POST /admin-api/saas/agent/mcp，无会话 JSON-RPC）
        └── 外部集成：Home Assistant（设备控制）、对象存储、可选大模型 API、frp
```

## 自研业务域（`backend/yudao-module-saas`）

| 子域 | 包前缀 | 说明 |
|---|---|---|
| 客户 | `customer` | 客户档案、客户池、预约、渠道、自定义字段、客户全景聚合（`CustomerOverviewService`） |
| 产品 | `product` | 产品库、价格等级、图片、点位图标、3D 模型资产、Excel 导入 |
| 方案 | `plan` | 方案、户型、房间、墙体、门窗、点位、报价、分享、交付册、PPTX/PDF 导出 |
| 合同 | `contract` | 合同模板、签署、印章 |
| 项目 | `project` | 项目、任务、巡检、签到、文档、验收（验收通过时触发板块联动钩子） |
| 库存 / 采购 | `stock`、`purchase` | 批次、出入库、盘点、序列号、供应商、采购单 |
| 售后 | `aftersale` | 工单、类型、解决方式、成本结算 |
| 设备 IoT | `iot` | HA 实例、设备、场景、告警、空间、3D 空间包（导入 / 绑定 / 变换 / 场景绑定与激活 / 导出）、frp、授权、大屏配置 |
| 知识库 | `kb` | 文档解析、切片、向量化、检索问答 |
| Agent / MCP | `agent` | API Key、策略、工具、审计、对话、网关；`agent/mcp` 提供无状态 MCP 服务端（JSON-RPC 2.0，协议版本自动协商：最新无状态协议 + 旧版 `initialize` 双代兼容，版本列表见 `server/discover`），`gateway/handler/*Tool` 为 61 个工具执行器（含全板块指南 `workspace.guide`）；`AgentAccessOverviewService` 汇总三层授权现状 |
| 教务 / 活动（可选） | `edu`、`scoring`、`verify`、`mkt` | 课程、班级、报名、排课、考勤、评分、核销、抽奖；对应 `edu` 板块默认关闭并排在侧栏底部，可在板块管理开启 |
| 财务（项目侧） | `finance` | 财务科目、凭证、收支（与 `fms` 财务模块配合） |
| 白标 | `brand` | 品牌名、Logo、主题色、主题包、知识库开关 |
| 平台支付 | `pay` | 微信支付 v3 自实现（`saas_pay_order`） |
| 板块治理 | `framework/module`、`service/system`、`service/linkage` | 板块注册表、租户级开关、接口门禁与 Agent 工具下架；板块联动规则（`LinkageRuleRegistry` / `LinkageRuleService` / `LinkageService` 钩子 + `LinkageTicketCreator` 独立事务建单） |

## 前端结构

- `frontend/admin`：管理后台。上游 `yudao-ui-admin-vue3` 源码 + 自研页面 `src/views/saas/**`
  + 静态单页 `public/{plan-studio,plan-deck,plan-show,plan-view,immersive,score,game,draw}`。
- 3D 数字孪生：`src/views/saas/plan/twin/`（Vue 3 + Three.js 0.187 动态加载，TwinManifest 0.2.0 契约，自动由户型数据生成并可导出/导入 GLB 模型；家居/办公双风格自动布置、办公风顶部机电与按需懒加载的 CC0 办公家具套件、内置两层总部办公示例；接入 `views/saas/plan/viewer/index.vue`（支持 `embed=twin` 极简嵌入与同源快照消息桥）；HTML 交互 PPT 由 `views/saas/plan/share/{PlanReader,DeckTwinSlide}.vue` 实现并融合交付册与每层 3D 实景；对接 HA 的真实方案/验收分享控制走方案点位或公开分享控制接口并持久化 `plan_item.local_state`，只读分享/内置示例本地模拟；固定 PPTX 导出支持可选 3D 快照（`POST /saas/plan/share/public/{token}/pptx`），详见 `docs/3d-digital-twin.md`）。
- 板块开关：`framework/module/ModuleRegistry` 是唯一清单；前端 `src/utils/moduleFilter.ts` 在生成路由前按租户开关过滤，后端 `ModuleSwitchFilter` 对关闭板块返回 404，MCP 工具目录同步下架，三层一致。
- Agent / MCP：`AgentMcpController` 只做 HTTP 入口与协议头处理，`AgentMcpService` 负责 `server/discover` / `initialize` / `tools/list` / `tools/call` 与错误码，`AgentGatewayService.executeWithKey` 复用同一套鉴权、限流、板块门禁与审计；MCP 不建立会话，也不复制业务逻辑。详见 `docs/agent-mcp.md`。
- `frontend/packages/theme`：默认品牌与主题色定义（`brand.ts`，默认值中性占位，可被后端 `brand_config` 覆盖）。
- `frontend/apps/diagnosis`：能力诊断 H5（Vue 3 + Vite，`base=/diagnosis/`）。
- `frontend/apps/promo`：宣传落地页（纯静态）。

## 数据与初始化

- 库表：`backend/sql/init/03-schema.sql` 定义 181 条业务表 DDL；上游基线 49 张见 `01-upstream.sql`、Quartz 11 张见 `02-quartz.sql`（全库合计 241 张（1.0.25 新增 `crm_qa_archive`，并在 `crm_reception` 增 `project_id`、`crm_agent_chat_session` 增 `customer_id`/`project_id`/`dept_id`）、含 1.0.12 新增的 `plan_share_activity` / `ai_usage_record` / `saas_idempotency_record` / `ai_capability_config`；1.0.13 在 `plan_room` / `plan_item` / `plan_main` / `prd_product` 上补 7 个专业分析列，无新表；1.0.14 新增 `iot_space_package` / `iot_space_object_binding` / `iot_space_object_transform` / `iot_space_scene_binding` 四张 3D 空间包表：对象绑定 / 变换覆盖 / 场景绑定；1.0.18 新增 `prd_series` / `prd_product_spec` / `prd_product_bundle_item` / `prd_price_change_log` 四张产品中心表，并在 `prd_product` 增 `series_id` / `pinyin` / `pinyin_abbr` 三列；1.0.19 新增 `crm_reception` / `crm_requirement` / `crm_reception_transcript` 三张智能接待与客户旅程表；1.0.20 新增 `crm_reception_review` / `sal_commission_rule` / `sal_commission_settlement` / `sal_commission_item` / `fin_ocr_record` 五张接待复盘 / 提成 / OCR 表；1.0.21 新增 `prj_delivery_check`；1.0.22 新增 `mkt_campaign`；1.0.23 无新表；v1.1.0 为纯管理后台 UI 与只读查询增强，v1.1.1 为数据权限与权限体验补丁，v1.1.2 为数据权限加固与开源合规补丁，均无新表、无新迁移；v1.1.8 为 `crm_requirement` 增加可空 `plan_id` 与局部索引并将 `plan_main.description` 扩为 `text`，v1.2.0 为 `plan_main` 增加可空 `ai_ext_plan_id` / `ai_cover_url` / `ai_synced_at`，两者均为纯列迁移、无新表，全库仍为 241 张表）。
- 方案设计专业分析：`frontend/admin/src/views/saas/plan/designer/analysis/` 为纯函数内核（照度 / WiFi / 回路），经 `worker.ts` 在浏览器 Web Worker 计算；结果元数据落 `plan_main.analysis_json`，点位 / 房间级覆盖落 `plan_item.params_json` / `plan_room.room_type`，产品默认落 `prd_product` 四字段；PDF 报告由 `PlanAnalysisPdfService`（PDFBox + NotoSansSC）生成。
- 增量迁移：`backend/sql/migrations/*.sql` 必须幂等，`deploy/local/up.sh` 每次启动按文件名顺序执行；新装与升级走同一份脚本。
- 种子：`04-seed.sql` 写入启用的菜单（库内 833 条）、角色、默认租户与中性品牌配置。
- 一致性：`scripts/verify-schema.py` 扫描 `@TableName` 与 `@TableField`，对比库表缺失列与租户忽略表登记。
- 联动事务：板块联动钩子在主流程（验收确认 / 告警落库）内只做判断与记录，实际建单放到 `LinkageTicketCreator` 的 `REQUIRES_NEW` 事务里；钩子吞掉所有异常，避免联动故障反向影响验收与告警。

## 设计约束

- 多租户：`yudao.tenant.enable=true`，框架按 `tenant_id` 过滤；无 `tenant_id` 的表需登记 `ignore-tables`。
- 数据范围（v1.1.2）：`DeptScopeUtils.resolveRawDeptScope` / `resolveRawScope` 统一解析角色 `data_scope`（ALL / DEPT_SUB / SELF）为部门子树或归属人范围；空部门 `dept_id IS NULL` 对非超管一律拒绝（余额 / 对账 / 解冻、客户 / 接待 / 方案 / 库存 / OCR / 采购 / 项目子记录 / 搜索同口径），未挂部门账号查询收束 `dept 0`、写入拒绝、工作台返回 `warning`；SELF 无归属人列安全返回空集；`DeptTreeServiceImpl` 读接口与内部展开绕开框架部门规则二次裁剪，按 `visibleDeptIds()` 手动裁剪，成员负荷按项目部门 + 成员部门双重收束；跨门店 / 空部门返回业务错误（如 `PROJECT_DEPT_FORBIDDEN = 1_100_005_012`）；逐域审计矩阵见 `docs/data-scope-audit.md`，空部门回填见 `scripts/backfill-empty-dept.sql`。
- 免登录边界：仅品牌配置、分享页、大屏公开接口、支付回调等显式白名单接口；其余接口必须登录。
- 上传/导出：文件字段走 `infra_file_config`；大文件上传默认限制 64MB/128MB。
- 性能：演示页 3D / 数字孪生渲染全部在客户端（three.js，按需渲染 + 质量档位 + 静态几何合并 + 资源释放；办公家具套件仅办公场景按需加载约 2.3 MB），服务端只提供数据与静态资源；静态资源由 nginx gzip。
- 安全（孪生）：导入的 GLB/TwinManifest 仅在浏览器本地解析并做 Schema 校验，不上传服务器、不执行脚本、不请求外部资源；办公家具套件为仓库内静态 CC0 资源，不访问第三方站点。
