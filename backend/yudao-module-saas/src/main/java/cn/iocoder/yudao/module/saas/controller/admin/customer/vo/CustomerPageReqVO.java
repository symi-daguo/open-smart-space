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

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 客户分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class CustomerPageReqVO extends PageParam {

    @Schema(description = "客户姓名 / 公司名（模糊，同时匹配联系人姓名与公司主体）", example = "张")
    private String name;

    @Schema(description = "联系电话（模糊）", example = "138")
    private String phone;

    @Schema(description = "项目名称（模糊）", example = "大锅小区")
    private String projectName;

    @Schema(description = "状态", example = "2")
    private Integer status;

    @Schema(description = "销售顾问编号", example = "1")
    private Long ownerId;

    @Schema(description = "客户池状态：1 私海 2 公海", example = "1")
    private Integer poolStatus;

    @Schema(description = "部门编号", example = "100")
    private Long deptId;

    @Schema(description = "下次跟进时间-起")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime followTimeBegin;

    @Schema(description = "下次跟进时间-止")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime followTimeEnd;

    // ==================== 搜索字段（crm_search_field）动态筛选 ====================
    //
    // 这几个字段是「搜索字段」配置页能开出来的筛选维度。
    // 键名必须和 CustomerSearchFieldServiceImpl.SUPPORTED_KEYS 里的 fieldKey 逐字一致 ——
    // 前端按 fieldKey 把这些值塞进同一个 query 对象，名字对不上就是「筛了没反应」。
    //
    // 为什么不做成 Map<String, Object> 通用透传：
    //   MyBatis-Plus 的 Wrapper 只能按真实列拼条件，通用 Map 最后仍然要在
    //   Mapper 里 switch 出列名，等于把白名单挪进 Mapper，还要额外防列名注入。
    //   显式字段多写 6 行，换来类型安全和 SQL 注入面为零。

    @Schema(description = "客户级别（搜索字段 level）", example = "2")
    private Integer level;

    @Schema(description = "渠道编号（搜索字段 channelId）", example = "1")
    private Long channelId;

    @Schema(description = "房屋户型（搜索字段 houseType）", example = "三室两厅")
    private String houseType;

    @Schema(description = "施工阶段（搜索字段 stage）", example = "已出方案")
    private String stage;

    @Schema(description = "房屋面积-最小（搜索字段 areaSize）", example = "80")
    private BigDecimal areaMin;

    @Schema(description = "房屋面积-最大（搜索字段 areaSize）", example = "140")
    private BigDecimal areaMax;
}
