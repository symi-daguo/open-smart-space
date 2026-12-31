/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.campaign;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.campaign.vo.CampaignPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.campaign.vo.CampaignSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.campaign.vo.OperatingMapRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.campaign.CampaignDO;
import cn.iocoder.yudao.module.saas.service.campaign.CampaignService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/saas/customer/campaign")
public class CampaignController {
    @Resource private CampaignService campaignService;

    @GetMapping("/page")
    @PreAuthorize("@ss.hasPermission('saas:customer:campaign:query')")
    public CommonResult<PageResult<CampaignDO>> page(@Valid CampaignPageReqVO reqVO) {
        return success(campaignService.getPage(reqVO));
    }

    @GetMapping("/get")
    @PreAuthorize("@ss.hasPermission('saas:customer:campaign:query')")
    public CommonResult<CampaignDO> get(@RequestParam("id") Long id) {
        return success(campaignService.get(id));
    }

    @PostMapping("/save")
    @PreAuthorize("@ss.hasPermission('saas:customer:campaign:update')")
    public CommonResult<Long> save(@Valid @RequestBody CampaignSaveReqVO reqVO) {
        return success(campaignService.save(reqVO));
    }

    @DeleteMapping("/delete")
    @PreAuthorize("@ss.hasPermission('saas:customer:campaign:delete')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        campaignService.delete(id);
        return success(true);
    }

    @GetMapping("/operating-map")
    @PreAuthorize("@ss.hasPermission('saas:customer:campaign:query')")
    public CommonResult<List<OperatingMapRespVO>> operatingMap(@RequestParam(value = "deptId", required = false) Long deptId) {
        return success(campaignService.getOperatingMap(deptId));
    }
}
