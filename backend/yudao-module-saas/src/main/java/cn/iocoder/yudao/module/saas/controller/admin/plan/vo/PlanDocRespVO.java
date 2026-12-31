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
 * 方案交付册
 *
 * <p>一次返回「册子结构 + 数据页内容」：文案从库里读，数据页由服务端按当前点位与设备实时装配。
 * 前端不用自己拼，PDF 与分享页也读这一份，三处才可能一致。
 */
@Data
@Schema(description = "管理后台 - 方案交付册")
public class PlanDocRespVO {

    @Schema(description = "方案编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long planId;

    @Schema(description = "主题键", example = "A")
    private String theme;

    @Schema(description = "主题明细（色值由服务端给，前端不写死）")
    private ThemeVO themeDetail;

    @Schema(description = "内容版本")
    private Integer versionNo;

    @Schema(description = "已校对到的版本")
    private Integer reviewedVersion;

    @Schema(description = "这一版是否已逐页校对过")
    private Boolean reviewed;

    @Schema(description = "页列表")
    private List<PageVO> pages = new ArrayList<>();

    @Data
    @Schema(description = "视觉主题")
    public static class ThemeVO {
        private String key;
        private String name;
        private String desc;
        private String bg;
        private String surface;
        private String text;
        private String sub;
        private String accent;
        private Boolean dark;
    }

    @Data
    @Schema(description = "一页")
    public static class PageVO {

        @Schema(description = "页型", example = "spaces")
        private String type;

        @Schema(description = "页型中文名", example = "空间规划")
        private String label;

        @Schema(description = "标题")
        private String heading;

        @Schema(description = "副标题")
        private String subtitle;

        @Schema(description = "正文")
        private String body;

        @Schema(description = "要点（一行一条）")
        private List<String> bullets = new ArrayList<>();

        @Schema(description = "底部引言")
        private String quote;

        @Schema(description = "讲解稿（销售当面讲用，客户阅读模式不显示）")
        private String narration;

        @Schema(description = "是否启用")
        private Boolean enabled;

        @Schema(description = "正文是否可编辑；false 表示数据页，只允许改标题")
        private Boolean editable;

        // ============ 数据页内容（文案页为 null） ============

        @Schema(description = "空间规划内容")
        private List<SpaceVO> spaces;

        @Schema(description = "场景内容")
        private List<SceneVO> scenes;

        @Schema(description = "设备清单内容")
        private List<DeviceGroupVO> devices;

        @Schema(description = "户型与点位内容")
        private FloorplanVO floorplan;

        @Schema(description = "报价内容（分享模式会被剥掉金额）")
        private QuoteVO quoteData;

        /**
         * 页型配图（门店级，按页型配置）
         *
         * <p>文案页有图就排成「左文右图」，数据页有图就压在标题区右侧 ——
         * 之前每页都是同一种卡片，翻着像在看表格。没有配图的页为 null。
         */
        @Schema(description = "页型配图 URL")
        private String imageUrl;

        /**
         * 概览页的指标块
         *
         * <p>概览页是文案页（门店可改正文），但只有一段正文 + 几行「客厅 20.7㎡ · 4 个点位」
         * 的话，16:9 的一页里必然空掉下半页。指标块由服务端实时算，前端排成网格，
         * 一眼能看出这套方案多大 —— 也让页面有东西可填。
         *
         * <p>只有概览页会填，其它页为 null。
         */
        @Schema(description = "概览指标（仅概览页）")
        private List<MetricVO> metrics;
    }

    @Data
    @Schema(description = "概览页的一个指标")
    public static class MetricVO {

        private String label;

        /** 已经是格式化好的显示值（面积保留一位小数），前端不再做数值运算 */
        private String value;

        /** 单位，可空（如「个」可以不显示） */
        private String unit;
    }

    @Data
    @Schema(description = "一个空间")
    public static class SpaceVO {
        private String roomName;
        private BigDecimal areaSqm;
        private Integer itemCount;
        /** 该房间配了什么，一行一句，如「筒灯 × 4、灯带控制器 × 1」 */
        private List<String> products = new ArrayList<>();
    }

    @Data
    @Schema(description = "一个场景")
    public static class SceneVO {
        private Long id;
        private String name;
        private String category;
        private String description;
        /** 按时间轴排好的步骤，如「0ms 开灯（亮度 90%）」 */
        private List<String> steps = new ArrayList<>();
        private Integer matchedActions;
        private Integer totalActions;
    }

    @Data
    @Schema(description = "按域分组的设备")
    public static class DeviceGroupVO {
        private String domain;
        private String label;
        private Integer count;
        private List<DeviceRowVO> rows = new ArrayList<>();
    }

    @Data
    @Schema(description = "设备清单一行")
    public static class DeviceRowVO {
        private String name;
        private String roomName;
        private String entityId;
        private String stateText;
    }

    @Data
    @Schema(description = "户型与点位")
    public static class FloorplanVO {
        private Long floorplanId;
        private String name;
        private String imageUrl;
        /** 装修渲染图：有就优先用它，没有才用前端 SVG 现画 */
        private String renderImageLight;
        private String renderImageDark;
        private Integer imageWidth;
        private Integer imageHeight;
        /** 点位编号 → 名称，PDF 上与图上圆点对应 */
        private List<PointVO> points = new ArrayList<>();

        /**
         * 房间矩形
         *
         * <p>前端据此现场画一张「装修风格平面图」：房间按用途铺地板色、标注名称与面积。
         * 只有 imageUrl 的话，客户看到的就是一张白底黑线的施工图 ——
         * 放进有主题的册子里像草稿，也不跟主题配色。
         *
         * <p>矩形是设计器里画房间时就有的，不用额外交互。
         */
        private List<RoomRectVO> rooms = new ArrayList<>();
    }

    @Data
    @Schema(description = "户型上的一个房间矩形")
    public static class RoomRectVO {
        private String name;
        private BigDecimal rectX;
        private BigDecimal rectY;
        private BigDecimal rectW;
        private BigDecimal rectH;
        private BigDecimal areaSqm;
    }

    @Data
    @Schema(description = "一个点位")
    public static class PointVO {
        private Integer no;
        private String name;
        private String roomName;
        private Integer x;
        private Integer y;

        /**
         * 点位图标（mdi:xxx）
         *
         * <p>以前册子上的点位只有一个编号圆点，客户看不出这个点装的是什么；
         * 有图标之后「这个位置装的是筒灯还是窗帘电机」一眼可辨。
         */
        @Schema(description = "图标（mdi:xxx）")
        private String iconKey;

        @Schema(description = "设备域：light / cover / switch / climate / sensor …")
        private String domain;

        @Schema(description = "设备状态文案，如「开 · 60%」；未绑定实体时为本地模拟值")
        private String stateText;

        @Schema(description = "开关状态（灯/开关 on，窗帘 open，空调非 off）")
        private Boolean on;

        @Schema(description = "绑定状态：ha=真实实体 / local=本地模拟")
        private String source;

        /**
         * 绑定的 HA 实体 id
         *
         * <p>给分享页用：客户点这个点位时，如果有实体就显示「真实设备」并给反馈动画，
         * 没有就明确标成演示。不下发控制 —— 客户在微信里点一下不该让业主家灯亮。
         */
        @Schema(description = "绑定的设备 id；null = 未绑定")
        private Long deviceId;
    }

    @Data
    @Schema(description = "报价信息")
    public static class QuoteVO {
        /** 设备小计（只含硬件，不含安装/调试） */
        private BigDecimal totalAmount;
        /** 折扣系数，1 = 不打折 */
        private BigDecimal discount;
        /** 应收合计 = (设备 + 安装 + 调试) × 折扣 */
        private BigDecimal finalAmount;
        private Integer itemCount;

        /** 安装费（按方案配置的计费方式算出来的金额） */
        private BigDecimal installFee;
        /** 安装费口径说明，例如「按台数 80 元 × 14 台」 */
        private String installFeeLabel;
        /** 调试费 */
        private BigDecimal debugFee;
        /** 调试费口径说明 */
        private String debugFeeLabel;
        /** 优惠金额 = 小计 − 应收（不打折时为 0） */
        private BigDecimal discountAmount;

        /** 口径说明：设备清单 ≠ 工程报价 */
        private String note;
        /** 价格是否已被剥掉（分享模式） */
        private Boolean stripped;
    }

    /** 供服务端内部装配时临时携带的键值（不序列化成约定字段） */
    @Schema(hidden = true)
    private Map<String, Object> debug;
}
