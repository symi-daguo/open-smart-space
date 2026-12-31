/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa.QaArchivePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa.QaArchiveRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa.QaArchiveSaveReqVO;
import cn.iocoder.yudao.module.saas.service.customer.QaArchiveService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 客户问答归档")
@RestController
@RequestMapping("/saas/customer/qa-archive")
@Validated
public class QaArchiveController {

    @Resource
    private QaArchiveService qaArchiveService;

    @GetMapping("/page")
    @Operation(summary = "获得客户问答归档分页", description = "按客户/项目/接待/来源/关键词筛选；按当前账号数据范围收束")
    @PreAuthorize("@ss.hasPermission('saas:customer:query')")
    public CommonResult<PageResult<QaArchiveRespVO>> getPage(@Valid QaArchivePageReqVO reqVO) {
        return success(qaArchiveService.page(reqVO));
    }

    @PostMapping("/create")
    @Operation(summary = "新增客户问答归档（手工登记）")
    @PreAuthorize("@ss.hasPermission('saas:customer:update')")
    public CommonResult<Long> create(@Valid @RequestBody QaArchiveSaveReqVO reqVO) {
        return success(qaArchiveService.create(reqVO, QaArchiveService.SOURCE_MANUAL,
                SecurityFrameworkUtils.getLoginUserId()));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除客户问答归档")
    @Parameter(name = "id", description = "归档编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:delete')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        qaArchiveService.delete(id);
        return success(true);
    }
}