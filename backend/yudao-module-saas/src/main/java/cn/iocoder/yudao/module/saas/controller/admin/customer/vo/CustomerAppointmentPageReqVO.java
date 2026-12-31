/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/**
 * 门店预约分页 Request VO
 *
 * 日期用 LocalDate 而不是 LocalDateTime 的区间：
 * 页面交互是「选中日历上的某一天」，前后端都只传这一天，
 * 传时间区间会出现「结束时间落在 23:59:59 还是 00:00:00」这种经典边界坑。
 */
@Schema(description = "管理后台 - 门店预约分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class CustomerAppointmentPageReqVO extends PageParam {

    @Schema(description = "预约日期（某一天），不传则不按日期过滤", example = "yyyy-MM-dd")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate appointDate;

    /**
     * 日期区间（含首尾两天）
     *
     * 只在「日历视图要显示整月的角标数量」时用：
     * 不按月一次拉回来，就得为 30 个格子各打一次接口。
     * appointDate 优先：两个都传时只按 appointDate 过滤，避免调用方自己也想不清要哪个。
     */
    @Schema(description = "预约日期区间-起（日历整月角标用）", example = "yyyy-MM-dd")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate appointDateBegin;

    @Schema(description = "预约日期区间-止（含当天）", example = "yyyy-MM-dd")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate appointDateEnd;

    @Schema(description = "门店编号", example = "100")
    private Long storeId;

    @Schema(description = "部门编号（数据权限），由后端收束，前端一般不用传")
    private Long deptId;

    @Schema(description = "状态：1 待确认 2 已确认 3 已到店 4 已取消 5 爽约", example = "1")
    private Integer status;

    @Schema(description = "关键字：客户姓名 / 手机号", example = "张")
    private String keyword;
}
