# Agent 与 MCP 接入

本项目的 Agent 能力有两层：面向站内助手与大模型配置的「Agent 授权」，以及面向外部客户端的 **MCP 服务端**。两者共用同一套 API Key、工具目录、权限与审计，不存在第二套授权体系。

- 管理端页面：`Agent 授权 → API Key`（MCP 接入卡片、工具授权、板块归属）
- MCP 端点：`POST /admin-api/saas/agent/mcp`（JSON-RPC 2.0，无会话）
- 传统网关：`POST /admin-api/saas/agent/gateway/invoke`（保留兼容，同一套门禁）
- 代码入口：`AgentMcpController` → `AgentMcpService` → `AgentGatewayService.executeWithKey`

## 1. 协议版本

MCP 规范以 `YYYY-MM-DD` 形式的字符串标识协议修订版本（属于规范版本号，不是日期或构建时间）。较新的无状态协议不再有 `initialize` 握手与会话，每个请求自带协议版本。本项目采用 **dual-era** 实现，同一个端点同时服务两代客户端：

| 客户端 | 协议版本 | 握手方式 |
|---|---|---|
| 新客户端 | 最新无状态协议（具体版本标识以 `server/discover` 返回的 `supportedVersions` 为准） | 直接调用 `server/discover` / `tools/list` / `tools/call`；版本放在请求体 `params._meta["io.modelcontextprotocol/protocolVersion"]` 与 HTTP 头 `MCP-Protocol-Version` |
| 旧客户端 | 旧版协议族（`initialize` 握手那一代） | 先 `initialize`，再 `notifications/initialized`；服务端无会话，后续请求仍按请求头判定 |

> 文档与页面不写死具体版本标识，避免被误读为日期或过期信息；需要确认时调用 `server/discover` 查看 `supportedVersions`，或省略版本头由服务端按默认版本协商。

约定：

- 请求体版本与 `MCP-Protocol-Version` 头都存在且不一致 → `400` + `-32600`，`data.reason = "HeaderMismatch"`。
- 请求未带版本时按旧版协议族默认版本处理；`initialize` 未声明版本时返回旧版默认版本，避免旧客户端拒绝现代版本标识。
- 不支持的版本 → `400` + `-32022`，`data.supported` 返回支持的版本列表。
- 通知（无 `id`，如 `notifications/initialized`）→ `202 Accepted`，空响应体。

## 2. 鉴权与租户

| 项 | 说明 |
|---|---|
| API Key | `X-Api-Key: sk-...` 或 `Authorization: Bearer sk-...` |
| 租户 | `tenant-id: 1`（与其它 `/admin-api` 接口一致） |
| 权限 | Key 上授权的工具集合；未授权工具不出现在 `tools/list`，直接调用返回 `isError=true` |
| 审计 | 每次调用写 `agent_audit`，包含 Key、工具、耗时、结果码、IP |
| 限流 | 沿用 Key 的分钟级限流；MCP 与网关共用计数，避免绕过 |

API Key 只在创建时明文展示一次，数据库存哈希。页面上的 MCP 配置示例使用 `sk-` 占位，请替换为自己的 Key。

## 3. RPC 方法

| 方法 | 作用 | 说明 |
|---|---|---|
| `server/discover` | 能力发现 | 返回 `supportedVersions`、`capabilities`、`serverInfo`、`instructions`、`ttlMs`、`cacheScope` |
| `initialize` | 旧版握手 | 返回 `protocolVersion`、`capabilities`、`serverInfo`；不创建会话 |
| `ping` | 健康检查 | 返回空对象 |
| `tools/list` | 工具发现 | 仅返回「Key 已授权 ∩ 板块启用 ∩ 有执行器」的工具；`ttlMs=30000`、`cacheScope=private` |
| `tools/call` | 调用工具 | 参数 `{name, arguments}`；业务失败以 `isError=true` 返回，不抛 5xx |
| `notifications/*` | 通知 | `202` 空体 |

