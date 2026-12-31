/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerImportReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerImportRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanFloorplanRenderReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanFloorplanSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemAddReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanFloorplanVariantRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemPositionSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceControlReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceControlRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.DeviceVisualVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemControlReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemControlRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanOpeningSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanWallSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanRoomShapeSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanRoomRederiveRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSceneRespVO;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import tools.jackson.databind.JsonNode;
import java.util.Comparator;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.SceneTemplateMapper;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SceneTemplateDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanFloorplanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanFloorplanVariantDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanOpeningDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanWallDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PointIconDO;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PointIconMapper;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanRoomDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.CategoryDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.CategoryMapper;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanFloorplanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanFloorplanVariantMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanOpeningMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanWallMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanRoomMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.service.iot.DeviceService;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NO_PERMISSION;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_PRICE_NOT_CALCULATED;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.DESIGNER_JSON_EMPTY;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.DESIGNER_JSON_INVALID;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.DEVICE_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.OPENING_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.STYLE_NOT_SUPPORTED;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.STYLE_RENDER_FAILED;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.STYLE_SOURCE_UNREADABLE;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.VARIANT_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.OPENING_WALL_MISMATCH;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.WALL_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.WALL_ZERO_LENGTH;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.FLOORPLAN_HAS_ROOMS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.FLOORPLAN_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.ITEM_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.ITEM_NOT_IN_PLAN;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.ITEM_POSITION_INVALID;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.ITEM_PRICE_BELOW_MIN_RETAIL;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.ITEM_PRODUCT_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.ITEM_ROOM_REQUIRED;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.ROOM_HAS_ITEMS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.ROOM_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.ROOM_POLYGON_INVALID;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.ROOM_SHAPE_INVALID;

/**
 * 方案设计器 Service 实现
 *
 * 三条贯穿全类的规则：
 *   1. **每次写之前先校验方案归属**。updateById / deleteById 只按 id 干活，
 *      方案 id 是雪花号但不是秘密，拿到别家的 id 就能改别人图上的点位。
 *      上一轮刚修过方案跨店覆盖，设计器不能又开一个口子。
 *   2. **jsonb 只走实体字段写**。UpdateWrapper 的 set() 不过 TypeHandler，
 *      写 jsonb 列会直接报「column is of type jsonb but expression is of type character varying」。
 *      所以房间轮廓一律 updateById(实体)，另一组形状字段留着旧值 ——
 *      读的时候以 shape_type 为准，旧值不参与渲染。
 *   3. **单个点位拖着走就单个存**，不整页保存。整页保存一次失败，
 *      用户刚摆好的几十个点位全丢，这是设计器最不能接受的事故。
 */
@Service
@Slf4j
public class PlanDesignerServiceImpl implements PlanDesignerService {

    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    /** 点位类型默认值：8 其他 */
    private static final int POINT_TYPE_DEFAULT = 8;

    /** 房间轮廓类型：1 矩形 */
    private static final int SHAPE_RECT = 1;
    /** 房间轮廓类型：2 多边形 */
    private static final int SHAPE_POLYGON = 2;

    /** 字段名带业务前缀：同模块里 PlanService 已经占用了 planMapper/planRoomMapper 这些名字 */
    @Resource
    private PlanMapper planDesignerPlanMapper;

    /**
     * 用来重算方案总额
     *
     * 设计器加点位/删点位改的是明细，而报价页读的是 plan_main 的总额 ——
     * 不在这里同步，客户看到的报价就会少设备（设备清单页却是对的，两页打架）。
     */
    @Resource
    private PlanService planService;
    @Resource
    private PlanFloorplanMapper planDesignerFloorplanMapper;
    @Resource
    private PlanRoomMapper planDesignerRoomMapper;
    @Resource
    private PlanItemMapper planDesignerItemMapper;
    @Resource
    private DeviceService deviceService;
    @Resource
    private ProductMapper planDesignerProductMapper;

    @Resource
    private CategoryMapper categoryMapper;
    /** 点位图标库：给「前端没指定图标」的点位补产品默认图标 */
    @Resource
    private PointIconMapper pointIconMapper;
    @Resource
    private CustomerMapper planDesignerCustomerMapper;
    /**
     * 点位绑定的真实设备。字段名刻意见 planDesigner 前缀：
     * 之前踩过「字段名和模块名撞了」的坑（configMapper 与 config 模块冲突），
     * 这里保持与同组 mapper 一致的命名习惯。
     */
    @Resource
    private DeviceMapper planDesignerDeviceMapper;

    /** 场景模板库：动作按「房间名 + 设备域」写，能应用到任何方案（见 getPlanScenes） */
    @Resource
    private SceneTemplateMapper sceneTemplateMapper;
    @Resource
    private PlanWallMapper planDesignerWallMapper;
    @Resource
    private PlanOpeningMapper planDesignerOpeningMapper;
    @Resource
    private PlanFloorplanVariantMapper planDesignerVariantMapper;
    @Resource
    private FileService fileService;

    // ==================== 读：聚合 ====================

    @Override
    public PlanDesignerRespVO getDesignerData(Long planId) {
        return buildDesignerData(validatePlanAccess(planId));
    }

    /**
     * 公开数据：跳过门店校验，供客户分享页使用
     *
     * <p><b>为什么单开一个入口而不是给 getDesignerData 加个 boolean 参数</b>：
     * 加参数的话，以后任何一处误传 {@code true} 就绕过了权限，
     * 而这段代码是「谁能看我都行」的语义，必须长得就不一样，code review 时一眼能看见。
     *
     * <p><b>调用前提</b>：调用方必须先验过分享 token（见 {@code PlanShareServiceImpl}）。
     * 这里不再校验任何身份 —— 它就是为「没有登录态」准备的。
     */
    @Override
    public PlanDesignerRespVO getPublicDesignerData(Long planId) {
        PlanDO plan = planId == null ? null : planDesignerPlanMapper.selectById(planId);
        if (plan == null) {
            throw exception(PLAN_NOT_EXISTS);
        }
        return buildDesignerData(plan);
    }

