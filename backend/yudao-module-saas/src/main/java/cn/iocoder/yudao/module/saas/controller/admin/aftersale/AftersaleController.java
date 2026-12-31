/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.aftersale;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleActionReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleConfigRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleConfigSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleLogRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersalePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleStatRespVO;
import cn.iocoder.yudao.module.saas.service.aftersale.AftersaleConfigService;
import cn.iocoder.yudao.module.saas.service.aftersale.AftersaleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 售后工单 Controller
 *
 * 状态流转拆成 7 个独立接口（assign / accept / arrive / finish / close / reject / cancel），
 * 不做成 update-status?id=&status=：每个动作带的字段不同，权限点也不同 ——
 * 师傅只能 accept / arrive / finish，店长才能 assign / close。合并入口会把这些差异抹平。
 */
@Tag(name = "管理后台 - 售后工单")
@RestController
@RequestMapping("/saas/aftersale")
@Validated
public class AftersaleController {

    @Resource
    private AftersaleService aftersaleService;
    @Resource
    private AftersaleConfigService aftersaleConfigService;

    // ==================== 工单 ====================

    @PostMapping("/create")
    @Operation(summary = "创建售后工单", description = "工单号系统生成，初始状态固定为 1 待派单")
    @PreAuthorize("@ss.hasPermission('saas:aftersale:create')")
    public CommonResult<Long> createAftersale(@Valid @RequestBody AftersaleSaveReqVO createReqVO) {
        return success(aftersaleService.createAftersale(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改售后工单", description = "只有待派单的工单可以改")
    @PreAuthorize("@ss.hasPermission('saas:aftersale:update')")
    public CommonResult<Boolean> updateAftersale(@Valid @RequestBody AftersaleSaveReqVO updateReqVO) {
        aftersaleService.updateAftersale(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除售后工单", description = "逻辑删除；流转日志保留")
    @Parameter(name = "id", description = "工单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:aftersale:delete')")
    public CommonResult<Boolean> deleteAftersale(@RequestParam("id") Long id) {
        aftersaleService.deleteAftersale(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得售后工单详情")
    @Parameter(name = "id", description = "工单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:aftersale:query')")
    public CommonResult<AftersaleRespVO> getAftersale(@RequestParam("id") Long id) {
        return success(aftersaleService.getAftersale(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得售后工单分页")
    @PreAuthorize("@ss.hasPermission('saas:aftersale:query')")
    public CommonResult<PageResult<AftersaleRespVO>> getAftersalePage(@Valid AftersalePageReqVO pageReqVO) {
        return success(aftersaleService.getAftersalePage(pageReqVO));
    }

    @PostMapping("/assign")
    @Operation(summary = "派单", description = "1 待派单 → 2 待接收，必须指定处理人")
    @PreAuthorize("@ss.hasPermission('saas:aftersale:assign')")
    public CommonResult<Boolean> assign(@Valid @RequestBody AftersaleActionReqVO reqVO) {
        aftersaleService.assignAftersale(reqVO);
        return success(true);
    }

    @PostMapping("/accept")
    @Operation(summary = "接单", description = "2 待接收 → 3 服务中，只有被派单的人能接")
    @PreAuthorize("@ss.hasPermission('saas:aftersale:accept')")
    public CommonResult<Boolean> accept(@Valid @RequestBody AftersaleActionReqVO reqVO) {
        aftersaleService.acceptAftersale(reqVO.getId());
        return success(true);
    }

    @PostMapping("/arrive")
    @Operation(summary = "到达现场", description = "3 服务中 → 3 服务中，只回填上门时间")
    @PreAuthorize("@ss.hasPermission('saas:aftersale:accept')")
    public CommonResult<Boolean> arrive(@Valid @RequestBody AftersaleActionReqVO reqVO) {
        aftersaleService.arriveAftersale(reqVO.getId());
        return success(true);
    }

    @PostMapping("/finish")
    @Operation(summary = "完成工单", description = "3 服务中 → 4 已完成，必须填解决方式与费用")
    @PreAuthorize("@ss.hasPermission('saas:aftersale:finish')")
    public CommonResult<Boolean> finish(@Valid @RequestBody AftersaleActionReqVO reqVO) {
        aftersaleService.finishAftersale(reqVO);
        return success(true);
    }

    @PostMapping("/close")
    @Operation(summary = "关单", description = "4 已完成 → 5 已关单")
    @PreAuthorize("@ss.hasPermission('saas:aftersale:close')")
    public CommonResult<Boolean> close(@Valid @RequestBody AftersaleActionReqVO reqVO) {
        aftersaleService.closeAftersale(reqVO.getId());
        return success(true);
    }

    @PostMapping("/reject")
    @Operation(summary = "退回", description = "2/3 → 1 待派单，清空处理人")
    @PreAuthorize("@ss.hasAnyPermissions('saas:aftersale:accept', 'saas:aftersale:assign')")
    public CommonResult<Boolean> reject(@Valid @RequestBody AftersaleActionReqVO reqVO) {
        aftersaleService.rejectAftersale(reqVO);
        return success(true);
    }

    @PostMapping("/cancel")
    @Operation(summary = "取消工单", description = "1/2 → 0 已取消")
    @PreAuthorize("@ss.hasAnyPermissions('saas:aftersale:update', 'saas:aftersale:assign')")
    public CommonResult<Boolean> cancel(@Valid @RequestBody AftersaleActionReqVO reqVO) {
        aftersaleService.cancelAftersale(reqVO);
        return success(true);
    }

    @GetMapping("/log")
    @Operation(summary = "获得工单流转日志", description = "时间轴按发生顺序正序返回")
    @Parameter(name = "ticketId", description = "工单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:aftersale:query')")
    public CommonResult<List<AftersaleLogRespVO>> getLogList(@RequestParam("ticketId") Long ticketId) {
        return success(aftersaleService.getLogList(ticketId));
    }

    @GetMapping("/stat")
    @Operation(summary = "售后工单统计", description = "待派单/待接收/服务中/已完成/总数/今日新增")
    @PreAuthorize("@ss.hasPermission('saas:aftersale:stat')")
    public CommonResult<AftersaleStatRespVO> getStat() {
        return success(aftersaleService.getStat());
    }

    // ==================== 售后类型 ====================

    @GetMapping("/type/list")
    @Operation(summary = "获得售后类型列表", description = "下拉与类型管理页共用，按 sort 升序")
    @PreAuthorize("@ss.hasAnyPermissions('saas:aftersale:query', 'saas:aftersale:type')")
    public CommonResult<List<AftersaleConfigRespVO>> getTypeList() {
        return success(aftersaleConfigService.getTypeList());
    }

    @PostMapping("/type/create")
    @Operation(summary = "新增售后类型")
    @PreAuthorize("@ss.hasPermission('saas:aftersale:type')")
    public CommonResult<Long> createType(@Valid @RequestBody AftersaleConfigSaveReqVO reqVO) {
        return success(aftersaleConfigService.createType(reqVO));
    }

    @PutMapping("/type/update")
    @Operation(summary = "修改售后类型")
    @PreAuthorize("@ss.hasPermission('saas:aftersale:type')")
    public CommonResult<Boolean> updateType(@Valid @RequestBody AftersaleConfigSaveReqVO reqVO) {
        aftersaleConfigService.updateType(reqVO);
        return success(true);
    }

    @DeleteMapping("/type/delete")
    @Operation(summary = "删除售后类型", description = "被工单引用时只允许停用")
    @Parameter(name = "id", description = "类型编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:aftersale:type')")
    public CommonResult<Boolean> deleteType(@RequestParam("id") Long id) {
        aftersaleConfigService.deleteType(id);
        return success(true);
    }

    // ==================== 解决方式 ====================

    @GetMapping("/solution/list")
    @Operation(summary = "获得解决方式列表", description = "下拉与解决方式管理页共用，按 sort 升序")
    @PreAuthorize("@ss.hasAnyPermissions('saas:aftersale:query', 'saas:aftersale:solution')")
    public CommonResult<List<AftersaleConfigRespVO>> getSolutionList() {
        return success(aftersaleConfigService.getSolutionList());
    }

    @PostMapping("/solution/create")
    @Operation(summary = "新增解决方式")
    @PreAuthorize("@ss.hasPermission('saas:aftersale:solution')")
    public CommonResult<Long> createSolution(@Valid @RequestBody AftersaleConfigSaveReqVO reqVO) {
        return success(aftersaleConfigService.createSolution(reqVO));
    }

    @PutMapping("/solution/update")
    @Operation(summary = "修改解决方式")
    @PreAuthorize("@ss.hasPermission('saas:aftersale:solution')")
    public CommonResult<Boolean> updateSolution(@Valid @RequestBody AftersaleConfigSaveReqVO reqVO) {
        aftersaleConfigService.updateSolution(reqVO);
        return success(true);
    }

    @DeleteMapping("/solution/delete")
    @Operation(summary = "删除解决方式", description = "被工单引用时只允许停用")
    @Parameter(name = "id", description = "解决方式编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:aftersale:solution')")
    public CommonResult<Boolean> deleteSolution(@RequestParam("id") Long id) {
        aftersaleConfigService.deleteSolution(id);
        return success(true);
    }

}
