# 04 · 技术栈选型与版本锁定

**版本**：V0.2.0 ｜ **核对日期**：2026-12-18（Asia/Shanghai）  
**原则**：优先最新稳定版；若最新版与生态工具存在明确不兼容，则锁定“最新且兼容的稳定小版本”，并在本文件记录原因。**只允许使用本表锁定的版本，不允许开发时使用其他版本或浮动范围**；所有版本在开发脚手架创建后二次验证并写入 lockfile。

## 1. 运行时与平台

| 组件 | 锁定版本 | 角色 | 核对来源 |
|---|---|---|---|
| Home Assistant Core | **2026.12.2** | 智能家居状态机、服务、WebSocket/REST API、Recorder | PyPI `homeassistant`（2026-12-10 发布；要求 Python ≥3.14.2） |
| Home Assistant OS | **18.5** | 生产宿主系统（含 Supervisor / Add-ons） | GitHub `home-assistant/operating-system` latest |
| Python | **3.14.7** | HA Core 与自定义集成运行环境 | 本机 `python3 --version`；HA 要求 ≥3.14.2 |
| Node.js | **26.15.1 LTS（Lithium）** | 前端构建、测试、脚本运行 | nodejs.org `dist/index.json` 最新 LTS（2026-12-17） |
| pnpm | **12.29.0** | 包管理与 monorepo workspace | npm registry |
| Blender | **5.3.1** | 3D 建模/材质/导出管线（仅制作端，不进运行时） | Blender Developer Docs / release notes（2026-11 发布 5.3，2026-12-07 修正 5.3.1）；保守团队可用 **5.2.6 LTS** |

> **本机提醒**：当前开发机 Node 为 v22.23.2，低于本项目锁定的 Node 26 LTS；开始开发前用 `fnm`/`volta` 安装 Node 26.15.1，并在仓库放 `.nvmrc` / `packageManager` 字段。

## 2. 前端技术栈（Panel 与 PWA 共用内核）

| 包 | 锁定版本 | 用途 | 关键兼容性 |
|---|---|---|---|
| `react` / `react-dom` | **19.3.1** | UI 框架 | R3F 9.8.2 peer 要求 `>=19 <19.4` |
| `typescript` | **6.0.3** | 类型系统 | **不选 7.1.2**：typescript-eslint 8.76.0 peer 为 `>=4.8.4 <6.1.0`；6.0.3 是当前生态兼容的最新稳定版 |
| `vite` | **8.4.4** | 构建与开发服务器 | engines `^20.19 || >=22.12`，兼容 Node 26 |
| `@vitejs/plugin-react` | **6.3.1** | React 编译插件 | peer `vite ^8.0.0` |
| `three` | **0.187.0** | WebGL2 3D 渲染 | R3F/Drei/Postprocessing 均兼容 |
| `@types/three` | **0.187.0** | Three 类型定义 | 与 three 主次版本对齐 |
| `@react-three/fiber` | **9.8.2** | React 声明式 Three 场景 | peer react `>=19 <19.4`、three `>=0.156` |
| `@react-three/drei` | **10.7.9** | 相机、控制、辅助组件 | peer react `^19`、fiber `^9.0.0` |
| `@react-three/postprocessing` | **3.2.2** | Bloom/Vignette/SMAA 等后处理 | peer `postprocessing ^6.36`、fiber `>=9.7.0` |
| `postprocessing` | **6.39.6** | 后处理底层库 | 满足 peer `^6.36.0` |
| `tailwindcss` / `@tailwindcss/vite` | **4.3.5** | 原子化样式 | Tailwind 4 Vite 插件，无需 PostCSS 配置 |
| `motion` | **15.0.3** | DOM 过渡/微动效 | peer react `^18 || ^19`；不用于 3D `useFrame` 驱动 |
| `zustand` | **5.1.0** | 轻量客户端状态 | 场景选择、面板状态、连接状态 |
| `@tanstack/react-query` | **5.108.8** | 异步请求/缓存/重试 | 用于历史数据、注册表、Manifest 拉取；实时 state 仍走订阅 |
| `home-assistant-js-websocket` | **9.11.0** | HA WebSocket 客户端 | 官方库；面板模式与 PWA OAuth 模式共用 |
| `lucide-react` | **1.94.0** | 图标集 | 按需 tree-shaking |
| `zod` | **4.6.7** | Manifest 运行时校验 | 配合 JSON Schema 做客户端校验/错误提示 |
| `@types/react` / `@types/react-dom` | **19.3.4 / 19.3.0** | React 类型 | 与 React 19.3.1 匹配 |
| `@types/node` | **26.6.12** | Node 类型 | 匹配 Node 26 LTS |

