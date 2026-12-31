/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Agent 能力自描述（GET /saas/plan/agent/schema）
 *
 * <p>Agent 读完这一个响应就应该能写出合法文档，不需要看我们的源码：
 * 枚举取值、每个字段的类型/单位/必填、一份能直接跑通的示例、单次请求的上限，全在这里。
 *
 * <p>字段口径与真实 DO / DDL 一一对应（坐标是原图像素、尺寸是米、长度按列宽），
 * 改 DO 时必须回来改这里，否则 Agent 会按过期契约产出「校验不过但看不出为什么」的文档。
 */
@Schema(description = "管理后台 - Agent 能力自描述")
@Data
public class PlanAgentSchemaRespVO {

    @Schema(description = "文档格式版本", example = "1.0")
    private String version;

    @Schema(description = "枚举取值：pointType / wallType / openingType / shapeType / material / mode")
    private Map<String, Object> enums = new LinkedHashMap<>();

    @Schema(description = "各节点字段定义：plan / floorplan / rooms / walls / walls[].openings / items")
    private Map<String, List<FieldDef>> fields = new LinkedHashMap<>();

    @Schema(description = "最小可跑通示例（2 房间 + 2 段墙 + 1 门 + 1 点位）")
    private PlanAgentDocReqVO example;

    @Schema(description = "示例说明：哪些值是占位，必须替换成真实 id")
    private String exampleNote;

    @Schema(description = "单次请求上限")
    private Map<String, Object> limits = new LinkedHashMap<>();

    @Schema(description = "字段定义")
    @Data
    public static class FieldDef {

        private String name;
        /** string / int / decimal / boolean / array / object */
        private String type;
        private Boolean required;
        /** px（原图像素）/ m（米）/ ㎡ / 空串表示无单位 */
        private String unit;
        private String note;

        public FieldDef() {
        }

        public FieldDef(String name, String type, boolean required, String unit, String note) {
            this.name = name;
            this.type = type;
            this.required = required;
            this.unit = unit;
            this.note = note;
        }

        public static List<FieldDef> list(FieldDef... defs) {
            List<FieldDef> result = new ArrayList<>(defs.length);
            for (FieldDef def : defs) {
                result.add(def);
            }
            return result;
        }
    }
}
