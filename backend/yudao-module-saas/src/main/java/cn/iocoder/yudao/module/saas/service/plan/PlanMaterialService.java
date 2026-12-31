/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanMaterialRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanMaterialSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanMaterialSummaryRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PrdMaterialPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PrdMaterialSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanMaterialDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PrdMaterialDO;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMaterialMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PrdMaterialMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NO_PERMISSION;
import static cn.iocoder.yudao.module.saas.enums.PlanExtraErrorCode.*;

/**
 * 材料管理 Service（材料库 + 方案材料明细）
 *
 * 两件事放在一个 Service 里，是因为它们永远一起被用：
 * 配材料就是「从材料库选 → 填数量 → 落方案」。拆成两个 Service 只会多一层转发。
 *
 * 三条必须守住的规则：
 *   1. 金额一律服务端算：amount = quantity × unitPrice（scale2，HALF_UP），
 *      不信任前端传的金额 —— 前端算错一次，报价单上就多一条对不上的数
 *   2. **不影响 plan_main.final_amount**：材料是辅材、单独算，
 *      由 getSummary 返回小计给报价单参考。混进 final_amount 会连带改掉
 *      成本核算 / 下单 / 合同 / 应收四处口径
 *   3. 单价为空时按材料库售价兜底；显式传了 0 就尊重 0（赠送的辅材很常见）
 */
