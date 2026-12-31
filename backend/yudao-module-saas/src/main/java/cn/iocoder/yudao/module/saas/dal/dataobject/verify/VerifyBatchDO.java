/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.verify;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 核销码批次 DO
 */
@TableName("biz_verify_batch")
@Data
@EqualsAndHashCode(callSuper = true)
public class VerifyBatchDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String name;
    /** 1 表单报名 2 培训签到 3 活动入场 4 优惠券 9 其它 */
    private Integer bizType;
    /** 关联业务对象：报名表 key / 课次 id / 活动 id */
    private String bizRef;
    private Integer total;
    private String remark;
}
