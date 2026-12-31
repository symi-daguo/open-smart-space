/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.plan;

import cn.iocoder.yudao.module.saas.framework.mybatis.JsonbTypeHandler;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 方案明细 DO
 *
 * 关键：同时存 origin_price 和 final_price。
 * 只存一个的话，双价显示（原价划线 + 现价）和成本核算都做不了。
 */
@TableName(value = "plan_item", autoResultMap = true)
@Data
public class PlanItemDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;
    private Long planId;
    private Long roomId;
    private Long productId;
    private Integer quantity;

    /** 原单价（未打折） */
    private BigDecimal originPrice;
    /** 折后单价 */
    private BigDecimal finalPrice;
    /** 折后金额 = finalPrice * quantity，赠送时为 0 */
    private BigDecimal amount;

    /** 赠送（不计价） */
    private Boolean isGift;

    private String remark;
    private Integer sort;
    private LocalDateTime createTime;

    // ==================== 设计器：点位（本次新增） ====================

    /**
     * 点位中心坐标（原图像素，相对户型图左上角）
     *
     * 为空表示「还没放到图上」：PlanEditor 里配好的明细天然就是这种状态，
     * 设计器把它拖到画布上时才写入坐标。不要用 0,0 表示未放置 ——
     * 0,0 是图片左上角，是一个合法落点，两者必须区分。
     */
    private BigDecimal posX;
    private BigDecimal posY;

    /** 1 灯 / 2 开关 / 3 插座 / 4 传感器 / 5 窗帘 / 6 空调 / 7 面板 / 8 其他 / 9 AP */
    private Integer pointType;

    /** 图标旋转角度（0-359，顺时针） */
    private Integer rotation;

    /** 前端图标标识，如 light-ceiling；为空时前端按 pointType 兜底 */
    private String iconKey;

    /**
     * 绑定的真实设备（iot_device.id）。
     *
     * 与 productId 并存不是重复：productId 是「这套方案要卖的产品」，
     * deviceId 是「这户实际装的那台设备」。同一个产品在图上可以有多个点位，
     * 分别绑不同的真实设备（比如客厅三盏同型号筒灯）。
     */
    private Long deviceId;

    /**
     * 画布上的显示尺寸（px，按原图像素）。
     *
     * 不给全局默认值：主灯该比小传感器大一圈，图才像真的。
     * null 时前端用 22px。
     */
    private Integer pointSize;

    /**
     * 未绑 HA 实体时的本地状态（虚拟设备），JSON 字符串（jsonb 列）
     *
     * 为什么需要它：HA 是**可选**的。没配 HA 时界面上的开关/滑杆也必须能点、状态必须变，
     * 否则客户演示时整个界面是死的。绑了实体时以设备回读为准，此字段忽略。
     *
     * 用 jsonb 而不是一堆强类型列：不同 domain 字段不同（灯有亮度色温、窗帘有开合、
     * 空调有目标温度），列会膨胀成十几列且大半为空。
     */
    @TableField(value = "local_state", typeHandler = JsonbTypeHandler.class)
    private String localState;

    /**
     * 点位级专业参数 JSON（照度 / WiFi 参数覆盖），jsonb 列
     *
     * 必须走 {@link JsonbTypeHandler}：PG 强类型，setString 写 jsonb 会报类型不匹配。
     * 空对象 {@code {}} 表示清空参数覆盖；null 表示老客户端未传、保持原值。
     */
    @TableField(value = "params_json", typeHandler = JsonbTypeHandler.class)
    private String paramsJson;
}