`workspace.guide` 返回的每个板块 `tools` 列表直接取自工具目录（`AgentKeyService.getToolCatalog()`），与 `tools/list` 同源，不再维护第二份手写清单；板块开关状态（`enabled`）按 `ModuleRegistry` 与租户禁用集计算。

`tools/list` 的每个工具包含 `name`、`title`、`description`、`inputSchema`、`annotations`，以及本项目扩展字段 `module` / `moduleName` / `moduleEnabled`（便于客户端按板块展示）。

## 4. 工具目录（61 个）

工具按板块归属，板块关闭后自动下架。下表与 `ModuleRegistry` 的 `agentToolPrefixes` 一致。

| 板块 | 工具 |
|---|---|
| 客户管理 `customer` | `customer.query`、`customer.create`、`customer.update`、`customer.reception.query`、`customer.reception.create`、`customer.reception.update`、`customer.requirement.save`、`customer.requirement.planDraft`、`customer.journey.query`、`customer.campaign.create`、`customer.context.query`、`customer.qa.archive`、`customer.qa.list` |
| 产品库 `product` | `product.query`、`product.create`、`product.model.list`、`product.model.ingest` |
| 方案报价 `plan` | `plan.floorplan.query`、`plan.floorplan.style`、`plan.preview`、`plan.create`、`plan.cost.query`、`plan.design.schema`、`plan.design.validate`、`plan.design.apply`、`plan.design.inspect`、`plan.design.verify`、`plan.design.share`、`plan.share.receipt.list`、`plan.share.receipt.stats` |
| 电子合同 `contract` | `contract.query` |
| 项目管理 `project` | `project.query`、`project.create`、`project.delivery.save` |
| 采购管理 `purchase` | `purchase.order.query` |
| 库存管理 `stock` | `stock.query` |
| 设备管理 `iot` | `device.query`、`device.control`、`iot.instance.query`、`scene.query`、`scene.dispatch`、`package.list`、`package.get`、`binding.propose`、`binding.set`、`object.transform`、`scene.bind`、`scene.activate` |
| 安装维修 `aftersale` | `aftersale.ticket.query`、`aftersale.ticket.create` |
| 财务管理 `fms` | `finance.voucher` |
| 数据统计 `stats` | `stats.overview.query` |
| 品牌知识库 `kb` | `kb.search` |
| 教务管理 `edu`（可选，默认关闭） | `edu.course.query`、`scoring.result.query`、`verify.stat`、`verify.code.consume`、`game.query`、`game.draw.list`、`game.activity.create` |
| 通用（无板块归属，始终可用） | `workspace.guide` |

智能接待闭环：`customer.reception.query` 查接待与需求状态（`includeTranscripts=true` 附带语音转写列表；支持按 `projectId` 筛选）→ `customer.reception.create` / `customer.reception.update` 登记与更新跟进（`customerId` 可空，填 `mobile` 自动匹配同门店已有客户；可带 `projectId`）→ `customer.requirement.save` 保存草稿或确认需求（`confirmStatus=1` 自动补确认人与时间）→ 已确认需求可用 `customer.requirement.planDraft` 幂等生成或复用方案草稿（仅 `confirmStatus=1`，推进接待为已转方案，草稿被删除时传 `force=true` 重建，不自动分享、不冻结报价）→ `customer.journey.query` 按客户编号聚合接待、需求、方案、合同、项目、售后、设备与问答归档（`qa`）统一时间线。转写与校对在管理端接待工作台完成，或由门店手机采集页 `/capture/` 直接上传音频（`POST /admin-api/saas/customer/reception/transcribe/upload`，multipart，音频仅内存转发不落盘）；接待转写走 OpenAI 兼容 ASR 协议（`POST {baseUrl}/audio/transcriptions`）；本地离线可用自有的 `digital-human-corpus`（≥ 0.0.27，已提供 `/v1/audio/transcriptions` 与 `/v1/health` 兼容端点，配置见 `docs/deployment.md` 的「本地离线 ASR」小节），ASR 未配置或失败时返回可手工录入的降级记录，不阻塞接待流程。

