package cn.iocoder.yudao.module.saas.dal.mysql.stats;

import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsCommonVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsWorkbenchRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsWorkbenchRowVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;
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
 * 四、刻意不 extends BaseMapperX：这里一个实体都不查。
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
     */
    @Select("SELECT COALESCE(SUM(i.final_price * i.quantity), 0) AS revenue, " +
            "       COALESCE(SUM(pr.cost_price * i.quantity), 0) AS cost " +
            "  FROM plan_item i " +
            "  JOIN plan_main pl ON pl.id = i.plan_id AND pl.deleted = 0 AND pl.status >= 3 " +
            "  JOIN prj_project p ON p.plan_id = pl.id AND p.deleted = 0 " +
            "                   AND p.sign_status = 3 AND p.contract_id IS NOT NULL " +
            "  JOIN prd_product pr ON pr.id = i.product_id AND pr.deleted = 0 " +
            " WHERE p.sign_time >= #{start} AND p.sign_time < #{end}")
    StatsCommonVO.AmountPair selectMonthRevenueCost(@Param("start") LocalDateTime start,
                                                    @Param("end") LocalDateTime end);

    /** 签约客户总数（累计）：有过已签约方案的客户去重数，与成交额同一判定 */
    @Select("SELECT COUNT(DISTINCT customer_id) FROM plan_main " +
            " WHERE deleted = 0 AND status >= 3 AND customer_id IS NOT NULL")
    Long selectSignedCustomerCount();

    /** 团队人员数：本租户内启用状态的账号（租户由拦截器自动过滤，不用手写 tenant_id） */
    @Select("SELECT COUNT(*) FROM system_users WHERE deleted = 0 AND status = 0")
    Long selectTeamMemberCount();

    // ==================== 一、今日（含昨日同口径） ====================

    /**
     * 今日 / 昨日新增客户数
     *
     * 一条 SQL 用 CASE 同时算两个窗口：两个数一旦分两条查询，日期条件写得
     * 不一致就会算出一个没人能解释的环比（与 StatsMapper.selectCustomerNewPair 同思路）。
     */
    @Select("SELECT COALESCE(SUM(CASE WHEN create_time >= #{todayStart} THEN 1 ELSE 0 END), 0) AS current_count, " +
            "       COALESCE(SUM(CASE WHEN create_time <  #{todayStart} THEN 1 ELSE 0 END), 0) AS previous_count " +
            "  FROM crm_customer " +
            " WHERE deleted = 0 AND create_time >= #{yesterdayStart} AND create_time < #{tomorrowStart}")
    StatsCommonVO.CountPair selectCustomerDayPair(@Param("yesterdayStart") LocalDateTime yesterdayStart,
                                                  @Param("todayStart") LocalDateTime todayStart,
                                                  @Param("tomorrowStart") LocalDateTime tomorrowStart);

    /**
     * 今日 / 昨日成交额
     *
     * 成交 = 项目完成了签约（sign_status = 3 且 sign_time 有值），
     * 金额取关联方案的折后总额 —— prj_project 表本身不存金额。
     * plan_main.status >= 3 才计入：草稿和待签单的 final_amount 是报价不是成交额。
     */
    @Select("SELECT COALESCE(SUM(CASE WHEN p.sign_time >= #{todayStart} AND pl.status >= 3 " +
            "                            THEN COALESCE(pl.final_amount, 0) ELSE 0 END), 0) AS current_amount, " +
            "       COALESCE(SUM(CASE WHEN p.sign_time <  #{todayStart} AND pl.status >= 3 " +
            "                            THEN COALESCE(pl.final_amount, 0) ELSE 0 END), 0) AS previous_amount " +
            "  FROM prj_project p " +
            "  LEFT JOIN plan_main pl ON pl.id = p.plan_id AND pl.deleted = 0 " +
            " WHERE p.deleted = 0 AND p.sign_status = 3 AND p.contract_id IS NOT NULL " +
            "   AND p.sign_time >= #{yesterdayStart} AND p.sign_time < #{tomorrowStart}")
    StatsCommonVO.AmountCompare selectSignAmountDayPair(@Param("yesterdayStart") LocalDateTime yesterdayStart,
                                                        @Param("todayStart") LocalDateTime todayStart,
                                                        @Param("tomorrowStart") LocalDateTime tomorrowStart);

    /**
     * 今日 / 昨日回款
     *
     * 只看 income_type = '回款'：预收款是「还没干活先收的钱」，
     * 把它算进回款会让「今天收回来多少」虚高，也会让后面的应收对不上。
     */
    @Select("SELECT COALESCE(SUM(CASE WHEN pay_time >= #{todayStart} THEN amount ELSE 0 END), 0) AS current_amount, " +
            "       COALESCE(SUM(CASE WHEN pay_time <  #{todayStart} THEN amount ELSE 0 END), 0) AS previous_amount " +
            "  FROM fin_voucher " +
            " WHERE deleted = 0 AND status = 0 AND biz_type = 1 AND income_type = '回款' " +
            "   AND pay_time >= #{yesterdayStart} AND pay_time < #{tomorrowStart}")
    StatsCommonVO.AmountCompare selectReceiptDayPair(@Param("yesterdayStart") LocalDateTime yesterdayStart,
                                                     @Param("todayStart") LocalDateTime todayStart,
                                                     @Param("tomorrowStart") LocalDateTime tomorrowStart);

    /**
     * 今日 / 昨日新增工单数
     */
    @Select("SELECT COALESCE(SUM(CASE WHEN create_time >= #{todayStart} THEN 1 ELSE 0 END), 0) AS current_count, " +
            "       COALESCE(SUM(CASE WHEN create_time <  #{todayStart} THEN 1 ELSE 0 END), 0) AS previous_count " +
            "  FROM crm_aftersale " +
            " WHERE deleted = 0 AND create_time >= #{yesterdayStart} AND create_time < #{tomorrowStart}")
    StatsCommonVO.CountPair selectTicketDayPair(@Param("yesterdayStart") LocalDateTime yesterdayStart,
                                                @Param("todayStart") LocalDateTime todayStart,
                                                @Param("tomorrowStart") LocalDateTime tomorrowStart);

    // ==================== 二、本月 ====================

    /**
     * 本月签约额
     */
    @Select("SELECT COALESCE(SUM(COALESCE(pl.final_amount, 0)), 0) " +
            "  FROM prj_project p " +
            "  LEFT JOIN plan_main pl ON pl.id = p.plan_id AND pl.deleted = 0 " +
            " WHERE p.deleted = 0 AND p.sign_status = 3 AND p.contract_id IS NOT NULL " +
            "   AND pl.status >= 3 " +
            "   AND p.sign_time >= #{start} AND p.sign_time < #{end}")
    BigDecimal selectMonthSignAmount(@Param("start") LocalDateTime start,
                                     @Param("end") LocalDateTime end);

    /**
     * 本月回款
     */
    @Select("SELECT COALESCE(SUM(amount), 0) FROM fin_voucher " +
            " WHERE deleted = 0 AND status = 0 AND biz_type = 1 AND income_type = '回款' " +
            "   AND pay_time >= #{start} AND pay_time < #{end}")
    BigDecimal selectMonthReceipt(@Param("start") LocalDateTime start,
                                  @Param("end") LocalDateTime end);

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
     */
    @Select("SELECT (SELECT COUNT(*) FROM crm_customer WHERE deleted = 0 AND status = 2) AS follow_customers, " +
            "       (SELECT COUNT(*) FROM crm_aftersale WHERE deleted = 0 AND status IN (1, 2, 3)) AS pending_tickets, " +
            "       (SELECT COUNT(*) FROM stock_sale_order WHERE deleted = 0 AND status = 2) " +
            "     + (SELECT COUNT(*) FROM stock_project_out WHERE deleted = 0 AND status = 2) AS pending_stock_out, " +
            "       (SELECT COUNT(*) FROM pur_order WHERE deleted = 0 AND status = 3) AS pending_purchase_arrival, " +
            "       (SELECT COUNT(*) FROM prj_project WHERE deleted = 0 AND status <> 4 " +
            "         AND contract_id IS NULL) AS unsigned_projects")
    StatsWorkbenchRespVO.Pipeline selectPipeline();

    // ==================== 四、近 30 天趋势 ====================

    /**
     * 近 30 天每日营收 / 回款
     *
     * 两条线同源（都是 fin_voucher），一条 SQL 出两个值：
     * 分两条查询最容易出现「营收用了 status = 0，回款忘了写」这种偏差。
     * 没有数据的日期不返回，补 0 在 Service 里做（要按连续 30 天补，
     * SQL 里补得写 generate_series，PG 专有且和租户改写叠加后不好读）。
     */
    @Select("SELECT to_char(pay_time, 'YYYY-MM-DD') AS \"date\", " +
            "       COALESCE(SUM(amount), 0) AS revenue, " +
            "       COALESCE(SUM(CASE WHEN income_type = '回款' THEN amount ELSE 0 END), 0) AS receipt " +
            "  FROM fin_voucher " +
            " WHERE deleted = 0 AND status = 0 AND biz_type = 1 " +
            "   AND pay_time >= #{start} AND pay_time < #{end} " +
            " GROUP BY to_char(pay_time, 'YYYY-MM-DD') " +
            " ORDER BY 1")
    List<StatsWorkbenchRespVO.TrendPoint> selectDailyTrend(@Param("start") LocalDateTime start,
                                                           @Param("end") LocalDateTime end);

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
     */
    @Select("SELECT COALESCE(c.name, '未分类') AS name, " +
            "       COALESCE(SUM(pi.amount), 0) AS amount " +
            "  FROM plan_item pi " +
            "  JOIN plan_main pl ON pl.id = pi.plan_id AND pl.deleted = 0 AND pl.status >= 3 " +
            "  LEFT JOIN prd_product p ON p.id = pi.product_id AND p.deleted = 0 " +
            "  LEFT JOIN prd_category c ON c.id = p.category_id AND c.deleted = 0 " +
            " WHERE pl.create_time >= #{start} " +
            " GROUP BY COALESCE(c.name, '未分类') " +
            " ORDER BY amount DESC " +
            " LIMIT 8")
    List<StatsWorkbenchRespVO.CategorySlice> selectCategoryShare(@Param("start") LocalDateTime start);

    // ==================== 六、在建项目 Top 10 ====================

    /**
     * 在建项目 Top 10（按金额倒序）
     *
     * 进度在 SQL 里算不出来（要做「已完成任务数 / 总任务数」的二次聚合），
     * 所以这里把两个计数带回来，由 Service 换算成百分比 —— 与
     * ProjectServiceImpl.getProjectProgressMap 的口径一致（status >= 2 视为已完成）。
     *
     * prj_task 没有 deleted 列，子查询里也不能写。
     */
    @Select("SELECT p.id AS id, p.name AS name, p.status AS status, " +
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
            " WHERE p.deleted = 0 AND p.status = 2 " +
            " ORDER BY amount DESC, p.id DESC " +
            " LIMIT 10")
    List<StatsWorkbenchRowVO.ProjectTop> selectBuildingProjects();

    // ==================== 七、告警 ====================

    /**
     * 超时未完成工单（SLA 72 小时，与售后统计同一口径）
     */
    @Select("SELECT a.id AS id, a.ticket_no AS ticket_no, c.name AS customer_name, a.create_time AS create_time " +
            "  FROM crm_aftersale a " +
            "  LEFT JOIN crm_customer c ON c.id = a.customer_id AND c.deleted = 0 " +
            " WHERE a.deleted = 0 AND a.status IN (1, 2, 3) " +
            "   AND a.create_time < #{overdueBefore} " +
            " ORDER BY a.create_time ASC " +
            " LIMIT #{limit}")
    List<StatsWorkbenchRowVO.OverdueTicket> selectOverdueTickets(@Param("overdueBefore") LocalDateTime overdueBefore,
                                                                 @Param("limit") int limit);

    /**
     * 库存低于安全值
     *
     * 先按「产品 + 仓库」汇总（同一产品多批次会给每个批次一行，直接比会重复计数），
     * 再把各仓合起来比阈值。安全库存取 stock_balance.alarm_qty（每个仓位自己配）。
     */
    @Select("SELECT t.product_id AS product_id, t.product_name AS product_name, " +
            "       SUM(t.qty) AS quantity, SUM(t.alarm) AS alarm_qty " +
            "  FROM (SELECT sb.product_id AS product_id, p.name AS product_name, sb.warehouse_id AS warehouse_id, " +
            "               SUM(sb.quantity) AS qty, MAX(sb.alarm_qty) AS alarm " +
            "          FROM stock_balance sb " +
            "          JOIN prd_product p ON p.id = sb.product_id AND p.deleted = 0 " +
            "         WHERE sb.deleted = 0 AND sb.alarm_qty > 0 " +
            "         GROUP BY sb.product_id, p.name, sb.warehouse_id) t " +
            " GROUP BY t.product_id, t.product_name " +
            "HAVING SUM(t.qty) < SUM(t.alarm) " +
            " ORDER BY (SUM(t.alarm) - SUM(t.qty)) DESC " +
            " LIMIT #{limit}")
    List<StatsWorkbenchRowVO.LowStock> selectLowStockProducts(@Param("limit") int limit);

    /**
     * 签约超 N 天仍未回齐款的项目
     *
     * 「已回款」= 该项目下全部收入凭证合计（含预收）：客户先付的预收款当然算已收，
     * 只认 income_type = '回款' 会把「先收 30% 预付款」的项目全判成未回款。
     *
     * 用派生表而不是两次写子查询：金额比较要在聚合之后做，写在 HAVING 里
     * 也需要再重复一遍表达式，可读性更差。
     */
    @Select("SELECT t.project_id AS project_id, t.project_name AS project_name, " +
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
            "           AND p.sign_time < #{unpaidBefore} " +
            "         GROUP BY p.id, p.name, p.sign_time, pl.final_amount) t " +
            " WHERE t.signed_amount > t.received_amount " +
            " ORDER BY t.sign_time ASC " +
            " LIMIT #{limit}")
    List<StatsWorkbenchRowVO.UnpaidProject> selectUnpaidProjects(@Param("unpaidBefore") LocalDateTime unpaidBefore,
                                                                 @Param("limit") int limit);

}
