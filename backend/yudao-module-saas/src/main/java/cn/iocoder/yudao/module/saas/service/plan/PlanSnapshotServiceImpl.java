/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSnapshotSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSnapshotSaveRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanFloorplanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanOpeningDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanRoomDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanWallDO;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanFloorplanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanOpeningMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanRoomMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanWallMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NO_PERMISSION;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.FLOORPLAN_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.ITEM_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.OPENING_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.OPENING_WALL_MISMATCH;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.ROOM_HAS_ITEMS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.ROOM_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.SNAPSHOT_REVISION_CONFLICT;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.SNAPSHOT_REVISION_REQUIRED;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.SNAPSHOT_TOO_LARGE;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.WALL_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.WALL_ZERO_LENGTH;

/**
 * 整层快照保存实现。
 *
 * <p>事务边界包住「校验 → 版本号原子比对自增 → 显式删除 → 增量 upsert」整段：
 * 中途任一失败整笔回滚，不会留下半套房间 / 点位。
 */
@Slf4j
@Service
public class PlanSnapshotServiceImpl implements PlanSnapshotService {

    private static final int SHAPE_RECT = 1;
    private static final int SHAPE_POLYGON = 2;
    /** 单次保存元素总数硬上限，防止恶意超大体把库拖垮 */
    private static final int MAX_TOTAL_ITEMS = 5000;

    @Resource
    private PlanMapper planMapper;
    @Resource
    private PlanFloorplanMapper floorplanMapper;
    @Resource
    private PlanRoomMapper roomMapper;
    @Resource
    private PlanWallMapper wallMapper;
    @Resource
    private PlanOpeningMapper openingMapper;
    @Resource
    private PlanItemMapper itemMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PlanSnapshotSaveRespVO saveSnapshot(PlanSnapshotSaveReqVO reqVO) {
        // 1. 方案存在 + 部门归属校验（与单点写接口同一套口径）
        PlanDO plan = planMapper.selectById(reqVO.getPlanId());
        if (plan == null) {
            throw exception(PLAN_NOT_EXISTS);
        }
        try {
            DeptScopeUtils.assertSameDept(plan.getDeptId());
        } catch (IllegalArgumentException e) {
            throw exception(PLAN_NO_PERMISSION);
        }

        // 2. 体量守卫
        int total = sizeOf(reqVO.getFloorplans()) + sizeOf(reqVO.getRooms()) + sizeOf(reqVO.getWalls())
                + sizeOf(reqVO.getOpenings()) + sizeOf(reqVO.getItems());
        if (total > MAX_TOTAL_ITEMS) {
            throw exception(SNAPSHOT_TOO_LARGE);
        }

        // 3. 乐观锁：expectedRevision 必填；原子 SQL 比对版本并自增，0 行受影响即冲突
        Integer expected = reqVO.getExpectedRevision();
        if (expected == null) {
            throw exception(SNAPSHOT_REVISION_REQUIRED);
        }
        int affected = planMapper.update(null, new LambdaUpdateWrapper<PlanDO>()
                .eq(PlanDO::getId, plan.getId())
                .eq(PlanDO::getRevision, expected)
                .setSql("revision = revision + 1, update_time = now()"));
        if (affected == 0) {
            PlanDO latest = planMapper.selectById(plan.getId());
            int current = latest == null || latest.getRevision() == null ? 0 : latest.getRevision();
            throw exception(SNAPSHOT_REVISION_CONFLICT, String.valueOf(current));
        }
        PlanDO latest = planMapper.selectById(plan.getId());
        int newRevision = latest == null || latest.getRevision() == null ? expected + 1 : latest.getRevision();

        // 方案级分析元数据：仅当前端显式提交（非 null）才写；null = 老客户端不传，保持原值。
        // 走到这里说明乐观锁比对已成功（0 行受影响已在上面抛 409），冲突不会落 analysis。
        if (reqVO.getAnalysis() != null) {
            PlanDO analysisPatch = new PlanDO();
            analysisPatch.setId(plan.getId());
            analysisPatch.setAnalysisJson(JsonUtils.toJsonString(reqVO.getAnalysis()));
            planMapper.updateById(analysisPatch);
        }

        // 4. 显式删除：openings → walls（连带删墙上开口）→ rooms（还有点位则拒删）
        PlanSnapshotSaveReqVO.Deleted deleted = reqVO.getDeleted();
        if (deleted != null) {
            deleteOpenings(deleted.getOpeningIds(), plan.getId());
            deleteWalls(deleted.getWallIds(), plan.getId());
            deleteRooms(deleted.getRoomIds(), plan.getId());
        }

        // 5. 增量 upsert。idMap 记录新建行 clientId → 库内 id，供同级子级引用回填
        Map<String, Long> idMap = new HashMap<>();
        Map<String, Long> floorplanIdByClient = upsertFloorplans(reqVO, plan.getId());
        upsertRooms(reqVO, plan.getId(), floorplanIdByClient, idMap);
        Map<String, Long> wallIdByClient = upsertWalls(reqVO, plan.getId(), floorplanIdByClient, idMap);
        upsertOpenings(reqVO, plan.getId(), wallIdByClient, idMap);
        upsertItems(reqVO, plan.getId());

        PlanSnapshotSaveRespVO respVO = new PlanSnapshotSaveRespVO();
        respVO.setPlanId(plan.getId());
        respVO.setRevision(newRevision);
        respVO.setIdMap(idMap);
        respVO.setSavedAt(LocalDateTime.now());
        return respVO;
    }

