package cn.iocoder.yudao.module.saas.service.agent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Agent 工具的 JSON Schema —— 给模型看「这个工具要什么参数」
 *
 * <b>为什么单独一个类，而不是在每个 Handler 里加方法</b>
 *   Handler 是「怎么执行」，Schema 是「怎么向模型描述」。外部机器人调用方本来就知道自己的参数，
 *   不需要 Schema；只有站内助手要靠它让模型自己填参数。放一处便于对照
 *   {@code AgentKeyService.TOOL_CATALOG} 逐个核对「有目录没 Schema」的遗漏，
 *   也不用为了加描述去动 9 个已验证的执行器。
 *
 * <b>参数从哪来</b>
 *   全部按各 Handler 里 {@code ctx.requireXxx / optXxx} 的真实读取项生成 —— 不凭印象写。
 *   Schema 写了但 Handler 不读 = 模型填了也没用；Handler 读了但没写 = 模型不知道该填。
 *   两边必须一一对应。
 */
public final class AgentChatToolSchema {

    private AgentChatToolSchema() {
    }

    /** 一个参数的描述。required 单独存，不混进 properties（混进去发给模型是非标准字段） */
    private record Prop(String name, String type, String desc, boolean required) {
    }

    private static final Map<String, List<Prop>> DEFS = new LinkedHashMap<>();

