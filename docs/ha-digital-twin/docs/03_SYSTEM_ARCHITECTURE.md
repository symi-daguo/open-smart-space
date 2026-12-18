# 03 · 系统架构

**版本**：V0.2.0 ｜ **日期**：2026-12-18

## 1. 架构原则

1. **Home Assistant 是后端与唯一状态源**：设备状态、服务、自动化、场景、历史、权限都在 HA；不自建第二套业务后端或状态数据库。
2. **HA Recorder 是唯一历史数据库**：数据由 HA 写入与维护，前端/集成只通过 HA API 读取，不直接连库、不改表。
3. **一套前端内核、多端 Shell**：HA 面板、PWA、Capacitor（iOS/Android）、Tauri（桌面）共享 `frontend/src`，Shell 仅负责鉴权/容器能力。
4. **本地优先**：局域网完成全部通信；无云端中继、无遥测。
5. **声明式场景**：几何资产（GLB）与绑定清单（TwinManifest）解耦，Schema 校验、可版本管理、可替换。
6. **适配器隔离 HA 语义**：实体能力差异只在 adapter 层处理；3D 与 UI 消费统一的 `DeviceViewState`。
7. **动态效果由真实数据驱动**：视锥/气流/灯光/告警等只响应真实 HA 状态或显式标注的 Demo 源，不伪装数据。
8. **可降级**：WebGL2 不可用、HA 断线、实体不可用、资产加载失败、摄像头不支持回放/录制均有明确 UI。

## 2. 总体架构

```mermaid
flowchart TB
  subgraph Clients["多端客户端（共享 Twin Runtime 前端内核）"]
    Panel["HA 侧边栏面板（P0）<br/>PanelShell · hass 注入"]
    PWA["独立 PWA（P0）<br/>PwaShell · OAuth2"]
    Mobile["Android/iOS 壳（P1）<br/>CapacitorShell"]
    Desktop["macOS/Windows/Linux 壳（P1）<br/>TauriShell"]
  end

  subgraph Runtime["Twin Runtime（React 19.3.1 + R3F 9.8.2 + Three.js 0.187.0）"]
    UI["全屏 3D UI<br/>TopNav · SubsystemRail · FloorCard · Inspector"]
    Effects["TwinEffects<br/>CameraFovCone · Airflow · LightGlow · Paths"]
    Adapters["AdapterRegistry<br/>light/switch/cover/climate/sensor/binary_sensor/lock/fan/camera/valve/media_player/scene/script/button"]
    Store["EntityStore + CommandController<br/>rAF 合并 · pending · reconnect"]
    HassApi["HassApi 接口"]
  end

  subgraph Home["家庭/办公本地网络（无云端依赖）"]
    Devices["物理设备<br/>Matter / Zigbee / Z-Wave / Wi-Fi / ESPHome / 厂商云设备"]
    subgraph HA["Home Assistant OS 18.5 · Core 2026.12.2"]
      Integrations["设备集成<br/>Matter / ZHA / Z2M / Z-Wave JS / ESPHome / MQTT"]
      Core["实体状态机 / 服务 / 场景 / 脚本 / 自动化"]
      Auth["用户与权限 / OAuth2 / WebSocket API / REST API"]
      Recorder["Recorder 数据库<br/>SQLite（默认）/ PostgreSQL / MySQL<br/>states · state_attributes · statistics"]
      Custom["自定义集成 ha_digital_twin（Python 3.14.7）<br/>panel_custom · 认证资产 API · config flow · diagnostics"]
      Core <--> Recorder
    end
    Assets["场景资产库<br/>/config/ha_digital_twin/homes/<id>/<br/>twin.json · scene.glb · KTX2"]
    Pipeline["资产管线<br/>Blender 5.3.1 → GLB → glTF-Transform 4.5.1 → 校验入库"]
  end

  Devices --> Integrations --> Core --> Auth
  Auth -->|"WSS: states / subscribe / call_service / history / statistics<br/>REST: camera_proxy / custom assets"| HassApi
  Custom --> Auth
  Custom --> Assets
  Pipeline --> Assets
  HassApi --> Store --> Adapters --> UI
  Adapters --> Effects
  Effects --> UI
  UI --> HassApi

  Panel --> HassApi
  PWA --> HassApi
  Mobile --> HassApi
  Desktop --> HassApi
```

