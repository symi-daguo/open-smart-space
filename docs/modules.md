# 板块归属与许可审查

开源版对原内部版本的每个板块做了归属与许可核对，原则：**自研板块以 AGPL-3.0 发布并与明确 MIT 许可的上游组件融合（MIT 与 AGPL-3.0 兼容）；第三方授权不明、素材许可不完整或未启用的模块剥离/移除**。

## 已融合（保留）

| 板块 | 代码位置 | 归属 / 许可 |
|---|---|---|
| 客户管理 | `backend/.../saas/{controller,service}/customer`、`frontend/admin/src/views/saas/customer`、`.../reception`、`views/saas/reception` | 自研，AGPL-3.0（含客户全景跨模块聚合 `CustomerOverviewService` 与 `CustomerOverviewDrawer.vue`；智能接待工作台 / 需求确认单 / 接待转写 / 客户旅程） |
| 产品库 | `.../product`、`views/saas/product` | 自研，AGPL-3.0（含 3D 模型表 `prd_product_3d_model`；系列 / 规格 / 套餐 / 改价审计与拼音检索；拼音引擎使用 Apache-2.0 的 TinyPinyin） |
| 方案报价 / 设计器 / 3D 演示 / 数字孪生 / 客户展示页 / 交付册 | `.../plan`、`views/saas/plan`（含 `twin/` 数字孪生、`share/` 分享页与 HTML 交互 PPT）、`public/{plan-studio,plan-deck,plan-show,plan-view,immersive}` | 自研 AGPL-3.0；设计器 `plan-studio` 为第三方 MIT（保留 `LICENSE.txt`）；数字孪生仅使用既有 three.js 0.187（MIT）及自带 addons；办公风家具套件 `public/twin-models/office/` 为 3dassets.dev CC0-1.0 素材（保留 `LICENSE-CC0.txt` 与来源 manifest），其余家具/机电/贴图均为原创程序化生成 |
| 电子合同 | `.../contract`、`views/saas/contract` | 自研，AGPL-3.0（PDFBox Apache-2.0） |
| 项目管理 | `.../project`、`views/saas/project` | 自研，AGPL-3.0 |
| 库存管理 | `.../stock`、`views/saas/stock` | 自研，AGPL-3.0 |
| 采购管理 | `.../purchase`、`views/saas/purchase` | 自研，AGPL-3.0 |
| 数据统计 / 大屏 | `.../stats`、`.../screen`、`views/saas/{stats,screen}`、`public/{score,game,draw}` | 自研，AGPL-3.0 |
| 财务管理 | `backend/yudao-module-fms`、`views/fms`、`.../saas/finance` | 上游 MIT + 自研 AGPL-3.0 |
| 售后管理 | `.../aftersale`、`.../wanshifu`、`views/saas/aftersale` | 自研，AGPL-3.0（第三方物流 API 为普通 HTTP 对接） |
| 设备 IoT | `.../iot`、`views/saas/iot` | 自研，AGPL-3.0（对接 Home Assistant / frp） |
| 知识库 | `.../kb`、`views/saas/kb` | 自研，AGPL-3.0（Apache Tika / POI / pgvector） |
| Agent 授权 / MCP | `.../agent`（含 `service/agent/mcp`、`gateway/handler/*Tool`）、`views/saas/agent` | 自研，AGPL-3.0（MCP 协议为公开规范，无第三方 SDK） |
| 教务 / 评分 / 核销 / 抽奖 | `.../edu`、`.../scoring`、`.../verify`、`.../mkt`、`views/saas/edu` | 自研，AGPL-3.0 |
| 平台白标 | `.../brand`、`views/saas/brand`、`frontend/packages/theme` | 自研，AGPL-3.0 |
| 组织架构 / 板块管理 / 板块联动 | `.../system`（dept、linkage）、`framework/module`、`service/linkage`、`views/saas/{system,module}` | 自研，AGPL-3.0 |
| 能力诊断 H5 | `frontend/apps/diagnosis` | 自研，AGPL-3.0 |
| 宣传落地页 | `frontend/apps/promo` | 自研，AGPL-3.0 |
| 平台支付（自研） | `.../saas/.../pay`（`PayController` / `SaasPayOrder`） | 自研，AGPL-3.0（第三方支付 v3 协议自实现，无付费 SDK） |

## 1.0.23 知识库溯源与 Agent 全业务可写

| 模块 | 实现 | 验证 |
|---|---|---|
| 知识库检索 | 向量 + 关键词混合召回（`hybrid` 模式）；模式标签补充「混合检索」 | 单元测试 `KbSearchToolTest` / `KbToolWiringTest` 通过 |
| 引用溯源 | `kb.search` 返回 `docId` / `chunkIndex` / `citation` / `source` / `retrievalMode` | API/MCP 验证 citation 与块序号正确 |
| Agent 可写 | 新增 `product.create`、`project.create`、`project.delivery.save`、`customer.campaign.create`、`aftersale.ticket.create`，工具目录 57 个 | 5 个写工具 MCP 真实落库并回读通过 |
| 文档与合规 | 版本号统一 1.0.23；README / AGENTS / docs / CHANGELOG 同步；无新增表/依赖/品牌词 | `check-content-hygiene.py` PASS；`verify.sh` PASS |

## 1.0.22 获客与经营地图

| 模块 | 实现 | 验证 |
|---|---|---|
| 获客活动 | 新增 `mkt_campaign`；`/saas/customer/campaign/page|get|save|delete|operating-map`；客户管理下新增「获客活动」菜单 900350 | API 11 项通过；Chrome 6 项通过 |
| 经营地图 | 按门店/部门聚合客户数、项目数、获客活动数、累计线索数 | 经营地图接口与页面标签页通过 |
| PWA 展示 | `manifest.webmanifest`、Service Worker 基础离线壳、业务接口不缓存 | manifest 与 Service Worker 注册通过 |
| 文档与合规 | 版本号统一 1.0.22；README / AGENTS / docs / CHANGELOG 同步；无新增依赖与品牌词；内容门禁 PASS | `check-content-hygiene.py` PASS；`verify.sh` PASS |

## 1.0.21 项目交付清单

| 模块 | 实现 | 验证 |
|---|---|---|
| 项目交付清单 | 新增 `prj_delivery_check`；`/saas/project/delivery/page|get|stats|save|complete|delete`；四阶段默认检查项、逾期统计、验收结论与交付资料链接；项目管理下新增「交付清单」菜单 904200 | API 14 项通过；Chrome 5 项通过 |
| 文档与合规 | 版本号统一 1.0.21；README / AGENTS / docs / CHANGELOG 同步；无新增依赖与品牌词；内容门禁 PASS | `check-content-hygiene.py` PASS；`verify.sh` PASS |

## 1.0.20 接待复盘、销售提成与票据 OCR

| 模块 | 实现 | 验证 |
|---|---|---|
| 接待复盘 | 新增 `crm_reception_review`；`/saas/customer/reception/review/get|save|task/complete`；接待工作台抽屉新增复盘表单与完成跟进入口；删除接待级联清理 | API 6 项通过；Chrome 3 项通过 |
| 销售提成 | 新增 `sal_commission_rule` / `sal_commission_settlement` / `sal_commission_item`；规则 CRUD、按时间段预览已签合同（排除已结算）、生成结算单与明细、确认锁定、草稿删除；权限复用财务凭证权限 | API 9 项通过；Chrome 4 项通过 |
| 票据 OCR | 新增 `fin_ocr_record`；`/saas/finance/ocr/recognize|update|confirm|page|get`；读取 `ai_capability_config.ocr` 调用兼容接口，失败或未配置降级人工录入；确认后生成收支凭证并防重复入账 | API 7 项通过；Chrome 3 项通过 |
| AI 用量板块汇总 | `/saas/ai/usage/summary` 增加 `byModule`，按工具/场景前缀通过 `ModuleRegistry` 映射板块 | API 2 项通过 |
| 库表与前端 | `migrations/1.0.20.sql` 幂等：表数 233 → 238；新增菜单 905200「提成与票据」及角色 1/2 授权；管理端新增 `views/saas/finance/commissionOcr/index.vue` 三标签页 | 迁移连续两次 exit 0；`verify.sh` PASS；Chrome 无 JS 报错 |
| 文档与合规 | 版本号统一 1.0.20；README / AGENTS / docs / CHANGELOG 同步；无新增第三方依赖与品牌词；内容门禁 PASS | `check-content-hygiene.py` PASS |

## 1.0.19 智能接待与客户旅程

| 范围 | 变更 | 验证要点 |
| --- | --- | --- |
| 库表与迁移 | `migrations/1.0.19.sql` 幂等：新增 `crm_reception`（接待登记与状态 / 预算 / 户型 / 需求 / 下一步）、`crm_requirement`（需求确认单，单接待唯一）、`crm_reception_transcript`（原始转写 / 校对稿 / 摘要 / 失败原因）；`03-schema.sql` 同步；表数 230 → 233；客户管理下新增「接待工作台」菜单（复用客户管理权限与数据范围） | 迁移连续执行两次 exit 0；实际库 233 表；`verify.sh` schema 0 差异 |
| 后端接待与需求 | `ReceptionController` / `ReceptionService`：接待分页（关键词 / 状态 / 来源 / 客户 / 归属人 / 部门数据范围）、详情、创建、更新、删除并级联清理需求与转写；统计卡片；需求确认单按接待 upsert，确认时自动记录确认人与时间并推动接待进入跟进中；预算上下限校验 | API 33/33 PASS：创建 / 关键词与状态筛选 / 更新 / 预算非法拒绝 / 需求草稿→确认→撤销确认→幂等更新 / 需求预算校验 / 删除级联 |
| 转写与客户旅程 | 接待转写适配读取 `ai_capability_config` 的 `asr` 配置调用 OpenAI 兼容 `/audio/transcriptions`（录音 http/https、≤20MB、超时可配）；未提供地址、未配置 ASR 或上游失败时落 `status=2` 记录并返回原因，前端可手工录入校对；客户旅程聚合客户全景（方案 / 合同 / 项目 / 售后 / 设备）与接待 / 需求 / 转写按时间倒序输出 | 无地址与未配置 ASR 均降级为手工记录；校对后 `status=1` 并回显校对稿与摘要；客户旅程返回 23 个节点且时间倒序 |
| 前端接待工作台 | `views/saas/reception/index.vue`：统计卡片、筛选、列表、新增/编辑弹窗（关联客户自动带出姓名电话）；工作台抽屉内完成需求确认、转写提交与校对、客户旅程加载 | 管理端 `vite build --mode prod` exit 0；真实 Chrome 10/10 PASS：进入工作台、新增并关联客户、打开抽屉、确认需求、转写降级与校对、客户旅程、列表回显、0 pageerror / 0 console.error / 0 5xx |
| MCP 与文档 | 新增 5 个客户板块工具（`customer.reception.query/create/update`、`customer.requirement.save`、`customer.journey.query`），工具目录 47 → 52，同步聊天权限映射与输入 schema；未新增依赖与表 | 工具目录 52；MCP `server/discover` 版本 1.0.19；授权后 `tools/list` 含 5 个新工具；`customer.reception.query` 调用成功；`check-content-hygiene.py` PASS |

- 迁移脚本：`backend/sql/migrations/1.0.19.sql`（幂等）；新装路径 `backend/sql/init/03-schema.sql` 末尾同步。
- 已知边界：本地未配置 ASR 时仅走手工转写与校对，不伪造转写结果；客户旅程依赖客户全景，跨部门客户按「客户不存在」处理；接待删除采用软删并同步软删需求与转写记录。

## 1.0.18 产品中心与报价增强

