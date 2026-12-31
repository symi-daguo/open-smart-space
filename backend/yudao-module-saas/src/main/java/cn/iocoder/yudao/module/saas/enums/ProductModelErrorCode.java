/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 产品 3D 模型错误码（号段 1_110_018_xxx）
 *
 * <p>单独一个文件而不是塞进 ErrorCodeConstants：并行开发时同时改公共文件会互相覆盖
 * （与 ProductImageErrorCode / PointIconErrorCode 一致）。
 *
 * <p>号段占用情况（写文件前 grep 过全仓 *.java）：1_110_001 ~ 1_110_017 已占用，018 空。
 */
public interface ProductModelErrorCode {

    ErrorCode PRODUCT_MODEL_LOD_INVALID = new ErrorCode(1_110_018_000,
            "lod 只能是 1（品类共享低模）或 2（单品精模）；L0 由前端程序化生成，不入库");

    ErrorCode PRODUCT_MODEL_GLB_INVALID = new ErrorCode(1_110_018_001,
            "GLB 校验不通过：{}");

    ErrorCode PRODUCT_MODEL_SIZE_MISMATCH = new ErrorCode(1_110_018_002,
            "包围盒与声明尺寸不符（容差 5%）：{}");

    ErrorCode PRODUCT_MODEL_TRIANGLES_EXCEEDED = new ErrorCode(1_110_018_003,
            "面数 {} 超过 L{} 的上限 {} 面，请减面后重传");

    ErrorCode PRODUCT_MODEL_FILE_TOO_LARGE = new ErrorCode(1_110_018_004,
            "文件 {} KB 超过 L{} 的上限 {} KB，请压缩或降面后重传");

    ErrorCode PRODUCT_MODEL_FILE_WRITE_FAILED = new ErrorCode(1_110_018_005,
            "模型文件写入失败：{}");

    ErrorCode PRODUCT_MODEL_UPLOAD_EMPTY = new ErrorCode(1_110_018_006,
            "上传文件为空，请重新选择 GLB 文件");

    ErrorCode PRODUCT_MODEL_BASE64_INVALID = new ErrorCode(1_110_018_007,
            "glbBase64 不是合法的 Base64：{}");

    ErrorCode PRODUCT_MODEL_MATERIAL_STYLE_INVALID = new ErrorCode(1_110_018_008,
            "材质风格「{}」不合法：只能是小写字母、数字、下划线或横线，最长 32 个字符");

    ErrorCode PRODUCT_MODEL_FILE_READ_FAILED = new ErrorCode(1_110_018_009,
            "读取上传文件失败：{}");

}
