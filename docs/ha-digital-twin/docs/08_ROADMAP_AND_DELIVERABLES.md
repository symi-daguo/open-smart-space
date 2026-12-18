# 08 · 版本路线图、开发任务与验收门禁

**版本**：V0.2.0 ｜ **日期**：2026-12-18

> 版本策略：保持 **0.x** 小版本迭代，不自动升至 1.0.0；1.0.0 仅在真实家庭试点通过、全部门禁满足且项目负责人明确批准后发布。所有版本只使用 `04_TECH_STACK.md` 锁定的版本。

## 1. 里程碑总览

| 版本 | 主题 | 核心交付 | 出口门禁 |
|---|---|---|---|
| **0.1.0** | 脚手架与 HA 壳 | 仓库/前端/Python 脚手架；HACS 集成骨架；`<ha-digital-twin-panel>` 自定义元素；React/R3F 空场景；MockHassApi；CI 基线 | 在 HA 2026.12.2 中侧边栏可打开面板；单测/构建/集成检查通过 |
| **0.2.0** | 全屏 3D 外壳与实体状态 | 浅色全屏布局（TopNav/SubsystemRail/FloorCard/Inspector/Pager）；GLB/Manifest 加载；subscribeEntities；light/switch/sensor/binary_sensor/scene 基础适配器；断线重连 | 真实 HA 中 ≥15 实体状态同步；基础控制成功率 100%；断线重连通过 |
| **0.3.0** | 完整交互与动态效果 | camera/cover/climate/lock/fan/camera/valve 等适配器；LightInspector（色环/亮度/白光-彩光）；ClimateInspector（温湿度/模式/风速/风向）；CameraInspector（监看/变焦/能力控制）；TwinEffects（视锥/气流/灯光/路径）；多楼层；示例场景（≥5 房间、≥30 实体、2 层） | 参考截图 4 个场景（总览/摄像头/照明/暖通）在家庭示例中交互等价；不支持能力正确降级；性能预算达标 |
| **0.4.0** | MVP 发布候选（面板 + PWA） | HACS 打包、config flow、认证资产 API；PWA 构建与 OAuth2；响应式/移动 Sheet；可访问性；Demo 模式标识；文档与原创示例资产；性能优化 | 通过 `02_PRODUCT_SCOPE` 第 7 节全部 12 项验收；hassfest/HACS 校验通过；打 tag `v0.4.0` |
| **0.5.0** | 数据页面与多端原生壳 | 环境监测/能源管理（HA history/statistics 曲线）；摄像头回放/录制（能力允许时）；媒体播放器控制；Capacitor 9.2.0 Android/iOS 壳；Tauri 2.13.x 桌面壳；告警摘要 | 历史/能源读取不直连 DB；多端验收矩阵通过；不破坏性能预算 |
| **0.6.0** | 场景作者工具（Twin Studio） | 浏览器内节点-实体绑定、资产检查、Manifest 导出、校验 CLI；批量导入；多户型管理 | 无代码绑定 3 房间场景 ≤30 分钟；导出 Manifest 通过 Schema/运行时校验 |
| **0.7.0** | 试点与开源 Beta | 3 个真实家庭试点报告；兼容性矩阵；安装/升级/故障排查文档；LICENSE/CONTRIBUTING/SECURITY/CODE_OF_CONDUCT/THIRD_PARTY_NOTICES/SBOM；社区模板 | 无 P0/P1 已知缺陷；兼容性报告签字；开源仓库门禁通过；发布 Beta |
| **0.8.x–0.9.x** | 稳定化 | 边界修复、性能/内存优化、HA 月度升级回归、无障碍与安全审计、依赖许可证复核 | 所有门禁复跑通过；1.0.0 评审（需负责人批准，不急升） |

## 2. 任务拆分（按角色）

### 2.1 前端 / 3D（TypeScript / React / R3F）

