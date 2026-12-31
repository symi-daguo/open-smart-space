/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.plan;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.saas.framework.mybatis.JsonbTypeHandler;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 方案 DO
 *
 * 设计要点：
 *  - total_amount 是折前总额，final_amount 是折后总额，两个都存
 *  - discount 存折扣率（0.85 表示 8.5 折），不存折扣金额 —— 逐行重算不会累积误差
 */
@TableName(value = "plan_main", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class PlanDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long deptId;
    private Long customerId;
    private String projectName;
    private String planNo;
    private String name;
    private String description;

    /** 1 草稿 2 待签单 3 已签约 4 施工中 5 已完工 */
    private Integer status;

    /** 折前总额 */
    private BigDecimal totalAmount;
    /** 折扣率，0.85 表示 8.5 折 */
    private BigDecimal discount;
    /** 折后总额 */
    private BigDecimal finalAmount;

    private Boolean isTemplate;

    /**
     * 一键下单生成的销售单（为空表示还没下过）
     *
     * 这四列同时承担两件事：反查（单据侧能找回方案）+ 幂等锚点
     * （= null 才允许下单，CAS 条件更新就打在 sale_order_id 上，见 PlanConvertMapper）。
     * 加列后必须在这里补字段，否则 MP 落库时这几列永远是 null。
     */
    private Long saleOrderId;
    /** 销售单号快照：报错时直接说「已生成过 XSxxx」，不用再查一次单据 */
    private String saleOrderNo;
    private Long projectOutId;
    private String projectOutNo;

    /** 乐观锁版本号；快照保存按 expectedRevision 原子递增，冲突时提示刷新 */
    private Integer revision;

    /**
     * 方案级分析元数据 JSON（circuits / dimensions 等），jsonb 列
     *
     * 必须走 {@link JsonbTypeHandler}；null 表示老客户端未传、保持原值。
     */
    @TableField(value = "analysis_json", typeHandler = JsonbTypeHandler.class)
    private String analysisJson;

    // ==================== 与 A 侧 AI 工作台的对接位（v1.2.0 B-1） ====================

    /** A 侧（智能家居 AI 工作台）返回的方案 id（不透明字符串，跨端不解析） */
    private String aiExtPlanId;
    /** A 侧方案封面图链接（尽力读取，可为空） */
    private String aiCoverUrl;
    /** 最近一次同步时间 */
    private LocalDateTime aiSyncedAt;
}
