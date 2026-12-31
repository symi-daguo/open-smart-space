/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.plan;

import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 方案 → 单据 的反向关联 Mapper（plan_main 的四列 + 项目候选）
 *
 * <h3>为什么不复用 PlanMapper</h3>
 * PlanMapper 那套是给「方案列表 / 成本聚合」用的查询。
 * 这里要的是三条<b>条件更新</b>（幂等闸门），语义完全不同，
 * 而且同一批需求有多个改动并行推进，往共享 Mapper 里追加容易撞车。
 * 单独一个只做四件事的窄接口，边界清楚。
 *
 * <h3>三条 UPDATE 的幂等模型</h3>
 * <pre>
 *   1) claim   : sale_order_no = 'PENDING-&lt;uuid&gt;'  WHERE sale_order_id IS NULL
 *                → 影响 0 行 = 已经有人下过 / 正在下，直接报错，后续一行代码都不执行
 *   2) create  : 调 StockSaleService.createSaleOrder（内部取号 XS…）
 *   3) fill    : sale_order_id / sale_order_no = 真实值 WHERE sale_order_no = token
 *                → 只有抢到 token 的那个事务才能把占位改成真号
 * </pre>
 * 三步在**同一个事务**里：create 抛异常 → claim 一起回滚，占位不会残留。
 * 不用「先建单再反写方案」的顺序：那样并发时第二笔已经建出单了才发现抢不到，
 * 还得回头把多出来的单据作废，补偿路径又长又容易漏。
 *
 * <h3>为什么 SQL 里不写 tenant_id</h3>
 * plan_main / prj_project 都有 DO（PlanDO / ProjectDO 继承 TenantBaseDO），
 * TenantLineInnerInterceptor 会自动补 {@code AND tenant_id = ?}；
 * 手写会变成重复条件（列名歧义）。{@code deleted = 0} 则必须手写 ——
 * 自定义 @Update 不经过 MyBatis-Plus 的逻辑删除。
 */
@Mapper
public interface PlanConvertMapper {

    /** 抢销售单占位：只有 sale_order_id 为空时才会成功 */
    @Update("UPDATE plan_main SET sale_order_no = #{token}, update_time = NOW() "
            + "WHERE id = #{planId} AND deleted = 0 "
            + "AND sale_order_id IS NULL AND (sale_order_no IS NULL OR sale_order_no = '')")
    int claimSaleOrder(@Param("planId") Long planId, @Param("token") String token);

    /** 占位换成真实单号 */
    @Update("UPDATE plan_main SET sale_order_id = #{orderId}, sale_order_no = #{orderNo}, "
            + "update_time = NOW() "
            + "WHERE id = #{planId} AND deleted = 0 AND sale_order_no = #{token}")
    int fillSaleOrder(@Param("planId") Long planId, @Param("token") String token,
                      @Param("orderId") Long orderId, @Param("orderNo") String orderNo);

    /** 抢项目出货单占位 */
    @Update("UPDATE plan_main SET project_out_no = #{token}, update_time = NOW() "
            + "WHERE id = #{planId} AND deleted = 0 "
            + "AND project_out_id IS NULL AND (project_out_no IS NULL OR project_out_no = '')")
    int claimProjectOut(@Param("planId") Long planId, @Param("token") String token);

    @Update("UPDATE plan_main SET project_out_id = #{outId}, project_out_no = #{outNo}, "
            + "update_time = NOW() "
            + "WHERE id = #{planId} AND deleted = 0 AND project_out_no = #{token}")
    int fillProjectOut(@Param("planId") Long planId, @Param("token") String token,
                       @Param("outId") Long outId, @Param("outNo") String outNo);

    /**
     * 方案已关联的项目（prj_project.plan_id = 方案 id）
     *
     * 取多条而不是一条：同一方案开二期、三期是常见情况（客户加建），
     * 前端要让人自己挑；挑不到再由人新建。
     */
    @Select("SELECT * FROM prj_project WHERE deleted = 0 AND plan_id = #{planId} ORDER BY id DESC")
    List<ProjectDO> selectProjectsByPlanId(@Param("planId") Long planId);

    /** 兜底候选：同客户的项目（方案还没建项目、但客户别的方案已经建过） */
    @Select("SELECT * FROM prj_project WHERE deleted = 0 AND customer_id = #{customerId} "
            + "ORDER BY id DESC LIMIT 20")
    List<ProjectDO> selectProjectsByCustomerId(@Param("customerId") Long customerId);

}
