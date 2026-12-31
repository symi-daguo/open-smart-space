/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductScopeUpdateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductScopeUpdateRespVO;
import cn.iocoder.yudao.module.saas.service.product.CompanyProductStoreService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 公司产品库 Controller
 *
 * 不新开表，复用 prd_product.scope（1 私有 / 2 公司公开）。
 * 这个入口只解决两件事：单独一个「公开产品」列表页；批量把产品在公开/私有之间搬。
 */
@Tag(name = "管理后台 - 公司产品库")
@RestController
@RequestMapping("/saas/product/company-store")
@Validated
public class CompanyProductStoreController {

    @Resource
    private CompanyProductStoreService companyProductStoreService;

    @GetMapping("/page")
    @Operation(summary = "获得公司产品库分页", description = "只列 scope = 2 的产品；成本价与等级基准价不下发")
    @PreAuthorize("@ss.hasPermission('saas:product:company-store:query')")
    public CommonResult<PageResult<ProductRespVO>> getPage(@Valid ProductPageReqVO pageReqVO) {
        return success(companyProductStoreService.getCompanyProductPage(pageReqVO));
    }

    @PutMapping("/update-scope")
    @Operation(summary = "批量设为公开 / 私有",
            description = "设为公开仅平台管理员可操作；设为私有时若产品已被客户产品库引用会被拦截，"
                    + "错误信息里会列出引用的客户")
    @PreAuthorize("@ss.hasPermission('saas:product:company-store:scope')")
    public CommonResult<ProductScopeUpdateRespVO> updateScope(
            @Valid @RequestBody ProductScopeUpdateReqVO reqVO) {
        return success(companyProductStoreService.updateScope(reqVO));
    }

}
