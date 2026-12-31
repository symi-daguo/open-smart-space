/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 管理后台 - 导入外部户型设计器 JSON Response VO
 *
 * <p>warnings 是"导入成功但有话说"的出口：点位匹配不到产品、房间矩形是近似推算的，
 * 都不该让整批导入失败，但必须让用户看见 —— 否则客户以为一切正常。
 */
@Schema(description = "管理后台 - 导入外部户型设计器 JSON Response VO")
@Data
public class PlanDesignerImportRespVO {

    @Schema(description = "落入的户型图编号")
    private Long floorplanId;

    @Schema(description = "新建的房间数")
    private int roomsCreated;

    @Schema(description = "新建的点位数")
    private int itemsCreated;

    @Schema(description = "因匹配不到产品或无房间可归属而跳过的点位数")
    private int itemsSkipped;

    @Schema(description = "导入的家具数（原样存档到户型图 furnitureJson）")
    private int furnitureCreated;

    @Schema(description = "导入警告")
    private List<String> warnings = new ArrayList<>();
}
