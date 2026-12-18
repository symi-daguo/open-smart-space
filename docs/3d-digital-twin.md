# 3D 数字孪生（方案演示）

> 版本：1.0.1 起提供  
> 入口：管理端方案 → 演示页 `/plan/viewer`（以及免登录分享页）→ 底部视角切换「孪生」  
> 代码：`frontend/admin/src/views/saas/plan/twin/`  
> 规划规格包：`docs/ha-digital-twin/`（TwinManifest 0.2.0 JSON Schema 与 UI 立项规格，已脱敏）

## 1. 技术栈对比与定案

在实现前，对三条可选路线做了对比：

| 方案 | 技术栈 | 优势 | 局限 / 成本 |
|---|---|---|---|
| `docs/ha-digital-twin` 立项方案 | React 19 + R3F 9 + Drei 10 + postprocessing + Zustand + Tailwind；Blender → GLB（Draco/KTX2）+ TwinManifest 0.2.0 | 数据契约完整（楼层/房间/相机/节点/绑定/动作/路径/主题/UI）；浅色全屏剖切 3D、12 类子系统栏、各类 Inspector、TwinEffects 动效与演示数据明示等产品语义清晰；最初仅有立项文档，无运行时代码 | 与项目既有 Vue 3 技术栈不一致，需额外引入 React/R3F 运行时；GLB 强依赖 Blender 制作，普通方案无法零资产直接使用 |
| 闭源商业演示方案（内部参考，不公开） | Three.js 0.187 + BVH + Vite；程序化 PBR 材质、PMREM、ACESFilmic、PCFSoft 阴影、几何合并、第一人称碰撞行走、三种光照预设、剖切、程序化家具 | 写实感最佳，动态体验完整 | 闭源，代码、模型、贴图、品牌与具体场景均不可复制或再分发；无可用开源契约 |
| 项目既有 3D（`Iso3DStage.vue`） | Vue 3 + Three.js 0.187，程序化墙/家具/设备特效、主题、剖切、按需渲染、dispose | 已与户型设计器、点位控制接口和主题打通，零额外依赖 | 视觉偏示意、点位表达能力弱，缺少多楼层/子系统/搜索/漫游/模型往返等孪生交互 |

**定案：混合方案（本仓库实现）**

1. **采用 `ha-digital-twin` 的 TwinManifest 0.2.0 数据契约与交互/动效/UI 语义**：拓扑（楼层/房间/墙体/门窗/点位）直接由现有户型设计数据自动生成 TwinManifest，用户无需 Blender 即可使用；同时支持导出/导入 `scene.glb + twin.json`。
2. **运行时沿用项目既有 Vue 3 + Three.js 0.187**：不引入 React/R3F/pinia 新依赖，不增加主包体积（`TwinStage` 异步按需 chunk）。
3. **借鉴同类闭源演示方案已验证的渲染思路并完全独立重写**：PMREM `RoomEnvironment`（three 自带 MIT，无外部 HDR）、程序化 CanvasTexture PBR 贴图（木地板/瓷砖/光晕/气流/窗帘，全部运行时绘制，无外部图片）、ACESFilmic 色调映射、PCFSoft 阴影、静态几何合并、第一人称漫游与 2D 墙体/家具碰撞、质量档位、按需渲染与资源释放。
4. 不引入、不复用任何闭源项目的代码、模型、贴图、品牌与文案；`docs/ha-digital-twin` 中的第三方研究截图、视频来源与品牌信息已全部移除（见 `CHANGELOG.md` v1.0.1）。

## 2. 模块结构

| 文件 | 职责 |
|---|---|
| `types.ts` | TwinManifest 0.2.0、适配器枚举、诊断信息等类型定义 |
| `three.ts` | 动态加载 three / GLTFLoader / GLTFExporter / RoomEnvironment / mergeGeometries（按需分包） |
| `subsystem.ts` | 12 类子系统定义、图标/标签、`classifyItem`（设备类型归类）、`adapterFromDomain` / `domainFromAdapter`、数据来源标签 |
| `manifest.ts` | 户型数据 → TwinManifest 0.2.0 自动生成：`createPlanFrame`（毫米→米坐标系）、房间多边形/面积/质心、`slugify` 稳定 ID、相机（斜向 3/4 总览）、节点/绑定/路径/UI 配置、`buildTwinManifest` |
| `validate.ts` | 导入清单校验：`schema_version=0.2.0`、字段范围、ID 引用完整性、适配器枚举、坐标/路径约束；返回规范化 manifest 与已定位诊断（error/warn） |
| `materials.ts` | 程序化材质库：CanvasTexture（木纹、瓷砖、光晕、气流、窗帘）、PBR 材质、可释放资源登记 |
| `geometry.ts` | 户型几何构建：墙体/楼板/门窗（门扇/窗框/玻璃）、地面材质分区（厨卫阳台瓷砖、其余木地板）、房间半透明色块与浮空标签、导出模式（纯色材质 + 命名节点） |
| `furniture.ts` | 程序化家具与软装（沙发、桌椅、床、柜体、灯具等简化体块，随房间面积自适应，纯原创几何） |
| `rig.ts` | 设备标记装置（rig）：12 类适配器的可视化、拾取球、底环、聚焦/告警环、灯光光晕、空调气流、摄像头视锥、窗帘开合、GLB 节点复用 |
| `exporter.ts` | 复用几何构建输出 `scene.glb + twin.json`（GLTFExporter，无需后端） |
| `scene.ts` | `TwinScene` 渲染引擎：初始化/RoomEnvironment/灯光/阴影、`rebuildPlan`/`updatePlanData`/`applyStates`、拾取与悬停、筛选/选中/聚焦、剖切、第一人称漫游与碰撞、GLB 导入/恢复自动户型、质量档、统计、dispose |
| `TwinInspector.vue` | 右侧设备 Inspector：灯光（开关/亮度/色温/色相预设）、暖通（模式/温度/风速/风向）、窗帘、开关、摄像头（本地模拟明示）、传感器/门锁/阀门只读等控件 |
| `TwinStage.vue` | 孪生舞台：全屏画布、顶部品牌胶囊/模块胶囊/工具栏、左侧 12 类子系统栏与清单、楼层卡、搜索（Ctrl/Cmd+K）、模型导入导出与诊断弹窗、漫游方向盘、加载/错误/回退兜底、响应式布局 |

