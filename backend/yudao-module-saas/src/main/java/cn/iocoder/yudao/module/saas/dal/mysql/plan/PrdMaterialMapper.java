/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PrdMaterialPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PrdMaterialDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface PrdMaterialMapper extends BaseMapperX<PrdMaterialDO> {

    default PageResult<PrdMaterialDO> selectPage(PrdMaterialPageReqVO reqVO) {
        LambdaQueryWrapperX<PrdMaterialDO> wrapper = new LambdaQueryWrapperX<PrdMaterialDO>()
                .likeIfPresent(PrdMaterialDO::getName, reqVO.getName())
                .likeIfPresent(PrdMaterialDO::getModel, reqVO.getModel())
                .eqIfPresent(PrdMaterialDO::getCategory, reqVO.getCategory())
                .eqIfPresent(PrdMaterialDO::getStatus, reqVO.getStatus());
        wrapper.orderByDesc(PrdMaterialDO::getId);
        return selectPage(reqVO, wrapper);
    }
}
