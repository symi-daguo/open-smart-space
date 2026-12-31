/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.stats;

import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsCommonVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 数据统计聚合查询 Mapper
 *
 * 三件必须知道的事
 * ============================================================
 *
 * 一、租户隔离谁来做
 *   租户拦截器（TenantLineInnerInterceptor）在 Executor 层改写 SQL，
 *   **原生 @Select 也会被改写**，不是只有 MyBatis-Plus 的 wrapper 才走。
 *   它按表名判断是否补 tenant_id：表能被 TableInfoHelper 找到（即模块里有对应 DO），
 *   且 DO 继承 TenantBaseDO（或至少没挂 @TenantIgnore），就补。
 *   所以本文件里**不手写 tenant_id** —— 手写会变成
 *   `WHERE tenant_id = 1 AND tenant_id = 1`（不报错，但纯噪音），
 *   更要命的是 JOIN 的表会被补进 ON 里，导致「公开产品」（scope = 2，
 *   tenant_id 属平台租户）取不到值。这是本项目 IoT 看板踩过的坑，
 *   口径以 DashboardMapper 的注释为准。
 *
 *   与之相对的：`deleted = 0` 必须手写。@TableLogic 只对 MP 自动生成的 statement 生效，
 *   原生 SQL 绕过了它。本文件每条 SQL 的每个有 deleted 列的表都带了 deleted = 0；
 *   stock_flow 例外 —— 它是只增不改的流水表，物理上就没有 deleted 列，
 *   写了会直接报「列不存在」。
 *
 *   唯一的例外是售后表 crm_aftersale：本模块落地时它还没有 DO，TableInfoHelper 找不到表，
 *   拦截器会当成「不是本项目的表」直接跳过（不补 tenant_id）。现在售后板块的
 *   AftersaleDO 已经落地，这条 SQL 自动开始走租户隔离，代码不用改。
 *   但它的状态码仍在并行演进，所以 Service 必须用 try-catch 兜住、失败就返回 0。
 *
 * 二、门店筛选不传时怎么办
 *   写成 `(#{deptId} = 0 OR dept_id = #{deptId})`，Service 把「不筛门店」归一成 0。
 *   不用 `&lt;if&gt;` 动态 SQL（@Select 里写 &lt;script&gt; 要把每个尖括号转义，
 *   一条 SQL 五六个条件会让可读性崩掉），也不用 `#{deptId} IS NULL`
 *   （PG 对「类型未知的 NULL 参数」会抛 42P18，必须显式 CAST，同样是噪音）。
 *   dept_id 列 NOT NULL 且实际取值从 101 起，永远不会有 0，所以 0 当哨兵是安全的。
 *
 * 三、日期区间一律左闭右开
 *   传进来的 end 已经是「结束日 + 1 天的 00:00:00」，SQL 里统一写 `&gt;= start AND &lt; end`。
 *   用 `&lt;= end` 会漏掉结束日 23:59:59 的那条记录 —— 统计报表最经典的错账来源。
 *
 * 另外：这里刻意不 extends BaseMapperX&lt;XxxDO&gt;。统计一个实体都不查，
 * 全是 COUNT / SUM / GROUP BY，绑一个 DO 进来只会让人误会这里能 selectById。
 */
@Mapper
public interface StatsMapper {

    // ==================== 一、工作台 KPI ====================

    /**
     * 区间内收入 / 支出合计
     *
     * status = 0 才是有效凭证：已冲正（1）的凭证在账面上已被反向流水抵消，
     * 再算一次就是重复计账。
     * 按 pay_time 归集而不是 create_time —— 一张 10 月底打款、11 月补录的凭证属于 10 月。
     */
    @Select("SELECT COALESCE(SUM(CASE WHEN biz_type = 1 THEN amount ELSE 0 END), 0) AS revenue, " +
            "       COALESCE(SUM(CASE WHEN biz_type = 2 THEN amount ELSE 0 END), 0) AS cost " +
            "  FROM fin_voucher " +
            " WHERE deleted = 0 AND status = 0 AND pay_time >= #{start} AND pay_time < #{end} " +
            "   AND (#{deptId} = 0 OR dept_id = #{deptId})")
    StatsCommonVO.AmountPair selectVoucherSummary(@Param("start") LocalDateTime start,
                                                  @Param("end") LocalDateTime end,
                                                  @Param("deptId") long deptId);

