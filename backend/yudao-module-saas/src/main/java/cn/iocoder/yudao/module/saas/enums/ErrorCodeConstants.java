/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * saas 模块错误码
 *
 * 号段约定：1_100_xxx_xxx（system 用 1_002、infra 用 1_001、crm 用 1_021，不冲突）
 */
public interface ErrorCodeConstants {

    // ========== 客户 1_100_001_xxx ==========
    ErrorCode CUSTOMER_NOT_EXISTS = new ErrorCode(1_100_001_000, "客户不存在");
    // 注：CUSTOMER_NAME_DUPLICATE 已移除。「同门店同名」是误伤（同门店两个张伟是合法的），
    // 查重口径改成手机号唯一，错误码见 CustomerServiceImpl 里的 CUSTOMER_PHONE_DUPLICATE
    ErrorCode CUSTOMER_PHONE_INVALID = new ErrorCode(1_100_001_002, "手机号格式不正确");
    ErrorCode CUSTOMER_DEPT_REQUIRED = new ErrorCode(1_100_001_003, "必须选择所属门店/部门");
    // 删客户前必须挡住「还有未完结业务」的情况：
    // 工单/项目只存 customer_id 不冗余客户名，客户删了之后售后列表就显示不出客户，
    // 师傅拿不到地址电话，等于把人派到空气里。已完结的允许删（历史留痕）。
    ErrorCode CUSTOMER_HAS_ACTIVE_PROJECT = new ErrorCode(1_100_001_004, "客户「{}」还有 {} 个进行中的项目，请先结项或作废");
    ErrorCode CUSTOMER_HAS_ACTIVE_AFTERSALE = new ErrorCode(1_100_001_005, "客户「{}」还有 {} 张未完结的售后工单，请先关单");
    /** 删除前的下游引用校验：方案 / 合同 / 收款凭证任一存在都不允许删 */
    ErrorCode CUSTOMER_HAS_DOWNSTREAM_REFERENCE = new ErrorCode(1_100_001_006,
            "客户「{}」还有 {} 个方案、{} 份合同、{} 笔收款，不能删除。请先处理这些数据");
    /** 标记流失（丢单）时必须选择原因 */
    ErrorCode CUSTOMER_LOST_REASON_EMPTY = new ErrorCode(1_100_001_018, "请选择丢单/流失原因");
    /** 跟进记录不存在或已被删除 */
    ErrorCode FOLLOW_RECORD_NOT_EXISTS = new ErrorCode(1_100_001_019, "跟进记录不存在或已被删除");
    /** 跨门店操作客户（与 CustomerServiceImpl 内局部错误码同号段） */
    ErrorCode CUSTOMER_NO_PERMISSION = new ErrorCode(1_100_001_017, "无权操作其他门店的客户");
    // ========== 产品 1_100_002_xxx ==========
    ErrorCode PRODUCT_NOT_EXISTS = new ErrorCode(1_100_002_000, "产品不存在");
    ErrorCode PRODUCT_BARCODE_DUPLICATE = new ErrorCode(1_100_002_001, "条码已被其他产品占用");
    ErrorCode PRODUCT_PUBLIC_READONLY = new ErrorCode(1_100_002_002, "这是公共产品库的产品，只有平台可以修改");
    ErrorCode PRODUCT_MIN_RETAIL_ABOVE_MARKET = new ErrorCode(1_100_002_003, "最低零售价不能高于市场价");
    ErrorCode PRODUCT_COST_ABOVE_MARKET = new ErrorCode(1_100_002_004, "成本价不能高于市场价");
    // 曾经和 PRODUCT_PUBLIC_READONLY 共用 1_100_002_002：前端按 code 判断时两个语义无法区分
    ErrorCode PRODUCT_MIN_RETAIL_BELOW_COST = new ErrorCode(1_100_002_005, "最低零售价不能低于成本价，否则报价会击穿成本线");
    /** 删产品前的单据引用检查：采购/销售/出货/盘点/流水/批次引用会让单据详情与统计出现空产品 */
    ErrorCode PRODUCT_IN_USE = new ErrorCode(1_100_002_006,
            "产品「{}」仍被引用：采购明细 {}、销售明细 {}、出货明细 {}、盘点明细 {}、库存流水 {}、批次 {}，不能删除");
    ErrorCode PRODUCT_SERIES_NOT_EXISTS = new ErrorCode(1_100_002_007, "产品系列不存在");
    ErrorCode PRODUCT_SERIES_HAS_CHILDREN = new ErrorCode(1_100_002_008, "该系列下还有子系列，不能删除");
    ErrorCode PRODUCT_SERIES_IN_USE = new ErrorCode(1_100_002_009, "该系列下还有 {} 个产品，不能删除");
    ErrorCode PRODUCT_SERIES_NAME_DUPLICATE = new ErrorCode(1_100_002_010, "同级下已存在同名系列");
    ErrorCode PRODUCT_SPEC_DUPLICATE = new ErrorCode(1_100_002_011, "规格名称重复：{}");
    ErrorCode PRODUCT_SPEC_NAME_EMPTY = new ErrorCode(1_100_002_012, "规格名称不能为空");
    ErrorCode PRODUCT_BUNDLE_ITEM_INVALID = new ErrorCode(1_100_002_013, "套餐子项不合法：{}");
    ErrorCode PRODUCT_BUNDLE_SELF_REF = new ErrorCode(1_100_002_014, "套餐不能包含自身");
    ErrorCode PRODUCT_BUNDLE_ITEM_DUPLICATE = new ErrorCode(1_100_002_015, "套餐子项重复：{}");
    ErrorCode PRODUCT_BULK_PRICE_INVALID = new ErrorCode(1_100_002_016, "批量改价参数不合法：{}");
    ErrorCode PRODUCT_BULK_SCOPE_REQUIRED = new ErrorCode(1_100_002_017, "批量改价必须指定产品范围（勾选产品或设置筛选条件）");
    ErrorCode PRODUCT_BULK_PRICE_NO_VALID = new ErrorCode(1_100_002_018, "所选范围内没有可改价的产品");
    ErrorCode PRODUCT_SERIES_PARENT_INVALID = new ErrorCode(1_100_002_019, "父系列不能选择自身或自己的子系列");
    ErrorCode PRODUCT_SPEC_TOO_MANY = new ErrorCode(1_100_002_020, "规格行不能超过 100 条");
    // ========== 方案与报价 1_100_003_xxx ==========
    ErrorCode PLAN_NOT_EXISTS = new ErrorCode(1_100_003_000, "方案不存在");
    ErrorCode PLAN_CUSTOMER_NOT_EXISTS = new ErrorCode(1_100_003_001, "方案关联的客户不存在");
    ErrorCode PLAN_ITEM_EMPTY = new ErrorCode(1_100_003_002, "方案至少要有一个产品明细");
    ErrorCode PLAN_DISCOUNT_INVALID = new ErrorCode(1_100_003_003, "折扣率必须在 0.01 到 1.00 之间");
    ErrorCode PLAN_PRICE_BELOW_MIN_RETAIL = new ErrorCode(1_100_003_004, "产品【{}】折后单价 {} 低于最低零售价 {}，请调整折扣或该产品不参与打折");
    ErrorCode PLAN_PRODUCT_NOT_EXISTS = new ErrorCode(1_100_003_005, "方案里的产品不存在或已失效：{}");
    ErrorCode PLAN_PRICE_NOT_CALCULATED = new ErrorCode(1_100_003_006, "方案金额计算失败，请检查产品价格是否完整");
    ErrorCode PLAN_NO_CONFLICT = new ErrorCode(1_100_003_007, "方案编号生成冲突或当日号段已用尽，请重试");
    ErrorCode PLAN_NO_PERMISSION = new ErrorCode(1_100_003_008, "无权操作其他门店的方案");
    ErrorCode PLAN_DOC_PAGE_IMAGE_TYPE_INVALID = new ErrorCode(1_100_003_009, "不支持的册子页型：{}");
    ErrorCode PLAN_DOC_VERSION_CONFLICT = new ErrorCode(1_100_003_010, "这本册子刚被别人改过，页面已刷新，请重新编辑");
    /** 删除前的下游引用校验：有项目或合同引用时禁止删方案 */
    ErrorCode PLAN_HAS_DOWNSTREAM_REFERENCE = new ErrorCode(1_100_003_011,
            "方案「{}」已被 {} 个项目、{} 份合同引用，不能删除。请先处理关联的项目与合同");
    // ========== 需求确认单转方案草稿 1_100_003_012+ ==========
    ErrorCode REQUIREMENT_NOT_EXISTS = new ErrorCode(1_100_003_012, "需求确认单不存在");
    ErrorCode REQUIREMENT_NOT_CONFIRMED = new ErrorCode(1_100_003_013, "需求确认单尚未确认，不能生成方案草稿");
    ErrorCode REQUIREMENT_PLAN_DRAFT_DELETED = new ErrorCode(1_100_003_014, "关联方案草稿已删除，如需重新生成请传 force=true");
    ErrorCode REQUIREMENT_PLAN_DRAFT_CUSTOMER_MISSING = new ErrorCode(1_100_003_015, "需求确认单未关联客户，不能生成方案草稿");
    // ========== 方案「AI 生成（调 A）」对接位 1_100_003_016+ ==========
    ErrorCode PLAN_AI_DISABLED = new ErrorCode(1_100_003_016, "AI 生成服务未配置：请设置 AISERVICE_BASE_URL 与 AISERVICE_API_KEY");
    ErrorCode PLAN_AI_CALL_FAILED = new ErrorCode(1_100_003_017, "AI 生成服务调用失败：{}");
    ErrorCode PLAN_AI_DRAFT_NOT_READY = new ErrorCode(1_100_003_018, "AI 方案草稿尚未生成完成（状态：{}），请稍后重试");
    ErrorCode PLAN_AI_TEMPLATE_UNSUPPORTED = new ErrorCode(1_100_003_019, "方案模板不支持 AI 生成，请选择具体方案");
    // ========== 品牌配置 1_100_004_xxx ==========
    ErrorCode BRAND_CONFIG_NOT_EXISTS = new ErrorCode(1_100_004_000, "品牌配置不存在");
    ErrorCode BRAND_COLOR_CONFIG_INVALID = new ErrorCode(1_100_004_001, "色彩配置必须是合法的 JSON 对象，如 {\"primary\":\"#4F46E5\"}");
    ErrorCode BRAND_NAME_TOO_LONG = new ErrorCode(1_100_004_002, "品牌名称不能超过 16 字，否则侧栏会破版");
    // ========== 品牌知识库 1_100_051_xxx ==========
    // 原为 005_000~004，与 project/ProjectErrorCode 的 005_000~004 完全撞号 ——
    // 同号不同义时，报错文案会取先注册的那个，出现「项目不存在」被显示成「知识库配置不存在」。
    // 靠 uniq -d 扫出来的，新增错误码后要再扫一次。
    // 知识库引擎部署在品牌方侧，这里只做转发；错误码区分「配置本身不对」与「上游连不上」，
    // 前者是管理员要改配置，后者要去查网络/服务，处置动作完全不同。
    ErrorCode KB_CONFIG_NOT_EXISTS = new ErrorCode(1_100_051_000, "知识库配置不存在");
    ErrorCode KB_CONFIG_NAME_DUPLICATE = new ErrorCode(1_100_051_001, "同一品牌下已有同名配置：{}");
    ErrorCode KB_CONFIG_DISABLED = new ErrorCode(1_100_051_002, "该知识库配置已停用");
    ErrorCode KB_API_KEY_REQUIRED = new ErrorCode(1_100_051_003, "API Key 不能为空");
    ErrorCode KB_UPSTREAM_ERROR = new ErrorCode(1_100_051_004, "知识库服务调用失败：{}");
    // 内置知识库（文档入本地库 + pgvector 检索）的 8 个错误码。
    // 前 5 个是「用户操作/文件本身的问题」，要给出可执行的下一步；
    // 后 3 个是「配置或上游的问题」，要让管理员知道该去设置页还是查日志。
    ErrorCode KB_DOC_NOT_EXISTS = new ErrorCode(1_100_051_005, "文档不存在");
    ErrorCode KB_DOC_UPLOAD_EMPTY = new ErrorCode(1_100_051_006, "上传文件为空");
    ErrorCode KB_DOC_UNSUPPORTED_TYPE = new ErrorCode(1_100_051_007, "不支持的文件类型（仅 pdf/docx/txt/md）");
    ErrorCode KB_DOC_PARSE_FAILED = new ErrorCode(1_100_051_008, "文档解析失败：{}");
    ErrorCode KB_DOC_SCAN_UNSUPPORTED = new ErrorCode(1_100_051_009,
            "该 PDF 是扫描件（无可复制文字），请上传可复制文字的版本或 Word");
    ErrorCode KB_EMBEDDING_NOT_CONFIGURED = new ErrorCode(1_100_051_010,
            "未配置 embedding 服务，请先在「知识库设置」里填写");
    ErrorCode KB_EMBEDDING_FAILED = new ErrorCode(1_100_051_011, "向量化失败：{}");
    ErrorCode KB_EMBEDDING_DIM_MISMATCH = new ErrorCode(1_100_051_012, "向量维度不匹配（配置 {}，实际 {}）");
    // 导入要同步做向量化（否则拿不到精确的 imported/skipped/failed 统计），
    // 所以必须在开始前就拦住超大包：跑到一半超时的话前端只看到 502，不知道已经写进去多少。
    ErrorCode KB_IMPORT_TOO_MANY_DOCS = new ErrorCode(1_100_051_013,
            "单次最多导入 {} 个文档，本次 {} 个，请分批导入");
    // builtin 不需要服务地址（地址在 kb_embedding_config 里），只有 weknora 才必填。
    // 校验从 VO 的 @NotBlank 挪到 Service，就是为了能按 provider 区分。
    ErrorCode KB_CONFIG_BASE_URL_REQUIRED = new ErrorCode(1_100_051_014,
            "外部知识库必须填写服务地址（内置引擎请在「向量化配置」里设置 embedding 地址）");
    // ========== 大屏配置 1_100_052_xxx ==========
    // 原为 006_000，与 stock/StockErrorCode 的 WAREHOUSE_NOT_EXISTS 撞号。
    ErrorCode SCREEN_WIDGET_NOT_EXISTS = new ErrorCode(1_100_052_000, "大屏组件配置不存在");
    ErrorCode SCREEN_SHARE_TOKEN_INVALID = new ErrorCode(1_100_052_001, "大屏分享 token 无效或已停用");

    // ========== 危险操作保护 1_100_053_xxx ==========
    ErrorCode BATCH_DELETE_TOO_MANY = new ErrorCode(1_100_053_000,
            "批量删除被拒绝：单次最多 {} 条，本次 {} 条。请分批操作或改用运维流程（防止误操作清空数据）");
}
