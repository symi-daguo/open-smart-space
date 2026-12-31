# 许可与素材审查记录

审查范围：项目许可证、后端依赖、前端依赖、字体、图标、图片、第三方模板、3D 场景与素材。按版本累计复核：v1.0.0 开源前复核；v1.0.1 数字孪生；v1.0.2 办公家具 CC0 素材；v1.0.3 HTML 交互 PPT 与 3D 快照；v1.0.14 本地 HA 容器栈；v1.0.16 内容合规（日期 / 第三方品牌词 / 脱敏）专项复核；v1.0.18 产品中心（TinyPinyin 拼音引擎）；v1.0.19 智能接待与客户旅程；v1.0.20 接待复盘 / 提成 / 票据 OCR；v1.0.24 仓库洁净与合规复核。

## 结论摘要

| 类别 | 结论 |
|---|---|
| 项目自有代码许可 | **AGPL-3.0**（强 copyleft，含网络使用条款 §13）：分发、修改、商用或通过网络提供服务都必须开源衍生作品；上游 MIT 组件（ruoyi-vue-pro、yudao-ui-admin-vue3、house-plan-designer）保留 MIT 声明，与 AGPL-3.0 兼容 |
| 后端框架与依赖 | 上游 ruoyi-vue-pro（MIT）；主要依赖 Apache-2.0 / BSD / MIT；个别弱 copyleft 或双许可（jsqlparser LGPL-2.1/Apache-2.0、aspectjweaver EPL、jaxb EDL/EPL），以未修改二进制使用，风险低 |
| 管理端前端 | yudao-ui-admin-vue3（MIT）；npm 依赖以 MIT/ISC/Apache-2.0/BSD 为主，无 GPL/AGPL；DOMPurify（经 `vue-dompurify-html` 引入）为 MPL-2.0（文件级弱 copyleft，未修改） |
| 设计器 | `public/plan-studio` 为 house-plan-designer，MIT（Copyright (c) 2026 ZWD11），已随附 `LICENSE.txt` |
| 字体 | Noto Sans SC（SIL OFL 1.1，随附 `OFL.txt`）用于导出；业务界面使用系统字体栈；未使用需单独授权的商业字体 |
| 图标 / 图片 | 默认 Logo/favicon 与 `public/social/*.svg` 为自绘；上游第三方示例图与表情包已删除或替换为自绘占位；上游 SVG 图标随 MIT 使用，支付渠道商标仅作方式指示 |
| 表单系统（TDuck） | 授权不明（无源码、无 LICENSE、前端产物含 TinyMCE LGPL 等）→ **已剥离** |
| 小程序模板（saas-uniapp） | 37/38 个 uni_modules 无许可声明、含来源不明字体与表情 → **已排除** |
| 3D 数字孪生模块（v1.0.1） | 全部为项目原创代码（AGPL-3.0）；仅使用项目既有 `three.js` 0.187（MIT）及其自带 `GLTFLoader` / `GLTFExporter` / `RoomEnvironment` / `BufferGeometryUtils`（MIT，随 three 包分发）；贴图、家具、光晕/气流/窗帘效果全部运行时程序化生成，无外部 HDR、模型、图片或字体；规划规格包 `docs/ha-digital-twin/` 仅保留原创规格与 Schema，第三方视频截图/链接/作者/品牌信息已移除 |
| 办公家具 3D 素材（v1.0.2） | `frontend/admin/public/twin-models/office/` 精选自 3dassets.dev **Downtown Office Interiors** 资产包（26 个 GLB，约 2.3 MB，46,994 三角），上游许可元数据为 **CC0 1.0 Universal**（公有领域，可商用、修改、再分发，无需署名；上游标注 AI 辅助生成，已在套件 README 与 NOTICE 如实注明）；已随附 `LICENSE-CC0.txt` 与逐模型 `manifest.json`（来源页面 URL 可追溯）；与 AGPL-3.0 兼容；未引入其他第三方模型/贴图/字体 |

