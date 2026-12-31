/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 空间对象绑定响应 VO
 */
@Data
@Schema(description = "空间对象绑定")
public class SpaceBindingRespVO {

    @Schema(description = "绑定记录编号")
    private Long id;

    @Schema(description = "所属空间包编号")
    private Long packageId;

    @Schema(description = "包内对象标识")
    private String objectId;

    @Schema(description = "对象声明的设备 UID")
    private String deviceUid;

    @Schema(description = "绑定的本地设备编号")
    private Long deviceId;

    @Schema(description = "绑定设备所属 HA 实例")
    private Long instanceId;

    @Schema(description = "HA 实体 ID")
    private String entityId;

    @Schema(description = "设备域")
    private String domain;

    @Schema(description = "显示名")
    private String friendlyName;

    @Schema(description = "匹配置信度 0.00~1.00")
    private BigDecimal confidence;

    @Schema(description = "候选差距说明 JSON")
    private Map<String, Object> gaps;

    @Schema(description = "manual=手动绑定 auto=自动提案绑定")
    private String source;

    @Schema(description = "1=已绑 0=未绑")
    private Integer bindStatus;

    @Schema(description = "乐观锁版本号")
    private Integer revision;
}
