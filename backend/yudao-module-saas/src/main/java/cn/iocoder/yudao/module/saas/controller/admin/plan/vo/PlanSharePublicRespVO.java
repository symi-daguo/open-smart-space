/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 客户分享页数据（免登录）
 *
 * <p><b>这个 VO 存在的唯一理由就是「裁剪」</b>。
 * {@link PlanDesignerRespVO} 里带 originPrice / finalPrice / amount / discount，
 * 那是内部配单用的，直接发给客户等于把报价单和成本一起送出去。
 * 所以分享接口拿到的不是设计器 VO 的原始副本，而是经过
 * {@code PlanShareServiceImpl#stripPrices} 洗过一遍的版本。
 *
 * <p><b>改 {@link PlanDesignerRespVO} 加字段时，必须回头看 stripPrices</b> ——
 * 新加的敏感字段不会自动被剥掉，只会悄悄泄漏。
 */
@Schema(description = "管理后台 - 客户分享页数据 Response VO")
@Data
public class PlanSharePublicRespVO {

    @Schema(description = "分享令牌")
    private String token;

    @Schema(description = "1=演示(只播动画) 2=验收(允许下真机)")
    private Integer mode;

    @Schema(description = "是否允许控制真机")
    private Boolean allowDevice;

    /** 是否展示报价（前端据此决定要不要渲染报价清单） */
    private Boolean allowPrice;

    @Schema(description = "过期时间，空=长期有效")
    private LocalDateTime expireTime;

    @Schema(description = "客户是否已确认本方案（分享页提交过「确认方案」回执）")
    private Boolean confirmed;

    @Schema(description = "最近一次确认时间（confirmed=true 时有值）")
    private LocalDateTime confirmTime;

    @Schema(description = "方案数据（已剥离价格字段）")
    private PlanDesignerRespVO plan;

    @Schema(description = "本方案能演示的场景")
    private List<SceneVO> scenes = new ArrayList<>();

    /**
     * 设备实体 → 点位编号
     *
     * <p>场景动作只写 {@code entityId}（如 {@code light.kitchen_ceiling}），
     * 而画布上的点位是按 {@code plan_item.id} 组织的。前端要播动画，必须先知道
     * 「这条动作打在哪个点上」，这个映射就是那座桥。
     *
     * <p>放在响应里由后端算，而不是让前端自己按 deviceId 去比对：
     * 前端拿到的点位里没有 entityId 字段（那是设备表的东西），
     * 让前端为了播个动画多拉一次设备列表不划算。
     */
    @Schema(description = "HA 实体 → 点位编号，前端据此把场景动作落到画布上")
    private Map<String, Long> entityItemMap = new java.util.LinkedHashMap<>();

    /**
     * 方案交付册（价格已剥离）
     *
     * <p>客户拿到的是一条 HTML 链接，光有能点的户型图不算「看设计」——
     * 需求、空间、场景、设备、交付说明都在册子里。所以分享页把册子整本下发，
     * 由前端纵向逐页排开。
     *
     * <p>走 {@code PlanDocService#getForShare}（专门的价格剥离出口），
     * 不是 {@code getByPlanId} 加参数 —— 加参数迟早有一处误传 true，
     * 而那种错不报错，只会变成一次把单价发给客户的事故。
     *
     * <p>门店没做过册子时为 null，前端只渲染交互演示区。
     */
    @Schema(description = "方案交付册（价格已剥离；门店未生成时为 null）")
    private PlanDocRespVO doc;

    // ==================== 场景 ====================

    @Schema(description = "场景（只保留渲染动画需要的字段）")
    @Data
    public static class SceneVO {

        private Long id;

        private String name;

        @Schema(description = "分类：回家 / 离家 / 观影 …")
        private String category;

        private String description;

        @Schema(description = "动作列表，按 delayMs 升序")
        private List<ActionVO> actions = new ArrayList<>();

        @Schema(description = "本方案匹配到的动作数（没有匹配点位的那几条，播动画时会被跳过）")
        private Integer matchedActions;

        @Schema(description = "动作总数")
        private Integer totalActions;
    }

    @Schema(description = "场景动作")
    @Data
    public static class ActionVO {

        @Schema(description = "HA 实体，如 light.kitchen_ceiling")
        private String entityId;

        private String domain;

        private String service;

        @Schema(description = "服务参数，如 {brightness: 200}")
        private Map<String, Object> data;

        @Schema(description = "相对场景开始的延迟毫秒")
        private Integer delayMs;
    }
}