| HTML 交互 PPT / 3D 快照（v1.0.3） | 全部为项目原创代码（AGPL-3.0）：`PlanReader.vue` 16:9 舞台、`DeckTwinSlide.vue` 3D 交互页、`deviceModels.ts` 造型变体、后端快照校验/PPTX 嵌入与 `plan-deck` 离线快照均未复制第三方代码或素材；HTML PPT 选型阶段仅调研公开开源项目（reveal.js MIT、Slidev MIT、PPTist AGPL-3.0、PptxGenJS MIT 等）的设计思路与许可，未引入其代码/运行时/依赖，未新增 npm/Maven 依赖与第三方模型 |
| 本地 HA 容器栈编排（v1.0.14） | `deploy/ha-stack/` 四服务 compose 编排、环境变量模板、运维 / 健康检查 / 备份 / 引擎切换 / 权限修复 / 清理 / MQTT 初始化脚本与 systemd unit。编排布局与脚本骨架参考一个 MIT 许可的开源 HA 栈整合实现（版权归原作者，MIT 声明要点见根目录 `THIRD-PARTY-NOTICES.md`）；脚本按本仓库规范重写，未复制其品牌资产、截图、fixture、CI 配置或变更历史；未新增 Maven / npm / Python 依赖，未打包第三方模型 / 贴图 / 字体；运行时镜像来自 Home Assistant、Eclipse Mosquitto、Node-RED 与 home-assistant-matter-hub 上游项目，许可以上游为准 |
| 内容合规专项（v1.0.16） | 全仓（后端 saas / 前端 / SQL / 文档 / 部署脚本 / 非 saas 上游模块）逐板块核对硬编码日期、第三方品牌词与敏感信息：自有代码、注释、接口示例（`@Schema`）、演示页面中的具体日期改为格式占位或中性表述；第三方品牌词改为中性描述（「智能音箱」「语音助手 TTS」「群机器人 Webhook」「86 型智能开关」等）；MCP 协议版本常量保留在协议协商代码内（规范版本标识，非日期），页面 / 文档 / 指南改为自动协商说明；数据库审计时间戳、版权年份、NOTICE 中 MIT 上游署名与上游必要的第三方集成代码（华为云短信、钉钉调试短信、社交登录等）按原样保留；新增 `scripts/check-content-hygiene.py` 作为可重复的内容合规门禁；未新增依赖、未引入任何第三方素材 |

## 处理记录

