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

import java.time.LocalDateTime;

/**
 * 板块联动规则（saas_linkage_rule）
 *
 * <p>和 {@link ModuleSettingDO} 不同：这里只存「租户配置过」的行 —— 没配置过 = 未启用。
 * 联动会真的往业务表里写数据（自动建售后工单），默认必须是关的，不能因为升级就替客户打开。
 *
 * <p>规则本身（叫什么、什么条件触发、要配什么参数）写在
 * {@link cn.iocoder.yudao.module.saas.service.linkage.LinkageRuleRegistry} 里，
 * 表里只存开关、配置与最近一次触发结果。
 */
@TableName("saas_linkage_rule")
@Data
@EqualsAndHashCode(callSuper = true)
public class LinkageRuleDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 规则编码，见 LinkageRuleRegistry */
    private String ruleCode;

    /** 是否启用 */
    private Boolean enabled;

    /** 规则参数（JSON）：目前只有 typeId（自动建单用的售后类型） */
    private String configJson;

    /** 累计触发次数 */
    private Integer triggerCount;

    /** 最近一次触发时间 */
    private LocalDateTime lastTriggerTime;

    /** 最近一次触发结果（成功写「已生成工单 xxx」，失败写失败原因） */
    private String lastTriggerResult;

    /** 最近一次触发产出的业务单号（工单号） */
    private String lastTriggerRef;
}