## 3. 部署拓扑与多端

### 3.1 主形态：HA 自定义集成 + 侧边栏面板（P0）

```text
/config/custom_components/ha_digital_twin/
├── manifest.json            # domain=ha_digital_twin, version, dependencies=[http, frontend]
├── __init__.py              # 异步初始化，注册静态资源、面板、服务
├── config_flow.py           # 选择场景目录/默认户型
├── const.py
├── panel.py                 # panel_custom.async_register_panel
├── http.py                  # 认证的清单/资产 API（HomeAssistantView）
├── validator.py             # JSON Schema 校验、路径与大小检查
├── diagnostics.py           # 诊断信息（脱敏）
├── services.yaml            # ha_digital_twin.reload 等管理服务
├── translations/{en,zh-Hans}.json
└── frontend/                # 构建产物（panel.js + assets，随 Release 打包）
```

**关键点**

- 集成只做“壳、资源分发、配置与校验”，**不复制设备状态**；Python 侧不订阅 `state_changed`，避免双倍事件负载。
- 面板通过 HA 注入的 `hass` 获得 `hass.states`、`hass.callService`、`hass.connection`、`hass.user`、`hass.language`、`hass.themes`。
- 用户场景资产放 `/config/ha_digital_twin/`，由认证视图读取；核心包只带原创示例户型。

### 3.2 独立 PWA（P0，共用内核）

同一套 Twin Runtime，由 `PwaShell` 通过 `home-assistant-js-websocket` 9.11.0 的 OAuth2 会话注入 `HassApi`；通过 `vite-plugin-pwa` 2.0.0 生成可安装应用与离线壳缓存；适合挂墙平板/手机主屏；HA 由反向代理提供 HTTPS；不新增业务后端。

### 3.3 原生壳（P1，可选）

- **Capacitor 9.2.0**（`@capacitor/core/cli/android/ios`）：包装同一 PWA 构建；OAuth2 通过系统浏览器/内嵌 Browser，token 存 OS 安全存储；适配状态栏、返回键、安全区。
- **Tauri 2.13.x**（`@tauri-apps/api` 2.13.0 / `@tauri-apps/cli` 2.13.1）：使用系统 WebView 加载同一构建；网络访问仅限用户配置的 HA 地址；不内置 token/密钥。
- 原生壳不实现新的设备逻辑，只提供容器能力；不得绕开 HA 权限或缓存实时状态冒充在线。

### 3.4 开发/演示形态

`MockHassApi` 与真实 `HassApi` 实现同一接口，用于本地开发、Storybook/Playwright 测试与 Demo 模式；Demo 必须在 UI 上标注“本地模拟/演示数据”。Docker Compose 提供 HA 2026.12.2 + Mosquitto 做集成测试。

## 4. 前端模块划分

```text
frontend/src/
├── shell/        panel.tsx（<ha-digital-twin-panel>）、pwa.tsx、capacitor.tsx、tauri.tsx、theme.ts
├── ha/           types.ts、HassApi.ts、panelHassApi.ts、oauthHassApi.ts、mockHassApi.ts
├── twin/
│   ├── manifest/ 类型、JSON Schema、Zod 校验、迁移
│   ├── store/    Zustand: scene / selection / floor / connection / ui
│   ├── adapters/ light、switch、cover、climate、sensor、binarySensor、lock、fan、camera、valve、mediaPlayer、action
│   ├── runtime/  EntitySubscription、CommandController、reconnect、visibility
│   └── selectors/ 房间/设备/分类聚合视图模型
├── scene3d/      TwinCanvas、SceneLoader、RoomTints、RoomLabels、FloorManager、DeviceMarkers、
│                 FocusCamera、TwinEffects（CameraFovCone/Airflow/LightGlow/PathFlow/AlertPulse）、PostFX
├── ui/           AppLayout、TopNavPill、BrandPill、UtilityCluster、SubsystemRail、FloorCard、
│                 DeviceInspector、CameraInspector、LightInspector、ClimateInspector、SearchPalette、
│                 ConnectionBanner、ToastRegion、DiagnosticsDrawer
├── i18n/         zh-Hans / en
└── workers/      资产解析/解压（可选）
```

