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
 * 活动用户 DO（积分与抽奖次数）
 */
@TableName("mkt_game_user")
@Data
@EqualsAndHashCode(callSuper = true)
public class GameUserDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long activityId;
    private String openid;
    private String nickname;

    private Integer points;
    /** 抽奖次数：签到一次 +1，抽奖一次 -1 */
    private Integer drawChances;
    /** 累计签到天数 */
    private Integer signDays;
    private java.time.LocalDate lastSignDate;
}