- 删除管理端未引用的第三方头像、真人照片、风景图与微信 logo 图片。
- 48 张客服聊天表情统一替换为自绘中性占位图；钉钉/企业微信与商城卡片外部图床链接改为本地自绘 SVG。
- 删除 OPPO Sans 字体文件（样式已使用系统字体栈）。
- 删除上游 `.image/` 截图目录。
- 删除应用配置中的第三方测试账号 appid/secret 与个人署名，改为环境变量占位。
- 删除真实业务数据、演示账号与第三方品牌种子。
- v1.0.0 复核：`01-upstream.sql` 移除上游演示账号 / 租户 / 邮箱 / 手机号 / 短信与邮件通道密钥 / 社交登录凭据 / 演示菜单与定时任务 / 演示表数据；`04-seed.sql` 补充清理语句并重建中性初始数据（管理员、租户、部门、OAuth2 客户端、4 个有效定时任务）。
- v1.0.0 复核：内部项目前缀已统一改为中性 `oss-*`（本地存储键、示例型号与测试夹具）。
- v1.0.1 复核：新增 3D 数字孪生模块，自研实现并复用既有 three.js 0.187（MIT），未新增 npm/Maven 依赖与任何第三方素材；已从 `docs/ha-digital-twin/` 移除全部第三方视频截图、逐帧拆解文档、视频链接、作者与品牌信息（仅保留脱敏后的通用规格文档与 TwinManifest 0.2.0 Schema）。
- v1.0.3 复核：新增 HTML 交互 PPT（PlanReader / DeckTwinSlide）、设备 3D 造型选择（程序化几何）、3D 快照校验与 PPTX 导出、plan-deck 在线 3D iframe / 离线快照，全部为本项目原创（AGPL-3.0）；未新增 npm/Maven 依赖、第三方模型/贴图/字体；未复制闭源项目或任何第三方源码，技术选型调研仅参考公开开源项目（MIT / AGPL 等）的设计思路，未引入其运行时；快照仅接受前端产生的 JPEG/PNG 且经严格字节/尺寸校验，不落盘不受信任文件。
- v1.0.2 复核：新增办公家具 GLB 套件（26 个模型，CC0-1.0，来源 3dassets.dev Downtown Office Interiors，已保留 `LICENSE-CC0.txt`、`README.md` 与 `manifest.json` 来源记录）；其余家居家具、建筑细节、顶部机电、贴图均为项目原创程序化生成；未新增 npm/Maven 依赖；本仓库与新增素材中不含闭源项目代码/模型/品牌/个人隐私信息。
- v1.0.14 复核：新增 `deploy/ha-stack/` 本地 HA 容器栈编排（Home Assistant / Mosquitto / Node-RED / Matter Hub 四服务）；编排布局与脚本骨架参考 MIT 许可的开源整合实现，版权归属与许可要点已登记根目录 `THIRD-PARTY-NOTICES.md` 与 `NOTICE`；未复制品牌资产、文档截图、测试夹具、CI 工作流或变更历史；未新增 Maven / npm / Python 依赖，未入库模型权重、贴图、字体或商业插件；令牌与 MQTT 密码仅存运行时 `.env` 与 0600 文件，不入库。
- v1.0.19 复核：智能接待工作台、需求确认单、接待转写适配与客户旅程为自研功能与自研界面；未新增 Maven / npm / Python 依赖，未引入第三方界面、素材、字体、图标或品牌；新增三张业务表与迁移脚本为自研结构。
- v1.0.20 复核：接待复盘、销售提成规则 / 结算 / 明细与票据 OCR 记录为自研功能与自研界面；未新增 Maven / npm / Python 依赖，未引入第三方界面、素材、字体、图标或品牌；新增五张业务表与迁移脚本为自研结构。
- v1.0.18 复核：产品中心与报价增强（系列 / 规格 / 套餐 / 拼音检索 / 批量改价与审计）为自研功能与自研界面；新增后端依赖 `com.github.promeg:tinypinyin:2.0.3`（Apache-2.0，作为 Hutool 拼音引擎），未新增前端依赖；未引入第三方界面、素材、字体、图标或品牌；新增数据库表与迁移脚本为自研结构。
- v1.0.17 复核：3D 空间页待处理优先交互增强（状态筛选、虚拟灯组标签、汇总条待绑定入口、空态导入引导）为纯前端自研布局与文案；未引入任何第三方截图、品牌素材、字体、图标、移动端模板或新依赖；未新增数据库表与迁移脚本。
- v1.0.16 复核：全仓逐板块清理硬编码日期与第三方品牌词（后端 saas 各板块、前端与沉浸式演示页、SQL 注释与种子、文档 / 部署脚本 / 示例数据）；MCP 协议版本标识保留在协议协商代码，展示层改为自动协商；上游 MIT 代码中的必要第三方集成与署名保留；脱敏扫描未见真实密钥、令牌、客户隐私或内网地址；新增内容合规扫描脚本；未新增 Maven / npm / Python 依赖。

## 后续新增素材要求

