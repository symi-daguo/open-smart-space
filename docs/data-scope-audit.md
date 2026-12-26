# 数据权限审计矩阵（v1.1.2）

> 维护者：后端数据权限闭环任务。口径基线 `fb7bcce`（tag v1.1.1）。
> 本文件只记录 saas 模块后台管理接口的部门/归属人数据范围结论；匿名/分享 token 公开接口保持原有 token 边界，不在本矩阵收窄范围内。

## 1. 范围口径（DeptScopeUtils）

数据范围由 `backend/yudao-module-saas/src/main/java/cn/iocoder/yudao/module/saas/util/DeptScopeUtils.java` 统一解析：

| 范围 | 判定 | 数据可见口径 |
| --- | --- | --- |
| ALL（超管，角色 `super_admin`） | `isSuperAdmin()` L302 | 全租户；`deptIds=null` 表示不限 |
| DEPT_SUB（普通账号） | 挂部门 | 本部门 + 所有下级部门 |
| SELF（仅本人，角色见配置 `saas.data-permission.self-scope-roles`） | 角色命中 | 按归属人列收窄到当前登录人；无归属人列的表安全返回空集，**不退化为部门子树** |
| 未挂部门账号 | `getLoginUserDeptId()==null` 且非超管 | 仅 dept 0 子树；不报 500，工作台返回 `warning` 配置提示 |

关键实现：
- `assertSameDept(Long dataDeptId)`：L271。ALL 顶部放行；未挂部门抛配置缺失异常；**`dataDeptId==null` 非 ALL 一律拒绝**（L287）；其余按「本部门 + 下级」校验。
- `resolveRawScope() / resolveRawScope(Long)`：L192/L202，返回 `RawScope(deptIds, ownerId, selfOnly)`（record L178）。SELF 下 `deptIds=null`、`ownerId=当前用户`、`selfOnly=true`。
- `resolveRawDeptScope()`：L235，向后兼容的部门列表；SELF 返回 `null`。
- `applyScope(..., ownerColumn, ...)`：SELF 且无归属人列时 `wrapper.apply("1 = 0")` 安全空集（L398）。

## 2. 直链接口审计矩阵

状态口径：**已校验**（本轮新增/确认守卫，跨门店抛业务错误码）｜**原本有**（既有守卫，本轮回归未削弱）｜**无需部门**（目录/系统级/公开 token/全局字典）。
错误码均为业务 `ServiceException`，不裸抛 500 / 堆栈。

### 2.1 客户（手机号 PII）

| 对外入口 | Service 读/写入口 | 状态 | 依据（file:line） |
| --- | --- | --- | --- |
| `GET /customer/customer/{id}` | `CustomerServiceImpl.getCustomer` | 已校验 | `backend/.../service/customer/CustomerServiceImpl.java:361`（守卫 L368 → `assertCustomerDept` L754，错误码 `1_100_001_017`） |
| 批量回填 `getCustomerList(ids)` | 同上 | 已校验 | `CustomerServiceImpl.java:382`，读侧 `canOperateCustomer` 过滤（L667），范围外/空部门不出现在结果 |
| 客户分页/搜索 | `getCustomerPage` | 原本有 | `CustomerServiceImpl.java:373`，`resolveScopeDeptId` 收束 |
| 改/删/改负责人 | `update/delete/transfer` | 原本有 | `CustomerServiceImpl.java:171/240/284/308` |

### 2.2 接待 / 预约

