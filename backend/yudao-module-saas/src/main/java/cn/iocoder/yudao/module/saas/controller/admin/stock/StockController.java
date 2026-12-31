/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockBalanceCheckRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockBalanceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockCapitalRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockChangeReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockFlowRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockBalanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockFlowDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.WarehouseDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.service.stock.StockService;
import cn.iocoder.yudao.module.saas.service.stock.WarehouseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 库存 Controller
 *
 * 四个变更动作（入库/出库/调拨/领料）各自一个端点、各自一个权限点：
 * 仓管员只给 in/out，项目经理只给 pickout，权限能收紧成「谁能动货」这一层，
 * 而不是一个笼统的 stock:update 把所有动作都放出去。
 */
@Tag(name = "管理后台 - 库存")
@RestController
@RequestMapping("/saas/stock")
@Validated
public class StockController {

    @Resource
    private StockService stockService;
    @Resource
    private WarehouseService warehouseService;
    @Resource
    private ProductMapper productMapper;

    // ==================== 查询 ====================

    @GetMapping("/balance/page")
    @Operation(summary = "获得库存余额分页", description = "可用量 = 数量 - 锁定数量；低于预警线的行返回 warning=true")
    @PreAuthorize("@ss.hasPermission('saas:stock:balance:query')")
    public CommonResult<PageResult<StockBalanceRespVO>> getBalancePage(@Valid StockPageReqVO pageReqVO) {
        PageResult<StockBalanceDO> pageResult = stockService.getBalancePage(pageReqVO);
        PageResult<StockBalanceRespVO> voPage = BeanUtils.toBean(pageResult, StockBalanceRespVO.class);
        voPage.setList(enrichBalance(pageResult.getList()));
        return success(voPage);
    }

    @GetMapping("/flow/page")
    @Operation(summary = "获得库存流水分页", description = "流水只增不改，按时间倒序")
    @PreAuthorize("@ss.hasPermission('saas:stock:flow:query')")
    public CommonResult<PageResult<StockFlowRespVO>> getFlowPage(@Valid StockPageReqVO pageReqVO) {
        PageResult<StockFlowDO> pageResult = stockService.getFlowPage(pageReqVO);
        PageResult<StockFlowRespVO> voPage = BeanUtils.toBean(pageResult, StockFlowRespVO.class);
        voPage.setList(enrichFlow(pageResult.getList()));
        return success(voPage);
    }

    @GetMapping("/warning")
    @Operation(summary = "获得库存预警列表", description = "数量低于预警线的库存行")
    @PreAuthorize("@ss.hasPermission('saas:stock:warning:query')")
    public CommonResult<List<StockBalanceRespVO>> getWarningList() {
        return success(enrichBalance(stockService.getWarningList()));
    }

    @GetMapping("/capital-occupation")
    @Operation(summary = "获得库存资金占用", description = "按产品汇总 quantity * costPrice，并给出占总额百分比")
    @PreAuthorize("@ss.hasPermission('saas:stock:capital:query')")
    public CommonResult<List<StockCapitalRespVO>> getCapitalOccupation() {
        List<StockCapitalRespVO> list = stockService.getCapitalOccupation();
        if (list.isEmpty()) {
            return success(list);
        }
        Map<Long, ProductDO> products = loadProducts(
                list.stream().map(StockCapitalRespVO::getProductId).collect(Collectors.toSet()));
        list.forEach(vo -> {
            ProductDO product = products.get(vo.getProductId());
            if (product != null) {
                vo.setProductName(product.getName());
                vo.setProductModel(product.getModel());
            }
        });
        return success(list);
    }

    // ==================== 四类单据 ====================

    @PostMapping("/in")
    @Operation(summary = "入库", description = "加库存，并按加权平均更新成本价")
    @PreAuthorize("@ss.hasPermission('saas:stock:in')")
    public CommonResult<Boolean> stockIn(@Valid @RequestBody StockChangeReqVO reqVO) {
        stockService.stockIn(reqVO);
        return success(true);
    }

    @PostMapping("/out")
    @Operation(summary = "出库", description = "减库存，可用量不足时拒绝并提示可用数量")
    @PreAuthorize("@ss.hasPermission('saas:stock:out')")
    public CommonResult<Boolean> stockOut(@Valid @RequestBody StockChangeReqVO reqVO) {
        stockService.stockOut(reqVO);
        return success(true);
    }

    @PostMapping("/transfer")
    @Operation(summary = "调拨", description = "出库仓减、入库仓加，一次产生两条流水")
    @PreAuthorize("@ss.hasPermission('saas:stock:transfer')")
    public CommonResult<Boolean> stockTransfer(@Valid @RequestBody StockChangeReqVO reqVO) {
        stockService.stockTransfer(reqVO);
        return success(true);
    }