| 范围 | 变更 | 验证要点 |
| --- | --- | --- |
| 库表与迁移 | `migrations/1.0.18.sql` 幂等：`prd_product` 增 `series_id / pinyin / pinyin_abbr` 与索引；新增 `prd_series`、`prd_product_spec`、`prd_product_bundle_item`、`prd_price_change_log`；`03-schema.sql` 同步；表数 226 → 230 | 迁移连续执行两次 exit 0；实际库 230 表、3 个新增列存在；`verify.sh` schema 0 差异 |
| 后端产品中心 | 系列 CRUD（父子环校验、同级同名、被占用不可删、`productCount / childCount`）；规格整表替换（≤100 条、去重、参数名校验）；套餐子项替换（≤100、禁止自引用 / 嵌套 / 重复，按 `市场价 × 数量 × 折扣率 / 100` 计算小计与合计价）；产品新建 / 更新 / 导入自动生成拼音；启动回填历史产品拼音（忽略租户上下文执行，幂等）；产品分页关键词覆盖名称 / 型号 / 条码 / 拼音全拼 / 首字母与系列筛选；列表轻量标签与详情明细按需下发 | API 23/23 PASS：系列创建 / 重名拒绝 / 子系列 / 环校验 / 列表计数；产品规格与拼音回填；拼音首字母与系列筛选；套餐小计 90 + 30 = 120 与自引用拒绝；系列占用不可删；批量改价范围必填、预览、合法行生效、非法行跳过、落库 180 / 100 与审计日志 |
| 批量改价与审计 | `POST /saas/product/bulk-price/preview` 只计算不落库，返回逐行原价 / 新价 / 是否可改 / 原因；`POST /saas/product/bulk-price/apply` 仅对合法行生效并写入 `prd_price_change_log`（批次号、字段、方式、原值 / 新值、备注）；改价字段 `marketPrice / minRetailPrice / levelBasePrice / costPrice`，方式 `fixed / percent / delta`；最多 2000 行，公共库只读跳过，无成本权限时过滤成本类审计字段；价格规则沿用最低零售价 ≤ 市场价、最低零售价 ≥ 成本价 | 预览可改 1 / 跳过 1 与原因；无筛选拒绝；提交后市场价 E=180、D 保持 100；审计记录含批次号、原值 200、新值 180；无成本权限过滤逻辑走统一权限判断 |
| 前端产品库 | 产品列表新增关键词（拼音）、系列筛选、套餐 / 规格标签、系列副标题；`ProductForm` 增系列下拉、规格行编辑、套餐开关与子项编辑（选品 / 数量 / 折扣 / 实时小计与合计）并在提交前校验；新增 `BulkPriceDialog`（范围继承当前筛选、改价字段与方式、备注、预览差异表、二次确认提交、批次结果与出错原因展示） | 管理端 `vite build --mode prod` exit 0；真实 Chrome 7/7 PASS：进入产品库、拼音首字母 `znkgmb` 命中智能开关面板、UI 新建含规格产品、批量改价预览可改 1 / 跳过 0 / 新价 180.00、二次确认后提示生效 1 个与批次号、关闭回读市场价 180.00、0 pageerror / 0 console.error / 0 5xx |
| 依赖与合规 | 新增后端依赖 TinyPinyin 2.0.3（Apache-2.0）作为 Hutool 拼音引擎；无新增数据库服务、无新增前端依赖；未复制任何第三方界面、素材或品牌 | `docs/license-audit.md` 增 v1.0.18 复核；`check-content-hygiene.py` PASS 0 命中；未新增品牌词与具体日期 |

- 迁移脚本：`backend/sql/migrations/1.0.18.sql`（幂等）；新装路径 `backend/sql/init/03-schema.sql` 末尾同步。
- 已知边界：批量改价按筛选条件最多处理 2000 条，超出需缩窄条件；历史产品拼音仅回填空值，不主动重置已有拼音；套餐改价不自动联动子项，按套餐自身市场价维护；列表页不返回规格 / 套餐明细以减少体积，详情与编辑时按需加载。

## 已剥离 / 移除

| 内容 | 原因 | 处理 |
|---|---|---|
| 表单中心（TDuck 表单引擎） | 第三方快照前端（无 LICENSE、无完整源码）、后端为定制 jar、镜像不在仓库，社区版/商业版均无法证明再分发权；前端产物含 TinyMCE（LGPL）等第三方组件 | 删除后端 `formcenter` 包、前端 `views/saas/form-center` / `api/saas/form-center` / `TduckShareRedirect.vue`、路由与免登录白名单、环境变量、数据库 `form_webhook_log` 表与相关 SQL、本地 `/form-center` iframe 菜单 |
| 小程序模板（`saas-uniapp`） | 第三方 sheep 模板（MIT 文件）但 37/38 个 `uni_modules` 无许可声明、含来源不明图标字体与表情素材，且依赖已移除的 mall/member/pay 模块 | 整体排除 |
| 商城 / 会员 / 支付上游模块（`yudao-module-mall`、`member`、`pay`、`trade`、`product`、`promotion`、`statistics`） | 未作为交付板块启用；与小程序模板配套；去掉可显著减少模块与依赖 | 从后端父 pom 与 `yudao-server` 依赖移除，对应表结构不进入初始化 SQL |
| 工作流 `bpm`、报表 `report`、AI `ai1-springai`、消息 `mp`、`erp` / `wms` / `pms` / `crm` / `hrm` / `mes` / `oa` / `im` | 未启用，仅占体积与增加依赖面 | 目录已移除，父 pom 不再构建 |
| 上游演示数据 / 示例账号 | 含上游品牌、示例手机号与演示租户 | 种子脚本清理：仅保留中性管理员 `admin` 与默认租户 |
| 第三方示例图片 / 表情包 / 旧域名校验文件 | 版权来源不明 | 删除或替换为自绘占位图（见 `NOTICE`） |
| 内部历史归档与截图 | 含真实业务数据与第三方产品图片 | 不进入本仓库 |

## 板块开关（1.0.4 起）

板块不再只是「菜单显不显示」，而是三层同时生效：

| 层 | 实现 | 关闭后的表现 |
| --- | --- | --- |
| 前端菜单/路由 | `src/utils/moduleFilter.ts` 在生成路由前过滤 | 左侧不出现；直接输入地址落入 404 |
| 后端接口 | `framework/module/ModuleSwitchFilter` | 该板块所有 `/admin-api` 接口返回 404 |
| Agent 工具 | `ModuleService#getDisabledCodes` + `ModuleRegistry#moduleOfTool` | `tools/list` 下架；已发出的 `tools/call` 返回 `isError=true`（1.0.5 起） |

- 唯一清单：`framework/module/ModuleRegistry`（编码、名称、路由、接口前缀、Agent 工具前缀、依赖、是否核心）。
- 持久化：`saas_module_setting`（按租户，只存与默认值不同的行），迁移脚本 `backend/sql/migrations/1.0.4.sql`。
- 核心板块：系统管理、基础设施、组织架构、平台设置 —— 统计口径、权限与白标都依赖它们，不可关闭。
- 依赖提示：关闭被其它板块依赖的模块时，界面会列出受影响板块；数据不删除，重新打开原样恢复。

### Agent 工具矩阵（1.1.8）

MCP 服务端把工具按板块归属，授权与开关取交集。完整协议、错误码与客户端配置见 [`agent-mcp.md`](agent-mcp.md)。

| 板块 | 工具数 | 代表工具 |
| --- | ---: | --- |
| 客户管理 | 13 | `customer.query` / `customer.create` / `customer.update` / `customer.reception.query` / `customer.reception.create` / `customer.reception.update` / `customer.requirement.save` / `customer.requirement.planDraft` / `customer.journey.query` / `customer.campaign.create` / `customer.context.query` / `customer.qa.archive` / `customer.qa.list` |
| 产品库 | 4 | `product.query` / `product.create` / `product.model.list` / `product.model.ingest` |
| 方案报价 | 13 | `plan.floorplan.query` / `plan.design.apply` / `plan.design.share` / `plan.share.receipt.list` / `plan.share.receipt.stats` |
| 电子合同 | 1 | `contract.query` |
| 项目管理 | 3 | `project.query` / `project.create` / `project.delivery.save` |
| 采购管理 | 1 | `purchase.order.query` |
| 库存管理 | 1 | `stock.query` |
| 设备管理 | 12 | `device.query` / `device.control` / `iot.instance.query` / `scene.query` / `scene.dispatch` / `package.list` / `package.get` / `binding.propose` / `binding.set` / `object.transform` / `scene.bind` / `scene.activate` |
| 安装维修 | 2 | `aftersale.ticket.query` / `aftersale.ticket.create` |
| 财务管理 | 1 | `finance.voucher` |
| 数据统计 | 1 | `stats.overview.query` |
| 品牌知识库 | 1 | `kb.search` |
| 教务管理 | 7 | `edu.course.query` / `scoring.result.query` / `verify.code.consume` |
| 通用（无板块归属） | 1 | `workspace.guide`（全板块指南，始终可用） |

合计 61 个工具（1.0.25 新增 `customer.context.query`、`customer.qa.archive`、`customer.qa.list`；1.1.8 新增 `customer.requirement.planDraft`）。核心板块（系统管理、基础设施、组织架构、平台设置）不暴露业务工具；`agent` 板块自身也不下放工具，避免通过模型修改授权绕过审计。

## 跨模块聚合与板块联动（1.0.6）

| 能力 | 入口 | 说明 |
| --- | --- | --- |
| 客户全景 | `GET /admin-api/saas/customer/overview?id=`（权限 `saas:customer:query`） | 5 张表各 1 次查询聚合方案 / 合同 / 项目 / 售后 / 设备；手机号脱敏；跨部门按「客户不存在」处理 |
| 联动规则配置 | `GET /admin-api/saas/module/linkage/list`（登录可读）、`PUT /admin-api/saas/module/linkage/update`（权限 `system:menu:update`） | 规则来自 `LinkageRuleRegistry`，默认全部关闭；开启必须选定启用中的售后类型；依赖板块关闭时不可开启也不触发 |
| 验收通过 → 回访工单 | `acceptance.followup`，依赖 `project` + `aftersale` | 验收确认通过且为通过态时触发，来源=项目转售后、一般紧急度 |
| 严重告警 → 售后工单 | `alert.aftersale`，依赖 `iot` + `aftersale` | 告警扫描落库 `level >= 3（严重）` 的设备事件时触发，来源=内部创建、紧急；警告 / 提醒不建单 |
| 工具授权总览 | `GET /admin-api/saas/agent/tool/access-overview`（权限 `saas:agent:tool:query`） | 只读聚合 61 个工具的板块开关 / 站内助手白名单 / API Key 授权 |

- 持久化：`saas_linkage_rule`（按租户存规则配置与最近触发记录），迁移脚本 `backend/sql/migrations/1.0.6.sql`（幂等，重复执行不报错）。
- 事务边界：联动建单在 `LinkageTicketCreator` 的 `REQUIRES_NEW` 独立事务中执行，失败只回滚联动自身、不影响验收 / 告警主流程，也不累计成功次数。
- 自动建单的售后工单与其他工单走同一套流转（待派单 → 派单 → 接收 → 服务中 → 已完成），备注写明触发规则与来源单号，可追溯到验收单 / 告警规则。

## 1.0.7 修复与基础主数据

