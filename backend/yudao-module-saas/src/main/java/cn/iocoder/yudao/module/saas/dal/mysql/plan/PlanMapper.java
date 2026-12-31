/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanCostRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDeliveryRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface PlanMapper extends BaseMapperX<PlanDO> {

    default PageResult<PlanDO> selectPage(PlanPageReqVO reqVO) {
        LambdaQueryWrapperX<PlanDO> wrapper = new LambdaQueryWrapperX<PlanDO>()
                .likeIfPresent(PlanDO::getName, reqVO.getName())
                .likeIfPresent(PlanDO::getProjectName, reqVO.getProjectName())
                .likeIfPresent(PlanDO::getPlanNo, reqVO.getPlanNo())
                .eqIfPresent(PlanDO::getCustomerId, reqVO.getCustomerId())
                .eqIfPresent(PlanDO::getStatus, reqVO.getStatus())
                // 模板不是方案：模板管理有自己的页面（/plan/template），
                // 不排除的话「存为模板」之后方案列表里会多出一条同样的单子，
                // 选方案的弹窗（如方案配材）里也会混进模板
                .eq(PlanDO::getIsTemplate, Boolean.FALSE);
        // 部门范围改成「本部门 + 所有下级」：组织树落地后，总部账号必须能看到下级门店的方案，
        // 单个 eq 只能看到本级。展开逻辑统一收在 DeptScopeUtils。
        DeptScopeUtils.applyDeptScope(wrapper, PlanDO::getDeptId, reqVO.getDeptId());
        wrapper.orderByDesc(PlanDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /**
     * 取当天已用的最大方案号（只要 id 与 plan_no 两列）
     *
     * 编号必须「取最大值 + 1」而不是「数行数 + 1」：行数会被删除、软删影响，
     * 删一个再建一个就会拿到已经用过的号 —— 线上已经撞过 12 个 FA2026102800007。
     *
     * 调用方要套 TenantUtils.executeIgnore()：plan_no 是按天全局递增的，
     * 各租户各自算最大号，跨租户照样会撞。
     */
    default PlanDO selectLastByPlanNoPrefix(String prefix) {
        LambdaQueryWrapperX<PlanDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(PlanDO::getId, PlanDO::getPlanNo);
        wrapper.likeRight(PlanDO::getPlanNo, prefix);
        wrapper.orderByDesc(PlanDO::getPlanNo);
        wrapper.last("LIMIT 1");
        List<PlanDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

    // ==================== 签约联动 ====================

    /**
     * 项目签约完成时把方案推进到「已签约」
     *
     * 条件 {@code status < target} 保证只前进不后退：
     * 方案已经施工中(4)/已完工(5)时不会被一次补签拉回 3。
     */
    default int updateStatusIfBelow(Long planId, Integer targetStatus) {
        if (planId == null || targetStatus == null) {
            return 0;
        }
        return update(null, new LambdaUpdateWrapper<PlanDO>()
                .eq(PlanDO::getId, planId)
                .lt(PlanDO::getStatus, targetStatus)
                .set(PlanDO::getStatus, targetStatus));
    }

    /**
     * 回填 A 侧 AI 方案对接字段（v1.2.0 B-1）。
     *
     * <p>只更新 ai_ext_plan_id / ai_cover_url / ai_synced_at 与 update_time，不覆盖方案其它列；
     * 用 LambdaUpdateWrapper 走既有租户拦截器自动补 tenant_id。
     */
    default int updateAiSync(Long planId, String extPlanId, String coverUrl, LocalDateTime syncedAt) {
        return update(null, new LambdaUpdateWrapper<PlanDO>()
                .eq(PlanDO::getId, planId)
                .set(PlanDO::getAiExtPlanId, extPlanId)
                .set(PlanDO::getAiCoverUrl, coverUrl)
                .set(PlanDO::getAiSyncedAt, syncedAt)
                .set(PlanDO::getUpdateTime, syncedAt));
    }

    // ==================== 成本核算 ====================
    //
    // 两条硬约束：
    //  1. 成本必须**一条 SQL 聚合出来**。逐个方案回查明细再 SUM 就是 N+1，
    //     一页 20 个方案 = 21 次往返。
    //  2. 这段 SQL 由 Service 套在 TenantUtils.executeIgnore() 里执行，
    //     因为公开产品（scope = 2）属于平台租户，租户拦截器会把它们过滤掉。
    //     代价是拦截器也不会再帮忙补 tenant_id —— 所以下面每一处 tenant_id、
    //     每一处 deleted = 0 都是手写的，改这段 SQL 时不要顺手删。

    /** 成本合计：Σ 成本价 × 数量（赠品同样计入） */
    String COST_SUM_EXPR =
            "COALESCE(SUM(CASE WHEN prd.id IS NULL THEN 0 "
                    + "ELSE COALESCE(prd.cost_price, 0) * i.quantity END), 0)";

    /**
     * 成本价未维护（缺失或为 0）的明细行数
     *
     * 注意 `&lt;=` 是 XML 转义：整段 SQL 会被 XMLLanguageDriver 当 XML 解析，
     * 直接写 `<` 会在解析阶段就报「元素内容不合法」，MyBatis 会把它还原成 `<=` 再发给 PG。
     */
    String STALE_COUNT_EXPR =
            "COALESCE(SUM(CASE WHEN prd.id IS NULL OR COALESCE(prd.cost_price, 0) &lt;= 0 "
                    + "THEN 1 ELSE 0 END), 0)";

    /**
     * 明细 + 产品左连接。
     *
     * prd_product 的可见性条件必须写在 ON 里：写进 WHERE 会把「没有成本数据」的
     * 方案整行过滤掉（LEFT JOIN 退化成 INNER JOIN）。成本按 0 计、行还留着，
     * 才能让人看到「这个方案的成本是没维护的」。
     *
     * 顺带一句：plan_item 表本身没有 deleted 列（明细是随方案整体替换的），
     * 所以这里只带 tenant_id；prd_product 有逻辑删除，必须显式 deleted = 0。
     */
    String COST_JOIN =
            " LEFT JOIN plan_item i ON i.plan_id = p.id AND i.tenant_id = #{tenantId}"
                    + " LEFT JOIN prd_product prd ON prd.id = i.product_id AND prd.deleted = 0"
                    + " AND (prd.tenant_id = #{tenantId} OR prd.scope = 2)";

    @Select({"<script>",
            "SELECT p.id AS plan_id, p.plan_no AS plan_no, p.name AS plan_name,",
            "       p.project_name AS project_name, p.discount AS discount,",
            "       p.customer_id AS customer_id, p.status AS status, p.create_time AS create_time,",
            "       p.total_amount AS total_amount, p.final_amount AS final_amount,",
            // 注意：这里的 cost_amount 是**列别名**，不是 plan_main 的列。
            // 它接的是上面 COST_SUM_EXPR 实时算出来的成本，映射到 PlanCostRespVO.costAmount。
            // 表上那一列已经改名成 cost_amount_deprecated（见 plan-cost-schema.sql），
            // 以后 grep cost_amount 看到这一行不要以为没删干净。
            "       " + COST_SUM_EXPR + " AS cost_amount,",
            "       " + STALE_COUNT_EXPR + " AS stale_count",
            "  FROM plan_main p",
            COST_JOIN,
            " WHERE p.deleted = 0 AND p.tenant_id = #{tenantId}",
            // 模板不是方案：不排除的话模板会进列表、进毛利统计、进选方案弹窗
            "   AND p.is_template = FALSE",
            // 部门范围：不传（null / 空）表示不限，只有超管会走到这一步；
            // 不写这段的话，任何拿到 saas:plan:cost 权限的人改一下 deptId 就能读全租户的成本与毛利率
            "<if test='deptIds != null and deptIds.size() > 0'>",
            "   AND p.dept_id IN",
            "   <foreach collection='deptIds' item='deptId' open='(' separator=',' close=')'>#{deptId}</foreach>",
            "</if>",
            "<if test='customerId != null'> AND p.customer_id = #{customerId}</if>",
            "<if test='name != null and name != \"\"'> AND p.name LIKE '%' || #{name} || '%'</if>",
            "<if test='planNo != null and planNo != \"\"'> AND p.plan_no LIKE '%' || #{planNo} || '%'</if>",
            "<if test='projectName != null and projectName != \"\"'>"
                    + " AND p.project_name LIKE '%' || #{projectName} || '%'</if>",
            "<if test='status != null'> AND p.status = #{status}</if>",
            "<if test='startTime != null'> AND p.create_time &gt;= #{startTime}</if>",
            "<if test='endTime != null'> AND p.create_time &lt; #{endTime}</if>",
            " GROUP BY p.id, p.plan_no, p.name, p.project_name, p.discount, p.customer_id,",
            "          p.status, p.create_time, p.total_amount, p.final_amount",
            // 排序字段只能是白名单枚举，绝不能把前端字符串拼进 SQL
            "<choose>",
            "  <when test=\"sortBy == 'grossRate'\">",
            "    ORDER BY CASE WHEN p.final_amount &gt; 0",
            "                  THEN (p.final_amount - " + COST_SUM_EXPR + ") / p.final_amount",
            "                  ELSE -1 END ASC, p.id DESC",
            "  </when>",
            "  <when test=\"sortBy == 'grossProfit'\">",
            "    ORDER BY (p.final_amount - " + COST_SUM_EXPR + ") ASC, p.id DESC",
            "  </when>",
            "  <otherwise> ORDER BY p.id DESC </otherwise>",
            "</choose>",
            " LIMIT #{limit} OFFSET #{offset}",
            "</script>"})
    List<PlanCostRespVO> selectCostRows(@Param("tenantId") Long tenantId,
                                        @Param("deptIds") List<Long> deptIds,
                                        @Param("customerId") Long customerId,
                                        @Param("name") String name,
                                        @Param("planNo") String planNo,
                                        @Param("projectName") String projectName,
                                        @Param("status") Integer status,
                                        @Param("startTime") LocalDateTime startTime,
                                        @Param("endTime") LocalDateTime endTime,
                                        @Param("sortBy") String sortBy,
                                        @Param("limit") Integer limit,
                                        @Param("offset") Integer offset);

    /** 与上面同一套筛选条件，只数方案条数 */
    @Select({"<script>",
            "SELECT COUNT(*) FROM plan_main p",
            " WHERE p.deleted = 0 AND p.tenant_id = #{tenantId}",
            "   AND p.is_template = FALSE",
            "<if test='deptIds != null and deptIds.size() > 0'>",
            "   AND p.dept_id IN",
            "   <foreach collection='deptIds' item='deptId' open='(' separator=',' close=')'>#{deptId}</foreach>",
            "</if>",
            "<if test='customerId != null'> AND p.customer_id = #{customerId}</if>",
            "<if test='name != null and name != \"\"'> AND p.name LIKE '%' || #{name} || '%'</if>",
            "<if test='planNo != null and planNo != \"\"'> AND p.plan_no LIKE '%' || #{planNo} || '%'</if>",
            "<if test='projectName != null and projectName != \"\"'>"
                    + " AND p.project_name LIKE '%' || #{projectName} || '%'</if>",
            "<if test='status != null'> AND p.status = #{status}</if>",
            "<if test='startTime != null'> AND p.create_time &gt;= #{startTime}</if>",
            "<if test='endTime != null'> AND p.create_time &lt; #{endTime}</if>",
            "</script>"})
    Long selectCostCount(@Param("tenantId") Long tenantId,
                         @Param("deptIds") List<Long> deptIds,
                         @Param("customerId") Long customerId,
                         @Param("name") String name,
                         @Param("planNo") String planNo,
                         @Param("projectName") String projectName,
                         @Param("status") Integer status,
                         @Param("startTime") LocalDateTime startTime,
                         @Param("endTime") LocalDateTime endTime);

    // ==================== 交付概览 ====================

    /**
     * 交付概览的筛选条件
     *
     * <p>抽成常量是因为下面「取数据」和「数条数」必须用**完全一致**的条件。
     * 两处各写一遍，改一处忘一处，就会出现「列表显示 12 条、分页说 15 条」，
     * 用户翻到最后一页发现是空的。
     */
    String DELIVERY_WHERE =
            " WHERE p.deleted = 0 AND p.tenant_id = #{tenantId}"
                    + "   AND p.is_template = FALSE"
                    + "<if test='deptIds != null and deptIds.size() > 0'>"
                    + "   AND p.dept_id IN"
                    + "   <foreach collection='deptIds' item='deptId' open='(' separator=',' close=')'>#{deptId}</foreach>"
                    + "</if>"
                    + "<if test='customerId != null'> AND p.customer_id = #{customerId}</if>"
                    + "<if test='name != null and name != \"\"'> AND p.name LIKE '%' || #{name} || '%'</if>"
                    + "<if test='planNo != null and planNo != \"\"'> AND p.plan_no LIKE '%' || #{planNo} || '%'</if>"
                    + "<if test='projectName != null and projectName != \"\"'>"
                    + " AND p.project_name LIKE '%' || #{projectName} || '%'</if>"
                    + "<if test='status != null'> AND p.status = #{status}</if>";

    /**
     * 方案交付概览：一次查出「图 / 房间 / 点位 / 设备 / 分享」五个维度的计数
     *
     * <p><b>为什么用子查询而不是 JOIN + GROUP BY</b>：
     * 五张表（room / item ×2 / share）与方案都是一对多，
     * 一起 JOIN 会做笛卡尔积 —— 8 个房间 × 22 点位 × 2 个链接 = 352 行，
     * 再去重计数既慢又容易算错。标量子查询每条只返回一个数，语义直白。
     *
     * <p><b>租户条件为什么处处显式写</b>：原生 SQL 虽然也会被租户拦截器改写，
     * 但这里同时用了 `p.tenant_id` 与子表 `tenant_id` 的关联比较，
     * 依赖改写结果等于把正确性寄托在拦截器的行为细节上。显式写死，读代码的人一眼能核。
     *
     * <p>注意 `plan_item` / `plan_room` 表**没有 deleted 列**（随方案整体替换），
     * 所以子查询里只带 tenant_id；`plan_floorplan` / `plan_share` / `crm_customer`
     * 有逻辑删除，必须显式 `deleted = 0`（smallint 列，不要写成 FALSE）。
     */
    @Select({"<script>",
            "SELECT p.id AS plan_id, p.plan_no AS plan_no, p.name AS plan_name,",
            "       p.project_name AS project_name, p.customer_id AS customer_id,",
            "       c.name AS customer_name, p.status AS status, p.discount AS discount,",
            "       p.total_amount AS total_amount, p.final_amount AS final_amount,",
            "       p.update_time AS update_time,",
            "       f.id AS floorplan_id, f.image_url AS floorplan_url, f.name AS floorplan_name,",
            "       (SELECT count(*) FROM plan_room r",
            "         WHERE r.plan_id = p.id AND r.tenant_id = p.tenant_id) AS room_count,",
            "       (SELECT count(*) FROM plan_item i",
            "         WHERE i.plan_id = p.id AND i.tenant_id = p.tenant_id) AS item_count,",
            "       (SELECT count(*) FROM plan_item i",
            "         WHERE i.plan_id = p.id AND i.tenant_id = p.tenant_id",
            "           AND i.pos_x IS NOT NULL) AS placed_count,",
            "       (SELECT count(*) FROM plan_item i",
            "         WHERE i.plan_id = p.id AND i.tenant_id = p.tenant_id",
            "           AND i.device_id IS NOT NULL) AS bound_count,",
            // 有效链接 = 未删除 + 未撤销 + 未过期。撤销过的不能算「还能给客户看」
            "       (SELECT count(*) FROM plan_share s",
            "         WHERE s.plan_id = p.id AND s.tenant_id = p.tenant_id",
            "           AND s.deleted = 0 AND s.status = 0",
            "           AND (s.expire_time IS NULL OR s.expire_time > now())) AS share_count,",
            "       (SELECT max(s.last_view_time) FROM plan_share s",
            "         WHERE s.plan_id = p.id AND s.tenant_id = p.tenant_id",
            "           AND s.deleted = 0) AS last_view_time",
            "  FROM plan_main p",
            "  LEFT JOIN crm_customer c ON c.id = p.customer_id AND c.deleted = 0",
            // 首层底图：楼层号升序（负数是地下）、再按手工排序。
            // 卡片缩略图只显示一张，取不到就是「缺户型图」。
            "  LEFT JOIN plan_floorplan f ON f.id = (",
            "        SELECT f2.id FROM plan_floorplan f2",
            "         WHERE f2.plan_id = p.id AND f2.deleted = 0",
            "         ORDER BY f2.floor_index NULLS FIRST, f2.sort NULLS FIRST, f2.id",
            "         LIMIT 1)",
            DELIVERY_WHERE,
            " ORDER BY p.id DESC",
            " LIMIT #{limit} OFFSET #{offset}",
            "</script>"})
    List<PlanDeliveryRespVO> selectDeliveryRows(@Param("tenantId") Long tenantId,
                                                @Param("deptIds") List<Long> deptIds,
                                                @Param("customerId") Long customerId,
                                                @Param("name") String name,
                                                @Param("planNo") String planNo,
                                                @Param("projectName") String projectName,
                                                @Param("status") Integer status,
                                                @Param("limit") Integer limit,
                                                @Param("offset") Integer offset);

    @Select({"<script>",
            "SELECT COUNT(*) FROM plan_main p",
            DELIVERY_WHERE,
            "</script>"})
    Long selectDeliveryCount(@Param("tenantId") Long tenantId,
                             @Param("deptIds") List<Long> deptIds,
                             @Param("customerId") Long customerId,
                             @Param("name") String name,
                             @Param("planNo") String planNo,
                             @Param("projectName") String projectName,
                             @Param("status") Integer status);
}