| 编号 | 任务 | 交付物 | 依赖 |
|---|---|---|---|
| FE-01 | 脚手架：pnpm workspace、Vite 8、React 19、TS 6、Tailwind 4、Vitest/Playwright | 空壳 + CI 基线 | 无 |
| FE-02 | 多 Shell：Panel 自定义元素、PWA（vite-plugin-pwa 2.0.0）、Capacitor/Tauri 占位壳 | 各 Shell 入口与 `HassApi` 注入 | FE-01 |
| FE-03 | `HassApi` + `PanelHassApi` / `OAuthHassApi` / `MockHassApi` | 接口、单测、Demo 标识 | FE-01 |
| FE-04 | EntityStore：`subscribeEntities`、rAF 合并、重连、可见性降频 | Store + 测试 | FE-03 |
| FE-05 | 适配器：light/switch/cover/climate/sensor/binary_sensor/lock/fan/camera/valve/media_player/scene/script/button | 能力矩阵单测（含边界/不可用/Demo） | FE-03 |
| FE-06 | CommandController：能力校验、pending、防抖、错误提示、不重放 | 控制链路测试 | FE-04/05 |
| FE-07 | 3D Runtime：正交相机、Orbit 约束、楼层显隐、Raycast、聚焦相机 | 可交互示例 | FE-01 |
| FE-08 | SceneLoader：Manifest Schema 0.2.0/Zod、GLB/KTX2/Draco、节点索引、诊断、2D 降级 | SceneLoader + 错误态 | FE-07 |
| FE-09 | TwinEffects：CameraFovCone、AirflowStream、LightGlow、PathFlow、AlertPulse、FocusPulse、房间色块/标签 | 视觉回归截图 + 性能分档 | FE-05/08 |
| FE-10 | 桌面 UI：TopNavPill、BrandPill、UtilityCluster、SubsystemRail、FloorCard、DeviceInspector、InspectorPager、SearchPalette、ConnectionBanner | 交互与键盘走查 | FE-06/09 |
| FE-11 | Inspector 专类：LightInspector（色相色环/色温/亮度）、ClimateInspector（温湿度/模式/风速/风向）、CameraInspector（监看/变焦/回放/记录能力） | 组件 + 能力降级测试 | FE-05/10 |
| FE-12 | 移动/平板适配：底部 Sheet、横向分类条、安全区、44px 触控 | 响应式测试 | FE-10 |
| FE-13 | i18n（zh-Hans/en）、HA 主题/浅色/深色、reduced-motion、a11y | 文案资源 + a11y 测试 | FE-10 |
| FE-14 | PWA：Service Worker/离线壳、安装引导、OAuth2 回调、token 存储策略 | PWA 可安装构建 | FE-02/03 |
| FE-15 | 多端壳：Capacitor Android/iOS、Tauri 桌面构建脚本与安全存储适配（P1） | 原生工程与构建说明 | FE-14 |
| FE-16 | 性能探针与优化：InstancedMesh、预算仪表、GLB 优化报告 | 桌面/平板性能报告 | FE-09 |

### 2.2 Home Assistant 集成（Python）

| 编号 | 任务 | 交付物 | 依赖 |
|---|---|---|---|
| HA-01 | 集成骨架：manifest、`async_setup`、config flow、translations | 可被 HA 加载 | 无 |
| HA-02 | 面板与静态资源：`panel_custom`、静态路径 | 侧边栏入口 + 资产访问 | HA-01 |
| HA-03 | 认证资产 API：`/api/ha_digital_twin/v1`（homes/manifest/assets/thumbnail/validate） | 认证视图 + 路径安全测试 | HA-01 |
| HA-04 | 场景校验：JSON Schema 0.2.0、路径/大小/引用检查、diagnostics | validator + 单测/诊断 | HA-01 |
| HA-05 | 管理服务：`ha_digital_twin.reload`；资源缓存失效 | services.yaml + 测试 | HA-02/03 |
| HA-06 | 测试套件：`pytest-homeassistant-custom-component` 覆盖配置流/面板/API/权限 | pytest 全绿 | HA-01..05 |
| HA-07 | HACS/hassfest 元数据、品牌资源（原创）、Release 流程 | HACS 可安装 Release | HA-06 |
| HA-08 | 数据库契约验证：仅通过 HA API 读取历史/统计；不变量测试 | 契约测试报告 | HA-01 |

