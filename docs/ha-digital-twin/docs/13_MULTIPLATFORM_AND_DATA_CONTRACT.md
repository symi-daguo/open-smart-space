# 13 · 多端构建、前后端与数据库契约、开源工程规范

**版本**：V0.2.0 ｜ **日期**：2026-12-18  
**原则**：**一套前端内核、一套后端（Home Assistant）、一套数据源（HA 状态 + Recorder 数据库 + 文件式场景资产）**，通过不同 Shell 构建多端应用；不建第二套业务后端、不复制状态表、不使用未锁定版本。

## 1. 多端应用矩阵

| 端 | 优先级 | Shell | 鉴权 | 构建产物 | 说明 |
|---|---|---|---|---|---|
| **HA 侧边栏面板** | P0（主） | `PanelShell`（Custom Element + Shadow DOM） | HA 注入的 `hass` 对象 | `custom_components/ha_digital_twin/frontend/panel.js` + assets | 随 HACS 集成分发；零额外登录 |
| **独立 PWA** | P0（与面板共用内核） | `PwaShell` | HA OAuth2（授权码 + PKCE / refresh） | `frontend/dist/pwa/`（静态站点） | 可安装到桌面/Android/iOS 主屏；全屏、离线壳缓存；需 HTTPS |
| **Android / iOS App** | P1（可选原生壳） | `CapacitorShell` | 同 PWA（系统浏览器/内嵌 WebView OAuth2） | Capacitor 9.2.0 工程 | 复用同一 PWA 构建；原生能力（安全存储、状态栏、返回键、分享） |
| **桌面应用** | P1（可选原生壳） | `TauriShell` | 同 PWA | Tauri 2.13.x 工程 | macOS / Windows / Linux；使用系统 WebView；不内置任何 token/密钥 |
| **挂墙平板 / Kiosk** | P1 | PWA（Kiosk 模式） | HA OAuth2 或长期访问令牌仅存设备安全区 | 同 PWA | 推荐用于墙面中控屏；自动全屏、防休眠由系统配置 |

> 说明：PWA 与原生壳只是“浏览器容器”不同，页面、3D 场景、适配器、状态管理、i18n 必须 100% 共用 `frontend/src/` 内核；禁止为每个端复制业务代码。

### 1.1 Shell 边界

```ts
// 方向性接口（实施时落地到 frontend/src/ha/types.ts）
interface HassApi {
  readonly connectionState: 'connected' | 'reconnecting' | 'disconnected' | 'auth_failed';
  readonly mode: 'panel' | 'pwa' | 'capacitor' | 'tauri';
  getStates(): Promise<Record<string, HassEntity>>;
  subscribeEntities(cb: (states: Record<string, HassEntity>) => void): () => void;
  callService(domain: string, service: string, data?: Record<string, unknown>, target?: Target): Promise<void>;
  getRegistries(): Promise<Registries>;
  getHistory(entityIds: string[], start: Date, end: Date): Promise<HistorySeries[]>;
  getStatistics(ids: string[], period: string, start: Date, end: Date): Promise<StatisticSeries[]>;
  getCameraStream(entityId: string): Promise<CameraStreamInfo>;
  getHomeManifest(homeId: string): Promise<TwinManifest>;
  listHomes(): Promise<HomeSummary[]>;
}
```

- `PanelShell` 实现：从 `hass.states`、`hass.callService`、`hass.connection` 适配；不读取 URL token。
- `PwaShell` / `CapacitorShell` / `TauriShell` 实现：用 `home-assistant-js-websocket` 9.11.0 建立 OAuth2 会话；token 存于各端安全存储（PWA：内存 + 受控 IndexedDB/session 策略，刷新前不落明文长期令牌；Capacitor/Tauri：系统安全存储/钥匙串；具体插件在实施时按最新稳定版核验）。OAuth2 客户端信息在构建/配置阶段由用户提供，不写入仓库。
- 原生壳只允许附加：状态栏样式、安全区、返回键处理、网络状态监听、外部链接打开、性能/设备信息上报给内核（用于性能分档）；**不得**新增设备控制逻辑或绕过 HA 权限。