| 范围 | 变更 | 验证要点 |
| --- | --- | --- |
| 板块过滤（P0） | `ModuleServiceImpl` 的 `loadSnapshot / updateModule / resetModules` 查询在 `TenantUtils.execute(tenantId, ...)` 内执行，兜底租户 `saas.module.default-tenant-id` 默认 1 | 公开方案分享 / token 控制 / PPTX 下载无 `tenant-id` 头返回 200 |
| 孤儿菜单 | 迁移补回 181 租户管理、193 文件管理、88 API 日志及其子菜单授权；`04-seed.sql` 清理块加「无子菜单」守卫 | 侧栏分组可见、4 个菜单路由可打开且非 404 |
| 文件存储 | `infra_file_config` id=1：DB 存储、`master=true`、`config` 带 `@class` 的 `DBFileClientConfig` | 上传、知识库入库、合同底稿/印章读取不 500 |
| 电子合同 | 模板 107001（4 个占位字段）+ 内置 PDF 底稿 + 印章 107201（随种子写入 `infra_file_content`） | 新建 → 生成 PDF → 下载 → 签署 → 验签通过 |
| 售后解决方式 | `crm_aftersale_solution` 107101~107103 | 完工 / 关单弹窗可选择 |
| FMS | 账套 107001 + 币种 / 参数 / OWNER 成员 / 凭证字 / 12 个标准科目；补 29 个 `fms_*_seq`；`YudaoSqlInjector` 注册 `SelectForUpdateMethod` | 科目可查、凭证可录 |
| IoT 演示与告警 | 中性演示客户 / 项目 / 空间 / 虚拟网关实例（`virtual://ha-demo`）/ 设备 / 严重级阈值规则；`DeviceServiceImpl.fetchStateSnapshot` 对虚拟实例回读本地 state 影子表 | 每 60 秒扫描产生 level=3 事件；开启 `alert.aftersale` 且配售后类型后自动建工单 |
| 采购 → 库存 | 采购入库同事务回写表头 `warehouse_id`（仅为空时）与明细 `received_qty`；状态条件闸门防重复入库 | 入库后表头/明细/库存/流水一致；重复入库被拒且不翻倍 |
| 项目子页与前端 | 雪花 ID 字符串透传；巡检项三态单选；联动 `typeId` 字符串；客户公司名搜索；演示册入口与 3D 快照预热；大屏空态与 `/screen/config` 静态路由；viewer 分享按钮常显 | Chrome E2E 37/37 |

- 迁移脚本：`backend/sql/migrations/1.0.7.sql`（24 条语句，全部 `WHERE NOT EXISTS` / 条件 UPDATE 守卫，可整文件重复重放）；`backend/sql/init/03-schema.sql` 末尾与 `04-seed.sql` 同步新装路径。
- 已知前置条件：知识库向量化需在「知识库设置」配置 embedding 服务（未配置时文档停在 status=4 并写 `error_msg`，上传本身不 500）；手工入库 `/saas/stock/in` 不回写采购单；客户池 keyword 暂未匹配公司名；`alert.aftersale` 规则默认仍为关闭，需在板块管理开启并选择售后类型。

## 1.0.13 方案设计专业增强

| 范围 | 变更 | 验证要点 |
| --- | --- | --- |
| 库表 | `migrations/1.0.13.sql` 幂等（`to_regclass` + `ADD COLUMN IF NOT EXISTS`）：`plan_room.room_type varchar(32)`、`plan_item.params_json jsonb`、`plan_main.analysis_json jsonb`、`prd_product.light_flux_lm integer` / `power_w numeric(10,2)` / `beam_angle_deg integer` / `color_temp_k integer`；`03-schema.sql` 4.10 节同步；表数仍 222 | 临时新库 + 升级三轮幂等、7 列类型正确、verify-schema 0 差异 |
| 计算内核 | `designer/analysis/`：`standards.ts`（GB 50034-2013 13 类场所与 ITU-R P.1238-12 衰减表 / 信道）、`geometry.ts`、`colorScale.ts`、`illuminance.ts`（0.75m 面 / 0.25m 网格 / 墙体门窗遮挡 / U0 / LPD）、`wifi.ts`（`20·log10(f) + N·log10(d) + Lf − 28`，N 不乘 10）、`circuits.ts`（80% 降额、类型隔离、房间分组、拆分 / 合并）、`adapters.ts`（点位分类与参数优先级）、`worker.ts` / `client.ts`（Web Worker + 同步兜底） | Vitest 59/59（illuminance 17 / wifi 15 / circuits 14 / adapters 13）；Chrome 合成 200㎡ 性能 / 确定性 / 内存 |
| 后端 | `designer/get` 下发 `analysis`、`roomType`、`params`、产品 `lightingDefaults`；`snapshot` 支持 `roomType` / `params` / `analysis`（null 保留、空串 / `{}` 清空、409 不落）；`POST /saas/plan/analysis/pdf`（`saas:plan:query`，PDFBox + NotoSansSC 嵌入，A4 分页，错误码 703 / 704 / 1100003000）；产品四照明字段 `ALWAYS` 更新 | API 40/40：字段读写 / 快照语义 / 冲突不落 / 错误码 / 401 / PDF 中文提取无乱码 |
| 设计器 UI | 工具栏分析 / 标注 / 快捷键 / 3D 剖切；分析面板三 Tab（照度、WiFi、自动回路）；画布尺寸标注层与热力叠加层；快捷键面板（`?` / `Esc`）；Inspector 照明参数 / WiFi 参数覆盖与恢复默认；RoomEditor 房间功能类型；添加 AP 挂靠产品库 `pointType=9`；回路卡片拆分 / 合并 / 模拟断电；界面导出 PDF；3D 剖切滑块 0.4–2.6m（默认 1.22m）；全部改动走撤销 / 重做与快照自动保存 | 真实 Chrome 54/54；界面导出 PDF 44,743 字节 2 页、关键词全命中、NotoSansSC 嵌入、无 U+FFFD / □ |

- 迁移脚本：`backend/sql/migrations/1.0.13.sql`（幂等）；新装路径 `backend/sql/init/03-schema.sql` 末尾 4.10 节。
- 已知边界：三项分析均为快速设计估算（UI 与 PDF 含免责声明），不作为施工图审查 / 验收依据；报告 PDF 字体为内置 NotoSansSC（默认 Thin 字重），分页未做超大表格压测。

## 1.0.17 3D 空间页待处理优先交互增强

| 范围 | 变更 | 验证要点 |
| --- | --- | --- |
| 3D 空间页对象列表 | 新增 `全部 / 待绑定 / 已绑定 / 虚拟灯组` 状态筛选胶囊与实时计数；虚拟灯组对象标签改为「虚拟灯组」不再标成未绑定；物理未绑定标签 warning 色；筛选可与房间/分区下拉叠加，空结果提供「清除筛选」 | 计数 96/88/1/7 与对象数一致；待绑定 88 项、已绑定 1 项、虚拟灯组 7 项筛选正确；叠加房间过滤 21 项；清除恢复 96 项 |
| handoff 汇总条 | 待绑定物理对象 > 0 时增加「查看待绑定对象」入口，点击切到对象页签并应用待绑定筛选 | 点击后待绑定胶囊 active 且列表 88 项 |
| 空态与上下文 | 无空间包时左侧包列表提供「导入 ZIP 开始」、视口提供「导入空间包 ZIP」+「查看 Agent 接管指南」；切换空间包清空旧包房间/分区/状态筛选 | 路由模拟空包下两个入口存在、指南可打开；切换包筛选复位 |
| 范围与兼容 | 纯前端改动；无接口/表/迁移/依赖变更；未引入移动端外壳、房型模板、主题切换或第三方素材 | 管理端 `vite build --mode prod` 通过；`verify.sh`、内容合规门禁 PASS；真实 Chrome 13/13 与 v1.0.15 回归 15/15 PASS |

## 1.0.14 3D 空间包与可选 HA 容器栈

| 范围 | 变更 | 验证要点 |
| --- | --- | --- |
| 库表 | `migrations/1.0.14.sql` 幂等（`CREATE TABLE IF NOT EXISTS` + `to_regclass` 守卫）：`iot_space_package`、`iot_space_object_binding`、`iot_space_object_transform`、`iot_space_scene_binding`；`03-schema.sql` 末尾同步；表数 222 → 226 | 临时新库 init 01–04 + migrations 三轮 exit=0、每轮 226 表；migrations 重放两轮 + `1.0.14.sql` 复跑两轮、主库复跑两次 exit=0；`verify-schema.py` DO 130 / 库表 226，0 差异；4 表与索引齐全 |
| 后端 | 空间包导入校验（ZIP 安全解压 / 整包与逐文件 SHA-256 / manifest 与 stats 对账 / 资产白名单）、资产下载、导出重打包、绑定提案 / 保存 / 解绑、变换覆盖、场景绑定 / 激活（原生 / 派生通道）；错误码 `SPACE_PACKAGE_*`（`1_100_054_000~015`）；虚拟实例拒绝执行，不伪造成功 | v1.0.14 新增 API 92/92 PASS（0 FAIL）：导入成功 / 幂等重导 / 版本冲突 / 异常 zip 18 项拒绝 / 401 / 403 / 跨租户不可见 / 资产下载头与穿越拒绝 / 绑定提案保存回读冲突解绑 / 变换保存回读 409 越界 / 场景绑定原生 + 派生激活（mock HA 请求断言）/ unmapped / 实例缺失不可达 / 虚拟实例拒绝 / 导出 zip 重导入 / 删除非空拒绝 |
| 3D 空间页面 | 包选择、完整模型 / 轻量标记模式、导入 / 导出、统计卡、Three 视口与对象拾取、选中面板位姿 / 缩放编辑、绑定提案 → 保存 → 解绑回显、场景列表 / 绑定 / 激活结果、异常 ZIP 中文诊断 | 真实 Chrome（channel chrome, headless:false）新增 46/46 PASS；0 pageerror / 0 console.error / 0 5xx；完整模型 32 个去重 GLB 全部 200、稳态加载 33/33，轻量模式 0 GLB；transform 保存刷新回读一致；绑定 / 场景绑定与激活回显正确 |
| MCP 工具 | 7 个空间包工具：`package.list` / `package.get` / `binding.propose`（low）、`binding.set` / `object.transform` / `scene.bind`（medium）、`scene.activate`（high，二次确认）；目录 39 → 46；权限 / 审计 / 跨租户复用既有机制 | tools/list 46 个含 7 新工具；权限映射 / 审计记录通过；needConfirm 实测 `binding.set` / `scene.activate`=true，`object.transform` / `scene.bind`=false；跨租户 401 分支在单租户环境被租户校验先行拦截 |
| 可选 HA 容器栈 | `deploy/ha-stack/`：compose 编排（HA / Mosquitto / Node-RED / Matter Hub）、env 模板、运维 / 排障 / 安全文档、安装 / 健康检查 / 备份 / 权限修复 / 清理脚本、可选 systemd 单元；不自动启动容器、不触碰本机既有容器 | 8 脚本 `bash -n` 全过、`--help` 8/8 退出 0、`compose config --quiet` PASS（未启动任何容器）；禁词 / 密钥扫描 0 命中；未新增 Maven / npm / Python 依赖；许可判定见 `THIRD-PARTY-NOTICES.md` / `NOTICE` / `docs/license-audit.md` |

- 迁移脚本：`backend/sql/migrations/1.0.14.sql`（幂等）；新装路径 `backend/sql/init/03-schema.sql` 末尾同步。
- 已知边界：64MB 服务级超限分支未实时压测（框架 multipart 上限先拦截）；业务拒绝以 HTTP 200 + 业务错误码返回；MCP 跨租户 401 分支在单租户环境被租户校验先行拦截；虚拟实例场景激活被拒绝（不伪造成功）；首次挂载偶发 GLB 计数瞬时重复后重载稳态收敛（非阻塞）；shellcheck 本机未安装，HA 栈未做真实容器联调；样包 / 截图 / 脚本均留仓库外。

## 1.0.16 内容合规专项（日期 / 第三方品牌词 / 脱敏）

