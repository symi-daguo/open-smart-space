/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseStockPrepPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseStockPrepRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseStockPrepDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseStockPrepItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.WarehouseDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseStockPrepItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseStockPrepMapper;
import cn.iocoder.yudao.module.saas.service.stock.WarehouseService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 备货单读侧组装
 *
 * 只做查询与拼装（仓库名、申请人名、明细产品名、计划/已入数量合计），
 * 与写路径分离，避免「加一列展示」动到入库联动那段代码。
 */
@Component
public class PurchaseStockPrepQueryHelper {

    @Resource
    private PurchaseStockPrepMapper prepMapper;
    @Resource
    private PurchaseStockPrepItemMapper itemMapper;
    @Resource
    private ProductMapper productMapper;
    @Resource
    private WarehouseService warehouseService;
    @Resource
    private AdminUserApi adminUserApi;

    public PurchaseStockPrepRespVO getPrep(PurchaseStockPrepDO prep) {
        PurchaseStockPrepRespVO vo = BeanUtils.toBean(prep, PurchaseStockPrepRespVO.class);
        vo.setStatusLabel(PurchaseStockPrepServiceImpl.statusLabel(prep.getStatus()));

        List<PurchaseStockPrepItemDO> items = itemMapper.selectListByPrepId(prep.getId());
        vo.setItems(toItemVOs(items));
        vo.setItemCount(items.size());
        vo.setPrepQtyTotal(items.stream().mapToInt(item -> nvl(item.getPrepQty())).sum());
        vo.setReceivedQtyTotal(items.stream().mapToInt(item -> nvl(item.getReceivedQty())).sum());
        vo.setTotalAmount(sumPlanAmount(items));
        fillHead(List.of(prep), List.of(vo));
        return vo;
    }

    public PageResult<PurchaseStockPrepRespVO> getPage(PurchaseStockPrepPageReqVO reqVO) {
        PageResult<PurchaseStockPrepDO> page = prepMapper.selectPage(reqVO);
        PageResult<PurchaseStockPrepRespVO> result = BeanUtils.toBean(page, PurchaseStockPrepRespVO.class);
        List<PurchaseStockPrepDO> rows = page.getList();
        if (rows.isEmpty()) {
            return result;
        }
        for (int i = 0; i < rows.size(); i++) {
            result.getList().get(i).setStatusLabel(PurchaseStockPrepServiceImpl.statusLabel(rows.get(i).getStatus()));
        }
        fillHead(rows, result.getList());
        return result;
    }

    private static BigDecimal sumPlanAmount(List<PurchaseStockPrepItemDO> items) {
        BigDecimal total = BigDecimal.ZERO;
        for (PurchaseStockPrepItemDO item : items) {
            BigDecimal cost = item.getCostPrice() == null ? BigDecimal.ZERO : item.getCostPrice();
            total = total.add(cost.multiply(BigDecimal.valueOf(nvl(item.getPrepQty()))));
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private List<PurchaseStockPrepRespVO.ItemVO> toItemVOs(List<PurchaseStockPrepItemDO> items) {
        if (items.isEmpty()) {
            return List.of();
        }
        Set<Long> productIds = items.stream().map(PurchaseStockPrepItemDO::getProductId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, ProductDO> products = productIds.isEmpty() ? Map.of()
                : productMapper.selectByIds(productIds).stream()
                        .collect(Collectors.toMap(ProductDO::getId, Function.identity(), (a, b) -> a));

        List<PurchaseStockPrepRespVO.ItemVO> vos = new ArrayList<>(items.size());
        for (PurchaseStockPrepItemDO item : items) {
            PurchaseStockPrepRespVO.ItemVO vo = BeanUtils.toBean(item, PurchaseStockPrepRespVO.ItemVO.class);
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

    private void fillHead(List<PurchaseStockPrepDO> rows, List<PurchaseStockPrepRespVO> vos) {
        if (rows.isEmpty() || vos.isEmpty()) {
            return;
        }
        Map<Long, String> warehouseNames = warehouseService.getWarehouseList().stream()
                .collect(Collectors.toMap(WarehouseDO::getId, WarehouseDO::getName, (a, b) -> a));
        Set<Long> userIds = rows.stream().map(PurchaseStockPrepDO::getApplicantId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, AdminUserRespDTO> users = userIds.isEmpty() ? Map.of() : adminUserApi.getUserMap(userIds);

        for (int i = 0; i < rows.size(); i++) {
            PurchaseStockPrepDO row = rows.get(i);
            PurchaseStockPrepRespVO vo = vos.get(i);
            vo.setWarehouseName(warehouseNames.get(row.getWarehouseId()));
            AdminUserRespDTO applicant = row.getApplicantId() == null ? null : users.get(row.getApplicantId());
            if (applicant != null) {
                vo.setApplicantName(applicant.getNickname());
            }
        }
    }

    private static int nvl(Integer value) {
        return value == null ? 0 : value;
    }

}