| 对外入口 | Service 入口 | 状态 | 依据 |
| --- | --- | --- | --- |
| `GET /reception/reception/{id}` | `ReceptionServiceImpl.getReception` | 原本有 | `backend/.../service/reception/ReceptionServiceImpl.java:150` → `requireReception` L565 → `assertDept` L572 |
| 接待评分 `ReceptionReviewController /get` | `ReceptionReviewServiceImpl` | 原本有 | `backend/.../service/reception/ReceptionReviewServiceImpl.java:28/38/74` |
| `GET /customer/appointment/{id}` | `CustomerAppointmentServiceImpl.getAppointment` | 已校验（本轮补读侧） | `backend/.../service/customer/CustomerAppointmentServiceImpl.java:97` → `validateAppointmentExists` L202（L207 新增 `assertAppointmentDept`），错误码 `1_110_011_209` |
| 预约分页 | `getAppointmentPage` | 原本有 | `CustomerAppointmentServiceImpl.java:89`，`resolveScopeDeptId` |
| 接待需求 `GET /saas/customer/reception/requirement?id=` | `ReceptionServiceImpl.getRequirement` | 已校验（本轮补回归测试） | `ReceptionServiceImpl.java:197` → `requireReception` L565 → `assertDept` L572；跨门店/空部门走业务异常 |
| 接待话术 `GET /saas/customer/reception/transcripts?id=` | `ReceptionServiceImpl.getTranscripts` | 已校验（本轮补回归测试） | `ReceptionServiceImpl.java:253` → 同一 `requireReception` 守卫 |
| 客户旅程 `GET /saas/customer/reception/journey?customerId=` | `ReceptionServiceImpl.getCustomerJourney` | 已校验（本轮补回归测试） | `ReceptionServiceImpl.java:354` → `CustomerOverviewServiceImpl.getCustomerOverview` L78-87（`assertSameDept` L85，越权抛 `CUSTOMER_NOT_EXISTS`） |

> 说明：预约此前仅写/改/删入口拦截，按 id 直读可越权；本轮把部门校验下沉到 `validateAppointmentExists`，读路径一并覆盖，写路径重复校验不改变语义。接待衍生读取（需求/话术/旅程）均先经上游 `getReception` 或客户全景守卫，本轮补显式回归测试证明。

### 2.3 财务凭证 / 流水 / 余额 / OCR

| 对外入口 | Service 入口 | 状态 | 依据 |
| --- | --- | --- | --- |
| `GET /finance/voucher/{id}` | `VoucherServiceImpl.getVoucher` | 原本有 | `backend/.../service/finance/VoucherServiceImpl.java:206` → `assertVoucherDeptAllowed` L210（写路径 L131/171/189/219/500） |
| `GET /finance/flow/{id}` | `FinanceFlowServiceImpl.getFlow` | 原本有 | `backend/.../service/finance/FinanceFlowServiceImpl.java:32`，越权转 `FLOW_DEPT_NO_PERMISSION`（L37） |
| 余额分页 / 汇总 / 对账 | `FinanceBalanceServiceImpl` | 已校验（本轮收紧空部门） | `getBalancePage` L87 `resolveScopeDeptId`；归档/解冻/对账守卫 `assertBalanceDeptAllowed` L364，复用 `DeptScopeUtils.assertSameDept`：ALL 放行，非 ALL 跨门店/空部门数据拒绝，错误码 `BALANCE_DEPT_NO_PERMISSION 1_100_008_019` |
| `GET /finance/ocr/{id}` | `OcrServiceImpl.get` | 已校验（本轮） | `backend/.../service/ocr/OcrServiceImpl.java:50` → `assertRecordDept` L251；错误码 `OCR_RECORD_DEPT_NO_PERMISSION 1_100_008_041`；不存在 `1_100_008_040` |
| OCR 人工修正 / 预约记账 | `updateManual / confirmBooking` | 已校验（本轮） | `OcrServiceImpl.java:76/106`，同一 `assertRecordDept` |

### 2.4 售后工单

| 对外入口 | Service 入口 | 状态 | 依据 |
| --- | --- | --- | --- |
| `GET /aftersale/aftersale/{id}` | `AftersaleServiceImpl.getAftersale` | 原本有 | `backend/.../service/aftersale/AftersaleServiceImpl.java:476` → `validateTicket` L580（`inDeptScope` L591，越权按 `TICKET_NOT_EXISTS` 404 口径，避免 id 探测） |
| 工单分页 | `getAftersalePage` | 原本有 | `AftersaleServiceImpl.java:485`；统计 `getStat` L511 `resolveScopeDeptId` |

### 2.5 合同