### 2.1 测试与代码质量

| 包 | 锁定版本 | 用途 |
|---|---|---|
| `vitest` | **5.1.2** | 单元/组件测试（engines 支持 Node 26） |
| `@playwright/test` | **1.66.1** | E2E、响应式与视觉回归 |
| `eslint` | **10.17.0** | 代码检查 |
| `typescript-eslint` | **8.76.0** | TS 规则（peer 支持 ESLint 10、TS <6.1） |
| `eslint-plugin-react-hooks` | **7.1.1** | Hooks 规则（peer 支持 ESLint 10） |
| `prettier` | **3.10.3** | 格式化 |

### 2.2 多端构建（PWA / Android / iOS / 桌面）

| 包/工具 | 锁定版本 | 用途 | 兼容性/备注 |
|---|---|---|---|
| `vite-plugin-pwa` | **2.0.0** | PWA Service Worker/Manifest 生成（与 Vite 8 共用） | peer `vite ^3.1.0 \|\| ... \|\| ^8.0.0`、`workbox-build ^7.4.1`、`workbox-window ^7.4.1`；engines `node >=20.19.0` |
| `workbox-build` | **7.4.1** | 构建期 Service Worker 预缓存/运行时缓存 | engines `node >=20.0.0` |
| `workbox-window` | **7.4.1** | 前端 SW 注册/更新提示 | 与 workbox-build 版本一致 |
| `@capacitor/core` / `@capacitor/cli` | **9.2.0 / 9.2.0** | Android/iOS 原生壳（P1 可选） | CLI engines `node >=24.0.0`，兼容 Node 26 |
| `@capacitor/android` / `@capacitor/ios` | **9.2.0 / 9.2.0** | 生成 Android/iOS 工程 | peer `@capacitor/core ^9.2.0` |
| `@tauri-apps/api` / `@tauri-apps/cli` | **2.13.0 / 2.13.1** | macOS/Windows/Linux 桌面壳（P1 可选） | 使用系统 WebView；需 Rust 工具链（实施时按 Tauri 官方最新稳定要求安装并记录） |

**多端原则**：

- 所有端共享 `frontend/src` 同一内核、同一构建配置基础；HA 面板与 PWA 为 P0，Capacitor/Tauri 为 P1 可选发布目标（设计已纳入，代码实施时落地）。
- PWA/原生壳不引入独立后端或独立数据库，仍通过 HA API/OAuth2 访问同一后端；原生壳的 token 必须存 OS 安全存储（具体安全存储插件在实施时按最新稳定版核验后补入本表，不得擅自选用其他版本）。
- Tauri 的系统 WebView 在部分 Linux 发行版上 WebGL2/驱动可用性需真机验证；验收矩阵见 `13`。
- 新增任何构建依赖必须先在本文档记录官方最新稳定版、peer/engines 兼容性与许可证，再写入本表与 lockfile。

可选：`@testing-library/react`（按脚手架当天最新稳定版锁定；如无特殊需求不引入额外组件库）。UI 基础组件使用 Tailwind + 原生可访问语义自行实现，避免引入大型 UI 框架造成包体与风格绑定。

## 3. HA 集成与后端（Python）

自定义集成尽量**零第三方运行时依赖**，只使用 HA 内置库（`aiohttp` 随 HA 提供）：

| 组件 | 锁定版本 | 用途 |
|---|---|---|
| Home Assistant Core | **2026.12.2** | 宿主；`manifest.json` 中可用 `homeassistant` 版本约束 |
| Python | **3.14.7** | 运行环境 |
| `pytest-homeassistant-custom-component` | **0.13.375** | HA 自定义集成测试插件（开发依赖） |
| `pytest` | 跟随 HA 测试插件锁定 | 测试运行器 |

不新增独立 FastAPI/数据库服务；若未来出现“场景清单编辑器/云端同步”需求，另行 ADR，不默认塞入主链路。

## 4. 3D 资产与工具链

| 工具/规范 | 版本/标准 | 用途 |
|---|---|---|
| Blender | **5.3.1**（备选 LTS **5.2.6**） | 户型/家具建模、PBR 材质、相机预设、GLB 导出 |
| glTF | **2.0 / GLB** | 运行时场景交付格式 |
| `KHR_draco_mesh_compression` | 启用 | 几何压缩（Draco 解码器本地托管） |
| `KHR_texture_basisu`（KTX2/Basis） | 启用 | GPU 压缩贴图，控制显存与加载 |
| `KHR_mesh_quantization` | 启用 | 顶点量化 |
| `@gltf-transform/core` / `functions` / `cli` | **4.5.1** | 模型检查、优化、贴图压缩、LOD 合并 |
| Khronos glTF Validator | 发布前执行 | 资产规范校验（CI/发布脚本调用） |

