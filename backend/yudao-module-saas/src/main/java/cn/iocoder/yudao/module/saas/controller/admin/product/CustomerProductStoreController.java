/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductImportReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductImportRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductPageRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductSaveReqVO;
import cn.iocoder.yudao.module.saas.service.product.CustomerProductService;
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
 * 客户产品库 Controller
 *
 * 语义：业务员给某个客户单独维护的可用产品清单。客户没有清单时回落到公司产品库，
 * 响应里的 fallback 字段会告诉前端「现在看到的是回落数据」。
 */
@Tag(name = "管理后台 - 客户产品库")
@RestController
@RequestMapping("/saas/product/customer-store")
@Validated
public class CustomerProductStoreController {

    @Resource
    private CustomerProductService customerProductService;

    @GetMapping("/page")
    @Operation(summary = "获得客户产品库分页",
            description = "客户没有专属清单时回落到公司产品库（fallback = true）；有清单则只返回清单内的产品")
    @Parameter(name = "customerId", description = "客户编号，必传", required = true)
    @PreAuthorize("@ss.hasPermission('saas:product:customer-store:query')")
    public CommonResult<CustomerProductPageRespVO> getPage(@Valid CustomerProductPageReqVO pageReqVO) {
        return success(customerProductService.getCustomerProductPage(pageReqVO));
    }

    @GetMapping("/company-candidates")
    @Operation(summary = "获得可导入的公司产品",
            description = "公司产品库（scope = 2）中、尚未加入该客户清单的产品，供导入弹窗勾选")
    @Parameter(name = "customerId", description = "客户编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:product:customer-store:query')")
    public CommonResult<List<CustomerProductRespVO>> getCompanyCandidates(
            @RequestParam("customerId") Long customerId,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "limit", required = false) Integer limit) {
        return success(customerProductService.getCompanyCandidates(customerId, keyword, limit));
    }

    @PostMapping("/create")
    @Operation(summary = "新增客户产品（可带专属价）")
    @PreAuthorize("@ss.hasPermission('saas:product:customer-store:create')")
    public CommonResult<Long> create(@Valid @RequestBody CustomerProductSaveReqVO createReqVO) {
        return success(customerProductService.createCustomerProduct(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改客户产品（专属价 / 推荐 / 排序 / 备注）",
            description = "客户与产品不可更换；换产品请删除后重新新增")
    @PreAuthorize("@ss.hasPermission('saas:product:customer-store:update')")
    public CommonResult<Boolean> update(@Valid @RequestBody CustomerProductSaveReqVO updateReqVO) {
        customerProductService.updateCustomerProduct(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除客户产品")
    @Parameter(name = "id", description = "记录编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:product:customer-store:delete')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        customerProductService.deleteCustomerProduct(id);
        return success(true);
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量删除客户产品")
    @Parameter(name = "ids", description = "记录编号列表", required = true)
    @PreAuthorize("@ss.hasPermission('saas:product:customer-store:delete')")
    public CommonResult<Boolean> deleteList(@RequestParam("ids") List<Long> ids) {
        customerProductService.deleteCustomerProductList(ids);
        return success(true);
    }

    @PostMapping("/import")
    @Operation(summary = "从公司产品库批量导入",
            description = "已在清单里的自动跳过；导入不带专属价（先按等级价跑起来）")
    @PreAuthorize("@ss.hasPermission('saas:product:customer-store:import')")
    public CommonResult<CustomerProductImportRespVO> importFromCompany(
            @Valid @RequestBody CustomerProductImportReqVO reqVO) {
        return success(customerProductService.importFromCompany(reqVO));
    }

}
