/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchCheckRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchFefoSuggestRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockBalanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockBatchDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.WarehouseDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockBalanceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockBatchMapper;
import cn.iocoder.yudao.module.saas.service.stock.WarehouseService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.PurchaseExtraErrorCode.BATCH_PRODUCT_INVALID;

/**
 * 批次分析：FEFO 出库建议 + 批次/库存一致性校验
 *
 * 两个都是只读分析，不改任何一行数据，所以和「登记 / 出库」的写路径分开：
 * 出问题时要能一眼区分「是算错了」还是「是写错了」，混在一个类里就得逐行读。
 */
@Component
public class StockBatchAnalysisHelper {

    @Resource
    private StockBatchMapper batchMapper;
    @Resource
    private StockBalanceMapper stockBalanceMapper;
    @Resource
    private ProductMapper productMapper;
    @Resource
    private WarehouseService warehouseService;

    /**
     * FEFO 建议
     *
     * 「可用量」取自 stock_balance（真实能出的量），「有效期」取自 stock_batch。
     * 按仓库列可选量而不是拿批次台账总量：同一批次可能大部分货在另一个仓库，
     * 拿总量当可用量会让人去一个没货的仓库提货。
     */
    public StockBatchFefoSuggestRespVO suggestFefo(Long warehouseId, Long productId, Integer quantity) {
        WarehouseDO warehouse = warehouseService.validateWarehouseExists(warehouseId);
        ProductDO product = productId == null ? null : productMapper.selectById(productId);
        if (product == null) {
            throw exception(BATCH_PRODUCT_INVALID, productId == null ? "空" : String.valueOf(productId));
        }
        int requestQty = quantity == null || quantity < 1 ? 0 : quantity;

        // 复制一份再排序：selectList 返回的 List 不保证可写
        List<StockBalanceDO> balances = new ArrayList<>(
                stockBalanceMapper.selectList(new LambdaQueryWrapperX<StockBalanceDO>()
                        .eq(StockBalanceDO::getWarehouseId, warehouseId)
                        .eq(StockBalanceDO::getProductId, productId)
                        .gt(StockBalanceDO::getQuantity, 0)));
        // 只取本仓库的批次行（历史无仓库行兼容）；
        // 同一批次号若有仓库行与历史行同时存在，优先取有仓库的那行
        Map<String, StockBatchDO> batchMap = batchMapper.selectListByProductIds(Set.of(productId)).stream()
                .filter(b -> b.getWarehouseId() == null || Objects.equals(b.getWarehouseId(), warehouseId))
                .collect(Collectors.toMap(StockBatchDO::getBatchNo, Function.identity(),
                        (a, b) -> a.getWarehouseId() != null ? a : b));

        // 有效期升序（空有效期排最后），同有效期再按 id 稳定排序
        balances.sort((a, b) -> {
            LocalDate ea = expireOf(a.getBatchNo(), batchMap);
            LocalDate eb = expireOf(b.getBatchNo(), batchMap);
            if (ea == null || eb == null) {
                if (ea == null && eb != null) {
                    return 1;
                }
                if (ea != null) {
                    return -1;
                }
                return Long.compare(a.getId(), b.getId());
            }
            int cmp = ea.compareTo(eb);
            return cmp != 0 ? cmp : Long.compare(a.getId(), b.getId());
        });

        LocalDate today = LocalDate.now();
        List<StockBatchFefoSuggestRespVO.Row> rows = new ArrayList<>(balances.size());
        int remaining = requestQty;
        int totalAvailable = 0;
        for (StockBalanceDO balance : balances) {
            int available = Math.max(nvl(balance.getQuantity()) - nvl(balance.getLockedQty()), 0);
            if (available <= 0) {
                continue;
            }
            totalAvailable += available;
            LocalDate expire = expireOf(balance.getBatchNo(), batchMap);
            StockBatchFefoSuggestRespVO.Row row = new StockBatchFefoSuggestRespVO.Row();
            row.setBatchNo(balance.getBatchNo());
            row.setExpireDate(expire);
            row.setAvailableQty(available);
            int take = Math.min(remaining, available);
            row.setSuggestQty(Math.max(take, 0));
            remaining -= take;
            row.setDaysToExpire(expire == null ? null : ChronoUnit.DAYS.between(today, expire));
            row.setExpired(expire != null && expire.isBefore(today));
            rows.add(row);
        }

        StockBatchFefoSuggestRespVO vo = new StockBatchFefoSuggestRespVO();
        vo.setProductId(productId);
        vo.setProductName(product.getName());
        vo.setWarehouseId(warehouseId);
        vo.setWarehouseName(warehouse.getName());
        vo.setRequestQty(requestQty);
        vo.setTotalAvailable(totalAvailable);
        vo.setEnough(totalAvailable >= requestQty);
        vo.setRows(rows);
        return vo;
    }

