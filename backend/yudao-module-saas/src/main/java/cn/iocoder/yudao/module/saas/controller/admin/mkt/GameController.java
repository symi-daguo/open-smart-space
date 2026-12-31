/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.mkt;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.saas.controller.admin.mkt.vo.GameVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.mkt.GameActivityDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.mkt.GameDrawDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.mkt.GamePrizeDO;
import cn.iocoder.yudao.module.saas.service.mkt.GameService;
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
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 签到 / 抽奖
 *
 * <p>H5 侧（sign / draw / my-state / public-activity）是匿名接口：
 * 微信里打开的页面没有后台登录态。租户由请求体的 tenantId 带入
 * （与导师评分同一套做法：`@PermitAll` + `@TenantIgnore` + Service 里 TenantUtils.execute）。
 */
@Tag(name = "管理后台 - 签到抽奖")
@RestController
@RequestMapping("/saas/mkt/game")
@Validated
public class GameController {

    @Resource
    private GameService gameService;

    // ==================== 活动 ====================

    @PostMapping("/activity/create")
    @Operation(summary = "创建活动", description = "会自动带一套默认奖品（自绘 SVG，可再改）")
    @PreAuthorize("@ss.hasPermission('saas:mkt:game:manage')")
    public CommonResult<Long> createActivity(@Valid @RequestBody GameVO.ActivitySave reqVO) {
        return success(gameService.createActivity(reqVO));
    }

    @PutMapping("/activity/update")
    @Operation(summary = "更新活动")
    @PreAuthorize("@ss.hasPermission('saas:mkt:game:manage')")
    public CommonResult<Boolean> updateActivity(@Valid @RequestBody GameVO.ActivitySave reqVO) {
        gameService.updateActivity(reqVO);
        return success(true);
    }

    @DeleteMapping("/activity/delete")
    @Operation(summary = "删除活动")
    @PreAuthorize("@ss.hasPermission('saas:mkt:game:manage')")
    public CommonResult<Boolean> deleteActivity(@RequestParam("id") Long id) {
        gameService.deleteActivity(id);
        return success(true);
    }

    @GetMapping("/activity/list")
    @Operation(summary = "活动列表")
    @PreAuthorize("@ss.hasPermission('saas:mkt:game:query')")
    public CommonResult<List<GameActivityDO>> getActivityList() {
        return success(gameService.getActivityList());
    }

    @GetMapping("/activity/get")
    @Operation(summary = "活动详情")
    @PreAuthorize("@ss.hasPermission('saas:mkt:game:query')")
    public CommonResult<GameActivityDO> getActivity(@RequestParam("id") Long id) {
        return success(gameService.getActivity(id));
    }

    @PutMapping("/activity/status")
    @Operation(summary = "开始/结束活动", description = "status：1 进行中 / 2 已结束")
    @PreAuthorize("@ss.hasPermission('saas:mkt:game:manage')")
    public CommonResult<Boolean> updateStatus(@RequestParam("id") Long id,
                                             @RequestParam("status") Integer status) {
        gameService.updateStatus(id, status);
        return success(true);
    }

    // ==================== 奖品 ====================

    @PostMapping("/prize/create")
    @Operation(summary = "新增奖品")
    @PreAuthorize("@ss.hasPermission('saas:mkt:game:manage')")
    public CommonResult<Long> createPrize(@Valid @RequestBody GameVO.PrizeSave reqVO) {
        return success(gameService.createPrize(reqVO));
    }

    @PutMapping("/prize/update")
    @Operation(summary = "更新奖品")
    @PreAuthorize("@ss.hasPermission('saas:mkt:game:manage')")
    public CommonResult<Boolean> updatePrize(@Valid @RequestBody GameVO.PrizeSave reqVO) {
        gameService.updatePrize(reqVO);
        return success(true);
    }

    @DeleteMapping("/prize/delete")
    @Operation(summary = "删除奖品")
    @PreAuthorize("@ss.hasPermission('saas:mkt:game:manage')")
    public CommonResult<Boolean> deletePrize(@RequestParam("id") Long id) {
        gameService.deletePrize(id);
        return success(true);
    }

    @GetMapping("/prize/list")
    @Operation(summary = "奖品列表（含权重与库存，后台用）")
    @PreAuthorize("@ss.hasPermission('saas:mkt:game:query')")
    public CommonResult<List<GamePrizeDO>> getPrizeList(@RequestParam("activityId") Long activityId) {
        return success(gameService.getPrizeList(activityId));
    }

    // ==================== H5（匿名） ====================

    @GetMapping("/public/activity")
    @Operation(summary = "活动公开信息 + 奖品（转盘渲染用）", description = "不返回权重，避免概率被反推")
    @PermitAll
    @TenantIgnore
    public CommonResult<Map<String, Object>> getPublicActivity(@RequestParam("activityId") Long activityId,
                                                              @RequestParam(value = "tenantId", required = false) Long tenantId) {
        return success(gameService.getPublicActivity(activityId, tenantId));
    }

    @PostMapping("/sign")
    @Operation(summary = "签到", description = "一天一次；重复签到返回 alreadySigned=true 而不是报错")
    @PermitAll
    @TenantIgnore
    public CommonResult<GameVO.SignResp> signIn(@Valid @RequestBody GameVO.SignReq reqVO) {
        return success(gameService.signIn(reqVO));
    }

    @PostMapping("/draw")
    @Operation(summary = "抽奖", description = "按权重轮盘；次数与库存都用条件更新扣，不会超发")
    @PermitAll
    @TenantIgnore
    public CommonResult<GameVO.DrawResp> draw(@Valid @RequestBody GameVO.DrawReq reqVO) {
        return success(gameService.draw(reqVO));
    }

    @GetMapping("/my-state")
    @Operation(summary = "我的状态：积分 / 次数 / 今天签没签 / 近期中奖")
    @PermitAll
    @TenantIgnore
    public CommonResult<Map<String, Object>> getMyState(@RequestParam("activityId") Long activityId,
                                                       @RequestParam("openid") String openid) {
        return success(gameService.getMyState(activityId, openid));
    }

    @GetMapping("/draw/list")
    @Operation(summary = "中奖记录（后台大屏滚动用）")
    @PreAuthorize("@ss.hasPermission('saas:mkt:game:query')")
    public CommonResult<List<GameDrawDO>> getDrawList(@RequestParam("activityId") Long activityId,
                                                     @Parameter(description = "条数") @RequestParam(value = "limit", defaultValue = "50") Integer limit) {
        return success(gameService.getDrawList(activityId, limit == null ? 50 : limit));
    }
}
