# 3D 数字孪生（方案演示）

> 版本：1.0.1 起提供，1.0.2 升级为「家居 / 办公双风格 + 顶部机电 + 内置办公总部示例」，1.0.3 融合「HTML 交互 PPT + 3D 实景交互页 + 固定 PPTX 3D 快照导出」  
> 入口：管理端方案 → 演示页 `/plan/viewer`（以及免登录分享页）→ 底部视角切换「孪生」→ 工具栏「场景」；分享页顶栏「交互 PPT / 下载 PPT」或 `?present=1`  
> 代码：`frontend/admin/src/views/saas/plan/twin/`、`frontend/admin/src/views/saas/plan/share/`  
> 办公素材：`frontend/admin/public/twin-models/office/`（CC0-1.0，按需懒加载）  
> 规划规格包：`docs/ha-digital-twin/`（TwinManifest 0.2.0 JSON Schema 与 UI 立项规格，已脱敏）
> 配套：设备管理与 3D 空间包（Home Package 1.0 + 导入 → Agent 接管绑定闭环）见 [`3d-space-package.md`](3d-space-package.md)，两条链路互补：数字孪生用于方案演示，3D 空间包用于设备空间查看与 Agent 接管。

## 1. 技术栈对比与定案

实现前与 v1.0.2 升级前，对三条可选路线及两类 3D 户型方案做了对比：

| 方案 | 技术栈 | 优势 | 局限 / 成本 |
|---|---|---|---|
| `docs/ha-digital-twin` 立项方案 | React 19 + R3F 9 + Drei 10 + postprocessing + Zustand + Tailwind；Blender → GLB（Draco/KTX2）+ TwinManifest 0.2.0 | 数据契约完整（楼层/房间/相机/节点/绑定/动作/路径/主题/UI）；浅色全屏剖切 3D、12 类子系统栏、各类 Inspector、TwinEffects 动效与演示数据明示等产品语义清晰；最初仅有立项文档，无运行时代码 | 与项目既有 Vue 3 技术栈不一致，需额外引入 React/R3F 运行时；GLB 强依赖 Blender 制作，普通方案无法零资产直接使用 |
| 在线商业演示（效果对标参考） | 常见为 Three.js / WebGL 定制场景；办公大堂、中央空调全管路、密集办公家具与灯光氛围，主视觉偏写实 | 写实感与办公场景丰富度高 | 闭源商业产品，代码、模型、贴图、品牌与具体场景不可复制、不可再分发；场景多为定制建模，体积与制作成本高，不适合普通用户在浏览器里从户型图一键生成 |
| 既有闭源演示项目（内部参考，不公开） | Three.js 0.187 + BVH + Vite；程序化 PBR 材质、PMREM、ACESFilmic、PCFSoft 阴影、几何合并、第一人称碰撞行走、三种光照预设、剖切、程序化家具 | 动态体验完整、渲染思路值得借鉴 | 闭源，代码、模型、贴图、品牌与具体场景均不可复制或再分发；无可用开源契约；内存与包体随场景资产增加明显 |
| 项目既有 3D（`Iso3DStage.vue`） | Vue 3 + Three.js 0.187，程序化墙/家具/设备特效、主题、剖切、按需渲染、dispose | 已与户型设计器、点位控制接口和主题打通，零额外依赖 | 视觉偏示意、点位表达能力弱，缺少多楼层/子系统/搜索/漫游/模型往返等孪生交互 |

**定案：混合方案（本仓库实现）**

1. **采用 `ha-digital-twin` 的 TwinManifest 0.2.0 数据契约与交互/动效/UI 语义**：拓扑（楼层/房间/墙体/门窗/点位）直接由现有户型设计数据自动生成 TwinManifest，用户无需 Blender 即可使用；同时支持导出/导入 `scene.glb + twin.json`。
2. **运行时沿用项目既有 Vue 3 + Three.js 0.187 原生实现**：不引入 React/R3F/BVH/postprocessing 等额外运行时依赖，不增加主包体积（`TwinStage` 异步按需 chunk）；实测云主机 / 无独显环境也能流畅交互。
3. **v1.0.2 视觉与场景升级采用「自研程序化 + CC0 开源模型」组合**：
   - 墙体、门窗、墙顶压条、踢脚线、门把手、窗台板、吊顶机电（风管/水管/桥架/灯带/风口/机柜）、家居家具家电全部为项目原创程序化几何与运行时 CanvasTexture；
   - 办公家具使用 **CC0-1.0** 公有领域的轻量 GLB 套件（26 个模型，共 2.21 MB / 46,994 三角），运行时按材质合并为 7 个共享材质桶并替换成本项目程序化 PBR 材质，与整体风格统一、内存可控；
   - 借鉴同类商业演示已验证的渲染思路并完全独立重写：PMREM `RoomEnvironment`、双风格程序化 PBR 地板（木纹/瓷砖/地毯/墙漆）、ACESFilmic 色调映射、PCFSoft 阴影、静态几何合并、第一人称漫游与 2D 碰撞、质量档位、按需渲染与资源释放、顶部机电动态气流/灯光联动。
4. 不引入、不复用任何闭源项目的代码、模型、贴图、品牌与文案；`docs/ha-digital-twin` 中的第三方研究截图、视频来源与品牌信息已全部移除（见 `CHANGELOG.md` v1.0.1）。

## 2. 模块结构

