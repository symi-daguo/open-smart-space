/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.scoring;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoreSubmitReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoringEventRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoringEventSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoringResultRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoringSessionRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoringSessionSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.scoring.ScoreRecordDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.scoring.ScoringDrawDO;
import cn.iocoder.yudao.module.saas.service.scoring.ScoringService;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 导师评分
 *
 * <p>业务说明见 {@code docs/plan/主站导师打分小程序-完整工作流程图.md}。
 * 除 {@link #submitScore} 外都走后台权限；提交打分是小程序匿名调用，用 {@code @PermitAll} 放行，
 * 安全边界靠「窗口是否开启 + openid 一人一场一票 + 库上唯一索引」三重约束。
 */
@Tag(name = "管理后台 - 导师评分")
@RestController
@RequestMapping("/saas/scoring")
@Validated
public class ScoringController {

    @Resource
    private ScoringService scoringService;

    // ==================== 活动 ====================

    @PostMapping("/event/create")
    @Operation(summary = "创建评分活动")
    @PreAuthorize("@ss.hasPermission('saas:scoring:manage')")
    public CommonResult<Long> createEvent(@Valid @RequestBody ScoringEventSaveReqVO reqVO) {
        return success(scoringService.createEvent(reqVO));
    }

    @PutMapping("/event/update")
    @Operation(summary = "更新评分活动")
    @PreAuthorize("@ss.hasPermission('saas:scoring:manage')")
    public CommonResult<Boolean> updateEvent(@Valid @RequestBody ScoringEventSaveReqVO reqVO) {
        scoringService.updateEvent(reqVO);
        return success(true);
    }

    @DeleteMapping("/event/delete")
    @Operation(summary = "删除评分活动")
    @PreAuthorize("@ss.hasPermission('saas:scoring:manage')")
    public CommonResult<Boolean> deleteEvent(@RequestParam("id") Long id) {
        scoringService.deleteEvent(id);
        return success(true);
    }

    @GetMapping("/event/list")
    @Operation(summary = "获得评分活动列表")
    @PreAuthorize("@ss.hasPermission('saas:scoring:query')")
    public CommonResult<List<ScoringEventRespVO>> getEventList() {
        return success(scoringService.getEventList());
    }

    @PutMapping("/event/start")
    @Operation(summary = "开始活动", description = "草稿 → 进行中")
    @PreAuthorize("@ss.hasPermission('saas:scoring:manage')")
    public CommonResult<Boolean> startEvent(@RequestParam("id") Long id) {
        scoringService.startEvent(id);
        return success(true);
    }

    // ==================== 场次 ====================

    @PostMapping("/session/create")
    @Operation(summary = "创建评分场次", description = "选了排课课次会自动带出讲师")
    @PreAuthorize("@ss.hasPermission('saas:scoring:manage')")
    public CommonResult<Long> createSession(@Valid @RequestBody ScoringSessionSaveReqVO reqVO) {
        return success(scoringService.createSession(reqVO));
    }

    @PutMapping("/session/update")
    @Operation(summary = "更新评分场次")
    @PreAuthorize("@ss.hasPermission('saas:scoring:manage')")
    public CommonResult<Boolean> updateSession(@Valid @RequestBody ScoringSessionSaveReqVO reqVO) {
        scoringService.updateSession(reqVO);
        return success(true);
    }

    @DeleteMapping("/session/delete")
    @Operation(summary = "删除评分场次")
    @PreAuthorize("@ss.hasPermission('saas:scoring:manage')")
    public CommonResult<Boolean> deleteSession(@RequestParam("id") Long id) {
        scoringService.deleteSession(id);
        return success(true);
    }

    @GetMapping("/session/list")
    @Operation(summary = "获得场次列表（含剩余秒数与票数）")
    @PreAuthorize("@ss.hasPermission('saas:scoring:query')")
    public CommonResult<List<ScoringSessionRespVO>> getSessionList(@RequestParam("eventId") Long eventId) {
        return success(scoringService.getSessionList(eventId));
    }

    @GetMapping("/session/public")
    @Operation(summary = "公开查场次（H5 打分页）", description = "只回导师名/剩余秒数/状态，不回票数")
    @PermitAll
    @TenantIgnore
    public CommonResult<ScoringSessionRespVO> getPublicSession(@RequestParam("sessionId") Long sessionId,
                                                              @RequestParam(value = "tenantId", required = false) Long tenantId,
                                                              @RequestParam(value = "openid", required = false) String openid) {
        return success(scoringService.getPublicSession(sessionId, tenantId, openid));
    }

    @PutMapping("/session/open")
    @Operation(summary = "开启打分窗口", description = "开始计时，窗口长度取活动的 scoreSeconds（默认 120 秒）")
    @PreAuthorize("@ss.hasPermission('saas:scoring:manage')")
    public CommonResult<Boolean> openScoring(@RequestParam("id") Long id) {
        scoringService.openScoring(id);
        return success(true);
    }

    @PutMapping("/session/close")
    @Operation(summary = "关闭打分窗口", description = "倒计时没到也可以手动关；关了就永久不能补打")
    @PreAuthorize("@ss.hasPermission('saas:scoring:manage')")
    public CommonResult<Boolean> closeScoring(@RequestParam("id") Long id) {
        scoringService.closeScoring(id);
        return success(true);
    }

    // ==================== 打分 ====================

    @PostMapping("/score/submit")
    @Operation(summary = "提交打分（小程序）",
            description = "匿名可调用。窗口已关、或同一 openid 已投过本场，都会被拒")
    @PermitAll
    // 小程序不带 tenant-id 头，租户拦截器会在进方法前就报「请求的租户标识未传递」。
    // 与第三方 Webhook 回调同一场景，用 @TenantIgnore 跳过，租户由请求体带入后在 Service 里显式进上下文
    @TenantIgnore
    public CommonResult<Long> submitScore(@Valid @RequestBody ScoreSubmitReqVO reqVO) {
        return success(scoringService.submitScore(reqVO));
    }

    @GetMapping("/score/list")
    @Operation(summary = "获得某场的打分记录")
    @PreAuthorize("@ss.hasPermission('saas:scoring:query')")
    public CommonResult<List<ScoreRecordDO>> getScoreList(@RequestParam("sessionId") Long sessionId) {
        return success(scoringService.getScoreList(sessionId));
    }

    @PutMapping("/score/invalidate")
    @Operation(summary = "作废一条打分", description = "机械清洗之外的例外处理，必须写原因")
    @PreAuthorize("@ss.hasPermission('saas:scoring:manage')")
    public CommonResult<Boolean> invalidateScore(@RequestParam("id") Long id,
                                                @RequestParam(value = "reason", required = false) String reason) {
        scoringService.invalidateScore(id, reason);
        return success(true);
    }

    // ==================== 抽奖 ====================

    @PostMapping("/draw")
    @Operation(summary = "开奖", description = "从本场有效打分名单里随机抽一位；未到场弃奖后可再抽")
    @PreAuthorize("@ss.hasPermission('saas:scoring:manage')")
    public CommonResult<ScoringDrawDO> draw(@RequestParam("sessionId") Long sessionId,
                                           @RequestParam(value = "prizeName", required = false) String prizeName) {
        return success(scoringService.draw(sessionId, prizeName));
    }

    @PutMapping("/draw/confirm")
    @Operation(summary = "确认中奖人是否到场", description = "arrived=true 发奖；false 弃奖，可重新开奖")
    @PreAuthorize("@ss.hasPermission('saas:scoring:manage')")
    public CommonResult<ScoringDrawDO> confirmDraw(@RequestParam("id") Long id,
                                                  @RequestParam("arrived") boolean arrived,
                                                  @RequestParam(value = "remark", required = false) String remark) {
        // 弃奖时会自动重抽，把新中奖记录回给前端直接刷新弹窗
        return success(scoringService.confirmDraw(id, arrived, remark));
    }

    @GetMapping("/draw/list")
    @Operation(summary = "获得某场的抽奖记录")
    @PreAuthorize("@ss.hasPermission('saas:scoring:query')")
    public CommonResult<List<ScoringDrawDO>> getDrawList(@RequestParam("sessionId") Long sessionId) {
        return success(scoringService.getDrawList(sessionId));
    }

    @GetMapping("/draw/screen")
    @Operation(summary = "大屏转盘数据（免登录）",
            description = "只回本场昵称名单与最新中奖人，供投屏页面渲染转盘；不含 openid 与分数")
    @PermitAll
    @TenantIgnore
    public CommonResult<java.util.Map<String, Object>> getDrawScreen(
            @RequestParam("sessionId") Long sessionId,
            @RequestParam(value = "tenantId", required = false) Long tenantId) {
        return success(scoringService.getDrawScreen(sessionId, tenantId));
    }

    // ==================== 结算 ====================

    @PostMapping("/settle")
    @Operation(summary = "结算活动并生成榜单",
            description = "按讲师合并票 → 基准 N 取有票者最低票数 → 剔除差额低分票 → 总分降序排名。可重复执行")
    @PreAuthorize("@ss.hasPermission('saas:scoring:manage')")
    public CommonResult<List<ScoringResultRespVO>> settle(@RequestParam("eventId") Long eventId) {
        return success(scoringService.settle(eventId));
    }

    @GetMapping("/result/list")
    @Operation(summary = "获得榜单")
    @PreAuthorize("@ss.hasPermission('saas:scoring:query')")
    public CommonResult<List<ScoringResultRespVO>> getResultList(@RequestParam("eventId") Long eventId) {
        return success(scoringService.getResultList(eventId));
    }
}
