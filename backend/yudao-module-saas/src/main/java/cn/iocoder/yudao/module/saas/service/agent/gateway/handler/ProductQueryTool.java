/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.product.ProductController;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.BrandDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.CategoryDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.product.ProductService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * product.query —— 查询产品（只读，低风险）
 *
 * <p><b>为什么必须有这个工具</b>
 * 方案链的第一环是「拿到 productId」。没有它，模型只能靠名称猜，
 * {@code plan.preview} / {@code plan.create} 全都无从下手 —— 补这条之前
 * 整条方案设计链是断在第一环的。
 *
 * <p><b>为什么走分页而不是 list-all-simple</b>
 * 选品接口返回的是全量简表（默认 200 条，上限 1000），灌给模型会把 context 撑爆，
 * 而模型真正需要的只是「按名称/型号找到那一条」。所以走后台同一个
 * {@code ProductService.getProductPage}，天然继承可见范围（私有 + 本租户公开）过滤。
 *
 * <p><b>成本价与等级基准价</b>
 * 复用与 {@code ProductController} 同一套判定：没有 {@code saas:product:cost} 权限时
 * **整个字段不下发**。返回给模型的 JSON 就是这个用户能看到的版本，
 * 不给「前端遮罩、JSON 里还有数」留口子。
 */
@Component
public class ProductQueryTool implements AgentToolHandler {

    @Resource
    private ProductService productService;

    @Resource
    private PermissionApi permissionApi;

    @Override
    public String toolName() {
        return "product.query";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        ProductPageReqVO reqVO = new ProductPageReqVO();
        reqVO.setPageNo(ctx.pageNo(params));
        // pageSize 是分页大小，不是批量提交条数 —— 走 checkBatch 会被 DEFAULT_MAX_BATCH 卡住，
        // 而 schema 声明的上限是 50，模型按 50 要数据时会莫名报「超过单批上限」
        reqVO.setPageSize(Math.max(1, Math.min(ctx.pageSize(params), 50)));
        reqVO.setName(ctx.optString(params, "name"));
        reqVO.setModel(ctx.optString(params, "model"));
        reqVO.setBarcode(ctx.optString(params, "barcode"));
        reqVO.setCategoryId(ctx.optLong(params, "categoryId"));
        reqVO.setBrandId(ctx.optLong(params, "brandId"));
        reqVO.setStatus(ctx.optInt(params, "status"));
        reqVO.setIsCommon(ctx.optBool(params, "isCommon"));
        reqVO.setScope(ctx.optInt(params, "scope"));

        PageResult<ProductDO> page = productService.getProductPage(reqVO);
        // 取不到调用方身份时按「没有权限」处理：成本价宁可不下发，也不能默认放开
        boolean canViewCost = ctx.getRobotUserId() != null
                && permissionApi.hasAnyPermissions(ctx.getRobotUserId(), ProductController.PERM_PRODUCT_COST);

        Map<Long, String> categoryNames = new HashMap<>();
        Map<Long, String> brandNames = new HashMap<>();
        if (!page.getList().isEmpty()) {
            // 一次全量取类别/品牌名再按 id 匹配，避免逐条查询（N+1）；
            // 两张都是租户自建的小表，代价可以忽略
            for (CategoryDO category : productService.getCategoryList()) {
                categoryNames.put(category.getId(), category.getName());
            }
            for (BrandDO brand : productService.getBrandList()) {
                brandNames.put(brand.getId(), brand.getName());
            }
        }

        List<Map<String, Object>> list = new ArrayList<>(page.getList().size());
        for (ProductDO p : page.getList()) {
            Map<String, Object> row = new LinkedHashMap<>();
            // id 必须给：模型要用它配单，缺了这一行数据对方案链毫无用处
            row.put("id", p.getId());
            row.put("name", p.getName());
            row.put("model", p.getModel());
            row.put("marketPrice", p.getMarketPrice());
            if (canViewCost) {
                row.put("costPrice", p.getCostPrice());
                row.put("minRetailPrice", p.getMinRetailPrice());
            }
            row.put("categoryName", categoryNames.get(p.getCategoryId()));
            row.put("brandName", brandNames.get(p.getBrandId()));
            row.put("unit", p.getUnit());
            row.put("status", p.getStatus());
            row.put("allowDiscount", p.getAllowDiscount());
            list.add(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", page.getTotal());
        data.put("pageNo", reqVO.getPageNo());
        data.put("pageSize", reqVO.getPageSize());
        data.put("costVisible", canViewCost);
        data.put("list", list);

        String paramsText = "product.query|name=" + reqVO.getName()
                + "|model=" + reqVO.getModel()
                + "|barcode=" + reqVO.getBarcode()
                + "|category=" + reqVO.getCategoryId()
                + "|brand=" + reqVO.getBrandId()
                + "|status=" + reqVO.getStatus();
        return AgentToolResult.ofQuery(data, paramsText);
    }
}
