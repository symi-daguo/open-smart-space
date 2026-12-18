# 05 · Home Assistant 集成方案

**版本**：V0.2.0 ｜ **日期**：2026-12-18 ｜ **目标 HA**：2026.12.2+

## 1. 定位与边界

本项目是 Home Assistant 的**表现层插件**，不是新的智能家居平台：

- HA 负责：设备发现/接入、实体状态机、服务调用、权限、自动化、场景/脚本、Recorder 历史。
- Twin 负责：3D 户型展示、实体↔场景节点绑定、状态视觉映射、交互控件、场景快捷入口。
- 集成 Python 侧只做：注册侧边栏面板、托管静态前端与场景资产、提供配置入口（可选），**不重复订阅 state_changed**。

## 2. 为什么选择“自定义集成 + 侧边栏面板”

| 方案 | 登录 | 安装 | 维护成本 | 结论 |
|---|---|---|---|---|
| **自定义集成 + panel_custom 侧边栏面板** | 直接复用 HA 登录态 `hass` | HACS 一键安装 | 低 | **主方案** |
| 独立 PWA | 需 OAuth2 登录 HA | 额外部署静态站点/反代 | 中 | 后续版本复用内核 |
| iframe Lovelace 卡片 | 依赖 HA 前端 session/同源 | 配置简单但能力受限 | 中 | 不作为主形态 |
| HA Add-on（Ingress） | Supervisor 鉴权 | 需 Add-on 仓库 | 高（容器构建/更新） | 不采用 |

## 3. 鉴权与连接

### 3.1 面板模式（主）

HA 加载 `panel_custom` 面板时会将 `hass` 对象设置到自定义元素实例上。该对象包含：

- `hass.states`：当前全部实体状态快照；
- `hass.callService(domain, service, data, target)`；
- `hass.connection`：已鉴权的 `home-assistant-js-websocket` 连接；
- `hass.user`、`hass.language`、`hass.themes`、`hass.areas/devices/entities`（若当前 HA 前端版本提供）。

Shell 层负责把 `hass` 适配成 `HassApi`，React 根组件不直接依赖全局对象。面板不需要 token，不得从 URL query 读取 token。

### 3.2 独立 PWA 与原生壳（P0 PWA / P1 原生壳）

使用 HA 官方 OAuth2 流程（授权码 + PKCE/refresh token），通过 `home-assistant-js-websocket` 的认证能力保存/刷新 token。Token 只存于内存或受控存储；PWA 不将长期令牌写入普通 localStorage，Capacitor/Tauri 壳使用 OS 安全存储/钥匙串；不得写入构建产物或日志。独立 PWA 属 P0（0.4.0），Capacitor 9.2.0 / Tauri 2.13.x 原生壳属 P1 可选目标，详见 `13_MULTIPLATFORM_AND_DATA_CONTRACT.md`。

### 3.3 断线与恢复

- 监听连接状态：`connected / reconnecting / auth_failed / disconnected`。
- 断线时顶部显示非阻塞横幅，保留最后一次状态并标记“数据可能已过期”；控制按钮禁用或排队提示。
- 重连成功后重新拉取 `get_states` 全量快照，再恢复事件订阅；不重放未确认命令（避免重复开灯/开锁）。
- 页面 `visibilitychange` 隐藏时降低渲染帧率；恢复可见时补拉状态。

## 4. 需要的 HA API 与命令（数值以 HA 2026.12 文档为准）

### 4.1 WebSocket（`hass.connection`）

| 能力 | 方式 | 用途 |
|---|---|---|
| 初始状态 | `get_states` / `hass.states` | 首屏渲染 |
| 实时状态 | `subscribe_events`（`event_type: "state_changed"`），官方库封装 `subscribeEntities` | 设备状态更新 |
| 调用服务 | `call_service`（`domain/service/service_data/target`）或 `hass.callService` | 控制设备/触发场景 |
| 区域/设备/实体注册表 | `config/area_registry/list`、`config/device_registry/list`、`config/entity_registry/list` | 房间分组与实体元数据；若权限不足则降级使用 `hass` 缓存/Manifest 中的房间 |
| 楼层注册表（若可用） | `config/floor_registry/list` | 多楼层选择 |
| 历史数据 | `history/history_during_period` | 环境监测/能源模块（P1） |
| 长期统计 | `recorder/statistics_during_period` | 能耗/温湿度长期曲线（P1） |
| 摄像头 | `camera` 实体快照代理 `/api/camera_proxy/<entity_id>`；实时流按 HA 支持使用 `camera/stream`（WebSocket/HLS/WebRTC，取决于集成）；PTZ/录制只在实体支持时调用对应服务 | 摄像头 Inspector、3D 视锥 |
| 服务/场景/脚本 | `call_service`（如 `scene.turn_on`、`script.turn_on`、`camera.record` 等） | 场景与设备操作 |

