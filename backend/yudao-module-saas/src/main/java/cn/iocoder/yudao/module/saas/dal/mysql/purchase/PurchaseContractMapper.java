/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseContractPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseContractDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.springframework.util.StringUtils;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;

import java.math.BigDecimal;
import java.util.List;

@Mapper
public interface PurchaseContractMapper extends BaseMapperX<PurchaseContractDO> {

    default PageResult<PurchaseContractDO> selectPage(PurchaseContractPageReqVO reqVO) {
        LambdaQueryWrapperX<PurchaseContractDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.likeIfPresent(PurchaseContractDO::getContractNo,
                        StringUtils.hasText(reqVO.getContractNo()) ? reqVO.getContractNo().trim() : null)
                .eqIfPresent(PurchaseContractDO::getSupplierId, reqVO.getSupplierId())
                .eqIfPresent(PurchaseContractDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(PurchaseContractDO::getCreateTime,
                        reqVO.getCreateTimeBegin(), reqVO.getCreateTimeEnd());
        // 部门范围：本部门 + 所有下级（组织树）。
        // 合同是「跟供应商签的价」，跨门店可见等于把别家的采购价摊在桌面上。
        DeptScopeUtils.applyDeptScope(wrapper, PurchaseContractDO::getDeptId, reqVO.getDeptId());
        wrapper.orderByDesc(PurchaseContractDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /** 取当天已用的最大合同号；兜底靠 uk_pur_contract_no + Service 短事务重试 */
    default PurchaseContractDO selectLastByContractNoPrefix(String prefix) {
        LambdaQueryWrapperX<PurchaseContractDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(PurchaseContractDO::getId, PurchaseContractDO::getContractNo);
        wrapper.likeRight(PurchaseContractDO::getContractNo, prefix);
        wrapper.orderByDesc(PurchaseContractDO::getContractNo);
        wrapper.last("LIMIT 1 FOR UPDATE");
        List<PurchaseContractDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

    /** 条件改状态：并发闸门，语义同 PurchaseRequisitionMapper.updateStatusIfMatch */
    @Update("UPDATE pur_contract SET status = #{to}, update_time = NOW() "
            + "WHERE id = #{id} AND status = #{from} AND deleted = 0")
    int updateStatusIfMatch(@Param("id") Long id, @Param("from") int from, @Param("to") int to);

    /**
     * 合同下已占用的金额合计
     *
     * 只算「未取消」的采购单：取消的单不会再花钱，把它算进额度里，
     * 采购员就得先删单才能继续下单，等于逼人绕开系统。
     * status=5 是已取消，1~4 都算占用（含草稿：草稿也是已经占上的额度）。
     *
     * pur_order 有 DO，不手写 tenant_id；但 deleted 必须手写 ——
     * 原生 SQL 不经过 MP 的逻辑删除改写。
     */
    @Select("SELECT COALESCE(SUM(total_amount), 0) FROM pur_order "
            + "WHERE contract_id = #{contractId} AND deleted = 0 AND status <> 5")
    BigDecimal selectUsedAmount(@Param("contractId") Long contractId);

    /** 合同下的采购单号 + 金额（详情页展示「这张合同买了什么」） */
    @Select("SELECT id, order_no, total_amount, status FROM pur_order "
            + "WHERE contract_id = #{contractId} AND deleted = 0 ORDER BY id DESC")
    List<ContractOrderRow> selectOrderRowsByContractId(@Param("contractId") Long contractId);

    /**
     * 把采购单挂到合同上
     *
     * 白名单式更新：只改 contract_id 一列，不碰金额与状态 ——
     * 挂合同不该顺手把采购单的其它字段（哪怕是同一个值）回写一遍，
     * 那会让 update_time 变化，与「谁改过这张单」的审计结论冲突。
     */
    @Update("UPDATE pur_order SET contract_id = #{contractId}, update_time = NOW() "
            + "WHERE id = #{orderId} AND deleted = 0")
    int bindOrder(@Param("orderId") Long orderId, @Param("contractId") Long contractId);

    /** 解绑：contract_id 置空 */
    @Update("UPDATE pur_order SET contract_id = NULL, update_time = NOW() "
            + "WHERE id = #{orderId} AND contract_id = #{contractId} AND deleted = 0")
    int unbindOrder(@Param("orderId") Long orderId, @Param("contractId") Long contractId);

    /**
     * 按采购单 id 重算它所属合同的 used_amount（采购单没挂合同时是一条空操作）
     *
     * used_amount 是冗余字段，只有在「关联 / 解绑」时才刷新的话，
     * 采购单**改小了金额**或**被取消**之后，合同额度仍然被旧金额占着 ——
     * 采购员看到「额度不足」，实际上那张单早就不花钱了，只能先解绑再绑回来。
     *
     * 写成一条 SQL 而不是「查出来再 updateById」：
     * 中间被人插进一笔关联时，读-改-写会把新占用额覆盖掉。
     */
    @Update("UPDATE pur_contract c SET used_amount = COALESCE(("
            + "SELECT SUM(o.total_amount) FROM pur_order o "
            + "WHERE o.contract_id = c.id AND o.deleted = 0 AND o.status <> 5), 0), update_time = NOW() "
            + "WHERE c.deleted = 0 AND c.id = "
            + "(SELECT o2.contract_id FROM pur_order o2 WHERE o2.id = #{orderId})")
    int refreshUsedAmountByOrderId(@Param("orderId") Long orderId);

    /** 采购单一行（只取挂合同需要的字段，避免为一次校验回查整行） */
    @Select("SELECT id, order_no, contract_id, total_amount, status FROM pur_order "
            + "WHERE id = #{orderId} AND deleted = 0")
    ContractOrderRow selectOrderRow(@Param("orderId") Long orderId);

    /** 采购单摘要行：@Select 结果直接映射，字段名与列名一致（PG 下小写下划线自动匹配） */
    @lombok.Data
    class ContractOrderRow {
        private Long id;
        private String orderNo;
        private Long contractId;
        private BigDecimal totalAmount;
        private Integer status;
    }

}
