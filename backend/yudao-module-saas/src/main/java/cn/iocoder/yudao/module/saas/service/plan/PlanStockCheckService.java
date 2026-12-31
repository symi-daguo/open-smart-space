/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanConvertPreviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanStockCheckRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockBalanceDO;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanConvertMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockBalanceMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NO_PERMISSION;

/**
 * 下单前的读路径：向导预览 + 缺货预警
 *
 * <h3>库存口径（最容易被误解的一条）</h3>
 * <pre>
 *   可售 = Σ(quantity - locked_qty)，负值按 0 记
 *   缺口 = 需求 - 可售，负值按 0 记（缺 0 个不是「富余 -3 个」）
 * </pre>
 * 一个产品可能在多个批次、多个仓库各有一行余额，必须逐行累加 ——
 * 只取一行会得出「这个产品只有 3 个」的错觉，让人去下本来不需要的采购单。
 *
 * <p>本类<b>不锁库存</b>：这里只是「要不要现在下单」的决策依据，
 * 真正的扣减发生在销售单出库。中间被别的单抢走属正常业务，
 * 由预览接口负责锁量会把「看一眼」变成一次库存占用。
 */
@Service
@Validated
public class PlanStockCheckService {

    @Resource
    private PlanSnapshotLoader planStockSnapshotLoader;
    @Resource
    private PlanConvertMapper planStockConvertMapper;
    @Resource
    private StockBalanceMapper planStockBalanceMapper;

    // ==================== 向导预览 ====================

    /**
     * 向导第 1、2 步的数据：方案头 + 按房间分组的点位 + 每个产品的库存缺口
     *
     * @param warehouseId 统计库存用的仓库，可空（空 = 全部仓库合计）
     */
    public PlanConvertPreviewRespVO preview(Long planId, Long warehouseId) {
        PlanSnapshotLoader.Snapshot snapshot = loadAuthorized(planId);
        PlanDO plan = snapshot.plan;
        Map<Long, Integer> demand = aggregateDemand(snapshot.items);
        Map<Long, Integer> stock = loadStockQty(demand.keySet(), warehouseId);
        Map<Long, Integer> gap = buildGap(demand, stock);

        PlanConvertPreviewRespVO vo = new PlanConvertPreviewRespVO();
        vo.setPlanId(plan.getId());
        vo.setPlanNo(plan.getPlanNo());
        vo.setPlanName(plan.getName());
        vo.setCustomerId(plan.getCustomerId());
        vo.setCustomerName(snapshot.customerName());
        vo.setStatus(plan.getStatus());
        vo.setStatusLabel(PlanConvertRules.statusLabel(plan.getStatus()));
        vo.setFinalAmount(scale2(plan.getFinalAmount()));
        // 已生成的单据：前端据此分别禁用「生成销售单 / 生成出货单」两个选项
        vo.setSaleOrderId(plan.getSaleOrderId());
        vo.setSaleOrderNo(PlanConvertRules.visibleOrderNo(plan.getSaleOrderNo()));
        vo.setProjectOutId(plan.getProjectOutId());
        vo.setProjectOutNo(PlanConvertRules.visibleOrderNo(plan.getProjectOutNo()));

        String blockReason = PlanConvertRules.blockReason(plan);
        vo.setConvertible(blockReason == null);
        vo.setBlockReason(blockReason);

        List<ProjectDO> projects = planStockConvertMapper.selectProjectsByPlanId(plan.getId());
        if (!projects.isEmpty()) {
            vo.setProjectId(projects.get(0).getId());
            vo.setProjectName(projects.get(0).getName());
        }

        // 按房间分组；房间顺序沿用 plan_room.sort（Loader 已按 sort 取），未分配房间排最后
        Map<Long, List<PlanItemDO>> byRoom = snapshot.items.stream()
                .collect(Collectors.groupingBy(item -> item.getRoomId() == null ? 0L : item.getRoomId(),
                        LinkedHashMap::new, Collectors.toList()));
        List<PlanConvertPreviewRespVO.Room> rooms = new ArrayList<>(byRoom.size());
        int totalQty = 0;
        for (Map.Entry<Long, List<PlanItemDO>> entry : byRoom.entrySet()) {
            Long roomId = entry.getKey() == 0L ? null : entry.getKey();
            PlanConvertPreviewRespVO.Room room = new PlanConvertPreviewRespVO.Room();
            room.setRoomId(roomId);
            room.setRoomName(snapshot.roomName(roomId));
            List<PlanConvertPreviewRespVO.Item> items = new ArrayList<>(entry.getValue().size());
            for (PlanItemDO item : entry.getValue()) {
                PlanConvertPreviewRespVO.Item iv = new PlanConvertPreviewRespVO.Item();
                iv.setItemId(item.getId());
                iv.setProductId(item.getProductId());
                iv.setProductName(snapshot.productName(item.getProductId()));
                iv.setProductModel(snapshot.productModel(item.getProductId()));
                iv.setUnit(snapshot.productUnit(item.getProductId()));
                iv.setPointType(snapshot.pointType(item.getProductId()));
                iv.setQuantity(nvl(item.getQuantity()));
                iv.setFinalPrice(scale2(item.getFinalPrice()));
                iv.setAmount(scale2(item.getAmount()));
                iv.setIsGift(Boolean.TRUE.equals(item.getIsGift()));
                iv.setRemark(item.getRemark());
                iv.setStockQty(stock.getOrDefault(item.getProductId(), 0));
                iv.setGapQty(gap.getOrDefault(item.getProductId(), 0));
                iv.setShortage(gap.getOrDefault(item.getProductId(), 0) > 0);
                items.add(iv);
                totalQty += nvl(item.getQuantity());
            }
            room.setItems(items);
            rooms.add(room);
        }
        vo.setRooms(rooms);
        vo.setTotalItems(snapshot.items.size());
        vo.setTotalQty(totalQty);
        vo.setShortageCount((int) gap.values().stream().filter(value -> value > 0).count());
        return vo;
    }