    /**
     * 区间内签约客户数（status = 3）
     */
    @Select("SELECT COUNT(*) FROM crm_customer " +
            " WHERE deleted = 0 AND status = 3 AND create_time >= #{start} AND create_time < #{end} " +
            "   AND (#{deptId} = 0 OR dept_id = #{deptId})")
    Long selectSignedCustomerCount(@Param("start") LocalDateTime start,
                                   @Param("end") LocalDateTime end,
                                   @Param("deptId") long deptId);

    /**
     * 区间内新开项目数
     *
     * 排除已作废（status = 4）：作废的项目等于没开过，算进「本月新开」会让
     * 项目经理的业绩虚高。
     */
    @Select("SELECT COUNT(*) FROM prj_project " +
            " WHERE deleted = 0 AND status <> 4 AND create_time >= #{start} AND create_time < #{end} " +
            "   AND (#{deptId} = 0 OR dept_id = #{deptId})")
    Long selectNewProjectCount(@Param("start") LocalDateTime start,
                               @Param("end") LocalDateTime end,
                               @Param("deptId") long deptId);

    /**
     * 待审核采购单数（status = 2）
     *
     * 这是工作台上唯一一个「跟时间无关」的待办数：三个月前提交还没审的单子
     * 依然是待办，按区间筛反而会把最该催的那几张藏起来。
     */
    @Select("SELECT COUNT(*) FROM pur_order WHERE deleted = 0 AND status = 2 " +
            "   AND (#{deptId} = 0 OR dept_id = #{deptId})")
    Long selectPendingPurchaseCount(@Param("deptId") long deptId);

    /**
     * 库存总值 = Σ（在库数量 × 加权平均成本价）
     *
     * 只算 quantity &gt; 0 的行：0 库存不占钱，负库存（理论上不该出现）也不该倒扣总资产。
     * 不 join prd_product 的原因见 StatsStockRespVO 的类注释（租户拦截器会把
     * 公开产品的价格打掉，反而少算）。
     */
    @Select("SELECT COALESCE(SUM(quantity * COALESCE(cost_price, 0)), 0) " +
            "  FROM stock_balance WHERE deleted = 0 AND quantity > 0")
    BigDecimal selectStockValue();

    /**
     * 待处理售后数
     *
     * 口径：status ∈ (1 待派单, 2 待接收, 3 服务中) —— 也就是「还没完结」的工单。
     * 只数 status = 1 会让「已派出去但师傅还没接」的单子从待办里消失，
     * 而这类单子恰恰是最该催的。
     *
     * 这条查询放在独立方法里，由 Service 用 try-catch 包住：
     * 售后板块是并行开发的，表结构（连列名和状态码）都可能还在动。
     * 一旦 SQL 报错 → 记 warn → 待处理售后按 0 返回。
     * 绝不能让「售后板块的改动」把整个工作台拖成 500 —— 老板打开首页要看的
     * 是收入，不是一张状态码还在变的表。
     *
     * 租户隔离：AftersaleDO 继承 TenantBaseDO，拦截器会给它补 tenant_id。
     * 这条 SQL 落地时（售后 DO 还没写）是不补的，现在自动补上了，代码不用改。
     */
    @Select("SELECT COUNT(*) FROM crm_aftersale WHERE deleted = 0 AND status IN (1, 2, 3) " +
            "   AND (#{deptId} = 0 OR dept_id = #{deptId})")
    Long selectPendingAftersaleCount(@Param("deptId") long deptId);

