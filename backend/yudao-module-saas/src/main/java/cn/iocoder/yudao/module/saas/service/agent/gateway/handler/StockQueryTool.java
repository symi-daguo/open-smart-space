/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockBalanceDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.stock.StockService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * stock.query —— 查询库存余额（只读，低风险）
 *
 * 只查余额，不查流水：流水一次几千行，agent 拉回去也没法用，
 * 真要核对某笔出入库应该按 bizNo 单独查（后续加 stock.flow 工具，不在本轮范围）。
 *
 * warningOnly=true 时只看低于预警线的，这是补货类 agent 唯一常用的查询。
 */
@Component
public class StockQueryTool implements AgentToolHandler {

    @Resource
    private StockService stockService;

    @Resource
    private ProductMapper productMapper;

    @Override
    public String toolName() {
        return "stock.query";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        StockPageReqVO reqVO = new StockPageReqVO();
        reqVO.setPageNo(ctx.pageNo(params));
        // pageSize 是分页大小，按 schema 向模型声明的上限 50 钳位，不能当批量提交条数校验
        reqVO.setPageSize(Math.max(1, Math.min(ctx.pageSize(params), 50)));
        reqVO.setWarehouseId(ctx.optLong(params, "warehouseId"));
        reqVO.setProductId(ctx.optLong(params, "productId"));
        reqVO.setBatchNo(ctx.optString(params, "batchNo"));
        reqVO.setWarningOnly(ctx.optBool(params, "warningOnly"));

        PageResult<StockBalanceDO> page = stockService.getBalancePage(reqVO);

        // 补产品名：原来只返回 productId，模型回答用户时只能念一串雪花 id
        // （实测问「库存里有哪些产品」，回答是「没有产品查询接口，系统只返回 productId」）。
        // 一次批量查完，避免每条余额单独查产品造成 N+1。
        java.util.Set<Long> productIds = new java.util.HashSet<>();
        for (StockBalanceDO balance : page.getList()) {
            if (balance.getProductId() != null) {
                productIds.add(balance.getProductId());
            }
        }
        Map<Long, ProductDO> productMap = new java.util.HashMap<>();
        if (!productIds.isEmpty()) {
            for (ProductDO product : productMapper.selectBatchIds(productIds)) {
                productMap.put(product.getId(), product);
            }
        }

        List<Map<String, Object>> list = new ArrayList<>(page.getList().size());
        for (StockBalanceDO balance : page.getList()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("balanceId", balance.getId());
            row.put("warehouseId", balance.getWarehouseId());
            row.put("productId", balance.getProductId());
            ProductDO product = productMap.get(balance.getProductId());
            if (product != null) {
                row.put("productName", product.getName());
                row.put("productModel", product.getModel());
                row.put("productBarcode", product.getBarcode());
                row.put("productUnit", product.getUnit());
            }
            row.put("batchNo", balance.getBatchNo());
            row.put("quantity", balance.getQuantity());
            row.put("lockedQty", balance.getLockedQty());
            row.put("availableQty", (balance.getQuantity() == null ? 0 : balance.getQuantity())
                    - (balance.getLockedQty() == null ? 0 : balance.getLockedQty()));
            row.put("alarmQty", balance.getAlarmQty());
            row.put("costPrice", balance.getCostPrice());
            list.add(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", page.getTotal());
        data.put("pageNo", reqVO.getPageNo());
        data.put("pageSize", reqVO.getPageSize());
        data.put("list", list);

        String paramsText = "stock.query|warehouse=" + reqVO.getWarehouseId()
                + "|product=" + reqVO.getProductId()
                + "|batch=" + reqVO.getBatchNo()
                + "|warningOnly=" + reqVO.getWarningOnly();
        return AgentToolResult.ofQuery(data, paramsText);
    }

}