1. 新增字体 / 图标 / 图片必须确认可再分发许可（OFL / MIT / Apache-2.0 / CC0 等），并在 `NOTICE` 登记来源与许可。
2. 不引入与 AGPL-3.0 不兼容的第三方依赖；新增 npm / Maven 依赖后需审计许可并在 `NOTICE` 登记。
3. 不引入无法证明再分发权的第三方打包产物或商业插件。
- v1.0.21 复核：项目水电交底、调试、验收与交付资料清单为自研功能与自研界面；未新增 Maven / npm / Python 依赖，未引入第三方界面、素材、字体、图标或品牌；新增 1 张业务表与迁移脚本为自研结构。
- v1.0.22 复核：获客活动、经营地图聚合与 PWA manifest / Service Worker 为自研代码；未新增依赖，未引入第三方界面、素材、字体、图标或品牌；Service Worker 不缓存业务接口。
- v1.0.23 复核：混合检索与引用溯源字段、5 个 Agent 写入工具均为自研代码，复用现有业务 Service；未新增依赖、未新增表、未引入第三方界面/素材/品牌。
- v1.0.24 复核：删除未引用的第三方打包产物目录 `frontend/admin/src/components/Tinyflow/`（无 LICENSE/NOTICE 登记且全仓无引用，消除许可归属缺口）与上游遗留死素材（`public/ajreport/`、`public/diy-defaults/`、未引用音频与图片、`map/json/china.json`）；清理运行配置中的上游个人邮箱与品牌占位；未新增业务依赖，未引入第三方素材。
- 第三方依赖补充登记（v1.0.24）：`org.lionsoul:ip2region`（Apache-2.0，IP 城市定位数据库 `ip2region.xdb`）与 `modood/Administrative-divisions-of-China`（行政区划数据集，随上游 `01-upstream.sql` 保留），已在 `THIRD-PARTY-NOTICES.md` 与 `NOTICE` 登记。
- v1.0.25 复核（README 预览补充）：`docs/images/` 下 5 张界面预览截图均取自本项目本地演示环境的自研 Web 界面与程序化 3D 场景，未引入第三方图片、字体、图标、模型或品牌素材；随仓库按 AGPL-3.0 分发。
- v1.1.0 复核：新增 / 更新的 6 张界面截图（`preview-dashboard`、`preview-global-search`、`preview-project-overview`、`preview-project-board`、`preview-project-timeline`、`preview-project-cards`）均取自本项目本地演示环境自研 Web 界面；项目封面为程序化 SVG 线稿，未引入外部图片、图标库、字体或第三方品牌素材；无新依赖。
- v1.1.1 复核：数据范围 / 越权修复、权限降级、最近访问与移动端布局均为自研代码，无新 Maven / npm / Python 依赖；新增 `docs/images/preview-mobile-workbench.png` 取自本项目本地演示环境自研 Web 界面，未引入外部图片、图标、字体、模型或第三方品牌素材；原有截图与程序化占位封面许可不变。

## v1.1.2 离线依赖许可复核

### 扫描方法与限制

- **后端**：离线解析 `backend/**/pom.xml` 声明的依赖条目，对照本地 `~/.m2/repository` 中各构件 POM 的 `<license>` 标签归类；未联网核对 SPDX 全称，未枚举完整传递依赖树。
- **前端**：离线遍历 `frontend/admin/node_modules/**/package.json` 的 `license` / `licenses` 字段归类；`node_modules` 为本次本地安装快照。
- **限制**：本地 m2 未缓存的构件、由 BOM 管理版本的内部模块、未下载到本地的依赖在本次扫描中标记为「未解析」，结论以完整构建环境的实际打包产物为准；本次扫描不替代商业许可证法务意见。
- 原始扫描输出：`/tmp/v112_license_scan.log`。

### 后端结论

- 声明依赖条目 148；本地 m2 可解析许可 39 条，许可分布以 Apache-2.0、BSD、MIT、ISC 为主。
- **未发现** AGPL-3.0 / SSPL / CPAL / Commons Clause 等强传染性或限制性许可证进入自研代码。
- 需关注条目：
  - `jakarta.servlet:jakarta.servlet-api`：双许可 **EPL 2.0 / GPL-2.0 with Classpath Exception（CPE）**。仅以未修改的二进制依赖形式使用，类路径例外使应用无需开源；与既有弱 copyleft 条目（jsqlparser LGPL-2.1/Apache-2.0 双许可、aspectjweaver EPL、jaxb/istack EDL/EPL）同口径登记。
  - `com.oracle.database.jdbc:ojdbc8` / `ojdbc-bom`：Oracle Free Use Terms and Conditions（FUTC）。在 `yudao-spring-boot-starter-mybatis` 中为 `<optional>true</optional>` 驱动；本项目运行时只打包 PostgreSQL 驱动，Oracle 驱动不随运行时分发。
- 未解析条目 110 条：含 `cn.iocoder.boot` 内部模块、Spring AI / BOM 管理构件，以及本地未下载的构件（ureport2、dashscope-sdk-java、weixin-java-pay、alipay-sdk-java 等上游模块引用）；这些由上游框架 / 对应业务模块管理，本次未改动后端依赖声明。其中 `jimureport` / `ureport2` 仅在 `yudao-dependencies` BOM 中做版本管理，无其他模块 POM 实际引用，不进入 saas 自研打包产物。

### 前端结论

