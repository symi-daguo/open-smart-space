/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo.follow;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 客户跟进记录 Response VO
 */
@Schema(description = "管理后台 - 客户跟进记录 Response VO")
@Data
public class CustomerFollowRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "客户编号")
    private Long customerId;

    @Schema(description = "关联接待编号")
    private Long receptionId;

    @Schema(description = "跟进方式：phone 电话 / wechat 微信 / visit 到店/上门 / other 其他")
    private String followType;

    @Schema(description = "跟进内容")
    private String content;

    @Schema(description = "下次跟进时间")
    private LocalDateTime nextFollowTime;

    @Schema(description = "跟进人编号")
    private Long ownerId;

    @Schema(description = "跟进人姓名（system_users.nickname）")
    private String ownerName;

    @Schema(description = "跟进时间")
    private LocalDateTime createTime;
}
