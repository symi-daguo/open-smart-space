/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseStockPrepPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseStockPrepRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseStockPrepSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockChangeReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseStockPrepDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseStockPrepItemDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseStockPrepItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseStockPrepMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import cn.iocoder.yudao.module.saas.service.stock.StockService;
import cn.iocoder.yudao.module.saas.service.stock.WarehouseService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.PurchaseExtraErrorCode.*;

/**
 * 备货单 Service 实现
 *
 * 采购单是「供应商到货才入库」，备货单是「自己先备一批」，但两边最终都只能走
 * StockService.stockIn（内部即 changeStock）；任何一处直接 UPDATE stock_balance
 * 都会被账实核对报成「有人绕过接口改库存」。
 * 入库幂等两层：条件更新占位（2→3，抢不到直接抛异常）+ received_qty 差额（已收满的行跳过）。
 */
@Service
@Validated
@Slf4j
public class PurchaseStockPrepServiceImpl implements PurchaseStockPrepService {

    public static final int STATUS_DRAFT = 1;
    public static final int STATUS_PREPARING = 2;
    public static final int STATUS_INSTOCK = 3;
    public static final int STATUS_CANCELLED = 4;

    private static final String PREP_NO_PREFIX = "BH";
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final int PREP_NO_MAX_ATTEMPTS = 3;
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final int REMARK_MAX_LENGTH = 255;

    private static final Map<Integer, String> STATUS_LABELS = Map.of(
            STATUS_DRAFT, "草稿",
            STATUS_PREPARING, "备货中",
            STATUS_INSTOCK, "已入库",
            STATUS_CANCELLED, "已作废");

    private static final Set<Integer> CANCELLABLE_STATUS = Set.of(STATUS_DRAFT, STATUS_PREPARING);

    @Resource
    private PurchaseStockPrepMapper prepMapper;
    @Resource
    private PurchaseStockPrepItemMapper itemMapper;
    @Resource
    private ProductMapper productMapper;
    @Resource
    private WarehouseService warehouseService;
    @Resource
    private StockService stockService;
    @Resource
    private StockBatchService stockBatchService;
    @Resource
    private PurchaseStockPrepQueryHelper queryHelper;
    @Resource
    private PlatformTransactionManager transactionManager;

    // ==================== 创建 / 修改 ====================

