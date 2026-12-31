/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseRequisitionPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseRequisitionRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseRequisitionDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseRequisitionItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.SupplierDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseRequisitionItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseRequisitionMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.SupplierMapper;
import cn.iocoder.yudao.module.saas.enums.PurchaseApprovalActionEnum;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 要货单读侧组装
 *
 * 只做「查 + 拼」：项目/供应商/申请人/审批人的名字、明细的产品名与单位、审批留痕。
 * 与写路径（状态机、转采购）分开，是因为这里的代码只会因为「前端想多显示一列」而改，
 * 改它不该让审批逻辑跟着承担回归风险。
 */
@Component
public class PurchaseRequisitionQueryHelper {

    @Resource
    private PurchaseRequisitionMapper reqMapper;
    @Resource
    private PurchaseRequisitionItemMapper itemMapper;
    @Resource
    private SupplierMapper supplierMapper;
    @Resource
    private ProductMapper productMapper;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private PurchaseApprovalLogHelper approvalLogHelper;

    public PurchaseRequisitionRespVO getRequisition(PurchaseRequisitionDO req) {
        PurchaseRequisitionRespVO vo = BeanUtils.toBean(req, PurchaseRequisitionRespVO.class);
        vo.setStatusLabel(PurchaseRequisitionServiceImpl.statusLabel(req.getStatus()));

        List<PurchaseRequisitionItemDO> items = itemMapper.selectListByReqId(req.getId());
        vo.setItemCount(items.size());
        vo.setTotalAmount(sumAmount(items));
        vo.setItems(toItemVOs(items));
        vo.setLogs(approvalLogHelper.listByDoc(PurchaseApprovalActionEnum.DOC_REQUISITION, req.getId()));
        fillHead(List.of(req), List.of(vo));
        return vo;
    }

    public PageResult<PurchaseRequisitionRespVO> getPage(PurchaseRequisitionPageReqVO reqVO) {
        PageResult<PurchaseRequisitionDO> page = reqMapper.selectPage(reqVO);
        PageResult<PurchaseRequisitionRespVO> result = BeanUtils.toBean(page, PurchaseRequisitionRespVO.class);
        List<PurchaseRequisitionDO> rows = page.getList();
        if (rows.isEmpty()) {
            return result;
        }
        // 明细一次 IN 查全再按 reqId 分组：一页 20 张单不能发 20 次明细查询
        List<Long> reqIds = rows.stream().map(PurchaseRequisitionDO::getId).collect(Collectors.toList());
        Map<Long, List<PurchaseRequisitionItemDO>> itemMap = itemMapper.selectListByReqIds(reqIds).stream()
                .collect(Collectors.groupingBy(PurchaseRequisitionItemDO::getReqId));
        for (int i = 0; i < rows.size(); i++) {
            List<PurchaseRequisitionItemDO> items = itemMap.getOrDefault(rows.get(i).getId(), List.of());
            PurchaseRequisitionRespVO vo = result.getList().get(i);
            vo.setItemCount(items.size());
            vo.setTotalAmount(sumAmount(items));
            vo.setStatusLabel(PurchaseRequisitionServiceImpl.statusLabel(rows.get(i).getStatus()));
        }
        fillHead(rows, result.getList());
        return result;
    }

    private static BigDecimal sumAmount(List<PurchaseRequisitionItemDO> items) {
        BigDecimal total = BigDecimal.ZERO;
        for (PurchaseRequisitionItemDO item : items) {
            total = total.add(item.getAmount() == null ? BigDecimal.ZERO : item.getAmount());
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private List<PurchaseRequisitionRespVO.ItemVO> toItemVOs(List<PurchaseRequisitionItemDO> items) {
        if (items.isEmpty()) {
            return List.of();
        }
        Map<Long, ProductDO> products = loadProducts(items.stream()
                .map(PurchaseRequisitionItemDO::getProductId).filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        List<PurchaseRequisitionRespVO.ItemVO> vos = new ArrayList<>(items.size());
        for (PurchaseRequisitionItemDO item : items) {
            PurchaseRequisitionRespVO.ItemVO vo = BeanUtils.toBean(item, PurchaseRequisitionRespVO.ItemVO.class);
            ProductDO product = products.get(item.getProductId());
            if (product != null) {
                vo.setProductName(product.getName());
                vo.setProductModel(product.getModel());
                vo.setUnit(product.getUnit());
            }
            vos.add(vo);
        }
        return vos;
    }

    private Map<Long, ProductDO> loadProducts(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        return productMapper.selectByIds(productIds).stream()
                .collect(Collectors.toMap(ProductDO::getId, Function.identity(), (a, b) -> a));
    }

    /** 列表头字段：项目名已在 DO 上，供应商与人员一次查完 */
    private void fillHead(List<PurchaseRequisitionDO> rows, List<PurchaseRequisitionRespVO> vos) {
        if (rows.isEmpty() || vos.isEmpty()) {
            return;
        }
        Set<Long> supplierIds = rows.stream().map(PurchaseRequisitionDO::getSupplierId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> supplierNames = supplierIds.isEmpty() ? Map.of()
                : supplierMapper.selectByIds(supplierIds).stream()
                        .collect(Collectors.toMap(SupplierDO::getId, SupplierDO::getName, (a, b) -> a));

        Set<Long> userIds = new HashSet<>();
        for (PurchaseRequisitionDO row : rows) {
            if (row.getApplicantId() != null) {
                userIds.add(row.getApplicantId());
            }
            if (row.getApproverId() != null) {
                userIds.add(row.getApproverId());
            }
        }
        Map<Long, AdminUserRespDTO> users = userIds.isEmpty() ? Map.of() : adminUserApi.getUserMap(userIds);

        for (int i = 0; i < rows.size(); i++) {
            PurchaseRequisitionDO row = rows.get(i);
            PurchaseRequisitionRespVO vo = vos.get(i);
            vo.setSupplierName(row.getSupplierId() == null ? null : supplierNames.get(row.getSupplierId()));
            AdminUserRespDTO applicant = row.getApplicantId() == null ? null : users.get(row.getApplicantId());
            if (applicant != null) {
                vo.setApplicantName(applicant.getNickname());
            }
            AdminUserRespDTO approver = row.getApproverId() == null ? null : users.get(row.getApproverId());
            if (approver != null) {
                vo.setApproverName(approver.getNickname());
            }
        }
    }

}