    // ==================== 户型图（仅更新，不新增/删除） ====================

    private Map<String, Long> upsertFloorplans(PlanSnapshotSaveReqVO reqVO, Long planId) {
        Map<String, Long> floorplanIdByClient = new HashMap<>();
        for (PlanSnapshotSaveReqVO.FloorplanVO f : nullSafe(reqVO.getFloorplans())) {
            if (f.getId() == null) {
                continue; // 规格：户型图只更新，不新增
            }
            PlanFloorplanDO exists = floorplanMapper.selectById(f.getId());
            if (exists == null || !Objects.equals(exists.getPlanId(), planId)) {
                throw exception(FLOORPLAN_NOT_EXISTS);
            }
            PlanFloorplanDO update = new PlanFloorplanDO();
            update.setId(exists.getId());
            update.setName(f.getName());
            update.setImageUrl(f.getImageUrl());
            update.setImageWidth(f.getImageWidth());
            update.setImageHeight(f.getImageHeight());
            update.setRenderImageLight(f.getRenderImageLight());
            update.setRenderImageDark(f.getRenderImageDark());
            update.setScaleRatio(f.getScaleRatio());
            update.setCeilingHeight(f.getCeilingHeight());
            update.setCropX(f.getCropX());
            update.setCropY(f.getCropY());
            update.setCropW(f.getCropW());
            update.setCropH(f.getCropH());
            update.setFloorIndex(f.getFloorIndex());
            update.setSort(f.getSort());
            update.setFurnitureJson(f.getFurnitureJson());
            update.setDesignerJson(f.getDesignerJson());
            update.setRevision((exists.getRevision() == null ? 0 : exists.getRevision()) + 1);
            floorplanMapper.updateById(update);
        }
        return floorplanIdByClient;
    }

    // ==================== 房间 ====================

    private void upsertRooms(PlanSnapshotSaveReqVO reqVO, Long planId,
                             Map<String, Long> floorplanIdByClient, Map<String, Long> idMap) {
        List<PlanRoomDO> existing = roomMapper.selectListByPlanId(planId);
        for (PlanSnapshotSaveReqVO.RoomVO r : nullSafe(reqVO.getRooms())) {
            Long floorplanId = resolveRef(r.getFloorplanId(), r.getFloorplanClientId(), floorplanIdByClient);
            if (r.getId() != null) {
                PlanRoomDO exists = roomMapper.selectById(r.getId());
                if (exists == null || !Objects.equals(exists.getPlanId(), planId)) {
                    throw exception(ROOM_NOT_EXISTS);
                }
                PlanRoomDO update = new PlanRoomDO();
                update.setId(exists.getId());
                update.setName(r.getName() == null || r.getName().isBlank() ? null : r.getName().trim());
                update.setFloorplanId(floorplanId);
                update.setShapeType(r.getShapeType());
                if (r.getShapeType() != null && r.getShapeType() == SHAPE_RECT) {
                    update.setRectX(r.getRectX());
                    update.setRectY(r.getRectY());
                    update.setRectW(r.getRectW());
                    update.setRectH(r.getRectH());
                } else if (r.getShapeType() != null && r.getShapeType() == SHAPE_POLYGON) {
                    update.setPolygon(r.getPolygon() == null || r.getPolygon().isEmpty()
                            ? "[]" : JsonUtils.toJsonString(r.getPolygon()));
                }
                update.setAreaSqm(r.getAreaSqm());
                // roomType 为 null = 老客户端未传，保留原值；空串按原样存库表示清空
                if (r.getRoomType() != null) {
                    update.setRoomType(r.getRoomType());
                }
                roomMapper.updateById(update);
                continue;
            }
            // 新建：sort 取当前最大值 +1
            PlanRoomDO room = new PlanRoomDO();
            room.setPlanId(planId);
            room.setFloorplanId(floorplanId);
            room.setName(r.getName() == null || r.getName().isBlank() ? "未命名区域" : r.getName().trim());
            room.setSort(existing.size() + 1);
            room.setShapeType(r.getShapeType() == null ? SHAPE_RECT : r.getShapeType());
            if (room.getShapeType() == SHAPE_RECT) {
                room.setRectX(r.getRectX());
                room.setRectY(r.getRectY());
                room.setRectW(r.getRectW());
                room.setRectH(r.getRectH());
            } else {
                room.setPolygon(r.getPolygon() == null || r.getPolygon().isEmpty()
                        ? "[]" : JsonUtils.toJsonString(r.getPolygon()));
            }
            room.setAreaSqm(r.getAreaSqm());
            room.setRoomType(r.getRoomType());
            roomMapper.insert(room);
            if (r.getClientId() != null && !r.getClientId().isBlank()) {
                idMap.put(r.getClientId(), room.getId());
            }
        }
    }

