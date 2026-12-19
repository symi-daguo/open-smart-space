# Changelog

本项目遵循 [语义化版本](https://semver.org/lang/zh-CN/)。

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