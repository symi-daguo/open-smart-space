/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceBindingProposeRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceBindingProposeResultVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceBindingRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceBindingSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpaceObjectBindingDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpacePackageDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.SpaceObjectBindingMapper;
import tools.jackson.databind.JsonNode;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.*;

/**
 * 空间对象绑定服务实现（spec §5）
 */
@Slf4j
@Service
public class SpaceBindingServiceImpl implements SpaceBindingService {

    /** 单次提案返回的候选上限 */
    private static final int MAX_CANDIDATES = 10;
    /** 未传 minConfidence 时的默认置信度门槛 */
    private static final BigDecimal DEFAULT_MIN_CONFIDENCE = new BigDecimal("0.50");

    @Resource
    private SpacePackageService spacePackageService;
    @Resource
    private SpaceObjectBindingMapper bindingMapper;
    @Resource
    private DeviceMapper deviceMapper;

    @Override
    public SpaceBindingProposeResultVO propose(Long packageId, Long instanceId, BigDecimal minConfidence,
                                               List<String> objectIds) {
        SpacePackageDO pkg = spacePackageService.getPackage(packageId);
        JsonNode objects = JsonUtils.parseTree(pkg.getManifestJson()).path("objects");
        SpaceBindingProposeResultVO result = new SpaceBindingProposeResultVO();
        if (!objects.isArray()) {
            return result;
        }

        List<DeviceDO> pool = instanceId != null
                ? deviceMapper.selectListByInstanceId(instanceId)
                : deviceMapper.selectList();
        BigDecimal threshold = minConfidence != null ? minConfidence : DEFAULT_MIN_CONFIDENCE;
        Set<String> requested = objectIds == null ? null : new LinkedHashSet<>(objectIds);

        for (JsonNode object : objects) {
            String objectId = text(object, "object_id");
            if (objectId == null) {
                continue;
            }
            if (requested != null && !requested.contains(objectId)) {
                SpaceBindingProposeResultVO.Skipped skipped = new SpaceBindingProposeResultVO.Skipped();
                skipped.setObjectId(objectId);
                skipped.setReason("不在指定对象列表");
                result.getSkipped().add(skipped);
                continue;
            }

            String uid = text(object, "device_uid");
            List<String> suggestedDomains = toStringList(object.path("suggested_domains"));
            List<SpaceBindingProposeRespVO.Candidate> candidates = new ArrayList<>();
            boolean missingDomain = true;

            for (DeviceDO device : pool) {
                String matchLevel = matchLevel(uid, device);
                if (matchLevel == null) {
                    continue;
                }
                BigDecimal confidence = confidence(matchLevel);
                boolean domainMismatch = !suggestedDomains.isEmpty() && StringUtils.hasText(device.getDomain())
                        && !suggestedDomains.stream().anyMatch(d -> d.equalsIgnoreCase(device.getDomain()));
                if (!domainMismatch) {
                    missingDomain = false;
                } else {
                    confidence = confidence.subtract(new BigDecimal("0.25")).max(BigDecimal.ZERO);
                }
                if (confidence.compareTo(threshold) < 0) {
                    continue;
                }

                SpaceBindingProposeRespVO.Candidate c = new SpaceBindingProposeRespVO.Candidate();
                c.setDeviceId(device.getId());
                c.setEntityId(device.getEntityId());
                c.setInstanceId(device.getInstanceId());
                c.setFriendlyName(device.getFriendlyName());
                c.setDomain(device.getDomain());
                c.setRoomName(device.getRoomName());
                c.setScore(confidence.setScale(2, RoundingMode.HALF_UP));
                c.setConfidence(confidence.setScale(2, RoundingMode.HALF_UP));
                c.setMatch(matchLevel);
                List<String> gaps = new ArrayList<>();
                if (domainMismatch) {
                    gaps.add("missingDomain");
                }
                if (!matchesName(uid, c)) {
                    gaps.add("nameMismatch");
                }
                c.setGaps(gaps);
                candidates.add(c);
            }

            candidates.sort(Comparator.comparing(SpaceBindingProposeRespVO.Candidate::getConfidence).reversed());
            if (candidates.size() > MAX_CANDIDATES) {
                candidates = new ArrayList<>(candidates.subList(0, MAX_CANDIDATES));
            }
            if (candidates.size() > 1) {
                candidates.forEach(c -> c.getGaps().add("multipleEntities"));
            }

            Map<String, Object> gaps = new HashMap<>();
            gaps.put("missingDomain", missingDomain);
            gaps.put("multipleEntities", candidates.size() > 1);
            gaps.put("nameMismatch", candidates.isEmpty() || !matchesName(uid, candidates.get(0)));

            SpaceBindingProposeRespVO resp = new SpaceBindingProposeRespVO();
            resp.setPackageId(pkg.getId());
            resp.setObjectId(objectId);
            resp.setName(text(object, "name"));
            resp.setRoom(text(object, "room"));
            resp.setSuggestedDomains(suggestedDomains);
            resp.setDeviceUid(uid);
            resp.setDomain(suggestedDomains.isEmpty() ? null : suggestedDomains.get(0));
            resp.setCandidates(candidates);
            resp.setGaps(gaps);
            result.getProposals().add(resp);
        }
        return result;
    }

