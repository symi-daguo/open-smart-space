/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockTakeItemRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockTakePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockTakeQtySaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockTakeRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockTakeSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockBalanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.WarehouseDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockTakeDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockTakeItemDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockBalanceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockTakeItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockTakeMapper;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.StockTakeErrorCode.*;

/**
 * 库存盘点 Service 实现
 *
 * 三件必须在一个事务里完成的事：
 *   1) 生成明细（余额快照）
 *   2) 录实盘数 → 算差异 → 重算合计
 *   3) 审核 → 逐行落账 → 改状态
 * 少做一步的后果：明细和余额不同源、差异金额和账面对不上、单据已审核但库存没动。
 *
 * 【核心设计：审核时按「当前账面」重算差异，再以差异量落账】
 *
 * 差异的账面基准是**审核那一刻的 stock_balance.quantity**，不是建单时存进
 * stock_take_item.book_qty 的快照。book_qty 是「起草盘点单那一刻」的账面数，
 * 只作为历史快照留档（审计要看：这单是在什么账面上发起的），不参与落账计算。
 *
 * 为什么不能用快照算（这是本类最严重的一处账实不符）：
 *   周一建单 book_qty=10；周二实盘时货架上只有 7（期间已出库 3），录入 actual=7；
 *   周二至周三没有人再动库存。
 *   - 按快照：diff = 7 - 10 = -3，落到余额 7 上 → 余额 4。出库的 3 件被扣了两次，
 *     账面 4、实物 7，且没有任何告警；
 *   - 按当前账面：diff = 7 - 7 = 0，余额仍是 7，账实相符。
 * 若周二到审核之间又有出入库（比如入库 5 → 余额 12），按当前账面算 diff = 7-12 = -5，
 * 落账后余额 7 = 实盘数。这 5 件入库的流水仍然完整留在 stock_flow 里可追溯，
 * 只是它的净影响被盘点差异吸收 —— 盘点的语义就是「以实盘为准把账拉平」。
 *
 * 落账仍然是**差异式**（调用 {@link StockService#stockTakeAdjust}，内部走 changeStock
 * 的原子加减 + 流水），不是直接 UPDATE 余额：并发安全、成本核算、流水一致性
 * 全部沿用「唯一写库存入口」那一套，本类不新增第二条写库路径。
 */
@Service
@Validated
@Slf4j
public class StockTakeServiceImpl implements StockTakeService {

    private static final String TAKE_NO_PREFIX = "PD";
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    /** 单号撞了重试几次：正常并发下第一次就过，重试只兜「两个事务同时算到同一个序号」 */
    private static final int TAKE_NO_MAX_ATTEMPTS = 3;
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final int REMARK_MAX_LENGTH = 255;

    private static final Map<Integer, String> STATUS_LABELS = Map.of(
            STATUS_DRAFT, "草稿",
            STATUS_COUNTING, "盘点中",
            STATUS_PENDING_AUDIT, "待审核",
            STATUS_APPROVED, "已审核",
            STATUS_CANCELLED, "已作废");

    /** 可录入实盘数的状态：草稿与盘点中 */
    private static final Set<Integer> EDITABLE_STATUS = Set.of(STATUS_DRAFT, STATUS_COUNTING);
    /** 可作废的状态：已审核与已作废都不行 */
    private static final Set<Integer> CANCELLABLE_STATUS = Set.of(STATUS_DRAFT, STATUS_COUNTING, STATUS_PENDING_AUDIT);

    @Resource
    private StockTakeMapper takeMapper;
    @Resource
    private StockTakeItemMapper itemMapper;
    @Resource
    private StockBalanceMapper stockBalanceMapper;
    @Resource
    private WarehouseService warehouseService;
    @Resource
    private ProductMapper productMapper;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private StockService stockService;
    @Resource
    private PlatformTransactionManager transactionManager;

    // ==================== 创建 ====================

