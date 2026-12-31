/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareCreateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSharePublicRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentApplyRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentDocReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentInspectRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentIssueVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentSchemaRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentShareReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentShareRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentValidateRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentVerifyRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanFloorplanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanOpeningDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanRoomDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanShareDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanWallDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanFloorplanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanOpeningMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanRoomMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanShareMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanWallMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.type.TypeReference;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NO_PERMISSION;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanAgentErrorCode.PLAN_AGENT_DOC_INVALID;
import static cn.iocoder.yudao.module.saas.enums.PlanAgentErrorCode.PLAN_AGENT_MODE_INVALID;
import static cn.iocoder.yudao.module.saas.enums.PlanAgentErrorCode.PLAN_AGENT_PLAN_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanAgentErrorCode.PLAN_AGENT_PLAN_NO_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanAgentErrorCode.PLAN_AGENT_PLAN_NO_REQUIRED;

/**
 * 方案设计 Agent 服务（Agent 网关 5 个工具的底座）
 *
 * <p>两个入口共用这一份 Service：
 * <ul>
 *   <li>管理端 REST：{@code /saas/plan/agent/*}（后台登录态 + saas:plan:* 权限，给人/调试用）</li>
 *   <li>Agent 网关：{@code /saas/agent/gateway/invoke} 上的
 *       {@code plan.design.schema / validate / apply / inspect / verify}
 *       （X-Api-Key + 工具授权 + 审计，执行器在 service/agent/gateway/handler/PlanDesign*Tool）</li>
 * </ul>
 * 业务语义只有一份，鉴权/审计/授权模型各自归各自那层。
 *
 * <h3>这个类解决的到底是什么</h3>
 * 设计器有 55 个细粒度接口（一次存一个点位、一段墙），Agent 要交付一套户型得连调十几次，
 * 中途失败就是半成品脏数据 —— 而且它没有任何办法知道自己交的东西对不对。
 * 所以这里只做两件事：
 * <ol>
 *   <li><b>一次交付</b>：{@link #apply} 一个事务写完 plan / floorplan / rooms / walls / openings / items，
 *       顺序严格是 房间 → 墙 → 开口 → 点位（后者要引用前者的真实 id）</li>
 *   <li><b>自证</b>：{@link #validate} 落库前纯校验、{@link #verify} 落库后真查库自检。
 *       两个接口都不允许「看起来成功」—— 要么给出带 path 的具体问题，要么给出查过的数字</li>
 * </ol>
 *
 * <h3>几条不可越过的线</h3>
 * <ul>
 *   <li>校验里 productId / deviceId <b>只做一次批量查询</b>：2000 个点位逐个查就是 2000 次往返，
 *       2 核机器直接被打死</li>
 *   <li>replace 的删除条件<b>必须带 planId</b>，绝不允许无 where 的 delete</li>
 *   <li>validate / inspect / verify 三个接口<b>只读</b>，不做任何写操作（包括访问计数）</li>
 * </ul>
 */
@Service
@Slf4j
public class PlanAgentService {

    // ==================== 常量 ====================

    /** 文档格式版本；改字段契约时同步 +1 */
    public static final String DOC_VERSION = "1.0";

    /** 业务软上限：超出报 ERROR（不是 400，Agent 要拿到可读原因） */
    private static final int MAX_ROOMS = 200;
    private static final int MAX_WALLS = 500;
    private static final int MAX_ITEMS = 2000;
    private static final int MAX_OPENINGS_PER_WALL = 20;
    /** 请求体硬上限（字节） */
    private static final long MAX_REQUEST_BYTES = 2L * 1024 * 1024;

    private static final String MODE_CREATE = "create";
    private static final String MODE_REPLACE = "replace";
    private static final String MODE_MERGE = "merge";

    /** plan_wall.material / plan_opening.material 的合法键（来自 PlanWallDO 的 @Schema 注释与 DDL 注释） */
    private static final List<String> MATERIAL_KEYS = List.of(
            "drywall", "brick", "concrete", "rc", "glass", "low_e", "wood_door", "metal_door");

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal ONE = BigDecimal.ONE;

    private static final String IDEM_KEY_PREFIX = "saas:plan:agent:idem:";

    /** 管理端 API 前缀；与 WebProperties.adminApi.prefix 默认值一致（pptxUrl 需要带上它） */
    private static final String ADMIN_API_PREFIX = "/admin-api";
    private static final Duration IDEM_TTL = Duration.ofSeconds(300);

    private static final String KEY_ROOM_PREFIX = "room-";
    private static final String KEY_WALL_PREFIX = "wall-";
    private static final String KEY_ITEM_PREFIX = "item-";

    // ==================== 依赖 ====================

    @Resource
    private PlanMapper planMapper;
    @Resource
    private PlanFloorplanMapper planFloorplanMapper;
    @Resource
    private PlanRoomMapper planRoomMapper;
    @Resource
    private PlanWallMapper planWallMapper;
    @Resource
    private PlanOpeningMapper planOpeningMapper;
    @Resource
    private PlanItemMapper planItemMapper;
    @Resource
    private PlanShareMapper planShareMapper;
    @Resource
    private ProductMapper productMapper;
    @Resource
    private DeviceMapper deviceMapper;
    @Resource
    private CustomerMapper customerMapper;

    @Resource
    private PlanShareDataBuilder planShareDataBuilder;
    @Resource
    private PlanShareService planShareService;

    /** 对外站点根地址；未配置时链接退回相对路径（不硬编码域名） */
    @Value("${yudao.web-url:}")
    private String webUrl;

    /**
     * 分享页设备控制复用设计器逻辑，这里不碰；但 Redis 只用 StringRedisTemplate 就够，
     * 不为了幂等另配序列化器（与 PlanSharePptxService 的用法保持一致）。
     */
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    // ==================================================================
    // 一、plan.design.schema —— 能力自描述
    // ==================================================================

    public PlanAgentSchemaRespVO schema() {
        PlanAgentSchemaRespVO vo = new PlanAgentSchemaRespVO();
        vo.setVersion(DOC_VERSION);

        // ---- 枚举 ----
        Map<String, Object> enums = vo.getEnums();
        enums.put("pointType", ordered(
                "1", "灯", "2", "开关", "3", "插座", "4", "传感器",
                "5", "窗帘", "6", "空调", "7", "面板", "8", "其他"));
        enums.put("wallType", ordered(
                "1", "内墙", "2", "外墙", "3", "承重墙", "4", "隔断"));
        // 真实取值来自 PlanOpeningDO#openingType 字段注释与 wall-opening-schema.sql 的 COMMENT
        enums.put("openingType", ordered(
                "1", "门", "2", "窗", "3", "洞（无门框）"));
        enums.put("shapeType", ordered(
                "1", "矩形（用 rectX/rectY/rectW/rectH）", "2", "多边形（用 polygon）"));
        enums.put("material", new ArrayList<>(MATERIAL_KEYS));
        enums.put("mode", List.of(MODE_CREATE, MODE_REPLACE, MODE_MERGE));
        enums.put("manualState", ordered("0", "关", "1", "开"));

        // ---- 字段 ----
        Map<String, List<PlanAgentSchemaRespVO.FieldDef>> fields = vo.getFields();
        fields.put("plan", PlanAgentSchemaRespVO.FieldDef.list(
                fd("name", "string", true, "", "方案名，非空且 ≤64 字"),
                fd("planNo", "string", false, "", "方案编号；只允许 [A-Za-z0-9_-]，≤32 字（plan_main.plan_no 列宽）。create 时可不传，服务端按 FA+yyyyMMdd+5 位生成"),
                fd("projectName", "string", false, "", "项目/小区名，≤128 字"),
                fd("customerId", "long", true, "", "客户 id，必须是真实存在的 crm_customer.id（plan_main.customer_id NOT NULL）"),
                fd("description", "string", false, "", "备注，≤500 字"),
                fd("discount", "decimal", false, "倍", "折扣率，0.01~1.00；0.85 = 8.5 折，缺省 1.00"),
                fd("totalAmount", "decimal", false, "元", "折前总额；不给则按 Σ(finalPrice×quantity) 汇总")));

        fields.put("floorplan", PlanAgentSchemaRespVO.FieldDef.list(
                fd("name", "string", false, "", "楼层名，≤64 字；缺省「一层平面图」"),
                fd("imageUrl", "string", true, "", "线稿底图 URL，≤512 字。点位坐标按这张图的原图像素计算"),
                fd("imageWidth", "int", true, "px", "原图像素宽，>0（不是显示宽）"),
                fd("imageHeight", "int", true, "px", "原图像素高，>0"),
                fd("scaleRatio", "decimal", false, "px/m", "1 米 = 多少像素，>0；与 pixelsPerMeter 至少给一个，都给时以本字段为准"),
                fd("pixelsPerMeter", "decimal", false, "px/m", "原图像素 / 真实米，>0；scaleRatio 缺省时用它推算"),
                fd("ceilingHeight", "decimal", false, "m", "楼层净高，1.8~6.0；决定光斑直径，缺省按前端 2.8 兜底"),
                fd("floorIndex", "int", false, "", "楼层序号，从 1 开始，缺省 1"),
                fd("sort", "int", false, "", "同方案内排序"),
                fd("furniture", "array", false, "", "家具清单，原样序列化进 furniture_json（不解析、不丢未知字段）")));

        fields.put("rooms", PlanAgentSchemaRespVO.FieldDef.list(
                fd("key", "string", true, "", "文档内唯一，≤64 字；items[].roomKey 用它引用。落库不存该字段"),
                fd("name", "string", true, "", "房间名，≤64 字"),
                fd("shapeType", "int", true, "", "1 矩形 / 2 多边形"),
                fd("rectX", "decimal", false, "px", "矩形左上角 X（原图像素），shapeType=1 时必填"),
                fd("rectY", "decimal", false, "px", "矩形左上角 Y"),
                fd("rectW", "decimal", false, "px", "矩形宽，>0"),
                fd("rectH", "decimal", false, "px", "矩形高，>0"),
                fd("polygon", "array", false, "px", "顶点数组 [{x,y}]，≥3 个；shapeType=2 时必填"),
                fd("areaSqm", "decimal", false, "㎡", "实际面积；后端只存不算"),
                fd("sort", "int", false, "", "排序号")));

        fields.put("walls", PlanAgentSchemaRespVO.FieldDef.list(
                fd("key", "string", true, "", "文档内唯一，≤64 字；openings[].wallKey 用它引用"),
                fd("x1", "decimal", true, "px", "起点 X（原图像素）"),
                fd("y1", "decimal", true, "px", "起点 Y"),
                fd("x2", "decimal", true, "px", "终点 X；与 (x1,y1) 不能重合"),
                fd("y2", "decimal", true, "px", "终点 Y"),
                fd("wallType", "int", false, "", "1 内墙 / 2 外墙 / 3 承重墙 / 4 隔断，缺省 1"),
                fd("material", "string", false, "", "材质键，缺省 drywall"),
                fd("thicknessPx", "int", false, "px", "画布显示厚度 1~60，缺省 6"),
                fd("realThicknessM", "decimal", false, "m", "真实厚度，可选"),
                fd("color", "string", false, "", "#RRGGBB；空串 = 跟随材质建议色"),
                fd("opacity", "decimal", false, "", "不透明度 0~1，缺省 1"),
                fd("heightM", "decimal", false, "m", "3D 矮墙高度 0.5~6.0"),
                fd("sort", "int", false, "", "排序号"),
                fd("openings", "array", false, "", "该墙上的开口，见 walls[].openings")));

        fields.put("walls[].openings", PlanAgentSchemaRespVO.FieldDef.list(
                fd("wallKey", "string", true, "", "所属墙的 key，必须能在 walls[].key 里找到"),
                fd("openingType", "int", false, "", "1 门 / 2 窗 / 3 洞，缺省 1"),
                fd("offsetRatio", "decimal", false, "", "开口中心沿墙段的比例位置 0~1，缺省 0.5"),
                fd("widthPx", "int", false, "px", "开口宽度，>0，缺省 40"),
                fd("material", "string", false, "", "门窗材质键；空则按类型取默认（门 wood_door / 窗 glass）"),
                fd("deviceId", "long", false, "", "绑定的门磁/窗磁 iot_device.id，可选"),
                fd("manualState", "int", false, "", "0 关 / 1 开，缺省 0"),
                fd("heightM", "decimal", false, "m", "真实高度，可选"),
                fd("sort", "int", false, "", "排序号")));

        fields.put("items", PlanAgentSchemaRespVO.FieldDef.list(
                fd("key", "string", false, "", "可选；merge 时用 item-{id} 对齐既有行"),
                fd("roomKey", "string", false, "", "所属房间 key；为空表示未放置（不会出现在画布上）"),
                fd("productId", "long", true, "", "prd_product.id，必须真实存在（本租户私有或 scope=2 公开）"),
                fd("quantity", "int", true, "", "数量，≥1"),
                fd("posX", "decimal", false, "px", "点位中心 X（原图像素）；与 posY 同时给或同时不给"),
                fd("posY", "decimal", false, "px", "点位中心 Y"),
                fd("pointType", "int", false, "", "1~8，见 enums.pointType"),
                fd("rotation", "int", false, "度", "图标旋转 0~359"),
                fd("iconKey", "string", false, "", "前端图标标识，≤64 字"),
                fd("pointSize", "int", false, "px", "画布显示尺寸；缺省前端按 22"),
                fd("deviceId", "long", false, "", "绑定的真实设备 iot_device.id"),
                fd("finalPrice", "decimal", false, "元", "折后单价；不给则按产品市场价 × 方案折扣推算"),
                fd("isGift", "boolean", false, "", "赠送不计价（amount 记 0）"),
                fd("remark", "string", false, "", "备注，≤255 字"),
                fd("sort", "int", false, "", "排序号"),
                fd("localState", "object", false, "", "未绑 HA 时的本地状态，序列化进 jsonb")));

        // ---- 示例 ----
        vo.setExample(buildExample());
        vo.setExampleNote("customerId / productId 为占位值，请换成你所在租户真实存在的 id；"
                + "apply 前先调 /validate，ERROR 清零再提交");

        // ---- 上限 ----
        Map<String, Object> limits = vo.getLimits();
        limits.put("maxRooms", MAX_ROOMS);
        limits.put("maxWalls", MAX_WALLS);
        limits.put("maxItems", MAX_ITEMS);
        limits.put("maxOpeningsPerWall", MAX_OPENINGS_PER_WALL);
        limits.put("maxRequestBytes", MAX_REQUEST_BYTES);
        limits.put("modalNote", "坐标单位是原图像素（不是 CSS 像素、不是毫米）；真实尺寸单位是米");
        return vo;
    }

    private static Map<String, Object> ordered(String... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return map;
    }

    private static PlanAgentSchemaRespVO.FieldDef fd(String name, String type, boolean required,
                                                     String unit, String note) {
        return new PlanAgentSchemaRespVO.FieldDef(name, type, required, unit, note);
    }

