/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.customer;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 获客渠道 DO（表 crm_channel）
 *
 * 客户表上的 crm_customer.channel_id 指向本表。
 * 「渠道客户」页的价值是回答「哪个渠道来的客户更值钱」，
 * 所以本表必须是一张能 JOIN、能 GROUP BY 的实体表，
 * 而不是 crm_setting_dict 里的一个字符串选项（改名即断统计）。
 *
 * 继承 TenantBaseDO —— 租户条件、逻辑删除都由框架处理，业务代码不手写。
 */
@TableName("crm_channel")
@Data
@EqualsAndHashCode(callSuper = true)
public class CustomerChannelDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 渠道名称，租户内唯一（同名的两行在统计表里分不出来） */
    private String name;

    /**
     * 渠道编码：对接投放平台 / 落地页埋点时用，租户内唯一
     *
     * 可以为空（手建的渠道不一定有编码）。唯一索引是部分索引，
     * 只约束 code IS NOT NULL 的行，否则第二行空编码就会互相冲突。
     */
    private String code;

    /** 排序值，小的在前 */
    private Integer sort;

    /** 是否启用：1 启用 0 停用（停用后不再出现在新建客户的下拉里，历史统计不受影响） */
    private Integer enabled;
}
