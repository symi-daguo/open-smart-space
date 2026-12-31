/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 产品价格体系错误码（号段 1_110_006_xxx）
 *
 * 号段来源：1_110_001_xxx 客户导入、1_110_002_xxx 客户字段、1_110_003_xxx 库存、
 * 1_110_004_xxx 项目验收、1_110_005_xxx 采购要货，1_110_006 在写入前 grep 过全仓库
 * （java + sql + ts + vue），未占用。
 *
 * 子段划分：
 *   0xx  价格等级
 *   1xx  等级覆盖价
 *   2xx  客户产品库
 *   3xx  公司产品库 / 可见范围
 *   4xx  取价
 * 分开子段是为了并行开发时，三个人不至于抢同一个号。
 */
public interface ProductPriceErrorCode {

    // ==================== 价格等级 1_110_006_0xx ====================
    ErrorCode PRICE_LEVEL_NOT_EXISTS = new ErrorCode(1_110_006_000, "价格等级不存在，可能已被其他人删除");

    ErrorCode PRICE_LEVEL_CODE_DUPLICATE = new ErrorCode(1_110_006_001,
            "等级编码【{}】已被占用，请换一个");

    ErrorCode PRICE_LEVEL_NAME_DUPLICATE = new ErrorCode(1_110_006_002,
            "已存在名为「{}」的价格等级，请换一个名字");

    /** 折扣率单位是「倍」不是「%」：0.85 表示八五折，写 85 会被这条拦住 */
    ErrorCode PRICE_LEVEL_DISCOUNT_INVALID = new ErrorCode(1_110_006_003,
            "折扣率必须在 0.01 到 1.00 之间（0.85 表示八五折，不要填 85）");

    ErrorCode PRICE_LEVEL_CODE_INVALID = new ErrorCode(1_110_006_004,
            "等级编码只能包含字母、数字、下划线和短横线，长度 2-32，如 GOLD / VIP_A");

    ErrorCode PRICE_LEVEL_DISABLED = new ErrorCode(1_110_006_005,
            "价格等级「{}」已停用，不能作为默认等级或用于取价");

    ErrorCode PRICE_LEVEL_IN_USE = new ErrorCode(1_110_006_006,
            "价格等级「{}」已被 {} 个客户 / 产品覆盖价引用，不能删除，请改为停用");

    ErrorCode PRICE_LEVEL_STATUS_INVALID = new ErrorCode(1_110_006_007,
            "状态只能是 0（启用）或 1（停用）");

    // ==================== 等级覆盖价 1_110_006_1xx ====================
    ErrorCode LEVEL_PRICE_INVALID = new ErrorCode(1_110_006_100,
            "价格必须大于 0，且不超过 9999999.99");

    ErrorCode LEVEL_PRICE_LEVEL_NOT_IN_TENANT = new ErrorCode(1_110_006_101,
            "价格等级 {} 不属于当前租户，无法设置覆盖价");

    // ==================== 客户产品库 1_110_006_2xx ====================
    ErrorCode CUSTOMER_PRODUCT_NOT_EXISTS = new ErrorCode(1_110_006_200,
            "客户产品库里没有这条记录，可能已被其他人移除");

    ErrorCode CUSTOMER_PRODUCT_DUPLICATE = new ErrorCode(1_110_006_201,
            "产品【{}】已经在这个客户的清单里，请直接编辑专属价");

    ErrorCode CUSTOMER_PRODUCT_CUSTOMER_REQUIRED = new ErrorCode(1_110_006_202,
            "请先选择客户：客户产品库是按客户维度的清单");

    ErrorCode CUSTOMER_NOT_EXISTS_FOR_STORE = new ErrorCode(1_110_006_203,
            "客户不存在，可能已被删除或转移到其他门店");

    ErrorCode CUSTOMER_PRODUCT_IMPORT_EMPTY = new ErrorCode(1_110_006_204,
            "请至少勾选一个产品再导入");

    ErrorCode CUSTOMER_PRODUCT_IMPORT_TOO_MANY = new ErrorCode(1_110_006_205,
            "单次最多导入 {} 个产品，请分批操作");

    ErrorCode CUSTOMER_PRODUCT_PRICE_INVALID = new ErrorCode(1_110_006_206,
            "专属价必须大于等于 0；留空表示按客户等级自动取价");

    // ==================== 公司产品库 / 可见范围 1_110_006_3xx ====================
    ErrorCode PRODUCT_SCOPE_IDS_EMPTY = new ErrorCode(1_110_006_300,
            "请先勾选要修改的产品");

    ErrorCode PRODUCT_SCOPE_INVALID = new ErrorCode(1_110_006_301,
            "可见范围只能是 1（私有）或 2（公开）");

    /** 非平台租户不能把自己的产品设为公开，否则会污染所有租户的产品列表 */
    ErrorCode PRODUCT_SCOPE_PUBLISH_FORBIDDEN = new ErrorCode(1_110_006_302,
            "只有平台管理员可以把产品设为「公开」。公开产品对所有租户可见，请勿在租户账号下操作");

    /**
     * 设为私有的拦截：{}1 = 产品名，{}2 = 引用客户数，{}3 = 客户名（最多 5 个，超出用「等」收尾）
     * 不拦的话，客户产品库里会留下一批「产品已不可见」的空行，业务员只能逐条手动清。
     */
    ErrorCode PRODUCT_PRIVATE_REFERENCED = new ErrorCode(1_110_006_303,
            "产品【{}】已被 {} 个客户的产品库引用（{}），请先从这些客户的清单里移除再设为私有");

    ErrorCode PRODUCT_READONLY_FOR_TENANT = new ErrorCode(1_110_006_304,
            "该产品不属于当前租户（是平台公开产品），只能由平台修改");

    // ==================== 取价 1_110_006_4xx ====================
    ErrorCode PRICE_RESOLVE_PRODUCT_NOT_EXISTS = new ErrorCode(1_110_006_400,
            "产品不存在或当前账号不可见，无法取价");

}
