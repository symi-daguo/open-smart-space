/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockCapitalRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockChangeReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseOrderDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseOrderItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockBalanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockBatchDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockFlowDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseOrderItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseOrderMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockBalanceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockBatchMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockFlowMapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.purchase.PurchaseErrorCode.*;
import static cn.iocoder.yudao.module.saas.stock.StockErrorCode.*;

/**
 * 库存 Service 实现
 *
 * 全板块只有一条写库存的路径：{@link #changeStock}。
 * 入库、出库、调拨（两次）、领料全部走它，好处是「校验 + 原子加减 + 算前后数量 + 写流水」
 * 这四件事只有一份实现，不可能出现「出库忘了校验」或者「调拨只记了一条流水」。
 *
 * 采购入库不另开路径：{@code PurchaseOrderServiceImpl} 在采购单「已审核 → 已入库」时
 * 逐行调用 {@link #stockIn}，带 sourceType=采购 与采购单号，于是采购与库存只有一份账。
 */
@Service
@Validated
@Slf4j
public class StockServiceImpl implements StockService {

    private static final DateTimeFormatter BIZ_NO_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");
    /** remark 列 varchar(255)，留点余量避免超长报错 */
    private static final int REMARK_MAX_LENGTH = 200;
    /** biz_no 列 varchar(64) */
    private static final int BIZ_NO_MAX_LENGTH = 64;

    /** 采购单状态：3 已审核（待入库）——与 PurchaseOrderServiceImpl 常量保持一致，这里不注入采购 Service 以免循环依赖 */
    private static final int PURCHASE_STATUS_APPROVED = 3;
    /** 采购单状态：4 已入库 */
    private static final int PURCHASE_STATUS_INSTOCK = 4;

    @Resource
    private StockBalanceMapper stockBalanceMapper;
    /**
     * 只依赖 Mapper，不依赖 {@code StockBatchService}：
     * 那个 Service 的出库入口本身要调 {@link #stockOut}，互相注入会成环。
     */
    @Resource
    private StockBatchMapper stockBatchMapper;
    @Resource
    private StockFlowMapper stockFlowMapper;
    @Resource
    private WarehouseService warehouseService;
    @Resource
    private ProductMapper productMapper;
    /** 手工入库回写采购单：直接用 Mapper，不注入 PurchaseOrderServiceImpl，避免采购↔库存循环依赖 */
    @Resource
    private PurchaseOrderMapper purchaseOrderMapper;
    @Resource
    private PurchaseOrderItemMapper purchaseOrderItemMapper;

    // ==================== 查询 ====================

    @Override
    public PageResult<StockBalanceDO> getBalancePage(StockPageReqVO reqVO) {
        return stockBalanceMapper.selectPage(reqVO);
    }

    @Override
    public PageResult<StockFlowDO> getFlowPage(StockPageReqVO reqVO) {
        return stockFlowMapper.selectPage(reqVO);
    }

    @Override
    public List<StockBalanceDO> getWarningList() {
        return stockBalanceMapper.selectWarningList();
    }

    /**
     * 库存资金占用
     *
     * 用 Java 汇总而不是写 GROUP BY 原生 SQL：单租户库存行数在千级以内，
     * 一次全量查询 + 内存分组足够快，却省掉了原生 SQL 里手写 tenant_id / deleted 的漏写风险。
     * 只算 quantity > 0 的行：0 库存的行不占钱，列出来只会把百分比摊薄。
     */
    @Override
    public List<StockCapitalRespVO> getCapitalOccupation() {
        List<StockBalanceDO> rows = stockBalanceMapper.selectListAll();
        Map<Long, StockCapitalRespVO> byProduct = new LinkedHashMap<>();
        BigDecimal total = BigDecimal.ZERO;
        for (StockBalanceDO row : rows) {
            int qty = nvl(row.getQuantity());
            if (qty <= 0) {
                continue;
            }
            BigDecimal cost = row.getCostPrice() == null ? BigDecimal.ZERO : row.getCostPrice();
            BigDecimal amount = cost.multiply(BigDecimal.valueOf(qty));
            StockCapitalRespVO vo = byProduct.computeIfAbsent(row.getProductId(), productId -> {
                StockCapitalRespVO created = new StockCapitalRespVO();
                created.setProductId(productId);
                created.setQuantity(0);
                created.setAmount(BigDecimal.ZERO);
                created.setPercent(BigDecimal.ZERO);
                return created;
            });
            vo.setQuantity(vo.getQuantity() + qty);
            vo.setAmount(vo.getAmount().add(amount));
            total = total.add(amount);
        }
        List<StockCapitalRespVO> result = new ArrayList<>(byProduct.values());
        for (StockCapitalRespVO vo : result) {
            if (total.signum() == 0) {
                vo.setPercent(BigDecimal.ZERO);
            } else {
                vo.setPercent(vo.getAmount().multiply(BigDecimal.valueOf(100))
                        .divide(total, 1, RoundingMode.HALF_UP));
            }
        }
        result.sort((a, b) -> b.getAmount().compareTo(a.getAmount()));
        return result;
    }

