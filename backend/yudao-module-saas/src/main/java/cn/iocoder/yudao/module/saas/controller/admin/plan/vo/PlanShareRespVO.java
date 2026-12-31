/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 方案分享 Response VO")
@Data
public class PlanShareRespVO {

    private Long id;

    private Long planId;

    /**
     * 访问令牌
     *
     * <p>拼成完整链接由前端做（{@code location.origin + '/share/plan/' + token}）——
     * 后端不知道用户从哪个域名进来的（内网 IP / 正式域名 / 反向代理前缀都可能），
     * 硬拼一个只会在其中某种情况下给出错链接。
     */
    private String token;

    @Schema(description = "1=演示 2=验收")
    private Integer mode;

    private Boolean allowDevice;

    private LocalDateTime expireTime;

    @Schema(description = "已打开次数（同一个人刷新也算一次，这里只看热度）")
    private Integer viewCount;

    private LocalDateTime lastViewTime;

    @Schema(description = "客户是否已确认方案（分享页提交过「确认方案」回执）")
    private Boolean confirmed;

    @Schema(description = "最近一次确认时间")
    private LocalDateTime confirmTime;

    @Schema(description = "确认时填写的联系人称呼（可能为空）")
    private String confirmName;

    @Schema(description = "回执总数（确认 / 有疑问 / 想调整 / 预约沟通）")
    private Integer receiptCount;

    @Schema(description = "待处理回执数")
    private Integer pendingReceiptCount;

    @Schema(description = "最近一条回执时间")
    private LocalDateTime lastReceiptTime;

    @Schema(description = "0=有效 1=已撤销")
    private Integer status;

    private String remark;

    private LocalDateTime createTime;
}
