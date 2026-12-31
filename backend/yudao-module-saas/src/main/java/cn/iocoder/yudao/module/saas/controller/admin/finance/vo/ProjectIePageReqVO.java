/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/**
 * 项目收支（项目维度汇总）分页 Request VO
 *
 * 与「收支登记」的区别：那边是**一笔一笔的钱**，这边是**一个项目收了多少、还差多少**。
 * 两者并存，口径不能混：这里的分母是合同额（取项目关联方案的折后总额），
 * 分子是该项目下 fin_voucher 里 biz_type = 1（收入）且未冲正的金额合计。
 */
@Schema(description = "管理后台 - 项目收支分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectIePageReqVO extends PageParam {

    /**
     * 一个输入框同时模糊匹配「项目名称 / 客户名称 / 联系电话」
     *
     * 原平台就是这么设计的：业务员在门店里说不清是搜客户还是搜项目，
     * 拆成三个框他反而要试三次。三个 OR 走不通索引，但 prj_project 量级是
     * 「一家门店几千个项目」，配合 dept 收束后完全够用。
     */
    @Schema(description = "项目名称 / 客户名称 / 联系电话（模糊）", example = "大锅小区")
    private String keyword;

    /** 业务员：取 crm_customer.owner_id（项目表本身没有业务员列，见 Service 注释） */
    @Schema(description = "业务员用户编号", example = "1024")
    private Long ownerUserId;

    /**
     * 签约时间区间 - 起（含）
     *
     * 口径：取 prj_project.sign_time（签约链路在合同签署完成时写入的真实时间）。
     * 未签约项目该列为空，按签约时间筛选时理应不出现。
     * 日期类型由前端传 YYYY-MM-DD，Service 转成当天 00:00:00。
     */
    @Schema(description = "签约时间-起", example = "yyyy-MM-dd")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate signDateStart;

    /** 签约时间区间 - 止（含当天，Service 转成次日 00:00:00 的开区间上界） */
    @Schema(description = "签约时间-止", example = "yyyy-MM-dd")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate signDateEnd;

    /**
     * 部门编号
     *
     * 前端可传，但只是「他想要看的范围」，Service 会用 DeptScopeUtils 收束成
     * 「他真正能看的范围」。不收束的话，把 deptId 改成别家门店就能看别人的钱。
     */
    @Schema(description = "部门编号", example = "101")
    private Long deptId;
}
