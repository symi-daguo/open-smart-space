/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 绑定提案响应 VO：一个包内对象的候选设备与差距说明（spec §5 /binding/propose）
 */
@Data
@Schema(description = "绑定提案")
public class SpaceBindingProposeRespVO {

    @Schema(description = "所属空间包编号")
    private Long packageId;

    @Schema(description = "包内对象标识")
    private String objectId;

    @Schema(description = "对象显示名")
    private String name;

    @Schema(description = "对象所属房间")
    private String room;

    @Schema(description = "对象建议的设备域")
    private List<String> suggestedDomains;

    @Schema(description = "对象声明的设备 UID")
    private String deviceUid;

    @Schema(description = "对象声明的设备域（兼容旧字段）")
    private String domain;

    @Schema(description = "候选设备列表（按匹配置信度降序）")
    private List<Candidate> candidates;

    @Schema(description = "差距说明：缺域 / 多实体 / 名称不一致等")
    private Map<String, Object> gaps;

    /** 候选设备 */
    @Data
    @Schema(description = "候选设备")
    public static class Candidate {

        @Schema(description = "本地设备编号")
        private Long deviceId;

        @Schema(description = "HA 实体 ID")
        private String entityId;

        @Schema(description = "设备所属 HA 实例编号")
        private Long instanceId;

        @Schema(description = "显示名")
        private String friendlyName;

        @Schema(description = "设备域")
        private String domain;

        @Schema(description = "设备所属房间名")
        private String roomName;

        @Schema(description = "匹配得分 0.00~1.00（与 confidence 同源）")
        private BigDecimal score;

        @Schema(description = "匹配置信度 0.00~1.00")
        private BigDecimal confidence;

        @Schema(description = "匹配级别：exact / uid / name / none")
        private String match;

        @Schema(description = "差距标签列表：missingDomain / multipleEntities / nameMismatch 等")
        private List<String> gaps;
    }
}
