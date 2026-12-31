/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.stats;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 首页工作台卡片配置
 *
 * 卡片是数据不是代码：加一张卡片只插一行，前端按 widget_key 找对应渲染器，
 * 这样「哪些卡片上首页、什么顺序」不用发版。
 */
@TableName("workbench_widget_config")
@Data
@EqualsAndHashCode(callSuper = true)
public class WorkbenchWidgetDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @Schema(description = "稳定标识，如 kpi.month.sign")
    private String widgetKey;

    @Schema(description = "kpi / chart / panel / table")
    private String widgetType;

    private String label;

    private Boolean enabled;

    private Integer sort;

    private String remark;

}
