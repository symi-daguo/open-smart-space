/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 管理后台 - 整层事务快照保存 Response VO
 *
 * <p>保存成功后回写新的 {@code revision}，前端必须用它替换本地持有的版本号，
 * 否则下一次保存会因版本过期被拒绝。新建行的库内 id 通过 {@code idMap} 按 clientId 回填。
 */
@Schema(description = "管理后台 - 整层事务快照保存 Response VO")
@Data
public class PlanSnapshotSaveRespVO {

    @Schema(description = "方案编号")
    private Long planId;

    @Schema(description = "保存后的最新版本号")
    private Integer revision;

    @Schema(description = "clientId → 新建行库内 id 映射")
    private Map<String, Long> idMap;

    @Schema(description = "本次保存时间")
    private LocalDateTime savedAt;
}