| 对外入口 | Service 入口 | 状态 | 依据 |
| --- | --- | --- | --- |
| `GET /contract/contract/{id}` | `EleContractServiceImpl.getContract` | 原本有 | `backend/.../service/contract/EleContractServiceImpl.java:104` → `getContractForWrite` L202（`assertSameDept` L209，越权 `CONTRACT_DEPT_FORBIDDEN`） |
| 合同付款摘要 | `getPaymentSummary` | 原本有 | `EleContractServiceImpl.java:219`，复用合同归属校验 |

### 2.6 方案（含客户 PII / 报价）

| 对外入口 | Service 入口 | 状态 | 依据 |
| --- | --- | --- | --- |
| `GET /plan/plan/{id}` | `PlanService.getPlanDetail` | 已校验（本轮） | `backend/.../service/plan/PlanService.java:392` → `assertPlanDept` L398（L907），错误码 `PLAN_NO_PERMISSION 1_100_003_008` |
| `GET /plan/plan/cost/{id}` | `PlanService.getPlanCost` | 已校验（本轮） | `PlanService.java:529` → `assertPlanDept` L535 |
| 方案分页 / 成本分页 | `getPlanCostPage` 等 | 原本有 | `PlanService.java:630`，部门收束 |
| 方案快照 / 转项目 / 导出 / 物料 / 模板 / 分享回执 | 对应 Service | 原本有 | `PlanSnapshotServiceImpl.java:84`、`PlanConvertService.java:209/284`、`PlanExportService.java:257`、`PlanMaterialService.java:174`、`PlanTemplateService.java:133/249`、`PlanShareReceiptServiceImpl.java:181/228/394`、`PlanShareServiceImpl.java:88/138/172` |

### 2.7 采购

| 对外入口 | Service 入口 | 状态 | 依据 |
| --- | --- | --- | --- |
| `GET /saas/purchase/order/get?id=` | `PurchaseOrderServiceImpl.getPurchaseOrder` | 原本有 | `backend/.../service/purchase/PurchaseOrderServiceImpl.java:368` → `assertSameDept` L373（写路径 L153/178/193/484） |
| 采购订单分页 | `getPurchaseOrderPage` | 原本有 | `PurchaseOrderServiceImpl.java:408`，`resolveScopeDeptId` |
| `GET /saas/purchase/contract/get?id=` | `PurchaseContractServiceImpl.getContract` | 已校验（本轮补直链守卫） | `PurchaseContractServiceImpl.java:297` → `validateContract` L311 → `assertContractDept` L321；错误码 `CONTRACT_DEPT_NO_PERMISSION 1_110_005_313`；分页 `PurchaseContractMapper` L31 `applyDeptScope` |
| `GET /saas/purchase/requisition/get?id=` | `PurchaseRequisitionServiceImpl.getRequisition` | 已校验（本轮补直链守卫） | `PurchaseRequisitionServiceImpl.java:266` → `validateRequisition` L279 → `assertRequisitionDept` L289；错误码 `REQUISITION_DEPT_NO_PERMISSION 1_110_005_014`；分页 `PurchaseRequisitionMapper` L30 `applyDeptScope` |
| `GET /saas/purchase/prep/get?id=` | `PurchaseStockPrepServiceImpl.getPrep` | 已校验（本轮补直链守卫） | `PurchaseStockPrepServiceImpl.java:286` → `validatePrep` L299 → `assertPrepDept` L309；错误码 `STOCK_PREP_DEPT_NO_PERMISSION 1_110_005_113`；分页 `PurchaseStockPrepMapper` L28 `applyDeptScope` |
| 供应商 `GET /saas/purchase/supplier/get?id=` | `SupplierServiceImpl` | 无需部门（全局目录） | `SupplierDO` 无 `dept_id` 列，跨门店共用供应商主数据，不含客户/财务 PII；不做门店收窄 |

### 2.8 库存单据（自身无 dept_id，按业务锚点解析门店）