| 文件 | 职责 |
|---|---|
| `types.ts` | TwinManifest 0.2.0、适配器枚举、诊断信息等类型定义 |
| `three.ts` | 动态加载 three / GLTFLoader / GLTFExporter / RoomEnvironment / mergeGeometries（按需分包） |
| `subsystem.ts` | 12 类子系统定义、图标/标签、`classifyItem`（设备类型归类）、`adapterFromDomain` / `domainFromAdapter`、数据来源标签 |
| `manifest.ts` | 户型数据 → TwinManifest 0.2.0 自动生成：`createPlanFrame`（毫米→米坐标系）、房间多边形/面积/质心、`slugify` 稳定 ID、相机（斜向 3/4 总览）、节点/绑定/路径/UI 配置、`buildTwinManifest` |
| `validate.ts` | 导入清单校验：`schema_version=0.2.0`、字段范围、ID 引用完整性、适配器枚举、坐标/路径约束；返回规范化 manifest 与已定位诊断（error/warn） |
| `materials.ts` | 程序化材质库：CanvasTexture（木纹、瓷砖、地毯、墙漆、光晕、气流、窗帘）、PBR 材质、办公共享材质（carcass/surface/dark/metal/soft/accent/glass）、可释放资源登记 |
| `furniture.ts` | 程序化家具与软装（沙发、桌椅、床、柜体、厨卫家电、灯具、绿植等）：柜体含踢脚/台面/双开门缝/金属拉手，新增落地灯/冰箱/灶台等 family，随房间面积自适应，纯原创几何 |
| `autoLayout.ts` | 风格识别与自动布置：`classifyRoomKind`（18 类房间功能）、`detectPlanStyle`（房间/方案名/点位关键词判定家居或办公）、`floorKindOf`（办公地毯/瓷砖，家居木地板/瓷砖）；`generateHomeFurniture` 家居家具家电自动布置；`generateOfficePlacements` 基于 CC0 套件的办公摆放（工位/会议/经理室/前台/茶水/休闲/电话间/储物/走廊 + 非办公命名房间降级布置）；`generateOfficeExtras` 办公湿区/茶水间程序化补充 |
| `officeKit.ts` | 办公家具套件加载：懒加载 `manifest.json` + 26 个 GLB，解析并烘焙世界坐标、按共享材质合并缓存；`collectOfficeKitGeometries` 按摆放实例合并几何并生成大件碰撞；失败可重试，加载失败时自动降级为程序化家具 |
| `ceiling.ts` | 顶部机电系统（仅办公风）：走廊主干保温风管 + 法兰接缝 + 吊架、冷冻水/热水/消防管路、电缆桥架、各房间支管与嵌入式四面出风空调面板、线性灯带、机房桥架/精密空调/机柜与指示灯；按材质合并为少量 mesh，气流为独立 `MEP_Airflow` 透明网格 |
| `geometry.ts` | 户型几何构建：墙体（展示模式自动减薄 `visThick` 并生成墙顶压条/踢脚线）、楼板、门窗（门扇、门把手、窗框、宽窗中梃、窗台板、玻璃）、双风格地面（木/瓷砖/地毯）、房间半透明色块（办公风中性与低透明度）、程序化自动家具、办公套件合并网格、顶部机电挂载、导出模式（纯色材质 + 命名节点）；同时输出墙/家具碰撞体 |
| `scene.ts` | `TwinScene` 渲染引擎：RoomEnvironment/灯光/阴影、`rebuildPlan`/`updatePlanData`/`applyStates`、风格与办公套件 `setLook`/`applyLook`、顶部机电状态联动（空调/灯光平滑过渡、气流贴图滚动与透明度）、拾取与悬停、筛选/选中/聚焦、剖切、第一人称漫游与碰撞、GLB 导入/恢复自动户型、质量档、每帧准确统计、dispose |
| `exporter.ts` | 复用几何构建输出 `scene.glb + twin.json`（GLTFExporter，无需后端） |
| `deviceModels.ts`（v1.0.3） | 设备 3D 造型目录与偏好持久化：灯光（`pendant` 吊球灯 / `dome` 吸顶灯 / `strip` 线性灯带 / `spot` 嵌入式射灯）、空调（`wall` 壁挂机 / `cassette` 嵌入式风管机）、窗帘（`curtain` 布艺窗帘 / `blind` 百叶帘）；localStorage key 前缀 `oss-twin-models:` |
| `officeDemo.ts` | 内置两层总部办公示例数据：1F 540㎡（服务器机房、大会议室、开放办公区 A/B、主走廊、前台接待、茶水间、卫生间、储物间，62 个点位）；2F 360㎡（经理办公室、小会议室、开放办公区 C/D、二层走廊、休闲区、电话间，45 个点位）；含门窗洞口、墙体与本地模拟 `deviceVisual` |
| `TwinInspector.vue` | 右侧设备 Inspector：灯光（开关/亮度/色温/色相预设）、暖通（模式/温度/风速/风向）、窗帘、开关、摄像头（本地模拟明示）、传感器/门锁/阀门只读等控件 |
| `TwinStage.vue` | 孪生舞台：全屏画布、顶部品牌胶囊/模块胶囊/工具栏、左侧 12 类子系统栏与清单、楼层卡、搜索（Ctrl/Cmd+K）、「场景」弹窗（风格切换 / 内置办公示例 / 当前场景统计）、模型导入导出与诊断弹窗、漫游方向盘、加载/错误/回退兜底、响应式布局 |

接入点：`frontend/admin/src/views/saas/plan/viewer/index.vue`（`viewMode` 新增 `'twin'`，异步加载 `TwinStage`；管理端控制走 `controlPlanItem`，免登录验收分享走 `controlSharedItem`，只读分享/内置示例走本地虚拟；`embed=twin` 时进入极简嵌入模式并响应同源快照消息；WebGL 不可用或档位 L0/L1 自动隐藏入口）。

交互 PPT 代码（v1.0.3，`frontend/admin/src/views/saas/plan/share/`）：

| 文件 | 职责 |
|---|---|
| `PlanReader.vue` | 16:9 固定画布（1280×720 `transform` 缩放）交互 PPT 舞台：动态拼接交付册页与每层 `twin3d` 页、键盘/触屏翻页、全屏、2.5s 控制条淡出、`prefers-reduced-motion`、竖屏提示；内嵌 `DeckTwinSlide` / `DocPagePreview`；`downloadPptx()` 自动等待首个 3D 页就绪抓取快照并导出固定 PPTX（400 自动回退无快照） |
| `DeckTwinSlide.vue` | 单页 3D 实景交互：懒加载 `TwinScene` + 办公风套件（失败降级）、模式/风格徽标、设备概览/详情与控制、造型选择、场景本地预览、剖切/复位/全屏 3D、`captureSnapshot()` / `isReady()` / `selectItem` / `control` / `previewScene` / `chooseModel` |
| `index.vue` | 分享页：顶栏「交互 PPT」「下载 PPT」入口、`?present=1` 自动打开、`device-change` 回写分享页 2D 状态 |

