/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

import java.math.BigDecimal;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.*;

/**
 * 产品价格三条硬校验（表单保存与批量导入共用）
 *
 * 为什么必须抽出来：表单保存走 ProductService.validateProductForSave，
 * 批量导入走 ProductImportService.toInsertDO —— 两条路各写一套判断，
 * 迟早出现「表单拦住、导入放行」。一行「成本 800 / 最低零售 500 / 市场价 1000」
 * 导进来，方案打 5 折 → 折后 500 ≥ 最低零售 500 放行，每单亏 300。
 *
 * 三条规则（顺序即优先级，命中第一条就返回）：
 *   1. 成本价 ≤ 市场价
 *   2. 最低零售价 ≥ 成本价（否则打折打下去就亏）
 *   3. 最低零售价 ≤ 市场价
 *
 * 空值一律跳过：这三条是「填了才校验」，缺省由各自的默认值逻辑兜底
 * （导入侧市场价必填、成本价空按 0，这些规则留在解析层，不混进价格关系判断）。
 */
public final class ProductPriceValidator {

    private ProductPriceValidator() {
    }

    /**
     * 返回第一条被违反的规则；全部通过返回 null
     *
     * 导入侧要的是「消息 + 行号」而不是抛异常，所以这里返回 ErrorCode 让调用方自己决定
     * 是抛（表单）还是记成行错误（导入）。
     */
    public static ErrorCode violate(BigDecimal cost, BigDecimal market, BigDecimal minRetail) {
        if (cost != null && market != null && cost.compareTo(market) > 0) {
            return PRODUCT_COST_ABOVE_MARKET;
        }
        if (minRetail != null && cost != null && minRetail.compareTo(cost) < 0) {
            return PRODUCT_MIN_RETAIL_BELOW_COST;
        }
        if (minRetail != null && market != null && minRetail.compareTo(market) > 0) {
            return PRODUCT_MIN_RETAIL_ABOVE_MARKET;
        }
        return null;
    }

    /** 表单保存用：违反规则直接抛业务异常（错误码与文案保持不变） */
    public static void validateOrThrow(BigDecimal cost, BigDecimal market, BigDecimal minRetail) {
        ErrorCode violated = violate(cost, market, minRetail);
        if (violated != null) {
            throw exception(violated);
        }
    }
}
