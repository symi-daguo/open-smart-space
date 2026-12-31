/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 场景新增 / 修改 Request VO
 *
 * definition 与 variables 都以 **JSON 字符串** 形式提交，前端不拼结构体：
 * 后端原样存 jsonb（PG 会校验合法性），预览/下发时再解析。
 * 这样前端编辑器加字段不需要动后端 VO，场景模型可以跟着 HA 的 service data 自由扩展。
 *
 * 这里没有 status 字段：状态只能通过 publish / disable 两个接口流转，
 * 免得前端一个「保存」把已发布的场景悄悄改回草稿。
 */
@Schema(description = "管理后台 - 场景新增/修改 Request VO")
@Data
public class SceneSaveReqVO {

    @Schema(description = "编号，修改时必填")
    private Long id;

    @Schema(description = "场景名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "回家模式")
    @NotEmpty(message = "场景名称不能为空")
    @Size(max = 64, message = "场景名称不能超过 64 字")
    private String name;

    @Schema(description = "分类：回家 / 离家 / 观影 / 睡眠 / 会客 / 自定义", example = "回家")
    @Size(max = 32, message = "分类不能超过 32 字")
    private String category;

    @Schema(description = "场景说明")
    @Size(max = 512, message = "场景说明不能超过 512 字")
    private String description;

    @Schema(description = "动作定义 JSON，形如 {\"actions\":[{...}]}",
            requiredMode = Schema.RequiredMode.REQUIRED,
            example = "{\"actions\":[{\"entityId\":\"light.ke_ting_zhu_deng\",\"domain\":\"light\","
                    + "\"service\":\"turn_on\",\"data\":{\"brightness\":200},\"delayMs\":0}]}")
    @NotEmpty(message = "场景动作不能为空")
    private String definition;

    @Schema(description = "可变参数定义 JSON，可空",
            example = "{\"brightness\":{\"label\":\"亮度\",\"type\":\"number\",\"default\":200}}")
    private String variables;

    /**
     * 触发条件同样是 JSON 字符串：结构演进（以后加 state_change 之类）不用改 VO，
     * 后端在保存时用 TriggerCondition.parseStrict 逐字段校验，坏条件进不了库。
     */
    @Schema(description = "触发条件 JSON，可空；为空表示只能手动下发",
            example = "{\"type\":\"state_threshold\",\"entityId\":\"sensor.ke_ting_wen_du\","
                    + "\"operator\":\"gte\",\"value\":30,\"forSeconds\":300,\"cooldownSeconds\":600}")
    private String trigger;

    @Schema(description = "默认冷却秒数，可空（默认 0）；触发条件里的 cooldownSeconds 优先", example = "600")
    private Integer cooldownSeconds;

}
