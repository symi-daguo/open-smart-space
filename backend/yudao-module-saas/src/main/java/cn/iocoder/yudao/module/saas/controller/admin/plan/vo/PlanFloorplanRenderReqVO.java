/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 装修效果图保存请求
 *
 * <p><b>语义：整体替换，不是部分更新</b>。
 * 请求体就是这两张图的最终状态 —— <b>两个字段都要传</b>，不想改的那个也要原样带上。
 * 只传一个、另一个留空，等于「另一个也清掉」。
 *
 * <p>为什么不做「传了才改」：JSON 里「字段缺失」和「显式传 null」反序列化后都是 null，
 * 服务端分不出用户是想清空还是没打算改。与其猜，不如把语义定死成整体替换 ——
 * 行为可预期，前端本来也是两个都传。
 *
 * <p><b>为什么不复用 {@code PlanFloorplanSaveReqVO}</b>：那个 VO 的
 * {@code name} / {@code imageUrl} 带 {@code @NotBlank}（新增户型图时必须完整），
 * 而「只给已有户型图换两张效果图」这个动作本身不该要求回传底图信息 ——
 * 回传错了反而会把底图改掉。所以单独一个只含必要字段的请求体，
 * 也顺带避免了改老 VO 的校验会影响新增流程。
 */
@Data
public class PlanFloorplanRenderReqVO {

    @Schema(description = "户型图编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "户型图编号不能为空")
    private Long id;

    /**
     * 浅色装修效果图
     *
     * <p>传空串或 null 表示**清空**（册子退回按房间矩形现画的平面图）。
     * 后端用 UpdateWrapper 显式 set，不走 updateById —— 后者跳过 null，
     * 用户就清不掉已经传错的图。
     */
    @Schema(description = "浅色效果图 URL；空=清空")
    private String renderImageLight;

    @Schema(description = "深色效果图 URL；空=清空（深色主题会退回压暗滤镜）")
    private String renderImageDark;
}
