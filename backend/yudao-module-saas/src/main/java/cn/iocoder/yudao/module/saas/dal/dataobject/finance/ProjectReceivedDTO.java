/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.finance;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 「一页项目」的回款聚合投影（**不是表映射**）
 *
 * 回款不能放进主查询里直接 LEFT JOIN 聚合：fin_voucher 是流水表，按项目 GROUP BY
 * 一次就要扫掉整个租户的凭证（几万到几十万行），而当前页只需要十几个项目。
 * 所以先分页取项目，再用一条 IN 查询把这十几个项目的回款批量取回来 ——
 * 走 idx_fin_voucher_project(tenant_id, project_id)，也不会有 N+1。
 */
@Data
public class ProjectReceivedDTO {

    private Long projectId;

    /** 该项目下收入且未冲正的金额合计 */
    private BigDecimal receivedAmount;
}
