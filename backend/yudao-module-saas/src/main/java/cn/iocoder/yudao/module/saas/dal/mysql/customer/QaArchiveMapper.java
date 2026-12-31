/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.customer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa.QaArchivePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.QaArchiveDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface QaArchiveMapper extends BaseMapperX<QaArchiveDO> {

    default PageResult<QaArchiveDO> selectPage(QaArchivePageReqVO reqVO) {
        LambdaQueryWrapperX<QaArchiveDO> wrapper = new LambdaQueryWrapperX<QaArchiveDO>()
                .eqIfPresent(QaArchiveDO::getCustomerId, reqVO.getCustomerId())
                .eqIfPresent(QaArchiveDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(QaArchiveDO::getReceptionId, reqVO.getReceptionId())
                .eqIfPresent(QaArchiveDO::getSource, reqVO.getSource());
        if (reqVO.getKeyword() != null && !reqVO.getKeyword().isBlank()) {
            String kw = reqVO.getKeyword().trim();
            wrapper.and(w -> w.like(QaArchiveDO::getQuestion, kw).or().like(QaArchiveDO::getAnswer, kw));
        }
        DeptScopeUtils.applyDeptScope(wrapper, QaArchiveDO::getDeptId, reqVO.getDeptId());
        wrapper.orderByDesc(QaArchiveDO::getCreateTime).orderByDesc(QaArchiveDO::getId);
        return selectPage(reqVO, wrapper);
    }
}