/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.scoring;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 抽奖记录 DO
 */
@TableName("edu_scoring_draw")
@Data
@EqualsAndHashCode(callSuper = true)
public class ScoringDrawDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long eventId;
    private Long sessionId;
    private String winnerOpenid;
    private String winnerNickname;
    private String prizeName;

    /** 0 已开奖待确认 1 已确认到场 2 未到场弃奖 */
    private Integer status;

    private java.time.LocalDateTime drawTime;
    private java.time.LocalDateTime confirmTime;
    private String remark;
}
