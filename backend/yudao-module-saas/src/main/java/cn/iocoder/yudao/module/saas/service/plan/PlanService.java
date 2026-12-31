/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import java.util.List;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanCostPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanCostRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanPreviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleContractDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanConfigDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanRoomDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.mysql.contract.EleContractMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanDocMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanFloorplanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanFloorplanVariantMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMaterialMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanOpeningMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanRoomMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanShareActivityMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanShareMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanShareReceiptMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanWallMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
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
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.*;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;

/**
 * 方案与报价 Service
 *
 * 这个类是整套系统的价值核心。它做的不是 CRUD，而是「配单算价」：
 *
 *   选品 → 分房间 → 整单折扣 → 逐行重算 → 校验最低零售价 → 双价落库
 *
 * 三条必须守住的规则：
 *   1. 折扣率存比率（0.85），不存金额 —— 逐行重算不会累积误差
 *   2. 每行同时存原价与折后价 —— 双价显示与成本核算都要用
 *   3. 折后单价不得低于最低零售价 —— 击穿就是亏钱，直接拒绝并指明是哪个产品
 */
@Service
@Validated
@Slf4j
public class PlanService {

    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    /** 方案号当天序号上限（5 位）。用完就报错，不回绕 —— 回绕等于主动制造撞号 */
    private static final int PLAN_NO_MAX_SEQ = 99999;
    /** 撞号重试次数：并发量小，3 次足够；再多说明取号逻辑本身有问题 */
    private static final int PLAN_NO_MAX_ATTEMPTS = 3;

    @Resource
    private PlanMapper planMapper;
    @Resource
    private PlanRoomMapper planRoomMapper;
    @Resource
    private PlanItemMapper planItemMapper;
    @Resource
    private PlanFloorplanMapper planFloorplanMapper;
    @Resource
    private PlanFloorplanVariantMapper planFloorplanVariantMapper;
    @Resource
    private PlanWallMapper planWallMapper;
    @Resource
    private PlanOpeningMapper planOpeningMapper;
    @Resource
    private PlanDocMapper planDocMapper;
    @Resource
    private PlanMaterialMapper planMaterialMapper;
    @Resource
    private PlanShareMapper planShareMapper;
    @Resource
    private PlanShareReceiptMapper planShareReceiptMapper;
    @Resource
    private PlanShareActivityMapper planShareActivityMapper;
    @Resource
    private ProductMapper productMapper;
    @Resource
    private CustomerMapper customerMapper;
    @Resource
    private ProjectMapper projectMapper;
    @Resource
    private EleContractMapper eleContractMapper;
    /**
     * 配单配置（算价规则的唯一来源）
     *
     * 算价不再只认写死的规则：安装费/调试费的算法、折扣开不开、最低毛利率预警都从这里读。
     * 读不到配置行时它返回「等价于旧行为」的默认值，所以没跑 SQL 的租户金额不变。
     */
    @Resource
    private PlanConfigService planConfigService;
    @Resource
    private PlatformTransactionManager transactionManager;

    // ==================== 写 ====================

    /**
     * 创建方案
     *
     * 方案号靠「当天最大号 + 1」，并发下仍可能两个事务取到同一个号，
     * 所以用唯一索引兜底 + 短事务重试，而不是把整个方法包在一个 @Transactional 里
     * （那样第一次撞号会把外层事务标记成 rollback-only，后面重试全跟着回滚）。
     */
    public Long createPlan(PlanSaveReqVO reqVO) {
        validateBase(reqVO);
        // 算价与取号无关，放事务外算一次，重试时不用重复计算
        CalcResult calc = calculate(reqVO);

        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (int attempt = 1; ; attempt++) {
            try {
                return template.execute(status -> doCreatePlan(reqVO, calc));
            } catch (DuplicateKeyException e) {
                if (attempt >= PLAN_NO_MAX_ATTEMPTS) {
                    log.error("[createPlan][方案号连续 {} 次冲突] name={}", attempt, reqVO.getName());
                    throw exception(PLAN_NO_CONFLICT);
                }
                log.warn("[createPlan][方案号冲突，重试第 {} 次] name={}", attempt, reqVO.getName());
            }
        }
    }

    /**
     * 创建空白方案草稿（需求确认单 → 方案设计器联动专用）。
     *
     * <p>与 {@link #createPlan(PlanSaveReqVO)} 的区别：不要求产品明细、不调用算价，
     * 只落方案主表与可选占位房间，金额为 0、状态为草稿（1），不生成分享链接、不冻结报价。
     * 调用方（ReceptionService）负责需求单已确认校验、客户/数据范围校验与 plan_id 幂等关联，
     * 并在外层短事务内调用本方法；方案号冲突时由调用方回滚整个事务后重试。
     */
    public PlanDO createDraftPlan(Long customerId, Long deptId, String projectName, String name,
                                  String description, List<String> roomNames) {
        if (customerId == null || customerMapper.selectById(customerId) == null) {
            throw exception(PLAN_CUSTOMER_NOT_EXISTS);
        }
        PlanDO plan = new PlanDO();
        plan.setCustomerId(customerId);
        plan.setDeptId(resolveDeptId(deptId));
        plan.setProjectName(truncatePlanText(projectName, 128));
        plan.setPlanNo(nextPlanNo());
        plan.setName(truncatePlanText(name, 128));
        plan.setDescription(description);
        plan.setStatus(1);
        plan.setTotalAmount(ZERO);
        plan.setDiscount(ONE.setScale(2, RoundingMode.HALF_UP));
        plan.setFinalAmount(ZERO);
        plan.setIsTemplate(false);
        planMapper.insert(plan);

        List<PlanSaveReqVO.Room> rooms = new ArrayList<>();
        if (roomNames != null) {
            int sort = 1;
            for (String roomName : roomNames) {
                if (roomName == null || roomName.isBlank()) {
                    continue;
                }
                PlanSaveReqVO.Room room = new PlanSaveReqVO.Room();
                room.setName(roomName.trim());
                room.setSort(sort++);
                rooms.add(room);
            }
        }
        saveRooms(plan.getId(), rooms);
        return plan;
    }

