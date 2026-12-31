/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.stats;

import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsCommonVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsWorkbenchRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsWorkbenchRowVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * 工作台合并视图聚合查询 Mapper
 *
 * 与 {@link StatsMapper} 同一套约定，这里只写工作台特有的补充：
 *
 * 一、租户隔离：全部查询的表在本模块都有 DO（继承 TenantBaseDO），
 *    拦截器会补 tenant_id，所以**不手写 tenant_id**；`deleted = 0` 必须手写
 *    （@TableLogic 只对 MP 自动生成的 statement 生效）。
 *    prj_task 没有 deleted 列（从属表，跟项目级联物理删），不能写。
 *
 * 二、时间一律左闭右开 [start, end)。传进来的 end 已经是「次日 00:00」。
 *
 * 三、金额口径三处不同，别混：
 *    · 营收 = fin_voucher 全部收入凭证（biz_type = 1）
 *    · 回款 = 收入凭证里 income_type = '回款' 的部分（预收 / 其他不算回款）
 *    · 签约额 = prj_project.sign_time 落在窗口内的关联方案折后总额（plan_main.final_amount）
 *    所以「今日营收」≥「今日回款」，两个数不一样不是 bug。
 *
 * 四、部门数据范围（v1.1.1 起统一收口）：
 *    每条 SQL 都带 {@code deptIds} 参数，由 Service 经
 *    {@code DeptScopeUtils.resolveRawDeptScope()} 解析：
 *      · {@code null} = 不限部门（仅超管 ALL），SQL 不拼部门条件；
 *      · 非空列表 = 本部门 + 下级子树，走参数绑定的 {@code IN (...)}，绝不拼接不可信 SQL；
 *      · 有 dept_id 的表（crm_customer / crm_aftersale / crm_appointment / prj_project /
 *        fin_voucher / plan_main / pur_order / system_users）直接按本列过滤；
 *      · 无 dept_id 的表按归属链路过滤：
 *        prj_task / biz_dispatch_order → 所属 prj_project.dept_id；
 *        stock_sale_order / stock_balance → stock_warehouse.dept_id；
 *        stock_project_out → 所属 prj_project.dept_id（同时保留仓库口径可复核）；
 *      · prd_product / prd_category 属于公开 scope 口径，这里不加部门过滤，避免误伤公开产品。
 *
 * 五、刻意不 extends BaseMapperX：这里一个实体都不查。
 */
@Mapper
public interface WorkbenchMapper {

    // ==================== 本月补充指标 ====================

