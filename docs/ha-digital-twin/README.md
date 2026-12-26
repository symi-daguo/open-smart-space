# HA Digital Twin Home — 数字孪生智能家居立项规格包（脱敏版）

> **版本**：V0.2.0（立项文档包，已随 Open Smart Space v1.0.1 并入并脱敏）  
> **定位**：数字孪生能力的前期产品与技术规格参考；**实际实现**位于 Open Smart Space 管理端 `frontend/admin/src/views/saas/plan/twin/`，架构与用法见 [`../3d-digital-twin.md`](../3d-digital-twin.md)。  
> **合规声明**：本目录仅保留通用的产品需求、系统架构、数据契约与 UI 设计规格（原创整理）。所有第三方演示视频链接、作者/品牌信息、视频截图与逐帧拆解记录均已在开源发布前移除；文中任何对参考产品界面布局的描述仅用于功能研究，不包含其代码、模型、图片、Logo 或商标素材。

## 一、立项结论

做一个 **Home Assistant 原生、可多端构建的 3D 数字孪生家居前端**：以浅色全屏剖切 3D 户型为核心，通过顶部模块导航、左侧子系统栏、楼层卡片、右侧设备 Inspector 与动态特效（摄像头视锥、空调气流、灯光发光、房间色块），把 HA 实体映射到 3D 场景节点，实时显示状态并通过 HA 服务控制设备。

核心决策：

1. **Home Assistant 是后端与唯一状态源**：设备接入、实体状态、服务、权限、自动化、场景、历史全部沿用 HA；**不建第二套业务后端**。
2. **HA Recorder 是唯一历史数据库**：由 HA 管理（默认 SQLite，支持 PostgreSQL/MySQL）；前端/集成只通过 HA API 读取历史与统计，**不直连数据库、不改表**；场景资产采用版本化文件；完整契约见 `docs/13`。
3. **一套前端内核、多端 Shell**：HA 侧边栏面板（P0）+ 独立 PWA（P0）为主；Android/iOS 用 Capacitor 9.2.0、桌面用 Tauri 2.13.x 打包为 P1 可选原生壳；所有端共享同一前端内核与同一 HA API。
4. **开源 Web 3D 技术栈**：Blender 5.3.1 → glTF 2.0（GLB + Draco/KTX2）→ Three.js 0.187.0；不使用闭源游戏引擎作为运行时。
   > 说明：在 Open Smart Space 的实际集成中，为与既有 Vue 3 + three.js 0.187 管理端保持同一技术栈与构建体积，最终采用「TwinManifest 0.2.0 数据契约 + Vue 3 原生 Three.js 场景」的混合方案，未引入 React/R3F，详见 [`../3d-digital-twin.md`](../3d-digital-twin.md)。
5. **完整交互与动态效果**：多楼层切换、12 类子系统栏、摄像头监看/回放/记录与视锥、灯光色相环/亮度/白光彩光、暖通温湿度/模式/风速/风向与气流；全部按 HA 实体能力渲染，不显示假控件。
6. **演示/模拟模式必须显式标注**：参考产品标注 `本地模拟`/`虚拟机位`/`模拟录制`；本产品 Demo 模式同样必须显示“演示数据/本地模拟”，不得与真实 HA 设备混淆。
7. **版本保持 0.x**（计划 0.1.0 → 0.7.0），**不自动升 1.0.0**；只使用 `docs/04` 锁定的最新稳定版本，冲突项已记录原因。

## 二、参考研究与清洁室边界

**基于公开演示画面归纳的产品形态（仅功能层观察，第三方素材与身份信息已移除）**：

- 浅色桌面全屏 3D 界面：顶部胶囊模块导航、左侧 12 类子系统栏、右上楼层卡片、右侧设备 Inspector、底部视角切换。
- 设备交互：摄像头视锥与监看面板、照明开关/色温/色相/亮度、暖通模式/风速/风向与气流效果、窗帘、安防传感器等。
- 演示数据明确标注为本地模拟 / 虚拟机位 / 模拟录制，不能证明其真实设备/后端接入方式。

**清洁室边界**：

- 本项目所有代码、UI、3D 模型、图标与文案均为独立原创实现，不复制任何第三方代码、模型、截图、Logo、文案或商标。
- 仅借鉴通用的交互范式与数据契约设计；TwinManifest 0.2.0 Schema 为本项目原创定义。
- 早期研究资料中的第三方视频链接、作者信息、品牌名、截图与逐帧拆解记录已在 v1.0.1 开源发布前全部移除。

## 三、文档目录

