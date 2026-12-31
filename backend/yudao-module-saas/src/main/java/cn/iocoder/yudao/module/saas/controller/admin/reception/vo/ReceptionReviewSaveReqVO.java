/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.reception.vo;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ReceptionReviewSaveReqVO {
    @NotNull(message = "接待编号不能为空")
    private Long receptionId;
    private Integer outcome;
    @Size(max = 500, message = "未成单原因不能超过 500 字")
    private String reason;
    @Size(max = 255, message = "竞品信息不能超过 255 字")
    private String competitor;
    @Size(max = 1000, message = "复盘总结不能超过 1000 字")
    private String summary;
    @Size(max = 1000, message = "改进措施不能超过 1000 字")
    private String improvement;
    @Size(max = 500, message = "跟进任务不能超过 500 字")
    private String nextTask;
    private LocalDateTime nextTaskDue;
    private Long ownerUserId;
    @Size(max = 500, message = "备注不能超过 500 字")
    private String remark;
}