### 4.3 1.1.8 新增需求确认单转方案草稿工具

| 工具 | 风险 | 说明 |
|---|---|---|
| `customer.requirement.planDraft` | medium（免二次确认） | 将已确认的接待需求确认单（`confirmStatus=1`）幂等生成或复用为 `plan_main` 草稿；`requirementId` 必填，`force=false` 默认。返回 `planId`、`planNo`、`planName`、`reused`、`planStatus`、`requirementId`、`receptionId`、`customerId`、`receptionStatus`、`receptionStatusLabel` 与 `designerUrl`（`/plan/designer?id=<planId>`）。站内助手映射同时要求 `saas:customer:update` 与 `saas:plan:create`；草稿只写需求单已有信息与可解析占位房间，不编造产品明细、不自动分享或冻结报价；草稿已删除时返回错误码 `1100003014`，传 `force=true` 才重建并回写 `plan_id` |

管理端等价接口：`POST /admin-api/saas/customer/requirement/{id}/plan-draft`（权限 `saas:customer:update` + `saas:plan:create`；请求体可省略或 `{"force": false}`）。

### 4.2 1.0.25 新增客户问答闭环工具

| 工具 | 风险 | 说明 |
|---|---|---|
| `customer.context.query` | low | 按 `customerId` / `mobile` / `name` 返回客户 360：客户档案（手机号脱敏）、关联项目、接待登记（含每条转写的原文/校对稿/摘要）、需求确认单、最近问答归档；`found=false` 表示未命中，不报错 |
| `customer.qa.archive` | medium | 归档一次问答到客户或项目（`question`、`answer` 必填；客户用 `customerId`/`mobile`/`name`，或仅 `projectId` 由项目反推客户；`refs` 可传 JSON 数组）；`source` 固定为 `mcp`，返回 `archiveId`；写前按机器人账号数据范围校验门店 |
| `customer.qa.list` | low | 按客户/项目/接待/来源（`chat`/`mcp`/`manual`）/关键词分页查询已归档问答，返回问题、回答、引用与时间，可按项目追溯 |

推荐外部 Agent 问答流程：`customer.reception.query(keyword=手机号)` 或 `customer.context.query(mobile=...)` → `kb.search` 查品牌资料/标准 → 生成专业回答 → `customer.qa.archive` 落到该客户/项目 → 需要回看时 `customer.qa.list` 或 `customer.journey.query`。

写操作（创建客户、设计落库、设备控制、凭证、核销等）仍受原有权限与确认策略约束：`saas.agent.finance.confirm-amount-threshold` 控制大额确认，`agent_policy.max_batch_size` 控制批量条数。

### 4.1 1.0.23 新增写入工具

| 工具 | 风险 | 说明 |
|---|---|---|
| `product.create` | medium | 新建产品，返回 productId；条码重复或价格区间非法拒绝 |
| `project.create` | medium | 新建项目并生成施工任务矩阵，返回 projectId |
| `project.delivery.save` | medium | 新建/更新交付清单，新建自动带阶段默认检查项 |
| `customer.campaign.create` | medium | 新建获客活动，返回 campaignId |
| `aftersale.ticket.create` | medium | 为已有客户新建售后工单，返回 ticketId |

`kb.search` 返回 `retrievalMode`（vector / hybrid / keyword）与每条命中的 `docId`、`chunkIndex`、`citation`、`source`，引用时携带 citation。


## 5. 板块门禁

「板块管理」关闭一个板块后，三处同时生效：

1. 左侧菜单隐藏、前端路由过滤、直达 404；
2. 该板块 `/admin-api` 接口返回 404（`ModuleSwitchFilter`）；
3. MCP `tools/list` 不再返回该板块工具；已发出的 `tools/call` 返回 `isError=true`，文案提示板块已关闭。

