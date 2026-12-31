/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockChangeReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockProjectOutItemRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockProjectOutPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockProjectOutRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockProjectOutSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnShipReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockBalanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockProjectOutDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockProjectOutItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockSnLogDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockBalanceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockProjectOutItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockProjectOutMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockSnLogMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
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
 * 项目出货单 Service 实现
 *
 * 与销售单同一套骨架（取号 + 状态机 + 逐行 stockOut + 整单回滚），
 * 两处关键差异：
 *   1) 明细没有单价，成本是**出库瞬间**从 stock_balance.cost_price 抄下来的快照；
 *   2) 明细带施工阶段，供项目按阶段归集成本。
 *
 * 为什么成本一定要快照：
 *   出货后下一批货入库会重算加权成本。若明细不存快照、显示时回查余额，
 *   三个月前那张出货单的成本会跟着今天的入库价天天变，项目核算永远结不了账。
 */
@Service
@Validated
@Slf4j
public class StockProjectOutServiceImpl implements StockProjectOutService {

    private static final String OUT_NO_PREFIX = "XM";
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final int OUT_NO_MAX_ATTEMPTS = 3;
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final int REMARK_MAX_LENGTH = 255;
    private static final int STAGE_MAX_LENGTH = 64;

    private static final Map<Integer, String> STATUS_LABELS = Map.of(
            STATUS_DRAFT, "草稿",
            STATUS_PENDING_OUT, "待出货",
            STATUS_OUT, "已出货");

    @Resource
    private StockProjectOutMapper projectOutMapper;
    @Resource
    private StockProjectOutItemMapper projectOutItemMapper;
    @Resource
    private StockSnLogMapper stockSnLogMapper;
    @Resource
    private StockBalanceMapper stockBalanceMapper;
    @Resource
    private ProjectMapper projectMapper;
    @Resource
    private ProductMapper productMapper;
    @Resource
    private WarehouseService warehouseService;
    @Resource
    private StockService stockService;
    @Resource
    private StockSnService stockSnService;
    @Resource
    private PlatformTransactionManager transactionManager;

    // ==================== 新建 / 修改 ====================