| 范围 | 变更 | 验证要点 |
| --- | --- | --- |
| 后端 saas 板块 | 逐板块清理自有代码注释与接口文档里的具体日期（customer / product / plan / contract / project / purchase / stock / iot / finance / stats / edu / agent / system / screen / brand / pay / mkt / wanshifu / verify / scoring / aftersale / kb）；`@Schema(example)`、导入示例与用户可见错误消息里的日期改为 `yyyy-MM-dd` / `yyyy-MM-dd HH:mm:ss` 格式占位；第三方品牌词改为中性描述（智能音箱 / 语音助手 TTS / 群机器人 Webhook / 第三方网关 / 筒灯 7.5W 等）；TTS 兜底默认值改为 HA 通用 `tts` / `speak` / `message` | 无新表、无新 Maven / npm 依赖；`check-content-hygiene.py` 0 命中；`mvn -DskipTests package` 通过；本地容器启动、`verify.sh` 通过 |
| 前端与管理端 | 各板块页面注释 / 模板注释 / CSS 注释去日期；演示占位单号与示例日期改为格式占位（`yyyyMMdd` 等）；沉浸式演示页 `media_player.xiaoai_living` → `media_player.voice_assistant_living`、名称与面板标签中性化（源文件与 `public/immersive/index.html` 同步）；全仓旧 entityId 0 残留；管理端示例 IP 统一为 `127.0.0.1` / 文档保留段 | `vite build --mode prod` 与管理端 `diagnosis` 构建通过；构建产物中旧词 0 命中；页面结构零改动 |
| SQL / 配置 / 部署脚本 / 示例数据 | `03-schema.sql` 注释去品牌词；`04-seed.sql` 与 `1.0.7.sql` 演示手机号掩码、演示名中性化；`1.0.8.sql` 注释去第三方 ERP 名；`application-local.yaml(.example)` 示例口令与个人测试号注释占位化、清理外链；`deploy/ha-stack/OPERATIONS.md` 示例时间与备份文件名去日期；`scripts/product-3d/products.example.json` 去品牌，型号改 `OSS-86-SW3`；`docs/ha-digital-twin/**`、`docs/upstream-sync.md`、`upstream-baseline.json`、`check-upstream.py`、`docs/modules.md`、`NOTICE` 去日期与品牌 | SQL 仅注释/演示值变动，约束与幂等守卫未动；YAML 可解析；`scripts/check-upstream.py`、`verify-schema.py` 正常执行；JSON 合法 |
| MCP 协议版本展示 | 协议版本常量保留在协议协商代码（规范 `YYYY-MM-DD` 版本标识，非日期）；`workspace.guide` 改为返回 `protocolVersions`（自动协商、`supported`、`server/discover`）；管理端「Agent Key」页、3D 空间「Agent 接管指南」、README、AGENTS.md、`docs/agent-mcp.md`、`docs/architecture.md` 不再写死具体版本标识，示例改为可省略版本头 / `<协议版本>` 占位 | `server/discover` 返回 `supportedVersions` 不变；新/旧两代客户端 `tools/list`、`initialize`、`workspace.guide` 实调通过；管理端页面与文档 0 处写死版本日期 |
| 合规门禁与文档 | 新增 `scripts/check-content-hygiene.py`（日期 / 第三方品牌词 / 敏感信息三类扫描，支持跳过上游与协议常量白名单）；新增 `docs/content-audit.md` 逐板块核对记录；`license-audit.md`、`CHANGELOG.md`、`README.md`、`AGENTS.md`、版本号统一 `1.0.16` | `python3 scripts/check-content-hygiene.py` 输出 PASS 0 命中；上游 MIT 代码、版权年份、DB 审计时间戳、CHANGELOG 发布记录按白名单保留；未新增依赖 |

- 无迁移脚本、无库表变更（仍 226 表）；`04-seed.sql` 仅演示数据脱敏，不影响已有库；本地运行时数据目录不入库。
- 已知边界：上游 MIT 代码（system / infra / fms / framework）中的第三方集成实现（云短信、社交登录等）与上游测试夹具按上游保留；第三方派单平台与上游社交登录配置键属必要互操作标识，未改名；MCP 协议版本常量在协议协商代码中仍为规范版本标识。

## 1.0.15 3D 墙体壳层与 Agent 接管闭环

| 范围 | 变更 | 验证要点 |
| --- | --- | --- |
| 后端 | `SpacePackageServiceImpl` 校验 `zones[].bounds` 与可选 `manifest.shell`（`mode ∈ auto/zones/walls/glb/none`、`height_m` 0.5–20、`wall_thickness_m` 0.02–1、`shell.glb` 必须为包内 `.glb/.gltf`、`walls` ≤2000 段且坐标合法、`mode=glb/walls` 必填）；`package.get` 返回 `shell`（来源 / 去重墙边数 / 分区数 / 墙高与厚度 / glb）与 `handoff`（进度、`nextActions`、工具清单）；新增 `workspace.guide` 工具（目录 46 → 47），MCP instructions 同步提示；无新表（仍 226 表）、无新依赖 | 见 v1.0.15 API 验证：样包 `shell.source=zone_bounds / 39 段墙边 / 10 分区边界`、`handoff` 进度与 `nextActions`、`shell=none` 提示 `package.shell.missing`、非法 `shell` 拒绝导入、`shell.walls` 生效、`workspace.guide` 通过 MCP 返回全板块与 3D 流程、`tools/list` 47 个 |
| 3D 空间页面 | `Space3dStage` 新增墙体分组：按 `shell.glb` → `shell.walls` → `zones[].bounds` 自动生成地板/半透明墙体/分区标签，壳层 GLB 加载失败自动回退；改进相机取景与选中聚焦；页面新增「墙体」开关、壳层来源与 `handoff` 提示条、「Agent 接管指南」弹窗与一键复制；保留原 TwinManifest 0.2.0 链路 | 真实可见 Chrome 验证：墙体与分区标签在 canvas 中可见、关闭开关后隐藏、`shell` 提示文案正确、指南弹窗可打开并复制、0 pageerror / 0 console.error / 0 5xx |
| 文档与边界 | 新增根目录 `AGENTS.md`（全板块 playbook、3D 接管步骤、资产边界、定制 3D 空间服务）与 `docs/3d-space-package.md`（包结构、shell 扩展 schema、校验、handoff 与定制）；README / `docs/agent-mcp.md` / `docs/architecture.md` / `docs/modules.md` 同步；版本号统一 `1.0.15` | 文档禁词扫描 0 命中；开源仓库保持无自研模型库 / 样板间 / 客户图纸；代码、文档、截图中不出现真实品牌、个人路径与客户隐私 |

## 1.0.12 交互与可靠性底座

| 范围 | 变更 | 验证要点 |
| --- | --- | --- |
| 库表 | `migrations/1.0.12.sql` 幂等（`to_regclass` 守卫）：新增 `plan_share_activity`、`ai_usage_record`、`saas_idempotency_record`、`ai_capability_config` 四表及局部唯一索引；`plan_main` / `plan_floorplan` / `prj_project` / `prd_product` 增 `revision INTEGER NOT NULL DEFAULT 0`；`03-schema.sql` 末尾同步；全库 218 → 222 张表 | 临时新库 init + migrations 三轮通过、222 张表、4 新表与 4 列齐全 |
| 设计器快照 | `PUT /saas/plan/designer/snapshot` 整层事务保存（户型图 / 房间 / 墙 / 开口 / 点位坐标与外观，`clientId` 新建回传 `idMap`，`deleted.{openingIds,wallIds,roomIds}` 顺序删除）；`expectedRevision` 必填，原子条件更新 `plan_main.revision`，冲突 409「数据已被其他页面更新（当前版本 N），请刷新后重试」并整体回滚；`designer/get` 顶层返回 `revision`；旧细粒度写接口兼容且同样递增版本 | 基线 API 60/60；新增 API 64/64（乐观锁、幂等回放、冲突、回滚） |
| 设计器交互 | 50 步撤销重做（整文档 JSON 快照）+ 工具栏按钮 + `Ctrl/⌘+Z` / `Ctrl/⌘+Shift+Z` / `Ctrl+Y`；方向键 1px、`Shift+方向键` 10px 微移；650ms 防抖自动保存 + 3s 起指数退避重试 + 工具栏「保存」；409 冲突弹窗「暂不处理 / 保留本地修改并覆盖 / 加载最新版本」；脏状态 `beforeunload` + 路由离开确认；IndexedDB `oss-designer-drafts` 按 `{租户}:{用户}:{planId}` 用户隔离草稿，刷新后同版本且内容不同弹「恢复 / 丢弃」，保存成功或退出系统清理 | 新 Chrome 48/48：55 次微移→撤销 50 回 +5→重做 10→+15→刷新保持、双页面 409 弹窗与两种解决路径、断网错误态、草稿写入/恢复/清空、离页确认、登出清草稿 |
| 写接口幂等 | `SaasIdempotencyFilter`：`/admin-api/saas/` POST/PUT/DELETE 带 `X-Request-Id` 或 `Idempotency-Key`（`^[A-Za-z0-9_-]{1,64}$`，非 multipart ≤2MB）；Redis `saas:idem:{tenant}:{user}:{key}` 24h + `saas_idempotency_record` 兜底；同 key 同体回放、不同体或处理中 409；失败不落记录 | API 64/64：回放不重复递增、Redis 清空后 DB 兜底、不同 body 409、失败后同 key 重试成功 |
| 分享活动 | 公开端 `POST /saas/plan/share/public/{token}/activity` 仅 `page` / `dwell`（`1110010514`；120 次/分/IP `1110010505`）；`open` / `receipt` / `control` 服务端自动记；管理端 `GET /saas/plan/share/activity/list`（shareId 或 planId 必填其一，1..200，不带 IP/UA，按部门范围）；分享页上报 page / dwell（≥500ms、keepalive）；分享弹窗「活动轨迹」时间线（条数、累计停留、秒级停留、时间戳） | 真实 Chrome 公开页停留 ≥500ms 后服务端有 open/page/dwell；弹窗显示记录与累计停留；不泄露 IP/UA |
| AI 账本与能力 | `ai_usage_record` + `/saas/ai/usage/record` · `page` · `summary`（requestId 幂等、金额按 llm `extra` 千 token 单价 HALF_UP 6 位）；`ai_capability_config` + `/saas/ai/capability/list` · `save` · `status`（apiKey 仅 `****`+末 4 位、留空保留、`__CLEAR__` 清空、baseUrl 校验、timeoutMs 1000..120000；状态 available / unavailable / not_configured）；`/agent/llm` 顶部状态条与三能力配置卡片；权限复用 `saas:agent:llm:query/update` | API 与 Chrome：三态胶囊与文案、掩码 placeholder、DOM 无明文密钥；`AiCapabilityConfigDO` 字段 `FieldStrategy.ALWAYS` 支持清空 |
| 可访问性 / 打印 | `styles/a11y-print.scss`：`prefers-reduced-motion: reduce` 全局 0.01ms；`:focus-visible` 2px 主色轮廓；`@media print`（仅后台壳 `body:not(.sp-scroll-open)`）隐藏侧栏 / 顶栏 / 标签栏、解开内容区绝对定位 / 顶栏占位 / 内部滚动，白底细线表格；分享页打印规则不变 | Chrome：`emulateMedia` 减少动态 / 打印与 Tab 焦点轮廓断言通过 |

- 迁移脚本：`backend/sql/migrations/1.0.12.sql`（幂等）；新装路径 `backend/sql/init/03-schema.sql` 末尾。
- 已知边界：`AgentLlmClient` 聊天调用自动记账未接入（保留 `/saas/ai/usage/record` 供调用方上报）；`control` 活动记录要求分享允许设备操作。

## 1.0.11 界面修复与教务板块默认收起

