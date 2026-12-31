/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.aftersale;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersalePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.aftersale.AftersaleDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.apache.ibatis.annotations.Mapper;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface AftersaleMapper extends BaseMapperX<AftersaleDO> {

    default PageResult<AftersaleDO> selectPage(AftersalePageReqVO reqVO) {
        LambdaQueryWrapperX<AftersaleDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eqIfPresent(AftersaleDO::getStatus, reqVO.getStatus())
                .eqIfPresent(AftersaleDO::getAssignUserId, reqVO.getAssignUserId())
                .eqIfPresent(AftersaleDO::getCustomerId, reqVO.getCustomerId())
                .eqIfPresent(AftersaleDO::getTypeId, reqVO.getTypeId())
                .betweenIfPresent(AftersaleDO::getCreateTime, reqVO.getCreateTimeBegin(), reqVO.getCreateTimeEnd());
        // 一个输入框搜工单号/联系人/电话：门店接电话时只知道「对面说他家漏水」，
        // 让他先选「按哪个字段搜」是多余的一步。
        if (StringUtils.hasText(reqVO.getKeyword())) {
            String keyword = reqVO.getKeyword().trim();
            wrapper.and(q -> q.like(AftersaleDO::getTicketNo, keyword)
                    .or().like(AftersaleDO::getContactName, keyword)
                    .or().like(AftersaleDO::getContactPhone, keyword));
        }
        // 部门收束：不传 deptId 不等于不限，而是限定到本部门 + 所有下级
        DeptScopeUtils.applyDeptScope(wrapper, AftersaleDO::getDeptId, reqVO.getDeptId());
        wrapper.orderByDesc(AftersaleDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /**
     * 取当天已用的最大工单号（用于生成下一个序号）
     *
     * 走 ticket_no 前缀匹配 + 倒序 + LIMIT 1，不依赖总行数 —— 否则历史单越多越容易撞号。
     * FOR UPDATE 只能锁住「已提交的当天最后一行」，挡不住两个事务同时看不到对方未提交的新行；
     * 真正兜底的是 uk_crm_aftersale_no 唯一索引 + Service 里的重试。
     */
    default AftersaleDO selectLastByTicketNoPrefix(String prefix) {
        LambdaQueryWrapperX<AftersaleDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(AftersaleDO::getId, AftersaleDO::getTicketNo);
        wrapper.likeRight(AftersaleDO::getTicketNo, prefix);
        wrapper.orderByDesc(AftersaleDO::getTicketNo);
        wrapper.last("LIMIT 1 FOR UPDATE");
        List<AftersaleDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

    /** 统计用：只取状态列，聚合在 Service 里做，避免再拼一段 group by SQL */
    default List<AftersaleDO> selectListForStatistics(Long deptId) {
        LambdaQueryWrapperX<AftersaleDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(AftersaleDO::getStatus);
        DeptScopeUtils.applyDeptScope(wrapper, AftersaleDO::getDeptId, deptId);
        return selectList(wrapper);
    }

    /** 今日新增：创建时间 >= 今天 00:00:00 */
    default Long selectCountCreatedAfter(LocalDateTime beginTime, Long deptId) {
        LambdaQueryWrapperX<AftersaleDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.ge(AftersaleDO::getCreateTime, beginTime);
        DeptScopeUtils.applyDeptScope(wrapper, AftersaleDO::getDeptId, deptId);
        return selectCount(wrapper);
    }

    /** 类型被引用次数：有单就不许删，只能停用 */
    default Long selectCountByTypeId(Long typeId) {
        return selectCount(AftersaleDO::getTypeId, typeId);
    }

    /** 解决方式被引用次数 */
    default Long selectCountBySolutionId(Long solutionId) {
        return selectCount(AftersaleDO::getSolutionId, solutionId);
    }

}