    // ==================== 账实核对 ====================

    @Override
    public List<StockBalanceDO> getBalanceListAll() {
        return stockBalanceMapper.selectListAll();
    }

    @Override
    public Map<String, Integer> getFlowQtyByBalanceKey(Collection<Long> productIds) {
        List<StockFlowMapper.FlowQtySum> sums = stockFlowMapper.selectQtyByBalanceKey(productIds);
        Map<String, Integer> result = new LinkedHashMap<>(sums.size());
        for (StockFlowMapper.FlowQtySum sum : sums) {
            result.put(StockService.balanceKey(sum.getWarehouseId(), sum.getProductId(), sum.getBatchNo()),
                    nvl(sum.getQuantity()));
        }
        return result;
    }

    // ==================== 四类单据 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void stockIn(StockChangeReqVO reqVO) {
        warehouseService.validateWarehouseExists(reqVO.getWarehouseId());
        // 产品有效性必须在这里拦：出库时库存行不存在就报「库存不足」，问题指向很清楚；
        // 入库时行不存在会自动建行，一个已停用/已删除的产品会凭空建出一行库存，
        // 而且采购侧下单时校验过、到货时产品可能已经下架 —— 那时已经没人记得要拦了。
        validateProductReceivable(reqVO.getProductId());
        if (reqVO.getCostPrice() != null && reqVO.getCostPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw exception(STOCK_COST_PRICE_NEGATIVE);
        }
        // 手工入库挂采购单：同一事务内回写明细已收、表头汇总与状态；不带 purchaseOrderId 时行为与原来完全一致
        String purchaseOrderNo = null;
        if (reqVO.getPurchaseOrderId() != null) {
            purchaseOrderNo = applyPurchaseOrderReceipt(reqVO);
        }
        String remark = purchaseOrderNo == null ? reqVO.getRemark()
                : buildRemark(reqVO.getRemark(), "采购入库 " + purchaseOrderNo);
        changeStock(reqVO.getWarehouseId(), reqVO.getProductId(), reqVO.getBatchNo(),
                reqVO.getQuantity(), reqVO.getCostPrice(), reqVO.getSourceType(),
                BIZ_TYPE_IN, resolveBizNo(reqVO, BIZ_TYPE_IN), remark);
    }

    /**
     * 手工入库回写采购单（与本次入库在同一个事务里，任何异常整体回滚）
     *
     * 校验与回写规则：
     *  1. 采购单必须存在（租户拦截器保证本租户）；仅允许 status=3 已审核/待入库，4 已入库 / 5 取消等一律报错；
     *  2. 按 productId 匹配明细中 received_qty &lt; quantity 的行，校验待收总量 &gt;= 本次入库数量，
     *     防止超订/超收；按明细顺序跨行分摊写入 received_qty；
     *  3. 明细更新后 SUM(received_qty) 回写表头 pur_order.received_qty；表头 warehouse_id 为空时
     *     补本次入库仓；全部收满则条件流转 3→4（条件更新失败抛状态变更异常），未收满保持 3（部分收货）；
     *  4. 不改采购单价格；批次台账、流水仍走库存自身逻辑。
     *
     * @return 采购单号，用于流水备注；purchaseOrderId 为空时不会调用本方法
     */
    private String applyPurchaseOrderReceipt(StockChangeReqVO reqVO) {
        Long orderId = reqVO.getPurchaseOrderId();
        PurchaseOrderDO order = purchaseOrderMapper.selectById(orderId);
        if (order == null) {
            throw exception(ORDER_NOT_EXISTS);
        }
        if (!Objects.equals(order.getStatus(), PURCHASE_STATUS_APPROVED)) {
            throw exception(ORDER_INSTOCK_FORBIDDEN, purchaseOrderStatusLabel(order.getStatus()));
        }
        List<PurchaseOrderItemDO> items = purchaseOrderItemMapper.selectListByOrderId(orderId);
        if (items.isEmpty()) {
            throw exception(ORDER_ITEM_EMPTY);
        }
        Long productId = reqVO.getProductId();
        List<PurchaseOrderItemDO> matched = items.stream()
                .filter(it -> Objects.equals(it.getProductId(), productId))
                .filter(it -> nvl(it.getReceivedQty()) < nvl(it.getQuantity()))
                .collect(Collectors.toList());
        if (matched.isEmpty()) {
            throw exception(ORDER_RECEIPT_PRODUCT_NOT_MATCH, order.getOrderNo(), productId);
        }
        int pendingTotal = matched.stream()
                .mapToInt(it -> nvl(it.getQuantity()) - nvl(it.getReceivedQty())).sum();
        int quantity = nvl(reqVO.getQuantity());
        if (pendingTotal < quantity) {
            throw exception(ORDER_RECEIPT_QTY_EXCEED, productId, pendingTotal, quantity);
        }
        int remaining = quantity;
        for (PurchaseOrderItemDO item : matched) {
            if (remaining <= 0) {
                break;
            }
            int received = nvl(item.getReceivedQty());
            int pending = nvl(item.getQuantity()) - received;
            int take = Math.min(pending, remaining);
            PurchaseOrderItemDO updateObj = new PurchaseOrderItemDO();
            updateObj.setId(item.getId());
            updateObj.setReceivedQty(received + take);
            purchaseOrderItemMapper.updateById(updateObj);
            item.setReceivedQty(received + take);
            remaining -= take;
        }

        // 表头汇总：received_qty = sum(明细 received_qty)，与明细逐行对齐；仓库缺失时补本次入库仓
        int totalReceived = items.stream().mapToInt(it -> nvl(it.getReceivedQty())).sum();
        purchaseOrderMapper.updateReceiptSummary(orderId, totalReceived,
                order.getWarehouseId() == null ? reqVO.getWarehouseId() : null);

        // 全部收满才条件流转 3→4；条件更新影响 0 行说明并发下状态已被别人改掉，抛状态变更异常
        boolean allFull = items.stream()
                .allMatch(it -> nvl(it.getReceivedQty()) >= nvl(it.getQuantity()));
        if (allFull) {
            int rows = purchaseOrderMapper.updateStatusIfMatch(orderId, PURCHASE_STATUS_APPROVED, PURCHASE_STATUS_INSTOCK);
            if (rows == 0) {
                PurchaseOrderDO latest = purchaseOrderMapper.selectById(orderId);
                throw exception(ORDER_STATUS_CHANGED, purchaseOrderStatusLabel(latest == null ? null : latest.getStatus()));
            }
        }
        return order.getOrderNo();
    }

    private static String purchaseOrderStatusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return switch (status) {
            case 1 -> "草稿";
            case 2 -> "待审核";
            case 3 -> "已审核";
            case 4 -> "已入库";
            case 5 -> "已取消";
            default -> "未知(" + status + ")";
        };
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void stockOut(StockChangeReqVO reqVO) {
        warehouseService.validateWarehouseExists(reqVO.getWarehouseId());
        changeStock(reqVO.getWarehouseId(), reqVO.getProductId(), reqVO.getBatchNo(),
                -reqVO.getQuantity(), null, reqVO.getSourceType(),
                BIZ_TYPE_OUT, resolveBizNo(reqVO, BIZ_TYPE_OUT), reqVO.getRemark());
    }

    /**
     * 调拨：一个动作两条流水
     *
     * 先出后入：出库这一步天然做了「库存够不够」的校验，
     * 不够就直接抛异常回滚，不会出现「入库仓加了货、出库仓没减」的半截数据。
     * 入库成本沿用出库仓的加权成本，否则调拨一次毛利就被凭空改变。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void stockTransfer(StockChangeReqVO reqVO) {
        if (reqVO.getToWarehouseId() == null) {
            throw exception(STOCK_TRANSFER_TARGET_REQUIRED);
        }
        if (reqVO.getToWarehouseId().equals(reqVO.getWarehouseId())) {
            throw exception(STOCK_TRANSFER_SAME_WAREHOUSE);
        }
        warehouseService.validateWarehouseExists(reqVO.getWarehouseId());
        warehouseService.validateWarehouseExists(reqVO.getToWarehouseId());

        BigDecimal costPrice = currentCostPrice(reqVO.getWarehouseId(), reqVO.getProductId(), reqVO.getBatchNo());
        String bizNo = resolveBizNo(reqVO, BIZ_TYPE_TRANSFER);
        String remark = reqVO.getRemark();

        changeStock(reqVO.getWarehouseId(), reqVO.getProductId(), reqVO.getBatchNo(),
                -reqVO.getQuantity(), costPrice, SOURCE_TYPE_TRANSFER, BIZ_TYPE_TRANSFER, bizNo,
                buildRemark(remark, "调拨出库 → 仓库 " + reqVO.getToWarehouseId()));
        changeStock(reqVO.getToWarehouseId(), reqVO.getProductId(), reqVO.getBatchNo(),
                reqVO.getQuantity(), costPrice, SOURCE_TYPE_TRANSFER, BIZ_TYPE_TRANSFER, bizNo,
                buildRemark(remark, "调拨入库 ← 仓库 " + reqVO.getWarehouseId()));
    }

    /**
     * 领料：减库存，记到项目
     *
     * stock_flow 没有 project_id 列（表结构已定，不改），
     * 所以项目归属写在 biz_no 上：PRJ-{projectId}，流水列表能直接看出是哪個项目领的。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void stockPickout(StockChangeReqVO reqVO) {
        if (reqVO.getProjectId() == null) {
            throw exception(STOCK_PROJECT_REQUIRED);
        }
        warehouseService.validateWarehouseExists(reqVO.getWarehouseId());
        String bizNo = reqVO.getBizNo() != null && !reqVO.getBizNo().isBlank()
                ? reqVO.getBizNo().trim()
                : "PRJ-" + reqVO.getProjectId();
        changeStock(reqVO.getWarehouseId(), reqVO.getProductId(), reqVO.getBatchNo(),
                -reqVO.getQuantity(), null, SOURCE_TYPE_PROJECT, BIZ_TYPE_PICKOUT,
                clip(bizNo, BIZ_NO_MAX_LENGTH), buildRemark(reqVO.getRemark(), "项目领料"));
    }

    // ==================== 唯一的库存变更入口 ====================

    /**
     * 库存变更
     *
     * @param delta      正数入库、负数出库
     * @param costPrice  入库单价；出库传 null（用库里当前的加权成本记流水）
     * @param sourceType 来源单据类型，见 SOURCE_TYPE_*，null 表示手工录入
     */
    private void changeStock(Long warehouseId, Long productId, String batchNo, int delta,
                             BigDecimal costPrice, Integer sourceType,
                             String bizType, String bizNo, String remark) {
        if (delta == 0) {
            throw exception(STOCK_QUANTITY_INVALID);
        }
        StockBalanceDO balance = stockBalanceMapper.selectByUnique(warehouseId, productId, batchNo);
        if (balance == null) {
            // 出库时行不存在，等价于可用量 0；入库时顺手建行（数量 0，靠下面的原子加法补上）
            if (delta < 0) {
                throw exception(STOCK_NOT_ENOUGH, productId, 0, -delta);
            }
            balance = createBalance(warehouseId, productId, batchNo, costPrice);
        }
        // 预校验只为给出「可用量 xx，需要 yy」这种能指导操作人的报错
        if (delta < 0 && available(balance) < -delta) {
            throw exception(STOCK_NOT_ENOUGH, productId, Math.max(available(balance), 0), -delta);
        }

        // 数量和加权成本在同一条 SQL 里改完：成本如果留在 Java 里算再覆盖，
        // 两笔并发入库会各自基于过期快照算出成本，后者覆盖前者，成本被永久压低
        // 出库时传 0 而不是 null：PG 对「无类型的 NULL 参数」会报 could not determine data type，
        // CASE 的第一个分支就短路了，传 0 不会被真正用上
        BigDecimal deltaCost = delta > 0 && costPrice != null ? costPrice : BigDecimal.ZERO;
        int rows = stockBalanceMapper.updateQuantityAtomic(balance.getId(), delta, deltaCost);
        if (rows == 0) {
            // 影响 0 行只有两种可能：库存真的不够（被别人抢先出库），或者行被删了
            StockBalanceDO latest = stockBalanceMapper.selectById(balance.getId());
            if (delta < 0) {
                int available = latest == null ? 0 : Math.max(available(latest), 0);
                throw exception(STOCK_NOT_ENOUGH, productId, available, -delta);
            }
            throw exception(STOCK_CHANGE_CONFLICT);
        }

        // 更新成功后回读一次，用「结果 - 变化量」反推 before，
        // 保证流水里的 before_qty / after_qty 与库里完全一致（不受并发中间态影响）
        StockBalanceDO after = stockBalanceMapper.selectById(balance.getId());
        if (after == null) {
            throw exception(STOCK_CHANGE_CONFLICT);
        }
        int afterQty = nvl(after.getQuantity());
        int beforeQty = afterQty - delta;

        // 带批次的出库要同时记账到批次台账，否则 balance 少了、batch 没少，
        // 「批次合计 vs 库存合计」的校验每天都会报差异，而且原因指向「入库事务失败」——
        // 方向正好是反的，FEFO 还会按没扣过的批次继续建议出库。
        if (delta < 0) {
            syncBatchOutbound(balance.getWarehouseId(), balance.getProductId(), balance.getBatchNo(), -delta);
        }

        insertFlow(after, delta, beforeQty, afterQty, costPrice, sourceType, bizType, bizNo, remark);
    }

    /**
     * 出库时同步扣减批次台账
     *
     * 与余额扣减放在同一个事务里：任何一侧失败整笔回滚，不会出现「批次扣了库存没扣」。
     * 用 Mapper 的原子加减（而不是读出来改再写回），避免两个并发出库各自基于过期快照覆盖。
     *
     * 台账里没有这条批次时**只留痕、不拦**：出库的硬闸门是库存余额，
     * 台账缺行说明入库时没登记（手工入库、历史数据），拦住会让这些货再也出不了库。
     * 差异由批次一致性校验暴露，那里也会把「也可能是出库没记批次台账」写进原因里。
     */
    private void syncBatchOutbound(Long warehouseId, Long productId, String batchNo, int quantity) {
        if (productId == null || batchNo == null || batchNo.isBlank() || quantity <= 0) {
            return;
        }
        StockBatchDO batch = stockBatchMapper
                .selectByWarehouseProductAndBatch(warehouseId, productId, batchNo.trim());
        if (batch == null) {
            log.warn("[syncBatchOutbound][批次台账无此行，本次出库未记批次账] warehouseId={}, productId={}, batchNo={}, qty={}",
                    warehouseId, productId, batchNo, quantity);
            return;
        }
        if (stockBatchMapper.updateQuantityAtomic(batch.getId(), -quantity) == 0) {
            // 台账余量不足（通常是历史数据或手工改过余额）：不能把台账扣成负数，只留痕
            log.warn("[syncBatchOutbound][批次台账余量不足，未扣减] batchId={}, batchNo={}, ledger={}, out={}",
                    batch.getId(), batchNo, nvl(batch.getQuantity()), quantity);
        }
    }

    /**
     * 建余额行：并发下同一「仓库 + 产品 + 批次」只留一行
     *
     * 不能用 try { insert } catch (DuplicateKeyException) —— PG 里语句报错后整个事务就中止了，
     * catch 里的回查自己会抛 "current transaction is aborted"，等于没兜住。
     * 改成 INSERT ... ON CONFLICT DO NOTHING + **无条件回查**：
     * 插进去了就回查到自己的行，被别人抢先了也回查到对方那一行，两种情况走同一段代码。
     */
    private StockBalanceDO createBalance(Long warehouseId, Long productId, String batchNo, BigDecimal costPrice) {
        StockBalanceDO balance = new StockBalanceDO();
        // 显式生成雪花 id：走自定义 INSERT，拿不到 MP 的自动填充
        balance.setId(IdWorker.getId());
        balance.setWarehouseId(warehouseId);
        balance.setProductId(productId);
        balance.setBatchNo(batchNo == null || batchNo.isBlank() ? null : batchNo.trim());
        balance.setQuantity(0);
        balance.setLockedQty(0);
        balance.setCostPrice(costPrice == null ? BigDecimal.ZERO : costPrice);
        balance.setAlarmQty(0);
        balance.setPrepareQty(0);

        stockBalanceMapper.insertIgnoreConflict(balance);

        StockBalanceDO exists = stockBalanceMapper.selectByUnique(warehouseId, productId, balance.getBatchNo());
        if (exists == null) {
            // ON CONFLICT 之后还查不到，说明不是并发冲突而是真出问题了（比如租户上下文丢了）
            throw exception(STOCK_CHANGE_CONFLICT);
        }
        return exists;
    }

    private void insertFlow(StockBalanceDO balance, int delta, int beforeQty, int afterQty,
                            BigDecimal costPrice, Integer sourceType,
                            String bizType, String bizNo, String remark) {
        StockFlowDO flow = new StockFlowDO();
        flow.setWarehouseId(balance.getWarehouseId());
        flow.setProductId(balance.getProductId());
        // 批次跟着余额行走：余额行按「仓库 + 产品 + 批次」唯一，流水不记批次就没法回溯是哪一批动的
        flow.setBatchNo(balance.getBatchNo());
        flow.setBizType(bizType);
        flow.setBizNo(clip(bizNo, BIZ_NO_MAX_LENGTH));
        flow.setSourceType(sourceType);
        flow.setDirection(delta > 0 ? DIRECTION_IN : DIRECTION_OUT);
        flow.setQuantity(Math.abs(delta));
        flow.setBeforeQty(beforeQty);
        flow.setAfterQty(afterQty);
        // 入库记进货价，出库记当时的加权成本（成本价核算的依据）
        flow.setCostPrice(delta > 0 && costPrice != null ? costPrice : balance.getCostPrice());
        flow.setRemark(clip(remark, REMARK_MAX_LENGTH));
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        flow.setCreator(userId != null ? userId.toString() : "system");
        flow.setCreateTime(LocalDateTime.now());
        stockFlowMapper.insert(flow);
    }

    // ==================== 盘点差异落账 ====================

    /**
     * 盘点差异调整
     *
     * 只是 {@link #changeStock} 的一层薄封装，**不是**第二条写库存的路径：
     * 逐行调用它，余额、成本、流水、前后数量仍然全部由 changeStock 一处产出。
     *
     * 两个必须在这里处理、不能丢给调用方的细节：
     *
     * 1) 盘盈必须带成本价。
     *    changeStock 的加权公式里，正数 delta 且 deltaCost = 0 时，
     *    成本会被摊薄：账面 10 件 @100，盘盈 10 件传 0 → 新成本 (10*100+10*0)/20 = 50。
     *    所以盘盈必须带上成本：**优先用盘点单上的快照成本**（录入实盘数那一刻的余额成本，
     *    也是差异金额 diff_amount 用的那个价），快照为 0 时才退回到当前加权成本。
     *    以前是「当前优先、快照兜底」，结果同一张单的差异金额按建单成本算、
     *    入库成本却按落账时的当前成本算，月结时两个数对不上，且没人能解释差在哪。
     *
     * 2) 盘亏沿用出库语义（costPrice 传 null，流水按当前加权成本记账），
     *    与「领料/出库」口径一致，成本表不会因为盘亏出现两套数字。
     *
     * bizType 用 IN / OUT（而不是新造一个 TAKE）：盘点差异本质就是一次方向明确的
     * 入或出，这样「单据类型=入库」能筛出盘盈、库存流水页不必为盘点写特例；
     * 要单独筛盘点流水，用 sourceType = SOURCE_TYPE_STOCKTAKE(4)。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void stockTakeAdjust(Long warehouseId, Long productId, String batchNo, int diffQty,
                                BigDecimal fallbackCostPrice, String takeNo, String remark) {
        if (diffQty == 0) {
            return;
        }
        BigDecimal costPrice = null;
        if (diffQty > 0) {
            // 快照优先：差异金额就是按这个价算的，两处必须同一个价
            costPrice = fallbackCostPrice != null && fallbackCostPrice.signum() > 0
                    ? fallbackCostPrice
                    : currentCostPrice(warehouseId, productId, batchNo);
        }
        changeStock(warehouseId, productId, batchNo, diffQty, costPrice, SOURCE_TYPE_STOCKTAKE,
                diffQty > 0 ? BIZ_TYPE_IN : BIZ_TYPE_OUT, takeNo,
                buildRemark(remark, "盘点差异调整"));
    }

    // ==================== 预占 / 释放 ====================

    /**
     * 预占库存：待出库单据提交时锁货，避免同一批库存被多张单同时承诺出去。
     *
     * 不用「先查 available 再 update」：两个提交请求会各自读到同一份可用量、
     * 各自认为够，锁定量翻倍。判断和加法压在同一条 UPDATE 里，由数据库保证原子。
     * 没有余额行等价于可用量 0，直接按库存不足报错。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void lockStock(Long warehouseId, Long productId, String batchNo, int quantity) {
        if (quantity <= 0) {
            throw exception(STOCK_QUANTITY_INVALID);
        }
        warehouseService.validateWarehouseExists(warehouseId);
        String normalizedBatch = batchNo == null || batchNo.isBlank() ? null : batchNo.trim();
        if (stockBalanceMapper.lockQuantityAtomic(warehouseId, productId, normalizedBatch, quantity) > 0) {
            return;
        }
        StockBalanceDO balance = stockBalanceMapper.selectByUnique(warehouseId, productId, normalizedBatch);
        int availableQty = balance == null ? 0 : Math.max(available(balance), 0);
        throw exception(STOCK_NOT_ENOUGH, productId, availableQty, quantity);
    }

    /**
     * 释放预占：出库成功、单据作废时调用。
     *
     * 余额行不存在时只留痕不报错 —— 取消一张历史单据不该因为库存在别处被删而失败；
     * GREATEST 兜底保证 locked_qty 不会被减成负数。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unlockStock(Long warehouseId, Long productId, String batchNo, int quantity) {
        if (quantity <= 0) {
            return;
        }
        String normalizedBatch = batchNo == null || batchNo.isBlank() ? null : batchNo.trim();
        int rows = stockBalanceMapper.unlockQuantityAtomic(warehouseId, productId, normalizedBatch, quantity);
        if (rows == 0) {
            log.warn("[unlockStock][余额行不存在或已删除，忽略释放] warehouseId={}, productId={}, batchNo={}, qty={}",
                    warehouseId, productId, normalizedBatch, quantity);
        }
    }

    // ==================== 小工具 ====================

    private BigDecimal currentCostPrice(Long warehouseId, Long productId, String batchNo) {
        StockBalanceDO balance = stockBalanceMapper.selectByUnique(warehouseId, productId, batchNo);
        if (balance == null || balance.getCostPrice() == null) {
            return BigDecimal.ZERO;
        }
        return balance.getCostPrice();
    }

    /**
     * 入库前校验产品是否还能收
     *
     * 为什么只在入库校验：出库时库存行不存在会直接报「库存不足」，问题指向很清楚；
     * 入库时行不存在会顺手建行 —— 一个已停用/已删除的产品会凭空建出一行库存，
     * 而且采购侧下单时校验过、货到那天产品可能已经下架，那时已经没人记得要拦了。
     *
     * 不做「跳过该行继续入库」：跳过 = 货少了但单据显示已入库，比报错严重得多。
     */
    private void validateProductReceivable(Long productId) {
        ProductDO product = productId == null ? null : productMapper.selectById(productId);
        if (product == null) {
            throw exception(STOCK_PRODUCT_NOT_EXISTS, productId == null ? "空" : String.valueOf(productId));
        }
        if (!Integer.valueOf(0).equals(product.getStatus())) {
            throw exception(STOCK_PRODUCT_DISABLED, product.getName());
        }
    }

    private int available(StockBalanceDO balance) {
        return nvl(balance.getQuantity()) - nvl(balance.getLockedQty());
    }

    private static int nvl(Integer value) {
        return value == null ? 0 : value;
    }

    private String resolveBizNo(StockChangeReqVO reqVO, String prefix) {
        if (reqVO.getBizNo() != null && !reqVO.getBizNo().isBlank()) {
            return reqVO.getBizNo().trim();
        }
        // 单行单据没有外部单号，用「前缀 + 毫秒时间戳」生成一个可读单号
        return prefix + "-" + BIZ_NO_FORMATTER.format(LocalDateTime.now());
    }

    private static String buildRemark(String remark, String fallback) {
        return remark != null && !remark.isBlank() ? remark.trim() : fallback;
    }

    private static String clip(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }

}
