# 09 · 本地开发、部署与 CI/CD

> **历史调研文档**：本文属于 `docs/ha-digital-twin/` 立项规格包，记录调研阶段的环境与目标，**不代表当前仓库工具链**。
> 现行工具链与命令以根 `README.md`、`docs/development.md` 为准（Node >= 26，`.nvmrc` 固定 26.13.0；pnpm 12.18.0）。

**版本**：V0.2.0（发布时核验）  
**当前开发机实测**：macOS，Node `v22.23.2`、npm `10.9.8`、Python `3.14.7`，`pnpm` 未安装（发布时检查）。  
**目标工具链**：Node `26.15.1` LTS、pnpm `12.29.0`、Python `3.14.7`。  
**当前状态**：只有立项文档与 Schema，尚无业务代码；以下命令为实施后的目标形式。

## 1. 前置条件

| 工具 | 版本 | 说明 |
|---|---|---|
| Node.js | 26.15.1 LTS | 通过 nvm/fnm/Volta 安装；开发前升级当前 v22.23.2 |
| pnpm | 12.29.0 | `corepack enable && corepack prepare pnpm@12.29.0 --activate` |
| Python | 3.14.7 | 当前已满足；独立 venv |
| Docker + Compose | 最新稳定 | 本地 HA 与 Mosquitto |
| Blender | 5.3.1 | 仅资产制作；LTS 可退 5.2.6 |
| Git | — | 提交前检查 secrets |

## 2. 目录结构（建议实施时创建）

```text
ha-digital-twin/                 # 项目根（本立项目录当前只有文档；以下为实施布局）
├── README.md
├── CHANGELOG.md                 # 版本记录（立项阶段已创建至 V0.2.0）
├── LICENSE / LICENSE-docs       # 实施时确定
├── docs/                        # 本立项文档
├── schemas/                     # twin-manifest.schema.json
├── templates/                   # twin-manifest.example.json
├── assets/                      # 原创演示资产（不包含任何第三方素材）
├── frontend/                    # TS/React/Three.js 前端（面板/PWA/原生壳共用）
│   ├── src/ (shell, ha, twin, scene3d, ui, i18n, workers)
│   ├── tests/ (unit)
│   ├── package.json
│   └── vite.config.ts
├── android/ ios/                # Capacitor 9.2.0 生成的原生工程（P1，可 gitignore 或保留模板）
├── custom_components/
│   └── ha_digital_twin/         # HA 自定义集成（Python）
│       ├── __init__.py
│       ├── config_flow.py
│       ├── panel.py
│       ├── http.py
│       ├── validator.py
│       ├── diagnostics.py
│       ├── manifest.json
│       ├── translations/
│       └── frontend/            # 构建产物（panel.js 及资产，随 Release 打包）
├── twin-studio/                 # 0.6.0 场景绑定/导出工具
├── tests/                       # Playwright E2E、性能与集成测试
├── docker/
│   └── compose.dev.yaml         # HA + Mosquitto 本地测试
├── scripts/
│   ├── dev-install.sh           # 将集成与构建产物同步到 HA /config
│   ├── sync-assets.sh
│   └── release.sh
└── .github/workflows/           # ci.yml, hassfest.yml, hacs.yml, release.yml
```

## 3. 前端开发

```bash
# 在项目根（实施后）
corepack enable
corepack prepare pnpm@12.29.0 --activate
pnpm install

cd frontend
pnpm dev                 # Vite 开发服务器，MockHassApi + Demo 标注模式
pnpm test                # Vitest
pnpm lint && pnpm typecheck
pnpm build:panel         # 产物输出到 custom_components/ha_digital_twin/frontend/（panel.js 及资产）
pnpm build:pwa           # 产物输出到 frontend/dist/pwa/（vite-plugin-pwa 2.0.0；manifest + Service Worker）
pnpm build:mobile        # 构建 PWA 产物后 npx cap sync（需先创建 android/ios 工程）
pnpm build:desktop       # 构建 PWA 产物后 cargo tauri build（需 Rust 工具链）
# E2E 在仓库根目录或 tests/ 中运行：pnpm exec playwright test
```

- 开发模式默认 `MockHassApi`；生产构建禁止 Mock 冒充真实状态，Demo 模式必须显式开关并在 UI 标注“本地模拟/演示数据”。
- 面板自定义元素约定：`ha-digital-twin-panel`；构建产物由 Python 集成静态路由提供。
- 建议包名（实施时确认）：`@ha-digital-twin/panel`，`"type": "module"`，TS `strict: true`。

### 3.1 多端构建前置（P1 原生壳）

