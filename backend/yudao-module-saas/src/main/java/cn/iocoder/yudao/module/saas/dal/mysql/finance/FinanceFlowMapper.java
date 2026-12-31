/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceFlowPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceFlowDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 资金流水 Mapper
 *
 * 只有查询和插入 —— 没有 update、没有 delete。流水是账簿，写错了靠冲正。
 */
@Mapper
public interface FinanceFlowMapper extends BaseMapperX<FinanceFlowDO> {

    /**
     * 按部门取事务级排他锁，把「读上一条余额 → 算本笔余额 → 插流水」串行化
     *
     * balance_after 的正确性靠这把锁保证，不靠数据库约束 ——
     * fin_flow 上没有任何唯一约束能表达「余额必须接得上」，
     * 而 (tenant_id, dept_id, balance_after) 之类的唯一索引会误伤
     * （一进一出恰好回到同一余额是合法的）。
     *
     * 用 pg_advisory_xact_lock 而不是 SELECT ... FOR UPDATE 的原因：
     * 部门还没有任何流水时（首次记账）没有行可锁，FOR UPDATE 锁空，
     * 并发首发仍然会读到同一个「0 余额」；咨询锁锁的是 dept_id 这个值本身，
     * 不依赖表里有没有行。
     *
     * 事务级锁在 commit / rollback 时自动释放，不需要手工 unlock，
     * 但**必须调用在同一个事务内**（recordFlow 的三个调用方都是 @Transactional）。
     *
     * 为什么外套一层 SELECT 1 FROM (...)：
     * pg_advisory_xact_lock 返回 void，直接映射到 Java 的 void 方法会让 MyBatis
     * 以为要把结果集构造成 void 类型的对象（No constructor found in void matching [String]）。
     * 包一层返回常量的子查询，拿到的就是一个普通的 int。
     */
    @Select("SELECT 1 FROM (SELECT pg_advisory_xact_lock(CAST(#{lockKey} AS BIGINT))) AS locked")
    Long lockByDeptId(@Param("lockKey") Long lockKey);

    default PageResult<FinanceFlowDO> selectPage(FinanceFlowPageReqVO reqVO) {
        LambdaQueryWrapperX<FinanceFlowDO> wrapper = new LambdaQueryWrapperX<FinanceFlowDO>()
                .eqIfPresent(FinanceFlowDO::getDirection, reqVO.getDirection())
                .eqIfPresent(FinanceFlowDO::getVoucherId, reqVO.getVoucherId())
                .likeIfPresent(FinanceFlowDO::getBizNo, reqVO.getBizNo())
                .geIfPresent(FinanceFlowDO::getCreateTime, reqVO.getCreateTimeBegin())
                .ltIfPresent(FinanceFlowDO::getCreateTime, reqVO.getCreateTimeEnd());  // 左闭右开，前端传次日 00:00:00
        // 部门范围：本部门 + 所有下级（组织树）。流水是账簿，跨部门可见等于看别人家的现金。
        DeptScopeUtils.applyDeptScope(wrapper, FinanceFlowDO::getDeptId, reqVO.getDeptId());
        wrapper.orderByDesc(FinanceFlowDO::getCreateTime).orderByDesc(FinanceFlowDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /**
     * 取部门最后一条流水，用来算「本笔之后的余额」
     *
     * 排序必须带上 id：同一毫秒内记两笔时 create_time 相等，只能靠雪花 id
     * 的单调递增保证顺序稳定，否则余额会来回跳。
     */
    default FinanceFlowDO selectLastByDeptId(Long deptId) {
        List<FinanceFlowDO> list = selectList(new LambdaQueryWrapperX<FinanceFlowDO>()
                .eq(FinanceFlowDO::getDeptId, deptId)
                .orderByDesc(FinanceFlowDO::getCreateTime)
                .orderByDesc(FinanceFlowDO::getId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 某张凭证下的全部流水（含冲正），用于详情页追溯 */
    default List<FinanceFlowDO> selectListByVoucherId(Long voucherId) {
        return selectList(new LambdaQueryWrapperX<FinanceFlowDO>()
                .eq(FinanceFlowDO::getVoucherId, voucherId)
                .orderByAsc(FinanceFlowDO::getId));
    }
}