## 3. 功能与交互

- **视角与布局**：浅色全屏 3D 舞台（`.pv-page` 全屏 fixed，兼容后台菜单 Layout 包裹）；底部保留「平面图 / 斜视 / 3D / 孪生」切换。
- **顶部导航**：品牌胶囊（方案名 + 楼层 + 数据来源 chip：演示数据·本地模拟 / 实时 / 混合）；4 个模块胶囊（设备 / 环境 / 能源 / 安防）；工具栏（搜索 / 漫游 / 剖切 / 场景 / 模型 / 复位）。
- **左侧 12 类子系统栏**：楼层平面、监控摄像、控制面板、照明、暖通、电动窗帘、门窗传感、门禁门铃、烟雾报警、水浸报警、水路阀门、无线覆盖；带数量角标，点击过滤并展示该分类设备清单（带分页）。
- **楼层卡**：右侧楼层缩略图卡（SVG 房间多边形），支持多楼层切换与当前高亮；内置办公示例中用于 1F / 2F 切换。
- **设备交互**：点击 3D 标记或清单选中设备 → 相机聚焦 + 右侧 Inspector；支持同分类上一台/下一台翻页；悬停 tooltip；不可见/被过滤/不可用的设备不可被拾取。
- **控制链路（HA 真实实体）**：`PUT /admin-api/saas/plan/designer/item/control`，body `{ itemId, service, data }` → `{ success, message, visual }`；后端把 `local_state`（jsonb）持久化到 `plan_item` 并返回最新 `deviceVisual`；前端用返回值或本地回退同步 3D 与列表。未接入 HA 的点位由后端 `resolveLocal` 生成本地默认状态，界面明示「演示数据 · 本地模拟」。
- **控制链路（本地演示 / 分享页，v1.0.3 更新）**：内置办公示例与免登录只读分享（`allowDevice=false` / 演示模式）在浏览器内调用 `applyLocalControl` 修改 `deviceVisual` 并刷新 3D（灯光开关/亮度/色温/色相、窗帘、开关、暖通模式/风速等），**不发出任何后端写请求**；免登录验收分享（`allowDevice=true`，`mode=2`）走公开分享控制接口 `PUT /admin-api/saas/plan/share/public/{token}/control`，后端按点位 HA 绑定下发真实设备并返回最新 `deviceVisual`，未接入 HA 时由 `resolveLocal` 生成本地状态，前端以返回 `visual` 回写 3D 与列表（失败给中文 toast，不回退伪造成功）。管理端真实方案仍走 `PUT /admin-api/saas/plan/designer/item/control`。
- **场景风格与弹窗（v1.0.2）**：工具栏「场景」打开弹窗，可切换「自动识别 / 家居风 / 办公风」：
  - **自动识别**：按房间功能与点位关键词判定风格（办公 ≥1.8 分），家居方案默认家居风、办公方案默认办公风；
  - **家居风**：木地板/厨卫阳台瓷砖、浅色房间色块、程序化自动布置床/沙发/茶几/电视/橱柜/水槽/灶台/冰箱/马桶/洗手台/淋浴/浴缸/洗衣机/餐桌椅/书桌/书柜/地毯/绿植/落地灯等；墙体减薄 + 压条/踢脚线 + 门把手/窗中梃/窗台板细节；
  - **办公风**：地毯/瓷砖地面、中性低透明度房间色块、CC0 办公家具套件（工位/会议/经理室/前台/茶水/休闲/电话间/储物）+ 程序化湿区补充 + 顶部中央空调与机电系统；在非办公命名房间会自动采用合理的办公降级布置（如客厅→休闲洽谈区、卧室→独立工位、餐厅→会议桌）；若办公套件加载失败自动降级为程序化家具，不出现空房间；
  - **内置办公示例**：一键载入两层总部办公演示（1F 540㎡ / 2F 360㎡，107 个本地模拟点位），可返回当前方案。
- **顶部机电与物理动效（办公风）**：
  - 走廊主干保温风管（带法兰接缝与吊架）向各房间伸出支管，末端连接嵌入式四面出风空调面板（面板 + 格栅 + 动态气流图形）；
  - 冷冻水（蓝）、热水（橙）、消防（红）管路与电缆桥架沿走廊并行敷设；服务器机房含 PLC 桥架、精密空调与两排机柜（带状态指示灯）；
  - 线性灯带与空调风口与点位状态联动：暖通点位开启时气流贴图滚动并渐显（`prefers-reduced-motion` 下为静态），灯光点位开启时灯带亮度平滑变化；
  - 展示模式下墙体自动减薄（外墙约 0.16m、内墙约 0.10m，范围 0.07–0.17m），碰撞体同步使用减薄厚度；导出 GLB 模式仍保留原始墙厚。
- **动态特效**：灯光光晕随亮度和色温/色相变化；空调按模式/风速产生气流；摄像头视锥；告警脉冲与选中聚焦环；路径流光；窗帘开合。
- **搜索**：`Ctrl/Cmd+K`（捕获阶段拦截，避免与全局菜单搜索冲突），支持设备/房间关键词、方向键选择、Enter 确认、Esc 关闭、高亮匹配。
- **漫游**：`WASD`/方向键移动 + 拖动环视 + 触屏方向盘；基于当前楼层墙体和家具的 2D 碰撞与边界约束；`Esc` 退出。
- **剖切 / 完整墙高**：一键在矮墙剖切（默认）与完整墙高之间切换。
- **模型往返（GLB + TwinManifest 0.2.0）**：本地导出 `scene.glb + twin.json`；导入时先校验 manifest 再加载 GLB，按 `mesh_node` 匹配设备节点并挂接交互标记，可随时「恢复自动户型」。支持中英文诊断提示（缺失节点、非法字段、schema 版本不符等），并显示渲染诊断：风格、顶部机电状态、Draw calls、三角形、设备数、房间数、几何体/纹理数、渲染质量切换（统计基于每帧 `renderer.info.reset()` 后的真实值）。
- **兜底与降级**：`TwinStage` 异步加载失败显示重试；WebGL 初始化失败触发 `fallback` 回到 2D；低性能档位自动降 DPR/关闭阴影；办公套件按需懒加载且失败可重试。
- **响应式**：桌面、平板、手机断点（`820px` / `520px`），移动端无横向溢出，楼层卡折叠、子系统栏横向滚动、Inspector 与「场景」弹窗均适配视口。

