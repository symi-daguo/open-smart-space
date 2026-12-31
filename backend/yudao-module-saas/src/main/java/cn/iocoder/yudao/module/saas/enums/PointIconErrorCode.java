/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 点位图图标错误码（号段 1_110_014_xxx）
 *
 * 单独一个文件而不是塞进 ErrorCodeConstants：并行开发时同时改公共文件会互相覆盖
 * （和 ProductImageErrorCode / AftersaleErrorCode 的处理方式一致）。
 *
 * 号段占用情况（写文件前 grep 过全仓 *.java）：
 *   1_110_012_xxx 方案导出 / 1_110_013_xxx 已占用，1_110_014_xxx 空。
 */
public interface PointIconErrorCode {

    ErrorCode POINT_ICON_NOT_EXISTS = new ErrorCode(1_110_014_000,
            "图标不存在，可能已被其他人删除");

    ErrorCode POINT_ICON_KEY_DUPLICATE = new ErrorCode(1_110_014_001,
            "标识「{}」已被占用，请换一个（标识要唯一，设计器靠它认图标）");

    ErrorCode POINT_ICON_TYPE_INVALID = new ErrorCode(1_110_014_003,
            "点位类型只能是 1 灯 / 2 开关 / 3 插座 / 4 传感器 / 5 窗帘 / 6 空调 / 7 面板 / 8 其他");

    ErrorCode POINT_ICON_IMAGE_EMPTY = new ErrorCode(1_110_014_004,
            "图片内容为空，请重新选择文件");

    ErrorCode POINT_ICON_IMAGE_NOT_IMAGE = new ErrorCode(1_110_014_005,
            "只能上传图片（PNG / JPG / SVG / WEBP）");

    ErrorCode POINT_ICON_IMAGE_TOO_LARGE = new ErrorCode(1_110_014_006,
            "图片不能超过 512KB —— 点位图标在画布上只有 22px，大图只会拖慢设计器首屏");

}
