/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.edu;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.edu.clazz.vo.EduClassPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduClassDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface EduClassMapper extends BaseMapperX<EduClassDO> {

    default PageResult<EduClassDO> selectPage(EduClassPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<EduClassDO>()
                .likeIfPresent(EduClassDO::getName, reqVO.getName())
                .eqIfPresent(EduClassDO::getCourseId, reqVO.getCourseId())
                .eqIfPresent(EduClassDO::getTeacherId, reqVO.getTeacherId())
                .eqIfPresent(EduClassDO::getStatus, reqVO.getStatus())
                .orderByDesc(EduClassDO::getId));
    }
}