### 3.1 WebGL2 不可用 / context lost 降级说明（v1.2.2）

设备管理 → 3D 空间页（`/iot/space3d`，代码 `frontend/admin/src/views/saas/iot/space3d/`）与孪生舞台共用同一套 three 0.187 渲染链路，降级规则如下：

- **能力探测**：舞台初始化前先用独立纯函数 `probeWebgl2`（`webglSupport.ts`）创建临时画布探测 `webgl2` 上下文；探测不到上下文、或渲染器构造抛错时，不创建渲染器、不启动渲染循环，页面在视口区内渲染降级空态，而不是留下空白舞台。
- **降级空态**：视口区给出清晰提示——浏览器不支持 WebGL2 时说明 3D 视图已降级、侧栏空间包列表与右侧对象 / 场景清单、2D 统计数据仍可查看与操作，并建议更换支持 WebGL2 的现代浏览器；空态提供「重新检测 WebGL2 / 重新加载 3D 视图」重试按钮，重试会销毁旧舞台后按当前空间包重新装配。
- **上下文丢失 / 恢复**：画布监听 `webglcontextlost`（`preventDefault` 允许浏览器回收与恢复）与 `webglcontextrestored`；丢失期间停止提交帧，空态提示渲染上下文已丢失；收到恢复事件后提示可手动重新加载。状态归约与空态文案均由 `webglSupport.ts` 纯函数承担，便于在无浏览器环境校验。
- **保留可用范围**：降级只替换视口区，左侧包列表、右侧对象 / 场景页签、筛选 chip、统计卡片与导入 / 导出 / 刷新等顶栏操作不受影响；页面不伪造 3D 渲染结果，不抛未捕获异常。
- **实测口径**：无头 Chrome 桌面 1440×900 与移动 390×844 下，正常态画布存在、无横向溢出；getContext 全程返回 null 时降级卡片可见、侧栏与清单可用、无 console error / pageerror；运行中派发 `webglcontextlost` 后空态提示出现，恢复事件后重试可回到正常渲染。

## 4. TwinManifest 0.2.0 数据契约

Schema 见 `docs/ha-digital-twin/schemas/twin-manifest.schema.json`，要点：

- 顶层：`schema_version: "0.2.0"`、`id`、`name`、`units`、`scene { glb, up_axis:"Y", unit:"m", scale }`、`cameras`（必须含 `overview`）、`floors`、`rooms`、`nodes`（`kind: device | room | marker`，含 `mesh_node`、`tags`、`pick_radius`）、`bindings`（`node_id` 必须存在，`entity_id`，`adapter`）、`actions`、`paths`、`theme`、`ui`（`default_floor_id`、`default_camera_id`、`theme`、`show_room_labels`、`room_tint`、`modules`、`subsystems`）。
- 适配器（14 类）：`light`、`switch`、`cover`、`climate`、`camera`、`lock`、`valve`、`sensor`、`binary_sensor`、`media_player`、`fan`、`vacuum`、`scene`、`button`。
- 自动生成：由现有户型设计数据（floorplan/rooms/walls/openings/items）映射，ID 使用稳定 slug（`room_<id>` / `item_<id>` / `Device_<id>` / `Room_<id>`）；无 GLB 也可直接渲染程序化场景。
- 导入校验：严格校验版本、字段类型与范围、引用完整性，错误定位到字段路径；不执行任何脚本或外部请求。

## 5. 后端与数据库匹配

- 无需新增后端表或接口：孪生数据完全由现有方案设计数据生成；控制复用既有 `SaasPlanDesignerController#controlItem` → `SaasPlanDesignerService` → `plan_item.local_state`（PostgreSQL jsonb）。
- 读取：`GET /admin-api/saas/plan/designer/get?planId={id}` 返回 floorplans（含 rooms/walls/openings/items）与 `deviceVisual`（已绑定真实 IoT 设备时来自设备实时状态，否则由 `resolveLocal` 生成默认本地状态）。
- 控制：`PUT /admin-api/saas/plan/designer/item/control`，服务端按 `itemId` 校验租户与方案归属；成功持久化 `local_state` 并返回最新 visual；失败返回明确 message，前端本地回退仅用于演示/分享/内置示例模式。
- 免登录分享页：`GET /admin-api/saas/plan/share/public/{token}` 只返回已剥离价格与内部备注的方案数据；`allowDevice=true` 时可调用 `PUT .../public/{token}/control`（独立限流、token 校验、按 HA 绑定下发或本地解析），`allowDevice=false` 时前端仅本地虚拟演示，不发出写请求。
- 固定 PPTX 导出（v1.0.3）：`GET /admin-api/saas/plan/share/public/{token}/pptx` 无快照导出；`POST .../pptx`（body `{snapshot}`，可选）接收前端 3D 快照。服务端严格校验 data URL 前缀（仅 JPEG/PNG）、Base64、字节大小 1KB–1.5MB、真实图片可解析且像素 320×180–4096×4096，非法返回 HTTP 400 + `{code,msg}` 中文提示，并发忙返回 429；快照只作为第 3 页静态图嵌入 PPTX，不写入数据库或磁盘；token 校验、价格剥离与限流复用 `getPublicData` 且 POST 请求只调用一次（避免重复计数/限流）。缓存键包含快照哈希与长度、`RENDER_VERSION=4`。

## 6. 性能、安全与可访问性