    /**
     * 设备总数 / 在线数
     *
     * 在线判定用 available 而不是别的列：iot_device 没有 status 列，
     * available 表示「最近一次同步时 HA 里这个实体不是 unavailable」，
     * 与 IoT 看板用的是同一个口径，两个页面的在线数不会打架。
     */
    @Select("SELECT COUNT(*) AS device_total, " +
            "       COALESCE(SUM(CASE WHEN available THEN 1 ELSE 0 END), 0) AS device_online " +
            "  FROM iot_device WHERE deleted = 0")
    StatsCommonVO.DeviceKpi selectDeviceKpi();

    /**
     * 按月汇总的收支（近 N 个月的趋势图）
     *
     * 不返回没有数据的月份：补零放在 Service 里做（要按「连续 6 个自然月」补，
     * SQL 里补得写 generate_series，PG 专有且和租户改写叠加后不好读）。
     */
    @Select("SELECT to_char(pay_time, 'YYYY-MM') AS period, " +
            "       COALESCE(SUM(CASE WHEN biz_type = 1 THEN amount ELSE 0 END), 0) AS revenue, " +
            "       COALESCE(SUM(CASE WHEN biz_type = 2 THEN amount ELSE 0 END), 0) AS cost " +
            "  FROM fin_voucher " +
            " WHERE deleted = 0 AND status = 0 AND pay_time >= #{start} AND pay_time < #{end} " +
            "   AND (#{deptId} = 0 OR dept_id = #{deptId}) " +
            " GROUP BY to_char(pay_time, 'YYYY-MM') " +
            " ORDER BY period")
    List<StatsCommonVO.MonthFinance> selectVoucherMonthTrend(@Param("start") LocalDateTime start,
                                                             @Param("end") LocalDateTime end,
                                                             @Param("deptId") long deptId);

    // ==================== 二、客户统计 ====================

    /**
     * 客户按状态分组
     */
    @Select("SELECT CAST(status AS VARCHAR) AS code, COUNT(*) AS cnt " +
            "  FROM crm_customer " +
            " WHERE deleted = 0 AND create_time >= #{start} AND create_time < #{end} " +
            "   AND (#{deptId} = 0 OR dept_id = #{deptId}) " +
            " GROUP BY status ORDER BY status")
    List<StatsCommonVO.CodeCount> selectCustomerGroupByStatus(@Param("start") LocalDateTime start,
                                                              @Param("end") LocalDateTime end,
                                                              @Param("deptId") long deptId);

    /**
     * 客户按来源渠道分组
     *
     * channel_id 为空的分到一组（code 为 null），由 Service 标成「未填渠道」。
     * 这不是瑕疵：门店在门口随手记的客户经常不填渠道，「未填」本身就是
     * 一个该被看见的数 —— 它往往占了三分之一。
     */
    @Select("SELECT CAST(channel_id AS VARCHAR) AS code, COUNT(*) AS cnt " +
            "  FROM crm_customer " +
            " WHERE deleted = 0 AND create_time >= #{start} AND create_time < #{end} " +
            "   AND (#{deptId} = 0 OR dept_id = #{deptId}) " +
            " GROUP BY channel_id ORDER BY cnt DESC")
    List<StatsCommonVO.CodeCount> selectCustomerGroupByChannel(@Param("start") LocalDateTime start,
                                                               @Param("end") LocalDateTime end,
                                                               @Param("deptId") long deptId);

    /**
     * 客户按业务员分组
     *
     * 跨模块 join 了 system_users：统计页要给老板看「谁拉来的客」，
     * 只给一个 owner_id 等于没给。system_users 同样继承了 TenantBaseDO，
     * tenant_id 由拦截器补进 ON，deleted 必须自己写。
     * 员工被删掉之后客户还在，所以用 LEFT JOIN + COALESCE 兜底成「未分配」。
     */
    @Select("SELECT CAST(c.owner_id AS VARCHAR) AS code, " +
            "       COALESCE(u.nickname, u.username, '未分配') AS label, " +
            "       COUNT(*) AS cnt " +
            "  FROM crm_customer c " +
            "  LEFT JOIN system_users u ON u.id = c.owner_id AND u.deleted = 0 " +
            " WHERE c.deleted = 0 AND c.create_time >= #{start} AND c.create_time < #{end} " +
            "   AND (#{deptId} = 0 OR c.dept_id = #{deptId}) " +
            " GROUP BY c.owner_id, u.nickname, u.username " +
            " ORDER BY cnt DESC")
    List<StatsCommonVO.CodeCount> selectCustomerGroupByOwner(@Param("start") LocalDateTime start,
                                                             @Param("end") LocalDateTime end,
                                                             @Param("deptId") long deptId);