    /**
     * 批次合计 vs 库存余额合计，逐产品比对
     *
     * 单租户的批次行与余额行都在千级以内，一次读全在内存里聚合，
     * 比写两条 GROUP BY 原生 SQL 更安全 —— 原生 SQL 要手写 deleted = 0，
     * 漏写一次就会把已删除的行算进差额，报出一堆假差异。
     */
    public StockBatchCheckRespVO checkConsistency() {
        Map<Long, Integer> batchQty = new HashMap<>();
        for (StockBatchDO batch : batchMapper.selectList(new LambdaQueryWrapperX<StockBatchDO>())) {
            batchQty.merge(batch.getProductId(), nvl(batch.getQuantity()), Integer::sum);
        }
        Map<Long, Integer> balanceQty = new HashMap<>();
        for (StockBalanceDO balance : stockBalanceMapper.selectListAll()) {
            balanceQty.merge(balance.getProductId(), nvl(balance.getQuantity()), Integer::sum);
        }
        Map<Long, ProductDO> products = loadProducts(batchQty.keySet());

        List<StockBatchCheckRespVO.DiffRow> diffs = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : batchQty.entrySet()) {
            int fromBatch = entry.getValue();
            int fromBalance = balanceQty.getOrDefault(entry.getKey(), 0);
            if (fromBatch == fromBalance) {
                continue;
            }
            StockBatchCheckRespVO.DiffRow row = new StockBatchCheckRespVO.DiffRow();
            row.setProductId(entry.getKey());
            ProductDO product = products.get(entry.getKey());
            if (product != null) {
                row.setProductName(product.getName());
                row.setProductModel(product.getModel());
            }
            row.setBatchQty(fromBatch);
            row.setBalanceQty(fromBalance);
            row.setDiffQty(fromBalance - fromBatch);
            // 两个方向都可能是「入库漏登记」或「出库漏记账」，不能只写一种：
            // 原来「批次 > 库存」只报「多为入库事务失败」，实际最常见的原因是
            // 销售/项目出库只动了余额、没扣批次（原因指错方向，运维会去查一个不存在的事务问题）。
            row.setReason(fromBalance > fromBatch
                    ? "库存比批次多 " + (fromBalance - fromBatch)
                            + " 件：可能是入库时没登记批次（如采购入库未填批次号），也可能是批次台账漏记了一笔入库"
                    : "批次比库存多 " + (fromBatch - fromBalance)
                            + " 件：可能是出库没记批次台账（余额已减、批次未减），也可能是入库事务失败（批次已记、库存未入）");
            diffs.add(row);
        }

        StockBatchCheckRespVO vo = new StockBatchCheckRespVO();
        vo.setConsistent(diffs.isEmpty());
        vo.setProductCount(batchQty.size());
        vo.setDiffCount(diffs.size());
        vo.setRows(diffs);
        return vo;
    }

    private static LocalDate expireOf(String batchNo, Map<String, StockBatchDO> batchMap) {
        if (batchNo == null) {
            return null;
        }
        StockBatchDO batch = batchMap.get(batchNo);
        return batch == null ? null : batch.getExpireDate();
    }

    private Map<Long, ProductDO> loadProducts(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        return productMapper.selectByIds(productIds).stream()
                .collect(Collectors.toMap(ProductDO::getId, Function.identity(), (a, b) -> a));
    }

    private static int nvl(Integer value) {
        return value == null ? 0 : value;
    }

}
