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
 * 评分场次 DO
 *
 * <p>一场 = 一位讲师的一次授课。可关联排课课次（scheduleId），也可临时上场没有排课。
 */
@TableName("edu_scoring_session")
@Data
@EqualsAndHashCode(callSuper = true)
public class ScoringSessionDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long eventId;
    private Long scheduleId;
    private Long teacherId;

    /** 讲师名快照：讲师改名或离职后，历史榜单仍显示当时的名字 */
    private String teacherName;

    private Integer sessionNo;

    /** 0 未开始 1 打分中 2 已关闭 3 已抽奖 4 已结束 */
    private Integer status;

    /** 本场打分窗口秒数快照：开启时从活动复制过来，之后改活动不影响已在跑的场次 */
    private Integer scoringSeconds;

    private java.time.LocalDateTime scoreOpenTime;
    private java.time.LocalDateTime scoreCloseTime;
    private String remark;
}
