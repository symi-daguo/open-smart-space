/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductSaveReqVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.product.ProductService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** product.create —— 新建产品（写，中风险） */
@Component
public class ProductCreateTool implements AgentToolHandler {
    @Resource private ProductService productService;

    @Override public String toolName() { return "product.create"; }

    @Override public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        ProductSaveReqVO req = new ProductSaveReqVO();
        req.setName(ctx.requireString(params, "name"));
        req.setModel(ctx.optString(params, "model"));
        req.setBarcode(ctx.optString(params, "barcode"));
        req.setUnit(ctx.optString(params, "unit"));
        req.setCategoryId(ctx.optLong(params, "categoryId"));
        req.setBrandId(ctx.optLong(params, "brandId"));
        req.setMarketPrice(ctx.optDecimal(params, "marketPrice"));
        req.setCostPrice(ctx.optDecimal(params, "costPrice"));
        req.setMinRetailPrice(ctx.optDecimal(params, "minRetailPrice"));
        req.setIntro(ctx.optString(params, "intro"));
        Long id = productService.createProduct(req);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("productId", id);
        data.put("name", req.getName());
        data.put("model", req.getModel());
        return AgentToolResult.ofWrite(data, id, "product.create|name=" + req.getName() + "|model=" + req.getModel());
    }
}