> 实现时先检查 `hass.connection` 与前端缓存是否存在；所有 `sendMessagePromise` 调用必须处理 `ERR_UNAUTHORIZED`/`ERR_NOT_FOUND`，不得让单次注册表失败阻塞整个场景渲染。

### 4.2 REST API（仅历史或非实时场景兜底）

- `GET /api/states`、`GET /api/states/<entity_id>`；
- `POST /api/services/<domain>/<service>`；
- `GET /api/history/period/<timestamp>`；
- `GET /api/camera_proxy/<entity_id>`（快照，需带 HA 鉴权）。
- 面板模式优先 WebSocket；REST 仅用于调试、历史/快照等非实时查询，必须携带 HA 鉴权头且不记录日志。

### 4.3 自定义集成认证资产 API

前缀 `/api/ha_digital_twin/v1`（`HomeAssistantView`，`requires_auth=True`）：
- `GET /homes`、`GET /homes/{homeId}/manifest`、`GET /homes/{homeId}/assets/{path}`、`GET /homes/{homeId}/thumbnail`、`POST /homes/{homeId}/validate`（管理员）。
- 仅允许 Manifest 声明的相对路径；拒绝 `..`、绝对路径、外链；限制文件大小与类型；禁止目录列表。
- 错误统一 `{ "error": { "code", "message", "details" } }`；日志不记录 token 或绝对文件路径。

## 5. 自定义集成结构（HACS）

```text
custom_components/ha_digital_twin/
├── manifest.json
├── __init__.py
├── const.py
├── config_flow.py
├── panel.py
├── http.py
├── validator.py
├── diagnostics.py
├── services.yaml
├── translations/
│   ├── en.json
│   └── zh-Hans.json
└── frontend/                 # pnpm build 产物（含 assets/）
```

`manifest.json` 关键字段：

```json
{
  "domain": "ha_digital_twin",
  "name": "HA Digital Twin Home",
  "version": "0.2.0",
  "documentation": "https://github.com/<org>/ha-digital-twin",
  "issue_tracker": "https://github.com/<org>/ha-digital-twin/issues",
  "codeowners": ["@<org>"],
  "dependencies": ["http", "frontend"],
  "requirements": [],
  "iot_class": "local_push",
  "config_flow": true
}
```

注册面板（示例，具体签名以 HA 2026.12 API 为准）：

```python
from homeassistant.components import panel_custom

await panel_custom.async_register_panel(
    hass,
    frontend_url_path="digital-twin",
    sidebar_title="数字孪生",
    sidebar_icon="mdi:home-city-outline",
    webcomponent_name="ha-digital-twin-panel",
    module_url="/ha_digital_twin/frontend/panel.js",
    embed_iframe=False,
    trust_external=False,
    require_admin=False,
)
```

静态资源使用 HA 提供的静态路径注册接口（`StaticPathConfig` / `async_register_static_paths`，以 2026.12 实际 API 为准），URL 前缀 `/ha_digital_twin/frontend/` 仅托管构建产物；用户户型资产通过认证的 `HomeAssistantView` 读取 `/config/ha_digital_twin/`，禁止任意路径读取与目录列出。

### 5.1 前端自定义元素壳

```ts
class HaDigitalTwinPanel extends HTMLElement {
  private root = createRoot(this.attachShadow({ mode: 'open' }));
  set hass(hass: HassObject) {
    // 传递到 shell 层；节流/比对后再更新 React store
    this.api?.updateHass(hass);
  }
  connectedCallback() { /* 挂载 React，注入 PanelHassApi */ }
  disconnectedCallback() { /* 卸载、退订 */ }
}
customElements.define('ha-digital-twin-panel', HaDigitalTwinPanel);
```

注意：自定义元素可能被 HA 重新创建或重复设置 `hass`；必须幂等挂载、在 `disconnectedCallback` 取消订阅与动画循环，避免内存泄漏。

### 5.2 配置与场景资产路径

- 集成配置项（config entry options）：默认户型 ID、场景根目录（固定允许 `/config/ha_digital_twin` 下相对路径）、是否启用诊断日志、默认主题。
- 目录建议：

