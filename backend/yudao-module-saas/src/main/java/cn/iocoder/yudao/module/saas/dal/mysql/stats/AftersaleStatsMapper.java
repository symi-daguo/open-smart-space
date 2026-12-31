/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.stats;

import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsAftersaleRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsCommonVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 售后统计聚合查询 Mapper
 *
 * 四条必须知道的约定（与 StatsMapper 的说明一致，这里只写售后特有的）：
 *
 * 一、租户隔离
 *   原生 @Select 同样会被 TenantLineInnerInterceptor 改写，前提是表在 TableInfoHelper
 *    里能查到（模块里有对应 DO 并继承 TenantBaseDO）。crm_aftersale / crm_aftersale_type /
 *    crm_customer 三者都有 DO，所以这里**不手写 tenant_id** —— 手写会变成重复条件。
 *
 * 二、deleted = 0 必须手写
 *    @TableLogic 只对 MP 自动生成的 statement 生效，原生 SQL 绕过了它。
 *    每个 JOIN 进来的表也要各自带 deleted = 0，否则会把删掉的客户/类型算进来。
 *
 * 三、门店筛选走客户
 *    crm_aftersale 没有 dept_id 列。按门店筛时 JOIN crm_customer 取 c.dept_id。
 *    写成 `(#{deptId} = 0 OR c.dept_id = #{deptId})`，不筛时 Service 归一成 0
 *    （dept_id 从 100 起，永远不会有 0，0 当哨兵是安全的）。
 *    客户被删除的工单（LEFT JOIN 后 c.dept_id 为 null）只会出现在「全部门店」视图里。
 *
 * 四、日期区间左闭右开
 *    传进来的 end 已经是「结束日 + 1 天 00:00」，SQL 里统一 `>= start AND < end`。
 *    用 <= end 会漏掉结束日 23:59:59 那一条 —— 统计报表最经典的错账来源。
 *
 * 刻意不 extends BaseMapperX：这里一个实体都不查，全是 COUNT / GROUP BY，
 * 绑一个 DO 进来只会让人误会这里能 selectById。
 */
@Mapper
public interface AftersaleStatsMapper {

    // ==================== 一、KPI ====================

    /**
     * 区间内按建单时间统计的状态分布
     *
     * 用 FILTER 而不是三条 SQL：三个数必须来自**同一批行**，
     * 分三次查会在两次查询之间夹进新工单，导致 待处理 + 处理中 + 已完成 ≠ 总数。
     */
    @Select("SELECT COUNT(*) AS total, " +
            "       COUNT(*) FILTER (WHERE a.status IN (1, 2)) AS pending, " +
            "       COUNT(*) FILTER (WHERE a.status = 3) AS processing, " +
            "       COUNT(*) FILTER (WHERE a.status IN (4, 5)) AS finished " +
            "  FROM crm_aftersale a " +
            "  LEFT JOIN crm_customer c ON c.id = a.customer_id AND c.deleted = 0 " +
            " WHERE a.deleted = 0 " +
            "   AND a.create_time >= #{start} AND a.create_time < #{end} " +
            "   AND (#{deptId} = 0 OR c.dept_id = #{deptId}) " +
            "   AND (#{typeId} = 0 OR a.type_id = #{typeId})")
    StatsAftersaleRespVO.Kpi selectKpi(@Param("start") LocalDateTime start,
                                      @Param("end") LocalDateTime end,
                                      @Param("deptId") long deptId,
                                      @Param("typeId") long typeId);

    /**
     * 当前超时未完成工单数
     *
     * 不受日期区间限制：这是「现在马上要处理」的数字，按区间截取会漏掉
     * 上周就该处理、今天还挂着的单 —— 那种单恰恰最该被看见。
     * status 传 0 表示不限状态（仍然只在 1/2/3 三个未完成状态里选）。
     */
    @Select("SELECT COUNT(*) FROM crm_aftersale a " +
            "  LEFT JOIN crm_customer c ON c.id = a.customer_id AND c.deleted = 0 " +
            " WHERE a.deleted = 0 AND a.status IN (1, 2, 3) " +
            "   AND a.create_time < #{overdueBefore} " +
            "   AND (#{deptId} = 0 OR c.dept_id = #{deptId}) " +
            "   AND (#{typeId} = 0 OR a.type_id = #{typeId}) " +
            "   AND (#{status} = -1 OR a.status = #{status})")
    Long selectOverdueCount(@Param("overdueBefore") LocalDateTime overdueBefore,
                            @Param("deptId") long deptId,
                            @Param("typeId") long typeId,
                            @Param("status") int status);

