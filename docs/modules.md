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

## 前端保留的上游源码说明

`frontend/admin/src/views` 与 `src/components` 中仍保留少量上游 MIT 源码：

- `views/bpm/model/form/PrintTemplate`：rich-text 编辑器的 wangEditor 插件（`components/Editor` 直接引用），不是工作流页面；
- `views/fms`：财务管理页面，后端 `yudao-module-fms` 已构建，属于正式板块。

商城 / 会员 / 支付 / 报表页面、`api/mall|member|pay`、`store/modules/mall`、`DiyEditor`、`AppLinkInput` 与对应静态路由已在 1.0.4 删除；未使用的 26 个 npm 依赖同步移除，构建产物不再为这些页面生成 chunk。
