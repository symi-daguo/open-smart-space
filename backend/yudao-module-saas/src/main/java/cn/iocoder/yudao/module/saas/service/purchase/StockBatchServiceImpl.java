/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchCheckRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchFefoSuggestRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchOutboundReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockChangeReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.SupplierDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockBatchDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.SupplierMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockBatchMapper;
import cn.iocoder.yudao.module.saas.service.stock.StockService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.PurchaseExtraErrorCode.*;

/**
 * 批次管理 Service 实现
 *
 * 分工：
 *   stock_balance（库存余额）—— 只有 StockService.changeStock 能写，本类一行都不碰；
 *   stock_batch（批次台账）  —— 本类维护，是「这批货还剩多少」的镜像账。
 *
 * 为什么要两份账：余额表按 (仓库, 产品, 批次) 分行，是库存核算口径；
 * 批次台账按 (产品, 批次) 一行，是「这批货从哪来、什么时候过期」的口径。
 * 两份账必须数量合计一致，不一致就是有人绕过其中一条路径改了数据 ——
 * 这正是 /batch/check-consistency 要报出来的东西。
 */
@Service
@Validated
@Slf4j
public class StockBatchServiceImpl implements StockBatchService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final int REMARK_MAX_LENGTH = 200;

    @Resource
    private StockBatchMapper batchMapper;
    @Resource
    private ProductMapper productMapper;
    @Resource
    private SupplierMapper supplierMapper;
    @Resource
    private StockService stockService;
    @Resource
    private StockBatchAnalysisHelper analysisHelper;

    // ==================== 登记 ====================

    /**
     * 登记批次
     *
     * 两种用法：
     *   stockInQty > 0 → 建批次 + 真实入库（走 stockIn，写库存流水）；
     *   stockInQty 为空 → 只建批次台账（补录历史批次，或先建批次后到货）。
     *
     * 顺序刻意是「先插批次（数量 0）→ 入库 → 再加批次数量」：
     * 先插 0 行拿到唯一约束的保护，两个并发登记同一批次时后者会撞 uk_stock_batch_no，
     * 直接报「批次已存在」，而不是两边各自加一遍数量、批次合计翻倍。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long register(StockBatchSaveReqVO reqVO) {
        ProductDO product = validateProduct(reqVO.getProductId());
        validateBatchNo(product, reqVO.getBatchNo());
        validateDates(reqVO.getProduceDate(), reqVO.getExpireDate());

        String batchNo = reqVO.getBatchNo().trim();
        if (batchMapper.selectByWarehouseProductAndBatch(reqVO.getWarehouseId(), product.getId(), batchNo) != null) {
            throw exception(BATCH_NO_DUPLICATE, product.getName(), batchNo);
        }
        int stockInQty = reqVO.getStockInQty() == null ? 0 : reqVO.getStockInQty();
        if (stockInQty < 0) {
            throw exception(BATCH_QTY_INVALID);
        }
        if (stockInQty > 0 && reqVO.getWarehouseId() == null) {
            throw exception(STOCK_PREP_WAREHOUSE_REQUIRED);
        }
        BigDecimal costPrice = resolveCostPrice(reqVO.getCostPrice(), product);

        StockBatchDO batch = new StockBatchDO();
        batch.setProductId(product.getId());
        batch.setWarehouseId(reqVO.getWarehouseId());
        batch.setBatchNo(batchNo);
        batch.setProduceDate(reqVO.getProduceDate());
        batch.setExpireDate(reqVO.getExpireDate());
        batch.setQuantity(0);
        batch.setCostPrice(costPrice);
        batch.setSupplierId(reqVO.getSupplierId());
        batch.setSourceNo(clip(reqVO.getSourceNo(), 64));
        batch.setRemark(clip(reqVO.getRemark(), REMARK_MAX_LENGTH));
        batchMapper.insert(batch);

        if (stockInQty > 0) {
            stockIn(reqVO.getWarehouseId(), product.getId(), batchNo, stockInQty, costPrice,
                    reqVO.getSourceNo(), "批次入库 " + batchNo);
            applyDelta(batch.getId(), stockInQty);
        }
        log.info("[register][批次 {} / {} 登记完成，入库数量={}]", product.getId(), batchNo, stockInQty);
        return batch.getId();
    }

    // ==================== 查询 ====================

    @Override
    public PageResult<StockBatchRespVO> getBatchPage(StockBatchPageReqVO reqVO) {
        PageResult<StockBatchDO> page = batchMapper.selectPage(reqVO);
        PageResult<StockBatchRespVO> result = BeanUtils.toBean(page, StockBatchRespVO.class);
        List<StockBatchDO> rows = page.getList();
        if (rows.isEmpty()) {
            return result;
        }

        Map<Long, ProductDO> products = loadProducts(rows.stream().map(StockBatchDO::getProductId)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        Set<Long> supplierIds = rows.stream().map(StockBatchDO::getSupplierId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> supplierNames = supplierIds.isEmpty() ? Map.of()
                : supplierMapper.selectByIds(supplierIds).stream()
                        .collect(Collectors.toMap(SupplierDO::getId, SupplierDO::getName, (a, b) -> a));

        LocalDate today = LocalDate.now();
        for (int i = 0; i < rows.size(); i++) {
            StockBatchDO row = rows.get(i);
            StockBatchRespVO vo = result.getList().get(i);
            ProductDO product = products.get(row.getProductId());
            if (product != null) {
                vo.setProductName(product.getName());
                vo.setProductModel(product.getModel());
                vo.setUnit(product.getUnit());
            }
            vo.setSupplierName(row.getSupplierId() == null ? null : supplierNames.get(row.getSupplierId()));
            BigDecimal cost = row.getCostPrice() == null ? ZERO : row.getCostPrice();
            vo.setAmount(cost.multiply(BigDecimal.valueOf(nvl(row.getQuantity()))).setScale(2, RoundingMode.HALF_UP));
            fillExpire(vo, row.getExpireDate(), today);
        }
        return result;
    }

    /** FEFO 建议与一致性校验都在 StockBatchAnalysisHelper（只读分析，不写数据） */
    @Override
    public StockBatchFefoSuggestRespVO suggestFefo(Long warehouseId, Long productId, Integer quantity) {
        return analysisHelper.suggestFefo(warehouseId, productId, quantity);
    }

    @Override
    public StockBatchCheckRespVO checkConsistency() {
        return analysisHelper.checkConsistency();
    }

    // ==================== 出库 ====================

    /**
     * 按批次出库
     *
     * 每行做两件事，同一事务：
     *   1. StockService.stockOut（内部 changeStock：校验 + 原子减 + 流水）；
     *   2. 扣减批次台账。
     * 第 1 步失败时第 2 步根本不会执行，所以不会出现「批次扣了、库存没扣」。
     * 反过来如果批次台账不够扣（updateQuantityAtomic 影响 0 行），整个事务回滚，
     * 库存那一侧也一起撤销 —— 这正是把两件事放进同一事务的意义。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void outboundByBatch(StockBatchOutboundReqVO reqVO) {
        ProductDO product = validateProduct(reqVO.getProductId());
        if (!Boolean.TRUE.equals(product.getEnableBatch())) {
            throw exception(BATCH_PRODUCT_NOT_BATCH_ENABLED, product.getName());
        }
        Map<String, Integer> merged = new LinkedHashMap<>();
        for (StockBatchOutboundReqVO.Item item : reqVO.getItems()) {
            if (item.getBatchNo() == null || item.getBatchNo().isBlank()) {
                throw exception(BATCH_NO_REQUIRED);
            }
            if (item.getQuantity() == null || item.getQuantity() < 1) {
                throw exception(BATCH_QTY_INVALID);
            }
            merged.merge(item.getBatchNo().trim(), item.getQuantity(), Integer::sum);
        }

        for (Map.Entry<String, Integer> entry : merged.entrySet()) {
            String batchNo = entry.getKey();
            int quantity = entry.getValue();
            StockBatchDO batch = batchMapper.selectByWarehouseProductAndBatch(
                    reqVO.getWarehouseId(), reqVO.getProductId(), batchNo);
            if (batch == null) {
                throw exception(BATCH_NOT_EXISTS, batchNo);
            }
            if (nvl(batch.getQuantity()) < quantity) {
                throw exception(BATCH_NOT_ENOUGH, batchNo, nvl(batch.getQuantity()), quantity);
            }

            // 只调 stockOut，不要再 applyDelta。
            // stockOut → changeStock 在 delta<0 时已经调 syncBatchOutbound 扣过这条批次台账，
            // 这里再扣一次就是双扣：批次数量变负、FEFO 按扣过的数继续建议出库、
            // 每日「批次合计 vs 库存合计」校验必然报差异。
            stockService.stockOut(buildChangeReq(reqVO.getWarehouseId(), reqVO.getProductId(), batchNo,
                    quantity, reqVO.getBizNo(), reqVO.getRemark()));
        }
    }

    // ==================== 供其它单据调用 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recordInbound(Long warehouseId, Long productId, String batchNo, int quantity,
                              BigDecimal costPrice, Long supplierId, String sourceNo) {
        if (quantity <= 0) {
            return;
        }
        String no = batchNo == null ? "" : batchNo.trim();
        StockBatchDO exists = no.isEmpty() ? null
                : batchMapper.selectByWarehouseProductAndBatch(warehouseId, productId, no);
        if (exists != null) {
            applyDelta(exists.getId(), quantity);
            return;
        }
        StockBatchDO batch = new StockBatchDO();
        batch.setProductId(productId);
        batch.setWarehouseId(warehouseId);
        batch.setBatchNo(no.isEmpty() ? "-" : no);
        batch.setQuantity(quantity);
        batch.setCostPrice(costPrice == null ? ZERO : costPrice);
        batch.setSupplierId(supplierId);
        batch.setSourceNo(clip(sourceNo, 64));
        batchMapper.insert(batch);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recordOutbound(Long warehouseId, Long productId, String batchNo, int quantity) {
        if (quantity <= 0 || batchNo == null || batchNo.isBlank()) {
            return;
        }
        StockBatchDO batch = batchMapper.selectByWarehouseProductAndBatch(
                warehouseId, productId, batchNo.trim());
        if (batch == null) {
            // 台账里没有这个批次却出了货：说明入库时就没登记。直接拒绝比默默放过好，
            // 否则批次合计从此永远少一笔，一致性校验也查不出源头。
            throw exception(BATCH_NOT_EXISTS, batchNo);
        }
        if (nvl(batch.getQuantity()) < quantity) {
            throw exception(BATCH_NOT_ENOUGH, batchNo, nvl(batch.getQuantity()), quantity);
        }
        applyDelta(batch.getId(), -quantity);
    }

    @Override
    public void validateBatchNo(ProductDO product, String batchNo) {
        if (product == null) {
            return;
        }
        if (!Boolean.TRUE.equals(product.getEnableBatch())) {
            // 非批次管理产品不能登记批次号：否则库存会拆成「批次行 + 无批次行」，
            // 普通出库按无批次精确匹配不到该批库存，形成不可用的孤立库存
            if (batchNo != null && !batchNo.isBlank()) {
                throw exception(BATCH_PRODUCT_NOT_BATCH_ENABLED, product.getName());
            }
            return;
        }
        if (batchNo == null || batchNo.isBlank()) {
            throw exception(STOCK_PREP_BATCH_REQUIRED, product.getName());
        }
    }

    // ==================== 私有方法 ====================

    private void stockIn(Long warehouseId, Long productId, String batchNo, int quantity,
                         BigDecimal costPrice, String sourceNo, String remark) {
        StockChangeReqVO reqVO = buildChangeReq(warehouseId, productId, batchNo, quantity, sourceNo, remark);
        reqVO.setCostPrice(costPrice == null ? ZERO : costPrice);
        // 备货/批次入库不属于采购、项目、调拨、盘点，落「其他」；
        // 归到采购会让采购入库统计凭空多出一批没走采购单的货
        reqVO.setSourceType(StockService.SOURCE_TYPE_OTHER);
        stockService.stockIn(reqVO);
    }

    private StockChangeReqVO buildChangeReq(Long warehouseId, Long productId, String batchNo,
                                            int quantity, String bizNo, String remark) {
        StockChangeReqVO reqVO = new StockChangeReqVO();
        reqVO.setWarehouseId(warehouseId);
        reqVO.setProductId(productId);
        reqVO.setBatchNo(batchNo == null || batchNo.isBlank() ? null : batchNo.trim());
        reqVO.setQuantity(quantity);
        reqVO.setBizNo(bizNo);
        reqVO.setRemark(remark);
        return reqVO;
    }

    /** 批次数量原子加减；影响 0 行说明批次不足或已被删，按业务异常抛出 */
    private void applyDelta(Long batchId, int delta) {
        int rows = batchMapper.updateQuantityAtomic(batchId, delta);
        if (rows == 0) {
            throw exception(BATCH_NOT_ENOUGH, String.valueOf(batchId), 0, Math.abs(delta));
        }
    }

    private ProductDO validateProduct(Long productId) {
        ProductDO product = productId == null ? null : productMapper.selectById(productId);
        if (product == null) {
            throw exception(BATCH_PRODUCT_INVALID, productId == null ? "空" : String.valueOf(productId));
        }
        return product;
    }

    private void validateDates(LocalDate produceDate, LocalDate expireDate) {
        if (produceDate != null && expireDate != null && expireDate.isBefore(produceDate)) {
            throw exception(BATCH_EXPIRE_BEFORE_PRODUCE);
        }
    }

    /** 成本价留空取产品当前成本价；传 0 会把库存加权成本摊薄，所以只在明确给了值时才用 */
    private BigDecimal resolveCostPrice(BigDecimal costPrice, ProductDO product) {
        if (costPrice != null) {
            if (costPrice.signum() < 0) {
                throw exception(STOCK_PREP_COST_NEGATIVE);
            }
            return costPrice.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal productCost = product.getCostPrice();
        return productCost == null ? ZERO : productCost.setScale(2, RoundingMode.HALF_UP);
    }

    private static LocalDate expireOf(String batchNo, Map<String, StockBatchDO> batchMap) {
        if (batchNo == null) {
            return null;
        }
        StockBatchDO batch = batchMap.get(batchNo);
        return batch == null ? null : batch.getExpireDate();
    }

    private static void fillExpire(StockBatchRespVO vo, LocalDate expireDate, LocalDate today) {
        if (expireDate == null) {
            vo.setDaysToExpire(null);
            vo.setExpired(false);
            return;
        }
        vo.setDaysToExpire(ChronoUnit.DAYS.between(today, expireDate));
        vo.setExpired(expireDate.isBefore(today));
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

    private static String clip(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }

}
