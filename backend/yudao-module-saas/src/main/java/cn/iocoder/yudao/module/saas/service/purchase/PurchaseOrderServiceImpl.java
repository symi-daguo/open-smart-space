/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import java.util.List;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseOrderPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseOrderRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseOrderSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockChangeReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseOrderDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseOrderItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.SupplierDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.WarehouseDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseOrderItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseOrderMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseContractMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.SupplierMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.WarehouseMapper;
import cn.iocoder.yudao.module.saas.service.stock.StockService;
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
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.purchase.PurchaseErrorCode.*;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;

/**
 * 采购单 Service 实现
 *
 * 这个类的核心不是 CRUD，而是三件事：
 *
 *  1. 状态机：草稿(1) → 待审核(2) → 已审核(3) → 已入库(4)，任意状态可取消(5)。
 *     非法流转一律拒绝，且错误信息要说清「当前是什么状态」，否则用户只会看到一句「操作失败」。
 *  2. 金额重算：总额 = sum(明细 quantity × price)，后端算完落库，不信前端传的值。
 *  3. 明细整体替换：改单时先物理删掉旧明细再整批插入，不做增量 diff ——
 *     diff 一旦漏掉某个分支，库里就会留下对不上账的孤儿行。
 *
 * 注意：这里只维护「已审核 → 已入库」这个状态，货物真正进仓由
 * {@link StockService#stockIn} 完成 —— 本类只负责「按明细逐行喊它入库 + 回写已收数量」，
 * 库存的加减、成本加权、流水落库全在库存模块，两个模块不会各记一份账。
 */
@Service
@Validated
@Slf4j
public class PurchaseOrderServiceImpl implements PurchaseOrderService {

    /** 1 草稿 2 待审核 3 已审核 4 已入库 5 已取消 */
    public static final int STATUS_DRAFT = 1;
    public static final int STATUS_PENDING = 2;
    public static final int STATUS_APPROVED = 3;
    public static final int STATUS_INSTOCK = 4;
    public static final int STATUS_CANCELLED = 5;

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final String ORDER_NO_PREFIX = "CG";
    /** 撞号重试次数：正常并发第一次就过，重试只兜「两个事务算到同一个序号」 */
    private static final int ORDER_NO_MAX_ATTEMPTS = 3;
    /** 4 位当日序号上限；超过就报错，绝不生成 5 位编号破坏格式 */
    private static final int ORDER_NO_MAX_SEQ = 9999;

    /** 状态流转白名单：key 当前状态，value 允许流转到的状态 */
    private static final Map<Integer, Set<Integer>> ALLOWED_TRANSITIONS = Map.of(
            STATUS_DRAFT, Set.of(STATUS_PENDING, STATUS_CANCELLED),
            STATUS_PENDING, Set.of(STATUS_APPROVED, STATUS_CANCELLED),
            STATUS_APPROVED, Set.of(STATUS_INSTOCK, STATUS_CANCELLED),
            STATUS_INSTOCK, Set.of(),
            STATUS_CANCELLED, Set.of());

    @Resource
    private PurchaseOrderMapper orderMapper;
    @Resource
    private PurchaseOrderItemMapper itemMapper;
    @Resource
    private SupplierMapper supplierMapper;
    @Resource
    private ProductMapper productMapper;
    @Resource
    private WarehouseMapper warehouseMapper;
    @Resource
    private StockService stockService;
    @Resource
    private PurchaseContractMapper contractMapper;
    @Resource
    private StockBatchService stockBatchService;
    @Resource
    private PlatformTransactionManager transactionManager;

    // ==================== 写 ====================

