/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.contract;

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
 * 电子合同 DO
 *
 * 这一行是「合同」的全部事实，文件只是它的渲染结果：
 *   field_values 是内容，pdf_url 是未签署版，signed_pdf_url 是签章版，
 *   content_hash / prev_hash / sign_log 是「这份文件从没被改过」的证据。
 *
 * 状态机（Service 强校验）：
 *   1 草稿 →（generate-pdf）2 待签署 →（sign）3 已签署；1/2 → 4 已作废
 * 3 一旦落库不可回退、不可再生成 PDF —— 签过的文件再改一次就等于换了一版合同，
 * 那是「另开一张新合同」而不是「编辑这张」。
 */
@TableName(value = "ele_contract", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class EleContractDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** HT + yyyyMMdd + 4 位当日序号，Service 生成，前端不可改（验真入口允许用它查） */
    private String contractNo;

    private Long templateId;

    private String title;

    private Long customerId;
    private Long projectId;
    private Long planId;

    /**
     * 合同金额快照：建合同时从 plan_main.final_amount 取，签署后不再变更。
     *
     * 刻意不继续实时 JOIN 方案金额：方案改折扣会让同一份已签合同的对账金额漂移。
     */
    private BigDecimal contractAmount;

    /** 字段值 {"partyA":"张三"}，JSON 字符串（jsonb 列）。key 对应模板 fields[].key */
    @TableField(value = "field_values", typeHandler = JsonbTypeHandler.class)
    private String fieldValuesJson;

    /** 未签署版 PDF 地址 */
    private String pdfUrl;
    /** 签章版 PDF 地址（签署成功后才有） */
    private String signedPdfUrl;

    /** 1 草稿 2 待签署 3 已签署 4 已作废 */
    private Integer status;

    /** 签署用的印章 */
    private Long sealId;
    private Long signUserId;
    private LocalDateTime signTime;

    /** 签署后 PDF 的 SHA-256（64 位小写十六进制） */
    private String contentHash;
    /** 上一版 PDF 的 SHA-256，形成哈希链 */
    private String prevHash;

    /** 签署证据链数组，JSON 字符串（jsonb 列）：时间 / IP / UA / 操作人 / 动作 */
    @TableField(value = "sign_log", typeHandler = JsonbTypeHandler.class)
    private String signLogJson;

    /** 归属部门：列表按它过 DeptScopeUtils，签署前 assertSameDept */
    private Long deptId;

}
