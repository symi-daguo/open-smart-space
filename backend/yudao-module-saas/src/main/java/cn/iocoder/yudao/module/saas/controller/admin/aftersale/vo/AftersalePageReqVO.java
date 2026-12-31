/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 售后工单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class AftersalePageReqVO extends PageParam {

    @Schema(description = "状态：0 已取消 1 待派单 2 待接收 3 服务中 4 已完成 5 已关单")
    private Integer status;

    @Schema(description = "处理人编号（师傅 / 工程师）")
    private Long assignUserId;

    @Schema(description = "客户编号")
    private Long customerId;

    @Schema(description = "售后类型编号")
    private Long typeId;

    /** 部门编号：Service 会用 DeptScopeUtils 收束成「本部门 + 所有下级」 */
    @Schema(description = "部门编号")
    private Long deptId;

    /** 工单号 / 联系人 / 联系电话 三选一模糊匹配，门店在一屏里找一个工单时不用先想「按什么搜」 */
    @Schema(description = "关键字：工单号 / 联系人 / 联系电话", example = "AS20261028")
    private String keyword;

    @Schema(description = "创建时间-起")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime createTimeBegin;

    @Schema(description = "创建时间-止")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime createTimeEnd;

}
