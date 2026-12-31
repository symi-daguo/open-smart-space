/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanConvertReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanConvertRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockProjectOutSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSaleOrderSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockProjectOutDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockSaleOrderDO;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanConvertMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockProjectOutMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockSaleOrderMapper;
import cn.iocoder.yudao.module.saas.service.stock.StockProjectOutService;
import cn.iocoder.yudao.module.saas.service.stock.StockSaleService;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NO_PERMISSION;
import static cn.iocoder.yudao.module.saas.enums.PlanDocErrorCode.*;

/**
 * 一键下单：方案 → 销售单 / 项目出货单
 *
 * <h3>三条不可动摇的规则</h3>
 * <ol>
 *   <li><b>归属校验在任何写操作之前</b>：方案的 dept_id 必须在当前账号的子树内。
 *       上一轮刚修过「方案跨店可见」，转单是最容易重新开口子的地方 ——
 *       拿别家的方案 id 一键下单，生成的是自己门店的销售单，库存与应收都记错了地方，
 *       而且两张单看起来都合法，事后靠对账才发现。</li>
 *   <li><b>价格不在本类重新实现</b>：明细单价 = plan_item.final_price，
 *       而「不得低于最低零售价」这条规则只在 {@link StockSaleService#createSaleOrder}
 *       里有一份（buildItems 是私有方法，没有可复用的公开入口）。所以这里直接把价格
 *       塞进销售单请求，让那道校验去拦。复制一份比较逻辑 = 埋一个
 *       「方案侧拦住了、单据侧没拦住」的将来。</li>
 *   <li><b>幂等靠数据库，不靠前端按钮</b>：claim / fill 两步条件更新，
 *       见 {@link PlanConvertMapper}。前端连点、双开标签页、两个业务员同时点，都只成功一次。</li>
 * </ol>
 *
 * <h3>刻意没做的事</h3>
 * 转单成功后<b>不改方案状态</b>。方案状态是销售流程语义（草稿/待签单/已签约/施工中/已完工），
 * 和「有没有出过单」是两件事：用 sale_order_id 非空表达后者，两套语义互不覆盖。
 */
@Service
@Validated
@Slf4j
public class PlanConvertService {

    private static final int REMARK_MAX_LENGTH = 200;
    private static final int PROJECT_STATUS_CANCELLED = 4;

    @Resource
    private PlanSnapshotLoader planConvertSnapshotLoader;
    @Resource
    private PlanConvertMapper planConvertMapper;
    @Resource
    private StockSaleService planConvertStockSaleService;
    @Resource
    private StockProjectOutService planConvertStockProjectOutService;
    @Resource
    private StockSaleOrderMapper planConvertSaleOrderMapper;
    @Resource
    private StockProjectOutMapper planConvertProjectOutMapper;

    // ==================== 方案 → 销售单 ====================

    /**
     * 生成销售单
     *
     * 事务边界：claim（占位）+ createSaleOrder（取号落库）+ fill（回填真号）必须同一个事务。
     * 中途失败要连占位一起回滚，否则方案会被一条永远变不成真号的占位记录卡死。
     */
    @Transactional(rollbackFor = Exception.class)
    public PlanConvertRespVO convertToSaleOrder(PlanConvertReqVO reqVO) {
        PlanSnapshotLoader.Snapshot snapshot = loadAuthorized(reqVO.getPlanId());
        PlanDO plan = snapshot.plan;
        assertStatus(plan, "生成销售单");
        if (PlanConvertRules.hasOrder(plan.getSaleOrderId(), plan.getSaleOrderNo())) {
            throw exception(PLAN_CONVERT_ALREADY_DONE, "销售单",
                    PlanConvertRules.visibleOrderNo(plan.getSaleOrderNo()));
        }
        List<PlanItemDO> picked = pickItems(snapshot, reqVO.getItemIds());

        String token = PlanConvertRules.newToken();
        if (planConvertMapper.claimSaleOrder(plan.getId(), token) == 0) {
            throw claimFailed(plan.getId(), true);
        }

        StockSaleOrderSaveReqVO saleReq = buildSaleReq(snapshot, picked, reqVO.getWarehouseId());
        Long orderId = planConvertStockSaleService.createSaleOrder(saleReq);
        StockSaleOrderDO order = planConvertSaleOrderMapper.selectById(orderId);
        String orderNo = order == null ? null : order.getOrderNo();
        if (planConvertMapper.fillSaleOrder(plan.getId(), token, orderId, orderNo) == 0) {
            throw exception(PLAN_CONVERT_CONFLICT);
        }

        PlanConvertRespVO vo = new PlanConvertRespVO();
        vo.setOrderType("SALE_ORDER");
        vo.setOrderLabel("销售单");
        vo.setOrderId(orderId);
        vo.setOrderNo(orderNo);
        vo.setPlanNo(plan.getPlanNo());
        vo.setItemCount(picked.size());
        vo.setTotalQty(totalQty(picked));
        vo.setTotalAmount(order == null ? null : scale2(order.getActualAmount()));
        log.info("[convertToSaleOrder][方案 {} 生成销售单 {}，{} 行明细]",
                plan.getPlanNo(), orderNo, picked.size());
        return vo;
    }

