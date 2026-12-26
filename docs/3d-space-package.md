# 3D 空间包（Home Package 1.0）与 Agent 接管闭环

> 版本：随 v1.0.24 维护 · 面向「客户提供图纸 → 项目方加工成 3D 空间包 → 客户导入 → 客户自己的 Agent 接管」的交付方式。
> 本文档同时面向人类实施人员与外部 Agent；外部 Agent 在 MCP 中可先调用 `workspace.guide` 获取精简版流程。
> 仓库自带最小可导入样例生成脚本：`python3 scripts/space-package/gen_minimal_package.py`（无需外部模型即可生成合法 ZIP，便于联调与学习字段契约）。

## 1. 总体流程

1. **客户提供资料**：户型图 / CAD / 现场尺寸与照片、拟安装设备清单（品牌型号或 HA 实体清单）、可选的全屋 GLB 壳层。
2. **项目方加工**：输出标准 ZIP（`manifest.json` + `assets/` + `checksums`），其中包含对象、场景、分区边界（`zones[].bounds`）与可选墙体壳层（`shell`）。
3. **客户导入**：管理员在「设备管理 → 3D 空间」上传 ZIP，平台做结构、路径、哈希与统计对账校验，落库并保存文件。
4. **客户 Agent 接管**：Agent 通过 MCP 读取 `package.get` 的 `shell` 与 `handoff`，按 `nextActions` 顺序完成设备/场景绑定、对象位置微调与场景激活。
5. **校准回写**：管理员在 3D 空间页导出，平台把当前 `anchors`、变换覆盖与重新计算的 `checksums` 写回 ZIP，客户可留存或重新导入。

开源仓库提供的是**包格式、校验、视口渲染、绑定/变换/场景联动与导入导出能力**；自研 3D 模型库与客户空间包资产不随开源代码分发（见 §6）。

## 2. ZIP 结构

```
my-space-1.0.0.zip
├── manifest.json          # 必需，schema_version = 1.0
├── checksums.sha256         # 必需（与导入文件逐项对账）
├── assets/
│   ├── models/*.glb       # 对象模型；允许为空（退化为标记）
│   └── shell/shell.glb    # 可选：全屋壳体 GLB
└── docs/                  # 可选：AGENTS.md / 交付说明
```

导入安全与对账规则（`SpacePackageServiceImpl`）：

- 体积与数量上限：上传 ZIP ≤ 64MB；条目数 ≤ 3000；解压后总大小 ≤ 300MB；单条目解压 ≤ 80MB；
- 允许的文件后缀：`glb` / `gltf` / `bin` / `webp` / `png` / `jpg` / `jpeg` / `md` / `json` / `txt`（`manifest.json` 与 `checksums.sha256` 单独放行；`.obj`、`.fbx`、`.zip` 等一律拒绝）；
- 拒绝：超体积 / 超文件数、绝对路径、`..` 路径穿越、反斜杠、符号链接、重复条目、非白名单后缀；
- 校验：`manifest.json` 必填字段、`package_id + version` 幂等与版本冲突、`stats` 与对象/房间/分区/场景/模型数对账、整包与逐文件 SHA-256；
- `checksums.sha256` 每行格式为 `<64 位小写 sha256><两个空格><包内相对 POSIX 路径>`，不能自列，且须覆盖包内除自身外的全部文件（多文件 / 少文件 / 哈希不符均拒绝）；
- 业务拒绝统一为 HTTP 200 + 业务错误码（`1_100_054_000` 起：`001` 空包、`005` 校验和不符、`006` schema 非法、`007` 同版本内容冲突、`008` 不支持的资产后缀），文案为中文且不暴露服务器路径与堆栈。

### 2.1 `manifest.json` 最小字段契约

