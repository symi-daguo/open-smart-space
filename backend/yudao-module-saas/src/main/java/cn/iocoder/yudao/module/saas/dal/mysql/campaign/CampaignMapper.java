/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.campaign;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.campaign.vo.CampaignPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.campaign.CampaignDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface CampaignMapper extends BaseMapperX<CampaignDO> {
    default PageResult<CampaignDO> selectPage(CampaignPageReqVO reqVO) {
        LambdaQueryWrapperX<CampaignDO> w = new LambdaQueryWrapperX<CampaignDO>()
                .likeIfPresent(CampaignDO::getName, reqVO.getName())
                .eqIfPresent(CampaignDO::getChannel, reqVO.getChannel())
                .eqIfPresent(CampaignDO::getStatus, reqVO.getStatus())
                .eqIfPresent(CampaignDO::getDeptId, reqVO.getDeptId())
                .orderByDesc(CampaignDO::getId);
        return selectPage(reqVO, w);
    }
    default long countByDept(Long deptId) {
        LambdaQueryWrapperX<CampaignDO> w = new LambdaQueryWrapperX<CampaignDO>().eq(CampaignDO::getDeptId, deptId);
        return selectCount(w);
    }
}