    /** 一份最小可跑通文档：2 房间 + 2 段墙 + 1 门 + 1 点位 */
    private static PlanAgentDocReqVO buildExample() {
        PlanAgentDocReqVO doc = new PlanAgentDocReqVO();
        doc.setMode(MODE_CREATE);

        PlanAgentDocReqVO.PlanNode plan = new PlanAgentDocReqVO.PlanNode();
        plan.setName("三居室智能方案");
        plan.setProjectName("大锅小区 3 栋 2801");
        plan.setCustomerId(1L);
        plan.setDescription("Agent 示例文档");
        plan.setDiscount(new BigDecimal("0.90"));
        plan.setTotalAmount(new BigDecimal("199.00"));
        doc.setPlan(plan);

        PlanAgentDocReqVO.FloorplanNode fp = new PlanAgentDocReqVO.FloorplanNode();
        fp.setName("一层平面图");
        fp.setImageUrl("https://example.com/floorplan.png");
        fp.setImageWidth(1600);
        fp.setImageHeight(1200);
        fp.setScaleRatio(new BigDecimal("50"));
        fp.setCeilingHeight(new BigDecimal("2.80"));
        fp.setFloorIndex(1);
        doc.setFloorplan(fp);

        doc.getRooms().add(room("room-living", "客厅", 100, 100, 600, 400, 1));
        doc.getRooms().add(room("room-bed", "主卧", 800, 100, 500, 400, 2));

        PlanAgentDocReqVO.WallNode w1 = wall("wall-south", 100, 100, 700, 100, 2, "brick", 12);
        PlanAgentDocReqVO.OpeningNode door = new PlanAgentDocReqVO.OpeningNode();
        door.setWallKey("wall-south");
        door.setOpeningType(1);
        door.setOffsetRatio(new BigDecimal("0.50"));
        door.setWidthPx(90);
        door.setMaterial("wood_door");
        w1.getOpenings().add(door);
        doc.getWalls().add(w1);
        doc.getWalls().add(wall("wall-west", 100, 100, 100, 500, 2, "brick", 12));

        PlanAgentDocReqVO.ItemNode item = new PlanAgentDocReqVO.ItemNode();
        item.setKey("item-living-light");
        item.setRoomKey("room-living");
        item.setProductId(1L);
        item.setQuantity(1);
        item.setPosX(new BigDecimal("300"));
        item.setPosY(new BigDecimal("300"));
        item.setPointType(1);
        item.setRotation(0);
        item.setIconKey("light-ceiling");
        item.setPointSize(22);
        item.setFinalPrice(new BigDecimal("199.00"));
        item.setIsGift(false);
        doc.getItems().add(item);
        return doc;
    }

    private static PlanAgentDocReqVO.RoomNode room(String key, String name, int x, int y, int w, int h, int sort) {
        PlanAgentDocReqVO.RoomNode node = new PlanAgentDocReqVO.RoomNode();
        node.setKey(key);
        node.setName(name);
        node.setShapeType(1);
        node.setRectX(BigDecimal.valueOf(x));
        node.setRectY(BigDecimal.valueOf(y));
        node.setRectW(BigDecimal.valueOf(w));
        node.setRectH(BigDecimal.valueOf(h));
        node.setSort(sort);
        return node;
    }

    private static PlanAgentDocReqVO.WallNode wall(String key, int x1, int y1, int x2, int y2,
                                                   int type, String material, int thickness) {
        PlanAgentDocReqVO.WallNode node = new PlanAgentDocReqVO.WallNode();
        node.setKey(key);
        node.setX1(BigDecimal.valueOf(x1));
        node.setY1(BigDecimal.valueOf(y1));
        node.setX2(BigDecimal.valueOf(x2));
        node.setY2(BigDecimal.valueOf(y2));
        node.setWallType(type);
        node.setMaterial(material);
        node.setThicknessPx(thickness);
        node.setOpacity(ONE);
        node.setHeightM(new BigDecimal("1.30"));
        return node;
    }

    // ==================================================================
    // 二、plan.design.validate —— 只校验不落库
    // ==================================================================

    /**
     * 纯校验（零写操作）
     *
     * <p>整条链路只有几处读：planNo 是否已存在、productId / deviceId / customerId 批量存在性。
     * 不建表、不缓存、不写日志表 —— Agent 会反复调这个接口试错，任何写操作都会变成脏数据。
     */
    public PlanAgentValidateRespVO validate(PlanAgentDocReqVO doc) {
        Ctx ctx = new Ctx(doc);
        if (doc == null) {
            addError(ctx, "DOC_NULL", "$", "设计文档为空", "请求体应为 PlanAgentDocReqVO 结构，可先 GET /schema 取示例");
            return toValidateResp(ctx);
        }
        doValidate(ctx);
        return toValidateResp(ctx);
    }

    private PlanAgentValidateRespVO toValidateResp(Ctx ctx) {
        PlanAgentValidateRespVO resp = new PlanAgentValidateRespVO();
        resp.setIssues(ctx.issues);
        resp.setOk(ctx.errorCount() == 0);
        Map<String, Object> stats = resp.getStats();
        stats.put("rooms", ctx.doc == null || ctx.doc.getRooms() == null ? 0 : ctx.doc.getRooms().size());
        stats.put("walls", ctx.doc == null || ctx.doc.getWalls() == null ? 0 : ctx.doc.getWalls().size());
        stats.put("openings", ctx.openingCount);
        stats.put("items", ctx.doc == null || ctx.doc.getItems() == null ? 0 : ctx.doc.getItems().size());
        stats.put("errors", ctx.errorCount());
        stats.put("warnings", ctx.warnCount());
        stats.put("productsChecked", ctx.productsChecked);
        stats.put("devicesChecked", ctx.devicesChecked);
        return resp;
    }

    /** 校验上下文：把「文档 + 索引 + 计数」放在一起，避免十几个方法都传一长串参数 */
    private static class Ctx {
        final PlanAgentDocReqVO doc;
        final List<PlanAgentIssueVO> issues = new ArrayList<>();
        final Map<String, PlanAgentDocReqVO.RoomNode> roomByKey = new LinkedHashMap<>();
        final Map<String, PlanAgentDocReqVO.WallNode> wallByKey = new LinkedHashMap<>();
        BigDecimal imageW;
        BigDecimal imageH;
        int openingCount;
        int productsChecked;
        int devicesChecked;

        Ctx(PlanAgentDocReqVO doc) {
            this.doc = doc;
        }

        int errorCount() {
            return (int) issues.stream().filter(i -> PlanAgentIssueVO.SEVERITY_ERROR.equals(i.getSeverity())).count();
        }

        int warnCount() {
            return (int) issues.stream().filter(i -> PlanAgentIssueVO.SEVERITY_WARN.equals(i.getSeverity())).count();
        }
    }

    private void doValidate(Ctx ctx) {
        PlanAgentDocReqVO doc = ctx.doc;
        String mode = normalizeModeOrNull(doc.getMode());
        if (mode == null) {
            addError(ctx, "MODE_INVALID", "mode",
                    "mode 只能是 create / replace / merge，收到：" + doc.getMode(),
                    "不传时按 create 处理");
        }

        validatePlanHeader(ctx, doc.getPlan(), mode);
        validateFloorplan(ctx, doc.getFloorplan());

        // 房间先建索引：墙和点位都要引用它
        if (doc.getRooms() != null) {
            for (int i = 0; i < doc.getRooms().size(); i++) {
                validateRoom(ctx, doc.getRooms().get(i), i);
            }
        }
        if (doc.getWalls() != null) {
            for (int i = 0; i < doc.getWalls().size(); i++) {
                validateWall(ctx, doc.getWalls().get(i), i);
            }
        }
        // 开口依赖墙索引（墙长 + 引用存在性）
        if (doc.getWalls() != null) {
            for (int i = 0; i < doc.getWalls().size(); i++) {
                validateOpenings(ctx, doc.getWalls().get(i), i);
            }
        }

        // 批量存在性校验：items + openings 的 deviceId 合并成一次查询
        Set<Long> productIds = new LinkedHashSet<>();
        Set<Long> deviceIds = new LinkedHashSet<>();
        if (doc.getItems() != null) {
            for (PlanAgentDocReqVO.ItemNode item : doc.getItems()) {
                if (item != null && item.getProductId() != null) {
                    productIds.add(item.getProductId());
                }
                if (item != null && item.getDeviceId() != null) {
                    deviceIds.add(item.getDeviceId());
                }
            }
        }
        if (doc.getWalls() != null) {
            for (PlanAgentDocReqVO.WallNode wall : doc.getWalls()) {
                if (wall == null || wall.getOpenings() == null) {
                    continue;
                }
                for (PlanAgentDocReqVO.OpeningNode opening : wall.getOpenings()) {
                    if (opening != null && opening.getDeviceId() != null) {
                        deviceIds.add(opening.getDeviceId());
                    }
                }
            }
        }
        Map<Long, ProductDO> products = loadProducts(productIds, ctx);
        Map<Long, DeviceDO> devices = loadDevices(deviceIds, ctx);

        validateItemDevices(ctx, devices);

        BigDecimal itemsTotal = validateItems(ctx, products);
        validateTotals(ctx, itemsTotal);

        // 上限
        int roomCount = doc.getRooms() == null ? 0 : doc.getRooms().size();
        int wallCount = doc.getWalls() == null ? 0 : doc.getWalls().size();
        int itemCount = doc.getItems() == null ? 0 : doc.getItems().size();
        if (roomCount > MAX_ROOMS) {
            addError(ctx, "LIMIT_ROOMS_EXCEEDED", "rooms",
                    "房间数 " + roomCount + " 超过单次上限 " + MAX_ROOMS,
                    "拆成多次 apply（mode=merge），或先用设计器搭骨架");
        }
        if (wallCount > MAX_WALLS) {
            addError(ctx, "LIMIT_WALLS_EXCEEDED", "walls",
                    "墙段数 " + wallCount + " 超过单次上限 " + MAX_WALLS, "拆成多次 apply");
        }
        if (itemCount > MAX_ITEMS) {
            addError(ctx, "LIMIT_ITEMS_EXCEEDED", "items",
                    "点位数 " + itemCount + " 超过单次上限 " + MAX_ITEMS,
                    "拆成多次 apply（mode=merge），或按楼层分批交付");
        }
    }

    // ---------------- 方案头 ----------------

    private void validatePlanHeader(Ctx ctx, PlanAgentDocReqVO.PlanNode plan, String mode) {
        if (plan == null) {
            addError(ctx, "PLAN_REQUIRED", "plan", "缺少方案头", "plan.name / plan.customerId 必填");
            return;
        }
        if (!StringUtils.hasText(plan.getName())) {
            addError(ctx, "PLAN_NAME_REQUIRED", "plan.name", "方案名为空", "填一个 ≤64 字的方案名");
        } else if (plan.getName().trim().length() > 64) {
            addError(ctx, "PLAN_NAME_TOO_LONG", "plan.name",
                    "方案名 " + plan.getName().trim().length() + " 字，超过 64 字", "精简方案名");
        }

        String planNo = plan.getPlanNo();
        if (StringUtils.hasText(planNo)) {
            String trimmed = planNo.trim();
            // plan_main.plan_no 是 VARCHAR(32)，比文档里写的 40 更严；按库宽卡，避免落库时才炸
            if (!trimmed.matches("[A-Za-z0-9_-]{1,32}")) {
                addError(ctx, "PLAN_NO_FORMAT", "plan.planNo",
                        "方案编号「" + trimmed + "」不合法（只允许字母/数字/下划线/短横线，≤32 字）",
                        "例：FA2026112500001");
            }
            if (MODE_CREATE.equals(mode) && existsPlanNo(trimmed)) {
                addError(ctx, "PLAN_NO_EXISTS", "plan.planNo",
                        "方案编号「" + trimmed + "」已存在",
                        "改用 mode=replace 覆盖，或换一个编号");
            }
        } else if (MODE_REPLACE.equals(mode) || MODE_MERGE.equals(mode)) {
            addError(ctx, "PLAN_NO_REQUIRED", "plan.planNo",
                    "mode=" + mode + " 必须提供 planNo", "planNo 是定位现有方案的唯一锚点");
        }

        if (plan.getCustomerId() == null) {
            addError(ctx, "PLAN_CUSTOMER_REQUIRED", "plan.customerId",
                    "缺少客户 id（plan_main.customer_id NOT NULL）", "填一个真实存在的客户 id");
        } else {
            CustomerDO customer = customerMapper.selectById(plan.getCustomerId());
            if (customer == null) {
                addError(ctx, "PLAN_CUSTOMER_NOT_EXISTS", "plan.customerId",
                        "客户 " + plan.getCustomerId() + " 不存在或已删除", "换一个有效的客户 id");
            }
        }

        if (plan.getProjectName() != null && plan.getProjectName().length() > 128) {
            addError(ctx, "PLAN_PROJECT_NAME_TOO_LONG", "plan.projectName",
                    "项目名超过 128 字（plan_main.project_name 列宽）", "精简到 128 字以内");
        }
        if (plan.getDescription() != null && plan.getDescription().length() > 500) {
            addError(ctx, "PLAN_DESCRIPTION_TOO_LONG", "plan.description",
                    "描述超过 500 字（plan_main.description 列宽）", "精简描述");
        }
        if (plan.getDiscount() != null) {
            BigDecimal d = plan.getDiscount();
            if (d.compareTo(new BigDecimal("0.01")) < 0 || d.compareTo(ONE) > 0) {
                addError(ctx, "PLAN_DISCOUNT_RANGE", "plan.discount",
                        "折扣率 " + d.toPlainString() + " 不在 0.01~1.00", "0.85 表示 8.5 折");
            }
        }
        if (plan.getTotalAmount() != null && plan.getTotalAmount().compareTo(ZERO) < 0) {
            addError(ctx, "PLAN_TOTAL_NEGATIVE", "plan.totalAmount",
                    "折前总额不能为负", "填 0 或正数，或直接不传由明细汇总");
        }
    }

    // ---------------- 户型图 ----------------

    private void validateFloorplan(Ctx ctx, PlanAgentDocReqVO.FloorplanNode fp) {
        if (fp == null) {
            addError(ctx, "FLOORPLAN_REQUIRED", "floorplan",
                    "缺少户型图", "本版本一次交付必须带一张户型图（底图 + 原图像素尺寸）");
            return;
        }
        if (fp.getName() != null && fp.getName().length() > 64) {
            addError(ctx, "FLOORPLAN_NAME_TOO_LONG", "floorplan.name",
                    "楼层名超过 64 字（plan_floorplan.name 列宽）", "精简名称");
        }
        if (!StringUtils.hasText(fp.getImageUrl())) {
            addError(ctx, "FLOORPLAN_IMAGE_REQUIRED", "floorplan.imageUrl",
                    "缺少底图（imageUrl 为空）", "先上传底图拿到 URL；没有底图坐标无处可落");
        } else if (fp.getImageUrl().length() > 512) {
            addError(ctx, "FLOORPLAN_IMAGE_URL_TOO_LONG", "floorplan.imageUrl",
                    "imageUrl 超过 512 字（plan_floorplan.image_url 列宽）", "换成对象存储地址，不要内联 base64");
        }
        if (fp.getImageWidth() == null || fp.getImageWidth() <= 0) {
            addError(ctx, "FLOORPLAN_IMAGE_WIDTH_INVALID", "floorplan.imageWidth",
                    "imageWidth 必须 > 0", "填底图的**原图像素**宽，不是显示宽");
        } else {
            ctx.imageW = BigDecimal.valueOf(fp.getImageWidth());
        }
        if (fp.getImageHeight() == null || fp.getImageHeight() <= 0) {
            addError(ctx, "FLOORPLAN_IMAGE_HEIGHT_INVALID", "floorplan.imageHeight",
                    "imageHeight 必须 > 0", "填底图的原图像素高");
        } else {
            ctx.imageH = BigDecimal.valueOf(fp.getImageHeight());
        }

        boolean scaleGiven = fp.getScaleRatio() != null;
        boolean ppmGiven = fp.getPixelsPerMeter() != null;
        if (!scaleGiven && !ppmGiven) {
            addError(ctx, "FLOORPLAN_SCALE_MISSING", "floorplan.scaleRatio",
                    "比例尺缺失：scaleRatio 与 pixelsPerMeter 都没给", "填其中一个（px/m），否则算不出实际面积与信号模型距离");
        }
        if (scaleGiven && fp.getScaleRatio().compareTo(ZERO) <= 0) {
            addError(ctx, "FLOORPLAN_SCALE_INVALID", "floorplan.scaleRatio",
                    "scaleRatio 必须 > 0", "1 米等于多少像素，例：50");
        }
        if (ppmGiven && fp.getPixelsPerMeter().compareTo(ZERO) <= 0) {
            addError(ctx, "FLOORPLAN_PPM_INVALID", "floorplan.pixelsPerMeter",
                    "pixelsPerMeter 必须 > 0", "原图像素 / 真实米，例：50");
        }
        if (fp.getCeilingHeight() != null) {
            BigDecimal h = fp.getCeilingHeight();
            if (h.compareTo(new BigDecimal("1.8")) < 0 || h.compareTo(new BigDecimal("6.0")) > 0) {
                addError(ctx, "FLOORPLAN_CEILING_RANGE", "floorplan.ceilingHeight",
                        "层高 " + h.toPlainString() + " 米超出 1.8~6.0", "老房 2.4~2.6、平层 2.8~2.9、别墅挑高 3.2+");
            }
        }
    }

