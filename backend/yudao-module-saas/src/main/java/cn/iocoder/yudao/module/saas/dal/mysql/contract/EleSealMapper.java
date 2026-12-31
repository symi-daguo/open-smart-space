/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.contract;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleSealDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface EleSealMapper extends BaseMapperX<EleSealDO> {

    /**
     * 印章全量列表
     *
     * 印章数量是个位数到十几个，不分页：前端是一个横向卡片墙，分页反而要点两次。
     * 排序按「默认章在前 → 新建在前」，与卡片墙的视觉顺序一致。
     */
    default List<EleSealDO> selectListOrderByDefault() {
        return selectList(new LambdaQueryWrapperX<EleSealDO>()
                .eq(EleSealDO::getEnabled, 1)
                .orderByDesc(EleSealDO::getDefaultFlag)
                .orderByDesc(EleSealDO::getId));
    }

    /** 当前默认章；没有配置过默认章时返回 null（签署接口要求显式传 sealId，不依赖默认章） */
    default EleSealDO selectDefault() {
        return selectLastOne(new LambdaQueryWrapperX<EleSealDO>()
                .eq(EleSealDO::getEnabled, 1)
                .eq(EleSealDO::getDefaultFlag, 1));
    }

}
