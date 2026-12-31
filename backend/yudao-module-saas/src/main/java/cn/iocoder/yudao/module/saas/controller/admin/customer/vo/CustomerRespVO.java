/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "管理后台 - 客户 Response VO")
@Data
public class CustomerRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "部门编号")
    private Long deptId;

    @Schema(description = "销售顾问编号")
    private Long ownerId;

    @Schema(description = "客户编号")
    private String customerNo;

    @Schema(description = "客户姓名")
    private String name;

    @Schema(description = "客户名称（公司主体）")
    private String companyName;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "联系电话")
    private String phone;

    @Schema(description = "省市区编码")
    private String regionCode;

    @Schema(description = "详细地址")
    private String address;

    @Schema(description = "状态")
    private Integer status;

    @Schema(description = "客户级别")
    private Integer level;

    @Schema(description = "房屋面积")
    private BigDecimal areaSize;

    @Schema(description = "房屋户型")
    private String houseType;

    @Schema(description = "渠道编号")
    private Long channelId;

    @Schema(description = "门店来源")
    private Long sourceId;

    @Schema(description = "价格等级编号")
    private Long priceLevelId;

    @Schema(description = "初步施工阶段")
    private String stage;

    @Schema(description = "客户需求")
    private String demand;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "下次跟进时间")
    private LocalDateTime nextFollowTime;

    @Schema(description = "丢单/流失原因：price 价格 / competitor 竞品 / budget 预算 / delay 拖延 / no_need 无需求 / other 其他")
    private String lostReason;

    @Schema(description = "丢单补充说明")
    private String lostNote;

    @Schema(description = "标记流失时间")
    private LocalDateTime lostTime;

    // ==================== 客户池 ====================

    @Schema(description = "客户池状态：1 私海 2 公海", example = "1")
    private Integer poolStatus;

    @Schema(description = "最近一次分配时间")
    private LocalDateTime assignTime;

    @Schema(description = "最近一次退回公海的时间；为空表示从未退回过")
    private LocalDateTime releaseTime;

    @Schema(description = "最近跟进时间")
    private LocalDateTime lastFollowTime;

    @Schema(description = "被回收次数", example = "0")
    private Integer reclaimCount;

    /**
     * 归属人姓名（system_users.nickname）
     *
     * 列表页要显示「这单归谁」，前端只拿到 ownerId 没法显示人话；
     * 由 Controller 一次性批量填充，避免每行查一次用户表。
     */
    @Schema(description = "归属人姓名", example = "张三")
    private String ownerName;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    /**
     * 客户扩展字段值：字段编码 -> 值
     *
     * 只由详情接口（/get）填充；列表接口不填 —— 列表一页 20 行、每行再查一次字段值
     * 就是 20 次额外查询，而列表页根本不展示扩展字段。
     */
    @Schema(description = "扩展字段值，key 为字段编码", example = "{\"house_area\":\"128.5\"}")
    private Map<String, String> fieldValues;
}
