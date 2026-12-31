/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceTransformRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceTransformSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpaceObjectTransformDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpacePackageDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.SpaceObjectTransformMapper;
import tools.jackson.databind.JsonNode;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.SPACE_PACKAGE_REVISION_CONFLICT;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.SPACE_PACKAGE_SCHEMA_INVALID;

/**
 * 空间对象变换覆盖服务实现（spec §5）
 *
 * transform 表只存人工覆盖行；未覆盖项从 manifest 动态计算（anchor=manifest.anchor||{0,0,0}、
 * rotY=rot_y_deg||0、rotX=rotZ=0、scale=1、source=manifest、revision=0），不预填。
 */
@Service
public class SpaceTransformServiceImpl implements SpaceTransformService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal ANCHOR_MIN = new BigDecimal("-10000");
    private static final BigDecimal ANCHOR_MAX = new BigDecimal("10000");
    private static final BigDecimal ROT_MIN = new BigDecimal("-360");
    private static final BigDecimal ROT_MAX = new BigDecimal("360");
    private static final BigDecimal SCALE_MIN = new BigDecimal("0.001");
    private static final BigDecimal SCALE_MAX = new BigDecimal("1000");

    @Resource
    private SpacePackageService spacePackageService;
    @Resource
    private SpaceObjectTransformMapper transformMapper;

    @Override
    public SpaceTransformRespVO upsert(SpaceTransformSaveReqVO reqVO) {
        SpacePackageDO pkg = spacePackageService.getPackage(reqVO.getPackageId());
        SpaceObjectTransformDO existing = transformMapper.selectByPackageAndObject(reqVO.getPackageId(), reqVO.getObjectId());
        if (existing != null && reqVO.getExpectedRevision() != null
                && !existing.getRevision().equals(reqVO.getExpectedRevision())) {
            throw exception(SPACE_PACKAGE_REVISION_CONFLICT);
        }

        BigDecimal rotY = reqVO.getRotY() != null ? reqVO.getRotY() : reqVO.getRotYDeg();
        SpaceTransformSaveReqVO.Anchor anchor = reqVO.getAnchor();

        SpaceObjectTransformDO row = existing != null ? existing : new SpaceObjectTransformDO();
        row.setPackageId(pkg.getId());
        row.setObjectId(reqVO.getObjectId());
        BigDecimal existingAx = existing == null ? null : existing.getAnchorX();
        BigDecimal existingAy = existing == null ? null : existing.getAnchorY();
        BigDecimal existingAz = existing == null ? null : existing.getAnchorZ();
        // 优先级：嵌套 anchor.x/y/z（非空）> 扁平 anchorX/Y/Z > 已有值 > 默认 0
        row.setAnchorX(anchor != null && anchor.getX() != null ? anchor.getX()
                : orElse(reqVO.getAnchorX(), existingAx, ZERO));
        row.setAnchorY(anchor != null && anchor.getY() != null ? anchor.getY()
                : orElse(reqVO.getAnchorY(), existingAy, ZERO));
        row.setAnchorZ(anchor != null && anchor.getZ() != null ? anchor.getZ()
                : orElse(reqVO.getAnchorZ(), existingAz, ZERO));
        row.setRotX(orElse(reqVO.getRotX(), existing == null ? null : existing.getRotX(), ZERO));
        row.setRotY(orElse(rotY, existing == null ? null : existing.getRotY(), ZERO));
        row.setRotZ(orElse(reqVO.getRotZ(), existing == null ? null : existing.getRotZ(), ZERO));
        row.setScaleX(orElse(reqVO.getScaleX(), existing == null ? null : existing.getScaleX(), ONE));
        row.setScaleY(orElse(reqVO.getScaleY(), existing == null ? null : existing.getScaleY(), ONE));
        row.setScaleZ(orElse(reqVO.getScaleZ(), existing == null ? null : existing.getScaleZ(), ONE));
        row.setSource("override");
        row.setRevision((existing == null ? 0 : existing.getRevision()) + 1);

        validateRanges(row);

        if (existing == null) {
            transformMapper.insert(row);
        } else {
            transformMapper.updateById(row);
        }
        return toRespVO(row);
    }

    @Override
    public List<SpaceTransformRespVO> list(Long packageId) {
        SpacePackageDO pkg = spacePackageService.getPackage(packageId);
        JsonNode objects = JsonUtils.parseTree(pkg.getManifestJson()).path("objects");
        Map<String, SpaceObjectTransformDO> rowMap = new HashMap<>();
        transformMapper.selectListByPackageId(packageId).forEach(row -> rowMap.put(row.getObjectId(), row));

        List<SpaceTransformRespVO> result = new ArrayList<>();
        if (!objects.isArray()) {
            return result;
        }
        for (JsonNode object : objects) {
            String objectId = text(object, "object_id");
            if (objectId == null) {
                continue;
            }
            SpaceObjectTransformDO row = rowMap.get(objectId);
            result.add(row != null ? toRespVO(row) : fallback(pkg.getId(), object, objectId));
        }
        return result;
    }

    private static BigDecimal orElse(BigDecimal requested, BigDecimal existing, BigDecimal fallback) {
        return requested != null ? requested : (existing != null ? existing : fallback);
    }

    private void validateRanges(SpaceObjectTransformDO row) {
        checkRange("锚点", row.getAnchorX(), ANCHOR_MIN, ANCHOR_MAX);
        checkRange("锚点", row.getAnchorY(), ANCHOR_MIN, ANCHOR_MAX);
        checkRange("锚点", row.getAnchorZ(), ANCHOR_MIN, ANCHOR_MAX);
        checkRange("旋转", row.getRotX(), ROT_MIN, ROT_MAX);
        checkRange("旋转", row.getRotY(), ROT_MIN, ROT_MAX);
        checkRange("旋转", row.getRotZ(), ROT_MIN, ROT_MAX);
        checkRange("缩放", row.getScaleX(), SCALE_MIN, SCALE_MAX);
        checkRange("缩放", row.getScaleY(), SCALE_MIN, SCALE_MAX);
        checkRange("缩放", row.getScaleZ(), SCALE_MIN, SCALE_MAX);
    }

    private void checkRange(String label, BigDecimal value, BigDecimal min, BigDecimal max) {
        if (value != null && (value.compareTo(min) < 0 || value.compareTo(max) > 0)) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, label + "超出允许范围（" + min + "~" + max + "）：" + value);
        }
    }

    private static SpaceTransformRespVO fallback(Long packageId, JsonNode object, String objectId) {
        SpaceTransformRespVO resp = new SpaceTransformRespVO();
        resp.setPackageId(packageId);
        resp.setObjectId(objectId);
        JsonNode anchor = object.path("anchor");
        resp.setAnchorX(anchor.path("x").isNumber() ? anchor.path("x").decimalValue() : ZERO);
        resp.setAnchorY(anchor.path("y").isNumber() ? anchor.path("y").decimalValue() : ZERO);
        resp.setAnchorZ(anchor.path("z").isNumber() ? anchor.path("z").decimalValue() : ZERO);
        resp.setRotX(ZERO);
        resp.setRotY(object.path("rot_y_deg").isNumber() ? object.path("rot_y_deg").decimalValue() : ZERO);
        resp.setRotZ(ZERO);
        resp.setScaleX(ONE);
        resp.setScaleY(ONE);
        resp.setScaleZ(ONE);
        resp.setSource("manifest");
        resp.setRevision(0);
        fillAnchor(resp);
        return resp;
    }

    private static SpaceTransformRespVO toRespVO(SpaceObjectTransformDO row) {
        SpaceTransformRespVO resp = new SpaceTransformRespVO();
        resp.setId(row.getId());
        resp.setPackageId(row.getPackageId());
        resp.setObjectId(row.getObjectId());
        resp.setAnchorX(row.getAnchorX());
        resp.setAnchorY(row.getAnchorY());
        resp.setAnchorZ(row.getAnchorZ());
        resp.setRotX(row.getRotX());
        resp.setRotY(row.getRotY());
        resp.setRotZ(row.getRotZ());
        resp.setScaleX(row.getScaleX());
        resp.setScaleY(row.getScaleY());
        resp.setScaleZ(row.getScaleZ());
        resp.setSource(row.getSource());
        resp.setRevision(row.getRevision());
        fillAnchor(resp);
        return resp;
    }

    private static void fillAnchor(SpaceTransformRespVO resp) {
        SpaceTransformRespVO.Anchor anchor = new SpaceTransformRespVO.Anchor();
        anchor.setX(resp.getAnchorX());
        anchor.setY(resp.getAnchorY());
        anchor.setZ(resp.getAnchorZ());
        resp.setAnchor(anchor);
    }

    private static String text(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        JsonNode v = node.get(field);
        return v != null && !v.isNull() && v.isTextual() ? v.asText() : null;
    }
}
