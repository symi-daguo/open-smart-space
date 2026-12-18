# 许可与素材审查记录

审查日期：2026-12-18（v1.0.0 开源前复核；v1.0.1 数字孪生模块新增复核；v1.0.2 办公家具 CC0 素材新增复核；v1.0.3 HTML 交互 PPT 与 3D 快照导出复核）。范围：项目许可证、后端依赖、前端依赖、字体、图标、图片、第三方模板、3D 场景与素材。

## 结论摘要

| 类别 | 结论 |
|---|---|
| 项目自有代码许可 | **AGPL-3.0**（强 copyleft，含网络使用条款 §13）：分发、修改、商用或通过网络提供服务都必须开源衍生作品；上游 MIT 组件（ruoyi-vue-pro、yudao-ui-admin-vue3、house-plan-designer）保留 MIT 声明，与 AGPL-3.0 兼容 |
| 后端框架与依赖 | 上游 ruoyi-vue-pro（MIT）；主要依赖 Apache-2.0 / BSD / MIT；个别弱 copyleft 或双许可（jsqlparser LGPL-2.1/Apache-2.0、aspectjweaver EPL、jaxb EDL/EPL），以未修改二进制使用，风险低 |
| 管理端前端 | yudao-ui-admin-vue3（MIT）；npm 依赖以 MIT/ISC/Apache-2.0/BSD 为主，无 GPL/AGPL；dompurify、lightningcss 为 MPL-2.0（文件级弱 copyleft，未修改） |
| 设计器 | `public/plan-studio` 为 house-plan-designer，MIT（Copyright (c) 2026 ZWD11），已随附 `LICENSE.txt` |
| 字体 | Noto Sans SC（SIL OFL 1.1，随附 `OFL.txt`）用于导出；业务界面使用系统字体栈；未使用需单独授权的商业字体 |
| 图标 / 图片 | 默认 Logo/favicon 与 `public/social/*.svg` 为自绘；上游第三方示例图与表情包已删除或替换为自绘占位；上游 SVG 图标随 MIT 使用，支付渠道商标仅作方式指示 |
| 表单系统（TDuck） | 授权不明（无源码、无 LICENSE、前端产物含 TinyMCE LGPL 等）→ **已剥离** |
| 小程序模板（saas-uniapp） | 37/38 个 uni_modules 无许可声明、含来源不明字体与表情 → **已排除** |
| 3D 数字孪生模块（v1.0.1） | 全部为项目原创代码（AGPL-3.0）；仅使用项目既有 `three.js` 0.187（MIT）及其自带 `GLTFLoader` / `GLTFExporter` / `RoomEnvironment` / `BufferGeometryUtils`（MIT，随 three 包分发）；贴图、家具、光晕/气流/窗帘效果全部运行时程序化生成，无外部 HDR、模型、图片或字体；规划规格包 `docs/ha-digital-twin/` 仅保留原创规格与 Schema，第三方视频截图/链接/作者/品牌信息已移除 |
| 办公家具 3D 素材（v1.0.2） | `frontend/admin/public/twin-models/office/` 精选自 3dassets.dev **Downtown Office Interiors** 资产包（26 个 GLB，约 2.3 MB，46,994 三角），上游许可元数据为 **CC0 1.0 Universal**（公有领域，可商用、修改、再分发，无需署名；上游标注 AI 辅助生成，已在套件 README 与 NOTICE 如实注明）；已随附 `LICENSE-CC0.txt` 与逐模型 `manifest.json`（来源页面 URL 可追溯）；与 AGPL-3.0 兼容；未引入其他第三方模型/贴图/字体 |

| HTML 交互 PPT / 3D 快照（v1.0.3） | 全部为项目原创代码（AGPL-3.0）：`PlanReader.vue` 16:9 舞台、`DeckTwinSlide.vue` 3D 交互页、`deviceModels.ts` 造型变体、后端快照校验/PPTX 嵌入与 `plan-deck` 离线快照均未复制第三方代码或素材；HTML PPT 选型阶段仅调研公开开源项目（reveal.js MIT、Slidev MIT、PPTist AGPL-3.0、PptxGenJS MIT 等）的设计思路与许可，未引入其代码/运行时/依赖，未新增 npm/Maven 依赖与第三方模型 |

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

## 后续新增素材要求

1. 新增字体 / 图标 / 图片必须确认可再分发许可（OFL / MIT / Apache-2.0 / CC0 等），并在 `NOTICE` 登记来源与许可。
2. 不引入与 AGPL-3.0 不兼容的第三方依赖；新增 npm / Maven 依赖后需审计许可并在 `NOTICE` 登记。
3. 不引入无法证明再分发权的第三方打包产物或商业插件。
