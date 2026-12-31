/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.aftersale;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.aftersale.AftersaleLogDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface AftersaleLogMapper extends BaseMapperX<AftersaleLogDO> {

    /** 时间轴按发生顺序正序，前端直接渲染「创建 → 派单 → 接单 → 上门 → 完成」 */
    default List<AftersaleLogDO> selectListByTicketId(Long ticketId) {
        return selectList(new LambdaQueryWrapperX<AftersaleLogDO>()
                .eq(AftersaleLogDO::getTicketId, ticketId)
                .orderByAsc(AftersaleLogDO::getId));
    }

}
