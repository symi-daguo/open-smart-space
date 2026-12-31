/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Agent 设计文档（一次交付整套设计）
 *
 * <p>这份 VO 同时是 {@code /validate}、{@code /apply} 的入参，也是 {@code /inspect} 的出参，
 * <b>三处必须保持同构</b> —— Agent 的典型工作流是
 * {@code inspect → 改文档 → apply(mode=replace)}，两边形状不一致就没法闭环。
 *
 * <h3>为什么这里几乎没有 @NotNull</h3>
 * 这些字段的空值必须变成 {@code /validate} 里一条带 path 的 issue，而不是 Spring 抛出的
 * 一个 400 通用错误 —— Agent 拿到 400 只知道「请求不合法」，不知道是第几个房间的哪个字段。
 * 所以必填性统一交给 PlanAgentService 的校验器，VO 上只保留 @Size 这类**防内存打爆**的硬上限。
 *
 * <h3>单位约定（与 DO 完全一致，不要在这里换算）</h3>
 * <ul>
 *   <li>坐标（rectX/Y/W/H、x1..y2、posX/posY、polygon）一律是<b>原图像素</b>，
 *       原点在底图左上角，y 向下 —— 与 {@code PlanFloorplanDO.imageWidth/imageHeight} 同一坐标系</li>
 *   <li>真实尺寸（ceilingHeight、realThicknessM、heightM）是<b>米</b></li>
 *   <li>{@code scaleRatio} = 1 米等于多少像素；{@code pixelsPerMeter} = 原图像素 / 真实米</li>
 * </ul>
 */
@Schema(description = "管理后台 - Agent 方案设计文档")
@Data
public class PlanAgentDocReqVO {

    @Schema(description = "幂等键；同一 clientKey + 同一内容指纹在 5 分钟内重复提交直接返回上次结果")
    private String clientKey;

    @Schema(description = "写入模式：create（默认）/ replace（按 planNo 整方案替换）/ merge（按 key 合并）",
            example = "create")
    private String mode = "create";

    @Schema(description = "方案头")
    private PlanNode plan;

    @Schema(description = "户型图（本版本一次只交付一张；多楼层请分多次或用设计器）")
    private FloorplanNode floorplan;

    /** 硬上限 2000，业务软上限 200（超出只报 ERROR，不 400） */
    @Size(max = 2000, message = "rooms 数量超出硬上限 2000")
    @Schema(description = "房间列表")
    private List<RoomNode> rooms = new ArrayList<>();

    @Size(max = 5000, message = "walls 数量超出硬上限 5000")
    @Schema(description = "墙段列表（开口嵌在墙上）")
    private List<WallNode> walls = new ArrayList<>();

    @Size(max = 20000, message = "items 数量超出硬上限 20000")
    @Schema(description = "点位列表明细")
    private List<ItemNode> items = new ArrayList<>();

    // ==================== 方案头 ====================

    @Data
    public static class PlanNode {
        /** plan_main.name VARCHAR(128)，Agent 侧限制 64 */
        private String name;
        /** plan_main.plan_no VARCHAR(32)；create 时可不传（服务端按 FA+yyyyMMdd+5 位生成） */
        private String planNo;
        /** plan_main.project_name VARCHAR(128) */
        private String projectName;
        /** plan_main.customer_id，NOT NULL：必须给真实客户 id */
        private Long customerId;
        /** plan_main.description VARCHAR(500) */
        private String description;
        /** 折扣率：0.85 = 8.5 折；plan_main.discount NUMERIC(4,2) */
        private BigDecimal discount;
        /** 折前总额；不给则由明细金额汇总 */
        private BigDecimal totalAmount;
    }

    // ==================== 户型图 ====================

    @Data
    public static class FloorplanNode {
        /** plan_floorplan.name VARCHAR(64) */
        private String name;
        /** plan_floorplan.image_url VARCHAR(512)：线稿底图，点位坐标按它算 */
        private String imageUrl;
        /** 原图像素宽（不是显示宽），>0 */
        private Integer imageWidth;
        /** 原图像素高，>0 */
        private Integer imageHeight;
        /** 比例尺：1 米 = 多少像素；与 pixelsPerMeter 至少给一个 */
        private BigDecimal scaleRatio;
        /** 比例尺：原图像素 / 真实米；与 scaleRatio 至少给一个 */
        private BigDecimal pixelsPerMeter;
        /** 楼层净高（米），1.8~6.0 */
        private BigDecimal ceilingHeight;
        /** 楼层序号，从 1 开始 */
        private Integer floorIndex;
        private Integer sort;
        /** 家具清单，原样序列化进 plan_floorplan.furniture_json（不解析、不丢未知字段） */
        private List<Map<String, Object>> furniture;
    }

