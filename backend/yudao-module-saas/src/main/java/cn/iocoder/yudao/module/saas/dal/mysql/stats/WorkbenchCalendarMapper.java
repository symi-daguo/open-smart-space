/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.stats;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 工作台日历：把「有日期语义」的业务事件聚合成一个月的事件流
 *
 * 与 {@link WorkbenchMapper} 同一套约定：
 *   一、租户隔离：这些表在本模块都有 DO（继承 TenantBaseDO），拦截器会补 tenant_id，
 *      所以**不手写 tenant_id**；`deleted = 0` 必须手写（@TableLogic 对原生 SQL 不生效）。
 *      **prj_task 没有 deleted 列**（跟项目级联物理删），写上去直接报「列不存在」。
 *   二、时间一律左闭右开 [from, to)。传进来 to 已经是「次月 1 日」。
 *   三、部门数据范围（v1.1.1 起统一收口）：{@code deptIds} 由 Service 经
 *      {@code DeptScopeUtils.resolveRawDeptScope()} 解析；null = 超管不限。
 *      · prj_project / crm_appointment / crm_customer 有 dept_id，直接过滤；
 *      · prj_task / biz_dispatch_order 无 dept_id，经所属 prj_project.dept_id 收束。
 *
 * 为什么用 UNION ALL 一条 SQL 而不查 6 次：
 *   日历要的是「按月、按天」的合并时间线，分开查再在 Java 里归并，
 *   等于把排序和分组做两遍。数据库一次排完，Java 只负责拆成 day -> items。
 */
@Mapper
public interface WorkbenchCalendarMapper {

