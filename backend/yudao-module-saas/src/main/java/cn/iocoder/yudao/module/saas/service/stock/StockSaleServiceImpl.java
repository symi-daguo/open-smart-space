/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockChangeReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSaleOrderItemRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSaleOrderPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSaleOrderRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSaleOrderSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnShipReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.WarehouseDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockSaleOrderDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockSaleOrderItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockSnLogDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockSaleOrderItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockSaleOrderMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockSnLogMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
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
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.StockDocErrorCode.*;

/**
 * 销售单 Service 实现
 *
 * 状态机 + 取号 + 出库落账这套骨架照抄 {@link StockTakeServiceImpl}：
 *   - 取号用「PD/XS + 日期 + 4 位」+ 唯一索引 + 短事务重试（{@link TransactionTemplate}）；
 *   - 出库只用 {@link StockService#stockOut} 这一个公开入口，绝不直接 UPDATE stock_balance。
 *
 * 一个关键取舍：出库失败时**整单回滚**并指明第几行。
 *   如果允许「部分行出库成功」，单据状态就没法表达（既不是待出库也不是已出库），
 *   库存与单据会永久对不上，而这种事往往要等到月底盘点才被发现。
 */
@Service
@Validated
@Slf4j
public class StockSaleServiceImpl implements StockSaleService {

    private static final String ORDER_NO_PREFIX = "XS";
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    /** 撞号重试次数：正常并发第一次就过，重试只兜「两个事务算到同一个序号」 */
    private static final int ORDER_NO_MAX_ATTEMPTS = 3;
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final int REMARK_MAX_LENGTH = 255;

    private static final Map<Integer, String> STATUS_LABELS = Map.of(
            STATUS_DRAFT, "草稿",
            STATUS_PENDING_OUT, "待出库",
            STATUS_OUT, "已出库",
            STATUS_CANCELLED, "已作废");

    /** 可修改的状态：只有草稿 */
    private static final Set<Integer> EDITABLE_STATUS = Set.of(STATUS_DRAFT);
    /** 可作废的状态：已出库是终态 */
    private static final Set<Integer> CANCELLABLE_STATUS = Set.of(STATUS_DRAFT, STATUS_PENDING_OUT);

    @Resource
    private StockSaleOrderMapper saleOrderMapper;
    @Resource
    private StockSaleOrderItemMapper saleOrderItemMapper;
    @Resource
    private StockSnLogMapper stockSnLogMapper;
    @Resource
    private CustomerMapper customerMapper;
    @Resource
    private ProductMapper productMapper;
    @Resource
    private WarehouseService warehouseService;
    @Resource
    private StockService stockService;
    @Resource
    private StockSnService stockSnService;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private PlatformTransactionManager transactionManager;

    // ==================== 新建 / 修改 ====================

    /**
     * 新建销售单
     *
     * 刻意不加 @Transactional：重试必须发生在事务外面，
     * 否则第一次冲突会把外层事务标记成 rollback-only，后面几次重试也一定一起回滚。
     */
    @Override
    public Long createSaleOrder(StockSaleOrderSaveReqVO reqVO) {
        CustomerDO customer = validateCustomer(reqVO.getCustomerId());
        warehouseService.validateWarehouseExists(reqVO.getWarehouseId());
        List<StockSaleOrderItemDO> items = buildItems(reqVO);

        StockSaleOrderDO order = new StockSaleOrderDO();
        applyHead(order, reqVO, customer, items);
        order.setStatus(STATUS_DRAFT);
        order.setOrderTime(reqVO.getOrderTime() == null ? LocalDateTime.now() : reqVO.getOrderTime());

        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (int attempt = 1; ; attempt++) {
            try {
                return template.execute(status -> {
                    order.setOrderNo(nextOrderNo());
                    saleOrderMapper.insert(order);
                    for (StockSaleOrderItemDO item : items) {
                        item.setOrderId(order.getId());
                        saleOrderItemMapper.insert(item);
                    }
                    log.info("[createSaleOrder][销售单 {} 创建成功，明细 {} 行，实收 {}]",
                            order.getOrderNo(), items.size(), order.getActualAmount());
                    return order.getId();
                });
            } catch (DuplicateKeyException e) {
                if (attempt >= ORDER_NO_MAX_ATTEMPTS) {
                    log.error("[createSaleOrder][销售单号连续 {} 次冲突] orderNo={}", attempt, order.getOrderNo());
                    throw exception(SALE_ORDER_NO_CONFLICT);
                }
                log.warn("[createSaleOrder][销售单号冲突，重试第 {} 次] orderNo={}", attempt, order.getOrderNo());
                order.setId(null);
                order.setOrderNo(null);
                items.forEach(item -> item.setOrderId(null));
            }
        }
    }

