/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseContractPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseContractRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseContractDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.SupplierDO;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseContractMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.SupplierMapper;
import cn.iocoder.yudao.module.saas.enums.PurchaseApprovalActionEnum;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 采购合同读侧组装
 *
 * 单独一个类的理由：列表/详情要把「供应商名、关联采购单、留痕、剩余额度」
 * 从四五张表里拼起来，这一步全是查与拼，没有任何业务判断。
 * 放在 Service 里会和状态机、额度校验混在一起，改一个字段名要翻半天。
 */
@Component
public class PurchaseContractQueryHelper {

    @Resource
    private PurchaseContractMapper contractMapper;
    @Resource
    private SupplierMapper supplierMapper;
    @Resource
    private PurchaseApprovalLogHelper approvalLogHelper;

    public PurchaseContractRespVO getContract(PurchaseContractDO contract) {
        PurchaseContractRespVO vo = BeanUtils.toBean(contract, PurchaseContractRespVO.class);
        vo.setStatusLabel(PurchaseContractServiceImpl.statusLabel(contract.getStatus()));
        // remain 不落库：额度一改就要同步维护它，迟早会不一致，读时算最省事
        vo.setRemainAmount(nz(contract.getAmount()).subtract(nz(contract.getUsedAmount())));

        SupplierDO supplier = contract.getSupplierId() == null ? null
                : supplierMapper.selectById(contract.getSupplierId());
        if (supplier != null) {
            vo.setSupplierName(supplier.getName());
        }

        List<PurchaseContractRespVO.OrderVO> orders = new ArrayList<>();
        for (PurchaseContractMapper.ContractOrderRow row : contractMapper.selectOrderRowsByContractId(contract.getId())) {
            PurchaseContractRespVO.OrderVO orderVO = new PurchaseContractRespVO.OrderVO();
            orderVO.setId(row.getId());
            orderVO.setOrderNo(row.getOrderNo());
            orderVO.setTotalAmount(row.getTotalAmount());
            orderVO.setStatus(row.getStatus());
            orders.add(orderVO);
        }
        vo.setOrders(orders);
        vo.setLogs(approvalLogHelper.listByDoc(PurchaseApprovalActionEnum.DOC_CONTRACT, contract.getId()));
        return vo;
    }

    public PageResult<PurchaseContractRespVO> getPage(PurchaseContractPageReqVO reqVO) {
        PageResult<PurchaseContractDO> page = contractMapper.selectPage(reqVO);
        PageResult<PurchaseContractRespVO> result = BeanUtils.toBean(page, PurchaseContractRespVO.class);
        List<PurchaseContractDO> rows = page.getList();
        if (rows.isEmpty()) {
            return result;
        }
        Set<Long> supplierIds = rows.stream().map(PurchaseContractDO::getSupplierId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> supplierNames = supplierIds.isEmpty() ? Map.of()
                : supplierMapper.selectByIds(supplierIds).stream()
                        .collect(Collectors.toMap(SupplierDO::getId, SupplierDO::getName, (a, b) -> a));

        for (int i = 0; i < rows.size(); i++) {
            PurchaseContractDO row = rows.get(i);
            PurchaseContractRespVO vo = result.getList().get(i);
            vo.setStatusLabel(PurchaseContractServiceImpl.statusLabel(row.getStatus()));
            vo.setSupplierName(row.getSupplierId() == null ? null : supplierNames.get(row.getSupplierId()));
            vo.setRemainAmount(nz(row.getAmount()).subtract(nz(row.getUsedAmount())));
        }
        return result;
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

}
