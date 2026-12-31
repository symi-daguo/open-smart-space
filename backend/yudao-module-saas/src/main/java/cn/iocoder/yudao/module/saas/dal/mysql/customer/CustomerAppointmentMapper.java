/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.customer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerAppointmentPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerAppointmentDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 门店预约 Mapper
 *
 * 写法提醒：LambdaQueryWrapperX 继承 LambdaQueryWrapper，基类方法（eq/ge/last…）
 * 编译期返回的是 LambdaQueryWrapper，链式调用里再跟 xxxIfPresent 会找不到方法。
 * 本文件一律用语句式拼条件，不图链式好看。
 */
@Mapper
public interface CustomerAppointmentMapper extends BaseMapperX<CustomerAppointmentDO> {

    /** 会占用时段的三个状态：待确认 / 已确认 / 已到店（取消与爽约不占时段） */
    List<Integer> OCCUPYING_STATUSES = List.of(1, 2, 3);

    /**
     * 分页（日历选中某天 / 列表视图共用）
     *
     * 日期用 [当天 00:00, 次日 00:00) 的半开区间，不是 BETWEEN 00:00:00 和 23:59:59 ——
     * 后者会把 23:59:59.5 这种带毫秒的记录漏掉（PG 的 timestamp 有微秒精度）。
     *
     * dept 范围统一走 DeptScopeUtils：不传 deptId 不等于「不限门店」，
     * 而是收束到当前登录人的门店子树（见 CustomerServiceImpl 的同类注释）。
     */
    default PageResult<CustomerAppointmentDO> selectPage(CustomerAppointmentPageReqVO reqVO) {
        LambdaQueryWrapperX<CustomerAppointmentDO> wrapper = new LambdaQueryWrapperX<>();
        if (reqVO.getAppointDate() != null) {
            LocalDateTime begin = reqVO.getAppointDate().atStartOfDay();
            wrapper.ge(CustomerAppointmentDO::getAppointTime, begin);
            wrapper.lt(CustomerAppointmentDO::getAppointTime, begin.plusDays(1));
        } else if (reqVO.getAppointDateBegin() != null || reqVO.getAppointDateEnd() != null) {
            // 区间（日历整月角标用）：两端都按半开区间处理，
            // 结束日 +1 天是为了把「结束日当天的记录」包含进来
            if (reqVO.getAppointDateBegin() != null) {
                wrapper.ge(CustomerAppointmentDO::getAppointTime,
                        reqVO.getAppointDateBegin().atStartOfDay());
            }
            if (reqVO.getAppointDateEnd() != null) {
                wrapper.lt(CustomerAppointmentDO::getAppointTime,
                        reqVO.getAppointDateEnd().plusDays(1).atStartOfDay());
            }
        }
        wrapper.eqIfPresent(CustomerAppointmentDO::getStoreId, reqVO.getStoreId());
        wrapper.eqIfPresent(CustomerAppointmentDO::getStatus, reqVO.getStatus());
        String keyword = reqVO.getKeyword();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(CustomerAppointmentDO::getCustomerName, kw)
                    .or().like(CustomerAppointmentDO::getPhone, kw));
        }
        DeptScopeUtils.applyDeptScope(wrapper, CustomerAppointmentDO::getDeptId, reqVO.getDeptId());
        // 日历按时间正序读更自然；同一时刻多条时按 id 兜底保证顺序稳定
        wrapper.orderByAsc(CustomerAppointmentDO::getAppointTime);
        wrapper.orderByAsc(CustomerAppointmentDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /**
     * 查同一门店在 [begin, end) 内是否已被占用
     *
     * 只要一条就够（报错时要给出「被谁占了、几点」），所以 LIMIT 1，
     * 不用 selectOne（底层 cursor 路径，同 CustomerMapper 的口径）。
     *
     * @param excludeId 修改自己时要排除自己，否则「改备注但时间不变」会自己跟自己冲突
     */
    default CustomerAppointmentDO selectConflictOne(Long storeId, LocalDateTime begin,
                                                    LocalDateTime end, Long excludeId) {
        LambdaQueryWrapperX<CustomerAppointmentDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eq(CustomerAppointmentDO::getStoreId, storeId);
        wrapper.ge(CustomerAppointmentDO::getAppointTime, begin);
        wrapper.lt(CustomerAppointmentDO::getAppointTime, end);
        wrapper.in(CustomerAppointmentDO::getStatus, OCCUPYING_STATUSES);
        wrapper.ne(excludeId != null, CustomerAppointmentDO::getId, excludeId);
        wrapper.orderByAsc(CustomerAppointmentDO::getAppointTime);
        wrapper.last("LIMIT 1");
        List<CustomerAppointmentDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 条件改状态：只有当前状态等于 from 才改成 to
     *
     * 这是并发闸门，和 PurchaseOrderMapper.updateStatusIfMatch 同一口径。
     * 写成「先 select 判断再 updateById」的话，两个人同时点「已到店 / 已取消」都能通过判断，
     * 后写的那个静默覆盖前者 —— 而且没有人收到任何提示。
     * 把判断塞进 UPDATE 的 WHERE 里，由 PG 行锁保证串行：后到的重新求值 WHERE 时
     * status 已经是对方写的值，影响 0 行，调用方据此报「已被他人变更」。
     *
     * 原生 SQL 必须手写 deleted = 0：@TableLogic 只对 Wrapper 生效。
     * tenant_id 由 TenantLineInnerInterceptor 自动追加，这里不手写。
     *
     * @return 影响行数；0 表示状态已被别人改过，调用方必须据此放弃本次操作
     */
    @Update("UPDATE crm_appointment SET status = #{to}, update_time = NOW() "
            + "WHERE id = #{id} AND status = #{from} AND deleted = 0")
    int updateStatusIfMatch(@Param("id") Long id, @Param("from") int from, @Param("to") int to);

    /** 某客户名下的预约数（删客户时的引用检查用） */
    default Long selectCountByCustomerId(Long customerId) {
        return selectCount(CustomerAppointmentDO::getCustomerId, customerId);
    }
}
