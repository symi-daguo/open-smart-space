/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 设备统计 Response VO")
@Data
public class DeviceStatisticsRespVO {

    @Schema(description = "设备总数", example = "236")
    private Long total;

    @Schema(description = "已关联产品的设备数", example = "180")
    private Long linkedCount;

    @Schema(description = "未关联产品的设备数", example = "56")
    private Long unlinkedCount;

    @Schema(description = "按域分组计数，按数量倒序")
    private List<DomainCount> domainCounts;

    @Schema(description = "单个域的计数")
    @Data
    public static class DomainCount {

        @Schema(description = "域", example = "light")
        private String domain;

        @Schema(description = "数量", example = "48")
        private Long count;

        public DomainCount() {
        }

        public DomainCount(String domain, Long count) {
            this.domain = domain;
            this.count = count;
        }
    }
}