    @Override
    public Long createProjectOut(StockProjectOutSaveReqVO reqVO) {
        ProjectDO project = validateProject(reqVO.getProjectId());
        warehouseService.validateWarehouseExists(reqVO.getWarehouseId());
        List<StockProjectOutItemDO> items = buildItems(reqVO);

        StockProjectOutDO out = new StockProjectOutDO();
        applyHead(out, reqVO, project, items);
        out.setStatus(STATUS_DRAFT);

        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (int attempt = 1; ; attempt++) {
            try {
                return template.execute(status -> {
                    out.setOutNo(nextOutNo());
                    projectOutMapper.insert(out);
                    for (StockProjectOutItemDO item : items) {
                        item.setOutId(out.getId());
                        projectOutItemMapper.insert(item);
                    }
                    log.info("[createProjectOut][项目出货单 {} 创建成功，项目={}，明细 {} 行]",
                            out.getOutNo(), project.getName(), items.size());
                    return out.getId();
                });
            } catch (DuplicateKeyException e) {
                if (attempt >= OUT_NO_MAX_ATTEMPTS) {
                    log.error("[createProjectOut][出货单号连续 {} 次冲突] outNo={}", attempt, out.getOutNo());
                    throw exception(PROJECT_OUT_NO_CONFLICT);
                }
                log.warn("[createProjectOut][出货单号冲突，重试第 {} 次] outNo={}", attempt, out.getOutNo());
                out.setId(null);
                out.setOutNo(null);
                items.forEach(item -> item.setOutId(null));
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProjectOut(StockProjectOutSaveReqVO reqVO) {
        if (reqVO.getId() == null) {
            throw exception(PROJECT_OUT_NOT_EXISTS);
        }
        StockProjectOutDO out = validateOut(reqVO.getId());
        // 只有草稿能改：待出货之后改明细，等于让仓库照旧单发错货
        if (!Objects.equals(out.getStatus(), STATUS_DRAFT)) {
            throw exception(PROJECT_OUT_STATUS_FORBIDDEN, statusLabel(out.getStatus()), "修改");
        }
        ProjectDO project = validateProject(reqVO.getProjectId());
        warehouseService.validateWarehouseExists(reqVO.getWarehouseId());
        List<StockProjectOutItemDO> items = buildItems(reqVO);

        StockProjectOutDO updateObj = new StockProjectOutDO();
        updateObj.setId(out.getId());
        applyHead(updateObj, reqVO, project, items);
        projectOutMapper.updateById(updateObj);

        projectOutItemMapper.deleteByOutId(out.getId());
        for (StockProjectOutItemDO item : items) {
            item.setOutId(out.getId());
            projectOutItemMapper.insert(item);
        }
    }

    /**
     * 表头与明细组装
     *
     * 草稿阶段成本列一律 0：此时还没有出库，余额上的成本随时会变，
     * 提前抄一个「现在的成本」只会让人误以为这就是最终成本。成本只在出货那一刻落定。
     */
    private void applyHead(StockProjectOutDO out, StockProjectOutSaveReqVO reqVO,
                           ProjectDO project, List<StockProjectOutItemDO> items) {
        out.setProjectId(project.getId());
        out.setProjectName(project.getName());
        out.setWarehouseId(reqVO.getWarehouseId());
        out.setReceiverName(clip(reqVO.getReceiverName(), STAGE_MAX_LENGTH));
        out.setItemCount(items.size());
        out.setTotalQty(items.stream().mapToInt(row -> nvl(row.getQuantity())).sum());
        out.setTotalCostAmount(items.stream()
                .map(row -> row.getAmount() == null ? ZERO : row.getAmount())
                .reduce(ZERO, BigDecimal::add));
        out.setRemark(clip(reqVO.getRemark(), REMARK_MAX_LENGTH));
    }

    private List<StockProjectOutItemDO> buildItems(StockProjectOutSaveReqVO reqVO) {
        if (reqVO.getItems() == null || reqVO.getItems().isEmpty()) {
            throw exception(PROJECT_OUT_ITEM_EMPTY);
        }
        List<StockProjectOutItemDO> items = new ArrayList<>(reqVO.getItems().size());
        for (StockProjectOutSaveReqVO.Item row : reqVO.getItems()) {
            StockProjectOutItemDO item = new StockProjectOutItemDO();
            item.setProductId(row.getProductId());
            item.setBatchNo(trimToNull(row.getBatchNo()));
            item.setQuantity(nvl(row.getQuantity()));
            item.setCostPrice(ZERO);
            item.setAmount(ZERO);
            item.setStageName(clip(row.getStageName(), STAGE_MAX_LENGTH));
            item.setRemark(clip(row.getRemark(), REMARK_MAX_LENGTH));
            items.add(item);
        }
        return items;
    }

    // ==================== 查询 ====================

    @Override
    public PageResult<StockProjectOutRespVO> getProjectOutPage(StockProjectOutPageReqVO reqVO) {
        // v1.1.2：列表按锚点部门范围收束；SELF 按经办人收窄，不能退化成整部门子树
        DeptScopeUtils.RawScope scope = DeptScopeUtils.resolveRawScope();
        PageResult<StockProjectOutDO> page = projectOutMapper.selectPage(reqVO,
                scope.deptIds(), scope.ownerId(), scope.selfOnly());
        PageResult<StockProjectOutRespVO> result = BeanUtils.toBean(page, StockProjectOutRespVO.class);
        fillHead(page.getList(), result.getList());
        return result;
    }

    @Override
    public StockProjectOutRespVO getProjectOut(Long id) {
        StockProjectOutDO out = validateOut(id);
        StockProjectOutRespVO vo = BeanUtils.toBean(out, StockProjectOutRespVO.class);
        fillHead(List.of(out), List.of(vo));

        List<StockProjectOutItemDO> items = projectOutItemMapper.selectListByOutId(id);
        List<StockProjectOutItemRespVO> itemVOs = BeanUtils.toBean(items, StockProjectOutItemRespVO.class);
        fillProduct(items, itemVOs);
        fillSnCodes(out.getOutNo(), itemVOs);
        vo.setItems(itemVOs);
        vo.setStageCosts(summarizeByStage(items));
        return vo;
    }

    /** 按施工阶段汇总成本：项目成本核算直接看这段，不用自己再分组 */
    private List<StockProjectOutRespVO.StageCost> summarizeByStage(List<StockProjectOutItemDO> items) {
        Map<String, StockProjectOutRespVO.StageCost> byStage = new LinkedHashMap<>();
        for (StockProjectOutItemDO item : items) {
            String stage = item.getStageName() == null || item.getStageName().isBlank()
                    ? "未填阶段" : item.getStageName();
            StockProjectOutRespVO.StageCost row = byStage.computeIfAbsent(stage, key -> {
                StockProjectOutRespVO.StageCost created = new StockProjectOutRespVO.StageCost();
                created.setStageName(stage);
                created.setQuantity(0);
                created.setAmount(ZERO);
                return created;
            });
            row.setQuantity(row.getQuantity() + nvl(item.getQuantity()));
            row.setAmount(row.getAmount().add(item.getAmount() == null ? ZERO : item.getAmount()));
        }
        return new ArrayList<>(byStage.values());
    }

    // ==================== 状态流转 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitProjectOut(Long id) {
        StockProjectOutDO out = validateOut(id);
        if (!Objects.equals(out.getStatus(), STATUS_DRAFT)) {
            throw exception(PROJECT_OUT_STATUS_FORBIDDEN, statusLabel(out.getStatus()), "提交");
        }
        List<StockProjectOutItemDO> items = projectOutItemMapper.selectListByOutId(id);
        if (items.isEmpty()) {
            throw exception(PROJECT_OUT_ITEM_EMPTY);
        }
        // 与出货抢同一行状态：并发提交时只有一笔能占位成功，避免锁定数量翻倍
        if (projectOutMapper.updateStatusIfMatch(id, STATUS_DRAFT, STATUS_PENDING_OUT) == 0) {
            StockProjectOutDO latest = projectOutMapper.selectById(id);
            throw exception(PROJECT_OUT_STATUS_FORBIDDEN,
                    statusLabel(latest == null ? null : latest.getStatus()), "提交");
        }

        // 待出货即预占；任一行失败整单回滚（状态回到草稿，锁也一起撤销）
        Map<Long, ProductDO> products = loadProducts(items.stream()
                .map(StockProjectOutItemDO::getProductId).filter(Objects::nonNull).collect(Collectors.toSet()));
        for (int i = 0; i < items.size(); i++) {
            StockProjectOutItemDO item = items.get(i);
            try {
                stockService.lockStock(out.getWarehouseId(), item.getProductId(), item.getBatchNo(),
                        nvl(item.getQuantity()));
            } catch (ServiceException e) {
                throw exception(PROJECT_OUT_LOCK_FAILED, i + 1,
                        productName(products, item.getProductId()), e.getMessage());
            }
        }
    }

    /**
     * 出货：条件占位状态 → 逐行取成本快照 + stockOut → 回写出货时间
     *
     * 每行的顺序是「取成本快照 → stockOut → 写回快照 → 校验 SN」：
     *   成本必须在 stockOut **之前**读，因为出库本身不改成本、但别的事务可能同时在入库改成本；
     *   读到的必须是这行货真正出库那一刻的余额成本。
     *   写回明细放在 stockOut 之后、事务提交之前，任何一步失败整单回滚，不会留下半截成本。
     *
     * 状态必须**先**占位：待出货 → 已出货用条件更新抢，抢不到就整单放弃。
     * 双击或两人同时点，靠 Java 里那次状态判断是挡不住的 —— 两边都读到「待出货」，
     * 都通过校验、各扣一遍库存，单据状态却只落一次。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void shipProjectOut(Long id, List<StockSnShipReqVO> snItems) {
        StockProjectOutDO out = validateOut(id);
        if (!Objects.equals(out.getStatus(), STATUS_PENDING_OUT)) {
            throw exception(PROJECT_OUT_STATUS_FORBIDDEN, statusLabel(out.getStatus()), "出货");
        }
        if (projectOutMapper.updateStatusIfMatch(id, STATUS_PENDING_OUT, STATUS_OUT) == 0) {
            StockProjectOutDO latest = projectOutMapper.selectById(id);
            throw exception(PROJECT_OUT_STATUS_FORBIDDEN,
                    statusLabel(latest == null ? null : latest.getStatus()), "出货");
        }

        List<StockProjectOutItemDO> items = projectOutItemMapper.selectListByOutId(id);
        if (items.isEmpty()) {
            throw exception(PROJECT_OUT_ITEM_EMPTY);
        }
        Map<Long, List<String>> snByItem = toSnMap(snItems);
        Map<Long, ProductDO> products = loadProducts(items.stream()
                .map(StockProjectOutItemDO::getProductId).filter(Objects::nonNull).collect(Collectors.toSet()));

        BigDecimal totalCost = ZERO;
        for (int i = 0; i < items.size(); i++) {
            StockProjectOutItemDO item = items.get(i);
            int rowNo = i + 1;
            String productName = productName(products, item.getProductId());
            String lineLabel = "第 " + rowNo + " 行（" + productName + "）";

            // 成本快照：此刻该「仓库 + 产品 + 批次」的加权成本
            BigDecimal costPrice = currentCostPrice(out.getWarehouseId(), item.getProductId(), item.getBatchNo());

            // 先释放提交时的预占，再出库：库存原子 SQL 的下限是 locked_qty
            stockService.unlockStock(out.getWarehouseId(), item.getProductId(), item.getBatchNo(),
                    nvl(item.getQuantity()));
            try {
                stockService.stockOut(buildChangeReq(out, item));
            } catch (ServiceException e) {
                throw exception(PROJECT_OUT_FAILED, rowNo, productName, e.getMessage());
            }

            BigDecimal amount = costPrice.multiply(BigDecimal.valueOf(nvl(item.getQuantity())))
                    .setScale(2, RoundingMode.HALF_UP);
            StockProjectOutItemDO itemUpdate = new StockProjectOutItemDO();
            itemUpdate.setId(item.getId());
            itemUpdate.setCostPrice(costPrice);
            itemUpdate.setAmount(amount);
            projectOutItemMapper.updateById(itemUpdate);
            totalCost = totalCost.add(amount);

            stockSnService.outbound(out.getWarehouseId(), item.getProductId(), nvl(item.getQuantity()),
                    snByItem.get(item.getId()), out.getOutNo(), StockSnService.OUT_TYPE_PROJECT,
                    null, out.getProjectId(), lineLabel);
        }

        // 状态已在上面条件占位成「已出货」，这里补出货时间、经办人与成本合计
        StockProjectOutDO updateObj = new StockProjectOutDO();
        updateObj.setId(id);
        updateObj.setOutTime(LocalDateTime.now());
        updateObj.setOutOperatorId(SecurityFrameworkUtils.getLoginUserId());
        updateObj.setTotalCostAmount(totalCost);
        projectOutMapper.updateById(updateObj);

        log.info("[shipProjectOut][项目出货单 {} 已出货，{} 行，成本合计 {}]", out.getOutNo(), items.size(), totalCost);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteProjectOut(Long id) {
        StockProjectOutDO out = validateOut(id);
        if (!Objects.equals(out.getStatus(), STATUS_DRAFT)) {
            throw exception(PROJECT_OUT_STATUS_FORBIDDEN, statusLabel(out.getStatus()), "删除");
        }
        projectOutItemMapper.deleteByOutId(id);
        projectOutMapper.deleteById(id);
    }

    // ==================== 取号 ====================

    /** 出货单号：XM + yyyyMMdd + 4 位当日序号，唯一索引 + 短事务重试兜并发 */
    private String nextOutNo() {
        String prefix = OUT_NO_PREFIX + LocalDate.now().format(DATE_FMT);
        StockProjectOutDO last = projectOutMapper.selectLastByOutNoPrefix(prefix);
        int seq = 1;
        if (last != null && last.getOutNo() != null && last.getOutNo().length() > prefix.length()) {
            try {
                seq = Integer.parseInt(last.getOutNo().substring(prefix.length())) + 1;
            } catch (NumberFormatException e) {
                log.warn("[nextOutNo][单号后缀非数字，重置序号] outNo={}", last.getOutNo());
            }
        }
        if (seq > 9999) {
            log.error("[nextOutNo][当日出货单号已用尽] prefix={}", prefix);
            throw exception(PROJECT_OUT_NO_CONFLICT);
        }
        return prefix + String.format("%04d", seq);
    }

    // ==================== 私有方法 ====================

    private StockProjectOutDO validateOut(Long id) {
        StockProjectOutDO out = id == null ? null : projectOutMapper.selectById(id);
        if (out == null) {
            throw exception(PROJECT_OUT_NOT_EXISTS);
        }
        // v1.1.2：锚点为关联项目所属门店，跨门店拦截走 PROJECT_OUT_DEPT_NO_PERMISSION
        ProjectDO project = out.getProjectId() == null ? null : projectMapper.selectById(out.getProjectId());
        try {
            // 空 projectId / 项目不存在时按空部门处理：非 ALL 一律拒绝，避免跳过锚点直读他店单据
            DeptScopeUtils.assertSameDept(project == null ? null : project.getDeptId());
        } catch (IllegalArgumentException e) {
            throw exception(PROJECT_OUT_DEPT_NO_PERMISSION);
        }
        return out;
    }

    private ProjectDO validateProject(Long projectId) {
        ProjectDO project = projectId == null ? null : projectMapper.selectById(projectId);
        if (project == null) {
            throw exception(PROJECT_OUT_PROJECT_NOT_EXISTS);
        }
        return project;
    }

    /**
     * 当前加权成本
     *
     * 余额行不存在时返回 0：这行的库存本来就不够，紧接着的 stockOut 会报「库存不足」，
     * 真正的错误原因由那一句给出，这里不必抢先报一个更含糊的错。
     */
    private BigDecimal currentCostPrice(Long warehouseId, Long productId, String batchNo) {
        StockBalanceDO balance = stockBalanceMapper.selectByUnique(warehouseId, productId, batchNo);
        if (balance == null || balance.getCostPrice() == null) {
            return ZERO;
        }
        return balance.getCostPrice();
    }

    private StockChangeReqVO buildChangeReq(StockProjectOutDO out, StockProjectOutItemDO item) {
        StockChangeReqVO req = new StockChangeReqVO();
        req.setWarehouseId(out.getWarehouseId());
        req.setProductId(item.getProductId());
        req.setBatchNo(item.getBatchNo());
        req.setQuantity(item.getQuantity());
        req.setBizNo(out.getOutNo());
        // 复用「项目」来源类型：语义就是「记到项目」，流水页按来源筛能一次捞出全部项目用料
        req.setSourceType(StockService.SOURCE_TYPE_PROJECT);
        req.setRemark("项目出货 " + out.getOutNo()
                + (item.getStageName() == null || item.getStageName().isBlank() ? "" : " · " + item.getStageName()));
        return req;
    }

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

    private void fillHead(List<StockProjectOutDO> outs, List<StockProjectOutRespVO> vos) {
        if (outs.isEmpty() || vos.isEmpty()) {
            return;
        }
        Map<Long, String> warehouseNames = warehouseService.getWarehouseList().stream()
                .collect(Collectors.toMap(warehouse -> warehouse.getId(), warehouse -> warehouse.getName(),
                        (a, b) -> a));
        for (int i = 0; i < outs.size(); i++) {
            StockProjectOutDO out = outs.get(i);
            StockProjectOutRespVO vo = vos.get(i);
            vo.setWarehouseName(warehouseNames.get(out.getWarehouseId()));
            vo.setStatusLabel(statusLabel(out.getStatus()));
        }
    }

    private void fillProduct(List<StockProjectOutItemDO> items, List<StockProjectOutItemRespVO> vos) {
        if (items.isEmpty() || vos.isEmpty()) {
            return;
        }
        Map<Long, ProductDO> products = loadProducts(items.stream()
                .map(StockProjectOutItemDO::getProductId).filter(Objects::nonNull).collect(Collectors.toSet()));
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

    /** 与销售单同一套重放逻辑：SN 台账不记明细行 id，按「产品 + 行序」各领自己数量的码 */
    private void fillSnCodes(String outNo, List<StockProjectOutItemRespVO> itemVOs) {
        List<StockSnLogDO> rows = stockSnLogMapper.selectListByOutBizNo(outNo);
        if (rows.isEmpty()) {
            return;
        }
        Map<Long, List<String>> codesByProduct = rows.stream()
                .filter(row -> row.getSnCode() != null)
                .collect(Collectors.groupingBy(StockSnLogDO::getProductId,
                        Collectors.mapping(StockSnLogDO::getSnCode, Collectors.toList())));
        for (StockProjectOutItemRespVO vo : itemVOs) {
            List<String> pool = codesByProduct.get(vo.getProductId());
            if (pool == null || pool.isEmpty()) {
                continue;
            }
            int take = Math.min(nvl(vo.getQuantity()), pool.size());
            vo.setSnCodes(new ArrayList<>(pool.subList(0, take)));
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
