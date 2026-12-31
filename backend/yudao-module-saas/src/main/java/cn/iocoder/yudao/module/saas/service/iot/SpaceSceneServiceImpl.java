/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceSceneActivateRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceSceneBindReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceSceneRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SceneDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpaceObjectBindingDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpacePackageDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpaceSceneBindingDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.SpaceObjectBindingMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.SpaceSceneBindingMapper;
import cn.iocoder.yudao.module.saas.service.iot.ha.HaEndpoint;
import cn.iocoder.yudao.module.saas.service.iot.ha.HaEndpointResolver;
import cn.iocoder.yudao.module.saas.service.iot.ha.HaServiceClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.*;

/**
 * 空间场景绑定服务实现（spec §5 / §6）
 */
@Slf4j
@Service
public class SpaceSceneServiceImpl implements SpaceSceneService {

    /** 场景激活单次调用预算（毫秒），与整体下发 60 秒预算对齐 */
    private static final int DISPATCH_BUDGET_MS = 60_000;

    @Resource
    private SpacePackageService spacePackageService;
    @Resource
    private SpaceSceneBindingMapper spaceSceneBindingMapper;
    @Resource
    private SpaceObjectBindingMapper bindingMapper;
    @Resource
    private DeviceMapper deviceMapper;
    @Resource
    private SceneService sceneService;
    @Resource
    private HaEndpointResolver endpointResolver;
    @Resource
    private HaServiceClient haServiceClient;

    @Override
    public List<SpaceSceneRespVO> listScenes(Long packageId) {
        SpacePackageDO pkg = spacePackageService.getPackage(packageId);
        JsonNode manifest = JsonUtils.parseTree(pkg.getManifestJson());
        JsonNode scenes = manifest.path("scenes");
        Map<String, SpaceSceneBindingDO> rowMap = new HashMap<>();
        spaceSceneBindingMapper.selectListByPackageId(packageId).forEach(row -> rowMap.put(row.getSceneKey(), row));

        // 对象绑定映射：用于计算场景未绑定对象（unmapped）
        Map<String, SpaceObjectBindingDO> objectBindingMap = new HashMap<>();
        Map<String, String> objectNameMap = new HashMap<>();
        bindingMapper.selectListByPackageId(packageId)
                .forEach(row -> objectBindingMap.put(row.getObjectId(), row));
        JsonNode objects = manifest.path("objects");
        if (objects.isArray()) {
            for (JsonNode object : objects) {
                String objectId = text(object, "object_id");
                if (objectId != null) {
                    objectNameMap.put(objectId, text(object, "name"));
                }
            }
        }

        List<SpaceSceneRespVO> result = new ArrayList<>();
        if (scenes.isArray()) {
            for (JsonNode scene : scenes) {
                String sceneKey = text(scene, "scene_key");
                if (sceneKey == null) {
                    continue;
                }
                SpaceSceneBindingDO row = rowMap.remove(sceneKey);
                result.add(buildRespVO(pkg.getId(), row, scene, objectBindingMap, objectNameMap));
            }
        }
        rowMap.values().forEach(row -> result.add(buildRespVO(pkg.getId(), row, null, objectBindingMap, objectNameMap)));
        return result;
    }

