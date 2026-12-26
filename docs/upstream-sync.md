# 芋道上游同步

本项目基于 [ruoyi-vue-pro](https://github.com/YunaiV/ruoyi-vue-pro)（后端）与
[yudao-ui-admin-vue3](https://github.com/yudaocode/yudao-ui-admin-vue3)（前端）二次开发。
上游更新频繁，但**并不是每次更新都需要跟**：我们只构建
`system / infra / saas / fms` 四个业务模块，上游的 AI、商城、ERP、CRM、BPM、支付、
报表等模块在本项目里根本没有打包。

## 1. 当前基线

机器可读的基线在 [`upstream-baseline.json`](./upstream-baseline.json)：

| 端 | 仓库 | 基线 | 基线标签 |
| --- | --- | --- | --- |
| 后端 | `YunaiV/ruoyi-vue-pro` | `v2026.11(jdk25)` @ `3b63a50e` | `v2026.11(jdk25)` |
| 前端 | `yudaocode/yudao-ui-admin-vue3` | `v2026.11` @ `09932226` | `v2026.11` |

基线必须跟着**正式 release** 走，不要跟 `master`：主干随时在重构，跟着走会把
未经发布的半成品带进来。

## 2. 一条命令检查

```bash
python3 scripts/check-upstream.py          # 只报告
python3 scripts/check-upstream.py --strict # 保留模块有新区间提交时退出码 1（可挂 CI）
```

输出分三段：

1. 基线是不是最新正式版；
2. 上游主干领先多少提交、改了多少文件；
3. **其中落在保留模块（framework/system/infra/fms/server/dependencies）的文件清单**。

只有第 3 段非空才需要人工跟进。脚本只读，不会改任何代码。

### 定时检查 workflow

[`.github/workflows/upstream-check.yml`](../.github/workflows/upstream-check.yml) 每周一 06:00 UTC 自动运行，也可在 Actions 页面手动 `workflow_dispatch` 触发：checkout 固定到 Action commit SHA，注入 `GITHUB_TOKEN`，以**非 strict** 模式执行 `python3 scripts/check-upstream.py`，结果写入该 job 的步骤摘要（`GITHUB_STEP_SUMMARY`）。整个流程只读上游仓库与本地基线，不改代码、不提交；是否合并仍按第 3 节流程人工审阅。

## 3. 合并流程

1. 先看差异属于哪一类：
   - **规范整理 / 补单测**（`refactor(...)`、`test(...)`）：不急，攒一批再做；
   - **缺陷修复**（`fix(...)`）：优先评估，尤其是 framework 的校验边界、租户判断、安全相关；
   - **新功能**（`feat(...)`）：只挑与本项目路线图一致的，不为了「跟上上游」而加功能。
2. **按文件审阅后手工移植**，不要 `git cherry-pick` 整个提交，更不要整包覆盖：
   - `backend/sql/init/*.sql` 是本项目自己的导出，覆盖会丢掉 saas 的 150+ 张表；
   - `yudao-module-system` 里有本项目的个体授权（`system_user_grant`）、平台租户守卫等改动；
   - 前端 `permission.ts`、`routerHelper.ts`、`remaining.ts`、布局与主题都已本土化。
3. 每移植一处，至少跑：
   ```bash
   cd backend && mvn -pl yudao-server -am package -DskipTests
   cd frontend/admin && pnpm build:prod
   bash deploy/local/verify.sh
   python3 scripts/verify-schema.py
   ```
4. 合并后在本文第 5 节登记，并更新 `upstream-baseline.json` 的 `verifiedAgainstCommit`。

## 4. 本项目对上游的本土化改动（合并时重点保护）

| 区域 | 改动 | 冲突时的处理 |
| --- | --- | --- |
| `yudao-module-system` 权限 | 个体授权 `system_user_grant`、显式拒绝优先、平台租户守卫 | 保留本地实现，把上游新逻辑并入 |
| `yudao-module-system` 菜单 | 超级管理员绕过、菜单树排序修正 | 逐行比对，保留本地修正 |
| `yudao-framework` 安全/租户 | 登录态、租户上下文、数据权限的边界处理 | 上游修复优先，但要跑全量验证 |
| `yudao-server` 配置 | 端口、日志、pgvector、Agent、板块开关 | 不覆盖，只增量补充 |
| 前端 `permission.ts` | 板块开关过滤路由、动态路由生成 | 保留板块过滤逻辑 |
| 前端 `remaining.ts` | 删除了商城/会员/支付/报表死路由 | 不要把这些路由加回来 |
| 前端布局/主题 | 品牌白标、暗色适配、菜单结构 | 以本地为准 |

## 5. 同步记录

| 核验基线 | 上游状态 | 结论 |
| --- | --- | --- |
| 后端 `v2026.11(jdk25)` @ `3b63a50e` / 前端 `v2026.11` @ `09932226` | 后端 `master-jdk25` 领先 96 提交 / 300 文件，其中保留模块 72 文件；前端与 `v2026.11` 一致 | 保留模块的改动以「对齐编码规范、补单测」为主，无安全或阻断性修复。已移植 `1d94db13` 的用户昵称筛选（后端分页条件 + 前端搜索框），其余列入 backlog，按季度批量评估。 |

## 6. 已知 backlog

- `f56ca8bf` framework 校验边界与编码规范（涉及 common/validation、data-permission）。
- `e7273c99` / `61a21c5d` / `a44751cd` 代码生成与系统/基础设施转换重构。
- `ce981c81` / `ba667528` 财务管理（fms）规范整理与结账工具复用。
- `234b7282` 系统模块实体与查询规范。

这些提交单个体量都不小，且以「等价重构」为主。合并时必须逐文件比对，
不能为了减少 diff 数量而整包覆盖 —— 那会把本项目的个体授权、板块开关、
白标等改动一起冲掉。