- **按需加载**：three 相关依赖动态 import，孪生代码独立 chunk；办公家具套件（26 GLB + manifest 共约 2.33 MB）仅在办公风或内置办公示例首次进入时并行加载并缓存，家居场景 0 请求。
- **内存与渲染控制**：
  - 静态几何按材质合并（墙、地面、家具、门窗、顶部机电、办公套件各材质桶），办公家具整层仅 7 个材质 draw call；
  - 模型不加载自带贴图/动画，仅合并几何并复用本项目程序化 PBR 材质，单位几何常驻约数 MB，克隆几何随合并 mesh 释放；
  - 按需渲染（仅相机/交互/状态变化时渲染）；`dispose()` 释放几何、材质、纹理与 CanvasTexture；页面切走自动销毁；
  - 实测（1440×900 headless Chromium，SwiftShader 软渲染）：家居方案约 114 draw calls / 1.4 万三角；家居方案强制办公风约 137 calls / 4.8 万三角；内置办公总部 1F 约 390 calls / 27.6 万三角；JS 堆常驻约 44–54 MB（切换 1F/2F 后无增长趋势），证明云主机浏览器场景下资源可控。
- **质量档**：高 / 中 / 低（DPR 上限、阴影开关、特效强度）；渲染诊断实时可见；低档位自动判定（L0/L1）不显示孪生入口。
- **安全**：导入文件仅通过浏览器 `File` API 本地读取，不上传服务器；不加载外部网络资源（办公模型为仓库内静态资源）；不执行任意脚本/HTML（无 `v-html`/`eval`）；Manifest 校验限制字段范围；控制请求沿用后台鉴权与租户隔离。
- **可访问性**：按钮/开关具备 `aria-label`/`role`，支持键盘操作（搜索、Esc 关闭、方向键移动），`prefers-reduced-motion` 下减弱/静止动效；颜色不是唯一状态信号（图标/文字/数值同时呈现）。

## 7. 许可与素材

- 本模块代码为本项目原创，随项目以 **AGPL-3.0** 发布。
- 运行时依赖：`three.js` 0.187（MIT，项目既有依赖）、`three/addons/loaders/GLTFLoader`、`GLTFExporter`、`RoomEnvironment`、`BufferGeometryUtils`（同为 MIT，随 three 包提供）；无新增 npm 依赖。
- 办公家具素材：`frontend/admin/public/twin-models/office/` 精选自 3dassets.dev **Downtown Office Interiors** 资产包（26 个 GLB，约 2.3 MB，46,994 三角），上游许可为 **CC0 1.0 Universal**（公有领域，可商用、修改、再分发；元数据标注为 AI 辅助生成），已随附 `LICENSE-CC0.txt` 与逐模型 `manifest.json`（含来源页面 URL 与三角数）；来源与许可已登记至 `NOTICE`、`docs/license-audit.md`。
- 所有其它贴图、家居家具、机电管线、图标效果均为运行时程序化生成或项目既有 `@iconify/vue` 离线图标，无外部 HDR/贴图/字体文件。
- 规划规格包 `docs/ha-digital-twin/` 中的数据契约与文档为本项目原创整理；第三方视频截图、链接、作者与品牌信息已在 v1.0.1 开源前移除。
- v1.0.3 HTML 交互 PPT / 3D 快照导出全部为项目原创代码（AGPL-3.0），未引入 reveal.js / Slidev / PPTist 等第三方运行时、未新增 npm/Maven 依赖或第三方素材；技术调研仅参考公开开源项目的设计思路与许可信息。

## 8. 验证记录

- 生产构建：`pnpm build:prod` 通过；ESLint（`src/views/saas/plan/twin`）0 错误；构建产物包含 `dist-prod/twin-models/office/manifest.json` 与 26 个 GLB。
- 本地全链路 E2E（Playwright，真实后端 + PostgreSQL + nginx，方案 990001：两层、5 房间、16 点位）：**55 项检查全部通过，0 页面错误 / 0 console.error**，覆盖：
  - 入口显示与全屏布局、移动端（390×844）无横向溢出与 Inspector 适配；
  - 4 模块切换、12 子系统栏、楼层切换（1F/2F）、清单分页、搜索（Ctrl/Cmd+K）与选择；
  - 灯光开关/亮度/色温/色相预设、暖通模式/温度、摄像头本地模拟说明；
  - 控制接口真实落库（7 次调用均 `success:true`，参数正确）并回写 3D/Inspector；
  - 剖切切换、复位、漫游进入/退出、Esc 关闭、状态持久化；
  - 导出 `scene.glb`（glTF 魔数校验）+ `twin.json`（schema 0.2.0、rooms=5、nodes=21、bindings=16），导入成功并切换 GLB 模型，恢复自动户型成功；
  - 非法 manifest 诊断定位到 `schema_version`；
  - 切回 2D 视图正常、页面无裁切。
- v1.0.2 场景能力 E2E（Playwright，同上环境）：**14 项检查全部通过，0 页面错误 / 0 console.error**：
  - 家居方案切换并强制「办公风 / 家居风 / 自动识别」，风格、顶部机电开关、套件加载摘要与统计正确刷新；
  - 进入「内置办公总部示例」：品牌/楼层/数据来源（演示数据·本地模拟）正确，62 个点位，1F ↔ 2F 切换正常，顶部机电已启用；
  - 搜索「办公灯盘」选中设备打开 Inspector，本地切换开关状态生效，**0 次后端控制请求**；
  - 返回当前方案恢复原品牌/楼层；
  - 统计独立校验（1F：390 draw calls / 275,756 三角；2F 正常渲染）；
  - 异常降级验证：拦截全部办公模型请求后进入办公示例，提示「套件加载失败（已降级为程序化家具）」，场景仍正常渲染（378 draw calls / 45,836 三角，62 个点位），0 页面错误。