### 2.3 3D 美术 / 资产（Blender）

| 编号 | 任务 | 交付物 | 依赖 |
|---|---|---|---|
| ART-01 | 资产规范：命名、米制、原点、PBR 节点、导出预设 | Blender 模板 + 检查清单 | 无 |
| ART-02 | 示例住宅（≥5 房间、2 层）：建筑壳体、墙体剖切、地面、门窗、楼梯 | `scene.blend` + `scene.glb` | ART-01 |
| ART-03 | 家具与设备低模：沙发/桌椅/床/厨具/灯带/空调/摄像头/传感器标记 | 资产库 + 命名 `Device_*` | ART-01 |
| ART-04 | 材质与效果节点：哑光墙面/布艺、玻璃/金属克制、房间色块、灯光/气流/视锥锚点空节点 | 材质库 + 参数表 | ART-02/03 |
| ART-05 | 优化与验收：Draco/KTX2、glTF Validator、面数/draw call/体积报告 | 优化报告 | ART-02/03/04 |
| ART-06 | 风格对齐：校准浅色建筑沙盘风格（原创资产，不复制任何第三方模型/房间） | 视觉评审记录 | ART-02..05 |

### 2.4 测试 / DevOps / 文档 / 开源治理

| 编号 | 任务 | 交付物 |
|---|---|---|
| QA-01 | 测试计划：单测、组件、E2E、性能、a11y、多端矩阵 | 用例清单与报告模板 |
| QA-02 | Playwright E2E：总览/分类/楼层/4 类 Inspector/搜索/断线/移动视口/视觉回归 | CI 套件 |
| QA-03 | 真实设备试点：Matter/Zigbee/MQTT/云集成各至少 1 个；摄像头 1 个；空调 1 个 | 兼容性报告 |
| OPS-01 | Docker Compose 开发环境（HA 2026.12.2 + Mosquitto） | 启动脚本/说明 |
| OPS-02 | GitHub Actions：lint/typecheck/test/build + hassfest + HACS + Schema 校验 + 许可证审计 | `.github/workflows/` |
| OPS-03 | 多端构建工作流：panel/pwa（PR）/Capacitor/Tauri（tag/手动） | 构建产物与校验和 |
| OPS-04 | 版本同步与发布脚本：package/integration/manifest/CHANGELOG/安装包版本 | `scripts/release.sh` |
| OSS-01 | 开源仓库规范文件：LICENSE、CONTRIBUTING、CODE_OF_CONDUCT、SECURITY、THIRD_PARTY_NOTICES、SBOM、Issue/PR 模板 | 文件集 |
| DOC-01 | 维护 README、CHANGELOG、安装/升级/故障排查、贡献指南 | 文档集 |
| DOC-02 | 规格文档补充：根据真实需求补充其余设备分类与页面细节 | 更新后的文档 |

## 3. 建议排期（参考，不含等待素材时间）

假设 1 名前端/3D 工程师 + 1 名 HA/Python 工程师 + 0.5 名 3D 美术 + 0.5 名 QA：

| 阶段 | 建议周期 | 内容 |
|---|---|---|
| 第 1–2 周 | 2 周 | FE-01~05、HA-01~04、ART-01~03 并行；0.1.0 可演示 |
| 第 3–4 周 | 2 周 | FE-06~11、HA-05~06、ART-04~06；0.2.0–0.3.0（含 4 类核心场景交互） |
| 第 5–6 周 | 2 周 | FE-12~14/16、PWA、响应式/无障碍、E2E、HACS；0.4.0 MVP |
| 第 7–10 周 | 4 周 | 环境/能源页面、FE-15 多端原生壳、0.6.0 Twin Studio |
| 第 11–12 周 | 2 周 | 真实家庭试点、开源治理文件、修复、0.7.0 Beta |

