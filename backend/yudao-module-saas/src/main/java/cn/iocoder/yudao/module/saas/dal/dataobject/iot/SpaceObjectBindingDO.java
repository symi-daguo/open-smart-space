/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.iot;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.saas.framework.mybatis.JsonbTypeHandler;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 空间对象 → HA 设备绑定 DO
 *
 * 一个对象最多绑定一个设备；解绑采用「删除行」更简单。
 * gaps_json 为 jsonb，必须走 JsonbTypeHandler。
 */
@TableName(value = "iot_space_object_binding", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class SpaceObjectBindingDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属空间包 iot_space_package.id */
    private Long packageId;

    /** 包内对象标识（manifest.objects[].object_id） */
    private String objectId;

    /** 对象声明的设备 UID（包内唯一） */
    private String deviceUid;

    /** 绑定的本地设备 iot_device.id */
    private Long deviceId;

    /** 绑定设备所属 HA 实例 */
    private Long instanceId;

    /** HA 实体 ID */
    private String entityId;

    /** 设备域：light / switch / climate / cover ... */
    private String domain;

    /** 显示名 */
    private String friendlyName;

    /** 匹配级别：exact / uid / name / none */
    private String matchLevel;

    /** 匹配置信度 0.00~1.00 */
    private BigDecimal confidence;

    /** 候选差距说明 JSON */
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String gapsJson;

    /** manual=手动绑定 auto=自动提案绑定 */
    private String source;

    /** 1=已绑 0=未绑（解绑删除行） */
    private Integer bindStatus;

    /** 乐观锁版本号，每次写入 +1 */
    private Integer revision;
}