| 对外入口 | Service 入口 | 状态 | 锚点 / 依据 |
| --- | --- | --- | --- |
| `GET /saas/stock/sale/get?id=` | `StockSaleServiceImpl.getSaleOrder` | 已校验（本轮） | `backend/.../service/stock/StockSaleServiceImpl.java:286` → `validateOrder` L461 → `assertOrderDept` L474；锚点：客户所属门店 → 仓库所属门店；错误码 `SALE_ORDER_DEPT_NO_PERMISSION 1_110_007_011` |
| `GET /saas/stock/project-out/get?id=` | `StockProjectOutServiceImpl.getProjectOut` | 已校验（本轮） | `backend/.../service/stock/StockProjectOutServiceImpl.java:221` → `validateOut` L400；锚点：关联项目所属门店；错误码 `PROJECT_OUT_DEPT_NO_PERMISSION 1_110_007_112` |
| `GET /saas/stock/take/get?id=` | `StockTakeServiceImpl.getTake` | 已校验（本轮） | `backend/.../service/stock/StockTakeServiceImpl.java:282` → `validateTake` L539 → `assertTakeDept` L559；锚点：仓库所属门店；错误码 `STOCK_TAKE_DEPT_NO_PERMISSION 1_110_003_010` |
| 销售单分页 `GET /saas/stock/sale/page` | `StockSaleServiceImpl.getSaleOrderPage` | 已校验（本轮补列表收束） | `StockSaleOrderMapper.selectPage` L33：DEPT_SUB 按锚点子查询（`crm_customer.dept_id IN(...) OR stock_warehouse.dept_id IN(...)`）；SELF 按 `salesman_id = 当前用户`；空范围 `1 = 0` 安全空集；超管不限 |
| 出货单分页 `GET /saas/stock/project-out/page` | `StockProjectOutServiceImpl.getProjectOutPage` | 已校验（本轮补列表收束） | `StockProjectOutMapper.selectPage` L27：DEPT_SUB 按 `prj_project.dept_id` / 仓库锚点子查询；SELF 按 `out_operator_id = 当前用户` |
| 盘点单分页 `GET /saas/stock/take/page` | `StockTakeServiceImpl.getTakePage` | 已校验（本轮补列表收束） | `StockTakeMapper.selectPage` L26：DEPT_SUB 按仓库锚点子查询；SELF 按 `operator_id = 当前用户` |
| 仓库 `GET /saas/stock/warehouse/get?id=` | `WarehouseServiceImpl.getWarehouse` | 已校验（本轮补直链守卫） | 仓库表带 `dept_id`；`WarehouseServiceImpl.java:130` → `assertSameDept` L134，错误码 `WAREHOUSE_DEPT_NO_PERMISSION 1_100_006_005`；分页/下拉 `WarehouseMapper.selectPage/selectListOrdered` 按部门子树收束，SELF 无归属人列 → `1 = 0`；`selectDefault()` 为系统兜底默认仓，非用户可见列表 |

### 2.9 项目