    /**
     * 创建盘点单
     *
     * 单号 = PD + yyyyMMdd + 4 位当日序号，并发处理与售后工单同一套：
     *   唯一索引 uk_stock_take_no(tenant_id, take_no) 是最终保证，
     *   撞号时用 TransactionTemplate 把「取号 + 插单 + 插明细」整个短事务回滚再重试。
     *
     * 刻意不加 @Transactional：重试必须发生在事务**外面**，否则第一次失败会把外层事务
     * 标记成 rollback-only，后面几次重试也一定一起回滚（照抄 AftersaleServiceImpl）。
     */
    @Override
    public Long createTake(StockTakeSaveReqVO reqVO) {
        warehouseService.validateWarehouseExists(reqVO.getWarehouseId());
        List<StockTakeItemDO> items = buildSnapshotItems(reqVO.getWarehouseId(), reqVO.getProductIds());
        if (items.isEmpty()) {
            throw exception(STOCK_TAKE_NOTHING_TO_COUNT);
        }

        StockTakeDO take = new StockTakeDO();
        take.setWarehouseId(reqVO.getWarehouseId());
        take.setStatus(STATUS_DRAFT);
        take.setOperatorId(SecurityFrameworkUtils.getLoginUserId());
        take.setRemark(clip(reqVO.getRemark(), REMARK_MAX_LENGTH));
        take.setItemCount(items.size());
        take.setBookQtyTotal(items.stream().mapToInt(row -> nvl(row.getBookQty())).sum());
        take.setActualQtyTotal(0);
        take.setProfitQtyTotal(0);
        take.setLossQtyTotal(0);
        take.setProfitAmount(ZERO);
        take.setLossAmount(ZERO);

        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (int attempt = 1; ; attempt++) {
            try {
                Long id = template.execute(status -> {
                    take.setTakeNo(nextTakeNo());
                    takeMapper.insert(take);
                    for (StockTakeItemDO item : items) {
                        item.setTakeId(take.getId());
                        itemMapper.insert(item);
                    }
                    return take.getId();
                });
                log.info("[createTake][盘点单 {} 创建成功，仓库={}，明细 {} 行]", take.getTakeNo(),
                        take.getWarehouseId(), items.size());
                return id;
            } catch (DuplicateKeyException e) {
                if (attempt >= TAKE_NO_MAX_ATTEMPTS) {
                    log.error("[createTake][盘点单号连续 {} 次冲突] takeNo={}", attempt, take.getTakeNo());
                    throw exception(STOCK_TAKE_NO_CONFLICT);
                }
                log.warn("[createTake][盘点单号冲突，重试第 {} 次] takeNo={}", attempt, take.getTakeNo());
                // 回滚后这一行不存在了，id 与单号都要清掉，下一轮重新生成
                take.setId(null);
                take.setTakeNo(null);
                items.forEach(item -> item.setTakeId(null));
            }
        }
    }

    /**
     * 按余额快照生成明细
     *
     * 全盘（productIds 为空）：只取「账面数量 != 0」的余额行。
     *   0 库存的行摆出来只会在盘点表里刷一屏 0，仓管员还得逐行跳过。
     * 抽盘（productIds 非空）：指定产品全部生成，余额行不存在就 bookQty = 0 ——
     *   否则「账上没货、货架上却有」的盘盈永远录不进来（这是盘点最有价值的场景）。
     */
    private List<StockTakeItemDO> buildSnapshotItems(Long warehouseId, List<Long> productIds) {
        // 用 LinkedHashSet：走一次去重，避免重复产品在唯一索引上撞车（撞了会触发无谓的重试）
        Set<Long> wanted = new LinkedHashSet<>();
        if (productIds != null) {
            for (Long productId : productIds) {
                if (productId != null) {
                    wanted.add(productId);
                }
            }
        }

        LambdaQueryWrapperX<StockBalanceDO> wrapper = new LambdaQueryWrapperX<StockBalanceDO>()
                .eq(StockBalanceDO::getWarehouseId, warehouseId);
        if (wanted.isEmpty()) {
            wrapper.ne(StockBalanceDO::getQuantity, 0);
        } else {
            wrapper.in(StockBalanceDO::getProductId, wanted);
        }
        List<StockBalanceDO> balances = stockBalanceMapper.selectList(wrapper);

        List<StockTakeItemDO> items = new ArrayList<>(balances.size() + wanted.size());
        Set<Long> coveredProducts = new HashSet<>();
        for (StockBalanceDO balance : balances) {
            items.add(buildItem(warehouseId, balance.getProductId(), balance.getBatchNo(),
                    nvl(balance.getQuantity()), balance.getCostPrice()));
            coveredProducts.add(balance.getProductId());
        }
        // 抽盘漏掉的产品（该仓库没有任何余额行）也要有一行，账面记 0
        for (Long productId : wanted) {
            if (!coveredProducts.contains(productId)) {
                items.add(buildItem(warehouseId, productId, null, 0, ZERO));
            }
        }
        return items;
    }

