# 07 · 数据模型与场景绑定规范

**版本**：V0.2.0 ｜ **Schema 版本**：`0.2.0`（`schemas/twin-manifest.schema.json`，JSON Schema draft 2020-12）  
**示例**：`templates/twin-manifest.example.json`（两层、4 房间、19 节点、16 绑定）

## 1. 设计目标

- **声明式**：场景几何由 `.glb` 承载，语义绑定由 `twin.json` 承载，两者通过稳定的节点名/`twinId` 关联。
- **可校验**：JSON Schema + 客户端 Zod + 集成侧 Python 校验，错误可定位到字段。
- **可迁移**：版本号 `schema_version` + 迁移函数；绑定不依赖实体名/friendly_name。
- **可批量制作**：场景制作人员只需遵守命名约定并填写绑定表，无需改前端代码。
- **安全**：Manifest 不允许任意外部 URL、任意脚本、任意模板；`service` 只允许 `domain.service` 形式并由白名单/用户确认控制。

## 2. 文件组织

```text
/config/ha_digital_twin/homes/<home-id>/
├── twin.json          # TwinManifest（本规范）
├── scene.glb          # 压缩后的 glTF 2.0 二进制
├── textures/          # 可选：KTX2 外部贴图（优先内嵌到 GLB）
└── thumbnail.webp     # 可选：户型缩略图
```

## 3. 顶层结构

```json
{
  "schema_version": "0.2.0",
  "id": "home-001",
  "name": "示例之家",
  "units": "metric",
  "scene": {
    "glb": "scene.glb",
    "up_axis": "Y",
    "unit": "m",
    "scale": 1.0,
    "background": "#e7edf4"
  },
  "cameras": [],
  "floors": [],
  "ui": {
    "default_floor_id": "f1",
    "default_camera_id": "overview",
    "theme": "auto",
    "show_room_labels": true,
    "room_tint": true,
    "modules": ["devices", "environment", "energy", "security", "settings"],
    "subsystems": ["floor", "camera", "control_panel", "lighting", "hvac", "curtain", "door_window", "access", "smoke", "water_leak", "water_valve", "network"]
  },
  "rooms": [],
  "nodes": [],
  "bindings": [],
  "actions": [],
  "paths": [],
  "theme": { "accent": "#2f7cf6", "warm": "#ffb454" }
}
```

| 字段 | 必填 | 说明 |
|---|---|---|
| `schema_version` | 是 | Manifest 语义版本（当前 `0.2.0`） |
| `id` | 是 | 户型 ID，`[a-z0-9][a-z0-9_-]*` |
| `name` | 是 | 显示名称（用户可见） |
| `units` | 是 | `metric` 或 `imperial`（仅影响 UI 显示，场景内部统一米） |
| `scene.glb` | 是 | 相对当前目录的 GLB 路径；禁止 `http(s)://`、`..` |
| `scene.up_axis` | 是 | 固定 `Y`（glTF 标准） |
| `scene.unit` | 是 | 固定 `m` |
| `scene.scale` | 是 | 场景缩放，默认 1.0 |
| `scene.background` | 否 | Canvas 背景色（`#RRGGBB`） |
| `cameras[]` | 是 | 至少一个 `overview` 相机 |
| `floors[]` | 否 | 楼层；多楼层时用于楼层卡片（参考界面 1F/B1） |
| `ui` | 否 | 界面默认楼层/相机、主题、房间标签/色块、顶部模块与左侧子系统显示配置 |
| `rooms[]` | 否 | 房间与相机映射、房间颜色（用于地面半透明色块） |
| `nodes[]` | 是 | 可选中/绑定节点（设备、房间、marker） |
| `bindings[]` | 否 | 实体绑定（含 camera / valve 等 adapter） |
| `actions[]` | 否 | 场景/脚本按钮或节点点击动作 |
| `paths[]` | 否 | 发光连接路径折线 |
| `theme` | 否 | 自定义强调色/暖光色（覆盖默认浅色 token） |

## 4. 子结构定义

### 4.1 Camera

```json
{
  "id": "overview",
  "name": "总览",
  "position": [6.5, 7.2, 7.5],
  "target": [0, 0.7, 0],
  "zoom": 1.0,
  "room_id": null
}
```

- `position`/`target` 为场景世界坐标（米）；`zoom` 为相对默认正交视图倍率（0.5–4）。
- 至少一个 `id="overview"`；每个房间可指定 `camera_id` 作为聚焦预设。

### 4.2 Floor

```json
{ "id": "f1", "name": "一层", "level": 1, "visible_by_default": true }
```

- `level` 从 1 开始；多楼层时默认只显示当前楼层（可切换“全部显示”调试）。
- GLB 中房间节点通过 Manifest `room.floor_id` 关联楼层，而非在 GLB 里硬编码业务逻辑。