| 对外入口 | Service 入口 | 状态 | 依据 |
| --- | --- | --- | --- |
| `GET /project/project/{id}` | `ProjectServiceImpl.getProject` | 原本有 | `backend/.../service/project/ProjectServiceImpl.java:172` → `assertProjectDept` L177（L555，`PROJECT_DEPT_FORBIDDEN`）；写/删/任务状态 L110/126/149/164/193/272/396 |
| 组织树 `GET /saas/system/dept/tree`、`/overview`、`/descendant-ids`、`/get` | `DeptTreeServiceImpl` | 已校验（本轮收紧概览口径） | 节点按 `visibleDeptIds` 裁剪；`getOverview` 三指标：ALL 全量、DEPT_SUB 走 `selectOverviewScoped(visible)`、SELF/未挂部门不下发全租户计数、未分配人数置 0；`getDeptDetail` / `getScopedDescendantIds` 范围外拒绝；`getDescendantIds` 内部递归集合不裁剪（供 `assertSameDept` 展开子树用）；v1.1.2 实跑补修：树 / 概览 / 详情 / 成员 / 下级读接口统一 `@DataPermission(enable=false)` 后手动按 `visibleDeptIds()` 裁剪，避免框架部门规则把 DEPT_SUB 下级部门第二次过滤；成员负荷 / 任务明细在 DEPT_SUB 下同时按 `prj_project.dept_id` 与 `system_users.dept_id` 子查询收束，未挂部门成员不出现在部门成员负荷 |
| 验收单 `GET /saas/project/acceptance/get?id=`、`/page` | `ProjectAcceptanceServiceImpl` | 已校验（本轮补锚点守卫） | `getAcceptance` L202 → `validateAcceptanceExists` → `assertProjectVisible`（项目锚点 `assertSameDept`，越权 `PROJECT_DEPT_FORBIDDEN 1_100_005_012`）；分页 `ProjectAcceptanceMapper.selectPage` 按 `prj_project.dept_id` 锚点子查询，SELF 按 `operator_id` 收窄；写路径经同一 `validateProject` 守卫 |
| 派工单 `GET /saas/project/dispatch/get?id=`、`/page` | `ProjectDispatchServiceImpl` | 已校验（本轮补锚点守卫） | `getDispatch` L235 → 同一 `validateDispatchExists/assertProjectVisible`；分页 `ProjectDispatchMapper.selectPage` 项目锚点子查询，SELF 按 `worker_user_id` 收窄；写路径经同一 `validateProject` 守卫 |
| 巡检单 `GET /saas/project/inspection/get?id=`、`/page` | `ProjectInspectionServiceImpl` | 已校验（本轮补锚点守卫） | `getInspection` L170 → 同一 `validateInspectionExists/assertProjectVisible`；分页 `ProjectInspectionMapper.selectPage` 项目锚点子查询，SELF 按 `inspector_id` 收窄；写路径经同一 `validateProject` 守卫 |

### 2.10 其他域（目录/系统级/公开 token，本轮不做部门收窄）

| 域 | 结论 | 依据/说明 |
| --- | --- | --- |
| 产品 / 品牌 / 品类 / 系列 / 规格 | 无需部门 | 全局商品目录，跨门店共用；`ProductController /get`、品牌配置等 |
| 知识库 KB 文档 / 向量 | 无需部门 | 公司级知识资产；按知识库权限控制，不按门店 |
| 教育培训（课程/班级/学员/教师/排课） | 无需部门 | 独立业务域，未纳入 v1.1.2 门店口径 |
| IoT 设备 / 场景 / 空间 / 派发实例 | 无需部门 | 设备绑定到项目/空间，实例授权走 `InstanceGrantService` 体系 |
| 合同模板 / 印章 / 供应商 | 无需部门（全局目录） | 模板/印章/供应商为全局主数据，跨门店共用，不含客户/财务 PII；采购合同/请购/备货直链守卫见 §2.7 |
| 营销活动 / 抽奖 / 佣金规则与结算 | 原本有 | `CampaignServiceImpl.java:61/70`、`CommissionServiceImpl.java:66/95/158/171/188/204` |
| 方案分享公开链接 `/plan-share/{token}`、`/plan-share/{token}/pptx` | 公开 token 边界 | `PlanSharePublicController.java:92/142`，权限由分享 token 承载，本轮未改动 |
| Agent 对话日志 / LLM 配置 / 工具目录 | 系统级 | 按账号可见性控制，不按门店；会话归档门店归属见 §6 |

## 3. 空部门（dept_id IS NULL）收紧

- 旧口径：`assertSameDept(null)` 非超管 warn 后放行 → 空部门历史数据对所有普通账号可见，可借道抢单/越权读。
- 新口径：`assertSameDept` L287 非 ALL 抛「该数据未归属门店（部门为空），请联系管理员回填部门后再操作」；ALL 超管在方法顶部放行，行为不变。
- 搜索侧同口径收紧：`GlobalSearchServiceImpl.isDeptVisible`（`backend/.../service/search/GlobalSearchServiceImpl.java:204`），`deptId==null` 仅 `isSuperAdmin()` 放行，非超管不可见。
- 列表/分页/原生 SQL 不再能通过不传部门、搜索关键词或直链看到空部门数据；`ProjectServiceImpl.assertProjectDept`、客户/方案/库存/OCR 守卫与 `assertSameDept` 同口径。
- `resolveScopeDeptId`（DeptScopeUtils L134）未挂部门非超管固定收束到 `0L`（dept 0 子树根）：原先未挂部门账号传 `requestDeptId=null` 被翻译成「不限部门」，可看到全租户非空部门数据；现无论传不传部门都只按 dept 0 收束，`customer/plan/project/purchase/voucher` 等所有 `resolveScopeDeptId` 调用路径同口径。

