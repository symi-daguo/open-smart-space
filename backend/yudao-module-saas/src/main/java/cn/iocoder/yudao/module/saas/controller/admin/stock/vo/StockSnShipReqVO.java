/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 出库 / 出货时的 SN 扫码 Request VO
 *
 * 一行明细一条记录，只对「产品启用了 SN 管理」的行有必要；
 * 其它行传了也不会被使用（服务端按产品的 enable_sn 决定要不要校验）。
 *
 * 为什么 SN 不在保存草稿时提交：
 *   草稿可能在几天后才真正出库，那批货早被别的单发走了，
 *   单据上留着一批已经不归自己的码，比不填更危险。SN 只在动库存那一刻才认。
 */
@Schema(description = "管理后台 - 单据出库 SN 扫码 Request VO")
@Data
public class StockSnShipReqVO {

    @Schema(description = "明细行编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "明细行编号不能为空")
    private Long itemId;

    @Schema(description = "该行出库的 SN 码，个数必须等于该行数量")
    private List<String> snCodes;

}