    // ---------------- 房间 ----------------

    private void validateRoom(Ctx ctx, PlanAgentDocReqVO.RoomNode room, int i) {
        String path = "rooms[" + i + "]";
        if (room == null) {
            addError(ctx, "ROOM_NULL", path, "房间节点为空", "删除这个元素");
            return;
        }
        if (!StringUtils.hasText(room.getKey())) {
            addError(ctx, "ROOM_KEY_REQUIRED", path + ".key", "房间 key 为空",
                    "key 是文档内引用标识，例：room-living");
        } else {
            if (room.getKey().length() > 64) {
                addError(ctx, "ROOM_KEY_TOO_LONG", path + ".key", "房间 key 超过 64 字", "用短标识");
            }
            if (ctx.roomByKey.putIfAbsent(room.getKey(), room) != null) {
                addError(ctx, "ROOM_KEY_DUPLICATE", path + ".key",
                        "房间 key「" + room.getKey() + "」重复", "key 在文档内必须唯一");
            }
        }
        if (!StringUtils.hasText(room.getName())) {
            addError(ctx, "ROOM_NAME_REQUIRED", path + ".name", "房间名为空", "例：客厅");
        } else if (room.getName().length() > 64) {
            addError(ctx, "ROOM_NAME_TOO_LONG", path + ".name",
                    "房间名超过 64 字（plan_room.name 列宽）", "精简名称");
        }

        Integer shapeType = room.getShapeType();
        if (shapeType == null) {
            addError(ctx, "ROOM_SHAPE_TYPE_REQUIRED", path + ".shapeType",
                    "shapeType 为空", "1 矩形 / 2 多边形");
            return;
        }
        if (shapeType != 1 && shapeType != 2) {
            addError(ctx, "ROOM_SHAPE_TYPE_INVALID", path + ".shapeType",
                    "shapeType=" + shapeType + "，只能是 1 或 2", "1 矩形 / 2 多边形");
            return;
        }

        if (shapeType == 1) {
            if (room.getRectW() == null || room.getRectH() == null
                    || room.getRectW().compareTo(ZERO) <= 0 || room.getRectH().compareTo(ZERO) <= 0) {
                addError(ctx, "ROOM_RECT_INVALID", path + ".rectW",
                        "矩形房间的 rectW / rectH 必须 > 0", "宽高都是原图像素");
            }
            if (room.getRectX() == null || room.getRectY() == null) {
                addError(ctx, "ROOM_RECT_INVALID", path + ".rectX",
                        "矩形房间缺少 rectX / rectY", "左上角坐标（原图像素）");
            } else {
                validateRoomInBounds(ctx, room, path);
            }
        } else {
            List<PlanAgentDocReqVO.PointNode> polygon = room.getPolygon();
            if (polygon == null || polygon.size() < 3) {
                addError(ctx, "ROOM_POLYGON_TOO_FEW", path + ".polygon",
                        "多边形房间至少需要 3 个顶点", "按顺时针或逆时针顺序给 [{x,y}]");
            } else {
                for (int p = 0; p < polygon.size(); p++) {
                    PlanAgentDocReqVO.PointNode point = polygon.get(p);
                    if (point == null || point.getX() == null || point.getY() == null) {
                        addError(ctx, "ROOM_POLYGON_POINT_INVALID", path + ".polygon[" + p + "]",
                                "顶点缺少 x / y", "每个顶点都要有原图像素坐标");
                        continue;
                    }
                    checkInBounds(ctx, path + ".polygon[" + p + "]", point.getX(), point.getY());
                }
            }
        }
        if (room.getAreaSqm() != null && room.getAreaSqm().compareTo(ZERO) < 0) {
            addError(ctx, "ROOM_AREA_NEGATIVE", path + ".areaSqm", "面积不能为负", "≤0 时干脆不传");
        }
    }

    private void validateRoomInBounds(Ctx ctx, PlanAgentDocReqVO.RoomNode room, String path) {
        BigDecimal x = room.getRectX();
        BigDecimal y = room.getRectY();
        BigDecimal w = room.getRectW() == null ? ZERO : room.getRectW();
        BigDecimal h = room.getRectH() == null ? ZERO : room.getRectH();
        if (x.compareTo(ZERO) < 0 || y.compareTo(ZERO) < 0) {
            addError(ctx, "ROOM_RECT_OUT_OF_BOUNDS", path + ".rectX",
                    "房间左上角为负坐标（" + plain(x) + ", " + plain(y) + "）",
                    "原点在底图左上角，坐标必须 ≥ 0");
            return;
        }
        if (ctx.imageW == null || ctx.imageH == null) {
            return;
        }
        BigDecimal right = x.add(w);
        BigDecimal bottom = y.add(h);
        if (right.compareTo(ctx.imageW) > 0 || bottom.compareTo(ctx.imageH) > 0) {
            addError(ctx, "ROOM_RECT_OUT_OF_BOUNDS", path + ".rectW",
                    "房间超出底图范围：右下角 (" + plain(right) + ", " + plain(bottom) + ")，"
                            + "底图 " + ctx.imageW + "×" + ctx.imageH,
                    "前端按原图像素直接绘制，越界会画到画布外");
        }
    }

    private void checkInBounds(Ctx ctx, String path, BigDecimal x, BigDecimal y) {
        if (x.compareTo(ZERO) < 0 || y.compareTo(ZERO) < 0) {
            addError(ctx, "ROOM_POLYGON_OUT_OF_BOUNDS", path,
                    "顶点为负坐标（" + plain(x) + ", " + plain(y) + "）", "原点在底图左上角");
            return;
        }
        if (ctx.imageW == null || ctx.imageH == null) {
            return;
        }
        if (x.compareTo(ctx.imageW) > 0 || y.compareTo(ctx.imageH) > 0) {
            addError(ctx, "ROOM_POLYGON_OUT_OF_BOUNDS", path,
                    "顶点超出底图范围（" + plain(x) + ", " + plain(y) + "）",
                    "底图 " + ctx.imageW + "×" + ctx.imageH);
        }
    }

    // ---------------- 墙 ----------------

    private void validateWall(Ctx ctx, PlanAgentDocReqVO.WallNode wall, int i) {
        String path = "walls[" + i + "]";
        if (wall == null) {
            addError(ctx, "WALL_NULL", path, "墙段节点为空", "删除这个元素");
            return;
        }
        if (!StringUtils.hasText(wall.getKey())) {
            addError(ctx, "WALL_KEY_REQUIRED", path + ".key", "墙 key 为空", "例：wall-south");
        } else {
            if (wall.getKey().length() > 64) {
                addError(ctx, "WALL_KEY_TOO_LONG", path + ".key", "墙 key 超过 64 字", "用短标识");
            }
            if (ctx.wallByKey.putIfAbsent(wall.getKey(), wall) != null) {
                addError(ctx, "WALL_KEY_DUPLICATE", path + ".key",
                        "墙 key「" + wall.getKey() + "」重复", "key 在文档内必须唯一");
            }
        }
        if (wall.getX1() == null || wall.getY1() == null || wall.getX2() == null || wall.getY2() == null) {
            addError(ctx, "WALL_ENDPOINT_REQUIRED", path + ".x1",
                    "墙段端点不完整（x1/y1/x2/y2 都要给）", "两端点都是原图像素坐标");
            return;
        }
        if (wall.getX1().compareTo(wall.getX2()) == 0 && wall.getY1().compareTo(wall.getY2()) == 0) {
            addError(ctx, "WALL_ZERO_LENGTH", path + ".x2",
                    "零长度墙：两端点重合", "至少让 x 或 y 有一个方向不同");
        }
        if (ctx.imageW != null && ctx.imageH != null) {
            checkWallEndpointInBounds(ctx, path + ".x1", wall.getX1(), wall.getY1());
            checkWallEndpointInBounds(ctx, path + ".x2", wall.getX2(), wall.getY2());
        }
        if (wall.getThicknessPx() != null
                && (wall.getThicknessPx() < 1 || wall.getThicknessPx() > 60)) {
            addError(ctx, "WALL_THICKNESS_RANGE", path + ".thicknessPx",
                    "墙厚 " + wall.getThicknessPx() + "px 超出 1~60", "这是画布显示厚度，不是真实厚度");
        }
        if (wall.getHeightM() != null) {
            BigDecimal h = wall.getHeightM();
            if (h.compareTo(new BigDecimal("0.5")) < 0 || h.compareTo(new BigDecimal("6")) > 0) {
                addError(ctx, "WALL_HEIGHT_RANGE", path + ".heightM",
                        "墙高 " + h.toPlainString() + " 米超出 0.5~6.0", "3D 矮墙高度；2D 不用它");
            }
        }
        if (wall.getWallType() != null && (wall.getWallType() < 1 || wall.getWallType() > 4)) {
            addWarn(ctx, "WALL_TYPE_UNKNOWN", path + ".wallType",
                    "wallType=" + wall.getWallType() + " 不在 1~4", "1 内墙 / 2 外墙 / 3 承重墙 / 4 隔断");
        }
        if (StringUtils.hasText(wall.getMaterial()) && !MATERIAL_KEYS.contains(wall.getMaterial())) {
            addWarn(ctx, "WALL_MATERIAL_UNKNOWN", path + ".material",
                    "材质键「" + wall.getMaterial() + "」不在材质表里",
                    "可用：" + String.join("/", MATERIAL_KEYS));
        }
        if (wall.getOpacity() != null
                && (wall.getOpacity().compareTo(ZERO) < 0 || wall.getOpacity().compareTo(ONE) > 0)) {
            addError(ctx, "WALL_OPACITY_RANGE", path + ".opacity",
                    "不透明度 " + wall.getOpacity().toPlainString() + " 超出 0~1", "1 = 完全不透明");
        }
        if (wall.getOpenings() != null && wall.getOpenings().size() > MAX_OPENINGS_PER_WALL) {
            addError(ctx, "WALL_OPENINGS_LIMIT", path + ".openings",
                    "这面墙有 " + wall.getOpenings().size() + " 个开口，超过上限 " + MAX_OPENINGS_PER_WALL,
                    "一面墙不太可能有这么多门窗；确认是不是把坐标抄错了");
        }
    }

    private void checkWallEndpointInBounds(Ctx ctx, String path, BigDecimal x, BigDecimal y) {
        if (x.compareTo(ZERO) < 0 || y.compareTo(ZERO) < 0
                || x.compareTo(ctx.imageW) > 0 || y.compareTo(ctx.imageH) > 0) {
            addError(ctx, "WALL_ENDPOINT_OUT_OF_BOUNDS", path,
                    "墙端点超出底图范围（" + plain(x) + ", " + plain(y) + "）",
                    "底图 " + ctx.imageW + "×" + ctx.imageH);
        }
    }

    // ---------------- 开口 ----------------

    private void validateOpenings(Ctx ctx, PlanAgentDocReqVO.WallNode wall, int wi) {
        if (wall == null || wall.getOpenings() == null || wall.getOpenings().isEmpty()) {
            return;
        }
        String base = "walls[" + wi + "].openings";
        double wallLen = wallLength(wall);

        // 用于重叠检测的区间：[start, end]，按 start 排序
        List<double[]> intervals = new ArrayList<>();
        List<Integer> intervalIndexes = new ArrayList<>();

        for (int oi = 0; oi < wall.getOpenings().size(); oi++) {
            PlanAgentDocReqVO.OpeningNode opening = wall.getOpenings().get(oi);
            String path = base + "[" + oi + "]";
            ctx.openingCount++;
            if (opening == null) {
                addError(ctx, "OPENING_NULL", path, "开口节点为空", "删除这个元素");
                continue;
            }
            if (!StringUtils.hasText(opening.getWallKey())) {
                addError(ctx, "OPENING_WALL_KEY_REQUIRED", path + ".wallKey",
                        "开口没有 wallKey", "开口必须挂在某段墙上，wallKey 引用 walls[].key");
            } else if (!ctx.wallByKey.containsKey(opening.getWallKey())) {
                addError(ctx, "OPENING_WALL_NOT_FOUND", path + ".wallKey",
                        "墙 key「" + opening.getWallKey() + "」在文档里不存在",
                        "先定义这段墙，或改成正确的大小写/拼写");
            }

            if (opening.getOpeningType() != null
                    && (opening.getOpeningType() < 1 || opening.getOpeningType() > 3)) {
                addError(ctx, "OPENING_TYPE_INVALID", path + ".openingType",
                        "openingType=" + opening.getOpeningType() + "，只能是 1 门 / 2 窗 / 3 洞",
                        "1 门 / 2 窗 / 3 洞");
            }
            BigDecimal ratio = opening.getOffsetRatio();
            if (ratio == null) {
                addWarn(ctx, "OPENING_OFFSET_DEFAULT", path + ".offsetRatio",
                        "未给 offsetRatio，按 0.5（居中）处理", "0~1，沿墙段的比例位置");
                ratio = new BigDecimal("0.5");
            } else if (ratio.compareTo(ZERO) < 0 || ratio.compareTo(ONE) > 0) {
                addError(ctx, "OPENING_OFFSET_RANGE", path + ".offsetRatio",
                        "offsetRatio=" + ratio.toPlainString() + " 超出 0~1", "0 = 墙起点，1 = 墙终点");
            }
            Integer widthPx = opening.getWidthPx();
            if (widthPx == null) {
                addWarn(ctx, "OPENING_WIDTH_DEFAULT", path + ".widthPx",
                        "未给 widthPx，按 40px 处理", "开口宽度，原图像素");
                widthPx = 40;
            } else if (widthPx <= 0) {
                addError(ctx, "OPENING_WIDTH_INVALID", path + ".widthPx",
                        "widthPx 必须 > 0", "原图像素宽度");
            } else if (widthPx > 32767) {
                addError(ctx, "OPENING_WIDTH_TOO_LARGE", path + ".widthPx",
                        "widthPx=" + widthPx + " 超过 smallint 上限 32767", "确认单位是原图像素");
            }
            if (opening.getHeightM() != null
                    && (opening.getHeightM().compareTo(new BigDecimal("0.5")) < 0
                    || opening.getHeightM().compareTo(new BigDecimal("6")) > 0)) {
                addWarn(ctx, "OPENING_HEIGHT_RANGE", path + ".heightM",
                        "开口高度 " + opening.getHeightM().toPlainString() + " 米超出常见范围 0.5~6.0",
                        "门窗真实高度");
            }

            // 重叠检测：区间 = [ratio ± width/2/wallLen]
            if (wallLen > 0 && ratio != null && widthPx != null && widthPx > 0) {
                double half = widthPx / 2.0 / wallLen;
                double start = ratio.doubleValue() - half;
                double end = ratio.doubleValue() + half;
                intervals.add(new double[]{start, end});
                intervalIndexes.add(oi);
            }
        }

        // 按起点排序后两两比较相邻区间；重叠即 ERROR（同一面墙上的门会互相穿插，画不出来）
        Integer[] order = new Integer[intervals.size()];
        for (int k = 0; k < order.length; k++) {
            order[k] = k;
        }
        java.util.Arrays.sort(order, Comparator.comparingDouble(k -> intervals.get(k)[0]));
        for (int k = 1; k < order.length; k++) {
            double[] prev = intervals.get(order[k - 1]);
            double[] cur = intervals.get(order[k]);
            if (cur[0] < prev[1] - 1e-9) {
                addError(ctx, "OPENING_OVERLAP", base + "[" + intervalIndexes.get(order[k]) + "].offsetRatio",
                        "开口与同墙上的另一个开口重叠（区间 " + fmt(cur[0]) + "~" + fmt(cur[1])
                                + " 与 " + fmt(prev[0]) + "~" + fmt(prev[1]) + "）",
                        "按 offsetRatio 拉开距离，或减小 widthPx");
            }
        }
    }

