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
 * 方案分享页活动时间线 DO。
 *
 * <p>记录客户在分享页上的行为轨迹：打开、翻页、停留、提交回执、设备操作。
 * 销售在管理端按方案回看「客户看了哪几层、停了多久、有没有留疑问」，
 * 作为跟进优先级与方案调整的依据。
 *
 * <p><b>安全边界</b>：{@code clientIp} / {@code userAgent} 只用于内部审计，
 * 管理端时间线接口不返回这两个字段；公开端只凭 token 上报，不接受任何 planId 入参。
 */
@TableName("plan_share_activity")
@Data
@EqualsAndHashCode(callSuper = true)
public class PlanShareActivityDO extends TenantBaseDO {

    /** 打开分享页 */
    public static final String TYPE_OPEN = "open";
    /** 翻到某一层 / 某一页 */
    public static final String TYPE_PAGE = "page";
    /** 本次可见停留时长 */
    public static final String TYPE_DWELL = "dwell";
    /** 提交回执 */
    public static final String TYPE_RECEIPT = "receipt";
    /** 设备操作 */
    public static final String TYPE_CONTROL = "control";

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属分享记录 plan_share.id */
    private Long shareId;

    /** 所属方案 plan_main.id（冗余，便于按方案汇总） */
    private Long planId;

    /** 活动类型：open / page / dwell / receipt / control */
    private String activityType;

    /** 翻页页码（page 类型使用） */
    private Integer pageNo;

    /** 本次可见停留时长毫秒（dwell 类型使用） */
    private Integer dwellMs;

    /** 活动详情（截断 200 字符；不写客户联系方式 / 留言正文） */
    private String detail;

    /** 来源 IP（仅内部审计，管理端时间线不返回） */
    private String clientIp;

    /** 浏览器 UA（仅内部审计，管理端时间线不返回） */
    private String userAgent;

    private LocalDateTime createTime;
}