    @Override
    public Long createPrep(PurchaseStockPrepSaveReqVO reqVO) {
        warehouseService.validateWarehouseExists(reqVO.getWarehouseId());
        List<PurchaseStockPrepItemDO> items = buildItems(reqVO.getItems());

        PurchaseStockPrepDO prep = new PurchaseStockPrepDO();
        prep.setDeptId(reqVO.getDeptId());
        prep.setWarehouseId(reqVO.getWarehouseId());
        prep.setStatus(STATUS_DRAFT);
        prep.setApplicantId(SecurityFrameworkUtils.getLoginUserId());
        prep.setRemark(clip(reqVO.getRemark(), 512));

        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (int attempt = 1; ; attempt++) {
            try {
                Long id = template.execute(status -> {
                    prep.setPrepNo(nextPrepNo());
                    prepMapper.insert(prep);
                    for (PurchaseStockPrepItemDO item : items) {
                        item.setPrepId(prep.getId());
                        itemMapper.insert(item);
                    }
                    return prep.getId();
                });
                log.info("[createPrep][备货单 {} 创建成功，仓库={}，{} 行明细]", prep.getPrepNo(),
                        prep.getWarehouseId(), items.size());
                return id;
            } catch (DuplicateKeyException e) {
                if (attempt >= PREP_NO_MAX_ATTEMPTS) {
                    log.error("[createPrep][备货单号连续 {} 次冲突] prepNo={}", attempt, prep.getPrepNo());
                    throw exception(STOCK_PREP_NO_CONFLICT);
                }
                log.warn("[createPrep][备货单号冲突，重试第 {} 次] prepNo={}", attempt, prep.getPrepNo());
                prep.setId(null);
                prep.setPrepNo(null);
                items.forEach(item -> item.setPrepId(null));
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePrep(PurchaseStockPrepSaveReqVO reqVO) {
        PurchaseStockPrepDO exists = validatePrep(reqVO.getId());
        if (!Objects.equals(exists.getStatus(), STATUS_DRAFT)) {
            throw exception(STOCK_PREP_UPDATE_FORBIDDEN, statusLabel(exists.getStatus()));
        }
        warehouseService.validateWarehouseExists(reqVO.getWarehouseId());
        List<PurchaseStockPrepItemDO> items = buildItems(reqVO.getItems());

        PurchaseStockPrepDO updateObj = new PurchaseStockPrepDO();
        updateObj.setId(reqVO.getId());
        updateObj.setDeptId(reqVO.getDeptId());
        updateObj.setWarehouseId(reqVO.getWarehouseId());
        updateObj.setRemark(clip(reqVO.getRemark(), 512));
        prepMapper.updateById(updateObj);

        itemMapper.deleteByPrepId(reqVO.getId());
        for (PurchaseStockPrepItemDO item : items) {
            item.setPrepId(reqVO.getId());
            itemMapper.insert(item);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePrep(Long id) {
        PurchaseStockPrepDO exists = validatePrep(id);
        if (!Objects.equals(exists.getStatus(), STATUS_DRAFT)) {
            throw exception(STOCK_PREP_DELETE_FORBIDDEN, statusLabel(exists.getStatus()));
        }
        itemMapper.deleteByPrepId(id);
        prepMapper.deleteById(id);
    }

    // ==================== 状态流转 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startPrep(Long id) {
        PurchaseStockPrepDO prep = validatePrep(id);
        ensureStatus(prep, Set.of(STATUS_DRAFT), "开始备货");
        if (itemMapper.selectListByPrepId(id).isEmpty()) {
            throw exception(STOCK_PREP_ITEM_EMPTY);
        }
        int rows = prepMapper.updateStatusIfMatch(id, STATUS_DRAFT, STATUS_PREPARING);
        if (rows == 0) {
            throw exception(STOCK_PREP_STATUS_CHANGED, statusLabel(latestStatus(id)));
        }
    }

    /**
     * 入库：校验可入库行 → 占位（2→3）→ 逐行 stockIn + 批次台账 + 回写 received_qty
     * 先占位再动库存：两人同时点「入库」，若先动库存再改状态，库存会加两倍而单据只记一次。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void instockPrep(Long id) {
        PurchaseStockPrepDO prep = validatePrep(id);
        ensureStatus(prep, Set.of(STATUS_PREPARING), "标记入库");

        List<PurchaseStockPrepItemDO> items = itemMapper.selectListByPrepId(id);
        List<PurchaseStockPrepItemDO> pendingItems = items.stream()
                .filter(item -> nvl(item.getPrepQty()) - nvl(item.getReceivedQty()) > 0)
                .collect(Collectors.toList());
        if (pendingItems.isEmpty()) {
            throw exception(STOCK_PREP_NOTHING_TO_INSTOCK);
        }

        int rows = prepMapper.updateStatusIfMatch(id, STATUS_PREPARING, STATUS_INSTOCK);
        if (rows == 0) {
            throw exception(STOCK_PREP_STATUS_CHANGED, statusLabel(latestStatus(id)));
        }

        Long warehouseId = prep.getWarehouseId();
        if (warehouseId == null) {
            throw exception(STOCK_PREP_WAREHOUSE_REQUIRED);
        }
        Collection<Long> productIds = items.stream().map(PurchaseStockPrepItemDO::getProductId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, ProductDO> products = productIds.isEmpty() ? Map.of()
                : productMapper.selectByIds(productIds).stream()
                        .collect(Collectors.toMap(ProductDO::getId, Function.identity(), (a, b) -> a));

        int appliedRows = 0;
        for (PurchaseStockPrepItemDO item : pendingItems) {
            ProductDO product = products.get(item.getProductId());
            if (product == null) {
                throw exception(STOCK_PREP_PRODUCT_INVALID, String.valueOf(item.getProductId()));
            }
            // 批次必填校验放在入库这一刻而不是建单时：产品可能在备货期间被打开了批次管理
            stockBatchService.validateBatchNo(product, item.getBatchNo());

            int pending = nvl(item.getPrepQty()) - nvl(item.getReceivedQty());
            BigDecimal costPrice = resolveCostPrice(item.getCostPrice(), product);

            StockChangeReqVO changeReq = new StockChangeReqVO();
            changeReq.setWarehouseId(warehouseId);
            changeReq.setProductId(item.getProductId());
            changeReq.setBatchNo(item.getBatchNo());
            changeReq.setQuantity(pending);
            // 入库必须传成本价，传空/0 会把在库的加权成本摊薄（10 件 @100 再入 10 件 @0 → 成本变 50）
            changeReq.setCostPrice(costPrice);
            changeReq.setBizNo(prep.getPrepNo());
            // 备货不属于采购/项目/调拨/盘点，落「其他」：归到采购会让采购入库统计里凭空多一批货
            changeReq.setSourceType(StockService.SOURCE_TYPE_OTHER);
            changeReq.setRemark("备货入库 " + prep.getPrepNo());
            stockService.stockIn(changeReq);

            if (item.getBatchNo() != null && !item.getBatchNo().isBlank()) {
                stockBatchService.recordInbound(warehouseId, item.getProductId(), item.getBatchNo(), pending,
                        costPrice, null, prep.getPrepNo());
            }

            PurchaseStockPrepItemDO updateObj = new PurchaseStockPrepItemDO();
            updateObj.setId(item.getId());
            updateObj.setReceivedQty(nvl(item.getReceivedQty()) + pending);
            itemMapper.updateById(updateObj);
            appliedRows++;
        }

        PurchaseStockPrepDO updateObj = new PurchaseStockPrepDO();
        updateObj.setId(id);
        updateObj.setInstockTime(LocalDateTime.now());
        prepMapper.updateById(updateObj);

        log.info("[instockPrep][备货单 {} 入库完成，{} 行已入账]", prep.getPrepNo(), appliedRows);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelPrep(Long id, String reason) {
        PurchaseStockPrepDO prep = validatePrep(id);
        // 已入库不允许作废：货已进仓、流水已写，作废只会留下无法解释的库存增加
        ensureStatus(prep, CANCELLABLE_STATUS, "作废");

        int rows = prepMapper.updateStatusIfMatch(id, prep.getStatus(), STATUS_CANCELLED);
        if (rows == 0) {
            throw exception(STOCK_PREP_STATUS_CHANGED, statusLabel(latestStatus(id)));
        }
        if (reason != null && !reason.isBlank()) {
            PurchaseStockPrepDO updateObj = new PurchaseStockPrepDO();
            updateObj.setId(id);
            updateObj.setRemark(clip(reason, 512));
            prepMapper.updateById(updateObj);
        }
    }

    // ==================== 读 ====================

    @Override
    public PurchaseStockPrepRespVO getPrep(Long id) {
        return queryHelper.getPrep(validatePrep(id));
    }

    @Override
    public PageResult<PurchaseStockPrepRespVO> getPrepPage(PurchaseStockPrepPageReqVO reqVO) {
        // 数据范围收束：备货单关联仓库，仓库本身也是按部门隔离的，这里必须同口径
        reqVO.setDeptId(DeptScopeUtils.resolveScopeDeptId(reqVO.getDeptId()));
        return queryHelper.getPage(reqVO);
    }

    // ==================== 私有方法 ====================

    private PurchaseStockPrepDO validatePrep(Long id) {
        PurchaseStockPrepDO prep = id == null ? null : prepMapper.selectById(id);
        if (prep == null) {
            throw exception(STOCK_PREP_NOT_EXISTS);
        }
        assertPrepDept(prep.getDeptId());
        return prep;
    }

    /** 备货单详情 / 修改 / 入库共用的门店归属校验，越权转备货单业务错误码 */
    private static void assertPrepDept(Long deptId) {
        if (SecurityFrameworkUtils.getLoginUserId() == null) {
            return;
        }
        try {
            DeptScopeUtils.assertSameDept(deptId);
        } catch (IllegalArgumentException e) {
            throw exception(STOCK_PREP_DEPT_NO_PERMISSION);
        }
    }

    /** 逐行校验并组装明细；批次号在这里就校验一次（fail fast）：等到入库才发现要批次，货已经备了 */
    private List<PurchaseStockPrepItemDO> buildItems(List<PurchaseStockPrepSaveReqVO.Item> items) {
        if (items == null || items.isEmpty()) {
            throw exception(STOCK_PREP_ITEM_EMPTY);
        }
        Set<Long> productIds = items.stream().map(PurchaseStockPrepSaveReqVO.Item::getProductId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, ProductDO> productMap = productIds.isEmpty() ? Map.of()
                : productMapper.selectByIds(productIds).stream()
                        .collect(Collectors.toMap(ProductDO::getId, Function.identity(), (a, b) -> a));

        List<PurchaseStockPrepItemDO> result = new ArrayList<>(items.size());
        for (PurchaseStockPrepSaveReqVO.Item item : items) {
            ProductDO product = item.getProductId() == null ? null : productMap.get(item.getProductId());
            if (product == null || !Integer.valueOf(0).equals(product.getStatus())) {
                throw exception(STOCK_PREP_PRODUCT_INVALID,
                        item.getProductId() == null ? "空" : String.valueOf(item.getProductId()));
            }
            int prepQty = item.getPrepQty() == null ? 1 : item.getPrepQty();
            if (prepQty < 1) {
                throw exception(STOCK_PREP_QTY_INVALID);
            }
            stockBatchService.validateBatchNo(product, item.getBatchNo());
            if (item.getCostPrice() != null && item.getCostPrice().signum() < 0) {
                throw exception(STOCK_PREP_COST_NEGATIVE);
            }

            PurchaseStockPrepItemDO row = new PurchaseStockPrepItemDO();
            row.setProductId(product.getId());
            row.setPrepQty(prepQty);
            row.setReceivedQty(0);
            row.setBatchNo(item.getBatchNo() == null || item.getBatchNo().isBlank()
                    ? null : item.getBatchNo().trim());
            row.setCostPrice(item.getCostPrice() == null ? null : item.getCostPrice().setScale(2, RoundingMode.HALF_UP));
            row.setRemark(clip(item.getRemark(), REMARK_MAX_LENGTH));
            result.add(row);
        }
        return result;
    }

    /** 单号：BH + yyyyMMdd + 4 位当日序号 */
    private String nextPrepNo() {
        String prefix = PREP_NO_PREFIX + LocalDate.now().format(DATE_FMT);
        PurchaseStockPrepDO last = prepMapper.selectLastByPrepNoPrefix(prefix);
        int seq = 1;
        if (last != null && last.getPrepNo() != null && last.getPrepNo().length() > prefix.length()) {
            try {
                seq = Integer.parseInt(last.getPrepNo().substring(prefix.length())) + 1;
            } catch (NumberFormatException e) {
                log.warn("[nextPrepNo][单号后缀非数字，重置序号] prepNo={}", last.getPrepNo());
            }
        }
        if (seq > 9999) {
            log.error("[nextPrepNo][当日备货单号已用尽] prefix={}", prefix);
            throw exception(STOCK_PREP_NO_CONFLICT);
        }
        return prefix + String.format("%04d", seq);
    }

    /** 成本价：明细优先，没填取产品当前成本价（不能落 0，否则加权成本被摊薄） */
    private BigDecimal resolveCostPrice(BigDecimal itemCost, ProductDO product) {
        if (itemCost != null) {
            return itemCost;
        }
        return product.getCostPrice() == null ? ZERO : product.getCostPrice().setScale(2, RoundingMode.HALF_UP);
    }

    private void ensureStatus(PurchaseStockPrepDO prep, Set<Integer> allowed, String action) {
        Integer status = prep.getStatus();
        if (status == null || !allowed.contains(status)) {
            throw exception(STOCK_PREP_STATUS_FORBIDDEN, statusLabel(status), action);
        }
    }

    private Integer latestStatus(Long id) {
        PurchaseStockPrepDO latest = prepMapper.selectById(id);
        return latest == null ? null : latest.getStatus();
    }


    static String statusLabel(Integer status) {
        return status == null ? "未知" : STATUS_LABELS.getOrDefault(status, "未知(" + status + ")");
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
