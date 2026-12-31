/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.reception;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.ReceptionReviewSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.review.ReceptionReviewDO;
import cn.iocoder.yudao.module.saas.service.reception.ReceptionReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 接待复盘")
@RestController
@RequestMapping("/saas/customer/reception/review")
@Validated
public class ReceptionReviewController {

    @Resource private ReceptionReviewService reviewService;

    @GetMapping("/get")
    @Operation(summary = "获得接待复盘")
    @PreAuthorize("@ss.hasPermission('saas:customer:query')")
    public CommonResult<ReceptionReviewDO> get(@RequestParam("receptionId") Long receptionId) {
        return success(reviewService.getByReceptionId(receptionId));
    }

    @PostMapping("/save")
    @Operation(summary = "保存接待复盘与跟进任务")
    @PreAuthorize("@ss.hasPermission('saas:customer:update')")
    public CommonResult<Long> save(@Valid @RequestBody ReceptionReviewSaveReqVO reqVO) {
        return success(reviewService.saveReview(reqVO));
    }

    @PutMapping("/task/complete")
    @Operation(summary = "完成复盘跟进任务")
    @PreAuthorize("@ss.hasPermission('saas:customer:update')")
    public CommonResult<Boolean> complete(@Parameter(name = "id") @RequestParam("id") Long id) {
        reviewService.completeTask(id);
        return success(true);
    }
}