    private StockTakeItemDO buildItem(Long warehouseId, Long productId, String batchNo,
                                      int bookQty, BigDecimal costPrice) {
        StockTakeItemDO item = new StockTakeItemDO();
        item.setWarehouseId(warehouseId);
        item.setProductId(productId);
        item.setBatchNo(batchNo == null || batchNo.isBlank() ? null : batchNo.trim());
        item.setBookQty(bookQty);
        // 实盘留空 = 还没盘；写 0 会被当成「盘了但一件不剩」直接落盘亏
        item.setActualQty(null);
        item.setDiffQty(0);
        item.setCostPrice(costPrice == null ? ZERO : costPrice);
        item.setDiffAmount(ZERO);
        return item;
    }

    /**
     * 盘点单号：PD + yyyyMMdd + 4 位当日序号
     *
     * 必须在本事务内调用（带 FOR UPDATE），且外层要能接住唯一索引冲突后重试，
     * 否则两个并发创建会拿到同一个号。
     */
    private String nextTakeNo() {
        String prefix = TAKE_NO_PREFIX + LocalDate.now().format(DATE_FMT);
        StockTakeDO last = takeMapper.selectLastByTakeNoPrefix(prefix);
        int seq = 1;
        if (last != null && last.getTakeNo() != null && last.getTakeNo().length() > prefix.length()) {
            try {
                seq = Integer.parseInt(last.getTakeNo().substring(prefix.length())) + 1;
            } catch (NumberFormatException e) {
                log.warn("[nextTakeNo][单号后缀非数字，重置序号] takeNo={}", last.getTakeNo());
            }
        }
        if (seq > 9999) {
            // 4 位序号用完了。与其生成 5 位破坏格式，不如让人知道当天的量已经超出设计
            log.error("[nextTakeNo][当日盘点单号已用尽] prefix={}", prefix);
            throw exception(STOCK_TAKE_NO_CONFLICT);
        }
        return prefix + String.format("%04d", seq);
    }

    // ==================== 查询 ====================

    @Override
    public PageResult<StockTakeRespVO> getTakePage(StockTakePageReqVO reqVO) {
        // v1.1.2：列表按仓库锚点部门范围收束；SELF 按经办人收窄，不能退化成整部门子树
        DeptScopeUtils.RawScope scope = DeptScopeUtils.resolveRawScope();
        PageResult<StockTakeDO> page = takeMapper.selectPage(reqVO,
                scope.deptIds(), scope.ownerId(), scope.selfOnly());
        PageResult<StockTakeRespVO> result = BeanUtils.toBean(page, StockTakeRespVO.class);
        fillHead(page.getList(), result.getList());
        return result;
    }

    @Override
    public StockTakeRespVO getTake(Long id) {
        StockTakeDO take = validateTake(id);
        StockTakeRespVO vo = BeanUtils.toBean(take, StockTakeRespVO.class);
        fillHead(List.of(take), List.of(vo));

        List<StockTakeItemDO> items = itemMapper.selectListByTakeId(id);
        List<StockTakeItemRespVO> itemVOs = BeanUtils.toBean(items, StockTakeItemRespVO.class);
        fillProduct(items, itemVOs);
        vo.setItems(itemVOs);
        return vo;
    }

    // ==================== 录入实盘数 ====================

