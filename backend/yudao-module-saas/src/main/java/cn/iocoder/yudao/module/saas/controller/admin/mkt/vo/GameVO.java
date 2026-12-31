/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.mkt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

/**
 * 签到/抽奖相关的 VO
 *
 * <p>放在一个文件里用静态内部类：这几个 VO 都很小（3~8 个字段），
 * 拆成 8 个文件只会让目录难扫。真正有独立生命周期的 VO 才单独建。
 */
public class GameVO {

    @Schema(description = "活动保存")
    @Data
    public static class ActivitySave {
        private Long id;
        @NotEmpty(message = "活动名称不能为空")
        private String name;
        /** 1 只签到 2 只抽奖 3 签到+抽奖 */
        private Integer type;
        private LocalDate startDate;
        private LocalDate endDate;
        private Integer signPoints;
        /** 连签加成 JSON：{"3":10,"7":30} */
        private String streakBonus;
        private Integer drawCost;
        private String remark;
    }

    @Schema(description = "奖品保存")
    @Data
    public static class PrizeSave {
        private Long id;
        @NotNull(message = "活动编号不能为空")
        private Long activityId;
        @NotEmpty(message = "奖品名称不能为空")
        private String name;
        /** 1 实物 2 积分 3 谢谢参与 */
        private Integer prizeType;
        private Integer points;
        private Integer total;
        private Integer weight;
        /** 图标名，如 mdi:cup 或 mdi:trophy-variant（开源可商用） */
        private String iconName;
        /** 自绘 SVG 源码（图标名为空时用） */
        private String iconSvg;
        private Integer sort;
        private Integer status;
    }

    @Schema(description = "签到请求（H5）")
    @Data
    public static class SignReq {
        @NotNull(message = "租户不能为空")
        private Long tenantId;
        @NotNull(message = "活动不能为空")
        private Long activityId;
        @NotEmpty(message = "openid 不能为空")
        private String openid;
        private String nickname;
    }

    @Schema(description = "抽奖请求（H5）")
    @Data
    public static class DrawReq {
        @NotNull(message = "租户不能为空")
        private Long tenantId;
        @NotNull(message = "活动不能为空")
        private Long activityId;
        @NotEmpty(message = "openid 不能为空")
        private String openid;
    }

    @Schema(description = "签到结果")
    @Data
    public static class SignResp {
        private Integer streak;
        private Integer gainedPoints;
        private Integer totalPoints;
        private Integer drawChances;
        /** 今天是否已经签过（重复签到返回 true，前端显示「今天已签到」而不是报错） */
        private Boolean alreadySigned;
    }

    @Schema(description = "抽奖结果")
    @Data
    public static class DrawResp {
        private Long prizeId;
        private String prizeName;
        private Integer prizeType;
        private Integer gainedPoints;
        private Integer remainingChances;
        private Integer totalPoints;
        /** 中奖扇区在奖品列表里的下标，前端据此把指针停在那格 */
        private Integer prizeIndex;
    }
}