    @Override
    public SpaceSceneRespVO bindScene(SpaceSceneBindReqVO reqVO) {
        SpacePackageDO pkg = spacePackageService.getPackage(reqVO.getPackageId());
        JsonNode manifestScene = manifestScene(pkg, reqVO.getSceneKey());
        if (manifestScene == null) {
            throw exception(SPACE_PACKAGE_SCENE_ACTION_INVALID, "场景标识不存在于包 manifest：" + reqVO.getSceneKey());
        }

        SpaceSceneBindingDO existing = spaceSceneBindingMapper.selectByPackageAndSceneKey(reqVO.getPackageId(), reqVO.getSceneKey());
        if (existing != null && reqVO.getExpectedRevision() != null
                && !existing.getRevision().equals(reqVO.getExpectedRevision())) {
            throw exception(SPACE_PACKAGE_REVISION_CONFLICT);
        }

        boolean unbind = reqVO.getSceneId() == null && !StringUtils.hasText(reqVO.getNativeEntityId());
        if (unbind) {
            if (existing != null) {
                spaceSceneBindingMapper.deleteById(existing.getId());
            }
            return buildRespVO(pkg.getId(), null, manifestScene, objectBindingMapOf(pkg.getId()), objectNameMapOf(pkg));
        }

        if (reqVO.getSceneId() != null) {
            SceneDO scene = sceneService.getScene(reqVO.getSceneId());
            if (scene == null) {
                throw exception(SPACE_PACKAGE_SCENE_ACTION_INVALID, "本地场景不存在：" + reqVO.getSceneId());
            }
        }
        String nativeEntityId = StringUtils.hasText(reqVO.getNativeEntityId()) ? reqVO.getNativeEntityId() : null;
        if (nativeEntityId != null) {
            if (!nativeEntityId.startsWith("scene.")) {
                throw exception(SPACE_PACKAGE_BINDING_CONFLICT, reqVO.getSceneKey(), nativeEntityId);
            }
            DeviceDO device = deviceMapper.selectByEntityId(nativeEntityId);
            if (device == null) {
                throw exception(SPACE_PACKAGE_BINDING_CONFLICT, reqVO.getSceneKey(), nativeEntityId);
            }
        }

        SpaceSceneBindingDO row = existing != null ? existing : new SpaceSceneBindingDO();
        row.setPackageId(pkg.getId());
        row.setSceneKey(reqVO.getSceneKey());
        row.setSceneId(reqVO.getSceneId());
        row.setNativeEntityId(nativeEntityId);
        row.setName(text(manifestScene, "name", "title", "label"));
        row.setActionCount(manifestScene.path("actions").isArray() ? manifestScene.path("actions").size() : null);
        row.setRevision((existing == null ? 0 : existing.getRevision()) + 1);
        if (existing == null) {
            spaceSceneBindingMapper.insert(row);
        } else {
            spaceSceneBindingMapper.updateById(row);
        }
        return buildRespVO(pkg.getId(), row, manifestScene, objectBindingMapOf(pkg.getId()), objectNameMapOf(pkg));
    }

