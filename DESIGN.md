# Open Smart Space 设计规范（DESIGN.md）

> 本文件是 Open Smart Space 全部 Web 界面的**唯一设计契约**。旧文档（`docs/ui-navigation-standard.md`、`docs/ui-responsive-standard.md`）与本文件冲突时以本文件为准；两者保留为细化测量记录，并由本文件统一引用。

## 0. 文档信息

| 字段 | 值 |
|---|---|
| 项目名 | Open Smart Space（开放智能空间平台） |
| 技术栈 | Vue 3.5 + TypeScript + Vite 8 + Element Plus 2.14 + UnoCSS；静态展示页为单文件 HTML |
| 主色 / 品牌色来源 | 产品主色 `#2157ac`（`brand.css` / 品牌白标可覆盖，运行时注入 `--brand-primary`）；展示页强调色统一为 `#2157ac`，暗色区焦点环沿用 `--focus-ring-on-dark:#9bc0ff` |
| 主题 | 浅色（默认）/ 深色；通过 `html.dark` 与 CSS 变量 token 切换，禁止组件内两套硬编码颜色 |
| 规范版本 | v1.1（2027-01-02，随 v1.2.7 收口） |
| 维护人 | Open Smart Space 维护者 |
| 适用范围 | `frontend/admin` 管理后台全部页面与组件、登录页、403/404/500 异常页、H5 落地页、`docs/showcase/index.html` 云端展示页 |
| 关联文档 | `README.md`、`CHANGELOG.md`、`frontend/admin/src/styles/tokens.css`、`frontend/admin/src/styles/palette.ts`、`docs/ui-navigation-standard.md`、`docs/ui-responsive-standard.md`、`docs/ui-audit/v1.2.6-design-standardization.md`、`docs/ui-audit/v1.2.7-design-standardization.md`、`docs/ui-audit/v1.2.7-five-state-matrix.md` |

## 1. 设计原则

1. **清晰优先**：用户一眼知道「这是哪、我在干什么、下一步做什么」；页面标题、返回入口、主操作位置统一。
2. **一致**：同一类对象使用同一 token、组件与文案；禁止同屏出现两种卡片圆角、两种主色或两套状态色。
3. **层级清楚**：一屏只有一个主操作；信息按主次分区，不靠加大字号与堆叠颜色制造层级。
4. **真实**：只展示真实数据与真实状态；加载、空、错误、无权限与正常态同等重要；禁止占位假数据与死按钮。
5. **响应式**：桌面、平板横竖屏、手机竖屏都成立；不把桌面布局简单缩小当成响应式。
6. **克制**：动效服务于理解，装饰服务于层级；遵循 `prefers-reduced-motion`，不引入循环闪烁。

## 2. 设计 Token（单一来源：`frontend/admin/src/styles/tokens.css`）

> 规则：token 分三层——**原始值（primitive）→ 语义（semantic）→ 组件（component）**。新代码只能引用语义层或组件层；**禁止在组件 / 页面里直接写 hex、px 魔法数字、随机圆角**（例外见 §16）。
>
> 历史兼容：`brand.css` 继续提供上游主题与 Element Plus 兼容变量（`--surface-*`、`--text-*`、`--el-*`）；`tokens.css` 的语义层引用它们并自动继承浅 / 深主题与品牌白标。`--symi-*` 曾用名保留为语义别名。
>
> **v1.2.7 颜色收敛（Palette 层）**：全部 `src/**/*.vue` 的裸 hex 已清零（门禁校验 0 命中）。迁移前散落在视图中的 401 个历史颜色值集中登记为 `tokens.css` 的 `--color-palette-<key>`，并由 `src/styles/palette.ts` 的 `PALETTE['<key>']` 提供同一组值（脚本 / Canvas / ECharts 无法解析 `var()` 时使用），两者由 `scripts/check-ui-design.py` 校验一一对应。Palette 仅用于兼容既有页面，新代码继续优先使用语义 token；禁止在 `.vue` 中新增裸 hex。

### 2.1 颜色