**资产约束**：单位米、Y-up（glTF 标准，Blender 导出时自动转换）、中心点/缩放归一；材质使用 Principled BSDF 可映射节点；禁止运行时依赖 Blender 私有节点、粒子缓存或未烘焙模拟。

## 5. 为什么不用闭源游戏引擎作为运行时

| 维度 | Unreal Engine 5 | 本项目选择（Three.js/R3F） |
|---|---|---|
| 授权与源码 | 闭源、许可与商业条款约束 | MIT 开源（Three.js/React 生态） |
| 部署 | 原生包体大；若走 Pixel Streaming 需 GPU 服务器 + WebRTC 基础设施 | 纯静态 JS/WASM，HA 直接托管，无需额外 GPU 服务 |
| 与 HA 集成 | 需自建桥接服务/iframe/流协议 | 直接读取 `hass` 状态与 `callService` |
| 团队门槛 | C++/Blueprint/UMG + 管线运维 | TypeScript/React 前端团队可直接开发 |
| 视觉目标适配 | 写实/Lumen 强，但户型数字孪生多为风格化低模 | 正交剖切、哑光 PBR、Bloom 发光路径完全可实现 |
| 移动端/平板 | 高 | 中低端设备可通过降级策略保证可用 |

结论：参考演示可能使用闭源引擎做“底层建模/宣传表现”，但不等于产品运行时必须使用闭源引擎；本项目以开源 Web 3D 实现**等价的视觉语言**与**真实 HA 控制能力**。

## 6. 其他备选评估

| 备选 | 结论 | 原因 |
|---|---|---|
| Babylon.js | 不选 | 引擎完整，但与 React 组件化配合不如 R3F 直接；团队复用 UI/状态生态成本更高 |
| PlayCanvas | 不选 | 商业编辑器导向，开源工作流与资产管线可控性弱于 Three.js |
| Godot 4.8 | 不选 | 适合游戏/原生导出，Web 导出包体与 HA 面板集成不如 Web 栈自然 |
| Unity WebGL | 不选 | 包体大、移动端内存高、许可与构建链重 |
| UE + Pixel Streaming | 不选 | 必须 GPU 服务器/编码与 WebRTC 运维，家庭本地 HA 场景成本过高 |
| HA 原生 Lit 前端 | 可选但不选为主 | HA 前端本身用 Polymer/Lit，但复杂 3D 状态与 UI 用 React + R3F 生态更成熟；面板仍是 HA 自定义元素壳 |
| 独立 FastAPI 后端 + PostgreSQL | 不选 | 状态源在 HA，额外后端只会造成双写与部署负担 |
| 原生移动 App（Flutter/React Native） | 不做 MVP | HA 面板/PWA 已覆盖手机/平板；避免重复三端 |

## 7. 版本更新策略

1. **依赖锁定**：`package.json` 使用精确版本（无 `^`/`~`），提交 `pnpm-lock.yaml`；Python 用 `uv`/`requirements-test.txt` 锁测试依赖；开发/CI 禁止使用未在本文列出的版本。
2. **月度节奏**：HA 每月首个周三发布新 minor；集成在发布后 7 天内跑回归（HA 测试插件 + Playwright E2E），通过后升级最低/测试版本。
3. **前端安全/补丁**：每月检查一次 npm audit 与 Renovate/Dependabot PR；3D 核心（three/R3F）升级需跑视觉回归与性能预算；多端壳（Capacitor/Tauri/PWA 插件）升级需重跑多端构建验收。
4. **禁止隐式升级**：CI 使用 `--frozen-lockfile`；升级必须单独 PR，带变更说明与验证记录。
5. **兼容性优先于“最新”**：如 TypeScript 7 与 lint 生态不兼容，则锁定最新兼容版并在本文件记录，直到工具链支持再升级。

## 8. 与参考演示技术栈的关系

- 参考演示画面的设备数据标注“本地模拟/虚拟机位/模拟录制”，无法确认其运行时、后端与数据库；本项目**不复刻其闭源实现**。
- 本项目锁定以上开源 Web 3D 栈 + Home Assistant 后端/Recorder 数据层；视觉与交互按 `06` 与 `13` 实现。唯一“非最新”项为 TypeScript 6.0.3（最新 7.1.2 与 typescript-eslint 8.76.0 peer `<6.1.0` 冲突），属有意锁定并在本文档记录。