    /**
     * 新建采购单
     *
     * 刻意不加 @Transactional：取号重试必须发生在事务外面，
     * 否则第一次撞号会把外层事务标记成 rollback-only，后面几次重试也一定一起回滚。
     * 撞号的兜底是 uk_pur_order_no（租户内、未删除行唯一）+ 短事务重试。
     */
    @Override
    public Long createPurchaseOrder(PurchaseOrderSaveReqVO reqVO) {
        validateSupplier(reqVO.getSupplierId());
        CalcResult calc = calculate(reqVO.getItems());

        // VO 里的 items 在 DO 上没有同名字段，hutool 会自动忽略，不用手动排除
        PurchaseOrderDO order = BeanUtils.toBean(reqVO, PurchaseOrderDO.class);
        order.setId(null);
        // 新建一律落草稿，提交审核是独立的动作
        order.setStatus(STATUS_DRAFT);
        order.setTotalAmount(calc.totalAmount);

        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (int attempt = 1; ; attempt++) {
            try {
                return template.execute(status -> {
                    order.setOrderNo(generateOrderNo());
                    orderMapper.insert(order);
                    saveItems(order.getId(), calc.lines);
                    return order.getId();
                });
            } catch (DuplicateKeyException e) {
                if (attempt >= ORDER_NO_MAX_ATTEMPTS) {
                    log.error("[createPurchaseOrder][采购单号连续 {} 次冲突] orderNo={}", attempt, order.getOrderNo());
                    throw exception(ORDER_NO_CONFLICT);
                }
                log.warn("[createPurchaseOrder][采购单号冲突，重试第 {} 次] orderNo={}", attempt, order.getOrderNo());
                // 重试前必须清掉上一次的 id 与单号，否则第二次 insert 会带同一个 id 直接再撞一次
                order.setId(null);
                order.setOrderNo(null);
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePurchaseOrder(PurchaseOrderSaveReqVO reqVO) {
        PurchaseOrderDO exists = validateOrderExists(reqVO.getId());
        assertSameDept(exists.getDeptId());
        if (!isEditable(exists.getStatus())) {
            throw exception(ORDER_UPDATE_FORBIDDEN, statusLabel(exists.getStatus()));
        }
        validateSupplier(reqVO.getSupplierId());
        CalcResult calc = calculate(reqVO.getItems());

        PurchaseOrderDO updateObj = BeanUtils.toBean(reqVO, PurchaseOrderDO.class);
        // 单号与状态都不允许通过编辑接口改
        updateObj.setOrderNo(null);
        updateObj.setStatus(null);
        updateObj.setTotalAmount(calc.totalAmount);
        orderMapper.updateById(updateObj);

        // 明细整体替换：先删后插，不做增量 diff
        itemMapper.deleteByOrderId(reqVO.getId());
        saveItems(reqVO.getId(), calc.lines);
        // 金额变了，合同已用额度必须跟着重算：否则改小金额后额度仍然被旧值占着
        contractMapper.refreshUsedAmountByOrderId(reqVO.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePurchaseOrder(Long id) {
        PurchaseOrderDO exists = validateOrderExists(id);
        assertSameDept(exists.getDeptId());
        if (!isEditable(exists.getStatus())) {
            throw exception(ORDER_DELETE_FORBIDDEN, statusLabel(exists.getStatus()));
        }
        // 明细物理删除，表头逻辑删除（保留单号，避免单号被重复使用）
        itemMapper.deleteByOrderId(id);
        orderMapper.deleteById(id);
        // 删掉的单不再占合同额度；不重算的话 used_amount 会一直多算这一笔
        contractMapper.refreshUsedAmountByOrderId(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateOrderStatus(Long id, Integer status) {
        PurchaseOrderDO order = validateOrderExists(id);
        assertSameDept(order.getDeptId());
        Integer current = order.getStatus();
        if (status == null) {
            throw exception(ORDER_STATUS_INVALID, statusLabel(current), "空");
        }
        // 先按目标状态给出针对性的错误信息，再走白名单兜底
        switch (status) {
            case STATUS_PENDING:
                if (!Objects.equals(current, STATUS_DRAFT)) {
                    throw exception(ORDER_SUBMIT_FORBIDDEN, statusLabel(current));
                }
                break;
            case STATUS_APPROVED:
                if (!Objects.equals(current, STATUS_PENDING)) {
                    throw exception(ORDER_APPROVE_FORBIDDEN, statusLabel(current));
                }
                break;
            case STATUS_INSTOCK:
                if (!Objects.equals(current, STATUS_APPROVED)) {
                    throw exception(ORDER_INSTOCK_FORBIDDEN, statusLabel(current));
                }
                break;
            case STATUS_CANCELLED:
                if (Objects.equals(current, STATUS_INSTOCK)) {
                    throw exception(ORDER_CANCEL_FORBIDDEN, "已入库的采购单不能取消，货已进仓，请走退货流程");
                }
                if (Objects.equals(current, STATUS_CANCELLED)) {
                    throw exception(ORDER_CANCEL_FORBIDDEN, "采购单已经是取消状态，无需重复操作");
                }
                break;
            default:
                throw exception(ORDER_STATUS_INVALID, statusLabel(current), statusLabel(status));
        }
        Set<Integer> allowed = ALLOWED_TRANSITIONS.getOrDefault(current, Set.of());
        if (!allowed.contains(status)) {
            throw exception(ORDER_STATUS_INVALID, statusLabel(current), statusLabel(status));
        }

        // 所有状态流转一律用「条件更新」，不再 updateById 盲写。
        //
        // 为什么不靠上面那个 current 的 Java 判断：它是读到快照后的本地比对，
        // 两个请求同时进来都能读到同一个 current、都能通过，然后各自写。
        // 最要命的是「标记入库」和「取消」并发：
        //   A 抢到 3→4 正在写库存与流水，B 点取消。B 的盲 updateById 在行锁上等 A 提交，
        //   然后无条件写 status=5 —— 结果货已进仓、流水已写、received_qty 有值，
        //   单子却显示「已取消」，而且没有任何接口能退回。
        // 把判断塞进 UPDATE 的 WHERE 里，后到的那个条件不成立、影响 0 行，直接报「状态已变更」。
        int rows = orderMapper.updateStatusIfMatch(id, current, status);
        if (rows == 0) {
            // 重读一次，报错里给出用户真正能看到的状态，而不是线程栈里那个过期值
            PurchaseOrderDO latest = orderMapper.selectById(id);
            Integer latestStatus = latest == null ? null : latest.getStatus();
            if (Objects.equals(status, STATUS_INSTOCK)) {
                throw exception(ORDER_INSTOCK_FORBIDDEN, statusLabel(latestStatus));
            }
            throw exception(ORDER_STATUS_CHANGED, statusLabel(latestStatus));
        }

        // 占位成功之后才动库存：抢不到状态的那一方绝不会写流水、也不会回写 received_qty。
        // 入库抛异常时，这条占位 UPDATE 与库存写入在同一个事务里一起回滚，
        // 不会留下「状态已入库、货没进」的半截数据。
        if (Objects.equals(status, STATUS_INSTOCK)) {
            receiveIntoStock(order);
        }
        // 取消：这张单不再花钱，合同额度要立刻退回（selectUsedAmount 会排除 status=5）
        if (Objects.equals(status, STATUS_CANCELLED)) {
            contractMapper.refreshUsedAmountByOrderId(id);
        }
    }

    /**
     * 按明细把采购单的货记进库存
     *
     * 三件事一起做完，并且都在调用方的事务里：
     *   1. 每行调 {@link StockService#stockIn} —— 加库存余额、按加权平均重算成本、写一条来源为采购的流水；
     *   2. 回写 pur_order_item.received_qty，让「已收 / 订购」对得上；
     *   3. 表头 pur_order.received_qty 汇总为明细已收之和，仓库缺失时补回实际入库仓（在本方法做）。
     *
     * 一致性规则（改这段之前先看清楚）：
     *   - 状态闸门：调用方先用 {@code updateStatusIfMatch(3→4)} 条件更新抢位，抢不到直接抛异常，
     *     不会进本方法；本方法内的库存入账、批次台账、明细已收数、表头汇总与仓库回写全部在同一个事务里，
     *     任一失败整体回滚，不会留下「状态已入库、货没进仓」或「库存加了、单据没记」的半截数据。
     *   - 防超收：每行 pending = 订购数量 - 已收数量，已收满（pending<=0）的行跳过；
     *     明细 received_qty 是唯一的已收数量台账，表头 received_qty 只是它的汇总冗余，随明细同步刷新。
     *   - 表头仓库：下单时没指定仓库、按默认仓收货的，入库这一刻把实际入库仓回写到
     *     pur_order.warehouse_id；下单时已指定仓库的以指定仓库为准，不覆盖。
     *
     * 幂等靠两层，**都不靠 Java 里的状态判断**（那个判断在并发下无效）：
     *   1. 条件更新占位：调用方先用 {@code updateStatusIfMatch(3 → 4)} 抢位，抢不到直接抛异常，压根进不来这里；
     *   2. 已收数量兜底：按 received_qty 算 pending，已收满的行跳过 —— 为将来「分批入库」预留，
     *      那时状态机允许反复进 4，这层才是唯一的防重复手段。
     *
     * 没做批次号：采购明细表没有 batch_no 列，采购一次到货可能是多个批次。
     * 需要按批次管理时，应当在收货环节展开成多行，而不是在这里猜一个批次号。
     */
    private void receiveIntoStock(PurchaseOrderDO order) {
        List<PurchaseOrderItemDO> items = itemMapper.selectListByOrderId(order.getId());
        if (items.isEmpty()) {
            throw exception(ORDER_ITEM_EMPTY);
        }
        Long warehouseId = resolveReceiptWarehouse(order);
        // 启用批次管理的产品，到入库这一刻必须有批次号，否则批次台账永远缺这一笔
        Set<Long> productIds = items.stream().map(PurchaseOrderItemDO::getProductId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, ProductDO> productMap = productIds.isEmpty() ? Map.of()
                : productMapper.selectByIds(productIds).stream()
                        .collect(Collectors.toMap(ProductDO::getId, Function.identity(), (a, b) -> a));
        for (PurchaseOrderItemDO item : items) {
            int received = item.getReceivedQty() == null ? 0 : item.getReceivedQty();
            int ordered = item.getQuantity() == null ? 0 : item.getQuantity();
            int pending = ordered - received;
            if (pending <= 0) {
                continue;
            }
            ProductDO product = productMap.get(item.getProductId());
            String batchNo = item.getBatchNo() == null || item.getBatchNo().isBlank()
                    ? null : item.getBatchNo().trim();
            if (product != null && Boolean.TRUE.equals(product.getEnableBatch()) && batchNo == null) {
                throw exception(ORDER_BATCH_REQUIRED, product.getName());
            }

            StockChangeReqVO reqVO = new StockChangeReqVO();
            reqVO.setWarehouseId(warehouseId);
            reqVO.setProductId(item.getProductId());
            reqVO.setBatchNo(batchNo);
            reqVO.setQuantity(pending);
            // 采购单价即入库成本，库存余额按加权平均重算
            reqVO.setCostPrice(item.getPrice());
            // 来源单号 = 采购单号，库存流水可以通过它反查到这张单
            reqVO.setBizNo(order.getOrderNo());
            reqVO.setSourceType(StockService.SOURCE_TYPE_PURCHASE);
            reqVO.setRemark("采购入库 " + order.getOrderNo());
            stockService.stockIn(reqVO);

            // 库存入账后再补批次台账（同一事务）：漏写会让「批次合计 vs 库存合计」永远差一笔
            if (batchNo != null) {
                stockBatchService.recordInbound(warehouseId, item.getProductId(), batchNo, pending,
                        item.getPrice(), order.getSupplierId(), order.getOrderNo());
            }

            PurchaseOrderItemDO updateObj = new PurchaseOrderItemDO();
            updateObj.setId(item.getId());
            updateObj.setReceivedQty(received + pending);
            itemMapper.updateById(updateObj);
            // 本地对象同步成最新已收数，表头汇总直接基于它算，保证表头与明细一致
            item.setReceivedQty(received + pending);
        }

        // 表头汇总已收数量：pur_order.received_qty = sum(明细 received_qty)，与明细逐行对齐；
        // 同事务落库，失败随事务一起回滚。仓库缺失时补实际入库仓，已指定仓库的保持不动。
        int totalReceived = items.stream().mapToInt(it -> it.getReceivedQty() == null ? 0 : it.getReceivedQty()).sum();
        orderMapper.updateReceiptSummary(order.getId(), totalReceived,
                order.getWarehouseId() == null ? warehouseId : null);
    }

    /**
     * 入库仓库：采购单指定的优先，没指定就落默认仓
     *
     * 不做「没仓库也能入库」的妥协 —— 库存余额表按仓库分行，没有仓库就没有行，
     * 强行入库只能落一个假仓库，后面永远对不上账。
     */
    private Long resolveReceiptWarehouse(PurchaseOrderDO order) {
        if (order.getWarehouseId() != null) {
            return order.getWarehouseId();
        }
        WarehouseDO defaultWarehouse = warehouseMapper.selectDefault();
        if (defaultWarehouse == null) {
            throw exception(ORDER_WAREHOUSE_REQUIRED);
        }
        return defaultWarehouse.getId();
    }

    // ==================== 读 ====================

    @Override
    public PurchaseOrderRespVO getPurchaseOrder(Long id) {
        PurchaseOrderDO order = orderMapper.selectById(id);
        if (order == null) {
            return null;
        }
        assertSameDept(order.getDeptId());
        PurchaseOrderRespVO vo = BeanUtils.toBean(order, PurchaseOrderRespVO.class);

        SupplierDO supplier = order.getSupplierId() == null ? null : supplierMapper.selectById(order.getSupplierId());
        if (supplier != null) {
            vo.setSupplierName(supplier.getName());
        }

        List<PurchaseOrderItemDO> items = itemMapper.selectListByOrderId(id);
        vo.setItemCount(items.size());
        if (items.isEmpty()) {
            vo.setItems(List.of());
            return vo;
        }
        // 一次 IN 查产品，避免 N+1
        Set<Long> productIds = items.stream().map(PurchaseOrderItemDO::getProductId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, ProductDO> productMap = productIds.isEmpty() ? Map.of()
                : productMapper.selectByIds(productIds).stream()
                        .collect(Collectors.toMap(ProductDO::getId, Function.identity(), (a, b) -> a));

        vo.setItems(items.stream().map(it -> {
            PurchaseOrderRespVO.ItemVO iv = BeanUtils.toBean(it, PurchaseOrderRespVO.ItemVO.class);
            ProductDO p = productMap.get(it.getProductId());
            if (p != null) {
                iv.setProductName(p.getName());
                iv.setProductModel(p.getModel());
                iv.setUnit(p.getUnit());
            }
            return iv;
        }).collect(Collectors.toList()));
        return vo;
    }

    @Override
    public PageResult<PurchaseOrderRespVO> getPurchaseOrderPage(PurchaseOrderPageReqVO reqVO) {
        // 数据范围收束：不传 deptId 时限定到本部门（完整度审查 Must fix #1）
        reqVO.setDeptId(DeptScopeUtils.resolveScopeDeptId(reqVO.getDeptId()));
        PageResult<PurchaseOrderDO> page = orderMapper.selectPage(reqVO);
        PageResult<PurchaseOrderRespVO> result = BeanUtils.toBean(page, PurchaseOrderRespVO.class);
        List<PurchaseOrderDO> orders = page.getList();
        if (orders.isEmpty()) {
            return result;
        }

        // 供应商名：一次 IN
        Set<Long> supplierIds = orders.stream().map(PurchaseOrderDO::getSupplierId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, SupplierDO> supplierMap = supplierIds.isEmpty() ? Map.of()
                : supplierMapper.selectByIds(supplierIds).stream()
                        .collect(Collectors.toMap(SupplierDO::getId, Function.identity(), (a, b) -> a));

        // 明细行数：一次 IN
        List<Long> orderIds = orders.stream().map(PurchaseOrderDO::getId).collect(Collectors.toList());
        Map<Long, Long> countMap = itemMapper.selectListByOrderIds(orderIds).stream()
                .collect(Collectors.groupingBy(PurchaseOrderItemDO::getOrderId, Collectors.counting()));

        for (int i = 0; i < result.getList().size(); i++) {
            PurchaseOrderDO order = orders.get(i);
            PurchaseOrderRespVO vo = result.getList().get(i);
            SupplierDO supplier = supplierMap.get(order.getSupplierId());
            if (supplier != null) {
                vo.setSupplierName(supplier.getName());
            }
            vo.setItemCount(Math.toIntExact(countMap.getOrDefault(order.getId(), 0L)));
        }
        return result;
    }

    @Override
    public List<Map<String, Object>> getOrderStatistics() {
        // 统计与列表同口径：超管看全租户/指定部门，普通用户只看本部门及下级
        Long scopeDeptId = DeptScopeUtils.resolveScopeDeptId(null);
        List<PurchaseOrderDO> orders = orderMapper.selectListForStatistics(scopeDeptId);
        Map<Integer, Long> countMap = new HashMap<>();
        Map<Integer, BigDecimal> amountMap = new HashMap<>();
        for (PurchaseOrderDO order : orders) {
            int status = order.getStatus() == null ? STATUS_DRAFT : order.getStatus();
            countMap.merge(status, 1L, Long::sum);
            BigDecimal amount = order.getTotalAmount() == null ? ZERO : order.getTotalAmount();
            amountMap.merge(status, amount, BigDecimal::add);
        }
        // 固定输出 5 行，前端 4 张卡（草稿/待审核/已审核/已入库）不用判空
        List<Map<String, Object>> rows = new ArrayList<>(5);
        for (int status = STATUS_DRAFT; status <= STATUS_CANCELLED; status++) {
            Map<String, Object> row = new LinkedHashMap<>(4);
            row.put("status", status);
            row.put("count", countMap.getOrDefault(status, 0L));
            row.put("amount", amountMap.getOrDefault(status, ZERO).setScale(2, RoundingMode.HALF_UP));
            rows.add(row);
        }
        return rows;
    }

    // ==================== 私有方法 ====================

    private PurchaseOrderDO validateOrderExists(Long id) {
        PurchaseOrderDO order = id == null ? null : orderMapper.selectById(id);
        if (order == null) {
            throw exception(ORDER_NOT_EXISTS);
        }
        return order;
    }

    /** 详情 / 修改 / 删除 / 审核共用的门店归属校验，越权统一转成采购域错误码 */
    private static void assertSameDept(Long deptId) {
        // 无登录上下文（单测、定时任务）不做归属判断：正常后台操作一定带登录用户
        if (SecurityFrameworkUtils.getLoginUserId() == null) {
            return;
        }
        try {
            DeptScopeUtils.assertSameDept(deptId);
        } catch (IllegalArgumentException e) {
            throw exception(ORDER_NO_PERMISSION);
        }
    }

    private SupplierDO validateSupplier(Long supplierId) {
        SupplierDO supplier = supplierId == null ? null : supplierMapper.selectById(supplierId);
        if (supplier == null) {
            throw exception(ORDER_SUPPLIER_NOT_EXISTS);
        }
        if (Integer.valueOf(1).equals(supplier.getStatus())) {
            throw exception(SUPPLIER_DISABLED, supplier.getName());
        }
        return supplier;
    }

    /** 只有草稿和待审核可以改 */
    private boolean isEditable(Integer status) {
        return Objects.equals(status, STATUS_DRAFT) || Objects.equals(status, STATUS_PENDING);
    }

    /**
     * 逐行校验 + 算金额
     *
     * 采购单价允许人工填（供应商报价常与成本价不同），所以这里不强制取产品价格，
     * 只拦住负数与无效产品；金额一律后端算。
     */
    private CalcResult calculate(List<PurchaseOrderSaveReqVO.Item> items) {
        if (items == null || items.isEmpty()) {
            throw exception(ORDER_ITEM_EMPTY);
        }
        Set<Long> productIds = items.stream()
                .map(PurchaseOrderSaveReqVO.Item::getProductId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, ProductDO> productMap = productIds.isEmpty() ? Map.of()
                : productMapper.selectByIds(productIds).stream()
                        .collect(Collectors.toMap(ProductDO::getId, Function.identity(), (a, b) -> a));

        CalcResult result = new CalcResult();
        result.totalAmount = ZERO;
        result.lines = new ArrayList<>(items.size());

        for (PurchaseOrderSaveReqVO.Item item : items) {
            ProductDO product = item.getProductId() == null ? null : productMap.get(item.getProductId());
            if (product == null || !Integer.valueOf(0).equals(product.getStatus())) {
                throw exception(ORDER_PRODUCT_NOT_EXISTS,
                        item.getProductId() == null ? "空" : String.valueOf(item.getProductId()));
            }
            int quantity = item.getQuantity() == null ? 1 : item.getQuantity();
            if (quantity < 1) {
                throw exception(ORDER_QUANTITY_INVALID);
            }
            BigDecimal price = item.getPrice() == null ? ZERO : item.getPrice();
            if (price.signum() < 0) {
                throw exception(ORDER_PRICE_INVALID);
            }
            String batchNo = item.getBatchNo() == null || item.getBatchNo().isBlank()
                    ? null : item.getBatchNo().trim();
            if (Boolean.TRUE.equals(product.getEnableBatch()) && batchNo == null) {
                throw exception(ORDER_BATCH_REQUIRED, product.getName());
            }
            price = price.setScale(2, RoundingMode.HALF_UP);
            BigDecimal amount = price.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
            result.totalAmount = result.totalAmount.add(amount);

            CalcLine line = new CalcLine();
            line.productId = product.getId();
            line.quantity = quantity;
            line.batchNo = batchNo;
            line.price = price;
            line.amount = amount;
            line.remark = item.getRemark();
            result.lines.add(line);
        }
        result.totalAmount = result.totalAmount.setScale(2, RoundingMode.HALF_UP);
        return result;
    }

    private void saveItems(Long orderId, List<CalcLine> lines) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        List<PurchaseOrderItemDO> items = new ArrayList<>(lines.size());
        for (CalcLine line : lines) {
            PurchaseOrderItemDO item = new PurchaseOrderItemDO();
            item.setOrderId(orderId);
            item.setProductId(line.productId);
            item.setQuantity(line.quantity);
            item.setBatchNo(line.batchNo);
            item.setPrice(line.price);
            item.setAmount(line.amount);
            item.setReceivedQty(0);
            item.setRemark(line.remark);
            items.add(item);
        }
        itemMapper.insertBatch(items);
    }

    /**
     * 单号：CG + yyyyMMdd + 4 位当日序号
     *
     * 取当天已有的最大单号 +1，而不是用总行数 —— 总行数会随历史数据增长，
     * 序号一绕过 9999 就会和已有单号撞车。并发下仍可能撞号（两个事务算到同一个序号），
     * 由 uk_pur_order_no 兜底，调用方 createPurchaseOrder 用短事务重试。
     */
    private String generateOrderNo() {
        String prefix = ORDER_NO_PREFIX + LocalDate.now().format(NO_FMT);
        PurchaseOrderDO last = orderMapper.selectLastByOrderNoPrefix(prefix);
        int seq = 1;
        if (last != null && last.getOrderNo() != null && last.getOrderNo().length() > prefix.length()) {
            try {
                seq = Integer.parseInt(last.getOrderNo().substring(prefix.length())) + 1;
            } catch (NumberFormatException e) {
                log.warn("[generateOrderNo][单号后缀非数字，重置序号] orderNo={}", last.getOrderNo());
            }
        }
        if (seq > ORDER_NO_MAX_SEQ) {
            // 4 位用完。与其生成 5 位破坏格式（前端按固定长度展示单号），不如让人知道当天量已超设计
            log.error("[generateOrderNo][当日采购单号已用尽] prefix={}", prefix);
            throw exception(ORDER_NO_CONFLICT);
        }
        return prefix + String.format("%04d", seq);
    }

    private String statusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        switch (status) {
            case STATUS_DRAFT:
                return "草稿";
            case STATUS_PENDING:
                return "待审核";
            case STATUS_APPROVED:
                return "已审核";
            case STATUS_INSTOCK:
                return "已入库";
            case STATUS_CANCELLED:
                return "已取消";
            default:
                return "未知(" + status + ")";
        }
    }

    // ==================== 内部结构 ====================

    /** 算价结果 */
    private static class CalcResult {
        BigDecimal totalAmount;
        List<CalcLine> lines;
    }

    /** 单行结果 */
    private static class CalcLine {
        Long productId;
        Integer quantity;
        String batchNo;
        BigDecimal price;
        BigDecimal amount;
        String remark;
    }
}