| 语义 token | 用途 | 浅色来源 / 值 |
|---|---|---|
| `--color-bg` | 页面底色 | `--surface-page` `#ebedf4` |
| `--color-surface` | 卡片 / 表格 / 弹窗表面 | `--surface-card` `#ffffff` |
| `--color-surface-2` | 表头、次级填充 | `--surface-subtle` `#f7f7fa` |
| `--color-surface-hover` | 行悬停 | `--surface-hover` `#fafafc` |
| `--color-text` | 标题 / 主正文 | `--text-primary` `#17407f` |
| `--color-text-regular` | 常规正文 | `--text-regular` `#4a4a5c` |
| `--color-text-secondary` | 次要文字（对比度 ≥ 4.5:1） | `--text-secondary` `#666a7d` |
| `--color-text-muted` | 占位/弱化文字 | `--text-placeholder` `#a8a8b8` |
| `--color-border` / `--color-border-subtle` / `--color-border-strong` | 卡片/输入框、分隔线、强调描边 | `--border-*` |
| `--color-primary` / `--color-primary-hover` | 主操作填充 / 悬停渐变终点 | `--brand-primary` `#2157ac` / `--brand-primary-end` `#2e6bd6` |
| `--color-primary-foreground` | 主色底上的文字/图标 | `#ffffff` |
| `--color-accent` | 品牌强调（在线/成功语义跟随品牌） | `--brand-accent` `#0fa99a` |
| `--color-success` / `-bg` / `-foreground` | 成功态 | `#18a058` / `--state-success-bg` / `--success-text` |
| `--color-warning` / `-bg` / `-foreground` | 警示态 | `--el-color-warning` / `--state-warning-bg` / `--warning-text` |
| `--color-danger` / `-bg` / `-foreground` | 危险/错误态 | `--el-color-danger` / `--state-danger-bg` / `--danger-text` |
| `--color-info` / `-bg` / `-foreground` | 信息态 | `--el-color-info` / `--state-info-bg` / `--text-secondary` |
| `--color-focus-ring` | 键盘焦点环（≥2px） | 跟随 `--el-color-primary` |

- 状态色不得作为唯一信号，必须同时配合图标或文字。
- 对比度基线：正文 ≥ 4.5:1，大字/图形 ≥ 3:1，焦点环与相邻背景 ≥ 3:1。
- 品牌色只用于主操作、选中态与重点标记，不铺满整页；登录页与展示页的品牌叙事区属于例外皮肤（见 §16）。

### 2.2 字体与字号阶梯

| token | 值 | 用途 |
|---|---|---|
| `--font-sans` | `-apple-system, BlinkMacSystemFont, "PingFang SC", "Hiragino Sans GB", "Microsoft YaHei", "Noto Sans SC", "Segoe UI", sans-serif` | 默认 UI 字体 |
| `--font-mono` | `ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, "Liberation Mono", monospace` | 命令、代码、数字对齐 |
| `--text-xs` / `--text-sm` / `--text-base` / `--text-lg` / `--text-xl` / `--text-2xl` | 12 / 13 / 14 / 16 / 20 / 24 px | 阶梯只增不减 |
| `--leading-tight` / `--leading-normal` | 1.3 / 1.6 | 标题 / 正文 |
| `--font-weight-regular` / `medium` / `semibold` | 400 / 500 / 600 | 不滥用 bold |

- 数字表格与 KPI 使用 `font-variant-numeric: tabular-nums`；中文正文行宽控制在 35–45 个汉字。
- 既有上游页面中 11px 辅助标注属于历史债，新代码最小正文为 `--text-xs`（12px）；不得新增低于 12px 的正文。

### 2.3 间距（4 / 8 栅格）

`--space-1=4, --space-2=8, --space-3=12, --space-4=16, --space-5=20, --space-6=24, --space-8=32, --space-10=40, --space-12=48, --space-16=64`（px）。

- 卡片内边距 16–24；区块间距 ≥ 24；窄屏可下调一档但同页一致。
- 现有页面保留 Element Plus / UnoCSS 的 4px 基准间距，新页面不再引入 5/7/9/11px 等非 4 倍数间距。

### 2.4 圆角、边框、阴影

| token | 值 | 用途 |
|---|---|---|
| `--radius-sm` | 6px | 小控件、标签 |
| `--radius-md` | 8px | 卡片、弹窗、输入框（与 `.el-card` 一致） |
| `--radius-lg` | 12px | 大面板、登录卡（皮肤层） |
| `--radius-full` | 9999px | 胶囊、头像 |
| `--border-width` | 1px | 描边优先于重阴影 |
| `--shadow-1` / `--shadow-2` / `--shadow-3` | 浮层 1 / 弹窗 2 / 最高层 3 | 同一 z 层只用同一档 |

- 卡片统一 8px 圆角 + 1px `--color-border` + `--shadow-1`；历史 `--symi-radius` 已收敛为 `--radius-md`。

### 2.5 动效