### 4.3 Room

```json
{
  "id": "living",
  "name": "客厅",
  "floor_id": "f1",
  "area_m2": 24.5,
  "camera_id": "living-view",
  "color": "#66d9ff"
}
```

- `room.id` 与节点命名 `Room_living` 配套（可选，Manifest 显式为准）。
- `color` 可选，用于房间高亮/图例。

### 4.4 Node

```json
{
  "id": "living_main_light",
  "name": "客厅主灯",
  "mesh_node": "Device_living_main_light",
  "room_id": "living",
  "kind": "device",
  "tags": ["light"],
  "pick_radius": 0.25
}
```

| 字段 | 说明 |
|---|---|
| `id` | 场景内唯一 `[a-z0-9][a-z0-9_-]*`；绑定与用户选择均以此为准 |
| `mesh_node` | GLB 中节点名（Object3D.name）；缺失时进入 diagnostics |
| `room_id` | 必须引用存在的 room（可为空仅当 `kind=room`） |
| `kind` | `device` / `room` / `marker`；决定拾取方式与图标 |
| `tags` | 自由标签（如 `light`、`climate`、`outdoor`），用于过滤/样式 |
| `pick_radius` | 可选，命中代理球半径（米），默认 0.2 |

> 约定：GLB 中节点名必须保持稳定；Blender 导出前清理重复 `.001` 后缀，避免重名导致绑定歧义。

### 4.5 Binding

```json
{
  "id": "bind_entry_camera",
  "node_id": "entry_camera",
  "entity_id": "camera.front_door",
  "adapter": "camera",
  "options": {
    "fov_deg": 60,
    "cone_length": 3.5,
    "preview": "auto",
    "playback": false,
    "recording": false,
    "ptz_zoom": false
  }
}
```

```json
{
  "id": "bind_living_climate",
  "node_id": "living_climate",
  "entity_id": "climate.living_ac",
  "adapter": "climate",
  "options": { "outlet_label": "侧送 1750×150 mm", "airflow_preview": true }
}
```

- `node_id` 必须存在；一个节点可绑定多个实体，但 MVP 一个主实体 + adapter 可选 secondary 扩展。
- `entity_id` 是 HA 主键；若实体被禁用/删除，场景仍加载，节点显示“绑定实体不存在”。
- `adapter` 为 `light | switch | cover | climate | sensor | binary_sensor | lock | fan | camera | valve | media_player | scene | script | button`。
- `options` 为适配器扩展参数（由各 adapter 定义并校验）；禁止存放 token/密钥。
  - `camera`：视锥参数 `fov_deg`/`cone_length` 为 3D 展示配置；能力字段（`playback`/`recording`/`ptz_zoom`）仅为期望值，**最终以 HA 实体实际能力为准**，前端必须再做能力检测；Demo 源需在 UI 标注。
  - `climate`：`outlet_label` 为静态出风口规格展示（如参考图 `侧送 1750×150 mm`）；实际温湿度/模式/风速/风向全部来自 HA 实体属性。
  - `light`：`color_mode` 可为 `auto`；`effect` 可控制发光特效（`glow` 等），不改变设备能力判断。

### 4.6 Action

```json
{
  "id": "act_movie_scene",
  "label": "观影模式",
  "icon": "clapperboard",
  "node_id": "living",
  "trigger": "tap",
  "service": "scene.turn_on",
  "target": { "entity_id": "scene.movie_time" },
  "data": {},
  "confirm": false
}
```

- `service` 必须匹配 `^[a-z_]+\.[a-z_]+$`；前端只执行 Manifest 明确声明且用户触发或节点绑定操作的服务。
- `confirm: true` 时（如 `lock.unlock`、`cover.open_cover` 车库门）弹出确认。
- `trigger`：`tap` / `long_press` / `double_tap` / `button`（底部 Dock 快捷按钮使用 `button`，无需 `node_id`）。

### 4.7 Path（连接路径）

```json
{
  "id": "path_living_chain",
  "name": "客厅设备链路",
  "points": [[-2.1, 0.02, 1.3], [0.4, 0.02, 0.8], [2.6, 0.02, -1.2]],
  "source_entity": "light.living_main",
  "color": "#66d9ff",
  "style": "flow",
  "visible": true
}
```

- `points` 为折线控制点（至少 2 个）；运行时用 CatmullRom 平滑或 TubeGeometry 渲染。
- `source_entity` 可选：实体开启/活跃时提高亮度或播放流向动画；无实体则静态装饰。
- `style`: `static | flow | pulse`；`flow` 受 reduced-motion 影响自动关闭。