| 字段 | 约束 |
|---|---|
| `schema_version` | 字符串，主版本必须为 `1`（如 `"1.0"`） |
| `package_id` | `^[a-z0-9][a-z0-9._-]*$`，≤ 64 字符；与 `version` 组成幂等键（同键不同内容会被拒） |
| `version` | semver 风格（如 `1.0.0`），≤ 32 字符 |
| `kind` | `reference` / `generated` / `custom` |
| `title` | 非空，≤ 128 字符 |
| `units` / `coordinate_system` | 固定 `"meter"` / `"three.js-y-up"` |
| `scale_mode` | `display` / `real`（`real` 为 1:1 真实尺寸） |
| `created_at` | 非空字符串；建议用生成时的 UTC 时间（仓库脚本默认取当前时间，不在源码里写死日期） |
| `stats` | 必须含整数 `room_count` / `zone_count` / `object_count` / `scene_count` / `model_count`，并与 `rooms` / `zones` / `objects` / `scenes` 长度及 `assets.count` 逐项对账 |
| `rooms` / `zones` / `objects` / `scenes` | 均为数组；`zones[].bounds` 提供 `{x0,z0,x1,z1}`（米，`x1>x0`、`z1>z0`）即可自动生成墙体 |
| `objects[]` | 必填 `object_id`（`^obj_[a-z0-9_]+$`，唯一）、`device_uid`（唯一）、`name`、`suggested_domains[]`、`capabilities[]`；可选 `zone_id` / `room` / `semantic_class` / `anchor`（`{x,y,z}` 数字）/ `rot_y_deg`（数字）/ `asset_ref`（包内路径，**可省略或为 `null`**，省略表示无模型标记模式） |
| `scenes[]` | 必填 `scene_key`（唯一）、`actions[]`；每个动作 `action` 只能为 `"set"`，`object_id` 必须存在于 `objects`，`params` 必须为对象 |
| `assets` | 必填 `root`（如 `"assets/"`）与整数 `count`（当前等于 `stats.model_count`） |
| `docs` | 必填（可为对象，如 `{"agent_guide": "docs/AGENTS.md"}`） |

> 最小可导入样例与以上契约保持一致，可直接运行 `python3 scripts/space-package/gen_minimal_package.py --out /tmp/minimal.zip` 生成后导入联调；文档中的字段以本表与 `SpacePackageServiceImpl.validateManifest` 为准。

## 3. 墙体与户型壳层

3D 视口不是只显示设备模型和网格：平台按以下优先级确定「墙体/户型壳层」来源，并在页面顶部明确标注来源与墙段数：

| 优先级 | `shell.source` | 触发条件 | 视口表现 |
|---|---|---|---|
| 1 | `shell_glb` | `manifest.shell.glb`（或 `asset_ref`）指向包内 `.glb/.gltf` | 渲染壳层 GLB（可含精细墙体、门窗、地板、材质）；加载失败自动回退到分区边界并在页面提示 |
| 2 | `shell_walls` | `manifest.shell.walls` 非空 | 按 `x1,z1,x2,z2` 墙段生成半透明墙体与包围地板 |
| 3 | `zone_bounds` | 无上述配置，但 `manifest.zones[].bounds` 有效 | 按分区矩形自动生成地板、去重后的墙边（默认墙高 2.8m、厚 0.1m）与分区标签 |
| 4 | `none` | 以上都没有或 `shell.mode = "none"` | 仅显示对象与参考网格；页面与 `handoff` 明确提示缺少墙体数据，不伪造墙体 |

### 3.1 分区边界（推荐的最小可用方案）

`manifest.zones[]` 中提供米制矩形即可获得可看懂的户型壳层，无需额外 3D 壳层文件：

```json
{
  "zone_id": "living",
  "name": "客厅",
  "floor_id": "f1",
  "floor_name": "一层",
  "bounds": { "x0": -3.2, "z0": -2.4, "x1": 1.8, "z1": 2.6 },
  "area_m2": 25.0
}
```

- 坐标为 three.js 右手系（Y 向上，单位米），`bounds` 是 XZ 平面上的轴对齐矩形；
- 校验要求 `x1 > x0`、`z1 > z0`，四个字段均为有限数字；缺失 `bounds` 仍兼容旧包，但该分区不参与墙体生成；
- 相邻分区共享的边会自动去重，避免重叠墙体闪烁；每个分区生成一块浅色地板和中文分区标签；
- 一个分区至少 4 段墙边；没有分区边界时可用 `shell.walls` 精确控制每段墙。

