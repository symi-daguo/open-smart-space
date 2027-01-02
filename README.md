# Open Smart Space · 开放智能空间平台

[![Web 界面预览](docs/images/web-preview.png)](https://www.cnsymi.cn/open-smart-space/)

<p align="center"><sub>Web 界面预览 · 3D 数字孪生方案演示（本地演示环境实拍）；更多界面见下方「界面预览」</sub></p>

**[在线浏览真实界面 →](https://www.cnsymi.cn/open-smart-space/)**　无需先部署，直接查看经营工作台（系统首页）、方案设计器、客户方案分享页、项目交付与移动端实拍。

**版本 1.2.7** · 面向智能家居与门店连锁场景的开源一体化运营平台：客户、产品、方案设计与 3D 演示、3D 空间包、电子合同、项目施工、库存、采购、财务、售后、设备 IoT、知识库、Agent 授权、数据看板，以及可配置的白标品牌（另含可选教务 / 活动板块，默认关闭并排在侧栏底部）。

> 本仓库是**独立开源版本**：不以任何商业品牌作为默认值，不含第三方商业模块或个人 / 生产数据。
> 默认品牌为中性占位「智能空间平台 / 平台」，可在后台「平台设置 → 品牌白标」中修改，产品代码不依赖任何品牌字面量。

> **v1.2.7 Web 界面规范化收口**：完成 v1.2.6 审查报告遗留的 5 项问题——① 全部 `src/**/*.vue` 裸 hex 清零，迁移 2110 处颜色到 401 个命名 palette token（`frontend/admin/src/styles/palette.ts` 与 `tokens.css --color-palette-*` 同源，门禁校验）；② `/fms` 在 ≤1024px 不再于顶栏挂载账套选择器，改在页面筛选行显示「当前账套 + 会计期间」，顶栏操作项统一 44×44，移除 EX-004 的 FMS 例外；③ ≥2560 超宽屏内容区使用 `--layout-content-max-width: 2080px` 最大宽居中，1920 及以下保持流体全宽；④ 云端展示页强调色统一品牌主色 `#2157ac`（暗色区焦点环保留 `#9bc0ff`），按钮渐变同步加深满足对比度；⑤ 新增 `TableEmptyState` / `NetworkStatusBar` / `RouteErrorBoundary` / `uiFeedback` 五态基础设施——axios 按失败请求 URL 精确上报 offline / timeout / forbidden / error，212 个 `<el-table>` 全量注入 `#empty` 五态插槽（215 个插槽、180 个文件），156 个菜单路由逐条纳入 [`docs/ui-audit/v1.2.7-five-state-matrix.md`](docs/ui-audit/v1.2.7-five-state-matrix.md)，已注册模块无权限路径重定向 `/403?from=...`，`v-loading` 覆盖层统一补「正在加载，请稍候…」文案。同步更新 [`DESIGN.md`](DESIGN.md) v1.1、`scripts/check-ui-design.py` 门禁、README / CHANGELOG / AGENTS / docs 与展示页版本 v1.2.7；无新表、无新迁移、无新增依赖，全库仍 **244** 张表、MCP 工具 61 个。真实 Chrome 多视口与五态验收见 [`docs/ui-audit/v1.2.7-design-standardization.md`](docs/ui-audit/v1.2.7-design-standardization.md)。
>
> **v1.2.6 Web 界面设计规范落地**：新增根目录 [`DESIGN.md`](DESIGN.md) 作为唯一设计契约，Token 单一来源收敛为 `frontend/admin/src/styles/tokens.css`（`--color-*` / `--space-*` / `--radius-*` / `--shadow-*` / `--duration-*` / `--z-*` 语义层，兼容 `--symi-*` 别名并跟随品牌白标与深色主题）；修复历史 `--symi-*` 暖米色表面与全站冷灰白卡片不一致、卡片圆角 14px 与 8px 混用的问题。后台首屏 `index.html` 改为 `lang="zh-CN"`、品牌色 `theme-color`、语义化加载状态与 `prefers-reduced-motion` 降级；403/404/500 异常页补语义标题与可执行指引；非财务页 ≤1024px 顶栏、登录页与弹窗/抽屉表单控件统一到 44px 触控目标（登录页最小字号 12px），并修复非 FMS 页空账套选择器占位 140px；云端展示页修正数据表口径 `241 → 244` 并补齐触控目标 44px、焦点环、移动菜单关闭归还焦点、复制命令 `aria-live` 与灯箱描述。新增 `scripts/check-ui-design.py` 设计契约门禁并接入 CI，防止文档、Token、版本与展示页再次漂移。无新表、无新迁移、无新增依赖，全库仍 **244** 张表、MCP 工具 61 个；详见 [`CHANGELOG.md`](CHANGELOG.md) 与 [`docs/ui-audit/v1.2.6-design-standardization.md`](docs/ui-audit/v1.2.6-design-standardization.md)。
>
> **v1.2.5 伙伴需求通用化补齐与宽屏响应式收口**：对伙伴提交的业务需求（原始材料留在仓库外独立目录，不进仓库）完成 53 条逐项「板块/路由/API/表」匹配矩阵，以通用化、脱敏方式补齐 P0 缺口：客户跟进记录与超期提醒、丢单原因结构化、应收台账（定金/进度/尾款 + 收款登记 + 账龄 5 桶）、项目变更单（增/减/换品牌 + 客户确认）、方案「另存为新方案」、售后工单挂设备/SN/保修期/二次上门，并修复工作台/售后/首页环形图容器高度为 0 不绘制的问题；窄屏表格横向滚动条常显；宽屏 2560/1920/1440/1024/768/390 复测无页面级横向溢出。新增幂等迁移 `1.2.5.sql`（新表 3 张：`crm_follow_record` / `fin_receivable_plan` / `prj_change_order`，全库 **244** 张表），无新增依赖，MCP 工具仍 61 个。详见 `CHANGELOG.md`、[`docs/partner-requirements-matrix.md`](docs/partner-requirements-matrix.md)、[`docs/ui-responsive-standard.md`](docs/ui-responsive-standard.md)。
>
> **v1.2.4 导航与顶栏 UI 重构**：参照上游 `yudao-ui-admin-vue3` 的 `header-action` 命中区与原生 button + ARIA 写法，修复右上角操作图标零间距/点击区过小/贴边问题（36×36 命中区、4px 间距、18px 图标、分隔线与用户区胶囊化），重排左侧导航层级（首页置顶、分组标题去图标并与一级菜单区分、二/三/四级 +24px 缩进、仅当前页高亮），补齐子菜单键盘与 ARIA 及移动端抽屉自动收起，量化标准见 [`docs/ui-navigation-standard.md`](docs/ui-navigation-standard.md)。无新表、无新迁移、无新增依赖。
>
> **v1.2.3 收口与跨端对齐**：完成 A/B 只读对比与契约核对（A 1.8.0：`orders/intake` 接受任意非空 `source` 含 `oss`、`draft-plan` 返回字段与 `ready` 口径一致、`/plan?id=&source=oss` 为需 A 登录态的工作台链接；A 草稿无公开封面 URL，B `ai_cover_url` 为空属预期且 UI 已做无图不渲染）；生产日志滚动阈值支持 `LOG_ROLLING_MAX_FILE_SIZE` / `LOG_ROLLING_MAX_HISTORY` / `LOG_ROLLING_TOTAL_SIZE_CAP` 环境变量覆盖（默认严格保持 10MB / 7 / 300MB，已在隔离 prod 栈用小阈值真实触发切档与总量回收）；修复非标 HTTPS 端口 HTTP→HTTPS 301 `Location` 保留自定义端口、标准 443 不显示 `:443`；补齐正式 HTTPS 证书签发/续期/权限检查文档；修复 `yudao-module-system` 测试 H2 schema 缺列使 system 559 / infra 410 / saas 252 / fms 295 测试全绿；实测验证码开启态接口与登录拦截契约（默认关闭态保持 `/tmp` 无字体残留，开启态常驻 1 个 12.85MB 字体内存/临时缓存记为已知边界）；扩大无头浏览器与 390 触屏真实交互覆盖（24 路由×双视口、3D 降级、设计器缩放/平移、mock A 无封面弹窗、MCP edu 开关），并修复实测暴露的两处交互缺陷：产品图片管理移除与 Vue 3 不兼容的 Vue 2 版 `vuedraggable`，改为原生拖拽 + pointer 手柄（卡片正常渲染、排序落库），项目看板补 pointer/touch 拖拽手柄（390 触屏拖动真实落库、桌面原生拖拽保留）。无新表、无新迁移、无新增依赖，MCP 工具仍 61 个。
>
> **v1.2.2 剩余风险与观察项收口**：生产完整栈在隔离临时环境按 `deploy/prod` 实际拉起实测通过（241 表、HTTPS 首页 / 登录 / 品牌接口、文档与监控接口双层 404、四服务 `mem_limit` 与 `json-file 50m×5` 实际值、宿主与容器 `/app/logs/yudao-server.log` 同步且 `LOG_FILE_IS_UNDEFINED` 0、空闲 100 s 日志增量 0 / ERROR 0）；`/iot/space3d` 补 WebGL2 不可用 / context lost 降级空态与重试；清理基础 `application.yaml` 上游硬编码默认加密口令与未使用第三方 AI 示例网关 / 占位密钥（本地演示栈随机密钥经 gitignored `.env.local` 注入）；修复默认关闭验证码时上游字体加载导致的容器 `/tmp` `+~JF*.tmp` 残留（`DisabledCaptchaService`）；扩大真实无头 Chrome 交互验收（24 路由 × 双视口、上传、下载导出、mock A 新窗口跳转、取消确认不落库、产品占位兜底）全部通过。无新表、无新迁移、无新增依赖，MCP 工具仍 61 个。
>
> **v1.2.1 发布前终验与加固补丁**：修复生产日志落点——`deploy/prod/config/application-prod.yaml` 显式配置 `logging.file.name=/app/logs/yudao-server.log`，`deploy/prod/docker-compose.yml` 为后端挂载 `./logs:/app/logs`，避免 jar 内置 `logback-spring.xml` 在 `LOG_FILE` 未定义时于容器可写层生成 `LOG_FILE_IS_UNDEFINED` 文件；滚动上限沿用 `10MB/文件 × 7 天 / 总量 300MB`，控制台仍走 `json-file 50m×5`。生产四个服务补齐 `mem_limit`（saas-server 2560m / postgres 1536m / redis 512m / nginx 128m）。新增 `docs/runtime-log-disk-audit.md`（空闲 / 活跃采样、内存余量、日志与可写层增量、全量门禁、真实无头 Chrome 48 次页面运行验收与本地库临时数据清理）。无新表、无新迁移、无新增依赖，MCP 工具仍 61 个。
>
> **v1.2.0 双产品线分工迭代（B-1 ~ B-6）**：按双产品线分工总纲，B 侧只处理自身板块，与 A 侧（智能家居 AI 工作台）通过 HTTP API 对接、不写回 A 库。`plan_main` 新增可空 `ai_ext_plan_id / ai_cover_url / ai_synced_at`（幂等迁移 `1.2.0.sql`，全库仍 241 张表）；新增 `GET /admin-api/saas/plan/ai/status` 与 `POST /admin-api/saas/plan/{id}/ai-draft`（默认关闭，配置 `AISERVICE_BASE_URL` / `AISERVICE_API_KEY` 后方案页「更多」显示「AI 生成（调 A）」，调 A 的 `orders/intake` → `orders/{id}/draft-plan` 并回填扩展字段）；新增 `scripts/check-license-headers.py` 许可证头门禁并接入 CI；补齐 3D 数字孪生与专业分析性能实测记录、生产备份恢复与升级回滚演练记录、上游季度对齐记录；MCP 工具仍 61 个、无新增运行时依赖。详见 `CHANGELOG.md`。
>
> **v1.1.8 接待需求确认单到方案草稿联动**：`crm_requirement` 新增可空 `plan_id`（幂等迁移 `1.1.8.sql`，全库仍 241 张表）；新增 `POST /admin-api/saas/customer/requirement/{id}/plan-draft`（同时校验客户更新与方案创建权限，仅允许已确认需求，重复调用复用已有草稿，草稿被删除后需 `force=true` 重建）；接待工作台新增「生成方案草稿」按钮，成功后跳转 `/plan/designer?id=<planId>` 并推进接待为已转方案；草稿仅写入需求确认单已有信息与可解析的占位房间，不编造产品明细、不自动分享、不冻结报价；MCP 新增 `customer.requirement.planDraft`（工具目录 60 → 61）。
> **v1.1.7 文案与演示数据合规补丁**：统一 OpenAPI 示例值、测试、源码注释、SQL 种子与界面预览中的演示小区、样板间、地址与客户名称为完全虚构名称「大锅小区 / 大锅样板间 / 演示·大锅样板间」或中性占位，避免与真实小区、楼盘或客户重名；README 与官网展示页去除绝对化、夸大宣传表述并同步更新线上预览页；全仓复核截图 / WebP 与构建产物，重写历史上仍含旧演示名称的 Git 提交并重建标签与 Release，保留单提交、单标签与单 Release。无新表、无新迁移、无新增依赖、无依赖升级，MCP 工具仍为 60 个。
>
> **v1.1.6 隐私治理与全板块真实数据验证补丁**：全历史提交 / 标签统一 noreply 身份并清理具体地址、城市、品牌与个人路径示例（公开行政区划数据除外）；`scripts/check-release-privacy.py` 升级为覆盖全部分支 / 标签的提交 / 标签邮箱白名单（不含平台 PR 临时合并 ref）、全历史树与可选 `RELEASE_PRIVACY_EXTRA_TERMS`，CI checkout 增加 `fetch-depth: 0`；8 个板块完成真实前端操作 + 后端 API + PostgreSQL 数据闭环，修复 9 项缺陷（新建租户 `system_role_menu` 序列冲突、方案删除级联与旧分享失效、非批次产品批次校验、销售出库来源标签、虚拟 IoT 实例免令牌校验、知识库未配置 LLM 降级、知识库索引文件名、大屏公开组件静默、客户端断连日志降级），149 条菜单路由巡检 0 控制台错误 / 0 5xx，105/105 E2E 通过。无新表（241 表）、无新迁移、无新增依赖、无依赖升级，MCP 工具仍为 60 个。
>
> **v1.1.5 收口补丁**：修复设置抽屉主题色块回显与 `THEME_CUSTOM_PARTS` 持久化：自定义头部 / 菜单色刷新后对应色块回显且与实际颜色一致，修改主色时已自定义菜单选中色按新主色重新推导，清空缓存恢复默认；`.github/dependabot.yml` 四组生态统一 `open-pull-requests-limit: 0`（保留生态声明与分组 / 忽略配置，关闭自动版本更新 PR），关闭并清理 v1.1.4 合并后自动生成的开放 Dependabot PR 及远端分支，开放 PR 数保持 0；修正 CHANGELOG / README / 版本声明与实际状态不一致的表述。验证：后端 saas 225/225 + server 6/6、24 模块打包通过，前端 admin / diagnosis 构建通过，Playwright **105/105**（含 1440 / 390、浅 / 深色主题回显与联动、页脚 / AGPL 回归），五门禁与 prod-profile 直连 / nginx 模板实测通过。无新表、无新迁移、无新增运行时依赖、无依赖升级，MCP 工具仍为 60 个。
>
> **v1.1.4 收口补丁**：AGPL“源代码 / AGPL-3.0 许可”入口抽为独立组件，登录页、后台页脚与关闭页脚后的底部合规信息条共用，白标与页脚开关均无法隐藏；接口文档与监控路径应用层直接 404（`knife4j.enable=false` 或 springdoc 关闭时封堵 `/doc.html`、`/swagger-ui/**`、`/v3/api-docs/**`、`/swagger-resources/**`、`/webjars/**`、`/druid/**`、`/actuator/**`，本地文档开启不受影响），nginx 模板同步补齐 `/webjars`、`/swagger-resources` 边缘 404；Dependabot 收敛为 monthly / 忽略 semver-major 四组并清理 v1.1.3 发布后生成的 14 个开放 PR。无新表、无新迁移、无新增运行时依赖、无依赖升级，MCP 工具仍为 60 个。
>
> **v1.1.2 数据权限加固与开源合规补丁**：空部门（`dept_id IS NULL`）数据对非超管一律拒绝，不再被列表 / 搜索 / 直链 / 财务余额 / 组织概览带出；客户 / 接待 / 预约 / 方案 / OCR / 凭证 / 余额 / 库存三单据 / 仓库 / 采购三单据 / 项目验收·派工·巡检子记录 / 部门树 / 工作台 / 全局搜索 / AgentChat 全模块补齐锚点与直链数据范围守卫；SELF 按归属人列收窄（无归属人列安全返回空集），未挂部门账号查询收束 `dept 0`、写入拒绝、工作台返回 `warning` 提示；`DeptTreeServiceImpl` 读接口绕开框架部门规则二次裁剪，成员负荷按项目部门 + 成员部门双重收束。新增 `scripts/backfill-empty-dept.sql` 空部门回填脚本与 `scripts/check-release-privacy.py` 隐私 / 图片元数据门禁；重写 `SECURITY.md`，完成依赖许可证离线复核与 50 张图片元数据扫描。无新表、无新迁移、无新依赖，MCP 工具仍为 60 个。
>
> v1.1.1 已提供：工作台、日历事件、成员负荷、全局搜索与项目读/写接口统一按部门数据范围收束；跨门店项目直链与写操作返回业务错误，不再越权读取或操作。工作台无财务凭证权限时降级展示当日营收 / 回款汇总，不请求凭证明细、不弹错误；无对话记录权限时不拉取会话与日历角标；工作台抽屉统一挂载到视口层。全局搜索新增「最近访问」（仅存类型 / 标题 / 路由，上限 5 条，按权限与路由可达性过滤）。补齐 390 / 768 移动端真实体验：指标两列、项目卡片单列 / 两列、抽屉与弹窗受控宽度、看板 / 时间轴 / 施工矩阵容器内横向滚动、任务状态可用键盘与触屏移动。无新表、无新迁移、无新依赖，MCP 工具仍为 60 个。

> v1.1.0 已提供：四组侧栏与折叠记忆；`⌘/Ctrl+K` 全局搜索（页面 + 客户 / 项目 / 产品 / 接待 / 任务，手机号脱敏）；工作台当前项目主卡、趋势 / 品类下钻、成员负荷；项目卡片总览、总览抽屉、任务看板与交付时间轴。

[![License: AGPL v3](https://img.shields.io/badge/License-AGPL_v3-blue.svg)](LICENSE)
[![Version](https://img.shields.io/badge/version-1.2.7-informational.svg)](CHANGELOG.md)

## 功能板块

| 板块 | 路由前缀 | 说明 |
|---|---|---|
| 客户管理 | `/customer` | 客户池（关键字支持名称 / 手机号 / 编号 / 公司名）、离职转移、预约、渠道、自定义字段、组织数据权限；**客户全景**抽屉（一次看完该客户的方案 / 合同 / 项目 / 售后 / 设备与关键金额，5 张表固定 5 次查询，手机号脱敏）；**接待工作台**（接待登记与跟进状态、手机号自动匹配已有客户、关联项目 `projectId`、需求确认单草稿/确认、语音转写 URL/上传音频两种入口与人工校对降级、客户旅程统一时间线含问答归档）；**问答归档**（站内助手 / MCP / 手工登记的问答落到客户或项目，可按项目长期追溯）；v1.1.8 起需求确认后可生成或复用方案草稿（`POST /admin-api/saas/customer/requirement/{id}/plan-draft`），跳转方案设计器并推进接待为已转方案 |
| 产品库 | `/product` | 价格等级、客户 / 公司产品库、图片、点位图标、3D 模型资产；**产品中心增强**：系列层级（父子校验 / 产品数量统计）、结构化规格参数、套餐子项（数量 × 折扣率自动小计与合计）、产品名称拼音全拼/首字母检索（历史数据自动回填）、批量改价（固定值 / 百分比 / 增减额，先预览后提交，低于成本或低于零售价下限自动跳过并说明原因）与改价审计日志 |
| 方案报价 | `/plan` | 户型设计器（**专业分析**：照度模拟（GB 50034-2013 参考值、0.75m 计算面、平均值 / 极值 / 均匀度 U0 / LPD、墙体/门窗遮挡、热力色带与图例、免责声明）、WiFi 热力图（ITU-R P.1238-12 对数距离+墙体/门窗衰减、2.4G/5G 信道建议、覆盖率与弱区）、自动回路规划（80% 降额、照明/插座/空调类型隔离、按房间分组、拆分/合并、负载表与模拟断电）、尺寸标注、3D 剖切与快捷键面板，结果经 Web Worker 计算并与快照/撤销整合，可导出中文 PDF 分析报告）、**50 步撤销重做**、方向键 1px / Shift 10px 微移、`Ctrl/⌘+Z` 等快捷键、**整层设计快照事务保存** `PUT /saas/plan/designer/snapshot`、650ms 防抖自动保存、`expectedRevision` 乐观锁 409 冲突弹窗「加载远端版本 / 保留本地覆盖」、离页保护与用户隔离的 IndexedDB 本机草稿）、点位图、墙体、模板、报价、演示、交付册、导出（PPTX / PDF）；**客户分享回执**（分享页底部「确认方案 / 有疑问 / 想调整方案 / 预约沟通」→ 回执落到 `plan_share_receipt`，管理端「分享给客户」弹窗看回执列表、处理与**方案确认率**，外部 Agent 可经 MCP 工具 `plan.share.receipt.list` / `plan.share.receipt.stats` 拉取）；**分享活动时间线**（真实打开 / 翻页 / 停留 / 回执 / 设备操作记录到 `plan_share_activity`，分享弹窗「活动轨迹」查看条数、累计停留与秒级时间线）；v1.1.8 起支持承接已确认接待需求单生成的草稿方案（仅含需求信息与可解析占位房间，不编造产品明细、不自动分享或冻结报价）；v1.2.0 起预留「AI 生成（调 A）」对接位（默认关闭，配置 `AISERVICE_BASE_URL` / `AISERVICE_API_KEY` 后方案列表「更多」可见，调用 A 侧生成并回填 `ai_ext_plan_id / ai_cover_url / ai_synced_at`） |
| 方案演示 | `/plan/viewer`、`/plan-view/`、`/plan-deck/`、`/plan-show/` | 2D / 等轴测 / 3D / 数字孪生演示：多楼层、12 类子系统、实时特效、GLB+TwinManifest 往返；家居 / 办公双风格自动布置与顶部中央空调机电（CC0 办公家具套件按需加载）、内置两层总部办公示例；**HTML 交互 PPT**（16:9 固定画布缩放、每层 3D 实景交互页、设备造型选择与动作联动、键盘/触屏/全屏）；客户链接看实时交互（接入 HA 控制真实设备，未接入本地虚拟演示），可导出固定 PPTX（含 3D 快照）与离线演示册（自动预热 3D 静态快照，未翻到 3D 页也能抓到实景画面） |
| 电子合同 | `/contract` | 模板、签署、印章（PDFBox 生成与签名）；演示模板显式标识并带中文水印，正式使用前替换底稿与印章 |
| 项目管理 | `/project` | 项目、任务、巡检、签到、文档、验收；**板块联动**「验收通过 → 回访工单」；v1.1.0 起默认卡片总览（可切表格并记忆）、项目总览抽屉（阶段摘要 / 任务看板拖拽 / 交付时间轴）、保留 8×5 施工矩阵；`GET /saas/project/overview` 只读聚合、项目分页支持 `signStatus`；v1.1.1 起项目 / 任务 / 看板 / 时间轴 / 矩阵按部门数据范围校验，跨门店读写返回业务错误 `1100005012`，任务状态支持拖拽、键盘菜单与触屏移动；v1.1.2 起验收 / 派工 / 巡检子记录按归属项目收束（越权 `PROJECT_DEPT_FORBIDDEN`），客户 / 项目列表 SELF 仅本人 |
| 库存管理 | `/stock` | 仓库、批次、出入库（手工入库可关联已审核采购单并回写收货数量）、盘点、序列号 |
| 采购管理 | `/purchase` | 供应商、要货、备货、采购单、批次 |
| 财务管理 | `/fms` | 凭证、账簿、报表、结账（上游 fms 模块）及项目收支 |
| 数据统计 | `/stats` | 工作台、经营看板、客户 / 项目 / 采购 / 库存 / 财务 / 售后统计、大屏（空态引导、配置菜单权限与默认 11 张卡片）；v1.1.0 工作台增加当前项目主卡、趋势 / 品类图表点击下钻真实明细、成员负荷与任务明细（只读接口 `member-workload`、`member-workload/tasks`、`workbench/category-detail`）；v1.1.1 起工作台全部查询按部门数据范围过滤，无 `saas:finance:voucher:query` 时仅展示当日汇总并提示降级；v1.1.2 起成员负荷按项目部门 + 成员部门双重收束，未挂部门账号返回顶层 `warning` 提示且不下发全租户计数 |
| 售后管理 | `/aftersale` | 工单、类型、解决方式、成本与结算；接收板块联动自动建单（来源=项目转售后 / 内部创建，备注写明触发规则） |
| 设备管理（IoT） | `/iot` | HA 实例、设备、场景、告警、空间、3D 空间包（导入 / 列表 / 详情 / 视口 / **墙体壳层** / 绑定 / 变换 / 场景绑定与激活 / 导出）、frp、授权（自研，非上游 IoT 模块）；3D 空间视口可按 `shell.glb`、`shell.walls` 或 `zones[].bounds` 自动生成地板/墙体/分区标签，无墙体数据时明确提示并提供「Agent 接管指南」；对象列表支持 `全部 / 待绑定 / 已绑定 / 虚拟灯组` 状态筛选与计数，汇总条可快速筛选待绑定对象，空包空态提供导入与指南入口；**板块联动**「严重告警 → 售后工单」 |
| 知识库 | `/kb` | 文档解析（Tika）、切片、向量化、问答；无 embedding 配置时自动降级关键词检索（中文 2-gram + 词频排序），旧文档提示「需重建」并可在页面触发补写向量 |
| Agent 授权 | `/agent` | API Key、策略、审计、大模型配置（顶部 **AI 能力状态条** llm / asr / ocr：已连接 / 不可用 / 未配置，下方三能力卡片配置服务商 / 接口地址 / 密钥掩码 / 模型 / 超时 / 开关 / 附加配置，ASR 支持 OpenAI 兼容协议并可对接本地数字人语料服务，密钥仅掩码展示）、**AI 用量账本**（`ai_usage_record`，`/saas/ai/usage/record` · `page` · `summary`）、对话网关；**MCP 服务端**（`POST /admin-api/saas/agent/mcp`，协议版本自动协商：当前无状态协议 + 旧版 `initialize` 双代兼容，版本列表以 `server/discover` 返回为准），工具按「Key 授权 ∩ 板块开关」实时收窄，内置 61 个工具（含全板块指南 `workspace.guide` 与客户上下文 / 问答归档 `customer.context.query`、`customer.qa.archive`、`customer.qa.list`、`customer.requirement.planDraft`）并标注所属板块；**工具授权总览**（只读视图：每个工具的站内助手白名单 / API Key 授权 / 所属板块开关三层合一） |
| 教务管理（可选） | `/edu` | 课程、班级、学员、报名、讲师、排课、考勤、评分、核销、抽奖；一般智能家居 / 门店公司用不到，**默认关闭并排在侧栏底部**，需要时在「组织架构 → 板块管理」开启 |
| 能力诊断 H5 | `/diagnosis/` | 10 题经营能力诊断与雷达图报告 |
| 门店语音采集 H5 | `/capture/` | 手机优先：登录 → 选接待或填姓名+手机快捷新建（自动匹配客户）→ 录音或选音频文件 → 上传转写 → 校对保存；非 HTTPS 时提示改用文件 |
| 宣传落地页 | `/promo/` | 纯静态介绍页 |
| 平台白标 | `/platform` | 品牌名、Logo、主题色、主题包、知识库配置 |
| 组织架构 | `/org` | 部门树、用户授权、模块开关 |

## 界面预览

> 在线展示页：[https://www.cnsymi.cn/open-smart-space/](https://www.cnsymi.cn/open-smart-space/)（支持章节切换与点击放大；以下为 README 内嵌核心截图）

| 管理端经营工作台 | 方案设计器 |
|:---:|:---:|
| [![管理端经营工作台](docs/images/preview-dashboard.png)](docs/images/preview-dashboard.png) | [![方案设计器](docs/images/preview-plan-designer.png)](docs/images/preview-plan-designer.png) |
| 客户 / 项目 / 方案 / 财务 / 库存 / 售后 / 数据看板与 AI 助手一屏总览 | 户型、墙体、水电、点位、照度 / WiFi 热力图与专业分析 |
| **客户方案分享页** | **门店语音采集 H5** |
| [![客户方案分享页](docs/images/preview-plan-share.png)](docs/images/preview-plan-share.png) | <a href="docs/images/preview-capture-mobile.png"><img src="docs/images/preview-capture-mobile.png" width="260" alt="门店语音采集 H5"></a> |
| 客户打开分享链接即可查看方案、3D 空间与报价，并留下回执 | 手机优先：录音 / 选文件 → 上传转写 → 校对保存，自动匹配客户 |
| **全局搜索（⌘/Ctrl+K）** | **项目总览抽屉** |
| [![全局搜索](docs/images/preview-global-search.png)](docs/images/preview-global-search.png) | [![项目总览抽屉](docs/images/preview-project-overview.png)](docs/images/preview-project-overview.png) |
| 页面 + 客户 / 项目 / 产品 / 接待 / 任务直达，手机号脱敏、按权限过滤 | 当前项目主卡可打开：阶段摘要、快捷动作与真实进度 |
| **任务看板（拖拽 + 失败回滚）** | **交付时间轴** |
| [![任务看板](docs/images/preview-project-board.png)](docs/images/preview-project-board.png) | [![交付时间轴](docs/images/preview-project-timeline.png)](docs/images/preview-project-timeline.png) |
| 待处理 / 进行中 / 已完成三列，拖拽乐观更新、失败自动回滚 | 仅按任务真实起止日期绘制，缺日期归入未排期 |
| **项目卡片总览** | **移动端工作台（390px）** |
| [![项目卡片总览](docs/images/preview-project-cards.png)](docs/images/preview-project-cards.png) | <a href="docs/images/preview-mobile-workbench.png"><img src="docs/images/preview-mobile-workbench.png" width="260" alt="移动端工作台 390px"></a> |
| 卡片 / 表格可切换并记忆偏好；卡片展示经理、交付日、进度与下一项待办 | 指标两列、项目卡片单列；抽屉 / 弹窗受控宽度，看板与矩阵容器内横向滚动 |


> 以上截图均由本地演示环境实拍，使用中性演示数据与占位号码，不含真实客户信息、密钥或生产数据。

## 数据范围与权限体验（v1.1.2 基线）

v1.1.2 加固：

- **空部门（`dept_id IS NULL`）收紧**：`assertSameDept(null)` 非 ALL 一律拒绝并提示管理员回填部门；余额 / 对账 / 解冻、客户 / 方案 / 库存 / OCR / 采购 / 接待衍生读取与搜索同口径；`resolveScopeDeptId` 未挂部门非超管固定收束 `0L`（dept 0 子树）。
- **全模块守卫**：客户 / 接待 / 预约 / 方案 / OCR 补齐读侧与直链守卫；凭证 / 余额直链校验部门；库存销售单 / 出货单 / 盘点单分页与仓库列表按锚点部门 / 仓库部门收束，SELF 按 `salesman_id / out_operator_id / operator_id` 收窄；采购合同 / 请购 / 备货直链补 `assertSameDept`；项目验收 / 派工 / 巡检按归属项目收束（`PROJECT_DEPT_FORBIDDEN = 1_100_005_012`），防签署人电话 / 签字照片 / 地址越权。
- **SELF 与未挂部门**：`DeptScopeUtils.RawScope` 区分 ALL / DEPT_SUB / SELF；SELF 不退化为部门子树，有归属人列按本人收窄、无归属人列 SQL `1=0` 或 Service 返回空 / 0；未挂部门账号查询收束 `dept 0`，写入抛配置缺失，工作台 `StatsWorkbenchRespVO.warning` 返回提示且统计 / 待办 / 告警 / 成员负荷安全空集。
- **组织树与成员负荷**：`DeptTreeServiceImpl.getDescendantIds` 及树 / 概览 / 详情 / 成员 / 下级接口绕过框架部门规则二次裁剪，统一按 `visibleDeptIds()` 手动裁剪；`getOverview` 超管全量、DEPT_SUB 走 scoped 统计、SELF / 未挂部门不下发全租户计数；成员负荷与任务明细按项目部门 + 成员部门双重收束，离职 / 未挂部门成员不出现在部门成员负荷。
- **数据范围审计与回填**：逐域矩阵与残余风险见 [`docs/data-scope-audit.md`](docs/data-scope-audit.md)；空部门回填脚本 `scripts/backfill-empty-dept.sql`（幂等、`BEGIN/COMMIT`、前后统计、`:target_dept_id` 可配、排除 `system_users`）。

v1.1.1 基线：

- **统一数据范围口径**：`DeptScopeUtils.resolveRawDeptScope` 将角色 `data_scope`（全部 / 本部门及以下 / 仅本部门 / 仅本人）解析为非空部门集合；全部数据且未筛选时不额外收窄，其余分支按本部门及下级递归，未挂部门时退化到 `dept 0` 子树，绝不生成空 `IN ()` 或意外放开租户。`DeptTreeServiceImpl.getDescendantIds` 跳过框架部门数据权限过滤，确保非超管也能拿到下级部门。
- **查询与写入双侧校验**：工作台 24 个统计查询、月历 7 类事件、成员负荷 / 任务、全局搜索任务、项目总览 / 矩阵 / 详情与更新 / 删除 / 批量删除 / 任务状态全部按部门子树过滤；任务 / 派工单经归属项目收束，库存经仓库或项目收束，公开产品与分类不误加部门条件。跨门店的项目读写返回业务码 `1100005012`（无权操作其他门店的项目或任务），不返回 500，也不泄漏对方项目名称或任务。
- **权限降级**：工作台无 `saas:finance:voucher:query` 时不请求凭证接口，仅展示当日营收 / 回款汇总和提示；无 `saas:agent:chat:query` 时不请求会话恢复与日历对话角标，也不展示跳转对话记录入口，避免 403 提示刷屏。工作台下钻 / 成员负荷 / 告警抽屉统一 `append-to-body` 挂载到视口层，不再落到页面下方。
- **全局搜索「最近访问」**：空关键词显示最近访问，固定 `localStorage` 键 `symi.global-search.recent`，每项仅存 `{ type, title, route }` 三个字段，不存副标题或手机号；上限 5 条、按路由去重、按时间倒序，支持清空；失效路由、404 兜底路由与当前账号不可达页面自动过滤；键盘 ↑↓ / Enter / Esc / Tab 与搜索结果同一套交互。
- **移动端 390 / 768**：工作台 KPI 在窄屏两列、刷新与说明换行不折断词；全局搜索面板窄屏全屏；项目列表 390 单列 / 768 两列；总览抽屉、施工矩阵弹窗与表单弹窗宽度受控；看板、时间轴、矩阵保持可读宽度下限并在容器内横向滚动，不撑破页面；任务状态菜单 `command` 正确传参，支持键盘与触屏改状态；看板列拖放区域填满列高。

## 3D 空间与资产边界

- **客户图纸 → 3D 空间包 → 客户 Agent 接管**：客户提供户型图 / CAD / 现场尺寸，项目方加工为标准 Home Package 1.0（`manifest.json` + `assets/` + `checksums.sha256`，含 `zones[].bounds` 或 `manifest.shell`），客户在「设备管理 → 3D 空间」导入后，由客户自己的 Agent 经 MCP 完成实体绑定、对象位姿微调与场景绑定 / 激活。
- **墙体可读性**：视口按 `shell.glb` → `shell.walls` → `zones[].bounds` 自动生成 → `none` 的优先级显示墙体/地板/分区标签，并在页面和 `package.get.handoff` 中明确标注来源；没有墙体数据时提示补齐方式，不伪造墙体。
- **Agent 可接力**：MCP 新增 `workspace.guide` 全板块指南；`package.get` 返回 `shell` 与 `handoff`（进度、下一步、工具清单）；根目录 [`AGENTS.md`](AGENTS.md) 与 [`docs/3d-space-package.md`](docs/3d-space-package.md) 给出流程说明。
- **资产保持私有**：开源仓库只提供包格式、校验、渲染与绑定能力，以及少量 CC0 办公家具占位模型；**自研 3D 模型库、全屋样板间、客户图纸与客户空间包不随开源代码分发**。需要按图纸定制 3D 空间包可联系项目维护方（通过仓库公开渠道），交付后仍由客户自行导入和接管。

## 技术栈（当前稳定版）

| 层 | 技术 | 版本 |
|---|---|---|
| 后端语言 | Java | 25 LTS |
| 后端框架 | Spring Boot | 4.1.2 |
| ORM | MyBatis-Plus | 3.5.18.1 |
| 数据库 | PostgreSQL（pgvector） | 18 |
| 缓存 | Redis | 8.2 |
| 前端 | Vue 3 / TypeScript / Vite | 3.5.47 / 6.0.3 / 8.4.4 |
| UI | Element Plus | 2.14.9 |
| 3D | three.js | 0.187.0 |
| 包管理 | Node / pnpm | >= 26（`.nvmrc` 固定 26.13.0）/ 12.18.0 |
| Agent 协议 | Model Context Protocol（MCP） | 无会话双代自动协商（当前无状态协议 + 旧版 `initialize`） |
| 上游基线 | ruoyi-vue-pro（yudao）`v2026.11(jdk25)` + yudao-ui-admin-vue3 `v2026.11` | MIT |

## 目录结构

```
open-smart-space/
├── README.md / LICENSE / NOTICE / CHANGELOG.md / VERSION
├── DESIGN.md                            唯一 Web 界面设计契约（token / 组件 / 状态 / 可访问性 / 验收 / 例外）
├── AGENTS.md                            外部 Agent 接入与全板块操作手册（MCP 流程、3D 接管、资产边界与定制服务）
├── CODE_OF_CONDUCT.md / CONTRIBUTING.md / SECURITY.md
├── .gitattributes / .gitignore
├── .github/                             GitHub 配置
│   ├── workflows/ci.yml                 后端 Maven 构建 + 管理端 / 诊断 H5 构建 + 内容/隐私门禁
│   ├── workflows/upstream-check.yml     每周只读检查芋道上游差异并写入 Actions 摘要
│   ├── dependabot.yml                   依赖更新策略（四生态声明；open-pull-requests-limit: 0 关闭自动版本更新 PR，由维护窗口人工评估）
│   ├── ISSUE_TEMPLATE/                  bug_report.md、feature_request.md
│   └── PULL_REQUEST_TEMPLATE.md
├── docs/                                项目文档
│   ├── images/                          README 界面预览截图（本地演示环境实拍，中性演示数据）
│   ├── architecture.md                  架构、模块边界、多租户与免登录边界
│   ├── modules.md                       板块归属与许可审查矩阵
│   ├── capability-roadmap.md            能力补齐路线图（1.0.18 → 1.0.23 逐版本范围、验收口径与覆盖度评分）
│   ├── license-audit.md                 依赖 / 字体 / 素材许可审查记录
│   ├── content-audit.md                 内容合规核对记录（日期 / 第三方品牌词 / 脱敏 / 隐私与图片元数据，逐板块）
│   ├── data-scope-audit.md              数据范围逐域审计矩阵、残余风险与测试覆盖（v1.1.2）
│   ├── deployment.md                    生产部署（Compose 模板 / 检查清单 / 本地离线 ASR 对接）
│   ├── development.md                   开发指南与数据库变更约定
│   ├── upstream-sync.md                 芋道上游同步策略、保留模块清单与合并记录
│   ├── upstream-baseline.json           上游基线（tag / commit / 校验 commit），供检查脚本读取
│   ├── agent-mcp.md                     MCP 接入：协议版本、RPC 方法、错误码、工具目录与板块门禁
│   ├── 3d-digital-twin.md               3D 数字孪生：技术栈对比、家居/办公双风格、顶部机电、契约、交互与验证
│   ├── 3d-space-package.md              3D 空间包（Home Package 1.0）：墙体/壳层扩展、导入校验、handoff 接管与定制说明
│   ├── ui-navigation-standard.md        导航与顶栏 UI 标准（尺寸 / 层级 / 对比度 / ARIA / 响应式阈值与验收方法）
│   ├── ui-responsive-standard.md        宽屏与响应式布局标准（断点 / 表格横滚 / 弹窗 / 图表 / 验收基线）
│   ├── ui-audit/                        设计规范审查报告与改前改后对照（按版本归档）
│   ├── partner-requirements-matrix.md   伙伴通用需求 × 平台能力对照与 v1.2.5 处置矩阵（脱敏）
│   └── ha-digital-twin/                 数字孪生立项规格包（TwinManifest 0.2.0 Schema 与 UI 规格，已脱敏）
├── backend/                             后端（Maven 多模块，JDK 25，端口 48080）
│   ├── pom.xml                          聚合根（revision = 1.2.7）
│   ├── LICENSE                          上游 ruoyi-vue-pro 的 MIT 许可
│   ├── config/
│   │   └── application-local.yaml.example   本地配置模板（仅占位，无密钥）
│   ├── sql/init/                        数据库初始化脚本（按编号顺序导入）
│   │   ├── 01-upstream.sql              上游基线：表结构（49 张）+ 系统字典 + 基础配置
│   │   ├── 02-quartz.sql                Quartz 表结构（11 张）
│   │   ├── 03-schema.sql                业务表结构（与增量迁移对齐，含索引、注释与增量结果）
│   │   └── 04-seed.sql                  种子数据：菜单（库内 833 条）/ 角色 / 租户 / 管理员 / 中性品牌
│   ├── sql/migrations/                  增量迁移（幂等，up.sh 每次启动按文件名顺序执行；1.0.4.sql 板块开关、1.0.6.sql 板块联动、1.0.7.sql 基础主数据补齐与 FMS 序列、1.0.8.sql 关键词检索 / 采购收货回写 / 演示种子与授权、1.0.10.sql 分享页回执 `plan_share_receipt`、1.0.11.sql 教务板块默认关闭并置于菜单底部、1.0.12.sql 设计器 `revision` 乐观锁与 4 张新表 `plan_share_activity` / `ai_usage_record` / `saas_idempotency_record` / `ai_capability_config`、1.0.13.sql 方案设计专业增强（`plan_room.room_type`、`plan_item.params_json`、`plan_main.analysis_json`、`prd_product` 四照明字段）、1.0.14.sql 3D 空间包四张表（`iot_space_package` / `iot_space_object_binding` / `iot_space_object_transform` / `iot_space_scene_binding`）、1.0.18.sql 产品系列/规格/套餐/改价审计四张表（`prd_series` / `prd_product_spec` / `prd_product_bundle_item` / `prd_price_change_log`）与产品拼音字段、1.0.19.sql 智能接待/需求确认/接待转写三张表（`crm_reception` / `crm_requirement` / `crm_reception_transcript`）、1.0.20.sql 接待复盘 / 销售提成 / 票据 OCR 五张表（`crm_reception_review` / `sal_commission_rule` / `sal_commission_settlement` / `sal_commission_item` / `fin_ocr_record`）、1.0.21.sql 水电交底 / 调试 / 验收交付清单（`prj_delivery_check`）、1.0.22.sql 获客活动（`mkt_campaign`）、1.0.25.sql 问答归档 `crm_qa_archive` 与接待 `project_id` / 会话归档标签、1.1.8.sql `crm_requirement.plan_id` 与 `plan_main.description` 扩 text、1.2.0.sql `plan_main` 三个 AI 对接列 `ai_ext_plan_id` / `ai_cover_url` / `ai_synced_at`、1.2.5.sql 客户跟进记录 `crm_follow_record` / 应收台账 `fin_receivable_plan` / 项目变更单 `prj_change_order` 三张新表与客户丢单字段、售后设备保修字段（全库 244 张表））
│   ├── yudao-dependencies/              依赖版本 BOM（Spring Boot / MyBatis-Plus / Hutool 等）
│   ├── yudao-framework/                 公共框架 starter 集合
│   │   ├── yudao-common                 通用工具与基础模型
│   │   ├── yudao-spring-boot-starter-web / security / mybatis / redis / websocket
│   │   ├── yudao-spring-boot-starter-biz-tenant / biz-data-permission / biz-ip
│   │   ├── yudao-spring-boot-starter-job / mq / monitor / protection / excel / elasticsearch
│   │   └── yudao-spring-boot-starter-test
│   ├── yudao-module-system/             用户、角色、菜单、租户、字典、日志（上游 MIT）
│   ├── yudao-module-infra/              文件、代码生成、定时任务、配置、日志（上游 MIT）
│   ├── yudao-module-fms/                财务管理（上游 MIT）
│   ├── yudao-module-saas/               ★ 自研业务模块（AGPL-3.0）
│   │   └── src/main/
│   │       ├── java/cn/iocoder/yudao/module/saas/
│   │       │   ├── controller/admin/    管理端 REST 接口（26 个子域：aftersale/agent/brand/campaign/commission/contract/customer/delivery/edu/finance/iot/kb/mkt/pay/plan/product/project/purchase/reception/scoring/screen/stats/stock/system/verify/wanshifu；agent/AgentMcpController 为 MCP JSON-RPC 入口）
│   │       │   ├── service/             业务服务（与 controller 子域对应；agent/mcp/AgentMcpService 负责协议与工具发现，agent/gateway/handler/*Tool 为工具执行器；customer/CustomerOverviewService 客户全景聚合，linkage/* 板块联动规则与独立事务建单，agent/AgentAccessOverviewService 工具授权总览）
│   │       │   ├── dal/                 MyBatis-Plus DO / Mapper / TypeHandler
│   │       │   ├── framework/           模块内配置（module 板块注册表与门禁、kb、wxpay、wanshifu、mybatis、web、scheduling、aiservice）
│   │       │   ├── finance/ iot/ purchase/ stock/ stats/ enums/ util/ tool/
│   │       │   └── 单元测试位于 src/test（58 个测试类）
│   │       └── resources/               fonts/（Noto Sans SC + OFL.txt）、sql/（可选运维脚本）
│   └── yudao-server/                    启动模块（YudaoServerApplication、application.yaml、application-local.yaml、Dockerfile）
├── frontend/                            前端
│   ├── package.json / pnpm-workspace.yaml / pnpm-lock.yaml / .nvmrc
│   ├── packages/
│   │   ├── theme/                       默认品牌与设计令牌（brand.ts、tokens.ts、base.css）
│   │   ├── shared/                      预留共享包占位
│   │   └── ui/                          预留 UI 包占位
│   ├── admin/                           管理后台（Vue 3 + TypeScript + Vite 8 + Element Plus 2.14）
│   │   ├── src/views/saas/              自研业务页面（aftersale/agent/brand/contract/customer/edu/finance/iot/kb/module/plan/product/project/purchase/reception/screen/stats/stock/system；customer/CustomerOverviewDrawer.vue 客户全景抽屉；module 板块管理含「板块联动」卡片；agent/key 含 MCP 接入卡片、工具板块列与 AccessOverviewDialog.vue 工具授权总览）
│   │   ├── src/views/saas/plan/share/   ★ 客户分享页与交互式 HTML PPT（index.vue 分享页、PlanReader.vue 16:9 舞台/翻页/全屏/快照导出、DeckTwinSlide.vue 3D 实景交互页、ShareStage/ShareDeck/ShareQuote/SharePrintSheet、ShareReceipt.vue 客户回执条与弹窗；viewer/ShareDialog.vue 分享弹窗含客户回执列表与方案确认率）
│   │   ├── src/views/saas/plan/twin/    ★ 3D 数字孪生（TwinManifest 0.2.0 契约 / 校验 / 导出、TwinScene、TwinStage、TwinInspector）
│   │   │   ├── deviceModels.ts          设备 3D 造型目录（灯光/空调/窗帘多造型）与本地偏好持久化
│   │   │   ├── materials.ts / geometry.ts / furniture.ts / rig.ts   程序化材质（木纹/瓷砖/地毯/墙漆/气流）、薄墙与压条/踢脚/门窗细节、家具家电与设备特效
│   │   │   ├── autoLayout.ts            风格识别（家居/办公）与自动家具家电/办公工位摆放
│   │   │   ├── ceiling.ts               办公风顶部机电（保温风管/水管/桥架/灯带/风口气流/机柜）
│   │   │   ├── officeKit.ts             CC0 办公家具 GLB 套件懒加载、材质合并与碰撞
│   │   │   └── officeDemo.ts            内置两层总部办公示例（1F 约 525㎡ / 2F 约 360㎡，点位为本地模拟）
│   │   ├── src/api/saas/                自研业务 API 封装（含 module 板块开关、agent MCP 工具目录类型）
│   │   ├── src/utils/moduleFilter.ts    板块开关：按租户状态过滤路由与侧边栏
│   │   ├── src/utils/sourceUrl.ts       AGPL 源代码 / 许可链接（VITE_APP_SOURCE_URL 可覆盖）
│   │   ├── src/views/fms/               财务页面（上游 MIT）
│   │   ├── src/                         其余上游管理端源码（components/layout/router/store/styles/utils 等）
│   │   ├── public/                      静态资源与独立单页
│   │   │   ├── plan-studio/             户型设计器（house-plan-designer，MIT，含 LICENSE.txt）
│   │   │   ├── twin-models/office/      办公家具 CC0 套件（26 个 GLB + manifest.json + LICENSE-CC0.txt，约 2.3 MB，按需加载）
│   │   │   ├── plan-deck/ plan-show/ plan-view/ immersive/   方案 2D / 等轴测 / 3D 演示册（plan-deck 含在线 3D iframe 懒加载、快照 PPTX 导出与离线 3D 快照）
│   │   │   ├── score/ game/ draw/       评分 / 活动 / 抽奖页面
│   │   │   ├── social/                  自绘社交卡片与图标
│   │   │   └── logo-mark*.png favicon.* 中性 Logo 与图标
│   │   ├── immersive/                   沉浸式演示页源码（构建后输出到 public/immersive）
│   │   └── build/                       Vite 构建配置
│   └── apps/
│       ├── diagnosis/                   能力诊断 H5（Vue 3 + Vite，base=/diagnosis/）
│       ├── promo/                       宣传落地页（纯静态）
│       └── mobile/                      小程序端占位（开源版不包含小程序）
├── deploy/
│   ├── .env.example                     生产环境变量模板（复制为 deploy/prod/.env）
│   ├── prod/                            生产编排模板（PostgreSQL + Redis + 后端 + HTTPS nginx）
│   │   ├── docker-compose.yml           四服务编排（仅 nginx 暴露端口，数据落 ./data/）
│   │   ├── config/                      prod profile 包外配置（application-prod.yaml）
│   │   ├── nginx.prod.conf.template     HTTPS 反代模板（80→443、TLS、HSTS、server_tokens off、敏感路径 404、SPA 回退、子路径）
│   │   ├── init-db.sh                   幂等初始化 / 迁移（01~04 + migrations）
│   │   ├── backup.sh                    pg_dump + 数据目录打包 + 过期清理
│   │   ├── README.md                    生产部署步骤、升级、隔离备份恢复演练与安全清单
│   │   └── certs/ data/ backups/        运行期目录（证书 / 数据 / 备份，均不入库）
│   ├── ha-stack/                        可选本地 HA 容器栈（4 服务：HA / Mosquitto / Node-RED / Matter Hub）
│   └── local/                           本地开发 / 验证编排（4 容器）
│       ├── compose.local.yml            PostgreSQL 18 + Redis 8.2 + 后端 + nginx（端口 25432 / 26379 / 28080 / 28081）
│       ├── nginx.local.conf             静态资源 + /admin-api 反代 + /diagnosis/ + /promo/
│       ├── config/                      本地包外配置（application-local.yaml、logback-local.xml）
│       ├── up.sh                        初始化 + 启动（幂等，不删数据）
│       ├── verify.sh                    只读验收断言（容器 / 资源 / 日志 / HTTP / 登录 / 品牌 / 库表）
│       ├── README.md                    本地栈说明
│       └── .env.local.example           本地口令模板（.env.local 由 up.sh 生成，不入库）
└── scripts/
    ├── verify-schema.py                 校验 DO 注解与库表 / 租户忽略表一致性
    ├── check-content-hygiene.py         内容合规门禁（硬编码日期 / 第三方品牌词 / 敏感信息）
    ├── check-release-privacy.py         发布隐私门禁（手机号 / 邮箱 / 密钥 / 内网地址 / 个人路径 / 图片元数据）
    ├── check-license-headers.py         许可证头门禁（自有源码 AGPL-3.0-only，上游 MIT 目录不触碰）
    ├── backfill-empty-dept.sql          空部门（dept_id IS NULL）幂等回填脚本
    ├── check-upstream.py                检查芋道上游是否有影响保留模块的新提交
    ├── space-package/
    │   └── gen_minimal_package.py       生成精简 Home Package 1.0 样例 ZIP（供导入与 Agent 接管演练）
    └── product-3d/                      产品 3D 模型批量生成
        ├── build_product_models.py      Blender 无头参数化建模脚本
        └── products.example.json        清单示例
```

## 演示数据说明

种子与本地演示包含以下**中性占位数据**，仅用于开箱体验，生产部署前请按业务替换或删除：

- **演示客户 / 项目 / 设备**：客户 107001「演示·大锅样板间」（手机号 `138****0001` 为占位号码，非真实用户）、项目 107001、空间 107001、虚拟网关实例 107001（`virtual://ha-demo`，不连接真实 Home Assistant）、设备 107401 / 107402 与严重级告警规则 107001「演示·温度超阈值严重告警」；演示温度默认可触发告警联动，生产请停用或改阈值。
- **售后类型与板块联动**：演示售后类型 107151「演示·标准售后」；联动规则 107161 `alert.aftersale`「严重告警 → 售后工单」开箱启用并指向 107151，107162 `acceptance.followup`「验收通过 → 回访工单」默认关闭；不需要时在「板块管理 → 板块联动」中关闭。
- **合同演示模板与印章**：模板 107001「演示·智能家居系统安装服务合同模板」内置占位 PDF 底稿（带中文「演示模板 DEMO」水印、占位字段 partyA / projectName / contractAmount / signDate）与印章 107201「演示·合同专用章」，不含真实合同条款与正式印鉴；正式使用前请在「电子合同 → 合同模板」新建/编辑模板并替换 PDF 底稿，在「印章管理」上传启用正式印章，再停用演示模板与印章。
- **大屏默认卡片**：11 条 `screen_widget_config`（ID 107301~107311）对应大屏默认展示卡片，可在「大屏配置」逐项编辑名称/排序/数据范围/开关；全部关闭后大屏显示空态引导。
- **本地开发额外演示资料**：本地环境可能保留产品 990001~990013、方案 990001 等演示资料；`04-seed.sql` 仅包含系统菜单 / 角色 / 品牌 / FMS 基础科目与上述中性演示数据，不包含真实客户、合同或生产数据。重置本地演示库可执行 `cd deploy/local && docker compose -f compose.local.yml --env-file .env.local down -v && bash up.sh`（会删除本机数据卷，请先确认无需要保留的数据）。
- **上线前必做**：修改默认管理员 `admin / admin123` 密码；替换白标品牌、演示合同模板与印章；按需关闭/调整演示联动规则与演示客户/设备；生产环境请勿暴露本地默认端口与演示分享 token。

## 快速开始（本地 Docker）

前置：Docker Desktop、JDK 25、Node >= 26 与 pnpm >= 12.18。

```bash
# 1) 构建后端（约 1-2 分钟）
cd backend
JAVA_HOME=/path/to/jdk-25 mvn -B -DskipTests -Dmaven.test.skip=true package
cd ..

# 2) 构建前端
cd frontend/admin && pnpm install && pnpm build:prod && cd ../..
cd frontend/apps/diagnosis && pnpm install && pnpm build && cd ../../..

# 3) 初始化数据库并启动（PostgreSQL 25432 / Redis 26379 / 后端 28080 / nginx 28081）
cd deploy/local
bash up.sh
bash verify.sh
```

- 访问：<http://127.0.0.1:28081/>，默认管理员 `admin` / `admin123`（仅本地演示，生产部署请立即修改）。
- 详细说明见 `deploy/local/README.md` 与 `docs/deployment.md`。
- 生产部署：`deploy/prod/README.md`（Docker Compose 模板 + HTTPS + 初始化 / 备份脚本；模板文件见 `docs/deployment.md`「生产部署」）。
- 本地离线 ASR：语音转写走 OpenAI 兼容协议，可直接对接 `digital-human-corpus`（≥ 0.0.27）的 `/v1/audio/transcriptions`，配置见 `docs/deployment.md`「本地离线 ASR」。
- 可选本地 HA 容器栈（Home Assistant / Mosquitto / Node-RED / Matter Hub）见 `deploy/ha-stack/README.md`，接入说明见 `docs/deployment.md` 的「可选：本地 HA 容器栈」小节。

## 板块与许可审查

开源版对每个板块做了许可与归属核对，**表单中心（第三方 TDuck 表单引擎）与微信小程序模板已剥离**，商城 / 会员 / 支付 / 工作流 / 报表等未启用的上游模块已从后端构建中移除；逐项矩阵与依据见 [`docs/modules.md`](docs/modules.md) 与 [`docs/license-audit.md`](docs/license-audit.md)。

## 开源合规、隐私与安全（v1.2.5）

- 安全策略、漏洞私密报告渠道与部署者安全 / 隐私清单见 [`SECURITY.md`](SECURITY.md)；本项目不内置第三方遥测或行为分析。
- **生产模板纵深防御（v1.1.4 更新）**：`deploy/prod/config/application-prod.yaml` 关闭 springdoc / swagger-ui / knife4j，Actuator 仅暴露 `health` 且 `show-details: never`；`yudao.captcha.enable` 由 `CAPTCHA_ENABLE` 控制（默认 `false`），`mybatis-plus.encryptor.password`、`yudao.api-encrypt.*` 由 `MYBATIS_ENCRYPTOR_PASSWORD`、`API_ENCRYPT_ENABLE`、`API_ENCRYPT_REQUEST_KEY`、`API_ENCRYPT_RESPONSE_KEY` fail-closed 控制；v1.2.2 起基础 `application.yaml` 的 `mybatis-plus.encryptor.password` 同样改为 `${MYBATIS_ENCRYPTOR_PASSWORD:}`，不再保留上游硬编码默认口令，本地演示栈由 `deploy/local/up.sh` 在 gitignored `.env.local` 生成随机 `SAAS_SECRET_KEY`；`deploy/prod/docker-compose.yml` 与 `deploy/.env.example` 已透传。公网开启图形验证码须后端 `CAPTCHA_ENABLE=true` 且前端构建时 `VITE_APP_CAPTCHA_ENABLE=true`，并同步验证登录。应用层 `DocumentationExposureBlockFilter` 在文档关闭时直接对 `/doc.html`、`/swagger-ui.html`、`/swagger-ui/**`、`/v3/api-docs/**`、`/swagger-resources/**`、`/webjars/**`、`/druid/**`、`/actuator/**` 返回真实 HTTP 404（直连后端同样生效）；nginx 模板对 `/v3/api-docs`、`/swagger-ui`、`/swagger-resources`、`/doc.html`、`/webjars`、`/actuator`、`/druid` 返回 404，启用 `server_tokens off` 与 HSTS `max-age=31536000`（不含 includeSubDomains / preload）。
- **AGPL §13 源代码入口（v1.1.4 加固）**：登录页、后台页脚与关闭页脚后的底部合规信息条统一渲染 `SourceLicenseLinks`“源代码 / AGPL-3.0 许可”链接，默认指向公开仓库与 `LICENSE`，可用 `VITE_APP_SOURCE_URL` 覆盖（去尾斜杠）；品牌白标配置与页脚开关均不得隐藏该入口。
- **CI 与发布门禁与 Dependabot（v1.1.4 新增，v1.1.5 更新 Dependabot 策略，v1.1.6 强化隐私门禁）**：`.github/workflows/ci.yml` 的 hygiene job 增加 `scripts/check-release-privacy.py`，workflow 权限收紧为 `contents: read`，Actions 固定到 commit 全 40 位 SHA；admin 与 diagnosis 前端安装使用锁文件（`--frozen-lockfile`，pnpm 12.18.0 实测通过）；新增 `.github/dependabot.yml` 与每周只读 `.github/workflows/upstream-check.yml`，后者以 `GITHUB_TOKEN` 运行 `scripts/check-upstream.py` 并将结果写入 Actions Summary，不改代码不提交。`.github/dependabot.yml` 保留四组生态声明（github-actions、maven、admin npm、frontend npm）与 minor/patch 分组 / 忽略 semver-major 配置，但统一使用 `open-pull-requests-limit: 0`：按 GitHub 官方语义关闭自动版本更新 PR（仅保留配置供维护窗口人工评估），发布后不再自动生成 PR。v1.1.6 起 hygiene job checkout 使用 `fetch-depth: 0`，隐私门禁校验全部分支 / 远程分支 / 标签（不含平台 PR 临时合并 ref）的提交 author / committer、annotated tag tagger 与提交 / 标签消息邮箱白名单（仅允许 `*@users.noreply.github.com` 与 `noreply@github.com`），并扫描当前跟踪文件与全历史树；发布前可设置 `RELEASE_PRIVACY_EXTRA_TERMS` 追加逗号 / 换行分隔的临时核查词，输出仅含脱敏编号与路径。
- 发布前门禁：`python3 scripts/check-content-hygiene.py`（日期 / 品牌词 / 通用敏感信息）、`python3 scripts/check-release-privacy.py`（手机号 / 身份证 / 邮箱 / 私钥 / 令牌 / 内网地址 / 个人路径 / 图片 EXIF·GPS·文本元数据 / 分支与标签提交身份 / 全历史树）与 `python3 scripts/check-license-headers.py`（自有 `.java` / `.vue` / `.ts` 的 AGPL-3.0-only SPDX 与版权头，上游 MIT 文件保持原样，已接入 CI hygiene job）；本次实跑均 0 命中。
- 依赖许可离线复核（v1.1.2）：前端 838 个包（MIT 668 / ISC 77 / Apache-2.0 24 等），无 AGPL / GPL / SSPL / CPAL；后端声明依赖 148 条、本地 m2 可解析 39 条，未发现强传染许可进入 saas 自研打包产物；需关注 MPL-2.0（DOMPurify）、CC-BY-4.0（caniuse-lite）、MIT 式水印条款（bpmn-js）、EPL/CPE（jakarta.servlet-api，未修改二进制）与 optional FUTC（ojdbc8）已登记在 [`NOTICE`](NOTICE) 与 [`docs/license-audit.md`](docs/license-audit.md)。
- 隐私与素材：50 张跟踪栅格图片无 EXIF / GPS / 软件 / 文本元数据；`docs/images/` 11 张界面预览人工复核无真实手机号、邮箱、令牌、公网地址或真实客户，仅中性演示名称与占位号码，记录见 [`docs/content-audit.md`](docs/content-audit.md) 第 9 节。

## 许可

本项目自有代码以 **[GNU Affero General Public License v3.0（AGPL-3.0）](LICENSE)** 发布：

- 任何人分发、修改、商用或**通过网络向他人提供本软件服务**时，都必须以 AGPL-3.0 开源其衍生作品（包括修改后的源代码），并保留本项目的版权与许可声明。
- 不允许将本项目改编为闭源版本，也不允许私有化部署后不再开源其衍生作品。

上游 MIT 组件（ruoyi-vue-pro、yudao-ui-admin-vue3、house-plan-designer 等）仍适用其原有 MIT 许可（与 AGPL-3.0 兼容），第三方组件、字体与素材的许可与署名见 [NOTICE](NOTICE)。
