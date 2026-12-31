/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanConfigDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface PlanConfigMapper extends BaseMapperX<PlanConfigDO> {

    /**
     * 取本租户的配置行（租户拦截器会自动补 tenant_id，这里不要手写）
     *
     * 刻意不用 selectOne(wrapper)：MP 3.5.17 的 selectOne 走 selectCursor，
     * 在 PG 上会拿到已关闭的 statement（同 ProductMapper#selectByBarcode 的坑）。
     * 用 selectList + LIMIT 1 从根上避开。
     */
    default PlanConfigDO selectConfig() {
        List<PlanConfigDO> list = selectList(new LambdaQueryWrapperX<PlanConfigDO>()
                .orderByAsc(PlanConfigDO::getId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }
}
