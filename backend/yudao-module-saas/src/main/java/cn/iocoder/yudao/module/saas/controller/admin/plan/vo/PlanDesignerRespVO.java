/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 管理后台 - 方案设计器聚合数据
 *
 * 设计器一次请求要拿到「户型图 + 房间轮廓 + 点位 + 产品信息」，原因有两个：
 *   1. 画布要一次性画完，分三次请求会出现「底图到了、轮廓还没到」的闪烁；
 *   2. 坐标必须来自同一份数据，否则滚动/拖拽过程中房间和点位可能来自不同版本。
 *
 * 所以这是**只读聚合**，不做 N+1：房间、明细、产品各一次批量查询。
 */
@Schema(description = "管理后台 - 方案设计器数据 Response VO")
@Data
public class PlanDesignerRespVO {

    // ==================== 方案头 ====================
    private Long planId;
    private String planNo;
    private String planName;
    private String projectName;
    private String customerName;
    private Integer status;
    /** 折扣率（0.85 = 8.5 折），设计器里新增点位按这个算价 */
    private BigDecimal discount;
    /** 方案乐观锁版本号；快照保存必带 expectedRevision，null 按 0 处理 */
    private Integer revision;

    /** 方案级分析元数据（circuits / dimensions 等）；空 / nil 归一为空 Map，前端容错 */
    private Map<String, Object> analysis;

    /** 户型图（每张图自带该图上的房间与点位） */
    private List<FloorplanVO> floorplans = new ArrayList<>();

    /** 还没放置到任何户型图上的房间（floorplan_id 为空） */
    private List<RoomVO> unplacedRooms = new ArrayList<>();

    /**
     * 还没归属到任何户型图的点位
     *
     * 两种来源：房间为空（PlanEditor 里没选房间），或房间没挂户型图。
     * 这类点位在画布上没有落点，前端只在侧栏列出并提示先给房间挂图。
     */
    private List<ItemVO> unplacedItems = new ArrayList<>();

    /**
     * 墙体（含门窗开口）。
     *
     * 一次性返回全方案的墙，不按户型图过滤 —— 画布切换楼层时不用再请求，
     * 而且光照/热力图计算需要跨楼层判断（楼梯井）。
     */
    private List<WallVO> walls = new ArrayList<>();

    @Data
    public static class FloorplanVO {
        private Long id;
        private String name;
        private String imageUrl;
        /** 装修渲染图（浅色 / 深色各一张），供册子按主题取用 */
        private String renderImageLight;
        private String renderImageDark;
        private Integer imageWidth;
        private Integer imageHeight;
        /** 1 米 = 多少像素；空表示未标定 */
        private BigDecimal scaleRatio;

        /** 楼层净高（米），决定光斑直径；空则前端按 2.8 兜底 */
        private BigDecimal ceilingHeight;

        /** 平面图裁剪范围（原图像素）；四列全空则前端自动检测 */
        private BigDecimal cropX;
        private BigDecimal cropY;
        private BigDecimal cropW;
        private BigDecimal cropH;

        /** 比例尺：原图像素 / 真实米；null = 未标定（此时热力图不可用，光照不受影响） */
        private BigDecimal pixelsPerMeter;
        private Integer floorIndex;
        private Integer sort;
        /** 家具清单 JSON（外部设计器导出，前端解析渲染；空 = 没导过家具） */
        private String furnitureJson;

        /** 设计器原始方案 JSON（客户 3D 展示页注入设计器 localStorage 用；原样存储） */
        private String designerJson;

        /**
         * 该户型图的家具总数（只读，服务端按 furniture_json 统计后回填，不落库）
         *
         * <p>封面/概览页的「家具 N 件」用它，不要各出口自己再解析一遍 JSON。
         */
        private Integer furnitureTotal;

        /**
         * 未归属到任何房间的家具件数（只读，服务端按几何归属计算后回填）
         *
         * <p>家具中心点落在所有房间轮廓之外（例如贴外墙、落在半墙厚的内缩带里）就是未归属；
         * 如实计数，不硬塞给最近的房间。总数 = Σ每间房 + 未归属。
         */
        private Integer furnitureUnassigned;

        /** 是否有设计器原始数据（分享接口只给布尔，不给正文） */
        private Boolean hasDesigner;
        private List<RoomVO> rooms = new ArrayList<>();
        private List<ItemVO> items = new ArrayList<>();
    }