    // ==================== 二、趋势 ====================

    /** 每日新建工单数，只返回有数据的日期（补 0 在 Service 里做） */
    @Select("SELECT to_char(a.create_time, 'YYYY-MM-DD') AS code, COUNT(*) AS cnt " +
            "  FROM crm_aftersale a " +
            "  LEFT JOIN crm_customer c ON c.id = a.customer_id AND c.deleted = 0 " +
            " WHERE a.deleted = 0 " +
            "   AND a.create_time >= #{start} AND a.create_time < #{end} " +
            "   AND (#{deptId} = 0 OR c.dept_id = #{deptId}) " +
            "   AND (#{typeId} = 0 OR a.type_id = #{typeId}) " +
            "   AND (#{status} = -1 OR a.status = #{status}) " +
            " GROUP BY to_char(a.create_time, 'YYYY-MM-DD')")
    List<StatsCommonVO.CodeCount> selectCreatedTrend(@Param("start") LocalDateTime start,
                                                     @Param("end") LocalDateTime end,
                                                     @Param("deptId") long deptId,
                                                     @Param("typeId") long typeId,
                                                     @Param("status") int status);

    /**
     * 每日完工工单数，按**完工时间**归日
     *
     * 不是「建单时间落在区间且今天完成的」—— 那样 9 月建的、10 月才修完的单
     * 会落在 9 月的柱子里，折线看起来像「9 月就把活干完了」。
     */
    @Select("SELECT to_char(a.finish_time, 'YYYY-MM-DD') AS code, COUNT(*) AS cnt " +
            "  FROM crm_aftersale a " +
            "  LEFT JOIN crm_customer c ON c.id = a.customer_id AND c.deleted = 0 " +
            " WHERE a.deleted = 0 " +
            "   AND a.finish_time >= #{start} AND a.finish_time < #{end} " +
            "   AND (#{deptId} = 0 OR c.dept_id = #{deptId}) " +
            "   AND (#{typeId} = 0 OR a.type_id = #{typeId}) " +
            "   AND (#{status} = -1 OR a.status = #{status}) " +
            " GROUP BY to_char(a.finish_time, 'YYYY-MM-DD')")
    List<StatsCommonVO.CodeCount> selectFinishedTrend(@Param("start") LocalDateTime start,
                                                      @Param("end") LocalDateTime end,
                                                      @Param("deptId") long deptId,
                                                      @Param("typeId") long typeId,
                                                      @Param("status") int status);

    // ==================== 三、类型 / 来源分布 ====================

    /**
     * 按售后类型分布
     *
     * LEFT JOIN 售后类型表并把名称一起取回来：类型被停用/删除后 t.name 为 null，
     * Service 统一兜成「未选类型」—— 这类单本身就该被看见，不能因为翻译不出名字就消失。
     */
    @Select("SELECT CAST(a.type_id AS VARCHAR) AS code, " +
            "       COALESCE(t.name, '未选类型') AS label, " +
            "       COUNT(*) AS cnt " +
            "  FROM crm_aftersale a " +
            "  LEFT JOIN crm_aftersale_type t ON t.id = a.type_id AND t.deleted = 0 " +
            "  LEFT JOIN crm_customer c ON c.id = a.customer_id AND c.deleted = 0 " +
            " WHERE a.deleted = 0 " +
            "   AND a.create_time >= #{start} AND a.create_time < #{end} " +
            "   AND (#{deptId} = 0 OR c.dept_id = #{deptId}) " +
            "   AND (#{typeId} = 0 OR a.type_id = #{typeId}) " +
            "   AND (#{status} = -1 OR a.status = #{status}) " +
            " GROUP BY a.type_id, t.name " +
            " ORDER BY cnt DESC")
    List<StatsCommonVO.CodeCount> selectGroupByType(@Param("start") LocalDateTime start,
                                                    @Param("end") LocalDateTime end,
                                                    @Param("deptId") long deptId,
                                                    @Param("typeId") long typeId,
                                                    @Param("status") int status);