### 3.2 可选 `manifest.shell` 扩展

```json
{
  "shell": {
    "mode": "auto",
    "glb": "assets/shell/shell.glb",
    "height_m": 2.8,
    "wall_thickness_m": 0.1,
    "walls": [
      { "x1": -3.2, "z1": -2.4, "x2": 1.8, "z2": -2.4, "height_m": 2.8, "thickness_m": 0.12 },
      { "x1": 1.8, "z1": -2.4, "x2": 1.8, "z2": 2.6 }
    ]
  }
}
```

| 字段 | 约束 |
|---|---|
| `mode` | `auto`（默认，按优先级自动选择）/ `zones` / `walls` / `glb` / `none` |
| `glb` / `asset_ref` | 包内相对路径，只能指向 `.glb` / `.gltf`，且文件必须存在于 ZIP 中；`mode=glb` 时必填 |
| `height_m` | 0.5–20，默认 2.8 |
| `wall_thickness_m` | 0.02–1，默认 0.1 |
| `walls` | 最多 2000 段；每段 `x1,z1,x2,z2` 为数字，长度 ≥ 0.01；可选 `height_m` / `thickness_m` 覆盖默认值；`mode=walls` 时不能为空 |

校验失败会以 `1_100_054_0xx` 业务错误码拒绝导入（`shell` 非对象、模式非法、范围越界、GLB 不在包内、墙段为空/非法等），不会写入半成品数据。页面提供「墙体」开关，可随时隐藏壳层查看设备对象。

### 3.3 视口与页面行为

- 默认显示墙体；相机自动按「壳层 + 对象」包围盒取景；选中对象后镜头拉近到对象附近；
- 顶部提示条显示：墙体来源、去重墙边数量、分区边界数量、墙高；`none` 时显示橙色警示与补齐方式；
- 同时显示 `handoff` 摘要：物理对象已绑定/总数、待绑定数量、场景绑定数、动作映射数；
- 「Agent 接管指南」按钮打开弹窗，包含 MCP 端点、请求头、当前包 `handoff` 与 `nextActions`，可一键复制给外部 Agent；
- 这些是「3D 空间包查看与接管视图」；`方案报价 → 方案演示 → 数字孪生` 的 TwinManifest 0.2.0 链路保持不变，两者不互相替代。

## 4. `package.get` 的 `shell` 与 `handoff`

`GET /admin-api/saas/iot/space3d/package/get?id={id}` 与管理端 MCP 工具 `package.get` 返回：

```json
{
  "package": { "id": 1, "packageKey": "my-space", "version": "1.0.0", "title": "示例空间" },
  "objects": [ { "objectId": "obj_1", "name": "示例灯" } ],
  "scenes": [ { "sceneKey": "home", "name": "回家" } ],
  "shell": {
    "source": "zone_bounds",
    "label": "按分区边界自动生成",
    "mode": null,
    "zoneWithBounds": 2,
    "wallCount": 7,
    "heightM": 2.8,
    "thicknessM": 0.1,
    "glb": null
  },
  "handoff": {
    "ready": false,
    "shellSource": "zone_bounds",
    "objects": {
      "total": 1, "physical": 1, "virtual": 0, "bound": 0,
      "boundPhysical": 0, "boundVirtual": 0, "unboundPhysical": 1, "unboundVirtual": 0
    },
    "scenes": {
      "total": 1, "bound": 0, "boundNative": 0, "boundLocal": 0, "unbound": 1,
      "totalActions": 1, "mappedActions": 0, "unmappedActions": 1
    },
    "transformOverrides": 0,
    "nextActions": [
      { "step": 1, "action": "binding.propose", "tool": "binding.propose", "reason": "还有 1 个物理对象未绑定 HA 实体，先批量生成候选与差距说明", "next": "binding.set" }
    ],
    "checklist": ["..."],
    "mcpTools": ["workspace.guide", "package.list", "package.get", "binding.propose", "binding.set", "object.transform", "scene.bind", "scene.activate"]
  }
}
```