### 4.8 UI 配置

`ui` 为可选对象，所有字段均可省略并使用默认值：

| 字段 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `default_floor_id` | string | 第一层 | 首屏选中楼层，必须引用存在的 floor（运行时校验） |
| `default_camera_id` | string | `overview` | 首屏相机预设 |
| `theme` | `auto \| light \| dark` | `auto` | 默认浅色；`auto` 跟随 HA 主题（面板模式）或系统主题 |
| `show_room_labels` | boolean | `true` | 3D 房间名标签显隐 |
| `room_tint` | boolean | `true` | 房间地面半透明色块显隐（颜色来自 `rooms[].color`） |
| `modules` | array | `["devices","environment","energy","security","settings"]` | 顶部胶囊模块顺序；可选 `home`（首页）、`scenes`（场景）、`facility_parking`/`facility_personnel`（园区扩展，家庭 MVP 默认关闭） |
| `subsystems` | array | 全 12 项 | 左侧分类栏顺序；枚举：`floor`、`camera`、`control_panel`、`lighting`、`hvac`、`curtain`、`door_window`、`access`、`smoke`、`water_leak`、`water_valve`、`network` |

- 家庭场景默认 `modules` 不包含停车/人员；如用作园区演示可在 Manifest 显式配置。
- `subsystems` 中的分类即使没有绑定实体也会显示空态（可点击取消过滤），避免布局跳动；也可由 Manifest 裁剪。

## 5. 运行时校验与错误处理

1. **加载阶段**：`fetch twin.json` → JSON 解析 → JSON Schema 校验 → Zod 解析；失败显示具体路径（如 `bindings[3].entity_id`）。
2. **引用一致性**：node/room/floor/camera 引用必须存在；不存在时生成 diagnostics 项并跳过该项，不崩溃。
3. **GLB 对照**：加载完成后扫描 Scene 节点，与 `nodes[].mesh_node` 比对；缺失/多余分别列出。
4. **实体对照**：订阅 `hass.states` 后逐 binding 检查 `entity_id` 是否存在；不存在的 binding 标记 `entity_missing`，在 Inspector 显示。
5. **兼容迁移**：`schema_version` 主版本不同则拒绝加载并提示升级；次版本通过迁移函数补齐默认值。

## 6. Blender 到 Manifest 的制作约定

1. 房间空节点：`Room_<room_id>`；设备节点：`Device_<node_id>`；可见 mesh 作为子级或同名 mesh。
2. 所有对象应用缩放（scale 1,1,1）、旋转（rotation 0）；单位米。
3. 自定义属性（可选）：`twin_id`；导出时保留 extras；**Manifest 才是最终绑定来源**。
4. 灯光以材质 emissive 为主，设备灯位置用空节点 `Light_<node_id>` 标记，运行时由前端创建受限点光。
5. 导出：`glTF 2.0 (.glb)`，+Y Up，应用修改器，压缩 Draco（几何）+ KTX2（贴图）；运行 glTF Validator 通过后入库。
6. 资产优化报告（三角面、draw call 估算、纹理尺寸、压缩后大小）随场景 PR 提交。

## 7. 持久化与配置

- 不在本项目数据库存储设备状态；状态全部来自 HA。
- 用户偏好（上次楼层/视角/选中设备/主题）可存 `localStorage`（不含敏感信息），键前缀 `ha-digital-twin:<homeId>`。
- 集成配置存 HA config entry options；场景文件存 `/config/ha_digital_twin/`，由用户/管理员通过文件或后续 Twin Studio 导入。
- 历史数据不复制到前端存储；需要时调用 HA Recorder API。

## 8. Schema 与示例

- 正式 Schema：[`../schemas/twin-manifest.schema.json`](../schemas/twin-manifest.schema.json)
- 最小完整示例：[`../templates/twin-manifest.example.json`](../templates/twin-manifest.example.json)

### 8.1 版本迁移

- `0.1.0 → 0.2.0`：新增可选 `ui`、新增 `camera`/`valve` 适配器、示例背景/主题改为浅色基线、绑定 `options` 扩展字段；旧 0.1.0 文档可自动补默认值升级（`schema_version` 改为 `0.2.0`，`ui` 用默认值，adapter 不变）。
- 非可选字段变动需提供迁移函数与单测；主版本不兼容时拒绝加载并提示升级。

改动 Manifest 结构时：

1. 先改 Schema 与示例并通过 JSON Schema 校验（npm 实施后可用 `ajv`，当前已用 Python `jsonschema` Draft 2020-12 校验通过）；
2. 补充迁移函数与单测（旧版本可升级）；
3. 更新本文件与 `CHANGELOG.md`；
4. 至少一个真实场景完成回归。