传统网关同样返回业务错误码 `1100020408`（`AGENT_GATEWAY_MODULE_DISABLED`），审计结果码 `216`（`RESULT_MODULE_DISABLED`）。核心板块（系统管理、基础设施、组织架构、平台设置）不可关闭。

## 6. 错误码

| HTTP | JSON-RPC code | 场景 |
|---|---|---|
| 401 | `-32001` | 缺少 / 无效 API Key |
| 400 | `-32700` | JSON 解析失败 |
| 400 | `-32600` | 请求结构非法、版本头不一致 |
| 404 | `-32601` | 未知方法 |
| 400 | `-32022` | 协议版本不支持 |
| 500 | `-32603` | 服务端内部错误 |

`tools/call` 的业务异常不改变 HTTP 状态，统一放在 `result.isError=true` 与 `result.content[0].text` 中，便于客户端把错误回灌给模型。

## 7. 客户端配置示例

```json
{
  "mcpServers": {
    "open-smart-space": {
      "url": "http://127.0.0.1:28081/admin-api/saas/agent/mcp",
      "headers": {
        "X-Api-Key": "sk-你的Key",
        "tenant-id": "1"
      }
    }
  }
}
```

> 版本头可省略（服务端自动协商）；客户端若主动声明版本，请从 `server/discover` 的 `supportedVersions` 中取值填入 `MCP-Protocol-Version` 与请求体 `params._meta["io.modelcontextprotocol/protocolVersion"]`。

命令行验证：

```bash
curl -s http://127.0.0.1:28081/admin-api/saas/agent/mcp \
  -H 'Content-Type: application/json' \
  -H 'tenant-id: 1' \
  -H 'X-Api-Key: sk-你的Key' \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/list","params":{}}'
```

## 8. 配置

```yaml
saas:
  agent:
    mcp:
      server-name: open-smart-space
      server-version: 1.2.5
```

`server-name` / `server-version` 只影响 `server/discover` 与 `initialize` 返回的 `serverInfo`，修改后重启生效；协议版本能力由代码固定，不能用配置伪造。键位于 `saas.agent.mcp.*`（与 `saas.agent.chat.*`、`saas.agent.finance.*` 同级）；1.0.5 代码里误读成 `saas.mcp.*`，一直在用默认值，1.0.6 已修正。

## 9. 验证基线

`v1.0.5` 的本地 E2E 覆盖 22 项：旧版 `initialize` 版本回退、`server/discover` 双版本、`tools/list` 授权过滤、`tools/call` 成功与未授权、板块关闭后下架与拒绝、恢复后回归、401 / -32700 / -32601 / -32022 / HeaderMismatch、通知 202。脚本位于 `scripts/` 之外的临时验证环境，仓库不保存带真实 Key 的脚本；复现时用自己创建的 Key 替换占位。

## 10. 工具授权总览（1.0.6）

`GET /admin-api/saas/agent/tool/access-overview`（权限 `saas:agent:tool:query`）是只读聚合接口，用于核对「某个工具到底谁能用」，不修改任何授权：

| 字段 | 含义 |
| --- | --- |
| `tools[].module` / `moduleName` / `moduleEnabled` | 工具所属板块与当前租户开关；关闭时无论哪层授权都不暴露 |
| `tools[].riskLevel` / `needConfirm` | 工具风险等级（low / medium / high）与是否需要二次确认 |
| `tools[].chatExposed` / `chatDefault` / `chatConfigNames` | 站内助手是否放行（启用中的大模型配置里任一白名单包含它且板块开启）；`chatDefault` 表示白名单为空时的最小集默认放行（低风险且不需确认）；`chatConfigNames` 为放行它的配置名称 |
| `tools[].keyGrantCount` / `keyNames` | 启用中的 API Key 里显式勾选该工具的数量与 Key 名称（MCP 与 `/gateway/invoke` 共用这套授权） |
| `keyCount` / `enabledKeyCount` / `enabledLlmCount` | 汇总计数 |

