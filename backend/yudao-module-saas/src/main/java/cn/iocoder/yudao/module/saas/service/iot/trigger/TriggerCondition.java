/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot.trigger;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import lombok.Data;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.SCENE_TRIGGER_INVALID;

/**
 * 场景触发条件
 *
 * 目前只有一种类型：state_threshold —— 某个实体的状态值满足比较关系。
 * 之所以先只做这一种：客户需求纪要里 R9 要的就是「温度超过 30 度自动开空调」这一档，
 * 别的类型（时间段、日落、状态变化沿）都能由前端拆成多个场景实现，先不做。
 *
 * 三个必须遵守的点：
 *
 * 1）阈值比较一律 BigDecimal。
 *    HA 的 state 是字符串（"29.5"），用 double 比较会出现
 *    29.999999999999996 >= 30 == false 这种「明明到 30 了却不触发」的诡异现象。
 *
 * 2）forSeconds 是「持续成立」的秒数，不是「检查间隔」。
 *    语义是「连续满足这么久才算数」，用来滤掉温度在阈值上下抖一下的噪声。
 *
 * 3）instanceId 可空。
 *    空时由调用方按 entityId 到 iot_device 反查所属实例 —— 让前端少填一个字段；
 *    填了就以填的为准（同一实体可能同时出现在多套 HA 里，比如演示环境）。
 */
@Data
public class TriggerCondition {

    /** 唯一支持的触发类型：实体状态达到阈值 */
    public static final String TYPE_STATE_THRESHOLD = "state_threshold";

    private static final Set<String> OPERATORS = Set.of("gt", "gte", "lt", "lte", "eq");

    /** 触发类型，见 {@link #TYPE_STATE_THRESHOLD} */
    private String type;

    /** HA 实例编号，可空（空则按 entityId 反查） */
    private Long instanceId;

    /** 被观察的 HA 实体，如 sensor.ke_ting_wen_du */
    private String entityId;

    /** 比较符：gt / gte / lt / lte / eq */
    private String operator;

    /** 阈值 */
    private BigDecimal value;

    /** 条件需要持续成立的秒数，0 = 一满足就触发 */
    private Integer forSeconds;

    /** 冷却秒数，空则回落到场景上的 cooldownSeconds */
    private Integer cooldownSeconds;

    /**
     * 宽松解析：JSON 坏了 / 字段缺了都返回 null，由调用方决定是跳过还是报错
     *
     * 定时任务用这个（一条脏数据不该让整轮扫描中断），
     * 保存场景和手动自检用 {@link #parseStrict(String)}（要给人明确的报错）。
     */
    public static TriggerCondition parseQuietly(String json) {
        TriggerCondition condition = parse(json);
        return condition != null && condition.isValid() ? condition : null;
    }

    /**
     * 严格解析：任何不合法都抛业务异常，错误信息直接指向哪个字段不对
     */
    public static TriggerCondition parseStrict(String json) {
        if (!StringUtils.hasText(json)) {
            throw exception(SCENE_TRIGGER_INVALID, "触发条件为空");
        }
        TriggerCondition condition = parse(json);
        if (condition == null) {
            throw exception(SCENE_TRIGGER_INVALID, "不是合法的 JSON 对象");
        }
        condition.validate();
        return condition;
    }

    private static TriggerCondition parse(String json) {
        if (!StringUtils.hasText(json)) {
            return null;
        }
        JsonNode root;
        try {
            root = JsonUtils.parseTree(json);
        } catch (RuntimeException e) {
            return null;
        }
        if (root == null || !root.isObject()) {
            return null;
        }
        TriggerCondition condition = new TriggerCondition();
        condition.setType(textOf(root.get("type")));
        condition.setInstanceId(longOf(root.get("instanceId")));
        condition.setEntityId(textOf(root.get("entityId")));
        condition.setOperator(textOf(root.get("operator")));
        condition.setValue(decimalOf(root.get("value")));
        condition.setForSeconds(intOf(root.get("forSeconds")));
        condition.setCooldownSeconds(intOf(root.get("cooldownSeconds")));
        return condition;
    }

