/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.contract.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 印章新增 / 修改 Request VO
 *
 * 字段名刻意跟前端一致（type / imageUrl / width / height / opacity / isDefault），
 * 而 DO 里叫 sealType / imageWidth / imageHeight / defaultFlag ——
 * 数据库列名要能自己解释含义，接口字段要跟页面绑定，两边不复用一套名字是对的，
 * 转换在 EleSealServiceImpl 里显式做（BeanUtils 同名拷贝在这里本来也拷不过去）。
 */
@Schema(description = "管理后台 - 电子印章 新增/修改 Request VO")
@Data
public class EleSealSaveReqVO {

    @Schema(description = "编号，修改时必传")
    private Long id;

    @Schema(description = "印章名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "XX 科技合同专用章")
    @NotBlank(message = "印章名称不能为空")
    @Size(max = 64, message = "印章名称不能超过 64 个字符")
    private String name;

    @Schema(description = "印章类型：1 企业公章 2 合同章 3 个人签名章",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "请选择印章类型")
    private Integer type;

    @Schema(description = "印章图片 URL（走 /infra/file/upload 上传后拿到的地址）",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "请上传印章图片")
    private String imageUrl;

    @Schema(description = "图片原始像素宽", example = "320")
    private Integer width;

    @Schema(description = "图片原始像素高", example = "320")
    private Integer height;

    @Schema(description = "盖章不透明度，10 ~ 100 的百分比", example = "80")
    @Min(value = 10, message = "不透明度不能低于 10%")
    @Max(value = 100, message = "不透明度不能高于 100%")
    private Integer opacity;

    @Schema(description = "是否设为默认章")
    private Boolean isDefault;

}