- 包条目 838；许可分布：MIT 668、ISC 77、Apache-2.0 24、BSD-2-Clause 18、BSD-3-Clause 13、BlueOak-1.0.0 9、MIT-0 3、MPL-2.0 2，其余为 0BSD / PSF-2.0 / Unlicense / CC0 / CC-BY-4.0 等宽松许可。
- **未发现** AGPL / GPL / SSPL / CPAL 包。
- 需关注条目：
  - MPL-2.0 2 个：DOMPurify 族（经 `vue-dompurify-html` 引入），文件级弱 copyleft，未修改源码。
  - `caniuse-lite`：**CC-BY-4.0**（署名要求），browserslist 生态数据；分发时按 CC-BY-4.0 保留署名声明。
  - `bpmn-js`（Camunda Services GmbH）：package.json 标注「SEE LICENSE IN LICENSE」，其 LICENSE 为 MIT 式宽松许可，但保留**水印条款**——渲染图中的 bpmn.io 回链水印不得移除或遮盖；该组件位于上游流程设计器目录，本次未改动。
  - `vue3-print-nb`：package.json 缺 license 字段，但随包 `LICENSE` 标注 MIT License（Copyright (c) 2021 kxlee）。
  - 14 个未标注条目为 pnpm 虚拟子路径包（rxjs / htm 子路径等）、上游 `jsoneditor` 示例目录与类型 shim；不进入业务打包产物，父包许可以各自仓库为准。
- 其余工作区：`apps/diagnosis` 仅依赖 vue（MIT）、vite（MIT）；`apps/mobile` 无业务运行时依赖；`packages/*` 为内部共享包。

### 素材与字体复核（v1.1.2）

- 字体：Noto Sans SC（SIL OFL 1.1，随附 `OFL.txt`）；业务界面使用系统字体栈，未打包商业字体。
- 图标 / Logo / 社交占位 SVG：自绘中性图标；上游 SVG 图标随 MIT 仓库使用，支付渠道图形仅作方式指示。
- 3D 素材：`twin-models/office/` 26 个 GLB 为 CC0-1.0（3dassets.dev Downtown Office Interiors，已附来源记录）；其余家具 / 贴图 / 光效为运行时程序化生成。
- 图片元数据：50 张栅格图片（PNG/JPG）经 Pillow 与原始块扫描，均无 EXIF、GPS、软件 / 作者 / 版权 / 描述文本块；`srgb`、`transparency`、JFIF 密度为渲染必需属性，予以保留（详见 `docs/content-audit.md` v1.1.2 节）。

### v1.1.8 复核
- 本版本未新增 Maven / npm 运行时依赖、未引入依赖升级；新增 `crm_requirement.plan_id` 迁移、需求转方案草稿接口、接待工作台按钮与 MCP 工具不改变依赖许可矩阵。

### v1.1.7 复核
- 本版本未新增 Maven / npm 运行时依赖、未引入依赖升级；演示名称与 OpenAPI 示例值统一、README / 官网文案软化、截图与构建产物复核及历史重置均不改变依赖许可矩阵。

### v1.1.6 复核
- 本版本未新增 Maven / npm 运行时依赖、未引入依赖升级；全历史隐私治理、提交元数据门禁与全板块验证不改变依赖许可矩阵。

### v1.1.5 复核
- 本版本未新增 Maven / npm 运行时依赖、未引入依赖升级；主题设置色块回显与菜单联动修复、Dependabot 改为禁用自动版本更新 PR、版本文档同步均不改变依赖许可矩阵。

### v1.1.4 复核
- 本版本未新增 Maven / npm 运行时依赖、未引入依赖升级；AGPL 入口组件化、接口文档应用层兜底与 Dependabot 策略调整不改变依赖许可矩阵。

### v1.1.3 复核

- 本版本未新增 Maven / npm 运行时依赖，版本号与生产部署模板、CI 配置调整不改变依赖许可矩阵。
- 为满足 AGPL-3.0 §13（网络交互用户获取对应源代码），登录页页脚与后台页脚新增“源代码 / AGPL-3.0 许可”固定入口，默认链接公开仓库与 `LICENSE`，可通过 `VITE_APP_SOURCE_URL` 覆盖为部署者自建公开源码地址；不引入第三方代码、字体、图片或素材。
- 生产模板关闭接口文档与敏感监控端点、nginx 边缘 404 / HSTS / `server_tokens off` 属于配置加固，不改变许可与归属。