    /**
     * 修改销售单：整单重写明细
     *
     * 只有草稿能改。待出库以后改数量，等于让「已经通知仓库备货的单子」悄悄换了货，
     * 仓库照旧单发货就成了错发。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSaleOrder(StockSaleOrderSaveReqVO reqVO) {
        if (reqVO.getId() == null) {
            throw exception(SALE_ORDER_NOT_EXISTS);
        }
        StockSaleOrderDO order = validateOrder(reqVO.getId());
        ensureStatus(order, EDITABLE_STATUS, "修改");
        CustomerDO customer = validateCustomer(reqVO.getCustomerId());
        warehouseService.validateWarehouseExists(reqVO.getWarehouseId());
        List<StockSaleOrderItemDO> items = buildItems(reqVO);

        StockSaleOrderDO updateObj = new StockSaleOrderDO();
        updateObj.setId(order.getId());
        applyHead(updateObj, reqVO, customer, items);
        saleOrderMapper.updateById(updateObj);

        saleOrderItemMapper.deleteByOrderId(order.getId());
        for (StockSaleOrderItemDO item : items) {
            item.setOrderId(order.getId());
            saleOrderItemMapper.insert(item);
        }
    }

    /**
     * 组装表头金额
     *
     * 金额一律服务端算：前端传的只有 price / discountAmount 这两个**输入**，
     * totalAmount / actualAmount 是结果，采信前端等于把「实收多少钱」交给浏览器。
     */
    private void applyHead(StockSaleOrderDO order, StockSaleOrderSaveReqVO reqVO,
                           CustomerDO customer, List<StockSaleOrderItemDO> items) {
        BigDecimal totalAmount = items.stream()
                .map(row -> row.getAmount() == null ? ZERO : row.getAmount())
                .reduce(ZERO, BigDecimal::add);
        BigDecimal discount = reqVO.getDiscountAmount() == null ? ZERO : reqVO.getDiscountAmount();
        if (discount.signum() < 0 || discount.compareTo(totalAmount) > 0) {
            throw exception(SALE_ORDER_DISCOUNT_INVALID, totalAmount.toPlainString(), discount.toPlainString());
        }
        int totalQty = items.stream().mapToInt(row -> nvl(row.getQuantity())).sum();

        order.setCustomerId(customer.getId());
        order.setCustomerName(customer.getName());
        order.setReceiveAddress(clip(reqVO.getReceiveAddress(), REMARK_MAX_LENGTH));
        order.setWarehouseId(reqVO.getWarehouseId());
        order.setSalesmanId(reqVO.getSalesmanId());
        order.setItemCount(items.size());
        order.setTotalQty(totalQty);
        order.setTotalAmount(totalAmount);
        order.setDiscountAmount(discount);
        order.setActualAmount(totalAmount.subtract(discount));
        order.setRemark(clip(reqVO.getRemark(), REMARK_MAX_LENGTH));
    }

