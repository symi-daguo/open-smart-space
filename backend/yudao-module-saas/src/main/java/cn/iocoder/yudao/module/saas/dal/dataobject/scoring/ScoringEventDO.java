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
 * 导师评分活动 DO
 *
 * <p>一次活动 = 若干场（每场一位讲师的一次授课）。赛后按活动统一结算算榜。
 */
@TableName("edu_scoring_event")
@Data
@EqualsAndHashCode(callSuper = true)
public class ScoringEventDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String name;
    private String description;

    /** 0 草稿 1 进行中 2 已结束 3 已结算 */
    private Integer status;

    /** 每场打分窗口秒数，默认 120（原文：固定 2 分钟） */
    private Integer scoreSeconds;

    /** 结算时算出的全场基准 N（有票导师里的最低有效票数） */
    private Integer baseN;

    private java.time.LocalDateTime settleTime;
    private String remark;
}