## 4. SELF 归属人列映射（原生 SQL 收窄）

SELF 不再退化部门子树。工作台/提醒/日历原生 SQL 按表语义选择归属人列；无归属人列的表在 Service/Mapper 层安全返回空/0。

| 指标 / 数据源 | 归属人列 | SELF 处理 |
| --- | --- | --- |
| 今日新客 | `crm_customer.owner_id` | 按 `ownerId` 过滤 |
| 成交金额 / 在建项目 / 未回款项目 / 本月签约 | `prj_project.manager_id` | 按 `ownerId` 过滤 |
| 超时工单 / 待处理工单 | `crm_aftersale.assign_user_id` | 按 `ownerId` 过滤 |
| 跟进客户 | `crm_customer.owner_id` | 按 `ownerId` 过滤 |
| 销售线索 | `stock_sale_order.salesman_id` | 按 `ownerId` 过滤 |
| 项目出库待办 | `stock_project_out.out_operator_id` | 按 `ownerId` 过滤 |
| 未签约项目 | `prj_project.manager_id` | 按 `ownerId` 过滤 |
| 待办任务 / 成员负荷 / 全局搜索任务 | `prj_task.owner_id` | SELF 按 `ownerId` 过滤（`ProjectTaskSearchMapper` 使用 `resolveRawScope()` 透传 `selfOnly/ownerId`，SQL `t.owner_id = #{ownerId}`），`getMemberTasks` 请求他人 id 返回空；DEPT_SUB 按项目部门 + `system_users.dept_id` 双重收束（含管理项目经理与任务负责人） |
| 采购到货待办 | （无归属人列） | SELF 子查询 `1 = 0`，不下发数据 |
| 回款 / 余额 / 凭证 | （无归属人列） | Service 层返回 `0`/空，不下发 SQL |
| 品类占比 / 30 天趋势 / 低库存 / 团队成员数 / 签约客户数 | （无归属人列） | SELF 跳过该聚合 |
| 日历：项目 / 任务 / 跟进 | `manager_id` / `owner_id` / `owner_id` | 按 `ownerId` 过滤；派发/预约无归属人列 → `1 = 0` |

实现：`WorkbenchServiceImpl.resolveScope()` L99（`Scope` record L96），透传 `deptIds/selfOnly/ownerId`；`WorkbenchMapper`、`WorkbenchCalendarMapper` 各查询方法带 `selfOnly/ownerId` 分支；`SaasReminderServiceImpl` 透传 RawScope，低库存 SELF 跳过。

## 5. 未挂部门账号边界

- 查询侧：`resolveRawScope`（DeptScopeUtils L202）未挂部门按 dept 0 子树收束；`resolveScopeDeptId`（L134）同样固定返回 `0L`，不放开全租户。
- 写入侧：`assertSameDept` 未挂部门抛配置缺失异常，不表现为「操作成功」。
- 工作台：`WorkbenchServiceImpl.getWorkbench()` L89，`loginUserDeptId==null && !isSuperAdmin` 时在响应顶层设置可读提示。
- **前端字段契约**：`StatsWorkbenchRespVO` 顶层新增 `warning: String`（`backend/.../controller/admin/stats/vo/StatsWorkbenchRespVO.java:63`）。`null` = 无需提示；非空字符串 = 账号未挂部门、仅能看到未归属部门数据，需联系管理员配置所属门店。**前端已同步**：`frontend/admin/src/views/saas/stats/workbench/index.vue` 在工作台顶部按 `warning` 非空渲染 `.wb-account-warning` 提示条并适配窄屏；其余前端契约无变化。
- 未挂部门账号的指标/待办/告警/成员负荷均走安全空集或 0，不报 500。

## 6. AgentChat 上下文隔离

