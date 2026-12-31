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
 * 奖品 DO
 *
 * <p>iconSvg 存自绘 SVG 源码，前端直接渲染 —— 不使用任何第三方图片素材，规避版权风险。
 */
@TableName("mkt_game_prize")
@Data
@EqualsAndHashCode(callSuper = true)
public class GamePrizeDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long activityId;
    private String name;

    /** 1 实物 2 积分 3 谢谢参与 */
    private Integer prizeType;

    /** 积分奖品的分值 */
    private Integer points;

    private Integer total;
    private Integer remaining;

    /** 相对权重，非百分比 */
    private Integer weight;

    /**
     * 图标名（Iconify 集合，如 mdi:cup）
     *
     * <p>优先于 iconSvg 使用。MDI / Tabler 这些集合都是可商用的开源矢量图标，
     * 含义比手画的几何图形准确得多，而且换图只改一个名字、不用重新出图。
     */
    private String iconName;

    /** 自绘 SVG 源码（iconName 为空时的兜底，或运营想放自定义图） */
    private String iconSvg;

    private Integer sort;
    /** 0 停用 1 启用 */
    private Integer status;
}
