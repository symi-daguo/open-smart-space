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
 * 签到/抽奖活动 DO
 *
 * <p>一个活动可以同时开签到与抽奖：签到攒积分与次数，抽奖消耗。
 */
@TableName("mkt_game_activity")
@Data
@EqualsAndHashCode(callSuper = true)
public class GameActivityDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String name;

    /** 1 只签到 2 只抽奖 3 签到+抽奖 */
    private Integer type;

    private java.time.LocalDate startDate;
    private java.time.LocalDate endDate;

    /** 0 草稿 1 进行中 2 已结束 */
    private Integer status;

    /** 每日签到得分 */
    private Integer signPoints;
    /** 连签加成 JSON：{"3":10,"7":30} */
    private String streakBonus;
    /** 每次抽奖消耗积分，0 表示只消耗次数 */
    private Integer drawCost;
    private String remark;
}