- `AgentChatServiceImpl.resolveDeptId(customerId, projectId)`（`backend/.../service/agent/AgentChatServiceImpl.java:377`）：客户直读后先 `DeptScopeUtils.assertSameDept(c.getDeptId())`（L383）；越权/空部门落入 `catch` 回退登录人部门，不把跨门店客户作为归档归属。
- `projectService.getProject` 既有项目守卫抛异常被外层 `catch`（L388），安全跳过，不向模型上下文注入跨部门项目。
- 工作台/日程/客户上下文均复用已收窄的 Service；各内部调用点既有 `catch (Exception)` 兜底跳过，避免把越权数据拼进 prompt。

## 7. 历史空 dept 回填脚本与本地演示库实测

- 脚本：`scripts/backfill-empty-dept.sql`（幂等、事务包裹、前后统计、可配置 `:target_dept_id`、排除 `system_users`）。
- 执行前（本地演示库 `oss-local-postgres` / 库 `saas`）：`mkt_campaign` 空 dept = 4、`prj_delivery_check` 空 dept = 3、`system_users` 空 dept = 1（id=1 `admin`，角色 `super_admin`，设计保留）。
- 执行（`-v target_dept_id=100`）后：业务表空 dept 全部 = 0；`mkt_campaign` 4 行、`prj_delivery_check` 3 行归属 dept_id=100；`system_users` 仍 = 1（超管，未回填）。
- 复核（本轮）：`crm_customer / fin_voucher / prj_project / plan_main / crm_appointment / crm_reception / crm_aftersale / ele_contract / fin_flow / fin_ocr_record / pur_order` 空 dept 均 = 0；`system_users` 空 dept = 1（super_admin）。
- 运维一次性操作说明：先跑脚本开头只读统计 → 快照备份 → 确认目标部门存在 → `COMMIT` 执行 → 核对结尾剩余空 dept 统计（`system_users` 除外应为 0）；回滚按回填前导出的 id 清单改回。脚本不含任何真实生产数据。

## 8. 残余风险（高/中风险已清零，仅列低风险与可控措施）

> 本轮已闭环并补回归测试：库存三单据列表分页锚点收束（§2.8）、仓库表按部门收束（§2.8）、余额空部门拒绝（§2.3）、`getOverview` 组织规模按当前用户范围裁剪（§2.9）、接待衍生读取上游守卫证明（§2.2）、采购合同/请购/备货直链守卫（§2.7）、项目验收/派工/巡检锚点守卫（§2.9）、`resolveScopeDeptId` 未挂部门收束到 `0L`（§3）。

1. **【低】SELF 无归属人列的聚合不下发数据**：回款/凭证/余额/品类占比/30 天趋势/低库存/团队成员数/签约客户数等表在 SELF 范围下走 `1 = 0` 或 Service 层返回 0/空，不退化部门子树。这是安全默认（不泄露他人数据），不是功能缺陷。可控措施：当前口径已在 `applyScope` L398 与工作台各 Mapper 分支固化；若业务后续要求业务员看本人回款/业绩，需先给相关表补 `owner_id` 归属列，再在 §4 映射表开放对应聚合。
2. **【低】目录类主数据跨门店可见**：供应商、产品/品牌/品类/系列/规格、知识库文档、培训课程等全局目录无 `dept_id` 列，按全局共享设计，不含客户手机号/凭证/余额等 PII 或财务敏感数据；其内部权限由知识库授权、IoT 实例授权等既有体系控制。可控措施：如未来目录引入门店专属属性，需在 DO 补 `dept_id` 并接入 `applyDeptScope`。
3. **【低】`selectDefault()` 默认仓库为系统兜底读取**：`WarehouseServiceImpl.selectDefault()` 不经过部门范围，用于新建单据时的兜底默认仓；它不返回列表、不暴露其他门店仓名明细。可控措施：默认仓的归属在写入时落当前用户部门；若后续要按门店隔离默认仓，需在表结构补部门映射。
4. **【低】接待衍生读取依赖上游守卫**：`getRequirement / getTranscripts / getCustomerJourney` 本身不二次解析部门，分别经 `requireReception` 与 `CustomerOverviewService` 守卫（§2.2）。本轮已补显式回归测试证明；后续若在 Agent 工具/其他内部入口直接调用这三个方法，新入口必须复用同一守卫，不得绕过。
5. **【低】仓库按部门收束与跨店选仓取舍**：`WarehouseServiceImpl` 列表 / 下拉 / 直读按部门子树收束，默认仓库 `selectDefault()` 为系统兜底。若业务存在门店共享仓 / 跨店调拨，普通门店账号将看不到他店或总部仓库；可控措施：跨店调拨与共享仓配置使用总部 / 超管账号，后续如需门店共享需在仓库模型增加显式共享标记或授权表，再开放对应查询。