- **PWA（P0）**：`vite-plugin-pwa` 2.0.0 + `workbox-build`/`workbox-window` 7.4.1；需要 HTTPS（生产由 HA 反向代理或本地隧道提供）；Service Worker 只缓存应用壳，不缓存实时状态。
- **Capacitor 9.2.0（P1）**：`@capacitor/core/cli/android/ios` 均 9.2.0；CLI 要求 Node ≥24（目标 Node 26.15.1 满足）；需 Android Studio/Xcode 与签名配置（CI 用 secrets，不入库）。原生壳 OAuth2 通过系统浏览器/Browser 插件、token 存 OS 安全存储（插件版本在实施时按最新稳定版核验后写入 `04`）。
- **Tauri 2.13.x（P1）**：`@tauri-apps/api` 2.13.0、`@tauri-apps/cli` 2.13.1；需 Rust 工具链与平台依赖（macOS Xcode CLT、Windows WebView2、Linux webkit2gtk）；系统 WebView 的 WebGL2 性能需真机验收。
- 具体插件/工具版本不在本表中即视为“未锁定”，实施引入前必须先在 `04` 记录并更新 `04`。

## 4. Python 集成开发

```bash
python3.14 -m venv .venv
source .venv/bin/activate
pip install -U pip
pip install -r requirements_test.txt   # 实施时创建（pytest-homeassistant-custom-component==0.13.375 等）
pytest custom_components/ha_digital_twin
```

建议 `requirements_test.txt`（实施时锁定）：

```text
pytest-homeassistant-custom-component==0.13.375
pytest==8.*           # 以 pytest-homeassistant-custom-component 0.13.375 实际依赖为准锁定
```

> 立项阶段未创建代码/依赖文件，未实际执行 `pip install` 或 `pytest`；上列版本来自技术栈核验，实施时以锁文件为准。

## 5. 本地 Home Assistant（Docker Compose）

```yaml
# docker/compose.dev.yaml（实施时放入）
services:
  homeassistant:
    image: ghcr.io/home-assistant/home-assistant:2026.12.2
    container_name: ha-digital-twin-dev
    restart: unless-stopped
    ports:
      - "8123:8123"
    volumes:
      - ./ha-config:/config
      - ../custom_components/ha_digital_twin:/config/custom_components/ha_digital_twin:ro
    environment:
      TZ: Asia/Shanghai
    depends_on:
      - mosquitto

  mosquitto:
    image: eclipse-mosquitto:2
    container_name: ha-digital-twin-mqtt
    restart: unless-stopped
    ports:
      - "1883:1883"
    volumes:
      - ./mosquitto/mosquitto.conf:/mosquitto/config/mosquitto.conf:ro
```

启动：

```bash
mkdir -p docker/ha-config docker/mosquitto
docker compose -f docker/compose.dev.yaml up -d
# 打开 http://localhost:8123 完成首次初始化
```

> 说明：`ghcr.io/home-assistant/home-assistant:2026.12.2` 镜像标签与 `eclipse-mosquitto:2` 需在实施首日 `docker pull` 验证；若标签未发布，使用当前最新稳定补丁版并在版本记录注明。

### 5.1 开发插件/静态资源加载

- 开发期将 `custom_components/ha_digital_twin` 挂载到 `/config/custom_components/`，HA 重启后生效。
- 面板静态资源路径：`/ha_digital_twin/frontend/panel.js`（与 `05_HOME_ASSISTANT_INTEGRATION.md` 一致），通过 HA 静态路径/鉴权视图提供；文件名带内容 hash（由 Vite manifest 映射），响应头 `Cache-Control: public, max-age=31536000, immutable` 或按版本号失效。
- 场景文件放 `/config/ha_digital_twin/homes/<home-id>/`，前端通过带鉴权的 API 获取 Manifest；GLB 走同一视图，禁止直接暴露 `/config` 文件系统。

### 5.2 配置开发版集成

1. 复制/挂载集成到 `/config/custom_components/ha_digital_twin/`。
2. 重启 HA。
3. 设置 → 设备与服务 → 添加集成 → “HA Digital Twin Home”。
4. 选择场景目录 `/config/ha_digital_twin/homes/home-001`，确认创建。
5. 侧边栏出现“数字孪生”面板；如无，检查日志与 `panel_custom` 注册结果。

## 6. 同步脚本（实施时实现）

| 脚本 | 作用 |
|---|---|
| `scripts/dev-install.sh` | 构建前端 → 复制集成到指定 HA `/config/custom_components` → 可选重启容器 |
| `scripts/sync-assets.sh` | 校验 `twin.json` → 复制 `twin.json`/`scene.glb` 到 HA `/config/ha_digital_twin/homes/<id>/` |
| `scripts/release.sh` | 校验版本一致性 → 更新 CHANGELOG → 打 tag → 构建 HACS zip |

脚本要求：`set -euo pipefail`；不打印 token/密码；目标目录参数必填，不默认写入系统目录。