- **数据大屏首屏**：`/screen` 环形图此前只在 `onMounted` 300ms 画一次、之后每 5 秒重绘，概览数据返回前会先画「暂无设备」空态，并和始终显示的圆心「设备总数」重叠最长 5 秒。现改为 `watch([domainStats, workbench, widgetsLoaded, loggedIn])` 在数据到位后 `nextTick` 立即重绘；圆心 `.ring-center` 仅在 `domainStats.length > 0` 时渲染，空态不再叠字；趋势图同样随数据到位重绘。5 秒定时器保留作兜底。
- **项目管理 → 项目列表操作列**：7 个操作（施工看板 / 施工中 / 作废 / 单据下拉 / 签约 / 编辑 / 删除）此前直接平铺，Element 只给相邻 `el-button` 加左间距，导致 `el-dropdown` 与前后按钮贴边。现包进 `.op-cell`（flex 居中 + `gap: 4px 8px` + 自动换行，清零子项左 margin），400px 固定列宽下实测最小间距 8px、无溢出。
- **教务管理默认关闭并置于侧栏底部**：`ModuleRegistry` 中 `edu` 改为 `defaultEnabled=false`、`defaultSort=260`，初始种子菜单 `904100` 的 `sort` 由 5 调整为 260；新增 `backend/sql/migrations/1.0.11.sql`（幂等）仅在首次升级（旧种子 `sort=5`）时关闭既有租户的 `edu` 开关，后续执行不会覆盖管理员在「系统管理 → 板块管理」手动开启的状态。开启后菜单显示在侧栏最底部，关闭时菜单、路由与 `/saas/edu` 接口一并不可用（404）。一般智能家居 / 门店公司无需教务，开箱即可隐藏。
- **演示数据**：清理本地验证残留的测试方案「数字孪生验证方案 / TEST-TWIN-001」及其房间 / 墙体 / 门窗 / 明细 / 分享记录，保留中性演示方案与演示分享链接。

## 1.0.10 分享页回执与方案确认率

| 范围 | 变更 | 验证要点 |
| --- | --- | --- |
| 库表 | 新增 `plan_share_receipt`（`migrations/1.0.10.sql` 幂等 + `03-schema.sql` 4.6 同步）；索引 `(tenant_id, share_id)`、`(tenant_id, plan_id)`；无新菜单 / 按钮，沿用 `saas:plan:query / update` | 新库 218 张表；迁移重复执行不报错 |
| 客户分享页 | `POST /saas/plan/share/public/{token}/receipt`：类型 1 确认方案 / 2 有疑问 / 3 想调整方案 / 4 预约沟通；留言 ≤500、称呼 ≤60、电话 5–30 位数字；每 IP 每分钟 10 次限流；撤销 / 过期 / 不存在的 token 复用原错误码 | 四类型提交成功；非法类型 `1110010509`、超长 `510`、电话格式 `511`、限流 `512`；撤销 token 被拒 |
| 分享页 UI | `ShareReceipt.vue` 固定底部回执条（确认方案主按钮 + 有疑问 / 预约沟通），弹窗填类型 / 称呼 / 电话 / 留言；提交后切「已确认」态并显示确认时间，顶栏显示「客户已确认」；全屏交互 PPT 打开或打印时隐藏 | 未确认 / 已确认两态与弹窗校验；手机窄屏可点；0 console / pageerror |
| 管理端 | `ShareDialog.vue` 链接列表补最近打开 / 已确认·时间 / 未确认 / 回执数与待处理数；新增「客户回执与确认率」区：方案确认率、类型计数、回执列表、标记处理（处理备注）；接口 `receipt/list`、`receipt/handle`、`receipt/stats` | 回执列表、处理后备注 / 时间、确认率随确认回执变化；越权 / 不存在返回对应错误码 |
| 口径 | 方案确认率 = 已确认方案数 ÷ 已分享方案数 × 100%（1 位小数，HALF_UP）；「已分享方案」= 存在未撤销且未过期分享的方案；确认只统计有效分享上的「确认方案」回执；`byType` 四种类型恒输出 | 无分享时 0.0%；撤销分享后确认率随之回落；同方案多条确认只算 1 个已确认方案 |
| MCP | 新增 `plan.share.receipt.list`、`plan.share.receipt.stats`（low / 免确认，站内助手映射 `saas:plan:query`，板块归属 `plan`） | 工具目录 / 授权总览 39 个且含两个回执工具；输入 Schema 已登记（`planId/status/receiptType/limit`、`planId`）；列表电话脱敏、留言截断；统计口径与管理端一致；`initialize` 返回 1.0.10 |

- 迁移脚本：`backend/sql/migrations/1.0.10.sql`；新装路径 `backend/sql/init/03-schema.sql` 4.6。
- 隐私：公开提交接口与回执工具均不记录明文电话日志；MCP / 工具输出电话统一 `138****1234` 脱敏；管理端按登录态与部门数据范围展示原号码。

## 1.0.9 交付册 16:9 设计画布自适应缩放

- **问题**：`DocPagePreview` 按 1280×720 固定字号排版，但分享页内嵌交付册（`ShareDeck`，纸面 1152 宽）与管理端交付册编辑预览（约 992 宽）把页面直接放进更窄的 16:9 容器，内容被撑高后「方案概览」第 3 行卡片与页脚重叠并被裁切。
- **修复**：`DocPagePreview` 新增 `canvas` 属性——外层 `.dp-fit` 吃满容器，内层 `.dp` 锁 1280×720 并用 `ResizeObserver` 计算 `scale(var(--dp-scale))`；`ShareDeck` 与 `doc/index.vue` 在桌面宽屏（`>860px`）传 `:canvas="!isNarrow"`，窄屏与打印、`PlanReader` 维持原流式/固定框路径。
- **影响面**：`DocPagePreview.vue` / `DocPagePreview.scss`、`ShareDeck.vue`、`doc/index.vue`；无接口、无库表、无迁移脚本。

## 1.0.8 关键词检索与业务闭环

- **知识库关键词模式**：`KbEmbeddingConfigService.isReady()` 判定配置存在、启用且维度 1536；未就绪或 embedding 服务不可达时，`KbIndexService` 仍正常解析切块并写 `embedding=NULL` / `status=3` / `errorMsg=null`。`KbRetrieveService.keywordSearch` 采用中文 2-gram + 英文/数字词（停用词过滤、最多 8 token）生成词级 OR `ILIKE` 候选（LIMIT 200），Java 按命中词数 → 总出现次数 → id 排序，`score=null`；问答响应新增 `retrievalMode` / `retrievalModeLabel`；文档响应新增 `needsRebuild`（语义就绪 + 已就绪文档存在 NULL 向量分块），前端文档/问答/向量化配置页展示关键词模式与需重建提示；配置可用 embedding 后可重建补写向量并切回 `vector`。
- **采购收货台账**：`pur_order.received_qty` 表头汇总（=明细 SUM），采购单入库与手工入库（可选 `purchaseOrderId`）共用同一事务回写：校验采购单已审核、按产品跨明细分摊、超收拒绝（`ORDER_RECEIPT_QTY_EXCEED` 1100007119）、全满置 status=4；不关联采购单的手工入库行为不变。
- **售后联动与告警去重**：种子演示售后类型 107151 与联动规则 107161 `alert.aftersale`（启用）/ 107162 `acceptance.followup`（关闭）；`AlertEvaluator` 进程内 `activeAlerts` 状态集防止持续告警重复落事件/建单，恢复后自动移除，保留 10 分钟最近事件兜底。
- **客户池公司名搜索**：`CustomerMapper.selectPoolPage` keyword 同时匹配 `name / phone / customer_no / company_name`。
- **合同演示标识**：模板 107001 / 印章 107201 名称与说明显式「演示」，模板 PDF 底稿带中文「演示模板 DEMO」水印，列表展示演示模板说明条与标签；正式使用前替换底稿和印章。
- **大屏空态与权限**：默认 11 张卡片种子（107301~107311）；登录态 `/screen` 自动取分享 token 调公开接口，空配置显示「大屏还没有展示卡片」+「去配置大屏卡片」；未登录带 token 显示「请联系管理员…」，无 token 显示分享链接引导；补 `saas:screen:config:update` 按钮菜单 902702 与角色授权；修复 `renderTrend` 引用越界 `cDim is not defined`。
- **演示数据清理**：本地验证残留清理后保留中性种子与演示数据；详细替换/重置指引见 `README.md`「演示数据说明」。

## 前端保留的上游源码说明

`frontend/admin/src/views` 与 `src/components` 中仍保留少量上游 MIT 源码：

- `views/bpm/model/form/PrintTemplate`：rich-text 编辑器的 wangEditor 插件（`components/Editor` 直接引用），不是工作流页面；
- `views/fms`：财务管理页面，后端 `yudao-module-fms` 已构建，属于正式板块。

商城 / 会员 / 支付 / 报表页面、`api/mall|member|pay`、`store/modules/mall`、`DiyEditor`、`AppLinkInput` 与对应静态路由已在 1.0.4 删除；未使用的 26 个 npm 依赖同步移除，构建产物不再为这些页面生成 chunk。

## 1.0.24 开源合规审计修复

- **范围**：不改业务功能、无新表（保持 240 张）、无新迁移脚本、无新依赖。
- **仓库洁净与许可**：删除未登记许可且无引用的第三方打包产物 Tinyflow（约 0.8 MB）与无引用死素材（ajreport / diy-defaults SVG、音频、diy/iot 图片、china.json）；`application.yaml` 去除个人邮箱与上游品牌残留；`NOTICE` / `THIRD-PARTY-NOTICES.md` 补登 ip2region 与行政区划数据集；新增 `CODE_OF_CONDUCT.md`。
- **文档与工具目录**：README / architecture / development / deploy 文档统一 240 张表、833 条菜单、26 个子域；`AGENTS.md` 与 `docs/agent-mcp.md` 补齐 1.0.23 的 5 个写工具、`tools/list` 的 `module` 字段与 ASR 协议说明；`docs/3d-space-package.md` 增加 manifest 最小契约；新增 `scripts/space-package/gen_minimal_package.py`。
- **3D / MCP**：空间包 manifest 省略可选字段不再被误判；`workspace.guide` 工具列表改为由工具目录派生。
- **部署**：新增 `deploy/prod/`（生产 Compose + HTTPS 模板 + 初始化 / 备份脚本）；`docs/deployment.md` 增加「本地离线 ASR（对接 digital-human-corpus）」小节；CI 增加内容门禁、语法检查、空库初始化 + `verify-schema.py` 与 saas 模块单测。
- **验收**：`check-content-hygiene.py` 0 命中；`verify-schema.py` PASS（144 DO / 240 表）；`mvn -B -pl yudao-module-saas test` 118/118；本地栈 `verify.sh` PASS；`deploy/prod` 以自签证书完成初始化、登录与备份冒烟。

## 1.0.25 全链路闭环：门店语音采集 → 客户/项目上下文 → 专业问答 → 问答归档

