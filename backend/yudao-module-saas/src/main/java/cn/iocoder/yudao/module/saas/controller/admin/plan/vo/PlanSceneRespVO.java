/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 方案可播放的场景
 *
 * <p><b>和 {@code iot_scene}（方案级场景）的区别</b>：
 * 那张表存的是「已经实例化到某个方案、动作直接绑 entityId」的场景，只服务它所属的方案；
 * 这里是**场景模板库（{@code iot_scene_template}）× 当前方案** 现场解析出来的 ——
 * 模板里的动作按「房间名 + 设备域」匹配，所以同一套模板能应用到任何方案。
 *
 * <p>为什么演示页要现场解析而不是先实例化：演示只是「演一下效果」，
 * 不该往方案里塞一堆场景数据；而且模板改了立刻生效，不用逐个方案同步。
 */
@Data
@Schema(description = "Response VO 方案可播放的场景")
public class PlanSceneRespVO {

    @Schema(description = "场景模板编号")
    private Long id;

    @Schema(description = "场景编码，如 arrive_home / cozy")
    private String code;

    @Schema(description = "场景名，如 回家模式")
    private String name;

    @Schema(description = "分类，如 回家 / 温馨")
    private String category;

    @Schema(description = "图标（mdi:xxx）")
    private String iconKey;

    @Schema(description = "一句话说明这一档适合什么时候用")
    private String description;

    @Schema(description = "能落到本方案点位上的动作数")
    private Integer matchedActions;

    @Schema(description = "模板里声明的动作总数 —— 两者不等说明这个方案缺某些房间的设备")
    private Integer totalActions;

    @Schema(description = "动作列表，已按 delayMs 升序")
    private List<Action> actions = new ArrayList<>();

    @Data
    @Schema(description = "一条能落到具体点位上的动作")
    public static class Action {

        @Schema(description = "点位编号")
        private Long itemId;

        @Schema(description = "点位绑定的 HA 实体，如 light.1_deng")
        private String entityId;

        @Schema(description = "设备域：light / cover / climate")
        private String domain;

        @Schema(description = "HA 服务：turn_on / turn_off / open_cover / set_cover_position …")
        private String service;

        @Schema(description = "相对场景开始的延迟毫秒 —— 动线靠它，全填 0 就变成「一起亮」")
        private Integer delayMs;

        @Schema(description = "服务参数：brightness（0~255）/ color_temp_kelvin / position / temperature")
        private Map<String, Object> data;
    }
}