### 4.1 核心接口契约

```ts
interface HassApi {
  readonly connectionState: 'connected' | 'reconnecting' | 'disconnected' | 'auth_failed';
  readonly mode: 'panel' | 'pwa' | 'capacitor' | 'tauri' | 'mock';
  getStates(): Promise<Record<string, HassEntity>>;
  subscribeEntities(cb: (states: Record<string, HassEntity>) => void): () => void;
  callService(domain: string, service: string, data?: Record<string, unknown>, target?: Target): Promise<void>;
  getRegistries(): Promise<{ areas: Area[]; devices: Device[]; entities: EntityRegistryEntry[]; floors?: Floor[] }>;
  getHistory(entityIds: string[], start: Date, end: Date): Promise<HistorySeries[]>;
  getStatistics(ids: string[], period: string, start: Date, end: Date): Promise<StatisticSeries[]>;
  getCameraStream(entityId: string): Promise<CameraStreamInfo>;
  listHomes(): Promise<HomeSummary[]>;
  getHomeManifest(homeId: string): Promise<TwinManifest>;
}

interface DeviceViewState {
  twinId: string;
  entityId: string;
  domain: string;
  available: boolean;
  status: 'on' | 'off' | 'opening' | 'closing' | 'open' | 'closed' | 'locked' | 'unlocked'
        | 'cooling' | 'heating' | 'recording' | 'streaming' | 'error' | 'idle';
  primaryValue?: { value: number | string; unit?: string; label?: string };
  secondary?: Array<{ key: string; value: string | number; unit?: string; label?: string }>;
  visual: {
    color?: string;
    colorTempKelvin?: number;
    hue?: number;              // 0..360
    saturation?: number;       // 0..100
    brightness?: number;       // 0..1
    position?: number;         // 0..1
    temperature?: number;
    targetTemperature?: number;
    humidity?: number;
    fanLevel?: 'low' | 'medium' | 'high' | 'auto' | string;
    swingMode?: string;
    alert?: 'none' | 'info' | 'warning' | 'critical';
  };
  capabilities: {
    brightness?: boolean;
    colorTemp?: boolean;
    color?: boolean;
    fanModes?: string[];
    swingModes?: string[];
    hvacModes?: string[];
    camera?: { streaming?: boolean; recording?: boolean; playback?: boolean; ptzZoom?: boolean; ptzPanTilt?: boolean };
    [key: string]: unknown;
  };
}
```

### 4.2 前端数据流

- `HassApi` → `EntityStore`（raw states，rAF 合并）→ `AdapterRegistry`（按 mapping）→ `DeviceViewState` → `scene3d`（材质/动效）与 `ui`（Inspector）。
- UI 只读 `DeviceViewState` 与本地选择状态；不直接读取 `hass` 全局对象。
- 所有控件经 `CommandController` 调用 `HassApi.callService`；成功以 HA 状态回读为准。

## 5. 后端接口与数据库契约（摘要）

> 完整接口表、错误格式与存储责任矩阵见 `13_MULTIPLATFORM_AND_DATA_CONTRACT.md`。

### 5.1 HA 原生 API