```text
/config/ha_digital_twin/
├── homes/
│   └── home-001/
│       ├── twin.json                # TwinManifest
│       └── scene.glb                # 及可选 KTX2 贴图
└── thumbs/
    └── home-001.png
```

- 集成启动时读取 `twin.json` 并做 JSON Schema 校验；错误写入 HA log 与诊断接口，面板显示可读错误。

### 5.3 数据与数据库边界（摘要）

- **唯一历史数据库**：HA Recorder（默认 SQLite，支持 PostgreSQL/MySQL）；Twin 不直连、不执行 SQL、不改 schema。
- **读取**：历史/统计通过 `history/history_during_period` 与 `recorder/statistics_during_period`；当前状态通过 `hass.states` / `subscribeEntities`；注册表通过 `config/*_registry/list`。
- **写入**：设备操作只通过 `call_service`；场景/自动化由 HA 执行；Recorder 由 HA 写入。
- **文件存储**：场景清单/GLB 放 `/config/ha_digital_twin/homes/<id>/`，版本化、只读校验；集成配置在 HA config entry；UI 偏好仅本地 `localStorage`。
- 完整对象责任矩阵、数据库表映射与自定义 API 错误格式见 `13_MULTIPLATFORM_AND_DATA_CONTRACT.md`。

## 6. 实体适配器规范（MVP）

每个 adapter 输入 `HassEntity` + binding options，输出 `DeviceViewState`；命令通过 `CommandController` 调 HA。参数与能力严格按 HA 2026.12.2 实际属性，不虚构不存在的能力。

| HA domain | 读取字段 | 可执行服务 | 3D/UI 视觉映射 | 能力校验 |
|---|---|---|---|---|
| `light` | `state`, `brightness`, `color_mode`, `hs_color`/`rgb_color`, `color_temp_kelvin`, `min_color_temp_kelvin`, `max_color_temp_kelvin`, `supported_color_modes`, `effect` | `light.turn_on` / `turn_off` / `toggle` | 灯具 emissive 与颜色/亮度平滑变化；房间点光（受预算限制）；Inspector：开关、白光/彩光分段、色温滑杆、色相色环（0–360°）、亮度 0–100% | 仅当 `supported_color_modes` 含 `color_temp` 时显示白光色温；含 `hs`/`rgb`/`rgbw`/`rgbww`/`xy` 时显示彩光；无 `brightness` 时只显示开关 |
| `switch` / `input_boolean` | `state` | `switch.toggle` / `turn_on` / `turn_off`（`input_boolean` 同理） | 插座/继电器指示发光；开关控件 | 无亮度/颜色控件 |
| `cover` | `state`, `current_position`, `current_tilt_position`, `supported_features`, `device_class` | `cover.open_cover` / `close_cover` / `stop_cover` / `set_cover_position` | 窗帘/卷帘/车库门开合动画；位置滑块；门型按 `device_class` | `supported_features` 不含 set_position 时只给开/关/停 |
| `climate` | `state`, `current_temperature`, `current_humidity`, `temperature`, `target_temp_step`, `min_temp`, `max_temp`, `hvac_modes`, `hvac_action`, `fan_modes`, `fan_mode`, `swing_modes`, `swing_mode`, `preset_modes`, `supported_features` | `climate.set_temperature` / `set_hvac_mode` / `set_fan_mode` / `set_swing_mode` / `turn_on` / `turn_off` | 室温/湿度指标；目标温度滑杆；模式（制冷/制热/自动/送风/除湿/关）、风速（低/中/高，实际值按 `fan_modes`）、风向（摆风/左/正/右，实际值按 `swing_modes`）；3D 气流颜色/强度/方向由状态驱动；出风口规格为 Manifest 展示字段 | 各控件仅当对应 value 列表包含该值且 `supported_features` 允许时显示；`min_temp/max_temp/target_temp_step` 读实体属性 |
| `sensor` | `state`, `unit_of_measurement`, `device_class`, `state_class` | 无（只读） | 数值徽标；温度/湿度/PM2.5/CO2/功率等按 `device_class` 图标与阈值告警 | 数值解析失败显示原值；`unavailable/unknown` 单独态 |
| `binary_sensor` | `state`, `device_class` | 无（只读） | 门窗开合、人体感应房间高亮、烟雾/漏水告警态 | `device_class` 决定图标与告警级别 |
| `lock` | `state`, `changed_by`, `supported_features` | `lock.lock` / `lock.unlock`（`open` 需 capability） | 门锁图标/状态色；解锁需二次确认（可配置） | 不把 `unlocked` 误显示为安全；`jammed` 告警 |
| `fan` | `state`, `percentage`, `preset_modes`, `supported_features` | `fan.turn_on` / `turn_off` / `set_percentage` / `set_preset_mode` | 风机/扇叶旋转速度；开关/风速 | 按 `supported_features` 显示百分比/预设 |
| `camera` | `state`, `attributes.entity_picture`, `supported_features`, `brand`/`model`（若提供） | 快照代理（默认）；`camera.ptz_zoom` / `camera.ptz_pan_tilt`（仅支持 PTZ 的集成）；`camera.record`（仅支持录制时） | 3D 视锥（选中/分类激活）与摄像头徽标；Inspector：监看快照/流、数字变焦（1×/2×/4×）、按能力显示回放/记录/调整视向；Demo 模式显示“模拟录制/虚拟机位” | 不假设所有摄像头支持回放/录制/PTZ；不支持时 Tab/按钮禁用并说明；**不**直连 RTSP，不暴露凭据 |
| `valve` | `state`, `current_position`, `supported_features` | `valve.open_valve` / `close_valve` / `set_valve_position` / `toggle` | 水路阀门开合/位置；管路发光状态 | 按 `supported_features` 显示开/关/位置 |
| `media_player` | `state`, `media_title`, `media_artist`, `entity_picture`, `volume_level`, `is_volume_muted`, `source`, `supported_features` | P0 只读；P1 增加 `media_play_pause` / `volume_set` / `media_next_track` 等按 feature | 电视/音箱屏幕纹理、正在播放浮层；音量 P1 | 仅按 `supported_features` 启用控制 |
| `scene` / `script` / `button` | `state`（按钮可无） | `scene.turn_on`、`script.turn_on`（可带变量）、`button.press` | 控制面板/场景按钮快速操作；调用后 toast 提示 | 不在前端伪造执行结果 |

