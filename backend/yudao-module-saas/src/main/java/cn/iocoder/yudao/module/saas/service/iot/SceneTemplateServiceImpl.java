/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.ScenePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SceneSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SceneDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SceneTemplateDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.SceneTemplateMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 场景模板服务实现
 *
 * <b>核心难点是「room 选择器 → 真实实体」这一步</b>
 *   模板里不能写死 entityId（换项目就全废），只写「客厅的灯」这种描述。
 *   应用时按项目的设备清单解析：
 *     room = "*"    → 该项目全部同 domain 设备
 *     room = "客厅" → room_name 含「客厅」的第一台同 domain 设备
 *   匹配不上不静默跳过 —— 静默跳过会做出一个「看着有 8 个动作、实际只执行 3 个」的场景，
 *   客户以为设好了，实际每次都不对。
 */
@Slf4j
@Service
@Validated
public class SceneTemplateServiceImpl implements SceneTemplateService {

    /** 一个模板最多展开多少条动作：全屋 50 台灯 × 10 个模板 = 500 条，够用且能兜住异常数据 */
    private static final int MAX_ACTIONS = 200;

    @Resource
    private SceneTemplateMapper sceneTemplateMapper;
    @Resource
    private DeviceMapper deviceMapper;
    @Resource
    private SceneService sceneService;

    @Override
    public List<SceneTemplateDO> listVisibleTemplates() {
        Long tenantId = TenantContextHolder.getTenantId();
        // 平台级模板 tenant_id=0 会被租户拦截器过滤掉，必须忽略租户后再手写条件
        return TenantUtils.executeIgnore(() -> sceneTemplateMapper.selectVisible(tenantId));
    }

    @Override
    public Long applyToProject(Long templateId, Long projectId) {
        SceneTemplateDO template = getTemplate(templateId);
        List<DeviceDO> devices = listProjectDevices(projectId);
        if (devices.isEmpty()) {
            throw invalidParamException(
                    "该项目还没有任何设备，无法应用场景模板。先到「设备管理」把设备绑定到项目上");
        }

        List<Map<String, Object>> actions = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        resolveActions(template.getActionsJson(), devices, actions, missing);

        if (actions.isEmpty()) {
            throw invalidParamException("模板里的动作在该项目一台设备都匹配不上：" + String.join("；", missing));
        }

        SceneSaveReqVO reqVO = new SceneSaveReqVO();
        reqVO.setName(uniqueSceneName(template.getName(), projectId));
        reqVO.setCategory(template.getCategory());
        reqVO.setDescription(buildDescription(template, actions.size(), missing));
        Map<String, Object> definition = new LinkedHashMap<>();
        definition.put("actions", actions);
        reqVO.setDefinition(JsonUtils.toJsonString(definition));
        // 建出来是草稿：绑定关系要人工确认过才发布，避免「一键生成一堆错场景」
        return sceneService.createScene(reqVO);
    }

    @Override
    public Map<String, Object> previewApply(Long templateId, Long projectId) {
        SceneTemplateDO template = getTemplate(templateId);
        List<DeviceDO> devices = listProjectDevices(projectId);

        List<Map<String, Object>> matched = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        List<Map<String, Object>> actions = new ArrayList<>();
        resolveActions(template.getActionsJson(), devices, actions, missing);

        for (Map<String, Object> action : actions) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("delayMs", action.get("delayMs"));
            row.put("domain", action.get("domain"));
            row.put("service", action.get("service"));
            row.put("entityId", action.get("entityId"));
            row.put("name", nameOf(devices, String.valueOf(action.get("entityId"))));
            matched.add(row);
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("deviceCount", devices.size());
        summary.put("actionCount", actions.size());
        summary.put("missingCount", missing.size());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("template", template.getName());
        result.put("matched", matched);
        result.put("missing", missing);
        result.put("summary", summary);
        return result;
    }

    // ==================== 解析 ====================

