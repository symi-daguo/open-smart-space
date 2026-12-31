/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.finance;

import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ProjectIeFlowRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ProjectIeRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.ProjectIeAggDTO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.ProjectReceivedDTO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 项目收支（项目维度）Mapper —— 全部是原生聚合 SQL
 *
 * <h3>为什么不用 LambdaQueryWrapper 拼</h3>
 * 这一页要 4 张表联查（prj_project / crm_customer / plan_main / system_users）
 * 加一次跨表聚合（fin_voucher），Wrapper 拼出来既读不懂也调不动索引。
 *
 * <h3>手写 SQL 的三条铁律</h3>
 * <ol>
 *   <li><b>tenant_id 必须手写</b>：{@code TenantLineInnerInterceptor} 只改写
 *       MyBatis-Plus 解析过的语句，原生 {@code @Select} 里它不生效。漏了就是跨租户读别人家的钱。</li>
 *   <li><b>deleted = 0 必须手写</b>：{@code @TableLogic} 同样不作用于原生 SQL。</li>
 *   <li><b>只给有 deleted 列的表加 deleted</b>：{@code fin_flow} 没有这一列，
 *       顺手写上 {@code deleted = 0} 会直接报「column does not exist」。
 *       本类只查 fin_voucher（有 deleted），完全不碰 fin_flow。</li>
 * </ol>
 *
 * <h3>金额口径</h3>
 * <ul>
 *   <li>合同额 = {@code plan_main.final_amount}（项目关联方案的折后总额），
 *       且只算 {@code plan_main.status >= 3}（已签约 / 施工中 / 已完工）。
 *       草稿和待签单的 final_amount 是**报价**不是成交额，算进去会让回款率随销售改折扣而跳动。
 *       这个口径与「项目统计」页的签约金额完全一致，两页数字对得上。</li>
 *   <li>回款 = {@code fin_voucher} 里 {@code biz_type = 1}、{@code status = 0}（未冲正）、
 *       {@code deleted = 0} 的 {@code amount} 合计。</li>
 * </ul>
 */
@Mapper
public interface ProjectIeMapper {

    /**
     * 项目主表 + 客户 + 方案 + 业务员
     *
     * 三个 LEFT JOIN 的目标都是主键（crm_customer.id / plan_main.id / system_users.id），
     * 所以 1:1 不会让行数翻倍，count 与 page 的 FROM 可以共用同一段。
     *
     * 客户侧带 tenant_id 是为了防御：crm_customer 的 id 是雪花号，理论上不会撞租户，
     * 但财务页面的口径不允许「理论上」。
     */
    String PROJECT_FROM =
            "  FROM prj_project p"
                    + " LEFT JOIN crm_customer c ON c.id = p.customer_id AND c.deleted = 0"
                    + "        AND c.tenant_id = #{tenantId}"
                    + " LEFT JOIN plan_main pl ON pl.id = p.plan_id AND pl.deleted = 0"
                    + "        AND pl.tenant_id = #{tenantId}"
                    // system_users 不走租户字段：用户表在本项目里是全局的（与 StatsMapper 一致）
                    + " LEFT JOIN system_users u ON u.id = c.owner_id AND u.deleted = 0";