| 用途 | API |
|---|---|
| 状态/订阅/服务 | `hass.states`、`subscribeEvents`/`subscribeEntities`、`call_service` |
| 注册表 | `config/area_registry/list`、`config/device_registry/list`、`config/entity_registry/list`、`config/floor_registry/list` |
| 历史/统计 | `history/history_during_period`、`recorder/statistics_during_period` |
| 摄像头 | `/api/camera_proxy/...`（快照）或 `camera/stream`（WebSocket） |
| 认证 | 面板 `hass`；PWA/原生壳 OAuth2（PKCE/refresh） |

### 5.2 自定义集成 API（均需 HA 认证）

| 方法 | 路径 | 权限 | 用途 |
|---|---|---|---|
| GET | `/api/ha_digital_twin/v1/homes` | 登录用户 | 列出启用户型 |
| GET | `/api/ha_digital_twin/v1/homes/{homeId}/manifest` | 登录用户 | 获取并校验 TwinManifest |
| GET | `/api/ha_digital_twin/v1/homes/{homeId}/assets/{path}` | 登录用户 | GLB/KTX2/缩略图（白名单路径） |
| POST | `/api/ha_digital_twin/v1/homes/{homeId}/validate` | HA 管理员 | 校验场景并返回错误列表 |
| POST/服务 | `ha_digital_twin.reload` | HA 管理员 | 重新加载场景、清理缓存 |

### 5.3 数据库与存储

| 数据 | 存储 | 读写约束 |
|---|---|---|
| 当前状态 | HA 状态机（内存） | 前端只通过 `get_states`/订阅读取；HA 写入 |
| 历史状态/事件 | HA Recorder 数据库（`states`、`state_attributes`、`events` 等） | 只通过 HA 历史 API 查询；Twin 不直连、不改 schema |
| 长期统计 | Recorder `statistics` 系列表 | 只通过 `recorder/statistics_during_period` |
| 场景清单/几何 | `/config/ha_digital_twin/homes/<id>/` 文件 | 管理员/CI 写入；集成只读 + 校验 |
| 集成配置 | HA config entry/options | config flow 写入；集成读取 |
| UI 偏好 | 浏览器 `localStorage` | 仅本地、无敏感信息 |

**为什么没有独立数据库服务**：HA Recorder 已覆盖状态历史/统计并处理迁移、保留、权限与备份；再建独立数据库会造成双写不一致、权限绕过和运维负担。如果未来引入外部分析库，必须通过 HA 集成写入并读 API，单独 ADR。

## 6. 关键运行时序

### 6.1 状态更新

```mermaid
sequenceDiagram
  participant HA as Home Assistant
  participant Conn as HassApi
  participant Store as EntityStore
  participant Adapter as AdapterRegistry
  participant Scene as Scene3D / TwinEffects
  participant UI as UI (Inspector/导航)
  HA-->>Conn: state_changed（订阅）
  Conn->>Store: 合并 states（requestAnimationFrame 节流）
  Store->>Adapter: 按 binding 计算 DeviceViewState
  Adapter-->>Store: DeviceViewState（能力/状态/数值）
  Store->>Scene: 更新材质、视锥、气流、灯光、告警
  Store->>UI: 更新分类计数、Inspector、楼层卡片
```

### 6.2 控制命令

```mermaid
sequenceDiagram
  participant User as 用户
  participant UI as Inspector / 节点
  participant Cmd as CommandController
  participant HA as Home Assistant
  User->>UI: 开关 / 色环 / 亮度 / 温度 / 模式 / 风速 / 变焦
  UI->>Cmd: execute(action, entity_id, payload)
  Cmd->>Cmd: 校验可用性/权限/能力；防抖/串行化
  Cmd->>UI: pending（loading；禁止重复提交）
  Cmd->>HA: call_service(domain, service, data, target)
  HA-->>Cmd: result 或 error
  alt 成功
    Cmd->>UI: 清除 pending，等 state_changed 确认
  else 失败
    Cmd->>UI: 恢复控件并提示错误；不伪造状态
  end
  HA-->>Store: state_changed
  Store->>Scene: 刷新视觉
```