## 许可证头门禁（v1.2.0 B-2）

### 命令与用法

- 检查模式（默认，只读；列出缺失文件并以退出码 1 失败）：
  ```
  python3 scripts/check-license-headers.py
  ```
- 幂等补齐（已有 SPDX 头部的文件不重复添加）：
  ```
  python3 scripts/check-license-headers.py --fix
  ```
- 脚本纯 Python 标准库，无新增依赖；枚举范围为 git 已跟踪文件 ∪ 未被 gitignore 排除的未跟踪文件，自动跳过 `target/`、`node_modules/`、`dist-*/` 等构建产物。

### 扫描范围与头部格式

仅扫描以下自有目录（递归，仅 `.java` / `.vue` / `.ts`）：

- `backend/yudao-module-saas/`
- `backend/yudao-server/`
- `frontend/admin/src/views/saas/`
- `frontend/admin/src/api/saas/`
- `frontend/apps/diagnosis/src/`

头部要求：

- Java / TS：文件顶部块注释，含 `Copyright (c) 2026 安徽肆米智能科技有限公司` 与 `SPDX-License-Identifier: AGPL-3.0-only`；
- Vue SFC：文件最顶部 HTML 注释（在 `<template>` / `<script>` 之前），版权行与 SPDX 标识同上。

### AGPL / MIT 边界

- 上述自有代码以 AGPL-3.0-only 发布，头部标识与根目录 `LICENSE` 一致。
- 上游 MIT 代码保持原样、不扫描、不加头：`backend/yudao-framework/`、`backend/yudao-module-system/`、`backend/yudao-module-infra/`、`backend/yudao-module-fms/`，以及 `frontend/admin/src` 下非 `saas/` 目录；其 MIT 署名以上游 `NOTICE` / 上游文件内声明为准。
- 二进制资源（字体、GLB、图片、jar 等）与文档、SQL、部署脚本不在本头部门禁范围。

### CI 位置

- GitHub Actions 工作流 `.github/workflows/ci.yml` 的 `hygiene` job 中，紧接 Release privacy gate 之后执行 `License header gate (AGPL self-owned sources)` 步骤，命令为 `python3 scripts/check-license-headers.py`；新增自有源码缺少头部时该步骤失败。


### v1.2.2 补充说明（验证码字体临时文件修复）

- 为解决默认关闭验证码时上游服务加载 TTF 字体导致容器 `/tmp` 残留 `+~JF*.tmp` 的问题，在 `backend/yudao-module-system/` 内新增 `captcha/core/DisabledCaptchaService.java`（带 AGPL-3.0-only 与版权头）并局部修改 `captcha/config/YudaoCaptchaConfiguration.java`；该目录整体仍沿用上游 MIT 声明与既有文件头，`scripts/check-license-headers.py` 的扫描范围与结果不变（0 缺失）。
- 其余新增自有源码（`frontend/admin/src/views/saas/iot/space3d/webglSupport.ts`、`webglSupport.spec.ts`）已纳入许可证头范围并通过门禁。

### v1.2.3 补充说明（A/B 契约对齐与交互修复）

- 本轮未新增第三方依赖、未升级依赖版本（`pom.xml` / `package.json` 仅版本号与既有配置字段变化；`ImageManager.vue` 移除 Vue 2 版 `vuedraggable` 引入但保留 `package.json` 既有依赖声明，拖拽改用原生 HTML5 + pointer 实现）。
- 修改的既有自有源码 `ImageManager.vue`、`TaskBoard.vue` 保留 AGPL-3.0-only 头；新增/修改的测试资源 `backend/yudao-module-system/src/test/resources/sql/create_tables.sql` 属上游 MIT 测试目录，仅补列对齐 schema，不改许可证声明。
- 开源规范清单核对：README / LICENSE / NOTICE / THIRD-PARTY-NOTICES / SECURITY / CONTRIBUTING / CODE_OF_CONDUCT / Issue 与 PR 模板 / Dependabot / CI 与上游核对工作流齐备；未额外复制 A 侧独立合规文件或 PostgreSQL 版权文件（容器方式使用、不分发二进制）。
