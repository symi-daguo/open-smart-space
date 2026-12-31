/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.brand;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.brand.vo.BrandConfigRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.brand.vo.BrandConfigSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.brand.BrandConfigDO;
import cn.iocoder.yudao.module.saas.service.brand.BrandConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 品牌配置
 *
 * get 接口**免登录**（在 yudao.security.permit-all_urls 里放行）：
 * 登录页也要显示品牌名与 Logo，没登录就调不到的话只能写死，那就失去白标的意义了。
 * 租户隔离靠请求头 tenant-id，前端 axios 全局带上。
 */
@Tag(name = "管理后台 - 品牌配置")
@RestController
@RequestMapping("/saas/brand")
@Validated
public class BrandConfigController {

    @Resource
    private BrandConfigService brandConfigService;

    @GetMapping("/get")
    @Operation(summary = "获得品牌配置", description = "免登录可访问，供登录页与全站标题使用")
    public CommonResult<BrandConfigRespVO> getBrandConfig() {
        BrandConfigDO config = brandConfigService.getBrandConfig();
        return success(BeanUtils.toBean(config, BrandConfigRespVO.class));
    }

    @PutMapping("/update")
    @Operation(summary = "保存品牌配置")
    @PreAuthorize("@ss.hasPermission('saas:brand:update')")
    public CommonResult<Boolean> saveBrandConfig(@Valid @RequestBody BrandConfigSaveReqVO reqVO) {
        brandConfigService.saveBrandConfig(reqVO);
        return success(true);
    }

    @PutMapping("/reset")
    @Operation(summary = "恢复默认品牌", description = "重置名称、标语、配色与文案，保留已上传的 Logo 与背景图")
    @PreAuthorize("@ss.hasPermission('saas:brand:update')")
    public CommonResult<Boolean> resetBrandConfig() {
        brandConfigService.resetBrandConfig();
        return success(true);
    }
}