    /**
     * 装配方案聚合数据
     *
     * 内部设计器与客户分享页共用这一份装配逻辑 ——
     * 各写一份的话，加字段时漏掉一边就会出现「设计器看得见、分享页看不见」，
     * 而且这种漂移不会报错，只能靠人发现。
     */
    private PlanDesignerRespVO buildDesignerData(PlanDO plan) {
        Long planId = plan.getId();

        PlanDesignerRespVO vo = new PlanDesignerRespVO();
        vo.setPlanId(plan.getId());
        vo.setPlanNo(plan.getPlanNo());
        vo.setPlanName(plan.getName());
        vo.setProjectName(plan.getProjectName());
        vo.setStatus(plan.getStatus());
        vo.setDiscount(plan.getDiscount());
        vo.setRevision(plan.getRevision() == null ? 0 : plan.getRevision());
        vo.setAnalysis(parseJsonMap(plan.getAnalysisJson()));
        if (plan.getCustomerId() != null) {
            CustomerDO customer = planDesignerCustomerMapper.selectById(plan.getCustomerId());
            if (customer != null) {
                vo.setCustomerName(customer.getName());
            }
        }

        List<PlanFloorplanDO> floorplans = planDesignerFloorplanMapper.selectListByPlanId(planId);
        List<PlanRoomDO> rooms = planDesignerRoomMapper.selectListByPlanId(planId);
        List<PlanItemDO> items = planDesignerItemMapper.selectListByPlanId(planId);

        // 点位绑定的设备一次性查出来，避免每个点位查一次（画布上一次几十个点位）
        Set<Long> boundDeviceIds = items.stream()
                .map(PlanItemDO::getDeviceId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, DeviceDO> deviceMap = new LinkedHashMap<>();
        if (!boundDeviceIds.isEmpty()) {
            for (DeviceDO device : planDesignerDeviceMapper.selectBatchIds(boundDeviceIds)) {
                deviceMap.put(device.getId(), device);
            }
        }

        // 户型图先建好索引，房间/点位挂靠时直接取，避免 O(n²) 的 list.contains
        Map<Long, PlanDesignerRespVO.FloorplanVO> floorplanMap = new LinkedHashMap<>();
        for (PlanFloorplanDO floorplan : floorplans) {
            PlanDesignerRespVO.FloorplanVO fpVO = toFloorplanVO(floorplan);
            floorplanMap.put(floorplan.getId(), fpVO);
            vo.getFloorplans().add(fpVO);
        }

        // 房间 → 记住「房间 id → 它的户型图 id」，点位靠它反查自己属于哪张图
        Map<Long, Long> roomFloorplanMap = new LinkedHashMap<>();
        for (PlanRoomDO room : rooms) {
            PlanDesignerRespVO.RoomVO roomVO = toRoomVO(room);
            roomFloorplanMap.put(room.getId(), room.getFloorplanId());
            PlanDesignerRespVO.FloorplanVO fpVO =
                    room.getFloorplanId() == null ? null : floorplanMap.get(room.getFloorplanId());
            if (fpVO != null) {
                fpVO.getRooms().add(roomVO);
            } else {
                vo.getUnplacedRooms().add(roomVO);
            }
        }

        Map<Long, ProductDO> productMap = loadVisibleProductMap(
                items.stream().map(PlanItemDO::getProductId).filter(Objects::nonNull).collect(Collectors.toSet()));
        // 类目上的设备域：一次查全再按 categoryId 取，不要每个点位查一次
        Map<Long, String> categoryDomainMap = loadCategoryDomainMap(productMap.values());
        for (PlanItemDO item : items) {
            ProductDO product = productMap.get(item.getProductId());
            String categoryDomain = product == null || product.getCategoryId() == null
                    ? null : categoryDomainMap.get(product.getCategoryId());
            PlanDesignerRespVO.ItemVO itemVO = toItemVO(
                    item, product, deviceMap.get(item.getDeviceId()), categoryDomain);
            Long floorplanId = item.getRoomId() == null ? null : roomFloorplanMap.get(item.getRoomId());
            PlanDesignerRespVO.FloorplanVO fpVO = floorplanId == null ? null : floorplanMap.get(floorplanId);
            if (fpVO != null) {
                fpVO.getItems().add(itemVO);
            } else {
                // 房间为空 / 房间没挂图：画布上没法定位，只能列在侧栏
                vo.getUnplacedItems().add(itemVO);
            }
        }

        // 墙体 + 开口：一次查全，开口的开合状态在这里算好给前端
        List<PlanWallDO> walls = planDesignerWallMapper.selectListByPlanId(planId);
        List<PlanOpeningDO> openings = planDesignerOpeningMapper.selectListByPlanId(planId);
        vo.setWalls(buildWallVOs(walls, openings));
        return vo;
    }

    /**
     * 组装墙段与开口，并把开口的开合状态算出来
     *
     * 开合规则只在这一处实现（光照与热力图共用）：
     *   绑了门磁 → 读设备状态（on = 开）
     *   设备不存在 / 离线 → 回落到手动值
     *   都没配 → 关（保守：不让光和信号误穿透）
     *
     * 一次批量查设备，不逐个查 —— 一张图几十个门，逐个查会变成 N+1。
     */
    private List<PlanDesignerRespVO.WallVO> buildWallVOs(List<PlanWallDO> walls,
                                                         List<PlanOpeningDO> openings) {
        if (walls.isEmpty()) {
            return new ArrayList<>();
        }
        Set<Long> doorDeviceIds = openings.stream()
                .map(PlanOpeningDO::getDeviceId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, DeviceDO> doorDevices = new LinkedHashMap<>();
        if (!doorDeviceIds.isEmpty()) {
            for (DeviceDO device : planDesignerDeviceMapper.selectBatchIds(doorDeviceIds)) {
                doorDevices.put(device.getId(), device);
            }
        }

        Map<Long, List<PlanDesignerRespVO.OpeningVO>> openingMap = new LinkedHashMap<>();
        for (PlanOpeningDO opening : openings) {
            PlanDesignerRespVO.OpeningVO ovo = new PlanDesignerRespVO.OpeningVO();
            ovo.setId(opening.getId());
            ovo.setWallId(opening.getWallId());
            ovo.setOpeningType(opening.getOpeningType());
            ovo.setOffsetRatio(opening.getOffsetRatio());
            ovo.setWidthPx(opening.getWidthPx());
            ovo.setMaterial(opening.getMaterial());
            ovo.setDeviceId(opening.getDeviceId());
            ovo.setManualState(opening.getManualState());

            boolean open;
            String stateText;
            DeviceDO device = opening.getDeviceId() == null ? null : doorDevices.get(opening.getDeviceId());
            if (device != null && !Boolean.FALSE.equals(device.getAvailable())
                    && device.getState() != null
                    && !"unavailable".equalsIgnoreCase(device.getState())) {
                open = "on".equalsIgnoreCase(device.getState()) || "open".equalsIgnoreCase(device.getState());
                stateText = open ? "开（门磁）" : "关（门磁）";
            } else if (opening.getDeviceId() != null) {
                // 绑了设备但读不到：用最后的手动值，并在文案里说明，别让人以为门磁还在工作
                open = Integer.valueOf(1).equals(opening.getManualState());
                stateText = (open ? "开" : "关") + "（门磁离线）";
            } else {
                open = Integer.valueOf(1).equals(opening.getManualState());
                stateText = open ? "开（手动）" : "关（手动）";
            }
            ovo.setOpen(open);
            ovo.setStateText(stateText);
            openingMap.computeIfAbsent(opening.getWallId(), k -> new ArrayList<>()).add(ovo);
        }

        List<PlanDesignerRespVO.WallVO> result = new ArrayList<>(walls.size());
        for (PlanWallDO wall : walls) {
            PlanDesignerRespVO.WallVO wvo = new PlanDesignerRespVO.WallVO();
            wvo.setId(wall.getId());
            wvo.setFloorplanId(wall.getFloorplanId());
            wvo.setX1(wall.getX1());
            wvo.setY1(wall.getY1());
            wvo.setX2(wall.getX2());
            wvo.setY2(wall.getY2());
            wvo.setWallType(wall.getWallType());
            wvo.setMaterial(wall.getMaterial());
            wvo.setThicknessPx(wall.getThicknessPx());
            wvo.setRealThicknessM(wall.getRealThicknessM());
            wvo.setColor(wall.getColor());
            wvo.setOpacity(wall.getOpacity());
            wvo.setHeightM(wall.getHeightM());
            wvo.setOpenings(openingMap.getOrDefault(wall.getId(), new ArrayList<>()));
            result.add(wvo);
        }
        return result;
    }

    // ==================== 户型图 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveFloorplan(PlanFloorplanSaveReqVO reqVO) {
        if (reqVO.getId() == null) {
            PlanDO plan = validatePlanAccess(reqVO.getPlanId());
            String name = reqVO.getName().trim();
            // ★ 复用「无图楼层」：方案创建时会自动建一个没有底图的楼层（用来先放点位），
            // 用户再点「添加户型图」如果新建，就变成两个楼层 ——
            // 一个有设备没图、一个有图没设备（浏览器实测复现，楼层切换器显示两个 1F）。
            // 所以不传 id 时，先找同方案下 imageUrl 为空的楼层，把底图填进去，不新建。
            for (PlanFloorplanDO empty : planDesignerFloorplanMapper.selectListByPlanId(plan.getId())) {
                if (empty.getImageUrl() == null || empty.getImageUrl().isBlank()) {
                    PlanFloorplanDO patch = new PlanFloorplanDO();
                    patch.setId(empty.getId());
                    patch.setName(name);
                    patch.setImageUrl(reqVO.getImageUrl());
                    patch.setImageWidth(reqVO.getImageWidth());
                    patch.setImageHeight(reqVO.getImageHeight());
                    patch.setScaleRatio(reqVO.getScaleRatio());
                    patch.setCeilingHeight(reqVO.getCeilingHeight());
                    patch.setCropX(reqVO.getCropX());
                    patch.setCropY(reqVO.getCropY());
                    patch.setCropW(reqVO.getCropW());
                    patch.setCropH(reqVO.getCropH());
                    patch.setRenderImageLight(reqVO.getRenderImageLight());
                    patch.setRenderImageDark(reqVO.getRenderImageDark());
                    // updateById 跳过 null，只写传了的字段；房间/点位挂在原 id 上，不受影响
                    planDesignerFloorplanMapper.updateById(patch);
                    bumpPlanRevision(plan.getId());
                    return empty.getId();
                }
            }
            // ★ 幂等：同方案下「同名 + 同一张底图」视为重复提交。
            // 前端 submitFloorplan 是 emit 后立即关弹窗 + resetForm，用户看不到结果，
            // 以为失败会再点一次 —— 实测就建出两个都叫「1F」的楼层。
            // 这里直接返回已有的 id，不再建第二个。
            for (PlanFloorplanDO old : planDesignerFloorplanMapper.selectListByPlanId(plan.getId())) {
                if (java.util.Objects.equals(old.getName(), name)
                        && java.util.Objects.equals(old.getImageUrl(), reqVO.getImageUrl())) {
                    return old.getId();
                }
            }
            PlanFloorplanDO floorplan = new PlanFloorplanDO();
            floorplan.setPlanId(plan.getId());
            floorplan.setName(name);
            floorplan.setImageUrl(reqVO.getImageUrl());
            floorplan.setImageWidth(reqVO.getImageWidth());
            floorplan.setImageHeight(reqVO.getImageHeight());
            floorplan.setRenderImageLight(reqVO.getRenderImageLight());
            floorplan.setRenderImageDark(reqVO.getRenderImageDark());
            floorplan.setScaleRatio(reqVO.getScaleRatio());
            floorplan.setCeilingHeight(reqVO.getCeilingHeight());
            floorplan.setCropX(reqVO.getCropX());
            floorplan.setCropY(reqVO.getCropY());
            floorplan.setCropW(reqVO.getCropW());
            floorplan.setCropH(reqVO.getCropH());
            // ★ 楼层序号：不传就接现有最大值 +1。
            // 原来固定写 1 —— 连传两次就出现两个都叫「1F」的楼层，楼层切换器里分不清。
            Integer floorIndex = reqVO.getFloorIndex();
            if (floorIndex == null) {
                floorIndex = planDesignerFloorplanMapper.selectListByPlanId(plan.getId()).stream()
                        .map(PlanFloorplanDO::getFloorIndex)
                        .filter(java.util.Objects::nonNull)
                        .max(Integer::compareTo)
                        .orElse(0) + 1;
            }
            floorplan.setFloorIndex(floorIndex);
            floorplan.setSort(reqVO.getSort() == null ? 0 : reqVO.getSort());
            planDesignerFloorplanMapper.insert(floorplan);
            bumpPlanRevision(plan.getId());
            return floorplan.getId();
        }

        PlanFloorplanDO exists = planDesignerFloorplanMapper.selectById(reqVO.getId());
        if (exists == null) {
            throw exception(FLOORPLAN_NOT_EXISTS);
        }
        validatePlanAccess(exists.getPlanId());

        PlanFloorplanDO update = new PlanFloorplanDO();
        update.setId(exists.getId());
        // planId 不 set：户型图不允许在方案之间搬家（搬了图上的房间会全部错位）
        update.setName(reqVO.getName() == null ? null : reqVO.getName().trim());
        update.setImageUrl(reqVO.getImageUrl());
        update.setImageWidth(reqVO.getImageWidth());
        update.setImageHeight(reqVO.getImageHeight());
        update.setRenderImageLight(reqVO.getRenderImageLight());
        update.setRenderImageDark(reqVO.getRenderImageDark());
        update.setScaleRatio(reqVO.getScaleRatio());
        update.setCeilingHeight(reqVO.getCeilingHeight());
        update.setCropX(reqVO.getCropX());
        update.setCropY(reqVO.getCropY());
        update.setCropW(reqVO.getCropW());
        update.setCropH(reqVO.getCropH());
        update.setFloorIndex(reqVO.getFloorIndex());
        update.setSort(reqVO.getSort());
        // updateById 默认跳过 null，即「不传的字段不改」，与前端只改名字的场景一致
        planDesignerFloorplanMapper.updateById(update);
        bumpPlanRevision(exists.getPlanId());
        return exists.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteFloorplan(Long id) {
        PlanFloorplanDO exists = id == null ? null : planDesignerFloorplanMapper.selectById(id);
        if (exists == null) {
            throw exception(FLOORPLAN_NOT_EXISTS);
        }
        validatePlanAccess(exists.getPlanId());

        // 有房间就拒绝：房间的 floorplan_id 会指向一张不存在的图，轮廓全部消失且不可恢复。
        // 报出房间数，用户才知道要先处理几个。
        Long roomCount = planDesignerRoomMapper.selectCountByFloorplanId(id);
        if (roomCount != null && roomCount > 0) {
            throw exception(FLOORPLAN_HAS_ROOMS, String.valueOf(roomCount));
        }
        planDesignerFloorplanMapper.deleteById(id);
        bumpPlanRevision(exists.getPlanId());
    }

    // ==================== 房间轮廓 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveRoomShape(PlanRoomShapeSaveReqVO reqVO) {
        validateShape(reqVO);
        String polygonJson = reqVO.getShapeType() == SHAPE_POLYGON
                ? toPolygonJson(reqVO.getPolygon()) : null;

        if (reqVO.getId() == null) {
            PlanDO plan = validatePlanAccess(reqVO.getPlanId());
            if (reqVO.getFloorplanId() != null) {
                assertFloorplanInPlan(reqVO.getFloorplanId(), plan.getId());
            }
            PlanRoomDO room = new PlanRoomDO();
            room.setPlanId(plan.getId());
            room.setFloorplanId(reqVO.getFloorplanId());
            room.setName(reqVO.getName() == null || reqVO.getName().isBlank()
                    ? "未命名区域" : reqVO.getName().trim());
            room.setSort(reqVO.getSort() == null
                    ? planDesignerRoomMapper.selectListByPlanId(plan.getId()).size() + 1 : reqVO.getSort());
            room.setShapeType(reqVO.getShapeType());
            room.setRectX(reqVO.getRectX());
            room.setRectY(reqVO.getRectY());
            room.setRectW(reqVO.getRectW());
            room.setRectH(reqVO.getRectH());
            room.setPolygon(polygonJson);
            room.setAreaSqm(scale2(reqVO.getAreaSqm()));
            planDesignerRoomMapper.insert(room);
            bumpPlanRevision(plan.getId());
            return room.getId();
        }

        PlanRoomDO exists = planDesignerRoomMapper.selectById(reqVO.getId());
        if (exists == null) {
            throw exception(ROOM_NOT_EXISTS);
        }
        validatePlanAccess(exists.getPlanId());
        if (reqVO.getFloorplanId() != null) {
            assertFloorplanInPlan(reqVO.getFloorplanId(), exists.getPlanId());
        }

        PlanRoomDO update = new PlanRoomDO();
        update.setId(exists.getId());
        update.setName(reqVO.getName() == null || reqVO.getName().isBlank() ? null : reqVO.getName().trim());
        update.setFloorplanId(reqVO.getFloorplanId());
        update.setShapeType(reqVO.getShapeType());
        // 切形状时另一组字段会被旧值残留（见类注释第 2 条：不能写 null，否则写不了 jsonb）。
        // 残留值不参与渲染：前端只按 shape_type 取对应的那组字段。
        if (reqVO.getShapeType() == SHAPE_RECT) {
            update.setRectX(reqVO.getRectX());
            update.setRectY(reqVO.getRectY());
            update.setRectW(reqVO.getRectW());
            update.setRectH(reqVO.getRectH());
        } else {
            update.setPolygon(polygonJson == null ? "[]" : polygonJson);
        }
        update.setAreaSqm(scale2(reqVO.getAreaSqm()));
        update.setSort(reqVO.getSort());
        planDesignerRoomMapper.updateById(update);
        bumpPlanRevision(exists.getPlanId());
        return exists.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteRoom(Long id) {
        PlanRoomDO exists = id == null ? null : planDesignerRoomMapper.selectById(id);
        if (exists == null) {
            throw exception(ROOM_NOT_EXISTS);
        }
        validatePlanAccess(exists.getPlanId());

        // 点位是明细行，跟着房间删掉等于静默改报价；必须让用户先明确处理
        Long itemCount = planDesignerItemMapper.selectCountByRoomId(id);
        if (itemCount != null && itemCount > 0) {
            throw exception(ROOM_HAS_ITEMS, exists.getName(), String.valueOf(itemCount));
        }
        planDesignerRoomMapper.deleteById(id);
        bumpPlanRevision(exists.getPlanId());
    }

    // ==================== 点位 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveItemPosition(PlanItemPositionSaveReqVO reqVO) {
        validatePosition(reqVO.getX(), reqVO.getY());
        PlanItemDO exists = planDesignerItemMapper.selectById(reqVO.getItemId());
        if (exists == null) {
            throw exception(ITEM_NOT_EXISTS, reqVO.getItemId());
        }
        validatePlanAccess(exists.getPlanId());
        updatePosition(reqVO.getItemId(), reqVO.getX(), reqVO.getY(), reqVO.getRotation(), reqVO.getIconKey());
        bumpPlanRevision(exists.getPlanId());
    }



    // ==================== 户型图风格变体 ====================

    /**
     * 生成风格变体
     *
     * <b>永远从 original 取源，不从"当前正在用的图"取</b>：
     * 否则蓝图→手绘→暖色连点三次，每次都在上一次的结果上再压一次滤镜，
     * 图会越来越糊、颜色越叠越脏。original 在第一次生成时登记，之后一直指原图。
     *
     * @param style "all" 表示一次生成全部内置风格
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<PlanFloorplanVariantRespVO> generateVariants(Long floorplanId, String style) {
        PlanFloorplanDO floorplan = planDesignerFloorplanMapper.selectById(floorplanId);
        if (floorplan == null) {
            throw exception(FLOORPLAN_NOT_EXISTS);
        }
        validatePlanAccess(floorplan.getPlanId());

        PlanFloorplanVariantDO original = planDesignerVariantMapper.selectByStyle(floorplanId, "original");
        if (original == null) {
            original = new PlanFloorplanVariantDO();
            original.setPlanId(floorplan.getPlanId());
            original.setFloorplanId(floorplanId);
            original.setStyle("original");
            original.setName("原图");
            original.setImageUrl(floorplan.getImageUrl());
            original.setImageWidth(floorplan.getImageWidth());
            original.setImageHeight(floorplan.getImageHeight());
            original.setSource("builtin");
            planDesignerVariantMapper.insert(original);
        }

        byte[] source;
        try {
            source = cn.hutool.http.HttpUtil.downloadBytes(original.getImageUrl());
        } catch (Exception e) {
            log.warn("[generateVariants][原图下载失败 {}]", original.getImageUrl(), e);
            throw exception(STYLE_SOURCE_UNREADABLE);
        }

        List<String> styles = "all".equalsIgnoreCase(style)
                ? new ArrayList<>(FloorplanStyleRenderer.BUILTIN_STYLES.keySet())
                : List.of(style);
        for (String one : styles) {
            String label = FloorplanStyleRenderer.BUILTIN_STYLES.get(one);
            if (label == null) {
                throw exception(STYLE_NOT_SUPPORTED, one);
            }
            byte[] rendered = FloorplanStyleRenderer.render(source, one);
            if (rendered == null) {
                throw exception(STYLE_RENDER_FAILED, label);
            }
            String url = fileService.createFile(rendered, "floorplan-" + one + ".png",
                    "floorplan-style", "image/png");

            PlanFloorplanVariantDO exists = planDesignerVariantMapper.selectByStyle(floorplanId, one);
            if (exists != null) {
                // 同风格重生成：覆盖 URL，不新增行（唯一索引也不允许两条同风格）
                PlanFloorplanVariantDO update = new PlanFloorplanVariantDO();
                update.setId(exists.getId());
                update.setImageUrl(url);
                update.setImageWidth(floorplan.getImageWidth());
                update.setImageHeight(floorplan.getImageHeight());
                planDesignerVariantMapper.updateById(update);
            } else {
                PlanFloorplanVariantDO variant = new PlanFloorplanVariantDO();
                variant.setPlanId(floorplan.getPlanId());
                variant.setFloorplanId(floorplanId);
                variant.setStyle(one);
                variant.setName(label);
                variant.setImageUrl(url);
                variant.setImageWidth(floorplan.getImageWidth());
                variant.setImageHeight(floorplan.getImageHeight());
                variant.setSource("builtin");
                planDesignerVariantMapper.insert(variant);
            }
        }
        return listVariants(floorplanId);
    }

    @Override
    public List<PlanFloorplanVariantRespVO> listVariants(Long floorplanId) {
        PlanFloorplanDO floorplan = planDesignerFloorplanMapper.selectById(floorplanId);
        if (floorplan == null) {
            throw exception(FLOORPLAN_NOT_EXISTS);
        }
        validatePlanAccess(floorplan.getPlanId());
        List<PlanFloorplanVariantDO> rows = planDesignerVariantMapper.selectListByFloorplanId(floorplanId);
        List<PlanFloorplanVariantRespVO> result = new ArrayList<>(rows.size());
        for (PlanFloorplanVariantDO row : rows) {
            PlanFloorplanVariantRespVO vo = new PlanFloorplanVariantRespVO();
            vo.setId(row.getId());
            vo.setFloorplanId(row.getFloorplanId());
            vo.setStyle(row.getStyle());
            vo.setName(row.getName());
            vo.setImageUrl(row.getImageUrl());
            vo.setImageWidth(row.getImageWidth());
            vo.setImageHeight(row.getImageHeight());
            vo.setSource(row.getSource());
            vo.setActive(row.getImageUrl() != null && row.getImageUrl().equals(floorplan.getImageUrl()));
            result.add(vo);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void applyVariant(Long floorplanId, Long variantId) {
        PlanFloorplanDO floorplan = planDesignerFloorplanMapper.selectById(floorplanId);
        if (floorplan == null) {
            throw exception(FLOORPLAN_NOT_EXISTS);
        }
        validatePlanAccess(floorplan.getPlanId());
        PlanFloorplanVariantDO variant = planDesignerVariantMapper.selectById(variantId);
        if (variant == null || !variant.getFloorplanId().equals(floorplanId)) {
            throw exception(VARIANT_NOT_EXISTS);
        }
        // 只换底图 URL，不动房间/点位坐标 —— 变体与原图同尺寸，坐标天然对齐
        PlanFloorplanDO update = new PlanFloorplanDO();
        update.setId(floorplanId);
        update.setImageUrl(variant.getImageUrl());
        planDesignerFloorplanMapper.updateById(update);
        bumpPlanRevision(floorplan.getPlanId());
    }

    // ==================== 墙体 / 门窗 / 比例尺 ====================

    @Override
    public PlanItemControlRespVO controlItem(PlanItemControlReqVO reqVO) {
        PlanItemDO item = planDesignerItemMapper.selectById(reqVO.getItemId());
        if (item == null) {
            throw exception(ITEM_NOT_EXISTS, reqVO.getItemId());
        }
        validatePlanAccess(item.getPlanId());
        return doControl(item, reqVO, false, false);
    }

    /**
     * 分享页的设备控制（免登录）
     *
     * <p><b>为什么单独一个入口</b>：{@link #controlItem} 里有 {@code validatePlanAccess}，
     * 校验的是「当前登录用户能不能碰这个方案」。客户打开分享链接时根本没有登录态，
     * 走那条路必然抛权限异常。
     *
     * <p>这里的授权换成**分享 token**：调用方（Controller）已经校验过
     * token 有效、未撤销、未过期、且这条分享允许操作设备。到这一步只剩
     * 「这个点位是不是这个方案里的」—— 必须校验，否则拿别人的 itemId 就能控制任意设备。
     *
     * @param planId 分享记录绑定的方案
     */
    public PlanItemControlRespVO controlItemForShare(Long planId, PlanItemControlReqVO reqVO, boolean demoOnly) {
        PlanItemDO item = planDesignerItemMapper.selectById(reqVO.getItemId());
        if (item == null) {
            throw exception(ITEM_NOT_EXISTS, reqVO.getItemId());
        }
        // token 是「允许看这一份」，不是「允许看这个租户」—— 点位必须属于这份方案
        if (!java.util.Objects.equals(item.getPlanId(), planId)) {
            throw exception(ITEM_NOT_EXISTS, reqVO.getItemId());
        }
        // 演示模式（mode=1）只让画面动，不下发真机
        return doControl(item, reqVO, true, demoOnly);
    }

    /**
     * 真正的下发逻辑（两条入口共用）
     *
     * @param forceLocal true 时跳过真实设备，只写本地状态。
     *                   **演示模式（mode=1）用这个** —— 客户在分享页点开关，
     *                   画面上灯真的亮/灭，但**不能碰业主家的真机**（误触是实际损失）。
     *
     * <p>抽出来是为了让「登录态」和「分享 token」两种授权方式走同一套下发，
     * 不至于两边行为不一致 —— 一边能调色温、另一边调不了，客户一用就发现。
     */
    private PlanItemControlRespVO doControl(PlanItemDO item, PlanItemControlReqVO reqVO,
                                            boolean skipGrant, boolean forceLocal) {
        PlanItemControlRespVO resp = new PlanItemControlRespVO();
        // ---------- 绑了实体：走真实下发 ----------
        if (item.getDeviceId() != null && !forceLocal) {
            DeviceControlReqVO haReq = new DeviceControlReqVO();
            haReq.setDeviceId(item.getDeviceId());
            haReq.setService(reqVO.getService());
            haReq.setData(reqVO.getData());
            DeviceControlRespVO haResp = deviceService.controlDevice(haReq, skipGrant);
            if (Boolean.FALSE.equals(haResp.getSuccess())) {
                // 把 HA 侧的真实原因带回去（令牌失效 / 设备离线 / 服务不支持），
                // 换成「系统异常」用户就没法自救了
                resp.setSuccess(false);
                resp.setMessage(haResp.getMessage());
                resp.setVisual(DeviceVisualResolver.resolve(
                        planDesignerDeviceMapper.selectById(item.getDeviceId())));
                return resp;
            }
            DeviceDO device = planDesignerDeviceMapper.selectById(item.getDeviceId());
            resp.setSuccess(true);
            resp.setVisual(DeviceVisualResolver.resolve(device));
            return resp;
        }

        // ---------- 没绑实体：写本地状态（虚拟设备） ----------
        // HA 是可选能力。没有 HA 的客户点开关，这里必须也把状态改掉 ——
        // 否则界面上的交互全是假的，演示时一眼就露。
        Map<String, Object> state = new LinkedHashMap<>();
        if (item.getLocalState() != null && !item.getLocalState().isBlank()) {
            try {
                Map<String, Object> parsed = JsonUtils.parseObject(item.getLocalState(), Map.class);
                if (parsed != null) {
                    state = new LinkedHashMap<>(parsed);
                }
            } catch (Exception e) {
                log.warn("[controlItem] local_state 解析失败，按空状态重建: {}", item.getLocalState());
            }
        }
        applyLocalService(state, reqVO.getService(), reqVO.getData());

        // updateById 会跳过 null，这里 localState 一定有值（至少是 {}），所以能写进去
        PlanItemDO update = new PlanItemDO();
        update.setId(item.getId());
        update.setLocalState(JsonUtils.toJsonString(state));
        planDesignerItemMapper.updateById(update);

        ProductDO product = item.getProductId() == null ? null
                : planDesignerProductMapper.selectById(item.getProductId());
        resp.setSuccess(true);
        resp.setVisual(DeviceVisualResolver.resolveLocal(item.getPointType(), update.getLocalState(),
                product == null ? null : product.getName()));
        return resp;
    }

    /**
     * 把一次控制动作折算成本地状态
     *
     * service 名与 HA 对齐，前端同一套调用走到这里也能用。
     * 未知 service 直接忽略而不报错：前端将来加了新控件，老后端不该把它炸掉。
     */
    private void applyLocalService(Map<String, Object> state, String service, Map<String, Object> data) {
        Map<String, Object> d = data == null ? Map.of() : data;
        switch (service) {
            case "turn_on" -> {
                state.put("on", true);
                if (d.get("brightness_pct") != null) {
                    state.put("brightness_pct", clampInt(d.get("brightness_pct"), 1, 100, 90));
                }
                if (d.get("color_temp_kelvin") != null) {
                    state.put("color_temp_k", clampInt(d.get("color_temp_kelvin"), 2000, 6500, 4000));
                }
                // 窗帘没有「开」的概念，turn_on 当全开处理，避免前端统一调用时状态对不上
                if (state.containsKey("position_pct") || state.get("position_pct") != null) {
                    state.put("position_pct", 100);
                }
            }
            case "turn_off" -> {
                state.put("on", false);
                if (state.get("position_pct") != null) {
                    state.put("position_pct", 0);
                }
            }
            case "set_cover_position" -> {
                int pos = clampInt(d.get("position"), 0, 100, 0);
                state.put("position_pct", pos);
                state.put("on", pos > 0);
            }
            case "set_temperature" -> {
                state.put("target_temp", clampTemp(d.get("temperature")));
                state.put("on", true);
            }
            case "set_hvac_mode" -> {
                Object mode = d.get("hvac_mode");
                if (mode != null) {
                    String m = String.valueOf(mode).toLowerCase();
                    state.put("hvac_mode", m);
                    state.put("on", !"off".equals(m));
                }
            }
            case "set_fan_mode" -> {
                Object fan = d.get("fan_mode");
                if (fan != null) {
                    state.put("fan_mode", String.valueOf(fan));
                }
            }
            default -> log.debug("[applyLocalService] 本地状态未处理的 service: {}", service);
        }
    }

    private static int clampInt(Object v, int min, int max, int def) {
        try {
            int n = (int) Math.round(Double.parseDouble(String.valueOf(v)));
            return Math.max(min, Math.min(max, n));
        } catch (Exception e) {
            return def;
        }
    }

    private static BigDecimal clampTemp(Object v) {
        try {
            BigDecimal t = new BigDecimal(String.valueOf(v));
            if (t.compareTo(new BigDecimal("10")) < 0) {
                return new BigDecimal("10");
            }
            if (t.compareTo(new BigDecimal("35")) > 0) {
                return new BigDecimal("35");
            }
            return t;
        } catch (Exception e) {
            return new BigDecimal("26");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveWall(PlanWallSaveReqVO reqVO) {
        validatePlanAccess(reqVO.getPlanId());
        // 两点重合的「零长度墙」没法做法线、也没法算遮挡，直接拒掉
        if (reqVO.getX1().compareTo(reqVO.getX2()) == 0 && reqVO.getY1().compareTo(reqVO.getY2()) == 0) {
            throw exception(WALL_ZERO_LENGTH);
        }

        if (reqVO.getId() == null) {
            PlanWallDO wall = new PlanWallDO();
            wall.setPlanId(reqVO.getPlanId());
            wall.setFloorplanId(reqVO.getFloorplanId());
            wall.setX1(reqVO.getX1());
            wall.setY1(reqVO.getY1());
            wall.setX2(reqVO.getX2());
            wall.setY2(reqVO.getY2());
            wall.setWallType(reqVO.getWallType() == null ? 1 : reqVO.getWallType());
            wall.setMaterial(reqVO.getMaterial() == null ? "drywall" : reqVO.getMaterial());
            wall.setThicknessPx(reqVO.getThicknessPx() == null ? 6 : reqVO.getThicknessPx());
            wall.setRealThicknessM(reqVO.getRealThicknessM());
            // 颜色/透明度/墙高都有库级默认值；前端没传就留空，回读时前端按材质建议色兜底
            wall.setColor(reqVO.getColor() == null ? "" : reqVO.getColor());
            wall.setOpacity(reqVO.getOpacity() == null ? BigDecimal.ONE : reqVO.getOpacity());
            wall.setHeightM(reqVO.getHeightM() == null ? new BigDecimal("1.30") : reqVO.getHeightM());
            wall.setSort(reqVO.getSort() == null ? 0 : reqVO.getSort());
            planDesignerWallMapper.insert(wall);
            bumpPlanRevision(reqVO.getPlanId());
            return wall.getId();
        }

        PlanWallDO exists = planDesignerWallMapper.selectById(reqVO.getId());
        if (exists == null) {
            throw exception(WALL_NOT_EXISTS);
        }
        validatePlanAccess(exists.getPlanId());
        // 为什么不用 updateById：它跳过 null 字段，于是「把真实厚度清空」「把自定义颜色
        // 清回材质色」这两个动作永远写不进库（0.0.3 解绑门磁踩过同一个坑）。
        // 用 UpdateWrapper 显式 set，每个列只出现一次，不会触发 PG 的
        // 「multiple assignments to same column」（0.0.5 踩过）。
        planDesignerWallMapper.update(null, new LambdaUpdateWrapper<PlanWallDO>()
                .eq(PlanWallDO::getId, reqVO.getId())
                .set(PlanWallDO::getFloorplanId, reqVO.getFloorplanId())
                .set(PlanWallDO::getX1, reqVO.getX1())
                .set(PlanWallDO::getY1, reqVO.getY1())
                .set(PlanWallDO::getX2, reqVO.getX2())
                .set(PlanWallDO::getY2, reqVO.getY2())
                // 这几列 NOT NULL：前端没传就保持原值，不能写 null（会把行写坏）
                .set(reqVO.getWallType() != null, PlanWallDO::getWallType, reqVO.getWallType())
                .set(reqVO.getMaterial() != null, PlanWallDO::getMaterial, reqVO.getMaterial())
                .set(reqVO.getThicknessPx() != null, PlanWallDO::getThicknessPx, reqVO.getThicknessPx())
                .set(reqVO.getOpacity() != null, PlanWallDO::getOpacity, reqVO.getOpacity())
                .set(reqVO.getHeightM() != null, PlanWallDO::getHeightM, reqVO.getHeightM())
                .set(reqVO.getSort() != null, PlanWallDO::getSort, reqVO.getSort())
                // 这两列允许为空：null 就是「用户清空了」，必须真写进去
                .set(PlanWallDO::getRealThicknessM, reqVO.getRealThicknessM())
                .set(PlanWallDO::getColor, reqVO.getColor() == null ? "" : reqVO.getColor()));
        bumpPlanRevision(exists.getPlanId());
        return reqVO.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteWall(Long id) {
        PlanWallDO exists = planDesignerWallMapper.selectById(id);
        if (exists == null) {
            throw exception(WALL_NOT_EXISTS);
        }
        validatePlanAccess(exists.getPlanId());
        // 先删开口再删墙：反过来的话中间会有一瞬「开口指向不存在的墙」
        planDesignerOpeningMapper.deleteByWallId(id);
        planDesignerWallMapper.deleteById(id);
        bumpPlanRevision(exists.getPlanId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveOpening(PlanOpeningSaveReqVO reqVO) {
        validatePlanAccess(reqVO.getPlanId());
        PlanWallDO wall = planDesignerWallMapper.selectById(reqVO.getWallId());
        if (wall == null) {
            throw exception(WALL_NOT_EXISTS);
        }
        if (!wall.getPlanId().equals(reqVO.getPlanId())) {
            throw exception(OPENING_WALL_MISMATCH);
        }

        int type = reqVO.getOpeningType() == null ? 1 : reqVO.getOpeningType();
        if (reqVO.getId() == null) {
            PlanOpeningDO opening = new PlanOpeningDO();
            opening.setPlanId(reqVO.getPlanId());
            opening.setWallId(reqVO.getWallId());
            opening.setOpeningType(type);
            opening.setOffsetRatio(reqVO.getOffsetRatio() == null
                    ? new BigDecimal("0.5") : reqVO.getOffsetRatio());
            opening.setWidthPx(reqVO.getWidthPx() == null ? 60 : reqVO.getWidthPx());
            opening.setMaterial(defaultOpeningMaterial(reqVO.getMaterial(), type));
            opening.setDeviceId(reqVO.getDeviceId());
            opening.setManualState(reqVO.getManualState() == null ? 0 : reqVO.getManualState());
            opening.setHeightM(reqVO.getHeightM());
            opening.setSort(reqVO.getSort() == null ? 0 : reqVO.getSort());
            planDesignerOpeningMapper.insert(opening);
            bumpPlanRevision(reqVO.getPlanId());
            return opening.getId();
        }

        PlanOpeningDO exists = planDesignerOpeningMapper.selectById(reqVO.getId());
        if (exists == null) {
            throw exception(OPENING_NOT_EXISTS);
        }
        validatePlanAccess(exists.getPlanId());
        // 必须用 UpdateWrapper 而不是 updateById：解绑门磁要把 device_id 显式写成 NULL，
        // 而 updateById 跳过 null 字段 —— 实测「点了解绑」后 device_id 仍在，
        // 文案还显示「关（门磁离线）」，门永远跟着那个离线设备走。
        LambdaUpdateWrapper<PlanOpeningDO> wrapper = new LambdaUpdateWrapper<PlanOpeningDO>()
                .eq(PlanOpeningDO::getId, reqVO.getId())
                .set(PlanOpeningDO::getWallId, reqVO.getWallId())
                .set(PlanOpeningDO::getDeviceId, reqVO.getDeviceId())
                .set(PlanOpeningDO::getHeightM, reqVO.getHeightM());
        // 下面这些字段「不传就不改」：只解绑门磁时不该把材质/宽度一起冲掉
        if (reqVO.getOpeningType() != null) {
            wrapper.set(PlanOpeningDO::getOpeningType, reqVO.getOpeningType());
        }
        if (reqVO.getOffsetRatio() != null) {
            wrapper.set(PlanOpeningDO::getOffsetRatio, reqVO.getOffsetRatio());
        }
        if (reqVO.getWidthPx() != null) {
            wrapper.set(PlanOpeningDO::getWidthPx, reqVO.getWidthPx());
        }
        if (reqVO.getMaterial() != null) {
            wrapper.set(PlanOpeningDO::getMaterial, reqVO.getMaterial());
        }
        if (reqVO.getManualState() != null) {
            wrapper.set(PlanOpeningDO::getManualState, reqVO.getManualState());
        }
        if (reqVO.getSort() != null) {
            wrapper.set(PlanOpeningDO::getSort, reqVO.getSort());
        }
        planDesignerOpeningMapper.update(null, wrapper);
        bumpPlanRevision(exists.getPlanId());
        return reqVO.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteOpening(Long id) {
        PlanOpeningDO exists = planDesignerOpeningMapper.selectById(id);
        if (exists == null) {
            throw exception(OPENING_NOT_EXISTS);
        }
        validatePlanAccess(exists.getPlanId());
        planDesignerOpeningMapper.deleteById(id);
        bumpPlanRevision(exists.getPlanId());
    }

    /** 门窗材质默认值：门默认木门、窗默认普通玻璃，洞没有材质 */
    private static String defaultOpeningMaterial(String material, int type) {
        if (material != null) {
            return material;
        }
        return switch (type) {
            case 1 -> "wood_door";
            case 2 -> "glass";
            default -> null;
        };
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveItemStyle(Long itemId, String iconKey, Integer pointSize) {
        PlanItemDO exists = planDesignerItemMapper.selectById(itemId);
        if (exists == null) {
            throw exception(ITEM_NOT_EXISTS, itemId);
        }
        validatePlanAccess(exists.getPlanId());

        // 两个字段都是「传了才改」：改尺寸不该顺手把图标清掉，反之亦然。
        // 用 UpdateWrapper 而不是 updateById —— 清空图标要显式写 NULL，
        // updateById 会跳过 null 字段，出现「点了清空没生效」。
        LambdaUpdateWrapper<PlanItemDO> wrapper = new LambdaUpdateWrapper<PlanItemDO>()
                .eq(PlanItemDO::getId, itemId);
        boolean touched = false;
        if (iconKey != null) {
            wrapper.set(PlanItemDO::getIconKey, iconKey.isEmpty() ? null : iconKey);
            touched = true;
        }
        if (pointSize != null) {
            wrapper.set(PlanItemDO::getPointSize, pointSize);
            touched = true;
        }
        if (touched) {
            planDesignerItemMapper.update(null, wrapper);
            bumpPlanRevision(exists.getPlanId());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void bindItemDevice(Long itemId, Long deviceId) {
        PlanItemDO exists = planDesignerItemMapper.selectById(itemId);
        if (exists == null) {
            throw exception(ITEM_NOT_EXISTS, itemId);
        }
        validatePlanAccess(exists.getPlanId());

        if (deviceId != null) {
            // 设备必须真实存在且在本租户内（租户由拦截器自动过滤）。
            // 注意：这里刻意不做「设备必须属于该方案的项目」的强校验 ——
            // 方案可能在项目建立前就画好了图，过早锁死会让正常流程走不通。
            // 跨项目误绑的风险由「绑定后画布上状态对不上」暴露，比拦住流程更实用。
            DeviceDO device = planDesignerDeviceMapper.selectById(deviceId);
            if (device == null) {
                throw exception(DEVICE_NOT_EXISTS);
            }
        }

        // 用 UpdateWrapper 而不是 updateById：解绑需要把 device_id 显式写成 NULL，
        // 而 updateById 会跳过 null 字段，用它会「点了解绑但没生效」。
        planDesignerItemMapper.update(null, new LambdaUpdateWrapper<PlanItemDO>()
                .eq(PlanItemDO::getId, itemId)
                .set(PlanItemDO::getDeviceId, deviceId));
        bumpPlanRevision(exists.getPlanId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchSavePositions(List<PlanItemPositionSaveReqVO> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        items.forEach(it -> validatePosition(it.getX(), it.getY()));

        Set<Long> itemIds = items.stream().map(PlanItemPositionSaveReqVO::getItemId).collect(Collectors.toSet());
        List<PlanItemDO> existsList = planDesignerItemMapper.selectBatchIds(itemIds);
        if (existsList.size() != itemIds.size()) {
            Set<Long> found = existsList.stream().map(PlanItemDO::getId).collect(Collectors.toSet());
            String missing = itemIds.stream().filter(id -> !found.contains(id))
                    .map(String::valueOf).collect(Collectors.joining(","));
            throw exception(ITEM_NOT_EXISTS, missing);
        }
        // 整批必须属于同一个方案：混着两个方案保存，等于一次请求里跨了两次归属校验
        Set<Long> planIds = existsList.stream().map(PlanItemDO::getPlanId).collect(Collectors.toSet());
        if (planIds.size() != 1) {
            throw exception(ITEM_NOT_IN_PLAN, "跨多个方案");
        }
        validatePlanAccess(planIds.iterator().next());

        for (PlanItemPositionSaveReqVO it : items) {
            updatePosition(it.getItemId(), it.getX(), it.getY(), it.getRotation(), it.getIconKey());
        }
        bumpPlanRevision(planIds.iterator().next());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long addPoint(PlanItemAddReqVO reqVO) {
        PlanDO plan = validatePlanAccess(reqVO.getPlanId());
        validatePosition(reqVO.getX(), reqVO.getY());
        if (reqVO.getRoomId() == null) {
            throw exception(ITEM_ROOM_REQUIRED);
        }
        // Set.of(null) 会直接 NPE，这里先挡一道，保证错误信息是业务语义而不是空指针
        if (reqVO.getProductId() == null) {
            throw exception(ITEM_PRODUCT_NOT_EXISTS, "空");
        }
        PlanRoomDO room = planDesignerRoomMapper.selectById(reqVO.getRoomId());
        if (room == null || !Objects.equals(room.getPlanId(), plan.getId())) {
            throw exception(ROOM_NOT_EXISTS);
        }

        ProductDO product = loadVisibleProductMap(Set.of(reqVO.getProductId())).get(reqVO.getProductId());
        if (product == null || !Integer.valueOf(0).equals(product.getStatus())) {
            throw exception(ITEM_PRODUCT_NOT_EXISTS, String.valueOf(reqVO.getProductId()));
        }
        BigDecimal originPrice = product.getMarketPrice();
        if (originPrice == null) {
            throw exception(PLAN_PRICE_NOT_CALCULATED);
        }
        int quantity = reqVO.getQuantity() == null || reqVO.getQuantity() < 1 ? 1 : reqVO.getQuantity();

        // 与 PlanService.calculate 同一套规则：可打折的产品按方案折扣算，不可打折的按原价；
        // 击穿最低零售价直接拒绝（报价击穿就是亏钱，不能"先放上去再说"）。
        BigDecimal discount = plan.getDiscount() == null ? ONE : plan.getDiscount();
        boolean canDiscount = !Boolean.FALSE.equals(product.getAllowDiscount());
        BigDecimal finalPrice = canDiscount
                ? originPrice.multiply(discount).setScale(2, RoundingMode.HALF_UP)
                : originPrice;
        BigDecimal minRetail = product.getMinRetailPrice();
        if (minRetail != null && finalPrice.compareTo(minRetail) < 0) {
            throw exception(ITEM_PRICE_BELOW_MIN_RETAIL,
                    product.getName(), finalPrice.toPlainString(), minRetail.toPlainString());
        }
        BigDecimal amount = finalPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);

        PlanItemDO item = new PlanItemDO();
        item.setPlanId(plan.getId());
        item.setRoomId(room.getId());
        item.setProductId(product.getId());
        item.setQuantity(quantity);
        item.setOriginPrice(originPrice);
        item.setFinalPrice(finalPrice);
        item.setAmount(amount);
        item.setIsGift(false);
        item.setSort(planDesignerItemMapper.selectListByPlanId(plan.getId()).size() + 1);
        item.setPosX(scale2(reqVO.getX()));
        item.setPosY(scale2(reqVO.getY()));
        item.setPointType(reqVO.getPointType() == null ? POINT_TYPE_DEFAULT : reqVO.getPointType());
        item.setRotation(normalizeRotation(reqVO.getRotation()));
        // 前端没指定图标时用产品配好的默认图标（prd_product.point_icon_id）
        item.setIconKey(resolveIconKey(reqVO.getIconKey(), product));
        planDesignerItemMapper.insert(item);
        // 加完点位必须回写方案总额，否则报价页还是老数字（客户会以为少装一台设备）
        planService.recalculateAmount(item.getPlanId());
        bumpPlanRevision(plan.getId());
        return item.getId();
    }

    /**
     * 点位图标：前端指定优先，否则回退到产品的默认点位图标
     *
     * 为什么要有这个回退：产品表 prd_product.point_icon_id 已按品类配好
     * （0.1.70 按图标库 keywords 回填，覆盖 99.7%），但设计器原来完全不读它 ——
     * 前端不传 iconKey 就落 null，画布只能按 point_type 画同一个通用图标，
     * 结果「筒灯、射灯、灯带」全长一样，做不出真实项目的观感。
     *
     * 注意：prd_point_icon 里存的是 icon_key（如 mdi:ceiling-light），不是 id，
     * 这里做一次转换；图标被停用/删除时安全回退到 null（按类型画）。
     */
    private String resolveIconKey(String given, ProductDO product) {
        if (given != null && !given.isBlank()) {
            return given;
        }
        if (product == null || product.getPointIconId() == null) {
            return null;
        }
        PointIconDO icon = pointIconMapper.selectById(product.getPointIconId());
        if (icon == null || Boolean.FALSE.equals(icon.getEnabled())) {
            return null;
        }
        return icon.getIconKey();
    }

    /**
     * 方案可播放的场景（模板库 × 当前方案 现场解析）
     *
     * <b>为什么现场解析而不是读 iot_scene</b>：
     * {@code iot_scene} 存的是「已实例化到某个方案、动作直接绑 entityId」的场景，只服务它所属的方案 ——
     * 库里那 10 条全是「·三居」的，两居一条都没有。而模板库 {@code iot_scene_template}
     * 的动作是按**房间名 + 设备域**写的，天然可以应用到任何方案。
     *
     * <b>匹配规则</b>（缺一不可）：
     * <ol>
     *   <li>{@code domain} 必须相同 —— light 的动作绝不去关窗帘，这是最容易出的错；</li>
     *   <li>{@code room = "*"} 表示本域全部点位，否则房间名要精确相等；</li>
     *   <li>点位必须绑了真实设备 —— 没绑的点位没有 entityId，发不出动作。</li>
     * </ol>
     *
     * <b>不过滤「同一盏灯被多条动作命中」</b>：温馨场景第一步是全关、后面才逐个开，
     * 这盏灯就是会灭一下再亮 —— 那正是「入夜」的动线。按 delayMs 排好序交给前端播即可。
     */
    public List<PlanSceneRespVO> getPlanScenes(Long planId) {
        return getPlanScenes(getDesignerData(planId));
    }

    /**
     * 纯解析：拿一份已经加载好的方案数据算可播场景
     *
     * <p><b>为什么需要这个重载</b>：分享页用的是 {@code getPublicDesignerData}（免登录版本），
     * 而带 planId 的入口会走 {@code validatePlanAccess} 校验当前登录用户 ——
     * 客户打开分享链接时根本没有登录态，直接调会抛错。
     * 这里只做「模板 × 点位」的匹配，不碰权限，分享页和演示页共用同一套解析。
     */
    public List<PlanSceneRespVO> getPlanScenes(PlanDesignerRespVO plan) {
        if (plan == null || plan.getFloorplans() == null || plan.getFloorplans().isEmpty()) {
            return List.of();
        }

        // 房间名：roomId → name（房间是挂在某张户型图下的，跨图也要能按名字对上）
        Map<Long, String> roomName = new HashMap<>();
        // 可动的点位：绑了设备的才算
        List<PlanDesignerRespVO.ItemVO> movable = new ArrayList<>();
        for (PlanDesignerRespVO.FloorplanVO fp : plan.getFloorplans()) {
            if (fp.getRooms() != null) {
                for (PlanDesignerRespVO.RoomVO r : fp.getRooms()) {
                    if (r.getId() != null) {
                        roomName.put(r.getId(), r.getName() == null ? "" : r.getName().trim());
                    }
                }
            }
            if (fp.getItems() != null) {
                for (PlanDesignerRespVO.ItemVO it : fp.getItems()) {
                    if (it.getDeviceId() != null && StringUtils.hasText(it.getDeviceDomain())) {
                        movable.add(it);
                    }
                }
            }
        }
        if (movable.isEmpty()) {
            return List.of();
        }

        /*
         * 模板库是「平台预置（tenant_id = 0）+ 本租户自定义」两层。
         *
         * 不能直接查：租户拦截器会自动加上 tenant_id = 当前租户，把预置的 10 个全局模板
         * 全部过滤掉 —— 实测只返回了本租户新建的 2 个，看起来像「场景丢了」。
         * 所以关掉拦截器，自己写 (tenant_id = 0 OR tenant_id = 当前)。
         */
        Long tenantId = TenantContextHolder.getTenantId();
        List<SceneTemplateDO> templates = TenantUtils.executeIgnore(() ->
                sceneTemplateMapper.selectList(new LambdaQueryWrapperX<SceneTemplateDO>()
                        .eq(SceneTemplateDO::getEnabled, true)
                        .and(w -> w.eq(SceneTemplateDO::getTenantId, 0L).or().eq(SceneTemplateDO::getTenantId, tenantId))
                        .orderByAsc(SceneTemplateDO::getSort)));
        List<PlanSceneRespVO> result = new ArrayList<>();
        for (SceneTemplateDO tpl : templates) {
            List<PlanSceneRespVO.Action> actions = matchTemplateActions(tpl.getActionsJson(), movable, roomName);
            if (actions.isEmpty()) {
                continue;
            }
            actions.sort(Comparator.comparingInt(a -> a.getDelayMs() == null ? 0 : a.getDelayMs()));
            PlanSceneRespVO vo = new PlanSceneRespVO();
            vo.setId(tpl.getId());
            vo.setCode(tpl.getCode());
            vo.setName(tpl.getName());
            vo.setCategory(tpl.getCategory());
            vo.setIconKey(tpl.getIconKey());
            vo.setDescription(tpl.getDescription());
            vo.setMatchedActions(actions.size());
            vo.setTotalActions(countTemplateActions(tpl.getActionsJson()));
            vo.setActions(actions);
            result.add(vo);
        }
        return result;
    }

    /**
     * 房间类别词 → 常见具体叫法
     *
     * <p><b>为什么需要</b>：模板是平台级预置的，只能写通用名（「卧室」）；
     * 而方案里每个设计师的叫法都不同（主卧 / 次卧 / 主卧室 / 儿童房）。
     * 只做字符串相等，会让「晨起」「起夜」这类只针对卧室的场景在多数方案上**静默失效** ——
     * 接口返回里干脆没有这个场景，看起来像功能没做。
     *
     * <p>键是模板里会用的类别词，值是该项目可能出现的具体房间名。
     * 新客户用了表外的叫法时，把它补进来即可（这是业务常识，不适合自动推断）。
     */
    private static final Map<String, java.util.Set<String>> ROOM_ALIASES = Map.of(
            "卧室", java.util.Set.of("主卧", "次卧", "客卧", "卧室", "主卧室", "次卧室",
                    "儿童房", "长辈房", "老人房", "书房卧室"),
            "客厅", java.util.Set.of("客厅", "起居室", "客餐厅", "大厅", "会客厅"),
            "餐厅", java.util.Set.of("餐厅", "餐厨", "客餐厅"),
            "厨房", java.util.Set.of("厨房", "餐厨", "中厨", "西厨"),
            "卫生间", java.util.Set.of("卫生间", "主卫", "次卫", "客卫", "浴室", "洗手间"),
            "玄关", java.util.Set.of("玄关", "入户", "门厅", "门廊", "前室"),
            "阳台", java.util.Set.of("阳台", "露台", "生活阳台"),
            "走廊", java.util.Set.of("走廊", "过道", "廊道"));

    /**
     * 同一房间里再按「灯具类型」细分
     *
     * <p><b>为什么必须有这一级</b>：只按「房间 + 域」匹配，客厅的 3 个 light 点位
     * （2 个筒灯 + 1 个灯带）会一起被点亮 —— 于是「观影模式」变成「客厅全开」，
     * 「睡眠模式」也是全亮，八个场景看起来都一样，客户一眼就知道不对。
     *
     * <p>灯带和筒灯是**两种产品**（本项目的调光基础搭配就是双色调光灯 + 灯带），
     * 场景必须能分别控制：观影 = 筒灯灭 + 灯带压到低亮暖光。
     *
     * <p>匹配优先看图标（后端按产品类目配好的，比产品名稳定），其次看产品名。
     * 模板里不写 target 表示「该房间该域的全部点位」，向后兼容。
     */
    private static boolean targetMatches(String target, String iconKey, String productName) {
        if (!StringUtils.hasText(target)) {
            return true;
        }
        String t = target.trim();
        String icon = iconKey == null ? "" : iconKey.toLowerCase();
        String name = productName == null ? "" : productName;
        return switch (t) {
            case "灯带" -> icon.contains("led-strip") || name.contains("灯带");
            case "筒灯" -> icon.contains("ceiling-light") || name.contains("筒灯");
            // 产品名常写「筒射灯」，归到射灯这一档
            case "射灯" -> icon.contains("track-light") || name.contains("射灯");
            case "吊灯" -> icon.contains("chandelier") || name.contains("吊灯");
            case "台灯" -> icon.contains("lamp") || name.contains("台灯");
            case "地脚灯" -> icon.contains("floor") || name.contains("地脚灯");
            case "窗帘" -> icon.contains("curtain") || name.contains("窗帘");
            default -> name.contains(t) || icon.contains(t);
        };
    }

    /** 模板房间名 ↔ 方案房间名是否同一间 */
    private static boolean roomMatches(String templateRoom, String actualRoom) {
        if (!StringUtils.hasText(templateRoom) || !StringUtils.hasText(actualRoom)) {
            return false;
        }
        String t = templateRoom.trim();
        String a = actualRoom.trim();
        if (t.equals(a)) {
            return true;
        }
        java.util.Set<String> aliases = ROOM_ALIASES.get(t);
        if (aliases != null && aliases.contains(a)) {
            return true;
        }
        // 兜底：「主卧」vs「主卧室」这类只差一个字的情况，互相包含即可
        return a.contains(t) || t.contains(a);
    }

    /** 把模板里的 {room, domain, service, delayMs, data} 落到本方案的点位上 */
    private List<PlanSceneRespVO.Action> matchTemplateActions(
            String actionsJson,
            List<PlanDesignerRespVO.ItemVO> items,
            Map<Long, String> roomName) {
        List<PlanSceneRespVO.Action> out = new ArrayList<>();
        if (!StringUtils.hasText(actionsJson)) {
            return out;
        }
        JsonNode root;
        try {
            root = JsonUtils.parseTree(actionsJson);
        } catch (Exception e) {
            log.warn("[matchTemplateActions][模板动作解析失败，跳过：{}]", e.getMessage());
            return out;
        }
        JsonNode actions = root == null ? null : root.get("actions");
        if (actions == null || !actions.isArray()) {
            return out;
        }
        for (JsonNode node : actions) {
            String domain = textOf(node, "domain");
            String service = textOf(node, "service");
            String room = textOf(node, "room");
            // 可选：同一房间内再按灯具类型细分（灯带 / 筒灯 / 射灯 …）
            String target = textOf(node, "target");
            if (domain == null || service == null) {
                continue;
            }
            boolean allRooms = room == null || "*".equals(room);
            int delayMs = node.get("delayMs") == null || node.get("delayMs").isNull()
                    ? 0 : node.get("delayMs").asInt(0);
            Map<String, Object> data = new LinkedHashMap<>();
            JsonNode dataNode = node.get("data");
            if (dataNode != null && dataNode.isObject()) {
                @SuppressWarnings("unchecked")
                Map<String, Object> parsed = JsonUtils.parseObject(dataNode.toString(), Map.class);
                if (parsed != null) {
                    data = parsed;
                }
            }
            for (PlanDesignerRespVO.ItemVO it : items) {
                // 域必须相同：灯的动作不能落到窗帘上
                if (!domain.equalsIgnoreCase(it.getDeviceDomain())) {
                    continue;
                }
                if (!allRooms && !roomMatches(room, roomName.get(it.getRoomId()))) {
                    continue;
                }
                if (!targetMatches(target, it.getIconKey(), it.getProductName())) {
                    continue;
                }
                PlanSceneRespVO.Action a = new PlanSceneRespVO.Action();
                a.setItemId(it.getId());
                a.setEntityId(deviceEntityId(it.getDeviceId()));
                a.setDomain(domain);
                a.setService(service);
                a.setDelayMs(delayMs);
                a.setData(data);
                out.add(a);
            }
        }
        return out;
    }

    /** 设备 → HA 实体；查不到返回 null（前端按「播不了」处理，不画动作） */
    private String deviceEntityId(Long deviceId) {
        if (deviceId == null) {
            return null;
        }
        DeviceDO device = planDesignerDeviceMapper.selectById(deviceId);
        return device == null ? null : device.getEntityId();
    }

    /** 模板声明的动作总数：和 matchedActions 不相等，说明这个方案缺某些房间的设备 */
    private int countTemplateActions(String actionsJson) {
        if (!StringUtils.hasText(actionsJson)) {
            return 0;
        }
        try {
            JsonNode actions = JsonUtils.parseTree(actionsJson).get("actions");
            return actions == null || !actions.isArray() ? 0 : actions.size();
        } catch (Exception e) {
            return 0;
        }
    }

    private static String textOf(JsonNode node, String field) {
        JsonNode v = node == null ? null : node.get(field);
        return v == null || v.isNull() ? null : v.asText();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveRenderImages(PlanFloorplanRenderReqVO reqVO) {
        PlanFloorplanDO exists = reqVO.getId() == null ? null : planDesignerFloorplanMapper.selectById(reqVO.getId());
        if (exists == null) {
            throw exception(FLOORPLAN_NOT_EXISTS);
        }
        validatePlanAccess(exists.getPlanId());
        /*
         * 用 UpdateWrapper 而不是 updateById：updateById 跳过 null 字段，
         * 「清空效果图」就做不到（用户传错了图只能删户型图重建）。
         * 空串也归一成 null —— 前端 UploadImg 清空后给的是空串。
         *
         * 注意这是**整体替换**：两列都按请求体写。只传一个会把另一个清掉，
         * 因为 JSON 里「字段缺失」和「显式 null」在服务端是同一个值，分不出来。
         * 语义写在 PlanFloorplanRenderReqVO 的类注释里，前端两个都传。
         */
        planDesignerFloorplanMapper.update(null, new LambdaUpdateWrapper<PlanFloorplanDO>()
                .eq(PlanFloorplanDO::getId, exists.getId())
                .set(PlanFloorplanDO::getRenderImageLight, blankToNull(reqVO.getRenderImageLight()))
                .set(PlanFloorplanDO::getRenderImageDark, blankToNull(reqVO.getRenderImageDark())));
        bumpPlanRevision(exists.getPlanId());
    }

    /** 空串归一成 null：前端 UploadImg 清空后传的是空串，不归一会存下空串 */
    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteItem(Long id) {
        PlanItemDO exists = id == null ? null : planDesignerItemMapper.selectById(id);
        if (exists == null) {
            throw exception(ITEM_NOT_EXISTS, id);
        }
        validatePlanAccess(exists.getPlanId());
        // 物理删除，与 PlanService.deletePlan 里删明细的口径一致（明细表没有 deleted 列）
        planDesignerItemMapper.deleteById(id);
        // 删完同样要重算总额：删掉一台设备，报价必须跟着降
        planService.recalculateAmount(exists.getPlanId());
        bumpPlanRevision(exists.getPlanId());
    }

    // ==================== 外部设计器 JSON 导入 ====================

    /** 设计器 JSON 默认比例尺：1 米 = 119 像素（house-plan-designer 的默认导出比例） */
    private static final BigDecimal DEFAULT_SCALE_RATIO = new BigDecimal("119");

    /** 新建户型图时四周留的边距（px）：没有底图，留白只为不贴边 */
    private static final int IMPORT_IMAGE_MARGIN = 40;

    /**
     * 点位类型 → 产品库检索关键词（按顺序试）
     *
     * <p>prd_product 没有 point_type 列，产品与点位的对应关系只存在于
     * 「类目 + 名称」里（类目的 device_domain 也不是按 point_type 分的），
     * 所以只能按名称关键词找第一条。找不到就跳过该点位 —— 见 matchProductByPointType。
     */
    private static final Map<Integer, String[]> POINT_TYPE_PRODUCT_KEYWORDS = Map.of(
            1, new String[]{"灯"},
            2, new String[]{"开关"},
            3, new String[]{"插座"},
            4, new String[]{"传感器", "感应器"},
            5, new String[]{"窗帘"},
            6, new String[]{"空调"},
            7, new String[]{"面板"});

    /**
     * 导入 house-plan-designer 导出的 v2 JSON
     *
     * <p>坐标口径：JSON 是毫米、原点任意；库里是原图像素、原点在左上角。
     * 换算以「全部墙端点的包围盒左上角」为新原点，这样导入后整层楼贴着画布左上角，
     * 不会因为外部设计器的绝对坐标上万而跑到图外面去。
     *
     * <p>只新增房间与点位，不动方案金额以外的任何东西；金额由 recalculateAmount 统一重算，
     * 不在这里一拍脑袋自己加，否则和报价页的算法会悄悄分叉。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public PlanDesignerImportRespVO importDesignerJson(PlanDesignerImportReqVO reqVO) {
        PlanDO plan = validatePlanAccess(reqVO.getPlanId());

        // ---------- 1. 解析 ----------
        JsonNode root;
        try {
            root = JsonUtils.parseTree(reqVO.getFileJson());
        } catch (Exception e) {
            throw exception(DESIGNER_JSON_INVALID, e.getMessage() == null ? "格式不正确" : e.getMessage());
        }
        if (root == null || !root.isObject()) {
            throw exception(DESIGNER_JSON_INVALID, "内容为空或不是 JSON 对象");
        }

        // ---------- 2. 节点表 + 墙段（墙只有端点 id，坐标在 nodes 里） ----------
        Map<String, double[]> nodes = parseNodes(root);
        List<double[]> walls = parseWalls(root, nodes);

        // ---------- 3. 包围盒（mm） ----------
        List<JsonNode> roomNodes = arrayOf(root, "rooms");
        List<JsonNode> elecNodes = arrayOf(root, "elec");
        List<double[]> extent = new ArrayList<>();
        for (double[] wall : walls) {
            extent.add(new double[]{wall[0], wall[1]});
            extent.add(new double[]{wall[2], wall[3]});
        }
        if (extent.isEmpty()) {
            // 没有墙就没有"墙线夹矩形"的依据，但房间标签点/点位仍可导入
            for (JsonNode room : roomNodes) {
                addCoordinate(extent, room);
            }
            for (JsonNode elec : elecNodes) {
                addCoordinate(extent, elec);
            }
        }
        if (extent.isEmpty()) {
            throw exception(DESIGNER_JSON_EMPTY);
        }
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (double[] p : extent) {
            minX = Math.min(minX, p[0]);
            minY = Math.min(minY, p[1]);
            maxX = Math.max(maxX, p[0]);
            maxY = Math.max(maxY, p[1]);
        }

        BigDecimal scaleRatio = reqVO.getScaleRatio();
        if (scaleRatio == null || scaleRatio.compareTo(ZERO) <= 0) {
            scaleRatio = DEFAULT_SCALE_RATIO;
        }
        double scale = scaleRatio.doubleValue();
        int imageWidth = (int) Math.ceil((maxX - minX) / 1000.0 * scale) + IMPORT_IMAGE_MARGIN;
        int imageHeight = (int) Math.ceil((maxY - minY) / 1000.0 * scale) + IMPORT_IMAGE_MARGIN;

        // ---------- 4. 落户型图 ----------
        Long floorplanId = resolveImportFloorplan(plan, reqVO, root, imageWidth, imageHeight,
                scaleRatio, resolveCeilingHeight(root, reqVO.getCeilingHeight()));

        PlanDesignerImportRespVO resp = new PlanDesignerImportRespVO();
        resp.setFloorplanId(floorplanId);

        // ---------- 4.5 家具：原样存档，不解析成对象 ----------
        // 家具字段由设计器定义（type / w / d / h / color / rot / …）且会继续加，
        // 映射成 POJO 再序列化一次就丢一次未知字段，所以整段数组原样转字符串。
        // 空数组 / 没这个字段一律写 null（显式 set，MP 的 updateById 写不进 null，
        // 否则重导入一份没有家具的 JSON 会留着上一次的旧家具）。
        JsonNode furnitureNode = root.get("furniture");
        boolean hasFurniture = furnitureNode != null && furnitureNode.isArray() && furnitureNode.size() > 0;
        resp.setFurnitureCreated(hasFurniture ? furnitureNode.size() : 0);

        // ---------- 4.6 设计器原始 JSON：整份原样存档 ----------
        // 客户 3D 展示页要拿它注入设计器 localStorage，用设计器的渲染效果展示我们库里的方案。
        // 必须存"入参原文"，不能存 root.toString()——重新序列化会改变数字格式/键序，
        // 虽然语义等价，但设计器是按自己写出的格式读的，原样最保险。
        //
        // 两列写在同一条 UPDATE 里：它们本来就来自同一份入参，合并后少一次往返，
        // 也不会出现"家具写了、设计器 JSON 没写"的中间态（虽然同事务会一起回滚）。
        planDesignerFloorplanMapper.update(null, new LambdaUpdateWrapper<PlanFloorplanDO>()
                .eq(PlanFloorplanDO::getId, floorplanId)
                .set(PlanFloorplanDO::getFurnitureJson,
                        hasFurniture ? JsonUtils.toJsonString(furnitureNode) : null)
                .set(PlanFloorplanDO::getDesignerJson, reqVO.getFileJson()));

        // ---------- 5. 房间：按墙图求围合面（墙中线 → 节点化 → 出面 → 内缩半个墙厚） ----------
        // 旧实现是「取标签点左右最近的横/竖墙线夹矩形」，不判断两条线是否真的围成
        // 包含该点的房间。三室两卫实测 8 间房合计只有 27.85 ㎡（墙包围盒 141.5 ㎡），
        // 客餐厅被夹成 2.2m×1.2m。现在改成 JTS 平面图求面，几何见 RoomFaceDeriver。
        List<Double> hLines = linesOf(walls, true);
        List<Double> vLines = linesOf(walls, false);
        List<JsonNode> labeledRooms = new ArrayList<>();
        List<RoomFaceDeriver.Label> labels = new ArrayList<>();
        for (JsonNode roomNode : roomNodes) {
            Double rx = numberOf(roomNode, "x");
            Double ry = numberOf(roomNode, "y");
            if (rx == null || ry == null) {
                continue;
            }
            labeledRooms.add(roomNode);
            labels.add(new RoomFaceDeriver.Label(textOf(roomNode, "name"), rx, ry));
        }
        RoomFaceDeriver.Result faceResult = RoomFaceDeriver.derive(walls, labels);
        if (faceResult.getFailure() != null) {
            log.warn("[importDesignerJson][房间围合面推导失败，全部退回最近墙线夹取] planId={} reason={}",
                    plan.getId(), faceResult.getFailure());
        }

        List<ImportedRoom> rooms = new ArrayList<>();
        int sort = planDesignerRoomMapper.selectListByPlanId(plan.getId()).size();
        boolean clamped = false;
        for (int i = 0; i < labeledRooms.size(); i++) {
            JsonNode roomNode = labeledRooms.get(i);
            RoomFaceDeriver.Room face = faceResult.getRooms().get(i);

            String name = textOf(roomNode, "name");
            if (name == null || name.isBlank()) {
                name = "未命名区域";
            }
            name = truncate(name.trim(), 64);

            PlanRoomDO room = new PlanRoomDO();
            room.setPlanId(plan.getId());
            room.setFloorplanId(floorplanId);
            room.setName(name);
            room.setSort(++sort);

            double left;
            double top;
            double right;
            double bottom;
            if (face.isMatched()) {
                // 多边形轮廓 + 外接矩形：rect 四值留给还只读 rect 的旧代码/旧前端
                left = toPx(face.getMinX(), minX, scale);
                top = toPx(face.getMinY(), minY, scale);
                right = toPx(face.getMaxX(), minX, scale);
                bottom = toPx(face.getMaxY(), minY, scale);
                room.setShapeType(SHAPE_POLYGON);
                room.setPolygon(toPixelPolygonJson(face.getXs(), face.getYs(), minX, minY, scale));
                room.setAreaSqm(BigDecimal.valueOf(face.getAreaSqm()).setScale(2, RoundingMode.HALF_UP));
            } else {
                // 降级：围合面推不出来就保留旧的"最近墙线夹取"，不让整份导入失败
                log.warn("[importDesignerJson][房间围合面匹配失败，退回最近墙线夹取] planId={} room={} reason={}",
                        plan.getId(), name, face.getReason());
                Double rx = numberOf(roomNode, "x");
                Double ry = numberOf(roomNode, "y");
                Double[] vBound = nearestBounds(rx, vLines);
                Double[] hBound = nearestBounds(ry, hLines);
                double leftMm;
                double rightMm;
                double topMm;
                double bottomMm;
                if (vBound[0] == null || vBound[1] == null || hBound[0] == null || hBound[1] == null
                        || vBound[1] - vBound[0] < 100 || hBound[1] - hBound[0] < 100) {
                    // 夹不出合理矩形（标签点贴着墙、或墙是斜的）：给 3m × 3m 兜底框
                    leftMm = rx - 1500;
                    rightMm = rx + 1500;
                    topMm = ry - 1500;
                    bottomMm = ry + 1500;
                } else {
                    leftMm = vBound[0];
                    rightMm = vBound[1];
                    topMm = hBound[0];
                    bottomMm = hBound[1];
                }

                left = toPx(leftMm, minX, scale);
                top = toPx(topMm, minY, scale);
                right = toPx(rightMm, minX, scale);
                bottom = toPx(bottomMm, minY, scale);
                // 兜底框可能伸到包围盒外；负坐标会让前端把房间画到画布外，直接裁到 0
                if (left < 0 || top < 0) {
                    clamped = true;
                    left = Math.max(left, 0);
                    top = Math.max(top, 0);
                }
                double areaSqm = (right - left) / scale * (bottom - top) / scale;
                room.setShapeType(SHAPE_RECT);
                room.setAreaSqm(BigDecimal.valueOf(areaSqm).setScale(2, RoundingMode.HALF_UP));
            }

            room.setRectX(scale2(BigDecimal.valueOf(left)));
            room.setRectY(scale2(BigDecimal.valueOf(top)));
            room.setRectW(scale2(BigDecimal.valueOf(right - left)));
            room.setRectH(scale2(BigDecimal.valueOf(bottom - top)));
            planDesignerRoomMapper.insert(room);
            rooms.add(new ImportedRoom(room.getId(), left, top, right, bottom));
        }
        resp.setRoomsCreated(rooms.size());

        // ---------- 6. 点位：elec → plan_item ----------
        int itemSort = planDesignerItemMapper.selectListByPlanId(plan.getId()).size();
        Map<Integer, ProductDO> productCache = new HashMap<>();
        boolean skippedOutOfBounds = false;
        for (JsonNode elec : elecNodes) {
            String elecId = textOf(elec, "id");
            Double ex = numberOf(elec, "x");
            Double ey = numberOf(elec, "y");
            if (ex == null || ey == null) {
                continue;
            }
            double px = toPx(ex, minX, scale);
            double py = toPx(ey, minY, scale);
            if (px < 0 || py < 0) {
                // 点位落在墙线包围盒外（阳台灯、门口可视对讲很常见），裁到 0 不让插入失败
                skippedOutOfBounds = true;
                px = Math.max(px, 0);
                py = Math.max(py, 0);
            }

            Long roomId = roomIdOf(px, py, rooms);
            if (roomId == null) {
                resp.setItemsSkipped(resp.getItemsSkipped() + 1);
                resp.getWarnings().add("点位 " + elecId + " 没有可归属的房间，已跳过");
                continue;
            }

            int pointType = pointTypeOfKind(textOf(elec, "kind"));
            // 同类型点位复用同一产品的检索结果：一个方案几十个灯，不该查几十次产品库
            ProductDO product;
            if (productCache.containsKey(pointType)) {
                product = productCache.get(pointType);
            } else {
                product = matchProductByPointType(pointType, plan);
                productCache.put(pointType, product);
            }
            if (product == null) {
                resp.setItemsSkipped(resp.getItemsSkipped() + 1);
                resp.getWarnings().add("点位 " + elecId + " 未能匹配产品，已跳过");
                continue;
            }

            BigDecimal originPrice = product.getMarketPrice();
            BigDecimal finalPrice = finalPriceOf(product, plan);
            Double rot = numberOf(elec, "rot");

            PlanItemDO item = new PlanItemDO();
            item.setPlanId(plan.getId());
            item.setRoomId(roomId);
            item.setProductId(product.getId());
            item.setQuantity(1);
            item.setOriginPrice(originPrice);
            item.setFinalPrice(finalPrice);
            item.setAmount(finalPrice);
            item.setIsGift(false);
            item.setSort(++itemSort);
            item.setPosX(scale2(BigDecimal.valueOf(px)));
            item.setPosY(scale2(BigDecimal.valueOf(py)));
            item.setPointType(pointType);
            item.setRotation(normalizeRotation(rot == null ? 0 : (int) Math.round(rot)));
            item.setIconKey(resolveIconKey(null, product));
            planDesignerItemMapper.insert(item);
            resp.setItemsCreated(resp.getItemsCreated() + 1);
        }

        // 房间轮廓是"墙图围合面 + 内缩半墙厚"推出来的，不是设计器里的原样轮廓，
        // 必须让用户知道要去核对 —— 不提示的话客户会以为这就是设计器里的形状
        if (resp.getRoomsCreated() > 0) {
            resp.getWarnings().add(0, "房间轮廓由墙图围合面推算（已按半墙厚内缩），导入后请在设计器里核对");
        }
        if (clamped || skippedOutOfBounds) {
            resp.getWarnings().add("部分坐标超出墙线包围盒，已裁剪到画布左上角，请核对");
        }

        if (resp.getItemsCreated() > 0) {
            // 与 addPoint 一致：明细变了总额就要跟着变，否则报价页还是老数字
            planService.recalculateAmount(plan.getId());
        }
        bumpPlanRevision(plan.getId());
        return resp;
    }

    /**
     * 按已存档的设计器 JSON 重算房间轮廓（修历史数据用）
     *
     * <p>导入接口改成"墙图求围合面"之前落库的房间，轮廓是最近墙线夹出来的格子
     * （三室两卫 8 间房合计 27.85 ㎡）。这里不碰墙、不碰点位，只用同一份
     * {@code plan_floorplan.designer_json} 重跑一遍算法，把 plan_room 的
     * polygon / area_sqm / shape_type / rect_* 覆盖成正确值。
     *
     * <p>幂等：算法对同一份输入是确定的（JTS 平面图求面 + 固定内缩），
     * 重复调用得到完全相同的顶点与面积。
     *
     * <p>房间行与设计器 rooms[] 的对应关系按「名字 + 出现顺序」配对：
     * 两个"次卧"不会互相串，因为按顺序取同名的下一个。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public PlanRoomRederiveRespVO rederiveRooms(Long planId) {
        long startedAt = System.currentTimeMillis();
        PlanDO plan = validatePlanAccess(planId);

        // ---------- 1. 找带设计器 JSON 的户型图 ----------
        PlanFloorplanDO floorplan = null;
        for (PlanFloorplanDO candidate : planDesignerFloorplanMapper.selectListByPlanId(plan.getId())) {
            if (candidate.getDesignerJson() != null && !candidate.getDesignerJson().isBlank()) {
                floorplan = candidate;
                break;
            }
        }
        if (floorplan == null) {
            throw exception(DESIGNER_JSON_EMPTY);
        }

        // ---------- 2. 解析墙与标签点 ----------
        JsonNode root;
        try {
            root = JsonUtils.parseTree(floorplan.getDesignerJson());
        } catch (Exception e) {
            throw exception(DESIGNER_JSON_INVALID, e.getMessage() == null ? "格式不正确" : e.getMessage());
        }
        if (root == null || !root.isObject()) {
            throw exception(DESIGNER_JSON_INVALID, "内容为空或不是 JSON 对象");
        }
        Map<String, double[]> nodes = parseNodes(root);
        List<double[]> walls = parseWalls(root, nodes);
        List<JsonNode> labeledRooms = new ArrayList<>();
        List<RoomFaceDeriver.Label> labels = new ArrayList<>();
        for (JsonNode roomNode : arrayOf(root, "rooms")) {
            Double rx = numberOf(roomNode, "x");
            Double ry = numberOf(roomNode, "y");
            if (rx == null || ry == null) {
                continue;
            }
            labeledRooms.add(roomNode);
            labels.add(new RoomFaceDeriver.Label(textOf(roomNode, "name"), rx, ry));
        }

        // ---------- 3. 坐标系：与导入同一套（墙包围盒左上角 + scale_ratio） ----------
        if (walls.isEmpty()) {
            throw exception(DESIGNER_JSON_EMPTY);
        }
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        for (double[] wall : walls) {
            minX = Math.min(minX, Math.min(wall[0], wall[2]));
            minY = Math.min(minY, Math.min(wall[1], wall[3]));
        }
        double scale = floorplan.getScaleRatio() == null || floorplan.getScaleRatio().compareTo(ZERO) <= 0
                ? DEFAULT_SCALE_RATIO.doubleValue() : floorplan.getScaleRatio().doubleValue();

        // ---------- 4. 推导 ----------
        RoomFaceDeriver.Result faceResult = RoomFaceDeriver.derive(walls, labels);
        if (faceResult.getFailure() != null) {
            log.warn("[rederiveRooms][围合面推导失败] planId={} floorplanId={} reason={}",
                    plan.getId(), floorplan.getId(), faceResult.getFailure());
        }

        // ---------- 5. 按「名字 + 出现顺序」把设计器房间对到 plan_room 行 ----------
        Map<String, java.util.Deque<PlanRoomDO>> byName = new LinkedHashMap<>();
        for (PlanRoomDO room : planDesignerRoomMapper.selectListByPlanId(plan.getId())) {
            if (room.getFloorplanId() != null && !room.getFloorplanId().equals(floorplan.getId())) {
                continue;
            }
            byName.computeIfAbsent(room.getName() == null ? "" : room.getName().trim(),
                    key -> new java.util.ArrayDeque<>()).add(room);
        }

        List<PlanRoomRederiveRespVO.RoomVO> respRooms = new ArrayList<>();
        int derived = 0;
        int fallback = 0;
        for (int i = 0; i < labeledRooms.size(); i++) {
            RoomFaceDeriver.Room face = faceResult.getRooms().get(i);
            String name = textOf(labeledRooms.get(i), "name");
            if (name == null || name.isBlank()) {
                name = "未命名区域";
            }
            name = truncate(name.trim(), 64);

            java.util.Deque<PlanRoomDO> bucket = byName.get(name);
            PlanRoomDO target = bucket == null || bucket.isEmpty() ? null : bucket.poll();
            if (target == null) {
                log.warn("[rederiveRooms][方案里没有同名房间，跳过] planId={} room={}", plan.getId(), name);
                continue;
            }
            if (!face.isMatched()) {
                // 推导不出来的房间保留原值，只记 log —— 不能因为一个房间失败就把它的面积清零
                fallback++;
                log.warn("[rederiveRooms][房间围合面匹配失败，保留原轮廓] planId={} room={} reason={}",
                        plan.getId(), name, face.getReason());
                continue;
            }

            PlanRoomDO patch = new PlanRoomDO();
            patch.setId(target.getId());
            patch.setShapeType(SHAPE_POLYGON);
            patch.setPolygon(toPixelPolygonJson(face.getXs(), face.getYs(), minX, minY, scale));
            patch.setRectX(scale2(BigDecimal.valueOf(toPx(face.getMinX(), minX, scale))));
            patch.setRectY(scale2(BigDecimal.valueOf(toPx(face.getMinY(), minY, scale))));
            patch.setRectW(scale2(BigDecimal.valueOf(
                    toPx(face.getMaxX(), minX, scale) - toPx(face.getMinX(), minX, scale))));
            patch.setRectH(scale2(BigDecimal.valueOf(
                    toPx(face.getMaxY(), minY, scale) - toPx(face.getMinY(), minY, scale))));
            patch.setAreaSqm(BigDecimal.valueOf(face.getAreaSqm()).setScale(2, RoundingMode.HALF_UP));
            planDesignerRoomMapper.updateById(patch);
            derived++;

            PlanRoomRederiveRespVO.RoomVO vo = new PlanRoomRederiveRespVO.RoomVO();
            vo.setName(name);
            vo.setAreaSqm(patch.getAreaSqm());
            vo.setVertices(parsePolygonPoints(patch.getPolygon()));
            respRooms.add(vo);
        }

        PlanRoomRederiveRespVO resp = new PlanRoomRederiveRespVO();
        resp.setPlanId(plan.getId());
        resp.setRooms(respRooms);
        resp.setDerived(derived);
        resp.setFallback(fallback);
        resp.setElapsedMs(System.currentTimeMillis() - startedAt);
        bumpPlanRevision(plan.getId());
        return resp;
    }

    /** polygon JSON → 顶点 VO（回给前端核对用） */
    private static List<PlanDesignerRespVO.PointVO> parsePolygonPoints(String json) {
        List<PlanDesignerRespVO.PointVO> points = new ArrayList<>();
        if (json == null || json.isBlank()) {
            return points;
        }
        try {
            JsonNode array = JsonUtils.parseTree(json);
            if (array == null || !array.isArray()) {
                return points;
            }
            for (JsonNode item : array) {
                PlanDesignerRespVO.PointVO point = new PlanDesignerRespVO.PointVO();
                Double x = numberOf(item, "x");
                Double y = numberOf(item, "y");
                point.setX(x == null ? null : scale2(BigDecimal.valueOf(x)));
                point.setY(y == null ? null : scale2(BigDecimal.valueOf(y)));
                points.add(point);
            }
        } catch (Exception e) {
            log.warn("[parsePolygonPoints][多边形解析失败] json={}", json, e);
        }
        return points;
    }

    /**
     * 导入落到哪张户型图
     *
     * <p>没指定就复用方案第一张；一张都没有才新建。新建时 imageUrl 只能是占位符
     * （{@code PlanFloorplanSaveReqVO.imageUrl} 是 @NotBlank，外部设计器又给不出底图），
     * 用户导入后自己上传底图，房间与点位坐标已经按同一套像素口径算好，换图不影响。
     */
    private Long resolveImportFloorplan(PlanDO plan, PlanDesignerImportReqVO reqVO, JsonNode root,
                                        int imageWidth, int imageHeight,
                                        BigDecimal scaleRatio, BigDecimal ceilingHeight) {
        if (reqVO.getFloorplanId() != null) {
            assertFloorplanInPlan(reqVO.getFloorplanId(), plan.getId());
            return reqVO.getFloorplanId();
        }
        List<PlanFloorplanDO> exists = planDesignerFloorplanMapper.selectListByPlanId(plan.getId());
        if (!exists.isEmpty()) {
            PlanFloorplanDO first = exists.get(0);
            // 方案创建时自动建的"无图楼层"没有尺寸和比例尺，导入后画布算不出缩放比例；
            // 只在字段为空时补，已有值一律不动（那张图可能已经被标定过）
            if (first.getImageWidth() == null || first.getImageHeight() == null
                    || first.getScaleRatio() == null || first.getCeilingHeight() == null) {
                PlanFloorplanDO patch = new PlanFloorplanDO();
                patch.setId(first.getId());
                patch.setImageWidth(first.getImageWidth() == null ? imageWidth : null);
                patch.setImageHeight(first.getImageHeight() == null ? imageHeight : null);
                patch.setScaleRatio(first.getScaleRatio() == null ? scaleRatio : null);
                patch.setCeilingHeight(first.getCeilingHeight() == null ? ceilingHeight : null);
                planDesignerFloorplanMapper.updateById(patch);
            }
            return first.getId();
        }

        String name = textOf(root, "name");
        if (name == null || name.isBlank()) {
            name = "导入的户型图";
        }
        PlanFloorplanDO floorplan = new PlanFloorplanDO();
        floorplan.setPlanId(plan.getId());
        floorplan.setName(truncate(name.trim(), 64));
        floorplan.setImageUrl("designer-import://placeholder");
        floorplan.setImageWidth(imageWidth);
        floorplan.setImageHeight(imageHeight);
        floorplan.setScaleRatio(scaleRatio);
        floorplan.setCeilingHeight(ceilingHeight);
        floorplan.setFloorIndex(1);
        floorplan.setSort(0);
        planDesignerFloorplanMapper.insert(floorplan);
        return floorplan.getId();
    }

    /** 层高：入参优先 → JSON height/1000 → 2.8 米 */
    private static BigDecimal resolveCeilingHeight(JsonNode root, BigDecimal given) {
        if (given != null && given.compareTo(ZERO) > 0) {
            return given;
        }
        Double height = numberOf(root, "height");
        if (height != null && height > 0) {
            return BigDecimal.valueOf(height).divide(BigDecimal.valueOf(1000), 2, RoundingMode.HALF_UP);
        }
        return new BigDecimal("2.8");
    }

    /** elec.kind → point_type（与 PlanItemDO 的注释同一套编号） */
    private static int pointTypeOfKind(String kind) {
        if (kind == null) {
            return POINT_TYPE_DEFAULT;
        }
        switch (kind.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "light":
                return 1;
            case "switch":
                return 2;
            case "socket":
                return 3;
            case "sensor":
                return 4;
            case "curtain":
                return 5;
            case "climate":
                return 6;
            case "media_player":
                return 7;
            default:
                return POINT_TYPE_DEFAULT;
        }
    }

    /**
     * 按点位类型到产品库找第一条可用产品
     *
     * <p>"可用"= 有效产品 + 有市场价 + 按方案折扣后不击穿最低零售价。
     * 后两条与 addPoint 的校验一致：不合规的产品放上去等于让用户在报价页才发现被拒。
     *
     * @return 匹配不到返回 null，调用方跳过该点位（不编造 productId）
     */
    private ProductDO matchProductByPointType(int pointType, PlanDO plan) {
        String[] keywords = POINT_TYPE_PRODUCT_KEYWORDS.get(pointType);
        if (keywords == null) {
            // 8 其他 / 未知类型没有可用的检索词，宁可不导也不随便塞一个产品
            return null;
        }
        Long tenantId = TenantContextHolder.getTenantId();
        for (String keyword : keywords) {
            List<ProductDO> candidates = TenantUtils.executeIgnore(
                    () -> planDesignerProductMapper.selectListByStatus(0, tenantId, keyword, 10));
            for (ProductDO candidate : candidates) {
                if (Integer.valueOf(0).equals(candidate.getStatus()) && finalPriceOf(candidate, plan) != null) {
                    return candidate;
                }
            }
        }
        return null;
    }

    /** 按 addPoint 的规则算折后单价；无市场价或击穿最低零售价返回 null */
    private static BigDecimal finalPriceOf(ProductDO product, PlanDO plan) {
        BigDecimal originPrice = product.getMarketPrice();
        if (originPrice == null) {
            return null;
        }
        BigDecimal discount = plan.getDiscount() == null ? ONE : plan.getDiscount();
        boolean canDiscount = !Boolean.FALSE.equals(product.getAllowDiscount());
        BigDecimal finalPrice = canDiscount
                ? originPrice.multiply(discount).setScale(2, RoundingMode.HALF_UP)
                : originPrice.setScale(2, RoundingMode.HALF_UP);
        BigDecimal minRetail = product.getMinRetailPrice();
        if (minRetail != null && finalPrice.compareTo(minRetail) < 0) {
            return null;
        }
        return finalPrice;
    }

    /** 点位落在哪个房间：先找包含它的矩形，都不在就取中心点最近的 */
    private static Long roomIdOf(double x, double y, List<ImportedRoom> rooms) {
        if (rooms.isEmpty()) {
            return null;
        }
        for (ImportedRoom room : rooms) {
            if (x >= room.left && x <= room.right && y >= room.top && y <= room.bottom) {
                return room.id;
            }
        }
        ImportedRoom nearest = null;
        double best = Double.MAX_VALUE;
        for (ImportedRoom room : rooms) {
            double cx = (room.left + room.right) / 2;
            double cy = (room.top + room.bottom) / 2;
            double distance = (cx - x) * (cx - x) + (cy - y) * (cy - y);
            if (distance < best) {
                best = distance;
                nearest = room;
            }
        }
        return nearest == null ? null : nearest.id;
    }

    /** 设计器 nodes[] → {节点 id: {x, y}}，单位 mm */
    static Map<String, double[]> parseNodes(JsonNode root) {
        Map<String, double[]> nodes = new HashMap<>();
        for (JsonNode node : arrayOf(root, "nodes")) {
            String nodeId = textOf(node, "id");
            Double x = numberOf(node, "x");
            Double y = numberOf(node, "y");
            if (nodeId != null && x != null && y != null) {
                nodes.put(nodeId, new double[]{x, y});
            }
        }
        return nodes;
    }

    /**
     * 设计器 walls[] → {x1, y1, x2, y2, t}
     *
     * <p>墙只有端点 id，坐标要回 nodes 里取；t 是墙厚（mm），围合面内缩净面积要用，
     * 缺省 120。第 5 位不影响 linesOf / 包围盒这些只读前 4 位的旧逻辑。
     */
    static List<double[]> parseWalls(JsonNode root, Map<String, double[]> nodes) {
        List<double[]> walls = new ArrayList<>();
        for (JsonNode wall : arrayOf(root, "walls")) {
            double[] a = nodes.get(textOf(wall, "a"));
            double[] b = nodes.get(textOf(wall, "b"));
            if (a != null && b != null) {
                Double thickness = numberOf(wall, "t");
                walls.add(new double[]{a[0], a[1], b[0], b[1],
                        thickness == null || thickness <= 0 ? RoomFaceDeriver.DEFAULT_WALL_THICKNESS_MM : thickness});
            }
        }
        return walls;
    }

    /** 净轮廓顶点（mm）→ 原图像素 polygon JSON（与 rect 同一坐标系，保留 2 位小数） */
    private static String toPixelPolygonJson(double[] xs, double[] ys, double minX, double minY, double scale) {
        List<PlanDesignerRespVO.PointVO> points = new ArrayList<>(xs.length);
        for (int i = 0; i < xs.length; i++) {
            PlanDesignerRespVO.PointVO point = new PlanDesignerRespVO.PointVO();
            point.setX(scale2(BigDecimal.valueOf(toPx(xs[i], minX, scale))));
            point.setY(scale2(BigDecimal.valueOf(toPx(ys[i], minY, scale))));
            points.add(point);
        }
        return JsonUtils.toJsonString(points);
    }

    /** 水平墙 → y 值集合；垂直墙 → x 值集合。去重升序，斜墙不参与（夹不出正矩形） */
    private static List<Double> linesOf(List<double[]> walls, boolean horizontal) {
        TreeSet<Double> lines = new TreeSet<>();
        for (double[] wall : walls) {
            if (horizontal && Math.abs(wall[1] - wall[3]) < 1.0) {
                lines.add(wall[1]);
            } else if (!horizontal && Math.abs(wall[0] - wall[2]) < 1.0) {
                lines.add(wall[0]);
            }
        }
        return new ArrayList<>(lines);
    }

    /** 去重升序的线里，取 val 两侧最近的线；任意一侧没有返回 null */
    private static Double[] nearestBounds(double val, List<Double> lines) {
        Double lo = null;
        Double hi = null;
        for (Double line : lines) {
            if (line <= val) {
                lo = line;
            } else {
                hi = line;
                break;
            }
        }
        return new Double[]{lo, hi};
    }

    /** mm → 原图像素，原点平移到包围盒左上角 */
    private static double toPx(double mm, double originMm, double scale) {
        return (mm - originMm) / 1000.0 * scale;
    }

    private static void addCoordinate(List<double[]> target, JsonNode node) {
        Double x = numberOf(node, "x");
        Double y = numberOf(node, "y");
        if (x != null && y != null) {
            target.add(new double[]{x, y});
        }
    }

    private static List<JsonNode> arrayOf(JsonNode root, String field) {
        JsonNode node = root == null ? null : root.get(field);
        List<JsonNode> list = new ArrayList<>();
        if (node != null && node.isArray()) {
            for (JsonNode child : node) {
                list.add(child);
            }
        }
        return list;
    }

    private static Double numberOf(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        if (value == null || value.isNull() || !value.isNumber()) {
            return null;
        }
        return value.asDouble();
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    /** 导入过程中房间矩形（px），只用于点位归属判断，不落库 */
    private static final class ImportedRoom {
        private final Long id;
        private final double left;
        private final double top;
        private final double right;
        private final double bottom;

        private ImportedRoom(Long id, double left, double top, double right, double bottom) {
            this.id = id;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }
    }

    // ==================== 私有方法 ====================

    /**
     * 校验方案存在 + 当前登录人有权限动它
     *
     * DeptScopeUtils 抛的是各域共用的 IllegalArgumentException，这里翻译成方案域自己的错误码，
     * 前端才能提示「无权操作其他门店的方案」而不是一句泛化的参数错误。
     */
    private PlanDO validatePlanAccess(Long planId) {
        PlanDO plan = planId == null ? null : planDesignerPlanMapper.selectById(planId);
        if (plan == null) {
            throw exception(PLAN_NOT_EXISTS);
        }
        try {
            DeptScopeUtils.assertSameDept(plan.getDeptId());
        } catch (IllegalArgumentException e) {
            throw exception(PLAN_NO_PERMISSION);
        }
        return plan;
    }

    /**
     * 方案乐观锁版本号 +1。
     *
     * 设计器任何写方法成功后在同一事务内递增：前端拿到的 revision 过期后再保存，
     * 快照接口会按 expectedRevision 原子校验拒绝（409 冲突）。这里用 setSql 在 DB 侧自增，
     * 不靠「读出来 +1 再写回」，避免并发下覆盖丢版本号。
     */
    private void bumpPlanRevision(Long planId) {
        if (planId == null) {
            return;
        }
        planDesignerPlanMapper.update(null, new LambdaUpdateWrapper<PlanDO>()
                .eq(PlanDO::getId, planId)
                .setSql("revision = revision + 1"));
    }

    private void assertFloorplanInPlan(Long floorplanId, Long planId) {
        PlanFloorplanDO floorplan = planDesignerFloorplanMapper.selectById(floorplanId);
        if (floorplan == null || !Objects.equals(floorplan.getPlanId(), planId)) {
            throw exception(FLOORPLAN_NOT_EXISTS);
        }
    }

    /**
     * 坐标只做「非负」校验，不做「必须落图内」校验
     *
     * 因为底图尺寸可能还没回填（用户先画后传图），一旦按图片宽高卡死，
     * 正常的越界微调（贴着墙边、图标半个身位出界）会全部失败。
     */
    private void validatePosition(BigDecimal x, BigDecimal y) {
        if (x == null || y == null || x.compareTo(ZERO) < 0 || y.compareTo(ZERO) < 0) {
            throw exception(ITEM_POSITION_INVALID, String.valueOf(x), String.valueOf(y));
        }
    }

    private void updatePosition(Long itemId, BigDecimal x, BigDecimal y, Integer rotation, String iconKey) {
        // 用 UpdateWrapper 而不是 updateById：这里要允许把 rotation 显式写成 0，
        // 而 updateById 会跳过 null，语义上不适合"覆盖式"写入。
        LambdaUpdateWrapper<PlanItemDO> wrapper = new LambdaUpdateWrapper<PlanItemDO>()
                .eq(PlanItemDO::getId, itemId)
                .set(PlanItemDO::getPosX, scale2(x))
                .set(PlanItemDO::getPosY, scale2(y));
        // rotation 不传 = 保持原角度（只拖动时不改朝向），传 0 才是真的转正
        if (rotation != null) {
            wrapper.set(PlanItemDO::getRotation, normalizeRotation(rotation));
        }
        // iconKey 不传 = 保持原图标；传空串 = 显式清空回退到按类型画
        if (iconKey != null) {
            wrapper.set(PlanItemDO::getIconKey, iconKey.isEmpty() ? null : iconKey);
        }
        planDesignerItemMapper.update(null, wrapper);
    }

    private static int normalizeRotation(Integer rotation) {
        if (rotation == null) {
            return 0;
        }
        return Math.floorMod(rotation, 360);
    }

    private void validateShape(PlanRoomShapeSaveReqVO reqVO) {
        if (reqVO.getShapeType() == null) {
            throw exception(ROOM_SHAPE_INVALID);
        }
        if (reqVO.getShapeType() == SHAPE_RECT) {
            if (reqVO.getRectX() == null || reqVO.getRectY() == null
                    || reqVO.getRectW() == null || reqVO.getRectH() == null
                    || reqVO.getRectW().compareTo(ZERO) <= 0 || reqVO.getRectH().compareTo(ZERO) <= 0) {
                throw exception(ROOM_SHAPE_INVALID);
            }
            return;
        }
        if (reqVO.getShapeType() != SHAPE_POLYGON) {
            throw exception(ROOM_SHAPE_INVALID);
        }
        if (reqVO.getPolygon() == null || reqVO.getPolygon().size() < 3) {
            throw exception(ROOM_SHAPE_INVALID);
        }
        for (PlanRoomShapeSaveReqVO.Point p : reqVO.getPolygon()) {
            if (p == null || p.getX() == null || p.getY() == null) {
                throw exception(ROOM_POLYGON_INVALID);
            }
        }
    }

    private static String toPolygonJson(List<PlanRoomShapeSaveReqVO.Point> polygon) {
        // 只存 x/y 两个字段，坐标保留 2 位小数：原图像素级别的更高精度对渲染没有意义
        List<PlanDesignerRespVO.PointVO> points = new ArrayList<>(polygon.size());
        for (PlanRoomShapeSaveReqVO.Point p : polygon) {
            PlanDesignerRespVO.PointVO point = new PlanDesignerRespVO.PointVO();
            point.setX(scale2(p.getX()));
            point.setY(scale2(p.getY()));
            points.add(point);
        }
        return JsonUtils.toJsonString(points);
    }

    private static List<PlanDesignerRespVO.PointVO> parsePolygon(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return JsonUtils.parseArray(json, PlanDesignerRespVO.PointVO.class);
        } catch (Exception e) {
            // 脏数据不阻断整页渲染：轮廓画不出来，但房间名和点位的其他信息还能用
            log.warn("[parsePolygon][多边形解析失败] json={}", json, e);
            return null;
        }
    }

    private static PlanDesignerRespVO.FloorplanVO toFloorplanVO(PlanFloorplanDO floorplan) {
        PlanDesignerRespVO.FloorplanVO vo = new PlanDesignerRespVO.FloorplanVO();
        vo.setId(floorplan.getId());
        vo.setName(floorplan.getName());
        /*
         * 此前修：`designer-import://placeholder` 是设计器导入时写的占位串，不是图片。
         * 原样下发会让任何直接走 <img src> 或 TextureLoader 的地方拿到伪协议（2D 底图区会空白）。
         * 只放行 http(s)/协议相对/站内绝对路径，其余一律置 null，由前端走「无底图」分支。
         */
        String rawImageUrl = floorplan.getImageUrl();
        if (rawImageUrl != null) {
            String trimmed = rawImageUrl.trim();
            boolean usable = trimmed.startsWith("/") || trimmed.startsWith("http://")
                    || trimmed.startsWith("https://") || trimmed.startsWith("data:image/");
            vo.setImageUrl(usable ? trimmed : null);
        }
        vo.setRenderImageLight(floorplan.getRenderImageLight());
        vo.setRenderImageDark(floorplan.getRenderImageDark());
        vo.setImageWidth(floorplan.getImageWidth());
        vo.setImageHeight(floorplan.getImageHeight());
        vo.setScaleRatio(floorplan.getScaleRatio());
        vo.setCeilingHeight(floorplan.getCeilingHeight());
        vo.setCropX(floorplan.getCropX());
        vo.setCropY(floorplan.getCropY());
        vo.setCropW(floorplan.getCropW());
        vo.setCropH(floorplan.getCropH());
        vo.setPixelsPerMeter(floorplan.getPixelsPerMeter());
        vo.setFloorIndex(floorplan.getFloorIndex());
        vo.setSort(floorplan.getSort());
        vo.setFurnitureJson(floorplan.getFurnitureJson());
        vo.setDesignerJson(floorplan.getDesignerJson());
        // 分享接口会把 designerJson 裁成只含几何，前端只想知道「是不是设计器导入的」
        /*
         * hasDesigner 必须和「最终下发的 designerJson」同源。
         * 这里是从 DO 算的，而分享链路随后会把 designerJson 换成裁剪版（PlanShareDataBuilder:194）；
         * 万一裁剪返回 null，就会出现「hasDesigner=true 但 designerJson=null」的自相矛盾，
         * 前端据此判定「有设计器数据」→ 不做按房间名猜家具的兜底 → 3D 只剩底图。
         * 裁剪方在替换后必须调 setHasDesigner 重算，这里保留初值供非分享链路使用。
         */
        vo.setHasDesigner(floorplan.getDesignerJson() != null && !floorplan.getDesignerJson().isEmpty());
        return vo;
    }

    private static PlanDesignerRespVO.RoomVO toRoomVO(PlanRoomDO room) {
        PlanDesignerRespVO.RoomVO vo = new PlanDesignerRespVO.RoomVO();
        vo.setId(room.getId());
        vo.setPlanId(room.getPlanId());
        vo.setFloorplanId(room.getFloorplanId());
        vo.setName(room.getName());
        vo.setSort(room.getSort());
        vo.setShapeType(room.getShapeType() == null ? SHAPE_RECT : room.getShapeType());
        vo.setRectX(room.getRectX());
        vo.setRectY(room.getRectY());
        vo.setRectW(room.getRectW());
        vo.setRectH(room.getRectH());
        vo.setPolygon(parsePolygon(room.getPolygon()));
        vo.setAreaSqm(room.getAreaSqm());
        vo.setRoomType(room.getRoomType());
        return vo;
    }

    /**
     * 组装点位 VO
     *
     * @param categoryDomain 产品所属类目配的设备域；为空时按点位类型、再按产品名兜底
     */
    private static PlanDesignerRespVO.ItemVO toItemVO(PlanItemDO item, ProductDO product, DeviceDO device,
                                                     String categoryDomain) {
        PlanDesignerRespVO.ItemVO vo = new PlanDesignerRespVO.ItemVO();
        vo.setId(item.getId());
        vo.setPlanId(item.getPlanId());
        vo.setRoomId(item.getRoomId());
        vo.setProductId(item.getProductId());
        vo.setQuantity(item.getQuantity());
        vo.setOriginPrice(item.getOriginPrice());
        vo.setFinalPrice(item.getFinalPrice());
        vo.setAmount(item.getAmount());
        vo.setIsGift(Boolean.TRUE.equals(item.getIsGift()));
        vo.setRemark(item.getRemark());
        vo.setPointType(item.getPointType());
        vo.setPosX(item.getPosX());
        vo.setPosY(item.getPosY());
        vo.setRotation(item.getRotation() == null ? 0 : item.getRotation());
        vo.setIconKey(item.getIconKey());
        vo.setDeviceId(item.getDeviceId());
        vo.setPointSize(item.getPointSize());
        // 设备域：前端据此判断「这个点位能绑什么实体、绑定面板长哪些控件」
        String deviceDomain = ProductDomainResolver.resolve(categoryDomain, item.getPointType(),
                product == null ? null : product.getName());
        vo.setDeviceDomain(deviceDomain);
        // 设备被删了（deviceMap 里没有）也只回 deviceId，前端画「设备已删除」提示，
        // 不要静默变成未绑定 —— 那样用户会以为是绑定丢了。
        //
        // 没绑实体时**也要给视觉模型**（source=local）：HA 是可选能力，
        // 没有 HA 的客户同样要能把界面点起来，否则演示时整张图是死的。
        /*
         * 视觉状态的取值顺序：**本地覆盖优先于真机**
         *
         * 演示模式（分享页 mode=1）点开关时，为了不碰业主家真机，只写 local_state、不下发 HA。
         * 但这里原来「有 device 就一律读真机」—— 结果客户点了开关，
         * 反馈里 on=true，重新拉数据又变回 on=false（真机的旧状态），
         * 界面上就出现「开关是蓝色开着、状态却写着关」的自相矛盾。
         *
         * 现在：local_state 有值就以它为准（那是演示操作的结果），否则才读真机。
         * 真机下发（验收模式）不看 local_state，所以不会挡住真状态。
         */
        boolean hasLocalState = item.getLocalState() != null && !item.getLocalState().isBlank();
        if (hasLocalState) {
            vo.setDeviceVisual(DeviceVisualResolver.resolveLocal(item.getPointType(), item.getLocalState(),
                    product == null ? null : product.getName(), deviceDomain));
        } else if (device != null) {
            vo.setDeviceVisual(DeviceVisualResolver.resolve(device));
        } else if (item.getDeviceId() == null) {
            vo.setDeviceVisual(DeviceVisualResolver.resolveLocal(item.getPointType(), null,
                    product == null ? null : product.getName(), deviceDomain));
        }
        vo.setParams(parseJsonMap(item.getParamsJson()));
        vo.setLightingDefaults(buildLightingDefaults(product));
        if (product != null) {
            vo.setProductName(product.getName());
            vo.setProductModel(product.getModel());
            vo.setUnit(product.getUnit());
        }
        return vo;
    }

    /** 解析 jsonb 字符串为 Map；空 / 解析失败归一为空 Map，前端不必判空 */
    private static Map<String, Object> parseJsonMap(String json) {
        Map<String, Object> parsed = JsonUtils.parseMap(json);
        return parsed == null ? new LinkedHashMap<>() : parsed;
    }

    /**
     * 产品照明默认参数：四字段任一非空才返回；全空返回 null（前端按兜底值处理）。
     * 复用 buildDesignerData 已加载的产品对象，不新增查询。
     */
    private static Map<String, Object> buildLightingDefaults(ProductDO product) {
        if (product == null) {
            return null;
        }
        if (product.getLightFluxLm() == null && product.getPowerW() == null
                && product.getBeamAngleDeg() == null && product.getColorTempK() == null) {
            return null;
        }
        Map<String, Object> defaults = new LinkedHashMap<>();
        defaults.put("fluxLm", product.getLightFluxLm());
        defaults.put("powerW", product.getPowerW());
        defaults.put("beamAngleDeg", product.getBeamAngleDeg());
        defaults.put("colorTempK", product.getColorTempK());
        return defaults;
    }

    /**
     * 按 id 批量查产品，且**包含公开库产品**
     *
     * 与 PlanService 里的同名私有方法同一套理由：公开产品属于平台租户，
     * 租户拦截器会把它们过滤掉，点位上的产品名会整体变成 null。
     * 所以关掉拦截器，可见性自己写成 (tenant_id = 当前租户 OR scope = 公开)。
     */
    /**
     * 批量取「产品类目 → 设备域」
     *
     * <p>一次查完所有类目再按 id 取：类目表只有十几行，逐点位查等于给每个点位加一次数据库往返。
     */
    private Map<Long, String> loadCategoryDomainMap(Collection<ProductDO> products) {
        Set<Long> categoryIds = products.stream()
                .map(ProductDO::getCategoryId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (categoryIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> map = new HashMap<>();
        for (CategoryDO category : categoryMapper.selectByIds(categoryIds)) {
            if (category.getDeviceDomain() != null && !category.getDeviceDomain().isBlank()) {
                map.put(category.getId(), category.getDeviceDomain());
            }
        }
        return map;
    }

    private Map<Long, ProductDO> loadVisibleProductMap(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        Long tenantId = TenantContextHolder.getTenantId();
        List<ProductDO> list = TenantUtils.executeIgnore(
                () -> planDesignerProductMapper.selectVisibleByIds(productIds, tenantId));
        return list.stream().collect(Collectors.toMap(ProductDO::getId, Function.identity(), (a, b) -> a));
    }

    private static BigDecimal scale2(BigDecimal v) {
        return v == null ? null : v.setScale(2, RoundingMode.HALF_UP);
    }
}