- `--duration-fast=120ms`、`--duration-base=200ms`、`--duration-slow=320ms`、`--ease-standard=cubic-bezier(0.2,0,0,1)`。
- 只做 `transform` / `opacity`；进入 ≤320ms，页面入场逐组淡入且总时长 ≤5s；禁止无限循环闪烁（加载指示器除外）。
- 全局 `prefers-reduced-motion: reduce` 将动画/过渡降至 0.01ms，并停止首屏加载旋转、登录页背景漂移与展示页过渡位移。

### 2.6 断点

| 名称 | 宽度 | 典型设备 | 本仓库实现 |
|---|---|---|---|
| xs | < 480 | 手机竖屏 | 单列、抽屉侧栏、底部安全区 |
| sm | 480–767 | 手机横屏 / 小平板竖 | 两列 KPI、筛选折行 |
| md | 768–1023 | 平板竖屏 | 8 列栅格、侧栏抽屉 |
| lg | 1024–1279 | 平板横屏 / 小笔记本 | 侧栏可折叠，表格横滚条常显 |
| xl | 1280–1439 | 桌面 | 12 列栅格 |
| 2xl | ≥ 1440 | 大屏 | 1920 及以下保持 fluid 全宽；≥ 2560 内容区最大宽度 `2080px` 居中（`--layout-content-max-width`） |

### 2.7 层级（z-index）

只登记以下档位：`--z-base=0`、`--z-sticky=10`、`--z-dropdown=20`、`--z-overlay=30`、`--z-modal=40`、`--z-toast=50`、`--z-tooltip=60`。新代码禁止随手写 9999；历史第三方验证码/弹层的高 z-index 见 §16 EX-006。

## 3. 布局与栅格

- **页面骨架**：固定顶栏（50px：折叠/面包屑 + 搜索/消息/助手/账号）＋ 左侧导航（展开 220px / 折叠 64px，<1024px 改抽屉）＋ 主内容区（`--content-padding`，≤1024px 为 12px）＋ 页脚合规条（AGPL-3.0 入口不可隐藏）。
- **容器**：主内容区在 1920 及以下保持 fluid 全宽；≥ 2560 时外层 `.v-app-view__inner` 使用 `max-width: var(--layout-content-max-width)`（`2080px`）并使用 `margin-inline: auto` 在内容区居中，避免宽屏表格与卡片无限拉宽；宽表 / 看板仍在自身容器内横向滚动。两侧最小留白手机 12–16px、平板 20–24px、桌面 20–32px。
- **栅格**：≥1024 用 12 列，768–1023 用 8 列，<768 用 4 列；表单详情页桌面 2 列、≤768px 单列。
- **页面头部**：标题（H1）+ 可选说明 + 右侧唯一主操作；返回入口仅在详情/子页出现，首页不显示返回。
- **卡片**：同一行等高；头（标题 + 操作）/ 体 / 脚三段式；正文超 2–3 行截断并提供完整查看入口。
- **安全区**：移动端底部保留 `env(safe-area-inset-bottom)` 或 16px 内边距，固定底部操作区不遮挡手势条。

## 4. 响应式与设备矩阵

| 检查项 | 要求 | 本仓库现状 |
|---|---|---|
| 必测宽度 | 1440 / 1280 / 1024 / 834 / 768 / 430 / 390 / 360，及手机横屏、平板横竖屏 | 本轮对展示页与后台核心模板页覆盖 1440/1280/1024/834/768/430/390/360；全量路由回归见 `docs/ui-audit` |
| 触控目标 | ≥ 44×44px（含图标按钮），相邻目标间隔 ≥ 8px | 展示页按钮/导航/菜单/灯箱关闭均为 44px；后台 ≤1024px 顶栏操作项统一 44×44（含 FMS 页面）；`/fms` 账套选择器在 ≤1024px 移入页面筛选行并保持 44px 高；Element Plus 小号表格行内操作仍见 EX-004 |
| 表格 | <768 改为卡片列表或横向滚动容器（必须有可见滚动提示），禁止页面级横向溢出 | 列表页表格在容器内横滚，≤1024px 滚动条常显；手机端卡片化改造登记为后续批次 |
| 弹窗 | <640 用底部抽屉/全屏；≥640 居中弹窗；内容超长内部滚动 | 业务弹窗宽度统一 `min(设计宽度, calc(100vw - 24px))`，390 下保留 12px 边距；拖拽/自动高度表单保留既有全屏抽屉 |
| 表单 | <640 单列；标签在输入框上方；主按钮全宽或固定底栏 | 业务新建表单 ≤768px 单列；Element Plus 输入框保留内嵌标签历史样式，新增页面按标签上方执行 |
| 导航 | <1024 侧栏收为抽屉，保留当前页高亮与关闭按钮 | 已实现：768/390 抽屉、选页自动收起、键盘 ARIA |
| 文本 | 允许换行不截断；按钮文案不折行；中英文混排有空格 | 关键按钮 `white-space: nowrap`；长标题 `text-wrap: balance`；表格数字列 tabular-nums |
| 图片/图表 | 最大宽度 100%；图表窄屏降级为可横滑或精简轴标签 | 展示页图片 `max-width:100%`；ECharts 容器显式高度，窄屏保持容器内自适应 |

