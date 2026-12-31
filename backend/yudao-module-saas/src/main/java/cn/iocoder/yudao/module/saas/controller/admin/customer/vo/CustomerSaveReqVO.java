/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 客户新增 / 修改 Request VO
 *
 * 校验规则对齐实测到的参考对象表单：
 *   - 客户名称、项目名称必填（参考对象也是 2 个必填）
 *   - 姓名限 20 字、电话 11 位在业务层再校验
 */
@Schema(description = "管理后台 - 客户新增/修改 Request VO")
@Data
public class CustomerSaveReqVO {

    @Schema(description = "编号，新增时为空")
    private Long id;

    @Schema(description = "部门编号（门店/区域）", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Long deptId;

    @Schema(description = "销售顾问编号", example = "1")
    private Long ownerId;

    @Schema(description = "客户姓名", requiredMode = Schema.RequiredMode.REQUIRED, example = "张先生")
    @NotEmpty(message = "客户姓名不能为空")
    @Size(max = 64, message = "客户姓名不能超过 64 字")
    private String name;

    @Schema(description = "客户名称（公司主体）", example = "示例科技有限公司")
    private String companyName;

    @Schema(description = "项目名称", example = "大锅小区 3-1801 全屋智能")
    @Size(max = 128, message = "项目名称不能超过 128 字")
    private String projectName;

    @Schema(description = "联系电话", example = "13800138000")
    private String phone;

    @Schema(description = "省市区编码", example = "310000,310100,310115")
    private String regionCode;

    @Schema(description = "详细地址")
    private String address;

    @Schema(description = "状态：1 资源客户 2 意向客户 3 签约客户 4 流失", example = "2")
    private Integer status;

    @Schema(description = "客户级别", example = "1")
    private Integer level;

    @Schema(description = "房屋面积（㎡）", example = "128.50")
    private BigDecimal areaSize;

    @Schema(description = "房屋户型", example = "三室两厅")
    private String houseType;

    @Schema(description = "渠道编号")
    private Long channelId;

    @Schema(description = "门店来源")
    private Long sourceId;

    @Schema(description = "价格等级编号")
    private Long priceLevelId;

    @Schema(description = "初步施工阶段", example = "待量房")
    private String stage;

    @Schema(description = "客户需求")
    @Size(max = 1000, message = "客户需求不能超过 1000 字")
    private String demand;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "下次跟进时间")
    private LocalDateTime nextFollowTime;

    @Schema(description = "丢单/流失原因：price 价格 / competitor 竞品 / budget 预算 / delay 拖延 / no_need 无需求 / other 其他")
    @Size(max = 64, message = "丢单原因不能超过 64 字")
    private String lostReason;

    @Schema(description = "丢单补充说明")
    @Size(max = 500, message = "丢单说明不能超过 500 字")
    private String lostNote;

    @Schema(description = "标记流失时间（后端写入，前端不需要传）")
    private LocalDateTime lostTime;

    /**
     * 客户扩展字段值：字段编码 -> 值
     *
     * 为什么不塞进 CustomerDO：字段是租户自己配的，列名在编译期不存在，只能落到
     * crm_customer_field_value 的 KV 表里（见 CustomerFieldService）。
     * 语义是「按 key 覆盖」：null 表示这次不动扩展字段；某个 key 传空串表示清空它；
     * 没出现的 key 保持原值。
     */
    @Schema(description = "扩展字段值，key 为字段编码", example = "{\"house_area\":\"128.5\"}")
    private Map<String, String> fieldValues;
}