    /** 结构是否完整（类型 / 实体 / 比较符 / 阈值四件套） */
    public boolean isValid() {
        return TYPE_STATE_THRESHOLD.equals(type)
                && StringUtils.hasText(entityId)
                && operator != null && OPERATORS.contains(operator)
                && value != null;
    }

    /** 校验并抛出可读的业务异常，供保存场景 / 手动自检使用 */
    public void validate() {
        if (!TYPE_STATE_THRESHOLD.equals(type)) {
            throw exception(SCENE_TRIGGER_INVALID,
                    "目前只支持 type=state_threshold，收到的是「" + type + "」");
        }
        if (!StringUtils.hasText(entityId)) {
            throw exception(SCENE_TRIGGER_INVALID, "entityId 不能为空");
        }
        if (operator == null || !OPERATORS.contains(operator)) {
            throw exception(SCENE_TRIGGER_INVALID, "operator 只能是 gt / gte / lt / lte / eq，收到的是「" + operator + "」");
        }
        if (value == null) {
            throw exception(SCENE_TRIGGER_INVALID, "value 必须是数字");
        }
        if (forSeconds != null && forSeconds < 0) {
            throw exception(SCENE_TRIGGER_INVALID, "forSeconds 不能为负数");
        }
        if (cooldownSeconds != null && cooldownSeconds < 0) {
            throw exception(SCENE_TRIGGER_INVALID, "cooldownSeconds 不能为负数");
        }
    }

    /** 生效的持续时长（秒），空按 0 */
    public int effectiveForSeconds() {
        return forSeconds == null || forSeconds < 0 ? 0 : forSeconds;
    }

    /** 生效的冷却时长（秒）：条件里填了用条件的，否则回落到场景上的默认值 */
    public int effectiveCooldownSeconds(Integer sceneCooldownSeconds) {
        if (cooldownSeconds != null && cooldownSeconds >= 0) {
            return cooldownSeconds;
        }
        return sceneCooldownSeconds == null || sceneCooldownSeconds < 0 ? 0 : sceneCooldownSeconds;
    }

    /**
     * 阈值判断
     *
     * @param current 当前值（已从 state 字符串解析成数字）
     * @return 是否满足条件
     */
    public boolean test(BigDecimal current) {
        if (current == null || value == null || operator == null) {
            return false;
        }
        int compare = current.compareTo(value);
        return switch (operator) {
            case "gt" -> compare > 0;
            case "gte" -> compare >= 0;
            case "lt" -> compare < 0;
            case "lte" -> compare <= 0;
            case "eq" -> compare == 0;
            default -> false;
        };
    }

    /** 条件的可读描述，用在自检接口的 reason 与日志里 */
    public String describe() {
        String symbol = switch (operator == null ? "" : operator) {
            case "gt" -> ">";
            case "gte" -> ">=";
            case "lt" -> "<";
            case "lte" -> "<=";
            case "eq" -> "=";
            default -> operator;
        };
        return entityId + " " + symbol + " " + (value == null ? "?" : value.toPlainString());
    }

    /** HA 的 state 大多是纯数字字符串，也有 "on" / "unavailable"，解析不出来就返回 null */
    public static BigDecimal decimalOf(String state) {
        if (!StringUtils.hasText(state)) {
            return null;
        }
        try {
            return new BigDecimal(state.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String textOf(JsonNode node) {
        return node == null || node.isNull() ? null : node.asText();
    }

    private static Long longOf(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        try {
            return Long.parseLong(node.asText().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer intOf(JsonNode node) {
        Long value = longOf(node);
        return value == null ? null : value.intValue();
    }

    /**
     * 数值解析：asText 对数字节点返回其字面量（"30" / "30.5"），
     * 不用 decimalValue() —— Jackson 3 与 2 在这类节点方法上改过名字，走字符串最稳。
     */
    private static BigDecimal decimalOf(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        return decimalOf(node.asText());
    }

}