    // ==================== 墙段 ====================

    private Map<String, Long> upsertWalls(PlanSnapshotSaveReqVO reqVO, Long planId,
                                          Map<String, Long> floorplanIdByClient, Map<String, Long> idMap) {
        Map<String, Long> wallIdByClient = new HashMap<>();
        for (PlanSnapshotSaveReqVO.WallVO w : nullSafe(reqVO.getWalls())) {
            Long floorplanId = resolveRef(w.getFloorplanId(), w.getFloorplanClientId(), floorplanIdByClient);
            if (w.getId() != null) {
                PlanWallDO exists = wallMapper.selectById(w.getId());
                if (exists == null || !Objects.equals(exists.getPlanId(), planId)) {
                    throw exception(WALL_NOT_EXISTS);
                }
                PlanWallDO update = new PlanWallDO();
                update.setId(exists.getId());
                update.setFloorplanId(floorplanId);
                update.setX1(w.getX1());
                update.setY1(w.getY1());
                update.setX2(w.getX2());
                update.setY2(w.getY2());
                update.setWallType(w.getWallType());
                update.setMaterial(w.getMaterial());
                update.setThicknessPx(w.getThicknessPx());
                update.setRealThicknessM(w.getRealThicknessM());
                update.setColor(w.getColor());
                update.setOpacity(w.getOpacity());
                update.setHeightM(w.getHeightM());
                wallMapper.updateById(update);
                continue;
            }
            // 新建：挂的户型图必须属于本方案；两点不能重合
            if (floorplanId != null) {
                PlanFloorplanDO floorplan = floorplanMapper.selectById(floorplanId);
                if (floorplan == null || !Objects.equals(floorplan.getPlanId(), planId)) {
                    throw exception(FLOORPLAN_NOT_EXISTS);
                }
            }
            if (w.getX1() != null && w.getX2() != null && w.getY1() != null && w.getY2() != null
                    && w.getX1().compareTo(w.getX2()) == 0 && w.getY1().compareTo(w.getY2()) == 0) {
                throw exception(WALL_ZERO_LENGTH);
            }
            PlanWallDO wall = new PlanWallDO();
            wall.setPlanId(planId);
            wall.setFloorplanId(floorplanId);
            wall.setX1(w.getX1());
            wall.setY1(w.getY1());
            wall.setX2(w.getX2());
            wall.setY2(w.getY2());
            wall.setWallType(w.getWallType() == null ? 1 : w.getWallType());
            wall.setMaterial(w.getMaterial() == null ? "drywall" : w.getMaterial());
            wall.setThicknessPx(w.getThicknessPx() == null ? 6 : w.getThicknessPx());
            wall.setRealThicknessM(w.getRealThicknessM());
            wall.setColor(w.getColor() == null ? "" : w.getColor());
            wall.setOpacity(w.getOpacity());
            wall.setHeightM(w.getHeightM());
            wallMapper.insert(wall);
            if (w.getClientId() != null && !w.getClientId().isBlank()) {
                wallIdByClient.put(w.getClientId(), wall.getId());
                idMap.put(w.getClientId(), wall.getId());
            }
        }
        return wallIdByClient;
    }

    // ==================== 门窗开口 ====================