### 1.2 多端构建产物

| 目标 | 命令（实施后） | 产物 |
|---|---|---|
| HA 面板 | `pnpm build`:panel | `custom_components/ha_digital_twin/frontend/` |
| PWA | `pnpm build`:pwa | `dist/pwa/`（`manifest.webmanifest` + Service Worker + 静态资源） |
| Capacitor | `pnpm build`:mobile` + `npx cap sync` | `android/`、`ios/` 原生工程 |
| Tauri | `pnpm build`:desktop` + `cargo tauri build` | 各平台安装包 |

> 具体脚本名实施时确定；CI 至少构建 `panel` 与 `pwa`，原生壳构建在发布标签/手动触发任务中执行，避免每个 PR 拖慢。

### 1.3 端能力差异与降级

| 能力 | HA Panel | PWA | Capacitor | Tauri |
|---|---|---|---|---|
| WebGL2 / WebGL2 降级 2D | 是 | 是 | 是（WebView 版本决定） | 是（WebView 版本决定） |
| 安装到桌面/主屏 | —（HA 内） | 是 | 原生安装包 | 原生安装包 |
| 离线壳（仅前端静态资源） | 依赖 HA 前端 | 是 | 是 | 是（需配置资源打包） |
| 安全存储 token | 不需要（hass 注入） | 受控存储 | OS 安全存储 | OS 钥匙串/安全存储 |
| 系统返回键/手势 | HA 处理 | 浏览器处理 | 适配器处理 | 窗口处理 |
| 原生分享/通知 | 否 | 受限 | 可选（P1） | 可选（P1） |

> 离线仅指**界面壳缓存**；设备状态永远以 HA 实时连接为准，离线时显示“连接断开/数据可能已过期”，不能把缓存状态当实时状态。

## 2. 前后端接口契约

### 2.1 后端组成

- **Home Assistant Core 2026.12.2**：设备状态机、服务调用、注册表、权限、历史/统计、摄像头代理/流。
- **自定义集成 `ha_digital_twin`（Python 3.14.7）**：面板注册、静态前端资源、场景资产清单与文件 API、配置流、校验/诊断；不订阅设备状态、不写业务数据库。
- **没有第二个业务后端**：不引入 FastAPI/Node 后端/独立数据库，避免双写与权限绕过。

### 2.2 HA 原生 API（前端直接使用）

| 能力 | API（WebSocket 为主） | 前端使用位置 |
|---|---|---|
| 初始状态 | `hass.states` / `get_states` | 首屏渲染 |
| 实时状态 | `subscribe_events`（`state_changed`，官方库 `subscribeEntities`） | EntityStore / 3D / Inspector |
| 控制设备 | `call_service`（`domain`、`service`、`service_data`、`target`） | CommandController |
| 区域/设备/实体注册表 | `config/area_registry/list`、`config/device_registry/list`、`config/entity_registry/list` | 房间/设备名/能力元数据 |
| 楼层注册表 | `config/floor_registry/list`（若当前 HA 版本/权限可用） | 多楼层（不可用时回退 Manifest floors） |
| 历史 | `history/history_during_period` | 环境/能源模块（P1） |
| 长期统计 | `recorder/statistics_during_period` | 能源/环境图表（P1） |
| 摄像头 | `camera` 实体快照 REST 代理（`/api/camera_proxy/...`）或 `camera/stream`（WebSocket） | 摄像头 Inspector |
| 服务/场景/脚本 | `call_service`（如 `scene.turn_on`、`script.turn_on`、`camera.record` 等） | 场景与设备操作 |

