# Changelog

本项目遵循 [语义化版本](https://semver.org/lang/zh-CN/)。

## 1.2.7 (2027-01-02)

Web 界面规范化收口与全量五态覆盖。完成 v1.2.6 审查报告遗留的 5 项：全部 `.vue` 裸 hex 清零并建立 401 项 palette 同源 Token；`/fms` ≤1024px 账套选择器移入筛选行、顶栏操作项统一 44×44；≥2560 内容最大 2080px 居中；云端展示页强调色统一品牌主色 `#2157ac`；新增 `TableEmptyState` / `NetworkStatusBar` / `RouteErrorBoundary` / `uiFeedback` 五态基础设施，212 个 `<el-table>` 全量注入空插槽、156 个菜单路由逐条纳入覆盖矩阵。`DESIGN.md` 升级 v1.1，`scripts/check-ui-design.py` 扩展门禁并接入 CI。无新表、无新迁移、无新增依赖，全库仍 244 张表、MCP 工具 61 个。

### 新增 / 优化
- **颜色单一来源**：新增 `frontend/admin/src/styles/palette.ts` 与 `tokens.css --color-palette-*`（401 项一一对应、门禁校验），迁移 247 个 `.vue` 中 2110 处裸 hex；`main.ts` 注册 `$palette` 全局属性，`types/palette.d.ts` 提供模板类型；`src/**/*.vue` 裸 hex 计数 0。
- **FMS 移动端**：新增 `useMediaQuery`；`ToolHeader.vue` 在 ≤1024px 不再挂载 FMS 账套选择器，顶栏全部操作项 44×44；`FmsAccountSetSwitch.vue` 增加 `variant: 'header' | 'filter'`，`AppView.vue` 在 FMS 路由窄屏时渲染「当前账套 + 会计期间」筛选行（下拉 44px）；桌面 >1024px 仍在顶栏显示。
- **超宽屏最大宽**：`tokens.css` 新增 `--layout-content-max-width: 2080px`；`AppView.vue` 增加 `.v-app-view__inner`，≥2560 内容最大 2080px 居中，1920 及以下保持流体全宽。
- **展示页主色统一**：`docs/showcase/index.html` 升 v1.2.7，强调色 `#2f5bea` → 品牌主色 `#2157ac`（按钮渐变 `#2b63b8 → #2157ac`、图标 / 阴影 / 选中态同步），暗色区焦点环保留 `#9bc0ff`；移动端卡片与页脚同步 44px / FMS 筛选行 / 五态描述与版本号。
- **五态基础设施**：新增 `utils/uiFeedback.ts`（最近错误状态、按失败请求 URL 精确清除、`app:refresh-view` 事件）、`AppFeedback/NetworkStatusBar.vue`（离线 / 超时 / 无权限 / 错误 sticky 状态条，保留已加载内容并提供重新加载）、`AppFeedback/RouteErrorBoundary.vue`（渲染异常面板 + 重新加载 / 返回首页）、`TableEmptyState/index.vue`（全局注册，图标 + 原因 + 行动按钮，默认插槽保留业务化空态且错误态优先覆盖）。
- **请求与权限联动**：`config/axios/service.ts` 上报 GET 失败 / 业务码 500·901 / HTTP 5xx / 业务与 HTTP 403 / timeout / 离线 Network Error，成功 GET 仅在 URL 匹配失败请求时清除错误；`permission.ts` 对已注册模块一级路径未授权访问重定向 `/403?from=<path>`；`AppView.vue` 挂载全局状态条 / 错误边界 / `v-loading` 文案并监听刷新事件重挂载当前页；中英文 403 文案补充管理员开通权限说明。
- **全量表格与路由**：212 个 `<el-table>`（180 个 `.vue` 文件）全部注入 `<template #empty><TableEmptyState /></template>`，既有业务空态以默认插槽包裹；`components/Table/src/Table.vue` 与方案卡片 / 配材空态、聊天空态同步接入；输出 `docs/ui-audit/v1.2.7-five-state-matrix.md`（156 个菜单叶子路由 = 119 表格 + 37 非表格，逐条说明覆盖）。
- **文档与门禁**：`DESIGN.md` v1.1 更新 Token Palette 规则、2560 最大宽、FMS 筛选行、五态契约与例外表（EX-003 / EX-007 解决、EX-004 收窄、EX-001 / EX-005 收敛为 palette 命名 Token）；同步 README、CHANGELOG、AGENTS、`docs/modules.md`、`docs/ui-navigation-standard.md`、`docs/ui-responsive-standard.md`、`docs/content-audit.md` 与 `docs/ui-audit/v1.2.7-design-standardization.md`；版本统一升至 **1.2.7**（`VERSION`、7 个前端 `package.json`、`backend/pom.xml`、`yudao-dependencies/pom.xml`、`application.yaml`、`AgentMcpService`、`docs/agent-mcp.md`、`docs/3d-space-package.md`、展示页）；`scripts/check-ui-design.py` 扩展 palette 同源、零裸 hex、全量表格五态、五态组件、FMS 响应式、2080 最大宽、403 重定向、五态矩阵、版本一致性与展示页主色校验。

### 验证
- **构建与本地栈**：`pnpm --dir frontend/admin build:prod` 成功；`mvn -o -B -DskipTests install` 24 模块 `BUILD SUCCESS`（JDK 25）；`bash deploy/local/verify.sh` 通过（四容器 healthy、244 张表、schema 0 diff、登录 / 品牌 / 内容门禁全 PASS）。
- **系统 Chrome 全路由冒烟**（Playwright 1.65，`channel: chrome`，1440×900）：156 个菜单叶子路由中 145 个直接可达页面均 0 控制台错误 / 0 页面异常 / 0 HTTP 5xx / 0 横向溢出；`/stats/workbench` 按设计重定向 `/index`；10 个继续教育模块路由因板块关闭重定向 `/403`（权限守卫符合预期）。
- **系统 Chrome 多视口与五态**：展示页 × 9 视口（1440/1280/1024/834/768/430/390/360 + 844×390 横屏）溢出 0、错误 0，菜单 Esc 归还焦点、灯箱焦点圈闭/Esc、Tab 方向键切换通过；展示页 `--blue=#2157ac`、暗色焦点环 `#9bc0ff`、按钮渐变 `#2b63b8 → #2157ac`；登录页与后台核心页 1440/1024/390 无溢出；`/fms` 390px 筛选行 366×44、下拉 306×44、顶栏 5 个可见操作项 44×44，1440px 顶栏保留选择器且无筛选行；2560px 内容最大 2080px 居中、1440px 流体。
- **五态功能验证**：拦截列表接口 500 → 顶部错误条 + `TableEmptyState--error`，点击重新加载后恢复；业务码 403 → `forbidden` 状态条 + `TableEmptyState--forbidden`（返回首页 / 重新加载）；延迟 32s 触发超时 → 「数据请求超时」+ `TableEmptyState--timeout`；浏览器离线 → 断网条，恢复在线后自动清除；无权限账号访问 `/customer/channel` → `/403?from=/customer/channel`；未知模块路径保持 404。
- **门禁**：`python3 scripts/check-ui-design.py --verbose` **56/56 PASS**；内容门禁、发布隐私门禁、许可证头门禁 0 命中（最终结果见发布前门禁记录）；`git diff --check` 0 问题。详细改前改后对照见 `docs/ui-audit/v1.2.7-design-standardization.md`。

## 1.2.6 (2027-01-02)

Web 界面设计规范落地与展示页规范化。新增根目录 `DESIGN.md` 作为唯一设计契约，将视觉 Token 单一来源收敛为 `frontend/admin/src/styles/tokens.css` 并补齐语义层；修复历史暖米色表面 / 14px 圆角与全站品牌体系不一致、后台首屏语言与加载态无障碍、异常页文案与语义、展示页数据表口径过期（241 → 244）及触控 / 焦点 / 菜单 / 复制反馈等无障碍细节；新增 `scripts/check-ui-design.py` 设计契约门禁接入 CI。无新表、无新迁移、无新增依赖，全库仍 244 张表、MCP 工具 61 个。

### 新增 / 优化
- **设计契约（DESIGN.md v1.0）**：覆盖项目信息、设计原则、Token 三层（primitive → semantic → component）、颜色 / 字体 / 间距 / 圆角 / 阴影 / 动效 / 断点 / z-index、布局栅格、响应式设备矩阵、组件状态规范、页面模板、数据五态、文案术语、WCAG 2.2 AA 可访问性、主题、图标图片、工程质量、验收矩阵、交付文档、7 条例外登记与变更记录；声明 `tokens.css` 为 Token 单一来源，与 `docs/ui-navigation-standard.md`、`docs/ui-responsive-standard.md` 形成「契约 + 细化测量」两层。
- **Token 单一来源**：`frontend/admin/src/styles/symi-tokens.css` 更名为 `tokens.css`，新增 `--color-*`、`--text-*`、`--font-*`、`--space-*`、`--radius-*`、`--shadow-*`、`--duration-*`、`--ease-*`、`--z-*`、`--layout-*` 语义 token；浅色 / 深色与品牌白标通过 `var(--brand-primary)` / `var(--surface-*)` 等自动继承；保留 `--symi-*` 为语义别名，旧暖米色 `#f5f2ec/#fffdf9` 与 14px 卡片圆角收敛到全站冷灰白表面与 8px 圆角；全局 `:focus-visible` 改为 `var(--color-focus-ring)`。
- **后台首屏与异常页**：`frontend/admin/index.html` 改为 `lang="zh-CN"`、`color-scheme`、`theme-color #2157ac`、`viewport-fit=cover`；首屏加载态改用品牌 token 兜底色、`role="status"`/`aria-live="polite"` 与「正在加载页面…」文字、`prefers-reduced-motion` 停止旋转、`alt=""` 装饰 Logo 与 `noscript` 提示；品牌配置加载后同步 `meta[name=theme-color]`。403/404/500 异常页使用 `main` + `role="alert"` + 语义 `h1`，中英文文案补「发生了什么 / 怎么办」指引。
- **云端展示页**：`docs/showcase/index.html` 升 v1.2.6，指标与启动清单数据表口径 241 → 244；根 `:root` 补 `--touch-min:44px`、`--focus-ring` 与深色区焦点环覆盖；菜单按钮 / 按钮 / 复制按钮 / 灯箱关闭等触控目标达到 44px；新增 `.sr-only` 与复制成功 `aria-live` 状态；移动导航支持点击外部 / 失焦 / 视口变宽自动收起并在 Esc 关闭时归还焦点；灯箱补 `aria-describedby`、Tab 面板补 `tabindex=0` 与 `aria-orientation="vertical"`；页脚新增设计规范入口。
- **门禁与文档**：新增 `scripts/check-ui-design.py`（校验 DESIGN.md 必备章节、tokens.css 必有 token、旧 token 文件已移除、VERSION/README/CHANGELOG/展示页版本一致、后台首屏无障碍与展示页 244 表口径）并接入 `.github/workflows/ci.yml`；版本统一升至 **1.2.6**（`VERSION`、7 个前端 `package.json`、`backend/pom.xml`、`yudao-dependencies/pom.xml` revision、`application.yaml`、`AgentMcpService` 默认值、`docs/agent-mcp.md`、`docs/3d-space-package.md`、`docs/showcase/index.html`）；同步 README、AGENTS、`docs/modules.md`、`docs/content-audit.md`、`docs/ui-navigation-standard.md`、`docs/ui-responsive-standard.md` 与新增 `docs/ui-audit/v1.2.6-design-standardization.md`。

- **响应式与触控收口**：`ToolHeader.vue` 仅在 `/fms` 路由渲染财务账套选择器（修复非 FMS 页空占位 140px 挤压顶栏），≤1024px 非 FMS 页 5 个顶栏操作项统一 44×44；`Login.vue` ≤1024px 登录按钮/输入框 44px 且 9 处 9–11.5px 小字号统一为 12px；`a11y-print.scss` 补 ≤1024px 弹窗/抽屉页脚按钮、输入框/选择器、关闭按钮 44px；无新增依赖、无业务逻辑变更。

### 验证
- **构建**：`pnpm --dir frontend/admin build:prod` 成功（Vite 8，10s 级）；`mvn -o -B -DskipTests install` 24 模块 `BUILD SUCCESS`（JDK 25）。
- **本地栈**：`bash deploy/local/up.sh` 四容器 healthy；DB schema 扫描 148 个 DO / 244 张表 / 忽略表 0，PASS。
- **系统 Chrome 自动化走查**（Playwright 1.65，`channel: chrome`）：展示页 × 9 视口（1440/1280/1024/834/768/430/390/360 + 844×390 横屏）溢出 0、错误 0，菜单 Esc 归还焦点、灯箱焦点圈闭/Esc、Tab 方向键、复制 `aria-live`、触控 44px 全通过；登录页 × 9 视口溢出 0、错误 0，≥1024 控件 40px、≤1024 控件 44px、最小字号 12px；后台 `/index`、`/customer/customer`、`/fms/receivable`、`/project/change-order` × 9 视口 36 次 + 403/404/500 × 3 视口 9 次共 45 次加载 HTTP 200、`scrollWidth-innerWidth=0`、控制台/页面错误 0；390 新建应收弹窗宽 366 居中（左右 12px）、关闭 48px、取消/保存与输入 44px。
- **Token / 深色主题**：实测 `--color-primary #2157AC`、`--color-bg #ebedf4`、`--symi-surface #fff`、`--symi-radius 8px`；`html.dark` 下 `--color-surface #141414`、`--color-text #e5eaf3`。
- **门禁**：`python3 scripts/check-ui-design.py --verbose` 35/35 PASS；内容门禁、发布隐私门禁、许可证头门禁 0 命中（最终结果见发布前门禁记录）；`git diff --check` 0 问题。详细问题清单与改前改后对照见 `docs/ui-audit/v1.2.6-design-standardization.md`。

## 1.2.5 (2026-12-31)

伙伴业务需求通用化补齐与宽屏响应式收口。伙伴原始需求材料（2 份正式采集包 + 1 份未成包转录）始终保存在仓库外独立私有目录，未复制/未提交原始问卷、报价 CSV、联系人、电话或门店身份信息；在仓库外完成 53 条需求与「板块 / 路由 / API / 表」逐条匹配（基线：已实现 4、部分实现 33、缺失 13、定制 3），以通用化、脱敏方式补齐 P0 缺口：客户跟进记录与超期提醒、丢单原因结构化、应收台账与账龄、项目变更单与客户确认、方案另存为新方案、售后设备/保修/二次上门；修复环形图容器 0 高不绘制与窄屏表格滚动条可见性；新增宽屏/响应式量化标准与伙伴需求矩阵文档。新增幂等迁移 `1.2.5.sql`（新表 3 张，全库 241 → **244** 张表），无新增依赖，MCP 工具仍 61 个。

### 新增 / 补齐
- **客户跟进记录与超期提醒（C02/C03/C06）**：新增 `crm_follow_record` 表与 `CustomerFollowRecordDO/Mapper/Service/Controller`：`GET /saas/customer/follow/list?customerId=`、`POST /saas/customer/follow/create`、`DELETE /saas/customer/follow/delete?id=`、`GET /saas/customer/follow/overdue?limit=`；新增跟进时回填 `crm_customer.last_follow_time/next_follow_time`，归属跟随客户部门并走数据范围校验；超期未跟进客户并入既有 `SaasReminderServiceImpl` 提醒扫描（try/catch 隔离不影响既有提醒）。前端客户列表新增「跟进」抽屉（时间线 + 新增 + 删除）、「超期跟进」角标与弹窗、下次跟进超期红色标记。
- **丢单原因结构化（C04）**：`crm_customer` 增 `lost_reason / lost_note / lost_time`，新增 `POST /saas/customer/lose`、`GET /saas/customer/lose/stat`；流失客户从 `status=4` 重新激活时清空丢单字段；前端新增「流失」弹窗、「丢单分析」占比弹窗、列表「丢单原因」列与客户表单丢单字段。
- **应收台账与账龄（C24/X5）**：新增 `fin_receivable_plan` 表与 `/saas/finance/receivable/page|summary|get|create|update|receive|cancel|delete`：节点阶段（定金/进度款/尾款/其他）、状态机（1 待收 / 2 部分收款 / 3 已收清 / 4 已取消）、收款登记（超额拒绝、累加已收、自动流转状态）、账龄 5 桶（未到期 / 1–30 / 31–60 / 61–90 / 90 天以上）与汇总；前端新增 `/fms/receivable` 页面（概览卡、账龄桶、筛选、列表、新建/编辑、收款登记、作废/删除）。
- **项目变更单（C10/C16/S2/X9）**：新增 `prj_change_order` 表与 `/saas/project/change-order/page|get|create|update|submit|confirm|reject|cancel|delete`：增项/减项/换品牌/其他、明细 `items_json`、单号 `CO+yyyyMMdd+4 位`、状态机（草稿→待客户确认→已确认/已拒绝/已取消）、确认/拒绝备注与时间留痕、项目数据范围校验；前端新增 `/project/change-order` 页面（筛选、汇总、列表、表单、确认/拒绝、详情）。
- **方案另存为新方案（C12，两家共同 P0）**：`POST /saas/plan/copy`（权限 `saas:plan:create`）复用 `PlanTemplateService` 的 `buildRooms/buildItems` 与 `planService.createPlan` 重新算价，支持覆盖名称/客户，拒绝模板与空明细；前端 `usePlanActions` 新增「另存为新方案」（默认名「源名 副本」），方案列表/交付卡与财务表下拉均可触发。
- **售后设备/保修/二次上门（C19/C20/C21）**：`crm_aftersale` 增 `product_id / sn / device_model / install_location / warranty_end_date / is_second_visit`，随 create/update/get/page 读写；前端售后表单、详情、列表补设备序列号、设备型号、安装位置、保修截止、产品编号与二次上门标记，弹窗宽度 `min(760px, calc(100vw - 24px))`。
- **菜单与权限**：幂等插入 900650「项目管理 → 变更单」（子权限 900651–900656 `saas:project:change-order:*`）与 901520「财务管理 → 应收台账」（子权限 901521–901526 `fms:receivable:*`），并授权超管 `role_id=1`；`backend/sql/init/03-schema.sql` 同步 v1.2.5 表与列定义。
- **环形图修复**：`frontend/admin/src/views/saas/stats/aftersale/DonutChart.vue` 内层 `.donut__chart` 原 `clientHeight=0` 导致 ECharts 0 高保护跳过初始化、无 `<canvas>`；模板内联 `width/height:100%` 并补 scoped 定位与环心样式，工作台/售后/首页环形图恢复绘制。
- **宽屏与响应式标准**：新增 `docs/ui-responsive-standard.md`（2560/1920/1440/1024/768/390 断点、表格横滚、弹窗/抽屉、卡片/图表、验收基线与边界）；`styles/brand.css` 在 ≤1024px 让 Element Plus 表格横向滚动条常显（opacity .9）并启用惯性滚动，消除「中间列被裁切」误判；2560 主内容继续与上游一致保持 fluid 全宽，1024px 折叠断点作为本地化决策记录。
- **文档与版本**：新增 `docs/partner-requirements-matrix.md`（脱敏 53 条需求处置矩阵，不含伙伴身份/原始数据）；版本统一升至 **1.2.5**（`VERSION`、7 个前端 `package.json`、`backend/pom.xml` 与 `yudao-dependencies/pom.xml` revision、`application.yaml` MCP `server-version`、`AgentMcpService` 默认值、`docs/agent-mcp.md`、`docs/3d-space-package.md`、`docs/showcase/index.html`、README、AGENTS）；更新 `docs/modules.md` 1.2.5、`docs/content-audit.md` 9.15、`docs/ui-navigation-standard.md` 交叉引用、`docs/deployment.md`、`deploy/prod/README.md`、`deploy/prod/init-db.sh`、`deploy/local/README.md`（表数 244）。

### 验证
- 后端：`mvn -o -B -DskipTests install` 24 模块 `BUILD SUCCESS`；`mvn -o -B -pl yudao-module-saas,yudao-module-fms test` → saas **252/252**、fms **295/295**，0 failures / 0 errors；`yudao-server/target/yudao-server.jar` 重新打包并重启本地 `oss-local-server` healthy（MCP `server-version` 1.2.5）。
- 前端：`pnpm --dir frontend/admin build:prod` 成功（28.91s，dist-prod 已更新到本地 nginx）。
- 数据库：`1.2.5.sql` 连续重放两次 rc=0（幂等）；`PG_CONTAINER=oss-local-postgres python3 scripts/verify-schema.py` → 扫描 DO 148 个、库表 244 张、忽略表 0 张，PASS。
- **真实接口 + 数据库闭环 28/28**（临时 `V125-` 测试数据创建 → API/DB 回读 → 硬删除并恢复原客户字段，残留检查全 0）：客户跟进/超期/删除、流失标记/统计/回读、应收新建/收款 400→未收 600 状态 2/账龄「90天以上」/已收款作废拒绝/零收款作废/汇总 5 桶、变更单新建/明细 JSON/提交/确认/回读/确认后修改拒绝/关键词分页、方案另存（10 房间 / 38 明细完整复制）、售后设备/SN/保修/二次上门回读。
- 无头 Chrome（Playwright，1440/1920/2560/1024/768/390）：`/fms/receivable`、`/project/change-order`、`/customer/customer`、`/aftersale/list` 可达、无页面级横向溢出、有数据行；客户跟进抽屉/丢单分析/超期跟进弹窗与售后设备保修表单可打开；新建应收节点/新建变更单弹窗 1440 下 560/860px、390 下 366px 不超视口（`v125-ui2` 20/20、`v125-ui3` 4/4、新页面与环形图 15/15）；390 客户表格 `.el-scrollbar__wrap` cw344/sw1480 可横滚且滚动条 opacity 0.9；三处环形图 `.donut__chart` 高度 260/220/220 且 canvas 宽高 > 0。
- 数据修复说明：本地演示库 `infra_file_content` id 107522（合同演示印章图）缺失导致 `/infra/file/1/get/contract/demo/seal-107512.png` 404，经重放幂等 `1.0.7.sql` 补回后返回 200；非代码缺陷，新装环境由 04-seed 正常写入。
- 隐私与隔离：伙伴原始材料只存在仓库外独立目录，未进仓库；新增文档/代码/菜单/种子无伙伴名称、城市、人名、电话、原始 CSV 内容；未执行 git add / commit / push / tag，两份私有未跟踪文件保持原样。
- 门禁与本地栈：`check-content-hygiene.py` PASS（0 命中）、`check-release-privacy.py` PASS（0 文本命中、0 图片元数据问题、Git 元数据合规）、`check-license-headers.py` PASS（0 缺失）、`git diff --check` 0 问题；`bash deploy/local/verify.sh` PASS（四容器 healthy、登录 code:0、品牌中性、schema 0 diff、内容门禁 0 命中）。

## 1.2.4 (2026-12-31)

管理后台导航与顶栏 UI 重构（参照上游 `yudao-ui-admin-vue3` 最新 `header-action` / 原生 button + ARIA 写法，保留本地四分组定制层）：修复右上角操作图标零间距、命中区过小且最右贴边的问题，重排左侧导航层级（首页置顶、分组标题去业务图标并与一级菜单拉开区分、二/三/四级逐级 +24px 缩进并降低字号高度、仅当前页高亮并去父级灰底），补齐子菜单键盘操作与 ARIA，修复移动端财务账套切换裁切与选页后抽屉不收起。无新表、无新迁移、无新增依赖，MCP 工具仍 61 个，全库仍 241 张表。

### 修复 / 优化
- **顶栏操作区**：`ToolHeader.vue` 原右侧 7 项挂在仅有圆角与悬停底色的 `.custom-hover` 上，实测相邻间距 0px、命中区宽 16–18px、高度不齐、最右头像贴边。现统一为 36×36px 圆角 10px 操作按钮、相邻间距 4px、图标 18px 几何居中、功能组与用户区之间 1×20px 分隔线、最右留白 12px、用户区胶囊化（头像 30px，padding `0 10px 0 5px`）；悬停 `rgba(255,255,255,.08)`，`:focus-visible` 2px 白色内描边；`prefers-reduced-motion` 下过渡关闭（实测 1e-05s）。
- **顶栏可交互性**：设置、经营助手入口由 `<div onClick>` 改为原生 `<button>` + `title/aria-label`；原聊天入口指向本仓库不存在的 `ImHome` 路由（死按钮），改为打开真实存在的 `/agent/chat` 经营助手页（无该路由或板块关闭时不渲染）；账号区补齐 `aria-label="账号菜单：<用户名>"` 与 `aria-haspopup="menu"`；新增 `layout.openChat / layout.imIcon / layout.accountMenu` 中英文文案。
- **侧栏层级**：`Menu.vue` `ungrouped`（首页/工作台）由四个分组之后改为固定置顶；分组标题移除业务图标，改为 12px/600/30px 高的栏目小标题（左侧 24px、右侧 12px 折叠箭头 opacity .6、组间 1px 分隔线 + 8px 间距）；一级菜单 44px/14px/左 16px 圆角 10、二级 38px/13px/左 40px 圆角 8、三级 34px/12px/左 64px、四级左 88px，二级及以下隐藏图标；删除 `brand.css` 中把所有内联菜单压平到 44px 的全局 `!important` 覆盖与父级灰底，内联子菜单不再铺整块灰底；仅命中页铺主色浅底 + 左侧 3×18px 指示条（父级仅加粗变色），解决父子同色分不清当前页；`menuGroups.ts` 删除渲染层未使用、悬空的 `icon` 字段；侧栏展开宽度 200→220px（折叠仍 64px、48×46px 命中块与悬停弹层保留）。
- **无障碍与键盘**：为 Element Plus 渲染的子菜单标题补齐 `role="button"`、`tabindex="0"`、`aria-expanded`、`aria-controls`，菜单项补齐 `tabindex="0"` 与 `aria-current="page"`；支持 Enter/Space 展开收起、ArrowLeft 收起、Enter 触发导航，并通过 `MutationObserver` 同步展开态（组件卸载时断开）。
- **面包屑**：分隔符与祖先项、末项对比度按深蓝顶栏重新配比（祖先项 hover 变为白色），`:focus-visible` 白色焦点环。
- **移动端**：≤1024px 隐藏设置/全屏/字号/语言，保留搜索/消息/经营助手/账号；≤640px 财务账套切换收窄至 140px 不裁切；390px 抽屉 0→220px、选中页面后自动收起、点击遮罩关闭。
- **标准与文档**：新增 `docs/ui-navigation-standard.md`（顶栏/侧栏量化尺寸、对比度、ARIA、响应式阈值、验收方法与上游对齐边界）；版本统一升至 **1.2.4**（`VERSION`、7 个前端 `package.json`、`backend/pom.xml` 与 `yudao-dependencies/pom.xml` revision、`application.yaml` MCP `server-version`、`AgentMcpService` 默认值、`docs/agent-mcp.md`、`docs/3d-space-package.md`、`docs/showcase/index.html`、README、AGENTS）。

### 验证
- 构建：`pnpm --dir frontend/admin build:prod` 成功（dist-prod 挂载本地 nginx 即时生效）；改动文件 eslint / prettier / stylelint 无告警；`ts:check` 仅剩仓库级基线错误（auto-import 类型提示），本次新代码未新增错误。
- 无头 Chrome 验证（Playwright，1440/1280/1024/768/390、浅色/深色/展开/折叠/分组折叠刷新回读/reduced-motion）：桌面细节 **36/36** 通过（间距 `[4,4,4,4,4,6,6]`、命中区 36×36、图标 18px 垂直中心偏差 0、全部为 BUTTON 且 aria-label 非空、设置抽屉/全局搜索/字号下拉/站内信/经营助手新标签正常打开、首页第一项、层级数值 44/14/16 与 40/13/38 与 64/12/34、仅当前页高亮、分组折叠不跳页、折叠态 64px 与悬停弹层、财务页无重叠）；响应式 **30/30** 通过（无横向溢出、顶栏无重叠裁切、右留白 12px、移动抽屉开合与选页自动收起、多断点隐藏项、财务账套 390 宽度 140px 不裁切、深色变量生效）；键盘与 ARIA **9/9** 通过（子菜单 role/aria-expanded/aria-controls、tabindex、aria-current=page、账号区可访问名称、焦点环 2px 主色、Enter 展开/ArrowLeft 收起/Space 展开、键盘导航到客户列表）。
- 清理与边界：验证脚本与截图位于仓库外任务目录，未进入仓库；未删除根目录两份私有未跟踪文件；未执行任何 git add / commit / push；Bash 验证在本地演示栈只读页面操作，未改数据库数据。

## 1.2.3 (2026-12-31)

收口与跨端对齐：完成 A/B 只读对比与跨端契约核对（A 1.8.0 契约一致，A 草稿无公开封面属预期、`aiWebUrl` 为需 A 登录的工作台链接）；生产日志滚动阈值支持环境变量覆盖并隔离实测真实切档 / 总量回收，修复非标 HTTPS 端口 301 并补齐正式证书文档；修复 `yudao-module-system` 测试 schema 缺列使 system / infra / saas / fms 四模块测试全绿；实测验证码开启态接口与登录拦截契约（默认关闭态保持）；扩大无头浏览器与 390 触屏真实交互验收，并修复实测暴露的产品图片管理卡片不渲染与看板触摸拖拽两处缺陷。无新表、无新迁移、无新增依赖，MCP 工具仍 61 个，全库仍 241 张表。

### 修复 / 加固
- **A/B 跨端契约只读核对（不改 A 仓库）**：核对 A `aisaas` 1.8.0 四个契约点 —— `POST /api/orders/intake` 字段名 / 长度约束覆盖 B 请求（`rawInput 10–4000 / clientRequestId<=80 / source<=40 / sourceRef<=200`），`source` 为自由字符串、非空即建档，B 的 `source=oss` 可直接建档（仅 `source=digital-human` 且 `AUTO_DRAFT_PLAN=1` 触发 A 异步草稿，不影响 B）；`POST /api/orders/{id}/draft-plan` 返回 `orderId / planId / status / deduped`、`status=ready` 口径一致（A 同步等待 9 页文案生成，B 默认 60s 超时；`generating` 无 `planId` 时 B 不落库、重试幂等不重复出方案）；`GET /api/plans/{id}` 对 A 草稿无 `coverUrl` / 页面纯文本 / 草稿分享 404，故 B `plan_main.ai_cover_url` 为空属预期，管理端结果弹窗 `v-if="aiCoverUrl"` 不渲染破图；`/plan?id=<id>&source=oss` 路由存在且在 A 登录保护内（`source` 被静默忽略、无害），属 A 工作台内部链接而非客户公开分享链接。服务账号 Key 需含 `order:write` + `content:read`（另 `content:generate` 更佳）。两侧板块边界无重叠、不共库、不做双向同步；边界已写入 `docs/deployment.md` 第 10 项、`docs/modules.md` 1.2.3。
- **生产日志滚动真实触发（代码 + 隔离实测）**：`backend/yudao-server/src/main/resources/logback-spring.xml` 的 `maxFileSize / maxHistory / totalSizeCap` 支持 `LOG_ROLLING_MAX_FILE_SIZE / LOG_ROLLING_MAX_HISTORY / LOG_ROLLING_TOTAL_SIZE_CAP` 环境变量覆盖（`springProperty` + 内联默认双保险），**未设置时严格保持 10MB / 7 天 / 300MB**；`deploy/prod/docker-compose.yml` 改为列表透传（仅在 `.env` 显式设置时注入），`deploy/.env.example` 补充取值建议（`totalSizeCap` 应大于 `maxHistory × maxFileSize`）。隔离生产栈小阈值实测：`5KB/5/15KB` 真实生成 `yudao-server.log.<日期>.0.log` / `.1.log` 并回收至归档总量 **10,308 B ≤ 15KB**；`5KB/3/100KB` 两轮 1000 次请求累计触发 **37 次切档**（索引 0–36），归档 19 份 **97,940 B ≈ 95.8 KiB ≤ 100KB**，最旧 0–17 被回收；默认策略下容器无该组变量、jar 内默认值确认 10MB / 7 / 300MB、启动 healthy、`LOG_FILE_IS_UNDEFINED*` 0、容器与宿主日志 MD5 一致。`maxHistory` 按天跨周期裁剪未能在短演练跨天验证，已如实记录；临时栈 / 网络 / 卷 / 目录已清理。
- **非标端口 HTTP→HTTPS 301 修复（代码 + 隔离实测）**：`deploy/prod/nginx.prod.conf.template` 80 server 块按 `HTTPS_PORT` 生成跳转后缀，`docker-compose.yml` nginx 服务透传 `HTTPS_PORT: ${HTTPS_PORT:-443}`；非标端口 `HTTP 18088 → 301 Location: https://127.0.0.1:18443/`（深链查询串完整保留、`Host` 透传正确），标准 443 分支（独立临时 nginx，未占本机 80/443）`→ 301 Location: https://127.0.0.1/` 不输出 `:443`；HTTPS 首页 / 品牌接口 / `/diagnosis/` / `/promo/` 均 200、`nginx -t` 通过。
- **正式 HTTPS 证书文档**：`deploy/prod/README.md` 新增「正式 HTTPS 证书（签发 / 续期 / 替换 / 权限检查）」章节与 v1.2.3 隔离实测记录；移除文档硬编码日期改为 `<日期>` 占位，安全清单证书项指向该节。
- **`yudao-module-system` 测试 schema 修复**：`backend/yudao-module-system/src/test/resources/sql/create_tables.sql` 的 `system_oauth2_client` 表补 `"user_id" bigint DEFAULT NULL`（对齐 `03-schema.sql` 与 `OAuth2ClientDO.userId`）；仅测试资源改动、无生产代码改动。真实结果：system **559** run / 0 failures / 0 errors / 8 skipped；infra **410** run / 0 failures / 0 errors / 13 skipped；saas **252/252**；fms **295/295**。
- **验证码开启路径实测（默认仍关闭）**：临时覆盖注入 `YUDAO_CAPTCHA_ENABLE=true` / `CAPTCHA_ENABLE=true` 重建本地 server 实测（验后删除覆盖文件恢复默认）：开启态 `/system/captcha/get` 返回 `token`（32 字符）/ `originalImageBase64`（19,596 字符）/ `jigsawImageBase64`（2,252 字符）/ `secretKey`（16 字符）非空；登录缺验证码 `code=400`、伪造验证码 `code=1002000004`、`/check` 明文 `pointJson` `repCode=0001`、错误坐标 `repCode=6111`；未做 OCR / 图形识别，滑块正确坐标登录未自动化。已知边界：开启态 anji `AbstractCaptchaService.init()` 无条件加载字体会常驻 1 个 `+~JF*.tmp`（12,853,412 B，fd 持有、不随请求增长），属 opt-in 成本；默认关闭态 `captcha/get` 全 null、登录 `code=0`、`/tmp` 约 68 KB 无 `+~JF*`。
- **交互缺陷 1 修复：产品图片管理卡片不渲染**：`frontend/admin/src/views/saas/product/ImageManager.vue` 移除与 Vue 3.5.47 不兼容的 Vue 2 版 `vuedraggable` 2.24.3，改为 `v-for` 卡片网格 + 原生 HTML5 整卡拖拽（桌面）+ `.drag-handle` pointer 手柄拖拽（鼠标 / 触屏），保留主图 / 类型 / 预览 / 删除逻辑与 `updateImageSort` 整批提交；无头 Chrome 实测 2 张临时图 `.image-card` 2 / `<img>` 2 正常渲染，拖动手柄触发 1 次 `PUT /saas/product/image/sort` 且顺序持久化反转；临时图片行 / 上传文件行 / blob 已清理。
- **交互缺陷 2 修复：项目看板 390 触屏拖拽**：`frontend/admin/src/views/saas/project/TaskBoard.vue` 为任务卡增加 `.touch-drag-handle` pointer 拖拽手柄（`touch-action: none`，按 `elementFromPoint` 定位 `.col-body[data-col-key]` 调用既有 `commit()` 乐观更新 / 失败回滚，卸载清理监听），桌面原生 HTML5 DnD 保留；无头 Chrome 390×844 `hasTouch` CDP 真实触摸事件将任务 901211 由待处理拖入进行中，触发 1 次 `PUT /saas/project/task/update-status`，列计数 `14/1/9 → 13/2/9`，0 console error / 0 pageerror / 0 横向溢出；验后恢复状态 0。
- **扩大真实交互验收（1.2.2 已测项沿用，新增项）**：24 路由 × 双视口 48 次加载 0 报错 / 0 4xx·5xx / 0 溢出；`/iot/space3d` 正常与无 WebGL2 降级（桌面 / 移动）；方案设计器缩放 `0.691→0.995→0.691` 与指针平移（全程 0 写请求、DB 不变）；mock A 无封面弹窗 0 个封面 `<img>`、无报错、popup URL 等于 `aiWebUrl`；MCP edu 开关端到端（关闭态仅 `workspace.guide`；开启 8 个工具含 7 个 edu；再关闭回 1）；临时 mock / Key / 授权 / 审计 / `.env.local` 已恢复清理。
- **开源规范核对**：B 侧 README / LICENSE / NOTICE / THIRD-PARTY-NOTICES / SECURITY / CONTRIBUTING / CODE_OF_CONDUCT / Issue 与 PR 模板 / Dependabot / CI 与上游核对工作流齐备；合规结论在 `docs/license-audit.md`、`docs/content-audit.md` 与 `THIRD-PARTY-NOTICES.md`，未额外复制 A 侧独立合规文件或 PostgreSQL 版权文件（容器使用、不分发二进制）。
- **版本与文档**：版本统一升至 **1.2.3**（`VERSION`、`backend/pom.xml` / `yudao-dependencies/pom.xml` revision、`application.yaml` MCP `server-version`、`AgentMcpService` 默认值、7 个前端 `package.json`、`docs/agent-mcp.md`、`docs/showcase/index.html` 徽章、`docs/3d-space-package.md`、README、AGENTS）；更新 `docs/deployment.md`（A 契约边界 + 日志 / 301）、`docs/modules.md` 1.2.3、`docs/runtime-log-disk-audit.md` §10、`docs/content-audit.md` 9.13、`docs/license-audit.md` v1.2.3 补充、`deploy/prod/README.md`、`deploy/.env.example`；jar 内 `application.yaml` server-version=1.2.3 与 `logback-spring.xml` 环境变量占位已核对。

### 验证
- 后端测试：`mvn -B -o -pl yudao-module-system,yudao-module-infra test` → system **559**（0 failures / 0 errors / 8 skipped）、infra **410**（0 failures / 0 errors / 13 skipped），`BUILD SUCCESS`；`mvn -B -o -pl yudao-module-saas,yudao-module-fms test` → saas **252/252**、fms **295/295**，`BUILD SUCCESS`。
- 后端构建：`mvn -B -o -DskipTests install` 24 模块 BUILD SUCCESS，版本 1.2.3；`backend/yudao-server/target/yudao-server.jar` 内 `application.yaml` `server-version: 1.2.3`、`logback-spring.xml` 含三项 `ROLLING_*` springProperty 与环境变量默认占位。
- 前端：`pnpm --dir frontend/admin build:prod`、`pnpm --dir frontend/apps/diagnosis build` 通过（admin 产物含产品图片排序与看板触摸拖拽修复）。
- 数据库与本地栈：`1.2.0.sql` 连续重放两次幂等（`NOTICE ... already exists, skipping` ×2 轮无报错）；`python3 scripts/verify-schema.py` DO 145 / 库表 241 / 0 diff PASS；`bash deploy/local/verify.sh` 全项 PASS（四容器 healthy、241 表、schema 0 diff、登录 `code:0`、mock 绕过被拒、品牌中性、内容门禁 0 命中、近 5 分钟后端 ERROR 0 行；资源 server 1.096 GiB / 2 GiB、postgres 46.46 / 512 MiB、redis 11.41 / 192 MiB、nginx 9.93 / 64 MiB）。
- 门禁：`check-content-hygiene.py` PASS（0 命中）；`check-release-privacy.py --verbose` PASS（0 文本命中、0 图片元数据问题、Git 元数据合规）；`check-license-headers.py` PASS（0 缺失）；未跟踪公开新文件同规则手动隐私扫描 14 个文件 0 命中；`git diff --check` 0 问题。
- 交互验收：见 `docs/runtime-log-disk-audit.md` §10.4 与交互验收报告 §11 修复复核（原报告保留缺陷发现记录，§11 记录 1.2.3 构建后补测通过：产品图片排序卡片渲染 + 顺序落库；390 触屏手柄拖拽看板任务落库并恢复）。
- 本地数据库清理：清理本轮临时产品图片 6 行（硬删，产品 990013 `image_url` 还原 null）、临时上传 `infra_file` / `infra_file_content` 6 行；恢复任务 901211 状态 0；清理演示告警联动自动生成的售后工单及关联日志，保留 6 条种子演示工单；复核客户 7 / 接待 6 / 需求确认单 3 / 方案 5 / 项目 5 / 活跃 API Key 1 / `agent_tool` 0 / `agent_audit` 0 / 会话 0 / 消息 0 / `plan_main.ai_*` 非空 0 / 产品 990013 图片 0。说明：演示「严重告警 → 售后工单」规则持续运行时会按周期自动新增演示工单，属演示联动行为、非验收残留。
- 清理与提交边界：所有临时脚本 / 截图 / 日志 / 隔离容器 / 目录已删除；未执行任何 git add / commit / push / tag；两份私有未跟踪文件（根目录 10 页产品讲解 PDF、`docs/后续优化建议-小步迭代与开源对标.md`）保持未跟踪、未修改、未删除；公开未跟踪新文件 12 个条目 / 14 个文件（`1.2.0.sql`、`PlanAiController` / `PlanAiDraftRespVO` / `PlanAiStatusRespVO`、`framework/aiservice/` 3 文件、`PlanAiService` / `PlanAiServiceTest`、`DisabledCaptchaService`、`docs/runtime-log-disk-audit.md`、`webglSupport.ts` / `webglSupport.spec.ts`、`check-license-headers.py`）须随 tracked 修改一起提交，排除 2 份私有文件。

## 1.2.2 (2026-12-31)

剩余风险与观察项收口：生产完整栈在隔离环境实际拉起验证通过；`/iot/space3d` 补 WebGL2 不可用 / context lost 降级空态；清理基础配置上游硬编码默认加密口令与未使用第三方 AI 示例网关；修复默认关闭验证码时上游字体加载导致的容器 `/tmp` `+~JF*.tmp` 残留；扩大真实无头 Chrome 交互验收（上传 / 下载导出 / mock A 新窗口跳转 / 真实看板拖拽 / 取消确认不落库 / 产品封面占位）通过。无新表、无新迁移、无新增依赖，MCP 工具仍 61 个，全库仍 241 张表。

### 修复 / 加固
- **生产完整栈隔离实测（风险 1）**：使用 v1.2.2 构建产物在独立临时副本中按 `deploy/prod` 完整拉起 PostgreSQL 18 + Redis 8.2 + 后端 + nginx（随机口令、自签证书、备用端口，临时 `.env` / 证书 / 数据 / 日志 / 脚本全部在仓库外并于验收后删除）：`init-db.sh` 初始化成功，public 基表 **241** 张，四服务 healthy（后端启动约 20–25 s）；HTTPS `GET /` → 200（标题「智能空间平台」）、`POST /admin-api/system/auth/login` → 200 `code=0`、`GET /admin-api/system/auth/get-permission-info` 有效 token 200 `code=0` / 无效 token `code=401`、`GET /admin-api/saas/brand/get` → 200 `code=0` 中性品牌、`/diagnosis/` 与 `/promo/` → 200；`/v3/api-docs`、`/doc.html`、`/swagger-ui/**`、`/swagger-resources`、`/webjars`、`/actuator/**`、`/druid/` 在 nginx 边缘与直连后端均 404。`docker inspect` 实测四服务 `HostConfig.Memory` = 2,684,354,560 / 1,610,612,736 / 536,870,912 / 134,217,728 B（2560 / 1536 / 512 / 128 MiB），四容器日志驱动 `json-file` 50m×5；容器内 `/app/logs/yudao-server.log` 与宿主 `./logs` 同步（25,016 B、MD5 一致），`LOG_FILE_IS_UNDEFINED*` 容器内与宿主均 0 个；空闲约 100 s 文件日志增量 0、ERROR 0（WARN 14 条为启动期框架 `BeanPostProcessorChecker` 提示），可写层无异常增长（server 32.8 KB / nginx 3.9 KB / redis 0 / postgres 68 B）。记录见 `deploy/prod/README.md` 与 `docs/runtime-log-disk-audit.md` §9。
- **3D 专属页 WebGL2 降级（风险 2，代码修复）**：新增纯函数模块 `frontend/admin/src/views/saas/iot/space3d/webglSupport.ts` 与规格 `webglSupport.spec.ts`；`Space3dStage.ts` 在创建渲染器前探测 WebGL2，构造失败时不启动渲染循环，监听 `webglcontextlost`（`preventDefault`）与 `webglcontextrestored`，丢失期间停帧；`index.vue` 在视口区显示降级空态卡片（说明不支持 WebGL2 / 上下文丢失、3D 已降级、侧栏空间包列表 / 对象清单 / 2D 统计仍可用、建议更换支持 WebGL2 的浏览器，并提供重试按钮），降级时保留侧栏可用、不白屏、不抛错。无头 Chrome 桌面 1440×900 与移动 390×844 实测正常渲染不回归；注入无 WebGL2 时双端降级卡片可见、无 canvas、无 console error / pageerror / 横向溢出；运行中 context lost → restored → 重试回到 canvas 正常。文档见 `docs/3d-digital-twin.md` §3.1。
- **上游遗留配置清理（观察项 5）**：`backend/yudao-server/src/main/resources/application.yaml` 的 `mybatis-plus.encryptor.password` 由上游硬编码默认口令改为 `${MYBATIS_ENCRYPTOR_PASSWORD:}`（fail-closed，与 prod profile 一致）；`deploy/local/compose.local.yml` 透传 `SAAS_SECRET_KEY`，`deploy/local/up.sh` 在首次启动或旧 `.env.local` 缺键时自动生成随机 hex 写入 gitignored 的 `.env.local`，`.env.local.example` 增加空值模板。本地库仅 1 行历史加密字段（`agent_llm_config` 的演示 LLM 配置）依赖旧默认口令，已先用旧口令解密再以新本地密钥重加密写回，接口读取脱敏正常（`apiKeyConfigured=true`），未破坏既有数据、未写死任何真实/新密钥入库。Midjourney 示例改为 `enable: false` 并移除第三方网关 / 通知地址 / 占位密钥；未使用 AI provider 的 `sk-xxxx` 占位清空为 `${VAR:}`；核对本仓库未构建 AI 模块、无 Java 代码读取 `spring.ai.*` 或这些 provider 环境变量，实际业务 LLM / embedding 配置（数据库配置）保留不动。
- **容器 `/tmp` 残留根因与修复（观察项 6）**：实测定位 `+~JF<随机>.tmp`（12,853,412 B）并非 multipart 残留，而是上游验证码服务启动时通过 `Font.createFont(InputStream)` 加载内置 `WenQuanZhengHei.ttf`，JDK 将字体流拷贝到 `/tmp` 的缓存（MD5 与 jar 内字体一致）；默认关闭验证码时该服务仍被构造。新增 `backend/yudao-module-system/.../captcha/core/DisabledCaptchaService.java`（AGPL-3.0-only 头）并在 `YudaoCaptchaConfiguration` 中以 `@ConditionalOnProperty(name="yudao.captcha.enable", havingValue="false", matchIfMissing=true)` 装配 no-op 占位 Bean；开启验证码时仍走上游服务。修复后 `oss-local-server` 容器 `/tmp` 约 68 KB、无 `+~JF*`、无 fd 指向 `/tmp`（修复前 13 MB / 1 个字体缓存）；真实上传与连续验证码接口调用后不增长、无残留。
- **扩大真实 Chrome 交互验收（风险 3）**（无头 Chrome 桌面 1440×900 + 移动 390×844，本地 1.2.2 栈）：
  - **全路由回归**：24 条路由 × 双视口共 48 次页面加载，console error **0**、pageerror **0**、HTTP 4xx **0** / ≥500 **0**、文档级横向溢出 **0**；含客户全景 / 方案设计器深链、3D 空间正常与无 WebGL2 降级。
  - **文件上传**：产品点位图标 `/product/point-icon` 真实 el-upload 上传 64×64 PNG（208 B）→ 接口 200 / `code=0`、预览 `naturalWidth=64`、`prd_point_icon` 与 `infra_file` / blob 落库正确；上传后容器 `/tmp` 无 `+~JF*` 残留；临时行 / blob 已清理并复核表计数回到基线。
  - **下载 / 导出**：`/plan/export` 选择既有演示方案触发「设备点位表 CSV」真实下载，文件落盘 **2338 B / 39 行**、UTF-8 BOM、表头与品牌字段正确，接口复核一致；临时下载文件已删。
  - **mock A 新窗口跳转**：默认关闭态 `enabled=false`、`ai-draft` 返回 `1100003016`、双端无入口；临时 mock A（独立端口，避开其他项目端口）开启后首次 `reused=false` 回填 `ai_*`、二次 `reused=true` 且不重复调用 A；点击「在 A 中查看方案」由 Playwright 捕获新窗口，**URL 等于 `aiWebUrl`** 且 HTTP 200；测后恢复 `.env.local`（保留 `SAAS_SECRET_KEY`、清空临时 `AISERVICE_*`）、重启回默认、`plan_main.ai_*` 清回 NULL（全表非空 0）。
  - **真实看板拖拽**：`/project/list?overview=900701` 看板用 `locator.dragTo`（12 步中间位移）真实触发 `mousedown → dragstart → dragover → drop`，任务 901213 经 `PUT /admin-api/saas/project/task/update-status` 200 / `code=0` 由待处理移入进行中，列计数 14/1/9 → 13/2/9，刷新后一致；测后恢复为 14/1/9，任务表与基线快照逐行 diff 为空、计划时间字段未被覆盖。
  - **取消确认弹窗不落库**：方案库删除确认框（Element Plus `ElMessageBox.confirm`，核心模块无原生 `window.confirm`）点「取消」后关闭弹窗、未发出 `/plan/delete` 请求、原方案仍在列表。
  - **产品封面占位（观察项 4）**：`/product/product` 16 个缺封面产品全部显示占位图标（`pointIcon` 或 `ep:picture`），可见 `<img>` 0 个、破图 0、图片 4xx/5xx 0，无外部图片 / 新依赖，UI 正常；记录见 `docs/runtime-log-disk-audit.md` §9。
  - **MCP 授权回归**：目录 61 个工具；临时 Key 仅授权 2 个工具时 `tools/list` 仅返回这 2 个、授权工具调用成功、未授权工具被拒、非法 Key HTTP 401 / `-32001`；临时 Key / 授权 / 审计已清理（活跃 Key 1、tool 0、audit 0）。
- **文档与版本（观察项 7）**：版本统一升至 **1.2.2**（`VERSION`、后端聚合 / 依赖 pom revision、`application.yaml` MCP `server-version`、`AgentMcpService` 默认值、7 个前端 `package.json`、`docs/agent-mcp.md`、`docs/showcase/index.html` 徽章、`docs/3d-space-package.md`、README、AGENTS）；新增/更新 `docs/3d-digital-twin.md` §3.1、`docs/modules.md` 1.2.2、`docs/deployment.md`、`deploy/prod/README.md`、`docs/runtime-log-disk-audit.md`、`docs/content-audit.md` 9.12、`docs/license-audit.md`（验证码修复文件头说明）。新增自有源码保留 AGPL-3.0-only 头，B-2 门禁 0 缺失。

### 验证
- 后端：`mvn -B -o -pl yudao-module-saas,yudao-module-fms test` → saas **252/252**、fms **295/295** 通过；`mvn -B -o -DskipTests install` 24 模块 BUILD SUCCESS（含 1.2.2 版本号，jar 内 `application.yaml` server-version 已核对 1.2.2）。
- 前端：`pnpm --dir frontend/admin build:prod`、`pnpm --dir frontend/apps/diagnosis build` 通过（admin 产物含 3D 降级空态）。
- 数据库与本地栈：`1.2.0.sql` 连续重放两次幂等（无报错）；`bash deploy/local/verify.sh` 全项 PASS（四容器 healthy、241 表、schema 0 diff、登录 `code:0`、mock 绕过被拒、品牌中性默认、内容门禁 0 命中、近 5 分钟后端 ERROR 0 行）；运行态 server 1.171 GiB / 2 GiB、postgres 55.27 / 512 MiB、redis 11.61 / 192 MiB、nginx 10.54 / 64 MiB；容器 `/tmp` 68 KB、无 `+~JF*`。
- 门禁：`scripts/verify-schema.py` 241 表 / 0 diff PASS；`check-content-hygiene.py` 0 命中；`check-release-privacy.py --verbose` 0 文本命中 / 0 图片元数据问题；`check-license-headers.py` 0 缺失；未跟踪公开新文件同规则隐私扫描 0 命中；`git diff --check` 无问题。
- 本地数据库清理：清理本轮自动生成的 6 条演示告警联动售后工单（AS202612310004–0009）及相关日志，恢复活跃基线：客户 7 / 接待 6 / 需求确认单 3 / 方案 5 / 项目 5 / 售后工单 11 / 活跃 API Key 1 / `agent_tool` 0 / `agent_audit` 0 / 会话 0 / 消息 0 / `plan_main.ai_*` 非空 0；既有「大锅」中性演示数据保留；说明：本地演示「严重告警 → 售后工单」规则在后端运行时会按周期自动生成演示工单，属演示联动行为，非验收残留。
- 清理：所有临时脚本 / 截图 / 下载 / mock 日志 / 临时容器 / 临时数据目录已删除；仓库工作区无临时文件、无新增构建外文件；两份历史私有未跟踪文件（根目录产品优势 PDF、`docs/后续优化建议-小步迭代与开源对标.md`）保持未跟踪、未修改、未删除，未执行 git add/commit/push/tag。

## 1.2.1 (2026-12-31)

发布前终验与加固补丁：修复生产环境文件日志落点（显式 `logging.file.name=/app/logs/yudao-server.log`，宿主机挂载 `./logs:/app/logs`，消除 `LOG_FILE_IS_UNDEFINED` 隐式文件），生产四服务补齐 `mem_limit`；新增运行态 / 内存 / 日志 / 磁盘审计报告；完成真实无头 Chrome 全板块验收、本地库历史验收残留清理与文档口径对齐。无新表、无新迁移、无新增依赖，MCP 工具仍 61 个。

### 修复 / 加固
- **生产文件日志落点（真实问题）**：原 `deploy/prod/config/application-prod.yaml` 未配置 `logging.file.name`，jar 内置 `logback-spring.xml` 的 `FILE` Appender 无条件挂载 `ASYNC → FILE`，导致生产容器在 `/app` 可写层生成 `LOG_FILE_IS_UNDEFINED` 文件（不进入备份、容器重建即丢失）。现显式配置 `logging.file.name: /app/logs/yudao-server.log`，`deploy/prod/docker-compose.yml` 后端增加 `./logs:/app/logs` 挂载（独立于 `data/`，不进入 `backup.sh` 业务数据归档），滚动策略沿用内置 `maxFileSize=10MB / maxHistory=7 / totalSizeCap=300MB`；控制台输出仍交 `json-file 50m×5`。用构建产物 + 生产配置在无网络临时容器实测启动：`/app/logs/yudao-server.log` 正常生成，未出现 `LOG_FILE_IS_UNDEFINED`。
- **生产内存上限**：`deploy/prod/docker-compose.yml` 补 `mem_limit`：saas-server `2560m`（`JAVA_XMX=1024m` 时保持 `mem_limit ≥ Xmx + 1.5 GiB`）、postgres `1536m`、redis `512m`、nginx `128m`；`docker compose config` 解析通过。
- **运行态审计文档**：新增 `docs/runtime-log-disk-audit.md`，记录本地四服务活跃 101 s + 近空闲 90 s 采样（docker stats、可写层、`/tmp`、`/app/data`、日志增量）、内存余量、日志驱动 / logback 滚动核对、问题与修复后复核；`deploy/prod/README.md`、`docs/deployment.md`、`AGENTS.md`、README 同步日志目录与内存上限说明。
- **文档口径修正**：`docs/modules.md` 将「AI 生成（调 A）」管理端描述改为结果对话框 + 点击按钮后跳转（对齐实现），并明确 compose / `.env.example` 仅透传三项 `AISERVICE_*`；README 补 `1.1.8.sql` / `1.2.0.sql` 迁移、测试类 53 → 58、`framework/aiservice` 与 `check-license-headers.py`；`docs/architecture.md`、`docs/development.md`、`deploy/local/README.md`、`docs/3d-space-package.md` 同步版本与迁移枚举。

### 验证
- 后端：`mvn -B -o -pl yudao-module-saas,yudao-module-fms test` → saas **252/252**、fms **295/295** 通过；`mvn -B -o -DskipTests install` 24 模块 BUILD SUCCESS（含 1.2.1 版本号）。
- 前端：`pnpm --dir frontend/admin build:prod` 与 `pnpm --dir frontend/apps/diagnosis build` 通过。
- 数据库与门禁：`scripts/verify-schema.py` → DO 145 / 241 表 / 0 diff PASS；`1.2.0.sql` 重复执行两次幂等；`check-content-hygiene.py`、`check-release-privacy.py --verbose`、`check-license-headers.py` 全部 0 命中 / 0 缺失；`bash deploy/local/verify.sh` 全项 PASS；本地栈升级至 1.2.1 后 5 分钟后端日志 ERROR 0 行。
- 无头 Chrome 全板块验收（1440×900 桌面 24 路由 + 390×844 移动 24 路由，共 48 次页面运行）：console error **0**、pageerror **0**、HTTP ≥500 **0**、文档级横向溢出 **0**；覆盖经营工作台、客户 / 客户 360、接待工作台与需求确认单 → 生成方案草稿 → `/plan/designer?id=`、方案列表两视图、B-1 默认关闭态（无入口 / `1100003016`）与 mock A 开启态（`reused=false` 回填 → `reused=true` 复用 → 结果对话框 → 恢复默认与清空 `ai_*`）、方案设计器 / 演示器、3D 空间正常态与无 WebGL2 降级（演示器落 2D 平面图；3D 专属页舞台空白但面板可用，记为后续体验观察项）、产品 / 项目 / 采购 / 库存 / 合同 / 凭证 / 售后 / 知识库 / Agent 等页面、MCP 回归（目录 61、edu 7 个不下发、授权白名单 0 / 1 / 54、无效 Key 401）、临时客户 / 接待 / 需求单 / 草稿方案全链路创建与清理。
- 本地数据库清理：清理本轮及历史验收逻辑删除残留（`crm_customer` 19、`crm_reception` 12、`crm_requirement` 3、`crm_reception_transcript` 7、`crm_reception_review` 1、`plan_main` 1、`crm_qa_archive` 1、`agent_api_key` 22、`agent_tool` 729、`agent_audit` 46、测试会话 1 及会话消息 2、客户字段值 7、预约 4），保留 7 个中性演示客户、6 个演示接待、3 个演示需求单、5 个演示方案、5 个演示项目、11 个演示工单、1 个演示 API Key、5 篇知识库演示文档与 3 条演示问答；`plan_main.ai_*` 全部为空，无测试命名客户残留。
- 脱敏与清理：两份历史私有未跟踪文件（根目录产品优势 PDF、`docs/后续优化建议-小步迭代与开源对标.md`）保持未跟踪、未修改、未提交；未发现遗漏临时截图 / 脚本 / 日志；仓库文档与未跟踪公开新文件脱敏扫描 0 命中。

## 1.2.0 (2026-12-31)

双产品线分工迭代（总纲 §2.4 B-1 ~ B-6）：在 `open-smart-space`（B 侧）新增方案页「AI 生成（调 A）」对接位（默认关闭，配置后调用 A 侧 AI 工作台生成方案并回填，不改变默认行为）、补齐自有源码 AGPL-3.0-only 许可证头检查门禁、记录 3D 数字孪生与专业分析性能实测、生产备份恢复与升级回滚演练、上游季度对齐检查，版本升至 1.2.0。全库仍 241 张表（`plan_main` 新增 3 个可空列），不新增运行时依赖、不做依赖升级，MCP 工具仍 61 个；本轮仅修改 B 仓库，不触碰 A 仓库，不提交私有草稿 / PDF。

### 新增
- **数据库**：`backend/sql/migrations/1.2.0.sql` 与 `backend/sql/init/03-schema.sql` 末尾追加 `plan_main.ai_ext_plan_id varchar(64)`、`ai_cover_url varchar(1024)`、`ai_synced_at timestamp` 与列注释，均带 `IF NOT EXISTS` 幂等守卫，可重复执行；无新表、无删除列。
- **接口（B-1）**：`GET /admin-api/saas/plan/ai/status`（`saas:plan:query`，返回 `enabled / webBaseUrl`，未启用时隐藏 `webBaseUrl`）；`POST /admin-api/saas/plan/{id}/ai-draft`（`saas:plan:update`，校验方案存在、部门数据范围与模板支持；返回 `aiExtPlanId / aiCoverUrl / aiSyncedAt / aiWebUrl / reused`）。`PlanRespVO`、`PlanDO` 增加三个 `ai_*` 字段；`PlanMapper.updateAiSync` 只更新 `ai_*` 与 `update_time`。
- **错误码**：`PLAN_AI_DISABLED=1_100_003_016`、`PLAN_AI_CALL_FAILED=1_100_003_017`、`PLAN_AI_DRAFT_NOT_READY=1_100_003_018`、`PLAN_AI_TEMPLATE_UNSUPPORTED=1_100_003_019`。
- **配置与触发规则**：`application.yaml` 新增独立 `aiservice.*` 配置（`enabled` 默认 true、`baseUrl`、`apiKey`、`webBaseUrl`、`timeoutSeconds=60`），三者通过 `AISERVICE_BASE_URL` / `AISERVICE_API_KEY` / `AISERVICE_WEB_BASE_URL` 环境变量注入，并透传至 `deploy/local/compose.local.yml`、`deploy/prod/docker-compose.yml`、`deploy/.env.example` 占位示例；`isConfigured()` 要求 `enabled` 且 `baseUrl` 与 `apiKey` 均非空，未配置时接口返回 `1100003016`、管理端不显示入口。服务端 `AiServiceClient`（JDK `HttpClient`，无新依赖）先 `POST /api/orders/intake`（`source=oss`、`sourceRef=plan:<id>`、幂等键 `oss-plan-ai:<planId>`）再 `POST /api/orders/{id}/draft-plan`，`status` 必须为 `ready`，尽力读取封面图 URL，失败消息不泄露 API Key 或上游响应全文；`rawInput` 仅拼接方案名称 / 编号、客户名称、项目、说明、房间名与明细数量（≤4000 字、不含手机号）；已回填 `aiExtPlanId` 时直接复用不重复调用 A；`aiWebUrl = webBaseUrl + /plan?id=<aiPlanId>&source=oss`。
- **管理端（B-1）**：`api/saas/plan/index.ts` 增加 `PlanVO` 的 `ai*` 字段与 `getPlanAiStatus`、`generatePlanAiDraft`；`usePlanActions.ts` 增加 `aiEnabled / loadAiStatus / handleAiDraft` 与结果弹窗状态；方案卡片与表格「更多」菜单在 `aiEnabled` 且具 `saas:plan:update` 时显示「AI 生成（调 A）」；因异步 `window.open` 会被拦截，改为结果对话框展示 `aiExtPlanId / aiSyncedAt` 与封面图，点击「在 A 中查看方案」后才打开 `aiWebUrl`。
- **许可证头门禁（B-2）**：新增 `scripts/check-license-headers.py`（纯标准库；默认只读检查缺头 `exit 1`，`--fix` 幂等；范围 `backend/yudao-module-saas/`、`backend/yudao-server/`、`frontend/admin/src/views/saas/`、`frontend/admin/src/api/saas/`、`frontend/apps/diagnosis/src/` 的 `.java/.vue/.ts`）；给 1769 个自有源码补齐 AGPL-3.0-only + 版权头（Java/TS 顶部块注释、Vue 顶部 HTML 注释）；上游 MIT 目录（yudao-framework / system / infra / fms 及非 saas 前端目录）0 处改动；`.github/workflows/ci.yml` hygiene job 新增步骤运行该门禁；`docs/license-audit.md` 补「许可证头门禁（v1.2.0 B-2）」。
- **测试（B-1）**：新增 `PlanAiServiceTest`（JDK `HttpServer` 模拟 A，9 个用例：默认关闭、缺 Key 关闭、成功契约与字段回填、复用、跨店拒绝、模板拒绝、`generating` 未就绪、403 不泄露 Key、封面提取）。

### 变更
- **版本与文档（B-6）**：`VERSION`、`backend/pom.xml`、`backend/yudao-dependencies/pom.xml`（revision）、`application.yaml`（`server-version`）、`AgentMcpService` 默认值、7 个前端 `package.json`、`docs/agent-mcp.md` 升至 1.2.0；README、AGENTS.md（§4）、`docs/modules.md`（新增 1.2.0 说明与 B-1 节）、`docs/deployment.md`（1.2.0 迁移与 A 侧对接配置）、`docs/content-audit.md`（新增 9.10 脱敏复核）、`docs/showcase/index.html`（徽章 v1.2.0）同步。
- **性能实测（B-3）**：`docs/3d-digital-twin.md` 新增「10. 性能实测记录（v1.2.0 B-3）」，记录大户型 3D 孪生、内置两层办公示例、专业分析面板（照度 / WiFi）、无 WebGL2 降级（L0 → 仅平面图，无 canvas / 失败弹层 / 白屏）与 390 移动端实测结果与局限。
- **备份恢复与回滚演练（B-4）**：`deploy/prod/README.md` 新增演练记录：`pg_dump | gzip` 备份 → 隔离容器恢复 → 241 表与关键表行数一致、`verify-schema.py` PASS；1.1.8 ↔ 1.2.0 升级（重放 `1.2.0.sql` 3 次幂等）、回滚（升级前备份恢复）、回滚后再升级全部通过；明确回滚需数据库 + 后端 jar + 前端 dist 同时回退、文件上传物需单独备份、耗时为单机近似值。
- **上游季度对齐（B-5）**：运行 `scripts/check-upstream.py` 退出码 0；GitHub REST 核实后端 `YunaiV/ruoyi-vue-pro` 与前端 `yudaocode/yudao-ui-admin-vue3` 最新正式 release 仍为 `v2026.11(jdk25)` / `v2026.11`，未 bump 基线；`docs/upstream-sync.md` 新增 5.1 季度对齐检查与下次同步优先审阅项（framework 触及登录态 / 租户 / 数据权限文件、前端 `src/api/fms/**`），`docs/upstream-baseline.json` 基线结构不变。

### 验证
- 后端：`mvn -B -o -DskipTests install` 24 模块 BUILD SUCCESS（`yudao-server.jar` 约 197 MB）；`mvn -B -o -pl yudao-module-saas,yudao-module-fms test` → saas **252/252**（含 `PlanAiServiceTest` 9 个）、fms **295/295** 通过；测试密钥调整为中性占位后单跑 `PlanAiServiceTest` 通过。
- 数据库与本地栈：`deploy/local/up.sh` 重放 1.1.8 + 1.2.0 迁移成功，241 表，`verify-schema.py` PASS（扫描 DO 145 / 241 表 / 0 diff）；`deploy/local/verify.sh` 全项 PASS（容器 / 资源与 5 分钟 ERROR 0 行 / HTTP 登录 / 品牌 / 数据库与 Redis / schema / 内容门禁）。
- B-1 真实端到端（本地 28081）：默认 `GET /plan/ai/status` 返回 `enabled=false, webBaseUrl=null`、`POST /plan/{id}/ai-draft` 返回 `1100003016`；以本地模拟 A 服务（`127.0.0.1:18099`）并注入三个 `AISERVICE_*` 环境变量重启 `saas-server` 后，`status` 返回 `enabled=true`，对方案 900721 返回 `aiExtPlanId=ext-e2e-1`、`aiCoverUrl=http://a.example/e2e-cover.png`、`aiSyncedAt=1798688740204`、`aiWebUrl=http://a-web.local/plan?id=ext-e2e-1&source=oss`、`reused=false`，再次调用 `reused=true`；模拟 A 日志确认 `Authorization: Bearer <模拟 Key>`、`X-Idempotency-Key: oss-plan-ai:900721`、`source=oss`、`sourceRef=plan:900721`，`rawInput` 含方案 / 客户 / 空间 / 已选设备且无手机号；数据库三列写入且 `GET /saas/plan/get` 返回。无头 Chrome 实测：开启时方案列表「更多」菜单含「AI 生成（调 A）」，点击后弹出结果对话框显示复用、`ext-e2e-1`、同步时间与跳转按钮，页面本身无异常（仅假域名封面请求失败属预期）。验证结束后已恢复默认关闭并清理测试数据。
- B-2：`python3 scripts/check-license-headers.py` 0 缺失、`--fix` 幂等；`pnpm --dir frontend/admin build:prod` 与 `pnpm --dir apps/diagnosis build` 通过。
- B-3（无头 Chrome 1440×900，实测记录）：大户型方案 3 次重复 DCL/load/FCP 中位 274/278/292 ms，可交互 899 ms（826–1068），rAF FPS 60.0–60.3，控制台错误 / 页面异常 / HTTP ≥500 全 0；办公示例 1F 就绪 246 ms（406 draw calls / 276,588 三角 / 62 设备），2F 切换 130 ms；专业分析面板打开 284 ms、照度模拟 80 ms、WiFi 分析 74 ms；无 WebGL2 降级判 L0 且仅保留平面图（无 canvas / 失败弹层 / 白屏）；390×844 孪生页与设计器无横向溢出。未发现回归。
- B-4（隔离临时容器实跑）：备份压缩后 985,020 B，隔离恢复约 3 s，241 表、`verify-schema.py` PASS、7 张代表性表行数逐项一致；升级 / 回滚 / 再升级闭环通过；临时容器、卷与临时文件已清理，源库未改动。
- 门禁与清理：`scripts/check-content-hygiene.py` 0 命中、`scripts/check-release-privacy.py --verbose` 0 文本命中 / 0 图片元数据问题 / Git 元数据合规、`scripts/check-license-headers.py` 0 缺失；新增未跟踪源码按同规则自扫 0 命中；仓库内无效截图 / 临时脚本核查后 0 残留；私有草稿 PDF / MD 保持未跟踪、不纳入提交。

## 1.1.8 (2026-12-28)

接待需求确认单到方案草稿联动：`crm_requirement` 增加可空 `plan_id` 并可幂等关联方案草稿（`backend/sql/migrations/1.1.8.sql`），新增受权限与数据范围保护的幂等生成接口，接待工作台新增「生成方案草稿」并跳转方案设计器，MCP 新增等价工具 `customer.requirement.planDraft`。全库仍 241 张表、无新增运行时依赖、无依赖升级，MCP 工具由 60 个增至 61 个。

### 新增
- **数据库**：`crm_requirement.plan_id bigint` 可空列、列注释与局部索引 `idx_crm_requirement_plan (tenant_id, plan_id) WHERE plan_id IS NOT NULL`；`plan_main.description` 扩为 `text` 以容纳需求确认单完整说明；`1.1.8.sql` 与 `backend/sql/init/03-schema.sql` 均使用幂等守卫，可重复执行。
- **接口**：`POST /admin-api/saas/customer/requirement/{id}/plan-draft`（请求体可省略或 `{"force": false}`），同时校验 `saas:customer:update` + `saas:plan:create` 权限、租户隔离、部门数据范围与客户归属；仅允许 `confirmStatus=1` 的已确认需求。重复调用复用已有 `plan_id`（`reused=true`）；草稿被人工删除时默认返回 `1100003014`，传 `force=true` 才重建并回写 `plan_id`。返回 `planId / planNo / planName / reused / planStatus / requirementId / receptionId / customerId / receptionStatus / receptionStatusLabel`。
- **方案草稿规则**：新建 `plan_main` 草稿（`status=1`、`customerId` 必填、`deptId` 沿用接待 / 客户所属部门），名称采用「客户名 / 项目 + 需求确认方案草稿」（超长时保留后缀）；说明只拼接需求确认单已有字段（户型、面积、房间清单、风格偏好、智能重点、痛点、必备项、排除项、预算、时间计划、决策人 / 角色、备注），不写手机号或需求单外信息；占位房间由 `RequirementRoomParser` 只解析 `rooms` 与户型文本中可清晰读取的项，无法解析则不生成；不创建产品明细、不计算报价、不生成分享、不冻结报价；接待状态仅在小于 2 时推进为「已转方案」（已成交 / 已流失不回退），并补齐关联客户；保存需求单时保留已有 `planId`。
- **前台接待工作台**：需求确认单操作区在 `confirmStatus=1` 且当前账号同时具备 `saas:customer:update` 与 `saas:plan:create` 时显示「生成方案草稿」；成功后刷新接待、列表与统计并跳转 `/plan/designer?id=<planId>`；已关联时提示重复点击复用；草稿被删返回 `1100003014`（前端数字码 `1100003014`）时弹出确认，确认后以 `force=true` 重建。客户全景与客户旅程沿用既有 `plan_main.customer_id` 聚合展示草稿。
- **MCP / Agent**：新增 `customer.requirement.planDraft`（medium、免二次确认，站内助手需双权限，审计记录 `planId`），参数 `requirementId`（必填）与 `force`（可选），返回结果附带 `designerUrl`；`workspace.guide` 客户与方案流程补充需求确认后生成草稿的说明；工具目录 60 → 61（其余 60 个工具权限与行为不变）。
- **错误码**：`REQUIREMENT_NOT_EXISTS=1_100_003_012`、`REQUIREMENT_NOT_CONFIRMED=1_100_003_013`、`REQUIREMENT_PLAN_DRAFT_DELETED=1_100_003_014`、`REQUIREMENT_PLAN_DRAFT_CUSTOMER_MISSING=1_100_003_015`。

### 变更
- **版本与文档**：`VERSION`、`backend/pom.xml`、`backend/yudao-dependencies/pom.xml`、`application.yaml`（`server-version`）、`AgentMcpService` 默认值、7 个前端 `package.json`、`docs/agent-mcp.md`（server-version）升至 1.1.8；README、`AGENTS.md`（§2 客户 / 方案工具、§3.5 流程、§4 约定与 §6 参考文档）、`docs/modules.md`（工具矩阵与 1.1.8 说明）、`docs/agent-mcp.md`（工具目录与工具详情）、`docs/architecture.md`、`docs/deployment.md`、`docs/license-audit.md`、`docs/content-audit.md`、`deploy/local/README.md` 与 `docs/showcase/index.html`（徽章 v1.1.8、61 个 MCP 工具）同步。
- **数据库与依赖**：新增 `1.1.8.sql` 幂等迁移，无新表（241 表）；不新增运行时依赖、不引入依赖升级；未跟踪私有草稿不纳入提交。

### 验证
- 后端：`mvn -B -o -pl yudao-module-saas,yudao-module-fms test` → `yudao-module-saas` **243/243**、`yudao-module-fms` **295/295** 通过（含新增 `RequirementRoomParserTest` 4、`PlanDraftCreateTest` 3、`ReceptionRequirementPlanDraftTest` 8、`CustomerRequirementPlanDraftToolTest` 3）；调整方案名超长处理后 `ReceptionRequirementPlanDraftTest` 8/8 复跑通过；`mvn -B -o -DskipTests package` BUILD SUCCESS（yudao-server.jar 188M）。
- 数据库：现有本地库执行 `1.1.8.sql` 两次均成功（第二次列 / 索引已存在自动跳过），`scripts/verify-schema.py` 扫描 DO 145 / 库表 241 / 0 diff；临时新库按 `01-upstream`→`04-seed` 初始化并重复执行 `1.1.8.sql` 两次，241 表与 schema 校验通过（临时库已删除）；`deploy/local/up.sh` 重放全部迁移通过，`deploy/local/verify.sh` 全项 PASS（健康检查、登录、品牌、数据库 / Redis / schema、内容门禁，后端 5 分钟 ERROR 0 行）。
- 接口端到端（本地 28081 实跑）：未确认需求 `1100003013`、需求不存在 `1100003012`、租户切换 403、缺少方案创建权限 403、跨部门账号 `400 无权操作其他门店的数据`；生成草稿后 `plan_main` 状态 1 / `customer_id` 正确 / 说明含需求字段且无手机号 / 占位房间 4 个 / 无产品明细 / 无分享 / `crm_requirement.plan_id` 回写 / 接待状态 2 已转方案；重复调用 `reused=true` 不新增方案；删除草稿默认 `1100003014`、`force=true` 重建并恢复 `plan_id`；已有草稿时 `force=true` 仍复用；客户全景 `planCount=1` 显示草稿，客户旅程包含草稿；接待手工转写降级 / 校对 / 删除链路回归通过。
- 前端：管理端 `pnpm build:prod` 通过；无头 Chrome 真实交互：登录 → 接待工作台显示已确认需求 / `已转方案` / 生成按钮 → 点击复用并跳转 `/plan/designer?id=<planId>` → 删除草稿后点击弹确认并 force 重建 → 返回列表打开工作台仍为 `已转方案`、再次点击复用同一 `planId` 且方案数量不变；过程中 `console error=0`、`pageerror=0`、HTTP ≥ 500 = 0。
- MCP：创建验收 Key 并仅授权 `customer.requirement.planDraft` + `workspace.guide`，`tools/list` 仅返回已授权 2 个工具且包含新工具 schema；`tools/call customer.requirement.planDraft` 返回复用 `planId`、`planNo`、`reused=true` 与 `designerUrl=/plan/designer?id=<planId>`；`workspace.guide` 包含新工具与流程说明；未授权工具调用被网关拒绝。
- 清理与脱敏：临时验收客户 / 接待 / 需求 / 方案 / 权限测试账号角色 / MCP Key 与工具授权、临时脚本与日志均清理；`python3 scripts/check-content-hygiene.py` 与 `python3 scripts/check-release-privacy.py --verbose`（含补充词）0 命中；公开仓库不含真实客户信息、密钥、内部路径与私有草稿。

## 1.1.7 (2026-12-26)

文案与演示数据合规补丁：统一 OpenAPI `@Schema` 示例、测试、源码注释与表单占位中的非虚构名称，全部改为「大锅小区 / 大锅样板间 / 演示·大锅样板间」或中性占位；全仓复核 README、官网展示页、截图 / WebP、SQL 种子与构建产物；README 与官网展示页去除绝对化、宣传性表述；重写历史并重建仓库，仅保留 v1.1.7 单提交、单标签与单 Release。无新表、无新迁移、无新增依赖、无依赖升级，MCP 工具仍为 60 个。

### 脱敏与文案
- **OpenAPI 与示例值**：`PlanDeliveryRespVO`（方案 / 项目 / 客户名称）、`ProjectDispatchSaveReqVO`（省 / 市 / 区 / 详细地址 / 客户姓名）示例改为虚构名称或中性占位；`PlanAgentService` 演示方案项目名与 `WanshifuSignUtilsTest` 夹具地址统一为「大锅小区」；前端方案查看器注释与库存备注占位同步替换。补充清理其余城市 / 城区 / 公司 / 环境类示例：仓库、账套、辅助核算、供应商与客户导入模板统一为「示例市示例区」「示例科技有限公司」「示例数字科技有限公司」「示例智能科技有限公司」；部门树、FRP 服务端、Agent Key、仓库与部门表单统一为「示例门店」「示例分公司」「示例 frps」「门店助手-演示」「示例总仓」；FMS 测试夹具与相关源码注释中的城市称呼同步改为示例占位，`AGENTS.md`、MCP 引导与 3D 接管指南去除绝对化表述。
- **官网展示页**：`docs/showcase/index.html` 的 `og:description` 与 `meta description` 软化宣传性表述，改为「可本地部署的开源系统」「提供真实界面预览，先了解再部署」；移除「全程可见」「一键切换」「完整业务闭环」「ALL IN ONE」等绝对化或夸大措辞，版本标识同步 v1.1.7；同步部署至 `https://www.cnsymi.cn/open-smart-space/`。
- **README 与文档**：清理绝对化 / 宣传性措辞（如「最多」「最低」「最小 / 最大」「最新」「一键」「完整」等非必要用法），保留可验证的功能说明与数值上限；补充 v1.1.7 说明与安全合规节版本。
- **历史与发布边界**：重写本地 Git 历史，删除并同名重建 GitHub 仓库，仅保留 v1.1.7 单提交、单 `v1.1.7` 标签与单 Release；本地未跟踪私有文档不纳入提交、Release 附件或快照。

### 验证
- 后端：`mvn -B -o -pl yudao-module-saas,yudao-module-fms test`（受影响模块单测）与 `mvn -B -o -DskipTests package` 通过。
- 前端：`frontend/admin` 生产构建通过；截图与官网 WebP 经 Vision OCR 复核旧名称 0 命中。
- 门禁：`scripts/check-content-hygiene.py` 与带补充词的 `scripts/check-release-privacy.py --verbose` 0 命中；全新 clone 复核单提交 / 单标签 / 单 Release、0 PR，源码、历史与文件树无残留名称；公开合集 `symi-daguo/ai` 根 README 的 Open Smart Space 版本同步为 1.1.7。

## 1.1.6 (2026-12-24)

隐私治理与全板块真实数据验证补丁：全历史重写统一提交 / 标签身份为 noreply，并清理具体地址、城市、品牌与个人路径示例；发布隐私门禁升级为覆盖全部分支 / 远程分支 / 标签（不含平台 PR 临时合并 ref）的提交 / 标签元数据与全历史树，支持 `RELEASE_PRIVACY_EXTRA_TERMS` 额外词扫描；按客户 / 接待、产品 / 方案 / 合同、项目 / 采购 / 库存、财务 / 售后、IoT、知识库 / Agent / 看板 / 大屏、品牌 / 组织 / 系统 / 教务、其他前端与稳定性 8 个板块，完成真实前端操作 + 后端 API + PostgreSQL 数据闭环验证，修复 9 项真实缺陷（1 项新建租户阻断、5 项 P2、3 项 P3）。无新表、无新迁移（241 表）、无新增运行时依赖、无依赖升级，MCP 工具仍为 60 个。

### 修复 / 加固
- **新建租户主键冲突（1 项阻断）**：`backend/sql/init/04-seed.sql` 末尾新增通用序列对齐块，按 `*_seq` 对应表将序列 `setval` 到 `MAX(id)`（且不低于起始值），替换原先对 `pg_get_serial_sequence()` 的无效调用（本项目主键由 `@KeySequence` 显式取序列，不是 SERIAL/IDENTITY）。修复前 `system_role_menu_seq` 起始 9100 与种子主键冲突，新建租户在角色授权环节必然报 `duplicate key ... pk_system_role_menu`；修复后真实创建套餐 → 租户→ 默认角色 `900002` / 用户 `241` / 角色菜单 2 行 / 用户角色 1 行均落库，删除并精确清理后基线恢复。本地库已执行同一对齐逻辑，新装由初始化脚本自动生效。
- **方案删除级联与旧分享失效（P2）**：`PlanService.deletePlan` 在同一事务内先级联清理 `plan_share` / `plan_share_receipt` / `plan_share_activity` / `plan_material` / `plan_wall` / `plan_opening` / `plan_doc` / `plan_floorplan_variant`，再删除房间、清单、户型与主表；为 7 个关联 Mapper 增加 `deleteByPlanId` 默认方法。删除后旧分享 token 返回业务错误「这个分享链接不存在，可能已被删除」，不再泄露方案数据。
- **非批次产品批次校验与销售出库标签（P2）**：`StockBatchServiceImpl.validateBatchNo` 在产品未启用批次（`enableBatch != true`）且传入批次号时抛既有 `BATCH_PRODUCT_NOT_BATCH_ENABLED`（`1_110_005_205`），批次弹窗仅列出启用批次的产品，避免库存被拆成无批次出库无法消耗的行；`StockController.sourceTypeLabel` 补 `SOURCE_TYPE_SALE → 销售出库`。
- **虚拟 IoT 实例令牌误判（P2）**：`DeviceServiceImpl.getInstanceRequired` 在令牌 / 地址校验前先放行 `isVirtual` 实例，虚拟实例的同步与状态刷新返回 code=0；真实实例缺少长期令牌仍返回 `1100012002`。
- **知识库未配置大模型安全降级（P2）**：`BuiltinKbAnswerEngine.ask` 将 `requireDefaultLlm()` 纳入降级捕获，未配置可用模型时返回 code=0 与「当前未配置可用的大模型。以下是知识库中检索到的相关内容…」并附带关键词检索结果，不再抛 500 / 业务异常。
- **知识库索引文件名解析（P3）**：`KbIndexService` 解析文档名时按 `doc.getFileType()` 补齐扩展名。
- **大屏公开组件登录态处理（P3）**：`useScreenData.ts` 对公开 widgets / overview / devices 请求加 `silent: true`，免登录 widgets 失败即清理 token、置 `needsToken = true` 并停止后续请求，避免控制台报错与无效请求。
- **客户端断开日志降级（P3）**：`GlobalExceptionHandler.defaultExceptionHandler` 识别 `AsyncRequestNotUsableException` / `ClientAbortException` / `IOException("Broken pipe")` 客户端断开，返回 `null` 并仅记录 debug，不再记 ERROR 或写 `infra_api_error_log`。

### 隐私治理与门禁
- **全历史身份与内容重写**：所有历史 commit 的 author / committer、annotated tag 的 tagger 统一为 `symi-daguo <16847181+symi-daguo@users.noreply.github.com>`；全历史树中具体地址 / 城市 / 品牌 / 个人路径 / 邮箱示例替换为中性占位，公开行政区划与城市坐标数据（`area.csv`、`china.json`、`plan-studio/index.html`）除外。清理 `refs/original`、reflog 并 `git gc --prune=now --aggressive` 后，本地全部历史提交与 23 个 annotated tag 身份唯一为 noreply；远端 `main` 与 31 个 tag 已用 `--force-with-lease` 同步，31 个 Release 均非 draft / prerelease 且元数据无敏感命中。旧 SHA 在 GitHub 平台侧可能仍被缓存为可访问，无法通过仓库 API 清除，已在文档中如实说明。
- **隐私门禁升级**：`scripts/check-release-privacy.py` 增加全部分支 / 远程分支 / 标签（排除平台 PR 临时合并 ref）的提交 author / committer、annotated tag tagger 与提交 / 标签消息邮箱白名单（仅允许 `*@users.noreply.github.com` 与 `noreply@github.com`）；新增环境变量 `RELEASE_PRIVACY_EXTRA_TERMS`（逗号 / 换行分隔）扫描当前全部跟踪文件（公开地理数据除外）与全历史树，仅输出脱敏编号与路径，不回显词本身；`.github/workflows/ci.yml` 的 hygiene job checkout 增加 `fetch-depth: 0`；`docs/content-audit.md` 新增 9.6 历史隐私治理与平台边界，`docs/license-audit.md`、`AGENTS.md` 同步 v1.1.6 复核。

### 全板块真实数据验证
- **8 个板块矩阵全部 PASS**（每类均通过真实前端操作 / 页面路由 + 后端 API + PostgreSQL 回读；测试前缀 `V116A_`–`V116H_`，结束后有效残留 0、种子数据与基线计数恢复）：客户 / 接待 / 转写降级 / 需求单 / 复盘 / 旅程 / 级联与负向校验；产品系列 / 规格 / 套餐 / 改价 / 拼音搜索、方案房间与设计器 / 分享回执 / 导出、合同印章 / 模板 / PDF / 签署 / 验真 / 作废守卫；项目 / 任务 / 派工 / 巡检 / 验收 / 交付、供应商 / 要货转采购 / 入库回写 / 批次 FEFO / 调拨 / 盘点 / 领料；财务收支 / 凭证 / 账簿 / 报表 / 结账 / 10 项设置、售后类型 / 解决方式 / 工单状态机 / 联动凭证；HA 实例 / 设备 / 场景 / 告警 / 3D 空间包 / 墙体 / 绑定 / 变换 / frp / 授权；知识库配置 / 文档 / 检索 / 降级、Agent Key / 策略 / LLM / ASR / OCR 状态、MCP initialize / ping / tools/list / tools/call（60 工具）、工作台 13 接口、大屏分享 token / widgets；品牌白标 / 匿名读取 / 边界校验、部门树 / 板块开关 / 联动 / 个体授权、角色 / 菜单 / 租户套餐 / 租户 / 操作与登录日志、教务默认 404 门控与开启后的课程 / 讲师 / 班级 / 学员 / 报名 / 排课 / 考勤闭环；diagnosis / capture / promo 三个 H5、移动端 390 工作台、3D `/iot/space3d` WebGL、未登录方案分享页（含坏 token 与撤销）、8 个静态 H5 与 5 条菜单外路由。
- **稳定性与回归**：149 条菜单叶子路由逐条进入 + 刷新 + 前进 / 后退，浏览器采集 `console error = 0`、`pageerror = 0`、HTTP ≥ 500 = 0；`/tmp/e2e_v115.js` 105/105 通过（0 失败）；诊断运行内存 server 1.463 GiB / 2 GiB（73.17%，未重启）、PG 77 MiB / 512 MiB、Redis 12 MiB、nginx 10.2 MiB；后端运行态日志无 ERROR 应用异常（客户端断开已降级为 debug）。
- **观察项（未改种子 / 上游语义）**：种子菜单存在 5 条悬空父级（`parent_id` 201 / 318）的 mail / oauth2 / token 叶子，前端不可达，本次仅记录未裁剪种子；`deleteTenant` 仅软删租户行，不级联账号 / 角色 / 关联，保留上游行为并在删除后按租户 id 精确清理验证数据。

### 变更
- **版本与文档**：`VERSION`、`backend/pom.xml`、`backend/yudao-dependencies/pom.xml`、`application.yaml`（`server-version`）、`AgentMcpService` 默认值、7 个前端 `package.json`、`docs/agent-mcp.md`（server-version）升至 1.1.6；README、`AGENTS.md`、`docs/content-audit.md`、`docs/license-audit.md` 同步；未新增 Markdown 文件。
- **数据库与依赖**：无新表、无新迁移，全库仍为 241 张表；不新增运行时依赖、不引入任何依赖升级，MCP 工具仍为 60 个。

### 验证
- 后端：`mvn -B -o -pl yudao-module-saas,yudao-server test` → `yudao-module-saas` **225/225**、`yudao-server` `DocumentationExposureBlockFilterTest` **6/6**；`mvn -B -o -DskipTests package` → 24 模块 BUILD SUCCESS。
- 前端：pnpm 12.18.0 + Node 26，`frontend` / `frontend/admin` / `frontend/apps/diagnosis` 均 `pnpm install --frozen-lockfile` exit 0；admin `pnpm build:prod` 通过（`built in 7.50s`）；diagnosis `pnpm build` 通过（18 modules，`built in 132ms`）。
- 完整性与隐私门禁：`check-content-hygiene.py` 0 命中；`check-release-privacy.py --verbose` 全部分支 / 标签提交 / 23 annotated 标签 / 0 文本 / 0 图片问题；带 14 个补充词运行 `RELEASE_PRIVACY_EXTRA_TERMS` 0 命中；`PG_CONTAINER=oss-local-postgres python3 scripts/verify-schema.py` 241 表 0 diff。
- 安全与部署：临时 prod-profile 直连 16 条敏感路径 + 8 条编码 / 点段变体全部 404 / 400；生产 nginx 模板 11 条敏感路径 404 与安全响应头通过；`docker compose config -q` 与 `deploy/local/verify.sh` 通过。

## 1.1.5 (2026-12-24)

收口补丁：修复设置抽屉主题色块回显与 `THEME_CUSTOM_PARTS` 持久化，自定义头部 / 菜单色刷新后色块回显并与实际颜色一致，修改主色时已自定义菜单选中色按新主色重新推导；`.github/dependabot.yml` 四组生态统一 `open-pull-requests-limit: 0` 关闭自动版本更新 PR，清理 v1.1.4 合并后自动生成的 #17–#20、取消进行中的 run 并删除对应远端分支，开放 PR 数保持 0；修正 CHANGELOG / README 与实际状态不一致的表述。无新表、无新迁移、无新增运行时依赖、无依赖升级，MCP 工具仍为 60 个。

### 修复 / 加固
- **主题设置抽屉色块回显与菜单联动**：`Setting.vue` 补齐 `CACHE_KEY.THEME_CUSTOM_PARTS` 读写，`setHeaderTheme` / `setMenuTheme` 记录 `header` / `menu` 自定义标记；初始化仅在存在对应标记时回显 `THEME_V2` 中当前颜色（`#ffffff` 归一为色块 schema 的 `#fff`），默认主题不误选中任何色块；`setSystemTheme` 在菜单已自定义时按新主色重新推导菜单选中背景与文字颜色（浅色菜单 `mix('#ffffff', primary, 0.9)` + 主色文字，深色菜单 `hexToRGB(primary, 0.35)` + 白色文字，不再硬编码品牌蓝）；`clear()` 同步清理标记与 `THEME_V2` 并恢复默认。`Menu.vue` 菜单颜色 computed 显式依赖主题字段，选色即时反映到实际侧栏；刷新后浅色下色块回显与 `--top-header-bg-color` / `--left-menu-bg-color` 及实际 DOM 背景一致，深色下按既有深色主题覆盖并保留自定义色块回显，切回浅色恢复自定义色。
- **Dependabot 自动 PR 根治**：`.github/dependabot.yml` 四个生态（github-actions / maven / admin npm / frontend npm）统一 `open-pull-requests-limit: 0`，保留生态声明、monthly 计划、minor/patch 分组与忽略 semver-major 配置；按 GitHub 官方语义关闭自动版本更新 PR，依赖升级由维护窗口人工评估，未合入任何依赖升级。关闭 v1.1.4 合并后 Dependabot 自动生成的 #17、#18、#19、#20（统一评论说明本轮发布窗口仅处理安全与稳定性修复，依赖升级留待独立维护窗口人工评估），取消进行中的 run 51510370380，删除全部 `dependabot/*` 远端分支；开放 PR 数为 0，远端仅剩 `main`。
- **文档真实性修正**：README 的 v1.1.4 标题改为“收口补丁”，补充 v1.1.5 段落与验证结果，Dependabot 策略描述与 `open-pull-requests-limit: 0` 保持一致；CHANGELOG 修正 v1.1.4“发布后开放 PR 数保持 0”为真实经过（清理 14 个 PR 后因 Dependabot 自动触发再生成，已在 v1.1.5 关闭并禁用自动 PR），将 v1.1.3“已知边界”改为历史说明“上述两项已在 v1.1.4 应用层与发布链路闭环”。

### 变更
- **版本与文档**：`VERSION`、`backend/pom.xml`、`backend/yudao-dependencies/pom.xml`、`application.yaml`（`server-version`）、`AgentMcpService` 默认值、7 个前端 `package.json`、`docs/agent-mcp.md`（server-version）升至 1.1.5；README、`AGENTS.md`、`docs/license-audit.md` 同步（`v1.1.0–v1.1.5 均无新表`）；未新增 Markdown 文件。
- **数据库与依赖**：无新表、无新迁移，全库仍为 241 张表；不新增运行时依赖、不引入任何依赖升级，MCP 工具仍为 60 个。

### 验证
- 后端：`mvn -B -o -pl yudao-module-saas,yudao-server test` → `yudao-module-saas` **225/225**、`yudao-server` `DocumentationExposureBlockFilterTest` **6/6**，Failures 0 / Errors 0 / Skipped 0；`mvn -B -o -DskipTests package` → 24 模块 BUILD SUCCESS。
- 前端：pnpm 12.18.0 + Node 26，`frontend` / `frontend/admin` / `frontend/apps/diagnosis` 均 `pnpm install --frozen-lockfile` exit 0；admin `pnpm build:prod` 通过（Menu 修复后最终构建 `built in 6.85s`，此前基线 8.31s）；diagnosis `pnpm build` 通过（18 modules，`built in 163ms`）。
- 浏览器实测（Playwright Chromium，日志 `/tmp/v115-e2e/run.log`）：**105/105 通过** —— v1.1.4 的 80 项回归（登录页 1440 / 390 浅 / 深色 AGPL 链接；后台页脚开启；关闭页脚后 `.zz-compliance-bar` 2 链接、浅 / 深对比度 7.40:1 / 12.29:1、390 无溢出、不遮挡内容、点击打开正确 URL、恢复页脚；菜单四组 ARIA 联动与自动展开 / 折叠 / 刷新；全局搜索与最近访问；项目列表 / 总览抽屉 / 客户列表 / 工作台 1440 / 390；未登录跳转与接口 401）全部通过，并新增 25 项主题用例：默认主题 3 个选择器无任何色块选中、无自定义标记；选择头部 `#151515` + 菜单 `#001529` 后 CSS 变量 / DOM 背景即时生效、标记与 `THEME_V2` 持久化、色块 `aria-pressed=true`；改主色 `#ff5c93` 后自定义深色菜单选中背景变为 `rgba(255,92,147,0.35)`、文字 `#ffffff`；切深色（1440 / 390）保留色块回显与标记，深色主题覆盖生效，切回浅色恢复自定义色；刷新后（浅 / 深、1440 / 390）颜色保持且色块回显、改主色仍联动；浅色菜单 `#fff` + 主色 `#009688` 推导 `#e6f5f3` / `#009688`；清除缓存后 `THEME_V2` 与自定义标记清空、恢复默认头部 `#17407f` / 菜单 `#ffffff`、无色块选中；设置抽屉、页脚开关、AGPL 合规条回归通过；0 控制台 / 页面错误、0 个 5xx。
- 应用层安全直连实测（临时 prod-profile 实例 127.0.0.1:48090，不经 nginx）：`/doc.html`、`/doc.html/`、`/doc.html/index.html`、`/webjars/knife4j/4.5.0/css/style.css`、`/swagger-ui.html`、`/swagger-ui`、`/swagger-ui/index.html`、`/v3/api-docs`、`/v3/api-docs/swagger-config`、`/swagger-resources`、`/swagger-resources/configuration/ui`、`/druid`、`/druid/index.html`、`/actuator`、`/actuator/health`、`/actuator/env` 16 条全部真实 HTTP 404；`/%763/api-docs`、`/%25763/api-docs`、`/doc%2ehtml`、`//doc.html`、`/./doc.html`、`/admin-api/../doc.html`、`/DOC.HTML`、`/v3;foo/api-docs` 均 404，`/actuator%2fhealth` 400；`GET /admin-api/saas/brand/get` 200、`POST /admin-api/system/auth/login` code 0 且返回 token。本地 dev（文档开启）直连 `/doc.html`、`/v3/api-docs`、`/swagger-ui/index.html` 均为 200，未误伤。
- 生产 nginx 模板实测（隔离网络 + stub 上游）：`nginx -t` 通过；`/v3/api-docs`、`/swagger-ui`、`/swagger-ui/index.html`、`/swagger-resources`、`/swagger-resources/configuration/ui`、`/doc.html`、`/webjars/knife4j/4.5.0/css/style.css`、`/actuator`、`/actuator/health`、`/druid`、`/druid/index.html` 11 条全部 404；`/admin-api/saas/brand/get` 200、SPA `/` 200、`/healthz` 200、HTTP `/` 301；响应头含 `server: nginx`（无版本）、`x-content-type-options: nosniff`、`x-frame-options: SAMEORIGIN`、`referrer-policy: strict-origin-when-cross-origin`、`strict-transport-security: max-age=31536000`。`docker compose config -q`（prod dummy env 与 local）均 exit 0。
- 门禁：`python3 scripts/check-content-hygiene.py` 0 命中；`python3 scripts/check-release-privacy.py` 0 文本 / 0 图片元数据问题；`PG_CONTAINER=oss-local-postgres python3 scripts/verify-schema.py` 241 表 0 diff；`bash deploy/local/verify.sh` PASS；`python3 scripts/check-upstream.py` exit 0。

## 1.1.4 (2026-12-24)

收口补丁：AGPL 源代码 / 许可入口与页脚开关解耦；接口文档与监控路径在应用层直接 404（不再只依赖 nginx 边缘规则）；Dependabot 策略首次收敛并清理开放 PR（合并后自动再次生成的问题已在 v1.1.5 关闭自动 PR 并清理）。无新表、无新迁移、无新增运行时依赖、无依赖升级，MCP 工具仍为 60 个。

### 修复 / 加固
- **AGPL 入口与页脚开关解耦**：抽出 `SourceLicenseLinks` 组件复用 `sourceUrl.ts`；登录页、后台页脚与合规信息条共用同一入口。后台布局设置关闭页脚后，页面底部仍渲染一条不显眼的合规信息条（保留 `--app-footer-height` 布局与滚动，不遮挡内容），白标与页脚开关均无法隐藏“源代码 / AGPL-3.0 许可”链接。
- **应用层接口文档 / 监控路径封堵**：新增 `DocumentationExposureBlockFilter`（`yudao-server`），当 `knife4j.enable=false` 或 `springdoc.api-docs.enabled=false` / `springdoc.swagger-ui.enabled=false` 任一关闭时，在 Spring Security / DispatcherServlet 之前直接对 `/doc.html`、`/swagger-ui.html`、`/swagger-ui/**`、`/v3/api-docs/**`、`/swagger-resources/**`、`/webjars/**`、`/druid/**`、`/actuator/**` 返回真实 HTTP 404（避免未映射路径被全局异常处理器包装为 HTTP 200 + 业务码 404）；匹配前对请求路径剥离上下文、最多 3 轮百分号解码、统一分隔符、移除矩阵参数与点段、合并重复斜杠并转小写，封堵编码 / 双重编码 / `..` / 大小写 / 矩阵参数绕过；文档开启（默认本地 / 开发配置）不拦截，`/admin-api/**` 与静态资源不受影响。补充 `DocumentationExposureBlockFilterTest` 6 个单测；生产 nginx 模板同步补齐 `/webjars`、`/swagger-resources` 404 规则，保留边缘兜底。
- **Dependabot 低噪音策略**：`.github/dependabot.yml` 收敛为 github-actions / maven / admin npm / frontend npm 四组，`schedule.interval: monthly`、`open-pull-requests-limit: 1`，保留 minor/patch 分组并统一忽略 semver-major；清理 v1.1.3 发布后生成的 14 个开放 Dependabot PR（#2–#15）及对应远端分支；v1.1.4 合并后 Dependabot 自动生成的 #17–#20 已在 v1.1.5 全部关闭，并将四组生态改为 `open-pull-requests-limit: 0` 关闭自动版本更新 PR。
- **布局设置抽屉与主题持久化修复**：`Setting.vue` 原先引用已不存在的 `appStore.getCustomThemeParts` / `setHeaderTheme` / `setMenuTheme`，生产构建下 setup 抛错被 Vue 静默吞掉导致点击设置按钮无反应；补齐本地浅色判断与头部 / 菜单主题写入后抽屉可正常打开，页脚开关可真实操作。同时统一主题缓存读写键为 `THEME_V2`（原先读取 `THEME_V2`、写入 `theme`），设置抽屉修改头部 / 菜单主题后刷新可正确恢复，清空缓存同时删除新旧键。

### 变更
- **版本与文档**：`VERSION`、`backend/pom.xml`、`backend/yudao-dependencies/pom.xml`、`application.yaml`（`server-version`）、`AgentMcpService` 默认值、7 个前端 `package.json`、`docs/agent-mcp.md`（server-version）升至 1.1.4；README、`AGENTS.md`、`SECURITY.md`、`docs/license-audit.md` 同步；未新增 Markdown 文件。
- **数据库与依赖**：无新表、无新迁移，全库仍为 241 张表；不新增运行时依赖、不引入任何依赖升级，MCP 工具仍为 60 个。

### 验证
- 后端：`mvn -B -o -pl yudao-module-saas,yudao-server test` → `yudao-module-saas` **225/225**、`yudao-server` `DocumentationExposureBlockFilterTest` **6/6**，Failures 0 / Errors 0 / Skipped 0；`mvn -B -o -DskipTests package` → 24 模块 BUILD SUCCESS，jar 含 `DocumentationExposureBlockFilter`。
- 前端：pnpm 12.18.0 + Node 26，`frontend` / `frontend/admin` / `frontend/apps/diagnosis` 均 `pnpm install --frozen-lockfile` exit 0；admin `pnpm build:prod` 通过（5081 modules，`built in 8.62s`）；diagnosis `pnpm build` 通过（18 modules，`built in 125ms`）。
- 应用层安全直连实测（临时 prod-profile 实例，独立端口，不经 nginx）：`/doc.html`、`/doc.html/`、`/doc.html/index.html`、`/webjars/knife4j/4.5.0/css/style.css`、`/swagger-ui.html`、`/swagger-ui`、`/swagger-ui/index.html`、`/v3/api-docs`、`/v3/api-docs/swagger-config`、`/swagger-resources`、`/swagger-resources/configuration/ui`、`/druid`、`/druid/index.html`、`/actuator`、`/actuator/health`、`/actuator/env` 16 条全部真实 HTTP 404；编码 / 双重编码 / 点段 / 重复斜杠 / 大小写 / 矩阵参数变体 `/%763/api-docs`、`/%25763/api-docs`、`/doc%2ehtml`、`//doc.html`、`/./doc.html`、`/admin-api/../doc.html`、`/DOC.HTML`、`/v3;foo/api-docs` 均 404，`/actuator%2fhealth` 由容器直接 400（未进入业务）；`GET /admin-api/saas/brand/get` 200、`POST /admin-api/system/auth/login` code 0。本地 dev 直连 `/doc.html`、`/v3/api-docs`、`/swagger-ui/index.html` 保持 200。生产 nginx 模板：`nginx -t` 通过，11 条敏感路径全部 404，`/admin-api` 200、`/healthz` 200、HTTP `/` 301，响应头含 `server: nginx`（无版本）、`x-content-type-options: nosniff`、`strict-transport-security: max-age=31536000`；`docker compose config -q` exit 0。
- 浏览器实测（Playwright Chromium，日志 `/tmp/v114-e2e/run.log`）：**80/80 通过** —— 登录页 1440 / 390 浅色 / 深色 AGPL 链接；后台页脚开启；在布局设置抽屉实际关闭页脚后 `.footer__links` 卸载、`.zz-compliance-bar` 渲染 2 链接，1440 / 390 浅 / 深色下链接可见、命中测试可点击且在视口内、href / target / rel 正确、对比度浅色 7.40:1 / 深色 12.29:1、与内容不重叠并保持 `--app-footer-height` 50px 占位、无横向溢出、点击打开正确 URL、恢复页脚；菜单四组 ARIA 联动与自动展开 / 折叠 / 刷新、全局搜索与最近访问、项目列表 / 总览抽屉 / 客户列表 / 工作台 1440 / 390、未登录跳转与接口业务码 401；设置抽屉头部主题选择写入 `THEME_V2` 并在刷新后保持；0 控制台 / 页面错误、0 个 5xx。
- 门禁：`python3 scripts/check-content-hygiene.py` 0 命中；`python3 scripts/check-release-privacy.py` 0 文本 / 0 图片元数据命中；`PG_CONTAINER=oss-local-postgres python3 scripts/verify-schema.py` 241 表 0 diff；`bash deploy/local/verify.sh` PASS；`python3 scripts/check-upstream.py` exit 0。
- 仓库治理：v1.1.3 后生成的 Dependabot PR #2–#15 全部关闭并删除对应远端分支，开放 PR 数为 0。

## 1.1.3 (2026-12-24)

安全纵深、AGPL 源代码入口与发布供应链补丁：生产模板关闭接口文档与敏感监控端点、密钥类配置改为环境变量 fail-closed；登录页与后台页脚提供固定 AGPL-3.0 §13 源代码 / 许可入口；侧栏进入分组路由自动展开；CI 增加隐私门禁、最小权限与 Action SHA 固定，新增 Dependabot 与每周只读上游检查；补充隔离备份恢复演练与密钥轮换说明。无新表、无新迁移、无新运行时依赖，MCP 工具仍为 60 个。

### 新增
- **生产模板安全纵深**：`deploy/prod/config/application-prod.yaml` 关闭 `springdoc`（api-docs / swagger-ui）与 `knife4j`，Actuator 仅暴露 `health` 且 `show-details: never`；`yudao.captcha.enable` 由 `CAPTCHA_ENABLE` 控制（默认 `false`），`mybatis-plus.encryptor.password` 与 `yudao.api-encrypt.*` 由 `MYBATIS_ENCRYPTOR_PASSWORD`、`API_ENCRYPT_ENABLE`、`API_ENCRYPT_REQUEST_KEY`、`API_ENCRYPT_RESPONSE_KEY` fail-closed 覆盖（不改基础 `application.yaml`）；`docker-compose.yml` 透传并写入 `deploy/.env.example`。
- **nginx 边缘防护**：`server_tokens off`；HTTPS 增加 HSTS `max-age=31536000`（不含 includeSubDomains / preload）；`/v3/api-docs`、`/swagger-ui`、`/doc.html`、`/actuator`、`/druid` 使用 `^~` 前缀显式返回 404；静态资源 location 重复声明安全头，避免 `add_header` 继承被重置。
- **AGPL-3.0 §13 源代码入口**：新增 `frontend/admin/src/utils/sourceUrl.ts`，登录页页脚与后台页脚固定展示“源代码 / AGPL-3.0 许可”链接（`target="_blank" rel="noopener noreferrer"`），默认指向公开仓库与 `LICENSE`，可用 `VITE_APP_SOURCE_URL` 覆盖（去尾斜杠、非法值回退默认）；白标配置不能隐藏入口；登录页浅色链接提高对比度（≥4.5:1），390 宽度不隐藏、无横向溢出。
- **侧栏分组自动展开**：`menuGroups.ts` 新增 `findGroupKeyByPath()`；进入分组路由（含 `meta.activeMenu`）时自动展开对应分组并写回 `symi.menu.group-collapsed`；同一路由手动折叠后用内存抑制表保持收起不反弹，路由变化清理抑制，离开后重新进入会再次自动展开；分组按钮补充 `aria-expanded` / `aria-controls`，列表 `id` 对应，折叠时不移除列表容器。
- **CI 与供应链检查**：`.github/workflows/ci.yml` 顶层 `permissions: contents: read`，hygiene job 增加 `scripts/check-release-privacy.py`；checkout / setup-java / pnpm-action-setup / setup-node 固定到完整 commit SHA；admin 与 diagnosis 安装改为 `pnpm install --frozen-lockfile`；新增 `.github/dependabot.yml`（Actions / Maven / npm 周检分组）与 `.github/workflows/upstream-check.yml`（每周 cron + 手动触发，只读运行 `scripts/check-upstream.py` 并写 Actions Summary）；`docs/upstream-sync.md` 补充定时检查说明。`backend/pom.xml` 增加 `aliyun-public` 仓库仅用于解析 Maven Central 未收录的 `com.github.promeg:tinypinyin:2.0.3`（Apache-2.0，不改依赖版本），修复 GitHub Actions 后端依赖解析；`setup-node` 多 lockfile 缓存路径改为多行字符串，通过 workflow 语法校验。
- **备份恢复演练与密钥轮换文档**：`deploy/prod/README.md` 新增隔离恢复演练步骤（临时 pgvector 容器 / 独立端口与卷、恢复后校验 241 表与 `admin` / `brand_config`、清理）和密钥与轮换说明；`docs/deployment.md`、`deploy/prod/init-db.sh` 表数量统一为 241。

### 变更
- **版本与文档**：`VERSION`、`backend/pom.xml`、`backend/yudao-dependencies/pom.xml`、`application.yaml`（`server-version`）、`AgentMcpService` 默认值、7 个前端 `package.json`、`docs/agent-mcp.md`（server-version）升至 1.1.3；README、`AGENTS.md`（v1.1.3 接入说明）、`SECURITY.md`、`docs/license-audit.md` 同步。
- **数据库与依赖**：无新表、无新迁移，全库仍为 241 张表；无新增运行时依赖，MCP 工具仍为 60 个。

### 验证
- 后端：`mvn -B -o -pl yudao-module-saas test` → **Tests run: 225, Failures: 0, Errors: 0, Skipped: 0**，BUILD SUCCESS；`mvn -B -o -DskipTests package` → 24 模块 BUILD SUCCESS。
- 前端：pnpm 12.18.0 + Node 26，`frontend/admin` 与 `frontend` workspace `pnpm install --frozen-lockfile` 均 exit 0（Lockfile is up to date）；admin `pnpm build:prod` 通过（5078 modules transformed，`built in 10.31s`）；diagnosis 构建通过（18 modules transformed，155ms）。
- 生产模板实测（隔离临时资源，日志 `/tmp/oss-sec-test/`）：`docker compose config -q` exit 0；自签证书临时 nginx `nginx -t` syntax ok，`/v3/api-docs`、`/swagger-ui`、`/swagger-ui/index.html`、`/doc.html`、`/actuator`、`/actuator/health`、`/druid`、`/druid/index.html` 均 404，`/admin-api/saas/brand/get` 200、SPA `/` 200、`/healthz` 200、HTTP `/` 301；响应头含 `server: nginx`（无版本）、`x-content-type-options: nosniff`、`strict-transport-security: max-age=31536000`。隔离备份恢复演练从本地演示库只读 dump 恢复到临时 pgvector 容器，`restore exit=0`，源与恢复库均 241 表、`admin` / `brand_config` 校验通过；临时 prod-profile 实例（独立 PG / Redis / 端口，Java 25）启动成功、0 ERROR，应用层接口文档与 Actuator 均为框架 404，`CAPTCHA_ENABLE=false` 时登录返回 token；临时资源已全部清理。
- 浏览器实测（Playwright Chromium，日志 `/tmp/v113-e2e/run.log`）：**51/51 通过** —— 登录页 / 后台页脚源代码与 AGPL 链接（href、`target`、`rel`、可见、浅色对比度 4.81:1、深色 7.10:1、1440 / 390 无横向溢出）、菜单四组 ARIA 联动与默认展开、全局搜索 SPA 跳转与最近访问字段、手动折叠同路由不反弹、离开后重新进入自动展开、刷新自动展开、非当前分组折叠跨刷新保持、项目列表 / 总览抽屉 / 客户列表 / 工作台 1440 与 390 回归、未登录访问页面跳转登录且接口返回业务码 401；0 控制台 / 页面错误。
- 门禁：`python3 scripts/check-content-hygiene.py` 0 命中；`python3 scripts/check-release-privacy.py` 0 文本 / 0 图片元数据命中；`PG_CONTAINER=oss-local-postgres python3 scripts/verify-schema.py` PASS；`bash deploy/local/verify.sh` PASS；`python3 scripts/check-upstream.py` exit 0。
- 后续闭环（历史说明）：上述两项已在 v1.1.4 应用层与发布链路闭环 —— `DocumentationExposureBlockFilter` 在应用层对 Knife4j `/doc.html` 等路径直接返回真实 HTTP 404，nginx 模板补齐 `/webjars`、`/swagger-resources` 边缘规则，prod 配置继续作为双保险。

## 1.1.2 (2026-12-23)

数据权限残余风险清零与开源合规审计补丁：收紧空部门 / SELF / 未挂部门边界，补齐客户 / 凭证直链与 saas 全模块数据范围，修复组织树被框架部门规则二次裁剪与成员负荷跨部门成员泄露；新增空部门回填脚本、发布隐私门禁，完成许可证离线复核与图片元数据扫描。无新表、无新迁移、无新依赖，MCP 工具仍为 60 个。

### 新增
- **数据范围原始 SQL 描述符**：`DeptScopeUtils.RawScope(deptIds, ownerId, selfOnly)` / `resolveRawScope()`，统一区分 ALL（`deptIds=null`）/ DEPT_SUB（本部门及下级）/ SELF（仅本人）；`resolveScopeDeptId` 未挂部门非超管固定返回 `0L`（dept 0 子树），传任何 `deptId` 均收束。
- **空部门回填脚本**：`scripts/backfill-empty-dept.sql`（幂等、`BEGIN/COMMIT`、前后统计、`:target_dept_id` 可配、排除 `system_users`、含回滚说明）；本地演示库已将 `mkt_campaign` 4 行、`prj_delivery_check` 3 行回填到 dept 100，业务表空部门归零。
- **发布隐私门禁**：`scripts/check-release-privacy.py`（7 类文本规则 + 栅格图片 EXIF / GPS / 软件 / 文本元数据；`--root/--verbose/--help`，退出码 0/1/2）。
- **数据范围审计文档**：新增 `docs/data-scope-audit.md`（逐域矩阵、空部门 / SELF / 未挂部门口径、回填记录、残余低风险与测试覆盖）。

### 修复 / 加固
- **空部门（`dept_id IS NULL`）**：`assertSameDept(null)` 非 ALL 一律拒绝并提示管理员回填部门；`FinanceBalanceServiceImpl.assertBalanceDeptAllowed` 不再提前放行 null；客户 / 接待 / 预约 / 方案 / OCR / 库存 / 采购 / 搜索（`GlobalSearchServiceImpl.isDeptVisible` 空部门仅超管可见）同口径。
- **全模块直链与分页**：库存销售单 / 出货单 / 盘点单分页按客户 / 项目 / 仓库锚点部门子查询收束，SELF 按 `salesman_id / out_operator_id / operator_id` 收窄；仓库列表 / 下拉按子树、`getWarehouse` 直读 `assertSameDept`（`WAREHOUSE_DEPT_NO_PERMISSION 1_100_006_005`）；采购合同 / 请购 / 备货直链补 `assertSameDept`（`CONTRACT_DEPT_NO_PERMISSION 1_110_005_313`、`REQUISITION_DEPT_NO_PERMISSION 1_110_005_014`、`STOCK_PREP_DEPT_NO_PERMISSION 1_110_005_113`）；项目验收 / 派工 / 巡检子记录（含签署人电话 / 签字照片 / 地址）按归属项目收束（`PROJECT_DEPT_FORBIDDEN 1_100_005_012`）并补分页锚点子查询；出货单直读 `projectId` 为空或项目不存在时按空部门拒绝（非超管不跳过锚点）；接待衍生读取 `getRequirement / getTranscripts / getCustomerJourney` 经上游守卫回归覆盖。
- **SELF 与未挂部门**：SELF 不退化为部门子树；有归属人列的表（客户 `owner_id`、项目 `manager_id`、销售 / 出货 / 盘点 / 统计 / 日历 / 提醒）按 `ownerId` 收窄，无归属人列 SQL `1=0` 或 Service 返回空 / 0；`CustomerMapper` / `ProjectMapper` 列表 SELF 仅本人；未挂部门账号查询收束 `dept 0`、写入抛配置缺失，工作台顶层 `StatsWorkbenchRespVO.warning` 返回「账号未分配所属部门」提示，指标 / 待办 / 告警 / 成员负荷安全空集；AgentChat 复用已收窄 Service，越权 / 空部门安全跳过；全局搜索任务 `ProjectTaskSearchMapper` 改用 `resolveRawScope()` 透传 `selfOnly / ownerId`（SQL `t.owner_id = #{ownerId}`），SELF 不再跨项目检索任务。
- **组织树与成员负荷**：`DeptTreeServiceImpl` 树 / 概览 / 详情 / 成员 / 下级 / 内部展开读接口统一 `@DataPermission(enable=false)` 后按 `visibleDeptIds()` 手动裁剪，避免框架部门规则二次过滤导致 DEPT_SUB 丢掉下级部门；`getOverview` 超管全量、DEPT_SUB 走 `selectOverviewScoped(visible)`、SELF / 未挂部门不下发全租户计数且未分配人数置 0；成员负荷与任务明细在 DEPT_SUB 下同时按 `prj_project.dept_id` 与 `system_users.dept_id` 收束，未挂部门成员不再出现。
- **合规 / 隐私 / 安全文档**：重写 `SECURITY.md`（支持 1.1.x、GitHub Security Advisory 私密报告、部署者安全隐私清单、遥测 / 认证免责声明）；更新 `NOTICE`、`docs/license-audit.md`（前后端离线许可复核结论）、`docs/content-audit.md` 第 9 节（文本扫描、11 张截图人工复核、50 张图片元数据扫描）。

### 变更
- **版本与文档**：`VERSION`、`backend/pom.xml`、`backend/yudao-dependencies/pom.xml`、`application.yaml`（`server-version`）、`AgentMcpService` 默认值与 7 个前端 `package.json` 升至 1.1.2；README、`AGENTS.md`（§7）、`docs/modules.md`（1.1.2 段）、`docs/architecture.md`、`docs/agent-mcp.md`、`docs/3d-space-package.md` 同步。
- **数据库**：无新表、无新迁移，全库仍为 241 张表。
- **测试**：`yudao-module-saas` 测试类由 39 个增至 53 个，`mvn -B -o -pl yudao-module-saas test` 225/225 通过（基线 192，本轮新增 / 扩充覆盖客户、预约、方案、库存单据、OCR、工作台、组织树、AgentChat、余额、仓库、采购子单、项目子记录、SELF RawScope 等）。

### 验证
- 后端：`mvn -B -o -pl yudao-module-saas test` → **Tests run: 225, Failures: 0, Errors: 0, Skipped: 0**，BUILD SUCCESS；`mvn -B -o -DskipTests package` → 24 模块 BUILD SUCCESS；本地 `oss-local-server` 重建为 v1.1.2 jar 后健康。
- 管理端：`pnpm build:prod` 通过（5982 modules transformed，`built in 9.10s`，日志 `/tmp/v112_admin_build_final.log`）。
- Playwright（Chromium）**116/116 通过**（日志 `/tmp/v112_e2e.log`）：桌面回归、看板拖拽回滚 / 持久化、全局搜索最近访问、移动端 390 / 768（含施工矩阵单操作自适应与多操作容器内横向滚动）、无财务权限降级、DEPT_SUB / SELF / 未挂部门三类受限账号（跨门店 / 空部门直链拒绝、列表 / 搜索隔离、组织树子树与概览、SELF 工作台 / 日历仅本人、成员负荷不含未挂部门成员、未挂部门 warning 与 dept 0 数据）；0 控制台错误（除故意 abort）、0 个 5xx。
- 门禁：`python3 scripts/check-content-hygiene.py` 0 命中；`python3 scripts/check-release-privacy.py` 0 文本 / 0 图片元数据命中；`PG_CONTAINER=oss-local-postgres python3 scripts/verify-schema.py` 0 diff；`bash deploy/local/verify.sh` PASS。
- 验收后清理：E2E 测试账号 / 门店 / 角色 / 客户 / 项目 / 任务 / 凭证 / 接待 / 方案 / 菜单授权与临时 `saas.data-permission.self-scope-roles` 本地配置已清理还原；Redis 菜单与部门缓存已失效；演示库 `system_users` 仅保留 admin（1 条）。

## 1.1.1 (2026-12-23)

数据权限与权限体验补丁：工作台 / 全局搜索 / 项目读写的部门数据范围收束、跨门店越权拦截、无财务权限降级、全局搜索最近访问与 390 / 768 移动端真实体验。无新表、无新迁移、无新依赖，MCP 工具仍为 60 个。

### 新增
- **统一部门数据范围解析**：`DeptScopeUtils` 新增 `resolveRawDeptScope()` / `resolveRawDeptScope(Long)` 与 `ensureNonEmpty`：全部数据且未筛选时返回 `null`（不限）；全部数据带部门筛选、本部门及以下、仅本部门、仅本人分别解析为本部门 / 下级子树，未挂部门退化到 `dept 0` 子树，保证结果非空；修复 `DeptTreeServiceImpl.getDescendantIds` 受框架部门数据权限过滤导致非超管丢失下级部门的问题（`@DataPermission(enable = false)`）。
- **工作台与月历按部门收束**：`WorkbenchMapper` 24 个查询与 `WorkbenchCalendarMapper.selectMonthEvents` 全部增加 `deptIds` 参数绑定；直接有 `dept_id` 的表按本列过滤，`prj_task` / `biz_dispatch_order` 经归属项目、`stock_sale_order` / `stock_balance` 经仓库、`stock_project_out` 经项目收束，公开产品与品类不误加部门条件；`WorkbenchServiceImpl` 6 个入口与 `SaasReminderServiceImpl` 3 处调用透传范围。
- **全局搜索任务范围与可见名称**：`ProjectTaskSearchMapper` 改为脚本 SQL JOIN `prj_project p` 按 `p.dept_id` 收束；`GlobalSearchServiceImpl` 增加读侧 `isDeptVisible`，只回填当前账号可见的客户 / 项目名称；权限码仍为客户 / 接待 `saas:customer:query`、项目 / 任务 `saas:project:query`、产品 `saas:product:query`，手机号脱敏、ID 字符串化与 `limit` 1..20 保持。
- **项目读写越权校验**：`ProjectServiceImpl` 的项目详情 / 任务矩阵 / 总览 / 更新 / 状态变更 / 删除 / 批量删除 / 任务状态变更全部校验部门子树，`getMyTaskList` 剔除不可见项目任务；新增业务错误 `ProjectErrorCode.PROJECT_DEPT_FORBIDDEN = 1_100_005_012`「无权操作其他门店的项目或任务」，跨门店直链与写操作返回业务错误而非 500。
- **工作台无财务权限降级**：无 `saas:finance:voucher:query` 时不请求凭证明细接口，趋势抽屉保留当日营收 / 回款汇总并提示「当前账号无财务凭证查看权限，仅展示当日汇总」；无 `saas:agent:chat:query` 时不拉取会话历史与日历对话角标、不展示跳转对话记录入口，避免 403 提示；工作台下钻 / 成员负荷 / 告警抽屉统一 `append-to-body` 挂载到视口层（修复抽屉落到页面下方的定位缺陷）。
- **全局搜索「最近访问」**：空关键词显示最近访问，固定 `localStorage` 键 `symi.global-search.recent`，每项仅存 `type / title / route`，不存副标题或手机号；最多 5 条、按路由去重、最新在前、可清空；失效路由、404 兜底路由与当前账号不可达页面自动过滤；与搜索结果共用 ↑↓ / Enter / Esc / Tab 键盘与 ARIA 语义。
- **移动端 390 / 768 体验**：工作台 KPI 在窄屏两列、说明换行不折断词；全局搜索窄屏全屏；项目列表 390 单列 / 768 两列、表格受控；总览抽屉、施工矩阵、表单与签约弹窗宽度受控；看板、时间轴、矩阵保持最小可读宽度并在容器内横向滚动，不撑破页面；任务状态菜单修复 `:command` 传参（此前为 `:value` 导致状态 `NaN`），支持键盘菜单与触屏移动；看板列拖放区域填满列高；操作链接与行点击目标不小于 40px。

### 变更
- **测试与构建**：新增 `DeptScopeUtilsRawScopeTest`（6）、`ProjectTaskSearchMapperScopeTest`（2）、`ProjectScopeGuardTest`（6）、`MyBatisScriptXmlTest`（1，防 `@Select` 脚本 XML 比较符未转义导致启动失败）、`DeptTreeServiceImplPermissionTest`（1），更新 `ProjectOverviewServiceImplTest`（4）；`mvn -B -o -pl yudao-module-saas test` 158/158 通过；`mvn -B -o -DskipTests package` 24 模块 BUILD SUCCESS；admin 生产构建通过。
- **文档与版本**：`VERSION`、`backend/pom.xml`、`backend/yudao-dependencies/pom.xml`、`application.yaml`、`AgentMcpService` 默认值与 7 个前端 `package.json` 升至 1.1.1；README、`AGENTS.md`（§7）、`docs/modules.md`、`docs/content-audit.md`、`docs/license-audit.md`、`docs/architecture.md`、`docs/agent-mcp.md`（server-version）、`docs/3d-space-package.md` 同步；README 新增 `preview-mobile-workbench.png`。
- **数据库**：无新表、无新迁移，全库仍为 241 张表；`verify-schema.py` 0 diff。

### 验证
- 真实受限账号（无财务凭证权限、仅可见本部门及下级）接口验证 `ALL SCOPE ASSERTIONS PASS`：今日回款只合计本部门及下级、项目列表仅 2 条、全局搜索不返回其他门店实体且手机号脱敏、跨门店项目详情 / 矩阵 / 总览 / 更新 / 状态 / 删除 / 批量删除与任务状态均返回业务码 `1100005012`，同门店正常返回 0。
- Playwright（Chromium）83/83 通过：原 27 项桌面回归 + 全局搜索最近访问（空态、6 次访问截断 5、去重、仅三字段、无原手机号、刷新持久化、Enter 键盘打开、清空、不可达页面 / 无效路由过滤）+ 看板拖拽失败回滚与成功持久化 + 移动端 390 / 768（无横向溢出、KPI 两列、项目卡片单列 / 两列、搜索全屏、抽屉与矩阵受控宽度、看板 / 时间轴 / 矩阵容器内横向滚动、任务状态键盘移动）+ 无财务权限降级（无凭证明细请求、无错误态、汇总 444.44、0 个 401/403 响应、无权限提示刷屏）+ 受限账号搜索隔离与跨门店直链优雅拒绝；0 控制台错误（除故意 abort 的失败注入）、0 个 5xx。
- `python3 scripts/check-content-hygiene.py` 0 命中；`PG_CONTAINER=oss-local-postgres python3 scripts/verify-schema.py` 0 diff；`bash deploy/local/verify.sh` PASS。
- 验收后清理：临时测试门店 / 角色 / 账号 / 客户 / 项目 / 任务 / 凭证 / 品类 / 方案与菜单授权、Redis 缓存已清理；文档不记录测试账号、密码或令牌。

## 1.1.0 (2026-12-23)

优秀后台 UI 原则融合版（中版本）：壳层四组导航与 `⌘/Ctrl+K` 全局搜索、经营工作台当前项目主卡与图表下钻、项目卡片总览 / 总览抽屉 / 任务看板拖拽 / 交付时间轴。无新表、无新迁移、无新依赖，MCP 工具仍为 60 个。

### 新增
- **壳层与导航**：侧栏按「经营增长 / 履约交付 / 资产与知识 / 组织与系统」四组组织（组内无可见菜单自动隐藏），组折叠状态写 `localStorage`，侧栏整体折叠状态持久化且移动端不写缓存；顶栏搜索入口接入全局命令面板。
- **全局搜索**：`GET /admin-api/saas/search/global?keyword=&limit=`，覆盖客户 / 接待 / 项目 / 任务 / 产品；按权限码（`saas:customer:query` / `saas:project:query` / `saas:product:query`）与部门数据范围过滤，产品区分本租户与公开产品，手机号脱敏、ID 字符串化、`limit` 夹取 1..20；前端支持 `⌘/Ctrl+K`、↑↓ / Enter / Esc、Tab 焦点圈闭、防抖与错误重试；客户 / 产品 / 接待 `?id=`、项目 `?overview=`、任务 `?overview=&tab=timeline` 直达。
- **经营工作台**：首屏当前项目主卡（`currentProject`，无在建项目显示空态）、紧凑 KPI、成员负荷面板与任务明细抽屉（`GET /saas/stats/workbench/member-workload`、`member-workload/tasks?userId=`）、趋势 / 品类图表可点击下钻（`GET /saas/stats/workbench/category-detail?name=` 按近 90 天已签约方案返回真实明细；当日凭证列表复用 `GET /saas/finance/voucher/page`）；待办与告警跳转携带筛选 query，客户 / 售后 / 采购 / 库存 / 项目目标页落地读取并应用筛选。
- **项目管理**：默认卡片总览（可切表格并记忆偏好），卡片展示封面线稿 / 经理 / 交付日 / 进度 / 下一项待办；总览抽屉整合阶段摘要、任务看板（三列、拖拽、键盘移动菜单、乐观更新失败回滚、同任务锁）与交付时间轴（真实项目 / 任务起止日期，缺日期归入未排期）；保留 8×5 施工矩阵并补充项目上下文；新增 `GET /saas/project/overview?projectId=`；项目分页支持 `signStatus`；`coverUrl` 为空使用程序化品牌线稿。
- **视觉与可访问性**：新增 `symi-tokens.css`（品牌蓝 `#2157ac`、暖中性表面与圆角阴影变量、深色回退、`prefers-reduced-motion`）；搜索面板 ARIA combobox / listbox 语义；各面板保留加载 / 空 / 错误 / 重试 / 禁用态。

### 变更
- **文档与版本**：`VERSION`、`backend/pom.xml`、`backend/yudao-dependencies/pom.xml`、`.flattened-pom.xml`、7 个前端 `package.json`、`application.yaml`、`AgentMcpService` 默认值升至 1.1.0；README、`AGENTS.md`（§7）、`docs/modules.md`（1.1.0 段）、`docs/content-audit.md`（第 7 节）、`docs/license-audit.md`、`docs/architecture.md`、`docs/agent-mcp.md`（server-version）同步；README 更新 `preview-dashboard.png` 并新增 `preview-global-search / preview-project-overview / preview-project-board / preview-project-timeline / preview-project-cards.png`。
- **数据库**：无新表、无新迁移，全库仍为 241 张表；`verify-schema.py` 0 diff。

### 验证
- `mvn -B -o -pl yudao-module-saas test`：142/142 通过（新增 `GlobalSearchServiceTest` 7、`WorkbenchWorkloadTest` 8、`ProjectOverviewServiceImplTest` 4）；`mvn -B -o -DskipTests package` BUILD SUCCESS。
- admin 生产构建通过；本地栈（`http://127.0.0.1:28081`）重启后端后 Playwright Chromium 27/27 通过：登录与侧栏四组折叠持久化、工作台当前项目主卡 / 趋势凭证 / 品类明细 / 成员负荷任务下钻、项目总览 / 看板 / 时间轴、`⌘+K` 全局搜索并直达客户、卡片 / 表格切换、看板拖拽失败回滚（路由 abort）与成功持久化（刷新后计数一致）、产品 / 项目直达路由、待办目标页 query、1440 / 1920 / 390 宽度无横向溢出、0 控制台错误（除故意注入的失败请求）与 0 个 5xx。
- `python3 scripts/check-content-hygiene.py` 0 命中；`PG_CONTAINER=oss-local-postgres python3 scripts/verify-schema.py` 0 diff；`bash deploy/local/verify.sh` PASS。
- 验收后清理：临时演示项目 / 任务 / 成员 / 凭证 / 品类 / 方案与历史聊天测试残留已清理；README 截图仅含中性演示数据与脱敏占位号码。

## 1.0.25 (2026-12-23)

全链路闭环版：门店手机语音采集 → 云服务器/电脑 ASR → 客户/项目上下文 → MCP 专业问答 → 问答归档与长期溯源。

### 新增
- **门店手机语音采集页 `/capture/`**：移动端优先静态单页（随 admin 构建发布）：登录（tenant-id=1）→ 选择接待或用「客户姓名 + 手机号」快捷新建（后端按手机号自动匹配同门店已有客户）→ `MediaRecorder` 录音或选择音频文件 → 上传转写 → 在线校对保存；非 HTTPS（非 localhost）时明确提示改用文件选择，不静默失败。
- **音频直传转写接口**：`POST /admin-api/saas/customer/reception/transcribe/upload`（multipart：`receptionId` + `file` ≤20MB + 可选 `audioName`/`summary`）→ 复用 OpenAI 兼容 ASR（`POST {baseUrl}/audio/transcriptions`）；音频只在服务端内存中转发，不落盘；成功写 `crm_reception_transcript`（status=0 待校对），失败记 status=2 + `errorMsg`，不抛 500。原 URL 转写保留。
- **ASR 自签 HTTPS 适配**：`ai_capability_config.extra_json` 支持 `{"insecureTls": true}`，仅显式开启时 ASR 探活（`GET {baseUrl}/health`）与转写请求使用信任所有证书的连接，适配本地 `digital-human-corpus`（≥ 0.0.27，转写接口 `/v1/audio/transcriptions`，支持自签 HTTPS 与 `host.docker.internal` 地址）；已用真实中文语音完成端到端转写验证。
- **接待客户匹配与项目关联**：`crm_reception` 新增 `project_id`；新建接待 `customerId` 可空，填 `mobile` 时按当前数据范围自动匹配已有客户并补 `customerId`/`deptId`；`projectId` 可关联项目（项目与客户不一致拒绝），列表 / 详情 / `customer.reception.query` 支持按项目筛选并回显项目名。
- **MCP 客户上下文与问答归档工具（57 → 60）**：`customer.context.query`（客户 360：脱敏档案 + 项目 + 接待含语音转写原文/校对稿/摘要 + 需求确认单 + 历史问答归档）、`customer.qa.archive`（归档问答到客户/项目，source 固定 mcp，写审计）、`customer.qa.list`；`customer.reception.query` 新增 `projectId` 与 `includeTranscripts`；`customer.reception.create/update` 支持 `projectId`；`workspace.guide` 客户板块流程同步。
- **客户问答归档 `crm_qa_archive`**：统一沉淀站内助手（chat）/ 外部 Agent（mcp）/ 手工登记（manual）的问答：客户、项目、接待、会话、问题、回答、`refs` jsonb、`creator_id`、门店；新增 `/admin-api/saas/customer/qa-archive/page|create|delete`；客户旅程 `getCustomerJourney` 纳入 `qa` 节点；`crm_agent_chat_session` 增 `customer_id`/`project_id`/`dept_id`，会话分页支持按客户/项目筛选并回显。
- **站内 AI 助手绑定客户/项目**：`POST /saas/agent/chat` 新增可选 `customerId`/`projectId`：自动注入客户 360 精简上下文（含语音转写摘要），回答成功后写入 `crm_qa_archive`（source=chat，带 kb 引用）并给会话打标，返回 `archived`/`archiveId`；不选客户时行为不变。
- **管理端 UI**：接待工作台新增「上传音频文件转写」、关联项目选择与展示、问答归档列表与手工归档、旅程 `qa` 节点样式；站内 AI 助手聊天页新增「归档到客户/项目」选择与已归档标识，历史会话展示归档标签。

### 变更
- **数据库**：新增 `backend/sql/migrations/1.0.25.sql`（幂等）并同步 `backend/sql/init/03-schema.sql`；全库 240 → 241 张表（`verify-schema.py`：145 DO / 241 表）。
- **文档与版本**：`VERSION`、`backend/pom.xml`、`backend/yudao-dependencies/pom.xml`、7 个前端 `package.json`、`application.yaml`、`AgentMcpService` 默认值升至 1.0.25；README（60 工具 / 241 表 / `/capture/` 行）、`AGENTS.md`（§2 客户管理、§3.4 全链路、60 工具）、`docs/agent-mcp.md`（60 工具 + 4.2 节）、`docs/architecture.md`、`docs/deployment.md`（本地离线 ASR 自签 HTTPS + `insecureTls` + 上传入口）、`docs/3d-space-package.md`、`docs/modules.md`（1.0.25 段）、`docs/content-audit.md`（第 6 节）。

### 验证
- `mvn -B -pl yudao-module-saas test`：118 + 5（`CustomerQaToolsTest`，覆盖 3 个新工具目录/权限/参数/归档口径）；`mvn -B -DskipTests install` 通过。
- `verify-schema.py` PASS（145 DO / 241 表）；`check-content-hygiene.py` 0 命中。
- 端到端（本地栈 `http://127.0.0.1:28081` + 仓库版 digital-human-corpus 0.0.27 临时端口 + 模拟 OpenAI 兼容 LLM）：
  - 链路①：手机号新建接待自动匹配已有客户 → 上传 `say` 合成中文 WAV → 真实 ASR 转写「客户想要装一套全屋智能预算8万，重点做灯光和窗帘。」写入 `crm_reception_transcript`（status=0 待校对）；非法音频返回 status=2 + errorMsg 不抛 500。
  - 链路②：MCP `tools/list` 含 `module=customer` 新工具；`customer.context.query(mobile=...)` 返回脱敏客户 + 项目 + 接待含转写正文；`customer.reception.query(includeTranscripts=true)` 返回转写；`customer.qa.archive`（客户/仅项目两种定位）落库并返回 archiveId；`customer.qa.list` / `customer.journey.query` 可查。
  - 链路③：`/saas/agent/chat` 带 `customerId` 时系统提示词实测包含客户名与语音转写；返回 `archived=true` + archiveId；会话分页按 `customerId` 筛出且带 `customerId/projectId/deptId`；`/saas/customer/qa-archive/page` 可按客户/项目/来源/关键词查询，`refs` jsonb 正确落库；手工归档 create/delete 与旅程 `qa` 节点通过。
  - 前端 admin 生产构建通过（含 `/capture/` 单文件页与接待/对话页面）；`/capture/` 页面在浏览器实测：登录 → 选择接待（回显匹配客户与关联项目）→ 挂载中文 WAV → 上传转写并显示提示校对文本 → 保存校对（库内 `status=1`、`edited_transcript` 落库）；接待/对话/归档接口经 API 实测。
- 验收后清理：临时 MCP Key 删除、`agent_tool` 白名单恢复原始 6 项、模拟 LLM 配置删除、本地 ASR 测试配置删除、测试客户/项目/接待/转写/归档/会话数据清理、临时服务与临时文件停止删除。

## 1.0.24 (2026-12-23)

开源合规审计修复版（不改业务功能、无新表、无新迁移脚本、无新依赖）：

### 修复
- **3D 空间包校验**：`SpacePackageServiceImpl.validateManifest` 对省略的 `asset_ref` / `anchor` / `rot_y_deg` 用 `isNull()` 判定导致 `MissingNode` 误判为非法，改为 `!isNull() && !isMissingNode()` 后再校验取值。
- **MCP `tools/list`**：每个工具新增 `module` / `moduleName` / `moduleEnabled` 字段，与 `workspace.guide` 口径一致。
- **`workspace.guide`**：各板块 `tools` 列表改为从工具目录（`AgentKeyService` 注册表）派生，不再手写；补齐 1.0.23 新增的 `product.create`、`project.create`、`project.delivery.save`、`customer.campaign.create`、`aftersale.ticket.create`，并说明 3D 空间包最小样例脚本。
- **知识库单测**：`KbRetrieveStatusFilterTest` 补齐 MyBatis-Plus 实体元数据初始化，修复单独运行 saas 模块测试时的 lambda cache 报错。
- **全新库初始化**：`03-schema.sql` 与 `migrations/1.0.20.sql` 为「提成与票据」菜单挂父级时，若 `system_menu` 尚无 seed 数据则子查询为 NULL，违反 `parent_id NOT NULL` 导致空库初始化失败；改为 `COALESCE(..., 1894)` 兜底（新装与老库升级结果一致）；`deploy/prod/init-db.sh` 增加不完整 schema 的显式报错，避免半途失败被误判为已初始化。

### 变更
- **仓库洁净**：删除未登记许可且无引用的第三方打包产物 Tinyflow（约 0.8 MB）与无引用死素材（`public/ajreport`、`public/diy-defaults`、`src/assets/audio`、`src/assets/imgs/diy`、`src/assets/imgs/iot/device.png`、`src/assets/map/json/china.json`）。
- **合规与许可**：`application.yaml` 去除个人邮箱与上游品牌残留（swagger 标题 / 水印 / 链接）；`NOTICE` 与 `THIRD-PARTY-NOTICES.md` 补登 ip2region 与行政区划数据集、修正 DOMPurify 许可；`docs/license-audit.md` 追加复核记录；新增 `CODE_OF_CONDUCT.md`。
- **文档数字校正**：README / `deploy/local/README.md` / `docs/architecture.md` 统一为 240 张表（49 + 11 + 181 条业务 DDL）、库内菜单 833 条、26 个 controller 子域、14 个迁移脚本；`docs/development.md` 补全迁移说明与 Node 版本口径；`docs/agent-mcp.md` 补齐 5 个写工具与 ASR 协议说明；`AGENTS.md` 补齐 5 个写工具、`module` 字段与 3D 导入入口说明。
- **构建口径**：`frontend/admin/.nvmrc`、`Dockerfile.dev`、`docker-compose.dev.yaml` 统一为 Node 26 系列与 pnpm 12.18；`.gitattributes` 收窄 vendored 规则；`frontend/admin/README.md` 改为本项目本地说明（替换上游长 README）。
- **3D 空间包文档与样例**：`docs/3d-space-package.md` 增加 `manifest.json` 最小字段契约、导入校验规则与错误码；新增 `scripts/space-package/gen_minimal_package.py` 生成最小样例 ZIP；`docs/3d-digital-twin.md` 与历史调研文档补充配套/历史声明。
- **ASR 对接**：管理端 AI 能力配置新增 ASR 预设「数字人语料服务（本地）」与配置提示；`docs/deployment.md` 新增「本地离线 ASR（对接 digital-human-corpus）」小节（OpenAI 兼容 `/v1/audio/transcriptions`，语料服务 ≥ 0.0.27）。
- **生产部署模板**：新增 `deploy/prod/`（`docker-compose.yml`、`config/application-prod.yaml`、`nginx.prod.conf.template`、`init-db.sh`、`backup.sh`、`README.md`）；`deploy/.env.example` 重写为实际被编排消费的变量（`PG_*` / `REDIS_PASSWORD` / `SAAS_SECRET_KEY` / 端口与域名）；`docs/deployment.md` 重写生产检查清单。
- **CI 门禁**：新增 `hygiene` 作业（内容合规门禁、Python / Shell 语法、初始化 SQL + 迁移导入 PostgreSQL 后执行 `verify-schema.py`）；后端作业新增 `yudao-module-saas` 单元测试。
- 版本号统一 `1.0.24`（`VERSION` / `backend/pom.xml` / 前端各 `package.json` / MCP `server-version` / README）。

### 验证
- 后端 JDK 25 `mvn -B -DskipTests package` exit 0；`mvn -B -pl yudao-module-saas test`：118 条全通过（含新增 `SpacePackageManifestValidationTest` 7 条、`WorkspaceGuideToolTest` 1 条）。
- 前端：`frontend/admin` 生产构建通过；`frontend/apps/diagnosis` 构建通过。
- 本地栈：`deploy/local/up.sh` + `verify.sh` 通过（240 表 / 登录 / mock 拦截 / schema 0 diff / 内容门禁 0 命中）；`gen_minimal_package.py` 生成的样例 ZIP 经管理端导入成功，`tools/list` 含 `module` 字段，`workspace.guide` 工具与目录一致。
- 生产模板：`docker compose config` 通过，并以自签证书 + 独立端口完成首次初始化与登录冒烟。

## 1.0.23 (2026-12-23)

知识库引用溯源、混合检索与 Agent 全业务可写（能力补齐路线图 v1.0.23）：

### 新增
- **知识库混合检索**：`KbRetrieveService` 在向量通道可用时合并向量命中与关键词命中（去重、保持向量结果优先、仅词级命中 score 保持 null），检索模式新增 `hybrid`；`BuiltinKbAnswerEngine` 展示「混合检索」标签。
- **引用溯源**：`kb.search` 命中返回 `docId`、`chunkIndex`、`citation`（文档名#块序号）、`source`（vector / keyword / hybrid）以及结果级 `retrievalMode`；提示模型引用时携带 citation，低分或仅词级命中只作线索。
- **Agent 业务写入工具**：新增 `product.create`（新建产品）、`project.create`（新建项目并生成施工任务矩阵）、`project.delivery.save`（保存交付清单）、`customer.campaign.create`（新建获客活动）、`aftersale.ticket.create`（新建售后工单），工具目录 52 → 57，均提供输入 schema 与对应业务权限码。

### 变更
- 版本号统一 `1.0.23`；README / AGENTS.md / docs 同步 57 个工具与 v1.0.23 能力；无新表（保持 240 张）、无新依赖、无品牌词。
- `docs/modules.md`、`docs/capability-roadmap.md`、`docs/license-audit.md` 同步记录。

### 验证
- 后端 `mvn package -DskipTests` exit 0；知识库工具单元测试 `KbSearchToolTest`、`KbToolWiringTest` 通过。
- API / MCP 17/17 PASS（`verify-v1023/api_verify_v1023.py`）：工具目录 57、5 个新工具 schema 与 `tools/list` 可见、serverInfo 1.0.23、`kb.search` 返回 citation/docId/chunkIndex、5 个写工具真实落库并可回读、测试数据清理。
- 真实 Chrome 3/3 PASS（`verify-v1023/ui_verify_v1023.js`，0 pageerror / 0 console.error / 0 5xx）：登录并进入 Agent 授权 API Key 页面。

## 1.0.22 (2026-12-23)

获客活动、经营地图与 PWA 展示（能力补齐路线图 v1.0.22）：

### 新增
- **获客活动**：新增 `mkt_campaign` 表与 `/saas/customer/campaign` 接口（page/get/save/delete/operating-map），支持渠道、状态（草稿/进行中/已结束）、预算、起止日期与累计线索数；保存校验状态与日期区间；修改/删除校验同部门。
- **经营地图**：`/saas/customer/campaign/operating-map` 按门店/部门聚合客户数、项目数、获客活动数与累计线索数，可按部门子树筛选。
- **管理端页面**：客户管理下新增「获客活动」菜单（900350，`SaasCustomerCampaign`），含获客活动列表/新增编辑/删除与「经营地图」标签页；新增客户管理权限按钮 900351/900352。
- **PWA 展示**：管理端新增 `manifest.webmanifest`、`theme-color`、Service Worker 基础离线壳；业务接口（`/admin-api`、`/app-api`）始终走网络、不缓存。

### 变更
- 数据库迁移 `backend/sql/migrations/1.0.22.sql`：新增 1 张表，全库 239 → 240 张表；`backend/sql/init/03-schema.sql` 末尾同步；迁移连续执行两次幂等通过。
- 版本号统一 `1.0.22`；README / AGENTS.md / docs 同步 240 表与 v1.0.22 能力；工具目录保持 52 个；未新增第三方依赖与品牌词。

### 验证
- 后端 `mvn package -DskipTests` exit 0；管理端 `vite build --mode prod` exit 0；迁移连续两次 exit 0，实际 240 表。
- API 11/11 PASS（`verify-v1022/api_verify_v1022.py`）：登录、分页、保存、回读、非法状态/日期拒绝、筛选、更新、经营地图、删除与清理。
- 真实 Chrome 6/6 PASS（`verify-v1022/ui_verify_v1022.js`，0 pageerror / 0 console.error / 0 5xx）：进入获客活动、新增回显、经营地图聚合、删除移除、PWA manifest 与 Service Worker 注册。
- 测试数据已清理。

## 1.0.21 (2026-12-23)

项目水电交底、调试、验收与交付资料清单（能力补齐路线图 v1.0.21）：

### 新增
- **交付清单**：新增 `prj_delivery_check` 表与 `/saas/project/delivery` 接口（page/get/stats/save/complete/delete），按水电交底、调试、验收、交付资料四阶段登记；新建时自动生成阶段默认检查项（JSON），支持截止时间、验收结论、交付资料链接与完成时间；完成操作幂等；统计返回总数、已完成、待完成、逾期与各阶段数量。
- **管理端页面**：项目管理下新增「交付清单」菜单（id 904200，`SaasProjectDelivery`），支持统计卡片、阶段/状态/关键词筛选、新增编辑、完成与删除。

### 变更
- 数据库迁移 `backend/sql/migrations/1.0.21.sql`：新增 1 张表，全库 238 → 239 张表；`backend/sql/init/03-schema.sql` 末尾同步；迁移连续执行两次幂等通过。
- 版本号统一 `1.0.21`；README / AGENTS.md / docs 同步 239 表与 v1.0.21 能力；未新增第三方依赖与品牌词；工具目录保持 52 个。

### 验证
- 后端 `mvn package -DskipTests` exit 0；管理端 `vite build --mode prod` exit 0；迁移连续两次 exit 0，实际 239 表。
- API 14/14 PASS（`verify-v1021/api_verify_v1021.py`）：新增默认检查项、筛选、完成幂等、统计增量、非法阶段拒绝、删除与清理。
- 真实 Chrome 5/5 PASS（`verify-v1021/ui_verify_v1021.js`，0 pageerror / 0 console.error / 0 5xx）：进入交付清单、新增清单回显、完成状态与统计同步、删除移除。
- 测试数据已清理。

## 1.0.20 (2026-12-23)

接待复盘、销售提成与票据 OCR 辅助入账（能力补齐路线图 v1.0.20，路线见 `docs/capability-roadmap.md`）：把接待后的复盘与跟进任务、财务侧的提成结算与票据入账串成闭环，并补充 AI 用量按板块汇总。

### 新增
- **接待复盘**：接待工作台抽屉新增复盘表单，支持成单结果、未成单原因、竞品、复盘总结、改进措施、跟进任务与截止时间；跟进任务可标记完成并记录完成时间；删除接待时级联清理复盘记录（`crm_reception_review`）。
- **销售提成**：提成规则（比例、合同额上下限、启停）、按签单时间范围预览已签合同提成（已结算合同自动排除并计数）、生成结算批次与明细、确认锁定（不可重复确认/删除）、草稿删除（`sal_commission_rule` / `sal_commission_settlement` / `sal_commission_item`）。
- **票据 OCR 辅助入账**：提交票据 URL 读取 `ai_capability_config.ocr` 配置调用兼容接口；未配置、HTTP 失败或解析失败自动降级为待人工录入并保留失败原因；人工校正票据号/金额/税额/收支类型后确认生成收支凭证并回写凭证编号，防止重复入账（`fin_ocr_record`）。
- **AI 用量按板块**：`/saas/ai/usage/summary` 增加 `byModule`，按场景/工具前缀映射板块汇总调用次数、token 与费用。
- **管理端页面**：财务管理下新增「提成与票据」菜单（id 905200，`SaasFinanceCommissionOcr`），包含提成规则、提成结算、票据 OCR 三个标签页。

### 变更
- 数据库迁移 `backend/sql/migrations/1.0.20.sql`：新增 5 张表，全库 233 → 238 张表；`backend/sql/init/03-schema.sql` 末尾同步；迁移连续执行两次幂等通过。
- 版本号统一 `1.0.20`：`VERSION`、Maven `revision`、7 个前端 `package.json`、`application.yaml`、`AgentMcpService` 默认值、README、AGENTS.md 与 docs。
- 文档更新：README、AGENTS.md、`docs/modules.md`、`docs/capability-roadmap.md`、`docs/architecture.md`、`docs/license-audit.md` 同步 238 表、v1.0.20 能力与复核记录；工具目录保持 52 个。
- 未新增 Maven / npm / Python 依赖，未引入第三方界面、素材、字体、图标或品牌。

### 验证
- 后端 `mvn -q -pl yudao-server -am package -DskipTests` exit 0；管理端 `vite build --mode prod` exit 0。
- 迁移连续执行两次 exit 0，实际库 238 表；`deploy/local/verify.sh` PASS（schema 0 差异、内容门禁 PASS）。
- API 28/28 PASS（`verify-v1020/api_verify_v1020.py`）：复盘新增/查询/完成/级联删除；提成规则、预览命中与已结算排除、结算生成/明细/确认/重复确认拒绝/确认后删除拒绝；OCR 降级人工录入、校正、确认入账生成凭证、重复确认拒绝；AI 用量按板块汇总。
- 真实 Chrome 11/11 PASS（`verify-v1020/ui_verify_v1020.js`，0 pageerror / 0 console.error / 0 5xx）：接待复盘保存与完成跟进；提成规则新增、按规则预览命中合同并生成草稿结算；票据识别降级、人工校正、确认入账回显已入账；截图见 `verify-v1020/shots/`。
- 测试数据已清理，临时记录 0 残留。

## 1.0.19 (2026-12-23)

> 验证证据（本轮新鲜命令输出）：后端构建 exit 0、管理端生产构建 exit 0；本地栈 `verify.sh` PASS（4 容器 healthy / 233 表 / schema 0 差异 / 后端 ERROR 0 / 内容合规门禁 PASS）；API 33/33 PASS；真实可见 Chrome 主流程 10/10 PASS；详细脚本与截图留在仓库外 `verify-v1019/`（未入库）。

智能接待与客户旅程（能力补齐路线图 v1.0.19，路线见 `docs/capability-roadmap.md`）：补齐从到店 / 来电接待到需求确认、接待转写校对与客户全旅程的统一入口。新增 3 张表（`crm_reception` / `crm_requirement` / `crm_reception_transcript`），全库 230 → 233 张表；迁移幂等、新装与本地库 schema 对齐；复用客户管理板块与权限，新增「接待工作台」菜单（角色 1 超管、角色 2 普通角色默认授权）。

- **接待登记**：新增 `/saas/customer/reception` 接口组（`page` / `get` / `create` / `update` / `delete` / `stats`）；页面支持按关键词（客户 / 电话 / 接待单号 / 需求）、状态、来源筛选；登记客户姓名、联系方式、接待来源、预算上下限、户型面积、决策人、初步需求、优先级、下一步动作与备注；默认归属当前登录人 / 部门，接入 `DeptScopeUtils` 部门数据范围与跨部门拒绝；接待状态 0 待跟进 / 1 跟进中 / 2 已转方案 / 3 已成交 / 4 已流失；删除接待同步软删需求确认单与转写记录。
- **需求确认单**：`requirement/save` 按接待 upsert（单接待唯一索引），覆盖预算、户型、房间清单、面积、风格偏好、智能重点、客户痛点、决策人 / 角色、时间计划、必备项、排除项；状态 0 草稿 / 1 已确认 / 2 已作废；确认时自动记录确认人与确认时间，并把待跟进接待推进为跟进中；预算下限高于上限拒绝；撤销确认时清空确认信息。
- **接待转写**：`transcribe` 读取 `ai_capability_config` 的 `asr` 配置，下载录音（仅 http/https、≤20MB、15s 下载超时）后调用 OpenAI 兼容 `/audio/transcriptions`（模型与超时可配）；未提供录音地址、未配置 ASR 或上游失败时落 `status=2` 记录并返回原因，不伪造转写结果，前端可直接创建手工记录并录入校对稿与摘要；`transcript/update` 保存校对后置为已校对，`transcript/delete` 删除记录；详情与列表返回转写数量。
- **客户旅程**：`journey?customerId=` 复用 `CustomerOverviewService` 聚合方案 / 合同 / 项目 / 售后 / 设备，并合并接待、需求确认、接待转写记录，统一按时间倒序输出节点（类型、编号、标题、状态、金额、摘要、时间）与手机号脱敏；接待工作台抽屉可一键加载。
- **前端接待工作台**：`frontend/admin/src/views/saas/reception/index.vue` 与 `api/saas/reception`：顶部 6 个统计卡片、筛选与列表、需求确认标记与转写数、新增 / 编辑弹窗（可通过下拉关联已建档客户，自动带出姓名 / 电话 / 户型 / 面积）、工作台抽屉（需求确认单草稿 / 确认、转写提交与校对、客户旅程时间线）；未关联客户时明确提示关联后可查看旅程。
- **MCP 与 Agent**：客户板块新增 5 个工具：`customer.reception.query`（低风险只读）、`customer.reception.create` / `customer.reception.update`（中风险写）、`customer.requirement.save`（中风险写）、`customer.journey.query`（低风险只读）；工具目录 47 → 52，同步 `AgentChatToolService` 权限映射与 `AgentChatToolSchema` 输入 Schema；`customer.reception.query` 不返回备注自由文本。
- **文档与合规**：版本号统一 `1.0.19`（`VERSION`、Maven `revision`、7 个前端 `package.json`、`application.yaml`、`AgentMcpService` 默认值、README、AGENTS.md、docs）；README / AGENTS.md / `docs/agent-mcp.md` / `docs/architecture.md` / `docs/modules.md` / `docs/capability-roadmap.md` / `docs/license-audit.md` 同步 233 表与 52 个工具；未新增 Maven / npm / Python 依赖，未引入第三方界面、素材或品牌。

### 验证

- 构建：后端 `mvn -q -pl yudao-server -am package -DskipTests`（JDK 25）exit 0；管理端 `vite build --mode prod` exit 0。
- 数据库：`1.0.19.sql` 连续执行两次 exit 0（均 `ON_ERROR_STOP=1`），实际库 233 表；新菜单 `907200`「接待工作台」与角色授权写入；`verify-schema.py` 与 DO 对齐。
- API 33/33 PASS（`verify-v1019/api_verify_v1019.py`）：接待创建 / 详情 / 关键词与状态筛选 / 更新 / 非法预算拒绝；需求草稿→确认→撤销确认幂等与预算校验；转写无地址与未配置 ASR 降级手工记录、校对回显、删除计数；客户旅程 23 个节点倒序；统计增量；删除后不可查；工具目录 52；MCP `server/discover` 版本 1.0.19、临时授权后 `tools/list` 含 5 个新工具、`customer.reception.query` 调用成功。
- 真实可见 Chrome（`channel:'chrome', headless:false`，1720×1060）10/10 PASS：进入客户管理「接待工作台」、新增接待并关联客户自动带出姓名、列表回显待跟进、打开工作台抽屉、确认需求显示已确认与确认时间、未配置 ASR 创建手工转写并提示原因、保存校对回显内容与摘要、加载客户旅程时间线、列表回显已确认与转写数、0 pageerror / 0 console.error / 0 5xx。
- 脱敏与清理：`python3 scripts/check-content-hygiene.py` PASS 0 命中；临时 Agent Key 已删除、机器人工具授权已恢复；接待 / 需求 / 转写测试数据已物理清理；未提交验证脚本、截图或临时数据。

## 1.0.18 (2026-12-23)

> 验证证据（本轮新鲜命令输出）：后端构建 exit 0、前端生产构建 exit 0；本地栈 `verify.sh` PASS（4 容器 healthy / 230 表 / schema 0 差异 / 后端 ERROR 0 / 内容合规门禁 PASS）；API 23/23 PASS；真实可见 Chrome 主流程 7/7 PASS；详细脚本与截图留在仓库外 `verify-v1018/`（未入库）。

产品中心与报价增强（能力补齐路线图 v1.0.18，路线见 `docs/capability-roadmap.md`）：把产品库从「平铺产品 + 价格等级」升级为可支撑方案配单、套餐组合与批量调价的产品中心。新增 4 张表（`prd_series` / `prd_product_spec` / `prd_product_bundle_item` / `prd_price_change_log`）与 `prd_product` 3 列（`series_id` / `pinyin` / `pinyin_abbr`），全库 226 → 230 张表；迁移幂等、新装与本地库 schema 对齐。

- **产品系列**：新增系列列表 / 创建 / 更新 / 删除接口（`GET /saas/product/series/list`、`POST /series/create`、`PUT /series/update`、`DELETE /series/delete`）；同级同名拒绝、父子环校验、被产品 / 子系列占用不可删；列表返回 `productCount` 与 `childCount`；产品列表支持 `seriesId` 筛选与 `seriesName` 展示。
- **结构化规格**：产品保存时整体替换 `specs`（≤100 条、参数名去重与排序、参数名必填）；详情返回规格明细，列表返回 `specCount` 标签；规格独立接口 `GET /saas/product/spec/list`。
- **套餐组合**：`isPackage=true` 可维护 `bundleItems`（≤100 条、子产品必须存在且有效、禁止自引用 / 嵌套套餐 / 重复子项）；按「子项市场价 × 数量 × 折扣率 / 100」计算每项小计与合计价，详情返回 `bundleItems` 与 `bundlePrice`，列表返回 `bundleItemCount` / `bundlePrice` 轻量标签；取消套餐时自动清空套餐子项。
- **拼音检索**：新增 `ProductPinyinUtils`（Hutool 拼音 + Apache-2.0 TinyPinyin 引擎）生成全拼与首字母；产品新建 / 更新 / 导入自动维护；新增 `ProductPinyinBackfillRunner` 启动时忽略租户上下文回填历史空值（幂等）；产品分页 `keyword` 覆盖名称 / 型号 / 条码 / 全拼 / 首字母。
- **批量改价与审计**：`POST /saas/product/bulk-price/preview`（只预览）与 `/bulk-price/apply`（提交落库）；范围支持勾选产品 ID 或关键词 / 类别 / 品牌 / 系列，必须指定范围（纯状态不允许）；改价字段支持市场价 / 最低零售价 / 等级基准价 / 成本价，方式支持固定值 / 百分比 / 增减额；最多 2000 行；公共库只读跳过；逐行沿用价格规则校验（最低零售价 ≤ 市场价、最低零售价 ≥ 成本价），不合法行跳过并返回原因；合法行写入 `prd_price_change_log`（批次号、字段、方式、原值 / 新值、备注），无成本权限时接口过滤成本类审计字段并限制成本字段操作。
- **前端**：产品列表新增关键词（拼音）搜索、系列筛选、套餐 / 规格标签、系列副标题与「批量改价」入口；`ProductForm` 新增系列下拉、规格行编辑（增删）、套餐开关与子项编辑（选品 / 数量 / 折扣率 / 实时小计与合计），提交前校验空参数名与未选子产品；新增 `BulkPriceDialog.vue`（继承当前筛选、选择字段与方式、备注、预览差异表、二次确认提交、显示批次与跳过原因、成功后刷新列表）。
- **依赖与合规**：后端新增 `com.github.promeg:tinypinyin:2.0.3`（Apache-2.0，作为 Hutool 拼音引擎，无新增前端依赖）；版本号统一 `1.0.18`（`VERSION`、Maven `revision`、7 个前端 `package.json`、`application.yaml`、`AgentMcpService` 默认值、README、AGENTS.md、docs）；新增 `docs/capability-roadmap.md` 脱敏版多版本路线图；`docs/modules.md`、`README.md`、`docs/license-audit.md` 同步；未引入任何第三方界面、素材或品牌。

### 验证

- 构建：后端 `mvn -q -pl yudao-server -am package -DskipTests`（JDK 25）exit 0；管理端 `vite build --mode prod` exit 0。
- 数据库：`1.0.18.sql` 连续执行两次 exit 0（均 `ON_ERROR_STOP=1`），实际库 230 表、`prd_product` 三个新增列齐全；`verify-schema.py` 与 DO 对齐。
- API 23/23 PASS（`verify-v1018/api_verify_v1018.py`）：系列创建 / 重名拒绝 / 子系列 / 环校验 / 列表 childCount；规格保存与详情；拼音首字母 `znkgmb` 分页命中；系列筛选；套餐小计 90 + 30 = 120 与自引用拒绝；系列占用不可删；批量改价无范围拒绝、预览可改 1 / 跳过 1、提交生效 1 / 跳过 1 并写批次审计、数据库回读 E=180 / D=100；测试数据清理后无残留。
- 真实可见 Chrome（`channel:'chrome', headless:false`，1720×1060）7/7 PASS：进入产品列表、拼音首字母 `znkgmb` 命中智能开关面板、UI 新建含规格产品并显示「规格 1」、批量改价预览可改 1 / 跳过 0 / 新价 180.00、二次确认后显示「已生效 1 个」与批次号、列表回读 180.00、0 pageerror / 0 console.error / 0 5xx。
- 脱敏与清理：`python3 scripts/check-content-hygiene.py` PASS 0 命中；测试产品 / 系列 / 审计日志已物理清理；未提交验证脚本、截图或临时数据。

## 1.0.17 (2026-12-23)

> 验证证据（2026-12-23 本轮新鲜命令输出）：后端构建 exit 0、前端生产构建 exit 0；本地栈 `verify.sh` PASS（4 容器 healthy / 226 表 / schema 0 差异 / 后端 ERROR 0 / 内容合规门禁 PASS）；真实可见 Chrome 新增交互 13/13 PASS + v1.0.15 主流程回归 15/15 PASS；详细结果见仓库外 `verify-v1017/`（未入库）。

3D 空间页「待处理优先」交互增强：只借鉴外部界面预览中适用于管理端的交互原则——**汇总数字可一键定位待处理项、状态分组先于对象罗列、空态只给明确主操作**，不引入移动端 App、主题切换或房型模板等不适用形态。纯前端改动：无后端接口、无库表迁移、无新增依赖，原对象/场景/绑定/变换与 Agent 接管流程保持兼容。

- **对象状态快速筛选**：右侧对象列表新增 `全部 / 待绑定 / 已绑定 / 虚拟灯组` 筛选胶囊与真实计数（从当前包对象实时派生：全部 96 / 待绑定 88 / 已绑定 1 / 虚拟灯组 7），待绑定非零时橙色提示；筛选可与房间、分区下拉叠加；空筛选结果提供「清除筛选」一键复位。
- **虚拟灯组语义修正**：`virtual_light_group` 对象标签由「未绑定」改为中性的「虚拟灯组」，不再被误算为待绑定物理对象；物理对象未绑定标签改为 warning 色，已绑定仍显示实体 ID。
- **汇总条一键定位**：`handoff` 存在待绑定物理对象时，显示「查看待绑定对象」入口，点击自动切到对象页签并应用待绑定筛选（清空房间/分区条件），对应外部 Agent 接管下一步。
- **空态引导**：无空间包时左侧包列表提供「导入 ZIP 开始」，视口空态提供「导入空间包 ZIP」主按钮与「查看 Agent 接管指南」次按钮；筛选无结果时保留清除入口；切换空间包自动清空旧包筛选条件，避免跨包筛选残留。
- **不采用的参考项**：移动端小程序框架/导航、设备配网流程、房型另存与更新、主题切换、示例品牌与素材；这些属于 C 端形态或第三方资产，不进入当前 B 端管理后台。

### 验证

- 前端 `vite build --mode prod` exit 0；后端版本号同步 `1.0.17` 后 `mvn -B -DskipTests -pl yudao-server -am package`（JDK 25）exit 0。
- 本地栈 `deploy/local/verify.sh` PASS：4 容器 healthy、HTTP 200、登录、品牌默认值、226 表、Redis PONG、schema 0 差异、后端 ERROR 0、内容合规门禁 PASS；后端内存在 2 GiB 限额内。
- 真实可见 Chrome（`channel:'chrome', headless:false`，视口 1720×1060）：v1.0.17 新增 **13/13 PASS**——筛选计数 96/88/1/7、待绑定 88 项全部为「未绑定」、已绑定 1 项显示实体 ID、虚拟灯组 7 项均为「虚拟灯组」标签、汇总条一键待绑定 88、房间+待绑定叠加 21、清除筛选恢复 96、空包路由模拟下导入与指南两个入口可用且指南可打开、0 pageerror / 0 console.error / 0 5xx；v1.0.15 3D 主流程回归 **15/15 PASS**（墙体、开关、指南、轻量模式、统计 96/89/7/10/5/13/35、GLB 33/33）。
- API 冒烟 **40/40 PASS**（v1.0.16 冒烟脚本适配版本号 `1.0.17`）：MCP `server/discover` / `initialize` 返回 `serverInfo.version=1.0.17`、`supportedVersions` 动态协商、`workspace.guide` 正常且不写死版本日期，26 个板块接口冒烟全部通过；临时 API Key 已删除、机器人工具授权已恢复。
- 脱敏与清理：新增行内容合规门禁 PASS；未提交截图/脚本/测试数据；未触碰本地演示包与既有绑定；无第三方品牌、素材或代码进入仓库。

## 1.0.16 (2026-12-23)

> 验证证据（本轮新鲜命令输出）：后端构建 exit 0、前端生产构建 exit 0；本地栈 `verify.sh` PASS（4 容器 healthy / 226 表 / schema 0 差异 / 后端 ERROR 0 / 内容合规门禁 PASS）；v1.0.16 API 40/40 PASS（MCP 版本协商 + workspace.guide + 26 个板块接口冒烟）；仓库外验证报告见 `verify-v1016/`（未入库）。

内容合规专项（日期 / 第三方品牌词 / 脱敏）+ MCP 协议版本展示去日期化：全仓逐板块清理自有内容中的硬编码日期与第三方品牌词，示例值统一为格式占位或中性描述；MCP 协议版本常量仅保留在协议协商代码内（规范 `YYYY-MM-DD` 版本标识），管理端页面、`workspace.guide`、README / `AGENTS.md` / `docs/agent-mcp.md` 改为自动协商说明，不再写死具体版本日期；新增 `scripts/check-content-hygiene.py` 可重复门禁与 `docs/content-audit.md` 逐板块核对记录。纯内容与展示调整：无新表（仍 226 张）、无迁移脚本、无新 Maven / npm / Python 依赖。

- **MCP 协议版本展示**：`AgentMcpService` 保留协议版本常量并注释说明其为规范版本标识（非日期）；`initialize` 与 `server/discover` 响应结构不变，`serverInfo.version` 统一 `1.0.16`。`workspace.guide` 改为返回 `protocolVersions`（`mode=自动协商`、`supported` 动态取自 `AgentMcpService.supportedVersions()`、`discovery=server/discover`），请求头说明改为「可省略，服务端自动协商」，不再写死版本日期。管理端「Agent Key」页与 3D 空间「Agent 接管指南」弹窗同步；README、AGENTS.md、`docs/agent-mcp.md`、`docs/architecture.md` 示例改为省略版本头或 `<协议版本>` 占位。
- **后端 saas 板块（64 个 Java 文件 + 1 个清理脚本）**：customer / product / plan / contract / project / purchase / stock / iot / finance / stats / edu / agent / system / screen 逐板块清理注释与接口文档中的具体日期；`@Schema(example)`、导入模板示例与用户可见错误消息里的日期改为 `yyyy-MM-dd`、`yyyy-MM-dd HH:mm:ss`、`yyyy-MM` 格式占位；第三方品牌词改为中性描述（智能音箱 / 语音助手 TTS / 群机器人 Webhook / 第三方网关 / 筒灯 7.5W 等）；播报（TTS）兜底默认值改为 HA 通用 `tts` / `speak` / `message`，`HallConfigSaveReqVO` 示例同步；示例手机号与地址统一为 `13800138000` / `127.0.0.1` / 文档保留段 `203.0.113.x`。
- **前端与沉浸式（31 个源文件）**：各板块页面、模板与 CSS 注释去日期；演示占位单号与示例日期改为 `yyyyMMdd` 等格式占位，示例活动名去年份；沉浸式演示页 `media_player.xiaoai_living` → `media_player.voice_assistant_living`、名称「智能音箱」、面板标签「助手」、分类正则去品牌词（源文件与 `public/immersive/index.html` 同步，旧 entityId 全仓 0 残留）；光学校准注释与触控建议注释中性化；管理端示例 IP 统一 `127.0.0.1`。
- **SQL / 配置 / 文档 / 部署脚本**：`03-schema.sql` 自有表注释去品牌词（智能音箱 / 群机器人 Webhook / 扫码支付等）；`04-seed.sql` 与 `1.0.7.sql` 演示手机号掩码、演示客户 / 项目名中性化；`1.0.8.sql` 注释去第三方 ERP 名；`application-local.yaml(.example)` 示例口令统一 `CHANGE_ME`、个人测试号注释中性化、清理外部个人短链；`application.yaml` 模型提供方注释去品牌词；`deploy/ha-stack/OPERATIONS.md` 示例日志时间与备份文件名改占位；`scripts/product-3d/products.example.json` 去品牌，型号改 `OSS-86-SW3`；`docs/ha-digital-twin/**`、`docs/upstream-sync.md`、`docs/upstream-baseline.json`、`scripts/check-upstream.py`、`docs/modules.md`、`NOTICE`、`docs/3d-space-package.md` 同步（日期改版本 / commit 引用，渠道称谓中性化；上游基线 JSON 字段改为 `release` / `verifiedAgainstCommit`）。
- **合规门禁与文档**：新增 `scripts/check-content-hygiene.py`（`git ls-files` 范围内扫描硬编码日期 / 第三方品牌词 / 敏感信息；白名单放行协议版本常量、版权年份、SQL 审计时间戳、CHANGELOG 与上游 MIT 模块），并接入 `deploy/local/verify.sh` 第 5 节；新增 `docs/content-audit.md` 逐板块核对记录；`docs/license-audit.md` 增加 v1.0.16 复核记录；版本号统一 `1.0.16`（`VERSION`、Maven `revision`（含 `yudao-dependencies`）、7 个前端 `package.json`、`saas.agent.mcp.server-version`、`AgentMcpService` 默认值、README badge、AGENTS.md、docs）。

### 验证

- 构建：后端 `mvn -B -DskipTests -pl yudao-server -am package`（JDK 25）exit 0；前端 `vite build --mode prod` exit 0；`frontend/apps/diagnosis` 构建 exit 0。
- 本地栈 `deploy/local/verify.sh` PASS：4 容器 healthy；`oss-local-server` 内存约 1.04 GiB / 2 GiB 限额（`-Xmx640m`），postgres 76 MiB / 512 MiB，redis 68 MiB / 192 MiB，nginx 10 MiB / 64 MiB；近 15 分钟后端 `ERROR` 0 行；HTTP 200、登录、品牌默认值、226 表、Redis PONG、schema 0 差异、内容合规门禁 PASS。
- API 40/40 PASS（`verify-v1016/api_verify_v1016.py`）：26 个板块接口冒烟（customer / product / plan / contract / project / purchase / stock / iot / aftersale / finance / stats / kb / agent / brand / module / screen / verify / project-template / scoring / mkt / linkage 等）全部 `code:0`，edu 默认关闭返回 404；工具目录 47；MCP `server/discover` 返回 `supportedVersions` 与 `serverInfo.version=1.0.16`；现代协议 `tools/list`、旧版 `initialize`（`2025-11-25` 回显）、`workspace.guide`（`protocolVersions.mode=自动协商`、`supported` 动态列表、请求头无写死日期）全部通过；临时 API Key 已删除，测试工具授权已恢复。
- 脱敏与残留：`python3 scripts/check-content-hygiene.py` 输出 `PASS content hygiene: 0 命中`；旧 entityId 与旧品牌词全仓 0 残留；测试脚本 / 结果 JSON / 运行数据未入库；未触碰本机其他容器，未执行任何云服务器部署（项目为本地 Docker 栈）。
- 已知边界：上游 MIT 模块（system / infra / fms / framework）的必要第三方集成（云短信、JustAuth 社交登录、上游测试夹具）与第三方派单平台标识按必要互操作保留；MCP 协议版本常量在协议协商代码中仍为规范版本标识；`CHANGELOG` 保留各版本发布日期；数据库审计时间戳与业务示例日期不属于文案范围。

## 1.0.15 (2026-12-23)

> 验证证据（2026-12-23 本轮新鲜命令输出）：后端构建 exit 0、前端生产构建 exit 0；本地栈 `verify.sh` PASS（226 表 / schema 0 差异 / 后端 ERROR 0）；v1.0.15 API 44/44 PASS；真实可见 Chrome 基础与墙体 15/15 PASS + 壳层 GLB 正/回退 10/10 PASS；仓库外验证报告见 `verify-v1015/`（未入库）。

3D 空间墙体壳层与 Agent 接管闭环：3D 空间视口不再只有对象与网格，按 `shell.glb` → `shell.walls` → `zones[].bounds` 自动生成 → `none` 的优先级显示地板、墙体与中文分区标签；新增 `shell` 包扩展与导入校验、`package.get` 返回 `shell` / `handoff`、MCP 新增全板块指南 `workspace.guide`（工具目录 46 → 47）、管理端新增墙体开关 / 壳层来源与接管进度提示条 / 「Agent 接管指南」弹窗；新增根 `AGENTS.md` 与 `docs/3d-space-package.md`，明确自研模型库不开放与定制 3D 空间服务。纯增量：不新增数据库表（仍 226 张）、不新增 Maven / npm / Python 依赖，既有 TwinManifest 0.2.0 链路与旧空间包兼容。

- **后端（`SpacePackageServiceImpl` / `SpacePackageRespVO`）**：`validateManifest` 增强 `zones[].bounds` 校验（必须为有限数字且 `x1>x0`、`z1>z0`；缺失仍兼容）；新增 `validateShell`：`mode ∈ auto/zones/walls/glb/none`、`height_m` 0.5–20、`wall_thickness_m` 0.02–1、`shell.glb/asset_ref` 必须为包内相对 `.glb/.gltf` 且存在于 ZIP、`walls` ≤2000 段且坐标有限且长度 ≥0.01、`mode=glb` 必须有 glb、`mode=walls` 必须非空；`buildShellInfo` 按严格模式/自动优先级统计去重墙边（参考样板间 10 个分区边界 → 39 段墙边）、分区数、墙高与厚度；`buildHandoffInfo` 生成 `ready`、`shellSource`、`objects`、`scenes`、`transformOverrides`、`nextActions`（`shell=none` 先给 `package.shell.missing`；物理对象未绑定先 `binding.propose` → `binding.set`；场景未绑定 `scene.bind`；随后 `object.transform` / `scene.activate`）、`checklist` 与 `mcpTools`；`package.get` 在原有 `package` / `objects` / `scenes` 上新增顶层 `shell` 与 `handoff`。
- **MCP（工具目录 46 → 47）**：新增通用只读工具 `workspace.guide`（low、无需二次确认、无板块归属始终可用；权限映射 `saas:stats:query`；空参数 schema）；返回平台用途、MCP 端点/请求头、各业务板块工具与推荐流程（含板块启用状态）、3D 接管步骤、墙体规则、`handoff` 字段、限制与资产边界；`AgentMcpService` 的 `initialize` 与 `server/discover` instructions 提示先调用 `workspace.guide` 并用 `package.get` 的 `handoff` / `shell` 接力；`PackageGetTool` 返回新增 `shell` / `handoff`。
- **前端 3D 空间页（`Space3dStage.ts` / `index.vue` / `api/saas/iot/space3d.ts`）**：`Space3dStage` 新增壳层分组与 `buildShell`：`shell.glb` 通过鉴权 ArrayBuffer + `GLTFLoader.parse` 加载，加载失败自动回退到分区边界并回调错误提示；`shell.walls` 按墙段生成半透明墙体与包围地板；`zones[].bounds` 自动生成彩色地板、去重半透明墙体（默认墙高 2.8m、厚 0.1m，支持 `shell.height_m` / `wall_thickness_m` 与每段覆写）与始终可读的 CanvasTexture 中文分区标签；改进相机取景与选中聚焦；`setShellVisible` 控制墙体显隐；`clearShell` / `dispose` 释放几何、材质与贴图；页面顶部新增「墙体」开关（默认开启）、壳层来源与墙段/分区/墙高提示条、`handoff` 进度提示条（待绑定物理对象、已绑定、场景、动作映射、变换覆盖）；新增「Agent 接管指南」弹窗（展示 MCP 端点、当前包 handoff 与 nextActions，可一键复制）；壳层来源优先显示视口实际生效值（GLB 失败回退后标签与数量同步更新）；保留原 `plan/twin` TwinManifest 0.2.0 链路。
- **文档与边界**：新增根 `AGENTS.md`（外部 Agent 接入、全板块 playbook、3D 接管步骤、缺口补齐、开源资产边界与定制 3D 空间服务入口）与 `docs/3d-space-package.md`（ZIP 结构、`zones[].bounds`、`manifest.shell` schema 与约束、`package.get` 示例、接管步骤、兼容性）；README、`docs/agent-mcp.md`（47 工具、§13）、`docs/architecture.md`、`docs/modules.md` 同步；版本号统一 `1.0.15`（`VERSION`、Maven `revision`、7 个前端 `package.json`、`saas.agent.mcp.server-version`、`AgentMcpService` 默认值、README badge、`docs/agent-mcp.md`）。

### 验证

- 构建与本地栈：后端 `mvn -pl yudao-server -am package -DskipTests` exit 0（jar 196,962,865 字节）；前端 `vite build --mode prod` exit 0；`deploy/local/verify.sh` PASS（4 容器 healthy、HTTP 200、登录 PASS、226 表、Redis PONG、schema 0 差异、后端 ERROR 0）。
- API 44/44 PASS（`verify-v1015/api_verify_v1015.py`）：样包 `shell.source=zone_bounds / zoneWithBounds=10 / wallCount=39 / 2.8m / 0.1m`；`handoff.objects` 96/89/7、`handoff.scenes` 13 场景 1014 动作（每场景 78）、`nextActions` 顺序与 `mcpTools` 含 `workspace.guide`；最小包 `zones.bounds` 自动 2 分区 / 7 段墙边；`shell.walls` 自定义墙段（2 段、height 3.0、thickness 0.15）；`shell.mode=zones` 严格优先于 walls；`shell.mode=none` → `shell.source=none` 且 `nextActions[0]=package.shell.missing`；12 类非法 `shell` / `zones.bounds` 全部以 `1_100_054_006` 拒绝；MCP `initialize` / `server/discover` 版本 1.0.15 与 instructions；`/saas/agent/tool/access-overview` 47 工具含 `workspace.guide`（low、无需确认）；`tools/list` 含 `workspace.guide` 且 required=[]、readOnlyHint=true；`workspace.guide` 返回 13 个业务板块、`edu` 默认关闭、`iot` 开启、space3d 含 workflow/wallShell/handoffFields/customDesign/assetBoundary；MCP `package.get` 返回顶层 `shell` / `handoff`；`workspace.guide` 与 `package.get` 落审计；测试包 / 临时 API Key / 审计已清理，库内无 `v1015-%` 残留。
- 真实可见 Chrome（`channel:'chrome', headless:false`，视口 1720×1060）：基础与墙体 15/15 PASS——来源标签「按分区边界自动生成」、39 段墙边 / 10 分区 / 2.8m、handoff 进度条、墙体开关关闭后 canvas 差异 98,928 像素（区域 151,194–577,590）、恢复后逐像素一致（差异 0，MD5 相同）、指南弹窗 5 步与当前进度、复制成功且剪贴板一致、轻量标记模式不新增 GLB 请求、统计 96/89/7/10/5/13/35、GLB 33/33、0 pageerror / 0 console.error / 0 5xx；壳层 GLB 正/回退 10/10 PASS——有效 GLB 真实资源请求 200 且标签「壳层 GLB」，损坏 GLB 自动回退为分区边界（7 段 / 2 分区）并显示中文回退提示，0 pageerror / 0 console.error / 0 5xx。
- 脱敏与清理：新增行禁词正则 0 命中（见提交前扫描）；未提交任何样包、截图、GLB、测试脚本或客户隐私；壳层 GLB 测试包（软删记录 11 条）已物理清理并删除存储目录；仅保留既有参考样板间与 `obj_d46 → switch.demo_1` 绑定；未触碰本机其它 `homeassistant` 容器。
- 已知边界：`zones[].bounds` 为轴对齐矩形近似，分区重叠或异形户型建议提供 `shell.walls` 或 `shell.glb`；`shell.glb` 仅做文件存在与路径安全校验，模型内容损坏时由前端回退到分区边界并在页面提示；未做 2000 段墙、超大壳层 GLB 等上限的实时压测；未做新库三轮迁移（本轮无新迁移、无新表）。

## 1.0.14 (2026-12-23)

> 验证证据（2026-12-23 本轮新鲜命令输出）：后端 BUILD SUCCESS、前端 build exit 0；新库三轮迁移幂等、226 表、schema 0 差异；v1.0.14 新增 API 92/92、真实 Chrome 46/46；回归基线与日志 / 清理结果见下方「验证」段。

3D 空间包与可选本地 HA 容器栈：新增空间包导入（ZIP 安全解压、整包与逐文件 SHA-256 校验、manifest 语义对账）、资产下载、导出重打包、对象绑定提案与保存、位姿 / 缩放变换覆盖、场景绑定与激活（原生通道 / 派生通道）；MCP 工具目录 39 → 46（7 个空间包工具）；`deploy/ha-stack/` 提供可选本地 HA 容器编排（HA / Mosquitto / Node-RED / Matter Hub）与运维脚本。纯增量变更：全库 222 → 226 张表，不新增 Maven / npm 依赖，既有接口全部兼容。

- **库表（`backend/sql/migrations/1.0.14.sql`，幂等，`03-schema.sql` 末尾同步）**：`iot_space_package`（空间包元数据 / manifest / stats / 整包哈希与存储目录快照）、`iot_space_object_binding`（对象 → HA 设备绑定：提案 / 保存 / 解绑）、`iot_space_object_transform`（对象位姿 / 缩放覆盖行；未覆盖项从 manifest 动态计算）、`iot_space_scene_binding`（场景 → HA 原生实体 / 本地场景绑定）；菜单 `901500`「3D空间」及按钮 `901501~901507`（查询 / 导入 / 导出 / 删除 / 绑定 / 变换 / 场景），超管角色授权；全部 `to_regclass` / `IF NOT EXISTS` / `WHERE NOT EXISTS` 守卫，可重复重放；表数 222 → 226。
- **后端接口**：`/admin-api/saas/iot/space3d` 下导入 / 分页 / 详情 / 删除 / 导出 / 资产下载 / 绑定提案 / 绑定保存 / 变换保存 / 场景列表 / 场景绑定 / 场景激活；ZIP 体积 / 文件数 / 条目安全（路径穿越 / 绝对路径 / 反斜杠 / 符号链接 / 重复条目拒绝）、资产白名单、manifest 与 stats 对账；错误码 `SPACE_PACKAGE_*`（`1_100_054_000~015`）；虚拟实例拒绝执行，HA 错误原样中文提示，不伪造成功。
- **3D 空间页面**：包选择、完整模型 / 轻量标记模式切换、导入 / 导出、统计卡、Three 视口与对象拾取、选中面板（位置 / 旋转 / 缩放编辑保存）、绑定提案 → 保存 → 解绑回显、场景列表 / 绑定 / 激活结果；异常 ZIP 中文诊断；复用既有 three 懒加载，未引入新依赖。
- **MCP 工具（7 个，目录 39 → 46）**：`package.list`、`package.get`、`binding.propose`（low）；`binding.set`、`object.transform`、`scene.bind`（medium）；`scene.activate`（high，二次确认）。权限 / 审计 / 跨租户过滤复用既有机制；详见 `docs/agent-mcp.md` §12。
- **可选本地 HA 容器栈**：`deploy/ha-stack/`（`docker-compose.yml`、`.env.example`、README / OPERATIONS / TROUBLESHOOTING / SECURITY、安装 / 健康检查 / 备份 / 权限修复 / 清理 / MQTT 配置脚本、可选 systemd 单元）；不自动启动容器、不触碰本机既有容器；许可与复用判定见 `THIRD-PARTY-NOTICES.md`、`NOTICE`、`docs/license-audit.md`。
- **文档与版本**：`VERSION`、Maven `revision`、7 个前端 `package.json`、`saas.agent.mcp.server-version`、`AgentMcpService` 默认值、`docs/agent-mcp.md` 统一为 `1.0.14`；README、`docs/modules.md`、`docs/architecture.md`、`docs/development.md`、`deploy/local/README.md` 同步 1.0.14 库表与能力说明。
- **验证**：
  - 构建：后端 JDK 25 `mvn -pl yudao-server -am package -DskipTests` BUILD SUCCESS（jar 2026-12-23 12:51，196,949,146 字节）；前端 `vite build --mode prod` exit 0（12:51，space3d chunk 正常）。
  - 迁移 / schema：临时新库 init 01–04 + migrations（含 1.0.14）三轮 exit=0、每轮 226 表；migrations 重放两轮 + `1.0.14.sql` 复跑两轮 exit=0；主库 `1.0.14.sql` 复跑两次 exit=0；`scripts/verify-schema.py` DO 130 / 库表 226，0 差异；`deploy/local/verify.sh` PASS（4 容器 healthy、HTTP 200、登录 PASS、226 表、Redis PONG、schema 0 diff、后端 ERROR 0）。
  - API 回归：v1.0.10 60/60、v1.0.12 64/64、v1.0.13 原始 39/40（唯一失败为脚本硬编码表数 222 的断言漂移）+ 适配副本（仅表数 222→226）40/40；v1.0.14 新增 API 92/92 PASS（0 FAIL）：导入成功 / 统计核对 96 对象 / 89 物理 / 7 虚拟灯组 / 10 分区 / 5 房间 / 13 场景 / 35 模型、幂等重导、版本冲突、异常 zip 18 项拒绝、401 / 403 / 跨租户、资产下载头与穿越拒绝、绑定提案 / 保存 / 回读 / 冲突 / 解绑、transform 保存 / 回读 / 版本冲突 / 越界、场景绑定 / 原生 + 派生激活（mock HA 请求断言）/ unmapped / 实例缺失与不可达 / 401 / 虚拟实例拒绝 / 缺实例、导出 zip（PK 魔数、anchor 回写、checksums 重算、X-Bundle-Sha256、重导）、删除非空拒绝、MCP initialize 1.0.14 + tools/list 46 个含 7 新工具 + 权限 / needConfirm / 审计、清理复核。
  - 真实 Chrome（channel chrome, headless:false）：v1.0.10 28/28、v1.0.11 18/18、v1.0.12 48/48、v1.0.13 54/54；v1.0.14 新增 46/46 PASS：真实上传 11.9MB 样包、菜单「3D空间」、统计 96/89/7/10/5/13/35、完整模型 32 个去重 GLB 全部 200 且稳态加载 33/33、canvas readPixels 24,243 非背景像素、筛选与选中字段、transform 1.25 / 2.5 / 0.5 + rotY 90 + scale 1.5 保存刷新回读一致、轻量模式 0 GLB 且 7 个虚拟灯组可见、绑定提案 → 保存 → 回显 → 解绑、场景绑定 + 原生激活成功 1 / 失败 0、导出 zip 文件名 / PK 魔数 / 大小 / 哈希一致、异常包中文诊断、mock 实例下拉可选；0 pageerror / 0 console.error / 0 5xx。
  - HA 栈：8 个脚本 `bash -n` 全过、`--help` 8/8 退出 0、`compose config --quiet` PASS（未启动任何容器）；禁词 / 密钥扫描 0 命中；未新增 Maven / npm / Python 依赖。
  - 清理：空间包 / 绑定 / 变换 / 场景绑定 0/0/0/0；storage 0 文件；Redis v1014 键 0；测试 API key / 审计 0；演示基线设备 10、场景 5 未变；现有 homeassistant 容器未触碰；后端日志 ERROR 0。
  - 验证中发现的 5 个缺陷（three default 导出、后端对象类型字段、transform 嵌套 anchor 契约、实例列表加载被 init 中断、资产 ArrayBuffer 解包）均已修复并复验关闭。
- **已知边界**：64MB 服务级超限分支未实时压测（框架 multipart 上限先拦截）；业务拒绝以 HTTP 200 + 业务错误码返回；MCP needConfirm 实测 `binding.set` / `scene.activate`=true，`object.transform` / `scene.bind`=false；MCP 跨租户 401 分支在单租户环境被租户校验先行拦截；虚拟实例场景激活被拒绝（不伪造成功）；首次挂载偶发 GLB 计数瞬时重复后重载稳态收敛（非阻塞）；shellcheck 本机未安装，HA 栈未做真实容器联调；样包 / 截图 / 脚本均留仓库外。

## 1.0.13 (2026-12-21)

方案设计专业增强：户型设计器新增照度模拟、WiFi 热力图、自动回路规划三项专业分析（浏览器 Web Worker 计算，确定性可测），配套尺寸标注、3D 剖切与快捷键面板，结果与 v1.0.12 撤销/快照自动保存整合，并可导出中文 PDF 分析报告。纯增量变更：全库仍 222 张表（4 张既有表补 7 列），不新增 Maven / npm 依赖，不新增菜单与权限点，既有接口全部兼容。

- **库表（`backend/sql/migrations/1.0.13.sql`，幂等，`03-schema.sql` 末尾 4.10 节同步）**：`plan_room.room_type varchar(32)`（房间功能类型）、`plan_item.params_json jsonb`（点位专业参数覆盖：灯具四参数 / AP 射频参数）、`plan_main.analysis_json jsonb`（分析元数据：尺寸标注 `dimensions[楼层]`、回路 `circuits[楼层]`）、`prd_product` 四个照明默认字段 `light_flux_lm integer` / `power_w numeric(10,2)` / `beam_angle_deg integer` / `color_temp_k integer`；全部 `to_regclass` 守卫 + `ADD COLUMN IF NOT EXISTS` + `COMMENT`，可重复重放；表数仍 222。
- **计算内核（`frontend/admin/src/views/saas/plan/designer/analysis/`）**：`standards.ts`（GB 50034-2013 13 类场所参考照度 / U0 / LPD，按 `room_type` 或房间名关键词匹配；ITU-R P.1238-12 频段与墙体 / 门窗衰减表）、`illuminance.ts`（朗伯点光源 + 0.75m 计算面 + 0.25m 网格，维护系数、墙体 / 门窗遮挡、维护系数与 LPD 计算，输出房间 / 全层平均 / 最小 / 最大 / U0 / LPD / 达标判定与达标率）、`wifi.ts`（`L = 20·log10(f_MHz) + N·log10(d_m) + Lf − 28`，2.4G N=28 / 5G N=30，逐房间覆盖与弱区、2.4G 1/6/11 与 5G 非重叠信道建议、AP 数量建议）、`circuits.ts`（80% 降额，照明 10A/16 点、插座 16A/8 点、空调 20A/1 点，类型隔离 + 房间分组贪心装箱，过载 / 超点提示，未纳入清单）、`adapters.ts`（点位类型 1/3/6/9 与 `deviceDomain` / 名称兜底分类，参数优先级 `params > lightingDefaults > 默认`）、`geometry.ts` / `colorScale.ts` / `worker.ts` / `client.ts`（module Worker 懒创建，无 Worker 环境同步兜底）；4 个 Vitest 规格 59 条单测。
- **后端**：`GET /saas/plan/designer/get` 下发顶层 `analysis`、每房间 `roomType`、每点位 `params` 与产品级 `lightingDefaults`（四字段任一非空才返回）；`PUT /saas/plan/designer/snapshot` 支持保存 `roomType` / `params` / `analysis`（`null` 保留原值、空串 / `{}` 清空，`analysis` 仅在乐观锁成功后落库，409 冲突不落）；新增 `POST /admin-api/saas/plan/analysis/pdf`（`saas:plan:query`，PDFBox 3.0.8 + 内置 NotoSansSC 子集嵌入，A4 自动分页与页脚页码；未运行段落给出「未运行 WiFi 热力图」「未运行回路规划」提示），错误码 `REPORT_INVALID=1110010703`（无任何分析段）、`REPORT_TOO_LARGE=1110010704`（>2MB）、`planId` 不存在复用 `PLAN_NOT_EXISTS=1100003000`；产品保存 / 详情 / 设计器下发四个照明默认字段（`FieldStrategy.ALWAYS` 支持清空）。
- **设计器 UI**：工具栏新增「分析 / 标注 / 快捷键 / 3D 剖切」四个入口；右侧分析面板三 Tab —— 照度模拟（运行、摘要、逐房间明细表、8 段色带图例、热力叠加层 canvas、免责声明）、WiFi 热力图（运行、AP 列表与参数摘要、覆盖率 / 最弱 dBm / 推荐 AP 数、弱区、图例、热力叠加层、免责声明）、自动回路（重新规划、回路卡片：名称 / 类型 / 断路器 / 负载与容量 / 使用率 / 房间点位 / 拆分 / 合并 / 模拟断电，未纳入清单、负载摘要与免责声明）；画布新增尺寸标注层（两点落标注、米制长度、双击删除）与热力叠加层；快捷键面板（`?` 打开 / `Esc` 关闭，列明撤销重做 / 微移 / 缩放 / 标注 / AP / 帮助）；Inspector 新增「照明参数」（光通量 / 功率 / 光束角 / 色温）与「WiFi 参数」（发射功率 / 频段 / 信道 / 天线增益）覆盖与「恢复产品默认」；RoomEditor 新增房间功能类型下拉；「在画布上添加 AP」自动从产品库选取 AP / 无线网关类产品并落 `pointType=9` 点位；回路「模拟断电」在画布置灰对应点位；3D 剖切直达孪生视图并带 0.40–2.60m（默认 1.22m）高度滑块。全部修改走 v1.0.12 既有撤销 / 重做与 650ms 防抖快照自动保存；分析图表与图标均内联 SVG / canvas，未引入新依赖。
- **文档与版本**：`VERSION`、Maven `revision`、7 个前端 `package.json`、`saas.agent.mcp.server-version`、`AgentMcpService` 默认值、`docs/agent-mcp.md` 统一为 `1.0.13`（MCP `initialize` 返回 `serverInfo.version=1.0.13`，工具仍 39 个）；README、`docs/modules.md`、`docs/architecture.md`、`docs/development.md`、`deploy/local/README.md` 同步 1.0.13 库表列与能力说明。
- **验证**：后端 JDK 25 `mvn -pl yudao-server -am package -DskipTests` 通过；前端 `vite build --mode prod` 通过；临时新库 `init 01–04 + migrations` 三轮 + 迁移 ×2 + 1.0.13 ×2 全部 exit=0（幂等、222 张表、7 列类型正确）；`deploy/local/verify.sh` PASS（222 张表、schema vs code 0 差异、后端 ERROR 0 行）；内核单测 **59/59**；基线 API **60/60**、v1.0.12 API **64/64**、v1.0.13 新增 API **40/40**；基线真实 Chrome **28/28**、v1.0.11 **18/18**、v1.0.12 **48/48**、v1.0.13 真实 Chrome（`headless:false`）**54/54**，覆盖：三 Tab 与工具栏入口、照度模拟（demo 一层 6 房间、平均 35 lx、6 行明细、8 段图例、0.25m 网格热力 canvas、免责声明）、尺寸标注落点 / 自动保存 / 撤销重做、灯具光通量覆盖 → 自动保存 → 撤销 / 重做 / 恢复默认、房间功能类型 → 自动保存 / 撤销 / 重做、识别既有智能网关为 AP 并于画布新增 AP（挂靠产品库 990010，`pointType=9`）、WiFi 分析与热力图、AP 发射功率覆盖 / 撤销、回路规划 10 路 / 总负载 3284 W / 过载 0、拆分 N→N+1 → 合并回 N → 撤销回 N+1 → 重做回 N、模拟断电与恢复供电置灰点位一致、界面导出中文 PDF（44,743 字节 2 页，NotoSansSC 子集嵌入，标题 / 方案名 / 楼层 / 免责声明 / GB 50034-2013 / WiFi / ITU-R P.1238-12 / 自动回路 / 客厅-照明回路 等关键词全命中，无 U+FFFD / □）、3D 剖切滑块 1.22→1.12、200㎡ 合成场景 Worker 性能与确定性（40 灯 3200 网格照度首次 24ms / 复算 12ms 且两次 stats 一致；2 AP WiFi 3ms；60 灯 + 20 插座 + 4 空调 → 4 照明 / 4 插座 / 4 空调共 12 路、总负载 19440 W、4 路 4000W 空调过载并给出 issues；连续 5 次计算 JS 堆增长 0MB）；全程 0 pageerror / 0 console.error / 0 5xx；验证后演示数据已清理还原基线。
- **已知边界**：照度 / WiFi / 回路均为快速设计估算（免责声明已在 UI 与 PDF 明示），不含家具、反射、IES 配光文件、同频干扰与天线方向图，不作为施工图审查或验收依据；WiFi 采用 ITU-R P.1238-12 通用对数距离模型（距离系数 N 不乘 10），墙体衰减取常见建材典型值；内置 `NotoSansSC-Regular.ttf` 为可变字体默认 Thin 字重，报告字重偏细但中文可正常提取显示（与合同模块共用）；分析报告 PDF 分页为轻量实现，未对超大表格做压测；产品库无 AP / 无线网关类产品时「在画布上添加 AP」会提示先在产品库新增。

## 1.0.12 (2026-12-21)

交互与可靠性底座：户型设计器补上 50 步撤销重做、整层设计快照事务保存、650ms 防抖自动保存、`expectedRevision` 乐观锁 409 冲突处理、离页保护与用户隔离的 IndexedDB 本机草稿；关键写接口支持 `X-Request-Id` 幂等；新增分享活动时间线 `plan_share_activity` 与 AI 用量账本 `ai_usage_record`、AI 能力配置 `ai_capability_config`；补打印 / 减少动态效果 / 键盘焦点基础样式。全库 218 → 222 张表，不新增任何 Maven / npm 依赖，现有细粒度接口全部兼容。

- **库表（`backend/sql/migrations/1.0.12.sql`，幂等，`03-schema.sql` 末尾同步）**：新增 `plan_share_activity`（分享活动：打开 / 翻页 / 停留 / 回执 / 设备操作，索引 `(tenant_id, share_id, create_time desc)` 与 `(tenant_id, plan_id, create_time desc)`）、`ai_usage_record`（AI 用量账本，唯一索引 `(tenant_id, request_id) WHERE request_id IS NOT NULL` 保证记账幂等）、`saas_idempotency_record`（幂等回执兜底，唯一索引 `(tenant_id, user_id, idem_key)`）、`ai_capability_config`（llm / asr / ocr 三能力配置，唯一索引 `(tenant_id, capability)`）；`plan_main`、`plan_floorplan`、`prj_project`、`prd_product` 增加 `revision INTEGER NOT NULL DEFAULT 0`。
- **设计器快照与乐观锁**：新接口 `PUT /saas/plan/designer/snapshot`（`saas:plan:update`）一次事务保存整层设计：户型图（仅更新）、房间 / 墙体 / 开口（有 id 更新、无 id 且带 `clientId` 新建并回传 `idMap`）、点位仅更新 `posX/posY/rotation/iconKey/pointSize`（绝不改金额），按 `deleted.{openingIds,wallIds,roomIds}` 顺序删除并校验归属；`expectedRevision` 必填，原子 `UPDATE plan_main SET revision = revision + 1 WHERE id = ? AND revision = ?`，0 行即 409「数据已被其他页面更新（当前版本 N），请刷新后重试」，整体回滚（含 revision）；错误码 `SNAPSHOT_REVISION_REQUIRED=1110010701`、`SNAPSHOT_TOO_LARGE=1110010702`。`GET /saas/plan/designer/get` 顶层返回 `revision`；现有细粒度写接口保留兼容，成功后同样递增 `plan_main.revision`。
- **设计器交互（前端）**：`useDesignerHistory.ts` 整文档 JSON 快照历史，50 步上限；工具栏撤销 / 重做按钮与 `Ctrl/⌘+Z`、`Ctrl/⌘+Shift+Z`、`Ctrl+Y` 快捷键（输入框内不拦截）；方向键微移选中点位 1px、`Shift+方向键` 10px（房间同样支持，每次按键一步历史）；`useDesignerSnapshot.ts` 650ms 防抖自动保存、3s 起指数退避重试（最大 10s）、`data-testid="save-status"` 状态（saved / saving / dirty / conflict / error / offline）、工具栏「保存」即时保存；409 冲突弹窗（暂不处理 / 保留本地修改并覆盖 / 加载最新版本，加载最新后同步新版本号，覆盖前先取最新 revision）；离页保护：脏状态 `beforeunload` 拦截 + 路由离开确认「有未保存的修改，确定离开吗？」（继续编辑 / 离开，离开前落一份本机草稿）；本机草稿存 IndexedDB `oss-designer-drafts`，键为 `{租户}:{用户}:{planId}` 用户隔离，刷新后版本一致且内容不同时弹「发现本机未保存的草稿」（丢弃 / 恢复），保存成功或退出系统（`deleteAllDrafts`）自动清理。对应改造 `DesignerToolbar.vue`、`DesignerCanvas` 选中、`useDesigner.ts`、`useDesignerEdit.ts`、`api/saas/plan/designer.ts`、`utils/designerDraftDb.ts`。
- **写接口幂等（`SaasIdempotencyFilter`）**：`/admin-api/saas/` 下 POST / PUT / DELETE 请求携带 `X-Request-Id` 或 `Idempotency-Key`（`^[A-Za-z0-9_-]{1,64}$`，非 multipart、≤2MB）时生效；Redis `saas:idem:{tenant}:{user}:{key}` 24h + DB `saas_idempotency_record` 兜底（Redis 被清后仍可回放）；同 key 同 body 哈希直接回放首次成功响应，同 key 不同内容统一 409「请求编号已被用于不同内容的请求，已拒绝」，并发处理中 409；失败响应不占编号，可用同 key 重试；未携带请求头直接放行。前端 `utils/requestId.ts` 为设计器快照等关键写请求生成请求编号，保存成功后换新编号；axios 拦截器对 `code=409` 不弹全局提示，交给页面处理并保留 `err.code / err.data`。
- **分享活动时间线**：公开页 `POST /saas/plan/share/public/{token}/activity` 仅接受 `page` / `dwell`（其它返回 `SHARE_ACTIVITY_TYPE_INVALID=1110010514`，每 IP 120 次/分钟限流 `1110010505`）；`open`（打开公开数据）、`receipt`（提交回执）、`control`（设备操作）由服务端自动记录；管理端 `GET /saas/plan/share/activity/list?shareId=|planId=&limit=`（1..200，必须带其一否则返回空数组 fail-closed，按部门数据范围校验，不返回 IP / UA）。分享页 `PlanReader.vue` 加载后上报 page(1)，`visibilitychange` 隐藏或 `pagehide` 且停留 ≥500ms 时以 `keepalive` 静默上报 dwell；`ShareDialog.vue` 每条链接新增「活动轨迹」按钮与时间线弹窗（共 N 条记录 · 累计停留 X 秒，按类型着色，展示秒级停留、页号、时间戳与回执摘要）。
- **AI 用量账本与能力配置**：`POST /saas/ai/usage/record`（`scene` 必填；`requestId` 相同返回已有记录、不重复记账；`totalTokens` 空时自动补齐；`amount` 缺省时按本租户 llm 能力 `extra` 的 `inputPricePer1k` / `outputPricePer1k` 计算，HALF_UP 6 位）、`GET /saas/ai/usage/page`、`GET /saas/ai/usage/summary?days=`（总量 / 成功失败数 / 按场景 / 按天）；`GET /saas/ai/capability/list`（固定 llm / asr / ocr 三项，apiKey 仅返回 `****` + 末 4 位）、`PUT /saas/ai/capability/save`（apiKey 留空=保留原值、`__CLEAR__`=清空；baseUrl 须 http(s) 且 ≤255；timeoutMs 夹到 1000..120000；非 llm 能力字段可清空覆盖）、`GET /saas/ai/capability/status`（`{checkedAt, llm, asr, ocr}`，每项 `available / unavailable / not_configured` 与中文 `statusText`；llm 已配置即视为可用，asr / ocr 实测 `GET {baseUrl}/health` 800ms 超时；llm 已配置时合并判定上方大模型配置）。管理端 `/agent/llm` 顶部新增 AI 能力状态条 `AiStatusBar.vue`（三枚状态胶囊 `[data-testid="ai-status-bar"]`），下方新增「AI 能力配置（可选）」三张卡片（服务商 / 接口地址 / API Key 掩码 / 模型 / 超时 / 开关 / 附加配置 / 备注 / 保存 / 清除密钥），原大模型配置表格保留；复用既有权限 `saas:agent:llm:query / update`，无新菜单。`AiCapabilityConfigDO` 可变字段使用 `FieldStrategy.ALWAYS`，保证清空密钥 / 地址 / 备注可真正写入。
- **可访问性与打印基础样式（`styles/a11y-print.scss`，`main.ts` 引入）**：`prefers-reduced-motion: reduce` 时全局动画 / 过渡压到 0.01ms；`:focus-visible` 统一 2px 主色轮廓；`@media print` 仅作用于后台壳（`body:not(.sp-scroll-open)`），隐藏侧栏 / 顶栏 / 标签栏（同时兼容自定义 `.v-layout` 布局与上游 `.sidebar-container` 等类名）、取消内容区绝对定位与顶栏占位、解开内部滚动，白底与细线表格，分享演示页打印规则不受影响。
- **文档与版本**：`VERSION`、Maven `revision`、前端各 `package.json`、`saas.agent.mcp.server-version`、`docs/agent-mcp.md` 统一为 `1.0.12`（MCP `initialize` 实测 `serverInfo.version=1.0.12`）；`README.md`、`docs/modules.md`、`docs/architecture.md`、`docs/development.md` 同步 4 张新表（全库 222 张）与 1.0.12 能力说明。
- **验证**：后端 JDK 25 `mvn -pl yudao-server -am package -DskipTests` 通过；前端 `vite build --mode prod` 通过；临时新库 `init 01–04 + migrations` 连续三轮全部通过（幂等、222 张表、4 张新表与 4 个 `revision` 列齐全）；`deploy/local/verify.sh` PASS（222 张表、schema vs code 0 差异、后端 ERROR 0 行）；基线 API E2E **60/60**、基线真实 Chrome E2E **28/28**、v1.0.11 Chrome 回归 **18/18**；v1.0.12 新增 API 验证 **64/64**、新增真实 Chrome（`headless:false`）E2E **48/48**，覆盖：方向键 55 次 → 自动保存落库 X+55 → 撤销 50 步回 +5（撤销键禁用）→ 重做 10 步 +15 → 刷新保持且历史清空、`Ctrl+Z` / `Ctrl+Shift+Z` / `Ctrl+Y` 快捷键、双页面并发保存 409 冲突弹窗（版本号一致、数据不被覆盖）、「加载最新版本」后再保存成功、「保留本地修改并覆盖」成功、保存失败进入 error 状态、IndexedDB 草稿键 `{租户}:{用户}:{planId}`、`beforeunload` 拦截、刷新弹「恢复草稿 / 丢弃草稿」→ 恢复后自动保存落库并清除草稿、未保存离页确认「继续编辑」留页、工具栏「保存」后不再拦截、确认「离开」时落本机草稿、退出系统后草稿清空；公开分享页真实打开后服务端记录 open / page / dwell（dwell ≥500ms）且管理端弹窗时间线显示条数 / 累计停留 / 秒级停留 / 时间戳、不泄露 IP/UA；AI 状态条三态（已连接 / 不可用 / 未配置）与配置卡片字段、密钥仅掩码展示；`prefers-reduced-motion` 过渡压零、`Tab` 焦点 2px 轮廓、打印媒体隐藏侧栏 / 顶栏并白底；全程 0 pageerror / 0 console.error / 0 5xx。实测顺带修复两处前端问题：冲突弹窗「加载最新版本」后未同步新 `revision` 导致下一次保存再次 409；打印样式原选择器未匹配本仓库自定义后台壳导致打印不隐藏侧栏。
- **已知边界**：`AgentLlmClient` 真实调用自动记账本版未接入（保留 `/saas/ai/usage/record` 供调用方上报，后续版本再接入聊天主链路）；`control` 活动记录依赖该分享允许设备操作；asr / ocr 能力状态为保存后即时 HTTP 探测（不可达显示「不可用」，不影响主流程）。

## 1.0.11 (2026-12-21)

界面与开箱体验小版本：修复数据大屏首屏环形图空态叠字与项目列表操作列贴边，教务板块改为可选、默认关闭并排到侧栏底部；无库表结构变更（仍为 218 张表），无接口破坏性变更。

- **数据大屏首屏**：`/screen` 的「设备类型分布」环形图此前只在挂载后 300ms 画一次、之后每 5 秒重绘，概览数据返回前会先画「暂无设备」空态，并与始终显示的圆心「设备总数」重叠最长约 5 秒。现新增 `watch([domainStats, workbench, widgetsLoaded, loggedIn])` 在数据到位后 `nextTick` 立即重绘环形图与 30 天趋势图；圆心 `.ring-center` 仅在 `domainStats.length > 0` 时渲染，空态不再出现叠字。5 秒定时器保留作兜底。
- **项目管理 → 项目列表操作列**：施工看板 / 施工中 / 作废 / 单据下拉 / 签约 / 编辑 / 删除 共 7 个操作此前直接平铺，Element 仅给相邻 `el-button` 加左间距，导致 `el-dropdown` 与前后按钮贴边。现包入 `.op-cell`（flex 居中 + `gap: 4px 8px` + 自动换行，子项左 margin 清零）；400px 固定列宽下实测最小间距 8px、无溢出。
- **教务管理改为可选板块（默认关闭）**：`ModuleRegistry` 中 `edu` 改为 `defaultEnabled=false`、`defaultSort=260`；初始种子菜单 `904100` 的 `sort` 由 5 调整为 260；新增幂等迁移 `backend/sql/migrations/1.0.11.sql`，仅首次升级（旧种子 `sort=5`）时把既有租户的 `edu` 开关置为关闭，后续重复执行不覆盖管理员在「系统管理 → 板块管理」手动开启的状态。开启后菜单显示在侧栏最底部，关闭时菜单、前端路由与 `/saas/edu` 接口一并不可用（404）。一般智能家居 / 门店公司无需教务，开箱默认隐藏。
- **文档与版本**：`VERSION`、Maven `revision`、前端各 `package.json`、`saas.agent.mcp.server-version` 与 `docs/agent-mcp.md` 统一为 `1.0.11`（MCP `initialize` 实测返回 `serverInfo.version=1.0.11`）；README、`docs/modules.md`、`docs/architecture.md`、`docs/agent-mcp.md` 标注教务为可选板块及默认关闭/底部排序规则。
- **验证**：后端 JDK 25 `mvn -pl yudao-server -am package -DskipTests` 通过；前端 `vite build --mode prod` 通过；全量新库 init 01–04 + migrations 至 1.0.11 通过且 migrations 重复执行幂等、218 张表、教务菜单 `sort=260` 且无强制开关行（走板块默认关闭）；升级迁移模拟验证「首次关闭既有租户 + 管理员手动开启后重复执行不被覆盖」；`deploy/local/verify.sh` 通过（218 张表、schema vs code 0 差异、后端 ERROR 0 行）；基线 API E2E **60/60**、真实 Chrome E2E 基线 **28/28**；新增 v1.0.11 真实 Chrome 验证 **18/18**（默认无教务菜单、直接访问 `/edu/course` 进 404、板块管理开启后侧栏末尾显示教务、再次关闭恢复、大屏概览延迟 1.5s 期间圆心不显示且数据到达后立即绘制、项目列表操作列最小间距 8px 无重叠无溢出，0 pageerror / 0 console.error / 0 5xx）。

## 1.0.10 (2026-12-21)

闭环「方案工作台 → 分享页回执」链路：客户在分享页点「确认方案 / 有疑问 / 想调整方案 / 预约沟通」→ 回执落到 `plan_share_receipt` → 管理端「分享给客户」弹窗看列表 / 处理 / 方案确认率 → 外部 Agent 通过 MCP 工具拉取。全库 217 → 218 张表，MCP 工具 37 → 39 个。

- **库表**：新增 `plan_share_receipt`（`backend/sql/migrations/1.0.10.sql` 幂等迁移 + `03-schema.sql` 4.6 同步；租户 / 分享 / 方案 / 类型 / 留言 / 称呼 / 联系电话 / 状态 / 处理备注 / 处理人 / 处理时间 / 提交 IP / 标准审计列，索引 `(tenant_id, share_id)` 与 `(tenant_id, plan_id)`）。
- **客户分享页回执**：`POST /saas/plan/share/public/{token}/receipt`（免登录，复用 token 校验与错误码；类型 1–4、留言 ≤500、称呼 ≤60、电话 5–30 位数字；每 IP 每分钟 10 次限流 `SHARE_RECEIPT_RATE_LIMITED`；不记录敏感日志）。分享页底部新增固定回执条 `ShareReceipt.vue`（确认方案为主按钮 + 有疑问 / 预约沟通；弹窗选类型、填称呼 / 电话 / 留言），提交后即时切换「已确认」态与确认时间，顶栏显示「客户已确认」徽标；公开数据 `GET /saas/plan/share/public/{token}` 增加 `confirmed` / `confirmTime`。
- **管理端分享弹窗**：接口 `GET /saas/plan/share/receipt/list`、`PUT /saas/plan/share/receipt/handle`、`GET /saas/plan/share/receipt/stats`（`saas:plan:query / update`，按部门数据范围校验）；`ShareDialog.vue` 展示每条链接的最近打开时间、已确认 / 未确认、回执数与待处理数，并新增「客户回执与确认率」区：方案确认率（= 已确认方案数 ÷ 已分享方案数 × 100%，仅统计未撤销且未过期的有效分享）、各类型计数、回执列表与「标记处理」（处理备注 / 处理时间）。
- **MCP 工具**：新增 `plan.share.receipt.list`（可按 planId / status / receiptType / limit 过滤，电话脱敏、留言截断 200 字）与 `plan.share.receipt.stats`（方案确认率与回执统计，不传 planId 按当前账号数据范围看全店），均为 low 风险免确认，站内助手映射 `saas:plan:query`；工具目录 39 个。
- **验证**：后端 JDK 25 `mvn -pl yudao-server -am package -DskipTests` 通过；前端 `vite build --mode prod` 通过；全量新库 init 01–04 + migrations 至 1.0.10 通过且重复执行幂等、218 张表；`deploy/local/verify.sh` 通过（218 张表、schema vs code 0 差异、后端 ERROR 0 行）；API E2E **60/60**、真实 Chrome E2E **28/28**（含 390×844 手机视口，0 pageerror / 0 console.error / 0 5xx）覆盖回执提交（四类型 / 非法参数 / 超长 / 非法电话 / 撤销与过期 token / 10 次每分限流）、公开页未确认→已确认→刷新保持、提交补充「想调整方案」、全屏交互 PPT 打开时回执条隐藏、管理端弹窗回执列表与标记处理、确认率 100% 统计、链接摘要同步、MCP 两工具 Schema / 调用 / 过滤与电话脱敏（`138****8000`），MCP `initialize` 返回 `serverInfo.version=1.0.10`。

## 1.0.9 (2026-12-19)

修复交付册内页在窄容器里溢出 16:9 的问题（局域网演示验收发现；仅前端，无库表与接口变更，全库仍为 217 张）：

- **交付册 16:9 设计画布自适应缩放**：`DocPagePreview` 新增 `canvas` 模式——内层按 1280×720 固定设计尺寸排版，外层 `ResizeObserver` 按容器宽度 `transform: scale()`（与全屏交互 PPT `PlanReader` 的 scale-to-fit 同一思路）。此前页面按流式 px 排版，装进比 1280 窄的容器（分享页交付册 1152、交付册编辑预览约 992）时内容按原字号撑高，10 个空间的「方案概览」最后一行卡片会被页脚压住并裁切。
- **适用出口**：客户分享页内嵌交付册 `ShareDeck`（桌面宽屏 `>860px` 启用 canvas；窄屏保持原有的单列流式版式与高度自适应）、管理端「方案交付册」预览舞台（同样仅在宽屏启用）。打印页 `/plan/doc-print`、全屏交互 PPT `PlanReader`、手机窄屏均走原路径，不受影响。
- **本地验证**：前端 `vite build --mode prod` 通过；真实 Chrome 实测 1600×1000 分享页 8 张内嵌页 `main.scrollHeight - clientHeight = 0`（修复前方案概览溢出 77px）、编辑预览 `overflow=0`（修复前 77px）、打印 9 页 `overflow=0`、PlanReader 10 页 3D 交互正常、390×844 手机端仍为流式版式（`canvas=false`、无 transform）、0 console/pageerror；MCP `initialize` 返回 `serverInfo.version=1.0.9`。

## 1.0.8 (2026-12-19)

验收剩余 7 项风险闭环（继续 1.0.x 小版本节奏，不新增第三方依赖、不新增库表，全库仍为 217 张）：

- **知识库无 embedding 也可用：关键词模式**：新增 `KbEmbeddingConfigService.isReady()`（配置存在 && enabled=1 && dimensions=1536，不抛异常）；未配置/未启用/维度不符时上传文档跳过向量化，正常解析切块并写 `embedding=NULL`、`status=3`、`errorMsg=null`；已配置但 embedding 服务不可达/超时同样降级关键词索引且不把文档标失败。`KbRetrieveService` 新增中文 2-gram + 英文/数字词（停用词过滤、去重、最多 8 token）的 `keywordSearch`：SQL 词级 OR `ILIKE` 取候选 200 条，Java 按命中词数 → 总出现次数 → id 排序取 topK，`score=null` 不造假分；无向量服务时自动走关键词通道，`BrandKbAskRespVO` 返回 `retrievalMode` / `retrievalModeLabel`，文档列表/问答页展示「关键词检索/需重建」标识；`KbDocumentRespVO` 新增 `needsRebuild`（语义就绪且已就绪文档存在 NULL 向量分块）；「向量化配置」保存 mock 模型后旧文档可一键「重建」补写向量并切回 `vector`。调研对齐业界做法：Dify 经济模式采用 Jieba + 倒排索引；本项目不引入 PostgreSQL 扩展（pg_trgm 3-gram 偏英文、pg_bigm 需额外扩展且仅 GIN/LIKE 支持中文），以中文 2-gram 词级候选 + Java 打分落地。
- **手工入库回写采购单与表头 `received_qty`**：`pur_order` 新增 `received_qty INT NOT NULL DEFAULT 0`（`03-schema.sql` 同步并回填历史值为明细 SUM）；采购单入库、手工入库共享同一事务回写逻辑：`PurchaseOrderMapper.updateReceiptSummary` 写表头 `received_qty` / `warehouse_id` 且不碰状态；`StockChangeReqVO` 新增可选 `purchaseOrderId`，`StockServiceImpl.stockIn` 校验采购单存在且 `status=3`（否则 `ORDER_INSTOCK_FORBIDDEN`），按 `productId` 跨明细分摊、待收不足拒绝 `ORDER_RECEIPT_QTY_EXCEED`（新增错误码 1100007119，整事务回滚），全满置 `status=4` 否则保持 3；不传 `purchaseOrderId` 的行为不变，内部采购入库不二次回写。ERP 表头 `received_qty = SUM(明细)`、行级明细为唯一收货台账，与 Odoo `purchase_stock` 的 `qty_received` / `receipt_status` 一致。前端入库弹窗新增「关联采购单（可选）」下拉（仅列出已审核待入库单据，可清空为纯手工入库）。
- **售后联动种子开箱可用 + 告警防刷单**：`04-seed.sql` 与 `1.0.8.sql` 新增演示售后类型 107151「演示·标准售后」、联动规则 107161 `alert.aftersale`（`enabled=true, config={"typeId":107151}`）与 107162 `acceptance.followup`（默认关闭，指向同一演示类型）；`AlertEvaluator` 增加进程内 `activeAlerts` 状态集（key=`ruleId:objectType:objectId`），仅状态首次进入时落事件并触发联动，持续超阈值期间不重复落库/建单，恢复后移除状态；保留 10 分钟 `countRecent` 兜底，重启后首轮只生成 1 条事件 + 1 张工单，后续扫描不增长。
- **客户池公司名搜索**：`CustomerMapper.selectPoolPage` 的 keyword 条件追加 `OR company_name LIKE kw`，搜索框 placeholder 更新为「名称 / 手机号 / 编号 / 公司名」。
- **合同演示模板 / 印章合规标识**：合同模板 107001 更名为「演示·智能家居系统安装服务合同模板」，说明显式写明仅用于流程体验、不含真实合同条款、正式使用前替换 PDF 底稿并上传启用正式印章；底稿 PDF 重制为 148316B、带中文「演示模板 DEMO」图像水印；印章 107201 更名「演示·合同专用章」；模板列表顶部增加演示模板说明条、行内展示「演示模板」标签。对齐 Documenso 用 `[TEST]` 标识与占位内容、不内置真实合同/印章的做法。
- **大屏公开空态与 `/stats/screen/config` 权限**：`04-seed.sql` / `1.0.8.sql` 写入 11 条默认大屏卡片（全开，ID 107301~107311，前端安全整数，后台「大屏配置」可逐项编辑/关闭）；`useScreenData` 登录态自动获取当前租户分享 token 再取公开组件，修复公开接口无 token 401 时 `widgetsLoaded=false` 误显示全套默认卡片的问题；`renderTrend` 独立读取 `--scr-text-dim` 修复 `cDim is not defined` 运行时错误；无卡片时登录态显示「大屏还没有展示卡片」+「去配置大屏卡片」按钮，未登录带 token 显示「请联系管理员在大屏配置中启用展示卡片」，未登录无 token 显示分享链接引导，均隐藏后台入口。把 `saas:screen:config:update` 按钮菜单 902702 及角色授权（role 1 / 900001）、大屏菜单 900336 / 900337 授权补入 1.0.8 迁移与种子，并修复联动规则下拉小整数 `typeId` 未转字符串导致的回显为数字问题。
- **本地验证数据清理**：新增可审计清理脚本（先盘点再事务删除）并清理本地 DB 验证残留：KB 文档/分块/embedding 配置、测试 LLM 配置与 Agent 知识库配置、测试 API Key/审计/会话、v1.0.7/v1.0.8 回归采购单/库存流水、回归/全景/验收客户与项目任务、测试售后工单与类型、告警回归规则与事件、测试合同；保留系统菜单/角色、FMS、合同演示模板 107001/印章 107201、IoT 演示 107001（设备 107401/107402、规则 107001）、售后类型 107151、联动规则 107161/107162、产品 990001~990013、方案 990001 与 11 张大屏卡片；清理后重启验证开箱 `alert.aftersale` 首轮生成 1 条事件 + 1 张 type=107151 工单，下一轮不增长。
- **演示数据说明**：`README.md` 新增演示数据与正式部署替换指引；`docs/modules.md`、`docs/development.md`、`deploy/local/README.md` 同步 1.0.8 迁移与种子说明；`VERSION`、Maven `revision`、前端各 `package.json`、`saas.agent.mcp.server-version`、`docs/agent-mcp.md` 统一升至 `1.0.8`。
- **本地验证**：后端 JDK 25 全量打包通过、前端 `build:prod` 通过；全量新库（init 01~04 + migrations 1.0.4/1.0.6/1.0.7/1.0.8）全 exit=0、217 张表、大屏 11 卡片/演示模板与印章/角色授权/联动种子校验通过；`deploy/local/verify.sh` 全过（schema vs code 0 差异、后端 ERROR 0 行、容器 healthy、MCP `initialize` 返回 `serverInfo.version=1.0.8`）；API E2E 基线 **55/55** + 新增 **36/36**（KB 关键词模式全链路、手工入库部分/收完/已入库拒绝/超收回滚/表头=SUM 明细、客户池公司名、合同演示标识、联动种子与告警 70s 不刷单）；真实 Chrome E2E 基线 **37/37** + 新增 **21/21**（KB 横幅与关键词标签、需重建标签、入库关联采购单下拉、客户池占位、合同演示模板标识、大屏登录/公开三种空态、配置页保存、`/stats/screen/config` 权限、0 pageerror）。

## 1.0.7 (2026-12-19)

验收回归修复与基础主数据补齐（继续 1.0.x 小版本节奏，不新增第三方依赖、不新增库表，全库仍为 217 张）：

- **P0 公开分享接口无 `tenant-id` 报 500**：`ModuleServiceImpl` 的 `loadSnapshot` / `updateModule` / `resetModules` mapper 查询全部包进 `TenantUtils.execute(tenantId, ...)`；此前板块过滤对无租户上下文的公开请求触发 `getRequiredTenantId()` NPE。兜底租户取 `saas.module.default-tenant-id`（默认 1）。公开方案分享、token 控制、PPTX 下载在未登录/无租户头下均返回 200。
- **P1 种子与 1.0.7 迁移补齐**：新增 `backend/sql/migrations/1.0.7.sql`（全部 `WHERE NOT EXISTS` / 条件 UPDATE 守卫，整文件可反复重放），`04-seed.sql` 同步新库种子并修正菜单清理把有子菜单的分组一并删掉的缺陷（加子菜单存在守卫）：
  - 补回 4 个孤儿菜单父级：**租户管理（181）**、**文件管理（193）**、**API 日志（88）**，并补齐超管角色授权（含租户列表 / 文件列表 / 访问日志 / 错误日志子菜单）；
  - 文件存储主配置 `infra_file_config` id=1：DB 存储（`FileStorageEnum.DB`）、`master=true`、`config` 为带 `@class` 的 `DBFileClientConfig` JSON、domain 指向本地网关；上传、知识库入库、合同 PDF 不再 500；
  - 电子合同模板 `ele_contract_template` id=107001（MB-DEMO-107001，内置 4 个占位字段 partyA / projectName / contractAmount / signDate）+ **PDF 底稿**与**演示印章**（`ele_seal` id=107201，印章图/底稿随种子以 bytea 写入并落 `infra_file_content`，无需外链），新建合同 → 生成 PDF → 下载 → 签署 → 验签全链路可用；
  - 售后解决方式 3 条（现场调试完成 / 更换配件 / 远程指导解决，`crm_aftersale_solution` 107101~107103），完工、关单弹窗可正常选择；
  - FMS 账套 id=107001（小企业会计准则、已初始化）+ 本位币 / 财务参数 / OWNER 成员 / 4 个凭证字（记收付转）+ 12 个标准科目模板与账套内科目；`03-schema.sql` 与迁移补齐 29 个 `fms_*_seq`（PG `INPUT` 主键走 `@KeySequence`），并修复 `YudaoSqlInjector` 未注册 `SelectForUpdateMethod` 导致 `selectOneForUpdate` 语句缺失的问题，凭证可正常录入（返回 id 10000001+）；
  - IoT 中性演示数据：客户 / 项目 / 空间 / 虚拟网关实例（`virtual://ha-demo`）/ 温湿度与灯设备 / 严重级阈值告警规则（type=3, gt 30, level=3）。同步修复 `DeviceServiceImpl.fetchStateSnapshot`：`virtual://` 实例直接回读本地设备 state 快照（绕开真实 HA 的 token / URL 校验），每 60 秒扫描可产生 level=3 告警事件，并在开启 `alert.aftersale` 联动后自动建售后工单。
- **P2 采购 → 库存闭环回写**：`PurchaseOrderServiceImpl.receiveIntoStock` 在入库同事务中回写采购单表头 `warehouse_id`（仅未指定仓库时）与明细 `received_qty`；`update-status` 条件闸门防重复入库，重复调用被拒且库存不翻倍。手工入库 `/saas/stock/in` 不回写采购单（避免双写）。
- **P2 项目子页缺陷**：
  - 19 位雪花 ID 精度：验收 / 巡检 / 派工等 `Number(route.query.projectId)` 改为字符串透传，大屏 `useScreenData`、`castToHall`、场景模板、个体授权等处的 `String(id)` 统一；列表查询携带的 `projectId` 与数据库原值完全一致；
  - 巡检校验误报：巡检项「合格 / 不合格」单选布尔被序列化为字符串 `"true"/"false"`，改为本地三态 `'yes' / 'no' / null` 提交时再映射回 Boolean，合格项提交不再报「未填名称或未标记」；
  - 板块联动售后类型 `typeId` 改用字符串规范化（`normalizeTypeId` + 下拉 `String(id)`），更新与回显不再丢精度。
- **P2/P3 体验修复**：
  - `PlanDesignerServiceImpl` 8 处 `ITEM_NOT_EXISTS` 异常补齐参数，不再出现 `{}` 占位报错；
  - 点位文案占位符：方案编辑器客户选择提示改为「联系人 / 手机号 / 公司名」；
  - 交互 PPT 控制条：`PlanReader` 根节点 `@pointerdown="wake"` 且控制条 `pointer-events` 恒为可点，静置淡出后可直接点击「下载 PPT」；
  - 离线演示册 3D 快照预热：未访问过 3D 页就点下载时，plan-deck 主动将懒加载 iframe 置为 eager 并临时点亮所在页、等待 load + 缓冲后经 postMessage 快照桥抓取（每 400ms 重发直到响应或超时），离线 HTML 的 3D 页显示真实快照；深链 `#3` 直接落到对应页；
  - 数据大屏空态：无已启用卡片时展示「大屏还没有展示卡片」引导 +「去配置大屏卡片」按钮（跳 `/screen/config`，新增静态路由保证不 404）；修复 `isOn` 在配置已拉取为空时仍默认全开的问题；
  - 客户列表搜索 `name` 条件改为同时匹配 `company_name`（`CustomerMapper.selectPage` 独立 AND 块）；客户池 keyword 暂未扩展；
  - 方案演示页 `viewer` 底部「分享给客户」按钮常显（`embed=twin` 嵌入模式隐藏）；
  - 方案列表「更多」下拉与方案设计器顶栏新增「演示册」入口，`openPlanDeck.ts` 复用有效分享链接或自动创建 7 天演示分享后打开 `/plan-deck/`。
- **JVM 内存参数**：本地 compose 的 `JAVA_OPTS` 调整为 `-Xms256m -Xmx640m -XX:MaxMetaspaceSize=192m -XX:ReservedCodeCacheSize=96m -XX:MaxDirectMemorySize=128m -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError`，容器 `mem_limit` 保持 2g；重启后空闲约 1.09 GiB，全量 Chrome E2E 期间峰值约 1.38 GiB / 2 GiB。
- **文档**：`README.md` 版本 / 徽章 / revision / 迁移列表更新；`docs/modules.md` 增加 1.0.7 修复与基础主数据说明；`docs/development.md` 迁移约定补充 1.0.7；`deploy/local/README.md` 补充 1.0.7 迁移覆盖范围与幂等说明；`docs/agent-mcp.md`、`application.yaml` 与 `AgentMcpService` 默认版本更新为 1.0.7。
- **本地验证**：后端 JDK 25 全量打包通过、前端 `build:prod` 通过；`deploy/local/up.sh` 与 `verify.sh` 全过（217 张表、schema vs code 0 差异、ERROR 0 行）；1.0.7 迁移整文件重放 2 次幂等通过；API E2E **54/54**（P0 公开分享无租户头 9 次全 200、文件 / 知识库上传不再 500、合同生成 PDF→下载→签署→验签、售后完工关单、FMS 录凭证、采购入库回写 `warehouseId` / `receivedQty` / 库存流水且重复入库被拒、公司名搜索、虚拟网关 level=3 告警 + 联动建单）；真实 Chrome E2E **37/37**（4 个孤儿菜单页与侧栏分组、19 位 projectId 精确查询、巡检合格提交、联动 typeId 字符串回显、方案列表演示册入口、编辑器客户搜索、viewer 分享按钮、PPT 控制条淡出后可点、离线演示册 3D 快照预热、大屏空态与跳转配置页；0 pageerror / 0 console.error）。
- **版本统一**：`VERSION`、Maven `revision`、前端各 `package.json`、`saas.agent.mcp.server-version` 统一升至 `1.0.7`。

## 1.0.6 (2026-12-18)

跨模块聚合与板块联动（继续 1.0.x 小版本节奏，不新增任何第三方依赖）：

- **客户全景（跨模块聚合）**：新增 `GET /admin-api/saas/customer/overview?id=`（`CustomerOverviewService`，权限 `saas:customer:query`）。一次返回客户基础信息（手机号经 `DesensitizedUtil.mobilePhone` 脱敏）+ 9 个计数（方案 / 合同 / 已签合同与已签金额 / 项目与在建项目 / 售后与未完结售后 / 设备与在线设备）+ 5 组最近记录（方案、合同、项目、售后各 8 条，设备 20 条），每条带单号、标题、状态文案、金额或补充信息与时间。固定 5 张表各 1 次 `selectList`（无 N+1）；客户不存在或跨部门一律按「客户不存在」处理，不泄露他人客户是否存在。
- **客户全景抽屉**：客户列表操作列新增「全景」按钮，`CustomerOverviewDrawer.vue`（760px 抽屉）展示头部信息、6 格指标与分段切换列表（方案 / 合同 / 项目 / 售后 / 设备），沿用既有 `CUSTOMER_STATUS`、`formatMoney`、`formatDate` 与设计令牌，与其它页面风格一致。
- **板块联动规则**：新增表 `saas_linkage_rule`（`LinkageRuleDO` / `LinkageRuleMapper`，迁移 `backend/sql/migrations/1.0.6.sql`，`03-schema.sql` 同步补表，业务表 157 张 / 全库 217 张）、规则注册表 `LinkageRuleRegistry`、配置服务 `LinkageRuleService` 与接口 `GET /saas/module/linkage/list`、`PUT /saas/module/linkage/update`（权限 `system:menu:update`）。内置两条规则且**默认全部关闭**：`acceptance.followup`「验收通过 → 回访工单」（依赖项目管理 + 安装维修）、`alert.aftersale`「严重告警 → 售后工单」（依赖设备管理 + 安装维修）。开启前必须选择启用中的售后类型；依赖板块被关闭时既不能开启也不会触发。
- **联动触发与事务边界**：`LinkageServiceImpl` 以钩子形式接入两处 —— `ProjectAcceptanceServiceImpl.confirmAcceptance` 在回写项目阶段后、`targetStatus = 通过` 时触发；`AlertEvaluator.raiseAlert` 在告警事件落库后触发，只处理 `objectType = 设备` 且 `level >= 3（严重）` 的事件，设备未挂项目或项目无客户时跳过（不记失败）。建单由 `LinkageTicketCreator` 的 `@Transactional(REQUIRES_NEW)` 方法执行（回访工单来源=项目转售后、一般紧急度；告警工单来源=内部创建、紧急），`AftersaleService.createAftersaleBySystem` 跳过登录态的客户范围校验但仍按客户归属部门落 `deptId`。钩子全链路 try/catch：任何失败只记 warn 日志与最近触发结果，绝不回滚或中断主流程；只有成功才累计 `trigger_count`，`last_trigger_result` 与 `last_trigger_ref` 记录最近一次结果（含工单号）。
- **板块管理页「板块联动」卡片**：`views/saas/module/index.vue` 在板块表下方新增联动规则表，展示规则说明与触发时机、自动建单类型下拉（立即保存，停用类型标「（已停用）」）、依赖板块标签（关闭标红并提示）、最近触发时间 / 结果（失败标红）/ 累计成功次数与启用开关；开启前若未选类型给出提示。
- **Agent 工具授权总览**：新增 `GET /admin-api/saas/agent/tool/access-overview`（`AgentAccessOverviewService`，权限 `saas:agent:tool:query`），只读聚合 37 个工具的三层授权现状：所属板块及开关、风险等级与是否需二次确认、站内助手（各启用大模型配置的白名单，空名单=最小集：低风险且不需确认）、API Key / MCP 授权（启用中 Key 的授权计数与名称）。`Agent 授权 → API Key` 页新增「授权总览」按钮与 `AccessOverviewDialog.vue`（1020px 弹窗，带说明、汇总标签与可滚动工具表）。
- **文档**：`README.md` 更新版本、功能板块与目录结构（新增文件均已入树）；`docs/modules.md` 新增「跨模块聚合与板块联动」；`docs/architecture.md` 更新子域与库表数量；`docs/agent-mcp.md` 增加授权总览接口与配置版本；`docs/development.md` 补充迁移约定；`deploy/local/README.md` 更新表数。
- **本地验证**：后端 JDK 25 打包通过、管理端 `build:prod` 通过；新增后端 E2E **41/41**（客户全景空态 / 有数据计数与金额 / 手机号脱敏 / 不存在客户报错、联动规则校验 7 项、验收通过自动建回访工单并回写触发记录、关闭规则后不再建单、mock HA 严重告警自动建售后工单且警告级不建单）；新增前端 E2E **23/23**（客户全景抽屉五类 tab、板块联动卡片开关往返、授权总览弹窗 37 行，0 pageerror / 0 console.error）；回归 v1.0.5 MCP E2E 22/22、Agent 页 10/10、板块开关 11/11、页面 smoke 20/20；`deploy/local/verify.sh` 全过（217 张表、schema vs code 0 差异、ERROR 0 行）；测试期间 `server` 日志 ERROR 0 行，内存约 1.0 GiB / 2 GiB 上限。
- **修复：MCP `serverInfo` 配置键不匹配**：`AgentMcpService` 原先读取 `saas.mcp.server-name / server-version`，而 `application.yaml` 把它们写在 `saas.agent.mcp.*` 下，导致配置从未生效（一直显示默认 `1.0.5`）。1.0.6 改为读取 `saas.agent.mcp.*`（与 `saas.agent.chat.*` / `saas.agent.finance.*` 同级），`server/discover` 与 `initialize` 现返回正确的 `1.0.6`；`docs/agent-mcp.md` 示例同步更正。
- **版本统一**：`VERSION`、Maven `revision`、前端各 `package.json`、`saas.agent.mcp.server-version` 统一升至 `1.0.6`。

## 1.0.5 (2026-12-18)

全板块 Agent 协作与 MCP 服务端（继续 1.0.x 小版本节奏）：

- **MCP 服务端**：新增 `POST /admin-api/saas/agent/mcp`（`AgentMcpController` + `AgentMcpService`），JSON-RPC 2.0、全程无会话。同时兼容 **2026-07-28**（每请求 `params._meta["io.modelcontextprotocol/protocolVersion"]` + `MCP-Protocol-Version` 头）与 **2025-11-25** 及更早的 `initialize` 握手；旧客户端未带版本时按 `2025-11-25` 返回，避免不认现代版本号。实现 `server/discover`、`initialize`、`ping`、`tools/list`、`tools/call`，通知返回 `202` 空体。
- **协议错误语义**：`401/-32001`（缺少或无效 Key）、`400/-32700`（JSON 解析失败）、`400/-32600`（结构非法 / 版本头与请求体不一致，`data.reason=HeaderMismatch`）、`404/-32601`（未知方法）、`400/-32022`（版本不支持，`data.supported` 返回支持列表）、`500/-32603`。`tools/call` 的业务失败统一 `result.isError=true`，不抛 5xx，便于客户端回灌模型。
- **一套授权，不复制业务逻辑**：MCP 调用复用 `AgentGatewayService.executeWithKey`，鉴权、限流、板块门禁、审计与传统 `/gateway/invoke` 完全一致；`invoke` 只负责鉴权后转调，避免 MCP 重复鉴权与重复扣限流。MCP 还显式校验 `tenant-id` 与 Key 归属租户一致，跨租户头返回 `401/-32001`（已用临时租户实测）。
- **工具按「Key 授权 ∩ 板块开关」实时收窄**：`tools/list` 只返回已授权、所属板块启用且有执行器的工具；板块关闭后工具立即下架，已发出的 `tools/call` 返回 `isError=true` 并提示板块名；传统网关返回 `1100020408`（`AGENT_GATEWAY_MODULE_DISABLED`），审计结果码 `216`。
- **补齐板块工具（+5，共 37 个）**：`contract.query`、`purchase.order.query`、`aftersale.ticket.query`（手机号脱敏、问题描述截断 120 字）、`stats.overview.query`（不接受 `deptId`，防越权）、`edu.course.query`；`finance.voucher` 沿用既有执行器。`AgentChatToolSchema` 同步补齐参数 Schema，站内助手与 MCP 看到同一份工具契约。
- **工具目录带板块归属**：`AgentToolCatalogRespVO` 增加 `module` / `moduleName` / `moduleEnabled`，`ModuleRegistry` 新增 `moduleOfTool`（最长前缀匹配）与 `nameOf`；`AgentKeyService.getToolCatalog` 按租户开关逐项装饰，前端工具表格新增「板块」列，板块关闭时显示警告标签并禁用开关；大模型工具分组改为按 `moduleName` 分组并跳过已关闭板块。
- **前端 MCP 接入卡片**：`Agent 授权 → API Key` 页面展示 MCP 端点、复制地址与复制客户端配置（`mcpServers` 示例，Key 用 `sk-` 占位），无需查文档即可接入 Claude Desktop / Cursor 等客户端。
- **隐私与日志**：MCP 入口标注 `@ApiAccessLog(requestEnable = false)`，`ApiAccessLogInterceptor` 同步支持该语义——`tools/call` 的 `arguments` 可能含客户手机号、地址，访问日志只记录 URL 与耗时，不再回显请求体；工具名、结果码、耗时写入 `agent_audit`。坏 JSON 改由 `ObjectMapper` 直接解析，不再触发 `JsonUtils` 的 ERROR 堆栈与原文回显。本地验收还关闭了 `system` / `infra` Mapper 的 SQL DEBUG（一次页面加载少刷几十行）。
- **配置**：`saas.mcp.server-name` / `saas.mcp.server-version`（默认 `open-smart-space` / `1.0.5`），只影响 `serverInfo`，不用于伪造协议能力。
- **文档**：新增 `docs/agent-mcp.md`（协议版本、鉴权、RPC 方法、37 个工具矩阵、板块门禁、错误码、客户端配置、验证基线）；`README.md` 更新版本、技术栈、目录结构与 Agent 板块说明；`docs/modules.md` 增加工具矩阵；`docs/architecture.md` 增加 MCP 层。
- **本地验证**：后端 JDK 25 打包通过、管理端 `build:prod` 通过；MCP E2E **22/22**（旧版 initialize 版本回退、discover 双版本、tools/list 授权过滤、tools/call 成功/未授权、板块关闭下架与拒绝、恢复回归、401/-32700/-32601/-32022/HeaderMismatch、通知 202）；板块开关 E2E **11/11**、18 板块页面 smoke **20/20**、Agent 页 MCP 卡片与板块列 E2E **10/10**；`deploy/local/verify.sh` 全过（216 张表、schema vs code 0 差异、ERROR 0 行）。本地验收默认关闭 `system` / `infra` Mapper 的 SQL DEBUG（此前一次页面加载刷几十行），登录与页面巡检后无新增 DEBUG；`server` 内存约 0.95–1.35GiB / 2GiB 上限，CPU 空闲 <5%。
- **版本统一**：`VERSION`、Maven `revision`、前端各 `package.json` 统一升至 `1.0.5`。

## 1.0.4 (2026-12-18)

上游同步机制、遗留清理与板块开关底座（继续 1.0.x 小版本节奏）：

- **芋道上游同步机制**：新增 `docs/upstream-baseline.json`（后端 `v2026.11(jdk25)` @ `3b63a50e`、前端 `v2026.11` @ `09932226`）、`docs/upstream-sync.md` 与 `scripts/check-upstream.py`。脚本只读调用 GitHub API，报告「基线是否最新正式版 / 主干领先多少提交 / 其中落在保留模块的文件」，`--strict` 可在 CI 中作为门禁。
- **上游差异结论**：后端主干领先 96 个提交、300 个文件，其中保留模块（framework/system/infra/fms/server/dependencies）72 个文件，以编码规范整理与补单测为主，无安全或阻断性修复；前端 `master` 与 `v2026.11` 一致。已移植 `1d94db13` 的用户昵称筛选（`UserPageReqVO` + `AdminUserMapper` + 用户管理搜索框），其余列入 `docs/upstream-sync.md` 的 backlog，按季度批量审阅，禁止整包覆盖 `sql/init` 与本项目本土化文件。
- **板块注册表**：新增 `framework/module/{ModuleDefinition,ModuleRegistry}`，把「菜单路径 + 接口前缀 + Agent 工具前缀 + 依赖 + 是否核心」收敛为唯一清单（18 个板块）；`ModuleDefinition` 的注释说明三者必须绑定，避免「菜单藏了但接口还能调」。
- **租户级板块开关**：新增表 `saas_module_setting`（只存与默认值不同的行）与 `ModuleService`（30 秒缓存、修改后立即失效、多实例最多 30 秒收敛）。接口 `GET /saas/module/list`、`PUT /saas/module/update`、`POST /saas/module/reset`；系统管理 / 基础设施 / 组织架构 / 平台设置标记为核心板块不可关闭。
- **三层同时生效**：后端 `ModuleSwitchFilter` 改为按注册表前缀动态拦截（排在租户过滤器之后），关闭板块的 `/admin-api` 请求返回 404；前端 `utils/moduleFilter.ts` 在生成路由前过滤，左侧菜单不出现且直达地址落入 404；Agent 工具前缀同步暴露给后续版本做下架。
- **板块管理页重写**：由「手写 16 个路径 + 改 `system_menu.visible`」改为注册表驱动，展示说明、依赖、被依赖影响与核心标记；关闭被依赖板块时弹窗列出受影响板块；支持上下排序与「恢复默认」，恢复默认只删当前租户的覆盖行，不动业务数据。
- **知识库开关改为运行时**：移除 `BrandKbController` / `KbDocumentController` / `KbEmbeddingController` / `BuiltinKbAnswerEngine` 的 `@ConditionalOnProperty`，改由板块开关控制 —— 否则界面上重新打开必须重启才生效；`application.yaml` 中 `saas.modules.kb.enabled` 替换为 `saas.module.default-tenant-id`。
- **遗留清理**：删除商城 / 会员 / 支付 / 报表页面（`views/mall` 186 个文件、`views/member` 34、`views/pay` 20、`views/report` 3）、`api/{mall,member,pay}`、`store/modules/mall`、`components/{DiyEditor,AppLinkInput}` 及 `remaining.ts` 中 10 条静态路由；保留 `views/bpm/model/form/PrintTemplate`（富文本编辑器插件，不是工作流页面）与 `views/fms`（正式板块）。移除 26 个确认未引用的 npm 依赖（bpmn-js 系列、livekit-client、markmap 系列、video.js 等），`package.json` / `pnpm-lock.yaml` 同步更新。
- **数据库迁移机制**：新增 `backend/sql/migrations/`（幂等），`deploy/local/up.sh` 每次启动按文件名顺序执行；`03-schema.sql` 补 `saas_module_setting`（业务表 156 张，全库 216 张）；种子脚本把已移除后端的 `/mall` 菜单改为默认隐藏。
- **文档**：`README.md` 目录结构补充 `docs/upstream-sync.md`、`docs/upstream-baseline.json`、`backend/sql/migrations/`、`api/saas/module`、`utils/moduleFilter.ts`、`scripts/check-upstream.py`；`docs/modules.md` 新增「板块开关」三层说明与清理记录；`docs/architecture.md` 更新板块治理、库表数量与迁移约定。
- **本地验证**：后端 JDK 25 `mvn -pl yudao-server -am package` 通过；管理端 `build:prod` 通过、修改文件 ESLint 0 错误；`deploy/local/verify.sh` 全过（216 张表、schema vs code 0 差异、backend ERROR 0 行）；板块开关 E2E **11/11**（关闭后侧边栏消失、直达 404、接口 404、重新启用恢复、核心板块拒绝关闭、0 pageerror / 0 console.error）；18 个板块首页 + 板块管理 + 用户管理 **20/20** 页面渲染通过；`saas_module_setting` 迁移可重复执行。
- **版本统一**：`VERSION`、Maven `revision`、前端各 `package.json` 统一升至 `1.0.4`。

## 1.0.3 (2026-12-18)

3D 数字孪生与 HTML 交互 PPT 融合（小版本迭代；继续遵循 1.0.x 节奏）：

- **开源 HTML PPT 技术选型**：调研 GitHub 热门方案——`hakimel/reveal.js`（72.8k★，MIT，6.0.2）、`slidevjs/slidev`（49.9k★，MIT，v53.5.1）、`pipipi-pikachu/PPTist`（9.6k★，AGPL-3.0）、`gitbrent/PptxGenJS`（6.5k★，MIT，4.0.1）、`impress/impress.js`（38.1k★，MIT）、`webslides/WebSlides`（6.3k★，MIT）、`FormidableLabs/spectacle`（10.2k★，MIT，React）。定案：不引入 React/R3F 或整套 Slidev/PPTist 运行时（与项目 Vue 3 + Vite 8 + Three.js 0.187 技术栈匹配度低、体积与集成成本高），借鉴 reveal.js 的 16:9 scale-to-fit 舞台与键盘/触屏导航思路，自研轻量交互 PPT 舞台；普通页复用交付册 `DocPagePreview`，3D 页使用 `DeckTwinSlide` 嵌入真实 `TwinScene` 引擎。
- **交互式 HTML PPT**：分享页新增「交互 PPT」与「下载 PPT」按钮，支持 `?present=1` 直接进入；`PlanReader.vue` 采用 1280×720 固定设计画布 + `transform` 等比缩放（宽屏/超宽/移动端版式一致），动态页序为「交付册页 + 每层一页 3D 实景交互（紧跟户型总览页）」；支持键盘 `←/→/PageUp/PageDown/Home/End/F/Esc`、触屏左右滑动翻页、全屏、2.5 秒静止自动淡出控制条、`prefers-reduced-motion` 与竖屏「横屏观看效果更佳」提示。
- **3D 实景交互页（`DeckTwinSlide.vue`）**：按楼层懒加载 three.js 与办公风 CC0 套件（失败自动降级程序化家具）；顶部模式/风格徽标；右侧面板展示设备概览列表与选中设备详情、实时状态、来源标签（HA 实时 / 本地虚拟），支持灯光（开关/亮度/色温/色温预设）、窗帘（全开/暂停/全关/开合度）、空调（温度/模式/风速）、开关/风扇/影音/门锁/阀门控制；底部支持场景本地预览、复位、剖切与全屏 3D；容器查询适配窄容器。
- **真实设备与本地虚拟分流**：免登录分享页 `allowDevice=true`（验收模式）下控制请求调用公开分享控制接口 `PUT /admin-api/saas/plan/share/public/{token}/control`，后端按 HA 绑定下发并返回最新 `deviceVisual`（未接入 HA 时由 `resolveLocal` 生成本地状态）；`allowDevice=false`（只读演示）及内置示例完全走浏览器本地 `applyLocalControl`，不发送写请求。补齐本地暖通控制 `set_hvac_mode`（含 off）与 `set_fan_mode`，`DeviceVisualResolver.resolveLocal` 增加 `fanSpeed`。
- **设备 3D 模型造型选择**：新增 `twin/deviceModels.ts`，为灯光（吊球灯/吸顶灯/线性灯带/嵌入式射灯）、空调（壁挂机/嵌入式风管机）、窗帘（布艺窗帘/百叶帘）提供程序化造型变体，按点位持久化到 `localStorage`（`oss-twin-models:*`）；`rig.ts` / `geometry.ts` / `scene.ts` 支持按变体重建几何、为灯/空调/影音/门锁/阀门/开关增加状态指示灯 emissive 联动；`TwinScene` 新增 `setDeviceModels` 与 `captureSnapshot(width,height,quality)`（按 cover 等比裁切输出 JPEG data URL）。
- **固定 PPT 导出（含 3D 快照）**：后端新增 `POST /admin-api/saas/plan/share/public/{token}/pptx`（`{snapshot}`，JPEG/PNG data URL，严格校验格式、Base64、1KB–1.5MB、320×180–4096×4096 像素，非法返回 400 中文提示；并发忙 429）；沿用 token 校验、限流与价格剥离，一次请求只调用一次 `getPublicData`（避免重复访问/限流计数）；PPTX 第 3 页嵌入快照图与「3D 实时画面快照」标注；缓存键纳入快照哈希与长度，`RENDER_VERSION` 升至 4；无快照 `GET` 导出保持兼容。
- **HTML 演示册 3D 融合与离线化**：`public/plan-deck/index.html` 在线第 3 页改为同源懒加载 iframe（`/plan/viewer?id=&token=&embed=twin`，仅翻到第 3 页才创建 WebGL）；`viewer` 新增 `embed=twin` 极简模式（隐藏外围与 TwinStage 全部浮层控件，仅保留 3D 画布拖拽/缩放）与同源 `postMessage` 快照桥（`twin-capture-request` / `twin-capture-result`）；演示册「下载 PPT」抓取实时快照走 POST；「下载离线版」固化 3D 快照（`_deck3dSnapshot`）、移除 live iframe 与下载/导出按钮、把真实站点域名写入 `SITE_ORIGIN`，离线打开 `file://` 时展示「3D 静态快照」并支持快照失败回退静态 SVG。
- **交互 PPT 导出体验**：`PlanReader` 内「下载 PPT」临时切到首个 3D 页等待场景就绪抓取快照，400 自动回退无快照 GET；分享页顶栏「下载 PPT」复用同一流程并在成功后自动收起浮层；下载文件通过 `Content-Disposition` UTF-8 文件名解析；统一 toast 提示（含「已导出固定 PPT（含 3D 实景快照）」）。
- **文档与合规**：本次未新增 npm/Maven 依赖与第三方素材；HTML PPT 舞台为本项目原创（AGPL-3.0），技术调研仅参考公开开源项目思路、未复制代码；更新 `docs/3d-digital-twin.md`（HTML PPT 对比与融合方案、设备造型、快照导出、验证数据）、`README.md` 目录结构、`NOTICE` / `docs/license-audit.md`、`docs/architecture.md`、`docs/modules.md`。
- **本地验证**：ESLint 修改文件 0 错误、管理端 `build:prod` 通过、后端 JDK 25 Maven 打包通过；Playwright 全链路 E2E **35 项全部通过，0 页面错误 / 0 console.error / 0 ≥500 响应**（present=1 自动打开、16:9 缩放、3D 交互页加载、设备选中/造型选择与持久化、真实控制接口与只读本地虚拟控制、剖切切换、键盘翻页、两种下载入口、`viewer embed=twin` 极简模式与 postMessage 快照、plan-deck iframe 懒加载/快照 PPT/离线版 file:// 打开、移动端 390×844 无横向溢出）；下载的 PPTX 均含 `ppt/media/image1.jpeg` 快照与快照标注；JS 堆约 54–58 MB；POST 非法快照返回 400、合法快照/无快照/缓存均正常。
- **版本统一**：`VERSION`、Maven `revision`、前端各 `package.json` 统一升至 `1.0.3`。

## 1.0.2 (2026-12-18)

3D 数字孪生场景升级（小版本迭代；保持主版本号与 1.0.x 节奏）：

- **家居 / 办公双风格与自动布置**：新增「场景」弹窗（自动识别 / 家居风 / 办公风）与 `autoLayout.ts`；无手工家具 JSON 时按 18 类房间功能自动生成布置——家居风自动布置床、沙发、茶几、电视、橱柜、水槽、灶台、冰箱、马桶、洗手台、淋浴、浴缸、洗衣机、餐桌椅、书桌、书柜、地毯、绿植、落地灯等；办公风自动摆放工位（桌椅 + 显示器 + 台灯）、会议桌、经理室、前台接待、茶水间、休闲区、电话间、储物间、走廊绿植等，并对非办公命名房间提供合理办公降级布局。
- **办公家具 CC0 套件**：新增 `frontend/admin/public/twin-models/office/`（26 个精选 GLB，2.21 MB / 46,994 三角，来自 3dassets.dev "Downtown Office Interiors"，CC0 1.0，含 `manifest.json` 与 `LICENSE-CC0.txt`）；`officeKit.ts` 懒加载、烘焙合并并按 7 种共享材质归桶，整层办公家具仅 7 个材质 draw call；加载失败可重试并自动降级为程序化家具，家居风不请求任何模型资源。
- **墙体与建筑细节升级**：展示模式下墙体自动减薄（外墙约 0.16m / 内墙约 0.10m，导出 GLB 保留原厚度）并同步碰撞体；新增墙顶压条、踢脚线、门把手、宽窗中梃与窗台板；新增程序化地毯/墙漆材质与双风格地面（办公地毯/瓷砖，家居木地板/瓷砖）；柜体升级为踢脚 + 柜体 + 台面 + 对开门缝与金属拉手。
- **顶部中央空调与机电系统**：新增 `ceiling.ts`，办公风自动生成走廊主干保温风管（法兰接缝 + 吊架）、支管与嵌入式四面出风空调面板（含动态气流图形）、冷冻水（蓝）/热水（橙）/消防（红）管路、电缆桥架、线性灯带，以及服务器机房 PLC 桥架、精密空调与两排机柜（带状态指示灯）；气流滚动/透明度与线性灯带亮度随暖通/灯光点位状态平滑联动（`prefers-reduced-motion` 下静态显示）。
- **内置两层总部办公示例**：新增 `officeDemo.ts`，一键载入 1F（540㎡：机房、大会议室、开放办公区 A/B、主走廊、前台、茶水间、卫生间、储物间，62 个点位）与 2F（360㎡：经理室、小会议室、开放办公区 C/D、走廊、休闲区、电话间，45 个点位）；演示模式所有控制走 `applyLocalControl` 本地预演，不发任何后端请求，可随时返回当前方案；不接 HA 时正常本地演示，对接 HA 的真实方案仍沿用既有控制链路。
- **交互与统计修复**：设备 Inspector 本地控制后即时刷新 3D 状态与统计；渲染统计改为每帧 `renderer.info.reset()` 后的真实 Draw calls / 三角形数，并修复切换风格时统计滞后一帧的问题；场景弹窗适配移动端。
- **许可合规**：办公家具套件为 CC0 1.0 公有领域素材（AI 辅助生成，按上游元数据如实注明），已登记至 `NOTICE`、`docs/license-audit.md` 与套件目录 `README.md`；代码与其它全部程序化几何/贴图为项目原创（AGPL-3.0），未新增 npm/Maven 依赖。
- **文档**：更新 `docs/3d-digital-twin.md`（技术栈对比结论、双风格、顶部机电、自动布置、CC0 套件与性能/验证数据）、`README.md` 目录结构（新增 `twin-models/office/` 与 `autoLayout/ceiling/officeKit/officeDemo`）。
- **本地验证**：ESLint 0 错误、`build:prod` 通过；既有全链路 E2E 55 项回归全通过；新增办公场景 E2E 14 项全通过（风格切换、办公示例进入/2F 切换/退出、搜索选中设备、本地控制 0 后端请求、统计与套件摘要），0 页面错误 / 0 console.error；JS 堆常驻约 44–54 MB，模型首次加载 27 个文件约 2.33 MB；移动端 390×844 场景弹窗与页面无横向溢出。
- **版本统一**：`VERSION`、Maven `revision`、前端各 `package.json` 统一升至 `1.0.2`。

## 1.0.1 (2026-12-18)

数字孪生能力融合（小版本迭代；不改变主版本号）：

- **3D 数字孪生视图**：方案演示页新增「孪生」模式（`frontend/admin/src/views/saas/plan/twin/`），浅色全屏 3D 户型舞台，多楼层切换、4 模块胶囊导航（设备/环境/能源/安防）、左侧 12 类子系统栏与分类清单、楼层 SVG 缩略图卡、设备搜索（`Ctrl/Cmd+K`）。
- **设备交互与实时状态**：TwinInspector 支持灯光（开关/亮度/色温/色相预设）、暖通（模式/温度/风速/风向）、窗帘、开关、摄像头（本地模拟明示）、传感器/门锁/阀门只读等；控制统一走 `PUT /admin-api/saas/plan/designer/item/control`，持久化 `plan_item.local_state`（jsonb）并同步 3D 状态；免登录分享页使用本地模拟并明示。
- **动态特效与渲染**：PMREM `RoomEnvironment`、程序化 CanvasTexture PBR 材质（木地板/瓷砖/光晕/气流/窗帘）、ACESFilmic、PCFSoft 阴影、静态几何合并、灯光光晕、空调气流、摄像头视锥、告警/聚焦环、路径流光、窗帘开合；按需渲染、质量档位、DPR/阴影降档、完整 `dispose`。
- **漫游与剖切**：第一人称漫游（WASD/方向键 + 拖动环视 + 触屏方向盘 + 2D 墙体/家具碰撞），一键剖切/完整墙高切换与复位视角。
- **模型往返（TwinManifest 0.2.0）**：由现有户型设计数据自动生成孪生清单（无需 Blender）；支持本地导出 `scene.glb + twin.json`、导入 GLB+TwinManifest（按 `mesh_node` 绑定设备、schema 校验与诊断定位）、恢复自动户型、渲染诊断面板（Draw calls/三角形/几何体/纹理/质量档）。
- **技术方案**：对比 `docs/ha-digital-twin`（React+R3F 立项方案，无运行时代码）与既有闭源商业演示方案（Three.js 0.187，写实渲染最佳但闭源不可复用），定案为「TwinManifest 0.2.0 契约 + 项目既有 Vue 3 + Three.js 0.187 原生实现 + 独立重写的程序化 PBR/漫游技术」，不引入 React/R3F 与新依赖，不复制闭源代码与素材，详见 `docs/3d-digital-twin.md`。
- **全屏与快捷键修复**：方案演示页改为全屏 fixed 布局（兼容后台菜单 Layout 包裹，修复底部视角条裁切）；孪生搜索在捕获阶段处理 `Ctrl/Cmd+K`，避免与全局菜单搜索冲突。
- **文档**：新增 `docs/3d-digital-twin.md`；README 目录结构补充 `twin/` 模块与数字孪生文档；`docs/ha-digital-twin/` 立项规格包脱敏（移除全部第三方视频截图、链接、作者/品牌信息与逐帧拆解记录，仅保留原创规格与 TwinManifest 0.2.0 Schema）。
- **许可合规**：孪生模块为项目原创（AGPL-3.0），仅使用项目既有 three.js 0.187（MIT）及其自带 addons，无外部 HDR/模型/贴图/字体素材；`docs/license-audit.md` 已登记。
- **版本统一**：`VERSION`、Maven `revision`、前端各 `package.json` 统一升至 `1.0.1`。
- **本地验证**：管理端生产构建通过；真实后端 + PostgreSQL + nginx 的 Playwright 全链路 E2E 55 项检查全部通过、0 页面错误/0 console.error（覆盖控制落库、多楼层、搜索、漫游、剖切、GLB+TwinManifest 导出/导入/恢复、非法清单诊断、2D 回退、移动端布局）。

## 1.0.0 (2026-12-18)

首个正式开源版本（v1.0.0）：

- **许可证变更为 AGPL-3.0**：任何分发、修改、商用或通过网络提供本软件服务的行为，都必须以 AGPL-3.0 开源其衍生作品；上游 MIT 组件（ruoyi-vue-pro / yudao-ui-admin-vue3 / house-plan-designer）保留原 MIT 声明（见 `NOTICE`）。
- **全面脱敏**：清理上游演示账号、租户、邮箱、手机号、短信 / 邮件 / 社交登录示例密钥、示例菜单与定时任务，以及内部项目前缀（本地存储键与示例型号统一改为中性 `oss-*`）；`01-upstream.sql` 仅保留表结构、字典与基础配置，初始数据统一由 `04-seed.sql` 生成。
- **版本统一**：`VERSION`、Maven `revision`、前端各 `package.json` 统一为 `1.0.0`。
- **文档完善**：README 补充完整目录结构与许可说明，更新技术栈版本（Node >= 26、pnpm 12.18.0）；issue / CI 配置对齐。
- **本地验证**：JDK 25 + Spring Boot 4.1.2 后端构建、管理端与诊断 H5 生产构建、Docker Compose 本地栈（PostgreSQL 18 / Redis 8.2 / 后端 / nginx）四容器验收通过，库表与 DO 一致性校验 0 差异。

## 0.1.0 (2026-12-18)

首个开源预发布版本：

- 从内部版本拆分为无品牌默认值的独立开源项目，全新 git 历史。
- 保留自研业务板块（客户 / 产品 / 方案与 3D 演示 / 合同 / 项目 / 库存 / 采购 / 财务 / 统计 / 售后 / IoT / 知识库 / Agent / 教务 / 诊断 / 宣传 / 白标 / 组织）。
- 剥离授权不明的第三方表单系统（TDuck）与许可不完整的小程序模板；移除未启用的上游模块（mall / member / pay / bpm / report / ai / erp / wms / pms 等）。
- 后端精简为 `system / infra / saas / fms` 四个业务模块；数据库初始化整理为 4 个文件（上游基线、Quartz、业务结构、种子）。
- 上线中性品牌默认值（`智能空间平台 / 平台`），本地默认账号 `admin / admin123`。
- 新增 LICENSE、NOTICE、CONTRIBUTING、SECURITY、模块与许可审查文档、GitHub CI。