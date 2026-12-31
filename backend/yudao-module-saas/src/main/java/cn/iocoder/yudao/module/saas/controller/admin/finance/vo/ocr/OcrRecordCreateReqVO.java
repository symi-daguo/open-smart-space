/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ocr;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class OcrRecordCreateReqVO {
    private Integer sourceType;
    @NotBlank(message = "票据文件地址不能为空")
    @Size(max = 500, message = "文件地址不能超过 500 字")
    private String fileUrl;
    private Integer bizType;
    private Long deptId;
    @Size(max = 500, message = "备注不能超过 500 字")
    private String remark;
}
