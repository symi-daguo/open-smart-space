# AGENTS.md — 外部 Agent 接入与全板块操作手册

本文件面向接入本平台（Open Smart Space）的外部 Agent、客户自有 Agent 与实施人员。目标：让外部 Agent 不依赖仓库上下文，也能看懂平台能力、按正确顺序调用工具、并在 3D 空间包导入后接管实体绑定、对象位置与场景联动。

## 1. 接入方式（MCP）

- 端点：`POST /admin-api/saas/agent/mcp`（JSON-RPC 2.0，无会话）
- 请求头：`X-Api-Key: sk-...`、`tenant-id: 1`、`MCP-Protocol-Version`（可省略，服务端自动协商；支持列表以 `server/discover` 返回的 `supportedVersions` 为准，旧客户端可先 `initialize`）
- 第一步：`tools/list` 确认当前 Key 被授权的工具（以服务端返回清单为准）；随后调用 `workspace.guide` 获取全板块流程、板块开关状态、3D 接管说明与限制
- 写操作受权限与人工确认约束；`binding.set`、`scene.activate`、`device.control` 等可能要求确认。失败时如实返回错误，不得编造成功
- 不要在日志、Issue、文档中粘贴 API Key、HA 令牌、客户手机号、图纸或空间包文件

## 2. 全板块工具与标准流程

`workspace.guide` 返回同样的结构化内容，板块关闭后对应工具自动从 `tools/list` 下架；`tools/list` 每个工具带 `module` / `moduleName` / `moduleEnabled` 字段标明所属板块。写操作（`*.create` / `*.save` / `*.update` / `reception.save` / `delivery.save` / `voucher` 等）需对应板块授权，执行前二次确认，服务端按幂等键去重并写审计；无授权一律拒绝。

| 板块 | 工具 | 推荐流程与边界 |
|---|---|---|
| 客户管理 `customer` | `customer.query`、`customer.create`、`customer.update`、`customer.reception.query`、`customer.reception.create`、`customer.reception.update`、`customer.requirement.save`、`customer.requirement.planDraft`、`customer.journey.query`、`customer.campaign.create`、`customer.context.query`、`customer.qa.archive`、`customer.qa.list` | 先查重（姓名 + 电话）→ 建档（必须带所属门店 `deptId`）→ 更新只传变化字段；接待登记（`customerId` 可空，填 `mobile` 时自动匹配同门店已有客户；可带 `projectId`）→ 需求确认单（草稿/已确认/作废）→ 已确认需求可用 `customer.requirement.planDraft` 幂等生成/复用方案草稿（推进接待为已转方案，草稿被删后 `force=true` 重建，不自动分享或冻结报价）→ 客户旅程时间线（含问答归档 `qa` 节点）；专业问答：`customer.context.query`（客户 360：档案手机号脱敏 + 项目 + 接待含语音转写正文/校对稿/摘要 + 需求 + 历史问答归档）→ 按需 `kb.search` → 回答后用 `customer.qa.archive` 归档到客户/项目（source 固定 mcp，返回 archiveId）→ `customer.qa.list` 查历史问答；`customer.reception.query` 可加 `includeTranscripts=true` 附带转写列表；不返回备注自由文本，跨门店客户拒绝 |
| 产品库 `product` | `product.query`、`product.create`、`product.model.list`、`product.model.ingest` | 配单前用 `product.query` 拿 `productId`（关键词支持名称 / 型号 / 条码 / 拼音全拼与首字母；返回含系列、规格数、套餐明细与合计价）；新商品用 `product.create`；模型列表 / 导入本机 GLB（base64 ≤2MB，包围盒偏差 >5% 拒绝） |
| 方案报价 `plan` | `plan.floorplan.query`、`plan.floorplan.style`、`plan.preview`、`plan.create`、`plan.cost.query`、`plan.design.schema`、`plan.design.validate`、`plan.design.apply`、`plan.design.inspect`、`plan.design.verify`、`plan.design.share`、`plan.share.receipt.list`、`plan.share.receipt.stats` | 扁平配单：`product.query` → `plan.preview` → `plan.create`（确认）→ `plan.cost.query`；整套设计：`plan.design.schema` → `validate` → `apply`（确认）→ `inspect` / `verify`；客户确认：`plan.design.share` → 回执列表 / 确认率统计。已确认接待需求单可通过 `customer.requirement.planDraft` 生成草稿方案，再进入方案设计器人工完善。坐标是原图像素，真实尺寸为米 |
| 电子合同 `contract` | `contract.query` | 查询合同头信息；起草、用印、签署在管理端完成 |
| 项目管理 `project` | `project.query`、`project.create`、`project.delivery.save` | 查项目/房间资料；`project.create` 新建项目并自动铺施工任务矩阵；`project.delivery.save` 保存水电交底 / 调试 / 验收 / 交付资料清单；派工、巡检、验收在管理端完成 |
| 采购管理 `purchase` | `purchase.order.query` | 查采购单头信息；不返回明细与采购价，避免把采购价当售价；下单/到货在管理端完成 |
| 库存管理 `stock` | `stock.query` | 按仓库/产品/批次/预警查询余额与流水；出入库、调拨、盘点在管理端完成 |
| 设备管理 / 3D 空间 `iot` | `device.query`、`device.control`、`iot.instance.query`、`scene.query`、`scene.dispatch`、`package.list`、`package.get`、`binding.propose`、`binding.set`、`object.transform`、`scene.bind`、`scene.activate` | 见 §3；`device.control` / `scene.dispatch` / `scene.activate` 为高风险；虚拟 HA 实例拒绝真实控制 |
| 安装维修 `aftersale` | `aftersale.ticket.query`、`aftersale.ticket.create` | 查工单（电话中间四位脱敏）；`aftersale.ticket.create` 可为已有客户新建售后工单；处理与结算在管理端完成 |
| 财务管理 `fms` | `finance.voucher` | 登记收支需人工确认；大额阈值由策略控制；不支持删除凭证 |
| 数据统计 `stats` | `stats.overview.query` | 读取工作台同口径经营总览与 12 个月趋势；按当前账号数据范围聚合 |
| 品牌知识库 `kb` | `kb.search` | 语义检索资料片段；无资料时明确返回空，不要编造 |
| 教务管理 `edu`（可选，默认关闭） | `edu.course.query`、`scoring.result.query`、`verify.stat`、`verify.code.consume`、`game.query`、`game.draw.list`、`game.activity.create` | 查询为主；核销码消费与建活动为高风险；需在管理端开启板块并授权 |
| 通用 | `workspace.guide` | 无参数、只读，随时可调用以获取当前流程 |