    private void validateItemDevices(Ctx ctx, Map<Long, DeviceDO> devices) {
        PlanAgentDocReqVO doc = ctx.doc;
        if (doc.getWalls() != null) {
            for (int wi = 0; wi < doc.getWalls().size(); wi++) {
                PlanAgentDocReqVO.WallNode wall = doc.getWalls().get(wi);
                if (wall == null || wall.getOpenings() == null) {
                    continue;
                }
                for (int oi = 0; oi < wall.getOpenings().size(); oi++) {
                    PlanAgentDocReqVO.OpeningNode opening = wall.getOpenings().get(oi);
                    if (opening == null || opening.getDeviceId() == null) {
                        continue;
                    }
                    if (devices != null && !devices.containsKey(opening.getDeviceId())) {
                        addError(ctx, "OPENING_DEVICE_NOT_EXISTS",
                                "walls[" + wi + "].openings[" + oi + "].deviceId",
                                "门磁/窗磁设备 " + opening.getDeviceId() + " 不存在或已删除",
                                "换成 iot_device 里真实的设备 id，或不绑设备");
                    }
                }
            }
        }
    }

    // ---------------- 点位 ----------------

    /**
     * 校验点位，返回「明细金额合计」（用于和 plan.totalAmount 对账）
     */
    private BigDecimal validateItems(Ctx ctx, Map<Long, ProductDO> products) {
        PlanAgentDocReqVO doc = ctx.doc;
        BigDecimal total = ZERO;
        if (doc.getItems() == null) {
            return total;
        }
        BigDecimal discount = doc.getPlan() == null || doc.getPlan().getDiscount() == null
                ? ONE : doc.getPlan().getDiscount();
        Set<String> itemKeys = new HashSet<>();

        for (int i = 0; i < doc.getItems().size(); i++) {
            String path = "items[" + i + "]";
            PlanAgentDocReqVO.ItemNode item = doc.getItems().get(i);
            if (item == null) {
                addError(ctx, "ITEM_NULL", path, "点位节点为空", "删除这个元素");
                continue;
            }
            if (StringUtils.hasText(item.getKey()) && !itemKeys.add(item.getKey())) {
                addError(ctx, "ITEM_KEY_DUPLICATE", path + ".key",
                        "点位 key「" + item.getKey() + "」重复", "key 要么不传，要么文档内唯一");
            }
            if (StringUtils.hasText(item.getKey()) && item.getKey().length() > 64) {
                addError(ctx, "ITEM_KEY_TOO_LONG", path + ".key", "点位 key 超过 64 字", "用短标识");
            }

            // 房间引用
            PlanAgentDocReqVO.RoomNode room = null;
            if (!StringUtils.hasText(item.getRoomKey())) {
                addWarn(ctx, "ITEM_ROOM_KEY_MISSING", path + ".roomKey",
                        "点位未关联房间，将不会出现在画布上（仅作为未放置明细）",
                        "给一个已定义的 rooms[].key");
            } else {
                room = ctx.roomByKey.get(item.getRoomKey());
                if (room == null) {
                    addError(ctx, "ITEM_ROOM_NOT_FOUND", path + ".roomKey",
                            "房间 key「" + item.getRoomKey() + "」在文档里不存在", "先定义这个房间");
                }
            }

            // 产品
            if (item.getProductId() == null) {
                addError(ctx, "ITEM_PRODUCT_REQUIRED", path + ".productId",
                        "缺少 productId", "必须是 prd_product 里真实存在的产品");
            } else if (products != null && !products.containsKey(item.getProductId())) {
                addError(ctx, "ITEM_PRODUCT_NOT_FOUND", path + ".productId",
                        "产品 " + item.getProductId() + " 不存在、已删除或对当前租户不可见",
                        "换成本租户私有产品或公开产品（scope=2）的 id");
            }

            if (item.getQuantity() == null || item.getQuantity() < 1) {
                addError(ctx, "ITEM_QUANTITY_INVALID", path + ".quantity",
                        "数量必须 ≥1", "缺省按 1 处理时可显式传 1");
            }
            if (item.getPointType() != null && (item.getPointType() < 1 || item.getPointType() > 8)) {
                addError(ctx, "ITEM_POINT_TYPE_INVALID", path + ".pointType",
                        "pointType=" + item.getPointType() + "，只能是 1~8",
                        "1 灯 / 2 开关 / 3 插座 / 4 传感器 / 5 窗帘 / 6 空调 / 7 面板 / 8 其他");
            }
            if (item.getRotation() != null && (item.getRotation() < 0 || item.getRotation() > 359)) {
                addWarn(ctx, "ITEM_ROTATION_RANGE", path + ".rotation",
                        "旋转角 " + item.getRotation() + " 超出 0~359", "按 359 取模");
            }
            if (item.getIconKey() != null && item.getIconKey().length() > 64) {
                addError(ctx, "ITEM_ICON_KEY_TOO_LONG", path + ".iconKey",
                        "iconKey 超过 64 字（plan_item.icon_key 列宽）", "用 short key，如 light-ceiling");
            }
            if (item.getRemark() != null && item.getRemark().length() > 255) {
                addError(ctx, "ITEM_REMARK_TOO_LONG", path + ".remark",
                        "备注超过 255 字（plan_item.remark 列宽）", "精简备注");
            }
            if (item.getFinalPrice() != null && item.getFinalPrice().compareTo(ZERO) < 0) {
                addError(ctx, "ITEM_PRICE_NEGATIVE", path + ".finalPrice",
                        "折后单价不能为负", "赠送请用 isGift=true，不要用负价");
            }

            // 坐标：要么都不给（未放置），要么都给
            boolean hasX = item.getPosX() != null;
            boolean hasY = item.getPosY() != null;
            if (hasX != hasY) {
                addError(ctx, "ITEM_POSITION_PARTIAL", path + ".posX",
                        "posX / posY 必须同时给或同时不给", "只给一个无法定位");
            } else if (hasX) {
                if (item.getPosX().compareTo(ZERO) < 0 || item.getPosY().compareTo(ZERO) < 0) {
                    addError(ctx, "ITEM_POSITION_NEGATIVE", path + ".posX",
                            "点位坐标为负（" + plain(item.getPosX()) + ", " + plain(item.getPosY()) + "）",
                            "原点在底图左上角");
                } else if (item.getPosX().compareTo(new BigDecimal("100000")) > 0
                        || item.getPosY().compareTo(new BigDecimal("100000")) > 0) {
                    addError(ctx, "ITEM_POSITION_TOO_LARGE", path + ".posX",
                            "点位坐标异常大（" + plain(item.getPosX()) + ", " + plain(item.getPosY()) + "）",
                            "单位是原图像素，不是毫米或百分比");
                }
                if (room != null && !pointInRoom(room, item.getPosX(), item.getPosY())) {
                    addWarn(ctx, "ITEM_POSITION_OUTSIDE_ROOM", path + ".posX",
                            "点位落在房间「" + room.getName() + "」的轮廓之外",
                            "点位贴墙时可能略超边界；确认不是抄错坐标");
                }
            }

            // 金额
            BigDecimal finalPrice = item.getFinalPrice();
            if (finalPrice == null) {
                ProductDO product = item.getProductId() == null ? null : products == null
                        ? null : products.get(item.getProductId());
                if (product != null && product.getMarketPrice() != null) {
                    finalPrice = product.getMarketPrice().multiply(discount).setScale(2, RoundingMode.HALF_UP);
                    addWarn(ctx, "ITEM_PRICE_DERIVED", path + ".finalPrice",
                            "未给 finalPrice，按产品市场价 × 折扣推算为 " + finalPrice.toPlainString(),
                            "Agent 交付报价时建议显式给 finalPrice");
                } else {
                    addWarn(ctx, "ITEM_PRICE_MISSING", path + ".finalPrice",
                            "未给 finalPrice 且产品无市场价，金额按 0 处理", "显式给 finalPrice");
                    finalPrice = ZERO;
                }
            }
            int quantity = item.getQuantity() == null ? 1 : item.getQuantity();
            boolean gift = Boolean.TRUE.equals(item.getIsGift());
            if (!gift) {
                total = total.add(finalPrice.multiply(BigDecimal.valueOf(quantity)));
            }
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private void validateTotals(Ctx ctx, BigDecimal itemsTotal) {
        PlanAgentDocReqVO.PlanNode plan = ctx.doc.getPlan();
        if (plan == null || plan.getTotalAmount() == null) {
            return;
        }
        BigDecimal diff = itemsTotal.subtract(plan.getTotalAmount()).abs();
        if (diff.compareTo(new BigDecimal("0.01")) > 0) {
            addWarn(ctx, "PLAN_TOTAL_MISMATCH", "plan.totalAmount",
                    "文档给的折前总额 " + plan.getTotalAmount().toPlainString()
                            + " 与 Σ(finalPrice×quantity)=" + itemsTotal.toPlainString()
                            + " 相差 " + diff.toPlainString(),
                    "totalAmount 是折前总额；差额 >0.01 时前端报价页会与明细对不上");
        }
    }

    // ==================================================================
    // 三、plan.design.apply —— 一次交付整套设计
    // ==================================================================

    /**
     * 一次写入整套设计
     *
     * <p>顺序不可调换：房间 → 拿到 id → 墙（带 floorplanId）→ 拿到 id → 开口（带 wallId）→ 点位（带 roomId）。
     * 反过来写，开口与点位就会挂到不存在的父行上（PG 没有外键约束，落了也能存，
     * 但设计器读出来就是「孤儿」，而且不报错）。
     *
     * <p>任何一条 ERROR 都不写入：先跑 validate，失败直接抛业务异常。
     */
    @Transactional(rollbackFor = Exception.class)
    public PlanAgentApplyRespVO apply(PlanAgentDocReqVO doc) {
        String mode = normalizeMode(doc == null ? null : doc.getMode());

        // 幂等：同一 clientKey + 同一内容指纹，5 分钟内直接返回上次结果（Redis 挂了不阻断）
        String fingerprint = fingerprint(doc);
        PlanAgentApplyRespVO cached = idemGet(doc == null ? null : doc.getClientKey(), fingerprint);
        if (cached != null) {
            log.info("[plan-agent] 命中幂等缓存 clientKey={} planId={}", doc.getClientKey(), cached.getPlanId());
            return cached;
        }

        PlanAgentValidateRespVO validated = validate(doc);
        if (!Boolean.TRUE.equals(validated.getOk())) {
            PlanAgentIssueVO first = validated.getIssues().stream()
                    .filter(i -> PlanAgentIssueVO.SEVERITY_ERROR.equals(i.getSeverity()))
                    .findFirst().orElse(null);
            String detail = first == null ? "未知错误"
                    : first.getPath() + " " + first.getMessage();
            throw exception(PLAN_AGENT_DOC_INVALID, detail);
        }

        PlanAgentDocReqVO.PlanNode planNode = doc.getPlan();
        PlanAgentDocReqVO.FloorplanNode fpNode = doc.getFloorplan();

        // 1. 定位/创建方案
        PlanDO existing = null;
        if (!MODE_CREATE.equals(mode)) {
            existing = findByPlanNo(planNode.getPlanNo().trim());
            if (existing == null) {
                throw exception(PLAN_AGENT_PLAN_NOT_EXISTS, planNode.getPlanNo());
            }
            assertSameDept(existing.getDeptId());
        }

        BigDecimal discount = planNode.getDiscount() == null ? ONE : planNode.getDiscount();
        BigDecimal totalAmount = planNode.getTotalAmount() != null
                ? planNode.getTotalAmount()
                : sumItemAmount(doc);
        BigDecimal finalAmount = totalAmount.multiply(discount).setScale(2, RoundingMode.HALF_UP);

        Long planId;
        if (MODE_CREATE.equals(mode)) {
            PlanDO planRow = new PlanDO();
            planRow.setName(trimTo(planNode.getName(), 64));
            planRow.setPlanNo(StringUtils.hasText(planNode.getPlanNo())
                    ? planNode.getPlanNo().trim() : nextPlanNo());
            planRow.setProjectName(planNode.getProjectName());
            planRow.setCustomerId(planNode.getCustomerId());
            planRow.setDescription(planNode.getDescription());
            planRow.setDiscount(discount);
            planRow.setTotalAmount(totalAmount);
            planRow.setFinalAmount(finalAmount);
            planRow.setStatus(1);
            planRow.setIsTemplate(false);
            planRow.setDeptId(resolveDeptId());
            planMapper.insert(planRow);
            planId = planRow.getId();
        } else {
            planId = existing.getId();
            PlanDO patch = new PlanDO();
            patch.setId(planId);
            patch.setName(trimTo(planNode.getName(), 64));
            patch.setProjectName(planNode.getProjectName());
            patch.setCustomerId(planNode.getCustomerId());
            patch.setDescription(planNode.getDescription());
            patch.setDiscount(discount);
            patch.setTotalAmount(totalAmount);
            patch.setFinalAmount(finalAmount);
            planMapper.updateById(patch);
            if (planMapper.selectById(planId) == null) {
                throw exception(PLAN_NOT_EXISTS);
            }
            if (MODE_REPLACE.equals(mode)) {
                deleteChildren(planId);
            }
        }

        // 2. 户型图（replace 时旧的已删；merge 时复用主图）
        PlanFloorplanDO floorplan = MODE_MERGE.equals(mode)
                ? upsertPrimaryFloorplan(planId, fpNode) : insertFloorplan(planId, fpNode);

        // 3. 房间
        Map<String, Long> roomKeyToId = new LinkedHashMap<>();
        Map<Long, PlanRoomDO> existingRooms = MODE_MERGE.equals(mode) ? roomMapById(planId) : Map.of();
        int createdRooms = saveRooms(planId, floorplan.getId(), doc.getRooms(), existingRooms, roomKeyToId, mode);

        // 4. 墙
        Map<String, Long> wallKeyToId = new LinkedHashMap<>();
        Map<Long, PlanWallDO> existingWalls = MODE_MERGE.equals(mode) ? wallMapById(planId) : Map.of();
        int createdWalls = saveWalls(planId, floorplan.getId(), doc.getWalls(), existingWalls, wallKeyToId, mode);

        // 5. 开口（依赖 wallId）
        int createdOpenings = saveOpenings(planId, doc.getWalls(), wallKeyToId, mode);

        // 6. 点位（依赖 roomId）
        Map<Long, PlanItemDO> existingItems = MODE_MERGE.equals(mode) ? itemMapById(planId) : Map.of();
        int createdItems = saveItems(planId, doc.getItems(), roomKeyToId, existingItems, discount, mode);

        // 7. 自检（同一事务内能读到未提交的行）
        PlanAgentApplyRespVO resp = new PlanAgentApplyRespVO();
        resp.setPlanId(planId);
        resp.setFloorplanId(floorplan.getId());
        resp.getCreated().setRooms(createdRooms);
        resp.getCreated().setWalls(createdWalls);
        resp.getCreated().setOpenings(createdOpenings);
        resp.getCreated().setItems(createdItems);
        resp.getIdMap().put("roomKeys", roomKeyToId);
        resp.getIdMap().put("wallKeys", wallKeyToId);
        resp.setVerify(buildVerify(planId, null, null, null, null));

        idemPut(doc.getClientKey(), fingerprint, resp);
        log.info("[plan-agent] apply 完成 mode={} planId={} rooms={} walls={} openings={} items={}",
                mode, planId, createdRooms, createdWalls, createdOpenings, createdItems);
        return resp;
    }

    private PlanDO findByPlanNo(String planNo) {
        if (!StringUtils.hasText(planNo)) {
            return null;
        }
        // selectOne 在 PG + 游标上有已知问题（见 ProductMapper 注释），统一 selectList + LIMIT 1
        List<PlanDO> list = planMapper.selectList(new LambdaQueryWrapperX<PlanDO>()
                .eq(PlanDO::getPlanNo, planNo)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    private boolean existsPlanNo(String planNo) {
        return findByPlanNo(planNo) != null;
    }

    /** replace：把方案下所有从属行清掉。每一句都带 planId，禁止无 where 删除 */
    private void deleteChildren(Long planId) {
        planOpeningMapper.delete(new LambdaQueryWrapperX<PlanOpeningDO>()
                .eq(PlanOpeningDO::getPlanId, planId));
        planWallMapper.delete(new LambdaQueryWrapperX<PlanWallDO>()
                .eq(PlanWallDO::getPlanId, planId));
        planItemMapper.deleteByPlanId(planId);
        planRoomMapper.deleteByPlanId(planId);
        planFloorplanMapper.deleteByPlanId(planId);
    }

    private PlanFloorplanDO insertFloorplan(Long planId, PlanAgentDocReqVO.FloorplanNode fp) {
        PlanFloorplanDO row = new PlanFloorplanDO();
        row.setPlanId(planId);
        row.setName(StringUtils.hasText(fp.getName()) ? trimTo(fp.getName(), 64) : "一层平面图");
        row.setImageUrl(fp.getImageUrl());
        row.setImageWidth(fp.getImageWidth());
        row.setImageHeight(fp.getImageHeight());
        // scaleRatio 与 pixelsPerMeter 是同一个量纲（px/m）；缺一个就按另一个补
        BigDecimal scale = fp.getScaleRatio() != null ? fp.getScaleRatio() : fp.getPixelsPerMeter();
        row.setScaleRatio(scale);
        row.setPixelsPerMeter(fp.getPixelsPerMeter() != null ? fp.getPixelsPerMeter() : scale);
        row.setCeilingHeight(fp.getCeilingHeight());
        row.setFloorIndex(fp.getFloorIndex() == null ? 1 : fp.getFloorIndex());
        row.setSort(fp.getSort() == null ? 0 : fp.getSort());
        if (fp.getFurniture() != null && !fp.getFurniture().isEmpty()) {
            row.setFurnitureJson(JsonUtils.toJsonString(fp.getFurniture()));
        }
        planFloorplanMapper.insert(row);
        return row;
    }

    /**
     * merge：复用方案的主户型图（楼层号最小的那张）
     *
     * <p>文档只有一个 floorplan 节点、没有 key，所以 merge 时只能对齐「主图」。
     * 多楼层方案请分别 apply 或走设计器 —— 这一点在 inspect 的 warnings 里会提示。
     */
    private PlanFloorplanDO upsertPrimaryFloorplan(Long planId, PlanAgentDocReqVO.FloorplanNode fp) {
        List<PlanFloorplanDO> list = planFloorplanMapper.selectListByPlanId(planId);
        if (list.isEmpty()) {
            return insertFloorplan(planId, fp);
        }
        PlanFloorplanDO existing = list.get(0);
        PlanFloorplanDO patch = new PlanFloorplanDO();
        patch.setId(existing.getId());
        patch.setName(StringUtils.hasText(fp.getName()) ? trimTo(fp.getName(), 64) : existing.getName());
        patch.setImageUrl(fp.getImageUrl());
        patch.setImageWidth(fp.getImageWidth());
        patch.setImageHeight(fp.getImageHeight());
        BigDecimal scale = fp.getScaleRatio() != null ? fp.getScaleRatio() : fp.getPixelsPerMeter();
        patch.setScaleRatio(scale);
        patch.setPixelsPerMeter(fp.getPixelsPerMeter() != null ? fp.getPixelsPerMeter() : scale);
        patch.setCeilingHeight(fp.getCeilingHeight());
        if (fp.getFloorIndex() != null) {
            patch.setFloorIndex(fp.getFloorIndex());
        }
        if (fp.getFurniture() != null && !fp.getFurniture().isEmpty()) {
            patch.setFurnitureJson(JsonUtils.toJsonString(fp.getFurniture()));
        }
        planFloorplanMapper.updateById(patch);
        existing.setImageUrl(fp.getImageUrl());
        existing.setImageWidth(fp.getImageWidth());
        existing.setImageHeight(fp.getImageHeight());
        return existing;
    }

    private int saveRooms(Long planId, Long floorplanId, List<PlanAgentDocReqVO.RoomNode> rooms,
                          Map<Long, PlanRoomDO> existing, Map<String, Long> idMap, String mode) {
        if (rooms == null) {
            return 0;
        }
        int created = 0;
        int sort = 1;
        for (PlanAgentDocReqVO.RoomNode node : rooms) {
            Long existingId = MODE_MERGE.equals(mode) ? matchKey(node.getKey(), KEY_ROOM_PREFIX, existing) : null;
            String polygonJson = polygonJson(node);
            if (existingId != null) {
                // merge 更新：只在原来没挂图时补挂，避免把别的楼层的房间悄悄搬到主图上
                PlanRoomDO old = existing.get(existingId);
                Long targetFloorplanId = old != null && old.getFloorplanId() != null
                        ? old.getFloorplanId() : floorplanId;
                /*
                 * 与 PlanDesignerServiceImpl#saveRoomShape 同一套写法：走实体 updateById（带 typeHandler），
                 * 不写 null、也不在 UpdateWrapper 里 set polygon ——
                 * UpdateWrapper.set 不走 JsonbTypeHandler，String 绑到 jsonb 列会报
                 * 「column polygon is of type jsonb but expression is of type character varying」。
                 * 切换形状时另一组字段会残留旧值：残留值不参与渲染（前端只按 shapeType 取对应那组）。
                 */
                PlanRoomDO patch = new PlanRoomDO();
                patch.setId(existingId);
                patch.setName(trimTo(node.getName(), 64));
                patch.setSort(node.getSort() == null ? sort++ : node.getSort());
                patch.setFloorplanId(targetFloorplanId);
                patch.setShapeType(node.getShapeType());
                if (Integer.valueOf(1).equals(node.getShapeType())) {
                    patch.setRectX(node.getRectX());
                    patch.setRectY(node.getRectY());
                    patch.setRectW(node.getRectW());
                    patch.setRectH(node.getRectH());
                } else {
                    patch.setPolygon(polygonJson);
                }
                patch.setAreaSqm(node.getAreaSqm());
                planRoomMapper.updateById(patch);
                idMap.put(node.getKey(), existingId);
            } else {
                PlanRoomDO row = new PlanRoomDO();
                row.setPlanId(planId);
                row.setFloorplanId(floorplanId);
                row.setName(trimTo(node.getName(), 64));
                row.setSort(node.getSort() == null ? sort++ : node.getSort());
                row.setShapeType(node.getShapeType());
                row.setRectX(node.getRectX());
                row.setRectY(node.getRectY());
                row.setRectW(node.getRectW());
                row.setRectH(node.getRectH());
                row.setPolygon(polygonJson);
                row.setAreaSqm(node.getAreaSqm());
                planRoomMapper.insert(row);
                idMap.put(node.getKey(), row.getId());
                created++;
            }
        }
        return created;
    }

    private int saveWalls(Long planId, Long floorplanId, List<PlanAgentDocReqVO.WallNode> walls,
                          Map<Long, PlanWallDO> existing, Map<String, Long> idMap, String mode) {
        if (walls == null) {
            return 0;
        }
        int created = 0;
        int sort = 1;
        for (PlanAgentDocReqVO.WallNode node : walls) {
            Long existingId = MODE_MERGE.equals(mode) ? matchKey(node.getKey(), KEY_WALL_PREFIX, existing) : null;
            if (existingId != null) {
                PlanWallDO old = existing.get(existingId);
                Long targetFloorplanId = old != null && old.getFloorplanId() != null
                        ? old.getFloorplanId() : floorplanId;
                PlanWallDO patch = new PlanWallDO();
                patch.setId(existingId);
                patch.setPlanId(planId);
                patch.setFloorplanId(targetFloorplanId);
                patch.setX1(node.getX1());
                patch.setY1(node.getY1());
                patch.setX2(node.getX2());
                patch.setY2(node.getY2());
                patch.setWallType(node.getWallType());
                patch.setMaterial(node.getMaterial());
                patch.setThicknessPx(node.getThicknessPx());
                patch.setRealThicknessM(node.getRealThicknessM());
                patch.setColor(node.getColor());
                patch.setOpacity(node.getOpacity());
                patch.setHeightM(node.getHeightM());
                patch.setSort(node.getSort() == null ? sort++ : node.getSort());
                planWallMapper.updateById(patch);
                // 墙被改了：它的开口整体重建（否则旧开口会留在错的位置上）
                planOpeningMapper.delete(new LambdaQueryWrapperX<PlanOpeningDO>()
                        .eq(PlanOpeningDO::getWallId, existingId));
                idMap.put(node.getKey(), existingId);
            } else {
                PlanWallDO row = new PlanWallDO();
                row.setPlanId(planId);
                row.setFloorplanId(floorplanId);
                row.setX1(node.getX1());
                row.setY1(node.getY1());
                row.setX2(node.getX2());
                row.setY2(node.getY2());
                row.setWallType(node.getWallType());
                row.setMaterial(node.getMaterial());
                row.setThicknessPx(node.getThicknessPx());
                row.setRealThicknessM(node.getRealThicknessM());
                row.setColor(node.getColor());
                row.setOpacity(node.getOpacity());
                row.setHeightM(node.getHeightM());
                row.setSort(node.getSort() == null ? sort++ : node.getSort());
                planWallMapper.insert(row);
                idMap.put(node.getKey(), row.getId());
                created++;
            }
        }
        return created;
    }

    private int saveOpenings(Long planId, List<PlanAgentDocReqVO.WallNode> walls,
                             Map<String, Long> wallKeyToId, String mode) {
        if (walls == null) {
            return 0;
        }
        int created = 0;
        for (PlanAgentDocReqVO.WallNode wall : walls) {
            if (wall.getOpenings() == null || wall.getOpenings().isEmpty()) {
                continue;
            }
            Long wallId = wallKeyToId.get(wall.getKey());
            if (wallId == null) {
                // validate 已经拦过 OPENING_WALL_NOT_FOUND，这里只是兜底
                continue;
            }
            int sort = 1;
            for (PlanAgentDocReqVO.OpeningNode node : wall.getOpenings()) {
                PlanOpeningDO row = new PlanOpeningDO();
                row.setPlanId(planId);
                row.setWallId(wallId);
                row.setOpeningType(node.getOpeningType());
                row.setOffsetRatio(node.getOffsetRatio());
                row.setWidthPx(node.getWidthPx());
                row.setMaterial(node.getMaterial());
                row.setDeviceId(node.getDeviceId());
                row.setManualState(node.getManualState());
                row.setHeightM(node.getHeightM());
                row.setSort(node.getSort() == null ? sort++ : node.getSort());
                planOpeningMapper.insert(row);
                created++;
            }
        }
        return created;
    }

    private int saveItems(Long planId, List<PlanAgentDocReqVO.ItemNode> items,
                          Map<String, Long> roomKeyToId, Map<Long, PlanItemDO> existing,
                          BigDecimal discount, String mode) {
        if (items == null) {
            return 0;
        }
        // 一次批量取产品档案，用于补 originPrice / 缺价推算（不做 N+1）
        Set<Long> productIds = new LinkedHashSet<>();
        for (PlanAgentDocReqVO.ItemNode item : items) {
            if (item.getProductId() != null) {
                productIds.add(item.getProductId());
            }
        }
        Map<Long, ProductDO> products = new HashMap<>();
        if (!productIds.isEmpty()) {
            Long tenantId = TenantContextHolder.getTenantId();
            if (tenantId != null) {
                for (ProductDO product : productMapper.selectVisibleByIds(productIds, tenantId)) {
                    products.put(product.getId(), product);
                }
            }
        }

        int created = 0;
        int sort = 1;
        for (PlanAgentDocReqVO.ItemNode node : items) {
            Long roomId = node.getRoomKey() == null ? null : roomKeyToId.get(node.getRoomKey());
            ProductDO product = products.get(node.getProductId());
            BigDecimal finalPrice = node.getFinalPrice();
            if (finalPrice == null) {
                finalPrice = product != null && product.getMarketPrice() != null
                        ? product.getMarketPrice().multiply(discount).setScale(2, RoundingMode.HALF_UP)
                        : ZERO;
            }
            boolean gift = Boolean.TRUE.equals(node.getIsGift());
            int quantity = node.getQuantity() == null ? 1 : node.getQuantity();
            BigDecimal amount = gift ? ZERO.setScale(2)
                    : finalPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
            BigDecimal originPrice = product != null && product.getMarketPrice() != null
                    ? product.getMarketPrice() : finalPrice;
            String localState = node.getLocalState() == null || node.getLocalState().isEmpty()
                    ? null : JsonUtils.toJsonString(node.getLocalState());

            Long existingId = MODE_MERGE.equals(mode) ? matchKey(node.getKey(), KEY_ITEM_PREFIX, existing) : null;
            if (existingId != null) {
                PlanItemDO patch = new PlanItemDO();
                patch.setId(existingId);
                patch.setPlanId(planId);
                patch.setRoomId(roomId);
                patch.setProductId(node.getProductId());
                patch.setQuantity(quantity);
                patch.setOriginPrice(originPrice);
                patch.setFinalPrice(finalPrice);
                patch.setAmount(amount);
                patch.setIsGift(gift);
                patch.setRemark(node.getRemark());
                patch.setSort(node.getSort() == null ? sort++ : node.getSort());
                patch.setPosX(node.getPosX());
                patch.setPosY(node.getPosY());
                patch.setPointType(node.getPointType());
                patch.setRotation(node.getRotation());
                patch.setIconKey(node.getIconKey());
                patch.setPointSize(node.getPointSize());
                patch.setDeviceId(node.getDeviceId());
                patch.setLocalState(localState);
                planItemMapper.updateById(patch);
            } else {
                PlanItemDO row = new PlanItemDO();
                row.setPlanId(planId);
                row.setRoomId(roomId);
                row.setProductId(node.getProductId());
                row.setQuantity(quantity);
                row.setOriginPrice(originPrice);
                row.setFinalPrice(finalPrice);
                row.setAmount(amount);
                row.setIsGift(gift);
                row.setRemark(node.getRemark());
                row.setSort(node.getSort() == null ? sort++ : node.getSort());
                row.setPosX(node.getPosX());
                row.setPosY(node.getPosY());
                row.setPointType(node.getPointType());
                row.setRotation(node.getRotation());
                row.setIconKey(node.getIconKey());
                row.setPointSize(node.getPointSize());
                row.setDeviceId(node.getDeviceId());
                row.setLocalState(localState);
                planItemMapper.insert(row);
                created++;
            }
        }
        return created;
    }

    private static String polygonJson(PlanAgentDocReqVO.RoomNode node) {
        if (node.getShapeType() == null || node.getShapeType() != 2) {
            return "[]";
        }
        if (node.getPolygon() == null || node.getPolygon().isEmpty()) {
            return "[]";
        }
        return JsonUtils.toJsonString(node.getPolygon());
    }

    /** merge：从 key（如 room-123）解析出既有行 id，并确认这行确实属于本方案 */
    private <T> Long matchKey(String key, String prefix, Map<Long, T> existing) {
        if (!StringUtils.hasText(key) || !key.startsWith(prefix)) {
            return null;
        }
        String suffix = key.substring(prefix.length());
        if (suffix.isEmpty() || suffix.length() > 18) {
            return null;
        }
        for (int i = 0; i < suffix.length(); i++) {
            if (!Character.isDigit(suffix.charAt(i))) {
                return null;
            }
        }
        long id;
        try {
            id = Long.parseLong(suffix);
        } catch (NumberFormatException e) {
            return null;
        }
        return existing.containsKey(id) ? id : null;
    }

    private Map<Long, PlanRoomDO> roomMapById(Long planId) {
        Map<Long, PlanRoomDO> map = new HashMap<>();
        for (PlanRoomDO row : planRoomMapper.selectListByPlanId(planId)) {
            map.put(row.getId(), row);
        }
        return map;
    }

    private Map<Long, PlanWallDO> wallMapById(Long planId) {
        Map<Long, PlanWallDO> map = new HashMap<>();
        for (PlanWallDO row : planWallMapper.selectListByPlanId(planId)) {
            map.put(row.getId(), row);
        }
        return map;
    }

    private Map<Long, PlanItemDO> itemMapById(Long planId) {
        Map<Long, PlanItemDO> map = new HashMap<>();
        for (PlanItemDO row : planItemMapper.selectListByPlanId(planId)) {
            map.put(row.getId(), row);
        }
        return map;
    }

    private BigDecimal sumItemAmount(PlanAgentDocReqVO doc) {
        BigDecimal total = ZERO;
        BigDecimal discount = doc.getPlan() == null || doc.getPlan().getDiscount() == null
                ? ONE : doc.getPlan().getDiscount();
        Map<Long, ProductDO> products = new HashMap<>();
        if (doc.getItems() != null) {
            Set<Long> ids = new LinkedHashSet<>();
            for (PlanAgentDocReqVO.ItemNode item : doc.getItems()) {
                if (item.getProductId() != null) {
                    ids.add(item.getProductId());
                }
            }
            Long tenantId = TenantContextHolder.getTenantId();
            if (!ids.isEmpty() && tenantId != null) {
                for (ProductDO product : productMapper.selectVisibleByIds(ids, tenantId)) {
                    products.put(product.getId(), product);
                }
            }
        }
        if (doc.getItems() == null) {
            return ZERO;
        }
        for (PlanAgentDocReqVO.ItemNode item : doc.getItems()) {
            if (item == null || Boolean.TRUE.equals(item.getIsGift())) {
                continue;
            }
            BigDecimal price = item.getFinalPrice();
            if (price == null) {
                ProductDO product = products.get(item.getProductId());
                price = product != null && product.getMarketPrice() != null
                        ? product.getMarketPrice().multiply(discount).setScale(2, RoundingMode.HALF_UP) : ZERO;
            }
            int qty = item.getQuantity() == null ? 1 : item.getQuantity();
            total = total.add(price.multiply(BigDecimal.valueOf(qty)));
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    // ==================================================================
    // 四、plan.design.inspect —— 反向导出
    // ==================================================================

    /**
     * 把库里的方案读成与 apply 入参同构的文档（只读）
     *
     * <p>key 固定为 {@code room-{id}} / {@code wall-{id}} / {@code item-{id}}，
     * 这样 merge 模式能靠前缀 + 数字后缀识别「这是库里已有的哪一行」，
     * inspect → 改 → apply 的闭环才成立。
     */
    public PlanAgentInspectRespVO inspect(Long planId) {
        PlanDO plan = requirePlan(planId);
        PlanAgentInspectRespVO resp = new PlanAgentInspectRespVO();
        resp.setMode(MODE_REPLACE); // 推荐用法：改完整体替换回去
        resp.setPlanId(planId);

        PlanAgentDocReqVO.PlanNode planNode = new PlanAgentDocReqVO.PlanNode();
        planNode.setName(plan.getName());
        planNode.setPlanNo(plan.getPlanNo());
        planNode.setProjectName(plan.getProjectName());
        planNode.setCustomerId(plan.getCustomerId());
        planNode.setDescription(plan.getDescription());
        planNode.setDiscount(plan.getDiscount());
        planNode.setTotalAmount(plan.getTotalAmount());
        resp.setPlan(planNode);

        List<PlanFloorplanDO> floorplans = planFloorplanMapper.selectListByPlanId(planId);
        resp.setFloorplanCount(floorplans.size());
        List<PlanRoomDO> allRooms = planRoomMapper.selectListByPlanId(planId);
        List<PlanItemDO> allItems = planItemMapper.selectListByPlanId(planId);
        List<PlanWallDO> allWalls = planWallMapper.selectListByPlanId(planId);
        List<PlanOpeningDO> allOpenings = planOpeningMapper.selectListByPlanId(planId);

        // 选主图：房间最多的那张（并列时楼层号小的优先，selectListByPlanId 已按楼层排序）
        PlanFloorplanDO primary = null;
        int best = -1;
        for (PlanFloorplanDO fp : floorplans) {
            if (fp.getImageUrl() == null || fp.getImageUrl().isBlank()) {
                continue;
            }
            int count = 0;
            for (PlanRoomDO room : allRooms) {
                if (Objects.equals(room.getFloorplanId(), fp.getId())) {
                    count++;
                }
            }
            if (count > best) {
                best = count;
                primary = fp;
            }
        }
        if (primary == null && !floorplans.isEmpty()) {
            primary = floorplans.get(0);
        }
        if (primary == null) {
            resp.getWarnings().add("方案下没有户型图，导出文档缺少 floorplan；apply 时需要自己补一张");
            resp.setRooms(new ArrayList<>());
            resp.setWalls(new ArrayList<>());
            resp.setItems(new ArrayList<>());
            resp.getStats().put("floorplans", 0);
            return resp;
        }
        if (floorplans.size() > 1) {
            resp.getWarnings().add("方案有 " + floorplans.size() + " 张户型图，本接口只导出房间最多的那张（id="
                    + primary.getId() + "）。其余楼层不会被 apply(mode=replace) 保留，多楼层请分次交付或走设计器");
        }
        resp.setFloorplanId(primary.getId());

        PlanAgentDocReqVO.FloorplanNode fpNode = new PlanAgentDocReqVO.FloorplanNode();
        fpNode.setName(primary.getName());
        fpNode.setImageUrl(primary.getImageUrl());
        fpNode.setImageWidth(primary.getImageWidth());
        fpNode.setImageHeight(primary.getImageHeight());
        fpNode.setScaleRatio(primary.getScaleRatio());
        fpNode.setPixelsPerMeter(primary.getPixelsPerMeter());
        fpNode.setCeilingHeight(primary.getCeilingHeight());
        fpNode.setFloorIndex(primary.getFloorIndex());
        fpNode.setSort(primary.getSort());
        if (StringUtils.hasText(primary.getFurnitureJson())) {
            List<Map<String, Object>> furniture = JsonUtils.parseObjectQuietly(
                    primary.getFurnitureJson(), new TypeReference<List<Map<String, Object>>>() {
                    });
            if (furniture == null) {
                resp.getWarnings().add("furniture_json 解析失败，已忽略");
            } else {
                fpNode.setFurniture(furniture);
            }
        }
        resp.setFloorplan(fpNode);

        // 房间（只导出主图上的）。未挂图的房间也要导出，否则 replace 会把它们删掉
        Map<Long, String> roomKeyById = new LinkedHashMap<>();
        List<PlanAgentDocReqVO.RoomNode> rooms = new ArrayList<>();
        for (PlanRoomDO room : allRooms) {
            PlanAgentDocReqVO.RoomNode node = new PlanAgentDocReqVO.RoomNode();
            String key = KEY_ROOM_PREFIX + room.getId();
            node.setKey(key);
            node.setName(room.getName());
            node.setShapeType(room.getShapeType() == null ? 1 : room.getShapeType());
            node.setRectX(room.getRectX());
            node.setRectY(room.getRectY());
            node.setRectW(room.getRectW());
            node.setRectH(room.getRectH());
            node.setAreaSqm(room.getAreaSqm());
            node.setSort(room.getSort());
            if (StringUtils.hasText(room.getPolygon()) && !"[]".equals(room.getPolygon().trim())) {
                try {
                    node.setPolygon(JsonUtils.parseArray(room.getPolygon(), PlanAgentDocReqVO.PointNode.class));
                } catch (RuntimeException e) {
                    resp.getWarnings().add("房间 " + room.getId() + " 的 polygon 解析失败，已按矩形导出");
                }
            }
            rooms.add(node);
            roomKeyById.put(room.getId(), key);
        }
        resp.setRooms(rooms);

        // 墙（不分楼层：光照/热力图需要跨楼层判断，设计器也是全量返回）
        Map<Long, String> wallKeyById = new LinkedHashMap<>();
        Map<Long, List<PlanAgentDocReqVO.OpeningNode>> openingByWall = new LinkedHashMap<>();
        for (PlanOpeningDO opening : allOpenings) {
            PlanAgentDocReqVO.OpeningNode node = new PlanAgentDocReqVO.OpeningNode();
            node.setWallKey(wallKeyById.getOrDefault(opening.getWallId(), null));
            node.setOpeningType(opening.getOpeningType());
            node.setOffsetRatio(opening.getOffsetRatio());
            node.setWidthPx(opening.getWidthPx());
            node.setMaterial(opening.getMaterial());
            node.setDeviceId(opening.getDeviceId());
            node.setManualState(opening.getManualState());
            node.setHeightM(opening.getHeightM());
            node.setSort(opening.getSort());
            openingByWall.computeIfAbsent(opening.getWallId(), k -> new ArrayList<>()).add(node);
        }
        List<PlanAgentDocReqVO.WallNode> walls = new ArrayList<>();
        for (PlanWallDO wall : allWalls) {
            PlanAgentDocReqVO.WallNode node = new PlanAgentDocReqVO.WallNode();
            String key = KEY_WALL_PREFIX + wall.getId();
            node.setKey(key);
            node.setX1(wall.getX1());
            node.setY1(wall.getY1());
            node.setX2(wall.getX2());
            node.setY2(wall.getY2());
            node.setWallType(wall.getWallType());
            node.setMaterial(wall.getMaterial());
            node.setThicknessPx(wall.getThicknessPx());
            node.setRealThicknessM(wall.getRealThicknessM());
            node.setColor(wall.getColor());
            node.setOpacity(wall.getOpacity());
            node.setHeightM(wall.getHeightM());
            node.setSort(wall.getSort());
            walls.add(node);
            wallKeyById.put(wall.getId(), key);
        }
        // 第二遍补 wallKey（第一遍时后面的墙还没建 key）
        for (PlanAgentDocReqVO.WallNode node : walls) {
            Long wallId = parseId(node.getKey(), KEY_WALL_PREFIX);
            List<PlanAgentDocReqVO.OpeningNode> openings = wallId == null
                    ? null : openingByWall.get(wallId);
            if (openings != null) {
                for (PlanAgentDocReqVO.OpeningNode opening : openings) {
                    opening.setWallKey(node.getKey());
                }
                node.setOpenings(openings);
            }
        }
        resp.setWalls(walls);

        // 点位
        List<PlanAgentDocReqVO.ItemNode> items = new ArrayList<>();
        for (PlanItemDO item : allItems) {
            PlanAgentDocReqVO.ItemNode node = new PlanAgentDocReqVO.ItemNode();
            node.setKey(KEY_ITEM_PREFIX + item.getId());
            node.setRoomKey(item.getRoomId() == null ? null : roomKeyById.get(item.getRoomId()));
            node.setProductId(item.getProductId());
            node.setQuantity(item.getQuantity());
            node.setPosX(item.getPosX());
            node.setPosY(item.getPosY());
            node.setPointType(item.getPointType());
            node.setRotation(item.getRotation());
            node.setIconKey(item.getIconKey());
            node.setPointSize(item.getPointSize());
            node.setDeviceId(item.getDeviceId());
            node.setFinalPrice(item.getFinalPrice());
            node.setIsGift(item.getIsGift());
            node.setRemark(item.getRemark());
            node.setSort(item.getSort());
            if (StringUtils.hasText(item.getLocalState())) {
                try {
                    node.setLocalState(JsonUtils.parseMap(item.getLocalState()));
                } catch (RuntimeException e) {
                    resp.getWarnings().add("点位 " + item.getId() + " 的 local_state 解析失败，已忽略");
                }
            }
            items.add(node);
        }
        resp.setItems(items);

        Map<String, Object> stats = resp.getStats();
        stats.put("floorplans", floorplans.size());
        stats.put("rooms", rooms.size());
        stats.put("walls", walls.size());
        stats.put("openings", allOpenings.size());
        stats.put("items", items.size());
        return resp;
    }

    // ==================================================================
    // 五、plan.design.verify —— 端到端自检
    // ==================================================================

    public PlanAgentVerifyRespVO verify(Long planId, String token,
                                        Integer expectRooms, Integer expectWalls, Integer expectItems) {
        requirePlan(planId);
        return buildVerify(planId, token, expectRooms, expectWalls, expectItems);
    }

    /**
     * 自检：每一项都真查库/真调装配器，不拿「apply 返回 200」当成功
     *
     * <p>share.resolves 刻意**不走** {@code PlanShareService#getPublicData}：
     * 那条路会做 IP 限流并给 view_count +1，自检不该改数据，也不该消耗客户的访问额度。
     * 这里直接复用装配器（PlanShareDataBuilder），数据口径与真实分享页完全一致。
     */
    private PlanAgentVerifyRespVO buildVerify(Long planId, String token,
                                              Integer expectRooms, Integer expectWalls, Integer expectItems) {
        PlanAgentVerifyRespVO resp = new PlanAgentVerifyRespVO();
        List<PlanAgentVerifyRespVO.PlanAgentCheckVO> checks = resp.getChecks();
        Map<String, Object> stats = resp.getStats();
        boolean ok = true;

        // 1. plan.exists
        PlanDO plan = planMapper.selectById(planId);
        if (plan == null) {
            checks.add(check("plan.exists", PlanAgentVerifyRespVO.FAIL, "方案不存在或已删除", null, "存在"));
            resp.setOk(false);
            return resp;
        }
        checks.add(check("plan.exists", PlanAgentVerifyRespVO.PASS,
                "方案 " + plan.getPlanNo() + " 存在", plan.getPlanNo(), "存在"));

        List<PlanFloorplanDO> floorplans = planFloorplanMapper.selectListByPlanId(planId);
        List<PlanRoomDO> rooms = planRoomMapper.selectListByPlanId(planId);
        List<PlanWallDO> walls = planWallMapper.selectListByPlanId(planId);
        List<PlanOpeningDO> openings = planOpeningMapper.selectListByPlanId(planId);
        List<PlanItemDO> items = planItemMapper.selectListByPlanId(planId);

        // 2. floorplan.image
        PlanFloorplanDO primary = pickPrimaryFloorplan(floorplans);
        boolean imageOk = primary != null && StringUtils.hasText(primary.getImageUrl())
                && primary.getImageWidth() != null && primary.getImageWidth() > 0
                && primary.getImageHeight() != null && primary.getImageHeight() > 0;
        checks.add(check("floorplan.image", imageOk ? PlanAgentVerifyRespVO.PASS : PlanAgentVerifyRespVO.FAIL,
                imageOk ? "底图与像素尺寸齐全"
                        : "缺少可用底图（需要至少 1 张 imageUrl 非空且宽高 > 0 的户型图）",
                primary == null ? 0 : floorplans.size(),
                "≥1 张可用底图"));
        if (!imageOk) {
            ok = false;
        }

        // 3. 数量：给了期望就判 PASS/FAIL，没给只报实际值并 WARN（不阻断）
        ok &= addCountCheck(checks, "rooms.count", rooms.size(), expectRooms, "房间");
        ok &= addCountCheck(checks, "walls.count", walls.size(), expectWalls, "墙段");
        ok &= addCountCheck(checks, "items.count", items.size(), expectItems, "点位");

        // 4. rooms.inBounds
        if (primary == null || primary.getImageWidth() == null || primary.getImageHeight() == null) {
            checks.add(check("rooms.inBounds", PlanAgentVerifyRespVO.WARN,
                    "没有底图尺寸，跳过越界检查", null, "可检查"));
        } else {
            BigDecimal w = BigDecimal.valueOf(primary.getImageWidth());
            BigDecimal h = BigDecimal.valueOf(primary.getImageHeight());
            List<Object> outside = new ArrayList<>();
            for (PlanRoomDO room : rooms) {
                if (room.getShapeType() != null && room.getShapeType() == 2) {
                    continue; // 多边形在 apply 时已按顶点校验
                }
                if (room.getRectX() == null || room.getRectY() == null
                        || room.getRectW() == null || room.getRectH() == null) {
                    continue;
                }
                BigDecimal right = room.getRectX().add(room.getRectW());
                BigDecimal bottom = room.getRectY().add(room.getRectH());
                if (room.getRectX().compareTo(ZERO) < 0 || room.getRectY().compareTo(ZERO) < 0
                        || right.compareTo(w) > 0 || bottom.compareTo(h) > 0) {
                    outside.add(room.getId());
                }
            }
            boolean inBounds = outside.isEmpty();
            checks.add(check("rooms.inBounds", inBounds ? PlanAgentVerifyRespVO.PASS : PlanAgentVerifyRespVO.FAIL,
                    inBounds ? "所有矩形房间都在 " + w + "×" + h + " 内"
                            : "有 " + outside.size() + " 个房间超出底图：" + outside,
                    outside, "全部在底图内"));
            if (!inBounds) {
                ok = false;
            }
        }

        // 5. items.productValid（一次批量查询）
        Set<Long> productIds = new LinkedHashSet<>();
        for (PlanItemDO item : items) {
            if (item.getProductId() != null) {
                productIds.add(item.getProductId());
            }
        }
        List<Long> missingProducts = new ArrayList<>();
        Map<Long, ProductDO> products = new HashMap<>();
        if (!productIds.isEmpty()) {
            Long tenantId = TenantContextHolder.getTenantId();
            if (tenantId != null) {
                for (ProductDO product : productMapper.selectVisibleByIds(productIds, tenantId)) {
                    products.put(product.getId(), product);
                }
            }
            for (Long id : productIds) {
                if (!products.containsKey(id)) {
                    missingProducts.add(id);
                }
            }
        }
        checks.add(check("items.productValid",
                missingProducts.isEmpty() ? PlanAgentVerifyRespVO.PASS : PlanAgentVerifyRespVO.FAIL,
                missingProducts.isEmpty()
                        ? "全部 " + productIds.size() + " 个产品有效"
                        : "失效/不可见产品：" + missingProducts,
                missingProducts, "无失效产品"));
        if (!missingProducts.isEmpty()) {
            ok = false;
        }

        // 6. items.deviceValid（一次批量查询；plan_item + plan_opening 的设备合并）
        Set<Long> deviceIds = new LinkedHashSet<>();
        for (PlanItemDO item : items) {
            if (item.getDeviceId() != null) {
                deviceIds.add(item.getDeviceId());
            }
        }
        for (PlanOpeningDO opening : openings) {
            if (opening.getDeviceId() != null) {
                deviceIds.add(opening.getDeviceId());
            }
        }
        List<Long> missingDevices = new ArrayList<>();
        if (!deviceIds.isEmpty()) {
            Set<Long> found = new HashSet<>();
            List<DeviceDO> devices = deviceMapper.selectBatchIds(deviceIds);
            if (devices != null) {
                for (DeviceDO device : devices) {
                    found.add(device.getId());
                }
            }
            for (Long id : deviceIds) {
                if (!found.contains(id)) {
                    missingDevices.add(id);
                }
            }
        }
        checks.add(check("items.deviceValid",
                missingDevices.isEmpty() ? PlanAgentVerifyRespVO.PASS : PlanAgentVerifyRespVO.FAIL,
                missingDevices.isEmpty() ? "全部 " + deviceIds.size() + " 台设备有效"
                        : "失效设备：" + missingDevices,
                missingDevices, "无失效设备"));
        if (!missingDevices.isEmpty()) {
            ok = false;
        }

        // 7. items.positioned：未放置比例 > 20% → WARN
        int placed = 0;
        int bound = 0;
        for (PlanItemDO item : items) {
            if (item.getPosX() != null && item.getPosY() != null) {
                placed++;
            }
            if (item.getDeviceId() != null) {
                bound++;
            }
        }
        if (items.isEmpty()) {
            checks.add(check("items.positioned", PlanAgentVerifyRespVO.WARN,
                    "方案没有点位", 0, ">0"));
        } else {
            double unplacedRatio = (items.size() - placed) * 1.0 / items.size();
            String status = unplacedRatio > 0.20 ? PlanAgentVerifyRespVO.WARN : PlanAgentVerifyRespVO.PASS;
            checks.add(check("items.positioned", status,
                    "已放置 " + placed + "/" + items.size()
                            + (unplacedRatio > 0.20 ? "（未放置比例 " + Math.round(unplacedRatio * 100) + "% > 20%）" : ""),
                    placed + "/" + items.size(), "未放置 ≤20%"));
        }

        // 8. share.resolves（传了 token 才真校验；没传记 WARN，并指路 plan.design.share）
        if (StringUtils.hasText(token)) {
            addShareCheck(checks, planId, token.trim());
            PlanAgentVerifyRespVO.PlanAgentCheckVO shareCheck = checks.get(checks.size() - 1);
            if (PlanAgentVerifyRespVO.FAIL.equals(shareCheck.getStatus())) {
                ok = false;
            }
        } else {
            // 不跳过而是给 WARN：跳过会让调用方以为「分享链路也验过了」。
            // 明确说清楚「没验」+ 怎么补验，比默默少一项诚实。
            checks.add(check("share.resolves", PlanAgentVerifyRespVO.WARN,
                    "未传 token，分享链路（含 allowPrice=false 的价格剥离）未校验；"
                            + "可先调 plan.design.share 拿 token 再 verify",
                    "未校验", "可校验"));
        }

        // 9. orphans：子行的父行不存在（PG 无外键，落了也能存，但设计器读出来就是孤儿）
        Set<Long> floorplanIds = new HashSet<>();
        for (PlanFloorplanDO fp : floorplans) {
            floorplanIds.add(fp.getId());
        }
        Set<Long> roomIds = new HashSet<>();
        for (PlanRoomDO room : rooms) {
            roomIds.add(room.getId());
        }
        Set<Long> wallIds = new HashSet<>();
        for (PlanWallDO wall : walls) {
            wallIds.add(wall.getId());
        }
        Map<String, List<Long>> orphans = new LinkedHashMap<>();
        List<Long> orphanRooms = new ArrayList<>();
        for (PlanRoomDO room : rooms) {
            if (room.getFloorplanId() != null && !floorplanIds.contains(room.getFloorplanId())) {
                orphanRooms.add(room.getId());
            }
        }
        List<Long> orphanWalls = new ArrayList<>();
        for (PlanWallDO wall : walls) {
            if (wall.getFloorplanId() != null && !floorplanIds.contains(wall.getFloorplanId())) {
                orphanWalls.add(wall.getId());
            }
        }
        List<Long> orphanItems = new ArrayList<>();
        for (PlanItemDO item : items) {
            if (item.getRoomId() != null && !roomIds.contains(item.getRoomId())) {
                orphanItems.add(item.getId());
            }
        }
        List<Long> orphanOpenings = new ArrayList<>();
        for (PlanOpeningDO opening : openings) {
            if (!wallIds.contains(opening.getWallId())) {
                orphanOpenings.add(opening.getId());
            }
        }
        if (!orphanRooms.isEmpty()) {
            orphans.put("rooms", orphanRooms);
        }
        if (!orphanWalls.isEmpty()) {
            orphans.put("walls", orphanWalls);
        }
        if (!orphanItems.isEmpty()) {
            orphans.put("items", orphanItems);
        }
        if (!orphanOpenings.isEmpty()) {
            orphans.put("openings", orphanOpenings);
        }
        int orphanCount = orphanRooms.size() + orphanWalls.size() + orphanItems.size() + orphanOpenings.size();
        String orphanStatus;
        if (orphanCount == 0) {
            orphanStatus = PlanAgentVerifyRespVO.PASS;
        } else {
            orphanStatus = PlanAgentVerifyRespVO.FAIL;
            ok = false;
        }
        checks.add(check("orphans", orphanStatus,
                orphanCount == 0 ? "没有父行缺失的从属行" : "存在 " + orphanCount + " 行指向不存在的父行：" + orphans,
                orphans, "0"));

        // 统计
        stats.put("floorplans", floorplans.size());
        stats.put("rooms", rooms.size());
        stats.put("walls", walls.size());
        stats.put("openings", openings.size());
        stats.put("items", items.size());
        stats.put("placedItems", placed);
        stats.put("boundDevices", bound);
        stats.put("checkedProducts", productIds.size());
        stats.put("checkedDevices", deviceIds.size());

        resp.setOk(ok);
        return resp;
    }

    private boolean addCountCheck(List<PlanAgentVerifyRespVO.PlanAgentCheckVO> checks, String code,
                                  int actual, Integer expected, String label) {
        if (expected == null) {
            checks.add(check(code, PlanAgentVerifyRespVO.WARN,
                    label + "实际 " + actual + "（未提供期望值，无法判定）", actual, "未指定"));
            return true;
        }
        boolean pass = actual == expected;
        checks.add(check(code, pass ? PlanAgentVerifyRespVO.PASS : PlanAgentVerifyRespVO.FAIL,
                label + "实际 " + actual + "，期望 " + expected, actual, expected));
        return pass;
    }

    /**
     * 分享数据自检：token 能否取到数据、数量是否与库一致、allowPrice=false 时价格是否真的被剥掉
     *
     * <p>价格剥离是最容易「看起来对但实际漏」的一项 —— 装配器有一次改漏，客户就直接看到报价。
     * 所以这里逐项断言 originPrice / finalPrice / amount / discount 都为 null。
     */
    private void addShareCheck(List<PlanAgentVerifyRespVO.PlanAgentCheckVO> checks, Long planId, String token) {
        PlanShareDO share = TenantUtils.executeIgnore(() -> planShareMapper.selectByTokenIgnoreTenant(token));
        if (share == null) {
            checks.add(check("share.resolves", PlanAgentVerifyRespVO.FAIL,
                    "token 不存在或已失效", null, "可解析"));
            return;
        }
        if (!Objects.equals(planId, share.getPlanId())) {
            checks.add(check("share.resolves", PlanAgentVerifyRespVO.FAIL,
                    "token 属于方案 " + share.getPlanId() + "，不是 " + planId, share.getPlanId(), planId));
            return;
        }
        if (Integer.valueOf(PlanShareDO.STATUS_REVOKED).equals(share.getStatus())) {
            checks.add(check("share.resolves", PlanAgentVerifyRespVO.FAIL, "分享已撤销", "已撤销", "有效"));
            return;
        }
        if (share.getExpireTime() != null && share.getExpireTime().isBefore(LocalDateTime.now())) {
            checks.add(check("share.resolves", PlanAgentVerifyRespVO.FAIL,
                    "分享已于 " + share.getExpireTime() + " 过期", share.getExpireTime(), "未过期"));
            return;
        }

        PlanSharePublicRespVO data;
        try {
            data = TenantUtils.execute(share.getTenantId(), () -> planShareDataBuilder.build(share));
        } catch (RuntimeException e) {
            checks.add(check("share.resolves", PlanAgentVerifyRespVO.FAIL,
                    "分享数据装配失败：" + e.getMessage(), null, "可解析"));
            return;
        }
        if (data == null || data.getPlan() == null) {
            checks.add(check("share.resolves", PlanAgentVerifyRespVO.FAIL, "分享数据为空", null, "有方案数据"));
            return;
        }

        // 数量核对：分享页会剔除「未挂户型图」的房间与点位，所以期望值也按已挂图的算
        List<PlanRoomDO> rooms = planRoomMapper.selectListByPlanId(planId);
        List<PlanItemDO> items = planItemMapper.selectListByPlanId(planId);
        Map<Long, Boolean> roomPlaced = new HashMap<>();
        for (PlanRoomDO room : rooms) {
            roomPlaced.put(room.getId(), room.getFloorplanId() != null);
        }
        int expectedRooms = 0;
        for (PlanRoomDO room : rooms) {
            if (room.getFloorplanId() != null) {
                expectedRooms++;
            }
        }
        int expectedItems = 0;
        for (PlanItemDO item : items) {
            if (item.getRoomId() != null && Boolean.TRUE.equals(roomPlaced.get(item.getRoomId()))) {
                expectedItems++;
            }
        }
        int shareRooms = 0;
        int shareItems = 0;
        for (PlanDesignerRespVO.FloorplanVO fp : data.getPlan().getFloorplans()) {
            if (fp.getRooms() != null) {
                shareRooms += fp.getRooms().size();
            }
            if (fp.getItems() != null) {
                shareItems += fp.getItems().size();
            }
        }
        boolean countsOk = shareRooms == expectedRooms && shareItems == expectedItems;

        // 价格剥离核对（allowPrice=false 时）
        boolean allowPrice = !Boolean.FALSE.equals(share.getAllowPrice());
        List<String> leaks = new ArrayList<>();
        if (!allowPrice) {
            if (data.getPlan().getDiscount() != null) {
                leaks.add("plan.discount");
            }
            for (PlanDesignerRespVO.FloorplanVO fp : data.getPlan().getFloorplans()) {
                if (fp.getItems() == null) {
                    continue;
                }
                for (PlanDesignerRespVO.ItemVO item : fp.getItems()) {
                    if (item.getOriginPrice() != null || item.getFinalPrice() != null || item.getAmount() != null) {
                        leaks.add("item " + item.getId());
                    }
                }
            }
        }

        boolean pass = countsOk && leaks.isEmpty();
        String detail;
        if (!countsOk) {
            detail = "数量与库不一致：分享页 " + shareRooms + " 房间 / " + shareItems + " 点位，"
                    + "库里已挂图 " + expectedRooms + " / " + expectedItems;
        } else if (!leaks.isEmpty()) {
            detail = "allowPrice=false 但价格字段没剥干净：" + leaks;
        } else {
            detail = "分享数据可解析：" + shareRooms + " 房间 / " + shareItems + " 点位"
                    + (allowPrice ? "（允许展示报价）" : "（价格已剥离）");
        }
        checks.add(check("share.resolves", pass ? PlanAgentVerifyRespVO.PASS : PlanAgentVerifyRespVO.FAIL,
                detail, shareRooms + "r/" + shareItems + "i",
                expectedRooms + "r/" + expectedItems + "i"));
    }

    private static PlanAgentVerifyRespVO.PlanAgentCheckVO check(
            String code, String status, String detail, Object actual, Object expected) {
        return PlanAgentVerifyRespVO.PlanAgentCheckVO.of(code, status, detail, actual, expected);
    }

    private static PlanFloorplanDO pickPrimaryFloorplan(List<PlanFloorplanDO> floorplans) {
        PlanFloorplanDO best = null;
        for (PlanFloorplanDO fp : floorplans) {
            if (fp.getImageUrl() == null || fp.getImageUrl().isBlank()) {
                continue;
            }
            if (fp.getImageWidth() == null || fp.getImageWidth() <= 0
                    || fp.getImageHeight() == null || fp.getImageHeight() <= 0) {
                continue;
            }
            if (best == null) {
                best = fp;
            }
        }
        return best;
    }

    // ==================================================================
    // 六、share —— 生成客户链接（管理端 REST 面；网关工具暂未暴露）
    // ==================================================================

    public PlanAgentShareRespVO share(PlanAgentShareReqVO reqVO) {
        PlanShareCreateReqVO createReq = new PlanShareCreateReqVO();
        createReq.setPlanId(reqVO.getPlanId());
        createReq.setMode(reqVO.getMode() == null ? PlanShareDO.MODE_DEMO : reqVO.getMode());
        createReq.setAllowDevice(Boolean.TRUE.equals(reqVO.getAllowDevice()));
        createReq.setAllowPrice(!Boolean.FALSE.equals(reqVO.getAllowPrice()));
        createReq.setExpireDays(reqVO.getExpireDays());
        createReq.setRemark(reqVO.getRemark());

        PlanShareRespVO share = planShareService.create(createReq);
        PlanAgentShareRespVO resp = new PlanAgentShareRespVO();
        resp.setToken(share.getToken());
        resp.setExpireTime(share.getExpireTime());

        String token = share.getToken();
        String base = trimTrailingSlash(webUrl);
        String viewerPath = "/plan/viewer?id=" + reqVO.getPlanId() + "&token=" + token;
        String deckPath = "/plan-deck/?planId=" + reqVO.getPlanId() + "&token=" + token;
        if (base.isEmpty()) {
            resp.setViewerUrl(viewerPath);
            resp.setDeckUrl(deckPath);
            resp.setWarning("未配置 yudao.web-url，链接为相对路径");
        } else {
            resp.setViewerUrl(base + viewerPath);
            resp.setDeckUrl(base + deckPath);
        }
        resp.setPptxUrl(resolveAdminApiBase() + "/saas/plan/share/public/" + token + "/pptx");
        return resp;
    }

    /**
     * 管理端 API 根地址（**含 /admin-api 前缀**，可直接拼业务路径）
     *
     * <p>不新增配置项：优先用当前请求的 scheme/host/port 拼（同一台机器上一定对），
     * 拿不到 request（内部调用）时退回 `/admin-api` 相对路径 —— 相对路径至少不会写死一个错域名。
     *
     * <p>前缀与 {@code WebProperties.adminApi.prefix} 的默认值一致；全仓没有改过该配置，
     * 也不为此注入 WebProperties（多一个启动期依赖，收益只是省一个常量）。
     * 若将来改了前缀，这里要同步 —— pptxUrl 是给客户直接在浏览器打开的绝对地址，缺前缀就是 404。
     */
    private String resolveAdminApiBase() {
        try {
            HttpServletRequest request = ServletUtils.getRequest();
            if (request == null) {
                return ADMIN_API_PREFIX;
            }
            String scheme = request.getScheme();
            String host = request.getServerName();
            int port = request.getServerPort();
            boolean defaultPort = ("http".equals(scheme) && port == 80)
                    || ("https".equals(scheme) && port == 443);
            return scheme + "://" + host + (defaultPort ? "" : ":" + port) + ADMIN_API_PREFIX;
        } catch (RuntimeException e) {
            log.warn("[plan-agent] 解析当前请求地址失败，pptxUrl 退回相对路径：{}", e.getMessage());
            return ADMIN_API_PREFIX;
        }
    }

    // ==================================================================
    // 公共小工具
    // ==================================================================

    private PlanDO requirePlan(Long planId) {
        PlanDO plan = planId == null ? null : planMapper.selectById(planId);
        if (plan == null) {
            throw exception(PLAN_NOT_EXISTS);
        }
        assertSameDept(plan.getDeptId());
        return plan;
    }

    private static void assertSameDept(Long deptId) {
        try {
            DeptScopeUtils.assertSameDept(deptId);
        } catch (IllegalArgumentException e) {
            throw exception(PLAN_NO_PERMISSION);
        }
    }

    private static Long resolveDeptId() {
        Long deptId = SecurityFrameworkUtils.getLoginUserDeptId();
        if (deptId == null) {
            log.warn("[plan-agent] 当前账号未分配部门，方案归属记为 0（未分配）");
            return 0L;
        }
        return deptId;
    }

    /**
     * 方案编号：取当天最大号 + 1（与 PlanService 同一套规则）
     *
     * <p>因为 PlanService#nextPlanNo 是 private，这里复制了三行编号规则。
     * 复制而不抽取的原因：动 PlanService 的编号逻辑风险远大于收益（撞号已有唯一索引兜底），
     * 但两边规则必须一致，改一处就要改另一处。
     */
    private String nextPlanNo() {
        String prefix = "FA" + LocalDate.now().format(NO_FMT);
        PlanDO last = TenantUtils.executeIgnore(() -> planMapper.selectLastByPlanNoPrefix(prefix));
        int seq = 1;
        if (last != null && last.getPlanNo() != null && last.getPlanNo().length() > prefix.length()) {
            try {
                seq = Integer.parseInt(last.getPlanNo().substring(prefix.length())) + 1;
            } catch (NumberFormatException e) {
                log.warn("[plan-agent] 方案号后缀非数字，重置序号：{}", last.getPlanNo());
            }
        }
        return prefix + String.format("%05d", seq);
    }

    private static String normalizeMode(String mode) {
        if (!StringUtils.hasText(mode)) {
            return MODE_CREATE;
        }
        String m = mode.trim().toLowerCase();
        if (!MODE_CREATE.equals(m) && !MODE_REPLACE.equals(m) && !MODE_MERGE.equals(m)) {
            throw exception(PLAN_AGENT_MODE_INVALID, mode);
        }
        return m;
    }

    private static String normalizeModeOrNull(String mode) {
        if (!StringUtils.hasText(mode)) {
            return MODE_CREATE;
        }
        String m = mode.trim().toLowerCase();
        if (!MODE_CREATE.equals(m) && !MODE_REPLACE.equals(m) && !MODE_MERGE.equals(m)) {
            return null;
        }
        return m;
    }

    private Map<Long, ProductDO> loadProducts(Set<Long> ids, Ctx ctx) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null) {
            addError(ctx, "TENANT_CONTEXT_MISSING", "$",
                    "缺少租户上下文，无法校验产品", "请求需带 tenant-id 头（管理端登录态自动带）");
            // 返回 null 表示「本次没法查」，调用方据此跳过存在性判断，避免把全部点位误报为产品无效
            return null;
        }
        // 一次查完：产品可见性 = 本租户私有 OR scope=2 公开（见 ProductMapper#withVisibleScope）
        List<ProductDO> list = productMapper.selectVisibleByIds(ids, tenantId);
        ctx.productsChecked = ids.size();
        Map<Long, ProductDO> map = new HashMap<>();
        for (ProductDO product : list) {
            map.put(product.getId(), product);
        }
        return map;
    }

    private Map<Long, DeviceDO> loadDevices(Set<Long> ids, Ctx ctx) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        if (TenantContextHolder.getTenantId() == null) {
            addWarn(ctx, "DEVICE_CHECK_SKIPPED", "$",
                    "缺少租户上下文，跳过设备存在性校验", "请求需带 tenant-id 头");
            return null;
        }
        // 一次查完；DeviceDO 继承 TenantBaseDO，逻辑删除由 @TableLogic 自动带 deleted=0
        List<DeviceDO> list = deviceMapper.selectBatchIds(ids);
        ctx.devicesChecked = ids.size();
        Map<Long, DeviceDO> map = new HashMap<>();
        if (list != null) {
            for (DeviceDO device : list) {
                map.put(device.getId(), device);
            }
        }
        return map;
    }

    private static double wallLength(PlanAgentDocReqVO.WallNode wall) {
        if (wall.getX1() == null || wall.getY1() == null || wall.getX2() == null || wall.getY2() == null) {
            return 0;
        }
        double dx = wall.getX2().subtract(wall.getX1()).doubleValue();
        double dy = wall.getY2().subtract(wall.getY1()).doubleValue();
        return Math.sqrt(dx * dx + dy * dy);
    }

    private static boolean pointInRoom(PlanAgentDocReqVO.RoomNode room, BigDecimal px, BigDecimal py) {
        if (room == null || px == null || py == null) {
            return true;
        }
        if (room.getShapeType() != null && room.getShapeType() == 2
                && room.getPolygon() != null && room.getPolygon().size() >= 3) {
            return pointInPolygon(room.getPolygon(), px.doubleValue(), py.doubleValue());
        }
        BigDecimal x = room.getRectX();
        BigDecimal y = room.getRectY();
        BigDecimal w = room.getRectW();
        BigDecimal h = room.getRectH();
        if (x == null || y == null || w == null || h == null) {
            return true; // 轮廓不全，无法判定，不误报
        }
        return px.compareTo(x) >= 0 && px.compareTo(x.add(w)) <= 0
                && py.compareTo(y) >= 0 && py.compareTo(y.add(h)) <= 0;
    }

    /** 射线法；顶点缺坐标时返回 true（不误报） */
    private static boolean pointInPolygon(List<PlanAgentDocReqVO.PointNode> polygon, double x, double y) {
        boolean inside = false;
        for (int i = 0, j = polygon.size() - 1; i < polygon.size(); j = i++) {
            PlanAgentDocReqVO.PointNode pi = polygon.get(i);
            PlanAgentDocReqVO.PointNode pj = polygon.get(j);
            if (pi == null || pj == null || pi.getX() == null || pi.getY() == null
                    || pj.getX() == null || pj.getY() == null) {
                return true;
            }
            double xi = pi.getX().doubleValue();
            double yi = pi.getY().doubleValue();
            double xj = pj.getX().doubleValue();
            double yj = pj.getY().doubleValue();
            boolean intersect = ((yi > y) != (yj > y)) && (x < (xj - xi) * (y - yi) / (yj - yi) + xi);
            if (intersect) {
                inside = !inside;
            }
        }
        return inside;
    }

    private static void addError(Ctx ctx, String code, String path, String message, String hint) {
        ctx.issues.add(PlanAgentIssueVO.error(code, path, message, hint));
    }

    private static void addWarn(Ctx ctx, String code, String path, String message, String hint) {
        ctx.issues.add(PlanAgentIssueVO.warn(code, path, message, hint));
    }

    private static String trimTrailingSlash(String url) {
        if (url == null) {
            return "";
        }
        String base = url.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base;
    }

    private static String plain(BigDecimal value) {
        return value == null ? "null" : value.stripTrailingZeros().toPlainString();
    }

    private static String fmt(double value) {
        return String.format(java.util.Locale.ROOT, "%.4f", value);
    }

    private static String trimTo(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    private static Long parseId(String key, String prefix) {
        if (key == null || !key.startsWith(prefix)) {
            return null;
        }
        try {
            return Long.parseLong(key.substring(prefix.length()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ==================== 幂等 ====================

    /** 幂等缓存条目：内容指纹 + 上次的完整返回（含 verify） */
    @Data
    public static class IdemEntry {
        private String fingerprint;
        private PlanAgentApplyRespVO resp;
    }

    private static String fingerprint(PlanAgentDocReqVO doc) {
        if (doc == null) {
            return "null";
        }
        String json;
        try {
            json = JsonUtils.toJsonString(doc);
        } catch (RuntimeException e) {
            return "unserializable-" + System.identityHashCode(doc);
        }
        return Integer.toHexString(json.hashCode()) + "-" + json.length();
    }

    private PlanAgentApplyRespVO idemGet(String clientKey, String fingerprint) {
        if (!StringUtils.hasText(clientKey)) {
            return null;
        }
        try {
            String value = stringRedisTemplate.opsForValue().get(IDEM_KEY_PREFIX + clientKey);
            if (!StringUtils.hasText(value)) {
                return null;
            }
            IdemEntry entry = JsonUtils.parseObject(value, IdemEntry.class);
            if (entry == null || entry.getResp() == null) {
                return null;
            }
            if (!Objects.equals(entry.getFingerprint(), fingerprint)) {
                // 同一个 clientKey 换了内容：视为一次新的提交，覆盖旧值
                log.info("[plan-agent] clientKey={} 内容已变化，忽略上次结果", clientKey);
                return null;
            }
            return entry.getResp();
        } catch (RuntimeException e) {
            // Redis 不可用不阻断交付：多写一次最多是多一次 replace，比整单失败好
            log.warn("[plan-agent] 读幂等缓存失败（不影响本次交付）：{}", e.getMessage());
            return null;
        }
    }

    private void idemPut(String clientKey, String fingerprint, PlanAgentApplyRespVO resp) {
        if (!StringUtils.hasText(clientKey)) {
            return;
        }
        try {
            IdemEntry entry = new IdemEntry();
            entry.setFingerprint(fingerprint);
            entry.setResp(resp);
            stringRedisTemplate.opsForValue()
                    .set(IDEM_KEY_PREFIX + clientKey, JsonUtils.toJsonString(entry), IDEM_TTL);
        } catch (RuntimeException e) {
            log.warn("[plan-agent] 写幂等缓存失败（不影响本次交付）：{}", e.getMessage());
        }
    }
}