    /**
     * 本月新增 vs 上月新增（自然月，与页面上的日期区间无关）
     *
     * 一条 SQL 同时算两个窗口，靠 WHERE 先把范围收到「上月 1 号 ~ 本月末」，
     * 再用 CASE 分流。查两次也能做，但两个数一旦日期条件写得不一致，
     * 环比就会算出一个没人能解释的百分比。
     */
    @Select("SELECT COALESCE(SUM(CASE WHEN create_time >= #{curStart} THEN 1 ELSE 0 END), 0) AS current_count, " +
            "       COALESCE(SUM(CASE WHEN create_time < #{curStart} THEN 1 ELSE 0 END), 0) AS previous_count " +
            "  FROM crm_customer " +
            " WHERE deleted = 0 " +
            "   AND create_time >= #{prevStart} AND create_time < #{curEnd} " +
            "   AND (#{deptId} = 0 OR dept_id = #{deptId})")
    StatsCommonVO.CountPair selectCustomerNewPair(@Param("curStart") LocalDateTime curStart,
                                                  @Param("curEnd") LocalDateTime curEnd,
                                                  @Param("prevStart") LocalDateTime prevStart,
                                                  @Param("deptId") long deptId);

    // ==================== 三、项目统计 ====================

    /**
     * 项目按状态分组
     */
    @Select("SELECT CAST(status AS VARCHAR) AS code, COUNT(*) AS cnt " +
            "  FROM prj_project " +
            " WHERE deleted = 0 AND create_time >= #{start} AND create_time < #{end} " +
            "   AND (#{deptId} = 0 OR dept_id = #{deptId}) " +
            " GROUP BY status ORDER BY status")
    List<StatsCommonVO.CodeCount> selectProjectGroupByStatus(@Param("start") LocalDateTime start,
                                                             @Param("end") LocalDateTime end,
                                                             @Param("deptId") long deptId);

    /**
     * 项目按门店分组的项目数与签约金额
     *
     * 金额取关联方案的折后总额（plan_main.final_amount）：prj_project 表不存金额。
     *
     * 【只算已签约及以后的方案】plan_main.status：1 草稿 / 2 待签单 / 3 已签约 /
     * 4 施工中 / 5 已完工。草稿和待签单的 final_amount 是**报价**不是成交额，
     * 算进「签约金额」会让这个数随销售改折扣而跳动，老板一眼就能看穿。
     * 所以过滤条件写在 SUM 的 CASE 里而不是 WHERE —— 写在 WHERE 会把
     * 「方案还在草稿」的项目整行滤掉，项目数（cnt）也跟着变少，那是另一个错。
     *
     * 方案被删了（deleted = 1）就是 0，不猜、不取 plan_item 反算。
     */
    @Select("SELECT CAST(p.dept_id AS VARCHAR) AS code, " +
            "       COALESCE(d.name, CONCAT('部门 #', p.dept_id)) AS label, " +
            "       COUNT(*) AS cnt, " +
            "       COALESCE(SUM(CASE WHEN pl.status >= 3 THEN pl.final_amount ELSE 0 END), 0) AS amount " +
            "  FROM prj_project p " +
            "  LEFT JOIN plan_main pl ON pl.id = p.plan_id AND pl.deleted = 0 " +
            "  LEFT JOIN system_dept d ON d.id = p.dept_id AND d.deleted = 0 " +
            " WHERE p.deleted = 0 AND p.create_time >= #{start} AND p.create_time < #{end} " +
            "   AND (#{deptId} = 0 OR p.dept_id = #{deptId}) " +
            " GROUP BY p.dept_id, d.name " +
            " ORDER BY amount DESC")
    List<StatsCommonVO.CodeCount> selectProjectGroupByDept(@Param("start") LocalDateTime start,
                                                           @Param("end") LocalDateTime end,
                                                           @Param("deptId") long deptId);