    // ==================== 方案 → 项目出货单 ====================

    @Transactional(rollbackFor = Exception.class)
    public PlanConvertRespVO convertToProjectOut(PlanConvertReqVO reqVO) {
        PlanSnapshotLoader.Snapshot snapshot = loadAuthorized(reqVO.getPlanId());
        PlanDO plan = snapshot.plan;
        assertStatus(plan, "生成项目出货单");
        if (PlanConvertRules.hasOrder(plan.getProjectOutId(), plan.getProjectOutNo())) {
            throw exception(PLAN_CONVERT_ALREADY_DONE, "项目出货单",
                    PlanConvertRules.visibleOrderNo(plan.getProjectOutNo()));
        }
        ProjectDO project = resolveProject(plan, reqVO.getProjectId());
        List<PlanItemDO> picked = pickItems(snapshot, reqVO.getItemIds());

        String token = PlanConvertRules.newToken();
        if (planConvertMapper.claimProjectOut(plan.getId(), token) == 0) {
            throw claimFailed(plan.getId(), false);
        }

        StockProjectOutSaveReqVO outReq = new StockProjectOutSaveReqVO();
        outReq.setProjectId(project.getId());
        outReq.setWarehouseId(reqVO.getWarehouseId());
        outReq.setReceiverName(clip(reqVO.getReceiverName()));
        outReq.setRemark(clip("方案 " + plan.getPlanNo() + " 转出货"));
        List<StockProjectOutSaveReqVO.Item> items = new ArrayList<>(picked.size());
        for (PlanItemDO item : picked) {
            StockProjectOutSaveReqVO.Item row = new StockProjectOutSaveReqVO.Item();
            row.setProductId(item.getProductId());
            row.setQuantity(nvl(item.getQuantity()));
            row.setRemark(clip(lineRemark(snapshot, item)));
            items.add(row);
        }
        outReq.setItems(items);

        Long outId = planConvertStockProjectOutService.createProjectOut(outReq);
        StockProjectOutDO out = planConvertProjectOutMapper.selectById(outId);
        String outNo = out == null ? null : out.getOutNo();
        if (planConvertMapper.fillProjectOut(plan.getId(), token, outId, outNo) == 0) {
            throw exception(PLAN_CONVERT_CONFLICT);
        }

        PlanConvertRespVO vo = new PlanConvertRespVO();
        vo.setOrderType("PROJECT_OUT");
        vo.setOrderLabel("项目出货单");
        vo.setOrderId(outId);
        vo.setOrderNo(outNo);
        vo.setPlanNo(plan.getPlanNo());
        vo.setItemCount(picked.size());
        vo.setTotalQty(totalQty(picked));
        // 项目出货单只算成本，而成本要等出货那一刻才从余额快照，现在没有可展示的金额
        vo.setTotalAmount(null);
        log.info("[convertToProjectOut][方案 {} 生成项目出货单 {}，项目 {}{}]",
                plan.getPlanNo(), outNo, project.getProjectNo(), project.getName());
        return vo;
    }

