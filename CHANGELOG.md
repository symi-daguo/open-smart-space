# Changelog

本项目遵循 [语义化版本](https://semver.org/lang/zh-CN/)。

## 1.0.1 (2026-12-18)

数字孪生能力融合（小版本迭代；不改变主版本号）：

- **3D 数字孪生视图**：方案演示页新增「孪生」模式（`frontend/admin/src/views/saas/plan/twin/`），浅色全屏 3D 户型舞台，多楼层切换、4 模块胶囊导航（设备/环境/能源/安防）、左侧 12 类子系统栏与分类清单、楼层 SVG 缩略图卡、设备搜索（`Ctrl/Cmd+K`）。
- **设备交互与实时状态**：TwinInspector 支持灯光（开关/亮度/色温/色相预设）、暖通（模式/温度/风速/风向）、窗帘、开关、摄像头（本地模拟明示）、传感器/门锁/阀门只读等；控制统一走 `PUT /admin-api/saas/plan/designer/item/control`，持久化 `plan_item.local_state`（jsonb）并同步 3D 状态；免登录分享页使用本地模拟并明示。
- **动态特效与渲染**：PMREM `RoomEnvironment`、程序化 CanvasTexture PBR 材质（木地板/瓷砖/光晕/气流/窗帘）、ACESFilmic、PCFSoft 阴影、静态几何合并、灯光光晕、空调气流、摄像头视锥、告警/聚焦环、路径流光、窗帘开合；按需渲染、质量档位、DPR/阴影降档、完整 `dispose`。
- **漫游与剖切**：第一人称漫游（WASD/方向键 + 拖动环视 + 触屏方向盘 + 2D 墙体/家具碰撞），一键剖切/完整墙高切换与复位视角。
- **模型往返（TwinManifest 0.2.0）**：由现有户型设计数据自动生成孪生清单（无需 Blender）；支持本地导出 `scene.glb + twin.json`、导入 GLB+TwinManifest（按 `mesh_node` 绑定设备、schema 校验与诊断定位）、恢复自动户型、渲染诊断面板（Draw calls/三角形/几何体/纹理/质量档）。
- **技术方案**：对比 `docs/ha-digital-twin`（React+R3F 立项方案，无运行时代码）与既有闭源商业演示方案（Three.js 0.187，写实渲染最佳但闭源不可复用），定案为「TwinManifest 0.2.0 契约 + 项目既有 Vue 3 + Three.js 0.187 原生实现 + 独立重写的程序化 PBR/漫游技术」，不引入 React/R3F 与新依赖，不复制闭源代码与素材，详见 `docs/3d-digital-twin.md`。
- **全屏与快捷键修复**：方案演示页改为全屏 fixed 布局（兼容后台菜单 Layout 包裹，修复底部视角条裁切）；孪生搜索在捕获阶段处理 `Ctrl/Cmd+K`，避免与全局菜单搜索冲突。
- **文档**：新增 `docs/3d-digital-twin.md`；README 目录结构补充 `twin/` 模块与数字孪生文档；`docs/ha-digital-twin/` 立项规格包脱敏（移除全部第三方视频截图、链接、作者/品牌信息与逐帧拆解记录，仅保留原创规格与 TwinManifest 0.2.0 Schema）。
- **许可合规**：孪生模块为项目原创（AGPL-3.0），仅使用项目既有 three.js 0.187（MIT）及其自带 addons，无外部 HDR/模型/贴图/字体素材；`docs/license-audit.md` 已登记。
- **版本统一**：`VERSION`、Maven `revision`、前端各 `package.json` 统一升至 `1.0.1`。
- **本地验证**：管理端生产构建通过；真实后端 + PostgreSQL + nginx 的 Playwright 全链路 E2E 55 项检查全部通过、0 页面错误/0 console.error（覆盖控制落库、多楼层、搜索、漫游、剖切、GLB+TwinManifest 导出/导入/恢复、非法清单诊断、2D 回退、移动端布局）。

## 1.0.0 (2026-12-18)

首个正式开源版本（v1.0.0）：

- **许可证变更为 AGPL-3.0**：任何分发、修改、商用或通过网络提供本软件服务的行为，都必须以 AGPL-3.0 开源其衍生作品；上游 MIT 组件（ruoyi-vue-pro / yudao-ui-admin-vue3 / house-plan-designer）保留原 MIT 声明（见 `NOTICE`）。
- **全面脱敏**：清理上游演示账号、租户、邮箱、手机号、短信 / 邮件 / 社交登录示例密钥、示例菜单与定时任务，以及内部项目前缀（本地存储键与示例型号统一改为中性 `oss-*`）；`01-upstream.sql` 仅保留表结构、字典与基础配置，初始数据统一由 `04-seed.sql` 生成。
- **版本统一**：`VERSION`、Maven `revision`、前端各 `package.json` 统一为 `1.0.0`。
- **文档完善**：README 补充完整目录结构与许可说明，更新技术栈版本（Node >= 26、pnpm 12.18.0）；issue / CI 配置对齐。
- **本地验证**：JDK 25 + Spring Boot 4.1.2 后端构建、管理端与诊断 H5 生产构建、Docker Compose 本地栈（PostgreSQL 18 / Redis 8.2 / 后端 / nginx）四容器验收通过，库表与 DO 一致性校验 0 差异。

## 0.1.0 (2026-12-18)

首个开源预发布版本：

- 从内部版本拆分为无品牌默认值的独立开源项目，全新 git 历史。
- 保留自研业务板块（客户 / 产品 / 方案与 3D 演示 / 合同 / 项目 / 库存 / 采购 / 财务 / 统计 / 售后 / IoT / 知识库 / Agent / 教务 / 诊断 / 宣传 / 白标 / 组织）。
- 剥离授权不明的第三方表单系统（TDuck）与许可不完整的小程序模板；移除未启用的上游模块（mall / member / pay / bpm / report / ai / erp / wms / pms 等）。
- 后端精简为 `system / infra / saas / fms` 四个业务模块；数据库初始化整理为 4 个文件（上游基线、Quartz、业务结构、种子）。
- 上线中性品牌默认值（`智能空间平台 / 平台`），本地默认账号 `admin / admin123`。
- 新增 LICENSE、NOTICE、CONTRIBUTING、SECURITY、模块与许可审查文档、GitHub CI。