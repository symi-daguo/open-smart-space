/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.reception;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("crm_reception_transcript")
@Data
@EqualsAndHashCode(callSuper = true)
public class ReceptionTranscriptDO extends TenantBaseDO {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long receptionId;
    private String provider;
    private String audioName;
    private String audioUrl;
    private String transcript;
    private String editedTranscript;
    private String summary;
    private Integer status;
    private String errorMsg;
    private Integer durationSec;
}