### 6.1 通用规则

1. 任何控制前检查 `entity.state !== 'unavailable' && !== 'unknown'`；不可用实体仍可选中查看原因，但控制按钮禁用并显示原因。
2. 颜色模式：`color_mode` 可能为 `onoff/ brightness/ color_temp/ hs/ rgb/ rgbw/ rgbww/ xy/ white`；只渲染受支持能力，不根据亮度自行编造 RGB。
3. 服务调用要带 `entity_id`；批量操作/场景调用要处理部分失败（HA 返回/状态回读判断）；控制命令使用 `call_service`，禁止直接写数据库。
4. 单位：直接显示 `unit_of_measurement`；不做未声明的单位换算；温度格式按 `hass.config.unit_system`。
5. `entity_id` 稳定但用户可改名：Manifest 绑定用 `entity_id` 作为主键，同时保存 `unique_id`/设备名供诊断（若 registry 可读）。
6. 错误消息：捕获 HA WebSocket error（`code/message`），转换为用户可读提示；日志不打印令牌与完整设备隐私信息。
7. 动态特效仅响应真实状态：e.g. `climate` 状态 `cool`/`heat`/`fan_only` 且开启时显示气流；`light` on 时发光；`camera` 在线且选中时显示视锥；Demo 源必须标注模拟。
8. 摄像头：快照/流 URL 通过 HA 代理获取；离开视角、页面隐藏或切换设备时停止拉流并释放纹理；回放/录制能力由集成实际支持决定，前端不得臆造。

## 7. 设备接入与兼容性指南

### 7.1 HA 不是“所有设备都自动支持”

HA 通过成百上千个集成接入设备，但每个设备是否可用取决于协议与集成实现。项目文档和销售口径必须统一使用下表分级，禁止向客户承诺“任何设备都能接”。