    /**
     * 取某个月的全部业务事件
     *
     * 事件来源（各自的日期语义不同，都算「这天有事要做」）：
     *   prj_project.start_date        项目开工
     *   prj_project.plan_end_date     项目计划完工
     *   prj_task.start_time           施工任务开始（表里存的是阶段+动作）
     *   prj_task.end_time             施工任务结束
     *   biz_dispatch_order.plan_start_date  派工计划开始
     *   crm_appointment.appoint_time  客户预约
     *   crm_customer.next_follow_time 客户待跟进
     *
     * @return 每行一个事件：day_text / kind / title / status / time_text / biz_id
     */
    @Select("<script>"
            + "SELECT day_text, kind, title, status, time_text, biz_id "
            + "  FROM ( "
            + "    SELECT to_char(p.start_date, 'YYYY-MM-DD') AS day_text, "
            + "           'project_start' AS kind, "
            + "           p.name AS title, "
            + "           p.status::text AS status, "
            + "           NULL::text AS time_text, "
            + "           p.id::text AS biz_id, "
            + "           p.start_date::timestamp AS sort_time "
            + "      FROM prj_project p "
            + "     WHERE p.deleted = 0 AND p.start_date >= #{from} AND p.start_date &lt; #{to} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "      AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if> "
            + "<if test='selfOnly'> AND p.manager_id = #{ownerId} </if>"

            + "    UNION ALL "
            + "    SELECT to_char(p.plan_end_date, 'YYYY-MM-DD'), "
            + "           'project_end', "
            + "           p.name, "
            + "           p.status::text, "
            + "           NULL::text, "
            + "           p.id::text, "
            + "           p.plan_end_date::timestamp "
            + "      FROM prj_project p "
            + "     WHERE p.deleted = 0 AND p.plan_end_date >= #{from} AND p.plan_end_date &lt; #{to} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "      AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if> "
            + "<if test='selfOnly'> AND p.manager_id = #{ownerId} </if>"

            + "    UNION ALL "
            + "    SELECT to_char(t.start_time::date, 'YYYY-MM-DD'), "
            + "           'task_start', "
            + "           p.name "
            + "             || CASE WHEN t.stage_name IS NULL OR t.stage_name = '' THEN '' "
            + "                     ELSE ' · ' || t.stage_name END "
            + "             || CASE WHEN t.action IS NULL OR t.action = '' THEN '' "
            + "                     ELSE ' · ' || t.action END, "
            + "           t.status::text, "
            + "           to_char(t.start_time, 'HH24:MI'), "
            + "           t.project_id::text, "
            + "           t.start_time "
            + "      FROM prj_task t "
            + "      /* INNER JOIN 而不是 LEFT：项目被软删后，它的施工任务不该再出现在日程里。 "
            + "         LEFT JOIN + COALESCE(项目名) 会让孤儿任务以「施工任务」的名义继续显示 "
            + "         —— 实测有 2200 条测试项目的任务靠这个漏出来，日历一天几十条全是噪音。 */ "
            + "      JOIN prj_project p ON p.id = t.project_id AND p.deleted = 0 "
            + "     WHERE t.start_time >= #{from} AND t.start_time &lt; #{to} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "      AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if> "
            + "<if test='selfOnly'> AND t.owner_id = #{ownerId} </if>"

            + "    UNION ALL "
            + "    SELECT to_char(t.end_time::date, 'YYYY-MM-DD'), "
            + "           'task_end', "
            + "           p.name "
            + "             || CASE WHEN t.stage_name IS NULL OR t.stage_name = '' THEN '' "
            + "                     ELSE ' · ' || t.stage_name END "
            + "             || CASE WHEN t.action IS NULL OR t.action = '' THEN '' "
            + "                     ELSE ' · ' || t.action END, "
            + "           t.status::text, "
            + "           to_char(t.end_time, 'HH24:MI'), "
            + "           t.project_id::text, "
            + "           t.end_time "
            + "      FROM prj_task t "
            + "      JOIN prj_project p ON p.id = t.project_id AND p.deleted = 0 "
            + "     WHERE t.end_time >= #{from} AND t.end_time &lt; #{to} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "      AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if> "
            + "<if test='selfOnly'> AND t.owner_id = #{ownerId} </if>"

            + "    UNION ALL "
            + "    SELECT to_char(d.plan_start_date, 'YYYY-MM-DD'), "
            + "           'dispatch_start', "
            + "           '派工计划', "
            + "           d.status::text, "
            + "           NULL::text, "
            + "           d.project_id::text, "
            + "           d.plan_start_date::timestamp "
            + "      FROM biz_dispatch_order d "
            + "      JOIN prj_project p ON p.id = d.project_id AND p.deleted = 0 "
            + "     WHERE d.deleted = 0 AND d.plan_start_date >= #{from} AND d.plan_start_date &lt; #{to} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "      AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if> "
            + "<if test='selfOnly'> AND 1 = 0 </if>"

            + "    UNION ALL "
            + "    SELECT to_char(a.appoint_time::date, 'YYYY-MM-DD'), "
            + "           'appointment', "
            + "           COALESCE(NULLIF(a.customer_name, ''), '客户预约'), "
            + "           a.status::text, "
            + "           to_char(a.appoint_time, 'HH24:MI'), "
            + "           a.customer_id::text, "
            + "           a.appoint_time "
            + "      FROM crm_appointment a "
            + "     WHERE a.deleted = 0 AND a.appoint_time >= #{from} AND a.appoint_time &lt; #{to} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "      AND a.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if> "
            + "<if test='selfOnly'> AND 1 = 0 </if>"

            + "    UNION ALL "
            + "    SELECT to_char(c.next_follow_time::date, 'YYYY-MM-DD'), "
            + "           'follow', "
            + "           c.name, "
            + "           c.status::text, "
            + "           to_char(c.next_follow_time, 'HH24:MI'), "
            + "           c.id::text, "
            + "           c.next_follow_time "
            + "      FROM crm_customer c "
            + "     WHERE c.deleted = 0 AND c.next_follow_time >= #{from} AND c.next_follow_time &lt; #{to} "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "      AND c.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if> "
            + "<if test='selfOnly'> AND c.owner_id = #{ownerId} </if>"
            + "  ) t "
            + " ORDER BY day_text, sort_time "
            + "</script>")
    List<Map<String, Object>> selectMonthEvents(@Param("from") LocalDate from,
                                                @Param("to") LocalDate to,
                                                @Param("deptIds") Collection<Long> deptIds,
                                                @Param("selfOnly") boolean selfOnly,
                                                @Param("ownerId") Long ownerId);
}
