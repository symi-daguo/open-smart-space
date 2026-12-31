/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.reception;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.*;
import cn.iocoder.yudao.module.saas.service.reception.ReceptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 智能接待工作台")
@RestController
@RequestMapping("/saas/customer/reception")
@Validated
public class ReceptionController {

    @Resource
    private ReceptionService receptionService;

    @PostMapping("/create")
    @Operation(summary = "创建接待登记")
    @PreAuthorize("@ss.hasPermission('saas:customer:create')")
    public CommonResult<Long> createReception(@Valid @RequestBody ReceptionSaveReqVO reqVO) {
        return success(receptionService.createReception(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改接待登记")
    @PreAuthorize("@ss.hasPermission('saas:customer:update')")
    public CommonResult<Boolean> updateReception(@Valid @RequestBody ReceptionSaveReqVO reqVO) {
        receptionService.updateReception(reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除接待登记")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:delete')")
    public CommonResult<Boolean> deleteReception(@RequestParam("id") Long id) {
        receptionService.deleteReception(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得接待登记详情")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:query')")
    public CommonResult<ReceptionRespVO> getReception(@RequestParam("id") Long id) {
        return success(receptionService.getReception(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得接待登记分页")
    @PreAuthorize("@ss.hasPermission('saas:customer:query')")
    public CommonResult<PageResult<ReceptionRespVO>> getReceptionPage(@Valid ReceptionPageReqVO reqVO) {
        return success(receptionService.getReceptionPage(reqVO));
    }

    @GetMapping("/stats")
    @Operation(summary = "获得接待工作台统计")
    @Parameter(name = "deptId", description = "部门编号，不传按当前账号数据范围")
    @PreAuthorize("@ss.hasPermission('saas:customer:query')")
    public CommonResult<ReceptionStatsRespVO> getStats(@RequestParam(value = "deptId", required = false) Long deptId) {
        return success(receptionService.getStats(deptId));
    }

    @GetMapping("/requirement")
    @Operation(summary = "获得接待对应的需求确认单")
    @Parameter(name = "receptionId", description = "接待编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:query')")
    public CommonResult<RequirementRespVO> getRequirement(@RequestParam("receptionId") Long receptionId) {
        return success(receptionService.getRequirement(receptionId));
    }

    @PostMapping("/requirement/save")
    @Operation(summary = "保存需求确认单")
    @PreAuthorize("@ss.hasPermission('saas:customer:update')")
    public CommonResult<RequirementRespVO> saveRequirement(@Valid @RequestBody RequirementSaveReqVO reqVO) {
        return success(receptionService.saveRequirement(reqVO));
    }

    @GetMapping("/transcripts")
    @Operation(summary = "获得接待转写记录列表")
    @Parameter(name = "receptionId", description = "接待编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:query')")
    public CommonResult<List<TranscriptRespVO>> getTranscripts(@RequestParam("receptionId") Long receptionId) {
        return success(receptionService.getTranscripts(receptionId));
    }

    @PostMapping("/transcribe")
    @Operation(summary = "提交接待语音转写（未配置 ASR 或失败时降级为手工补录）")
    @PreAuthorize("@ss.hasPermission('saas:customer:update')")
    public CommonResult<TranscriptRespVO> transcribe(@Valid @RequestBody TranscriptTranscribeReqVO reqVO) {
        return success(receptionService.transcribe(reqVO));
    }

    @PostMapping("/transcribe/upload")
    @Operation(summary = "直接上传音频文件转写（手机采集页 / 管理端文件上传，音频仅内存转发不落盘）")
    @PreAuthorize("@ss.hasPermission('saas:customer:update')")
    public CommonResult<TranscriptRespVO> transcribeUpload(
            @Parameter(description = "接待编号", required = true) @RequestParam("receptionId") Long receptionId,
            @Parameter(description = "音频文件（≤20MB，wav/mp3/m4a/webm 等）", required = true) @RequestParam("file") MultipartFile file,
            @Parameter(description = "录音显示名称（可选）") @RequestParam(value = "audioName", required = false) String audioName,
            @Parameter(description = "摘要（可选）") @RequestParam(value = "summary", required = false) String summary) throws IOException {
        byte[] bytes = file == null ? null : file.getBytes();
        String fileName = file == null ? null : file.getOriginalFilename();
        return success(receptionService.transcribeUpload(receptionId, audioName, summary, fileName, bytes));
    }

    @PutMapping("/transcript/update")
    @Operation(summary = "校对接待转写内容")
    @PreAuthorize("@ss.hasPermission('saas:customer:update')")
    public CommonResult<TranscriptRespVO> updateTranscript(@Valid @RequestBody TranscriptUpdateReqVO reqVO) {
        return success(receptionService.updateTranscript(reqVO));
    }

    @DeleteMapping("/transcript/delete")
    @Operation(summary = "删除接待转写记录")
    @Parameter(name = "id", description = "转写记录编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:delete')")
    public CommonResult<Boolean> deleteTranscript(@RequestParam("id") Long id) {
        receptionService.deleteTranscript(id);
        return success(true);
    }

    @GetMapping("/journey")
    @Operation(summary = "获得客户旅程时间线")
    @Parameter(name = "customerId", description = "客户编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:query')")
    public CommonResult<CustomerJourneyRespVO> getCustomerJourney(@RequestParam("customerId") Long customerId) {
        return success(receptionService.getCustomerJourney(customerId));
    }
}