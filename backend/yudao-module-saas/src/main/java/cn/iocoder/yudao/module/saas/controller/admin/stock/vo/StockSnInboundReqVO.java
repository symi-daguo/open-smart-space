/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * SN 入库登记 Request VO
 *
 * 「登记 SN」与「入库存」是同一个动作，不是一个动作加一个可选动作：
 *   管 SN 的产品如果允许「先入库、后补 SN」，那补不上的那批货就永远是台账里的黑洞。
 *   所以这里一次性完成三件事 —— 校验 SN 数量 = 入库数量、写 SN 台账、调 stockIn 入库，
 *   任何一步失败整批回滚。
 *
 * 为什么数量和 SN 都要传（而不是只数 SN 个数）：
 *   只数个数时，前端少传一个码会被当成「入库 9 件」静静接受，
 *   到时候台账和实物对不上，谁也说不清是少扫了还是少发了。
 */
@Schema(description = "管理后台 - SN 入库登记 Request VO")
@Data
public class StockSnInboundReqVO {

    @Schema(description = "产品编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择产品")
    private Long productId;

    @Schema(description = "入库仓库编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择仓库")
    private Long warehouseId;

    @Schema(description = "批次号，可空表示不分批次")
    private String batchNo;

    @Schema(description = "入库数量，必须等于 SN 个数", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
    @NotNull(message = "入库数量不能为空")
    @Min(value = 1, message = "入库数量必须大于 0")
    private Integer quantity;

    @Schema(description = "入库成本单价", example = "158.00")
    private BigDecimal costPrice;

    @Schema(description = "入库单据号，留空自动生成", example = "CG202610290001")
    private String bizNo;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "SN 码列表，个数必须等于入库数量", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "请录入 SN 码")
    private List<String> snCodes;

}
