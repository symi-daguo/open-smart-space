/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.finance;

import java.math.BigDecimal;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.VoucherPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinancePeriodSummaryDTO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.VoucherDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 收支凭证 Mapper
 *
 * 单条查询统一用 selectList + LIMIT 1，不用 selectOne(wrapper)：
 * 后者在 PG 上会走 DefaultSqlSession.selectCursor，偶发「statement 已经被关闭」。
 */
@Mapper
public interface VoucherMapper extends BaseMapperX<VoucherDO> {

    default PageResult<VoucherDO> selectPage(VoucherPageReqVO reqVO) {
        return selectPage(reqVO, buildQuery(reqVO)
                // 按业务时间倒序：财务看账是按「钱哪天到的」，不是按「哪天录的」
                .orderByDesc(VoucherDO::getPayTime)
                .orderByDesc(VoucherDO::getId));
    }

    default VoucherDO selectByVoucherNo(String voucherNo) {
        List<VoucherDO> list = selectList(new LambdaQueryWrapperX<VoucherDO>()
                .eq(VoucherDO::getVoucherNo, voucherNo)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 当日单号序号用：取同前缀里最大的单号
     *
     * 刻意不用 count：删掉一张凭证后 count 会变小，下一张就会生成已经用过的号。
     * 这里用原始 SQL 而不是 LambdaQueryWrapper，是为了**把已逻辑删除的行也算进来** ——
     * 单号是追溯锚点，回收站里的凭证号也不该被新凭证复用。
     * tenant_id 由 TenantLineInnerInterceptor 自动拼上，不用手写。
     */
    @Select("SELECT MAX(voucher_no) FROM fin_voucher WHERE voucher_no LIKE CONCAT(#{prefix}, '%')")
    String selectMaxVoucherNoByPrefix(@Param("prefix") String prefix);

    /**
     * 单号取号串行化：按「单号前缀」加事务级咨询锁
     *
     * 「MAX(单号) + 1 → 插入」是典型的读改写，两个出纳同一秒录入就会拿到同一个号，
     * 撞上 uk_fin_voucher_no 直接报 500。这里用 (1, hash(前缀)) 这把锁把取号串起来：
     * 前缀 = 收支类型 + 日期，所以只有「同一天同类型」的录入会互相等，
     * 每天最多两把锁，对吞吐没有影响。
     *
     * 第一个参数 1 是命名空间，用来和「按部门记账锁」(pg_advisory_xact_lock(bigint))
     * 区分开，避免两套锁互相撞 key。同样必须在事务内调用，commit 时自动释放。
     */
    @Select("SELECT 1 FROM (SELECT pg_advisory_xact_lock(1, CAST(#{key} AS INT))) AS locked")
    Long lockVoucherNoPrefix(@Param("key") Integer key);

    /**
     * 查凭证时**不忽略逻辑删除**，给详情页用
     *
     * 删除凭证只是写了冲正流水 + 逻辑删除，fin_flow.voucher_id 仍然指向它。
     * 沿流水点进来源凭证时如果按普通 selectById 查，拿到的是 null，
     * 用户只看到一张空白页，无法知道「这笔钱是某张已被删除的凭证产生的」。
     */
    @Select("SELECT * FROM fin_voucher WHERE id = #{id}")
    VoucherDO selectByIdIncludeDeleted(@Param("id") Long id);

    /**
     * 统计用：只取类型和金额两列
     *
     * 聚合放在应用层做（BigDecimal 累加），不写 SUM(CASE WHEN ...) 原生 SQL：
     *  - 金额类型不会被 DB 驱动悄悄转成 Double
     *  - 筛选条件与分页共用同一份 buildQuery，不会出现「列表和统计口径不一致」
     */
    default List<VoucherDO> selectListForStatistics(VoucherPageReqVO reqVO) {
        return selectList(buildQuery(reqVO)
                .select(VoucherDO::getBizType, VoucherDO::getAmount));
    }

    /** 报表用：多取 payTime（按月分桶）和 projectId（按项目分桶） */
    default List<VoucherDO> selectListForReport(VoucherPageReqVO reqVO) {
        return selectList(buildQuery(reqVO)
                .select(VoucherDO::getBizType, VoucherDO::getAmount,
                        VoucherDO::getPayTime, VoucherDO::getProjectId));
    }

    /**
     * 结存归档列表用：一次算出「多个账期」的现算收支
     *
     * 为什么不用 to_char 直接做过滤条件：`WHERE to_char(pay_time,'YYYY-MM') IN (...)` 用不上
     * idx_fin_voucher_query(tenant_id, biz_type, pay_time)，只能全表扫；改成 pay_time 范围
     * （由调用方按当前页的账期取最小/最大边界）就能走索引。
     *
     * deleted = 0 必须手写：原生 @Select 不会被 MyBatis-Plus 的 @TableLogic 自动追加，
     * 漏了会把已删除凭证算进来。tenant_id 由 TenantLineInnerInterceptor 自动拼。
     */
    @Select("SELECT dept_id AS deptId, to_char(pay_time, 'YYYY-MM') AS period, "
            + "       COALESCE(SUM(CASE WHEN biz_type = 1 THEN amount ELSE 0 END), 0) AS incomeTotal, "
            + "       COALESCE(SUM(CASE WHEN biz_type = 2 THEN amount ELSE 0 END), 0) AS expenseTotal, "
            + "       COUNT(*) AS voucherCount "
            + "  FROM fin_voucher "
            + " WHERE deleted = 0 AND status = 0 AND pay_time >= #{begin} AND pay_time < #{end} "
            + " GROUP BY dept_id, to_char(pay_time, 'YYYY-MM')")
    List<FinancePeriodSummaryDTO> selectPeriodSummary(@Param("begin") LocalDateTime begin,
                                                      @Param("end") LocalDateTime end);

    /** 账期归集：pay_time ∈ [begin, end) */
    default List<VoucherDO> selectListByPeriod(Long deptId, Integer status,
                                               LocalDateTime begin, LocalDateTime end) {
        return selectList(new LambdaQueryWrapperX<VoucherDO>()
                .eqIfPresent(VoucherDO::getDeptId, deptId)
                .eqIfPresent(VoucherDO::getStatus, status)
                .ge(VoucherDO::getPayTime, begin)
                .lt(VoucherDO::getPayTime, end)
                .orderByAsc(VoucherDO::getPayTime));
    }

    /** 分页、统计、报表共用的筛选条件 */
    private LambdaQueryWrapperX<VoucherDO> buildQuery(VoucherPageReqVO reqVO) {
        LambdaQueryWrapperX<VoucherDO> wrapper = new LambdaQueryWrapperX<VoucherDO>()
                .likeIfPresent(VoucherDO::getVoucherNo, reqVO.getVoucherNo())
                .eqIfPresent(VoucherDO::getBizType, reqVO.getBizType())
                .eqIfPresent(VoucherDO::getIncomeType, reqVO.getIncomeType())
                .eqIfPresent(VoucherDO::getExpenseType, reqVO.getExpenseType())
                .eqIfPresent(VoucherDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(VoucherDO::getCustomerId, reqVO.getCustomerId())
                .eqIfPresent(VoucherDO::getStatus, reqVO.getStatus())
                .eqIfPresent(VoucherDO::getPayMethod, reqVO.getPayMethod())
                .geIfPresent(VoucherDO::getPayTime, reqVO.getPayTimeBegin())
                // 左闭右开：pay_time 是带毫秒的 timestamp，用 <= end 会漏掉 23:59:59.5 那笔，
                // 而统计域用的是左闭右开，两边会「列表看不到、统计算进去」。
                // 约定：payTimeEnd 是**开区间上界**，前端传「次日 00:00:00」而不是「当天 23:59:59」。
                .ltIfPresent(VoucherDO::getPayTime, reqVO.getPayTimeEnd())
                .geIfPresent(VoucherDO::getAmount, reqVO.getAmountBegin())
                .leIfPresent(VoucherDO::getAmount, reqVO.getAmountEnd());
        // 部门范围：本部门 + 所有下级。放在这里而不是调用处，是因为
        // 分页、统计、报表三个入口都走 buildQuery —— 漏一个就是「列表看不到、统计能看到」。
        DeptScopeUtils.applyDeptScope(wrapper, VoucherDO::getDeptId, reqVO.getDeptId());
        return wrapper;
    }

    /**
     * 只更新「可空关联」两个字段，**允许写 null**
     *
     * updateById 会跳过实体里的 null 字段（MP 默认策略），所以用户在编辑弹窗里
     * 把「关联项目」清空后，库里旧值会原样留着，报表继续按旧项目归集，且没有任何提示。
     * 这里用 LambdaUpdateWrapper 显式 set，null 也会落库。
     *
     * 注意：调用方必须保证实体里这两个字段是 null（不参与 updateById），
     * 否则会出现 `project_id = ?, ..., project_id = ?` 的双重赋值，PG 直接报
     * multiple assignments to same column。
     */
    default void updateNullableAssociations(Long id, Long projectId, Long contractId, Long customerId) {
        update(null, new LambdaUpdateWrapper<VoucherDO>()
                .eq(VoucherDO::getId, id)
                .set(VoucherDO::getProjectId, projectId)
                .set(VoucherDO::getContractId, contractId)
                .set(VoucherDO::getCustomerId, customerId));
    }

    /**
     * 合同已收金额：按 contract_id 归集收入类、未冲正凭证
     *
     * tenant_id 手写而不是依赖拦截器：这是原生 @Select，与 ProjectIeMapper 同一口径，
     * 财务数字不允许「理论上拦截器会补」。
     */
    @Select("SELECT COALESCE(SUM(amount), 0) FROM fin_voucher "
            + " WHERE deleted = 0 AND status = 0 AND biz_type = 1 "
            + "   AND tenant_id = #{tenantId} AND contract_id = #{contractId}")
    BigDecimal selectReceivedAmountByContractId(@Param("tenantId") Long tenantId,
                                                @Param("contractId") Long contractId);
}
