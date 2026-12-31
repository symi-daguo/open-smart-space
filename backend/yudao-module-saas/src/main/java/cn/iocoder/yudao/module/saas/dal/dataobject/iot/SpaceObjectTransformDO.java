/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.iot;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 空间对象位姿 / 缩放覆盖 DO
 *
 * transform 表只存人工覆盖行；未覆盖项从 manifest 动态计算（anchor=0、rot=0、scale=1、
 * source=manifest、revision=0），不预填。
 */
@TableName(value = "iot_space_object_transform", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class SpaceObjectTransformDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属空间包 iot_space_package.id */
    private Long packageId;

    /** 包内对象标识（manifest.objects[].object_id） */
    private String objectId;

    /** 锚点 X（米） */
    private BigDecimal anchorX;

    /** 锚点 Y（米） */
    private BigDecimal anchorY;

    /** 锚点 Z（米） */
    private BigDecimal anchorZ;

    /** 绕 X 轴旋转角（度） */
    private BigDecimal rotX;

    /** 绕 Y 轴旋转角（度） */
    private BigDecimal rotY;

    /** 绕 Z 轴旋转角（度） */
    private BigDecimal rotZ;

    /** X 缩放系数 */
    private BigDecimal scaleX;

    /** Y 缩放系数 */
    private BigDecimal scaleY;

    /** Z 缩放系数 */
    private BigDecimal scaleZ;

    /** override=人工覆盖；manifest=来自包默认值（不落库） */
    private String source;

    /** 乐观锁版本号，每次写入 +1 */
    private Integer revision;
}