    /** 项目候选：优先「方案已关联的项目」，再补「同客户的项目」；已作废的项目不出现在候选里 */
    public List<ProjectDO> projectCandidates(Long planId) {
        PlanSnapshotLoader.Snapshot snapshot = loadAuthorized(planId);
        Map<Long, ProjectDO> merged = new LinkedHashMap<>();
        planConvertMapper.selectProjectsByPlanId(snapshot.plan.getId())
                .forEach(p -> merged.put(p.getId(), p));
        if (snapshot.plan.getCustomerId() != null) {
            planConvertMapper.selectProjectsByCustomerId(snapshot.plan.getCustomerId())
                    .forEach(p -> merged.putIfAbsent(p.getId(), p));
        }
        return merged.values().stream()
                .filter(p -> !Objects.equals(p.getStatus(), PROJECT_STATUS_CANCELLED))
                .collect(Collectors.toList());
    }

    // ==================== 私有：校验 ====================

    /** 加载方案并做归属校验；不存在 / 越权给不同错误码 */
    private PlanSnapshotLoader.Snapshot loadAuthorized(Long planId) {
        PlanSnapshotLoader.Snapshot snapshot = planConvertSnapshotLoader.load(planId);
        if (snapshot == null) {
            throw exception(PLAN_NOT_EXISTS);
        }
        try {
            DeptScopeUtils.assertSameDept(snapshot.plan.getDeptId());
        } catch (IllegalArgumentException e) {
            throw exception(PLAN_NO_PERMISSION);
        }
        return snapshot;
    }

    private void assertStatus(PlanDO plan, String action) {
        Integer status = plan.getStatus();
        if (status == null || !PlanConvertRules.CONVERTIBLE_STATUS.contains(status)) {
            throw exception(PLAN_CONVERT_STATUS_FORBIDDEN, PlanConvertRules.statusLabel(status), action);
        }
    }

    /**
     * 抢占失败时的报错：先复查一次库，能说出「已生成 XSxxx」就不要只说「冲突」
     *
     * 复查是必要的一次额外查询：并发下真正的原因只有两种，
     * 而这两种对操作人的处置动作完全不同（去看单据 vs 刷新重试）。
     */
    private RuntimeException claimFailed(Long planId, boolean saleOrder) {
        PlanSnapshotLoader.Snapshot latest = planConvertSnapshotLoader.load(planId);
        PlanDO plan = latest == null ? null : latest.plan;
        if (plan != null && saleOrder
                && PlanConvertRules.hasOrder(plan.getSaleOrderId(), plan.getSaleOrderNo())) {
            return exception(PLAN_CONVERT_ALREADY_DONE, "销售单",
                    PlanConvertRules.visibleOrderNo(plan.getSaleOrderNo()));
        }
        if (plan != null && !saleOrder
                && PlanConvertRules.hasOrder(plan.getProjectOutId(), plan.getProjectOutNo())) {
            return exception(PLAN_CONVERT_ALREADY_DONE, "项目出货单",
                    PlanConvertRules.visibleOrderNo(plan.getProjectOutNo()));
        }
        return exception(PLAN_CONVERT_CONFLICT);
    }

    /** 勾选的点位：为空 = 全部；勾了不属于本方案的 id 一律拒绝（全有或全无） */
    private List<PlanItemDO> pickItems(PlanSnapshotLoader.Snapshot snapshot, List<Long> itemIds) {
        if (snapshot.items.isEmpty()) {
            throw exception(PLAN_CONVERT_ITEM_EMPTY);
        }
        if (itemIds == null || itemIds.isEmpty()) {
            return snapshot.items;
        }
        Set<Long> wanted = new LinkedHashSet<>(itemIds);
        List<PlanItemDO> picked = snapshot.items.stream()
                .filter(item -> wanted.contains(item.getId())).collect(Collectors.toList());
        if (picked.size() < wanted.size()) {
            // 说明前端拿的是旧数据（方案被改过），静默丢几行比报错更危险
            throw exception(PLAN_CONVERT_ITEM_NOT_IN_PLAN, wanted.size() - picked.size());
        }
        return picked;
    }