- **接待与采集**：`crm_reception` 新增 `project_id`（可选关联项目，接待列表 / 详情 / `customer.reception.query` 按项目筛选并回显项目名）；新建接待 `customerId` 为空且 `mobile` 命中本门店客户档案时自动回填客户；新增 `POST /admin-api/saas/customer/reception/transcribe/upload`（multipart `receptionId` + `file` ≤20MB，音频仅内存转发 OpenAI 兼容 ASR 不落盘，失败 status=2 + errorMsg）；新增手机优先采集页 `/capture/`（静态单页，随 admin 构建发布）与管理端接待工作台「上传音频文件」入口。
- **ASR 自签 HTTPS 适配**：AI 能力 ASR 配置的 `extra` 支持 `{"insecureTls": true}`（仅显式开启时 ASR 探活与转写使用信任所有证书的连接，适配本地 `digital-human-corpus` 自签证书 + `host.docker.internal`），实测 0.0.27 服务真实转写。
- **MCP 桥接**：新增 3 个工具（工具目录 57 → 60）：`customer.context.query`（客户 360：脱敏档案 + 项目 + 接待含转写原文/校对稿/摘要 + 需求确认单 + 历史问答归档）、`customer.qa.archive`（归档问答到客户/项目，source 固定 mcp，需确认关闭、写审计）、`customer.qa.list`；`customer.reception.query` 支持 `projectId` 与 `includeTranscripts`；`customer.reception.create/update` 支持 `projectId`；`workspace.guide` 客户板块流程同步。
- **归档溯源**：新表 `crm_qa_archive`（客户 / 项目 / 接待 / 来源 chat·mcp·manual / 会话 / 问题 / 回答 / `refs` jsonb / `creator_id` / 门店；全库 240 → 241 张表）；`crm_agent_chat_session` 增 `customer_id` / `project_id` / `dept_id`；新增 `/saas/customer/qa-archive/page|create|delete`；客户旅程 `getCustomerJourney` 纳入 `qa` 节点；站内 AI 助手 `POST /saas/agent/chat` 支持 `customerId`/`projectId`（注入客户上下文 + 每轮问答归档 source=chat + 会话打标 + 返回 `archived`/`archiveId`），会话分页支持按客户/项目筛选。
- **版本与文档**：`VERSION` / `backend/pom.xml` / `backend/yudao-dependencies/pom.xml` / 7 个前端 `package.json` / `application.yaml` / `AgentMcpService` 默认值升至 1.0.25；`CHANGELOG.md`、README、`AGENTS.md`、`docs/agent-mcp.md`、`docs/architecture.md`、`docs/deployment.md`、`docs/3d-space-package.md` 同步 60 工具 / 241 表 / 新迁移 / 联调开关；新增 `backend/sql/migrations/1.0.25.sql` 并同步 `03-schema.sql`。
- **验收**：见 `CHANGELOG.md` 1.0.25 条目与 `docs/content-audit.md` 第 6 节（真实 ASR 转写、MCP 60 工具、三条链路端到端、门禁、构建与单测）。

## 1.1.0 管理后台体验与只读下钻

- **壳层**：侧栏四组导航（经营增长 / 履约交付 / 资产与知识 / 组织与系统）与组折叠本地记忆；`⌘/Ctrl+K` 全局搜索面板（页面 + 实体结果，键盘可达 / ARIA / 防抖 / 错误重试）；顶栏搜索入口替换旧 RouterSearch；新增 `symi-tokens.css` 品牌视觉变量与 `prefers-reduced-motion`。
- **经营工作台**：当前项目主卡（`currentProject`，无在建项目为空）、紧凑 KPI、趋势 / 品类图表点击下钻（`GET /saas/stats/workbench/category-detail?name=` 返回近 90 天已签约方案明细；当日凭证列表调用既有 `GET /saas/finance/voucher/page`，仅收入已记账凭证，当前账号无 `saas:finance:voucher:query` 时给出错误 / 重试）、待办与告警跳转带筛选 query；成员负荷 `GET /saas/stats/workbench/member-workload` 与 `GET /saas/stats/workbench/member-workload/tasks?userId=`。
- **项目管理**：`ProjectRespVO` 增 `managerName` / `nextTask` / `coverUrl`（恒 null，前端用程序化线稿）；新增 `GET /saas/project/overview?projectId=`（项目 + 下一项待办 + 任务 + 阶段摘要）；项目分页支持 `signStatus`；前端卡片 / 表格视图切换并记忆，总览抽屉整合阶段摘要 / 看板（`update-status` 乐观更新失败回滚）/ 时间轴（真实日期），`?overview=<id>&tab=timeline`、`?matrix=<id>`、`?id=<id>` 均支持直达；保留 8×5 施工矩阵并补充项目上下文。
- **全局搜索**：`GET /admin-api/saas/search/global?keyword=&limit=`（`limit` 夹取 1..20，默认 10，`truncated` 标识触达上限）；覆盖客户 / 接待 / 项目 / 任务 / 产品，按权限与部门范围过滤；客户 / 产品 / 接待 `?id=`、项目 `?overview=`、任务 `?overview=&tab=timeline` 直达。
- **验收**：见 `CHANGELOG.md` 1.1.0 条目与 `docs/content-audit.md` 第 7 节。

## 1.1.1 数据权限与权限体验

- **后端数据范围**：`DeptScopeUtils.resolveRawDeptScope` 统一解析 `data_scope`（全部 / 本部门及以下 / 仅本部门 / 仅本人）为部门子树集合，全部且未筛选时返回 `null`，未挂部门退化 `dept 0` 子树并保证非空；`DeptTreeServiceImpl.getDescendantIds` 加 `@DataPermission(enable = false)`，避免框架部门权限把非超管的下级部门过滤掉。
- **查询收束**：`WorkbenchMapper` 24 个统计查询、`WorkbenchCalendarMapper.selectMonthEvents` 7 类事件、`ProjectTaskSearchMapper` 任务搜索、`GlobalSearchServiceImpl` 名称回填全部按部门范围过滤；`WorkbenchServiceImpl` 6 个入口与 `SaasReminderServiceImpl` 3 处调用透传 `deptIds`；公开产品 / 分类不误加部门条件。
- **写入与直链越权**：`ProjectServiceImpl` 的项目详情 / 矩阵 / 总览 / 更新 / 状态 / 删除 / 批量删除 / 任务状态统一校验部门子树；新增 `ProjectErrorCode.PROJECT_DEPT_FORBIDDEN = 1_100_005_012`；`getMyTaskList` 只返回可见项目任务；跨门店返回业务错误而非 500。
- **前端权限体验**：工作台无 `saas:finance:voucher:query` 时不请求凭证接口，仅展示当日营收 / 回款汇总与降级提示；无 `saas:agent:chat:query` 时不拉取会话历史与日历对话角标；工作台下钻 / 成员负荷 / 告警抽屉统一 `append-to-body`；全局搜索空关键词显示最近访问（`symi.global-search.recent`，仅 `type/title/route`，最多 5 条、去重、可清空、按权限与路由过滤）。
- **移动端**：390 / 768 下工作台 KPI 两列、项目卡片单列 / 两列、搜索全屏、抽屉与弹窗宽度受控、看板 / 时间轴 / 矩阵容器内横向滚动；任务状态菜单修复 `:command` 传参，键盘与触屏可移动；看板列拖放区域填满列高。
- **验收**：见 `CHANGELOG.md` 1.1.1 条目与 `docs/content-audit.md` 第 8 节。

## 1.1.2 数据权限加固与开源合规

- **空部门与 SELF**：`assertSameDept(null)` 非 ALL 一律拒绝并提示回填；`resolveScopeDeptId` 未挂部门非超管固定收束 `0L`；`DeptScopeUtils.RawScope` 区分 ALL / DEPT_SUB / SELF，SELF 按归属人列收窄、无归属人列 `1=0` / 空集；未挂部门查询收束 `dept 0`、写入拒绝、工作台 `warning` 提示。
- **全模块直链与分页**：客户 / 接待 / 预约 / 方案 / OCR / 凭证 / 余额 / 库存销售·出货·盘点 / 仓库 / 采购合同·请购·备货 / 项目验收·派工·巡检按部门或归属项目锚点收束；跨门店 / 空部门返回业务错误（`CUSTOMER_NO_PERMISSION`、`VOUCHER`、`BALANCE_DEPT_NO_PERMISSION`、`WAREHOUSE_DEPT_NO_PERMISSION`、`CONTRACT/REQUISITION/STOCK_PREP_DEPT_NO_PERMISSION`、`PROJECT_DEPT_FORBIDDEN` 等），不返回 500。
- **组织树与成员负荷**：`DeptTreeServiceImpl` 的树 / 概览 / 详情 / 成员 / 下级与内部展开统一绕开框架部门规则二次裁剪，按 `visibleDeptIds()` 裁剪；`getOverview` 超管全量、DEPT_SUB scoped、SELF / 未挂部门不下发全租户计数；成员负荷 / 任务按项目部门 + 成员部门双重收束。
- **审计、回填与合规**：新增 `docs/data-scope-audit.md`、`scripts/backfill-empty-dept.sql`、`scripts/check-release-privacy.py`；重写 `SECURITY.md`，更新 `NOTICE`、`docs/license-audit.md`、`docs/content-audit.md`（第 9 节图片元数据与隐私扫描）。
- **验收**：`mvn -B -o -pl yudao-module-saas test` 225/225；`mvn -B -o -DskipTests package` 24 模块 BUILD SUCCESS；Playwright 116/116；门禁与 schema 校验见 `CHANGELOG.md` 1.1.2。



## 1.1.8 接待需求确认单 → 方案草稿联动

- **数据库**：新增幂等迁移 `backend/sql/migrations/1.1.8.sql` 并同步 `backend/sql/init/03-schema.sql`：`crm_requirement` 增加可空 `plan_id bigint`、列注释与局部索引 `idx_crm_requirement_plan (tenant_id, plan_id) WHERE plan_id IS NOT NULL`；`plan_main.description` 扩为 `text` 以容纳需求确认单说明；全库仍 241 张表。
- **接口**：`POST /admin-api/saas/customer/requirement/{id}/plan-draft`（请求体可省略或 `{"force": false}`），需同时具备 `saas:customer:update` + `saas:plan:create`，仅允许 `confirmStatus=1` 的已确认需求；按租户、部门数据范围与客户归属校验。重复调用复用已有 `plan_id`（`reused=true`）；方案已被人工删除时默认返回 `1100003014`，`force=true` 才重建并回写 `plan_id`。返回 `planId / planNo / planName / reused / planStatus / requirementId / receptionId / customerId / receptionStatus / receptionStatusLabel`。
- **草稿规则**：创建 `plan_main` 草稿（`status=1`、`customerId` 必填），名称采用「客户名 / 项目 + 需求确认方案草稿」；说明仅写入需求确认单已有字段（风格偏好、智能重点、痛点、必备项、排除项、预算、时间计划等），不写需求单中不存在的客户信息；占位房间只解析 `rooms` 与户型文本中清晰可读项（无法解析则不生成）；不创建产品明细、不计算报价、不生成分享、不冻结报价；接待状态推进至「已转方案」（已成交 / 已流失不回退）。
- **管理端**：接待工作台需求确认单操作区新增「生成方案草稿」按钮（仅 `confirmStatus=1` 且当前账号同时具备两项权限时显示），成功后刷新接待、列表与统计并跳转 `/plan/designer?id=<planId>`；再次点击复用已有草稿；草稿被删时弹出确认后以 `force=true` 重建。客户全景与客户旅程沿用既有 `plan_main.customer_id` 聚合逻辑展示草稿。
- **MCP / Agent**：新增 `customer.requirement.planDraft`（medium，免二次确认，站内助手需双权限，审计记录 `planId`），参数 `requirementId`（必填）与 `force`（可选），返回结果附带 `designerUrl`；`workspace.guide` 客户与方案流程补充该工具。工具目录 60 → 61。
- **验收**：迁移幂等重复执行与 `scripts/verify-schema.py` 通过；新增后端单测覆盖房间解析、草稿创建、未确认拒绝、权限不足拒绝、重复幂等、已删草稿 `force` 规则、客户 / 需求不存在拒绝、MCP 工具返回与权限；管理端构建与真实交互验收通过；原有接待、转写、ASR 与方案设计器回归通过。


## 1.2.0 双产品线分工迭代（B-1 ~ B-6）

按《智能家居双产品线-分工与协作总纲》§2.4 B 侧登记项迭代：B 侧（open-smart-space）只改自身仓库，与 A 侧（智能家居 AI 工作台）通过 HTTP API 交互，不写回 A 库、不做双向同步；全库仍 241 张表，不新增运行时依赖、不升级依赖，MCP 工具仍 61 个。

### B-1 方案页「AI 生成（调 A）」对接位