    @Override
    public SpaceSceneActivateRespVO activateScene(Long packageId, String sceneKey, Long instanceId, Boolean dryRun) {
        SpacePackageDO pkg = spacePackageService.getPackage(packageId);
        SpaceSceneBindingDO binding = spaceSceneBindingMapper.selectByPackageAndSceneKey(packageId, sceneKey);
        JsonNode manifestScene = manifestScene(pkg, sceneKey);
        if (manifestScene == null) {
            throw exception(SPACE_PACKAGE_SCENE_ACTION_INVALID, "场景标识不存在于包 manifest：" + sceneKey);
        }

        boolean nativeChannel = binding != null && StringUtils.hasText(binding.getNativeEntityId());
        String channel = nativeChannel ? "native" : "derived";

        Long targetInstanceId = instanceId != null ? instanceId : pkg.getInstanceId();
        if (targetInstanceId == null) {
            throw exception(SPACE_PACKAGE_INSTANCE_REQUIRED);
        }
        HaEndpoint endpoint = endpointResolver.resolve(targetInstanceId);
        if (endpoint.baseUrl() != null && endpoint.baseUrl().startsWith("virtual://")) {
            throw exception(SPACE_PACKAGE_VIRTUAL_UNSUPPORTED);
        }

        SpaceSceneActivateRespVO resp = new SpaceSceneActivateRespVO();
        resp.setChannel(channel);
        boolean dry = Boolean.TRUE.equals(dryRun);

        if (nativeChannel) {
            resp.setTotalActions(1);
            SpaceSceneActivateRespVO.ActionResult result = new SpaceSceneActivateRespVO.ActionResult();
            result.setObjectId(sceneKey);
            result.setEntityId(binding.getNativeEntityId());
            result.setDomain("scene");
            result.setService("turn_on");
            boolean success = true;
            if (!dry) {
                HaServiceClient.HaCallResult call = haServiceClient.callService(
                        endpoint, "scene", "turn_on", binding.getNativeEntityId(), null, DISPATCH_BUDGET_MS);
                success = call.isSuccess();
                result.setError(call.getError());
                result.setHttpStatus(call.getHttpStatus());
            }
            result.setSuccess(success);
            resp.getResults().add(result);
        } else {
            JsonNode actions = manifestScene.path("actions");
            int total = actions.isArray() ? actions.size() : 0;
            resp.setTotalActions(total);
            if (actions.isArray()) {
                for (JsonNode action : actions) {
                    String objectId = text(action, "object_id");
                    SpaceObjectBindingDO bindingRow = bindingMapper.selectByPackageAndObject(packageId, objectId);
                    if (bindingRow == null) {
                        resp.getUnmapped().add(objectId);
                        continue;
                    }
                    DeviceDO device = deviceMapper.selectById(bindingRow.getDeviceId());
                    SpaceSceneActivateRespVO.ActionResult result = new SpaceSceneActivateRespVO.ActionResult();
                    result.setObjectId(objectId);
                    result.setEntityId(device != null ? device.getEntityId() : bindingRow.getEntityId());
                    result.setDomain(device != null ? device.getDomain() : bindingRow.getDomain());

                    ActionPlan plan = mapAction(result.getDomain(), action.path("params"));
                    result.setService(plan.service());
                    if (plan.error() != null) {
                        result.setSuccess(false);
                        result.setError(plan.error());
                        result.setHttpStatus(0);
                        resp.getResults().add(result);
                        continue;
                    }
                    boolean success = true;
                    if (!dry) {
                        HaServiceClient.HaCallResult call = haServiceClient.callService(
                                endpoint, result.getDomain(), plan.service(), result.getEntityId(),
                                plan.data(), DISPATCH_BUDGET_MS);
                        success = call.isSuccess();
                        result.setError(call.getError());
                        result.setHttpStatus(call.getHttpStatus());
                    }
                    result.setSuccess(success);
                    resp.getResults().add(result);
                }
            }
            if (total > 0 && resp.getResults().isEmpty()) {
                throw exception(SPACE_PACKAGE_SCENE_ACTION_INVALID, "场景动作对应的设备均未绑定，无可执行动作");
            }
        }

        long success = resp.getResults().stream().filter(SpaceSceneActivateRespVO.ActionResult::getSuccess).count();
        resp.setSuccessActions((int) success);
        resp.setFailedActions(resp.getResults().size() - (int) success);
        return resp;
    }

    // ==================== 内部辅助 ====================

