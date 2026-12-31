/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 设备分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class DevicePageReqVO extends PageParam {

    @Schema(description = "HA 实例编号", example = "1")
    private Long instanceId;

    @Schema(description = "域：light / switch / cover / climate / sensor ...", example = "light")
    private String domain;

    @Schema(description = "区域（模糊）", example = "客厅")
    private String areaName;

    @Schema(description = "是否可用", example = "true")
    private Boolean available;

    @Schema(description = "是否已关联产品：true 已关联 / false 未关联 / 不传 全部", example = "false")
    private Boolean hasProduct;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "房间名（模糊）", example = "主卧")
    private String roomName;

    @Schema(description = "关键字：同时匹配显示名与实体 ID", example = "客厅")
    private String keyword;

    /**
     * 当前账号可见的实例集合（内部字段，不接受前端传值）
     *
     * 由 Service 层按实例授权算出来再塞进来，Mapper 用它做 in 过滤。
     * 为什么放在 ReqVO 而不是另开一个参数：Mapper 的 selectPage 只吃 ReqVO，
     * 加一个参数就要改所有调用方，不值当。
     */
    @Schema(hidden = true)
    private java.util.Set<Long> visibleInstanceIds;
}
