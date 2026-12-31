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

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 客户 DO
 *
 * 对应智能空间平台「新增客户」表单的 20 个字段，加了多级组织（dept_id）与价格等级。
 * 继承 TenantBaseDO：tenant_id 由框架自动拼 WHERE，不需要业务代码关心。
 */
@TableName("crm_customer")
@Data
@EqualsAndHashCode(callSuper = true)
public class CustomerDO extends TenantBaseDO {

    /** 编号，雪花算法生成 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 部门编号（三级组织：总部 / 区域 / 门店） */
    private Long deptId;
    /** 销售顾问（负责人） */
    private Long ownerId;

    /** 客户编号，如 KH202610280001 */
    private String customerNo;
    /** 客户姓名（联系人） */
    private String name;
    /** 客户名称（公司主体，可空） */
    private String companyName;
    /** 项目名称 */
    private String projectName;

    private String phone;
    /** 省市区编码 */
    private String regionCode;
    private String address;

    /** 状态：1 资源客户 2 意向客户 3 签约客户 4 流失 */
    private Integer status;
    /** 客户级别 */
    private Integer level;
    /** 房屋面积 */
    private BigDecimal areaSize;
    /** 房屋户型 */
    private String houseType;

    /** 关联渠道 */
    private Long channelId;
    /** 门店来源 */
    private Long sourceId;
    /** 价格等级（渠道 / 零售两条线） */
    private Long priceLevelId;
    /** 初步施工阶段 */
    private String stage;

    /** 客户需求 */
    private String demand;
    private String remark;
    /** 下次跟进时间 */
    private LocalDateTime nextFollowTime;

    // ==================== 丢单 / 流失 ====================

    /** 丢单/流失原因（price 价格 / competitor 竞品 / budget 预算 / delay 拖延 / no_need 无需求 / other 其他） */
    private String lostReason;
    /** 丢单补充说明 */
    private String lostNote;
    /** 标记流失时间 */
    private LocalDateTime lostTime;

    // ==================== 客户池（多业务员团队用） ====================

    /**
     * 客户池状态：1 私海（已分配给业务员）2 公海（未分配，谁都能捞）
     *
     * 与 status 的区别：status 是「客户处于哪个阶段」，pool_status 是「这个客户归谁」。
     * 没有这个字段时，owner_id 为空的客户既没法被捞取，也没法和「刚建还没分配」区分开。
     */
    private Integer poolStatus;

    /** 最近一次分配时间（捞取 / 手动分配 / 离职转移都会刷新） */
    private LocalDateTime assignTime;

    /**
     * 最近一次退回公海的时间
     *
     * 客户池要回答「这条线索在公海躺了多久」，据此决定先捞谁：
     * create_time 是录入日期（可能录完放了两个月才退回），assign_time 是分配时间，
     * 两者都代替不了它。从未退回过时为空，前端回退显示 create_time。
     */
    private LocalDateTime releaseTime;

    /**
     * 最近跟进时间
     *
     * 与 next_follow_time 不是一回事：next 是「计划下次什么时候跟」，last 是「上次实际跟没跟」。
     * 回收规则看的是 last（长期没跟进的私海客户回收到公海），不能拿计划时间当依据。
     *
     * 当前客户域没有独立的「跟进记录」实体，此字段只在客户状态发生变化时刷新
     * （见 CustomerServiceImpl.updateCustomer）；将来加了跟进记录，应由跟进动作来写。
     */
    private LocalDateTime lastFollowTime;

    /** 被回收过几次；>3 次的新业务员在池里能看到「多次回收」标记 */
    private Integer reclaimCount;
}
