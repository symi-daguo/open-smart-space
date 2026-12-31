/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 管理后台 - 整层事务快照保存 Request VO（PUT /saas/plan/designer/snapshot）
 *
 * <p>整层保存把户型图 / 房间 / 墙 / 门窗 / 点位作为一次事务提交：
 * 前端先把画布上的整份快照序列化上来，后端按 {@code expectedRevision} 做乐观锁校验，
 * 再做增量 upsert + 显式删除。
 *
 * <p>增量口径：
 * <ul>
 *   <li>带 {@code id} 的行：按主键更新；不带 {@code id} 的行：新建，生成的库内 id 通过
 *       {@code clientId → id} 映射回填给子级引用（房间挂户型图、开口挂墙）。</li>
 *   <li>{@code deleted} 列表：显式删除这些行；不在任何列表里、也不在删除列表里的既有行保持不动。</li>
 * </ul>
 */
@Schema(description = "管理后台 - 整层事务快照保存 Request VO")
@Data
public class PlanSnapshotSaveReqVO {

    @Schema(description = "方案编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "方案编号不能为空")
    private Long planId;

    /**
     * 前端保存时持有的方案版本号。
     *
     * <p>服务端当前版本与它不一致 = 这期间有别的页面改过，本次保存拒绝（409 冲突），
     * 前端必须刷新后再重排，避免后写覆盖先写。
     */
    @Schema(description = "前端持有版本号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "版本号不能为空，请刷新页面后重试")
    private Integer expectedRevision;

    @Schema(description = "户型图增量列表（仅更新，不新增/删除）")
    private List<FloorplanVO> floorplans;

    @Schema(description = "房间增量列表")
    private List<RoomVO> rooms;

    @Schema(description = "墙段增量列表")
    private List<WallVO> walls;

    @Schema(description = "门窗开口增量列表")
    private List<OpeningVO> openings;

    @Schema(description = "点位增量列表（仅更新位置/样式，不改金额字段）")
    private List<ItemVO> items;

    /** 方案级分析元数据（circuits / dimensions 等）；null = 老客户端不传，保持原值 */
    @Schema(description = "方案级分析元数据；空对象表示清空，null 保持原值")
    private Map<String, Object> analysis;

    @Schema(description = "显式删除集合")
    private Deleted deleted;

    /** 显式删除：顺序为 openings → walls → rooms */
    @Data
    public static class Deleted {

        @Schema(description = "待删除房间编号")
        private List<Long> roomIds;

        @Schema(description = "待删除墙段编号")
        private List<Long> wallIds;

        @Schema(description = "待删除门窗编号")
        private List<Long> openingIds;
    }

    /** 户型图快照 */
    @Data
    public static class FloorplanVO {

        @Schema(description = "库内编号")
        private Long id;

        @Schema(description = "户型图名称")
        private String name;

        @Schema(description = "底图地址")
        private String imageUrl;

        private Integer imageWidth;
        private Integer imageHeight;

        private String renderImageLight;
        private String renderImageDark;

        private BigDecimal scaleRatio;
        private BigDecimal ceilingHeight;

        private BigDecimal cropX;
        private BigDecimal cropY;
        private BigDecimal cropW;
        private BigDecimal cropH;

        private Integer floorIndex;
        private Integer sort;

        /** 家具清单 JSON（原样存储，不拆表） */
        private String furnitureJson;

        /** 外部设计器原始方案 JSON（原样存储） */
        private String designerJson;
    }

    /** 房间快照 */
    @Data
    public static class RoomVO {

        @Schema(description = "库内编号；空表示新建")
        private Long id;

        @Schema(description = "前端临时标识")
        private String clientId;

        @Schema(description = "所属户型图编号（库内 id 或户型图 clientId）")
        private Long floorplanId;

        @Schema(description = "所属户型图临时标识；与 floorplanId 二选一引用")
        private String floorplanClientId;

        private String name;

        @Schema(description = "1 矩形 / 2 多边形")
        private Integer shapeType;

        private BigDecimal rectX;
        private BigDecimal rectY;
        private BigDecimal rectW;
        private BigDecimal rectH;

        private List<Point> polygon;

        private BigDecimal areaSqm;

        /** 房间功能类型 key；空串表示清空，null 保持原值 */
        @Schema(description = "房间功能类型 key；空串表示清空，null 保持原值")
        private String roomType;
    }

    /** 墙段快照 */
    @Data
    public static class WallVO {

        @Schema(description = "库内编号；空表示新建")
        private Long id;

        @Schema(description = "前端临时标识")
        private String clientId;

        @Schema(description = "户型图编号（库内 id 或户型图 clientId）")
        private Long floorplanId;

        private String floorplanClientId;

        private BigDecimal x1;
        private BigDecimal y1;
        private BigDecimal x2;
        private BigDecimal y2;

        @Schema(description = "1 内墙 / 2 外墙 / 3 承重墙 / 4 隔断")
        private Integer wallType;

        private String material;
        private Integer thicknessPx;
        private BigDecimal realThicknessM;
        private String color;
        private BigDecimal opacity;
        private BigDecimal heightM;
    }

    /** 门窗开口快照 */
    @Data
    public static class OpeningVO {

        @Schema(description = "库内编号；空表示新建")
        private Long id;

        @Schema(description = "前端临时标识")
        private String clientId;

        @Schema(description = "所属墙段编号（库内 id 或墙段 clientId）")
        private Long wallId;

        private String wallClientId;

        @Schema(description = "1 门 / 2 窗 / 3 洞")
        private Integer openingType;

        private BigDecimal offsetRatio;
        private Integer widthPx;
        private String material;
        private Long deviceId;
        private Integer manualState;
        private BigDecimal heightM;
    }

    /** 点位快照（仅几何 / 样式字段） */
    @Data
    public static class ItemVO {

        @Schema(description = "库内编号")
        private Long id;

        private BigDecimal posX;
        private BigDecimal posY;
        private Integer rotation;
        private String iconKey;
        private Integer pointSize;

        /** 点位级专业参数（照度 / WiFi 参数覆盖）；空对象 {} 表示清空，null 保持原值 */
        @Schema(description = "点位级专业参数；空对象表示清空，null 保持原值")
        private Map<String, Object> params;
    }

    @Data
    public static class Point {
        private BigDecimal x;
        private BigDecimal y;
    }
}
