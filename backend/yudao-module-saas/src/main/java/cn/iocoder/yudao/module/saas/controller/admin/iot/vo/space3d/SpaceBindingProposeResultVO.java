/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 绑定提案结果 VO（spec §5）：proposals 为可绑定候选，skipped 为跳过的对象及原因。
 */
@Data
@Schema(description = "绑定提案结果")
public class SpaceBindingProposeResultVO {

    @Schema(description = "对象候选提案列表")
    private List<SpaceBindingProposeRespVO> proposals = new ArrayList<>();

    @Schema(description = "跳过的对象及原因")
    private List<Skipped> skipped = new ArrayList<>();

    /** 跳过的对象 */
    @Data
    @Schema(description = "跳过的对象")
    public static class Skipped {

        @Schema(description = "包内对象标识")
        private String objectId;

        @Schema(description = "跳过原因（中文）")
        private String reason;
    }
}
