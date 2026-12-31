/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.project;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 项目派工单 DO
 *
 * 一行 = 一个项目 × 一个施工阶段派给一个人。现场最常问的两句话
 * 「这个阶段派给谁了」「这活工费多少、结了吗」，都必须能只查这张表回答。
 *
 * 为什么内部员工和外部师傅放同一张表：
 *   两者的生命周期、状态机、工费结算完全一致，只有「有没有 userId」不同。
 *   拆两张表会让「这个阶段派给谁了」变成一次 UNION，且唯一索引没法跨表生效。
 *
 * 状态机（Service 里强校验）：
 *   1 待派单 → 2 已派单 → 3 施工中 → 4 已完工 → 5 已结算
 *   1/2/3 → 6 已作废（4/5 不可作废：完工后作废会让「干了活但没单」）
 *
 * 工费 labor_fee 在 5 已结算 之后不可改 —— 结算就是把这笔钱定了。
 */
@TableName("biz_dispatch_order")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectDispatchDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 派工单号：PG + yyyyMMdd + 4 位当日序号 */
    private String dispatchNo;

    private Long projectId;

    /** 施工阶段名，与 prj_task.stage_name 同口径 */
    private String stageName;
    private Integer stageSort;

    /** 1 待派单 2 已派单 3 施工中 4 已完工 5 已结算 6 已作废 */
    private Integer status;

    /** 1 内部员工 2 外部师傅 */
    private Integer workerType;
    /** 内部员工编号，外部师傅为空 */
    private Long workerUserId;
    /** 内部员工的部门（派工统计按门店维度看） */
    private Long workerDeptId;
    /** 外部师傅姓名 / 内部员工姓名快照（人员调岗后历史单仍要显示当时的名字） */
    private String workerName;
    private String workerPhone;

    private LocalDate planStartDate;
    private LocalDate planEndDate;
    /** 实际开工日：开工动作打点，不允许手填 */
    private LocalDate actualStartDate;
    /** 实际完工日：完工动作打点 */
    private LocalDate actualEndDate;

    /** 工费金额，已结算后不可修改 */
    private BigDecimal laborFee;

    /** 派单人 */
    private Long assignerId;
    private LocalDateTime assignTime;
    private LocalDateTime finishTime;
    private LocalDateTime settleTime;

    private String cancelReason;
    private String remark;

    // ==================== 第三方安装平台对接（万师傅 / 鲁班到家） ====================
    // 派工单本身就承担"安装工单"职责，这里只补平台相关字段，不另建表（见 sql/dispatch-third-party-integration.sql）

    /** 来源：1=自有工人 2=万师傅 3=鲁班到家 */
    private Integer source;

    /** 第三方平台订单号（万师傅的 orderNo） */
    private String thirdOrderNo;

    /**
     * 第三方原始状态字符串，如 wait_offer / wait_appoint / serve_complete。
     *
     * <p>保留原值而不是直接映射到 {@link #status}：平台会新增状态，
     * 映射关系写在代码里遇到新状态就丢数据，原值留着才能事后补映射。
     */
    private String thirdStatus;

    /** 平台指派的师傅姓名 */
    private String thirdMasterName;

    /** 平台师傅联系电话（多为隐私号，有有效期） */
    private String thirdMasterPhone;

    /** 平台费用（报价/结算金额），用于和人工费对账 */
    private BigDecimal thirdFee;

    /** 最后与平台同步时间 */
    private LocalDateTime thirdSyncTime;

    // ---------- 第三方下单必填信息（万师傅要 province/city/county/address 四段 + buyer 信息） ----------

    /** 上门服务地址-省 */
    private String serviceProvince;

    /** 上门服务地址-市 */
    private String serviceCity;

    /** 上门服务地址-区/县 */
    private String serviceCounty;

    /** 上门服务地址-详细（除省市区外） */
    private String serviceAddress;

    /** 客户姓名（第三方下单必填） */
    private String buyerName;

    /** 客户手机号（第三方下单必填） */
    private String buyerPhone;

    /** 第三方服务类目（万师傅 serveCategory） */
    private Integer thirdServeCategory;

    /** 第三方服务类型（万师傅 serveType） */
    private Integer thirdServeType;

    /** 派单到第三方失败的原因（前端直接展示） */
    private String thirdErrorMsg;

}
