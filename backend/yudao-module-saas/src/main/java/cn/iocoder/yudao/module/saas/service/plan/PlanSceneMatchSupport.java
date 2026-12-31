/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SceneDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.SceneMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 方案场景匹配
 *
 * <p>回答一个问题：<b>这套方案里，哪些场景是真的能演的、每条场景里哪些动作能落到点位上</b>。
 *
 * <p>客户分享页与方案交付册都要这个答案，而且必须一致：
 * 分享页把匹配上的动作播成动画，交付册把它们写成文字步骤。
 * 两处各写一套匹配规则，迟早出现「册子上写了 5 步、点开只动 3 盏灯」——
 * 而且不会报错，只有客户当场才发现。
 *
 * <p>所以规则收在这里，两边都调它。返回的是中立结构，各页面自己决定怎么用。
 */
@Slf4j
@Component
public class PlanSceneMatchSupport {

    /** 只有已发布的场景才可能被演：草稿态的动作还没核对过 */
    private static final int SCENE_PUBLISHED = 1;

    @Resource
    private DeviceMapper deviceMapper;

    @Resource
    private SceneMapper sceneMapper;

    /** 一条能落到点位上的动作 */
    public record MatchedAction(String entityId, String domain, String service,
                                int delayMs, Map<String, Object> data) {
    }

    /** 一个能演示的场景 */
    public record MatchedScene(Long id, String name, String category, String description,
                               List<MatchedAction> actions, int totalActions) {
        public int matchedActions() {
            return actions == null ? 0 : actions.size();
        }
    }

    /**
     * HA 实体 → 点位编号
     *
     * <p>只查本方案点位绑定的设备，不查全租户设备表 ——
     * 一个租户上千台设备，为了播几个动画拉全表不值当。
     */
    public Map<String, Long> entityItemMap(PlanDesignerRespVO plan) {
        Map<String, Long> result = new LinkedHashMap<>();
        if (plan == null || plan.getFloorplans() == null) {
            return result;
        }
        Set<Long> deviceIds = new LinkedHashSet<>();
        for (PlanDesignerRespVO.FloorplanVO floorplan : plan.getFloorplans()) {
            for (PlanDesignerRespVO.ItemVO item : floorplan.getItems()) {
                if (item.getDeviceId() != null) {
                    deviceIds.add(item.getDeviceId());
                }
            }
        }
        if (deviceIds.isEmpty()) {
            return result;
        }
        Map<Long, String> idToEntity = new LinkedHashMap<>();
        for (DeviceDO device : deviceMapper.selectBatchIds(deviceIds)) {
            if (StringUtils.hasText(device.getEntityId())) {
                idToEntity.put(device.getId(), device.getEntityId());
            }
        }
        if (idToEntity.isEmpty()) {
            return result;
        }
        for (PlanDesignerRespVO.FloorplanVO floorplan : plan.getFloorplans()) {
            for (PlanDesignerRespVO.ItemVO item : floorplan.getItems()) {
                String entityId = item.getDeviceId() == null ? null : idToEntity.get(item.getDeviceId());
                if (entityId != null) {
                    result.put(entityId, item.getId());
                }
            }
        }
        return result;
    }

    /**
     * 挑出本方案能演的场景
     *
     * <p><b>一条动作都匹配不上的场景整个不返回</b>。一个方案通常只覆盖几个房间，
     * 把全租户三十个场景都列出来，客户点开一半是「这个场景里没有你的设备」，比不列更糟。
     *
     * <p>匹配上的场景内，对不上的动作也剔掉 —— 播动画时它们本来就没地方落，
     * 写进交付册更是骗人。
     */
    public List<MatchedScene> matchScenes(Map<String, Long> entityItemMap) {
        List<MatchedScene> result = new ArrayList<>();
        if (entityItemMap == null || entityItemMap.isEmpty()) {
            return result;
        }
        List<SceneDO> scenes = sceneMapper.selectList(new LambdaQueryWrapperX<SceneDO>()
                .eq(SceneDO::getStatus, SCENE_PUBLISHED)
                .orderByAsc(SceneDO::getId));
        for (SceneDO scene : scenes) {
            List<MatchedAction> actions = parseActions(scene.getDefinition(), entityItemMap);
            if (actions.isEmpty()) {
                continue;
            }
            result.add(new MatchedScene(scene.getId(), scene.getName(), scene.getCategory(),
                    scene.getDescription(), actions, countRawActions(scene.getDefinition())));
        }
        return result;
    }

    /** 解析 actions，只留 entityId 能落到点位上的，并按 delayMs 排序（时间轴要按序播） */
    private List<MatchedAction> parseActions(String definition, Map<String, Long> entityItemMap) {
        List<MatchedAction> list = new ArrayList<>();
        JsonNode root = parseJson(definition);
        JsonNode actions = root == null ? null : root.get("actions");
        if (actions == null || !actions.isArray()) {
            return list;
        }
        for (JsonNode node : actions) {
            String entityId = text(node, "entityId");
            if (entityId == null || !entityItemMap.containsKey(entityId)) {
                continue;
            }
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
            list.add(new MatchedAction(entityId, text(node, "domain"), text(node, "service"),
                    delayMs, data));
        }
        list.sort(Comparator.comparingInt(MatchedAction::delayMs));
        return list;
    }

    /** 动作总数（含匹配不上的），用来说明「这个场景原本有几条」 */
    public int countRawActions(String definition) {
        JsonNode root = parseJson(definition);
        JsonNode actions = root == null ? null : root.get("actions");
        return actions != null && actions.isArray() ? actions.size() : 0;
    }

    private JsonNode parseJson(String json) {
        if (!StringUtils.hasText(json)) {
            return null;
        }
        try {
            return JsonUtils.parseTree(json);
        } catch (RuntimeException e) {
            log.warn("[scene-match] 场景 definition 不是合法 JSON，跳过：{}", e.getMessage());
            return null;
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v == null || v.isNull() ? null : v.asString();
    }
}
