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

/**
 * 空间场景 → HA 原生实体 / 本地场景绑定 DO
 *
 * scenes 在包内仅存绑定行；未绑定时从 manifest 动态读取。
 */
@TableName(value = "iot_space_scene_binding", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class SpaceSceneBindingDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属空间包 iot_space_package.id */
    private Long packageId;

    /** 包内场景标识（manifest.scenes[].scene_key） */
    private String sceneKey;

    /** 绑定的本地场景 iot_scene.id */
    private Long sceneId;

    /** HA 原生场景实体 ID（scene.xxx），为空表示未绑原生 */
    private String nativeEntityId;

    /** 场景显示名（冗余自 manifest） */
    private String name;

    /** 场景动作条数（冗余自 manifest） */
    private Integer actionCount;

    /** 乐观锁版本号，每次写入 +1 */
    private Integer revision;
}
