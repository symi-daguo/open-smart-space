/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.campaign;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.campaign.vo.CampaignPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.campaign.vo.CampaignSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.campaign.vo.OperatingMapRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.campaign.CampaignDO;

import java.util.List;

public interface CampaignService {
    PageResult<CampaignDO> getPage(CampaignPageReqVO reqVO);
    CampaignDO get(Long id);
    Long save(CampaignSaveReqVO reqVO);
    void delete(Long id);
    List<OperatingMapRespVO> getOperatingMap(Long requestDeptId);
}
