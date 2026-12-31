/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ocr.OcrConfirmReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ocr.OcrRecordCreateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ocr.OcrRecordUpdateReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.OcrRecordDO;
import cn.iocoder.yudao.module.saas.service.ocr.OcrService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 票据 OCR 辅助入账")
@RestController
@RequestMapping("/saas/finance/ocr")
@Validated
public class OcrController {

    @Resource private OcrService ocrService;

    @GetMapping("/page")
    @Operation(summary = "获得票据识别记录分页")
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:query')")
    public CommonResult<PageResult<OcrRecordDO>> page(
            @Valid PageParam page,
            @RequestParam(value = "ocrStatus", required = false) Integer ocrStatus,
            @RequestParam(value = "confirmStatus", required = false) Integer confirmStatus,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "deptId", required = false) Long deptId) {
        return success(ocrService.page(page, ocrStatus, confirmStatus, keyword, deptId));
    }

    @GetMapping("/get")
    @Operation(summary = "获得票据识别记录")
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:query')")
    public CommonResult<OcrRecordDO> get(@RequestParam("id") Long id) {
        return success(ocrService.get(id));
    }

    @PostMapping("/recognize")
    @Operation(summary = "提交票据并尝试 OCR 识别（失败自动降级人工录入）")
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:create')")
    public CommonResult<Long> recognize(@Valid @RequestBody OcrRecordCreateReqVO reqVO) {
        return success(ocrService.createAndRecognize(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "人工校正票据字段")
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:update')")
    public CommonResult<Boolean> update(@Valid @RequestBody OcrRecordUpdateReqVO reqVO) {
        ocrService.updateManual(reqVO);
        return success(true);
    }

    @PostMapping("/confirm")
    @Operation(summary = "确认入账并生成收支凭证")
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:create')")
    public CommonResult<Map<String, Object>> confirm(@RequestParam("id") Long id,
                                                     @RequestBody(required = false) OcrConfirmReqVO reqVO) {
        Long voucherId = ocrService.confirmBooking(id, reqVO == null ? new OcrConfirmReqVO() : reqVO);
        return success(Map.of("voucherId", voucherId));
    }
}