### 6.3 资产加载

1. Shell 启动 → `listHomes()` → 选择默认/上次户型。
2. 获取 `manifest` → JSON Schema/Zod 校验 → 构建 `nodeId → mesh`、`entityId → bindings`、`roomId → nodes`、`floorId → rooms` 索引。
3. 加载 GLB（Draco/KTX2 解码）→ 进度条 → 失败可重试并降级 2D 分类/设备列表。
4. 节点缺失、资产版本不匹配、实体不存在 → 进入 diagnostics，不静默忽略。

## 7. 安全边界

- HA 面板模式只信 `hass` 对象，不读取 URL token；PWA/原生壳使用 OAuth2，不在构建产物/日志/普通 localStorage 中存长期 token。
- 自定义 HTTP 视图使用 HA `HomeAssistantView` 认证；路径白名单、拒绝 `..` 与符号链接逃逸、禁止目录列表、限制文件大小。
- 用户可见文本只用纯文本节点渲染，禁止 `innerHTML`。
- Manifest 禁止外链 URL/可执行脚本；只允许声明式数据与 `domain.service` 动作；服务调用校验目标实体与权限。
- 摄像头通过 HA 代理/加密流，不暴露 RTSP 凭据；Demo 虚拟源与真实摄像头明确标注。
- 不直接连接/查询 Recorder 数据库；不引入遥测/第三方分析脚本。

## 8. 架构决策记录（ADR 摘要）

| 编号 | 决策 | 理由 | 备选与弃选 |
|---|---|---|---|
| ADR-01 | HA 为后端与唯一状态源，不建独立业务后端 | 数据一致性、继承权限/设备生态、减少双写 | 自建 FastAPI+DB：双写冲突、重复造轮子 |
| ADR-02 | Three.js 0.187.0 + React Three Fiber 9.8.2 | 开源、Web 原生、可嵌入 HA、包体小 | UE5+Pixel Streaming 运维重/闭源；Babylon.js React 集成弱 |
| ADR-03 | HACS 集成 + 侧边栏面板为主；PWA 同内核 | 复用 HA 登录/连接，安装即用；PWA 覆盖多端安装 | 仅独立 SaaS 需另登录部署；Add-on 过重 |
| ADR-04 | Blender 5.3.1 → glTF 2.0 (.glb) + Draco/KTX2 | 开源、PBR、Three.js 原生支持、可压缩 | FBX/OBJ 材质动画弱；USD Web 工具链不成熟 |
| ADR-05 | TwinManifest 声明式绑定 + JSON Schema 0.2.0 | 场景与代码解耦、可校验、可版本化 | 代码硬编码实体映射难维护 |
| ADR-06 | 适配器 + 能力探测 | 兼容同 domain 不同品牌差异 | 硬编码能力会误操作/显示假控件 |
| ADR-07 | 不建独立自动化引擎 | HA 场景/脚本/自动化成熟 | 自研规则引擎冲突、增加安全面 |
| ADR-08 | 不建第二数据库，复用 HA Recorder | 避免双写、权限与备份问题；API 读取足够 | 独立 PostgreSQL 存状态：重复且不一致 |
| ADR-09 | 一套前端内核 + 多 Shell（Panel/PWA/Capacitor/Tauri） | 多端一致体验、降低维护成本、可开源复用 | 每端独立代码：长期漂移 |
| ADR-10 | 场景资产文件化、配置项最小化 | 可版本管理、可审计、无数据库依赖 | 将 Manifest 写进独立 DB：升级/备份复杂 |
| ADR-11 | Demo/模拟模式显式标识 | 参考视频即模拟数据；避免把演示当真实能力 | 静默 Mock：误导用户/验收失真 |
| ADR-12 | 版本锁定且 0.x 发布 | 供应链可复现；用户要求不自动升 1.0.0 | 浮动版本易引入不兼容 |