    @Override
    public SpaceBindingRespVO saveBinding(SpaceBindingSaveReqVO reqVO) {
        SpacePackageDO pkg = spacePackageService.getPackage(reqVO.getPackageId());

        boolean unbind = Boolean.TRUE.equals(reqVO.getUnbind())
                || (reqVO.getDeviceId() == null && !StringUtils.hasText(reqVO.getEntityId()));
        SpaceObjectBindingDO existing = bindingMapper.selectByPackageAndObject(reqVO.getPackageId(), reqVO.getObjectId());

        if (unbind) {
            if (existing != null) {
                checkRevision(existing.getRevision(), reqVO.getExpectedRevision());
                bindingMapper.deleteById(existing.getId());
            }
            SpaceBindingRespVO resp = new SpaceBindingRespVO();
            resp.setPackageId(reqVO.getPackageId());
            resp.setObjectId(reqVO.getObjectId());
            resp.setBindStatus(0);
            resp.setRevision(existing == null ? 0 : existing.getRevision());
            return resp;
        }

        DeviceDO device = locateDevice(reqVO);
        if (device == null) {
            throw exception(SPACE_PACKAGE_BINDING_CONFLICT, reqVO.getObjectId(), "unknown");
        }

        JsonNode object = findManifestObject(pkg, reqVO.getObjectId());
        List<String> suggestedDomains = object == null ? List.of() : toStringList(object.path("suggested_domains"));
        boolean force = Boolean.TRUE.equals(reqVO.getForce());
        if (!force && !suggestedDomains.isEmpty() && StringUtils.hasText(device.getDomain())
                && suggestedDomains.stream().noneMatch(d -> d.equalsIgnoreCase(device.getDomain()))) {
            throw exception(SPACE_PACKAGE_BINDING_CONFLICT, reqVO.getObjectId(), device.getDomain());
        }

        if (existing != null) {
            checkRevision(existing.getRevision(), reqVO.getExpectedRevision());
        }

        SpaceObjectBindingDO row = existing != null ? existing : new SpaceObjectBindingDO();
        row.setPackageId(reqVO.getPackageId());
        row.setObjectId(reqVO.getObjectId());
        row.setDeviceUid(object == null ? null : text(object, "device_uid"));
        row.setDeviceId(device.getId());
        row.setInstanceId(reqVO.getInstanceId() != null ? reqVO.getInstanceId() : device.getInstanceId());
        row.setEntityId(device.getEntityId());
        row.setDomain(device.getDomain());
        row.setFriendlyName(device.getFriendlyName());
        row.setMatchLevel("exact");
        row.setConfidence(BigDecimal.ONE);
        row.setGapsJson(null);
        row.setSource(StringUtils.hasText(reqVO.getSource()) ? reqVO.getSource() : "manual");
        row.setBindStatus(1);
        row.setRevision((existing == null ? 0 : existing.getRevision()) + 1);
        if (existing == null) {
            bindingMapper.insert(row);
        } else {
            bindingMapper.updateById(row);
        }
        return toRespVO(row);
    }

    @Override
    public void unbind(Long packageId, String objectId, Integer expectedRevision) {
        SpaceObjectBindingDO existing = bindingMapper.selectByPackageAndObject(packageId, objectId);
        if (existing == null) {
            return;
        }
        checkRevision(existing.getRevision(), expectedRevision);
        bindingMapper.deleteById(existing.getId());
    }