## 3. 3D 空间包接管闭环（核心）

典型交付：客户提供户型图 / CAD / 现场尺寸 → 项目方加工为 Home Package 1.0 ZIP（`manifest.json` + `assets/` + `checksums.sha256`，含 `zones[].bounds` 或 `manifest.shell`）→ 客户在「设备管理 → 3D 空间」导入 → 客户 Agent 接管。

### 3.1 墙体壳层来源

视口墙体按优先级：`shell.glb` → `shell.walls` → `zones[].bounds` 自动生成 → `none`。`package.get` 的 `shell` 字段给出 `source / label / zoneWithBounds / wallCount / heightM / thicknessM / glb`；页面顶部同步显示来源与数量，并提供「墙体」开关。`source=none` 时页面与 `handoff.nextActions` 都会明确提示缺少墙体数据（`package.shell.missing`），不会伪造墙体。

- 推荐最小方案：在 `manifest.zones[]` 提供 `bounds: {x0,z0,x1,z1}`（米，`x1>x0`、`z1>z0`），平台自动生成地板、去重墙边与中文分区标签；
- 精细方案：`manifest.shell = { mode, glb, walls:[{x1,z1,x2,z2,height_m,thickness_m}], height_m, wall_thickness_m }`，详细约束见 `docs/3d-space-package.md`；
- 若壳层 GLB 加载失败，视口自动回退至分区边界墙体并在页面提示。

### 3.2 接管步骤

1. 由管理员在「设备管理 → 3D 空间」导入标准 ZIP（MCP 不提供导入/导出工具，`workspace.guide.limits` 已说明）；`package.list` 找到 `packageId`；`package.get` 读取 `package / objects / scenes / shell / handoff`；仓库内 `scripts/space-package/gen_minimal_package.py` 可生成最小可导入样例包用于联调；
2. 依据 `handoff.objects`（物理对象已绑定 / 待绑定）、`handoff.scenes`（场景绑定与动作映射）与 `handoff.nextActions` 了解进度；
3. `iot.instance.query`、`device.query` 确认目标实例与实体；
4. `binding.propose` 生成候选与差距（只读）→ 人工确认 → `binding.set` 保存（域不匹配 / 版本冲突拒绝，禁止自动确认低置信度候选）；
5. `object.transform` 调整 `anchor` / `rotY` / 缩放 → 重新 `package.get` 回读；
6. `scene.bind` 绑定本地场景或 HA 原生 `scene.*`；`scene.activate` 先 `dryRun=true` 校验，再人工确认执行；
7. 管理员在 3D 空间页导出 ZIP，平台回写 `anchors` 与重新计算的 `checksums`，可重新导入或归档。