**页面级硬门槛**：`document.documentElement.scrollWidth ≤ window.innerWidth + 1`；控制台 0 error；关键交互可键盘到达。

## 5. 组件规范

组件优先使用现有 Element Plus（2.14）+ 项目封装（`frontend/admin/src/components`）与展示页原生语义元素；只允许在现有依赖内收敛，不新增第三方 UI/动效库。统一要求：默认 / hover / focus-visible / active / disabled / loading / error（适用时）齐备。

| 组件 | 本仓库规范 | 禁止 |
|---|---|---|
| 按钮 | 主 / 次 / 幽灵 / 危险 4 级；桌面高 36–40px、移动 44px；主按钮一屏一个；加载态禁用防重复提交 | 两个并排主按钮、只有图标无 `aria-label` |
| 输入框 | 标签与 `label for` 关联；错误文字 + 图标 + 说明；高度 36–44px；密码可见性切换 | 只用 placeholder 当标签、仅红框无说明 |
| 表单 | 桌面 2 列 / ≤768 单列；提交时定位首个错误并聚焦；提交中禁用 | 提交中可重复点击、无成功反馈 |
| 表格 | 表头底色 `--color-surface-2`；行操作 ≤3 个，超出收进「更多」；空态 / 加载 / 错误 / 无权限 / 离线超时统一 `TableEmptyState`（表格 `#empty` 插槽已全量覆盖）；容器内横滚 | 横向撑破页面、仅图标操作且无 tooltip/aria-label、表格错误时只显示「暂无数据」 |
| 卡片 | 8px 圆角 + 1px 边框 + `--shadow-1`；同排等高；整卡可点或明确按钮二选一 | 卡片内再套可点整卡、圆角/阴影不一致 |
| 弹窗 / 抽屉 | 标题、关闭、遮罩可关、Esc 可关、焦点陷阱、关闭后焦点回到触发点、内部滚动 | 遮罩点不动、滚动穿透、嵌套弹窗 |
| Tabs / 分段 | 当前态下划线/底色 + 加粗；支持方向键/Home/End；展示页 Tab 与面板 `aria-controls/labelledby` 关联 | 仅靠颜色区分 |
| Toast / 提示 | 成功 2s、错误可关；相同消息合并；位置固定不遮主操作；动态消息 `aria-live` | 用 toast 承载长文本 |
| 标签 / 徽标 | 语义色 + 文字；同一状态同色（走 `--color-*` token） | 同一含义跨页异色 |
| 分页 | 当前页、总数、每页条数、跳页；移动端简化 | 只有上一页/下一页无总数 |
| 导航 / 面包屑 | 当前页高亮 `aria-current="page"`；层级可回溯；返回位置统一 | 无高亮、返回按钮每页不同位置 |
| 空状态 | 图标 / 插画 + 一句原因说明 + 一个下一步动作；`TableEmptyState` 默认插槽可保留业务化空态文案，错误 / 无权限 / 离线态优先覆盖 | 只写「暂无数据」且无行动入口 |
| 全局反馈 | `NetworkStatusBar` 顶部 sticky 状态条覆盖离线 / 超时 / 错误 / 权限；`RouteErrorBoundary` 捕获渲染异常并给重新加载 / 返回首页；`uiFeedback` 保存最近错误并按失败请求 URL 精确清除 | 页面一片空白、错误只弹 toast 后无重试、其他 GET 成功冲掉错误态 |
| 加载态 | 首屏骨架与真实结构一致；局部按钮 loading；加载超过 10s 给「仍在加载」提示 | 全屏转圈无文字、无加载反馈 |
| 错误态 | 发生了什么 + 原因 + 下一步（重试/返回）+ 可折叠错误码 | 只显示「系统异常」无操作 |
| 图表 | 标题 + 单位 + 图例；空数据有说明；颜色跟随语义 token | 3D 饼图、无单位无图例 |
| 上传 / 头像 | 固定尺寸档（xs/sm/md/lg）；无图统一占位；禁止裂图 | 各页尺寸随意 |