    @Data
    public static class RoomVO {
        private Long id;
        private Long planId;
        private Long floorplanId;
        private String name;
        private Integer sort;
        /** 1 矩形 / 2 多边形 */
        private Integer shapeType;
        private BigDecimal rectX;
        private BigDecimal rectY;
        private BigDecimal rectW;
        private BigDecimal rectH;
        /** 多边形顶点；矩形形状时为 null */
        private List<PointVO> polygon;
        /** 实际面积（㎡），未标定比例尺时为 null */
        private BigDecimal areaSqm;

        /** 房间功能类型 key；空表示未设置 */
        private String roomType;

        /**
         * 本房间的家具件数（只读，服务端按几何归属回填，不落库）
         *
         * <p>家具 JSON 只有坐标没有 room_id，按 room_id 分组永远是 0；
         * 这里由 {@code FurnitureRoomAssigner} 把家具中心点投到本房间多边形里统计。
         * 空间清单（PPTX）与分享响应共用这一个值。
         */
        private Integer furnitureCount;
    }

    @Data
    public static class PointVO {
        private BigDecimal x;
        private BigDecimal y;
    }

    @Schema(description = "墙段（含开口）")
    @Data
    public static class WallVO {
        private Long id;
        private Long floorplanId;
        private BigDecimal x1;
        private BigDecimal y1;
        private BigDecimal x2;
        private BigDecimal y2;
        /** 1 内墙 / 2 外墙 / 3 承重墙 / 4 隔断 */
        private Integer wallType;
        private String material;
        private Integer thicknessPx;
        /** 真实厚度（米）：热力图路径损耗要用，没标比例尺时为 null */
        private BigDecimal realThicknessM;
        /** 墙体颜色 #RRGGBB；空 = 前端按材质取建议色 */
        private String color;
        /** 不透明度 0~1 */
        private BigDecimal opacity;
        /** 3D 矮墙高度（米） */
        private BigDecimal heightM;
        private List<OpeningVO> openings = new ArrayList<>();
    }

    @Schema(description = "门窗开口")
    @Data
    public static class OpeningVO {
        private Long id;
        private Long wallId;
        /** 1 门 / 2 窗 / 3 洞 */
        private Integer openingType;
        private BigDecimal offsetRatio;
        private Integer widthPx;
        private String material;
        private Long deviceId;
        private Integer manualState;
        /**
         * 计算后的开合状态：绑了设备读设备，离线/未绑用手动值。
         * 前端据此决定这段要不要当作遮挡 —— 不要自己再算一遍，两边算必然不一致。
         */
        private Boolean open;
        private String stateText;
    }

    @Data
    public static class ItemVO {
        private Long id;
        private Long planId;
        private Long roomId;
        private Long productId;
        private String productName;
        private String productModel;
        private String unit;
        private Integer quantity;
        private BigDecimal originPrice;
        private BigDecimal finalPrice;
        private BigDecimal amount;
        private Boolean isGift;
        private String remark;
        /** 点位类型：1 灯 / 2 开关 / 3 插座 / 4 传感器 / 5 窗帘 / 6 空调 / 7 面板 / 8 其他 */
        private Integer pointType;
        /** 原图像素坐标；null = 还没放到图上（前端放进「待放置」列表） */
        private BigDecimal posX;
        private BigDecimal posY;
        private Integer rotation;
        private String iconKey;
        /** 客户侧可直接渲染的图标地址（图片 URL 或 data:image/svg+xml;base64,...）；空则由前端按 iconKey 走离线图标集 */
        private String iconUrl;

        /** 绑定的真实设备；null = 纯展示点位，没有可读状态 */
        private Long deviceId;

        /**
         * 设备域（同 HA 的 domain）：light / switch / cover / climate / sensor …
         *
         * <p>由「产品类目 → 点位类型 → 产品名」三级判定得出（见 ProductDomainResolver）。
         * 前端用它决定绑定面板里哪些实体是候选、以及控件的形状。
         */
        private String deviceDomain;

        /** 显示尺寸 px；null = 前端用默认 22px */
        private Integer pointSize;

        /**
         * 设备状态的可视化中间模型（2D 与将来的 3D 渲染器共用）。
         * deviceId 为空时为 null，前端按「未绑定设备」画静态图标。
         */
        private DeviceVisualVO deviceVisual;

        /** 点位级专业参数（照度 / WiFi 参数覆盖）；空 / nil 归一为空 Map */
        private Map<String, Object> params;

        /**
         * 产品照明默认参数：仅当产品四字段任一非空时返回
         * {@code {fluxLm, powerW, beamAngleDeg, colorTempK}}，否则 null
         */
        private Map<String, Object> lightingDefaults;
    }
}