    /**
     * 把模板动作展开成真实动作
     *
     * @param actionsJson 模板配方
     * @param devices     项目设备
     * @param out         展开结果（真实 entityId）
     * @param missing     匹配不上的动作说明（人话）
     */
    @SuppressWarnings("unchecked")
    private void resolveActions(String actionsJson, List<DeviceDO> devices,
                                List<Map<String, Object>> out, List<String> missing) {
        List<Map<String, Object>> raw;
        try {
            Map<String, Object> root = JsonUtils.parseObject(actionsJson, Map.class);
            Object list = root == null ? null : root.get("actions");
            raw = list instanceof List<?> l ? (List<Map<String, Object>>) l : List.of();
        } catch (Exception e) {
            throw invalidParamException("模板动作格式损坏，请联系管理员：" + e.getMessage());
        }

        // 同一 entityId 只保留最后一条动作。
        // 一个实体被两条动作先后操作时，最终状态由「后到的那条」决定 ——
        // 保留两条只会让场景里出现互相打架的指令（实测遇到过两台 device 记录指向同一 entity，
        // 结果「玄关灯 200 亮度」紧跟「客厅灯 230 亮度」都打在同一个实体上）。
        Map<String, Integer> lastIndexOf = new LinkedHashMap<>();

        for (Map<String, Object> action : raw) {
            if (out.size() >= MAX_ACTIONS) {
                log.warn("[resolveActions] 动作数超过上限 {}，后续忽略", MAX_ACTIONS);
                break;
            }
            String domain = text(action.get("domain"));
            String service = text(action.get("service"));
            String room = text(action.get("room"));
            if (domain.isBlank() || service.isBlank()) {
                continue;
            }

            List<DeviceDO> hits = matchDevices(devices, domain, room);
            if (hits.isEmpty()) {
                // 说清「缺什么样的设备」，不要只说「没找到」
                missing.add(describeMissing(domain, room));
                continue;
            }
            for (DeviceDO device : hits) {
                if (out.size() >= MAX_ACTIONS) {
                    break;
                }
                Map<String, Object> one = new LinkedHashMap<>();
                one.put("entityId", device.getEntityId());
                one.put("domain", domain);
                one.put("service", service);
                one.put("delayMs", action.getOrDefault("delayMs", 0));
                one.put("data", action.getOrDefault("data", Map.of()));
                String key = device.getEntityId();
                Integer prev = lastIndexOf.get(key);
                if (prev != null) {
                    // 后到的覆盖先到的：把先到那条标记为待删
                    out.set(prev, null);
                    log.info("[resolveActions] 实体 {} 被重复操作，只保留最后一条", key);
                }
                lastIndexOf.put(key, out.size());
                out.add(one);
            }
        }
        out.removeIf(java.util.Objects::isNull);
    }

    /** room 选择器 → 设备列表 */
    private List<DeviceDO> matchDevices(List<DeviceDO> devices, String domain, String room) {
        List<DeviceDO> sameDomain = devices.stream()
                .filter(d -> domain.equals(d.getDomain()))
                .toList();
        boolean wholeHouse = room.isBlank() || "*".equals(room);
        if (wholeHouse) {
            return sameDomain;
        }
        // 房间名模糊匹配：「主卧」要能命中「主卧」「主卧室」「主卧(东)」
        for (DeviceDO device : sameDomain) {
            String name = device.getRoomName();
            if (name != null && name.contains(room)) {
                return List.of(device);
            }
        }
        return List.of();
    }

    private static String describeMissing(String domain, String room) {
        String what = switch (domain) {
            case "light" -> "灯";
            case "cover" -> "窗帘电机";
            case "climate" -> "空调";
            case "switch" -> "开关";
            case "alarm_control_panel" -> "安防面板";
            default -> domain;
        };
        String where = (room == null || room.isBlank() || "*".equals(room)) ? "全屋" : room;
        return where + "没有可用的" + what;
    }

    private static String nameOf(List<DeviceDO> devices, String entityId) {
        for (DeviceDO device : devices) {
            if (entityId.equals(device.getEntityId())) {
                return device.getFriendlyName() == null ? entityId : device.getFriendlyName();
            }
        }
        return entityId;
    }

    // ==================== 杂项 ====================

    private SceneTemplateDO getTemplate(Long templateId) {
        Long tenantId = TenantContextHolder.getTenantId();
        SceneTemplateDO template = TenantUtils.executeIgnore(() -> {
            List<SceneTemplateDO> list = sceneTemplateMapper.selectVisible(tenantId);
            return list.stream().filter(t -> t.getId().equals(templateId)).findFirst().orElse(null);
        });
        if (template == null) {
            throw invalidParamException("场景模板不存在或已停用");
        }
        return template;
    }

    private List<DeviceDO> listProjectDevices(Long projectId) {
        if (projectId == null) {
            throw invalidParamException("项目编号不能为空");
        }
        return deviceMapper.selectList(new LambdaQueryWrapper<DeviceDO>()
                .eq(DeviceDO::getProjectId, projectId));
    }

    /**
     * 场景名同租户唯一，重名会被数据库唯一索引拒绝。
     * 这里加序号避让，而不是让用户自己改 —— 他刚从模板点过来，不该被「名字重复」拦一道。
     */
    private String uniqueSceneName(String base, Long projectId) {
        String candidate = base;
        int seq = 2;
        while (sceneNameExists(candidate) && seq <= 20) {
            candidate = base + "-" + seq;
            seq++;
        }
        return candidate;
    }

    /** 同名场景是否已存在（同租户内 name 有唯一索引，重名会直接插不进去） */
    private boolean sceneNameExists(String name) {
        ScenePageReqVO reqVO = new ScenePageReqVO();
        reqVO.setName(name);
        reqVO.setPageNo(1);
        reqVO.setPageSize(1);
        PageResult<SceneDO> page = sceneService.getScenePage(reqVO);
        return page != null && page.getTotal() > 0;
    }

    private static String buildDescription(SceneTemplateDO template, int actionCount, List<String> missing) {
        StringBuilder sb = new StringBuilder();
        if (template.getDescription() != null) {
            sb.append(template.getDescription());
        }
        sb.append("（由模板生成，").append(actionCount).append(" 条动作）");
        if (!missing.isEmpty()) {
            sb.append("。未匹配：").append(String.join("；", missing));
        }
        return sb.toString();
    }

    private static String text(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }
}