## 9. 本轮测试覆盖（`backend/yudao-module-saas/src/test/...`）

| 测试类 | 覆盖点 |
| --- | --- |
| `util/DeptScopeUtilsRawScopeTest` | RawScope 解析：ALL 不限、SELF 带 ownerId/selfOnly、退化为空列表兜底 |
| `service/customer/CustomerScopeGuardTest` | 客户跨门店拒绝 / 空部门拒绝 / 同部门放行 / 不存在返回 null / 批量过滤 |
| `service/customer/AppointmentScopeGuardTest` | 预约跨门店拒绝 / 空部门拒绝 / 同部门放行 / 不存在业务异常 |
| `service/plan/PlanScopeGuardTest` | 方案详情/成本跨门店拒绝 / 空部门拒绝 / 同部门放行 |
| `service/stock/StockDocScopeGuardTest` | 销售单（客户/仓库锚点）/ 出货单（项目锚点）/ 盘点单（仓库锚点）跨门店拒绝；空锚点拒绝 |
| `service/ocr/OcrScopeGuardTest` | OCR 记录跨门店拒绝 / 空部门拒绝 / 同部门放行 / 404 |
| `service/stats/WorkbenchScopeTest` | 未挂部门 warning 不 500；SELF 成员负荷不泄露他人；SELF 透传 ownerId 不下发回款 SQL |
| `service/system/DeptTreeScopeTest` | 组织树裁剪 / 部门详情范围外拒绝 / 下级 id 交集裁剪；`getOverview` 非超管走 scoped 统计、超管全量、未挂部门不触达全租户计数 |
| `service/agent/AgentChatScopeGuardTest` | 跨部门客户/项目不作为归档归属，回退登录人部门；无数据回退；同部门保留 |
| `service/finance/FinanceBalanceScopeTest` | 余额对账/归档跨门店拒绝、空部门拒绝、本部门放行、超管跨门店放行 |
| `service/stock/WarehouseScopeTest` | 仓库跨门店直读拒绝、本部门放行、分页/下拉按部门子树收束 |
| `service/stock/StockDocPageScopeTest` | 销售单/出货单/盘点单分页：DEPT_SUB 锚点子查询收束、SELF 按归属人收窄 |
| `service/purchase/PurchaseSubOrderScopeTest` | 采购合同/请购/备货跨门店直读拒绝，业务错误码 |
| `service/reception/ReceptionScopeTest` | 需求/话术跨门店经 `getReception` 守卫拒绝；旅程跨部门客户经全景守卫拒绝 |
| `service/project/ProjectSubRecordScopeTest` | 验收/派工/巡检跨门店项目直读拒绝；分页按项目锚点部门子树收束 |
| `util/DeptScopeUtilsRawScopeTest` | 补充：未挂部门 `resolveScopeDeptId(null/otherDept)` 均返回 `0L`；DEPT_SUB 传范围外收束回本部门 |
| 既有回归 | `ProjectScopeGuardTest`、`GlobalSearchServiceTest`、`WorkbenchWorkloadTest`、`DeptTreeServiceImplPermissionTest`、`StockTakeLockTest`、`ProjectTaskSearchMapperScopeTest` 等 |

全量命令：`cd backend && JAVA_HOME=<JDK25_HOME> PATH="$JAVA_HOME/bin:$PATH" mvn -B -o -pl yudao-module-saas test`（本轮日志 `/tmp/v112_backend_test.log`）；打包 `mvn -B -o -DskipTests package`（本轮日志 `/tmp/v112_backend_package.log`）。