    /**
     * 本月毛利（营收与成本分两列返回）
     *
     * 口径与本月签约额完全同源：prj_project.sign_time 落在窗口内、
     * sign_status = 3 且 contract_id 非空，方案 plan_main.status >= 3。
     * 原先按 plan_main.create_time 取数，会把「上个月签、这个月才建方案」
     * 这类跨月单算进错误的月份，毛利和签约额对不上。
     * 成本取产品当前 cost_price × 数量 —— 这是「按现价估算」，不是历史成本快照。
     * 产品改过成本价后，历史方案的毛利会跟着变；要精确历史成本得在 plan_item 上
     * 冗余当时成本，当前数据模型没有，所以这里如实按现价算，并在文案里说明。
     *
     * 部门口径：跟随所属项目 prj_project.dept_id。
     */
    @Select("<script>"
            + "SELECT COALESCE(SUM(i.final_price * i.quantity), 0) AS revenue, "
            + "       COALESCE(SUM(pr.cost_price * i.quantity), 0) AS cost "
            + "  FROM plan_item i " +
            "  JOIN plan_main pl ON pl.id = i.plan_id AND pl.deleted = 0 AND pl.status >= 3 " +
            "  JOIN prj_project p ON p.plan_id = pl.id AND p.deleted = 0 " +
            "                   AND p.sign_status = 3 AND p.contract_id IS NOT NULL " +
            "  JOIN prd_product pr ON pr.id = i.product_id AND pr.deleted = 0 " +
            " WHERE p.sign_time >= #{start} AND p.sign_time &lt; #{end} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "</script>")
    StatsCommonVO.AmountPair selectMonthRevenueCost(@Param("start") LocalDateTime start,
                                                    @Param("end") LocalDateTime end,
                                                    @Param("deptIds") Collection<Long> deptIds);

    /** 签约客户总数（累计）：有过已签约方案的客户去重数，与成交额同一判定；部门口径跟随 plan_main.dept_id */
    @Select("<script>"
            + "SELECT COUNT(DISTINCT customer_id) FROM plan_main pl " +
            " WHERE pl.deleted = 0 AND pl.status >= 3 AND pl.customer_id IS NOT NULL "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND pl.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "</script>")
    Long selectSignedCustomerCount(@Param("deptIds") Collection<Long> deptIds);

    /** 团队人员数：本租户内启用状态的账号（租户由拦截器自动过滤，不用手写 tenant_id）；部门口径跟随 system_users.dept_id */
    @Select("<script>"
            + "SELECT COUNT(*) FROM system_users u WHERE u.deleted = 0 AND u.status = 0 "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND u.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "</script>")
    Long selectTeamMemberCount(@Param("deptIds") Collection<Long> deptIds);

    // ==================== 一、今日（含昨日同口径） ====================

    /**
     * 今日 / 昨日新增客户数
     *
     * 一条 SQL 用 CASE 同时算两个窗口：两个数一旦分两条查询，日期条件写得
     * 不一致就会算出一个没人能解释的环比（与 StatsMapper.selectCustomerNewPair 同思路）。
     * 部门口径：crm_customer.dept_id。
     */
    @Select("<script>"
            + "SELECT COALESCE(SUM(CASE WHEN c.create_time >= #{todayStart} THEN 1 ELSE 0 END), 0) AS current_count, " +
            "       COALESCE(SUM(CASE WHEN c.create_time &lt;  #{todayStart} THEN 1 ELSE 0 END), 0) AS previous_count " +
            "  FROM crm_customer c " +
            " WHERE c.deleted = 0 AND c.create_time >= #{yesterdayStart} AND c.create_time &lt; #{tomorrowStart} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND c.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "<if test='selfOnly'> AND c.owner_id = #{ownerId} </if>"
            + "</script>")
    StatsCommonVO.CountPair selectCustomerDayPair(@Param("yesterdayStart") LocalDateTime yesterdayStart,
                                                  @Param("todayStart") LocalDateTime todayStart,
                                                  @Param("tomorrowStart") LocalDateTime tomorrowStart,
                                                  @Param("deptIds") Collection<Long> deptIds,
                                                  @Param("selfOnly") boolean selfOnly,
                                                  @Param("ownerId") Long ownerId);

    /**
     * 今日 / 昨日成交额
     *
     * 成交 = 项目完成了签约（sign_status = 3 且 sign_time 有值），
     * 金额取关联方案的折后总额 —— prj_project 表本身不存金额。
     * plan_main.status >= 3 才计入：草稿和待签单的 final_amount 是报价不是成交额。
     * 部门口径：prj_project.dept_id。
     */
    @Select("<script>"
            + "SELECT COALESCE(SUM(CASE WHEN p.sign_time >= #{todayStart} AND pl.status >= 3 " +
            "                            THEN COALESCE(pl.final_amount, 0) ELSE 0 END), 0) AS current_amount, " +
            "       COALESCE(SUM(CASE WHEN p.sign_time &lt;  #{todayStart} AND pl.status >= 3 " +
            "                            THEN COALESCE(pl.final_amount, 0) ELSE 0 END), 0) AS previous_amount " +
            "  FROM prj_project p " +
            "  LEFT JOIN plan_main pl ON pl.id = p.plan_id AND pl.deleted = 0 " +
            " WHERE p.deleted = 0 AND p.sign_status = 3 AND p.contract_id IS NOT NULL " +
            "   AND p.sign_time >= #{yesterdayStart} AND p.sign_time &lt; #{tomorrowStart} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "<if test='selfOnly'> AND p.manager_id = #{ownerId} </if>"
            + "</script>")
    StatsCommonVO.AmountCompare selectSignAmountDayPair(@Param("yesterdayStart") LocalDateTime yesterdayStart,
                                                        @Param("todayStart") LocalDateTime todayStart,
                                                        @Param("tomorrowStart") LocalDateTime tomorrowStart,
                                                        @Param("deptIds") Collection<Long> deptIds,
                                                        @Param("selfOnly") boolean selfOnly,
                                                        @Param("ownerId") Long ownerId);

    /**
     * 今日 / 昨日回款
     *
     * 只看 income_type = '回款'：预收款是「还没干活先收的钱」，
     * 把它算进回款会让「今天收回来多少」虚高，也会让后面的应收对不上。
     * 部门口径：fin_voucher.dept_id。
     */
    @Select("<script>"
            + "SELECT COALESCE(SUM(CASE WHEN v.pay_time >= #{todayStart} THEN v.amount ELSE 0 END), 0) AS current_amount, " +
            "       COALESCE(SUM(CASE WHEN v.pay_time &lt;  #{todayStart} THEN v.amount ELSE 0 END), 0) AS previous_amount " +
            "  FROM fin_voucher v " +
            " WHERE v.deleted = 0 AND v.status = 0 AND v.biz_type = 1 AND v.income_type = '回款' " +
            "   AND v.pay_time >= #{yesterdayStart} AND v.pay_time &lt; #{tomorrowStart} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND v.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "</script>")
    StatsCommonVO.AmountCompare selectReceiptDayPair(@Param("yesterdayStart") LocalDateTime yesterdayStart,
                                                     @Param("todayStart") LocalDateTime todayStart,
                                                     @Param("tomorrowStart") LocalDateTime tomorrowStart,
                                                     @Param("deptIds") Collection<Long> deptIds);

    /**
     * 今日 / 昨日新增工单数
     * 部门口径：crm_aftersale.dept_id。
     */
    @Select("<script>"
            + "SELECT COALESCE(SUM(CASE WHEN a.create_time >= #{todayStart} THEN 1 ELSE 0 END), 0) AS current_count, " +
            "       COALESCE(SUM(CASE WHEN a.create_time &lt;  #{todayStart} THEN 1 ELSE 0 END), 0) AS previous_count " +
            "  FROM crm_aftersale a " +
            " WHERE a.deleted = 0 AND a.create_time >= #{yesterdayStart} AND a.create_time &lt; #{tomorrowStart} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND a.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "<if test='selfOnly'> AND a.assign_user_id = #{ownerId} </if>"
            + "</script>")
    StatsCommonVO.CountPair selectTicketDayPair(@Param("yesterdayStart") LocalDateTime yesterdayStart,
                                                @Param("todayStart") LocalDateTime todayStart,
                                                @Param("tomorrowStart") LocalDateTime tomorrowStart,
                                                @Param("deptIds") Collection<Long> deptIds,
                                                @Param("selfOnly") boolean selfOnly,
                                                @Param("ownerId") Long ownerId);

    // ==================== 二、本月 ====================

    /** 本月签约额；部门口径：prj_project.dept_id */
    @Select("<script>"
            + "SELECT COALESCE(SUM(COALESCE(pl.final_amount, 0)), 0) " +
            "  FROM prj_project p " +
            "  LEFT JOIN plan_main pl ON pl.id = p.plan_id AND pl.deleted = 0 " +
            " WHERE p.deleted = 0 AND p.sign_status = 3 AND p.contract_id IS NOT NULL " +
            "   AND pl.status >= 3 " +
            "   AND p.sign_time >= #{start} AND p.sign_time &lt; #{end} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "<if test='selfOnly'> AND p.manager_id = #{ownerId} </if>"
            + "</script>")
    BigDecimal selectMonthSignAmount(@Param("start") LocalDateTime start,
                                     @Param("end") LocalDateTime end,
                                     @Param("deptIds") Collection<Long> deptIds,
                                     @Param("selfOnly") boolean selfOnly,
                                     @Param("ownerId") Long ownerId);

    /** 本月回款；部门口径：fin_voucher.dept_id */
    @Select("<script>"
            + "SELECT COALESCE(SUM(v.amount), 0) FROM fin_voucher v " +
            " WHERE v.deleted = 0 AND v.status = 0 AND v.biz_type = 1 AND v.income_type = '回款' " +
            "   AND v.pay_time >= #{start} AND v.pay_time &lt; #{end} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND v.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "</script>")
    BigDecimal selectMonthReceipt(@Param("start") LocalDateTime start,
                                  @Param("end") LocalDateTime end,
                                  @Param("deptIds") Collection<Long> deptIds);

    // ==================== 三、待办漏斗 ====================

    /**
     * 五个待办数一次查完
     *
     * 用标量子查询而不是五条独立查询：五个数字是同一屏给人看的，
     * 分五次往返中间可能夹进新数据，五个数字看起来会互相矛盾
     * （「待处理工单 0」但趋势图上今天新增 3 个工单）。
     * 每个子查询都只走一条索引，代价可以忽略。
     *
     * 口径说明：
     *   · 待跟进客户 = status 2「意向客户」。1 资源客户还没聊过不算跟进待办，
     *     3 已签约 / 4 流失不该再跟进
     *   · 待处理工单 = status ∈ (1, 2, 3)，与 StatsMapper.selectPendingAftersaleCount 完全一致
     *   · 待出库 = 销售单 status 2「待出库」+ 项目出货单 status 2「待出货」
     *   · 待采购到货 = pur_order status 3「已审核」但还没入库（入库后是 4）
     *   · 未签约项目 = contract_id 为空且未作废。判据用 contract_id 不用 sign_status：
     *     签约占位走的是 UPDATE ... WHERE contract_id IS NULL，契约上以它为准
     *
     * 部门口径：客户 / 工单 / 采购单 / 项目按各自 dept_id；销售单经仓库 stock_warehouse.dept_id；
     * 项目出货单经所属项目 prj_project.dept_id。
     */
    @Select("<script>"
            + "SELECT (SELECT COUNT(*) FROM crm_customer c WHERE c.deleted = 0 AND c.status = 2 "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND c.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "<if test='selfOnly'> AND c.owner_id = #{ownerId} </if>"
            + ") AS follow_customers, " +
            "       (SELECT COUNT(*) FROM crm_aftersale a WHERE a.deleted = 0 AND a.status IN (1, 2, 3) "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND a.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "<if test='selfOnly'> AND a.assign_user_id = #{ownerId} </if>"
            + ") AS pending_tickets, " +
            "       (SELECT COUNT(*) FROM stock_sale_order s WHERE s.deleted = 0 AND s.status = 2 "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND s.warehouse_id IN (SELECT w.id FROM stock_warehouse w WHERE w.deleted = 0 "
            + "   AND w.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>)"
            + "</if>"
            + "<if test='selfOnly'> AND s.salesman_id = #{ownerId} </if>"
            + ") " +
            "     + (SELECT COUNT(*) FROM stock_project_out o WHERE o.deleted = 0 AND o.status = 2 "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND o.project_id IN (SELECT pp.id FROM prj_project pp WHERE pp.deleted = 0 "
            + "   AND pp.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>)"
            + "</if>"
            + "<if test='selfOnly'> AND o.out_operator_id = #{ownerId} </if>"
            + ") AS pending_stock_out, " +
            "       (SELECT COUNT(*) FROM pur_order po WHERE po.deleted = 0 AND po.status = 3 "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND po.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "<if test='selfOnly'> AND 1 = 0 </if>"
            + ") AS pending_purchase_arrival, " +
            "       (SELECT COUNT(*) FROM prj_project p WHERE p.deleted = 0 AND p.status != 4 " +
            "         AND p.contract_id IS NULL "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "<if test='selfOnly'> AND p.manager_id = #{ownerId} </if>"
            + ") AS unsigned_projects"
            + "</script>")
    StatsWorkbenchRespVO.Pipeline selectPipeline(@Param("deptIds") Collection<Long> deptIds,
                                                @Param("selfOnly") boolean selfOnly,
                                                @Param("ownerId") Long ownerId);

    // ==================== 四、近 30 天趋势 ====================

    /**
     * 近 30 天每日营收 / 回款
     *
     * 两条线同源（都是 fin_voucher），一条 SQL 出两个值：
     * 分两条查询最容易出现「营收用了 status = 0，回款忘了写」这种偏差。
     * 没有数据的日期不返回，补 0 在 Service 里做（要按连续 30 天补，
     * SQL 里补得写 generate_series，PG 专有且和租户改写叠加后不好读）。
     * 部门口径：fin_voucher.dept_id。
     */
    @Select("<script>"
            + "SELECT to_char(v.pay_time, 'YYYY-MM-DD') AS \"date\", " +
            "       COALESCE(SUM(v.amount), 0) AS revenue, " +
            "       COALESCE(SUM(CASE WHEN v.income_type = '回款' THEN v.amount ELSE 0 END), 0) AS receipt " +
            "  FROM fin_voucher v " +
            " WHERE v.deleted = 0 AND v.status = 0 AND v.biz_type = 1 " +
            "   AND v.pay_time >= #{start} AND v.pay_time &lt; #{end} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND v.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + " GROUP BY to_char(v.pay_time, 'YYYY-MM-DD') " +
            " ORDER BY 1"
            + "</script>")
    List<StatsWorkbenchRespVO.TrendPoint> selectDailyTrend(@Param("start") LocalDateTime start,
                                                           @Param("end") LocalDateTime end,
                                                           @Param("deptIds") Collection<Long> deptIds);

    // ==================== 五、品类销售占比 ====================

    /**
     * 品类销售占比（近 90 天）
     *
     * 口径：已签约方案（plan_main.status >= 3）的明细行金额按产品品类汇总。
     *
     * 时间窗口落在 plan_main.create_time 上 —— 方案表**没有**签约时间列，
     * 用 create_time 表示「近 90 天创建、且已签约的方案」。页面文案会写清楚，
     * 不能让人以为这是按签约时间统计的。
     *
     * 【已知偏差】prd_product 有 scope = 2 的「公开产品」（属于平台租户），
     * 租户拦截器会给 JOIN 进来的 prd_product 补 tenant_id，这类产品会被过滤掉，
     * 对应金额落到「未分类」。这是拦截器的固有行为，不改（关掉拦截器风险更大）。
     * 部门口径：跟随 plan_main.dept_id；产品 / 分类公开 scope 不加部门过滤。
     */
    @Select("<script>"
            + "SELECT COALESCE(c.name, '未分类') AS name, " +
            "       COALESCE(SUM(pi.amount), 0) AS amount " +
            "  FROM plan_item pi " +
            "  JOIN plan_main pl ON pl.id = pi.plan_id AND pl.deleted = 0 AND pl.status >= 3 " +
            "  LEFT JOIN prd_product p ON p.id = pi.product_id AND p.deleted = 0 " +
            "  LEFT JOIN prd_category c ON c.id = p.category_id AND c.deleted = 0 " +
            " WHERE pl.create_time >= #{start} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND pl.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + " GROUP BY COALESCE(c.name, '未分类') " +
            " ORDER BY amount DESC " +
            " LIMIT 8"
            + "</script>")
    List<StatsWorkbenchRespVO.CategorySlice> selectCategoryShare(@Param("start") LocalDateTime start,
                                                                 @Param("deptIds") Collection<Long> deptIds);

    /**
     * 品类销售明细（下钻）：与品类占比同一口径，按品类名精确匹配。
     * 只读、限 100 行，避免单个大类把抽屉撑爆。部门口径跟随 plan_main.dept_id。
     */
    @Select("<script>"
            + "SELECT pl.id AS planId, pl.plan_no AS planNo, " +
            "       COALESCE(pl.name, pl.project_name, '') AS planName, " +
            "       COALESCE(p.name, '未分类产品') AS productName, " +
            "       pi.quantity AS quantity, COALESCE(pi.amount, 0) AS amount, " +
            "       pl.create_time AS planCreateTime " +
            "  FROM plan_item pi " +
            "  JOIN plan_main pl ON pl.id = pi.plan_id AND pl.deleted = 0 AND pl.status >= 3 " +
            "  LEFT JOIN prd_product p ON p.id = pi.product_id AND p.deleted = 0 " +
            "  LEFT JOIN prd_category c ON c.id = p.category_id AND c.deleted = 0 " +
            " WHERE pl.create_time >= #{start} AND COALESCE(c.name, '未分类') = #{name} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND pl.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + " ORDER BY amount DESC, pl.create_time DESC " +
            " LIMIT 100"
            + "</script>")
    List<StatsWorkbenchRowVO.CategoryDetail> selectCategoryDetail(@Param("name") String name,
                                                                  @Param("start") LocalDateTime start,
                                                                  @Param("deptIds") Collection<Long> deptIds);

    // ==================== 六、在建项目 Top 10 ====================

    /**
     * 在建项目 Top 10（按金额倒序）
     *
     * 进度在 SQL 里算不出来（要做「已完成任务数 / 总任务数」的二次聚合），
     * 所以这里把两个计数带回来，由 Service 换算成百分比 —— 与
     * ProjectServiceImpl.getProjectProgressMap 的口径一致（status >= 2 视为已完成）。
     *
     * prj_task 没有 deleted 列，子查询里也不能写。部门口径：prj_project.dept_id。
     */
    @Select("<script>"
            + "SELECT p.id AS id, p.name AS name, p.status AS status, " +
            "       c.name AS customer_name, " +
            "       COALESCE(pl.final_amount, 0) AS amount, " +
            "       COALESCE(t.task_total, 0) AS task_total, " +
            "       COALESCE(t.task_done, 0) AS task_done " +
            "  FROM prj_project p " +
            "  LEFT JOIN crm_customer c ON c.id = p.customer_id AND c.deleted = 0 " +
            "  LEFT JOIN plan_main pl ON pl.id = p.plan_id AND pl.deleted = 0 " +
            "  LEFT JOIN (SELECT project_id, " +
            "                    COUNT(*) AS task_total, " +
            "                    COUNT(*) FILTER (WHERE status >= 2) AS task_done " +
            "               FROM prj_task GROUP BY project_id) t ON t.project_id = p.id " +
            " WHERE p.deleted = 0 AND p.status = 2 "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "<if test='selfOnly'> AND p.manager_id = #{ownerId} </if>"
            + " ORDER BY amount DESC, p.id DESC " +
            " LIMIT 10"
            + "</script>")
    List<StatsWorkbenchRowVO.ProjectTop> selectBuildingProjects(@Param("deptIds") Collection<Long> deptIds,
                                                               @Param("selfOnly") boolean selfOnly,
                                                               @Param("ownerId") Long ownerId);

    // ==================== 七、告警 ====================

    /** 超时未完成工单（SLA 72 小时，与售后统计同一口径）；部门口径：crm_aftersale.dept_id */
    @Select("<script>"
            + "SELECT a.id AS id, a.ticket_no AS ticket_no, c.name AS customer_name, a.create_time AS create_time " +
            "  FROM crm_aftersale a " +
            "  LEFT JOIN crm_customer c ON c.id = a.customer_id AND c.deleted = 0 " +
            " WHERE a.deleted = 0 AND a.status IN (1, 2, 3) " +
            "   AND a.create_time &lt; #{overdueBefore} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND a.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "<if test='selfOnly'> AND a.assign_user_id = #{ownerId} </if>"
            + " ORDER BY a.create_time ASC " +
            " LIMIT #{limit}"
            + "</script>")
    List<StatsWorkbenchRowVO.OverdueTicket> selectOverdueTickets(@Param("overdueBefore") LocalDateTime overdueBefore,
                                                                 @Param("limit") int limit,
                                                                 @Param("deptIds") Collection<Long> deptIds,
                                                                 @Param("selfOnly") boolean selfOnly,
                                                                 @Param("ownerId") Long ownerId);

    /**
     * 库存低于安全值
     *
     * 先按「产品 + 仓库」汇总（同一产品多批次会给每个批次一行，直接比会重复计数），
     * 再把各仓合起来比阈值。安全库存取 stock_balance.alarm_qty（每个仓位自己配）。
     * 部门口径：stock_balance 无 dept_id，经仓库 stock_warehouse.dept_id 收束。
     */
    @Select("<script>"
            + "SELECT t.product_id AS product_id, t.product_name AS product_name, " +
            "       SUM(t.qty) AS quantity, SUM(t.alarm) AS alarm_qty " +
            "  FROM (SELECT sb.product_id AS product_id, p.name AS product_name, sb.warehouse_id AS warehouse_id, " +
            "               SUM(sb.quantity) AS qty, MAX(sb.alarm_qty) AS alarm " +
            "          FROM stock_balance sb " +
            "          JOIN prd_product p ON p.id = sb.product_id AND p.deleted = 0 "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "         JOIN stock_warehouse w ON w.id = sb.warehouse_id AND w.deleted = 0 "
            + "         AND w.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "         WHERE sb.deleted = 0 AND sb.alarm_qty > 0 " +
            "         GROUP BY sb.product_id, p.name, sb.warehouse_id) t " +
            " GROUP BY t.product_id, t.product_name " +
            "HAVING SUM(t.qty) &lt; SUM(t.alarm) " +
            " ORDER BY (SUM(t.alarm) - SUM(t.qty)) DESC " +
            " LIMIT #{limit}"
            + "</script>")
    List<StatsWorkbenchRowVO.LowStock> selectLowStockProducts(@Param("limit") int limit,
                                                              @Param("deptIds") Collection<Long> deptIds);

    /**
     * 签约超 N 天仍未回齐款的项目
     *
     * 「已回款」= 该项目下全部收入凭证合计（含预收）：客户先付的预收款当然算已收，
     * 只认 income_type = '回款' 会把「先收 30% 预付款」的项目全判成未回款。
     *
     * 用派生表而不是两次写子查询：金额比较要在聚合之后做，写在 HAVING 里
     * 也需要再重复一遍表达式，可读性更差。部门口径：prj_project.dept_id。
     */
    @Select("<script>"
            + "SELECT t.project_id AS project_id, t.project_name AS project_name, " +
            "       t.sign_time AS sign_time, t.signed_amount AS signed_amount, " +
            "       t.received_amount AS received_amount " +
            "  FROM (SELECT p.id AS project_id, p.name AS project_name, p.sign_time AS sign_time, " +
            "               COALESCE(pl.final_amount, 0) AS signed_amount, " +
            "               COALESCE(SUM(v.amount), 0) AS received_amount " +
            "          FROM prj_project p " +
            "          LEFT JOIN plan_main pl ON pl.id = p.plan_id AND pl.deleted = 0 " +
            "          LEFT JOIN fin_voucher v ON v.project_id = p.id AND v.deleted = 0 " +
            "                                AND v.status = 0 AND v.biz_type = 1 " +
            "         WHERE p.deleted = 0 AND p.sign_status = 3 AND p.sign_time IS NOT NULL " +
            "           AND p.sign_time &lt; #{unpaidBefore} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "           AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "<if test='selfOnly'> AND p.manager_id = #{ownerId} </if>"
            + "         GROUP BY p.id, p.name, p.sign_time, pl.final_amount) t " +
            " WHERE t.signed_amount > t.received_amount " +
            " ORDER BY t.sign_time ASC " +
            " LIMIT #{limit}"
            + "</script>")
    List<StatsWorkbenchRowVO.UnpaidProject> selectUnpaidProjects(@Param("unpaidBefore") LocalDateTime unpaidBefore,
                                                                 @Param("limit") int limit,
                                                                 @Param("deptIds") Collection<Long> deptIds,
                                                                 @Param("selfOnly") boolean selfOnly,
                                                                 @Param("ownerId") Long ownerId);

    // ==================== 八、当前项目主卡 ====================

    /**
     * 当前登录人作为项目经理的在建项目（取计划完工日最近者）
     *
     * 在建口径与 {@link #selectBuildingProjects} 一致：status ∈ 1 待开工 / 2 施工中。
     * plan_end_date 为空排最后；同日按 id 升序保证结果稳定。部门口径：prj_project.dept_id。
     */
    @Select("<script>"
            + "SELECT p.id AS id, p.name AS name, p.project_no AS project_no, " +
            "       p.customer_id AS customer_id, c.name AS customer_name, " +
            "       p.manager_id AS manager_id, u.nickname AS manager_name, " +
            "       p.start_date AS start_date, p.plan_end_date AS plan_end_date, p.status AS status " +
            "  FROM prj_project p " +
            "  LEFT JOIN crm_customer c ON c.id = p.customer_id AND c.deleted = 0 " +
            "  LEFT JOIN system_users u ON u.id = p.manager_id AND u.deleted = 0 " +
            " WHERE p.deleted = 0 AND p.status IN (1, 2) AND p.manager_id = #{userId} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + " ORDER BY p.plan_end_date ASC NULLS LAST, p.id ASC " +
            " LIMIT 1"
            + "</script>")
    StatsWorkbenchRowVO.CurrentProjectRow selectMyBuildingProject(@Param("userId") Long userId,
                                                                @Param("deptIds") Collection<Long> deptIds);

    /**
     * 数据范围内任意在建项目（本人不负责时兜底，取计划完工日最近者）
     *
     * 租户隔离由拦截器补 tenant_id；部门口径：prj_project.dept_id（v1.1.1 起收束到数据范围）。
     */
    @Select("<script>"
            + "SELECT p.id AS id, p.name AS name, p.project_no AS project_no, " +
            "       p.customer_id AS customer_id, c.name AS customer_name, " +
            "       p.manager_id AS manager_id, u.nickname AS manager_name, " +
            "       p.start_date AS start_date, p.plan_end_date AS plan_end_date, p.status AS status " +
            "  FROM prj_project p " +
            "  LEFT JOIN crm_customer c ON c.id = p.customer_id AND c.deleted = 0 " +
            "  LEFT JOIN system_users u ON u.id = p.manager_id AND u.deleted = 0 " +
            " WHERE p.deleted = 0 AND p.status IN (1, 2) "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + " ORDER BY p.plan_end_date ASC NULLS LAST, p.id ASC " +
            " LIMIT 1"
            + "</script>")
    StatsWorkbenchRowVO.CurrentProjectRow selectAnyBuildingProject(@Param("deptIds") Collection<Long> deptIds);

    /** 项目任务计数：总数 / 已完成（status >= 2）；任务归属项目，经 prj_project.dept_id 收束 */
    @Select("<script>"
            + "SELECT project_id AS project_id, COUNT(*) AS task_total, " +
            "       COUNT(*) FILTER (WHERE status >= 2) AS task_done " +
            "  FROM prj_task WHERE project_id = #{projectId} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "  AND EXISTS (SELECT 1 FROM prj_project p WHERE p.id = prj_task.project_id AND p.deleted = 0 "
            + "  AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>)"
            + "</if>"
            + " GROUP BY project_id"
            + "</script>")
    StatsWorkbenchRowVO.TaskCountRow selectTaskSummary(@Param("projectId") Long projectId,
                                                       @Param("deptIds") Collection<Long> deptIds);

    /** 项目下未完成任务（status &lt; 2），按阶段、操作顺序升序；取第一个由 Service 完成；归属项目部门收束 */
    @Select("<script>"
            + "SELECT id AS id, project_id AS project_id, stage_name AS stage_name, stage_sort AS stage_sort, " +
            "       action AS action, action_sort AS action_sort, status AS status, owner_id AS owner_id, " +
            "       start_time AS start_time, end_time AS end_time " +
            "  FROM prj_task " +
            " WHERE project_id = #{projectId} AND status &lt; 2 "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "  AND EXISTS (SELECT 1 FROM prj_project p WHERE p.id = prj_task.project_id AND p.deleted = 0 "
            + "  AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>)"
            + "</if>"
            + " ORDER BY stage_sort ASC, action_sort ASC, id ASC"
            + "</script>")
    List<StatsWorkbenchRowVO.NextTaskRow> selectNextTasks(@Param("projectId") Long projectId,
                                                           @Param("deptIds") Collection<Long> deptIds);

    // ==================== 九、成员工作量 ====================

    /**
     * 按负责人汇总任务量：未完成（status < 2）/ 全部
     *
     * prj_task 没有 deleted 列（从属表，跟项目级联物理删），不能写 deleted 条件；
     * 已删除项目下的任务通过 JOIN prj_project 过滤掉。部门口径：跟随 prj_project.dept_id。
     */
    @Select("<script>"
            + "SELECT t.owner_id AS owner_id, u.nickname AS user_name, " +
            "       COUNT(*) FILTER (WHERE t.status &lt; 2) AS unfinished, " +
            "       COUNT(*) AS total " +
            "  FROM prj_task t " +
            "  JOIN prj_project p ON p.id = t.project_id AND p.deleted = 0 " +
            "  LEFT JOIN system_users u ON u.id = t.owner_id AND u.deleted = 0 " +
            " WHERE t.owner_id IS NOT NULL "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "   AND u.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "<if test='selfOnly'> AND t.owner_id = #{ownerId} </if>"
            + " GROUP BY t.owner_id, u.nickname, u.username"
            + "</script>")
    List<StatsWorkbenchRowVO.WorkloadTaskRow> selectWorkloadTasks(@Param("deptIds") Collection<Long> deptIds,
                                                                  @Param("selfOnly") boolean selfOnly,
                                                                  @Param("ownerId") Long ownerId);

    /** 按项目经理汇总在建项目数与项目名称（竖线聚合，Service 拆分后截断展示）；部门口径：prj_project.dept_id */
    @Select("<script>"
            + "SELECT p.manager_id AS manager_id, COUNT(*) AS project_count, " +
            "       STRING_AGG(p.name, '|') AS project_name_agg " +
            "  FROM prj_project p " +
            "  JOIN system_users u ON u.id = p.manager_id AND u.deleted = 0 " +
            " WHERE p.deleted = 0 AND p.status IN (1, 2) AND p.manager_id IS NOT NULL "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "   AND u.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "<if test='selfOnly'> AND p.manager_id = #{ownerId} </if>"
            + " GROUP BY p.manager_id"
            + "</script>")
    List<StatsWorkbenchRowVO.WorkloadProjectRow> selectManagingProjects(@Param("deptIds") Collection<Long> deptIds,
                                                                        @Param("selfOnly") boolean selfOnly,
                                                                        @Param("ownerId") Long ownerId);

    /** 某成员作为负责人的全部任务（未完成优先，再按项目、阶段、操作顺序）；归属项目部门收束 */
    @Select("<script>"
            + "SELECT t.id AS id, t.project_id AS project_id, p.name AS project_name, " +
            "       t.stage_name AS stage_name, t.stage_sort AS stage_sort, " +
            "       t.action AS action, t.action_sort AS action_sort, t.status AS status, " +
            "       t.owner_id AS owner_id, t.start_time AS start_time, t.end_time AS end_time " +
            "  FROM prj_task t " +
            "  JOIN prj_project p ON p.id = t.project_id AND p.deleted = 0 " +
            "  JOIN system_users u ON u.id = t.owner_id AND u.deleted = 0 " +
            " WHERE t.owner_id = #{userId} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "   AND u.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + " ORDER BY (CASE WHEN t.status &lt; 2 THEN 0 ELSE 1 END) ASC, " +
            "          t.project_id ASC, t.stage_sort ASC, t.action_sort ASC, t.id ASC"
            + "</script>")
    List<StatsWorkbenchRowVO.MemberTaskRow> selectMemberTasks(@Param("userId") Long userId,
                                                              @Param("deptIds") Collection<Long> deptIds);

}
