/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanShareDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface PlanShareMapper extends BaseMapperX<PlanShareDO> {

    /**
     * 按 token 查分享记录 —— 这是分享页唯一的入口查询
     *
     * <p><b>为什么用原生 SQL</b>：分享页是<b>未登录</b>访问的，
     * 没有租户上下文，租户拦截器补不出 {@code tenant_id = ?}，
     * 用 wrapper 查会一个都查不到（或者被当成 tenant_id = 0 而漏掉真实数据）。
     * 所以这里手写条件，由调用方用 {@code TenantUtils.executeIgnore(...)} 包一层，
     * 拿到记录后再用它自己的 {@code tenantId} 做后续查询。
     *
     * <p><b>为什么手写 deleted = 0</b>：{@code @TableLogic} 对原生 SQL 不生效。
     * 注意这里必须是整数 0 —— 参考全项目约定：逻辑删除列是 smallint 不是 boolean
     * （全局 logic-not-delete-value = 0 会被当字面量拼进 SQL，boolean 列会报类型错）。
     * 漏掉这一句，撤销过的（软删的）分享链接还能打开。
     */
    @Select("SELECT * FROM plan_share WHERE token = #{token} AND deleted = 0 LIMIT 1")
    PlanShareDO selectByTokenIgnoreTenant(@Param("token") String token);

    /** 某方案下的分享记录（管理端列表，走租户拦截器即可） */
    default List<PlanShareDO> selectListByPlanId(Long planId) {
        return selectList(new LambdaQueryWrapperX<PlanShareDO>()
                .eq(PlanShareDO::getPlanId, planId)
                .orderByDesc(PlanShareDO::getId));
    }

    /**
     * 访问计数 +1
     *
     * <p>用一条 UPDATE 原子累加，不用「查出来 +1 再写回」：
     * 同一个链接被转发到业主群后可能同时被点开，读改写会丢计数。
     */
    @Update("UPDATE plan_share SET view_count = view_count + 1, last_view_time = now() "
            + "WHERE id = #{id} AND deleted = 0")
    int increaseViewCount(@Param("id") Long id);

    default void deleteByPlanId(Long planId) {
        delete(new LambdaQueryWrapperX<PlanShareDO>()
                .eq(PlanShareDO::getPlanId, planId));
    }
}