## 6. 页面模板

| 模板 | 必备元素 | 代表页面 |
|---|---|---|
| 首页 / 看板 | 顶栏；唯一定义「今日重点」的主区；KPI 卡等高；卡片有标题 + 入口 + 空/加载态；无重复入口 | `/index` 经营工作台 |
| 列表页 | 页头标题 + 主操作；筛选区（窄屏折行/抽屉）；表格/卡片；分页；空态 | `/customer/customer`、`/fms/receivable`、`/project/change-order` |
| 详情页 / 抽屉 | 返回/面包屑 + 标题 + 状态标签 + 主操作；关键信息 ≤3 列；关联 Tabs | 项目总览抽屉、售后详情 |
| 表单页 / 弹窗 | 分组标题；必填/选填；失焦 + 提交校验；取消/提交底部固定；离开拦截（有改动时） | 新建应收节点、新建变更单 |
| 设置页 | 分组导航；每项说明 + 当前值 + 修改入口；危险操作二次确认 | `/platform`、`/agent`、设置抽屉 |
| 登录 / 授权 | 品牌区 + 表单区 + 错误提示 + 加载态 + 密码可见性切换；移动端自适应 | `/login` |
| 异常页 | 403/404/500 统一插画 + 一句话 + 返回首页/重试 | `/403`、`/404`、`/500` |
| 营销展示页 | 语义化 `header/main/section/footer`、跳转主内容链接、Tab/灯箱键盘可操作、数据口径与 VERSION 一致 | `docs/showcase/index.html` |

## 7. 状态与数据（每个数据视图的五态）

| 状态 | 要求 |
|---|---|
| 加载中 | 首屏用与真实结构一致的骨架；分页/局部用行内 loading；超过 10s 给「仍在加载」文案 |
| 空 | 图标 + 原因（真没数据 / 筛选后为空区分）+ 主行动（新建/去设置） |
| 错误 | 可理解原因 + 重试按钮 + 可折叠错误码；不把堆栈暴露给用户 |
| 无权限 | 明确无权限 + 联系管理员/申请入口；不隐藏成空白 |
| 离线 / 超时 | 保留已加载内容 + 顶部提示 + 重试；请求失败不覆盖旧数据 |

- **v1.2.7 五态实现契约**：
  - 请求层：`src/config/axios/service.ts` 对 GET 失败、HTTP 403 / 5xx、业务码 403 / 500 / 901、`timeout` 与离线 `Network Error` 调用 `reportUiError(type, message, url)`；GET 成功仅当 `url` 与当前失败请求一致时 `clearUiError(url)`，并行请求中其他 GET 成功不会冲掉错误态；路由切换与「重新加载」清除旧错误。
  - 表格层：仓库全部 212 个 `<el-table>`（180 个 `.vue` 文件、215 个 `#empty` 插槽）已注入 `TableEmptyState`；12 个既有业务化空态以默认插槽包裹，正常空态保留原业务文案，错误 / 无权限 / 离线超时时由五态组件覆盖显示。
  - 页面层：`AppView` 统一挂载 `NetworkStatusBar`、`RouteErrorBoundary`，并为 `v-loading` 追加「正在加载，请稍候…」文字；非表格页面沿用业务自定义 `el-empty` / 条件空态，由全局错误条与错误边界兜底。
  - 无权限：`permission.ts` 对已注册模块一级路径（`/customer`、`/product`、`/plan`、`/contract`、`/project`、`/purchase`、`/stock`、`/iot`、`/aftersale`、`/fms`、`/stats`、`/kb`、`/agent`、`/org`、`/platform`、`/system`、`/infra`、`/edu`、`/bpm`、`/screen`）未匹配到路由时重定向 `/403?from=<path>`；`403` 页提供返回首页与管理员联系说明。
  - 全量路由矩阵（156 个菜单叶子路由：119 个表格路由 + 37 个非表格路由）见 `docs/ui-audit/v1.2.7-five-state-matrix.md`。
- 所有按钮必须有响应（跳转/状态变化/toast/打开弹窗），禁止死按钮。
- 数字、时间、金额、单位格式统一：日期 `YYYY-MM-DD HH:mm`，金额带千分位与币种，数量带单位；相对时间悬停显示绝对时间。
- 禁止写死示例数据上线；空态/错误文案不得伪造业务数据。