接入点：`frontend/admin/src/views/saas/plan/viewer/index.vue`（`viewMode` 新增 `'twin'`，异步加载 `TwinStage`，控制请求统一走 `controlPlanItem`；免登录分享走本地模拟；WebGL 不可用或档位 L0/L1 自动隐藏入口）。

## 3. 功能与交互

- **视角与布局**：浅色全屏 3D 舞台（`.pv-page` 全屏 fixed，兼容后台菜单 Layout 包裹）；底部保留「平面图 / 斜视 / 3D / 孪生」切换。
- **顶部导航**：品牌胶囊（方案名 + 楼层 + 数据来源 chip：演示数据·本地模拟 / 实时 / 混合）；4 个模块胶囊（设备 / 环境 / 能源 / 安防）；工具栏（搜索 / 漫游 / 剖切 / 模型 / 复位）。
- **左侧 12 类子系统栏**：楼层平面、监控摄像、控制面板、照明、暖通、电动窗帘、门窗传感、门禁门铃、烟雾报警、水浸报警、水路阀门、无线覆盖；带数量角标，点击过滤并展示该分类设备清单（带分页）。
- **楼层卡**：右下/右上楼层缩略图卡（SVG 房间多边形），支持多楼层切换与当前高亮。
- **设备交互**：点击 3D 标记或清单选中设备 → 相机聚焦 + 右侧 Inspector；支持同分类上一台/下一台翻页；悬停 tooltip；不可见/被过滤/不可用的设备不可被拾取。
- **控制链路**：`PUT /admin-api/saas/plan/designer/item/control`，body `{ itemId, service, data }` → `{ success, message, visual }`；后端把 `local_state`（jsonb）持久化到 `plan_item` 并返回最新 `deviceVisual`；前端用返回值或本地回退同步 3D 与列表。免登录分享页（`shareToken`）不调用后端，使用本地模拟控制并在界面明示“本地模拟”。
- **动态特效**：灯光光晕随亮度和色温/色相变化；空调按模式/风速产生气流；摄像头视锥；告警脉冲与选中聚焦环；路径流光；窗帘开合。
- **搜索**：`Ctrl/Cmd+K`（捕获阶段拦截，避免与全局菜单搜索冲突），支持设备/房间关键词、方向键选择、Enter 确认、Esc 关闭、高亮匹配。
- **漫游**：`WASD`/方向键移动 + 拖动环视 + 触屏方向盘；基于当前楼层墙体和家具的 2D 碰撞与边界约束；`Esc` 退出。
- **剖切 / 完整墙高**：一键在矮墙剖切（默认）与完整墙高之间切换。
- **模型往返（GLB + TwinManifest 0.2.0）**：本地导出 `scene.glb + twin.json`；导入时先校验 manifest 再加载 GLB，按 `mesh_node` 匹配设备节点并挂接交互标记，可随时「恢复自动户型」。支持中英文诊断提示（缺失节点、非法字段、schema 版本不符等），并显示渲染诊断：Draw calls、三角形、设备数、房间数、几何体/纹理数、渲染质量切换。
- **兜底与降级**：`TwinStage` 异步加载失败显示重试；WebGL 初始化失败触发 `fallback` 回到 2D；低性能档位自动降 DPR/关闭阴影。
- **响应式**：桌面、平板、手机断点（`820px` / `520px`），移动端无横向溢出，楼层卡折叠、子系统栏横向滚动、Inspector 适配视口。

## 4. TwinManifest 0.2.0 数据契约

Schema 见 `docs/ha-digital-twin/schemas/twin-manifest.schema.json`，要点：

