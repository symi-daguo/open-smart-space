/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanCopyReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanTemplateApplyReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanTemplateCreateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanTemplateRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanRoomDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanTemplateItemDO;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanRoomMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanTemplateItemMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.PlanExtraErrorCode.*;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NO_PERMISSION;

/**
 * 方案模板 Service
 *
 * 模板不是一张独立的表，而是「一行 is_template = TRUE 的 plan_main」+ 它的房间与明细。
 * 这么设计的理由：模板要能被预览、被设计器打开、被复制成方案，如果另建一套
 * template / template_item 结构，等于把 plan 的读写逻辑再实现一遍，两边必然对不上。
 *
 * 三条必须守住的规则：
 *   1. 另存为模板是**深拷贝 + 从此脱钩**：之后改源方案不影响模板，反之亦然
 *   2. 套用模板 = 建新方案，必须走 PlanService.createPlan 重新算价 ——
 *      直接复制金额会把「模板当时的折扣价」当成今天的报价，产品调价后全是错价
 *   3. 设计数据（户型图 / 房间轮廓 / 点位坐标）不跟着模板走：
 *      坐标是「相对某张户型图的像素位置」，换一个新客户的新房子，这组数字毫无意义，
 *      留着只会让设计器里出现一堆飘在画布外的点
 */
@Service
@Validated
@Slf4j
public class PlanTemplateService {

    @Resource
    private PlanMapper planMapper;
    @Resource
    private PlanRoomMapper planRoomMapper;
    @Resource
    private PlanItemMapper planItemMapper;
    @Resource
    private PlanTemplateItemMapper planTemplateItemMapper;
    @Resource
    private PlanService planService;

    // ==================== 读 ====================

    /**
     * 模板分页
     *
     * 只查 is_template = TRUE 的行。**不做部门收束**：模板是门店标准包，
     * 一个租户里所有门店都应该能用同一批模板；按部门过滤会让新开门店没有任何模板可用。
     * （写操作仍然校验归属，见 assertPlanDept。）
     */
    public PageResult<PlanTemplateRespVO> getTemplatePage(PlanPageReqVO reqVO) {
        LambdaQueryWrapperX<PlanDO> wrapper = new LambdaQueryWrapperX<PlanDO>()
                .eq(PlanDO::getIsTemplate, Boolean.TRUE)
                .likeIfPresent(PlanDO::getName, reqVO.getName());
        wrapper.orderByDesc(PlanDO::getId);

        PageResult<PlanDO> page = planMapper.selectPage(reqVO, wrapper);
        PageResult<PlanTemplateRespVO> voPage = BeanUtils.toBean(page, PlanTemplateRespVO.class);
        fillCounts(voPage.getList());
        return voPage;
    }

    /** 一次 GROUP BY 补齐整页模板的房间数 / 产品数，不做 N+1 */
    private void fillCounts(List<PlanTemplateRespVO> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        Set<Long> ids = list.stream().map(PlanTemplateRespVO::getId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return;
        }
        Map<Long, PlanTemplateRespVO> countMap = planTemplateItemMapper.selectCounts(ids).stream()
                .collect(Collectors.toMap(PlanTemplateRespVO::getId, Function.identity(), (a, b) -> a));
        for (PlanTemplateRespVO vo : list) {
            PlanTemplateRespVO count = countMap.get(vo.getId());
            vo.setRoomCount(count == null || count.getRoomCount() == null ? 0 : count.getRoomCount());
            vo.setProductCount(count == null || count.getProductCount() == null ? 0 : count.getProductCount());
        }
    }

    // ==================== 写 ====================

