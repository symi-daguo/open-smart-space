/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HallCastReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HallCastRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HallConfigSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.HallConfigDO;
import cn.iocoder.yudao.module.saas.service.iot.hall.HallCastService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 展厅投屏演示
 *
 * <p>门店现场用：全屋设计页点场景后，调一次 cast 把电视叫到那个页面并播讲解词，
 * 页面里的动画与设备动作由前端播放器继续推进。
 */
@Tag(name = "管理后台 - 展厅投屏演示")
@RestController
@RequestMapping("/saas/iot/hall")
@Validated
public class HallCastController {

    @Resource
    private HallCastService hallCastService;

    @GetMapping("/config")
    @Operation(summary = "获得展厅投屏配置")
    @PreAuthorize("@ss.hasPermission('saas:iot:hall:query')")
    public CommonResult<HallConfigDO> getConfig() {
        return success(hallCastService.getConfig());
    }

    @PostMapping("/config")
    @Operation(summary = "保存展厅投屏配置", description = "一租户一行，有则更新无则新建")
    @PreAuthorize("@ss.hasPermission('saas:iot:hall:update')")
    public CommonResult<Long> saveConfig(@Valid @RequestBody HallConfigSaveReqVO reqVO) {
        return success(hallCastService.saveConfig(reqVO));
    }

    @PostMapping("/cast")
    @Operation(summary = "投屏演示",
            description = "让电视打开方案演示页（androidtv.adb_command）+ 播报讲解词，两步都通过 HA 下发")
    @PreAuthorize("@ss.hasPermission('saas:iot:hall:cast')")
    public CommonResult<HallCastRespVO> cast(@Valid @RequestBody HallCastReqVO reqVO) {
        return success(hallCastService.cast(reqVO));
    }
}