- 内存与移动端验证：桌面 1440×900 下 JS 堆 44–54 MB，模型资源仅首次请求 27 个文件 / 2,327,802 字节；移动端 390×844 下「场景」弹窗 370×604 无溢出，页面无横向滚动，0 页面错误。
- v1.0.3 HTML 交互 PPT 与 3D 快照 E2E（Playwright，真实后端 + PostgreSQL + nginx，方案 990001：两层、5 房间、16 点位）：**35 项检查全部通过，0 页面错误 / 0 console.error / 0 ≥500 响应**：
  - 分享页 `?present=1` 自动打开 `PlanReader`，1280×720 画布按 16:9 scale-to-fit，无交付册时生成 1 封面 + 2 层 3D 实景页（共 3 页）；`←/→` 翻页、`Esc` 关闭正常；
  - `DeckTwinSlide` 加载真实 WebGL（1280×720 绘制缓冲，SwiftShader 下 JS 堆约 54–58 MB）、设备列表 10 项、选中设备控制与 4 种造型切换 + `localStorage` 持久化；剖切 开→关→开；验收模式控制请求落到公开分享控制接口并返回 `success:true`；
  - 只读分享显示「只读演示 · 本地虚拟」，本地控制状态变化（关 → 开 · 18%）且不发写请求；
  - `PlanReader` 内「下载 PPT」保留浮层并 toast「已导出固定 PPT（含 3D 实景快照）」；分享页顶栏「下载 PPT」成功后自动收起；两者与 `plan-deck` 下载的 PPTX 均含 `ppt/media/image1.jpeg`（约 57–71 KB）与「3D 实时画面快照」文案，文件大小约 88–103 KB；
  - `viewer?id=&token=&embed=twin` 隐藏外围与 TwinStage 全部浮层（`is-minimal`），铺满 1440×900，`postMessage` 快照返回约 90 KB JPEG data URL；
  - `plan-deck` 在线页第 3 页 iframe 懒加载（翻到该页才设置 `src`），下载 PPT 使用实时快照；下载离线版 HTML（约 238 KB）后通过 `file://` 打开正常：9 页渲染、下载/导出按钮已移除、3D 页显示内嵌「3D 静态快照」且无 live iframe；
  - 移动端 390×844 交互 PPT 画布缩放为 350×196.875，无横向溢出（竖屏提示「横屏观看效果更佳」）；
  - 后端接口：`POST .../pptx` 合法快照 200（约 756 KB 缓存/含图）、非法格式 400 中文提示、GET 无快照 200、缓存命中一致；本地栈四容器内存/日志正常。
- 已知限制：GLB 导入后剖切与顶部机电不适用（跟随外部模型几何）；办公套件为运行时按共享材质合并的简化材质替换方案，不保留上游模型自带贴图；交互 PPT 在竖屏手机按 16:9 整体缩放并提示横屏观看；`plan-deck` 嵌入 iframe 仅支持拖拽/缩放，楼层切换与设备控制需点击「打开完整 3D 演示」进入完整 Viewer/交互 PPT。

## 9. HTML 交互 PPT 与 3D 融合（v1.0.3）

### 9.1 开源 HTML PPT 技术栈调研与选型

| 项目 | GitHub 热度（调研时） | 许可 | 版本 | 能力与适配结论 |
|---|---|---|---|---|
| `hakimel/reveal.js` | 72.8k★ | MIT | 6.0.2 | 成熟的 16:9 scale-to-fit 舞台、键盘/触屏导航、fragments、print-pdf；**借鉴其缩放与导航思路但不引入运行时**（引入整套 DOM/CSS/JS 与项目 Vue 交付册页整合成本高） |
| `slidevjs/slidev` | 49.9k★ | MIT | v53.5.1 | Vue 3 + Vite + Markdown 演讲框架，开发体验好；自带独立构建/运行时与路由，交付给客户需额外构建产物，无法直接复用项目现有 `DocPagePreview` 与分享 token 数据链路 |
| `pipipi-pikachu/PPTist` | 9.6k★ | AGPL-3.0 | — | 完整在线 PPT 编辑器，功能强但体量过大，作为演示播放器引入过重 |
| `gitbrent/PptxGenJS` | 6.5k★ | MIT | 4.0.1 | 浏览器端生成 PPTX；本项目后端已有 Apache POI 生成 7 页可编辑 PPTX（含中文字体、表格、图片），无需在前端重复维护一套生成器与字体差异 |
| `impress/impress.js` | 38.1k★ | MIT | — | 3D 变换式演示，动画炫但版式与响应式控制弱，不适合交付册固定版式 |
| `webslides/WebSlides` | 6.3k★ | MIT | — | 静态 HTML 模板库，交互与 3D 融合能力有限 |
| `FormidableLabs/spectacle` | 10.2k★ | MIT | — | React 生态演示框架，与项目 Vue 3 技术栈不一致 |

**定案**：基于项目既有 **Vue 3 + TypeScript + Vite 8 + Three.js 0.187** 自研轻量 16:9 交互 PPT 舞台（`PlanReader.vue`），不新增任何 npm/Maven 依赖、不引入 React/R3F 或第三方幻灯片运行时：
- 普通页直接复用交付册 `DocPagePreview`，与在线册子、PDF 同一套版式；
- 每层插入一页 `twin3d`（`DeckTwinSlide.vue`），直接挂载现有 `TwinScene` 渲染引擎，天然复用家居/办公风格、CC0 办公家具套件、设备动作与真实/虚拟控制分流；
- 固定 PPTX 继续由后端 Apache POI 生成（`PlanSharePptxService`），只新增「可选的 3D 快照第 3 页图片」能力，文本/表格保持可编辑；
- 在线链接（`/share/plan/{token}` 分享页、`/plan-deck/`）看可交互 3D；客户需要离线/静态文件时导出固定 PPTX 或离线演示册（内嵌 3D 静态快照）。

### 9.2 交互 PPT 舞台与 3D 页

- **舞台缩放**：`PlanReader` 内固定 1280×720 `.pr__viewport`，通过 `ResizeObserver` 计算 `scale = min((w-24)/1280, (h-16)/720)` 并 `translate(-50%,-50%) scale(scale)`；翻页动画只作用于内层 `frameRef`，不覆盖缩放变换；竖屏手机显示「横屏观看效果更佳」提示。
- **动态页序**：交付册页（`props.pages`）+ 每层一页 `twin3d`（插在 `floorplan` 页之后，否则 `overview` 页之后，否则第 1 页之后）；无交付册时生成兜底封面，保证客户仍可演示 3D。
- **交互**：键盘 `←/→/PageUp/PageDown/Home/End/F/Esc`、触屏左右滑动（排除面板/按钮/输入）、全屏、2.5 秒静止自动淡出控制条、`prefers-reduced-motion` 下取消过渡。
- **3D 页**：`DeckTwinSlide` 懒加载 `loadThreeKit` 与办公风 `loadOfficeKit`（失败降级程序化家具）；顶部显示模式徽标（`验收模式 · 真实设备可控` / `演示模式 · 本地预演` / `只读演示 · 本地虚拟`）与风格徽标；右侧概览/详情面板支持设备列表点选、状态与来源标签（HA 实时 / 本地虚拟）；灯光/窗帘/空调/开关/风扇/影音/门锁/阀门动作；3D 造型 chips；底部场景预览（本地终态，不发批量真实请求）、复位、剖切、全屏 3D（新窗口打开 `/plan/viewer?id=&token=&view=twin`）。
- **场景风格**：沿用 v1.0.2 家居/办公双风格、自动家具家电与 CC0 办公家具套件、顶部中央空调机电；3D 页同样支持「家居 / 办公」自动识别。
- **设备造型**：`deviceModels.ts` 目录覆盖灯光（吊球灯/吸顶灯/线性灯带/嵌入式射灯）、空调（壁挂机/嵌入式风管机）、窗帘（布艺窗帘/百叶帘）；`rig.ts` 按变体重建程序化几何并增加状态指示灯（glow），`scene.ts` 在设备 on 时更新 emissive，`setDeviceModels` 原地重建保持视角；选择写入 `oss-twin-models:<planKey>`。