> 所有 HA API 调用需处理 `ERR_UNAUTHORIZED`、`ERR_NOT_FOUND`、`ERR_INVALID_FORMAT` 与断线；前端只按 HA 返回与状态回读判断成功，不伪造结果。

### 2.3 自定义集成 HTTP API（需 HA 登录认证）

统一前缀 `/api/ha_digital_twin/v1`，由 `HomeAssistantView` 提供，`requires_auth = True`；仅提供只读场景资产 + 管理服务：

| 方法与路径 | 权限 | 响应 | 说明 |
|---|---|---|---|
| `GET /homes` | 登录用户 | `{homes:[{id,name,thumbnail,default_floor_id,updated_at}]}` | 列出 `/config/ha_digital_twin/homes/*/twin.json` 中被配置启用的户型 |
| `GET /homes/{homeId}/manifest` | 登录用户 | `TwinManifest` JSON | Schema 校验后的清单；`ETag`/`Cache-Control` 支持 |
| `GET /homes/{homeId}/assets/{assetPath}` | 登录用户 | GLB/KTX2/WebP 二进制 | 仅允许 Manifest 声明的相对路径；防目录穿越；`Content-Type` 白名单；支持 `Range`（可选） |
| `GET /homes/{homeId}/thumbnail` | 登录用户 | WebP/PNG | 列表缩略图 |
| `POST /homes/{homeId}/validate` | HA 管理员 | `{valid,errors[]}` | 场景文件校验（开发/管理用） |
| `POST /homes/{homeId}/reload`（或 HA 服务 `ha_digital_twin.reload`） | HA 管理员 | `{}` | 重新读取场景并刷新缓存 |

**错误格式**（统一）：

```json
{ "error": { "code": "asset_not_found", "message": "Asset not found", "details": { "path": "scene.glb" } } }
```

状态码：`400` 参数/清单错误、`401` 未认证、`403` 无权限、`404` 资产不存在、`413` 超过大小限制、`500` 内部错误。日志不记录 token，不返回服务器绝对路径。

### 2.4 前后端字段对齐原则

1. 前端 `entity_id` 与 HA 实体注册表严格一致；Manifest 只用 `entity_id` 绑定，不硬编码实体名。
2. 每个 adapter 的能力字段（`supported_features`、`supported_color_modes`、`hvac_modes`、`fan_modes`、`swing_modes` 等）直接来自 HA，不做跨版本假设。
3. Manifest 只描述**场景/绑定/展示元数据**，不存储设备状态、历史或权限。
4. 所有时间戳用 UTC ISO 8601；显示按 HA 时区/用户语言；数值单位用 HA `unit_of_measurement`。
5. API 版本前缀 `/v1`；Manifest `schema_version` 独立版本化（当前 `0.2.0`）。

## 3. 数据库与存储映射（前后端数据库全部匹配）

### 3.1 唯一数据库：HA Recorder

- **数据库引擎**：由 Home Assistant 管理，默认 SQLite（`/config/home-assistant_v2.db`）；HA 官方也支持 PostgreSQL/MySQL（由用户在 HA 配置）。本项目**不新增数据库服务、不直接连接或修改该数据库**。
- **HA 拥有的核心表（示意，以 2026.12.2 实际 schema 为准）**：
  - `states`、`states_meta`：实体历史状态与元数据；
  - `state_attributes`：JSON 属性；
  - `events`、`event_data`、`event_types`：事件（含 state_changed / call_service）；
  - `statistics`、`statistics_meta`、`statistics_short_term`：长期与短期统计（能源/环境曲线）；
  - `recorder_runs`、`schema_changes`：Recorder 运行与 schema 版本。
- **读取方式**：只通过 HA WebSocket API（`history/history_during_period`、`recorder/statistics_during_period`）或 REST 历史 API；不写 SQL、不直连 DB 文件、不改变 HA schema。
- **写入方式**：设备/场景/自动化/服务调用的状态由 HA 核心和对应集成写入；Twin 前端通过 `call_service` 触发，不直接写表。
- **保留策略**：由 HA Recorder `purge_keep_days` 与 statistics 长期保留策略决定；本项目不承诺独立保留期。

