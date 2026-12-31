/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Schema(description = "管理后台 - 方案成本分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class PlanCostPageReqVO extends PageParam {

    @Schema(description = "客户编号")
    private Long customerId;

    /**
     * 下面四个筛选条件和方案列表页完全对齐
     *
     * 为什么加在这里：方案列表页要显示毛利，而毛利只能按**当前**成本价算
     * （plan_main 里那份冻结快照会和成本弹窗对不上）。所以列表直接改用这个接口取数，
     * 原来的名称/编号/项目/状态筛选必须跟着搬过来，否则一换接口筛选就失效了。
     */
    @Schema(description = "方案名称，模糊匹配")
    private String name;

    @Schema(description = "方案编号，模糊匹配")
    private String planNo;

    @Schema(description = "项目名称，模糊匹配")
    private String projectName;

    @Schema(description = "状态：1 草稿 2 待签单 3 已签约 4 施工中 5 已完工")
    private Integer status;

    @Schema(description = "创建日期起（yyyy-MM-dd，含当天）")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate startDate;

    @Schema(description = "创建日期止（yyyy-MM-dd，含当天）")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate endDate;

    /**
     * grossRate：毛利率升序（最不赚钱的排最前，这个接口就是用来找问题的方案）
     * grossProfit：毛利额升序（同上）
     * 不传或其他值：按 id 倒序（最新方案在前）
     */
    @Schema(description = "排序字段", example = "grossRate")
    private String sortBy;
}
