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
 * 打分记录 DO
 *
 * <p>一行 = 一次扫码打分。openid 唯一（同一场次同一人只能一票），
 * 这也是「到场判定」的依据 —— 本场有记录即视为该用户到场。
 */
@TableName("edu_score_record")
@Data
@EqualsAndHashCode(callSuper = true)
public class ScoreRecordDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long eventId;
    private Long sessionId;

    private String openid;
    private String nickname;
    private String avatar;

    /** 课程专业度 1-10 */
    private Integer d1Major;
    /** 内容实用性 1-10 */
    private Integer d2Practical;
    /** 现场表达力 1-10 */
    private Integer d3Expression;
    /** 课件精致度 1-10 */
    private Integer d4Courseware;
    /** 价值启发性 1-10 */
    private Integer d5Inspiring;

    /** 总分 = 5 维之和，冗余存一份便于按单票排序剔除差额票 */
    private Integer total;

    /** 0 有效 1 后台作废 */
    private Integer invalid;
    private String invalidReason;
    private String clientIp;
}