### 3.2 存储对象与责任矩阵

| 数据对象 | 存储位置 | 写入方 | 读取方 | 说明 |
|---|---|---|---|---|
| 当前实体状态 | HA 内存状态机 | HA 设备集成 | 前端 `get_states`/`stat` | 非持久化；断线后可能过期 |
| 历史状态与事件 | HA Recorder 数据库 | HA Core | HA 历史 API | 不直连；受 `purge_keep_days` 约束 |
| 长期统计（能源/温湿度） | HA Recorder statistics 表 | HA Core | `recorder/statistics_during_period` | 能源/环境图表数据来源 |
| 设备/区域/楼层/实体注册表 | HA 内部存储（Recorder `.storage` 等） | HA | 注册表 WebSocket API | 不可直接篡改 |
| 场景清单 `twin.json` | `/config/ha_digital_twin/homes/<id>/twin.json` | 管理员/版本库发布 | 集成 HTTP API | JSON Schema 校验；版本化 |
| 场景几何 `scene.glb` 等 | 同上目录 | 美术管线/CI | 集成 HTTP API | 只读静态资产，大小/类型限制 |
| 集成配置 | HA config entry / options | config flow / 管理员 | 集成 Python | 不存设备状态 |
| 用户界面偏好（楼层/视角/主题） | 浏览器 `localStorage`（`ha-digital-twin:<homeId>`） | 前端 | 前端 | 不含敏感信息；换设备不保证同步 |
| 演示/模拟数据 | 仅构建/测试内 `MockHassApi` 与 manifest 演示源 | 开发者 | 前端 Demo 模式 | **必须显式标注“演示/本地模拟”**，生产模式禁用 |

### 3.3 未来扩展的约束

- 如果未来需要独立分析服务（例如时序分析/AI 建议），只能**订阅/读取 HA API**，不得复制设备状态库或绕过 HA 权限；并且必须单独立项 ADR。
- 如需 InfluxDB 等外部存储，应作为 HA 的集成接入，由 HA 写入和提供查询；Twin 仍只通过 HA API 读取。
- 不提供任何直接 SQL 查询接口给前端。

## 4. 开源工程规范

### 4.1 许可证策略（待负责人最终确认）

| 对象 | 建议许可证 | 说明 |
|---|---|---|
| 源代码（`frontend/`、`custom_components/`、`scripts/`、`twin-studio/`） | **MIT**（备选 Apache-2.0） | 与 Home Assistant 生态、HACS 社区兼容；若选 Apache-2.0 需在 CONTRIBUTING 注明专利条款 |
| 文档（`docs/`、`README.md`） | **CC BY 4.0** | 便于社区翻译与引用 |
| 原创示例场景/模型/贴图 | CC BY 4.0 或 CC0（建议项目自有 + 署名） | 必须记录每个资产的作者/来源/许可证；禁止任何第三方品牌与模型进产品 |
| 第三方依赖 | 保留各自许可证 | 提交 `THIRD_PARTY_NOTICES.md` + SBOM；CI 许可证审计；禁止引入不在白名单且未审批的依赖 |

> 所有第三方视频链接、品牌/Logo、截图与逐帧拆解记录已在开源发布前移除；**不得**把任何第三方品牌/Logo 用作项目名或视觉标识。

### 4.2 仓库根规范文件（实施时创建）