### 3.3 缺少可读性信息时怎么补齐

- 若 `shell.source = none`：先补齐 `zones[].bounds`（较省事）或 `manifest.shell`，重新打包导入；已有包可让实施人员在源数据中补充后升级版本号重导（同 `package_id + version` 内容不一致会被幂等校验拒绝）；
- 若对象只有标记、无 GLB：检查 `objects[].asset_ref` 与 `assets/` 是否对应；无模型对象仍可在轻量标记模式下绑定与激活场景；
- 若场景映射不足：查看 `handoff.scenes.mappedActions` 与 `scenes[].unmapped`，补齐对象绑定后重新 `package.get`；
- 若以上都无法由客户侧完成：联系项目维护方按图纸定制标准 3D 空间包（见 §5）。

### 3.4 全链路：门店语音采集 → 客户/项目 → 专业问答 → 归档溯源

1. **采集**：门店手机打开管理端同源静态页 `/capture/`（登录 → 选接待或填「客户姓名 + 手机号」快捷新建 → 录音或选音频文件 → 上传转写）；页面非 HTTPS（非 localhost）时浏览器禁用麦克风，页面会提示改用「选择音频文件」，正式环境请走 HTTPS。
2. **转写**：`POST /admin-api/saas/customer/reception/transcribe/upload`（multipart：`receptionId`、`file` ≤20MB、可选 `audioName`/`summary`）→ 服务端在内存中转发给 OpenAI 兼容 ASR（`POST {baseUrl}/audio/transcriptions`），音频不落盘；成功写 `crm_reception_transcript`（status 0 待校对），失败写 status 2 + `errorMsg` 不抛 500。管理端接待工作台同样支持「上传音频文件」与原有 URL 转写；`PUT /saas/customer/reception/transcript/update` 校对。
3. **匹配与关联**：接待新建时 `customerId` 为空且 `mobile` 命中本门店客户档案会自动回填 `customerId`；可带 `projectId` 关联项目（与客户不一致会被拒绝），接待列表/详情支持按项目筛选并展示项目名。
4. **问答桥接**：外部 Agent 用 MCP 工具 `customer.context.query` 按 `customerId`/`mobile`/`name` 取客户 360（含语音转写全文/校对稿/摘要、需求确认单、项目、历史问答归档）→ `kb.search` 查品牌资料/标准 → 形成专业回答 → `customer.qa.archive` 归档。
5. **归档溯源**：问答统一落 `crm_qa_archive`（客户 / 项目 / 接待 / 来源 chat·mcp·manual / 问题 / 回答 / 引用 `refs` jsonb / 门店 `dept_id`）；站内 AI 助手对话可在请求体带 `customerId`/`projectId`，自动注入客户上下文并把每轮问答归档（source=chat），会话同时打上客户/项目标签；管理端 `GET/POST/DELETE /admin-api/saas/customer/qa-archive/*`、客户旅程 `qa` 节点、会话列表 `customerId`/`projectId` 筛选均可长期查看与追溯。

### 3.5 接待需求确认单 → 方案草稿

已确认（`confirmStatus=1`）的接待需求确认单可通过管理端接待工作台「生成方案草稿」或 MCP 工具 `customer.requirement.planDraft` 生成方案草稿：草稿建在 `plan_main`（`status=1`，带 `customerId`），名称使用「客户名 / 项目 + 需求确认方案草稿」，说明只拼接需求单中的风格偏好、智能重点、痛点、必备项、排除项、预算、时间计划等已有信息；房间仅按需求单 `rooms` 或户型文本可解析项创建占位房间，不编造产品明细、不自动分享、不冻结报价。同一需求重复调用复用已有 `plan_id`；草稿被人工删除时默认返回 `1100003014`，传 `force=true` 才重建并回写 `plan_id`。

## 4. 约定与通用约束

