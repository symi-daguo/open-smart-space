/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.ScenePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.ScenePreviewReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SceneRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SceneSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SceneDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DispatchMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.SceneMapper;
import cn.iocoder.yudao.module.saas.service.iot.trigger.TriggerCondition;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.BooleanNode;
import tools.jackson.databind.node.DoubleNode;
import tools.jackson.databind.node.LongNode;
import tools.jackson.databind.node.NullNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.node.StringNode;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.*;

/**
 * 场景模板 Service 实现
 *
 * 三个值得先说清楚的设计点：
 *
 * 1）动作放一个 jsonb（definition），不建子表。
 *    动作永远整存整取，没有独立生命周期；而「下发时到底发了什么」需要一份快照，
 *    jsonb 整块复制正好就是快照，比子表 + 版本号简单得多。
 *
 * 2）变量替换用「JSON 树遍历」而不是字符串 replace。
 *    字符串替换会把 "{{brightness}}" 变成 "150"（带引号的字符串），HA 收到字符串亮度会直接 400；
 *    走树遍历可以保留类型：占位符独占一个值时，数字变数字、布尔变布尔、字符串才带引号。
 *
 * 3）预览与下发共用 {@link #resolvePayload}。
 *    预览结果就是实际下发内容，不存在「预览好好的、发出去不一样」这种情况。
 */
@Service
@Validated
@Slf4j
public class SceneServiceImpl implements SceneService {

    /** 场景状态 */
    private static final int SCENE_DRAFT = 0;
    private static final int SCENE_PUBLISHED = 1;
    private static final int SCENE_DISABLED = 2;
    /** 下发状态（统计用） */
    private static final int DISPATCH_SUCCESS = 2;
    private static final int DISPATCH_PARTIAL_FAILED = 3;
    private static final int DISPATCH_ALL_FAILED = 4;

    private static final String CATEGORY_CUSTOM = "自定义";
    /** 允许的分类，顺序即前端下拉/图表的展示顺序 */
    /**
     * 场景分类白名单。
     *
     * 0.3.11 从 6 个扩到 11 个：原来只有「回家/离家/观影/睡眠/会客/自定义」，
     * 而行业标配场景有 10 套，导致「就餐/起夜/晨起/安防/全屋关闭」全挤进「自定义」——
     * 统计报表上一半场景分不出来，等于这个维度废了。
     * 分类只是给展示与统计用的标签，加几个没有副作用。
     */
    private static final List<String> CATEGORIES = List.of(
            "回家", "离家", "观影", "就餐", "睡眠", "起夜", "会客", "晨起", "安防", "全屋", CATEGORY_CUSTOM);

    /** 整个值就是一个占位符："{{brightness}}" */
    private static final Pattern PLACEHOLDER_ONLY = Pattern.compile("^\\{\\{\\s*([A-Za-z0-9_.\\-]+)\\s*}}$");
    /** 值里嵌着占位符，例如 "pos-{{index}}" */
    private static final Pattern PLACEHOLDER_INSIDE = Pattern.compile("\\{\\{\\s*([A-Za-z0-9_.\\-]+)\\s*}}");

    private static final int STATISTICS_DAYS = 7;

    @Resource
    private SceneMapper sceneMapper;
    @Resource
    private DispatchMapper dispatchMapper;
    @Resource
    private DeviceMapper deviceMapper;
    @Resource
    private InstanceGrantService instanceGrantService;

    // ==================== 写 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createScene(SceneSaveReqVO createReqVO) {
        validateSceneForSave(createReqVO);
        String name = createReqVO.getName().trim();
        validateNameUnique(name, null);