## 8. 文案与术语

- 按钮用「动词 + 名词」：`保存更改`、`新建报价单`、`复制命令`；避免孤立的「确定/提交」。
- 错误提示三段式：**发生了什么 → 为什么 → 怎么办**。
- 空状态：一句话说明 + 一个下一步；不用卖萌语气、不暴露内部路径/接口。
- 同一概念全站一个词：客户、接待、需求确认单、方案、报价、合同、项目、变更单、应收台账、售后工单、设备、3D 空间包、知识库、MCP 工具、Agent。
- 日期时间统一 `YYYY-MM-DD HH:mm`（Asia/Shanghai，跨时区需标注）；省略号用 `…`；中英文与数字之间留空格（品牌名/型号除外）。
- 对外展示页禁止绝对化、夸大或保证效果类表述；版本号、表数量、MCP 工具数必须与仓库实际一致。

## 9. 可访问性（基线 WCAG 2.2 AA）

- **对比度**：正文 ≥4.5:1，大文本/图标 ≥3:1；`--color-text-secondary` 在 `#ebedf4` 上约 4.55:1；顶栏白字在 `#17407f` 上 >8:1。
- **键盘可达**：所有交互元素可 Tab 到达；`:focus-visible` 2px 外描边（普通页面用 `--color-focus-ring`，深色顶栏/营销区用浅色焦点环）；弹窗焦点陷阱、Esc 关闭、关闭后焦点还原触发元素。
- **语义 HTML**：`button` 不写成可点 `div`（历史上游代码逐步收敛）；表单 `label` 关联 `input`；表格使用 `th scope`；图片有 `alt`（装饰图 `alt=""`）；展示页跳转链接、`main/section/footer` 语义标签齐备。
- **多通道**：不只用颜色表达状态；动态消息（复制成功、加载中）使用 `aria-live="polite"`；图标按钮必须有 `aria-label`。
- **缩放**：200% 缩放不丢失内容；320px 宽度仍可操作；`prefers-reduced-motion` 全站生效。
- **弹窗 / 菜单**：`role="dialog"` `aria-modal="true"` `aria-labelledby`；移动导航 `aria-expanded/aria-controls`，点击外部/Esc 关闭并归还焦点。

## 10. 动效

- 仅使用现有 CSS 过渡 / Keyframes，不引入新的重型动效库。
- 只动 `transform` / `opacity`；时长 ≤320ms（加载指示器等持续动画除外）；页面入场逐组淡入、总时长 ≤5s。
- 页面切换统一一种转场；弹窗/抽屉统一一种出入场；登录页背景漂移与扫描线属于静态氛围，`prefers-reduced-motion` 下全部停止。
- 禁止：视差大图、滚动劫持、自动轮播（除非可暂停）、循环闪烁/抖动。

## 11. 主题

- 主题列表：浅色（默认）、深色；通过 `html.dark` 类与 CSS 变量 token 切换，禁止每个组件单独维护两套颜色或 `data-style` 假切换。
- 两套主题质量对等：深色背景用层级灰（`#0a0a0a` / `#141414` / `#1d1e1f`）而非简单反色；阴影减弱；图表/3D 单独适配。
- 品牌白标：主色、Logo、标题由品牌配置经 `--brand-primary-base` 注入，派生色由 `color-mix` 计算；禁止前端硬编码品牌字面量（登录页兜底色除外，必须可由变量覆盖）。
- 深色模式切换后，页面背景、卡片、侧栏、表格、弹窗与 Element Plus 变量必须同时生效；验收以真实 Chrome 切换 `html.dark` 实测为准。

## 12. 图标与图片

- 图标族：Element Plus Icons + Iconify 本地集合（`@iconify-json/ep`、`@iconify-json/mdi` 等，离线注册），统一 16/18/20/24px 档位与线宽；装饰性 SVG `aria-hidden="true"`。
- 图片给出宽高比与 `object-fit` 规则；列表缩略图统一比例；上传前压缩/转 WebP；展示页实拍图统一 WebP + 显式 `width/height`。
- 无图统一占位；禁止裂图；截图必须来自真实本地演示环境，禁止用设计稿冒充实拍。
- 图表颜色跟随语义 token，不用随机色板。

## 13. 工程质量

