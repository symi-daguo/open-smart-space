/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.review;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.review.ReceptionReviewDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ReceptionReviewMapper extends BaseMapperX<ReceptionReviewDO> {
    default ReceptionReviewDO selectByReceptionId(Long receptionId) {
        return selectOne(new LambdaQueryWrapperX<ReceptionReviewDO>().eq(ReceptionReviewDO::getReceptionId, receptionId));
    }
}