    @PostMapping("/pickout")
    @Operation(summary = "领料", description = "减库存并记到项目（单据号 PRJ-项目编号）")
    @PreAuthorize("@ss.hasPermission('saas:stock:pickout')")
    public CommonResult<Boolean> stockPickout(@Valid @RequestBody StockChangeReqVO reqVO) {
        stockService.stockPickout(reqVO);
        return success(true);
    }

    // ==================== 私有方法 ====================

    /** 填充仓库名、产品名，并算出可用量 / 占用金额 / 预警标记 */
    private List<StockBalanceRespVO> enrichBalance(List<StockBalanceDO> rows) {
        List<StockBalanceRespVO> list = BeanUtils.toBean(rows, StockBalanceRespVO.class);
        if (list.isEmpty()) {
            return list;
        }
        Map<Long, String> warehouseNames = warehouseService.getWarehouseList().stream()
                .collect(Collectors.toMap(WarehouseDO::getId, WarehouseDO::getName, (a, b) -> a));
        Map<Long, ProductDO> products = loadProducts(
                list.stream().map(StockBalanceRespVO::getProductId).collect(Collectors.toSet()));
        // 只取本页产品的流水汇总，不扫全表
        Map<String, Integer> flowQtyMap = stockService.getFlowQtyByBalanceKey(
                list.stream().map(StockBalanceRespVO::getProductId).collect(Collectors.toSet()));
        for (StockBalanceRespVO vo : list) {
            vo.setWarehouseName(warehouseNames.get(vo.getWarehouseId()));
            ProductDO product = products.get(vo.getProductId());
            if (product != null) {
                vo.setProductName(product.getName());
                vo.setProductModel(product.getModel());
                vo.setProductUnit(product.getUnit());
            }
            int quantity = vo.getQuantity() == null ? 0 : vo.getQuantity();
            int locked = vo.getLockedQty() == null ? 0 : vo.getLockedQty();
            vo.setAvailableQty(quantity - locked);
            vo.setWarning(vo.getAlarmQty() != null && quantity < vo.getAlarmQty());
            BigDecimal cost = vo.getCostPrice() == null ? BigDecimal.ZERO : vo.getCostPrice();
            vo.setAmount(cost.multiply(BigDecimal.valueOf(quantity)));
            fillDiff(vo, flowQtyMap, quantity);
        }
        return list;
    }

    private List<StockFlowRespVO> enrichFlow(List<StockFlowDO> rows) {
        List<StockFlowRespVO> list = BeanUtils.toBean(rows, StockFlowRespVO.class);
        if (list.isEmpty()) {
            return list;
        }
        Map<Long, String> warehouseNames = warehouseService.getWarehouseList().stream()
                .collect(Collectors.toMap(WarehouseDO::getId, WarehouseDO::getName, (a, b) -> a));
        Map<Long, ProductDO> products = loadProducts(
                list.stream().map(StockFlowRespVO::getProductId).collect(Collectors.toSet()));
        for (StockFlowRespVO vo : list) {
            vo.setWarehouseName(warehouseNames.get(vo.getWarehouseId()));
            ProductDO product = products.get(vo.getProductId());
            if (product != null) {
                vo.setProductName(product.getName());
                vo.setProductModel(product.getModel());
                vo.setProductUnit(product.getUnit());
            }
            vo.setBizTypeLabel(bizTypeLabel(vo.getBizType()));
            vo.setSourceTypeLabel(sourceTypeLabel(vo.getSourceType(), vo.getBizType()));
        }
        return list;
    }

    /**
     * 来源单据类型的展示文案
     *
     * source_type 是 M14 才加的列，历史流水全是 NULL。直接显示「手工录入」会冤枉人 ——
     * 调拨和领料的来源本来就是确定的，bizType 已经写着，所以 NULL 时按 bizType 兜底，
     * 只有真正的手工入/出库才落到「手工录入」。
     */
    private static String sourceTypeLabel(Integer sourceType, String bizType) {
        if (sourceType != null) {
            switch (sourceType) {
                case StockService.SOURCE_TYPE_PURCHASE:
                    return "采购入库";
                case StockService.SOURCE_TYPE_PROJECT:
                    return "项目领料";
                case StockService.SOURCE_TYPE_TRANSFER:
                    return "仓间调拨";
                case StockService.SOURCE_TYPE_STOCKTAKE:
                    return "盘点调整";
                case StockService.SOURCE_TYPE_OTHER:
                    return "其他";
                case StockService.SOURCE_TYPE_SALE:
                    return "销售出库";
                default:
                    return "未知(" + sourceType + ")";
            }
        }
        if (StockService.BIZ_TYPE_TRANSFER.equals(bizType)) {
            return "仓间调拨";
        }
        if (StockService.BIZ_TYPE_PICKOUT.equals(bizType)) {
            return "项目领料";
        }
        return "手工录入";
    }

