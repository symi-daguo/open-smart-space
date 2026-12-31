/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.contract.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 电子合同验真 Response VO")
@Data
public class EleContractVerifyRespVO {

    @Schema(description = "是否查到这份合同", requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean exists;

    /**
     * 是否一致（未篡改）
     *
     * 三个条件全满足才为 true：
     *   1. 库里存在这条合同
     *   2. 合同已签署（有 content_hash）
     *   3. 现读文件重算的 hash == 存档的 content_hash
     * 任一不满足就是 false，并用 remark 说清是哪一条 —— 只回一个 false，
     * 拿到的人会以为是系统出错，而不是「这份文件被改过」。
     */
    @Schema(description = "存档哈希与文件实际哈希是否一致", requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean match;

    @Schema(description = "合同编号")
    private String contractNo;

    @Schema(description = "合同标题")
    private String title;

    @Schema(description = "存档的 SHA-256")
    private String contentHash;

    @Schema(description = "文件实际重算的 SHA-256")
    private String actualHash;

    @Schema(description = "签署时间")
    private LocalDateTime signTime;

    @Schema(description = "结论说明（人话，直接展示给客户）")
    private String remark;

}
