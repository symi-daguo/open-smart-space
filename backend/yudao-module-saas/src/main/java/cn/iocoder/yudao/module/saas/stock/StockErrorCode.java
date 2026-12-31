/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.stock;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 库存模块错误码
 *
 * 号段：1_100_006_xxx（stock 专属，与客户 001 / 产品 002 / 方案 003 / 品牌 004 不冲突）。
 * 单独建文件而不是往 enums/ErrorCodeConstants 里塞：
 * 那个文件是多板块共用的，并行开发时多人改同一个文件必然冲突。
 */
public interface StockErrorCode {

    // ========== 仓库 1_100_006_0xx ==========
    ErrorCode WAREHOUSE_NOT_EXISTS = new ErrorCode(1_100_006_000, "仓库不存在");
    ErrorCode WAREHOUSE_NAME_DUPLICATE = new ErrorCode(1_100_006_001, "已存在同名仓库，请换一个名称");
    ErrorCode WAREHOUSE_HAS_STOCK = new ErrorCode(1_100_006_002, "仓库里还有库存（含锁定/在途），不能删除。请先清空或把库存调拨走");
    ErrorCode WAREHOUSE_DEFAULT_CANNOT_DELETE = new ErrorCode(1_100_006_003, "默认仓库不能删除，请先把其他仓库设为默认");
    /** 删仓库前的单据引用检查：已审核采购单等引用会让单据入库时找不到仓库 */
    ErrorCode WAREHOUSE_IN_USE = new ErrorCode(1_100_006_004,
            "仓库「{}」仍被引用：采购单 {}、销售单 {}、出货单 {}、盘点单 {}、库存流水 {}、批次 {}，不能删除");
    ErrorCode WAREHOUSE_DEPT_NO_PERMISSION = new ErrorCode(1_100_006_005, "无权查看其他门店的仓库");

    // ========== 库存变更 1_100_006_1xx ==========
    ErrorCode STOCK_CHANGE_CONFLICT = new ErrorCode(1_100_006_100, "库存变更冲突：该库存正在被其他人操作，请刷新后重试");
    ErrorCode STOCK_QUANTITY_INVALID = new ErrorCode(1_100_006_101, "数量必须大于 0");
    ErrorCode STOCK_NOT_ENOUGH = new ErrorCode(1_100_006_102, "库存不足：产品编号 {} 当前可用 {}，本次需要 {}");
    ErrorCode STOCK_WAREHOUSE_REQUIRED = new ErrorCode(1_100_006_103, "请选择仓库");
    ErrorCode STOCK_PRODUCT_REQUIRED = new ErrorCode(1_100_006_104, "请选择产品");
    ErrorCode STOCK_TRANSFER_SAME_WAREHOUSE = new ErrorCode(1_100_006_105, "调拨的出库仓与入库仓不能是同一个仓库");
    ErrorCode STOCK_TRANSFER_TARGET_REQUIRED = new ErrorCode(1_100_006_106, "请选择调拨的入库仓库");
    ErrorCode STOCK_PROJECT_REQUIRED = new ErrorCode(1_100_006_107, "领料必须指明所属项目");
    ErrorCode STOCK_COST_PRICE_NEGATIVE = new ErrorCode(1_100_006_108, "成本价不能为负数");
    ErrorCode STOCK_PRODUCT_NOT_EXISTS = new ErrorCode(1_100_006_109, "产品不存在：{}");
    ErrorCode STOCK_PRODUCT_DISABLED = new ErrorCode(1_100_006_110,
            "产品「{}」已停用，不能入库。请先在产品管理里启用，或换一个产品");
    ErrorCode STOCK_BALANCE_NOT_EXISTS = new ErrorCode(1_100_006_111, "库存记录不存在");
    ErrorCode STOCK_ALARM_QTY_INVALID = new ErrorCode(1_100_006_112, "预警线不能为负数");

}