    /**
     * 筛选条件（page / count / summary / 回款子查询共用同一段）
     *
     * 只写一次是刻意的：列表、总数、汇总条、导出的口径必须完全一致，
     * 复制四份的后果是「列表说 128 条、汇总条按 130 条算」，而没人能一眼看出来。
     *
     * 模糊匹配那段用 ILIKE 而不是 LIKE：客户名可能有英文（"Tom's Home"），
     * PostgreSQL 的 ILIKE 对中文等价于 LIKE，对英文才有大小写不敏感的效果。
     */
    String PROJECT_WHERE =
            " WHERE p.deleted = 0 AND p.tenant_id = #{tenantId}"
                    + "<if test='deptIds != null and deptIds.size() > 0'>"
                    + "   AND p.dept_id IN"
                    + "   <foreach collection='deptIds' item='deptId' open='(' separator=',' close=')'>#{deptId}</foreach>"
                    + "</if>"
                    + "<if test='keyword != null and keyword != \"\"'>"
                    + "   AND (p.name ILIKE '%' || #{keyword} || '%'"
                    + "        OR c.name ILIKE '%' || #{keyword} || '%'"
                    + "        OR c.company_name ILIKE '%' || #{keyword} || '%'"
                    + "        OR c.phone LIKE '%' || #{keyword} || '%')"
                    + "</if>"
                    + "<if test='ownerUserId != null'> AND c.owner_id = #{ownerUserId}</if>"
                    + "<if test='signStart != null'> AND p.sign_time &gt;= #{signStart}</if>"
                    // 左闭右开：服务端传的是「止日期 + 1 天的 00:00:00」，用 &lt; 才不会漏掉 23:59:59.5 那一笔
                    + "<if test='signEnd != null'> AND p.sign_time &lt; #{signEnd}</if>";

    /**
     * 行的投影（分页与单行详情共用）
     *
     * plan_main 与项目是 1:1（p.plan_id → plan_main.id 是主键），SUM 只为兜住
     * 「一个项目挂多份方案」的将来，不影响今天的语义。
     */
    String PROJECT_SELECT =
            "SELECT p.id AS projectId, p.name AS projectName, p.project_no AS projectNo,"
                    + "       p.status AS projectStatus, p.customer_id AS customerId,"
                    // 客户名称：姓名为空时退回公司主体（B 端客户的联系人经常没填）
                    + "       COALESCE(NULLIF(c.name, ''), c.company_name) AS customerName,"
                    + "       c.phone AS customerPhone,"
                    + "       c.owner_id AS ownerUserId, u.nickname AS ownerUserName,"
                    // 真实签约时间：prj_project.sign_time 由签约链路在合同签署完成时写入。
                    // 以前拿 create_time 冒充，导致「按签约时间筛选/统计」把未签约项目也算进去。
                    + "       p.sign_time AS signTime,"
                    + "       COALESCE(SUM(CASE WHEN pl.status &gt;= 3 THEN pl.final_amount ELSE 0 END), 0)"
                    + "         AS contractAmount";

    /** 投影里的分组列（与 PROJECT_SELECT 一一对应，改一处必须改另一处） */
    String PROJECT_GROUP_BY =
            " GROUP BY p.id, p.name, p.project_no, p.status, p.customer_id, p.sign_time,"
                    + "          c.name, c.company_name, c.phone, c.owner_id, u.nickname";

    /**
     * 分页：一行一个项目
     *
     * 排序按「签约时间倒序 → id 倒序」。二级排序不能省：同一时刻签约的一批项目
     * sign_time 可能精确到秒都相同，只按时间排会导致翻页时同一行重复出现/整行消失。
     */
    @Select({"<script>",
            PROJECT_SELECT,
            PROJECT_FROM,
            PROJECT_WHERE,
            PROJECT_GROUP_BY,
            // 未签约的 sign_time 为 NULL，排在最后；二级 id 排序保证翻页稳定
            " ORDER BY p.sign_time DESC NULLS LAST, p.id DESC",
            " LIMIT #{limit} OFFSET #{offset}",
            "</script>"})
    List<ProjectIeRespVO> selectPageRows(@Param("tenantId") Long tenantId,
                                         @Param("deptIds") List<Long> deptIds,
                                         @Param("keyword") String keyword,
                                         @Param("ownerUserId") Long ownerUserId,
                                         @Param("signStart") LocalDateTime signStart,
                                         @Param("signEnd") LocalDateTime signEnd,
                                         @Param("limit") Integer limit,
                                         @Param("offset") Integer offset);

    /** 总数：与 selectPageRows 共用 FROM / WHERE，不可能出现「列表 10 条、总数 0」 */
    @Select({"<script>",
            "SELECT COUNT(*)",
            PROJECT_FROM,
            PROJECT_WHERE,
            "</script>"})
    Long selectPageCount(@Param("tenantId") Long tenantId,
                         @Param("deptIds") List<Long> deptIds,
                         @Param("keyword") String keyword,
                         @Param("ownerUserId") Long ownerUserId,
                         @Param("signStart") LocalDateTime signStart,
                         @Param("signEnd") LocalDateTime signEnd);

