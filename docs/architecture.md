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
| 设备 IoT | `iot` | HA 实例、设备、场景、告警、空间、frp、授权、大屏配置 |
| 知识库 | `kb` | 文档解析、切片、向量化、检索问答 |
| Agent / MCP | `agent` | API Key、策略、工具、审计、对话、网关；`agent/mcp` 提供无状态 MCP 服务端（JSON-RPC 2.0，兼容 2026-07-28 与 2025-11-25），`gateway/handler/*Tool` 为 37 个工具执行器；`AgentAccessOverviewService` 汇总三层授权现状 |
| 教务 / 活动 | `edu`、`scoring`、`verify`、`mkt` | 课程、班级、报名、排课、考勤、评分、核销、抽奖 |
| 财务（项目侧） | `finance` | 财务科目、凭证、收支（与 `fms` 财务模块配合） |
| 白标 | `brand` | 品牌名、Logo、主题色、主题包、知识库开关 |
| 平台支付 | `pay` | 微信支付 v3 自实现（`saas_pay_order`） |
| 板块治理 | `framework/module`、`service/system`、`service/linkage` | 板块注册表、租户级开关、接口门禁与 Agent 工具下架；板块联动规则（`LinkageRuleRegistry` / `LinkageRuleService` / `LinkageService` 钩子 + `LinkageTicketCreator` 独立事务建单） |

## 前端结构

- `frontend/admin`：管理后台。上游 `yudao-ui-admin-vue3` 源码 + 自研页面 `src/views/saas/**`
  + 静态单页 `public/{plan-studio,plan-deck,plan-show,plan-view,immersive,score,game,draw,doc-templates}`。
- 3D 数字孪生：`src/views/saas/plan/twin/`（Vue 3 + Three.js 0.187 动态加载，TwinManifest 0.2.0 契约，自动由户型数据生成并可导出/导入 GLB 模型；家居/办公双风格自动布置、办公风顶部机电与按需懒加载的 CC0 办公家具套件、内置两层总部办公示例；接入 `views/saas/plan/viewer/index.vue`（支持 `embed=twin` 极简嵌入与同源快照消息桥）；HTML 交互 PPT 由 `views/saas/plan/share/{PlanReader,DeckTwinSlide}.vue` 实现并融合交付册与每层 3D 实景；对接 HA 的真实方案/验收分享控制走方案点位或公开分享控制接口并持久化 `plan_item.local_state`，只读分享/内置示例本地模拟；固定 PPTX 导出支持可选 3D 快照（`POST /saas/plan/share/public/{token}/pptx`），详见 `docs/3d-digital-twin.md`）。
- 板块开关：`framework/module/ModuleRegistry` 是唯一清单；前端 `src/utils/moduleFilter.ts` 在生成路由前按租户开关过滤，后端 `ModuleSwitchFilter` 对关闭板块返回 404，MCP 工具目录同步下架，三层一致。
- Agent / MCP：`AgentMcpController` 只做 HTTP 入口与协议头处理，`AgentMcpService` 负责 `server/discover` / `initialize` / `tools/list` / `tools/call` 与错误码，`AgentGatewayService.executeWithKey` 复用同一套鉴权、限流、板块门禁与审计；MCP 不建立会话，也不复制业务逻辑。详见 `docs/agent-mcp.md`。
- `frontend/packages/theme`：默认品牌与主题色定义（`brand.ts`，默认值中性占位，可被后端 `brand_config` 覆盖）。
- `frontend/apps/diagnosis`：能力诊断 H5（Vue 3 + Vite，`base=/diagnosis/`）。
- `frontend/apps/promo`：宣传落地页（纯静态）。

## 数据与初始化

- 库表：`backend/sql/init/03-schema.sql` 定义 157 张业务表；上游基线 49 张见 `01-upstream.sql`、Quartz 11 张见 `02-quartz.sql`（全库合计 217 张）。
- 增量迁移：`backend/sql/migrations/*.sql` 必须幂等，`deploy/local/up.sh` 每次启动按文件名顺序执行；新装与升级走同一份脚本。
- 种子：`04-seed.sql` 写入启用的菜单（842 条）、角色、默认租户与中性品牌配置。
- 一致性：`scripts/verify-schema.py` 扫描 `@TableName` 与 `@TableField`，对比库表缺失列与租户忽略表登记。
- 联动事务：板块联动钩子在主流程（验收确认 / 告警落库）内只做判断与记录，实际建单放到 `LinkageTicketCreator` 的 `REQUIRES_NEW` 事务里；钩子吞掉所有异常，避免联动故障反向影响验收与告警。

## 设计约束

- 多租户：`yudao.tenant.enable=true`，框架按 `tenant_id` 过滤；无 `tenant_id` 的表需登记 `ignore-tables`。
- 免登录边界：仅品牌配置、分享页、大屏公开接口、支付回调等显式白名单接口；其余接口必须登录。
- 上传/导出：文件字段走 `infra_file_config`；大文件上传默认限制 64MB/128MB。
- 性能：演示页 3D / 数字孪生渲染全部在客户端（three.js，按需渲染 + 质量档位 + 静态几何合并 + 资源释放；办公家具套件仅办公场景按需加载约 2.3 MB），服务端只提供数据与静态资源；静态资源由 nginx gzip。
- 安全（孪生）：导入的 GLB/TwinManifest 仅在浏览器本地解析并做 Schema 校验，不上传服务器、不执行脚本、不请求外部资源；办公家具套件为仓库内静态 CC0 资源，不访问第三方站点。