    /** 派生动作 → HA 服务与参数（spec §6）；不支持的域 / 参数返回 error */
    private ActionPlan mapAction(String domain, JsonNode params) {
        ObjectNode data = JsonUtils.getObjectMapper().createObjectNode();
        if (domain == null) {
            return new ActionPlan(null, null, "不支持的设备域");
        }
        Boolean on = bool(params, "on");
        switch (domain) {
            case "light" -> {
                if (Boolean.FALSE.equals(on)) {
                    return new ActionPlan("turn_off", null, null);
                }
                if (params.path("brightness").isNumber()) {
                    data.put("brightness_pct", params.path("brightness").asInt());
                }
                if (params.path("color_temp").isNumber()) {
                    int kelvin = params.path("color_temp").asInt();
                    if (kelvin >= 1000) {
                        data.put("color_temp_kelvin", kelvin);
                    } else {
                        data.put("color_temp", kelvin);
                    }
                }
                return new ActionPlan("turn_on", data, null);
            }
            case "switch" -> {
                return new ActionPlan(Boolean.FALSE.equals(on) ? "turn_off" : "turn_on", null, null);
            }
            case "climate" -> {
                if (Boolean.FALSE.equals(on)) {
                    return new ActionPlan("turn_off", null, null);
                }
                if (params.path("temperature").isNumber()) {
                    data.put("temperature", params.path("temperature").asDouble());
                    return new ActionPlan("set_temperature", data, null);
                }
                if (params.has("hvac_mode")) {
                    data.put("hvac_mode", text(params, "hvac_mode"));
                    return new ActionPlan("set_hvac_mode", data, null);
                }
                return new ActionPlan("turn_on", data, null);
            }
            case "cover" -> {
                JsonNode open = params.path("open");
                if (open.isNumber()) {
                    int position = open.asInt();
                    if (position >= 100) {
                        return new ActionPlan("open_cover", null, null);
                    }
                    if (position <= 0) {
                        return new ActionPlan("close_cover", null, null);
                    }
                    data.put("position", position);
                    return new ActionPlan("set_cover_position", data, null);
                }
                if (Boolean.FALSE.equals(on)) {
                    return new ActionPlan("close_cover", null, null);
                }
                return new ActionPlan("open_cover", null, null);
            }
            case "media_player" -> {
                if (Boolean.FALSE.equals(on)) {
                    return new ActionPlan("turn_off", null, null);
                }
                if (params.path("volume").isNumber()) {
                    data.put("volume_level", params.path("volume").asDouble() / 100.0);
                    return new ActionPlan("volume_set", data, null);
                }
                return new ActionPlan("turn_on", data, null);
            }
            case "fan" -> {
                if (Boolean.FALSE.equals(on)) {
                    return new ActionPlan("turn_off", null, null);
                }
                if (params.path("mode").isNumber() || params.path("brightness").isNumber()) {
                    int percentage = params.path("mode").isNumber() ? params.path("mode").asInt()
                            : params.path("brightness").asInt();
                    data.put("percentage", percentage);
                    return new ActionPlan("set_percentage", data, null);
                }
                return new ActionPlan("turn_on", data, null);
            }
            case "lock" -> {
                Boolean locked = bool(params, "locked");
                if (locked == null) {
                    return new ActionPlan(null, null, "锁动作缺少 locked 参数");
                }
                return new ActionPlan(Boolean.TRUE.equals(locked) ? "lock" : "unlock", null, null);
            }
            case "humidifier" -> {
                if (Boolean.FALSE.equals(on)) {
                    return new ActionPlan("turn_off", null, null);
                }
                if (params.path("mode").isNumber()) {
                    data.put("humidity", params.path("mode").asInt());
                    return new ActionPlan("set_humidity", data, null);
                }
                return new ActionPlan("turn_on", data, null);
            }
            case "water_heater" -> {
                if (Boolean.FALSE.equals(on)) {
                    return new ActionPlan("turn_off", null, null);
                }
                if (params.path("temperature").isNumber()) {
                    data.put("temperature", params.path("temperature").asDouble());
                    return new ActionPlan("set_temperature", data, null);
                }
                return new ActionPlan("turn_on", data, null);
            }
            case "vacuum" -> {
                return new ActionPlan(Boolean.FALSE.equals(on) ? "return_to_base" : "start", null, null);
            }
            case "sensor", "binary_sensor" -> {
                return new ActionPlan(null, null, "只读传感器不可下发");
            }
            default -> {
                return new ActionPlan(null, null, "不支持的设备域/动作：" + domain);
            }
        }
    }

    private record ActionPlan(String service, ObjectNode data, String error) {
    }