- 顶层：`schema_version: "0.2.0"`、`id`、`name`、`units`、`scene { glb, up_axis:"Y", unit:"m", scale }`、`cameras`（必须含 `overview`）、`floors`、`rooms`、`nodes`（`kind: device | room | marker`，含 `mesh_node`、`tags`、`pick_radius`）、`bindings`（`node_id` 必须存在，`entity_id`，`adapter`）、`actions`、`paths`、`theme`、`ui`（`default_floor_id`、`default_camera_id`、`theme`、`show_room_labels`、`room_tint`、`modules`、`subsystems`）。
- 适配器（14 类）：`light`、`switch`、`cover`、`climate`、`camera`、`lock`、`valve`、`sensor`、`binary_sensor`、`media_player`、`fan`、`vacuum`、`scene`、`button`。
- 自动生成：由现有户型设计数据（floorplan/rooms/walls/openings/items）映射，ID 使用稳定 slug（`room_<id>` / `item_<id>` / `Device_<id>` / `Room_<id>`）；无 GLB 也可直接渲染程序化场景。
- 导入校验：严格校验版本、字段类型与范围、引用完整性，错误定位到字段路径；不执行任何脚本或外部请求。

## 5. 后端与数据库匹配

- 无需新增后端表或接口：孪生数据完全由现有方案设计数据生成；控制复用既有 `SaasPlanDesignerController#controlItem` → `SaasPlanDesignerService` → `plan_item.local_state`（PostgreSQL jsonb）。
- 读取：`GET /admin-api/saas/plan/designer/get?planId={id}` 返回 floorplans（含 rooms/walls/openings/items）与 `deviceVisual`（已绑定真实 IoT 设备时来自设备实时状态，否则由 `resolveLocal` 生成默认本地状态）。
- 控制：`PUT /admin-api/saas/plan/designer/item/control`，服务端按 `itemId` 校验租户与方案归属；成功持久化 `local_state` 并返回最新 visual；失败返回明确 message，前端本地回退仅用于演示/分享模式。
- 免登录分享页：只有只读方案数据 + 本地模拟控制，不触发后端写操作。

## 6. 性能、安全与可访问性

- **按需加载**：three 相关依赖动态 import，孪生代码独立 chunk（约 97 KB JS + 19 KB CSS，gzip 前），不拖慢非孪生页面。
- **按需渲染**：仅在相机/交互/状态变化时渲染；静态几何合并（墙/地面/家具按材质合并）；纹理与几何均在 `dispose()` 中释放；页面切走自动销毁。
- **质量档**：高 / 中 / 低（DPR 上限、阴影开关、特效强度）；渲染诊断实时可见；低档位自动判定（L0/L1）不显示孪生入口。
- **安全**：导入文件仅通过浏览器 `File` API 本地读取，不上传服务器；不发起外部网络请求、不加载外部资源；不执行任意脚本/HTML（无 `v-html`/`eval`）；Manifest 校验限制字段范围；控制请求沿用后台鉴权与租户隔离。
- **可访问性**：按钮/开关具备 `aria-label`/`role`，支持键盘操作（搜索、Esc 关闭、方向键移动），`prefers-reduced-motion` 下减弱动效；颜色不是唯一状态信号（图标/文字/数值同时呈现）。

## 7. 许可与素材

- 本模块代码为本项目原创，随项目以 **AGPL-3.0** 发布。
- 运行时依赖：`three.js` 0.187（MIT，项目既有依赖）、`three/addons/loaders/GLTFLoader`、`GLTFExporter`、`RoomEnvironment`、`BufferGeometryUtils`（同为 MIT，随 three 包提供）；无新增 npm 依赖、无外部 HDR/模型/贴图/字体文件。
- 所有贴图、家具、图标效果均为运行时程序化生成或项目既有 `@iconify/vue` 离线图标。
- 规划规格包 `docs/ha-digital-twin/` 中的数据契约与文档为本项目原创整理；第三方视频截图、链接、作者与品牌信息已在 v1.0.1 开源前移除。

## 8. 验证记录

- 生产构建：`pnpm build:prod` 通过；TwinStage 独立 chunk，无新增构建错误。
- 本地全链路 E2E（Playwright，真实后端 + PostgreSQL + nginx，方案 990001：两层、5 房间、21 点位）：**55 项检查全部通过，0 页面错误 / 0 console.error**，覆盖：
  - 入口显示与全屏布局、移动端（390×844）无横向溢出与 Inspector 适配；
  - 4 模块切换、12 子系统栏、楼层切换（1F/2F）、清单分页、搜索（Ctrl/Cmd+K）与选择；
  - 灯光开关/亮度/色温/色相预设、暖通模式/温度、摄像头本地模拟说明；
  - 控制接口真实落库（7 次调用均 `success:true`，参数正确）并回写 3D/Inspector；
  - 剖切切换、复位、漫游进入/退出、Esc 关闭、状态持久化；
  - 导出 `scene.glb`（glTF 魔数校验）+ `twin.json`（schema 0.2.0、rooms=5、nodes=21、bindings=16），导入成功并切换 GLB 模型，恢复自动户型成功；
  - 非法 manifest 诊断定位到 `schema_version`；
  - 切回 2D 视图正常、页面无裁切。
- 已知限制：分享页 `shareToken` 模式下的孪生控制使用本地模拟（不写后端）；GLB 导入后剖切不适用（跟随外部模型几何）。