    /**
     * 单行（明细抽屉的汇总头）
     *
     * 复用同一段投影与筛选，所以抽屉里的「合同额 / 已回款 / 回款率」与列表那行逐字一致 ——
     * 用户不会因为点开抽屉看到一个不同的数字而来问「哪个是对的」。
     *
     * 这里额外传 keyword / ownerUserId / 日期 四个 null：{@code PROJECT_WHERE} 里
     * 有它们的 {@code <if>} 判断，MyBatis 的 ParamMap 在缺 key 时会直接抛
     * BindingException（不是当成 null），所以必须显式占位。
     */
    @Select({"<script>",
            PROJECT_SELECT,
            PROJECT_FROM,
            PROJECT_WHERE,
            "   AND p.id = #{projectId}",
            PROJECT_GROUP_BY,
            "</script>"})
    ProjectIeRespVO selectRowByProjectId(@Param("tenantId") Long tenantId,
                                         @Param("projectId") Long projectId,
                                         @Param("deptIds") List<Long> deptIds,
                                         @Param("keyword") String keyword,
                                         @Param("ownerUserId") Long ownerUserId,
                                         @Param("signStart") LocalDateTime signStart,
                                         @Param("signEnd") LocalDateTime signEnd);

    /**
     * 汇总条：项目数 + 合同总额
     *
     * 单独一条而不是从当前页累加：当前页只有 20 行，累加出来的「合同总额」
     * 是这 20 行的合计，和总数 128 完全对不上，用户会以为分页坏了。
     */
    @Select({"<script>",
            "SELECT COUNT(*) AS projectCount,",
            "       COALESCE(SUM(CASE WHEN pl.status &gt;= 3 THEN pl.final_amount ELSE 0 END), 0) AS contractAmount",
            PROJECT_FROM,
            PROJECT_WHERE,
            "</script>"})
    ProjectIeAggDTO selectSummaryProject(@Param("tenantId") Long tenantId,
                                         @Param("deptIds") List<Long> deptIds,
                                         @Param("keyword") String keyword,
                                         @Param("ownerUserId") Long ownerUserId,
                                         @Param("signStart") LocalDateTime signStart,
                                         @Param("signEnd") LocalDateTime signEnd);

    /**
     * 汇总条：已回款（整个筛选集的回款，不是当前页）
     *
     * 用 {@code project_id IN (子查询)} 而不是「先取全部项目 id 再拼 IN 字面量」：
     * 后者在项目上万时会拼出一条几千 KB 的 SQL。子查询里带的是同一段筛选，
     * PG 会把它做成 semi-join，走 idx_fin_voucher_project(tenant_id, project_id)。
     *
     * 子查询里的 prj_project 别名是 p、外层凭证是 v，两者不冲突，可以照常复用
     * {@link #PROJECT_FROM} / {@link #PROJECT_WHERE} —— 这也保证了「汇总的已回款」
     * 和「列表那一列已回款」用的是同一批项目。
     */
    @Select({"<script>",
            "SELECT COALESCE(SUM(v.amount), 0) AS receivedAmount",
            "  FROM fin_voucher v",
            " WHERE v.deleted = 0 AND v.status = 0 AND v.biz_type = 1 AND v.tenant_id = #{tenantId}",
            "   AND v.project_id IN (",
            "       SELECT p.id",
            PROJECT_FROM,
            PROJECT_WHERE,
            "   )",
            "</script>"})
    ProjectIeAggDTO selectSummaryReceived(@Param("tenantId") Long tenantId,
                                          @Param("deptIds") List<Long> deptIds,
                                          @Param("keyword") String keyword,
                                          @Param("ownerUserId") Long ownerUserId,
                                          @Param("signStart") LocalDateTime signStart,
                                          @Param("signEnd") LocalDateTime signEnd);

