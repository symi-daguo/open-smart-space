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
 * 方案分享页客户回执 DO
 *
 * <p><b>为什么独立成表，而不是在 plan_share 上加几个状态列</b>：
 * 客户对一份方案可以「先有疑问 → 再预约沟通 → 最后确认」，每一次动作都要留痕可追溯
 * （谁、什么时候、留了什么话、销售处理了没有）；状态列只能存最后一次，会把过程丢掉。
 * 分享链接的「是否已确认 / 回执数 / 待处理数」都由本表实时汇总，不另外存冗余状态，
 * 避免「回执表写成功、分享表状态没更新」的两头对不上。
 *
 * <p><b>安全边界</b>：回执由免登录的客户提交（凭 token），
 * 因此 {@code submitIp} 只用于内部审计，任何公开接口都不回传；
 * 管理端列表接口按方案做部门归属校验（与 {@link PlanShareDO} 同一套口径）。
 *
 * @see cn.iocoder.yudao.module.saas.service.plan.PlanShareReceiptServiceImpl
 */
@TableName("plan_share_receipt")
@Data
@EqualsAndHashCode(callSuper = true)
public class PlanShareReceiptDO extends TenantBaseDO {

    /** 确认方案：客户认可当前方案 / 报价（方案确认率 C3 的分子来源） */
    public static final int TYPE_CONFIRM = 1;

    /** 有疑问：客户对方案内容或报价有疑问，等顾问解答 */
    public static final int TYPE_QUESTION = 2;

    /** 想调整方案：客户希望改配置 / 换产品 / 调预算 */
    public static final int TYPE_ADJUST = 3;

    /** 预约沟通：客户希望顾问联系或到店 / 上门沟通 */
    public static final int TYPE_APPOINT = 4;

    /** 待处理：回执已收到，销售还没跟进 */
    public static final int STATUS_PENDING = 0;

    /** 已处理：销售已跟进并填写处理备注 */
    public static final int STATUS_HANDLED = 1;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属分享记录 plan_share.id */
    private Long shareId;

    /** 所属方案 plan_main.id（冗余，便于按方案汇总回执） */
    private Long planId;

    /** 回执类型：1=确认方案 2=有疑问 3=想调整方案 4=预约沟通 */
    private Integer receiptType;

    /** 客户留言（可空，最长 500 字） */
    private String content;

    /** 联系人称呼（可空） */
    private String contactName;

    /** 联系电话（可空；仅后台与人工跟进可见，公开接口不回传） */
    private String contactPhone;

    /** 处理状态：0=待处理 1=已处理 */
    private Integer status;

    /** 销售处理备注 */
    private String handleRemark;

    /** 处理时间 */
    private LocalDateTime handleTime;

    /** 处理人（后台用户编号） */
    private Long handlerId;

    /** 提交来源 IP（仅内部审计留痕，不对外返回） */
    private String submitIp;
}