## 7. CI/CD（GitHub Actions）

### 7.1 `ci.yml`（PR / main）

```text
jobs:
  panel:
    - pnpm install --frozen-lockfile
    - pnpm lint
    - pnpm typecheck
    - pnpm test -- --coverage
    - pnpm build:panel
    - pnpm build:pwa
    - 校验 TwinManifest 示例通过 JSON Schema（Draft 2020-12）
    - pnpm test:e2e (可选 PR 矩阵；需缓存 playwright browsers)
  integration:
    - pip install -r requirements_test.txt
    - pytest --cov=custom_components.ha_digital_twin
  hassfest:
    - uses: home-assistant/actions/hassfest@master
  hacs:
    - uses: hacs/action@main (category: integration)
  native (仅 tag/手动):
    - Capacitor android/ios 构建（需签名 secrets）
    - Tauri macOS/Windows/Linux 构建
```

> 多端原生构建成本高，PR 只验证 panel/PWA；原生壳在版本标签或手动触发时构建并附校验和。

### 7.2 发布 `release.yml`

- 触发：`v*` tag（仅 0.x，禁止 1.0.0 除非人工批准）。
- 检查版本一致：`frontend/package.json`、`custom_components/ha_digital_twin/manifest.json`、`CHANGELOG.md`。
- 构建前端（输出到 `custom_components/ha_digital_twin/frontend/`）→ 生成 Release zip（`custom_components/ha_digital_twin/`）→ 生成 Release notes（取自 CHANGELOG）。
- 不自动修改版本号；版本号由开发者在 PR 中手动 bump，经 review 后打 tag。

### 7.3 依赖与安全

- Dependabot/Renovate：仅自动 PR，不自动合并；CI 必须通过后人工合并。
- `pnpm audit` / `pip-audit` 每周运行；HA 升级月度回归。
- 禁止在 CI 日志打印 `SUPERVISOR_TOKEN`/`HASS_TOKEN`。

## 8. 测试环境与真机验证

| 层级 | 工具 | 内容 |
|---|---|---|
| 单元 | Vitest 5.1.2 / pytest | 适配器能力边界、Manifest 校验、迁移、命令防抖、路由/配置流 |
| 组件 | Vitest + Testing Library（如需引入另行评审） | Inspector/Search/Tree 状态与键盘交互 |
| 端到端 | Playwright 1.66.1 | Mock 模式全流程 + 对真实 HA 的冒烟（测试专用账号） |
| 集成 | pytest-homeassistant-custom-component 0.13.375 | 配置流、面板注册、静态资源视图、diagnostics |
| 真机 | HA OS 18.5 / 容器 2026.12.2 | 桌面 Chrome/Safari、Android 平板 Chrome、iPad Safari |
| 性能 | 浏览器 Performance + 帧率探针 | 帧率、首屏、内存增长、draw calls |
| 可访问性 | axe DevTools + 键盘走查 | 对比度、焦点、aria、reduced motion |

真机账号/token 只存本地或 CI secrets，不入库；测试结束后撤销测试 token。

## 9. 开发流程与版本发布

1. 分支：`feature/<roadmap-id>-<slug>`、`fix/<id>`、`docs/<slug>`；一个 PR 只做一个主题。
2. 提交信息：Conventional Commits（`feat(panel): ...`、`fix(integration): ...`），PR 标题作为 squash 合并提交。
3. 版本 bump：0.x 小版本（新功能）或补丁（修复）；`CHANGELOG.md` 记录**对应版本实际完成和验证过的内容**，未验证项不写入“已完成”。
4. 发布前运行全部门禁与真实 HA 冒烟；打 tag `v0.x.y`；生成 Release 和 zip。
5. 文档同步：README 目录结构、技术栈版本、命令、截图路径必须与当前版本一致；废弃临时文件不提交。

## 10. 常见问题

| 现象 | 排查 |
|---|---|
| 侧边栏无“数字孪生” | 集成是否加载；`panel_custom` 是否成功；前端 `dist` 是否存在；浏览器控制台/HA 日志 |
| 面板 404 | 静态路由版本/文件名不匹配；集成版本与构建产物不一致 |
| 实体状态不更新 | WebSocket 是否连接；`subscribeEntities` 是否调用；实体 ID 是否真实存在 |
| GLB 不显示 | 文件路径、Draco/KTX2 解码器加载、WebGL2 支持、控制台 CORS/解码错误 |
| 3D 卡顿 | 降 DPR/关闭 Bloom/减少动态灯；检查 draw calls 与三角面预算 |
| 配置流找不到目录 | 目录需位于 `/config/ha_digital_twin/homes/` 且含 `twin.json`；检查权限 |
| 测试通过但 HA 不加载 | hassfest/manifest 字段、Python 版本、依赖声明；看 HA 日志 |