    /**
     * 明细组装：校验 + 算金额
     *
     * 赠品行：price 强制 0、amount 记 0，但数量照算 ——
     * 送出去的东西一样是库存里少掉的货，不扣库存的赠品就是账实不符的源头。
     *
     * 非赠品行要过「最低零售价」这一关，规则与方案报价同源（PLAN_PRICE_BELOW_MIN_RETAIL）：
     * 只拦 price < 0 是不够的 —— {price: 0.01, quantity: 10} 能整单通过，
     * 出库 10 台、成本扣 8 万、实收 1 毛，一张单就把毛利打穿。
     *
     * 赠送只有一条合法路径：勾「赠品」（giftFlag），price 会被强制成 0。
     * 不勾赠品却填 0 或填 0.01，都按「低于最低零售价」拒绝 ——
     * 只看 price > 0 的话，攻击方把 0.01 改成 0 就绕过去了。
     */
    private List<StockSaleOrderItemDO> buildItems(StockSaleOrderSaveReqVO reqVO) {
        if (reqVO.getItems() == null || reqVO.getItems().isEmpty()) {
            throw exception(SALE_ORDER_ITEM_EMPTY);
        }
        // 产品一次 IN 查全：最低零售价要靠它，逐行查就是 N+1
        Map<Long, ProductDO> products = loadProducts(reqVO.getItems().stream()
                .map(StockSaleOrderSaveReqVO.Item::getProductId)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        List<StockSaleOrderItemDO> items = new ArrayList<>(reqVO.getItems().size());
        for (int i = 0; i < reqVO.getItems().size(); i++) {
            StockSaleOrderSaveReqVO.Item row = reqVO.getItems().get(i);
            boolean gift = Boolean.TRUE.equals(row.getGift());
            BigDecimal price = row.getPrice() == null ? ZERO : row.getPrice();
            // 非赠品行单价必须 > 0：0 元也能真实出库，等于整单白送。
            // 负单价还会把实收算成负数去冲别的单，一并拦掉。
            if (!gift && price.signum() <= 0) {
                throw exception(SALE_ORDER_AMOUNT_INVALID, i + 1);
            }
            if (gift) {
                price = ZERO;
            } else {
                ProductDO product = products.get(row.getProductId());
                BigDecimal minRetail = product == null ? null : product.getMinRetailPrice();
                if (minRetail != null && price.compareTo(minRetail) < 0) {
                    throw exception(SALE_ORDER_PRICE_BELOW_MIN_RETAIL, i + 1, product.getName(),
                            price.toPlainString(), minRetail.toPlainString());
                }
            }
            int quantity = nvl(row.getQuantity());

            StockSaleOrderItemDO item = new StockSaleOrderItemDO();
            item.setProductId(row.getProductId());
            item.setBatchNo(trimToNull(row.getBatchNo()));
            item.setQuantity(quantity);
            item.setPrice(price);
            item.setAmount(price.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP));
            item.setGift(gift);
            item.setRemark(clip(row.getRemark(), REMARK_MAX_LENGTH));
            items.add(item);
        }
        return items;
    }

    // ==================== 查询 ====================

    @Override
    public PageResult<StockSaleOrderRespVO> getSaleOrderPage(StockSaleOrderPageReqVO reqVO) {
        // v1.1.2：列表按锚点部门范围收束；SELF 按业务员收窄，不能退化成整部门子树
        DeptScopeUtils.RawScope scope = DeptScopeUtils.resolveRawScope();
        PageResult<StockSaleOrderDO> page = saleOrderMapper.selectPage(reqVO,
                scope.deptIds(), scope.ownerId(), scope.selfOnly());
        PageResult<StockSaleOrderRespVO> result = BeanUtils.toBean(page, StockSaleOrderRespVO.class);
        fillHead(page.getList(), result.getList());
        return result;
    }

    @Override
    public StockSaleOrderRespVO getSaleOrder(Long id) {
        StockSaleOrderDO order = validateOrder(id);
        StockSaleOrderRespVO vo = BeanUtils.toBean(order, StockSaleOrderRespVO.class);
        fillHead(List.of(order), List.of(vo));

        List<StockSaleOrderItemDO> items = saleOrderItemMapper.selectListByOrderId(id);
        List<StockSaleOrderItemRespVO> itemVOs = BeanUtils.toBean(items, StockSaleOrderItemRespVO.class);
        fillProduct(items, itemVOs);
        fillSnCodes(order.getOrderNo(), itemVOs);
        vo.setItems(itemVOs);
        return vo;
    }