### 9.3 固定 PPTX 快照导出与 HTML 演示册融合

- **快照来源**：`TwinScene.captureSnapshot(width=1600,height=900,quality=0.88)` 先 `renderNow()`，按 cover 等比裁切绘制到临时 canvas 并输出 JPEG data URL（约 57–71 KB）。
- **PlanReader 导出**：`downloadPptx()` 调 `collectTwinSnapshot()`：当前在 3D 页直接等待 `isReady()` 抓取；否则临时切到首个 3D 页等待就绪并截图后恢复原页；`exportSharedPptx(token, snapshot)` 先 POST，后端 400（快照被拒）时自动回退无快照 GET；成功用 blob `a[download]` 保存并 toast；分享页顶栏「下载 PPT」成功后自动收起浮层。
- **后端**：`PlanSharePublicController` 新增 `POST /{token}/pptx`，`PlanSharePptxService.decodeSnapshot` 严格校验 JPEG/PNG data URL、Base64、字节 1KB–1.5MB、魔数、`ImageIO` 真实宽高 320×180–4096×4096；`generate(data, snapshot)` 将快照作为第 3 页图片并写「3D 实时画面快照 · 实际效果以现场为准」「本页为导出时的 3D 实时画面快照；交互控制请用浏览器打开演示地址。」；缓存键追加 `|snap:<hash>:<len>`、`RENDER_VERSION=4`。
- **plan-deck 在线**：第 3 页改为 `iframe.three-live`，`src` 仅在翻到第 3 页时从 `data-src` 设置（`/plan/viewer?id=&token=&embed=twin`），首屏不下载 3D 资源/不建 WebGL 上下文；`downloadPptx()` 通过同源 `postMessage` 向 iframe 请求快照后 POST，400 回退 GET。
- **viewer 嵌入模式**：`embed=twin` 隐藏外围侧栏/视角切换/场景条等，并给 `TwinStage` 传 `minimal` 隐藏顶部胶囊/子系统栏/楼层卡/Inspector/漫游盘/提示/悬停，只保留 3D 画布拖拽/缩放；同时监听同源 `twin-capture-request`，轮询等待场景就绪后调用 `captureSnapshot()` 回复 `twin-capture-result`（来源非 `location.origin` 一律忽略）。
- **plan-deck 离线版**：下载前请求快照并写入 `rawClone._deck3dSnapshot`；克隆 DOM 移除 `#deck-embed`、`.three-live`、`[data-deck-download]`、`[data-deck-pptx]`，并将主脚本中的 `SITE_ORIGIN` 占位替换为当前真实访问域名；离线 `file://` 打开时展示 `<img class="three-shot">`「3D 静态快照」（失败回退静态 SVG），保留打印/存 PDF 与主题切换，不保留在线下载按钮。
- **安全与资源**：快照大小与像素上限防止内存放大/解码炸弹；仅在内存中用于生成 PPTX，不落库不落盘；同源消息桥校验 `e.origin` 与请求 id；POST 导出只调用一次 `getPublicData`，避免重复访问计数与限流消耗；`plan-deck` 3D iframe 懒加载 + 页面切走即释放 WebGL 上下文。

## 10. 性能实测记录（v1.2.0 B-3）

> 本轮实测对应总纲 §2.4 B-3「3D 数字孪生与专业分析性能实测」：大户型 / 多楼层 / 无 WebGL2 降级 / 390 移动端。下列数字均来自本轮无头 Chrome 真实打开本地演示栈的实测，未使用历史文档数据填充。

### 10.1 测试环境与口径

- 运行环境：本机 macOS（ARM 架构、32 GB 内存），无头 Chrome（channel=chrome，159.0.8154.113），视口 1440×900，启动参数含 `--enable-precise-memory-info`；WebGL2 经 ANGLE Metal 后端（本机集显后端，非 SwiftShader 软渲染）。
- 被测环境：本地演示栈（28081 端口入口 → 后端 / PostgreSQL / Redis 容器），演示账号 admin；方案与点位均为仓库内置演示数据，未接真实 HA 设备。
- 测量口径：
  - 首屏：Navigation Timing 的 DOMContentLoaded / load 与 Paint Timing 的 FCP（ms）；
  - 可交互耗时：从 `goto` 到 3D canvas 出现、加载遮罩 `.twin-overlay` 消失的实测毫秒；
  - 内存：页面稳定后 `performance.memory.usedJSHeapSize`（V8 JS 堆，不含 GPU 网格 / 纹理显存），单位 MB；
  - 流畅度：3 s requestAnimationFrame 帧计数换算 FPS；孪生场景为按需渲染，空闲期不持续出帧，该数值反映 rAF 回调节奏（受显示器 vsync 60 Hz 约束），不等同于实际重绘帧数；
  - 错误统计：console error、未捕获 pageerror、HTTP ≥500 响应分别计数；
  - 测试脚本与临时输出只落在系统临时目录，完成后已清理，仓库内不留截图 / 临时文件。

### 10.2 测试对象选取

