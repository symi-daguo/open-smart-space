/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanMaterialDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface PlanMaterialMapper extends BaseMapperX<PlanMaterialDO> {

    default List<PlanMaterialDO> selectListByPlanId(Long planId) {
        return selectList(new LambdaQueryWrapperX<PlanMaterialDO>()
                .eq(PlanMaterialDO::getPlanId, planId)
                .orderByAsc(PlanMaterialDO::getId));
    }

    /**
     * 按方案清空材料明细
     *
     * 这里走 MP 的 delete(wrapper) —— 因为 plan_material 有 deleted 列（继承 TenantBaseDO），
     * MP 会把它做成逻辑删除（UPDATE deleted = 1），与无 deleted 列的 plan_item 物理删不同。
     * 不要改成手写 DELETE：那会绕过逻辑删除，历史行再也查不回来。
     */
    default void deleteByPlanId(Long planId) {
        delete(new LambdaQueryWrapperX<PlanMaterialDO>()
                .eq(PlanMaterialDO::getPlanId, planId));
    }

    default Long selectCountByMaterialId(Long materialId) {
        return selectCount(new LambdaQueryWrapperX<PlanMaterialDO>()
                .eq(PlanMaterialDO::getMaterialId, materialId));
    }
}