    static {
        DEFS.put("stock.query", List.of(
                opt("warehouseId", "integer", "仓库编号，不填查全部仓库"),
                opt("productId", "integer", "产品编号，不填查全部产品"),
                opt("batchNo", "string", "批次号"),
                opt("warningOnly", "boolean", "只看低于预警线的，补货时常用"),
                opt("pageSize", "integer", "每页条数，默认 10，上限 50")
        ));

        DEFS.put("kb.search", List.of(
                must("query", "string", "要查的主题，一句话说清（如「验收标准」「售后政策」）"),
                opt("topK", "integer", "返回条数，默认 10，上限 10"),
                opt("brandId", "integer", "限定某个品牌的知识库，不填查本租户全部")
        ));

        DEFS.put("customer.query", List.of(
                opt("name", "string", "客户姓名，支持模糊"),
                opt("phone", "string", "手机号"),
                opt("deptId", "integer", "所属门店编号"),
                opt("ownerId", "integer", "跟进人用户编号"),
                opt("level", "integer", "客户等级"),
                opt("status", "integer", "客户状态"),
                opt("stage", "string", "跟进阶段，只能是：待量房 / 已量房 / 已出方案 / 已报价 / 待签约 / 施工中 / 已完工 / 已验收"),
                opt("houseType", "string", "户型"),
                opt("projectName", "string", "关联项目名称"),
                opt("pageSize", "integer", "每页条数，默认 10，上限 50")
        ));

        DEFS.put("customer.create", List.of(
                must("deptId", "integer", "所属门店编号"),
                must("name", "string", "客户姓名"),
                must("phone", "string", "手机号（同名同电话视为同一客户，不会重复创建）"),
                opt("address", "string", "地址"),
                opt("areaSize", "number", "面积，单位平方米"),
                opt("companyName", "string", "公司名称"),
                opt("houseType", "string", "户型，如 三室两厅"),
                opt("level", "integer", "客户等级"),
                opt("ownerId", "integer", "跟进人用户编号"),
                opt("projectName", "string", "关联项目名称"),
                opt("stage", "string", "跟进阶段，只能是：待量房 / 已量房 / 已出方案 / 已报价 / 待签约 / 施工中 / 已完工 / 已验收"),
                opt("status", "integer", "客户状态")
        ));

        DEFS.put("project.query", List.of(
                opt("name", "string", "项目名称，支持模糊"),
                opt("projectNo", "string", "项目编号"),
                opt("customerId", "integer", "客户编号"),
                opt("managerId", "integer", "项目经理用户编号"),
                opt("status", "integer", "项目状态"),
                opt("pageSize", "integer", "每页条数，默认 10，上限 50")
        ));

        DEFS.put("device.query", List.of(
                opt("projectId", "integer", "项目编号"),
                opt("instanceId", "integer", "IoT 实例编号（一台 HA）"),
                opt("domain", "string", "设备域，如 light / switch / climate / cover"),
                opt("keyword", "string", "名称关键词，支持模糊"),
                opt("pageSize", "integer", "每页条数，默认 10，上限 50")
        ));

        DEFS.put("device.control", List.of(
                must("deviceId", "integer", "设备编号"),
                must("service", "string", "服务名，如 turn_on / turn_off / toggle"),
                opt("domain", "string", "设备域，如 light / switch / climate"),
                opt("brightness", "integer", "亮度 0-255（灯类）"),
                opt("colorTemp", "integer", "色温开尔文（灯类）"),
                opt("temperature", "number", "目标温度（空调类）")
        ));

        DEFS.put("scene.dispatch", List.of(
                must("sceneId", "integer", "场景编号"),
                must("instanceId", "integer", "IoT 实例编号"),
                opt("projectId", "integer", "项目编号"),
                opt("variables", "string", "场景变量，JSON 字符串")
        ));

        DEFS.put("finance.voucher", List.of(
                must("amount", "number", "金额，正数"),
                must("deptId", "integer", "门店编号，必填；不知道当前门店时先向用户确认（常见 101/102），不要猜测或留空"),
                opt("bizType", "integer", "业务类型：1=收入，2=支出；不填按 1（收入）"),
                opt("incomeType", "string", "收入类别，只允许「其他」或「回款」；bizType=1 时用，不填按「其他」"),
                opt("expenseType", "string", "支出类别，只允许「其他」或「采购」；bizType=2 时用，不填按「其他」"),
                opt("account", "string", "结算账户"),
                opt("payMethod", "integer", "支付方式"),
                opt("payTime", "string", "发生时间，格式 YYYY-MM-DD HH:mm:ss；不填按当前时间，补录历史账时才需要指定"),
                opt("customerId", "integer", "客户编号"),
                opt("projectId", "integer", "项目编号"),
                opt("remark", "string", "备注")
        ));

        DEFS.put("iot.instance.query", List.of(
                // 不声明 pageSize：handler 一次返回全部实例（HA 实例总量是个位数），
                // 声明了反而让模型以为要分页、传了也不生效，等于给模型错误暗示。
                opt("keyword", "string", "名称或位置关键词，支持模糊")
        ));

        DEFS.put("scene.query", List.of(
                opt("name", "string", "场景名称，支持模糊"),
                opt("category", "string", "场景分类，如 回家/离家/观影"),
                opt("status", "integer", "状态：0=停用 1=启用"),
                opt("pageSize", "integer", "每页条数，默认 10，上限 50")
        ));

        DEFS.put("plan.floorplan.query", List.of(
                opt("planId", "integer", "方案编号；给了就只查这个方案的户型图"),
                opt("planName", "string", "方案名称，支持模糊"),
                opt("projectName", "string", "项目名称，支持模糊"),
                opt("planNo", "string", "方案编号（业务单号，不是 id）"),
                opt("customerId", "integer", "客户编号"),
                opt("pageSize", "integer", "每页条数，默认 10，上限 50")
        ));

        DEFS.put("plan.floorplan.style", List.of(
                must("floorplanId", "integer", "户型图编号"),
                opt("style", "string", "风格：blueprint 蓝图 / sketch 手绘 / warm 暖色 / dark 深色"),
                opt("apply", "boolean", "是否直接应用到户型图"),
                opt("applyStyle", "string", "应用时的目标风格")
        ));

        // ============ 方案设计链：查产品 → 试算 → 落单 → 核成本 ============

        DEFS.put("product.query", List.of(
                opt("name", "string", "产品名称，支持模糊（如「灯带」）"),
                opt("model", "string", "型号，支持模糊"),
                opt("barcode", "string", "条码，支持模糊"),
                opt("categoryId", "integer", "类别编号"),
                opt("brandId", "integer", "品牌编号"),
                opt("status", "integer", "状态：0=启用 1=停用；配单只应查启用的产品"),
                opt("isCommon", "boolean", "只看常用产品"),
                opt("scope", "integer", "可见范围：1=私有 2=公开；不填表示两种都查"),
                opt("pageSize", "integer", "每页条数，默认 10，上限 50")
        ));

        DEFS.put("plan.preview", List.of(
                must("customerId", "integer", "客户编号；先用 customer.query 拿到"),
                must("name", "string", "方案名称"),
                must("items", "array", "产品明细数组，每项一个对象：{productId 产品编号（必填，来自 product.query）, "
                        + "quantity 数量（至少 1，不填按 1）, isGift 是否赠送, remark 备注, "
                        + "roomIndex 房间下标（对应 rooms 数组位置，-1 或不填表示未分房）}"),
                opt("discount", "number", "折扣率，0.85 表示 8.5 折；不填按 1（不打折）"),
                opt("rooms", "array", "房间数组，每项一个对象：{name 房间名（如 客厅）, sort 排序}")
        ));

        DEFS.put("plan.create", List.of(
                must("customerId", "integer", "客户编号；先用 customer.query 拿到"),
                must("name", "string", "方案名称"),
                must("items", "array", "产品明细数组，每项一个对象：{productId 产品编号（必填，来自 product.query）, "
                        + "quantity 数量（至少 1，不填按 1）, isGift 是否赠送, remark 备注, "
                        + "roomIndex 房间下标（对应 rooms 数组位置，-1 或不填表示未分房）}"),
                opt("discount", "number", "折扣率，0.85 表示 8.5 折；不填按 1（不打折）"),
                opt("rooms", "array", "房间数组，每项一个对象：{name 房间名（如 客厅）, sort 排序}"),
                opt("deptId", "integer", "归属门店编号；不填按当前登录人所在门店"),
                opt("projectName", "string", "项目名称"),
                opt("description", "string", "方案说明"),
                opt("status", "integer", "状态：1=草稿 2=待签单 3=已签约 4=施工中 5=已完工；不填按 1（草稿）"),
                opt("isTemplate", "boolean", "是否存为模板")
        ));

        DEFS.put("plan.cost.query", List.of(
                must("planId", "integer", "方案编号；不填无法核算，先用方案名查过再问用户")
        ));

        // ============ 产品 3D 模型：设计师导出的 GLB 入库 / 查版本 ============

        DEFS.put("product.model.ingest", List.of(
                must("productId", "integer", "产品编号；先用 product.query 拿到"),
                must("lod", "integer", "LOD：1=品类共享低模（≤2000 面/≤100KB） 2=单品精模（≤15000 面/≤500KB）"),
                must("expectW", "number", "声明宽度，单位毫米（面板横向）"),
                must("expectH", "number", "声明高度，单位毫米（面板纵向）"),
                must("expectD", "number", "声明厚度，单位毫米（垂直墙面方向）"),
                opt("materialStyle", "string", "材质风格：default / glass / white，不填按 default"),
                must("glbBase64", "string", "GLB 文件内容的 base64（单次上限 2MB；L2 文件 ≤500KB）")
        ));

        DEFS.put("product.model.list", List.of(
                must("productId", "integer", "产品编号；先用 product.query 拿到")
        ));

        DEFS.put("customer.update", List.of(
                must("id", "integer", "客户编号；先用 customer.query 拿到"),
                opt("deptId", "integer", "所属门店编号；不填沿用该客户当前门店"),
                opt("name", "string", "客户姓名"),
                opt("ownerId", "integer", "跟进人用户编号"),
                opt("phone", "string", "手机号"),
                opt("companyName", "string", "公司名称"),
                opt("projectName", "string", "关联项目名称"),
                opt("regionCode", "string", "省市区编码，如 310000,310100,310115"),
                opt("address", "string", "详细地址"),
                opt("status", "integer", "客户状态"),
                opt("level", "integer", "客户等级"),
                opt("areaSize", "number", "房屋面积，单位平方米"),
                opt("houseType", "string", "户型，如 三室两厅"),
                opt("channelId", "integer", "渠道编号"),
                opt("sourceId", "integer", "门店来源"),
                opt("priceLevelId", "integer", "价格等级编号"),
                opt("stage", "string", "跟进阶段，只能是：待量房 / 已量房 / 已出方案 / 已报价 / 待签约 / 施工中 / 已完工 / 已验收"),
                opt("demand", "string", "客户需求"),
                opt("remark", "string", "备注"),
                opt("nextFollowTime", "string", "下次跟进时间，格式 YYYY-MM-DD HH:mm:ss")
        ));

        // ===== 1.0.5 补齐板块工具 =====
        DEFS.put("contract.query", List.of(
                opt("keyword", "string", "合同号 / 标题关键词，支持模糊"),
                opt("status", "integer", "合同状态"),
                opt("customerId", "integer", "客户编号"),
                opt("projectId", "integer", "项目编号"),
                opt("templateId", "integer", "合同模板编号"),
                opt("pageSize", "integer", "每页条数，默认 10，上限 50")
        ));

        DEFS.put("purchase.order.query", List.of(
                opt("orderNo", "string", "采购单号"),
                opt("supplierId", "integer", "供应商编号"),
                opt("warehouseId", "integer", "入库仓库编号"),
                opt("status", "integer", "采购单状态"),
                opt("pageSize", "integer", "每页条数，默认 10，上限 50")
        ));

        DEFS.put("aftersale.ticket.query", List.of(
                opt("keyword", "string", "工单号 / 联系人 / 联系电话，三选一模糊匹配"),
                opt("status", "integer", "工单状态：0 已取消 1 待派单 2 待接收 3 服务中 4 已完成 5 已关单"),
                opt("customerId", "integer", "客户编号"),
                opt("assignUserId", "integer", "处理人用户编号"),
                opt("typeId", "integer", "售后类型编号"),
                opt("pageSize", "integer", "每页条数，默认 10，上限 50")
        ));

        DEFS.put("stats.overview.query", List.of());

        DEFS.put("edu.course.query", List.of(
                opt("name", "string", "课程名称，支持模糊"),
                opt("category", "string", "课程分类"),
                opt("level", "integer", "课程等级"),
                opt("status", "integer", "状态：0 下架 1 上架"),
                opt("pageSize", "integer", "每页条数，默认 10，上限 50")
        ));
    }

    /**
     * 取某工具的参数 Schema（OpenAI {@code function.parameters} 格式）
     *
     * 未登记的工具给「无参数的空对象」而不是 null —— 部分模型对 parameters 为 null 直接 400。
     */
    public static Map<String, Object> parameters(String toolName) {
        List<Prop> defs = DEFS.getOrDefault(toolName, List.of());
        Map<String, Object> properties = new LinkedHashMap<>();
        List<String> required = new ArrayList<>();
        for (Prop def : defs) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("type", def.type());
            one.put("description", def.desc());
            properties.put(def.name(), one);
            if (def.required()) {
                required.add(def.name());
            }
        }
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", required);
        return schema;
    }

    /** 该工具是否登记过参数定义 */
    public static boolean known(String toolName) {
        return DEFS.containsKey(toolName);
    }

    private static Prop opt(String name, String type, String desc) {
        return new Prop(name, type, desc, false);
    }

    private static Prop must(String name, String type, String desc) {
        return new Prop(name, type, desc, true);
    }
}
