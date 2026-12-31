/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseOrderSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseOrderDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseRequisitionDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseRequisitionItemDO;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseOrderMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseRequisitionItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseRequisitionMapper;
import cn.iocoder.yudao.module.saas.enums.PurchaseApprovalActionEnum;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.PurchaseExtraErrorCode.REQUISITION_CONVERT_FAILED;
import static cn.iocoder.yudao.module.saas.enums.PurchaseExtraErrorCode.REQUISITION_ITEM_EMPTY;

/**
 * 要货单 → 采购单 的转换
 *
 * 单独一个类，因为它是唯一一处「跨模块」的动作：要货单模块调用采购单模块建单。
 * 放在 Service 里会让「采购单怎么建、明细怎么映射、单号怎么回写」和状态机混在一起，
 * 而这块恰恰是最需要单独验证的部分（它决定需求有没有真的变成采购）。
 *
 * 状态占位（3 → 5）由调用方先做：抢占失败就不该进来，这是并发的唯一闸门。
 */
@Slf4j
@Component
public class PurchaseRequisitionConvertHelper {

    @Resource
    private PurchaseRequisitionMapper reqMapper;
    @Resource
    private PurchaseRequisitionItemMapper itemMapper;
    @Resource
    private PurchaseOrderMapper orderMapper;
    @Resource
    private PurchaseOrderService purchaseOrderService;
    @Resource
    private PurchaseApprovalLogHelper approvalLogHelper;

    /** 调用前必须已校验：状态为已通过、供应商已填、归部门非空 */
    public Long convert(PurchaseRequisitionDO req) {
        List<PurchaseRequisitionItemDO> items = itemMapper.selectListByReqId(req.getId());
        if (items.isEmpty()) {
            throw exception(REQUISITION_ITEM_EMPTY);
        }

        PurchaseOrderSaveReqVO orderReq = new PurchaseOrderSaveReqVO();
        orderReq.setDeptId(req.getDeptId());
        orderReq.setSupplierId(req.getSupplierId());
        // 入库仓不在这里定：要货单说「项目要什么料」，进哪个仓是采购到货时的事
        orderReq.setExpectDate(req.getRequireDate());
        orderReq.setRemark("由要货单 " + req.getReqNo() + " 转入");
        List<PurchaseOrderSaveReqVO.Item> orderItems = new ArrayList<>(items.size());
        for (PurchaseRequisitionItemDO item : items) {
            PurchaseOrderSaveReqVO.Item line = new PurchaseOrderSaveReqVO.Item();
            line.setProductId(item.getProductId());
            line.setQuantity(item.getQuantity());
            // 期望单价作为采购单价初值，采购员谈判后可在采购单里改
            line.setPrice(item.getExpectPrice());
            line.setRemark(item.getRemark());
            orderItems.add(line);
        }
        orderReq.setItems(orderItems);

        Long orderId = purchaseOrderService.createPurchaseOrder(orderReq);
        PurchaseOrderDO order = orderMapper.selectById(orderId);
        if (order == null || order.getOrderNo() == null) {
            throw exception(REQUISITION_CONVERT_FAILED, "采购单创建后读取不到单号");
        }
        // 回写来源单号：库存流水里只有采购单号，靠这一列才能追到「哪个项目提的需求」
        reqMapper.bindSourceNoToOrder(orderId, req.getReqNo());

        PurchaseRequisitionDO updateObj = new PurchaseRequisitionDO();
        updateObj.setId(req.getId());
        updateObj.setConvertedOrderNo(order.getOrderNo());
        updateObj.setConvertedTime(LocalDateTime.now());
        reqMapper.updateById(updateObj);

        approvalLogHelper.write(PurchaseApprovalActionEnum.DOC_REQUISITION, req.getId(), req.getReqNo(),
                PurchaseApprovalActionEnum.CONVERT, "生成采购单 " + order.getOrderNo());
        log.info("[convert][要货单 {} 已转采购单 {}]", req.getReqNo(), order.getOrderNo());
        return orderId;
    }

}
