/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 管理后台 - 户型图 新增/修改 Request VO
 *
 * 新增时 planId 必填；修改时只认 id，planId 传了也不用（不允许把图搬到别的方案）。
 */
@Schema(description = "管理后台 - 户型图保存 Request VO")
@Data
public class PlanFloorplanSaveReqVO {

    @Schema(description = "编号；空表示新增")
    private Long id;

    @Schema(description = "方案编号，新增时必填")
    private Long planId;

    @Schema(description = "楼层名，如「一层平面图」")
    @NotBlank(message = "请填写户型图名称")
    private String name;

    @Schema(description = "底图地址")
    @NotBlank(message = "请上传户型图底图")
    private String imageUrl;

    @Schema(description = "原图像素宽")
    private Integer imageWidth;

    @Schema(description = "原图像素高")
    private Integer imageHeight;

    /**
     * 浅色装修效果图 URL（客户用外部工具生成后导入）
     *
     * <p>平台**不负责生图** —— 云服务器跑不动图像模型，而且每家客户的审美/工具都不同。
     * 平台只做「导入 + 展示」：门店用任意工具（AI 生图、设计师出图、外包美工）生成好，
     * 上传进来即可；有自有生图 API 的客户也可以在「生图配置」里填 key，由平台代为调用。
     *
     * <p>约束：**布局必须与底图一致**（同一套墙/门/家具位置）。
     * 点位坐标是按底图算的百分比，布局一变点位就跑到别的房间 —— 而这个错不报错、只能眼看。
     */
    private String renderImageLight;

    /**
     * 深色装修效果图 URL
     *
     * <p>必须是**以浅色版为底图**生成（只改配色），不能拿线稿重新生成 ——
     * AI 每次出图都会换布局，浅色版卧室在右上、深色版在左上，切主题点位全错位。
     */
    private String renderImageDark;

    @Schema(description = "比例尺：1 米等于多少像素；不填表示未标定")
    private BigDecimal scaleRatio;

    /** 楼层净高（米）；不填按 2.8 处理 */
    private BigDecimal ceilingHeight;

    /** 平面图裁剪范围（原图像素）；留空表示自动检测 */
    private BigDecimal cropX;
    private BigDecimal cropY;
    private BigDecimal cropW;
    private BigDecimal cropH;

    @Schema(description = "楼层序号，默认 1")
    private Integer floorIndex;

    @Schema(description = "排序号")
    private Integer sort;
}
