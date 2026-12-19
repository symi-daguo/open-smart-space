# Agent 与 MCP 接入

本项目的 Agent 能力有两层：面向站内助手与大模型配置的「Agent 授权」，以及面向外部客户端的 **MCP 服务端**。两者共用同一套 API Key、工具目录、权限与审计，不存在第二套授权体系。

- 管理端页面：`Agent 授权 → API Key`（MCP 接入卡片、工具授权、板块归属）
- MCP 端点：`POST /admin-api/saas/agent/mcp`（JSON-RPC 2.0，无会话）
- 传统网关：`POST /admin-api/saas/agent/gateway/invoke`（保留兼容，同一套门禁）
- 代码入口：`AgentMcpController` → `AgentMcpService` → `AgentGatewayService.executeWithKey`

## 1. 协议版本

MCP 规范在 2026-07-28 进入无状态模型：不再有 `initialize` 握手与会话，每个请求自带协议版本。本项目采用 **dual-era** 实现，同一个端点同时服务两代客户端：

| 客户端 | 协议版本 | 握手方式 |
|---|---|---|
| 新客户端 | `2026-07-28` | 直接调用 `server/discover` / `tools/list` / `tools/call`；版本放在请求体 `params._meta["io.modelcontextprotocol/protocolVersion"]` 与 HTTP 头 `MCP-Protocol-Version` |
| 旧客户端 | `2025-11-25`、`2025-06-18`、`2025-03-26`、`2024-11-05` | 先 `initialize`，再 `notifications/initialized`；服务端无会话，后续请求仍按请求头判定 |

约定：

- 请求体版本与 `MCP-Protocol-Version` 头都存在且不一致 → `400` + `-32600`，`data.reason = "HeaderMismatch"`。
- 请求未带版本时按 `2025-11-25` 处理；`initialize` 无版本时返回 `2025-11-25`，避免旧客户端拒绝现代版本号。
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

`tools/list` 的每个工具包含 `name`、`title`、`description`、`inputSchema`、`annotations`，以及本项目扩展字段 `module` / `moduleName` / `moduleEnabled`（便于客户端按板块展示）。

## 4. 工具目录（37 个）

工具按板块归属，板块关闭后自动下架。下表与 `ModuleRegistry` 的 `agentToolPrefixes` 一致。

| 板块 | 工具 |
|---|---|
| 客户管理 `customer` | `customer.query`、`customer.create`、`customer.update` |
| 产品库 `product` | `product.query`、`product.model.list`、`product.model.ingest` |
| 方案报价 `plan` | `plan.floorplan.query`、`plan.floorplan.style`、`plan.preview`、`plan.create`、`plan.cost.query`、`plan.design.schema`、`plan.design.validate`、`plan.design.apply`、`plan.design.inspect`、`plan.design.verify`、`plan.design.share` |
| 电子合同 `contract` | `contract.query` |
| 项目管理 `project` | `project.query` |
| 采购管理 `purchase` | `purchase.order.query` |
| 库存管理 `stock` | `stock.query` |
| 设备管理 `iot` | `device.query`、`device.control`、`iot.instance.query`、`scene.query`、`scene.dispatch` |
| 安装维修 `aftersale` | `aftersale.ticket.query` |
| 财务管理 `fms` | `finance.voucher` |
| 数据统计 `stats` | `stats.overview.query` |
| 品牌知识库 `kb` | `kb.search` |
| 教务管理 `edu` | `edu.course.query`、`scoring.result.query`、`verify.stat`、`verify.code.consume`、`game.query`、`game.draw.list`、`game.activity.create` |

写操作（创建客户、设计落库、设备控制、凭证、核销等）仍受原有权限与确认策略约束：`saas.agent.finance.confirm-amount-threshold` 控制大额确认，`agent_policy.max_batch_size` 控制批量条数。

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
        "tenant-id": "1",
        "MCP-Protocol-Version": "2026-07-28"
      }
    }
  }
}
```

命令行验证：

```bash
curl -s http://127.0.0.1:28081/admin-api/saas/agent/mcp \
  -H 'Content-Type: application/json' \
  -H 'tenant-id: 1' \
  -H 'X-Api-Key: sk-你的Key' \
  -H 'MCP-Protocol-Version: 2026-07-28' \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/list","params":{"_meta":{"io.modelcontextprotocol/protocolVersion":"2026-07-28"}}}'
```

## 8. 配置

```yaml
saas:
  agent:
    mcp:
      server-name: open-smart-space
      server-version: 1.0.8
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