    // ==================== 房间 ====================

    @Data
    public static class RoomNode {
        /** 文档内唯一标识，落库不存；items[].roomKey 用它引用 */
        private String key;
        /** plan_room.name VARCHAR(64) */
        private String name;
        /** 1 矩形 / 2 多边形 */
        private Integer shapeType;
        /** 左上角 X（原图像素） */
        private BigDecimal rectX;
        private BigDecimal rectY;
        /** 宽（原图像素），>0 */
        private BigDecimal rectW;
        /** 高（原图像素），>0 */
        private BigDecimal rectH;
        /** shapeType=2 时的顶点，至少 3 个 */
        private List<PointNode> polygon;
        /** 实际面积（㎡）；后端只存不算 */
        private BigDecimal areaSqm;
        private Integer sort;
    }

    @Data
    public static class PointNode {
        private BigDecimal x;
        private BigDecimal y;
    }

    // ==================== 墙 ====================

    @Data
    public static class WallNode {
        /** 文档内唯一标识；openings[].wallKey 用它引用 */
        private String key;
        /** 起点 X（原图像素） */
        private BigDecimal x1;
        private BigDecimal y1;
        /** 终点 X（原图像素） */
        private BigDecimal x2;
        private BigDecimal y2;
        /** 1 内墙 / 2 外墙 / 3 承重墙 / 4 隔断 */
        private Integer wallType;
        /** drywall/brick/concrete/rc/glass/low_e/wood_door/metal_door */
        private String material;
        /** 画布显示厚度 px，1~60 */
        private Integer thicknessPx;
        /** 真实厚度（米），可选 */
        private BigDecimal realThicknessM;
        /** 墙体颜色 #RRGGBB；空串 = 跟随材质建议色 */
        private String color;
        /** 不透明度 0~1 */
        private BigDecimal opacity;
        /** 3D 矮墙高度（米），0.5~6 */
        private BigDecimal heightM;
        private Integer sort;
        @Size(max = 200, message = "单面墙的开口硬上限 200")
        private List<OpeningNode> openings = new ArrayList<>();
    }

    // ==================== 开口 ====================

    @Data
    public static class OpeningNode {
        /** 所属墙的 key（必须能在 walls[].key 里找到） */
        private String wallKey;
        /** 1 门 / 2 窗 / 3 洞 */
        private Integer openingType;
        /** 开口中心沿墙段的比例位置 0~1（0.5 = 居中） */
        private BigDecimal offsetRatio;
        /** 开口宽度（原图像素），>0 */
        private Integer widthPx;
        /** 门窗材质键；空则按类型取默认 */
        private String material;
        /** 绑定的门磁/窗磁（iot_device.id） */
        private Long deviceId;
        /** 手动开合：0 关 / 1 开（未绑设备时用） */
        private Integer manualState;
        /** 真实高度（米） */
        private BigDecimal heightM;
        private Integer sort;
    }

    // ==================== 点位 ====================

    @Data
    public static class ItemNode {
        /** 文档内标识；merge 时用 item-{id} 对齐既有行 */
        private String key;
        /** 所属房间 key；为空表示未放置（不会出现在画布上） */
        private String roomKey;
        /** prd_product.id，必须真实存在 */
        private Long productId;
        /** 数量，>=1 */
        private Integer quantity;
        /** 点位中心 X（原图像素）；null = 还没放到图上 */
        private BigDecimal posX;
        private BigDecimal posY;
        /** 1 灯 / 2 开关 / 3 插座 / 4 传感器 / 5 窗帘 / 6 空调 / 7 面板 / 8 其他 */
        private Integer pointType;
        /** 图标旋转角度 0~359（顺时针） */
        private Integer rotation;
        /** 前端图标标识，如 light-ceiling；VARCHAR(64) */
        private String iconKey;
        /** 画布显示尺寸 px；null 时前端按 22px */
        private Integer pointSize;
        /** 绑定的真实设备（iot_device.id） */
        private Long deviceId;
        /** 折后单价；不给则按产品市场价 × 方案折扣推算 */
        private BigDecimal finalPrice;
        /** 赠送（不计价） */
        private Boolean isGift;
        /** 备注 VARCHAR(255) */
        private String remark;
        private Integer sort;
        /** 未绑 HA 时的本地状态，序列化成 JSON 存 plan_item.local_state(jsonb) */
        private Map<String, Object> localState;
    }
}
