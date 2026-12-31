/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.system;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 板块开关配置（saas_module_setting）
 *
 * <p>只存「与默认值不同」的行：没配置过的板块走 {@link cn.iocoder.yudao.module.saas.framework.module.ModuleRegistry}
 * 里的默认值。这样新增板块不需要给每个租户补数据，升级也不会把客户的开关冲掉。
 */
@TableName("saas_module_setting")
@Data
@EqualsAndHashCode(callSuper = true)
public class ModuleSettingDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 板块编码，见 ModuleRegistry */
    private String moduleCode;

    /** 是否启用：false = 菜单隐藏 + 接口 404 + Agent 工具下架 */
    private Boolean enabled;

    /** 排序覆盖值，空表示用默认排序 */
    private Integer sort;
}