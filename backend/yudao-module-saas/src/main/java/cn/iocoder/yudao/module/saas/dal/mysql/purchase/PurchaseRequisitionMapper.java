/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseRequisitionPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseRequisitionDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import org.springframework.util.StringUtils;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;

import java.util.List;

@Mapper
public interface PurchaseRequisitionMapper extends BaseMapperX<PurchaseRequisitionDO> {

    default PageResult<PurchaseRequisitionDO> selectPage(PurchaseRequisitionPageReqVO reqVO) {
        LambdaQueryWrapperX<PurchaseRequisitionDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.likeIfPresent(PurchaseRequisitionDO::getReqNo,
                        StringUtils.hasText(reqVO.getReqNo()) ? reqVO.getReqNo().trim() : null)
                .eqIfPresent(PurchaseRequisitionDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(PurchaseRequisitionDO::getSupplierId, reqVO.getSupplierId())
                .eqIfPresent(PurchaseRequisitionDO::getStatus, reqVO.getStatus())
                .eqIfPresent(PurchaseRequisitionDO::getApplicantId, reqVO.getApplicantId())
                .betweenIfPresent(PurchaseRequisitionDO::getCreateTime,
                        reqVO.getCreateTimeBegin(), reqVO.getCreateTimeEnd());
        // 部门范围：本部门 + 所有下级（组织树）
        DeptScopeUtils.applyDeptScope(wrapper, PurchaseRequisitionDO::getDeptId, reqVO.getDeptId());
        // 单号里带日期，按 id 倒序等价于按创建时间倒序，且走主键不用给 create_time 建索引
        wrapper.orderByDesc(PurchaseRequisitionDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /**
     * 取当天已用的最大单号（生成下一个序号）
     *
     * 与 StockTakeMapper.selectLastByTakeNoPrefix 同一套写法：
     * 前缀匹配 + 倒序 + LIMIT 1，不数总行数（历史单越多越容易撞号）。
     * FOR UPDATE 只锁得住「已提交的当天最后一行」，挡不住两个事务互相看不见对方未提交的新行，
     * 真正兜底的是 uk_pur_requisition_no 唯一索引 + Service 里的短事务重试。
     */
    default PurchaseRequisitionDO selectLastByReqNoPrefix(String prefix) {
        LambdaQueryWrapperX<PurchaseRequisitionDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(PurchaseRequisitionDO::getId, PurchaseRequisitionDO::getReqNo);
        wrapper.likeRight(PurchaseRequisitionDO::getReqNo, prefix);
        wrapper.orderByDesc(PurchaseRequisitionDO::getReqNo);
        wrapper.last("LIMIT 1 FOR UPDATE");
        List<PurchaseRequisitionDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 条件改状态：只有当前状态等于 from 才改成 to
     *
     * 这是并发闸门。写成「先 select 判断再 updateById」，两个请求都读到 status=1、
     * 都通过判断、都去提交，审批日志里就会出现两条「提交」记录。
     * 把判断塞进 WHERE 里，后到的那个影响 0 行，调用方据此抛业务异常。
     *
     * @return 影响行数，0 表示状态已被别人改过
     */
    @Update("UPDATE pur_requisition SET status = #{to}, update_time = NOW() "
            + "WHERE id = #{id} AND status = #{from} AND deleted = 0")
    int updateStatusIfMatch(@Param("id") Long id, @Param("from") int from, @Param("to") int to);

    /**
     * 把要货单号回写到生成的采购单上
     *
     * pur_order 有 DO，所以不手写 tenant_id —— 租户拦截器会自动补，
     * 手写会变成重复的 WHERE 条件（语法上能过，但一旦拦截器换写法就会失效）。
     */
    @Update("UPDATE pur_order SET source_no = #{sourceNo}, update_time = NOW() "
            + "WHERE id = #{orderId} AND deleted = 0")
    int bindSourceNoToOrder(@Param("orderId") Long orderId, @Param("sourceNo") String sourceNo);

}
