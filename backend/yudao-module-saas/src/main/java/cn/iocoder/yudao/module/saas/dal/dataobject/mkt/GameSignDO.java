/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.mkt;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 签到记录 DO：一人一天一条
 */
@TableName("mkt_game_sign")
@Data
@EqualsAndHashCode(callSuper = true)
public class GameSignDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long activityId;
    private String openid;
    private java.time.LocalDate signDate;
    /** 本次是连续第几天 */
    private Integer streak;
    /** 本次获得积分（含连签加成） */
    private Integer points;
}