    private void upsertOpenings(PlanSnapshotSaveReqVO reqVO, Long planId,
                                Map<String, Long> wallIdByClient, Map<String, Long> idMap) {
        for (PlanSnapshotSaveReqVO.OpeningVO o : nullSafe(reqVO.getOpenings())) {
            Long wallId = resolveRef(o.getWallId(), o.getWallClientId(), wallIdByClient);
            if (wallId != null) {
                PlanWallDO wall = wallMapper.selectById(wallId);
                if (wall == null || !Objects.equals(wall.getPlanId(), planId)) {
                    throw exception(OPENING_WALL_MISMATCH);
                }
            }
            if (o.getId() != null) {
                PlanOpeningDO exists = openingMapper.selectById(o.getId());
                if (exists == null || !Objects.equals(exists.getPlanId(), planId)) {
                    throw exception(OPENING_NOT_EXISTS);
                }
                PlanOpeningDO update = new PlanOpeningDO();
                update.setId(exists.getId());
                update.setWallId(wallId);
                update.setOpeningType(o.getOpeningType());
                update.setOffsetRatio(o.getOffsetRatio());
                update.setWidthPx(o.getWidthPx());
                update.setMaterial(o.getMaterial());
                update.setDeviceId(o.getDeviceId());
                update.setManualState(o.getManualState());
                update.setHeightM(o.getHeightM());
                openingMapper.updateById(update);
                continue;
            }
            PlanOpeningDO opening = new PlanOpeningDO();
            opening.setPlanId(planId);
            opening.setWallId(wallId);
            opening.setOpeningType(o.getOpeningType() == null ? 1 : o.getOpeningType());
            opening.setOffsetRatio(o.getOffsetRatio());
            opening.setWidthPx(o.getWidthPx());
            opening.setMaterial(o.getMaterial());
            opening.setDeviceId(o.getDeviceId());
            opening.setManualState(o.getManualState() == null ? 0 : o.getManualState());
            opening.setHeightM(o.getHeightM());
            openingMapper.insert(opening);
            if (o.getClientId() != null && !o.getClientId().isBlank()) {
                idMap.put(o.getClientId(), opening.getId());
            }
        }
    }

    // ==================== 点位（仅位置/样式，不动金额） ====================

    private void upsertItems(PlanSnapshotSaveReqVO reqVO, Long planId) {
        for (PlanSnapshotSaveReqVO.ItemVO it : nullSafe(reqVO.getItems())) {
            if (it.getId() == null) {
                throw exception(ITEM_NOT_EXISTS, "");
            }
            PlanItemDO exists = itemMapper.selectById(it.getId());
            if (exists == null || !Objects.equals(exists.getPlanId(), planId)) {
                throw exception(ITEM_NOT_EXISTS, String.valueOf(it.getId()));
            }
            PlanItemDO update = new PlanItemDO();
            update.setId(exists.getId());
            update.setPosX(it.getPosX());
            update.setPosY(it.getPosY());
            update.setRotation(it.getRotation());
            update.setIconKey(it.getIconKey());
            update.setPointSize(it.getPointSize());
            // params 为 null = 老客户端未传，保留原值；空 Map 写 {} 表示清空参数覆盖
            if (it.getParams() != null) {
                update.setParamsJson(JsonUtils.toJsonString(it.getParams()));
            }
            itemMapper.updateById(update);
        }
    }

    // ==================== 显式删除 ====================

    private void deleteOpenings(List<Long> openingIds, Long planId) {
        for (Long id : nullSafe(openingIds)) {
            if (id == null) {
                continue;
            }
            PlanOpeningDO exists = openingMapper.selectById(id);
            if (exists == null || !Objects.equals(exists.getPlanId(), planId)) {
                throw exception(OPENING_NOT_EXISTS);
            }
            openingMapper.deleteById(id);
        }
    }

    private void deleteWalls(List<Long> wallIds, Long planId) {
        for (Long id : nullSafe(wallIds)) {
            if (id == null) {
                continue;
            }
            PlanWallDO exists = wallMapper.selectById(id);
            if (exists == null || !Objects.equals(exists.getPlanId(), planId)) {
                throw exception(WALL_NOT_EXISTS);
            }
            openingMapper.deleteByWallId(id);
            wallMapper.deleteById(id);
        }
    }

    private void deleteRooms(List<Long> roomIds, Long planId) {
        for (Long id : nullSafe(roomIds)) {
            if (id == null) {
                continue;
            }
            PlanRoomDO exists = roomMapper.selectById(id);
            if (exists == null || !Objects.equals(exists.getPlanId(), planId)) {
                throw exception(ROOM_NOT_EXISTS);
            }
            Long itemCount = itemMapper.selectCountByRoomId(id);
            if (itemCount != null && itemCount > 0) {
                throw exception(ROOM_HAS_ITEMS, exists.getName(), String.valueOf(itemCount));
            }
            roomMapper.deleteById(id);
        }
    }

    /**
     * 引用回填：优先用库内 id；为空时按 clientId 从映射里取。
     * 两边都空（如未挂墙的开口）保留 null，不强行兜底。
     */
    private static Long resolveRef(Long dbId, String clientId, Map<String, Long> idByClient) {
        if (dbId != null) {
            return dbId;
        }
        if (clientId != null && !clientId.isBlank()) {
            return idByClient.get(clientId);
        }
        return null;
    }

    private static int sizeOf(List<?> list) {
        return list == null ? 0 : list.size();
    }

    private static <T> List<T> nullSafe(List<T> list) {
        return list == null ? new ArrayList<>() : list;
    }
}
