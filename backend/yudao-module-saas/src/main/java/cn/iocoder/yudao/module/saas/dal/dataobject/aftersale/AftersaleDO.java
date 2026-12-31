/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.aftersale;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.saas.framework.mybatis.JsonbTypeHandler;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 售后工单 DO
 *
 * 一个工单的生命周期全部落在这张表上：谁派的、谁接的、什么时候上门、什么时候完事、
 * 成本多少、收客户多少。时间字段不是「冗余」，而是售后纠纷时的唯一证据 ——
 * 客户说「你们拖了三天才来」，只有 assign_time / accept_time / arrive_time 能回答。
 *
 * images 是 jsonb（PG 强类型），必须 autoResultMap = true + JsonbTypeHandler，
 * 否则写入报 "column images is of type jsonb but expression is of type character varying"。
 */
@TableName(value = "crm_aftersale", autoResultMap = true)
@Alias("CrmAftersaleDO")
@Data
@EqualsAndHashCode(callSuper = true)
public class AftersaleDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 工单号 AS + yyyyMMdd + 4 位当日序号，系统生成，不允许前端改 */
    private String ticketNo;

    /** 客户编号（必填：没有客户的售后无法回访、无法收费） */
    private Long customerId;
    /** 关联项目编号（可空：招牌灯不亮这类杂项跟项目无关） */
    private Long projectId;
    /** 归属部门：数据权限锚点，列表/详情/状态流转都按它收束 */
    private Long deptId;

    /** 联系人，默认取客户姓名 */
    private String contactName;
    private String contactPhone;
    /** 服务地址，默认取客户地址 */
    private String address;

    /** 售后类型，关联 crm_aftersale_type */
    private Long typeId;
    /** 问题描述：客户原话最有价值，不要逼客服翻译成术语 */
    private String problemDesc;
    /**
     * 报修图片 URL 数组，JSON 字符串
     *
     * 字段名故意叫 imagesJson 而不是 images：VO 里 images 是 List<String>，
     * 同名会让 hutool 的 BeanUtil 在 DO ↔ VO 拷贝时尝试「字符串转集合」，
     * 转换结果不可控（"[]" 可能变成一个元素）。不同名之后，转换统一走 Service 里的显式编解码。
     */
    @TableField(value = "images", typeHandler = JsonbTypeHandler.class)
    private String imagesJson;

    /** 0 已取消 1 待派单 2 待接收 3 服务中 4 已完成 5 已关单 */
    private Integer status;
    /** 1 普通 2 紧急 */
    private Integer urgency;

    /** 派给谁（师傅 / 工程师） */
    private Long assignUserId;
    private LocalDateTime assignTime;
    private LocalDateTime acceptTime;
    private LocalDateTime arriveTime;
    private LocalDateTime finishTime;
    private LocalDateTime closeTime;

    /** 解决方式，关联 crm_aftersale_solution */
    private Long solutionId;
    private String solutionDesc;

    /** 本次售后成本（材料 + 人工），用于算售后毛利 */
    private BigDecimal costAmount;
    /** 向客户收取的费用，保修期内为 0 */
    private BigDecimal feeAmount;
    /** 是否免费（保修）：完成时按 fee_amount = 0 判定 */
    private Boolean isFree;

    /** 涉及产品编号（可空） */
    private Long productId;
    /** 设备序列号/SN */
    private String sn;
    /** 设备型号快照 */
    private String deviceModel;
    /** 安装位置（房间/点位） */
    private String installLocation;
    /** 保修截止日 */
    private LocalDate warrantyEndDate;
    /** 是否二次上门 */
    private Boolean isSecondVisit;

    /** 1 客户报修 2 内部创建 3 项目转售后 */
    private Integer source;
    private String remark;

}