- 大户型（点位 / 空间最多）：只读查询 `plan_main / plan_item / plan_room / plan_wall / plan_opening`，演示方案中点位最多为 38 个（方案 900721 与 2134168995254591489 并列）；后者含 17 条墙体、15 个洞口，孪生几何更完整，选为大户型实测对象：
  - 方案：「大锅小区 · 两层全屋智能 3D 方案」（id 2134168995254591489），两层、38 点位、10 房间；
  - 入口：`/plan/viewer?id=2134168995254591489&view=twin`。
- 多楼层：仓库内置两层总部办公示例（`officeDemo.ts`，1F 540㎡ 综合办公区 62 点位、2F 360㎡ 管理办公区 45 点位），经孪生页「场景 → 打开办公总部示例」载入，全部本地模拟、不发后端写请求。
- 专业分析：方案设计器照度模拟 / WiFi 热力图面板，入口 `/plan/designer?id=2134168995254591489` → 工具栏「分析」。

### 10.3 实测结果

#### 大户型 3D 孪生（1440×900，重复 3 次）

| 轮次 | DCL (ms) | load (ms) | FCP (ms) | 可交互耗时 (ms) | JS 堆 (MB) | rAF FPS（3 s） | canvas | console error | pageerror | HTTP ≥500 |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | 292 | 297 | 304 | 1068 | 62.9 | 60.3 | 1 | 0 | 0 | 0 |
| 2 | 273 | 275 | 260 | 826 | 111.9 | 60.3 | 1 | 0 | 0 | 0 |
| 3 | 274 | 278 | 292 | 899 | 112.6 | 60.0 | 1 | 0 | 0 | 0 |
| 中位 / 范围 | 274 | 278 | 292 | 899（826–1068） | 62.9–112.6 | 60.0–60.3 | 1 | 0 | 0 | 0 |

#### 内置两层办公示例（1440×900）

| 楼层 | 载入 / 切换耗时 (ms) | 风格 | 顶部机电 | Draw calls | 三角形 | 设备数 | 几何体 | JS 堆 (MB) | rAF FPS | 错误 / ≥500 |
|---|---|---|---|---|---|---|---|---|---|---|
| 1F（进入示例） | 246 | 办公风 | 已启用 | 406 | 276,588 | 62 | 326 | 91.8 | 60.3 | 0 / 0 |
| 2F（楼层卡切换） | 130 | 办公风 | 已启用 | 328 | 266,420 | 45 | 252 | 未重复采样 | 60.3 | 0 / 0 |

#### 专业分析面板（1440×900）

| 环节 | 耗时 (ms) | 结果摘要 | JS 堆 (MB) | 错误 / ≥500 |
|---|---|---|---|---|
| 设计器就绪 | 877 | 设计器画布 / SVG 图层加载完成 | 113.9 | 0 / 0 |
| 分析面板打开 | 284 | 照度 / WiFi / 回路三页签可见 | — | 0 / 0 |
| 照度模拟运行 | 80 | 6 房间，平均 35 lx，达标率 0.0%，存在不达标 | — | 0 / 0 |
| WiFi 热力图运行 | 74 | AP 1 台，覆盖 100.0%，最弱 −51 dBm，推荐 1 台 | — | 0 / 0 |

> 照度达标率 0.0% 源于演示方案灯具点位配置较少，照度计算、房间遮挡与均匀度输出链路本身正常；非分析面板缺陷。

#### 无 WebGL 降级（WebGL1 / WebGL2 上下文均置空）

| 检查项 | 实测结果 |
|---|---|
| 探测路径 | 页面注入脚本使 `HTMLCanvasElement.prototype.getContext` 对 `webgl` / `webgl2` / `experimental-webgl` 返回 `null`；能力探测（`readSignals` / `tierFromSignals`）判为 L0「拿不到 WebGL context」 |
| 页面表现 | 孪生 / 3D / 斜视入口隐藏，视角切换条仅保留「平面图」；落在 2D 平面视图（SVG 图层 319、图片 3），无 canvas 上下文 |
| 白屏 / 告警 | 无白屏；未出现 `.pv-3d-fail` 失败弹层；2D 平面图、点位与场景按钮可读可用 |
| 异常统计 | console error 0、未捕获 pageerror 0、HTTP ≥500 0 |

降级路径：WebGL 上下文不可用 → 能力档 L0 → 孪生 / 3D 入口不下发 → 回退 2D 平面方案视图，平面图与点位控制照常可用，不伪造 3D 渲染结果。

#### 390×844 移动端

| 页面 | scrollWidth / clientWidth | 横向溢出 | 核心控件 | 错误 / ≥500 |
|---|---|---|---|---|
| 孪生查看页 | 390 / 390 | 无 | canvas 存在，6 个孪生工具按钮可见 | 0 / 0 |
| 方案设计器 | 390 / 390 | 无 | SVG 图层 322 层，「分析」按钮可见可点 | 0 / 0 |

### 10.4 问题与优化建议

- 本轮实测未发现回归：四个场景（大户型 / 多楼层 / 专业分析 / 降级）与 390 移动端均无 console error、未捕获异常与 HTTP ≥500。
- 观察项（非缺陷）：
  - 演示方案灯具点位偏少，照度模拟达标率偏低；接入真实灯具配置后应复跑照度 / WiFi 分析复核结果分布。
  - 孪生场景按需渲染，空闲期 rAF 回调仍按 vsync 节奏触发，FPS 数值偏高，不代表持续出帧压力；低性能终端建议以质量档 L1 / L0 的降级表现为准。

### 10.5 口径与局限

- 无头 Chrome 环境：未在实体手机、独显工作站或 SwiftShader 纯软渲染环境复测；无头 vsync 下的 FPS 不能直接外推到低端终端。
- 内存为 V8 JS 堆占用，不含 GPU 显存、纹理与几何缓冲；堆数值受 V8 垃圾回收时机影响，同场景多次采样存在几十 MB 级波动。
- 专业分析在浏览器端 Web Worker 内计算，耗时不含网络请求等待；结果基于演示房间 / 墙体 / 点位数据，仅作功能与性能验证。
- 本次仅覆盖管理端演示与设计器链路；免登录分享页、交互 PPT 3D 页的性能沿用 §8 既有 E2E 记录，未在本轮重复采样。