    /**
     * 本月签约金额 vs 上月签约金额
     *
     * 同样先收窄到「上月 1 号 ~ 本月末」，再用 CASE 分流，保证两个数同源。
     *
     * 口径与工作台「本月签约额」统一到 prj_project.sign_time：
     * 项目统计原先按 create_time 算，导致「本月新开、下月才签」的项目
     * 两个页面一个算本月一个算下月。签约时间才是成交归属月份。
     * 判定条件也和工作台一致：sign_status = 3 且 contract_id 非空，金额取
     * plan_main.status >= 3 的折后总额。
     */
    @Select("SELECT COALESCE(SUM(CASE WHEN p.sign_time >= #{curStart} THEN pl.final_amount ELSE 0 END), 0) AS current_amount, " +
            "       COALESCE(SUM(CASE WHEN p.sign_time < #{curStart} THEN pl.final_amount ELSE 0 END), 0) AS previous_amount " +
            "  FROM prj_project p " +
            "  JOIN plan_main pl ON pl.id = p.plan_id AND pl.deleted = 0 AND pl.status >= 3 " +
            " WHERE p.deleted = 0 AND p.status <> 4 " +
            "   AND p.sign_status = 3 AND p.contract_id IS NOT NULL " +
            "   AND p.sign_time >= #{prevStart} AND p.sign_time < #{curEnd} " +
            "   AND (#{deptId} = 0 OR p.dept_id = #{deptId})")
    StatsCommonVO.AmountCompare selectProjectAmountCompare(@Param("curStart") LocalDateTime curStart,
                                                           @Param("curEnd") LocalDateTime curEnd,
                                                           @Param("prevStart") LocalDateTime prevStart,
                                                           @Param("deptId") long deptId);

    // ==================== 四、采购统计 ====================

    /**
     * 采购单按状态分组的单数与金额
     */
    @Select("SELECT CAST(status AS VARCHAR) AS code, COUNT(*) AS cnt, " +
            "       COALESCE(SUM(total_amount), 0) AS amount " +
            "  FROM pur_order " +
            " WHERE deleted = 0 AND create_time >= #{start} AND create_time < #{end} " +
            "   AND (#{deptId} = 0 OR dept_id = #{deptId}) " +
            " GROUP BY status ORDER BY status")
    List<StatsCommonVO.CodeCount> selectPurchaseGroupByStatus(@Param("start") LocalDateTime start,
                                                              @Param("end") LocalDateTime end,
                                                              @Param("deptId") long deptId);

    /**
     * 供应商 TOP 10（按采购金额）
     *
     * 已取消（status = 5）不进榜：取消的单没花过钱，上榜会让老板以为
     * 这家供应商很贵。
     */
    @Select("SELECT CAST(o.supplier_id AS VARCHAR) AS code, " +
            "       COALESCE(s.name, CONCAT('供应商 #', o.supplier_id)) AS label, " +
            "       COUNT(*) AS cnt, " +
            "       COALESCE(SUM(o.total_amount), 0) AS amount " +
            "  FROM pur_order o " +
            "  LEFT JOIN pur_supplier s ON s.id = o.supplier_id AND s.deleted = 0 " +
            " WHERE o.deleted = 0 AND o.status <> 5 " +
            "   AND o.create_time >= #{start} AND o.create_time < #{end} " +
            "   AND (#{deptId} = 0 OR o.dept_id = #{deptId}) " +
            " GROUP BY o.supplier_id, s.name " +
            " ORDER BY amount DESC LIMIT 10")
    List<StatsCommonVO.CodeCount> selectPurchaseTopSupplier(@Param("start") LocalDateTime start,
                                                            @Param("end") LocalDateTime end,
                                                            @Param("deptId") long deptId);

