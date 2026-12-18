# Changelog

本文件记录本立项规格包的版本里程碑；实际功能实现随 Open Smart Space 根目录版本迭代（见根 [`CHANGELOG.md`](../../CHANGELOG.md)）。

## [0.2.0] — 2026-12-18 · 完整交互、多端与数据契约

> 状态：立项规格包 V0.2.0；已随 Open Smart Space v1.0.1 脱敏并入。

- `docs/13_MULTIPLATFORM_AND_DATA_CONTRACT.md`：多端矩阵（HA 面板 / PWA / Capacitor / Tauri）、Shell 边界、前后端 API 契约、HA Recorder 数据库映射与开源工程规范。
- `docs/06_3D_SCENE_AND_UI_SPEC.md`：浅色全屏 3D 布局、TwinEffects（视锥/气流/灯光/路径/告警）、Camera/Light/Climate Inspector 规格、多端响应式与设计 Tokens、性能预算。
- `docs/07_DATA_MODEL.md` + Schema：TwinManifest 升级为 `0.2.0`，新增 `ui`、`camera`/`valve` 适配器；示例扩展为 2 层、4 房间、3 相机、19 节点、16 绑定、3 动作。
- `docs/05_HOME_ASSISTANT_INTEGRATION.md`：认证资产 API、`camera`/`valve` 适配器、灯光色相/色温/亮度与暖通能力映射。
- 其余文档同步版本、需求范围、路线图与风险台账。
- 脱敏处理（随 Open Smart Space v1.0.1）：移除全部第三方视频链接、作者/品牌信息、截图与逐帧拆解记录，仅保留通用产品需求、架构、UI 规格与数据契约。

## [0.1.0] — 2026-12-18 · 立项规格包

- 建立 13 篇立项文档：立项摘要、产品范围、系统架构、技术栈、HA 集成、3D 与 UI 规格、数据模型、路线图、开发部署与 CI、风险与待确认问题、多端与数据契约。
- `schemas/twin-manifest.schema.json`：TwinManifest 的 JSON Schema（draft 2020-12）。
- `templates/twin-manifest.example.json`：包含 4 个房间、16 个节点、14 条实体绑定的最小完整示例。
- 明确边界：UI 与数据契约为原创设计，不复制任何第三方代码、模型、截图、Logo 或商标素材。