    // ==================== 缺货预警 ====================

    /** 按产品聚合的「需求 / 库存 / 缺口」，前端下单前弹「有 N 个产品库存不足，仍要下单吗」 */
    public PlanStockCheckRespVO stockCheck(Long planId, Long warehouseId) {
        PlanSnapshotLoader.Snapshot snapshot = loadAuthorized(planId);
        Map<Long, Integer> demand = aggregateDemand(snapshot.items);
        Map<Long, Integer> stock = loadStockQty(demand.keySet(), warehouseId);
        Map<Long, Integer> gap = buildGap(demand, stock);

        PlanStockCheckRespVO vo = new PlanStockCheckRespVO();
        vo.setPlanId(snapshot.plan.getId());
        vo.setPlanNo(snapshot.plan.getPlanNo());
        vo.setWarehouseId(warehouseId);
        vo.setTotalItems(snapshot.items.size());
        vo.setProductCount(demand.size());

        List<PlanStockCheckRespVO.Item> rows = new ArrayList<>(demand.size());
        int shortageCount = 0;
        for (Map.Entry<Long, Integer> entry : demand.entrySet()) {
            Long productId = entry.getKey();
            int lack = gap.getOrDefault(productId, 0);
            PlanStockCheckRespVO.Item row = new PlanStockCheckRespVO.Item();
            row.setProductId(productId);
            row.setProductName(snapshot.productName(productId));
            row.setProductModel(snapshot.productModel(productId));
            row.setUnit(snapshot.productUnit(productId));
            row.setPointType(snapshot.pointType(productId));
            row.setDemandQty(entry.getValue());
            row.setStockQty(stock.getOrDefault(productId, 0));
            row.setGapQty(lack);
            row.setShortage(lack > 0);
            if (lack > 0) {
                shortageCount++;
            }
            rows.add(row);
        }
        // 缺货的排前面：要看的就是那几行
        rows.sort(Comparator.comparing((PlanStockCheckRespVO.Item row) -> !Boolean.TRUE.equals(row.getShortage()))
                .thenComparing(PlanStockCheckRespVO.Item::getProductName, Comparator.nullsLast(String::compareTo)));
        vo.setItems(rows);
        vo.setShortageCount(shortageCount);
        return vo;
    }

    // ==================== 私有 ====================

    private PlanSnapshotLoader.Snapshot loadAuthorized(Long planId) {
        PlanSnapshotLoader.Snapshot snapshot = planStockSnapshotLoader.load(planId);
        if (snapshot == null) {
            throw exception(PLAN_NOT_EXISTS);
        }
        // 读也要校验：库存数字本身就能反推出别人卖什么价、备多少货
        try {
            DeptScopeUtils.assertSameDept(snapshot.plan.getDeptId());
        } catch (IllegalArgumentException e) {
            throw exception(PLAN_NO_PERMISSION);
        }
        return snapshot;
    }

    /** 同一产品出现在多个房间只累加一次需求量，返回按出现顺序的 LinkedHashMap 便于稳定展示 */
    private Map<Long, Integer> aggregateDemand(List<PlanItemDO> items) {
        Map<Long, Integer> demand = new LinkedHashMap<>();
        for (PlanItemDO item : items) {
            if (item.getProductId() != null) {
                demand.merge(item.getProductId(), Math.max(nvl(item.getQuantity()), 1), Integer::sum);
            }
        }
        return demand;
    }

    private Map<Long, Integer> loadStockQty(Set<Long> productIds, Long warehouseId) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        LambdaQueryWrapperX<StockBalanceDO> wrapper = new LambdaQueryWrapperX<StockBalanceDO>()
                .in(StockBalanceDO::getProductId, productIds)
                .eqIfPresent(StockBalanceDO::getWarehouseId, warehouseId);
        List<StockBalanceDO> rows = planStockBalanceMapper.selectList(wrapper);
        Map<Long, Integer> stock = new HashMap<>(rows.size());
        for (StockBalanceDO row : rows) {
            stock.merge(row.getProductId(), Math.max(nvl(row.getQuantity()) - nvl(row.getLockedQty()), 0),
                    Integer::sum);
        }
        return stock;
    }

    private Map<Long, Integer> buildGap(Map<Long, Integer> demand, Map<Long, Integer> stock) {
        Map<Long, Integer> gap = new HashMap<>(demand.size());
        for (Map.Entry<Long, Integer> entry : demand.entrySet()) {
            int lack = entry.getValue() - stock.getOrDefault(entry.getKey(), 0);
            gap.put(entry.getKey(), Math.max(lack, 0));
        }
        return gap;
    }

    private static int nvl(Integer value) {
        return value == null ? 0 : value;
    }

    private static BigDecimal scale2(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP);
    }
}
