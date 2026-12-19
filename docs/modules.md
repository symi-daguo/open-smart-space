# 板块归属与许可审查

开源版对原内部版本的每个板块做了归属与许可核对，原则：**自研板块以 AGPL-3.0 发布并与明确 MIT 许可的上游组件融合（MIT 与 AGPL-3.0 兼容）；第三方授权不明、素材许可不完整或未启用的模块剥离/移除**。

## 已融合（保留）

| 板块 | 代码位置 | 归属 / 许可 |
|---|---|---|
| 客户管理 | `backend/.../saas/{controller,service}/customer`、`frontend/admin/src/views/saas/customer` | 自研，AGPL-3.0（含客户全景跨模块聚合 `CustomerOverviewService` 与 `CustomerOverviewDrawer.vue`） |
| 产品库 | `.../product`、`views/saas/product` | 自研，AGPL-3.0（含 3D 模型表 `prd_product_3d_model`） |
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
| 平台支付（自研） | `.../saas/.../pay`（`PayController` / `SaasPayOrder`） | 自研，AGPL-3.0（微信支付 v3 协议自实现，无付费 SDK） |

## 已剥离 / 移除

| 内容 | 原因 | 处理 |
|---|---|---|
| 表单中心（TDuck 表单引擎） | 第三方快照前端（无 LICENSE、无完整源码）、后端为定制 jar、镜像不在仓库，社区版/商业版均无法证明再分发权；前端产物含 TinyMCE（LGPL）等第三方组件 | 删除后端 `formcenter` 包、前端 `views/saas/form-center` / `api/saas/form-center` / `TduckShareRedirect.vue`、路由与免登录白名单、环境变量、数据库 `form_webhook_log` 表与相关 SQL、本地 `/form-center` iframe 菜单 |
| 微信小程序模板（`saas-uniapp`） | 第三方 sheep 模板（MIT 文件）但 37/38 个 `uni_modules` 无许可声明、含来源不明图标字体与表情素材，且依赖已移除的 mall/member/pay 模块 | 整体排除 |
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

### Agent 工具矩阵（1.0.5）

MCP 服务端把工具按板块归属，授权与开关取交集。完整协议、错误码与客户端配置见 [`agent-mcp.md`](agent-mcp.md)。

| 板块 | 工具数 | 代表工具 |
| --- | ---: | --- |
| 客户管理 | 3 | `customer.query` / `customer.create` / `customer.update` |
| 产品库 | 3 | `product.query` / `product.model.list` / `product.model.ingest` |
| 方案报价 | 11 | `plan.floorplan.query` / `plan.design.apply` / `plan.design.share` |
| 电子合同 | 1 | `contract.query` |
| 项目管理 | 1 | `project.query` |
| 采购管理 | 1 | `purchase.order.query` |
| 库存管理 | 1 | `stock.query` |
| 设备管理 | 5 | `device.query` / `device.control` / `scene.dispatch` |
| 安装维修 | 1 | `aftersale.ticket.query` |
| 财务管理 | 1 | `finance.voucher` |
| 数据统计 | 1 | `stats.overview.query` |
| 品牌知识库 | 1 | `kb.search` |
| 教务管理 | 7 | `edu.course.query` / `scoring.result.query` / `verify.code.consume` |

合计 37 个工具。核心板块（系统管理、基础设施、组织架构、平台设置）不暴露业务工具；`agent` 板块自身也不下放工具，避免通过模型修改授权绕过审计。

## 跨模块聚合与板块联动（1.0.6）

| 能力 | 入口 | 说明 |
| --- | --- | --- |
| 客户全景 | `GET /admin-api/saas/customer/overview?id=`（权限 `saas:customer:query`） | 5 张表各 1 次查询聚合方案 / 合同 / 项目 / 售后 / 设备；手机号脱敏；跨部门按「客户不存在」处理 |
| 联动规则配置 | `GET /admin-api/saas/module/linkage/list`（登录可读）、`PUT /admin-api/saas/module/linkage/update`（权限 `system:menu:update`） | 规则来自 `LinkageRuleRegistry`，默认全部关闭；开启必须选定启用中的售后类型；依赖板块关闭时不可开启也不触发 |
| 验收通过 → 回访工单 | `acceptance.followup`，依赖 `project` + `aftersale` | 验收确认通过且为通过态时触发，来源=项目转售后、一般紧急度 |
| 严重告警 → 售后工单 | `alert.aftersale`，依赖 `iot` + `aftersale` | 告警扫描落库 `level >= 3（严重）` 的设备事件时触发，来源=内部创建、紧急；警告 / 提醒不建单 |
| 工具授权总览 | `GET /admin-api/saas/agent/tool/access-overview`（权限 `saas:agent:tool:query`） | 只读聚合 37 个工具的板块开关 / 站内助手白名单 / API Key 授权 |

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