    /**
     * 未关联项目的收入（页面提示「有 N 笔未计入」用）
     *
     * project_id IS NULL 的钱是真金白银，但归不到任何项目，所以没被算进回款。
     * 不提示的话，用户看到「按项目回款合计 4300 万」而「收支登记里收入合计 4332 万」，
     * 会以为系统算漏了 —— 提示应该说清楚差额来自哪里。
     *
     * 这里按凭证的 dept_id 收束（不是项目的 dept_id：这类凭证根本没有项目）。
     */
    @Select({"<script>",
            "SELECT COUNT(*) AS unlinkedCount, COALESCE(SUM(v.amount), 0) AS unlinkedAmount",
            "  FROM fin_voucher v",
            " WHERE v.deleted = 0 AND v.status = 0 AND v.biz_type = 1 AND v.tenant_id = #{tenantId}",
            "   AND v.project_id IS NULL",
            "<if test='deptIds != null and deptIds.size() > 0'>",
            "   AND v.dept_id IN",
            "   <foreach collection='deptIds' item='deptId' open='(' separator=',' close=')'>#{deptId}</foreach>",
            "</if>",
            "</script>"})
    ProjectIeAggDTO selectUnlinkedIncome(@Param("tenantId") Long tenantId,
                                         @Param("deptIds") List<Long> deptIds);

    /**
     * 当前页项目的回款（批量，一条 IN 查询）
     *
     * 空集合传进来会拼出 `IN ()` 直接语法错误，所以调用方必须先判空 —— 见 Service。
     */
    @Select({"<script>",
            "SELECT v.project_id AS projectId, COALESCE(SUM(v.amount), 0) AS receivedAmount",
            "  FROM fin_voucher v",
            " WHERE v.deleted = 0 AND v.status = 0 AND v.biz_type = 1 AND v.tenant_id = #{tenantId}",
            "   AND v.project_id IN",
            "   <foreach collection='projectIds' item='pid' open='(' separator=',' close=')'>#{pid}</foreach>",
            " GROUP BY v.project_id",
            "</script>"})
    List<ProjectReceivedDTO> selectReceivedByProjectIds(@Param("tenantId") Long tenantId,
                                                        @Param("projectIds") List<Long> projectIds);

    /**
     * 单个项目的收支流水（明细抽屉）
     *
     * 含支出：抽屉回答的是「这个项目的钱怎么动的」，只列收入会让「本项目到底赚没赚」
     * 无法回答。收入/支出靠 bizType 区分，前端用颜色和正负号表达。
     *
     * 只取 status = 0：已冲正的凭证在账面上已经被反向抵消，列出来会让明细合计
     * 和头部的「已回款」对不上。
     */
    @Select("SELECT v.id AS id, v.voucher_no AS voucherNo, v.biz_type AS bizType,"
            + "       CASE WHEN v.biz_type = 1 THEN v.income_type ELSE v.expense_type END AS category,"
            + "       v.amount AS amount, v.pay_method AS payMethod, v.pay_time AS payTime,"
            + "       v.creator AS operatorName, v.remark AS remark"
            + "  FROM fin_voucher v"
            + " WHERE v.deleted = 0 AND v.status = 0 AND v.tenant_id = #{tenantId}"
            + "   AND v.project_id = #{projectId}"
            // NULLS LAST：没填收付款时间的脏数据不该挤在最前面
            + " ORDER BY v.pay_time DESC NULLS LAST, v.id DESC")
    List<ProjectIeFlowRespVO> selectFlowsByProject(@Param("tenantId") Long tenantId,
                                                   @Param("projectId") Long projectId);

    /** 明细抽屉的流水笔数（与 selectFlowsByProject 同条件，单独数一遍） */
    @Select("SELECT COUNT(*) FROM fin_voucher v"
            + " WHERE v.deleted = 0 AND v.status = 0 AND v.tenant_id = #{tenantId}"
            + "   AND v.project_id = #{projectId}")
    Long selectFlowCountByProject(@Param("tenantId") Long tenantId,
                                  @Param("projectId") Long projectId);
}