    // ==================== 状态流转 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitSaleOrder(Long id) {
        StockSaleOrderDO order = validateOrder(id);
        ensureStatus(order, Set.of(STATUS_DRAFT), "提交");
        List<StockSaleOrderItemDO> items = saleOrderItemMapper.selectListByOrderId(id);
        if (items.isEmpty()) {
            throw exception(SALE_ORDER_ITEM_EMPTY);
        }

        // 与出库共用同一道状态闸门：两个人同时提交时只有一笔能把「草稿 → 待出库」改成功，
        // 否则两笔都会去预占库存，锁定数量凭空翻倍。
        if (saleOrderMapper.updateStatusIfMatch(id, STATUS_DRAFT, STATUS_PENDING_OUT) == 0) {
            StockSaleOrderDO latest = saleOrderMapper.selectById(id);
            throw exception(SALE_ORDER_STATUS_FORBIDDEN,
                    statusLabel(latest == null ? null : latest.getStatus()), "提交");
        }

        // 提交即预占：待出库期间这批货不能被别的单再承诺出去。
        // 任一行预占失败整单回滚，状态也回到草稿，不会留下「半张单锁着货」。
        Map<Long, ProductDO> products = loadProducts(items.stream()
                .map(StockSaleOrderItemDO::getProductId).filter(Objects::nonNull).collect(Collectors.toSet()));
        for (int i = 0; i < items.size(); i++) {
            StockSaleOrderItemDO item = items.get(i);
            try {
                stockService.lockStock(order.getWarehouseId(), item.getProductId(), item.getBatchNo(),
                        nvl(item.getQuantity()));
            } catch (ServiceException e) {
                throw exception(SALE_ORDER_LOCK_FAILED, i + 1,
                        productName(products, item.getProductId()), e.getMessage());
            }
        }
    }

    /**
     * 出库：先条件占位状态，再逐行 stockOut，同事务
     *
     * 顺序是「占位 → 扣库存 → 回写出库时间」：
     *   条件更新抢「待出库 → 已出库」这一行，抢不到（影响 0 行）直接抛异常，
     *   后到的那一笔连库存都不会碰。靠库存校验是挡不住的 ——
     *   库存够的时候两笔都会扣成功，单据状态却只落一次，账面就少了一批货。
     * 任何一行 stockOut 失败，占位 UPDATE 与已扣的库存一起回滚，
     * 单据不会停在「已出库」，也不会出现「一半的货出了库」。
     *
     * 报错必须带行号和产品名：整单回滚之后，操作人要能立刻知道该改哪一行。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void shipSaleOrder(Long id, List<StockSnShipReqVO> snItems) {
        StockSaleOrderDO order = validateOrder(id);
        ensureStatus(order, Set.of(STATUS_PENDING_OUT), "出库");

        // 并发闸门：只有「当前行还是待出库」才能占到「已出库」。
        // 双击 / 两个人同时点，第二笔在行锁上等第一笔提交，重新求值 WHERE 时 status 已是 4 → 0 行。
        if (saleOrderMapper.updateStatusIfMatch(id, STATUS_PENDING_OUT, STATUS_OUT) == 0) {
            StockSaleOrderDO latest = saleOrderMapper.selectById(id);
            throw exception(SALE_ORDER_STATUS_FORBIDDEN,
                    statusLabel(latest == null ? null : latest.getStatus()), "出库");
        }

        List<StockSaleOrderItemDO> items = saleOrderItemMapper.selectListByOrderId(id);
        if (items.isEmpty()) {
            throw exception(SALE_ORDER_ITEM_EMPTY);
        }
        Map<Long, List<String>> snByItem = toSnMap(snItems);
        Map<Long, ProductDO> products = loadProducts(items.stream()
                .map(StockSaleOrderItemDO::getProductId).filter(Objects::nonNull).collect(Collectors.toSet()));

        for (int i = 0; i < items.size(); i++) {
            StockSaleOrderItemDO item = items.get(i);
            int rowNo = i + 1;
            String productName = productName(products, item.getProductId());
            String lineLabel = "第 " + rowNo + " 行（" + productName + "）";
            // 先释放本单在提交时占的锁，再出库：
            // 库存原子 SQL 的下限是 locked_qty，不先释放自己的量会被误判成「库存不足」。
            // 释放与出库在同一事务里，出库失败会一起回滚，锁不会凭空消失。
            stockService.unlockStock(order.getWarehouseId(), item.getProductId(), item.getBatchNo(),
                    nvl(item.getQuantity()));
            try {
                stockService.stockOut(buildChangeReq(order, item));
            } catch (ServiceException e) {
                throw exception(SALE_ORDER_OUT_FAILED, rowNo, productName, e.getMessage());
            }
            stockSnService.outbound(order.getWarehouseId(), item.getProductId(), nvl(item.getQuantity()),
                    snByItem.get(item.getId()), order.getOrderNo(), StockSnService.OUT_TYPE_SALE,
                    order.getCustomerId(), null, lineLabel);
        }

        // 状态在上面已经由条件更新占位成「已出库」，这里只补出库时间与经办人
        StockSaleOrderDO updateObj = new StockSaleOrderDO();
        updateObj.setId(id);
        updateObj.setOutTime(LocalDateTime.now());
        updateObj.setOutOperatorId(SecurityFrameworkUtils.getLoginUserId());
        saleOrderMapper.updateById(updateObj);

        log.info("[shipSaleOrder][销售单 {} 已出库，{} 行，金额 {}]", order.getOrderNo(), items.size(),
                order.getActualAmount());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelSaleOrder(Long id, String reason) {
        StockSaleOrderDO order = validateOrder(id);
        if (Objects.equals(order.getStatus(), STATUS_OUT)) {
            throw exception(SALE_ORDER_APPROVED_IMMUTABLE);
        }
        ensureStatus(order, CANCELLABLE_STATUS, "作废");

        // 与出库抢同一行：出库正在写「已出库」时，这条作废必须失败，
        // 否则会在对方提交后把状态改成「已作废」—— 货已经出库，单据却显示作废，且退不回去。
        // 反过来也一样：先作废成功，出库那边的条件更新就会影响 0 行而放弃。
        if (saleOrderMapper.updateStatusIfMatch(id, order.getStatus(), STATUS_CANCELLED) == 0) {
            StockSaleOrderDO latest = saleOrderMapper.selectById(id);
            throw exception(SALE_ORDER_STATUS_FORBIDDEN,
                    statusLabel(latest == null ? null : latest.getStatus()), "作废");
        }

        // 作废即释放预占：只有「待出库」才在提交时锁过货；
        // 草稿从未预占，盲目释放会把别的待出库单的锁减掉。
        if (Objects.equals(order.getStatus(), STATUS_PENDING_OUT)) {
            for (StockSaleOrderItemDO item : saleOrderItemMapper.selectListByOrderId(id)) {
                stockService.unlockStock(order.getWarehouseId(), item.getProductId(), item.getBatchNo(),
                        nvl(item.getQuantity()));
            }
        }

        StockSaleOrderDO updateObj = new StockSaleOrderDO();
        updateObj.setId(id);
        updateObj.setCancelReason(clip(reason, REMARK_MAX_LENGTH));
        saleOrderMapper.updateById(updateObj);
    }

    // ==================== 取号 ====================

    /**
     * 销售单号：XS + yyyyMMdd + 4 位当日序号
     *
     * 必须在本事务内调用；并发靠唯一索引兜底 + 外层短事务重试。
     */
    private String nextOrderNo() {
        String prefix = ORDER_NO_PREFIX + LocalDate.now().format(DATE_FMT);
        StockSaleOrderDO last = saleOrderMapper.selectLastByOrderNoPrefix(prefix);
        int seq = 1;
        if (last != null && last.getOrderNo() != null && last.getOrderNo().length() > prefix.length()) {
            try {
                seq = Integer.parseInt(last.getOrderNo().substring(prefix.length())) + 1;
            } catch (NumberFormatException e) {
                log.warn("[nextOrderNo][单号后缀非数字，重置序号] orderNo={}", last.getOrderNo());
            }
        }
        if (seq > 9999) {
            // 4 位用完。与其生成 5 位破坏格式（前端按 12 位展示单号），不如让人知道当天量已经超设计
            log.error("[nextOrderNo][当日销售单号已用尽] prefix={}", prefix);
            throw exception(SALE_ORDER_NO_CONFLICT);
        }
        return prefix + String.format("%04d", seq);
    }

    // ==================== 私有方法 ====================

    private StockSaleOrderDO validateOrder(Long id) {
        StockSaleOrderDO order = id == null ? null : saleOrderMapper.selectById(id);
        if (order == null) {
            throw exception(SALE_ORDER_NOT_EXISTS);
        }
        assertOrderDept(order);
        return order;
    }

    /**
     * v1.1.2：销售单部门归属校验。锚点顺序：客户所属门店 → 仓库所属门店。
     * 销售单承载客户、收货地址与成交金额，跨门店直读/直写必须拦截，越权走业务码 SALE_ORDER_DEPT_NO_PERMISSION。
     */
    private void assertOrderDept(StockSaleOrderDO order) {
        Long deptId = null;
        if (order.getCustomerId() != null) {
            CustomerDO customer = customerMapper.selectById(order.getCustomerId());
            if (customer != null) {
                deptId = customer.getDeptId();
            }
        }
        if (deptId == null && order.getWarehouseId() != null) {
            WarehouseDO warehouse = warehouseService.getWarehouse(order.getWarehouseId());
            if (warehouse != null) {
                deptId = warehouse.getDeptId();
            }
        }
        try {
            DeptScopeUtils.assertSameDept(deptId);
        } catch (IllegalArgumentException e) {
            throw exception(SALE_ORDER_DEPT_NO_PERMISSION);
        }
    }

    private CustomerDO validateCustomer(Long customerId) {
        CustomerDO customer = customerId == null ? null : customerMapper.selectById(customerId);
        if (customer == null) {
            throw exception(SALE_ORDER_CUSTOMER_NOT_EXISTS);
        }
        return customer;
    }

    private void ensureStatus(StockSaleOrderDO order, Set<Integer> allowed, String action) {
        Integer status = order.getStatus();
        if (status == null || !allowed.contains(status)) {
            throw exception(SALE_ORDER_STATUS_FORBIDDEN, statusLabel(status), action);
        }
    }

    private StockChangeReqVO buildChangeReq(StockSaleOrderDO order, StockSaleOrderItemDO item) {
        StockChangeReqVO req = new StockChangeReqVO();
        req.setWarehouseId(order.getWarehouseId());
        req.setProductId(item.getProductId());
        req.setBatchNo(item.getBatchNo());
        req.setQuantity(item.getQuantity());
        // 单号写进流水 biz_no：出库页/流水页都能直接反查到这张销售单
        req.setBizNo(order.getOrderNo());
        req.setSourceType(StockService.SOURCE_TYPE_SALE);
        req.setRemark("销售出库 " + order.getOrderNo() + (Boolean.TRUE.equals(item.getGift()) ? " 赠品" : ""));
        return req;
    }

    /** SN 扫码请求转 Map：itemId → 码列表；空值安全 */
    private Map<Long, List<String>> toSnMap(List<StockSnShipReqVO> snItems) {
        if (snItems == null || snItems.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, List<String>> result = new HashMap<>(snItems.size());
        for (StockSnShipReqVO row : snItems) {
            if (row != null && row.getItemId() != null) {
                result.put(row.getItemId(), row.getSnCodes());
            }
        }
        return result;
    }

    private String productName(Map<Long, ProductDO> products, Long productId) {
        ProductDO product = products.get(productId);
        return product == null ? "产品 #" + productId : product.getName();
    }

    /**
     * 按 id 批量查产品，且**包含公开库产品**（scope = 2）
     *
     * 公开产品属于平台租户，租户拦截器会把它们过滤掉。这里要用到最低零售价来拦低价单，
     * 漏掉公开产品等于「换成公共库的空调照样 1 分钱卖」，所以和 PlanService
     * 用同一套可见性口径（租户自己的 OR 公开库），关掉拦截器自己写条件。
     * 顺带详情页的产品名/型号也不会再显示成「产品 #123」。
     */
    private Map<Long, ProductDO> loadProducts(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Long tenantId = TenantContextHolder.getTenantId();
        Map<Long, ProductDO> result = new LinkedHashMap<>();
        for (ProductDO product : TenantUtils.executeIgnore(
                () -> productMapper.selectVisibleByIds(productIds, tenantId))) {
            result.putIfAbsent(product.getId(), product);
        }
        return result;
    }

    /** 列表头字段：仓库名 + 销售员名一次查完（不在循环里逐条查） */
    private void fillHead(List<StockSaleOrderDO> orders, List<StockSaleOrderRespVO> vos) {
        if (orders.isEmpty() || vos.isEmpty()) {
            return;
        }
        Map<Long, String> warehouseNames = warehouseService.getWarehouseList().stream()
                .collect(Collectors.toMap(warehouse -> warehouse.getId(), warehouse -> warehouse.getName(),
                        (a, b) -> a));
        Set<Long> salesmanIds = orders.stream().map(StockSaleOrderDO::getSalesmanId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, AdminUserRespDTO> users = salesmanIds.isEmpty()
                ? Collections.<Long, AdminUserRespDTO>emptyMap() : adminUserApi.getUserMap(salesmanIds);

        for (int i = 0; i < orders.size(); i++) {
            StockSaleOrderDO order = orders.get(i);
            StockSaleOrderRespVO vo = vos.get(i);
            vo.setWarehouseName(warehouseNames.get(order.getWarehouseId()));
            vo.setStatusLabel(statusLabel(order.getStatus()));
            AdminUserRespDTO salesman = order.getSalesmanId() == null ? null : users.get(order.getSalesmanId());
            if (salesman != null) {
                vo.setSalesmanName(salesman.getNickname());
            }
        }
    }

    private void fillProduct(List<StockSaleOrderItemDO> items, List<StockSaleOrderItemRespVO> vos) {
        if (items.isEmpty() || vos.isEmpty()) {
            return;
        }
        Map<Long, ProductDO> products = loadProducts(items.stream()
                .map(StockSaleOrderItemDO::getProductId).filter(Objects::nonNull).collect(Collectors.toSet()));
        for (int i = 0; i < items.size(); i++) {
            ProductDO product = products.get(items.get(i).getProductId());
            if (product == null) {
                continue;
            }
            vos.get(i).setProductName(product.getName());
            vos.get(i).setProductModel(product.getModel());
            vos.get(i).setProductUnit(product.getUnit());
            vos.get(i).setProductEnableSn(Boolean.TRUE.equals(product.getEnableSn()));
        }
    }

    /**
     * 回填每行的 SN
     *
     * SN 台账不记明细行 id（一个码一行台账已经够用），所以这里按「产品 + 行序」重放：
     * 同一产品的多行按顺序各领走自己数量的码。本单的码数正好等于各行数量之和（出库时强校验过），
     * 因此重放结果与出库时扫的码一致。
     */
    private void fillSnCodes(String orderNo, List<StockSaleOrderItemRespVO> itemVOs) {
        List<StockSnLogDO> rows = stockSnLogMapper.selectListByOutBizNo(orderNo);
        if (rows.isEmpty()) {
            return;
        }
        Map<Long, List<String>> codesByProduct = rows.stream()
                .filter(row -> row.getSnCode() != null)
                .collect(Collectors.groupingBy(StockSnLogDO::getProductId,
                        Collectors.mapping(StockSnLogDO::getSnCode, Collectors.toList())));
        for (StockSaleOrderItemRespVO vo : itemVOs) {
            List<String> pool = codesByProduct.get(vo.getProductId());
            if (pool == null || pool.isEmpty()) {
                continue;
            }
            int take = Math.min(nvl(vo.getQuantity()), pool.size());
            vo.setSnCodes(new ArrayList<>(pool.subList(0, take)));
            // 领走的码从池里移走，避免同一产品的多行都显示同一批码
            pool.subList(0, take).clear();
        }
    }

    private static String statusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return STATUS_LABELS.getOrDefault(status, "未知(" + status + ")");
    }

    private static String trimToNull(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }

    private static String clip(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }

    private static int nvl(Integer value) {
        return value == null ? 0 : value;
    }

}
