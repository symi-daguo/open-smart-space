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

import java.time.LocalDateTime;

/**
 * 设备实体 DO（本地状态影子）
 *
 * 一条记录 = HA 里的一个实体（entity_id），例如 light.ke_ting_zhu_deng。
 *
 * 为什么要把 HA 的实体落到本地表，而不是每次列表页都去问 HA：
 *   HA 的 /api/states 一次返回全部实体（几百条），它的前端和自动化也吃这台机器的资源。
 *   门店后台打开设备列表是「高频低变化」的场景，每次都代理去 HA，HA 那边会明显变卡。
 *   所以本地留一份快照，列表页只读库；点「刷新」或点「同步」时再回源。
 *
 * 重要：这里的 state / attributes 是**快照**，不保证实时。
 *   真实状态以 HA 为准（HA 变了我们不会收到推送，除非以后接 WebSocket 订阅）。
 *   任何「按设备状态做判断」的业务逻辑都必须先 refreshState，不能拿列表页读到的值当实时值。
 *
 * 字段来源分两类，同步时绝不能互相覆盖：
 *   1. HA 侧（同步会写）：state / attributes / available / lastChanged / lastSynced /
 *      friendlyName / domain / deviceClass
 *      其中 friendlyName 允许人工改（重命名到门店习惯的叫法），同步只在 HA 有值时才覆盖
 *   2. 本地维护（同步绝不碰）：productId / projectId / roomName / remark / areaName
 *      —— 这几列是把「HA 实体」挂到「方案里的产品/项目的房间」上的唯一线索，
 *      被 HA 的同步刷掉就等于手工关联全丢了。
 */
@TableName(value = "iot_device", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class DeviceDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属 HA 实例，对应 iot_ha_instance.id */
    private Long instanceId;

    /** HA 实体 ID，如 light.ke_ting_zhu_deng */
    private String entityId;

    /** 显示名，默认取 attributes.friendly_name，允许人工改短 */
    private String friendlyName;

    /** 域：light / switch / cover / climate / sensor ... 取自 entityId 的前缀 */
    private String domain;

    /** 设备类别：temperature / motion / door ... 取自 attributes.device_class，只对 sensor 类有意义 */
    private String deviceClass;

    /** 区域（客厅/主卧）。HA 的 states 接口不带区域，只能人工或后续用注册表接口补 */
    private String areaName;

    private String manufacturer;

    private String model;

    /** 关联本地产品库 prd_product.id，代表「这台设备是当初方案里的哪个产品」 */
    private Long productId;

    /** 关联项目 prj_project.id */
    private Long projectId;

    /** 方案里的房间名（和 areaName 是两套：areaName 是 HA 的，roomName 是方案里的叫法） */
    private String roomName;

    /**
     * 当前状态快照：on / off / 25.5 / open ...
     *
     * 列宽 64，HA 有些传感器会返回长字符串（如天气描述拼接），
     * 写入前会截断，宁可丢尾巴也不能让整批 upsert 因为超长失败。
     */
    private String state;

    /** HA 返回的完整 attributes，原样存 jsonb，前端展示/排查都靠它 */
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String attributes;

    /** 是否可用：HA 里实体变成 unavailable 时置 false，前端用它灰掉该行 */
    private Boolean available;

    /** HA 侧的 last_changed（已换算到服务器时区），不是本地修改时间 */
    private LocalDateTime lastChanged;

    /** 本地最后一次回源的时间，用来告诉用户「这份数据有多旧」 */
    private LocalDateTime lastSynced;

    private String remark;
}
