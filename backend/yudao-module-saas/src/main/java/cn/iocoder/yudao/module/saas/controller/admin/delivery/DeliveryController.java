/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.delivery;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.delivery.vo.DeliveryCheckSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.delivery.DeliveryCheckDO;
import cn.iocoder.yudao.module.saas.service.delivery.DeliveryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 项目交付清单")
@RestController
@RequestMapping("/saas/project/delivery")
@Validated
public class DeliveryController {

    @Resource private DeliveryService deliveryService;

    @GetMapping("/page")
    @Operation(summary = "获得交付清单分页")
    @PreAuthorize("@ss.hasPermission('saas:project:acceptance:query')")
    public CommonResult<PageResult<DeliveryCheckDO>> page(
            @Valid PageParam page,
            @RequestParam(value = "projectId", required = false) Long projectId,
            @RequestParam(value = "phase", required = false) Integer phase,
            @RequestParam(value = "status", required = false) Integer status,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "deptId", required = false) Long deptId) {
        return success(deliveryService.page(page, projectId, phase, status, keyword, deptId));
    }

    @GetMapping("/get")
    @PreAuthorize("@ss.hasPermission('saas:project:acceptance:query')")
    public CommonResult<DeliveryCheckDO> get(@RequestParam("id") Long id) {
        return success(deliveryService.get(id));
    }

    @GetMapping("/stats")
    @PreAuthorize("@ss.hasPermission('saas:project:acceptance:query')")
    public CommonResult<Map<String, Object>> stats(@RequestParam(value = "projectId", required = false) Long projectId) {
        return success(deliveryService.stats(projectId));
    }

    @PostMapping("/save")
    @Operation(summary = "新增或修改交付清单")
    @PreAuthorize("@ss.hasPermission('saas:project:acceptance:create')")
    public CommonResult<Long> save(@Valid @RequestBody DeliveryCheckSaveReqVO reqVO) {
        return success(deliveryService.save(reqVO));
    }

    @PutMapping("/complete")
    @Operation(summary = "完成交付清单")
    @PreAuthorize("@ss.hasPermission('saas:project:acceptance:update')")
    public CommonResult<Boolean> complete(@Parameter(name = "id") @RequestParam("id") Long id) {
        deliveryService.complete(id);
        return success(true);
    }

    @DeleteMapping("/delete")
    @PreAuthorize("@ss.hasPermission('saas:project:acceptance:delete')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        deliveryService.delete(id);
        return success(true);
    }
}
