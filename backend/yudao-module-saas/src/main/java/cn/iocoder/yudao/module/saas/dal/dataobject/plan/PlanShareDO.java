/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.plan;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 方案客户分享 DO
 *
 * <p><b>为什么分享要独立成表</b>：一个方案可能同时发给多个客户（有效期不同、口径不同），
 * 单个 token 列装不下；撤销后还要留记录可追溯，塞进 {@code plan_main} 会把业务表搞脏。
 *
 * <p><b>安全边界</b>：分享页拿到的数据由
 * {@code PlanShareServiceImpl#buildPublicData} 重新组装，
 * 价格 / 成本 / 内部备注一律不给。<b>不要直接把 PlanDesignerRespVO 原样吐出去</b> ——
 * 那个 VO 里带 originPrice / finalPrice / amount，等于把报价单发给客户。
 *
 * @see cn.iocoder.yudao.module.saas.service.plan.PlanShareServiceImpl
 */
@TableName("plan_share")
@Data
@EqualsAndHashCode(callSuper = true)
public class PlanShareDO extends TenantBaseDO {

    /** 演示模式：点场景只在浏览器里播动画，不下发真机 */
    public static final int MODE_DEMO = 1;

    /** 验收模式：现场核对用，{@code allowDevice} 可打开真机下发 */
    public static final int MODE_ACCEPT = 2;

    /** 有效 */
    public static final int STATUS_VALID = 0;

    /** 已撤销：链接立刻失效，但记录留着 */
    public static final int STATUS_REVOKED = 1;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 方案编号 */
    private Long planId;

    /** 免登录访问令牌（SecureRandom base62，32 位） */
    private String token;

    /** 1 = 演示 / 2 = 验收 */
    private Integer mode;

    /**
     * 是否允许分享页控制真机
     *
     * <p>默认 false。客户不是业主，在微信里误点「回家模式」把人家灯打开是事故。
     * 只有业主现场验收时才由业务员打开。
     */
    private Boolean allowDevice;

    /**
     * 是否向客户展示报价
     *
     * <p>售价是客户本来就该看的（这就是报价单）；内部备注、成本、毛利另有一层清洗。
     * 关掉这个开关就退回「只给方案不给价」。
     */
    private Boolean allowPrice;

    /** 过期时间；为空表示长期有效 */
    private LocalDateTime expireTime;

    private Integer viewCount;

    private LocalDateTime lastViewTime;

    /** 0 = 有效 / 1 = 已撤销 */
    private Integer status;

    private String remark;
}
