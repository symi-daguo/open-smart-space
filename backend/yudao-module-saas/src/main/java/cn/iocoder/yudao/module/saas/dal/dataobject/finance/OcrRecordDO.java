/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.finance;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@TableName("fin_ocr_record")
@Data
@EqualsAndHashCode(callSuper = true)
public class OcrRecordDO extends TenantBaseDO {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    /** 1 发票 2 收据 */
    private Integer sourceType;
    private String fileUrl;
    private String provider;
    private String ocrText;
    private String extractedJson;
    private BigDecimal totalAmount;
    private BigDecimal taxAmount;
    private String invoiceNo;
    /** 1 收入 2 支出 */
    private Integer bizType;
    /** 0 待识别 1 已识别 2 识别失败待人工录入 */
    private Integer ocrStatus;
    /** 0 待确认 1 已入账 2 已作废 */
    private Integer confirmStatus;
    private Long voucherId;
    private String errorMsg;
    private Long deptId;
    private String remark;
}
