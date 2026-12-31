/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 项目明细抽屉里的一条收支
 *
 * 数据来自 fin_voucher（收支登记），不是 fin_flow（资金流水）：
 * fin_flow 只记「钱进出了多少、余额多少」，没有项目、没有收付方式、没有类别，
 * 也无法回答「这笔钱是哪个项目付的」—— 它连 project_id 都没有。
 */
@Schema(description = "管理后台 - 项目收支明细行 Response VO")
@Data
public class ProjectIeFlowRespVO {

    @Schema(description = "凭证编号", example = "1800000000000000003")
    private Long id;

    @Schema(description = "凭证单号", example = "SZ202610280001")
    private String voucherNo;

    @Schema(description = "收支类型：1 收入 2 支出", example = "1")
    private Integer bizType;

    /** 收入类别 / 支出类别（存的是科目 code，前端用科目字典翻译） */
    @Schema(description = "类别", example = "回款")
    private String category;

    @Schema(description = "金额（恒为正数，方向由 bizType 表达）", example = "32000.00")
    private BigDecimal amount;

    @Schema(description = "收付款方式编码", example = "2")
    private Integer payMethod;

    @Schema(description = "收付款时间", example = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime payTime;

    /** 经办人：fin_voucher.creator 存的是用户 id 字符串，这里翻译成姓名 */
    @Schema(description = "经办人", example = "李销售")
    private String operatorName;

    @Schema(description = "备注", example = "二期首付")
    private String remark;
}
