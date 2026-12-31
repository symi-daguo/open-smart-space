/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 场景 Response VO")
@Data
public class SceneRespVO {

    private Long id;
    private String name;
    private String category;
    private String description;

    @Schema(description = "动作定义 JSON（原样，含 {{变量}} 占位符）")
    private String definition;
    @Schema(description = "可变参数定义 JSON")
    private String variables;

    @Schema(description = "0 草稿 1 已发布 2 已停用")
    private Integer status;
    @Schema(description = "动作条数，列表页展示用")
    private Integer actionCount;

    @Schema(description = "触发条件 JSON，null 表示只能手动下发")
    private String trigger;
    @Schema(description = "最近一次由触发条件自动下发的时间")
    private LocalDateTime lastFireTime;
    @Schema(description = "默认冷却秒数")
    private Integer cooldownSeconds;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    // ============ 以下仅在 preview 接口返回 ============

    @Schema(description = "解析后的动作列表（变量已替换），仅预览返回")
    private List<Map<String, Object>> actions;
    @Schema(description = "变量替换后的完整下发内容 JSON，仅预览返回")
    private String payload;
    @Schema(description = "本次实际用到的变量及取值，仅预览返回")
    private Map<String, Object> resolvedVariables;

    // ============ 统计 ============

    /**
     * 场景统计（GET /saas/iot/scene/statistics）
     *
     * 没有单独建 StatisticsRespVO 文件：它只服务于这一个接口，
     * 且字段和场景强相关，放在一起比散落两个 VO 更好找。
     */
    @Schema(description = "管理后台 - 场景统计 Response VO")
    @Data
    public static class StatisticsRespVO {

        @Schema(description = "场景总数")
        private Integer totalScenes;
        @Schema(description = "已发布场景数")
        private Integer publishedScenes;
        @Schema(description = "草稿场景数")
        private Integer draftScenes;
        @Schema(description = "各分类场景数")
        private List<CategoryCountVO> categoryCounts;

        @Schema(description = "近 7 天下发成功条数")
        private Integer dispatchSuccess7d;
        @Schema(description = "近 7 天下发失败条数（部分失败 + 全部失败）")
        private Integer dispatchFailed7d;
        @Schema(description = "近 7 天下发总条数")
        private Integer dispatchTotal7d;

        @Schema(description = "分类计数")
        @Data
        public static class CategoryCountVO {
            private String category;
            private Integer count;
        }
    }

}