`shell.source=none` 时 `nextActions[0]` 为 `package.shell.missing`，提示补齐 `zones[].bounds` 或 `manifest.shell` 后重新导入，或联系项目方定制 3D 空间；这是「外部 Agent 能看懂并补齐」的关键信号，不依赖界面截图的默认推断。

## 5. Agent 接管步骤（MCP）

| 步骤 | 工具 | 说明 |
|---|---|---|
| 0 | `workspace.guide` | 获取全板块工具、流程、限制与 3D 接管说明；`tools/list` 确认当前 Key 授权（每项工具带 `module` / `moduleName` / `moduleEnabled`） |
| 1 | `package.list`、`package.get` | 找到 `packageId`，读取 `shell` 与 `handoff`，确认墙体来源与待办（**ZIP 导入/导出仅管理端页面/REST 提供，MCP 不提供导入导出工具**；仓库 `scripts/space-package/gen_minimal_package.py` 可生成样例包） |
| 2 | `iot.instance.query`、`device.query` | 确认目标 HA 实例与实体（不返回令牌/内网地址） |
| 3 | `binding.propose` → `binding.set` | 先生成候选项与差距说明，人工确认后保存；低置信度、域不匹配、版本冲突均拒绝 |
| 4 | `object.transform` | 调整 `anchor.x/y/z`、`rotY`、缩放；保存后重新 `package.get` 回读 |
| 5 | `scene.bind` → `scene.activate` | 绑定本地场景或 HA 原生 `scene.*`；先 `dryRun=true` 校验，再经人工确认执行；虚拟 HA 实例拒绝执行 |
| 6 | 管理端导出 | 管理员在 3D 空间页导出 ZIP，回写 `anchors` 与 `checksums`，可再次导入 |

边界：

- `package.get` / `workspace.guide` / `binding.propose` 为只读；`binding.set` 与 `scene.activate` 需人工确认；`scene.activate` 为高风险工具；
- 所有结论以工具真实返回为准；接口失败时不得编造成功，也不得自动提交低置信度绑定；
- 不具备真实 HA 令牌的虚拟实例仅用于演示，场景激活会返回明确错误。

## 6. 开源边界与定制 3D 空间

- 开源仓库只包含平台代码、包格式、校验与渲染/绑定能力，以及少量 CC0 办公家具占位模型（供方案演示页按需加载）；
- **自研 3D 模型库、全屋样板间、客户图纸与客户空间包默认保持私有**：不进公开仓库、不上传 CDN、不作为 Release 附件；
- 客户可自带 GLB 模型与壳层；也可由项目方按图纸定制标准 3D 空间包（含 `manifest.json`、`zones[].bounds`、可选 `shell.glb` / `shell.walls`、场景与文档），交付后客户导入并由客户自己的 Agent 接管绑定与校准；
- 联系方式：通过项目仓库公开 Issue / 维护方公开渠道说明图纸范围与交付格式，避免在公开仓库粘贴客户敏感图纸。

## 7. 迁移与兼容性

- v1.0.15 起不新增 3D 空间包数据库表（截至 v1.1.2 全库 241 张表：`iot_space_package` / `iot_space_object_binding` / `iot_space_object_transform` / `iot_space_scene_binding` 四张表沿用 1.0.14 结构）；
- v1.0.24 修复：省略 `asset_ref` / `anchor` / `rot_y_deg` 字段时不再误判为非法（此前仅对缺失字段返回 null 的写法才通过），最小样例包可只写必填字段；
- 旧空间包（无 `shell`、无 `zones[].bounds`）仍可导入：`shell.source=none`，视口显示对象与网格，界面与 `handoff` 明确提示补齐；
- `package.get` 响应在原有字段上**新增** `shell` / `handoff`，不删除、不改名旧字段；
- 管理端原有 TwinManifest 0.2.0 数字孪生（方案演示）链路保持原样。