授权仍分别在各处修改：站内助手白名单在「Agent 授权 → 大模型配置」，API Key 授权在每把 Key 的「工具与策略」。前端入口：`Agent 授权 → API Key → 授权总览`（`AccessOverviewDialog.vue`）。

## 11. 分享页回执与方案确认率（1.0.10）

分享页底部新增客户回执条（`确认方案 / 有疑问 / 想调整方案 / 预约沟通`），客户免登录提交后落到 `plan_share_receipt`，管理端「分享给客户」弹窗可看回执列表、逐条标记处理，并展示**方案确认率**。

| 工具 | 风险 | 说明 |
| --- | --- | --- |
| `plan.share.receipt.list` | low（免确认） | 查回执：`planId`（可选，按当前账号数据范围过滤，不传看全店）、`status`（0 待处理 / 1 已处理）、`receiptType`（1 确认方案 / 2 有疑问 / 3 想调整方案 / 4 预约沟通）、`limit`（默认 20、上限 50）；输出 `total` + `list`，联系电话中间脱敏（`138****1234`）、留言截断 200 字 |
| `plan.share.receipt.stats` | low（免确认） | 方案确认率 = 已确认方案数 ÷ 已分享方案数 × 100%（1 位小数，口径 C3），另返回 `planTotal / sharedPlanTotal / confirmedPlanTotal / shareTotal / confirmedShareTotal / viewTotal / receiptTotal / pendingReceiptTotal / byType`（四种类型恒输出） |

站内助手权限映射：两条工具均要求 `saas:plan:query`。回执写入口是客户分享页公开接口 `POST /admin-api/saas/plan/share/public/{token}/receipt`（无需 API Key，靠分享 token + 每 IP 每分钟 10 次限流），不暴露为 MCP 工具，避免模型替客户「代确认」。