@Service
@Validated
@Slf4j
public class PlanMaterialService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    @Resource
    private PrdMaterialMapper prdMaterialMapper;
    @Resource
    private PlanMaterialMapper planMaterialMapper;
    @Resource
    private PlanMapper planMapper;

    // ==================== 材料库 CRUD ====================

    public PageResult<PrdMaterialDO> getMaterialPage(PrdMaterialPageReqVO reqVO) {
        return prdMaterialMapper.selectPage(reqVO);
    }

    public PrdMaterialDO getMaterial(Long id) {
        PrdMaterialDO material = id == null ? null : prdMaterialMapper.selectById(id);
        if (material == null) {
            throw exception(MATERIAL_NOT_EXISTS);
        }
        return material;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createMaterial(PrdMaterialSaveReqVO reqVO) {
        PrdMaterialDO material = BeanUtils.toBean(reqVO, PrdMaterialDO.class);
        material.setId(null);
        normalizeMaterial(material);
        prdMaterialMapper.insert(material);
        return material.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateMaterial(PrdMaterialSaveReqVO reqVO) {
        if (reqVO.getId() == null || prdMaterialMapper.selectById(reqVO.getId()) == null) {
            throw exception(MATERIAL_NOT_EXISTS);
        }
        PrdMaterialDO material = BeanUtils.toBean(reqVO, PrdMaterialDO.class);
        normalizeMaterial(material);
        prdMaterialMapper.updateById(material);
    }

    /**
     * 删材料
     *
     * 已被方案引用则拒绝（改用停用）。原因见 MATERIAL_IN_USE 的注释：
     * 软删之后方案材料行还在，但联表查不到名字，报价单会出现一行没有名称的金额。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteMaterial(Long id) {
        PrdMaterialDO material = id == null ? null : prdMaterialMapper.selectById(id);
        if (material == null) {
            throw exception(MATERIAL_NOT_EXISTS);
        }
        Long used = planMaterialMapper.selectCountByMaterialId(id);
        if (used != null && used > 0) {
            throw exception(MATERIAL_IN_USE, material.getName(), String.valueOf(used));
        }
        prdMaterialMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteMaterialList(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        ids.forEach(this::deleteMaterial);
    }

    // ==================== 方案材料 ====================

    /** 某方案的材料清单（带材料名/型号/单位/规格/成本价） */
    public List<PlanMaterialRespVO> getListByPlan(Long planId) {
        if (planId == null) {
            return List.of();
        }
        List<PlanMaterialDO> rows = planMaterialMapper.selectListByPlanId(planId);
        if (rows.isEmpty()) {
            return List.of();
        }
        Set<Long> materialIds = rows.stream().map(PlanMaterialDO::getMaterialId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        // selectByIds 走 MP，租户拦截器会自动收束到本租户
        Map<Long, PrdMaterialDO> materialMap = materialIds.isEmpty() ? Map.of()
                : prdMaterialMapper.selectByIds(materialIds).stream()
                .collect(Collectors.toMap(PrdMaterialDO::getId, m -> m, (a, b) -> a));

        List<PlanMaterialRespVO> list = new ArrayList<>(rows.size());
        for (PlanMaterialDO row : rows) {
            PlanMaterialRespVO vo = BeanUtils.toBean(row, PlanMaterialRespVO.class);
            PrdMaterialDO m = materialMap.get(row.getMaterialId());
            if (m != null) {
                vo.setMaterialName(m.getName());
                vo.setMaterialModel(m.getModel());
                vo.setUnit(m.getUnit());
                vo.setSpec(m.getSpec());
                vo.setCategory(m.getCategory());
                vo.setCostPrice(scale2(m.getCostPrice()));
            }
            list.add(vo);
        }
        return list;
    }

    /**
     * 整单覆盖保存方案材料
     *
     * 先按方案清空再插入（逻辑删除，历史行可通过 deleted = 1 追溯）。
     * items 传空 = 清空该方案的材料清单，是合法操作。
     */
    @Transactional(rollbackFor = Exception.class)
    public void saveByPlan(PlanMaterialSaveReqVO reqVO) {
        PlanDO plan = reqVO.getPlanId() == null ? null : planMapper.selectById(reqVO.getPlanId());
        if (plan == null) {
            throw exception(PLAN_NOT_EXISTS);
        }
        assertPlanDept(plan.getDeptId());

        planMaterialMapper.deleteByPlanId(plan.getId());
        List<PlanMaterialSaveReqVO.Item> items = reqVO.getItems();
        if (items == null || items.isEmpty()) {
            return;
        }

        List<PlanMaterialDO> rows = new ArrayList<>(items.size());
        // 先把 materialId 全收集再批量查：一个方案的辅材常有几十条，
        // 逐条 selectById 就是几十次往返，而这条路径在「保存辅材清单」时每次都走
        Set<Long> materialIds = items.stream()
                .map(PlanMaterialSaveReqVO.Item::getMaterialId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, PrdMaterialDO> materialMap = materialIds.isEmpty()
                ? Map.of()
                : prdMaterialMapper.selectByIds(materialIds).stream()
                        .collect(Collectors.toMap(PrdMaterialDO::getId, Function.identity(), (a, b) -> a));
        for (PlanMaterialSaveReqVO.Item item : items) {
            if (item.getMaterialId() == null) {
                throw exception(PLAN_MATERIAL_ITEM_EMPTY);
            }
            PrdMaterialDO material = materialMap.get(item.getMaterialId());
            if (material == null) {
                throw exception(MATERIAL_NOT_EXISTS);
            }
            if (Integer.valueOf(1).equals(material.getStatus())) {
                throw exception(MATERIAL_DISABLED, material.getName());
            }
            BigDecimal quantity = item.getQuantity();
            if (quantity == null || quantity.compareTo(ZERO) <= 0) {
                throw exception(MATERIAL_QUANTITY_INVALID);
            }
            // 单价：没传就按材料库售价；传了就用传的（允许 0，允许和售价不同 —— 批量采购常有特价）
            BigDecimal unitPrice = item.getUnitPrice() != null ? item.getUnitPrice() : material.getSalePrice();
            unitPrice = unitPrice == null ? ZERO : unitPrice;
            if (unitPrice.compareTo(ZERO) < 0) {
                throw exception(MATERIAL_PRICE_INVALID);
            }

            PlanMaterialDO row = new PlanMaterialDO();
            row.setPlanId(plan.getId());
            row.setMaterialId(item.getMaterialId());
            row.setQuantity(quantity.setScale(2, RoundingMode.HALF_UP));
            row.setUnitPrice(unitPrice.setScale(2, RoundingMode.HALF_UP));
            row.setAmount(row.getQuantity().multiply(row.getUnitPrice()).setScale(2, RoundingMode.HALF_UP));
            row.setRemark(item.getRemark());
            rows.add(row);
        }
        for (PlanMaterialDO row : rows) {
            planMaterialMapper.insert(row);
        }
    }

    /**
     * 方案材料小计（供报价单参考）
     *
     * 单独一个接口，不改 plan_main.final_amount。totalCost 按材料库**当前**成本价重算，
     * 不用行上冻的单价 —— 成本和售价是两回事，成本价改了毛利就该跟着变。
     */
    public PlanMaterialSummaryRespVO getSummary(Long planId) {
        PlanMaterialSummaryRespVO vo = new PlanMaterialSummaryRespVO();
        vo.setPlanId(planId);
        vo.setItemCount(0);
        vo.setTotalQuantity(scale2(ZERO));
        vo.setTotalAmount(scale2(ZERO));
        vo.setTotalCost(scale2(ZERO));
        if (planId == null) {
            return vo;
        }
        List<PlanMaterialRespVO> rows = getListByPlan(planId);
        if (rows.isEmpty()) {
            return vo;
        }
        BigDecimal totalQuantity = ZERO;
        BigDecimal totalAmount = ZERO;
        BigDecimal totalCost = ZERO;
        for (PlanMaterialRespVO row : rows) {
            BigDecimal quantity = row.getQuantity() == null ? ZERO : row.getQuantity();
            totalQuantity = totalQuantity.add(quantity);
            totalAmount = totalAmount.add(scale2(row.getAmount()));
            if (row.getCostPrice() != null) {
                totalCost = totalCost.add(row.getCostPrice().multiply(quantity));
            }
        }
        vo.setItemCount(rows.size());
        vo.setTotalQuantity(scale2(totalQuantity));
        vo.setTotalAmount(scale2(totalAmount));
        vo.setTotalCost(scale2(totalCost));
        return vo;
    }

    // ==================== 私有 ====================

    /** 价格兜底 + 状态兜底：null 的价格按 0 存，避免前端漏传导致页面显示 null */
    private void normalizeMaterial(PrdMaterialDO material) {
        material.setCostPrice(scale2(material.getCostPrice()));
        material.setSalePrice(scale2(material.getSalePrice()));
        if (material.getStatus() == null) {
            material.setStatus(0);
        }
        if (material.getCostPrice().compareTo(ZERO) < 0 || material.getSalePrice().compareTo(ZERO) < 0) {
            throw exception(MATERIAL_PRICE_INVALID);
        }
    }

    private static BigDecimal scale2(BigDecimal value) {
        return value == null ? ZERO.setScale(2, RoundingMode.HALF_UP) : value.setScale(2, RoundingMode.HALF_UP);
    }

    private void assertPlanDept(Long dataDeptId) {
        try {
            DeptScopeUtils.assertSameDept(dataDeptId);
        } catch (IllegalArgumentException e) {
            throw exception(PLAN_NO_PERMISSION);
        }
    }
}
