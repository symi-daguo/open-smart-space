/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 售后工单流转日志 Response VO")
@Data
public class AftersaleLogRespVO {

    private Long id;
    private Long ticketId;

    /** create / assign / accept / arrive / finish / close / reject / cancel */
    private String action;
    private Integer fromStatus;
    private Integer toStatus;

    private Long operatorId;
    /** 操作人昵称（联表填充） */
    private String operatorName;

    /** 派单时会写「派给张三」；退回 / 取消时写用户填的原因 */
    private String remark;

    private LocalDateTime createTime;

}
