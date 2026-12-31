/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.stock;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 库存盘点单 DO
 *
 * 必须先有 DO 才建表：租户拦截器靠实体类判断要不要拼 tenant_id 条件，
 * 用原生 SQL 查一张没有 DO 的新表，会安静地跨租户读到别家的盘点单。
 *
 * 状态机（Service 里强校验）：
 *   1 草稿 → 2 盘点中 → 3 待审核 → 4 已审核
 *   1/2/3 → 5 已作废（4 不可作废、不可重开）
 *
 * 合计字段（bookQtyTotal / profitQtyTotal / ...）是冗余：
 * 每次改实盘数后按明细重算写回。列表页要靠它们直接展示，
 * 否则一页 20 张单要再发 20 次明细聚合查询。
 */
@TableName("stock_take")
@Data
@EqualsAndHashCode(callSuper = true)
public class StockTakeDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 盘点单号：PD + yyyyMMdd + 4 位当日序号，系统生成，前端不可改 */
    private String takeNo;

    private Long warehouseId;

    /** 1 草稿 2 盘点中 3 待审核 4 已审核 5 已作废 */
    private Integer status;

    /** 明细行数 */
    private Integer itemCount;
    /** 账面数量合计（创建时的快照，之后不再变） */
    private Integer bookQtyTotal;
    /** 实盘数量合计 */
    private Integer actualQtyTotal;
    /** 盘盈数量合计（正数） */
    private Integer profitQtyTotal;
    /** 盘亏数量合计（正数） */
    private Integer lossQtyTotal;
    /** 盘盈金额合计 */
    private BigDecimal profitAmount;
    /** 盘亏金额合计 */
    private BigDecimal lossAmount;

    /** 经办人（创建人） */
    private Long operatorId;
    private LocalDateTime submitTime;
    /** 审核人 */
    private Long auditorId;
    private LocalDateTime auditTime;
    private String auditRemark;

    private String remark;

}
