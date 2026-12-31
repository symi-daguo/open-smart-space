/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.verify;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.saas.controller.admin.verify.vo.VerifyVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.verify.VerifyBatchDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.verify.VerifyCodeDO;
import cn.iocoder.yudao.module.saas.service.verify.VerifyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 核销码
 *
 * <p>`/consume` 是匿名接口（现场扫码端没有后台登录态），
 * 与导师评分同一套做法：`@PermitAll` + `@TenantIgnore` + Service 里 TenantUtils.execute。
 */
@Tag(name = "管理后台 - 核销码")
@RestController
@RequestMapping("/saas/verify")
@Validated
public class VerifyController {

    @Resource
    private VerifyService verifyService;

    @PostMapping("/batch/generate")
    @Operation(summary = "生成核销码批次", description = "单次 1~10000 个，8 位大写字母+数字")
    @PreAuthorize("@ss.hasPermission('saas:mkt:verify:manage')")
    public CommonResult<Long> generate(@Valid @RequestBody VerifyVO.GenerateReq reqVO) {
        return success(verifyService.generate(reqVO));
    }

    @GetMapping("/batch/list")
    @Operation(summary = "批次列表")
    @PreAuthorize("@ss.hasPermission('saas:mkt:verify:query')")
    public CommonResult<List<VerifyBatchDO>> getBatchList() {
        return success(verifyService.getBatchList());
    }

    @GetMapping("/code/list")
    @Operation(summary = "某个批次的全部核销码")
    @PreAuthorize("@ss.hasPermission('saas:mkt:verify:query')")
    public CommonResult<List<VerifyCodeDO>> getCodeList(@RequestParam("batchId") Long batchId) {
        return success(verifyService.getCodeList(batchId));
    }

    @GetMapping("/statistics")
    @Operation(summary = "统计：总数 / 已核销 / 未使用 / 已作废")
    @PreAuthorize("@ss.hasPermission('saas:mkt:verify:query')")
    public CommonResult<Map<String, Object>> statistics(@RequestParam("batchId") Long batchId) {
        return success(verifyService.statistics(batchId));
    }

    @PostMapping("/consume")
    @Operation(summary = "核销（扫码端）", description = "原子核销；重复扫同一个码只有第一次成功")
    @PermitAll
    @TenantIgnore
    public CommonResult<VerifyVO.ConsumeResp> consume(@Valid @RequestBody VerifyVO.ConsumeReq reqVO) {
        return success(verifyService.consume(reqVO));
    }

    @PutMapping("/code/invalidate")
    @Operation(summary = "作废")
    @PreAuthorize("@ss.hasPermission('saas:mkt:verify:manage')")
    public CommonResult<Boolean> invalidate(@RequestParam("id") Long id) {
        verifyService.invalidate(id);
        return success(true);
    }

    @PutMapping("/code/reset")
    @Operation(summary = "重置为未使用", description = "现场核错了、需要重新发放时用")
    @PreAuthorize("@ss.hasPermission('saas:mkt:verify:manage')")
    public CommonResult<Boolean> reset(@RequestParam("id") Long id) {
        verifyService.reset(id);
        return success(true);
    }

    @DeleteMapping("/code/delete")
    @Operation(summary = "删除单个码")
    @PreAuthorize("@ss.hasPermission('saas:mkt:verify:manage')")
    public CommonResult<Boolean> deleteCode(@RequestParam("id") Long id) {
        verifyService.deleteCode(id);
        return success(true);
    }

    @DeleteMapping("/batch/delete")
    @Operation(summary = "删除批次（连同其下所有码）")
    @PreAuthorize("@ss.hasPermission('saas:mkt:verify:manage')")
    public CommonResult<Boolean> deleteBatch(@RequestParam("batchId") Long batchId) {
        verifyService.deleteBatch(batchId);
        return success(true);
    }
}
