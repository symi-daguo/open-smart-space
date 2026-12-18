package cn.iocoder.yudao.module.saas.dal.mysql.stats;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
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
    @Select("""
            SELECT day_text, kind, title, status, time_text, biz_id
              FROM (
                    SELECT to_char(start_date, 'YYYY-MM-DD') AS day_text,
                           'project_start' AS kind,
                           name AS title,
                           status::text AS status,
                           NULL::text AS time_text,
                           id::text AS biz_id,
                           start_date::timestamp AS sort_time
                      FROM prj_project
                     WHERE deleted = 0 AND start_date >= #{from} AND start_date < #{to}

                    UNION ALL
                    SELECT to_char(plan_end_date, 'YYYY-MM-DD'),
                           'project_end',
                           name,
                           status::text,
                           NULL::text,
                           id::text,
                           plan_end_date::timestamp
                      FROM prj_project
                     WHERE deleted = 0 AND plan_end_date >= #{from} AND plan_end_date < #{to}

                    UNION ALL
                    SELECT to_char(t.start_time::date, 'YYYY-MM-DD'),
                           'task_start',
                           p.name
                             || CASE WHEN t.stage_name IS NULL OR t.stage_name = '' THEN ''
                                     ELSE ' · ' || t.stage_name END
                             || CASE WHEN t.action IS NULL OR t.action = '' THEN ''
                                     ELSE ' · ' || t.action END,
                           t.status::text,
                           to_char(t.start_time, 'HH24:MI'),
                           t.project_id::text,
                           t.start_time
                      FROM prj_task t
                      /* INNER JOIN 而不是 LEFT：项目被软删后，它的施工任务不该再出现在日程里。
                         LEFT JOIN + COALESCE(项目名) 会让孤儿任务以「施工任务」的名义继续显示
                         —— 实测有 2200 条测试项目的任务靠这个漏出来，日历一天几十条全是噪音。 */
                      JOIN prj_project p ON p.id = t.project_id AND p.deleted = 0
                     WHERE t.start_time >= #{from} AND t.start_time < #{to}

                    UNION ALL
                    SELECT to_char(t.end_time::date, 'YYYY-MM-DD'),
                           'task_end',
                           p.name
                             || CASE WHEN t.stage_name IS NULL OR t.stage_name = '' THEN ''
                                     ELSE ' · ' || t.stage_name END
                             || CASE WHEN t.action IS NULL OR t.action = '' THEN ''
                                     ELSE ' · ' || t.action END,
                           t.status::text,
                           to_char(t.end_time, 'HH24:MI'),
                           t.project_id::text,
                           t.end_time
                      FROM prj_task t
                      JOIN prj_project p ON p.id = t.project_id AND p.deleted = 0
                     WHERE t.end_time >= #{from} AND t.end_time < #{to}

                    UNION ALL
                    SELECT to_char(plan_start_date, 'YYYY-MM-DD'),
                           'dispatch_start',
                           '派工计划',
                           status::text,
                           NULL::text,
                           project_id::text,
                           plan_start_date::timestamp
                      FROM biz_dispatch_order
                     WHERE deleted = 0 AND plan_start_date >= #{from} AND plan_start_date < #{to}

                    UNION ALL
                    SELECT to_char(appoint_time::date, 'YYYY-MM-DD'),
                           'appointment',
                           COALESCE(NULLIF(customer_name, ''), '客户预约'),
                           status::text,
                           to_char(appoint_time, 'HH24:MI'),
                           customer_id::text,
                           appoint_time
                      FROM crm_appointment
                     WHERE deleted = 0 AND appoint_time >= #{from} AND appoint_time < #{to}

                    UNION ALL
                    SELECT to_char(next_follow_time::date, 'YYYY-MM-DD'),
                           'follow',
                           name,
                           status::text,
                           to_char(next_follow_time, 'HH24:MI'),
                           id::text,
                           next_follow_time
                      FROM crm_customer
                     WHERE deleted = 0 AND next_follow_time >= #{from} AND next_follow_time < #{to}
                   ) t
             ORDER BY day_text, sort_time
            """)
    List<Map<String, Object>> selectMonthEvents(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