- 控制台 0 error、0 未处理 Promise 拒绝；路由切换无 warning（错误上报除外）。
- 禁止内联 `style` 写颜色/间距（动态计算的值、3D/画布/配色器与实际数据除外，登记 EX-005）。
- 新页面 / 组件需有基础交互验证或视觉快照；CI 增加 `scripts/check-ui-design.py` 设计契约门禁（检查 `DESIGN.md`、`tokens.css`、palette 与 tokens 同源、`.vue` 零裸 hex、全部 `el-table` 五态插槽、FMS 响应式 / 2080px 最大宽契约、五态组件与矩阵文档、版本一致性与展示页无障碍 / 主色基础项）。
- 字体、图标按需加载；首屏只加载当前路由与必要 chunk；不引入重复 UI 库/时间库/状态库；新增依赖须登记审批。
- 禁止只写文档不改代码；禁止仅用 CSS 覆盖掩盖结构问题（如可点 `div`、错误层级）。

## 14. 审查与验收

**视口矩阵**（每页 × 每宽度都要过；本轮核心模板页实测结果见 `docs/ui-audit/v1.2.7-design-standardization.md`，上一轮记录见 `docs/ui-audit/v1.2.6-design-standardization.md`）：

| 页面 \ 宽度 | 1440 | 1280 | 1024 | 834 | 768 | 430 | 390 | 360 | 横屏 | 结论 |
|---|---|---|---|---|---|---|---|---|---|---|
| 云端展示页 | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | 见 v1.2.7 验收报告 |
| 登录页 | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | 见 v1.2.7 验收报告 |
| 工作台 `/index` | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | 见验收报告 |
| 列表页（客户 / 应收 / 变更单） | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | 见验收报告 |
| 弹窗 / 表单（新建应收 / 变更单） | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | ☑ | 见验收报告 |
| 异常页 403/404/500 | ☑ | ☑ | ☑ | — | — | — | — | — | — | 见验收报告 |

**问题分级**：P0（功能不可用/数据错误/严重溢出或遮挡）当天修；P1（不一致/状态缺失/移动端不可用）本批修；P2（打磨）排期。

**验收证据**：真实 Chrome（系统 Chrome）走查；每项问题提供「问题—改前—改后」对照或复现步骤；禁止用静态截图拼凑冒充实测；每个断点记录 `scrollWidth/innerWidth`、控制台错误数与关键元素尺寸。

## 15. 交付与文档

每次改造必须同步：`DESIGN.md`（契约变更）、`README.md`（对外说明与版本）、`CHANGELOG.md`（版本与影响范围）、`docs/`（细化标准、验收记录、截图索引）。

- 清理临时截图、测试产物与无效文件；截图统一放 `docs/images/` 或 `docs/showcase/assets/`，不在仓库根目录散落。
- 对外项目注意脱敏：不得出现真实客户、伙伴名称、手机号、邮箱、内部路径、服务器地址、账号密码、密钥；演示数据只用中性或「大锅小区 / 大锅样板间 / 演示·大锅样板间」。
- 公开仓库只维护 `main` 一个分支；提交信息写清「规范条款 + 页面清单」；发布时 GitHub 仓库、tag、Release、云端展示页与 README 版本必须一致。
- 发布前执行：内容门禁、发布隐私门禁、许可证头门禁、设计契约门禁、前端构建、真实 Chrome 验收与云端校验和核对。

## 16. 例外登记

