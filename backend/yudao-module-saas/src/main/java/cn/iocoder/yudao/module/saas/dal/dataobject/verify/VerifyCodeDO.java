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
 * 核销码 DO
 *
 * <p>status 只有 0 未使用 / 1 已核销 / 2 已作废。核销靠 {@code UPDATE ... WHERE status=0}
 * 的条件更新保证原子 —— 两个人同时扫同一个码，只有一个影响 1 行。
 */
@TableName("biz_verify_code")
@Data
@EqualsAndHashCode(callSuper = true)
public class VerifyCodeDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long batchId;
    /** 8 位大写字母+数字，去掉 0/O/I/1 */
    private String code;
    private Integer status;
    private java.time.LocalDateTime usedTime;
    private String usedBy;
    private String usedRemark;
}