    /**
     * 批量录入实盘数量
     *
     * 差异与差异金额在这一步就算好并落库，而不是审核时再算：
     *   盘点现场看到的差异（和仓管员一起确认过的）必须留痕，
     *   审核时成本价可能已经被别的入库改过，那时再算金额就和现场看到的不是一回事。
     *
     * 草稿在这里顺带进入「盘点中」：录入第一个数字就说明人已经在盘了，
     * 没必要再让仓管员多点一次「开始盘点」。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveActualQty(StockTakeQtySaveReqVO reqVO) {
        // 加行锁：与审核/提交/作废串行，避免审核读到一半旧明细
        StockTakeDO take = validateTakeForUpdate(reqVO.getTakeId());
        ensureEditable(take);

        // 一次把明细查全，按 id 索引：一单上百行，逐行 selectById 就是上百次往返
        Map<Long, StockTakeItemDO> itemMap = itemMapper.selectListByTakeId(take.getId()).stream()
                .collect(Collectors.toMap(StockTakeItemDO::getId, Function.identity(), (a, b) -> a));

        for (StockTakeQtySaveReqVO.Item row : reqVO.getItems()) {
            StockTakeItemDO item = row.getItemId() == null ? null : itemMap.get(row.getItemId());
            if (item == null) {
                throw exception(STOCK_TAKE_ITEM_NOT_EXISTS, String.valueOf(row.getItemId()));
            }
            if (!Objects.equals(item.getTakeId(), take.getId())) {
                throw exception(STOCK_TAKE_ITEM_NOT_IN_TAKE, row.getItemId(), take.getId());
            }
            int actualQty = nvl(row.getActualQty());
            if (row.getActualQty() == null || actualQty < 0) {
                throw exception(STOCK_TAKE_ACTUAL_QTY_INVALID);
            }
            int diffQty = actualQty - nvl(item.getBookQty());

            StockTakeItemDO updateObj = new StockTakeItemDO();
            updateObj.setId(item.getId());
            updateObj.setActualQty(actualQty);
            updateObj.setDiffQty(diffQty);
            updateObj.setDiffAmount(amountOf(diffQty, item.getCostPrice()));
            // remark 为空时不动原值（updateById 会忽略 null），避免「只改数量」把行备注冲掉
            if (row.getRemark() != null) {
                updateObj.setRemark(clip(row.getRemark(), REMARK_MAX_LENGTH));
            }
            itemMapper.updateById(updateObj);
        }

        refreshTotals(take);

        if (Objects.equals(take.getStatus(), STATUS_DRAFT)) {
            StockTakeDO statusUpdate = new StockTakeDO();
            statusUpdate.setId(take.getId());
            statusUpdate.setStatus(STATUS_COUNTING);
            takeMapper.updateById(statusUpdate);
        }
    }

    /**
     * 重算合计并写回主表
     *
     * 差异金额按「盘盈加、盘亏也记正数」分开累计：一张单里盈亏都有时，
     * 混成一个净额会显示 0，看板上等于什么都没盘出来。
     */
    private void refreshTotals(StockTakeDO take) {
        List<StockTakeItemDO> items = itemMapper.selectListByTakeId(take.getId());
        int bookTotal = 0;
        int actualTotal = 0;
        int profitQty = 0;
        int lossQty = 0;
        BigDecimal profitAmount = ZERO;
        BigDecimal lossAmount = ZERO;
        for (StockTakeItemDO item : items) {
            bookTotal += nvl(item.getBookQty());
            if (item.getActualQty() == null) {
                continue;
            }
            actualTotal += item.getActualQty();
            int diff = nvl(item.getDiffQty());
            BigDecimal amount = item.getDiffAmount() == null ? ZERO : item.getDiffAmount();
            if (diff > 0) {
                profitQty += diff;
                profitAmount = profitAmount.add(amount);
            } else if (diff < 0) {
                lossQty += -diff;
                lossAmount = lossAmount.add(amount.abs());
            }
        }

        StockTakeDO updateObj = new StockTakeDO();
        updateObj.setId(take.getId());
        updateObj.setItemCount(items.size());
        updateObj.setBookQtyTotal(bookTotal);
        updateObj.setActualQtyTotal(actualTotal);
        updateObj.setProfitQtyTotal(profitQty);
        updateObj.setLossQtyTotal(lossQty);
        updateObj.setProfitAmount(profitAmount);
        updateObj.setLossAmount(lossAmount);
        takeMapper.updateById(updateObj);

        // 回写到内存对象，同一个事务里后面的逻辑读的是最新值
        take.setItemCount(items.size());
        take.setBookQtyTotal(bookTotal);
        take.setActualQtyTotal(actualTotal);
        take.setProfitQtyTotal(profitQty);
        take.setLossQtyTotal(lossQty);
        take.setProfitAmount(profitAmount);
        take.setLossAmount(lossAmount);
    }

