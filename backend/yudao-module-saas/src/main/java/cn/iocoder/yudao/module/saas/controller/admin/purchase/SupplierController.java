/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.SupplierPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.SupplierSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.SupplierDO;
import cn.iocoder.yudao.module.saas.service.purchase.SupplierService;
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

@Tag(name = "管理后台 - 采购供应商")
@RestController
@RequestMapping("/saas/purchase/supplier")
@Validated
public class SupplierController {

    @Resource
    private SupplierService supplierService;

    @PostMapping("/create")
    @Operation(summary = "创建供应商")
    @PreAuthorize("@ss.hasPermission('saas:purchase-supplier:create')")
    public CommonResult<Long> createSupplier(@Valid @RequestBody SupplierSaveReqVO createReqVO) {
        return success(supplierService.createSupplier(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改供应商")
    @PreAuthorize("@ss.hasPermission('saas:purchase-supplier:update')")
    public CommonResult<Boolean> updateSupplier(@Valid @RequestBody SupplierSaveReqVO updateReqVO) {
        supplierService.updateSupplier(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除供应商", description = "已被采购单引用的供应商不允许删除，请改为停用")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-supplier:delete')")
    public CommonResult<Boolean> deleteSupplier(@RequestParam("id") Long id) {
        supplierService.deleteSupplier(id);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "供应商停用/启用", description = "status：0 合作中 1 已停用")
    @PreAuthorize("@ss.hasPermission('saas:purchase-supplier:disable')")
    public CommonResult<Boolean> updateSupplierStatus(@RequestParam("id") Long id,
                                                     @RequestParam("status") Integer status) {
        supplierService.updateSupplierStatus(id, status);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得供应商")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-supplier:query')")
    public CommonResult<SupplierDO> getSupplier(@RequestParam("id") Long id) {
        return success(supplierService.getSupplier(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得供应商分页")
    @PreAuthorize("@ss.hasPermission('saas:purchase-supplier:query')")
    public CommonResult<PageResult<SupplierDO>> getSupplierPage(@Valid SupplierPageReqVO pageReqVO) {
        return success(supplierService.getSupplierPage(pageReqVO));
    }

    @GetMapping("/list-all-simple")
    @Operation(summary = "获得供应商精简列表", description = "只返回合作中的，供采购单下拉选择")
    @PreAuthorize("@ss.hasPermission('saas:purchase-supplier:query')")
    public CommonResult<List<SupplierDO>> getSimpleSupplierList() {
        return success(supplierService.getSimpleSupplierList());
    }
}
