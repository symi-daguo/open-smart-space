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
 * 方案房间 DO
 *
 * 用 TenantBaseDO 的子集（不继承），因为房间是方案的从属实体，
 * 不需要独立的 creator/updater/deleted，删方案时级联删。
 *
 * 注意：不继承 TenantBaseDO 不代表没有租户隔离 —— 租户拦截器按 TableInfo 判定，
 * 只要 DO 存在就会拼 tenant_id；这里手写的 tenantId 字段只为让 insert 后能读回值。
 *
 * 坐标系：所有 *_x / *_y / w / h 都是**原图像素**，原点在户型图左上角（y 向下）。
 */
@TableName(value = "plan_room", autoResultMap = true)
@Data
public class PlanRoomDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;
    private Long planId;
    private String name;
    private Integer sort;
    private LocalDateTime createTime;

    // ==================== 设计器：轮廓（本次新增） ====================

    /** 挂在哪张户型图上；null 表示还没放置到图上（设计器右侧「未放置房间」） */
    private Long floorplanId;

    /** 1 矩形 / 2 多边形。为空按矩形处理 */
    private Integer shapeType;

    /** 矩形轮廓：左上角 + 宽高（原图像素） */
    private BigDecimal rectX;
    private BigDecimal rectY;
    private BigDecimal rectW;
    private BigDecimal rectH;

    /**
     * 多边形顶点，jsonb 数组：[{"x":10,"y":20},...]
     *
     * 必须加 typeHandler，且类上要 autoResultMap = true：
     * PG 是强类型，用 setString 写 jsonb 会报
     * 「column "polygon" is of type jsonb but expression is of type character varying」。
     */
    @TableField(value = "polygon", typeHandler = JsonbTypeHandler.class)
    private String polygon;

    /** 实际面积（㎡）：前端按 scale_ratio 算好传进来，后端只存不算 */
    private BigDecimal areaSqm;

    /**
     * 房间功能类型 key：living/dining/kitchen/bedroom/bathroom/study/closet/balcony/
     * corridor/office/meeting/reception/other；空串表示清空，null 表示老客户端未传、保持原值
     */
    private String roomType;
}