    // ==================== 状态流转 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitTake(Long id) {
        StockTakeDO take = validateTakeForUpdate(id);
        ensureStatus(take, Set.of(STATUS_COUNTING), "提交审核");

        // 漏录的行审核时会保持账面值，等于「没盘却算盘过了」——
        // 盘点表最怕的就是这种「看起来盘完了」的假完整
        Long uncounted = itemMapper.selectCountUncounted(id);
        if (uncounted != null && uncounted > 0) {
            throw exception(STOCK_TAKE_ACTUAL_QTY_MISSING, uncounted);
        }

        StockTakeDO updateObj = new StockTakeDO();
        updateObj.setId(id);
        updateObj.setStatus(STATUS_PENDING_AUDIT);
        updateObj.setSubmitTime(LocalDateTime.now());
        takeMapper.updateById(updateObj);
    }

    /**
     * 审核：先条件占位状态，再按「审核时账面」重算差异并逐行落账
     *
     * 状态必须**先**抢：待审核 → 已审核 用条件更新，抢不到就整单放弃。
     * 靠 Java 里的 ensureStatus 是挡不住的 —— 两个人同时点审核都读到「待审核」，
     * 都通过校验、各把差异落一遍账，盘点单却只记录一次审核。
     *
     * 差异在**这里**重算（实盘 - 当前余额），不读 stock_take_item.diff_qty：
     * 那个值是录实盘数那天按建单快照算出来的，盘点期间只要有人出入库就已经过期了。
     * book_qty / diff_qty 依旧保留原值不动 —— 它们是「现场盘出来的差异」，审计要用；
     * 实际落账量由本方法重算并记进流水备注与日志（见类注释里的推演）。
     *
     * 落账本身仍在同一个事务里：任何一行失败整个事务回滚（含那条占位 UPDATE），
     * 状态不会变成「已审核」，也不会出现「一半的差异入了账」。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveTake(Long id, String auditRemark) {
        // 与录入侧同一把行锁：拿到锁后再读明细，读到的一定是录入方已提交的最终值
        StockTakeDO take = validateTakeForUpdate(id);
        ensureStatus(take, Set.of(STATUS_PENDING_AUDIT), "审核");
        if (takeMapper.updateStatusIfMatch(id, STATUS_PENDING_AUDIT, STATUS_APPROVED) == 0) {
            StockTakeDO latest = takeMapper.selectById(id);
            throw exception(STOCK_TAKE_STATUS_FORBIDDEN,
                    statusLabel(latest == null ? null : latest.getStatus()), "审核");
        }

        List<StockTakeItemDO> items = itemMapper.selectListByTakeId(id);
        long uncounted = items.stream().filter(item -> item.getActualQty() == null).count();
        if (uncounted > 0) {
            throw exception(STOCK_TAKE_ACTUAL_QTY_MISSING, uncounted);
        }

        int appliedRows = 0;
        int missingBalanceRows = 0;
        int appliedProfitQty = 0;
        int appliedLossQty = 0;
        for (StockTakeItemDO item : items) {
            int actualQty = nvl(item.getActualQty());
            // 账面基准取「审核这一刻」的余额：建单快照 book_qty 期间不会更新，
            // 拿它算差异会把盘点期间已经发生过的出入库再算一遍（见类注释）
            StockBalanceDO balance = stockBalanceMapper.selectByUnique(
                    item.getWarehouseId(), item.getProductId(), item.getBatchNo());
            int bookQtyNow = balance == null ? 0 : nvl(balance.getQuantity());
            if (balance == null) {
                // 没有余额行等价于账面 0：盘盈由 changeStock 顺手建行，实盘 0 则无需落账
                missingBalanceRows++;
            }
            int diff = actualQty - bookQtyNow;
            if (diff == 0) {
                continue;
            }
            String adjustRemark = "盘点 " + take.getTakeNo() + (diff > 0 ? " 盘盈" : " 盘亏")
                    + Math.abs(diff) + " 件";
            // 审核时账面 != 建单快照，说明盘点期间有过出入库：两个账面数都写进流水备注，
            // 否则事后只看到「盘盈 N 件」，没人能解释 N 是怎么来的
            int bookQtySnapshot = nvl(item.getBookQty());
            if (bookQtyNow != bookQtySnapshot) {
                adjustRemark = adjustRemark + "（账面快照 " + bookQtySnapshot + " → 审核时 " + bookQtyNow + "）";
                log.info("[approveTake][{} 审核时账面与建单快照不一致，差异按当前余额重算] productId={}, "
                                + "batchNo={}, 账面快照={}, 审核时账面={}, 实盘={}, 建单差异={}, 落账差异={}",
                        take.getTakeNo(), item.getProductId(), item.getBatchNo(),
                        bookQtySnapshot, bookQtyNow, actualQty, nvl(item.getDiffQty()), diff);
            }
            // 唯一写库存的入口：内部仍是 changeStock（校验 + 原子加减 + 流水一次完成）
            stockService.stockTakeAdjust(item.getWarehouseId(), item.getProductId(), item.getBatchNo(),
                    diff, item.getCostPrice(), take.getTakeNo(), adjustRemark);
            if (diff > 0) {
                appliedProfitQty += diff;
            } else {
                appliedLossQty += -diff;
            }
            appliedRows++;
        }

        // 状态已由上面的条件更新占位成「已审核」，这里只补审核人/时间/备注
        StockTakeDO updateObj = new StockTakeDO();
        updateObj.setId(id);
        updateObj.setAuditorId(SecurityFrameworkUtils.getLoginUserId());
        updateObj.setAuditTime(LocalDateTime.now());
        updateObj.setAuditRemark(clip(auditRemark, REMARK_MAX_LENGTH));
        takeMapper.updateById(updateObj);

        log.info("[approveTake][盘点单 {} 审核通过，{} 行差异已落账，落账盘盈 {} / 盘亏 {}；"
                        + "明细账面合计 {} / 实盘合计 {}；无余额行 {} 条]",
                take.getTakeNo(), appliedRows, appliedProfitQty, appliedLossQty,
                take.getBookQtyTotal(), take.getActualQtyTotal(), missingBalanceRows);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelTake(Long id, String reason) {
        StockTakeDO take = validateTakeForUpdate(id);
        // 已审核不允许作废：差异已经写进流水、改了余额，作废只会留下「查不到单据的库存变动」
        ensureStatus(take, CANCELLABLE_STATUS, "作废");

        // 与审核抢同一行：审核正在落账时，这条作废必须失败。
        // 否则会在对方提交后把状态盖成「已作废」—— 差异已落账、单据却作废，且没有任何入口能退回。
        if (takeMapper.updateStatusIfMatch(id, take.getStatus(), STATUS_CANCELLED) == 0) {
            StockTakeDO latest = takeMapper.selectById(id);
            throw exception(STOCK_TAKE_STATUS_FORBIDDEN,
                    statusLabel(latest == null ? null : latest.getStatus()), "作废");
        }

        StockTakeDO updateObj = new StockTakeDO();
        updateObj.setId(id);
        updateObj.setAuditRemark(clip(reason, REMARK_MAX_LENGTH));
        takeMapper.updateById(updateObj);
    }

    // ==================== 私有方法 ====================

    private StockTakeDO validateTake(Long id) {
        StockTakeDO take = id == null ? null : takeMapper.selectById(id);
        if (take == null) {
            throw exception(STOCK_TAKE_NOT_EXISTS);
        }
        assertTakeDept(take);
        return take;
    }

    /** 与审核/录入共用同一把行锁：见 StockTakeMapper#selectByIdForUpdate */
    private StockTakeDO validateTakeForUpdate(Long id) {
        StockTakeDO take = takeMapper.selectByIdForUpdate(id);
        if (take == null) {
            throw exception(STOCK_TAKE_NOT_EXISTS);
        }
        assertTakeDept(take);
        return take;
    }

    /** v1.1.2：锚点为仓库所属门店，跨门店拦截走 STOCK_TAKE_DEPT_NO_PERMISSION */
    private void assertTakeDept(StockTakeDO take) {
        WarehouseDO warehouse = take.getWarehouseId() == null ? null : warehouseService.getWarehouse(take.getWarehouseId());
        Long deptId = warehouse == null ? null : warehouse.getDeptId();
        try {
            DeptScopeUtils.assertSameDept(deptId);
        } catch (IllegalArgumentException e) {
            throw exception(STOCK_TAKE_DEPT_NO_PERMISSION);
        }
    }

    /** 已审核是终态，单独给一句解释，不然「当前状态为已审核，不能修改实盘数」信息量还不够 */
    private void ensureEditable(StockTakeDO take) {
        if (Objects.equals(take.getStatus(), STATUS_APPROVED)) {
            throw exception(STOCK_TAKE_APPROVED_IMMUTABLE);
        }
        ensureStatus(take, EDITABLE_STATUS, "修改实盘数量");
    }

    private void ensureStatus(StockTakeDO take, Set<Integer> allowed, String action) {
        Integer status = take.getStatus();
        if (status == null || !allowed.contains(status)) {
            throw exception(STOCK_TAKE_STATUS_FORBIDDEN, statusLabel(status), action);
        }
    }

    private static String statusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return STATUS_LABELS.getOrDefault(status, "未知(" + status + ")");
    }

    /** 差异金额 = 差异数量 * 成本价，保留 2 位（列是 NUMERIC(12,2)） */
    private static BigDecimal amountOf(int diffQty, BigDecimal costPrice) {
        if (diffQty == 0) {
            return ZERO;
        }
        BigDecimal cost = costPrice == null ? ZERO : costPrice;
        return cost.multiply(BigDecimal.valueOf(diffQty)).setScale(2, RoundingMode.HALF_UP);
    }

    /** 列表头字段：仓库名、经办人、审核人一次查完（不在循环里逐条查） */
    private void fillHead(List<StockTakeDO> takes, List<StockTakeRespVO> vos) {
        if (takes.isEmpty() || vos.isEmpty()) {
            return;
        }
        Map<Long, String> warehouseNames = warehouseService.getWarehouseList().stream()
                .collect(Collectors.toMap(warehouse -> warehouse.getId(), warehouse -> warehouse.getName(),
                        (a, b) -> a));
        Set<Long> userIds = takes.stream()
                .flatMap(row -> Stream.of(row.getOperatorId(), row.getAuditorId()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, AdminUserRespDTO> users = getUserMap(userIds);

        for (int i = 0; i < takes.size(); i++) {
            StockTakeDO take = takes.get(i);
            StockTakeRespVO vo = vos.get(i);
            vo.setWarehouseName(warehouseNames.get(take.getWarehouseId()));
            vo.setStatusLabel(statusLabel(take.getStatus()));
            AdminUserRespDTO operator = take.getOperatorId() == null ? null : users.get(take.getOperatorId());
            if (operator != null) {
                vo.setOperatorName(operator.getNickname());
            }
            AdminUserRespDTO auditor = take.getAuditorId() == null ? null : users.get(take.getAuditorId());
            if (auditor != null) {
                vo.setAuditorName(auditor.getNickname());
            }
        }
    }

    /** 明细补产品名/型号/单位：一次 IN 查询，避免逐行查产品 */
    private void fillProduct(List<StockTakeItemDO> items, List<StockTakeItemRespVO> vos) {
        if (items.isEmpty() || vos.isEmpty()) {
            return;
        }
        Set<Long> productIds = items.stream().map(StockTakeItemDO::getProductId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, ProductDO> products = loadProducts(productIds);
        for (int i = 0; i < items.size(); i++) {
            ProductDO product = products.get(items.get(i).getProductId());
            if (product == null) {
                continue;
            }
            vos.get(i).setProductName(product.getName());
            vos.get(i).setProductModel(product.getModel());
            vos.get(i).setProductUnit(product.getUnit());
        }
    }

    private Map<Long, ProductDO> loadProducts(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, ProductDO> result = new LinkedHashMap<>();
        for (ProductDO product : productMapper.selectList(
                new LambdaQueryWrapperX<ProductDO>().in(ProductDO::getId, productIds))) {
            result.putIfAbsent(product.getId(), product);
        }
        return result;
    }

    private Map<Long, AdminUserRespDTO> getUserMap(Set<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return adminUserApi.getUserMap(userIds);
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