```text
README.md                     # 快速开始、截图、架构、技术栈、目录
LICENSE                       # 代码许可证（待确认 MIT / Apache-2.0）
LICENSE-docs                  # 文档许可证（CC BY 4.0）
THIRD_PARTY_NOTICES.md        # 第三方声明
CONTRIBUTING.md               # 开发环境、分支、提交、PR、测试、DCO/CLA 规则
CODE_OF_CONDUCT.md            # 社区行为准则
SECURITY.md                   # 漏洞私密报告渠道、支持版本
CHANGELOG.md                  # Keep a Changelog 风格 + SemVer 0.x
SUPPORT.md                    # 使用支持与问题模板指引
.github/ISSUE_TEMPLATE/       # bug / feature / integration support / security 指引
.github/PULL_REQUEST_TEMPLATE.md
.github/workflows/            # CI / hassfest / HACS / release / codeql
docs/adr/                     # 架构决策记录（从本立项 ADR 迁移）
```

### 4.3 版本与发布

- SemVer **0.x.y**；不自动升 1.0.0；1.0.0 需要真实家庭试点 + 负责人批准（见 `08`）。
- 每个发布：`CHANGELOG.md` 写明实际完成/验证过的内容；附 Release Notes、构建产物、SHA-256 校验值、SBOM/许可证清单。
- 版本号同步位置：`frontend/package.json`、`custom_components/ha_digital_twin/manifest.json`、`CHANGELOG.md`、可能的 `tauri.conf.json`/Capacitor 版本号；CI 校验一致。
- 版本管理工具：Changesets 或 release-please（实施时按最新稳定版核验，不提前锁定未验证版本）。

### 4.4 贡献与质量门禁

- 贡献者需运行：格式化、TypeScript 严格类型检查、ESLint、Vitest、Python pytest、Manifest Schema 校验；UI 改动附截图或 Playwright 测试；新资产附来源与许可证。
- 禁止：跳过测试、提交密钥/令牌、提交真实家庭数据、复制原产品 UI 资产/代码/素材、使用未审批依赖。
- 提交规范：Conventional Commits；PR 模板要求“变更/验证命令/截图或录屏/风险/文档更新”。
- 安全：私密漏洞报告（GitHub Security Advisory）；依赖审计与 CodeQL；不在日志输出 token/实体隐私。

### 4.5 文档与资产规范

- `docs/` 保留本立项文档并持续更新；每份文档有版本/日期/状态；README 目录与文件一一对应。
- 所有图像/模型/字体记录来源；字体若引入须确认许可证；默认使用系统字体栈，避免额外字体授权。
- 多语言：文档以中文为主，可提供英文 README/翻译；产品 UI 首期 zh-Hans / en。

## 5. 多端验收矩阵（0.x 门禁）

| 测试项 | HA Panel | PWA | Capacitor | Tauri |
|---|---|---|---|---|
| 首屏加载/3D 渲染/设备控制 | 必测 | 必测 | P1 必测 | P1 必测 |
| OAuth2 登录/刷新/退出 | 不适用（hass） | 必测 | P1 必测 | P1 必测 |
| 断线重连/后台恢复 | 必测 | 必测 | P1 必测 | P1 必测 |
| 摄像头快照/流与停止 | 必测 | 必测 | P1 必测 | P1 必测 |
| 响应式布局（桌面/平板/手机） | 必测 | 必测 | 必测 | 必测（桌面窗口） |
| 键盘与读屏走查 | 必测 | 必测 | P1 | P1 |
| 性能预算与降级 | 必测 | 必测 | P1 | P1 |
| 离线壳/安全存储 | 不适用 | 壳缓存 | P1 | P1 |

## 6. 版本锁定与依赖原则

- 完整版本矩阵见 `04_TECH_STACK.md`，**只使用其中锁定的版本**；不允许开发机/CI 用其他大版本或浮动 `^`/`~`。
- 新增依赖必须：确认官方最新稳定版 → 核对 peer/engines 与 Node 26/Python 3.14/HA 2026.12.2 兼容 → 核对许可证 → 写入 `04` 与 `04` → 提交 lockfile。
- 升级必须单独 PR，带 changelog、测试与视觉/性能回归结果；不隐式升级。