管理端接口（登录态）：

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/saas/plan/share/receipt/list?planId=` | `saas:plan:query` | 某方案下全部回执（新的在前），带部门数据范围校验 |
| PUT | `/saas/plan/share/receipt/handle` | `saas:plan:update` | `{id, handleRemark}` 标记已处理并写处理人 / 时间 |
| GET | `/saas/plan/share/receipt/stats?planId=` | `saas:plan:query` | 方案确认率与统计；不传 `planId` 按当前账号数据范围汇总全店 |

回执公开错误码（`PlanDesignerErrorCode`，`11100105xx`）：`509` 类型非法、`510` 留言超 500 字、`511` 联系电话格式不对、`512` 提交过于频繁、`513` 回执不存在。分享链接本身的 `SHARE_TOKEN_EMPTY / SHARE_NOT_EXISTS / SHARE_REVOKED / SHARE_EXPIRED` 原样复用。

## 12. 3D 空间包工具（1.0.14）

v1.0.14 在设备管理 `iot` 板块下新增 7 个与 3D 空间包配套的工具（目录总数 39 → 46）。管理端对应页面：`IoT → 3D空间`（路由 `space3d`）。工具入参中的 `packageId` 为空间包 DB 主键（`package.list` 返回的 `id`，同时返回 `packageKey`）；跨租户访问由既有租户上下文过滤，不可见返回不存在 / 无权限。

| 工具 | 风险 | 二次确认 | 权限 | 说明 |
| --- | --- | --- | --- | --- |
| `package.list` | low | 否 | `saas:iot:device:query` | 列出已导入的 3D 空间包（标识 / 版本 / 标题 / 对象 / 场景 / 模型统计 / 导入时间），只读 |
| `package.get` | low | 否 | `saas:iot:device:query` | 按包读 manifest、统计、绑定概要，以及 `shell`（墙体/壳层来源）与 `handoff`（Agent 接管进度、下一步、工具清单）；不返回包二进制与令牌 / 内网地址，只读 |
| `binding.propose` | low | 否 | `saas:iot:device:query` | 为包内对象生成候选设备与差距说明（域不匹配 / 多实体 / 名称不一致），只读，不落绑定 |
| `binding.set` | medium | 是 | `saas:iot:device:control` | 把包内对象绑定到候选设备；域不匹配或乐观锁版本冲突直接拒绝；设备为空 / `unbind=true` 表示解绑；绑定关系可后续解绑 |
| `object.transform` | medium | 否 | `saas:iot:device:control` | 保存对象位姿 / 旋转 / 缩放覆盖；未覆盖项回退 manifest 默认值（anchor 0、rot 0、scale 1）；乐观锁 `expectedRevision` 不符返回冲突 |
| `scene.bind` | medium | 否 | `saas:iot:scene:dispatch` | 把包内场景绑定到本地场景或 HA 原生场景实体；`sceneId` 与 `nativeEntityId` 均空 / 空串表示解绑 |
| `scene.activate` | high | 是 | `saas:iot:scene:dispatch` | 执行绑定的本地场景或原生场景；虚拟实例拒绝执行；未绑定对象计入 unmapped，动作不合法或无可执行动作时报错；`dryRun=true` 仅解析校验不下发 |

写操作（`binding.set` / `object.transform` / `scene.bind` / `scene.activate`）复用既有审计与批量上限机制；`scene.activate` 为高风险工具，需二次确认。工具语义与管理端 `3D空间` 页面的导入 / 绑定 / 变换 / 场景面板一致，错误消息为中文且不暴露服务器路径与堆栈。

## 13. Agent 全板块指南与 3D 接管闭环（1.0.15）

v1.0.15 新增通用只读工具 `workspace.guide`（无参数、无板块归属、无需二次确认；工具目录 46 → 47）。外部 Agent 通过 MCP 接入后看不到仓库文档，建议第一件事调用它：

- 返回平台用途、MCP 端点与请求头、`tools/list` 发现约定；
- 按板块列出工具与推荐流程（客户、产品、方案、合同、项目、采购、库存、设备/3D、售后、财务、统计、知识库、教务），并标注每个板块当前是否启用；
- 给出 3D 空间包接管流程、墙体/壳层来源规则、`handoff` 字段说明；
- 说明资产边界与定制 3D 空间服务入口、写操作确认与“失败不得编造成功”等限制。

同时，`package.get` 在原有 `package` / `objects` / `scenes` 之外新增两个顶层对象：

| 字段 | 说明 |
| --- | --- |
| `shell` | `source`（`shell_glb` / `shell_walls` / `zone_bounds` / `none`）、`label`、`mode`、`zoneWithBounds`、`wallCount`（按分区边界去重后的墙段数）、`heightM`、`thicknessM`、`glb` |
| `handoff` | `ready`、`shellSource`、`objects`（`total / physical / virtual / bound / boundPhysical / boundVirtual / unboundPhysical / unboundVirtual`）、`scenes`（`total / bound / boundNative / boundLocal / unbound / totalActions / mappedActions / unmappedActions`）、`transformOverrides`、`nextActions`（含 `action` / `tool` / `reason` / `next`）、`checklist`、`mcpTools` |

`package.get` 会先返回 `shell`，再据此生成 `handoff.nextActions`：`shell.source=none` 时提示 `package.shell.missing`（先补 `zones[].bounds` 或 `manifest.shell` 后重新导入，或联系项目方定制 3D 空间）；物理对象未绑定时依次建议 `binding.propose` → `binding.set`；场景未绑定时建议 `scene.bind`；随后是 `object.transform` 与 `scene.activate`。MCP 的 `initialize` 与 `server/discover` instructions 也已同步提示先调用 `workspace.guide` 并用 `package.get` 的 `handoff` 接力。

详细包格式、墙体扩展 schema、导入校验与定制流程见 [`docs/3d-space-package.md`](3d-space-package.md)；面向外部 Agent 的全板块 playbook 与资产边界见根目录 [`AGENTS.md`](../AGENTS.md)。