    /**
     * 从现有方案「另存为模板」
     *
     * 复制 plan_main + plan_room + plan_item，副本 is_template = TRUE，并额外写一份
     * plan_template_item 快照（列表页靠它算房间数/产品数）。
     *
     * 不复制的东西（都是有意的）：
     *   · 方案号 plan_no：留空。方案号是「按天全局递增」的发号器，模板不是报价单，
     *     占一个 FA 号会让真实方案号出现空洞；uk_plan_main_no 是部分唯一索引
     *     （WHERE plan_no IS NOT NULL），留空不会撞。
     *   · 设计数据：户型图（plan_floorplan）、房间轮廓（floorplan_id / rect_* / polygon / area_sqm）、
     *     点位（pos_x / pos_y / point_type / rotation / icon_key）—— 模板是「配了什么」，
     *     不是「画在哪」，带着别的客户的户型图去套新客户是错误示范。
     *   · 下单痕迹：sale_order_id / project_out_id 等，模板永远不该有单据。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long saveAsTemplate(PlanTemplateCreateReqVO reqVO) {
        PlanDO source = planMapper.selectById(reqVO.getPlanId());
        if (source == null) {
            throw exception(TEMPLATE_SOURCE_NOT_EXISTS);
        }
        assertPlanDept(source.getDeptId());

        List<PlanRoomDO> rooms = planRoomMapper.selectListByPlanId(source.getId());
        List<PlanItemDO> items = planItemMapper.selectListByPlanId(source.getId());
        if (items.isEmpty()) {
            throw exception(TEMPLATE_SOURCE_EMPTY);
        }

        PlanDO template = new PlanDO();
        // customer_id 是 NOT NULL，模板本身没有客户，沿用源方案的客户只是为了满足约束；
        // 模板列表不展示客户，套用时客户由调用方重新指定。
        template.setCustomerId(source.getCustomerId());
        template.setProjectName(source.getProjectName());
        template.setName(reqVO.getName().trim());
        template.setDescription(reqVO.getDescription() != null ? reqVO.getDescription() : source.getDescription());
        template.setStatus(1);
        template.setDeptId(source.getDeptId());
        template.setIsTemplate(Boolean.TRUE);
        // 金额是快照，只用于列表卡片展示「这个包大概多少钱」；套用时会重新算价
        template.setTotalAmount(source.getTotalAmount());
        template.setFinalAmount(source.getFinalAmount());
        template.setDiscount(source.getDiscount());
        planMapper.insert(template);

        // 房间：只保留名字与排序（设计轮廓刻意不带）
        Map<Long, Long> roomIdMap = new HashMap<>(Math.max(4, rooms.size() * 2));
        int roomSort = 1;
        for (PlanRoomDO room : rooms) {
            PlanRoomDO copy = new PlanRoomDO();
            copy.setPlanId(template.getId());
            copy.setName(room.getName());
            copy.setSort(room.getSort() != null ? room.getSort() : roomSort);
            planRoomMapper.insert(copy);
            roomIdMap.put(room.getId(), copy.getId());
            roomSort++;
        }

        // 明细：保留产品 / 数量 / 双价 / 赠送 / 备注，清掉点位
        List<PlanTemplateItemDO> presetRows = new ArrayList<>(items.size());
        int itemSort = 1;
        for (PlanItemDO item : items) {
            PlanItemDO copy = new PlanItemDO();
            copy.setPlanId(template.getId());
            copy.setRoomId(item.getRoomId() == null ? null : roomIdMap.get(item.getRoomId()));
            copy.setProductId(item.getProductId());
            copy.setQuantity(item.getQuantity());
            copy.setOriginPrice(item.getOriginPrice());
            copy.setFinalPrice(item.getFinalPrice());
            copy.setAmount(item.getAmount());
            copy.setIsGift(item.getIsGift());
            copy.setRemark(item.getRemark());
            copy.setSort(item.getSort() != null ? item.getSort() : itemSort);
            planItemMapper.insert(copy);

            PlanTemplateItemDO preset = new PlanTemplateItemDO();
            preset.setTemplateId(template.getId());
            preset.setRoomName(roomNameOf(rooms, item.getRoomId()));
            preset.setProductId(item.getProductId());
            preset.setQuantity(item.getQuantity());
            preset.setSort(itemSort);
            presetRows.add(preset);
            itemSort++;
        }
        for (PlanTemplateItemDO preset : presetRows) {
            planTemplateItemMapper.insert(preset);
        }
        return template.getId();
    }

    /**
     * 用模板生成新方案
     *
     * 走 PlanService.createPlan 而不是自己插行，原因有两个：
     *   1. 必须按**当前**产品价与当前折扣重新算价（模板里的金额是快照，可能已过期）
     *   2. 最低零售价校验、附加费、折扣开关这些规则只应该有一份实现
     * createPlan 内部自己开事务并处理撞号重试，所以这里**不加 @Transactional**
     * （外层事务会让 DuplicateKeyException 把整个事务标记成 rollback-only，重试必然失败）。
     *
     * 设计数据因此天然为空：createPlan 只写房间名与明细，不写任何坐标。
     */
    public Long applyTemplate(PlanTemplateApplyReqVO reqVO) {
        PlanDO template = planMapper.selectById(reqVO.getTemplateId());
        if (template == null || !Boolean.TRUE.equals(template.getIsTemplate())) {
            throw exception(TEMPLATE_NOT_EXISTS);
        }

        List<PlanRoomDO> rooms = planRoomMapper.selectListByPlanId(template.getId());
        List<PlanItemDO> items = planItemMapper.selectListByPlanId(template.getId());
        if (items.isEmpty()) {
            throw exception(TEMPLATE_APPLY_EMPTY);
        }

        PlanSaveReqVO req = new PlanSaveReqVO();
        req.setCustomerId(reqVO.getCustomerId());
        req.setName(reqVO.getName());
        req.setProjectName(reqVO.getProjectName() != null ? reqVO.getProjectName() : template.getProjectName());
        req.setDescription(reqVO.getDescription() != null ? reqVO.getDescription() : template.getDescription());
        req.setStatus(1);
        req.setDiscount(template.getDiscount());
        // deptId 刻意不传：新方案要落在**操作人**的门店，而不是模板作者的门店
        req.setRooms(buildRooms(rooms));
        req.setItems(buildItems(rooms, items));
        return planService.createPlan(req);
    }

