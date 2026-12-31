/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.product;

import lombok.Data;

/**
 * 「每个分组有多少张图」的查询结果
 *
 * 单独一个类而不是返回 Map：分组页要按组显示图片数，
 * 用原生 GROUP BY 一次查完（12,000 个产品的图不能按组循环查）；
 * 用 Map 接的话键名依赖数据库返回的列名大小写，换库就崩，不如显式映射。
 */
@Data
public class ProductImageGroupCount {

    private Long groupId;
    private Integer imageCount;
}
