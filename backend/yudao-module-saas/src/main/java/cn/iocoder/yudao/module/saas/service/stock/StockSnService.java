/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnInboundReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnTraceRespVO;

import java.util.List;

/**
 * SN 序列号台账 Service（prd_product.enable_sn 的实现）
 *
 * 台账本身不写库存 —— 库存只走 {@link StockService} 的公开入口。
 * 所以这里的两个写方法都是「台账 + 库存」的组合动作：
 *   {@link #inbound}  登记 SN 并调 stockIn 入库（管 SN 的产品只有这一条入库路，不录 SN 就入不了库）
 *   {@link #outbound} 校验并标记 SN 已出库，由销售单 / 项目出货单在 stockOut 之后调用
 */
public interface StockSnService {

    /** 1 在库 */
    int STATUS_IN_STOCK = 1;
    /** 2 已出库 */
    int STATUS_OUT = 2;
    /** 3 已退回 */
    int STATUS_RETURNED = 3;
    /** 4 已报废 */
    int STATUS_SCRAPPED = 4;

    /** 出库来源：销售单 */
    int OUT_TYPE_SALE = 1;
    /** 出库来源：项目出货单 */
    int OUT_TYPE_PROJECT = 2;
    /** 出库来源：其他（手工出库等） */
    int OUT_TYPE_OTHER = 3;

    /** 产品是否启用 SN 管理；产品不存在时返回 false（让后续的库存校验去报「产品不存在」） */
    boolean isSnManaged(Long productId);

    /**
     * SN 入库登记：校验 SN 数量 = 入库数量 → 调 stockIn 入库存 → 写 SN 台账
     *
     * 三件事在同一个事务里，任何一步失败整批回滚：
     * 不允许「先入库、后补 SN」——补不上的那批货会变成台账里的黑洞。
     */
    void inbound(StockSnInboundReqVO reqVO);

    /**
     * SN 出库：校验个数与状态，逐条标记「已出库」并记录单据 / 客户 / 项目
     *
     * 不管 SN 的产品直接返回，不报错 —— 调用方（销售/出货）不必自己判断产品类型。
     *
     * @param lineLabel 出错时用来定位的文案，如「第 3 行（智能开关）」
     */
    void outbound(Long warehouseId, Long productId, int quantity, List<String> snCodes,
                  String outBizNo, int outType, Long customerId, Long projectId, String lineLabel);

    PageResult<StockSnRespVO> getSnPage(StockSnPageReqVO reqVO);

    /** SN 追溯：给一个 SN 码，返回它的台账与完整流转（入库 → 出库 → 客户/项目） */
    StockSnTraceRespVO trace(String snCode);

}