| 文档 | 内容 |
|---|---|
| [`docs/00_EXECUTIVE_SUMMARY.md`](docs/00_EXECUTIVE_SUMMARY.md) | 一页纸立项摘要、关键决策、技术栈与成功标准 |
| [`docs/02_PRODUCT_SCOPE_AND_REQUIREMENTS.md`](docs/02_PRODUCT_SCOPE_AND_REQUIREMENTS.md) | 产品定位、角色、用户故事、P0/P1/P2 范围、非目标、NFR、MVP 验收 |
| [`docs/03_SYSTEM_ARCHITECTURE.md`](docs/03_SYSTEM_ARCHITECTURE.md) | 多端总体架构、数据流、模块划分、核心接口、时序、安全边界、ADR |
| [`docs/04_TECH_STACK.md`](docs/04_TECH_STACK.md) | 锁定技术栈、兼容性、多端构建版本、弃选与升级策略 |
| [`docs/05_HOME_ASSISTANT_INTEGRATION.md`](docs/05_HOME_ASSISTANT_INTEGRATION.md) | HA API/OAuth2、认证资产 API、HACS 集成结构、适配器（含 camera/valve）、摄像头与测试 |
| [`docs/06_3D_SCENE_AND_UI_SPEC.md`](docs/06_3D_SCENE_AND_UI_SPEC.md) | 浅色全屏布局、3D 场景、TwinEffects 动效、三类 Inspector、状态编码、设计 Tokens、多端适配与可访问性 |
| [`docs/07_DATA_MODEL.md`](docs/07_DATA_MODEL.md) | TwinManifest 0.2.0（楼层/房间/UI/节点/绑定/动作/路径）、Blender 命名约定、校验与迁移 |
| [`docs/08_ROADMAP_AND_DELIVERABLES.md`](docs/08_ROADMAP_AND_DELIVERABLES.md) | 0.x 路线图、任务拆分与验收门禁 |
| [`docs/09_DEV_DEPLOYMENT_CI.md`](docs/09_DEV_DEPLOYMENT_CI.md) | 开发环境、Docker Compose、面板/PWA/原生壳构建、测试、CI/发布 |
| [`docs/10_RISKS_AND_OPEN_QUESTIONS.md`](docs/10_RISKS_AND_OPEN_QUESTIONS.md) | 风险台账、合规与清洁室边界、待确认问题清单 |
| [`docs/13_MULTIPLATFORM_AND_DATA_CONTRACT.md`](docs/13_MULTIPLATFORM_AND_DATA_CONTRACT.md) | 多端矩阵与 Shell 边界、前后端 API 契约、HA Recorder 数据库映射、开源工程规范 |
| [`schemas/twin-manifest.schema.json`](schemas/twin-manifest.schema.json) | TwinManifest 0.2.0 JSON Schema（draft 2020-12） |
| [`templates/twin-manifest.example.json`](templates/twin-manifest.example.json) | 示例 Manifest（2 层、4 房间、3 相机、19 节点、16 绑定、3 动作） |

## 四、目录结构

```text
ha-digital-twin/
├── README.md
├── CHANGELOG.md
├── docs/                                   # 立项规格文档（已脱敏）
│   ├── 00_EXECUTIVE_SUMMARY.md
│   ├── 02_PRODUCT_SCOPE_AND_REQUIREMENTS.md
│   ├── 03_SYSTEM_ARCHITECTURE.md
│   ├── 04_TECH_STACK.md
│   ├── 05_HOME_ASSISTANT_INTEGRATION.md
│   ├── 06_3D_SCENE_AND_UI_SPEC.md
│   ├── 07_DATA_MODEL.md
│   ├── 08_ROADMAP_AND_DELIVERABLES.md
│   ├── 09_DEV_DEPLOYMENT_CI.md
│   ├── 10_RISKS_AND_OPEN_QUESTIONS.md
│   └── 13_MULTIPLATFORM_AND_DATA_CONTRACT.md
├── schemas/
│   └── twin-manifest.schema.json           # JSON Schema 0.2.0
└── templates/
    └── twin-manifest.example.json          # 示例 Manifest（2 层）
```

## 五、在 Open Smart Space 中的落地关系

- 数据契约：`schemas/twin-manifest.schema.json`（0.2.0）→ 前端 `twin/validate.ts`、`twin/manifest.ts` 原样兼容导入/校验。
- 交互与动效语义：顶部模块胶囊、12 类子系统栏、楼层卡片、Inspector、摄像头视锥/空调气流/灯光光晕/告警脉冲、演示数据明示标签。
- 实现路径：`frontend/admin/src/views/saas/plan/twin/`，接入入口 `frontend/admin/src/views/saas/plan/viewer/index.vue`（「孪生」视图）。
- 完整说明：[`docs/3d-digital-twin.md`](../3d-digital-twin.md)。

## 六、版本策略

- 本规格包停留在 0.x 文档版本（0.2.0），不再独立演进。
- 实际功能随 Open Smart Space 小版本迭代（`1.0.x`），版本记录见根目录 [`CHANGELOG.md`](../../CHANGELOG.md)。