    private static String bizTypeLabel(String bizType) {
        if (bizType == null) {
            return "";
        }
        switch (bizType) {
            case StockService.BIZ_TYPE_IN:
                return "入库";
            case StockService.BIZ_TYPE_OUT:
                return "出库";
            case StockService.BIZ_TYPE_TRANSFER:
                return "调拨";
            case StockService.BIZ_TYPE_PICKOUT:
                return "领料";
            default:
                return bizType;
        }
    }

    // ==================== 账实核对 ====================

    /**
     * 账实核对：账面数量 vs 流水汇总
     *
     * 「账」是 stock_balance.quantity，「实」是 stock_flow 的入库减出库。
     * 正常情况两者恒等（每次变更都在同一事务里同时改余额和写流水）；
     * 不等只有三种原因：有人绕过接口直接改库、历史数据没有流水、写入过程出过 bug。
     * 客户发现账对不上时，这是唯一能自己查的手段，所以单独给一个端点。
     *
     * 只核对「已有余额行」的 key；另给出 flowOnlyCount：有流水但没有余额行的 key 数
     * （余额行被逻辑删除、或流水早于余额行存在），这也是一种账实不符。
     */
    @GetMapping("/balance/check")
    @Operation(summary = "账实核对", description = "账面数量与流水汇总逐行比对，返回有差异的行")
    @PreAuthorize("@ss.hasPermission('saas:stock:balance:query')")
    public CommonResult<StockBalanceCheckRespVO> checkBalance(@Valid StockPageReqVO pageReqVO) {
        List<StockBalanceDO> all = stockService.getBalanceListAll();
        Map<String, Integer> flowQtyMap = stockService.getFlowQtyByBalanceKey(null);

        // 有流水、但没有任何余额行（不论是否被逻辑删除）的 key
        Set<String> balanceKeys = all.stream()
                .map(b -> StockService.balanceKey(b.getWarehouseId(), b.getProductId(), b.getBatchNo()))
                .collect(Collectors.toSet());
        int flowOnly = (int) flowQtyMap.entrySet().stream()
                .filter(e -> e.getValue() != 0 && !balanceKeys.contains(e.getKey()))
                .count();

        List<StockBalanceDO> filtered = all.stream()
                .filter(b -> pageReqVO.getWarehouseId() == null
                        || pageReqVO.getWarehouseId().equals(b.getWarehouseId()))
                .filter(b -> pageReqVO.getProductId() == null
                        || pageReqVO.getProductId().equals(b.getProductId()))
                .collect(Collectors.toList());

        List<StockBalanceRespVO> rows = enrichBalance(filtered);
        List<StockBalanceRespVO> mismatch = rows.stream()
                .filter(vo -> Boolean.TRUE.equals(vo.getDiff()))
                .sorted((a, b) -> Integer.compare(Math.abs(b.getDiffQty()), Math.abs(a.getDiffQty())))
                .collect(Collectors.toList());

        StockBalanceCheckRespVO result = new StockBalanceCheckRespVO();
        result.setBalanceCount(rows.size());
        result.setMismatchCount(mismatch.size());
        result.setDiffTotal(mismatch.stream().mapToInt(StockBalanceRespVO::getDiffQty).sum());
        result.setFlowOnlyCount(flowOnly);
        // 差异行可能很多，列表页撑不住；按差异绝对值倒序取前 200 行，足够定位问题
        result.setRows(mismatch.size() > 200 ? mismatch.subList(0, 200) : mismatch);
        return success(result);
    }

    /** 账实差异：流水汇总 - 账面数量。0 表示对得上 */
    private static void fillDiff(StockBalanceRespVO vo, Map<String, Integer> flowQtyMap, int quantity) {
        int flowQty = flowQtyMap.getOrDefault(
                StockService.balanceKey(vo.getWarehouseId(), vo.getProductId(), vo.getBatchNo()), 0);
        vo.setFlowQty(flowQty);
        vo.setDiffQty(flowQty - quantity);
        vo.setDiff(flowQty != quantity);
    }

    /** 一次 IN 查询拿全产品，避免列表页逐行查产品名（N+1） */
    private Map<Long, ProductDO> loadProducts(Collection<Long> productIds) {
        Set<Long> ids = productIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        return productMapper.selectList(new LambdaQueryWrapperX<ProductDO>()
                        .in(ProductDO::getId, ids))
                .stream()
                .collect(Collectors.toMap(ProductDO::getId, p -> p, (a, b) -> a));
    }

}
