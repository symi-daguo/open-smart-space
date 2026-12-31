/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.customer;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 客户跟进记录 DO（crm_follow_record）
 *
 * <p>每次与客户沟通后留痕：电话 / 微信 / 到店上门 / 其他。跟进动作同时回填客户主表的
 * last_follow_time 与 next_follow_time（见 CustomerFollowServiceImpl）。
 *
 * <p>注意：本表 DDL 没有 updater 列（与多数业务表一致），这里把 BaseDO 继承来的
 * updater 标记为 exist=false，避免 MP 把不存在的列拼进 INSERT / UPDATE。
 */
@TableName("crm_follow_record")
@Data
@EqualsAndHashCode(callSuper = true)
public class CustomerFollowRecordDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属门店（取客户主表 dept_id，数据范围收束依据） */
    private Long deptId;

    /** 关联客户编号（crm_customer.id） */
    private Long customerId;

    /** 关联接待登记编号（crm_reception.id，可空） */
    private Long receptionId;

    /** 跟进方式：phone 电话 / wechat 微信 / visit 到店/上门 / other 其他 */
    private String followType;

    /** 跟进内容 */
    private String content;

    /** 下次跟进时间（超期未跟进提醒依据） */
    private LocalDateTime nextFollowTime;

    /** 跟进人（默认当前登录人） */
    private Long ownerId;

    /**
     * 本表无 updater 列，屏蔽 BaseDO 的同名字段映射。
     * MP 的字段收集会按字段名排除被覆写的父类字段，这里覆写后父类 updater 不再拼进 SQL。
     */
    @TableField(exist = false)
    private String updater;
}