    @Override
    public List<SpaceBindingRespVO> listBindings(Long packageId) {
        List<SpaceObjectBindingDO> rows = bindingMapper.selectListByPackageId(packageId);
        List<SpaceBindingRespVO> result = new ArrayList<>(rows.size());
        rows.forEach(row -> result.add(toRespVO(row)));
        return result;
    }

    // ==================== 内部辅助 ====================

    private DeviceDO locateDevice(SpaceBindingSaveReqVO reqVO) {
        if (reqVO.getDeviceId() != null) {
            return deviceMapper.selectById(reqVO.getDeviceId());
        }
        if (reqVO.getInstanceId() != null && StringUtils.hasText(reqVO.getEntityId())) {
            return deviceMapper.selectByInstanceIdAndEntityId(reqVO.getInstanceId(), reqVO.getEntityId());
        }
        return null;
    }

    private void checkRevision(Integer current, Integer expected) {
        if (expected != null && !current.equals(expected)) {
            throw exception(SPACE_PACKAGE_REVISION_CONFLICT);
        }
    }

    private JsonNode findManifestObject(SpacePackageDO pkg, String objectId) {
        JsonNode objects = JsonUtils.parseTree(pkg.getManifestJson()).path("objects");
        if (!objects.isArray()) {
            return null;
        }
        for (JsonNode object : objects) {
            if (objectId.equals(text(object, "object_id"))) {
                return object;
            }
        }
        return null;
    }

    private static String matchLevel(String uid, DeviceDO device) {
        if (!StringUtils.hasText(uid)) {
            return StringUtils.hasText(device.getEntityId()) ? "name" : null;
        }
        if (uid.equalsIgnoreCase(device.getEntityId())) {
            return "exact";
        }
        if (endsWithIgnoreCase(device.getEntityId(), uid) || uid.equalsIgnoreCase(device.getFriendlyName())) {
            return "uid";
        }
        if (contains(device.getEntityId(), uid.toLowerCase(Locale.ROOT))
                || contains(device.getFriendlyName(), uid.toLowerCase(Locale.ROOT))) {
            return "name";
        }
        return null;
    }

    private static BigDecimal confidence(String matchLevel) {
        return switch (matchLevel) {
            case "exact" -> BigDecimal.ONE;
            case "uid" -> new BigDecimal("0.80");
            case "name" -> new BigDecimal("0.60");
            default -> BigDecimal.ZERO;
        };
    }

    private static boolean matchesName(String uid, SpaceBindingProposeRespVO.Candidate candidate) {
        if (!StringUtils.hasText(uid)) {
            return true;
        }
        return uid.equalsIgnoreCase(candidate.getEntityId()) || uid.equalsIgnoreCase(candidate.getFriendlyName());
    }

    private static boolean contains(String text, String lowerNeedle) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(lowerNeedle);
    }

    private static boolean endsWithIgnoreCase(String text, String suffix) {
        return text != null && text.toLowerCase(Locale.ROOT).endsWith(suffix.toLowerCase(Locale.ROOT));
    }

    private static List<String> toStringList(JsonNode node) {
        List<String> list = new ArrayList<>();
        if (node.isArray()) {
            node.forEach(v -> {
                if (v.isTextual()) {
                    list.add(v.asText());
                }
            });
        }
        return list;
    }

    private static String text(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        JsonNode v = node.get(field);
        return v != null && !v.isNull() && v.isTextual() ? v.asText() : null;
    }

    private SpaceBindingRespVO toRespVO(SpaceObjectBindingDO row) {
        SpaceBindingRespVO resp = new SpaceBindingRespVO();
        resp.setId(row.getId());
        resp.setPackageId(row.getPackageId());
        resp.setObjectId(row.getObjectId());
        resp.setDeviceUid(row.getDeviceUid());
        resp.setDeviceId(row.getDeviceId());
        resp.setInstanceId(row.getInstanceId());
        resp.setEntityId(row.getEntityId());
        resp.setDomain(row.getDomain());
        resp.setFriendlyName(row.getFriendlyName());
        resp.setConfidence(row.getConfidence());
        resp.setSource(row.getSource());
        resp.setBindStatus(row.getBindStatus());
        resp.setRevision(row.getRevision());
        resp.setGaps(JsonUtils.parseMap(row.getGapsJson()));
        return resp;
    }
}