    private ProjectDO resolveProject(PlanDO plan, Long requestProjectId) {
        List<ProjectDO> bound = planConvertMapper.selectProjectsByPlanId(plan.getId());
        ProjectDO project;
        if (requestProjectId != null) {
            project = bound.stream().filter(p -> requestProjectId.equals(p.getId())).findFirst().orElse(null);
            if (project == null && plan.getCustomerId() != null) {
                project = planConvertMapper.selectProjectsByCustomerId(plan.getCustomerId()).stream()
                        .filter(p -> requestProjectId.equals(p.getId())).findFirst().orElse(null);
            }
        } else {
            project = bound.isEmpty() ? null : bound.get(0);
        }
        if (project == null) {
            throw exception(requestProjectId == null
                    ? PLAN_CONVERT_PROJECT_REQUIRED : PLAN_CONVERT_PROJECT_NOT_EXISTS);
        }
        if (Objects.equals(project.getStatus(), PROJECT_STATUS_CANCELLED)) {
            throw exception(PLAN_CONVERT_PROJECT_NOT_EXISTS);
        }
        try {
            // 项目 id 也是连号，不校验归属就能把货发到别家工地
            DeptScopeUtils.assertSameDept(project.getDeptId());
        } catch (IllegalArgumentException e) {
            throw exception(PLAN_CONVERT_PROJECT_NOT_EXISTS);
        }
        return project;
    }

    // ==================== 私有：组装 ====================

    private StockSaleOrderSaveReqVO buildSaleReq(PlanSnapshotLoader.Snapshot snapshot,
                                                 List<PlanItemDO> picked, Long warehouseId) {
        PlanDO plan = snapshot.plan;
        StockSaleOrderSaveReqVO req = new StockSaleOrderSaveReqVO();
        req.setCustomerId(plan.getCustomerId());
        req.setWarehouseId(warehouseId);
        // 收货地址取方案上的楼盘名：这个行业里「大锅小区 3-1801」就是收货地址
        req.setReceiveAddress(clip(plan.getProjectName()));
        req.setRemark(clip("方案 " + plan.getPlanNo() + " 转单，共 " + picked.size()
                + " 个点位。方案应付合计 " + scale2(plan.getFinalAmount())
                + "（含安装/调试费，本单仅含产品金额）"));

        List<StockSaleOrderSaveReqVO.Item> items = new ArrayList<>(picked.size());
        for (PlanItemDO item : picked) {
            StockSaleOrderSaveReqVO.Item row = new StockSaleOrderSaveReqVO.Item();
            row.setProductId(item.getProductId());
            row.setQuantity(nvl(item.getQuantity()));
            // 单价直接用方案折后价；最低零售价校验交给 createSaleOrder（唯一一份规则）
            row.setPrice(item.getFinalPrice() == null ? BigDecimal.ZERO : item.getFinalPrice());
            row.setGift(Boolean.TRUE.equals(item.getIsGift()));
            row.setRemark(clip(lineRemark(snapshot, item)));
            items.add(row);
        }
        req.setItems(items);
        return req;
    }

    /** 行备注带房间名：单据脱离方案后，仓管只能靠这一句知道货是哪个房间的 */
    private String lineRemark(PlanSnapshotLoader.Snapshot snapshot, PlanItemDO item) {
        String room = snapshot.roomName(item.getRoomId());
        String remark = item.getRemark();
        return remark == null || remark.isBlank() ? room : room + "：" + remark;
    }

    // ==================== 私有：杂项 ====================

    private static int totalQty(List<PlanItemDO> items) {
        return items.stream().mapToInt(item -> nvl(item.getQuantity())).sum();
    }

    private static int nvl(Integer value) {
        return value == null ? 0 : value;
    }

    private static BigDecimal scale2(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP);
    }

    private static String clip(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.length() <= REMARK_MAX_LENGTH ? trimmed : trimmed.substring(0, REMARK_MAX_LENGTH);
    }
}
