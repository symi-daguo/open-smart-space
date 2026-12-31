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
 * 结算结果 DO
 *
 * <p>一行 = 一位讲师在一个活动里的最终成绩。讲师在活动里可能有多场，票数按讲师合并。
 */
@TableName("edu_scoring_result")
@Data
@EqualsAndHashCode(callSuper = true)
public class ScoringResultDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long eventId;
    private Long teacherId;
    private String teacherName;

    /** 该讲师的有效票数（已去掉作废票） */
    private Integer validVotes;
    /** 结算时的全场基准 N（快照，便于解释当时算法） */
    private Integer baseN;
    /** 被剔除的差额票数 = validVotes - baseN */
    private Integer droppedVotes;
    /** 最终成绩 = 保留的 N 张票的 5 维度总分之和，最大 N*50 */
    // 五个维度的总分：保留 N 张票后逐维求和（不是平均）
    private Integer d1Total;
    private Integer d2Total;
    private Integer d3Total;
    private Integer d4Total;
    private Integer d5Total;

    private Integer finalScore;
    private Integer rankNo;
    private java.time.LocalDateTime settleTime;
}
