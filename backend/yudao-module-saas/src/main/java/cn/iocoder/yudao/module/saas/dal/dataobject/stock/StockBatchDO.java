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
import java.time.LocalDate;

/**
 * 批次台账 DO
 *
 * prd_product.enable_batch 一直存在但零实现，这张表是它的落地：
 * 产品开了批次，入库时就必须给批次号，否则「哪个批次的货过期了」永远查不出来。
 *
 * 维度是「仓库 + 产品 + 批次号」：
 *   一批货放在哪个仓就记哪一行，采购入库、出库扣减都按仓库独立记账。
 *   历史数据没有仓库时 warehouse_id 为空，仍按「产品 + 批次」兼容读取。
 *   「某仓库某批次还剩多少」与 stock_balance 的 (仓库, 产品, 批次) 行一一对应，
 *   两者对不上就是账实问题，由 /saas/purchase/batch/check-consistency 逐产品比对。
 *
 * quantity 的维护者只有两处：{@code StockBatchServiceImpl}（入库登记、批次出库）
 * 与 {@code StockServiceImpl.changeStock}（出库分支的同步扣减）。
 * 前者不参与库存加减（那仍然只能走 changeStock），只是「批次视角的镜像账」；
 * 后者是唯一写库存的入口，出库顺手把台账扣掉，避免余额与批次长期差一笔。
 */
@TableName("stock_batch")
@Data
@EqualsAndHashCode(callSuper = true)
public class StockBatchDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long productId;

    /** 所属仓库；历史数据可为空，新入库必须写仓库 */
    private Long warehouseId;

    /** 批次号，仓库 + 产品 + 批次号在租户内唯一 */
    private String batchNo;

    private LocalDate produceDate;

    /** 有效期，FEFO（先到期先出）排序依据；空表示不限期 */
    private LocalDate expireDate;

    /** 该批次现存总量（当前仓库内） */
    private Integer quantity;

    /** 该批次成本价 */
    private BigDecimal costPrice;

    private Long supplierId;

    /** 首次入库单据号（采购单 / 备货单），用于从批次反查来源 */
    private String sourceNo;

    private String remark;

}
