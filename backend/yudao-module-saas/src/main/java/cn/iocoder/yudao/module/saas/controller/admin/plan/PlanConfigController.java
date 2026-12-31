/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanConfigVO;
import cn.iocoder.yudao.module.saas.service.plan.PlanConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 配单配置（「方案里怎么算价格」的规则）
 *
 * 这些值不是摆设：PlanService.calculate 每次算价都会读，
 * 所以改完这里，下一次预览/保存的金额就会变。详见 PlanConfigService。
 */
@Tag(name = "管理后台 - 配单配置")
@RestController
@RequestMapping("/saas/plan/config")
@Validated
public class PlanConfigController {

    @Resource
    private PlanConfigService planConfigService;

    @GetMapping("/get")
    @Operation(summary = "获得配单配置", description = "租户未保存过配置时返回默认值（usingDefault = true）")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PlanConfigVO> getConfig() {
        return success(planConfigService.getConfig());
    }

    @PutMapping("/update")
    @Operation(summary = "保存配单配置", description = "保存后立即影响算价：安装/调试费算法、折扣开关、最低毛利率预警")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> updateConfig(@Valid @RequestBody PlanConfigVO reqVO) {
        planConfigService.updateConfig(reqVO);
        return success(true);
    }
}
