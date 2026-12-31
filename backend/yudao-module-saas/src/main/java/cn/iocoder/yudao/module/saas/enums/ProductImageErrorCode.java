/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 产品图片错误码（号段 1_100_040_xxx）
 *
 * 单独一个文件而不是塞进 ErrorCodeConstants：并行开发时同时改公共文件会互相覆盖
 * （和 AftersaleErrorCode / AgentErrorCode 的处理方式一致）。
 *
 * 报错信息要能直接照着做：
 *   「分组「智能照明」下还有 2 个子分组，请先删掉或移走子分组」比「删除失败」有用得多 ——
 *   「删除失败」只会让客户来问客服，然后客服再来问开发。
 */
public interface ProductImageErrorCode {

    // ========== 图片分组 1_100_040_0xx ==========
    ErrorCode GROUP_NOT_EXISTS = new ErrorCode(1_100_040_000, "图片分组不存在，可能已被其他人删除");
    ErrorCode GROUP_NAME_DUPLICATE = new ErrorCode(1_100_040_001, "同一级下已存在名为「{}」的分组，请换一个名字");
    ErrorCode GROUP_HAS_CHILDREN = new ErrorCode(1_100_040_002,
            "分组「{}」下还有 {} 个子分组，请先把子分组删掉或移走");
    ErrorCode GROUP_HAS_IMAGES = new ErrorCode(1_100_040_003,
            "分组「{}」下还有 {} 张图片，请先把图片移到别的分组或删掉");
    ErrorCode GROUP_PARENT_NOT_EXISTS = new ErrorCode(1_100_040_004, "上级分组不存在，可能已被其他人删除");
    ErrorCode GROUP_MOVE_INTO_SELF = new ErrorCode(1_100_040_005,
            "不能把分组挂到它自己或它的子分组下面，否则这个分组会从树上消失");
    ErrorCode GROUP_LEVEL_EXCEEDED = new ErrorCode(1_100_040_006, "图片分组最多两级，不能在子分组下再建分组");
    ErrorCode GROUP_NAME_REQUIRED = new ErrorCode(1_100_040_007, "分组名称不能为空");

    // ========== 产品图片 1_100_040_1xx ==========
    ErrorCode IMAGE_NOT_EXISTS = new ErrorCode(1_100_040_100, "图片不存在，可能已被其他人删除");
    ErrorCode IMAGE_PRODUCT_NOT_EXISTS = new ErrorCode(1_100_040_101, "关联的产品不存在，可能已被删除");
    ErrorCode IMAGE_URL_INVALID = new ErrorCode(1_100_040_102,
            "图片地址必须以 http:// 或 https:// 开头，且不超过 500 个字符");
    ErrorCode IMAGE_URL_DUPLICATE = new ErrorCode(1_100_040_103, "这个产品已经挂了同一张图，不用重复添加");
    ErrorCode IMAGE_TYPE_INVALID = new ErrorCode(1_100_040_104, "图片类型只能是 1 主图 / 2 场景图 / 3 参数图 / 4 安装图 / 5 其他");
    ErrorCode IMAGE_NOT_BELONG_PRODUCT = new ErrorCode(1_100_040_105, "这张图不属于该产品，不能设为主图");
    ErrorCode IMAGE_BATCH_EMPTY = new ErrorCode(1_100_040_106, "批量挂图至少要有一张图片地址");
    ErrorCode IMAGE_ONLY_ONE_CANNOT_DEMOTE = new ErrorCode(1_100_040_107,
            "这是该产品唯一的一张图，不能取消主图；想换类型请先上传别的图，或直接删除");

}