    private static String truncatePlanText(String text, int maxLength) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.trim();
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    /** 真正的落库：取号 → 主表 → 房间 → 明细，全部在调用方给的事务里 */
    private Long doCreatePlan(PlanSaveReqVO reqVO, CalcResult calc) {
        PlanDO plan = BeanUtils.toBean(reqVO, PlanDO.class);
        plan.setId(null);
        plan.setPlanNo(nextPlanNo());
        plan.setDeptId(resolveDeptId(reqVO.getDeptId()));
        if (plan.getStatus() == null) {
            plan.setStatus(1);
        }
        if (plan.getIsTemplate() == null) {
            plan.setIsTemplate(false);
        }

        // 算价结果落库（只落 totalAmount / finalAmount / discount）
        plan.setTotalAmount(calc.totalAmount);
        plan.setFinalAmount(calc.finalAmount);
        plan.setDiscount(calc.discount);

        planMapper.insert(plan);

        // 房间 → 拿到真实 id，建立 index → id 映射
        List<Long> roomIds = saveRooms(plan.getId(), reqVO.getRooms());
        // 明细
        saveItems(plan.getId(), reqVO.getItems(), roomIds, calc);

        return plan.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updatePlan(PlanSaveReqVO reqVO) {
        PlanDO exists = reqVO.getId() == null ? null : planMapper.selectById(reqVO.getId());
        if (exists == null) {
            throw exception(PLAN_NOT_EXISTS);
        }
        // 归属校验必须在任何写库之前：updateById 只按 id 改，不校验归属，
        // 方案 id 又是连号，拿到别家 id 就能把对方整单（含全部房间与明细）覆盖成自己的报价
        assertPlanDept(exists.getDeptId());
        validateBase(reqVO);

        PlanDO plan = BeanUtils.toBean(reqVO, PlanDO.class);
        plan.setPlanNo(null); // 编号不允许改
        // 归属门店在创建时确定：让 B 门店的人编辑 A 门店的方案，不该把方案搬到 B 门店去
        // （置 null 只是让 updateById 跳过该列，不会把库里的 dept_id 清空）
        plan.setDeptId(null);

        CalcResult calc = calculate(reqVO);
        plan.setTotalAmount(calc.totalAmount);
        plan.setFinalAmount(calc.finalAmount);
        plan.setDiscount(calc.discount);
        planMapper.updateById(plan);

        // 从属实体整体替换：先删后插（房间与明细都是方案的子集，不需要保留 id）
        //
        // 但设计器画的内容必须保住：户型图上的房间轮廓与点位坐标是用户手工摆的，
        // 一旦在这里被删重建，就等于「改个折扣把画了半小时的图清空」。
        // 所以删之前先按业务键快照，重建后回填：
        //   房间 → 按 name 匹配（name 是方案内房间的业务标识）
        //   点位 → 按 (房间名, 产品id) 匹配
        // 匹配不上的（这次新加的房间/产品）保持默认空值，是符合预期的。
        Map<String, PlanRoomDO> oldRoomShapes = snapshotRoomShapes(reqVO.getId());
        Map<String, PlanItemDO> oldItemPositions = snapshotItemPositions(reqVO.getId());

        planRoomMapper.deleteByPlanId(reqVO.getId());
        planItemMapper.deleteByPlanId(reqVO.getId());
        List<Long> roomIds = saveRooms(reqVO.getId(), reqVO.getRooms());
        saveItems(reqVO.getId(), reqVO.getItems(), roomIds, calc);

        // 回填设计数据（必须在 saveRooms / saveItems 之后，那时新 id 才存在）
        restoreRoomShapes(roomIds, oldRoomShapes);
        restoreItemPositions(reqVO.getId(), oldItemPositions);
    }

    /**
     * 删库前快照房间的「设计属性」：轮廓、所属户型图、面积。
     * key = 房间名。只取设计相关字段，业务字段（sort 等）不保留。
     */
    private Map<String, PlanRoomDO> snapshotRoomShapes(Long planId) {
        List<PlanRoomDO> rooms = planRoomMapper.selectListByPlanId(planId);
        Map<String, PlanRoomDO> snap = new HashMap<>(Math.max(4, rooms.size() * 2));
        for (PlanRoomDO r : rooms) {
            if (r.getName() == null) {
                continue;
            }
            PlanRoomDO keep = new PlanRoomDO();
            keep.setFloorplanId(r.getFloorplanId());
            keep.setShapeType(r.getShapeType());
            keep.setRectX(r.getRectX());
            keep.setRectY(r.getRectY());
            keep.setRectW(r.getRectW());
            keep.setRectH(r.getRectH());
            keep.setPolygon(r.getPolygon());
            keep.setAreaSqm(r.getAreaSqm());
            snap.put(r.getName(), keep);
        }
        return snap;
    }

    /**
     * 删库前快照点位的坐标与类型。key = 房间名 + '|' + 产品 id。
     * 未挂房间的点位用空 roomName 参与拼接，同样能对上。
     */
    private Map<String, PlanItemDO> snapshotItemPositions(Long planId) {
        Map<Long, String> roomNames = new HashMap<>();
        for (PlanRoomDO r : planRoomMapper.selectListByPlanId(planId)) {
            roomNames.put(r.getId(), r.getName() == null ? "" : r.getName());
        }
        List<PlanItemDO> items = planItemMapper.selectListByPlanId(planId);
        Map<String, PlanItemDO> snap = new HashMap<>(Math.max(4, items.size() * 2));
        for (PlanItemDO it : items) {
            String key = roomNames.getOrDefault(it.getRoomId(), "") + "|" + it.getProductId();
            PlanItemDO keep = new PlanItemDO();
            keep.setPosX(it.getPosX());
            keep.setPosY(it.getPosY());
            keep.setPointType(it.getPointType());
            keep.setRotation(it.getRotation());
            keep.setIconKey(it.getIconKey());
            snap.put(key, keep);
        }
        return snap;
    }

    /** 把快照里的房间轮廓回填到重建后的房间上（按 name 匹配） */
    private void restoreRoomShapes(List<Long> newRoomIds, Map<String, PlanRoomDO> snap) {
        if (newRoomIds == null || newRoomIds.isEmpty() || snap.isEmpty()) {
            return;
        }
        // 一次查全：房间数量不多，但「每个房间查一次」在批量重建时会被放大成 N 次往返
        Map<Long, PlanRoomDO> roomMap = planRoomMapper.selectByIds(newRoomIds).stream()
                .collect(Collectors.toMap(PlanRoomDO::getId, Function.identity(), (a, b) -> a));
        for (Long roomId : newRoomIds) {
            PlanRoomDO room = roomMap.get(roomId);
            if (room == null || room.getName() == null) {
                continue;
            }
            PlanRoomDO shape = snap.get(room.getName());
            if (shape == null) {
                continue;
            }
            // 只写设计属性。updateById 跳过 null，所以没画过的房间不会被写成空
            shape.setId(roomId);
            planRoomMapper.updateById(shape);
        }
    }

    /** 把快照里的点位坐标回填到重建后的明细上（按 房间名 + 产品 匹配） */
    private void restoreItemPositions(Long planId, Map<String, PlanItemDO> snap) {
        if (snap.isEmpty()) {
            return;
        }
        Map<Long, String> roomNames = new HashMap<>();
        for (PlanRoomDO r : planRoomMapper.selectListByPlanId(planId)) {
            roomNames.put(r.getId(), r.getName() == null ? "" : r.getName());
        }
        for (PlanItemDO it : planItemMapper.selectListByPlanId(planId)) {
            String key = roomNames.getOrDefault(it.getRoomId(), "") + "|" + it.getProductId();
            PlanItemDO shape = snap.get(key);
            if (shape == null) {
                continue;
            }
            shape.setId(it.getId());
            planItemMapper.updateById(shape);
        }
    }

    /**
     * 只重算并回写方案总额（不改明细）
     *
     * <b>为什么需要它</b>：金额有两个入口 ——
     * 「整单保存」（走 {@link #calculate}）和「设计器在画布上加点位/删点位」。
     * 后者以前只写了 {@code plan_item} 的金额，**没回写 {@code plan_main.total_amount}**，
     * 于是设计师加了一台 1199 的空调，报价页还是老数字，而设备清单页已经算上新设备 ——
     * 客户看到的报价少一台设备，两页自己打架且不报错。
     *
     * <b>为什么复用私有 calculate 而不是另写一套</b>：
     * 折扣、允许打折的产品、最低零售价、附加费三种模式、毛利率预警都在 calculate 里，
     * 复制一份必然出现「整单保存算得对、设计器加点位算得不一样」。
     *
     * <b>失败不抛给前端</b>：设计器点一下就该成功。历史点位里有产品下架或击穿最低价时，
     * calculate 会抛业务异常 —— 那种情况记日志、保留原总额，比让用户卡在画布上强。
     */
    public void recalculateAmount(Long planId) {
        PlanDO plan = planId == null ? null : planMapper.selectById(planId);
        if (plan == null) {
            return;
        }
        List<PlanItemDO> items = planItemMapper.selectListByPlanId(planId);
        if (items == null || items.isEmpty()) {
            // 点位删光了：总额归零，不要当成「空方案」抛 PLAN_ITEM_EMPTY
            plan.setTotalAmount(BigDecimal.ZERO);
            plan.setFinalAmount(BigDecimal.ZERO);
            planMapper.updateById(plan);
            return;
        }
        PlanSaveReqVO reqVO = new PlanSaveReqVO();
        reqVO.setDiscount(plan.getDiscount());
        List<PlanSaveReqVO.Item> reqItems = new ArrayList<>(items.size());
        for (PlanItemDO item : items) {
            PlanSaveReqVO.Item reqItem = new PlanSaveReqVO.Item();
            reqItem.setProductId(item.getProductId());
            reqItem.setQuantity(item.getQuantity());
            reqItem.setIsGift(item.getIsGift());
            reqItem.setRemark(item.getRemark());
            reqItems.add(reqItem);
        }
        reqVO.setItems(reqItems);
        try {
            CalcResult calc = calculate(reqVO);
            plan.setTotalAmount(calc.totalAmount);
            plan.setFinalAmount(calc.finalAmount);
            plan.setDiscount(calc.discount);
            planMapper.updateById(plan);
        } catch (Exception e) {
            log.warn("[recalculateAmount][方案({}) 重算失败，保留原总额 {}]", planId, plan.getTotalAmount(), e);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void deletePlan(Long id) {
        PlanDO exists = id == null ? null : planMapper.selectById(id);
        if (exists == null) {
            throw exception(PLAN_NOT_EXISTS);
        }
        // 删除是全物理删：房间、明细、户型图都跟着没了。同样不能只判存在
        assertPlanDept(exists.getDeptId());
        // 项目 / 合同只存 plan_id，方案一删就变成悬空引用：
        // 施工范围查不到方案、合同金额对不上来源。与班级「先删课次和报名」同一口径。
        Long projects = projectMapper.selectCount(ProjectDO::getPlanId, id);
        Long contracts = eleContractMapper.selectCount(EleContractDO::getPlanId, id);
        if ((projects != null && projects > 0) || (contracts != null && contracts > 0)) {
            throw exception(PLAN_HAS_DOWNSTREAM_REFERENCE, exists.getName(), projects, contracts);
        }
        // 方案下的所有从属数据必须随方案一起清理，否则会留下孤儿记录与可继续访问的公开链路：
        // 墙体 / 门窗 / 户型变体 / 生成文档 / 材料清单 / 分享链接 / 回执 / 访问活动 / 房间 / 明细 / 户型图。
        planOpeningMapper.deleteByPlanId(id);
        planWallMapper.deleteByPlanId(id);
        planFloorplanVariantMapper.deleteByPlanId(id);
        planDocMapper.deleteByPlanId(id);
        planMaterialMapper.deleteByPlanId(id);
        planShareReceiptMapper.deleteByPlanId(id);
        planShareActivityMapper.deleteByPlanId(id);
        planShareMapper.deleteByPlanId(id);
        planRoomMapper.deleteByPlanId(id);
        planItemMapper.deleteByPlanId(id);
        // 户型图必须一起删：它是 plan 的从属数据（一张底图 + 楼层），
        // 漏删会留下孤儿记录和底图引用，删掉的方案在存储层还占着东西
        planFloorplanMapper.deleteByPlanId(id);
        planMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deletePlanList(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        ids.forEach(this::deletePlan);
    }

    // ==================== 读 ====================

    public PageResult<PlanDO> getPlanPage(PlanPageReqVO reqVO) {
        // 数据范围收束：不传 deptId 时限定到本部门，而不是返回全租户
        // （完整度审查 Must fix #1：示例门店甲原本能翻到示例门店乙的方案与报价）
        reqVO.setDeptId(DeptScopeUtils.resolveScopeDeptId(reqVO.getDeptId()));
        return planMapper.selectPage(reqVO);
    }

    /**
     * 取方案完整结构（主表 + 房间 + 明细 + 产品信息）
     */
    public PlanRespVO getPlanDetail(Long id) {
        PlanDO plan = planMapper.selectById(id);
        if (plan == null) {
            return null;
        }
        // v1.1.2：直读方案详情（含客户 PII / 报价）前补部门归属校验，越权走 PLAN_NO_PERMISSION 业务码
        assertPlanDept(plan.getDeptId());
        PlanRespVO vo = BeanUtils.toBean(plan, PlanRespVO.class);

        // 客户信息
        CustomerDO customer = customerMapper.selectById(plan.getCustomerId());
        if (customer != null) {
            vo.setCustomerName(customer.getName());
            vo.setCustomerPhone(customer.getPhone());
        }

        // 房间
        List<PlanRoomDO> rooms = planRoomMapper.selectListByPlanId(id);
        Map<Long, String> roomNameMap = rooms.stream()
                .collect(Collectors.toMap(PlanRoomDO::getId, PlanRoomDO::getName, (a, b) -> a));
        vo.setRooms(BeanUtils.toBean(rooms, PlanRespVO.RoomVO.class));

        // 明细分批查产品信息（一次 IN 查询，避免 N+1）
        List<PlanItemDO> items = planItemMapper.selectListByPlanId(id);
        if (items.isEmpty()) {
            vo.setItems(List.of());
            return vo;
        }
        Set<Long> productIds = items.stream().map(PlanItemDO::getProductId).collect(Collectors.toSet());
        Map<Long, ProductDO> productMap = loadVisibleProductMap(productIds);

        List<PlanRespVO.ItemVO> itemVOs = items.stream().map(it -> {
            PlanRespVO.ItemVO iv = BeanUtils.toBean(it, PlanRespVO.ItemVO.class);
            iv.setRoomName(roomNameMap.get(it.getRoomId()));
            ProductDO p = productMap.get(it.getProductId());
            if (p != null) {
                iv.setProductName(p.getName());
                iv.setProductModel(p.getModel());
                iv.setUnit(p.getUnit());
            }
            return iv;
        }).collect(Collectors.toList());
        vo.setItems(itemVOs);
        return vo;
    }


    /**
     * 算价预览（不落库）
     *
     * 与 create/update 用同一套 calculate，保证「预览看到的」和「保存下来的」完全一致。
     * 这一层存在的意义：前端不该自己再实现一遍价格规则，否则迟早算出两个不同的数。
     */
    public PlanPreviewRespVO preview(PlanSaveReqVO reqVO) {
        CalcResult calc = calculate(reqVO);

        PlanPreviewRespVO vo = new PlanPreviewRespVO();
        vo.setDiscount(calc.discount);
        vo.setTotalAmount(calc.totalAmount);
        vo.setSurchargeAmount(calc.surchargeAmount);
        vo.setInstallFee(calc.installFee);
        vo.setDebugFee(calc.debugFee);
        vo.setFinalAmount(calc.finalAmount);
        BigDecimal productAmount = calc.finalAmount.subtract(calc.surchargeAmount);
        vo.setProductAmount(productAmount);
        vo.setDiscountAmount(calc.totalAmount.subtract(productAmount));
        // 配单配置带来的提示：毛利率低于最低毛利率时带 warn（前端提示，不阻断保存）
        vo.setWarn(calc.warn);
        vo.setWarnMessage(calc.warnMessage);
        vo.setGrossRate(calc.grossRate);
        vo.setMinGrossRate(calc.minGrossRate);

        // 行明细带上产品名，前端直接渲染
        Set<Long> ids = calc.lines.stream().map(l -> l.productId).collect(Collectors.toSet());
        Map<Long, ProductDO> productMap = loadVisibleProductMap(ids);
        List<PlanRespVO.ItemVO> lines = calc.lines.stream().map(l -> {
            PlanRespVO.ItemVO iv = new PlanRespVO.ItemVO();
            iv.setProductId(l.productId);
            iv.setQuantity(l.quantity);
            iv.setOriginPrice(l.originPrice);
            iv.setFinalPrice(l.finalPrice);
            iv.setAmount(l.amount);
            iv.setIsGift(l.isGift);
            iv.setRemark(l.remark);
            ProductDO p = productMap.get(l.productId);
            if (p != null) {
                iv.setProductName(p.getName());
                iv.setProductModel(p.getModel());
                iv.setUnit(p.getUnit());
            }
            return iv;
        }).collect(Collectors.toList());
        vo.setItems(lines);
        return vo;
    }


    /**
     * 给方案列表补客户名
     *
     * 列表页要显示"这是谁的方案"，但 PlanDO 只存 customerId。
     * 用一次 IN 查询批量取，不做 N+1。
     */
    public void enrichCustomer(List<PlanDO> plans, List<PlanRespVO> vos) {
        if (plans == null || plans.isEmpty()) {
            return;
        }
        Set<Long> ids = plans.stream().map(PlanDO::getCustomerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return;
        }
        // 注意：不用 selectByIds 的单条 selectOne 路径，避免触发游标
        Map<Long, CustomerDO> map = customerMapper.selectByIds(ids).stream()
                .collect(Collectors.toMap(CustomerDO::getId, Function.identity(), (a, b) -> a));
        for (int i = 0; i < vos.size(); i++) {
            CustomerDO c = map.get(plans.get(i).getCustomerId());
            if (c != null) {
                vos.get(i).setCustomerName(c.getName());
                vos.get(i).setCustomerPhone(c.getPhone());
            }
        }
    }

    // ==================== 成本核算 ====================

    /**
     * 单个方案的成本分析
     *
     * 成本按**当前**成本价重算，不读 plan_main.cost_amount ——
     * 成本价随时会被改，落库的那个数只适合做列表页的粗筛。
     *
     * 三个容易算错的地方：
     *   1. 赠品也要算成本（金额 0，成本照付），所以赠品行的毛利一定是负数
     *   2. 成本价未维护（null 或 0）按 0 计入，但打 priceIsStale 标记 + warning
     *   3. 实收为 0 时毛利率返回 null —— 不能返回 Infinity，也不能返回 100%
     */
    public PlanCostRespVO getPlanCost(Long id) {
        PlanDO plan = planMapper.selectById(id);
        if (plan == null) {
            throw exception(PLAN_NOT_EXISTS);
        }
        // v1.1.2：成本分析直读同样补部门归属校验
        assertPlanDept(plan.getDeptId());

        PlanCostRespVO vo = new PlanCostRespVO();
        vo.setPlanId(plan.getId());
        vo.setPlanNo(plan.getPlanNo());
        vo.setPlanName(plan.getName());
        vo.setCustomerId(plan.getCustomerId());
        vo.setStatus(plan.getStatus());
        vo.setCreateTime(plan.getCreateTime());
        vo.setTotalAmount(scale2(plan.getTotalAmount()));
        vo.setFinalAmount(scale2(plan.getFinalAmount()));

        CustomerDO customer = customerMapper.selectById(plan.getCustomerId());
        if (customer != null) {
            vo.setCustomerName(customer.getName());
        }

        List<PlanItemDO> items = planItemMapper.selectListByPlanId(id);
        if (items.isEmpty()) {
            vo.setCostAmount(scale2(ZERO));
            vo.setGrossProfit(vo.getFinalAmount());
            vo.setGrossRate(costRate(vo.getGrossProfit(), vo.getFinalAmount(), vo.getCostAmount()));
            vo.setStaleCount(0);
            vo.setItems(List.of());
            vo.setWarnings(List.of());
            applyCostVisibility(vo);
            return vo;
        }

        Set<Long> productIds = items.stream().map(PlanItemDO::getProductId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, ProductDO> productMap = loadVisibleProductMap(productIds);

        BigDecimal costTotal = ZERO;
        int staleCount = 0;
        // 同一产品可能出现在多个房间，提示只出一条
        Map<Long, String> staleWarnings = new LinkedHashMap<>();
        List<PlanCostRespVO.ItemVO> itemVOs = new ArrayList<>(items.size());

        for (PlanItemDO it : items) {
            int qty = it.getQuantity() == null ? 1 : it.getQuantity(); // 0 与负数由 PlanSaveReqVO 的 @Min 拦截
            ProductDO p = productMap.get(it.getProductId());
            BigDecimal unitCost = p == null ? null : p.getCostPrice();
            boolean stale = unitCost == null || unitCost.compareTo(ZERO) <= 0;

            BigDecimal lineCost = stale ? ZERO
                    : unitCost.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineAmount = scale2(it.getAmount());
            BigDecimal lineGross = lineAmount.subtract(scale2(lineCost));

            PlanCostRespVO.ItemVO iv = new PlanCostRespVO.ItemVO();
            iv.setProductId(it.getProductId());
            iv.setProductName(p == null ? null : p.getName());
            iv.setProductModel(p == null ? null : p.getModel());
            iv.setQuantity(qty);
            // 未维护时给 null 而不是 0：前端要能区分「成本 0 元」和「压根没填」
            iv.setCostPrice(stale ? null : scale2(unitCost));
            iv.setCostAmount(scale2(lineCost));
            iv.setFinalPrice(scale2(it.getFinalPrice()));
            iv.setAmount(lineAmount);
            iv.setGrossProfit(lineGross);
            iv.setGrossRate(costRate(lineGross, lineAmount, scale2(lineCost)));
            iv.setIsGift(Boolean.TRUE.equals(it.getIsGift()));
            iv.setPriceIsStale(stale);
            itemVOs.add(iv);

            costTotal = costTotal.add(lineCost);
            if (stale) {
                staleCount++;
                String name = p == null ? ("#" + it.getProductId()) : p.getName();
                staleWarnings.putIfAbsent(it.getProductId(),
                        "产品「" + name + "」未维护成本价，毛利计算不准确");
            }
        }

        vo.setCostAmount(scale2(costTotal));
        vo.setGrossProfit(vo.getFinalAmount().subtract(vo.getCostAmount()));
        vo.setGrossRate(costRate(vo.getGrossProfit(), vo.getFinalAmount(), vo.getCostAmount()));
        vo.setStaleCount(staleCount);
        vo.setItems(itemVOs);
        vo.setWarnings(new ArrayList<>(staleWarnings.values()));
        applyCostVisibility(vo);
        return vo;
    }

    /**
     * 方案成本分页
     *
     * 成本合计由一条 SQL 聚合（plan_main LEFT JOIN plan_item LEFT JOIN prd_product），
     * 不是逐个方案回查明细 —— 那会变成 N+1。
     *
     * 这里**不按状态过滤**：报价阶段就要能看见毛利（否则销售签完单才知道不赚钱）。
     * 返回里带 status，做「已签约」口径的统计时由调用方过滤 status >= 3 ——
     * 草稿方案的 finalAmount 是报价，不是成交。
     */
    public PageResult<PlanCostRespVO> getPlanCostPage(PlanCostPageReqVO reqVO) {
        Long tenantId = TenantContextHolder.getTenantId();
        LocalDateTime startTime = reqVO.getStartDate() == null ? null : reqVO.getStartDate().atStartOfDay();
        // 止日期当天要算进来，所以取次日零点做开区间
        LocalDateTime endTime = reqVO.getEndDate() == null ? null : reqVO.getEndDate().plusDays(1).atStartOfDay();
        // 这一页是成本与毛利，不是普通列表：SQL 是独立写的聚合，不经过 selectPage，
        // 所以部门范围要在这里显式算出来传下去。
        //   - 超管：null → 空列表 → Mapper 里的 <if> 不加条件（看全租户，与原来一致）
        //   - 普通账号：本部门 + 所有下级
        //   - 未挂部门的账号：按 dept=0 收束，不能让「没配部门」变成权限最大（与 applyScope 同一口径）
        Long scopeDeptId = DeptScopeUtils.resolveScopeDeptId(null);
        List<Long> deptIds;
        if (scopeDeptId != null) {
            deptIds = DeptScopeUtils.getDescendantIdsCached(scopeDeptId);
        } else {
            deptIds = DeptScopeUtils.isSuperAdmin()
                    ? List.of() : DeptScopeUtils.getDescendantIdsCached(0L);
        }

        Long total = TenantUtils.executeIgnore(() -> planMapper.selectCostCount(
                tenantId, deptIds, reqVO.getCustomerId(),
                reqVO.getName(), reqVO.getPlanNo(), reqVO.getProjectName(), reqVO.getStatus(),
                startTime, endTime));
        if (total == null || total == 0) {
            return PageResult.empty();
        }

        int pageNo = reqVO.getPageNo() == null || reqVO.getPageNo() < 1 ? 1 : reqVO.getPageNo();
        int pageSize = reqVO.getPageSize() == null || reqVO.getPageSize() < 1 ? 10 : reqVO.getPageSize();
        int offset = (pageNo - 1) * pageSize;
        String sortBy = normalizeCostSortBy(reqVO.getSortBy());

        List<PlanCostRespVO> rows = TenantUtils.executeIgnore(() -> planMapper.selectCostRows(
                tenantId, deptIds, reqVO.getCustomerId(),
                reqVO.getName(), reqVO.getPlanNo(), reqVO.getProjectName(), reqVO.getStatus(),
                startTime, endTime, sortBy, pageSize, offset));
        if (rows == null || rows.isEmpty()) {
            return new PageResult<>(List.of(), total);
        }

        // 毛利与毛利率统一在这里算：SQL 里写除零要包 CASE，精度规则也只应该有一处
        for (PlanCostRespVO row : rows) {
            BigDecimal finalAmount = scale2(row.getFinalAmount());
            BigDecimal cost = scale2(row.getCostAmount());
            BigDecimal gross = finalAmount.subtract(cost);
            row.setTotalAmount(scale2(row.getTotalAmount()));
            row.setFinalAmount(finalAmount);
            row.setCostAmount(cost);
            row.setGrossProfit(gross);
            row.setGrossRate(costRate(gross, finalAmount, cost));
            row.setStaleCount(row.getStaleCount() == null ? 0 : row.getStaleCount());
        }
        fillCostCustomerName(rows);
        return new PageResult<>(rows, total);
    }

    /**
     * 按 id 批量查产品，且**包含公开库产品**
     *
     * 公开产品（scope = 2）属于平台租户，租户拦截器会把它们直接过滤掉：
     *   - 算价时 → 普通租户选了公开产品必然报「产品不存在」，预览/保存 100% 失败；
     *   - 成本核算 → 成本价全查不到，毛利全部虚高；
     *   - 详情/预览 → 明细里的产品名、型号、单位全变 null。
     * 所以统一关掉拦截器，可见性自己写成 (tenant_id = 当前租户 OR scope = 公开)。
     *
     * 代价：拦截器也不会再帮忙补 tenant_id，少写一个条件就是把所有租户的产品都查出来。
     */
    private Map<Long, ProductDO> loadVisibleProductMap(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        Long tenantId = TenantContextHolder.getTenantId();
        List<ProductDO> list = TenantUtils.executeIgnore(
                () -> productMapper.selectVisibleByIds(productIds, tenantId));
        return list.stream().collect(Collectors.toMap(ProductDO::getId, Function.identity(), (a, b) -> a));
    }

    /** 批量补客户名（一次 IN 查询，不做 N+1） */
    private void fillCostCustomerName(List<PlanCostRespVO> rows) {
        Set<Long> ids = rows.stream().map(PlanCostRespVO::getCustomerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return;
        }
        Map<Long, CustomerDO> map = customerMapper.selectByIds(ids).stream()
                .collect(Collectors.toMap(CustomerDO::getId, Function.identity(), (a, b) -> a));
        for (PlanCostRespVO row : rows) {
            CustomerDO c = map.get(row.getCustomerId());
            if (c != null) {
                row.setCustomerName(c.getName());
            }
        }
    }

    /** 排序字段白名单 —— 前端传什么都不能直接进 SQL */
    private static String normalizeCostSortBy(String sortBy) {
        if ("grossRate".equals(sortBy) || "grossProfit".equals(sortBy)) {
            return sortBy;
        }
        return null;
    }

    private static BigDecimal scale2(BigDecimal v) {
        return v == null ? ZERO.setScale(2, RoundingMode.HALF_UP) : v.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * 毛利率（%）
     *
     * 两种「算不出毛利率」的情况都返回 null，绝不返回 Infinity 或 100%：
     *   - 实收为 0：除数为 0
     *   - 成本为 0：说明成本价没维护，此时 100% 是假象，比不显示更有害
     */
    private static BigDecimal costRate(BigDecimal profit, BigDecimal base, BigDecimal cost) {
        if (base == null || base.compareTo(ZERO) == 0) {
            return null;
        }
        if (cost == null || cost.compareTo(ZERO) == 0) {
            return null;
        }
        return profit.divide(base, 6, RoundingMode.HALF_UP)
                .multiply(new BigDecimal("100"))
                .setScale(2, RoundingMode.HALF_UP);
    }

    // ==================== 核心：算价 ====================

    /**
     * 逐行算价并汇总
     *
     * 规则（按顺序）：
     *   1. 折扣率必须在 (0, 1]；配单配置关掉折扣时忽略入参、一律按原价
     *   2. 每行原价取产品市场价
     *   3. 赠送行：折后价与金额都为 0，但原价照样计入折前总额（让客户看到赠品价值）
     *   4. 非赠送行：产品允许打折时 折后价 = 原价 × 折扣率，否则不打折
     *   5. **折后单价 < 最低零售价 → 直接拒绝**，错误信息带产品名与差额依据
     *   6. 附加费（安装费 + 调试费）：算法由配单配置决定，见 lineSurcharge / orderSurcharge
     *   7. 毛利率低于配置的最低毛利率时只打 warn 标记，**不改金额**
     */
    private CalcResult calculate(PlanSaveReqVO reqVO) {
        // 配单配置：这个租户「方案里怎么算价格」的规则（没有配置行时返回等价于旧行为的默认值）
        PlanConfigDO planCfg = planConfigService.getEffectiveConfig();

        BigDecimal discount = reqVO.getDiscount() == null ? ONE : reqVO.getDiscount();
        if (Boolean.FALSE.equals(planCfg.getDiscountEnabled())) {
            // 折扣被关闭：一律按原价算。前端传的折扣率直接忽略，
            // 也不校验它的合法性 —— 关掉的开关不该反过来因为一个无效参数把保存卡住
            discount = ONE;
        } else if (discount.compareTo(new BigDecimal("0.01")) < 0 || discount.compareTo(ONE) > 0) {
            throw exception(PLAN_DISCOUNT_INVALID);
        }

        List<PlanSaveReqVO.Item> items = reqVO.getItems();
        if (items == null || items.isEmpty()) {
            throw exception(PLAN_ITEM_EMPTY);
        }

        // 一次批量查产品（含公开库产品，见 loadVisibleProductMap 的注释）
        Set<Long> productIds = items.stream()
                .map(PlanSaveReqVO.Item::getProductId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, ProductDO> productMap = loadVisibleProductMap(productIds);

        CalcResult result = new CalcResult();
        result.discount = discount;
        result.totalAmount = ZERO;
        result.finalAmount = ZERO;
        result.surchargeAmount = ZERO;
        result.minGrossRate = planCfg.getMinGrossRate();
        // 成本合计只服务于「毛利率预警」，不参与任何金额计算
        BigDecimal costTotal = ZERO;
        // 按 items 下标存算好的行，供落库使用
        result.lines = new ArrayList<>(items.size());

        for (PlanSaveReqVO.Item item : items) {
            ProductDO product = productMap.get(item.getProductId());
            if (product == null || !Integer.valueOf(0).equals(product.getStatus())) {
                throw exception(PLAN_PRODUCT_NOT_EXISTS,
                        item.getProductId() == null ? "空" : String.valueOf(item.getProductId()));
            }
            BigDecimal originPrice = product.getMarketPrice();
            if (originPrice == null) {
                throw exception(PLAN_PRICE_NOT_CALCULATED);
            }

            int qty = item.getQuantity() == null ? 1 : item.getQuantity(); // 0 与负数由 PlanItemAddReqVO 的 @Min 拦截
            boolean isGift = Boolean.TRUE.equals(item.getIsGift());
            // 成本累计：赠品也照算（金额 0 但成本照付），成本价为空/0 视为未维护、不计入
            if (product.getCostPrice() != null && product.getCostPrice().compareTo(ZERO) > 0) {
                costTotal = costTotal.add(product.getCostPrice().multiply(BigDecimal.valueOf(qty)));
            }

            BigDecimal finalPrice;
            BigDecimal amount;
            BigDecimal surcharge = ZERO;

            if (isGift) {
                finalPrice = ZERO;
                amount = ZERO;
            } else {
                boolean canDiscount = !Boolean.FALSE.equals(product.getAllowDiscount());
                finalPrice = canDiscount
                        ? originPrice.multiply(discount).setScale(2, RoundingMode.HALF_UP)
                        : originPrice;

                // 硬下限：击穿最低零售价的报价一律拒绝
                BigDecimal minRetail = product.getMinRetailPrice();
                if (minRetail != null && finalPrice.compareTo(minRetail) < 0) {
                    throw exception(PLAN_PRICE_BELOW_MIN_RETAIL,
                            product.getName(), finalPrice.toPlainString(), minRetail.toPlainString());
                }

                amount = finalPrice.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);

                // 附加费：算法由配单配置决定（见 lineSurcharge）。
                // 模式 2（按金额比例）/ 3（固定）是**整单口径**，这里加 0，循环外统一加一次
                FeeSplit lineSplit = lineSurcharge(product, qty, planCfg);
                surcharge = lineSplit.total();
                result.installFee = result.installFee.add(lineSplit.install);
                result.debugFee = result.debugFee.add(lineSplit.debug);
            }

            result.totalAmount = result.totalAmount.add(originPrice.multiply(BigDecimal.valueOf(qty)));
            result.finalAmount = result.finalAmount.add(amount).add(surcharge);
            result.surchargeAmount = result.surchargeAmount.add(surcharge);
            CalcLine line = new CalcLine();
            line.productId = product.getId();
            line.quantity = qty;
            line.originPrice = originPrice;
            line.finalPrice = finalPrice;
            line.amount = amount;
            line.isGift = isGift;
            line.remark = item.getRemark();
            line.roomIndex = item.getRoomIndex();
            result.lines.add(line);
        }

        // 整单口径的附加费（模式 2 按产品折后金额比例 / 模式 3 固定金额）：整单只加一次。
        // 基准用「产品折后合计」而不是折前总额 —— 按比例收安装费时，
        // 用折前价收等于「折扣越大安装费越高」，与直觉相反。
        BigDecimal productPay = result.finalAmount.subtract(result.surchargeAmount);
        FeeSplit orderSplit = orderSurcharge(planCfg, productPay);
        BigDecimal orderExtra = orderSplit.total();
        if (orderExtra.compareTo(ZERO) > 0) {
            result.finalAmount = result.finalAmount.add(orderExtra);
            result.surchargeAmount = result.surchargeAmount.add(orderExtra);
            // 分项也要累加，否则「按比例/固定」模式下预览里的安装费永远是 0
            result.installFee = result.installFee.add(orderSplit.install);
            result.debugFee = result.debugFee.add(orderSplit.debug);
        }

        result.totalAmount = result.totalAmount.setScale(2, RoundingMode.HALF_UP);
        result.finalAmount = result.finalAmount.setScale(2, RoundingMode.HALF_UP);
        result.surchargeAmount = result.surchargeAmount.setScale(2, RoundingMode.HALF_UP);
        result.installFee = result.installFee.setScale(2, RoundingMode.HALF_UP);
        result.debugFee = result.debugFee.setScale(2, RoundingMode.HALF_UP);
        // 毛利率预警：只打标记，绝不改金额（前端提示，不阻断保存）
        fillGrossWarn(result, planCfg, costTotal);
        return result;
    }

    // ==================== 私有方法 ====================

    private void validateBase(PlanSaveReqVO reqVO) {
        if (reqVO.getCustomerId() == null || customerMapper.selectById(reqVO.getCustomerId()) == null) {
            throw exception(PLAN_CUSTOMER_NOT_EXISTS);
        }
    }

    /**
     * 方案归属校验：写 / 删之前必调一次
     *
     * DeptScopeUtils 抛的是多个域共用的 IllegalArgumentException，
     * 这里翻译成方案域自己的错误码，前端才能拿到「无权操作其他门店的方案」
     * 而不是一句泛化的参数错误。只做翻译，不吞语义：越权就是失败。
     */
    private void assertPlanDept(Long dataDeptId) {
        try {
            DeptScopeUtils.assertSameDept(dataDeptId);
        } catch (IllegalArgumentException e) {
            throw exception(PLAN_NO_PERMISSION);
        }
    }

    /** 插入房间，返回按顺序的 id 列表（明细的 roomIndex 用它映射） */
    private List<Long> saveRooms(Long planId, List<PlanSaveReqVO.Room> rooms) {
        if (rooms == null || rooms.isEmpty()) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>(rooms.size());
        int sort = 1;
        for (PlanSaveReqVO.Room r : rooms) {
            PlanRoomDO room = new PlanRoomDO();
            room.setPlanId(planId);
            room.setName(r.getName() == null || r.getName().isBlank() ? "未命名区域" : r.getName().trim());
            room.setSort(r.getSort() != null ? r.getSort() : sort++);
            planRoomMapper.insert(room);
            ids.add(room.getId());
        }
        return ids;
    }

    /** 插入明细 */
    private void saveItems(Long planId, List<PlanSaveReqVO.Item> items, List<Long> roomIds, CalcResult calc) {
        if (calc.lines == null || calc.lines.isEmpty()) {
            return;
        }
        int sort = 1;
        for (CalcLine line : calc.lines) {
            PlanItemDO item = new PlanItemDO();
            item.setPlanId(planId);
            // roomIndex → 真实 roomId；-1 或越界表示未分配房间
            if (line.roomIndex != null && line.roomIndex >= 0 && line.roomIndex < roomIds.size()) {
                item.setRoomId(roomIds.get(line.roomIndex));
            }
            item.setProductId(line.productId);
            item.setQuantity(line.quantity);
            item.setOriginPrice(line.originPrice);
            item.setFinalPrice(line.finalPrice);
            item.setAmount(line.amount);
            item.setIsGift(line.isGift);
            item.setRemark(line.remark);
            item.setSort(sort++);
            planItemMapper.insert(item);
        }
    }

    /**
     * 方案编号：FA + yyyyMMdd + 5 位当日序号
     *
     * 序号取「当天最大号 + 1」，不是「plan_main 行数 + 1」：
     * 行数会被「删一个建一个」和软删影响，删过的号会被重新发一次，
     * 线上已经出现 FA2026102800007 撞了 12 次。
     *
     * 跨租户也要唯一（格式里没有租户维度），所以查最大号要关掉租户拦截器；
     * 否则每个租户各自从 00001 开始，跨租户照样撞。
     * 真正保证唯一的是 uk_plan_main_no，撞了由 createPlan 重试。
     */
    private String nextPlanNo() {
        String prefix = "FA" + LocalDate.now().format(NO_FMT);
        PlanDO last = TenantUtils.executeIgnore(() -> planMapper.selectLastByPlanNoPrefix(prefix));
        int seq = 1;
        if (last != null && last.getPlanNo() != null && last.getPlanNo().length() > prefix.length()) {
            try {
                seq = Integer.parseInt(last.getPlanNo().substring(prefix.length())) + 1;
            } catch (NumberFormatException e) {
                log.warn("[nextPlanNo][方案号后缀非数字，重置序号] planNo={}", last.getPlanNo());
            }
        }
        if (seq > PLAN_NO_MAX_SEQ) {
            // 当天 5 位序号用完了。与其生成 6 位破坏格式，不如让人知道量已经超出设计
            log.error("[nextPlanNo][当日方案号已用尽] prefix={}", prefix);
            throw exception(PLAN_NO_CONFLICT);
        }
        return prefix + String.format("%05d", seq);
    }

    /**
     * 方案的归属门店
     *
     * 归属必须落在创建人的部门上。旧代码写死 101，所有方案（不管谁建的）都堆在
     * 「示例总公司」下，别的门店按门店筛选时一个都查不到，数据权限等于没有。
     *
     * 取不到的兜底顺序：请求里的 deptId → 登录用户的部门 → 0（未分配）。
     * 落 0 而不是抛错：dept_id 是 NOT NULL，而演示租户的账号常常没配部门，
     * 在这里拦住会让「新建方案」直接不可用。0 不属于任何门店，不会污染真实门店的筛选，
     * 但会在日志里留痕，方便运维按人补部门后再回填。
     */
    private Long resolveDeptId(Long reqDeptId) {
        if (reqDeptId != null) {
            return reqDeptId;
        }
        Long deptId = SecurityFrameworkUtils.getLoginUserDeptId();
        if (deptId == null) {
            log.warn("[resolveDeptId][当前账号未分配部门，方案归属记为 0（未分配）] userId={}",
                    SecurityFrameworkUtils.getLoginUserId());
            return 0L;
        }
        return deptId;
    }

    // ==================== 配单配置：附加费与毛利预警 ====================

    /**
     * 成本可见性：show_cost_to_salesman = FALSE 时，非超管看不到成本与毛利
     *
     * 只作用在「单个方案的成本分析」这一个出口。列表页的成本分页**没有**做同样的遮蔽
     * （它的排序本身就是按毛利率排的，遮蔽后排序会变得没有意义），
     * 这是已知的不彻底之处，见交付说明里的「没有做的部分」。
     */
    private void applyCostVisibility(PlanCostRespVO vo) {
        if (planConfigService.isCostVisible()) {
            return;
        }
        vo.setCostAmount(null);
        vo.setGrossProfit(null);
        vo.setGrossRate(null);
        if (vo.getItems() != null) {
            for (PlanCostRespVO.ItemVO item : vo.getItems()) {
                item.setCostPrice(null);
                item.setCostAmount(null);
                item.setGrossProfit(null);
                item.setGrossRate(null);
            }
        }
        List<String> warnings = vo.getWarnings() == null ? new ArrayList<>() : new ArrayList<>(vo.getWarnings());
        warnings.add("当前配单配置关闭了「业务员可见成本」，成本与毛利已隐藏");
        vo.setWarnings(warnings);
    }

    /**
     * 单行附加费（安装费 + 调试费）
     *
     * 只有模式 1（按产品数）在行内加；模式 2 / 3 是整单口径，统一在 orderSurcharge 里加一次，
     * 否则「固定 500 元调试费」会按产品行数重复收 500。
     */
    private FeeSplit lineSurcharge(ProductDO product, int qty, PlanConfigDO cfg) {
        BigDecimal install = lineFee(cfg.getInstallFeeMode(), cfg.getInstallFeeValue(),
                product.getInstallFee(), product.getCountSurcharge(), qty);
        BigDecimal debug = lineFee(cfg.getDebugFeeMode(), cfg.getDebugFeeValue(),
                product.getDebugFee(), product.getCountSurcharge(), qty);
        return new FeeSplit(install, debug);
    }

    /**
     * 模式 1 的单行费用
     *
     * value &gt; 0  → 按台数收（value × 数量），产品档案里的费用不再使用
     * value = 0  → 沿用产品档案的安装费/调试费（默认配置就是这一档，保证改造前后金额一致）
     * 产品上 count_surcharge = FALSE 时，仅在"沿用产品档案"这一档生效 ——
     * 那一位代表「这个产品不计附加费」，是产品自身的属性；管理员显式配了每台金额就该覆盖它。
     */
    private BigDecimal lineFee(Integer mode, BigDecimal value, BigDecimal productFee,
                               Boolean countSurcharge, int qty) {
        int m = mode == null ? PlanConfigService.MODE_BY_PRODUCT : mode;
        if (m == PlanConfigService.MODE_BY_AMOUNT || m == PlanConfigService.MODE_FIXED) {
            return ZERO;
        }
        BigDecimal perUnit;
        if (value != null && value.compareTo(ZERO) > 0) {
            perUnit = value;
        } else {
            if (Boolean.FALSE.equals(countSurcharge)) {
                return ZERO;
            }
            perUnit = productFee == null ? ZERO : productFee;
        }
        return perUnit.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);
    }

    /** 整单口径附加费：安装 + 调试各判一次模式（两项可以配成不同的模式） */
    private FeeSplit orderSurcharge(PlanConfigDO cfg, BigDecimal productAmount) {
        BigDecimal install = orderFee(cfg.getInstallFeeMode(), cfg.getInstallFeeValue(), productAmount);
        BigDecimal debug = orderFee(cfg.getDebugFeeMode(), cfg.getDebugFeeValue(), productAmount);
        return new FeeSplit(install, debug);
    }

    /** 附加费分项：安装费与调试费拆开算，合计等于两者之和。 */
    private static class FeeSplit {
        final BigDecimal install;
        final BigDecimal debug;

        FeeSplit(BigDecimal install, BigDecimal debug) {
            this.install = install == null ? ZERO : install;
            this.debug = debug == null ? ZERO : debug;
        }

        BigDecimal total() {
            return install.add(debug);
        }
    }

    /**
     * 整单口径的单项费用
     *
     * 模式 2：产品折后合计 × value / 100（value 是百分数，5 表示 5%）
     * 模式 3：固定 value 元
     * 模式 1：0（已经在行内算过）
     * 除法的除数固定是 100，不存在除零；但 base 为 0 时按比例算出来就是 0，仍需显式跳过，
     * 免得写出 0 × NaN 这种需要靠 BigDecimal 兜底的表达式。
     */
    private BigDecimal orderFee(Integer mode, BigDecimal value, BigDecimal base) {
        int m = mode == null ? PlanConfigService.MODE_BY_PRODUCT : mode;
        if (value == null || value.compareTo(ZERO) <= 0) {
            return ZERO;
        }
        if (m == PlanConfigService.MODE_FIXED) {
            return value.setScale(2, RoundingMode.HALF_UP);
        }
        if (m == PlanConfigService.MODE_BY_AMOUNT) {
            if (base == null || base.compareTo(ZERO) <= 0) {
                return ZERO;
            }
            return base.multiply(value).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
        }
        return ZERO;
    }

    /**
     * 毛利率预警
     *
     * 只写 CalcResult 的 warn / warnMessage / grossRate，**不碰任何金额**。
     * 成本为 0（成本价未维护）时不算毛利率、也不预警 —— 那种情况下算出来的一定是 100%，
     * 用假数字去 warn 会让「低于最低毛利率」这个提示彻底失去可信度。
     */
    private void fillGrossWarn(CalcResult result, PlanConfigDO cfg, BigDecimal costTotal) {
        if (costTotal == null || costTotal.compareTo(ZERO) <= 0) {
            return;
        }
        if (result.finalAmount == null || result.finalAmount.compareTo(ZERO) <= 0) {
            return;
        }
        BigDecimal rate = result.finalAmount.subtract(costTotal)
                .divide(result.finalAmount, 6, RoundingMode.HALF_UP)
                .multiply(new BigDecimal("100"))
                .setScale(2, RoundingMode.HALF_UP);
        result.grossRate = rate;

        BigDecimal min = cfg.getMinGrossRate();
        if (min != null && rate.compareTo(min) < 0) {
            result.warn = Boolean.TRUE;
            result.warnMessage = "毛利率 " + rate.toPlainString() + "% 低于最低毛利率 "
                    + min.toPlainString() + "%，请复核折扣与选品（仅提示，不阻断保存）";
        }
    }

    // ==================== 内部结构 ====================

    /** 算价结果 */
    private static class CalcResult {
        BigDecimal discount;
        BigDecimal totalAmount;
        BigDecimal finalAmount;
        BigDecimal surchargeAmount;
        /** 附加费里的安装费分项（行内 + 整单口径之和） */
        BigDecimal installFee = ZERO;
        /** 附加费里的调试费分项（行内 + 整单口径之和） */
        BigDecimal debugFee = ZERO;
        List<CalcLine> lines;
        /** 毛利率（%）：成本未维护或实收为 0 时为 null */
        BigDecimal grossRate;
        /** 最低毛利率阈值（%），来自配单配置；仅用于前端提示 */
        BigDecimal minGrossRate;
        /** 毛利率低于阈值 —— 只提示，不阻断保存 */
        Boolean warn;
        String warnMessage;
    }

    /** 单行算价结果 */
    private static class CalcLine {
        Long productId;
        Integer quantity;
        BigDecimal originPrice;
        BigDecimal finalPrice;
        BigDecimal amount;
        Boolean isGift;
        String remark;
        Integer roomIndex;
    }
}
