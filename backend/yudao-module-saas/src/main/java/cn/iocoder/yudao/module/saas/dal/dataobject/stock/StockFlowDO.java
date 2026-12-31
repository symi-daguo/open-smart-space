/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.stock;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 库存流水 DO（每一次进出都留痕，只增不改）
 *
 * 表和 StockBalanceDO 一样是「瘦表」：没有 updater / update_time / deleted，
 * 所以不继承 TenantBaseDO。流水一旦写入不允许改，也就不需要 deleted。
 */
@TableName("stock_flow")
@Data
public class StockFlowDO implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;
    private Long warehouseId;
    private Long productId;
    /** 批次号，与 stock_balance 的批次保持一致；为空表示不分批次 */
    private String batchNo;
    /** 单据类型：IN 入库 / OUT 出库 / TRANSFER 调拨 / PICKOUT 领料 */
    private String bizType;
    /**
     * 来源单号，用于回溯：
     *   采购入库存采购单号（CGyyyyMMdd0001）、项目领料存 PRJ-{项目编号}、
     *   调拨两条流水共用同一个自动单号、手工入出库是自动生成的流水号。
     */
    private String bizNo;
    /** 来源单据类型：1 采购 2 项目 3 调拨 4 盘点 5 其他；为空表示手工录入 */
    private Integer sourceType;
    /** 方向：1 入库 2 出库 */
    private Integer direction;
    /** 本次数量，始终为正数，方向看 direction */
    private Integer quantity;
    /** 变更前数量 */
    private Integer beforeQty;
    /** 变更后数量 */
    private Integer afterQty;
    /** 本次单价（入库为进货价，出库为当前加权成本） */
    private BigDecimal costPrice;
    private String remark;
    private String creator;
    private LocalDateTime createTime;

}