- **数据库**：新增幂等迁移 `backend/sql/migrations/1.2.0.sql` 并同步 `backend/sql/init/03-schema.sql`：`plan_main` 增加可空 `ai_ext_plan_id varchar(64)`（A 侧方案 id，不透明字符串，跨端不解析）、`ai_cover_url varchar(1024)`、`ai_synced_at timestamp` 与列注释；表数量不变。
- **接口**（`PlanAiController`，路径前缀 `/admin-api/saas/plan`）：
  - `GET /ai/status`（`saas:plan:query`）：返回 `{ enabled, webBaseUrl }`；未配置 A 侧地址或密钥时 `enabled=false`、`webBaseUrl=null`，方案页不显示入口。
  - `POST /{id}/ai-draft`（`saas:plan:update`）：校验租户、部门数据范围（跨门店 `PLAN_NO_PERMISSION`）与模板方案（`PLAN_AI_TEMPLATE_UNSUPPORTED`）；已存在 `ai_ext_plan_id` 时直接复用返回（`reused=true`，不重复调 A）；否则调 A 的 `POST /api/orders/intake`（`rawInput / clientRequestId / source=oss / sourceRef=plan:<id>`，带 `Authorization: Bearer` 与 `X-Idempotency-Key`）→ `POST /api/orders/{orderId}/draft-plan`，仅当 `status=ready` 才把 A 返回的 `planId`、尽力读取的封面图链接与同步时间写回 `plan_main.ai_*`，返回 `planId / aiExtPlanId / aiCoverUrl / aiSyncedAt / aiWebUrl / reused`。`aiWebUrl = {webBaseUrl}/plan?id=<aiExtPlanId>&source=oss`（未配置 Web 地址时为空）。
  - 错误码：`PLAN_AI_DISABLED=1_100_003_016`、`PLAN_AI_CALL_FAILED=1_100_003_017`、`PLAN_AI_DRAFT_NOT_READY=1_100_003_018`、`PLAN_AI_TEMPLATE_UNSUPPORTED=1_100_003_019`。
- **配置**（`application.yaml` `aiservice.*`，全部来自环境变量，API Key 不入库不落日志）：`AISERVICE_BASE_URL`、`AISERVICE_API_KEY`（两者缺一即视为关闭）、`AISERVICE_WEB_BASE_URL`（可选，用于跳转链接）、`AISERVICE_TIMEOUT_SECONDS`（默认 60）、`AISERVICE_ENABLED`（默认 true）。`deploy/local/compose.local.yml`、`deploy/prod/docker-compose.yml`、`deploy/.env.example` 已透传 `AISERVICE_BASE_URL` / `AISERVICE_API_KEY` / `AISERVICE_WEB_BASE_URL` 三项；`AISERVICE_ENABLED` 与 `AISERVICE_TIMEOUT_SECONDS` 使用 `application.yaml` 默认值（true / 60），需要调整时在部署环境追加同名环境变量即可。
- **安全边界**：发给 A 的 `rawInput` 只拼接方案名 / 编号、客户名、项目名、说明、房间名与明细数量（不含手机号等 PII）；错误消息只带 HTTP 状态与上游短提示，不泄露 API Key；不修改 A 数据库。
- **管理端**：方案列表「更多」在状态接口开启且账号具备 `saas:plan:update` 时显示「AI 生成（调 A）」，点击后带全屏 loading 调用，完成后弹出结果对话框展示 A 方案 id、同步时间、封面图与「在 A 中查看方案」按钮（异步 `window.open` 可能被浏览器拦截，故仅在用户点击按钮后打开 `aiWebUrl`）；卡片视图、交付卡片与财务表格视图共用。`PlanVO` 增补 `aiExtPlanId / aiCoverUrl / aiSyncedAt` 只读字段。
- **验收**：新增 `PlanAiServiceTest`（JDK `HttpServer` mock A，不引新依赖）覆盖默认关闭、缺密钥仍关闭、按契约调用与字段回填、已同步复用、跨门店拒绝、模板拒绝、A 未就绪、A 403 不泄露 Key、封面提取；离线构建、单测、真实环境端到端验证结果见 `CHANGELOG.md` 1.2.0。


## 1.2.1 发布前终验与加固

- **生产日志与资源**：`deploy/prod/config/application-prod.yaml` 显式 `logging.file.name: /app/logs/yudao-server.log`，`deploy/prod/docker-compose.yml` 后端挂载 `./logs:/app/logs`，解决 `LOG_FILE_IS_UNDEFINED` 写入容器可写层问题；四个服务补 `mem_limit`（server 2560m / postgres 1536m / redis 512m / nginx 128m）。
- **审计记录**：新增 `docs/runtime-log-disk-audit.md`，记录本地栈活跃 + 空闲采样、日志 / 磁盘增量、内存余量与修复后复核；详见 `CHANGELOG.md` 1.2.1 与 `docs/deployment.md`。
- **验收**：真实无头 Chrome 桌面 / 移动共 48 次页面运行 0 console error / 0 pageerror / 0 HTTP ≥500 / 0 横向溢出；B-1 默认关闭与 mock A 开启闭环、MCP 61 工具与授权白名单、临时数据创建与清理、本地库验收残留清理均通过；全量门禁与 `deploy/local/verify.sh` PASS。


## 1.2.2 剩余风险与观察项收口

- **生产完整栈实测**：使用 v1.2.2 构建产物在隔离临时环境按 `deploy/prod` 完整拉起 PostgreSQL + Redis + 后端 + nginx，验证 HTTPS 首页 / 登录 / 品牌接口、文档与监控接口边缘与应用双层 404、241 张表、四服务 healthy；`docker inspect` 实测四服务 `mem_limit`（2560m / 1536m / 512m / 128m）与 `json-file 50m×5`；容器内 `/app/logs/yudao-server.log` 与宿主 `./logs` 同步（25,016 B、MD5 一致），`LOG_FILE_IS_UNDEFINED*` 0 个，空闲 100 s 日志增量 0 / ERROR 0。详见 `deploy/prod/README.md` 与 `docs/runtime-log-disk-audit.md` §9。
- **3D 专属页 WebGL2 降级（代码修复）**：`/iot/space3d` 在 WebGL2 不可用或 `webglcontextlost` 时显示降级空态与重试按钮（不白屏、保留侧栏 / 对象清单 / 2D 统计），`webglcontextrestored` 后可重新加载；新增纯函数模块 `webglSupport.ts` 与 vitest 风格规格 `webglSupport.spec.ts`；桌面 1440×900 与移动 390×844 实测无 console error / pageerror / 横向溢出；详见 `docs/3d-digital-twin.md` §3.1。
- **上游遗留配置清理**：基础 `application.yaml` 的 `mybatis-plus.encryptor.password` 改为 `${MYBATIS_ENCRYPTOR_PASSWORD:}`（fail-closed），删除上游硬编码默认口令；本地演示栈 `compose.local.yml` 透传 `SAAS_SECRET_KEY`，`up.sh` 对 gitignored 的 `.env.local` 自动生成/补齐随机值；本地仅 1 行旧密文（演示 LLM 配置）已用旧口令解密并以新本地密钥重加密，接口读取脱敏正常；Midjourney 示例关闭并移除第三方网关 / 通知地址，未使用 AI provider 的 `sk-xxxx` 占位清空；本仓库未构建 AI 模块、无代码读取 `spring.ai.*` 凭证。
- **容器 `/tmp` 残留修复**：`+~JF*.tmp` 根因是上游验证码服务启动时加载内置 TTF 字体由 JDK 生成字体缓存（非 multipart 残留）；新增 `DisabledCaptchaService`，在 `yudao.captcha.enable=false`（默认）时装配 no-op Bean，开启验证码时仍走上游实现；修复后容器 `/tmp` 约 68 KB、无 `+~JF*` 文件，真实上传与验证码接口调用后不增长。
- **产品缺封面兜底**：复核产品列表 16 个缺封面产品全部显示占位图标（0 个 `<img>`、0 破图、0 图片 4xx/5xx），无外部图片 / 新依赖，UI 正常。
- **验收**：真实无头 Chrome 24 路由 × 桌面 / 移动 48 次加载 0 console error / 0 pageerror / 0 4xx·5xx / 0 横向溢出；真实上传（点位图标 208 B，DB + blob 清理）、下载导出（设备点位表 CSV 2338 B / 39 行）、mock A 新窗口 URL 等于 `aiWebUrl`、确认弹窗取消不落库、MCP 授权回归均通过；详见 `CHANGELOG.md` 1.2.2。

## 1.2.7 Web 界面规范化收口与五态全覆盖

- **颜色单一来源**：新增 `frontend/admin/src/styles/palette.ts` 与 `tokens.css --color-palette-*`（401 项一一对应、门禁校验），迁移 247 个 `.vue` 中 2110 处裸 hex；`main.ts` 注册 `$palette` 全局属性，`types/palette.d.ts` 提供模板类型；`src/**/*.vue` 裸 hex 计数 0。
- **FMS 移动端筛选行**：新增 `useMediaQuery`；`ToolHeader.vue` 在 ≤1024px 不再挂载 FMS 账套选择器，顶栏所有操作项 44×44；`FmsAccountSetSwitch.vue` 增加 `variant: 'header' | 'filter'`，`AppView.vue` 在 FMS 路由且窄屏时渲染「当前账套 + 会计期间」筛选行（下拉 44px）。
- **超宽屏最大宽**：`tokens.css` 新增 `--layout-content-max-width: 2080px`；`AppView.vue` 增加 `.v-app-view__inner` 居中容器，≥2560 内容最大 2080px 居中，1920 及以下保持流体。
- **展示页主色统一**：`docs/showcase/index.html` 升 v1.2.7，强调色由 `#2f5bea` 统一品牌主色 `#2157ac`（按钮渐变 `#2b63b8 → #2157ac`、图标 / 阴影 / 选中态同步），暗色区焦点环保留 `#9bc0ff`，页脚与移动端卡片补充 44px / FMS 筛选行 / 五态描述。
- **五态基础设施**：新增 `utils/uiFeedback.ts`（错误按失败请求 URL 精确清除）、`AppFeedback/NetworkStatusBar.vue`、`AppFeedback/RouteErrorBoundary.vue`、`TableEmptyState/index.vue`（全局注册，支持默认插槽保留业务化空态）；axios 上报 offline / timeout / forbidden / error；`permission.ts` 对已注册模块未授权路径重定向 `/403?from=<path>`；`AppView` 挂载全局条 / 错误边界 / `v-loading` 文案并支持 `app:refresh-view` 重挂载当前页。
- **全量覆盖**：212 个 `<el-table>`（180 个文件、215 个 `#empty` 插槽）注入 `TableEmptyState`；156 个菜单叶子路由（119 个表格 + 37 个非表格）逐条纳入 `docs/ui-audit/v1.2.7-five-state-matrix.md`。
- **版本与门禁**：版本统一升至 1.2.7；`DESIGN.md` 更新至 v1.1（EX-003 / EX-007 解决、EX-004 FMS 例外移除、EX-001 / EX-005 收敛为 palette 命名 Token）；`scripts/check-ui-design.py` 扩展至 palette 同源、零裸 hex、全量表格五态、FMS 响应式、2080 最大宽、五态矩阵与展示页主色校验。无新表、无新迁移、无新增依赖，全库 244 张表、MCP 工具 61 个。验收见 `docs/ui-audit/v1.2.7-design-standardization.md`。

## 1.2.6 Web 界面设计规范落地与展示页规范化