    /**
     * 近 6 个月采购金额趋势
     */
    @Select("SELECT to_char(create_time, 'YYYY-MM') AS code, " +
            "       COUNT(*) AS cnt, " +
            "       COALESCE(SUM(total_amount), 0) AS amount " +
            "  FROM pur_order " +
            " WHERE deleted = 0 AND status <> 5 " +
            "   AND create_time >= #{start} AND create_time < #{end} " +
            "   AND (#{deptId} = 0 OR dept_id = #{deptId}) " +
            " GROUP BY to_char(create_time, 'YYYY-MM') " +
            " ORDER BY code")
    List<StatsCommonVO.CodeCount> selectPurchaseMonthTrend(@Param("start") LocalDateTime start,
                                                           @Param("end") LocalDateTime end,
                                                           @Param("deptId") long deptId);

    // ==================== 五、库存统计 ====================

    /**
     * 按仓库分组的 SKU 数 / 数量 / 金额
     *
     * 【时点快照，不随日期区间变化】库存余额表存的是「现在有多少」，
     * 没有历史快照表就画不出「上个月的库存」。页面上的日期区间只管
     * 滞销判定和周转率，这一点在页面上会写清楚，不能让人以为切了日期
     * 就能看历史库存。
     *
     * 门店筛选打在 stock_warehouse.dept_id 上：stock_balance 自己没有部门列。
     * 因为筛选条件写在 WHERE 里，deptId 非 0 时 LEFT JOIN 会退化成 INNER JOIN，
     * 这正是想要的效果（只看这个门店的仓）。
     */
    @Select("SELECT sb.warehouse_id AS warehouse_id, " +
            "       COALESCE(w.name, '已删除仓库') AS warehouse_name, " +
            "       COUNT(DISTINCT sb.product_id) AS sku_count, " +
            "       COALESCE(SUM(sb.quantity), 0) AS quantity, " +
            "       COALESCE(SUM(sb.quantity * COALESCE(sb.cost_price, 0)), 0) AS amount " +
            "  FROM stock_balance sb " +
            "  INNER JOIN stock_warehouse w ON w.id = sb.warehouse_id AND w.deleted = 0 " +
            " WHERE sb.deleted = 0 AND sb.quantity > 0 " +
            "   AND (#{deptId} = 0 OR w.dept_id = #{deptId}) " +
            " GROUP BY sb.warehouse_id, w.name " +
            " ORDER BY amount DESC")
    List<StatsCommonVO.WarehouseStat> selectStockGroupByWarehouse(@Param("deptId") long deptId);

    /**
     * 在库 SKU 总数（去重）
     *
     * 不能拿「按仓库分组」的结果把每行 sku_count 加起来：同一个产品放在两个仓，
     * 两个仓各算 1 个 SKU，加起来就变成 2 个，页面上「128 个 SKU」会凭空翻倍。
     * 去重只能回到全表算。
     */
    @Select("SELECT COUNT(DISTINCT sb.product_id) " +
            "  FROM stock_balance sb " +
            "  INNER JOIN stock_warehouse w ON w.id = sb.warehouse_id AND w.deleted = 0 " +
            " WHERE sb.deleted = 0 AND sb.quantity > 0 " +
            "   AND (#{deptId} = 0 OR w.dept_id = #{deptId})")
    Long selectStockSkuCount(@Param("deptId") long deptId);

