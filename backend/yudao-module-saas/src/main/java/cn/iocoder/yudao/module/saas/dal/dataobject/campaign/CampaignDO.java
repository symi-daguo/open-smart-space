/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.campaign;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 获客活动 */
@TableName("mkt_campaign")
@Data
@EqualsAndHashCode(callSuper = true)
public class CampaignDO extends BaseDO {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long deptId;
    private String name;
    private String channel;
    /** 0 草稿 1 进行中 2 已结束 */
    private Integer status;
    private BigDecimal budget;
    private LocalDate startDate;
    private LocalDate endDate;
    private Integer leadCount;
    private String remark;
}