- **设计契约**：新增根目录 `DESIGN.md`（v1.0，覆盖设计原则、Token 三层、布局栅格、响应式设备矩阵、组件规范、页面模板、数据五态、文案术语、WCAG 2.2 AA、动效、主题、图标图片、工程质量、验收矩阵、交付文档、例外登记与变更记录），作为唯一设计契约；细化标准 `docs/ui-navigation-standard.md`、`docs/ui-responsive-standard.md` 继续作为测量记录。
- **Token 单一来源**：`frontend/admin/src/styles/symi-tokens.css` 更名为 `tokens.css` 并补齐语义层（`--color-*` / `--text-*` / `--space-*` / `--radius-*` / `--shadow-*` / `--duration-*` / `--z-*` / 布局变量），浅色/深色与品牌白标自动继承；历史 `--symi-*` 保留为语义别名，修正暖米色表面（`#f5f2ec/#fffdf9`）与全站冷灰白卡片不一致、卡片圆角 14px 与 8px 混用；全局焦点环改用 `--color-focus-ring`。
- **后台首屏与异常页**：`frontend/admin/index.html` 改为 `lang="zh-CN"`、`theme-color #2157ac`、加载态 `role="status"`/`aria-live="polite"`、品牌兜底色与 `prefers-reduced-motion` 停止旋转、`noscript` 提示；品牌配置加载后同步 `meta[name=theme-color]`；403/404/500 异常页改用语义 `h1`/`main`/`role="alert"` 与三段式指引文案；仅在 `/fms` 路由渲染账套选择器（释放非 FMS 页 140px 顶栏占位），非 FMS 页 ≤1024px 顶栏 44×44，登录页 ≤1024px 控件 44px 且最小字号 12px，弹窗/抽屉页脚与表单控件 ≤1024px 44px。
- **云端展示页**：`docs/showcase/index.html` 版本更新为 v1.2.6、数据表口径 `241 → 244`；补齐触控目标 44px（菜单、按钮、复制、灯箱关闭）、场景自适应焦点环、移动导航点击外部/失焦关闭并归还焦点、复制命令 `aria-live` 反馈、灯箱 `aria-describedby`、Tab 面板 `tabindex` 与方向声明、页脚设计规范入口；展示页 token 镜像登记为 EX-002。
- **门禁与验收**：新增 `scripts/check-ui-design.py` 并接入 `.github/workflows/ci.yml`，校验 `DESIGN.md` 章节、`tokens.css` 必有 token、VERSION/README/CHANGELOG/展示页版本一致、后台首屏无障碍与展示页 244 表口径；无新表、无新迁移、无新增依赖，全库 244 张表、MCP 工具 61 个。验收结果与改前改后对照见 `docs/ui-audit/v1.2.6-design-standardization.md`。

## 1.2.5 伙伴需求通用化补齐与宽屏响应式收口

- **需求审查**：伙伴原始需求材料留在仓库外独立目录（不进仓库、不复制原始 CSV/身份信息），按 `docs/partner-requirements-matrix.md` 完成 53 条（C01–C28 / S1–S10 / SEG-001–003 / CUST-001–003 / X1–X9）与「板块 / 路由 / API / 表」的逐条匹配；基线已实现 4、部分 33、缺失 13、定制 3。
- **数据库**：新增幂等迁移 `backend/sql/migrations/1.2.5.sql` 并同步 `backend/sql/init/03-schema.sql`：新表 `crm_follow_record`（客户跟进记录）、`fin_receivable_plan`（应收台账）、`prj_change_order`（项目变更单）；`crm_customer` 增 `lost_reason / lost_note / lost_time`；`crm_aftersale` 增 `product_id / sn / device_model / install_location / warranty_end_date / is_second_visit`；全库 241 → **244** 张表；菜单 900650「变更单」、901520「应收台账」及子权限/超管授权幂等插入。
- **客户管理**：新增 `/saas/customer/follow/list|create|delete`、`/saas/customer/lose`、`/saas/customer/lose/stat`、`/saas/customer/follow/overdue`；客户列表新增跟进抽屉、流失标记、丢单原因分析、超期跟进弹窗与「丢单原因」列；超期未跟进客户并入既有提醒扫描。
- **财务管理**：新增应收台账 `/saas/finance/receivable/page|summary|get|create|update|receive|cancel|delete`，支持定金/进度款/尾款/其他节点、待收/部分收款/已收清/已取消状态机、收款登记与账龄 5 桶；新页面 `/fms/receivable`。
- **项目管理**：新增变更单 `/saas/project/change-order/page|get|create|update|submit|confirm|reject|cancel|delete`，支持增项/减项/换品牌/其他、明细 JSON、草稿→待客户确认→已确认/已拒绝/已取消；新页面 `/project/change-order`。
- **方案与售后**：新增 `POST /saas/plan/copy`（方案另存为新方案，复用房间/明细并重新算价，客户端可覆盖名称/客户）与方案列表/交付卡入口；售后工单表单/详情/列表补设备序列号、设备型号、安装位置、保修截止、产品编号、二次上门。
- **布局与图表**：修复 `DonutChart` 内层容器 0 高导致工作台/售后/首页环形图无 canvas 不绘制；≤1024px 表格横向滚动条常显（滚动本身沿用 Element Plus 内层横滚）；新增 `docs/ui-responsive-standard.md`，2560/1920/1440/1024/768/390 复测无页面级横向溢出。
- **隐私与边界**：矩阵与代码/文档/菜单/种子均无线下伙伴名称、人名、城市、电话或原始 CSV 内容；渠道分成/返利/工资表/店租均摊/IM 群连接器/三生态对比模板/体验厅话术绑定等列为定制不纳入开源；后续通用候选在矩阵第 4 节登记。
- **版本与验证**：版本升至 1.2.5；无新增依赖、MCP 工具仍 61 个。真实接口+数据库闭环 28/28、无头 Chrome 新页面多断点验证全通过，详见 `CHANGELOG.md` 1.2.5。

## 1.2.4 管理后台导航与顶栏 UI 重构

- **范围**：仅前端管理后台布局与样式/文案（`ToolHeader`、`Menu`、`Breadcrumb`、`UserInfo`、`SearchTrigger`、`brand.css`、`var.css`、`locales`），不改后端菜单表、权限数据与板块归属；无新表、无新迁移、无新增依赖。
- **顶栏**：操作项统一 36×36px、间距 4px、图标 18px 居中、分隔线 + 胶囊用户区、右留白 12px；设置/经营助手改原生 button + aria-label；无 IM 路由的死入口改为 `/agent/chat` 经营助手页。
- **侧栏**：`ungrouped` 首页置顶；分组标题为无业务图标栏目小标题（12px/600/30px，组间分隔线）；一级 44px/14px/16px、二级 38px/13px/40px、三级 34px/12px/64px、四级 88px，二级及以下隐藏图标；移除全局 `!important` 缩进覆盖与父级灰底，仅当前页主色浅底 + 3px 指示条；侧栏宽 220px（折叠 64px）。
- **无障碍与响应式**：子菜单标题 `role=button`/`tabindex=0`/`aria-expanded`/`aria-controls`，菜单项 `aria-current=page`，支持 Enter/Space/ArrowLeft 与 Enter 导航；`:focus-visible` 焦点环；`prefers-reduced-motion` 关闭过渡；≤1024 隐藏设置/全屏/字号/语言，≤640 财务账套 140px 不裁切，移动抽屉选页自动收起。
- **标准与验证**：量化标准见 `docs/ui-navigation-standard.md`；无头 Chrome 三套验证 36/36、30/30、9/9 全通过。

## 1.2.3 收口与跨端对齐

- **A/B 跨端契约只读核对（A 1.8.0）**：B 的 `POST /api/orders/intake`（`rawInput 10–4000 / clientRequestId<=80 / source=oss / sourceRef<=200`）与 A 的 Zod schema 覆盖一致，A 对 `source` 无枚举白名单、非空即建档；`POST /api/orders/{id}/draft-plan` 返回 `orderId / planId / status / deduped` 与 B 解析一致（A 同步出稿、默认 60s 超时，`generating` 时 B 不落库重试安全）；A 草稿未发布无公开封面字段，B `plan_main.ai_cover_url` 为空属预期且管理端仅在存在封面时渲染 `<img>`（无破图）；`aiWebUrl` 指向 A 工作台内部路由 `/plan?id=<id>&source=oss`，需 A 登录态与权限，不是客户公开分享链接（`source` 参数当前被 A 忽略、无害）。服务账号 Key 需具 `order:write` 与 `content:read`（另含 `content:generate` 更佳），契约边界已写入 `docs/deployment.md` 第 10 项。两侧板块边界无重叠、不共库、不做双向同步。
- **生产运行加固**：`logback-spring.xml` 的 `maxFileSize / maxHistory / totalSizeCap` 支持 `LOG_ROLLING_MAX_FILE_SIZE / LOG_ROLLING_MAX_HISTORY / LOG_ROLLING_TOTAL_SIZE_CAP` 环境变量覆盖（默认严格保持 10MB / 7 天 / 300MB），`deploy/prod/docker-compose.yml` 仅在显式设置时透传、`deploy/.env.example` 补充注释；`nginx.prod.conf.template` 按 `HTTPS_PORT`（compose 透传，默认 443）生成 301 `Location`，非标端口保留 `:端口`、标准 443 不输出 `:443`；`deploy/prod/README.md` 新增正式 HTTPS 证书签发 / 续期 / 替换 / 权限检查章节与 v1.2.3 隔离实测记录。隔离 prod 栈小阈值实测触发切档与总量回收、两端口 301 实测通过（见 `docs/runtime-log-disk-audit.md` §10）。
- **测试与验证码开启路径**：修复 `backend/yudao-module-system/src/test/resources/sql/create_tables.sql` 的 `system_oauth2_client` 表缺 `user_id` 列（对齐 init schema 与 `OAuth2ClientDO.userId`），`yudao-module-system` 559 项 / `infra` 410 项 / `saas` 252 项 / `fms` 295 项测试全绿；临时注入 `CAPTCHA_ENABLE=true` 实测 `/system/captcha/get` 返回 `token / originalImageBase64 / jigsawImageBase64 / secretKey` 非空、登录缺验证码 `code=400`、伪造验证码 `code=1002000004` 与 `/check` 拒绝逻辑；默认关闭态保持无验证码且容器 `/tmp` 无 `+~JF*` 字体缓存；开启态 anji 初始化无条件加载字体会常驻 1 份约 12.85MB 字体缓存（JDK 长生命周期 Font，无法安全消除），作为选择开启验证码的已知边界记录，不改变默认关闭。
- **交互缺陷修复（真实浏览器复核）**：`frontend/admin/src/views/saas/product/ImageManager.vue` 移除与 Vue 3 不兼容的 Vue 2 版 `vuedraggable` 2.24.3，改为原生 HTML5 拖拽 + 自研 pointer 手柄拖拽（不新增依赖）；实测 2 张临时图片卡片与 `<img>` 正常渲染，拖拽后 `PUT /product/image/sort` 1 次并持久化新顺序。`frontend/admin/src/views/saas/project/TaskBoard.vue` 为任务卡新增 pointer/touch 拖拽手柄（桌面原生 DnD 保留），390 触屏 CDP 拖动任务从「待处理」到「进行中」触发 `update-status` 1 次、列计数 `14/1/9 → 13/2/9` 且无报错 / 无横向溢出，验后恢复原状态。其余扩大交互回归（24 路由 × 双视口、3D 降级、设计器缩放/平移、mock A 无封面弹窗、MCP edu 开关）见交互验收报告。
- **开源规范与边界**：B 侧 README / LICENSE / NOTICE / THIRD-PARTY-NOTICES / SECURITY / CONTRIBUTING / CODE_OF_CONDUCT / Issue 与 PR 模板 / Dependabot / CI 与上游核对工作流均已齐备，合规自查结论在 `docs/license-audit.md`、`docs/content-audit.md` 与 `THIRD-PARTY-NOTICES.md`，不盲目复制 A 侧独立合规文件；PostgreSQL 以容器镜像方式使用、不分发二进制，暂不随附版权文件。无新表、无新迁移、无新增依赖，MCP 工具仍 61 个。
