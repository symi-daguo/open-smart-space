/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.PriceLevelPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.PriceLevelRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.PriceLevelSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductLevelPriceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductLevelPriceSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ResolvedPriceRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.PriceLevelDO;
import cn.iocoder.yudao.module.saas.service.product.PriceLevelService;
import cn.iocoder.yudao.module.saas.service.product.ProductPriceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 价格等级 Controller
 *
 * 权限点拆得比较细：维护「产品 × 等级覆盖价」（price-level:price）能直接改掉别人报价的依据，
 * 和「增删一个等级」不是同一量级的动作，所以单独一个权限。
 */
@Tag(name = "管理后台 - 价格等级")
@RestController
@RequestMapping("/saas/product/price-level")
@Validated
public class PriceLevelController {

    @Resource
    private PriceLevelService priceLevelService;
    @Resource
    private ProductPriceService productPriceService;

    @GetMapping("/page")
    @Operation(summary = "获得价格等级分页")
    @PreAuthorize("@ss.hasPermission('saas:product:price-level:query')")
    public CommonResult<PageResult<PriceLevelRespVO>> getPriceLevelPage(@Valid PriceLevelPageReqVO pageReqVO) {
        PageResult<PriceLevelDO> page = priceLevelService.getPriceLevelPage(pageReqVO);
        PageResult<PriceLevelRespVO> result = BeanUtils.toBean(page, PriceLevelRespVO.class);
        result.getList().forEach(vo -> vo.setStatusLabel(statusLabel(vo.getStatus())));
        return success(result);
    }

    @GetMapping("/list-all-simple")
    @Operation(summary = "获得启用中的价格等级列表", description = "供客户表单、产品表单的下拉使用")
    @PreAuthorize("@ss.hasPermission('saas:product:price-level:query')")
    public CommonResult<List<PriceLevelRespVO>> getSimpleList() {
        List<PriceLevelDO> list = priceLevelService.getEnabledPriceLevelList();
        return success(BeanUtils.toBean(list, PriceLevelRespVO.class));
    }

    @GetMapping("/get")
    @Operation(summary = "获得价格等级")
    @Parameter(name = "id", description = "价格等级编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:product:price-level:query')")
    public CommonResult<PriceLevelRespVO> getPriceLevel(@RequestParam("id") Long id) {
        PriceLevelDO level = priceLevelService.getPriceLevel(id);
        return success(level == null ? null : BeanUtils.toBean(level, PriceLevelRespVO.class));
    }

    @PostMapping("/create")
    @Operation(summary = "创建价格等级")
    @PreAuthorize("@ss.hasPermission('saas:product:price-level:create')")
    public CommonResult<Long> createPriceLevel(@Valid @RequestBody PriceLevelSaveReqVO createReqVO) {
        return success(priceLevelService.createPriceLevel(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改价格等级", description = "改折扣率只影响「没手工覆盖过」的产品，覆盖价原样保留")
    @PreAuthorize("@ss.hasPermission('saas:product:price-level:update')")
    public CommonResult<Boolean> updatePriceLevel(@Valid @RequestBody PriceLevelSaveReqVO updateReqVO) {
        priceLevelService.updatePriceLevel(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除价格等级", description = "被客户或覆盖价引用时不允许删除，请改为停用")
    @Parameter(name = "id", description = "价格等级编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:product:price-level:delete')")
    public CommonResult<Boolean> deletePriceLevel(@RequestParam("id") Long id) {
        priceLevelService.deletePriceLevel(id);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "启用 / 停用价格等级", description = "停用默认等级会顺带摘掉它的默认标记")
    @Parameter(name = "id", description = "价格等级编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:product:price-level:update')")
    public CommonResult<Boolean> updateStatus(@RequestParam("id") Long id,
                                              @RequestParam("status") Integer status) {
        priceLevelService.updatePriceLevelStatus(id, status);
        return success(true);
    }

    // ==================== 产品 × 等级 覆盖价 ====================

    @GetMapping("/product-prices")
    @Operation(summary = "获得某产品在各等级下的价格",
            description = "autoPrice = 折扣率 × 最低零售价；overridePrice 为空表示没手工覆盖，取价按 autoPrice")
    @Parameter(name = "productId", description = "产品编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:product:price-level:query')")
    public CommonResult<List<ProductLevelPriceRespVO>> getProductLevelPrices(@RequestParam("productId") Long productId) {
        return success(priceLevelService.getProductLevelPrices(productId));
    }

    @PutMapping("/product-prices")
    @Operation(summary = "维护某产品的等级覆盖价",
            description = "只提交改动过的行；price 为空表示清除覆盖（回到按折扣率自动算）")
    @PreAuthorize("@ss.hasPermission('saas:product:price-level:price')")
    public CommonResult<Boolean> saveProductLevelPrices(@Valid @RequestBody ProductLevelPriceSaveReqVO reqVO) {
        priceLevelService.saveProductLevelPrices(reqVO);
        return success(true);
    }

    // ==================== 取价 ====================

    @GetMapping("/resolve-price")
    @Operation(summary = "报价取价",
            description = "优先级：客户专属价 > 客户等级价 > 产品等级底价 > 最低零售价 > 市场价；"
                    + "返回值带 ruleCode / ruleName，前端据此显示「来自客户专属价」")
    @Parameter(name = "productId", description = "产品编号", required = true)
    @Parameter(name = "customerId", description = "客户编号，可空（不传则只按产品等级取价）")
    @PreAuthorize("@ss.hasPermission('saas:product:price:resolve')")
    public CommonResult<ResolvedPriceRespVO> resolvePrice(
            @RequestParam("productId") Long productId,
            @RequestParam(value = "customerId", required = false) Long customerId) {
        return success(productPriceService.resolvePrice(productId, customerId));
    }

    private static String statusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return status == PriceLevelDO.STATUS_ENABLED ? "启用" : "停用";
    }

}
