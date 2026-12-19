# Open Smart Space · 开放智能空间平台

**版本 1.0.9** · 面向智能家居与门店连锁场景的开源一体化运营平台：客户、产品、方案设计与 3D 演示、电子合同、项目施工、库存、采购、财务、售后、设备 IoT、知识库、Agent 授权、教务与活动、数据看板，以及可配置的白标品牌。

> 本仓库是**独立开源版本**：不以任何商业品牌作为默认值，不含第三方商业模块或个人 / 生产数据。
> 默认品牌为中性占位「智能空间平台 / 平台」，可在后台「平台设置 → 品牌白标」中修改，产品代码不依赖任何品牌字面量。

[![License: AGPL v3](https://img.shields.io/badge/License-AGPL_v3-blue.svg)](LICENSE)
[![Version](https://img.shields.io/badge/version-1.0.9-informational.svg)](CHANGELOG.md)

## 功能板块

| 板块 | 路由前缀 | 说明 |
|---|---|---|
| 客户管理 | `/customer` | 客户池（关键字支持名称 / 手机号 / 编号 / 公司名）、离职转移、预约、渠道、自定义字段、组织数据权限；**客户全景**抽屉（一次看完该客户的方案 / 合同 / 项目 / 售后 / 设备与关键金额，5 张表固定 5 次查询，手机号脱敏） |
| 产品库 | `/product` | 价格等级、客户 / 公司产品库、图片、点位图标、3D 模型资产 |
| 方案报价 | `/plan` | 户型设计器、点位图、墙体、模板、报价、演示、交付册、导出（PPTX / PDF） |
| 方案演示 | `/plan/viewer`、`/plan-view/`、`/plan-deck/`、`/plan-show/` | 2D / 等轴测 / 3D / 数字孪生演示：多楼层、12 类子系统、实时特效、GLB+TwinManifest 往返；家居 / 办公双风格自动布置与顶部中央空调机电（CC0 办公家具套件按需加载）、内置两层总部办公示例；**HTML 交互 PPT**（16:9 固定画布缩放、每层 3D 实景交互页、设备造型选择与动作联动、键盘/触屏/全屏）；客户链接看实时交互（接入 HA 控制真实设备，未接入本地虚拟演示），可导出固定 PPTX（含 3D 快照）与离线演示册（自动预热 3D 静态快照，未翻到 3D 页也能抓到实景画面） |
| 电子合同 | `/contract` | 模板、签署、印章（PDFBox 生成与签名）；演示模板显式标识并带中文水印，正式使用前替换底稿与印章 |
| 项目管理 | `/project` | 项目、任务、巡检、签到、文档、验收；**板块联动**「验收通过 → 回访工单」 |
| 库存管理 | `/stock` | 仓库、批次、出入库（手工入库可关联已审核采购单并回写收货数量）、盘点、序列号 |
| 采购管理 | `/purchase` | 供应商、要货、备货、采购单、批次 |
| 财务管理 | `/fms` | 凭证、账簿、报表、结账（上游 fms 模块）及项目收支 |
| 数据统计 | `/stats` | 工作台、经营看板、客户 / 项目 / 采购 / 库存 / 财务 / 售后统计、大屏（空态引导、配置菜单权限与默认 11 张卡片） |
| 售后管理 | `/aftersale` | 工单、类型、解决方式、成本与结算；接收板块联动自动建单（来源=项目转售后 / 内部创建，备注写明触发规则） |
| 设备管理（IoT） | `/iot` | HA 实例、设备、场景、告警、空间、frp、授权（自研，非上游 IoT 模块）；**板块联动**「严重告警 → 售后工单」 |
| 知识库 | `/kb` | 文档解析（Tika）、切片、向量化、问答；无 embedding 配置时自动降级关键词检索（中文 2-gram + 词频排序），旧文档提示「需重建」并可一键补写向量 |
| Agent 授权 | `/agent` | API Key、策略、审计、大模型配置、对话网关；**MCP 服务端**（`POST /admin-api/saas/agent/mcp`，双协议 2026-07-28 / 2025-11-25），工具按「Key 授权 ∩ 板块开关」实时收窄，内置 37 个工具并标注所属板块；**工具授权总览**（只读视图：每个工具的站内助手白名单 / API Key 授权 / 所属板块开关三层合一） |
| 教务管理 | `/edu` | 课程、班级、学员、报名、讲师、排课、考勤、评分、核销、抽奖 |
| 能力诊断 H5 | `/diagnosis/` | 10 题经营能力诊断与雷达图报告 |
| 宣传落地页 | `/promo/` | 纯静态介绍页 |
| 平台白标 | `/platform` | 品牌名、Logo、主题色、主题包、知识库配置 |
| 组织架构 | `/org` | 部门树、用户授权、模块开关 |

## 技术栈（最新稳定版）

| 层 | 技术 | 版本 |
|---|---|---|
| 后端语言 | Java | 25 LTS |
| 后端框架 | Spring Boot | 4.1.2 |
| ORM | MyBatis-Plus | 3.5.18.1 |
| 数据库 | PostgreSQL（pgvector） | 18 |
| 缓存 | Redis | 8.2 |
| 前端 | Vue 3 / TypeScript / Vite | 3.5.47 / 6.0.3 / 8.4.4 |
| UI | Element Plus | 2.14.9 |
| 3D | three.js | 0.187.0 |
| 包管理 | Node / pnpm | >= 26（验证用 26.15.0）/ 12.18.0 |
| Agent 协议 | Model Context Protocol（MCP） | 2026-07-28 + 2025-11-25 兼容 |
| 上游基线 | ruoyi-vue-pro（yudao）`v2026.11(jdk25)` + yudao-ui-admin-vue3 `v2026.11` | MIT |

## 目录结构

```
open-smart-space/
├── README.md / LICENSE / NOTICE / CHANGELOG.md / VERSION
├── CONTRIBUTING.md / SECURITY.md
├── .gitattributes / .gitignore
├── .github/                             GitHub 配置
│   ├── workflows/ci.yml                 后端 Maven 构建 + 管理端 / 诊断 H5 构建
│   ├── ISSUE_TEMPLATE/                  bug_report.md、feature_request.md
│   └── PULL_REQUEST_TEMPLATE.md
├── docs/                                项目文档
│   ├── architecture.md                  架构、模块边界、多租户与免登录边界
│   ├── modules.md                       板块归属与许可审查矩阵
│   ├── license-audit.md                 依赖 / 字体 / 素材许可审查记录
│   ├── deployment.md                    生产部署检查清单
│   ├── development.md                   开发指南与数据库变更约定
│   ├── upstream-sync.md                 芋道上游同步策略、保留模块清单与合并记录
│   ├── upstream-baseline.json           上游基线（tag / commit / 发布日），供检查脚本读取
│   ├── agent-mcp.md                     MCP 接入：协议版本、RPC 方法、错误码、工具目录与板块门禁
│   ├── 3d-digital-twin.md               3D 数字孪生：技术栈对比、家居/办公双风格、顶部机电、契约、交互与验证
│   └── ha-digital-twin/                 数字孪生立项规格包（TwinManifest 0.2.0 Schema 与 UI 规格，已脱敏）
├── backend/                             后端（Maven 多模块，JDK 25，端口 48080）
│   ├── pom.xml                          聚合根（revision = 1.0.9）
│   ├── LICENSE                          上游 ruoyi-vue-pro 的 MIT 许可
│   ├── config/
│   │   └── application-local.yaml.example   本地配置模板（仅占位，无密钥）
│   ├── sql/init/                        数据库初始化脚本（按编号顺序导入）
│   │   ├── 01-upstream.sql              上游基线：表结构（49 张）+ 系统字典 + 基础配置
│   │   ├── 02-quartz.sql                Quartz 表结构（11 张）
│   │   ├── 03-schema.sql                业务表结构（157 张，含索引与注释）
│   │   └── 04-seed.sql                  种子数据：菜单（842 条）/ 角色 / 租户 / 管理员 / 中性品牌
│   ├── sql/migrations/                  增量迁移（幂等，up.sh 每次启动按文件名顺序执行；1.0.4.sql 板块开关、1.0.6.sql 板块联动、1.0.7.sql 基础主数据补齐与 FMS 序列、1.0.8.sql 关键词检索 / 采购收货回写 / 演示种子与授权）
│   ├── yudao-dependencies/              依赖版本 BOM（Spring Boot / MyBatis-Plus / Hutool 等）
│   ├── yudao-framework/                 公共框架 starter 集合
│   │   ├── yudao-common                 通用工具与基础模型
│   │   ├── yudao-spring-boot-starter-web / security / mybatis / redis / websocket
│   │   ├── yudao-spring-boot-starter-biz-tenant / biz-data-permission / biz-ip
│   │   ├── yudao-spring-boot-starter-job / mq / monitor / protection / excel / elasticsearch
│   │   └── yudao-spring-boot-starter-test
│   ├── yudao-module-system/             用户、角色、菜单、租户、字典、日志（上游 MIT）
│   ├── yudao-module-infra/              文件、代码生成、定时任务、配置、日志（上游 MIT）
│   ├── yudao-module-fms/                财务管理（上游 MIT）
│   ├── yudao-module-saas/               ★ 自研业务模块（AGPL-3.0）
│   │   └── src/main/
│   │       ├── java/cn/iocoder/yudao/module/saas/
│   │       │   ├── controller/admin/    管理端 REST 接口（22 个子域：customer/product/plan/contract/project/stock/purchase/finance/aftersale/iot/kb/agent/edu/scoring/verify/mkt/stats/screen/pay/brand/system/wanshifu；agent/AgentMcpController 为 MCP JSON-RPC 入口）
│   │       │   ├── service/             业务服务（与 controller 子域对应；agent/mcp/AgentMcpService 负责协议与工具发现，agent/gateway/handler/*Tool 为工具执行器；customer/CustomerOverviewService 客户全景聚合，linkage/* 板块联动规则与独立事务建单，agent/AgentAccessOverviewService 工具授权总览）
│   │       │   ├── dal/                 MyBatis-Plus DO / Mapper / TypeHandler
│   │       │   ├── framework/           模块内配置（module 板块注册表与门禁、kb、wxpay、wanshifu、mybatis、web、scheduling）
│   │       │   ├── finance/ iot/ purchase/ stock/ stats/ enums/ util/ tool/
│   │       │   └── 单元测试位于 src/test（28 个测试类）
│   │       └── resources/               fonts/（Noto Sans SC + OFL.txt）、sql/（可选运维脚本）
│   └── yudao-server/                    启动模块（YudaoServerApplication、application.yaml、application-local.yaml、Dockerfile）
├── frontend/                            前端
│   ├── package.json / pnpm-workspace.yaml / pnpm-lock.yaml / .nvmrc
│   ├── packages/
│   │   ├── theme/                       默认品牌与设计令牌（brand.ts、tokens.ts、base.css）
│   │   ├── shared/                      预留共享包占位
│   │   └── ui/                          预留 UI 包占位
│   ├── admin/                           管理后台（Vue 3 + TypeScript + Vite 8 + Element Plus 2.14）
│   │   ├── src/views/saas/              自研业务页面（aftersale/agent/brand/contract/customer/edu/iot/kb/module/plan/product/project/purchase/screen/stats/stock/system；customer/CustomerOverviewDrawer.vue 客户全景抽屉；module 板块管理含「板块联动」卡片；agent/key 含 MCP 接入卡片、工具板块列与 AccessOverviewDialog.vue 工具授权总览）
│   │   ├── src/views/saas/plan/share/   ★ 客户分享页与交互式 HTML PPT（index.vue 分享页、PlanReader.vue 16:9 舞台/翻页/全屏/快照导出、DeckTwinSlide.vue 3D 实景交互页、ShareStage/ShareDeck/ShareQuote/SharePrintSheet）
│   │   ├── src/views/saas/plan/twin/    ★ 3D 数字孪生（TwinManifest 0.2.0 契约 / 校验 / 导出、TwinScene、TwinStage、TwinInspector）
│   │   │   ├── deviceModels.ts          设备 3D 造型目录（灯光/空调/窗帘多造型）与本地偏好持久化
│   │   │   ├── materials.ts / geometry.ts / furniture.ts / rig.ts   程序化材质（木纹/瓷砖/地毯/墙漆/气流）、薄墙与压条/踢脚/门窗细节、家具家电与设备特效
│   │   │   ├── autoLayout.ts            风格识别（家居/办公）与自动家具家电/办公工位摆放
│   │   │   ├── ceiling.ts               办公风顶部机电（保温风管/水管/桥架/灯带/风口气流/机柜）
│   │   │   ├── officeKit.ts             CC0 办公家具 GLB 套件懒加载、材质合并与碰撞
│   │   │   └── officeDemo.ts            内置两层总部办公示例（540㎡ + 360㎡，107 个本地模拟点位）
│   │   ├── src/api/saas/                自研业务 API 封装（含 module 板块开关、agent MCP 工具目录类型）
│   │   ├── src/utils/moduleFilter.ts    板块开关：按租户状态过滤路由与侧边栏
│   │   ├── src/views/fms/               财务页面（上游 MIT）
│   │   ├── src/                         其余上游管理端源码（components/layout/router/store/styles/utils 等）
│   │   ├── public/                      静态资源与独立单页
│   │   │   ├── plan-studio/             户型设计器（house-plan-designer，MIT，含 LICENSE.txt）
│   │   │   ├── twin-models/office/      办公家具 CC0 套件（26 个 GLB + manifest.json + LICENSE-CC0.txt，约 2.3 MB，按需加载）
│   │   │   ├── plan-deck/ plan-show/ plan-view/ immersive/   方案 2D / 等轴测 / 3D 演示册（plan-deck 含在线 3D iframe 懒加载、快照 PPTX 导出与离线 3D 快照）
│   │   │   ├── score/ game/ draw/       评分 / 活动 / 抽奖页面
│   │   │   ├── social/                  自绘社交卡片与图标
│   │   │   └── logo-mark*.png favicon.* 中性 Logo 与图标
│   │   ├── immersive/                   沉浸式演示页源码（构建后输出到 public/immersive）
│   │   └── build/                       Vite 构建配置
│   └── apps/
│       ├── diagnosis/                   能力诊断 H5（Vue 3 + Vite，base=/diagnosis/）
│       ├── promo/                       宣传落地页（纯静态）
│       └── mobile/                      小程序端占位（开源版不包含小程序）
├── deploy/
│   ├── .env.example                     生产环境变量模板
│   └── local/                           本地开发 / 验证编排（4 容器）
│       ├── compose.local.yml            PostgreSQL 18 + Redis 8.2 + 后端 + nginx（端口 25432 / 26379 / 28080 / 28081）
│       ├── nginx.local.conf             静态资源 + /admin-api 反代 + /diagnosis/ + /promo/
│       ├── config/                      本地包外配置（application-local.yaml、logback-local.xml）
│       ├── up.sh                        一键初始化 + 启动（幂等，不删数据）
│       ├── verify.sh                    只读验收断言（容器 / 资源 / 日志 / HTTP / 登录 / 品牌 / 库表）
│       ├── README.md                    本地栈说明
│       └── .env.local.example           本地口令模板（.env.local 由 up.sh 生成，不入库）
└── scripts/
    ├── verify-schema.py                 校验 DO 注解与库表 / 租户忽略表一致性
    ├── check-upstream.py                检查芋道上游是否有影响保留模块的新提交
    └── product-3d/                      产品 3D 模型批量生成
        ├── build_product_models.py      Blender 无头参数化建模脚本
        └── products.example.json        清单示例
```

## 演示数据说明

种子与本地演示包含以下**中性占位数据**，仅用于开箱体验，生产部署前请按业务替换或删除：

- **演示客户 / 项目 / 设备**：客户 107001「演示·云栖样板间」（手机号 `13800000001` 为占位号码，非真实用户）、项目 107001、空间 107001、虚拟网关实例 107001（`virtual://ha-demo`，不连接真实 Home Assistant）、设备 107401 / 107402 与严重级告警规则 107001「演示·温度超阈值严重告警」；演示温度默认可触发告警联动，生产请停用或改阈值。
- **售后类型与板块联动**：演示售后类型 107151「演示·标准售后」；联动规则 107161 `alert.aftersale`「严重告警 → 售后工单」开箱启用并指向 107151，107162 `acceptance.followup`「验收通过 → 回访工单」默认关闭；不需要时在「板块管理 → 板块联动」中关闭。
- **合同演示模板与印章**：模板 107001「演示·智能家居系统安装服务合同模板」内置占位 PDF 底稿（带中文「演示模板 DEMO」水印、占位字段 partyA / projectName / contractAmount / signDate）与印章 107201「演示·合同专用章」，不含真实合同条款与正式印鉴；正式使用前请在「电子合同 → 合同模板」新建/编辑模板并替换 PDF 底稿，在「印章管理」上传启用正式印章，再停用演示模板与印章。
- **大屏默认卡片**：11 条 `screen_widget_config`（ID 107301~107311）对应大屏默认展示卡片，可在「大屏配置」逐项编辑名称/排序/数据范围/开关；全部关闭后大屏显示空态引导。
- **本地开发额外演示资料**：本地环境可能保留产品 990001~990013、方案 990001 等演示资料；`04-seed.sql` 仅包含系统菜单 / 角色 / 品牌 / FMS 基础科目与上述中性演示数据，不包含真实客户、合同或生产数据。重置本地演示库可执行 `cd deploy/local && docker compose -f compose.local.yml --env-file .env.local down -v && bash up.sh`（会删除本机数据卷，请先确认无需要保留的数据）。
- **上线前必做**：修改默认管理员 `admin / admin123` 密码；替换白标品牌、演示合同模板与印章；按需关闭/调整演示联动规则与演示客户/设备；生产环境请勿暴露本地默认端口与演示分享 token。

## 快速开始（本地 Docker）

前置：Docker Desktop、JDK 25、Node >= 26 与 pnpm >= 12.18。

```bash
# 1) 构建后端（约 1-2 分钟）
cd backend
JAVA_HOME=/path/to/jdk-25 mvn -B -DskipTests -Dmaven.test.skip=true package
cd ..

# 2) 构建前端
cd frontend/admin && pnpm install && pnpm build:prod && cd ../..
cd frontend/apps/diagnosis && pnpm install && pnpm build && cd ../../..

# 3) 初始化数据库并启动（PostgreSQL 25432 / Redis 26379 / 后端 28080 / nginx 28081）
cd deploy/local
bash up.sh
bash verify.sh
```

- 访问：<http://127.0.0.1:28081/>，默认管理员 `admin` / `admin123`（仅本地演示，生产部署请立即修改）。
- 详细说明见 `deploy/local/README.md` 与 `docs/deployment.md`。

## 板块与许可审查

开源版对每个板块做了许可与归属核对，**表单中心（第三方 TDuck 表单引擎）与微信小程序模板已剥离**，商城 / 会员 / 支付 / 工作流 / 报表等未启用的上游模块已从后端构建中移除；完整矩阵与依据见 [`docs/modules.md`](docs/modules.md) 与 [`docs/license-audit.md`](docs/license-audit.md)。

## 许可

本项目自有代码以 **[GNU Affero General Public License v3.0（AGPL-3.0）](LICENSE)** 发布：

- 任何人分发、修改、商用或**通过网络向他人提供本软件服务**时，都必须以 AGPL-3.0 开源其衍生作品（包括修改后的源代码），并保留本项目的版权与许可声明。
- 不允许将本项目改编为闭源版本，也不允许私有化部署后不再开源其衍生作品。

上游 MIT 组件（ruoyi-vue-pro、yudao-ui-admin-vue3、house-plan-designer 等）仍适用其原有 MIT 许可（与 AGPL-3.0 兼容），第三方组件、字体与素材的许可与署名见 [NOTICE](NOTICE)。