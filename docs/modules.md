# 板块归属与许可审查

开源版对原内部版本的每个板块做了归属与许可核对，原则：**自研板块以 AGPL-3.0 发布并与明确 MIT 许可的上游组件融合（MIT 与 AGPL-3.0 兼容）；第三方授权不明、素材许可不完整或未启用的模块剥离/移除**。

## 已融合（保留）

| 板块 | 代码位置 | 归属 / 许可 |
|---|---|---|
| 客户管理 | `backend/.../saas/{controller,service}/customer`、`frontend/admin/src/views/saas/customer` | 自研，AGPL-3.0 |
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
| Agent 授权 | `.../agent`、`views/saas/agent` | 自研，AGPL-3.0 |
| 教务 / 评分 / 核销 / 抽奖 | `.../edu`、`.../scoring`、`.../verify`、`.../mkt`、`views/saas/edu` | 自研，AGPL-3.0 |
| 平台白标 | `.../brand`、`views/saas/brand`、`frontend/packages/theme` | 自研，AGPL-3.0 |
| 组织架构 / 模块管理 | `.../node`（dept）、`.../system`、`views/saas/{system,module}` | 自研，AGPL-3.0 |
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

## 前端保留的上游源码说明

`frontend/admin/src/views` 与 `src/components` 中仍保留上游 MIT 仓库的部分未启用页面源码（如 `mall/`、`member/`、`pay/`、`bpm/` 等）以维持上游组件（如 DIY 编辑器）可编译；这些页面**不在默认菜单中**，其对应后端模块未打包，调用会返回 404。如需进一步精简可在后续版本移除对应组件引用。