    /**
     * 另存为新方案（历史方案复用 / 改版）
     *
     * 与模板套用同源：复制房间名与产品清单，走 planService.createPlan 按当前产品价重新算价，
     * 户型图 / 房间轮廓 / 点位坐标不继承。源方案与副本从此脱钩。
     * 源方案不存在或为模板（请走模板套用）时拒绝。
     */
    public Long copyPlan(PlanCopyReqVO reqVO) {
        PlanDO source = planMapper.selectById(reqVO.getPlanId());
        if (source == null || Boolean.TRUE.equals(source.getIsTemplate())) {
            throw exception(TEMPLATE_SOURCE_NOT_EXISTS);
        }
        assertPlanDept(source.getDeptId());

        List<PlanRoomDO> rooms = planRoomMapper.selectListByPlanId(source.getId());
        List<PlanItemDO> items = planItemMapper.selectListByPlanId(source.getId());
        if (items.isEmpty()) {
            throw exception(TEMPLATE_SOURCE_EMPTY);
        }

        PlanSaveReqVO req = new PlanSaveReqVO();
        req.setCustomerId(reqVO.getCustomerId() != null ? reqVO.getCustomerId() : source.getCustomerId());
        String name = reqVO.getName() == null ? "" : reqVO.getName().trim();
        req.setName(name.isEmpty() ? source.getName() + " 副本" : name);
        req.setProjectName(reqVO.getProjectName() != null ? reqVO.getProjectName() : source.getProjectName());
        req.setDescription(reqVO.getDescription() != null ? reqVO.getDescription() : source.getDescription());
        req.setStatus(1);
        req.setDiscount(source.getDiscount());
        // deptId 不传：副本落在操作人门店
        req.setRooms(buildRooms(rooms));
        req.setItems(buildItems(rooms, items));
        return planService.createPlan(req);
    }

    /** 删模板：模板本体 + 房间 + 明细 + 预置快照一起清掉 */
    @Transactional(rollbackFor = Exception.class)
    public void deleteTemplate(Long id) {
        PlanDO template = id == null ? null : planMapper.selectById(id);
        if (template == null) {
            throw exception(TEMPLATE_NOT_EXISTS);
        }
        // 只允许删模板行：拿普通方案的 id 调这个接口，等于给了一条绕过方案列表的删除通道
        if (!Boolean.TRUE.equals(template.getIsTemplate())) {
            throw exception(TEMPLATE_NOT_EXISTS);
        }
        assertPlanDept(template.getDeptId());

        planTemplateItemMapper.deleteByTemplateId(id);
        planRoomMapper.deleteByPlanId(id);
        planItemMapper.deleteByPlanId(id);
        planMapper.deleteById(id);
    }

    // ==================== 私有 ====================

    private List<PlanSaveReqVO.Room> buildRooms(List<PlanRoomDO> rooms) {
        List<PlanSaveReqVO.Room> list = new ArrayList<>(rooms.size());
        for (PlanRoomDO room : rooms) {
            PlanSaveReqVO.Room r = new PlanSaveReqVO.Room();
            r.setName(room.getName());
            r.setSort(room.getSort());
            list.add(r);
        }
        return list;
    }

    private List<PlanSaveReqVO.Item> buildItems(List<PlanRoomDO> rooms, List<PlanItemDO> items) {
        Map<Long, Integer> indexOfRoom = new HashMap<>(Math.max(4, rooms.size() * 2));
        for (int i = 0; i < rooms.size(); i++) {
            indexOfRoom.put(rooms.get(i).getId(), i);
        }
        List<PlanSaveReqVO.Item> list = new ArrayList<>(items.size());
        for (PlanItemDO item : items) {
            PlanSaveReqVO.Item it = new PlanSaveReqVO.Item();
            Integer index = item.getRoomId() == null ? null : indexOfRoom.get(item.getRoomId());
            // -1 = 未分配房间（与 PlanSaveReqVO.Item#roomIndex 的约定一致）
            it.setRoomIndex(index == null ? -1 : index);
            it.setProductId(item.getProductId());
            it.setQuantity(item.getQuantity());
            it.setIsGift(item.getIsGift());
            it.setRemark(item.getRemark());
            list.add(it);
        }
        return list;
    }

    private String roomNameOf(List<PlanRoomDO> rooms, Long roomId) {
        if (roomId == null) {
            return null;
        }
        for (PlanRoomDO room : rooms) {
            if (roomId.equals(room.getId())) {
                return room.getName();
            }
        }
        return null;
    }

    /** 归属校验：模板的写/删必须落在同一门店，越权翻译成方案域自己的错误码 */
    private void assertPlanDept(Long dataDeptId) {
        try {
            DeptScopeUtils.assertSameDept(dataDeptId);
        } catch (IllegalArgumentException e) {
            throw exception(PLAN_NO_PERMISSION);
        }
    }
}