    private JsonNode manifestScene(SpacePackageDO pkg, String sceneKey) {
        JsonNode scenes = JsonUtils.parseTree(pkg.getManifestJson()).path("scenes");
        if (!scenes.isArray()) {
            return null;
        }
        for (JsonNode scene : scenes) {
            if (sceneKey.equals(text(scene, "scene_key"))) {
                return scene;
            }
        }
        return null;
    }

    private static Boolean bool(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        JsonNode v = node.get(field);
        if (v == null || v.isNull()) {
            return null;
        }
        return v.isBoolean() ? v.asBoolean() : Boolean.parseBoolean(v.asText());
    }

    private Map<String, SpaceObjectBindingDO> objectBindingMapOf(Long packageId) {
        Map<String, SpaceObjectBindingDO> map = new HashMap<>();
        bindingMapper.selectListByPackageId(packageId).forEach(row -> map.put(row.getObjectId(), row));
        return map;
    }

    private Map<String, String> objectNameMapOf(SpacePackageDO pkg) {
        Map<String, String> map = new HashMap<>();
        JsonNode objects = JsonUtils.parseTree(pkg.getManifestJson()).path("objects");
        if (objects.isArray()) {
            for (JsonNode object : objects) {
                String objectId = text(object, "object_id");
                if (objectId != null) {
                    map.put(objectId, text(object, "name"));
                }
            }
        }
        return map;
    }

    private SpaceSceneRespVO buildRespVO(Long packageId, SpaceSceneBindingDO row, JsonNode sceneJson,
                                         Map<String, SpaceObjectBindingDO> objectBindingMap,
                                         Map<String, String> objectNameMap) {
        SpaceSceneRespVO resp = new SpaceSceneRespVO();
        resp.setPackageId(packageId);
        String sceneKey = row != null ? row.getSceneKey() : text(sceneJson, "scene_key");
        resp.setSceneKey(sceneKey);

        boolean bound = row != null && (row.getSceneId() != null || StringUtils.hasText(row.getNativeEntityId()));
        if (row != null) {
            resp.setId(row.getId());
            resp.setSceneId(row.getSceneId());
            resp.setNativeEntityId(row.getNativeEntityId());
            resp.setName(row.getName());
            resp.setActionCount(row.getActionCount());
            resp.setRevision(row.getRevision());
        } else {
            resp.setRevision(0);
        }
        resp.setBound(bound);

        SpaceSceneRespVO.Binding binding = null;
        if (bound) {
            binding = new SpaceSceneRespVO.Binding();
            binding.setSceneId(row.getSceneId());
            binding.setNativeEntityId(row.getNativeEntityId());
            binding.setRevision(row.getRevision());
        }
        resp.setBinding(binding);

        if (sceneJson != null) {
            if (resp.getName() == null) {
                resp.setName(text(sceneJson, "name", "title", "label"));
            }
            resp.setNativeTarget(text(sceneJson, "native_target"));
            JsonNode actions = sceneJson.path("actions");
            if (actions.isArray()) {
                if (resp.getActionCount() == null) {
                    resp.setActionCount(actions.size());
                }
                resp.setActions(JsonUtils.convertObject(actions, new TypeReference<List<Map<String, Object>>>() {}));
                List<Map<String, Object>> unmapped = new ArrayList<>();
                for (JsonNode action : actions) {
                    String objectId = text(action, "object_id");
                    if (objectId != null && !objectBindingMap.containsKey(objectId)) {
                        Map<String, Object> unmappedItem = new HashMap<>();
                        unmappedItem.put("objectId", objectId);
                        unmappedItem.put("name", objectNameMap.get(objectId));
                        unmapped.add(unmappedItem);
                    }
                }
                resp.setUnmapped(unmapped);
            }
        }
        return resp;
    }

    private static String text(JsonNode node, String... fields) {
        for (String field : fields) {
            if (node == null) {
                return null;
            }
            JsonNode v = node.get(field);
            if (v != null && !v.isNull() && v.isTextual()) {
                return v.asText();
            }
        }
        return null;
    }
}
