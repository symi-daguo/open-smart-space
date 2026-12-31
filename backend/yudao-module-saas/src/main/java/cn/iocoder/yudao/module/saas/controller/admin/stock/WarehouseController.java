/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.WarehousePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.WarehouseSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.WarehouseDO;
import cn.iocoder.yudao.module.saas.service.stock.WarehouseService;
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

@Tag(name = "管理后台 - 仓库")
@RestController
@RequestMapping("/saas/stock/warehouse")
@Validated
public class WarehouseController {

    @Resource
    private WarehouseService warehouseService;

    @GetMapping("/page")
    @Operation(summary = "获得仓库分页")
    @PreAuthorize("@ss.hasPermission('saas:stock:warehouse:query')")
    public CommonResult<PageResult<WarehouseDO>> getWarehousePage(@Valid WarehousePageReqVO pageReqVO) {
        return success(warehouseService.getWarehousePage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得仓库")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:stock:warehouse:query')")
    public CommonResult<WarehouseDO> getWarehouse(@RequestParam("id") Long id) {
        return success(warehouseService.getWarehouse(id));
    }

    @GetMapping("/list-all-simple")
    @Operation(summary = "获得仓库精简列表", description = "供入库/出库/调拨表单的下拉使用")
    @PreAuthorize("@ss.hasPermission('saas:stock:warehouse:query')")
    public CommonResult<List<WarehouseDO>> getWarehouseSimpleList() {
        return success(warehouseService.getWarehouseList());
    }

    @PostMapping("/create")
    @Operation(summary = "创建仓库")
    @PreAuthorize("@ss.hasPermission('saas:stock:warehouse:create')")
    public CommonResult<Long> createWarehouse(@Valid @RequestBody WarehouseSaveReqVO createReqVO) {
        return success(warehouseService.createWarehouse(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改仓库")
    @PreAuthorize("@ss.hasPermission('saas:stock:warehouse:update')")
    public CommonResult<Boolean> updateWarehouse(@Valid @RequestBody WarehouseSaveReqVO updateReqVO) {
        warehouseService.updateWarehouse(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除仓库")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:stock:warehouse:delete')")
    public CommonResult<Boolean> deleteWarehouse(@RequestParam("id") Long id) {
        warehouseService.deleteWarehouse(id);
        return success(true);
    }

    @PutMapping("/set-default")
    @Operation(summary = "设为默认仓库", description = "会把其他仓库的默认标记清掉，全租户只保留一个默认仓")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:stock:warehouse:update')")
    public CommonResult<Boolean> setDefaultWarehouse(@RequestParam("id") Long id) {
        warehouseService.setDefaultWarehouse(id);
        return success(true);
    }

}