| 等级 | 协议/来源 | 接入方式 | 依赖 | 项目建议 |
|---|---|---|---|---|
| A | Matter | HA 内置 Matter 集成 + Matter Server | 需 IPv6/Thread 边界路由（Thread 设备）或 Wi-Fi | 首发主推；HA 2026.12 已支持 Matter 1.5 Closure 等新设备类型 |
| A | Zigbee | ZHA 或 Zigbee2MQTT 2.14.4 + Mosquitto | 协调器；2.4GHz 干扰 | 二选一，不共用同一协调器；Z2M 设备库更新快 |
| A | Z-Wave | Z-Wave JS | 800 系列 Stick 等 | 本地稳定，适合门锁/传感器 |
| A | ESPHome / MQTT | HA 原生 | 自建/开源硬件；MQTT Broker | 适合定制面板/传感器，可完全离线 |
| A | 局域网官方集成 | HA 内置（如部分摄像头/音箱/电视） | 部分功能依赖云 | 逐个实测 |
| B | 厂商云集成 | HA 官方集成/账号登录 | 厂商云可用性、限流 | 接受云依赖并在界面标注；不要把云端当本地 |
| C | HACS/社区集成 | 安装第三方集成 | 维护者、HA 升级兼容性 | 只做视觉兼容，不做 SLA |
| D | 无集成私有协议 | 需定制集成/硬件桥接/替换 | 高成本、风险高 | 不列入标准交付；单独评估 |

### 7.2 设备上线前检查（绑定前）

- [ ] 设备已在 HA 中正常接入，实体状态可实时变化；
- [ ] 已在 HA 中分配 Area（房间）且有可读 `friendly_name`；
- [ ] 在 HA 开发者工具中测试目标服务（开/关/设值）成功；
- [ ] 确认 `supported_features`、`supported_color_modes`、`device_class` 等能力字段；
- [ ] 对云依赖/局域网延迟有记录；
- [ ] 在 `TwinManifest` 中绑定 `entity_id` 与 3D 节点，并完成至少一次状态往返测试。

### 7.3 首发验证组合（建议）

- Matter：1 个灯 + 1 个开关 + 1 个窗帘/门磁类 Closure；
- Zigbee（ZHA 或 Z2M）：1 个传感器 + 1 个灯；
- MQTT/ESPHome：1 个自制开关/传感器；
- 官方云集成：1 个媒体播放器或摄像头（验证云端降级提示）；
- 所有类别覆盖：light、switch、cover、climate、sensor、binary_sensor、lock、fan、media_player、scene/script。

## 8. HACS 分发要求

- 仓库根目录含 `hacs.json`（`name`、`render_readme`、`homeassistant` 最低版本 `2026.12.0`）与 `custom_components/ha_digital_twin/`。
- 按 HACS 规范添加品牌资源（`brand/` 或 HACS 支持的方式），且不使用任何第三方品牌/Logo。
- 发布标签 `v0.x.y`；每个 Release 附带构建产物（前端已打进 `frontend/`）、CHANGELOG 与校验摘要。
- CI 必须运行：`hassfest`、HACS Action 校验、Python 测试、前端构建与 E2E 冒烟。

## 9. 摄像头与媒体

- 摄像头（P0/P1 分层）：通过 HA `camera` 实体取快照（`/api/camera_proxy`）或 `camera/stream`（HLS/WebRTC，按集成支持）；MVP 不直接连 RTSP，不把摄像头账号写入前端。3D 场景中只在使用时加载视频纹理，离开视角/页面隐藏时停止拉流并释放资源。
- 回放/录制：非所有摄像头支持。`记录` 仅在实体/集成支持录制（如 `camera.record` 可用）时启用；`回放` 仅在配置了兼容的媒体源/历史片段时启用。不支持时禁用并显示原因；Demo 模式用带“模拟录制/虚拟机位”的虚拟画面演示，不冒充真实能力。
- 3D 视锥：选中或摄像头分类激活时显示；离线/不可用时隐藏。视锥方向/角度/长度来自 Manifest `camera` 节点 options（默认值可改），不是 HA 标准属性。
- 媒体播放器：优先 `entity_picture` 做屏幕纹理；注意 CORS/HA 代理路径与图片缓存；无封面时显示实体名与状态。

## 10. 测试清单

1. 无 HA 连接（Mock）：组件渲染、适配器单测、场景加载、空状态、Demo 模式标识。
2. HA 测试容器/真实实例：
   - 面板加载、`hass` 注入、`subscribeEntities` 首次快照与增量更新；
   - 各 domain 控制成功/失败/不可用；light 色相/亮度/色温；climate 温度/模式/风速/风向；camera 快照/流/能力降级；
   - 断网 30s 重连、页面切换前台后台；
   - 权限不足的注册表读取与降级；
   - 资产 API 认证/路径穿越/大小限制；
   - 所有 UI 交互 E2E（分类栏、楼层切换、Inspector、滑块、色环、键盘、移动视口）。
3. 真实设备试点：每种首发协议至少 1 个真实设备，记录延迟与兼容性报告。