> 排期为立项估算，进入开发后按双周迭代校准；若剩余视频帧/真实设备未就绪，先做 Mock/Demo 不阻塞。

## 4. 验收门禁（Definition of Done）

### 每个 PR

- [ ] ESLint/Prettier、TypeScript 严格模式无错误；Vitest 相关单测通过；UI 改动有 Playwright/截图或说明。
- [ ] Python 改动通过 pytest 与 hassfest；不新增未审批依赖；新依赖核验最新稳定版与许可证。
- [ ] 无 `innerHTML` 注入、无 token 泄漏、无外链资产；Manifest 变更同步 Schema/示例/迁移并校验。
- [ ] 更新对应文档；不改动无关文件；不提交真实家庭数据/密钥。

### 每个版本

- [ ] 版本号在 `frontend/package.json`、`custom_components/ha_digital_twin/manifest.json`、`CHANGELOG.md` 一致；不升 1.0.0。
- [ ] 仅使用 `04` 锁定的版本；无浮动依赖。
- [ ] 全量测试 + 真实 HA 2026.12.2 冒烟 + 目标设备性能/响应式检查。
- [ ] 生成验收记录（环境、版本、测试结果、已知问题、截图/日志位置）。
- [ ] 清理构建缓存与临时文件，交付物可复现。

### 0.3.0 交互等价专项（对照 4 类核心场景）

- [ ] 总览：浅色全屏 3D、顶部胶囊导航、左侧 12 类分类栏、右上楼层卡片（2 层切换）、右侧 Inspector 与上下切换胶囊。
- [ ] 摄像头：3D 青色视锥 + Inspector 监看画面 + 1×/2×/4× 变焦；回放/记录按能力启用或禁用并解释；Demo 显示“模拟录制/虚拟机位”。
- [ ] 照明：开关 + 白光/彩光 + 色相环（0–360°）+ 亮度 0–100%；3D 灯具发光同步。
- [ ] 暖通：室温/湿度 + 设定温度 + 出风口展示行 + 模式（制冷/制热等）+ 风速（低/中/高）+ 风向（摆风/左/正/右）；3D 气流同步。
- [ ] 以上数据全部来自 HA 真实实体（或显式 Demo Mock），无硬编码假状态。

### 0.4.0 MVP 专项

- [ ] `02_PRODUCT_SCOPE_AND_REQUIREMENTS.md` 第 7 节 12 项验收全部通过。
- [ ] 示例户型 ≥5 房间、2 层、≥30 绑定实体；全部适配器有测试覆盖。
- [ ] 断线重连、实体不可用、资产缺失、WebGL2 不可用四类降级路径有演练记录。
- [ ] 面板 + PWA 均通过冒烟；安装文档在干净 HA OS 18.5 环境可复现。

## 5. 风险前置动作

1. **交互细节补充（第 1 周可选）**：根据真实项目需求补充其余设备分类与页面细节，持续完善 UI 规格。
2. **真实设备清单（第 1 周）**：确定首发 10–15 个实体与至少 1 个摄像头/空调/灯带，覆盖 `02` 验收。
3. **品牌与许可证（第 1 周）**：确认项目名、Logo、开源许可证（建议代码 MIT/Apache-2.0、文档 CC BY 4.0、资产原创）；不使用任何第三方品牌与素材。
4. **多端优先级（第 1 周）**：确认 P0 面板+PWA、P1 Capacitor/Tauri 的发布顺序及是否有开发者账号/签名证书。
5. **性能基线机（第 2 周）**：确定低端 Android 平板或旧 iPad 作为最低测试机。