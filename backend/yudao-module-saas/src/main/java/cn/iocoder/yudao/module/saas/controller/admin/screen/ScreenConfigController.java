/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.screen;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.screen.vo.ScreenWidgetSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.screen.ScreenShareTokenDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.screen.ScreenWidgetConfigDO;
import cn.iocoder.yudao.module.saas.dal.mysql.screen.ScreenShareTokenMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.screen.ScreenWidgetConfigMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.Data;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.util.List;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.UPDATE;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.SCREEN_WIDGET_NOT_EXISTS;

/**
 * 大屏组件配置：决定大屏上显示哪些卡片/图表/面板
 *
 * 只有读+改，没有新增/删除：
 * 组件集合是代码里实现好的（energy.power、chart.trend 等），
 * 后台能改的只是「显不显示、叫什么名、排第几」。
 * 允许自由新增一个后台有、前端没实现的 key，只会得到一片空白 —— 没意义。
 */
@Tag(name = "管理后台 - 大屏配置")
@RestController
@RequestMapping("/saas/screen/config")
public class ScreenConfigController {

    @Resource
    private ScreenWidgetConfigMapper widgetMapper;

    @Resource
    private ScreenShareTokenMapper shareTokenMapper;

    /** base62：去掉容易看混的 0/O/1/l/I */
    private static final char[] TOKEN_ALPHABET =
            "23456789abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ".toCharArray();
    private static final int TOKEN_LENGTH = 32;
    private final SecureRandom tokenRandom = new SecureRandom();

    /**
     * 获得当前租户的大屏分享 token
     *
     * 电视频道地址形如 /screen?token=xxx。没有就当场生成一个，
     * 免得「先建 token 再配置大屏」多一步操作。
     */
    @GetMapping("/share-token")
    @Operation(summary = "获得大屏分享 token", description = "不存在时自动生成；电视端 /screen?token=... 使用")
    @PreAuthorize("@ss.hasPermission('saas:screen:config:query')")
    public CommonResult<ShareTokenRespVO> getShareToken() {
        ScreenShareTokenDO token = shareTokenMapper.selectCurrentTenant();
        if (token == null) {
            token = createToken();
        }
        return success(toShareTokenResp(token));
    }

    @PostMapping("/share-token/reset")
    @ApiAccessLog(operateType = UPDATE)
    @Operation(summary = "重置大屏分享 token", description = "旧 token 立即失效，需把新地址重新下发给电视端")
    @PreAuthorize("@ss.hasPermission('saas:screen:config:update')")
    public CommonResult<ShareTokenRespVO> resetShareToken() {
        ScreenShareTokenDO token = shareTokenMapper.selectCurrentTenant();
        if (token == null) {
            token = createToken();
        } else {
            token.setToken(randomToken());
            token.setEnabled(true);
            shareTokenMapper.updateById(token);
        }
        return success(toShareTokenResp(token));
    }

    private ScreenShareTokenDO createToken() {
        ScreenShareTokenDO token = new ScreenShareTokenDO();
        token.setToken(randomToken());
        token.setEnabled(true);
        token.setRemark("大屏免登录访问凭据");
        shareTokenMapper.insert(token);
        return token;
    }

    private String randomToken() {
        StringBuilder sb = new StringBuilder(TOKEN_LENGTH);
        for (int i = 0; i < TOKEN_LENGTH; i++) {
            sb.append(TOKEN_ALPHABET[tokenRandom.nextInt(TOKEN_ALPHABET.length)]);
        }
        return sb.toString();
    }

    private static ShareTokenRespVO toShareTokenResp(ScreenShareTokenDO token) {
        ShareTokenRespVO resp = new ShareTokenRespVO();
        resp.setToken(token.getToken());
        resp.setEnabled(token.getEnabled());
        return resp;
    }

    @GetMapping("/list")
    @Operation(summary = "获得大屏组件配置列表")
    @PreAuthorize("@ss.hasPermission('saas:screen:config:query')")
    public CommonResult<List<ScreenWidgetConfigDO>> getList() {
        return success(widgetMapper.selectAllSorted());
    }

    @PutMapping("/update")
    @Operation(summary = "修改大屏组件配置", description = "只改显示开关、名称、排序")
    @PreAuthorize("@ss.hasPermission('saas:screen:config:update')")
    public CommonResult<Boolean> update(@Valid @RequestBody ScreenWidgetSaveReqVO reqVO) {
        ScreenWidgetConfigDO exists = reqVO.getId() == null ? null : widgetMapper.selectById(reqVO.getId());
        if (exists == null) {
            throw exception(SCREEN_WIDGET_NOT_EXISTS);
        }
        if (reqVO.getLabel() != null) exists.setLabel(reqVO.getLabel());
        if (reqVO.getEnabled() != null) exists.setEnabled(reqVO.getEnabled());
        if (reqVO.getSort() != null) exists.setSort(reqVO.getSort());
        if (reqVO.getConfigJson() != null) exists.setConfigJson(reqVO.getConfigJson());
        widgetMapper.updateById(exists);
        return success(true);
    }

    @Data
    public static class ShareTokenRespVO {
        private String token;
        private Boolean enabled;
    }
}
