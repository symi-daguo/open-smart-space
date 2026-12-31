/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.screen;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 大屏组件配置（screen_widget_config）
 *
 * 一行 = 大屏上的一个卡片/图表/面板。
 * widgetKey 是稳定标识（代码按它取数），label 只用于后台显示，改名不影响逻辑。
 */
@TableName("screen_widget_config")
@Data
@EqualsAndHashCode(callSuper = true)
public class ScreenWidgetConfigDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 稳定标识：energy.power / chart.trend 等 */
    private String widgetKey;

    /** kpi / chart / panel */
    private String widgetType;

    /** 后台显示名 */
    private String label;

    private Boolean enabled;

    private Integer sort;

    /** 卡片自己的数据参数（JSON）：{projectId: 门店, domains: [light,switch]} */
    private String configJson;

    private String remark;
}