        SceneDO scene = new SceneDO();
        scene.setName(name);
        scene.setCategory(normalizeCategory(createReqVO.getCategory()));
        scene.setDescription(nullToEmpty(createReqVO.getDescription()));
        scene.setDefinition(createReqVO.getDefinition());
        // 变量定义为空时统一存 "{}"：jsonb 不收空串，而 null 会让「清空变量」这件事在更新时失效
        scene.setVariables(StringUtils.hasText(createReqVO.getVariables()) ? createReqVO.getVariables() : "{}");
        // 新建一律草稿：发布是独立动作，避免「一不小心就发出去了」
        scene.setStatus(SCENE_DRAFT);
        // 触发条件与冷却：空触发 = 只能手动下发
        scene.setTrigger(StringUtils.hasText(createReqVO.getTrigger()) ? createReqVO.getTrigger() : null);
        scene.setCooldownSeconds(normalizeCooldown(createReqVO.getCooldownSeconds()));
        sceneMapper.insert(scene);
        return scene.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateScene(SceneSaveReqVO updateReqVO) {
        SceneDO old = getScene(updateReqVO.getId());
        validateSceneForSave(updateReqVO);
        String name = updateReqVO.getName().trim();
        validateNameUnique(name, updateReqVO.getId());

        SceneDO updateObj = new SceneDO();
        updateObj.setId(old.getId());
        updateObj.setName(name);
        updateObj.setCategory(normalizeCategory(updateReqVO.getCategory()));
        // 用空串而不是 null：updateById 默认忽略 null 字段，置空清不掉说明文字
        updateObj.setDescription(nullToEmpty(updateReqVO.getDescription()));
        updateObj.setDefinition(updateReqVO.getDefinition());
        updateObj.setVariables(StringUtils.hasText(updateReqVO.getVariables()) ? updateReqVO.getVariables() : "{}");
        updateObj.setCooldownSeconds(normalizeCooldown(updateReqVO.getCooldownSeconds()));
        // 不给 status 赋值 —— 已发布的场景改内容不应顺带改变发布状态
        //
        // trigger 是 jsonb，为什么要分两种写法：
        //   非空 → 走实体字段，才会用上 JsonbTypeHandler（PGobject jsonb）；
        //   清空 → wrapper.set(..., null) / setSql 显式写 NULL，
        //          因为 updateById 会跳过 null 字段，「清空触发条件」这件事永远生效不了。
        LambdaUpdateWrapper<SceneDO> wrapper = new LambdaUpdateWrapper<SceneDO>()
                .eq(SceneDO::getId, old.getId());
        if (StringUtils.hasText(updateReqVO.getTrigger())) {
            updateObj.setTrigger(updateReqVO.getTrigger());
        } else {
            // 直接写 SQL 片段而不是 set(column, null)：
            // jsonb 列对参数类型敏感，字面量 NULL 是唯一不会踩到「varchar → jsonb」的写法
            wrapper.setSql("\"trigger\" = NULL");
        }
        sceneMapper.update(updateObj, wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteScene(Long id) {
        SceneDO scene = getScene(id);
        // 已发布/已停用的场景一律不删：下发记录里的 sceneId 指过来还要能查到名字，
        // 业务上想「下线」用停用，不要用删除
        if (!Integer.valueOf(SCENE_DRAFT).equals(scene.getStatus())) {
            throw exception(SCENE_PUBLISHED_CANNOT_DELETE);
        }
        sceneMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void publishScene(Long id) {
        SceneDO scene = getScene(id);
        if (Integer.valueOf(SCENE_PUBLISHED).equals(scene.getStatus())) {
            throw exception(SCENE_STATUS_INVALID, "场景已经是已发布状态");
        }
        // 发布前再校验一次动作：草稿可以存半成品，但发出去的东西必须完整
        parseActions(scene.getDefinition());
        // 自动触发场景会绑定一台 HA 实例；发布人至少要有该实例的查看权，
        // 否则等于「看不到这台设备，却能把它挂进自动流程里」
        validateTriggerInstanceGrant(scene);
        updateStatus(id, SCENE_PUBLISHED);
    }

    /**
     * 校验自动触发场景关联实例的归属
     *
     * 触发条件里的 instanceId 优先；没填就按 entityId 到当前租户的设备库反查。
     * 反查不到（设备还没同步）时不阻断 —— 保存阶段已校验格式，这里只补归属。
     */
    private void validateTriggerInstanceGrant(SceneDO scene) {
        if (!StringUtils.hasText(scene.getTrigger())) {
            return;
        }
        TriggerCondition condition = TriggerCondition.parseQuietly(scene.getTrigger());
        if (condition == null) {
            return;
        }
        Long instanceId = condition.getInstanceId();
        if (instanceId == null && StringUtils.hasText(condition.getEntityId())) {
            List<DeviceDO> devices = deviceMapper.selectList(new LambdaQueryWrapperX<DeviceDO>()
                    .eq(DeviceDO::getEntityId, condition.getEntityId())
                    .last("LIMIT 1"));
            if (!devices.isEmpty()) {
                instanceId = devices.get(0).getInstanceId();
            }
        }
        if (instanceId == null) {
            return;
        }
        if (!instanceGrantService.canAccess(SecurityFrameworkUtils.getLoginUserId(), instanceId)) {
            throw exception(GRANT_NO_ACCESS);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void disableScene(Long id) {
        SceneDO scene = getScene(id);
        if (!Integer.valueOf(SCENE_PUBLISHED).equals(scene.getStatus())) {
            throw exception(SCENE_STATUS_INVALID, "只有已发布的场景才能停用");
        }
        updateStatus(id, SCENE_DISABLED);
    }

    private void updateStatus(Long id, int status) {
        SceneDO updateObj = new SceneDO();
        updateObj.setId(id);
        updateObj.setStatus(status);
        sceneMapper.updateById(updateObj);
    }

    // ==================== 读 ====================

    @Override
    public SceneDO getScene(Long id) {
        if (id == null) {
            throw exception(SCENE_NOT_EXISTS);
        }
        SceneDO scene = sceneMapper.selectById(id);
        if (scene == null) {
            throw exception(SCENE_NOT_EXISTS);
        }
        return scene;
    }

    @Override
    public PageResult<SceneDO> getScenePage(ScenePageReqVO pageReqVO) {
        return sceneMapper.selectPage(pageReqVO);
    }

    @Override
    public SceneDO validateSceneDispatchable(Long sceneId) {
        SceneDO scene = getScene(sceneId);
        // 草稿/已停用都能预览，但不能下发：停用是「这个场景暂时不要用」的显式表达
        if (!Integer.valueOf(SCENE_PUBLISHED).equals(scene.getStatus())) {
            throw exception(SCENE_NOT_PUBLISHED);
        }
        return scene;
    }

    @Override
    public SceneRespVO preview(ScenePreviewReqVO reqVO) {
        SceneDO scene = getScene(reqVO.getId());
        Map<String, Object> variables = buildEffectiveVariables(scene, reqVO.getVars());

        JsonNode resolved = resolvePayload(scene, variables);
        String payload = JsonUtils.toJsonString(resolved);

        SceneRespVO resp = buildRespVO(scene);
        resp.setPayload(payload);
        resp.setActions(JsonUtils.convertObject(resolved.get("actions"),
                new TypeReference<List<Map<String, Object>>>() {}));
        resp.setResolvedVariables(variables);
        return resp;
    }

    @Override
    public SceneRespVO.StatisticsRespVO getStatistics() {
        List<SceneDO> scenes = sceneMapper.selectListForStatistics();

        SceneRespVO.StatisticsRespVO resp = new SceneRespVO.StatisticsRespVO();
        Map<String, Integer> categoryCounts = new LinkedHashMap<>();
        // 先按固定顺序铺好已知分类，保证前端图表颜色/顺序稳定
        CATEGORIES.forEach(category -> categoryCounts.put(category, 0));
        int published = 0;
        int draft = 0;
        for (SceneDO scene : scenes) {
            String category = StringUtils.hasText(scene.getCategory()) ? scene.getCategory() : CATEGORY_CUSTOM;
            categoryCounts.merge(category, 1, Integer::sum);
            if (Integer.valueOf(SCENE_PUBLISHED).equals(scene.getStatus())) {
                published++;
            } else if (Integer.valueOf(SCENE_DRAFT).equals(scene.getStatus())) {
                draft++;
            }
        }
        List<SceneRespVO.StatisticsRespVO.CategoryCountVO> counts = new ArrayList<>();
        categoryCounts.forEach((category, count) -> {
            // 用不到的分类不占位置，图里只出现真实存在的分类
            if (count == 0) {
                return;
            }
            SceneRespVO.StatisticsRespVO.CategoryCountVO item = new SceneRespVO.StatisticsRespVO.CategoryCountVO();
            item.setCategory(category);
            item.setCount(count);
            counts.add(item);
        });
        resp.setCategoryCounts(counts);
        resp.setTotalScenes(scenes.size());
        resp.setPublishedScenes(published);
        resp.setDraftScenes(draft);

        LocalDateTime since = LocalDateTime.now().minusDays(STATISTICS_DAYS);
        Long success = dispatchMapper.selectCountByStatusesSince(List.of(DISPATCH_SUCCESS), since);
        Long failed = dispatchMapper.selectCountByStatusesSince(
                List.of(DISPATCH_PARTIAL_FAILED, DISPATCH_ALL_FAILED), since);
        Long total = dispatchMapper.selectCountByStatusesSince(
                List.of(0, 1, DISPATCH_SUCCESS, DISPATCH_PARTIAL_FAILED, DISPATCH_ALL_FAILED), since);
        resp.setDispatchSuccess7d(success == null ? 0 : success.intValue());
        resp.setDispatchFailed7d(failed == null ? 0 : failed.intValue());
        resp.setDispatchTotal7d(total == null ? 0 : total.intValue());
        return resp;
    }

    @Override
    public SceneRespVO buildRespVO(SceneDO scene) {
        SceneRespVO resp = BeanUtils.toBean(scene, SceneRespVO.class);
        fillActionCount(resp);
        return resp;
    }

    @Override
    public void fillActionCount(SceneRespVO respVO) {
        if (respVO == null) {
            return;
        }
        try {
            respVO.setActionCount(parseActions(respVO.getDefinition()).size());
        } catch (Exception e) {
            // 列表页不该因为某条历史数据的 JSON 坏了整页报错，计数给 0 即可
            respVO.setActionCount(0);
        }
    }

    // ==================== 变量替换 ====================

    /**
     * 算出这次真正生效的变量值：变量定义的 default 打底，调用方传的覆盖
     */
    private Map<String, Object> buildEffectiveVariables(SceneDO scene, String varsJson) {
        Map<String, Object> effective = new LinkedHashMap<>();
        JsonNode definitions = parseJsonQuietly(scene.getVariables());
        if (definitions != null && definitions.isObject()) {
            definitions.properties().forEach(entry -> {
                JsonNode def = entry.getValue();
                if (def != null && def.isObject() && def.has("default") && !def.get("default").isNull()) {
                    effective.put(entry.getKey(), toJavaValue(def.get("default")));
                }
            });
        }
        if (StringUtils.hasText(varsJson)) {
            JsonNode provided;
            try {
                provided = JsonUtils.parseTree(varsJson);
            } catch (RuntimeException e) {
                throw exception(SCENE_VARIABLES_INVALID, "传入的变量不是合法 JSON");
            }
            if (provided == null || !provided.isObject()) {
                throw exception(SCENE_VARIABLES_INVALID, "变量必须是 JSON 对象，如 {\"brightness\":150}");
            }
            provided.properties().forEach(entry -> {
                if (entry.getValue() != null && !entry.getValue().isNull()) {
                    effective.put(entry.getKey(), toJavaValue(entry.getValue()));
                }
            });
        }
        return effective;
    }

    /**
     * 把 definition 里的 {{变量}} 换成实际值，返回替换后的完整 JSON
     *
     * @throws cn.iocoder.yudao.framework.common.exception.ServiceException 有占位符没给值时
     */
    private JsonNode resolvePayload(SceneDO scene, Map<String, Object> variables) {
        JsonNode definition = parseJsonQuietly(scene.getDefinition());
        if (definition == null) {
            throw exception(SCENE_DEFINITION_INVALID, "definition 不是合法 JSON");
        }
        Set<String> missing = new LinkedHashSet<>();
        JsonNode resolved = replacePlaceholders(definition.deepCopy(), variables, missing);
        if (!missing.isEmpty()) {
            throw exception(SCENE_VARIABLE_MISSING, String.join("、", missing));
        }
        return resolved;
    }

    /**
     * 递归替换占位符
     *
     * 三种情况分开处理，才能保住 JSON 的类型：
     *   - 整个字符串就是一个占位符 → 用值的原始类型（数字仍是数字）
     *   - 字符串里夹着占位符        → 只能当文本拼接
     *   - 对象/数组                 → 递归
     */
    private JsonNode replacePlaceholders(JsonNode node, Map<String, Object> variables, Set<String> missing) {
        if (node == null || node.isNull()) {
            return node;
        }
        if (node.isObject()) {
            ObjectNode objectNode = (ObjectNode) node;
            List<String> fieldNames = new ArrayList<>();
            objectNode.propertyNames().forEach(fieldNames::add);
            for (String fieldName : fieldNames) {
                objectNode.set(fieldName, replacePlaceholders(objectNode.get(fieldName), variables, missing));
            }
            return objectNode;
        }
        if (node.isArray()) {
            ArrayNode arrayNode = (ArrayNode) node;
            for (int i = 0; i < arrayNode.size(); i++) {
                arrayNode.set(i, replacePlaceholders(arrayNode.get(i), variables, missing));
            }
            return arrayNode;
        }
        if (!node.isTextual()) {
            return node;
        }

        String text = node.asText();
        Matcher only = PLACEHOLDER_ONLY.matcher(text.trim());
        if (only.matches()) {
            String name = only.group(1);
            if (!variables.containsKey(name)) {
                missing.add(name);
                return node;
            }
            return toJsonNode(variables.get(name));
        }

        Matcher inside = PLACEHOLDER_INSIDE.matcher(text);
        StringBuilder builder = new StringBuilder();
        int last = 0;
        boolean touched = false;
        while (inside.find()) {
            String name = inside.group(1);
            if (!variables.containsKey(name)) {
                missing.add(name);
                continue;
            }
            builder.append(text, last, inside.start()).append(stringify(variables.get(name)));
            last = inside.end();
            touched = true;
        }
        if (!touched) {
            return node;
        }
        builder.append(text.substring(last));
        return StringNode.valueOf(builder.toString());
    }

    private JsonNode toJsonNode(Object value) {
        if (value == null) {
            return NullNode.getInstance();
        }
        if (value instanceof JsonNode jsonNode) {
            return jsonNode;
        }
        if (value instanceof Boolean bool) {
            return BooleanNode.valueOf(bool);
        }
        if (value instanceof Integer || value instanceof Long || value instanceof Short || value instanceof Byte) {
            return LongNode.valueOf(((Number) value).longValue());
        }
        if (value instanceof Number number) {
            return DoubleNode.valueOf(number.doubleValue());
        }
        if (value instanceof Map || value instanceof List) {
            JsonNode converted = JsonUtils.convertObject(value, JsonNode.class);
            return converted == null ? NullNode.getInstance() : converted;
        }
        return StringNode.valueOf(String.valueOf(value));
    }

    private Object toJavaValue(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isTextual()) {
            return node.asText();
        }
        if (node.isBoolean()) {
            return node.asBoolean();
        }
        if (node.isIntegralNumber()) {
            return node.asLong();
        }
        if (node.isNumber()) {
            return node.asDouble();
        }
        return JsonUtils.convertObject(node, Object.class);
    }

    private String stringify(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Double || value instanceof Float) {
            // 避免 30.0 变成 "30.0" 拼进 URL/文本里显得奇怪，能整除就按整数
            double d = ((Number) value).doubleValue();
            if (d == Math.floor(d) && !Double.isInfinite(d)) {
                return String.valueOf((long) d);
            }
        }
        return String.valueOf(value);
    }

    // ==================== 校验 ====================

    private void validateSceneForSave(SceneSaveReqVO reqVO) {
        parseActions(reqVO.getDefinition());
        if (StringUtils.hasText(reqVO.getVariables())) {
            JsonNode variables = parseJsonQuietly(reqVO.getVariables());
            if (variables == null || !variables.isObject()) {
                throw exception(SCENE_VARIABLES_INVALID, "变量定义必须是 JSON 对象");
            }
        }
        if (StringUtils.hasText(reqVO.getCategory()) && !CATEGORIES.contains(reqVO.getCategory().trim())) {
            throw exception(SCENE_CATEGORY_INVALID);
        }
        // 触发条件在保存时就校验：坏条件如果放进去，定时任务每 30 秒会打一条 warn，
        // 而且用户点「自检」才知道自己填错了 —— 不如在保存时直接拒绝
        if (StringUtils.hasText(reqVO.getTrigger())) {
            TriggerCondition.parseStrict(reqVO.getTrigger());
        }
        if (reqVO.getCooldownSeconds() != null && reqVO.getCooldownSeconds() < 0) {
            throw exception(SCENE_TRIGGER_INVALID, "cooldownSeconds 不能为负数");
        }
    }

    /** 冷却秒数：null 视为 0（每轮都允许触发） */
    private Integer normalizeCooldown(Integer cooldownSeconds) {
        return cooldownSeconds == null || cooldownSeconds < 0 ? 0 : cooldownSeconds;
    }

    /**
     * 解析 definition 并校验每条动作的必填字段
     *
     * 校验放在这里而不是 VO 注解上：definition 是一个 JSON 字符串，
     * 逐条动作的必填校验只能解析后再做，`@Valid` 看不到里面。
     */
    private ArrayNode parseActions(String definition) {
        JsonNode root = parseJsonQuietly(definition);
        if (root == null) {
            throw exception(SCENE_DEFINITION_INVALID, "不是合法 JSON");
        }
        JsonNode actions = root.get("actions");
        if (actions == null || !actions.isArray() || actions.isEmpty()) {
            throw exception(SCENE_ACTIONS_EMPTY);
        }
        for (int i = 0; i < actions.size(); i++) {
            JsonNode action = actions.get(i);
            if (action == null || !action.isObject()
                    || !StringUtils.hasText(textOf(action, "entityId"))
                    || !StringUtils.hasText(textOf(action, "domain"))
                    || !StringUtils.hasText(textOf(action, "service"))) {
                throw exception(SCENE_ACTION_INVALID, i + 1);
            }
        }
        return (ArrayNode) actions;
    }

    private String textOf(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private void validateNameUnique(String name, Long id) {
        SceneDO exists = sceneMapper.selectByName(name, id);
        if (exists != null) {
            throw exception(SCENE_NAME_DUPLICATE, name);
        }
    }

    private JsonNode parseJsonQuietly(String json) {
        if (!StringUtils.hasText(json)) {
            return null;
        }
        try {
            return JsonUtils.parseTree(json);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private String normalizeCategory(String category) {
        return StringUtils.hasText(category) ? category.trim() : CATEGORY_CUSTOM;
    }

    private String nullToEmpty(String text) {
        return text == null ? "" : text.trim();
    }

}