    /**
     * 滞销产品：在库但超过 N 天没有出库
     *
     * 用「子查询先算出每个产品最后一次出库时间」而不是逐产品查一次 ——
     * 统计页最忌讳 for 里 selectCount，几百个产品就是几百次往返。
     * 子查询里的 stock_flow 同样会被拦截器补 tenant_id（它有 DO），
     * 但 deleted 这一列它没有，所以子查询里也不能写 deleted = 0。
     *
     * HAVING 里同时判 IS NULL（从未出库）和 &lt; 阈值（太久没出库）：
     * 「从没卖动过」比「61 天没卖动」更该被看见，不能漏。
     */
    @Select("SELECT sb.product_id AS product_id, " +
            "       COALESCE(p.name, CONCAT('产品 #', sb.product_id)) AS product_name, " +
            "       COALESCE(SUM(sb.quantity), 0) AS quantity, " +
            "       COALESCE(SUM(sb.quantity * COALESCE(sb.cost_price, 0)), 0) AS amount, " +
            "       MAX(f.last_out) AS last_out_time " +
            "  FROM stock_balance sb " +
            "  LEFT JOIN (SELECT product_id, MAX(create_time) AS last_out " +
            "               FROM stock_flow WHERE direction = 2 GROUP BY product_id) f " +
            "         ON f.product_id = sb.product_id " +
            "  LEFT JOIN prd_product p ON p.id = sb.product_id AND p.deleted = 0 " +
            "  INNER JOIN stock_warehouse w ON w.id = sb.warehouse_id AND w.deleted = 0 " +
            " WHERE sb.deleted = 0 AND sb.quantity > 0 " +
            "   AND (#{deptId} = 0 OR w.dept_id = #{deptId}) " +
            " GROUP BY sb.product_id, p.name " +
            "HAVING MAX(f.last_out) IS NULL OR MAX(f.last_out) < #{threshold} " +
            " ORDER BY amount DESC LIMIT 100")
    List<StatsCommonVO.SlowMoving> selectStockSlowMoving(@Param("threshold") LocalDateTime threshold,
                                                         @Param("deptId") long deptId);

    /**
     * 区间内出库 / 入库总量（周转率用）
     *
     * direction：1 入库 2 出库（stock_flow 用 direction 表达方向，
     * biz_type 只说明是哪类单据，调拨和领料都会产生一条出库）。
     */
    @Select("SELECT COALESCE(SUM(CASE WHEN f.direction = 2 THEN f.quantity ELSE 0 END), 0) AS out_qty, " +
            "       COALESCE(SUM(CASE WHEN f.direction = 1 THEN f.quantity ELSE 0 END), 0) AS in_qty " +
            "  FROM stock_flow f " +
            "  INNER JOIN stock_warehouse w ON w.id = f.warehouse_id AND w.deleted = 0 " +
            " WHERE f.create_time >= #{start} AND f.create_time < #{end} " +
            "   AND (#{deptId} = 0 OR w.dept_id = #{deptId})")
    StatsCommonVO.FlowPair selectStockFlowPair(@Param("start") LocalDateTime start,
                                               @Param("end") LocalDateTime end,
                                               @Param("deptId") long deptId);

    // ==================== 六、财务统计 ====================

    /**
     * 按收支分类 TOP 10
     *
     * fin_voucher 没有 category_id（也不该有：分类是字典，不是外键），
     * 只有 income_type / expense_type 两个字符串列。收入凭证填前者，
     * 支出凭证填后者，所以用 COALESCE(NULLIF(...), NULLIF(...), '未分类') 合并成一列。
     *
     * code 里带 biz_type 前缀：收入和支出的「其他」是两个完全不同的东西，
     * 只按名字分组会把它们并成一行。
     */
    @Select("SELECT CONCAT(CAST(biz_type AS VARCHAR), '|', " +
            "              COALESCE(NULLIF(income_type, ''), NULLIF(expense_type, ''), '未分类')) AS code, " +
            "       COALESCE(NULLIF(income_type, ''), NULLIF(expense_type, ''), '未分类') AS label, " +
            "       COUNT(*) AS cnt, " +
            "       COALESCE(SUM(amount), 0) AS amount " +
            "  FROM fin_voucher " +
            " WHERE deleted = 0 AND status = 0 AND pay_time >= #{start} AND pay_time < #{end} " +
            "   AND (#{deptId} = 0 OR dept_id = #{deptId}) " +
            " GROUP BY biz_type, COALESCE(NULLIF(income_type, ''), NULLIF(expense_type, ''), '未分类') " +
            " ORDER BY amount DESC LIMIT 10")
    List<StatsCommonVO.CodeCount> selectFinanceGroupByCategory(@Param("start") LocalDateTime start,
                                                               @Param("end") LocalDateTime end,
                                                               @Param("deptId") long deptId);

}