- **接口文档暴露保护**：生产环境关闭接口文档后，`/doc.html`、`/swagger-ui/**`、`/v3/api-docs/**`、`/swagger-resources/**`、`/webjars/**`、`/druid/**`、`/actuator/**` 在应用层直接 404（不依赖 nginx），本地开发文档开启时不受影响；
- **只读优先**：先查后写；写前说明影响并等待确认；写后回读验证；
- **诚实失败**：业务失败统一返回错误码 / `isError=true`，不得把失败描述为成功；虚拟实例不伪造控制成功；
- **最小权限**：仅授权需要的工具；`tools/list` 返回的清单是当前可用工具的依据，工具权限 = Key 授权 ∩ 板块开启；
- **隐私与脱敏**：不输出 API Key、HA 令牌、内网地址、服务器路径、堆栈、客户手机号与图纸；
- **单位与坐标**：3D 空间包默认 Y 向上、单位米（`coordinate_system = three.js-y-up`）；平面设计稿坐标为原图像素；
- **版本**：本文件对应 v1.2.7（在 v1.2.6 `DESIGN.md` 与 `tokens.css` 设计契约基础上，完成审查遗留 5 项：`.vue` 裸 hex 清零与 401 项 palette 同源、`/fms` ≤1024px 筛选行账套选择器与 44px 顶栏、≥2560 内容 2080px 居中、展示页强调色统一 `#2157ac`、`TableEmptyState` / `NetworkStatusBar` / `RouteErrorBoundary` / `uiFeedback` 五态全覆盖并输出 156 路由矩阵；无新表、无新迁移、无新增依赖，MCP 工具 61 个、全库 244 张表）。

## 5. 开源边界与定制 3D 空间服务

- **开放**：平台代码、Home Package 1.0 格式、导入校验、3D 视口渲染、绑定/变换/场景联动、导入导出、MCP 工具与文档；
- **不开放**：自研 3D 模型库、全屋样板间、客户图纸与客户空间包、品牌素材与生产数据。这些资产保持私有，不进公开仓库、不作为 Release 附件；
- 公开仓库仅保留少量 CC0 许可的办公家具占位模型（供方案演示页按需加载），不包含自研家居模型库；
- **需要完整 3D 空间**：客户可自带 GLB；也可以联系项目维护方按图纸定制 3D 空间包（分区边界、墙体壳层、对象模型、场景与交接文档）。交付后导入本开源系统，由客户自己的 Agent 接管绑定与校准。请通过项目仓库公开 Issue 或维护方公开渠道沟通，不要公开发送敏感图纸。

## 6. 参考文档

- [`DESIGN.md`](DESIGN.md)：唯一 Web 界面设计契约（Token 单一来源 `frontend/admin/src/styles/tokens.css` + 历史颜色 `palette.ts`、组件状态、响应式断点、五态、WCAG 2.2 AA、验收与例外）；任何前端页面 / 样式改动前先读，改动后跑 `python3 scripts/check-ui-design.py`
- [`docs/3d-space-package.md`](docs/3d-space-package.md)：包结构、`shell` 扩展 schema、导入校验、`handoff` 字段与定制说明
- [`docs/agent-mcp.md`](docs/agent-mcp.md)：MCP 协议、鉴权、工具目录（61 个）、错误码、客户端配置
- [`docs/deployment.md`](docs/deployment.md)、[`docs/modules.md`](docs/modules.md)：部署与板块边界
- [`docs/runtime-log-disk-audit.md`](docs/runtime-log-disk-audit.md)：运行态、内存、日志与磁盘写入审计及生产日志 / 内存上限加固记录
- 本地演示：按 `deploy/local/README.md` 启动后访问 `http://127.0.0.1:28081/`（演示账号见文档），导入自己的标准空间包 ZIP 后进入「设备管理 → 3D 空间」。

## 7. 管理后台体验与数据权限（v1.1.2 基线）

