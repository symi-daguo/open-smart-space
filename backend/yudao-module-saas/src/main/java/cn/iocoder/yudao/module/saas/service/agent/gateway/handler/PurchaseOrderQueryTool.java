/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseOrderPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseOrderRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.purchase.PurchaseOrderService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * purchase.order.query —— 查询采购单（只读，低风险）
 *
 * <p>只到单据头，不带明细行：机器人问「这批到货没」只需要状态与预计到货日，
 * 把几十行明细塞回去只会撑爆上下文，也容易把单价当成售价引用。
 */
@Component
public class PurchaseOrderQueryTool implements AgentToolHandler {

    @Resource
    private PurchaseOrderService purchaseOrderService;

    @Override
    public String toolName() {
        return "purchase.order.query";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        PurchaseOrderPageReqVO reqVO = new PurchaseOrderPageReqVO();
        reqVO.setPageNo(ctx.pageNo(params));
        reqVO.setPageSize(Math.max(1, Math.min(ctx.pageSize(params), 50)));
        reqVO.setOrderNo(ctx.optString(params, "orderNo"));
        reqVO.setSupplierId(ctx.optLong(params, "supplierId"));
        reqVO.setWarehouseId(ctx.optLong(params, "warehouseId"));
        reqVO.setStatus(ctx.optInt(params, "status"));

        PageResult<PurchaseOrderRespVO> page = purchaseOrderService.getPurchaseOrderPage(reqVO);
        List<Map<String, Object>> list = new ArrayList<>(page.getList().size());
        for (PurchaseOrderRespVO order : page.getList()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("orderId", order.getId());
            row.put("orderNo", order.getOrderNo());
            row.put("supplierId", order.getSupplierId());
            row.put("supplierName", order.getSupplierName());
            row.put("warehouseId", order.getWarehouseId());
            row.put("status", order.getStatus());
            row.put("totalAmount", order.getTotalAmount());
            row.put("expectDate", order.getExpectDate());
            row.put("itemCount", order.getItemCount());
            row.put("createTime", order.getCreateTime());
            list.add(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", page.getTotal());
        data.put("pageNo", reqVO.getPageNo());
        data.put("pageSize", reqVO.getPageSize());
        data.put("list", list);

        String paramsText = "purchase.order.query|orderNo=" + reqVO.getOrderNo()
                + "|supplier=" + reqVO.getSupplierId()
                + "|warehouse=" + reqVO.getWarehouseId()
                + "|status=" + reqVO.getStatus();
        return AgentToolResult.ofQuery(data, paramsText);
    }

}