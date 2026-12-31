/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.project;

import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectSignSummaryRespVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.Collection;

/**
 * 签约看板聚合 Mapper
 *
 * 与 DashboardMapper 同一套约定（照抄它的三条注意事项）：
 *   1. 不 extends BaseMapperX —— 这里一个实体都不查，全是 SUM / COUNT，
 *      绑一个 DO 进来只会让人以为这里能 selectById。
 *   2. 不写 tenant_id —— TenantLineInnerInterceptor 会给所有 SQL 自动补，
 *      手写会变成 {@code tenant_id = 1 AND tenant_id = 1}（不报错，但白跑一次索引）。
 *   3. {@code deleted = 0} 必须手写 —— 原生 @Select 绕过 @TableLogic。
 *
 * 为什么金额单独一条 SQL 而不是塞进上面那条：
 *   金额要 JOIN ele_contract + plan_main，而计数只需要 prj_project。
 *   合成一条就得 LEFT JOIN，一旦哪个项目挂了两份合同（理论上不该，但库里没有唯一约束兜底，
 *   只有 contract_id 单列引用），COUNT 会被放大成 2。分开算，计数永远等于列表行数。
 *
 * 不用 COUNT(*) FILTER (WHERE ...)：PG 方言，JSqlParser 对它的支持不如 CASE 稳。
 */
@Mapper
public interface ProjectSignMapper {

    /**
     * 签约状态计数（一次返回 4 个数）
     *
     * @param deptIds 数据范围内的部门（含下级）；null / 空集合表示不限部门（仅超管）
     */
    @Select("<script>"
            + "SELECT COALESCE(SUM(CASE WHEN sign_status = 3 THEN 1 ELSE 0 END), 0) AS signed_count, "
            + "       COALESCE(SUM(CASE WHEN sign_status = 2 THEN 1 ELSE 0 END), 0) AS signing_count, "
            + "       COALESCE(SUM(CASE WHEN sign_status = 1 OR sign_status IS NULL THEN 1 ELSE 0 END), 0) AS unsigned_count, "
            + "       COALESCE(SUM(CASE WHEN sign_status = 3 "
            + "                          AND sign_time IS NOT NULL "
            + "                          AND sign_time >= date_trunc('month', CURRENT_TIMESTAMP) "
            + "                    THEN 1 ELSE 0 END), 0) AS month_signed_count "
            + "  FROM prj_project "
            + " WHERE deleted = 0 AND status != 4 "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "</script>")
    ProjectSignSummaryRespVO selectSignCountSummary(@Param("deptIds") Collection<Long> deptIds);

    /**
     * 签约总金额：已签约项目的方案成交额之和
     *
     * 三重条件缺一不可：
     *   j.sign_status = 3           项目侧确认签约完成
     *   c.status = 3                合同真的签了（防止 confirm 被误调、或合同后来被改成作废）
     *   c.content_hash 非空         签章版 PDF 已落库（只有它非空才证明「文件生成 + 哈希留证」走完了）
     * 少了最后一条，一份「状态是 3 但文件没生成」的脏数据会把金额算进看板。
     *
     * @param deptIds 同 selectSignCountSummary
     */
    @Select("<script>"
            + "SELECT COALESCE(SUM(p.final_amount), 0) "
            + "  FROM prj_project j "
            + "  JOIN ele_contract c ON c.id = j.contract_id AND c.deleted = 0 "
            + "  JOIN plan_main p   ON p.id = j.plan_id     AND p.deleted = 0 "
            + " WHERE j.deleted = 0 AND j.status != 4 "
            + "   AND j.sign_status = 3 "
            + "   AND c.status = 3 "
            + "   AND c.content_hash IS NOT NULL AND c.content_hash != '' "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND j.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "</script>")
    BigDecimal selectSignedAmount(@Param("deptIds") Collection<Long> deptIds);

}