    /** 按来源分布（1 客户报修 2 内部创建 3 项目转售后），中文名在 Service 里补 */
    @Select("SELECT CAST(a.source AS VARCHAR) AS code, COUNT(*) AS cnt " +
            "  FROM crm_aftersale a " +
            "  LEFT JOIN crm_customer c ON c.id = a.customer_id AND c.deleted = 0 " +
            " WHERE a.deleted = 0 " +
            "   AND a.create_time >= #{start} AND a.create_time < #{end} " +
            "   AND (#{deptId} = 0 OR c.dept_id = #{deptId}) " +
            "   AND (#{typeId} = 0 OR a.type_id = #{typeId}) " +
            "   AND (#{status} = -1 OR a.status = #{status}) " +
            " GROUP BY a.source " +
            " ORDER BY cnt DESC")
    List<StatsCommonVO.CodeCount> selectGroupBySource(@Param("start") LocalDateTime start,
                                                      @Param("end") LocalDateTime end,
                                                      @Param("deptId") long deptId,
                                                      @Param("typeId") long typeId,
                                                      @Param("status") int status);

    // ==================== 四、师傅排行 ====================

    /**
     * 处理工单数 TOP 10（含平均处理时长）
     *
     * 平均时长只对「接单时间和完工时间都有值」的单求：还在服务中的单没有完工时间，
     * 把它们算进去会让处理时长凭空变短。完工判定用 status IN (4, 5) 而不是
     * finish_time IS NOT NULL —— 完工后被关单的单也干过活，但关单不改 finish_time，
     * 用 finish_time 判断反而更宽松；这里用状态是为了和页面上的「已完成」口径一致。
     */
    @Select("SELECT a.assign_user_id AS userId, " +
            "       COUNT(*) AS cnt, " +
            "       COUNT(*) FILTER (WHERE a.status IN (4, 5)) AS finishedCnt, " +
            "       AVG(EXTRACT(EPOCH FROM (a.finish_time - a.accept_time)) / 3600.0) " +
            "           FILTER (WHERE a.finish_time IS NOT NULL AND a.accept_time IS NOT NULL) AS avgHours " +
            "  FROM crm_aftersale a " +
            "  LEFT JOIN crm_customer c ON c.id = a.customer_id AND c.deleted = 0 " +
            " WHERE a.deleted = 0 AND a.assign_user_id IS NOT NULL " +
            "   AND a.create_time >= #{start} AND a.create_time < #{end} " +
            "   AND (#{deptId} = 0 OR c.dept_id = #{deptId}) " +
            "   AND (#{typeId} = 0 OR a.type_id = #{typeId}) " +
            "   AND (#{status} = -1 OR a.status = #{status}) " +
            " GROUP BY a.assign_user_id " +
            " ORDER BY cnt DESC, finishedCnt DESC " +
            " LIMIT 10")
    List<StatsAftersaleRespVO.Worker> selectWorkerRank(@Param("start") LocalDateTime start,
                                                       @Param("end") LocalDateTime end,
                                                       @Param("deptId") long deptId,
                                                       @Param("typeId") long typeId,
                                                       @Param("status") int status);

    // ==================== 五、超时清单 ====================

    /**
     * 超时未完成工单清单
     *
     * 和 selectOverdueCount 用同一组条件（除了 LIMIT），否则会出现
     * 「卡片显示 8 单、清单只有 5 条」这种对不上的情况。
     * 按建单时间升序：拖得最久的最该先处理。
     * 上限 50 条 —— 真的超过 50 单，问题已经不在这一页能解决的范围里了。
     */
    @Select("SELECT a.id, a.ticket_no AS ticketNo, c.name AS customerName, " +
            "       COALESCE(t.name, '未选类型') AS typeName, " +
            "       a.assign_user_id AS assignUserId, a.status, a.urgency, a.create_time AS createTime " +
            "  FROM crm_aftersale a " +
            "  LEFT JOIN crm_aftersale_type t ON t.id = a.type_id AND t.deleted = 0 " +
            "  LEFT JOIN crm_customer c ON c.id = a.customer_id AND c.deleted = 0 " +
            " WHERE a.deleted = 0 AND a.status IN (1, 2, 3) " +
            "   AND a.create_time < #{overdueBefore} " +
            "   AND (#{deptId} = 0 OR c.dept_id = #{deptId}) " +
            "   AND (#{typeId} = 0 OR a.type_id = #{typeId}) " +
            "   AND (#{status} = -1 OR a.status = #{status}) " +
            " ORDER BY a.create_time ASC " +
            " LIMIT 50")
    List<StatsAftersaleRespVO.OverdueTicket> selectOverdueList(@Param("overdueBefore") LocalDateTime overdueBefore,
                                                               @Param("deptId") long deptId,
                                                               @Param("typeId") long typeId,
                                                               @Param("status") int status);

}