- **设计契约（v1.2.7）**：UI 以根目录 [`DESIGN.md`](DESIGN.md) v1.1 为唯一契约；语义 token 只从 `frontend/admin/src/styles/tokens.css` 引用，`.vue` 禁止任何裸 hex（历史颜色统一走 `--color-palette-<key>` / `PALETTE['<key>']`，`palette.ts` 与 `tokens.css` 同源并由门禁校验）；`/fms` ≤1024px 账套选择器在页面筛选行渲染（`variant="filter"`）、顶栏操作项 44×44；1920 及以下内容 fluid 全宽、≥2560 最大 2080px 居中；表格空插槽统一 `<TableEmptyState>`，全局 `NetworkStatusBar` + `RouteErrorBoundary` + `uiFeedback` 承载错误 / 无权限 / 离线 / 超时并保留已加载内容；`scripts/check-ui-design.py` 已扩展覆盖 palette 同源、零裸 hex、全部 `el-table` 五态、FMS 响应式、2080 最大宽、五态矩阵与展示页主色；五态路由矩阵见 [`docs/ui-audit/v1.2.7-five-state-matrix.md`](docs/ui-audit/v1.2.7-five-state-matrix.md)。
- **v1.1.2 数据范围加固**：空部门（`dept_id IS NULL`）非超管一律拒绝（`assertSameDept(null)` 抛业务错误，搜索空部门仅超管可见）；`resolveScopeDeptId` 未挂部门非超管固定收束 `0L`；SELF 按归属人列收窄、无归属人列安全空集；未挂部门账号查询收束 `dept 0`、写入拒绝、工作台顶层 `StatsWorkbenchRespVO.warning` 提示且不下发全租户计数；部门树 `/tree`、`/overview`、`/get`、`/users`、`/descendant-ids` 按 `visibleDeptIds()` 手动裁剪并绕开框架部门规则二次过滤；成员负荷 / 任务明细按项目部门 + 成员部门双重收束。逐域矩阵与残余低风险见 [`docs/data-scope-audit.md`](docs/data-scope-audit.md)，空部门回填脚本 `scripts/backfill-empty-dept.sql`。
- **四组导航**：主导航按「经营增长 / 履约交付 / 资产与知识 / 组织与系统」分组，无可见菜单的组自动隐藏；组折叠状态存 `localStorage`，侧栏整体折叠状态持久化（移动端抽屉不写缓存）。
- **全局搜索 `⌘/Ctrl+K`**：顶栏入口与快捷键打开命令面板，页面结果来自当前账号可见路由，实体结果调用只读 `GET /admin-api/saas/search/global?keyword=&limit=`；按权限码（`saas:customer:query` / `saas:project:query` / `saas:product:query`）与部门数据范围过滤，手机号脱敏，ID 一律字符串；无权限类型不查询不返回。任务搜索经归属项目过滤；客户 / 项目名称只回填当前账号可见部门的数据。
- **最近访问**：空关键词显示最近访问；`localStorage` 键 `symi.global-search.recent`，每项仅 `{ type, title, route }`，上限 5 条、按路由去重、按时间倒序、可清空；不存副标题或手机号；失效路由 / 404 兜底路由 / 当前账号不可达页面自动过滤；与搜索结果共用 ↑↓ / Enter / Esc / Tab 键盘。
- **经营工作台**：当前项目主卡（无在建项目显示空态，不伪造）、紧凑 KPI、近 30 天趋势与近 90 天品类占比（点击图表或日期 / 品类按钮下钻真实明细）、待办与告警跳转带筛选 query、成员负荷面板与任务明细抽屉；新增只读接口均要求 `saas:stats:query`。工作台所有统计、月历事件、成员负荷 / 任务与待办均按当前账号部门子树收束；无 `saas:finance:voucher:query` 时趋势抽屉仅展示当日营收 / 回款汇总并提示，不请求凭证明细；无 `saas:agent:chat:query` 时不拉取会话历史与日历对话角标；下钻 / 成员负荷 / 告警抽屉统一 `append-to-body` 挂载到视口层。
- **项目管理**：列表默认卡片总览（可切表格并记忆）、`?overview=<id>` 打开总览抽屉（`?tab=timeline` 直达时间轴）、`?matrix=<id>` 打开施工矩阵、`?id=<id>` 打开编辑；看板拖拽失败自动回滚；时间轴只使用真实起止日期，缺日期归入未排期；`coverUrl` 为空时使用程序化品牌线稿，不引用外部图片。项目详情 / 任务矩阵 / 总览 / 更新 / 状态 / 删除 / 批量删除 / 任务状态均校验部门子树，跨门店返回业务码 `1100005012`（`PROJECT_DEPT_FORBIDDEN`）；「我的任务」只返回可见项目任务。
- **数据范围口径**：`DeptScopeUtils.resolveRawDeptScope` 将 `data_scope` 解析为部门集合——全部数据且无筛选时不收窄，其余按本部门及下级；未挂部门时退化到 `dept 0` 子树，避免空 `IN ()` 或误放开租户。`DeptTreeServiceImpl.getDescendantIds` 显式跳过框架部门数据权限过滤，保证非超管也能拿到完整下级部门。工作台 / 月历 / 全局搜索 / 项目查询与写入统一使用该范围。
- **移动端**：390 宽度工作台 KPI 两列、项目卡片单列、搜索面板全屏、抽屉 / 弹窗宽度 `min(设计宽度, calc(100vw - 16px))`；768 项目卡片两列；看板 / 时间轴 / 施工矩阵在容器内横向滚动，不撑破页面；任务状态菜单 `command` 传参正确，支持键盘与触屏移动；看板列拖放区域填满列高。
- **可访问性**：搜索面板支持键盘选择 / Esc 关闭 / 焦点圈闭与 ARIA；`prefers-reduced-motion` 降动效；空态 / 加载 / 错误 / 禁用态均提供可读反馈。