| 编号 | 条款 | 例外内容 | 原因 | 负责人 | 截止日期 | 状态 |
|---|---|---|---|---|---|---|
| EX-001 | §2 | `brand.css` 仍保留上游与 Element Plus 兼容的主题变量定义（`--surface-*`、`--text-*`、`--el-*`），尚未全部迁入 `tokens.css`；历史视图颜色已全部迁移为 palette token，但 palette（401 项）属于兼容层，尚未逐页语义化 | 兼容上游 yudao-ui-admin-vue3 升级与 Element Plus 主题映射；v1.2.7 已清零 `.vue` 裸 hex 并由门禁锁定，新代码只允许语义 token；palette 逐页语义化按批次推进 | Open Smart Space 维护者 | 2027-06-30 | 部分解决（视图裸色值清零，brand.css 兼容变量保留） |
| EX-002 | §2 | `docs/showcase/index.html` 为独立单文件静态页，使用页内 `:root` token 镜像（不加载后台 CSS） | 云端展示页需要单文件可独立部署、无后台构建依赖；v1.2.7 强调色已统一 `#2157ac`、暗色区焦点环 `#9bc0ff`，修改需同步 DESIGN.md | Open Smart Space 维护者 | 2027-06-30 | 保留（已对齐品牌主色） |
| EX-003 | §3 | 历史 2560 超宽屏 fluid 全宽策略已收敛为 `max-width: 2080px` 居中（1920 及以下保持 fluid） | v1.2.7 新增 `--layout-content-max-width: 2080px` 与 `.v-app-view__inner`，真实 Chrome 2560 实测内容宽 2080px 居中 | Open Smart Space 维护者 | 已解决 | 已解决（v1.2.7） |
| EX-004 | §4 §5 | Element Plus 默认 `small` 尺寸的表格行内操作/标签按钮约 24–32px，低于 44px 触控目标 | 高密度企业数据表需要保持单屏行数与列宽；v1.2.7 已解决 `/fms` 例外：≤1024px 顶栏全部操作项 44×44、账套选择器移入页面筛选行（44px 高），非财务页 ≤1024 顶栏、弹窗/抽屉页脚与表单控件、展示页交互均实测 44px；表格行内操作下一批收进「更多」并提供 44px 触控面板 | Open Smart Space 维护者 | 2027-03-31 | 部分解决（FMS 与顶栏已解决，表格行内操作待迁移） |
| EX-005 | §13 | 3D 画布、方案设计器、图纸渲染、配色器/品牌预览的渲染输出色值保留为 `PALETTE` / `--color-palette-*` 命名 token | 这些色值是渲染输出、用户可配置数据或图纸协议的一部分，不是 UI 语义主题；v1.2.7 已全部从 `.vue` 字面量收敛到 palette.ts 与 tokens.css 同源，禁止继续新增裸 hex | Open Smart Space 维护者 | 长期 | 保留（命名 Palette Token） |
| EX-006 | §2.7 | 第三方验证码组件 `components/Verifition/src/Verify.vue` 与历史弹层使用 `z-index: 3000/5000/800` | 沿用上游组件内部层级，改动需同步验证码交互与弹窗层级回归；已限制在组件内 | Open Smart Space 维护者 | 2027-06-30 | 保留 |
| EX-007 | §7 | 上游系统/基础设施模块与全部表格页五态已覆盖：212 个 `<el-table>` 注入 `TableEmptyState`，156 个菜单路由逐条纳入矩阵，非表格页由全局 `NetworkStatusBar` + `RouteErrorBoundary` 兜底 | v1.2.7 已全量落地并由 `scripts/check-ui-design.py` 门禁与 `docs/ui-audit/v1.2.7-five-state-matrix.md` 固化 | Open Smart Space 维护者 | 已解决 | 已解决（v1.2.7） |

## 17. 变更记录

| 版本 | 日期 | 变更摘要 | 影响页面 | 负责人 |
|---|---|---|---|---|
| v1.0 | 2027-01-02 | 首版设计契约；建立 `tokens.css` 语义 token 层；收敛 `--symi-*` 圆角/表面到品牌体系；修复后台 `lang`/首屏加载无障碍与 reduced-motion；展示页修正 244 张表口径并补齐触控/焦点/菜单/复制反馈无障碍；新增设计契约门禁 | 全部管理后台、登录页、展示页 | Open Smart Space 维护者 |
| v1.1 | 2027-01-02 | 随 v1.2.7 收口：401 个历史色值迁入 palette.ts + tokens.css 同源且 `.vue` 零裸 hex；FMS ≤1024px 账套选择器移入筛选行、顶栏操作项统一 44×44；2560 超宽屏内容最大 2080px 居中；展示页强调色统一 `#2157ac`；新增 `TableEmptyState` / `NetworkStatusBar` / `RouteErrorBoundary` / `uiFeedback` 五态基础设施并覆盖 212 个表格与 156 个菜单路由；扩展设计门禁 | 全部管理后台、FMS、展示页 | Open Smart Space 维护者 |

## 附录 A　术语表

| 术语 | 含义 |
|---|---|
| 客户 | 线索/成交客户档案（`crm_customer`） |
| 接待 | 门店到店/线上接待记录及转写、需求确认单 |
| 需求确认单 | 接待后确认的客户需求，可生成方案草稿 |
| 方案 / 报价 | 户型设计与产品清单、价格（`plan_*`） |
| 变更单 | 项目执行中的增减项、换品牌等变更及客户确认 |
| 应收台账 | 定金/进度款/尾款等应收节点、收款登记与账龄 |
| 售后工单 | 项目转售后或内部创建的维修/服务工单，含设备/SN/保修 |
| 3D 空间包 | Home Package 1.0 空间资产包（manifest + assets + 校验和） |
| MCP 工具 | Agent 通过 MCP 协议调用的平台能力（当前 61 个） |
