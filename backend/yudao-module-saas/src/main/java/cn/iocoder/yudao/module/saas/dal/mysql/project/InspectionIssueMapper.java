/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.project;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.InspectionIssueDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface InspectionIssueMapper extends BaseMapperX<InspectionIssueDO> {

    default List<InspectionIssueDO> selectListByInspectionId(Long inspectionId) {
        return selectList(new LambdaQueryWrapperX<InspectionIssueDO>()
                .eq(InspectionIssueDO::getInspectionId, inspectionId)
                .orderByAsc(InspectionIssueDO::getId));
    }

}
