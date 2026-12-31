/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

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

        DEFS.put("product.create", List.of(
                must("name", "string", "产品名称"),
                opt("model", "string", "型号"),
                opt("barcode", "string", "条码；重复会拒绝"),
                opt("unit", "string", "单位，默认 个"),
                opt("categoryId", "integer", "产品类别编号"),
                opt("brandId", "integer", "品牌编号"),
                opt("marketPrice", "number", "市场价"),
                opt("costPrice", "number", "成本价，不得高于市场价"),
                opt("minRetailPrice", "number", "最低零售价，不得高于市场价"),
                opt("intro", "string", "产品介绍")
        ));

        DEFS.put("project.create", List.of(
                must("deptId", "integer", "所属门店编号"),
                must("name", "string", "项目名称，同门店不能重名"),
                opt("customerId", "integer", "客户编号"),
                opt("planId", "integer", "方案编号；与客户需为同一甲方"),
                opt("templateId", "integer", "施工模板编号"),
                opt("managerId", "integer", "项目经理用户编号"),
                opt("address", "string", "项目地址")
        ));

        DEFS.put("project.delivery.save", List.of(
                must("title", "string", "清单标题"),
                opt("id", "integer", "清单编号，不传为新建"),
                opt("projectId", "integer", "项目编号"),
                opt("projectName", "string", "项目名称"),
                opt("phase", "integer", "阶段：1 水电交底 / 2 调试 / 3 验收 / 4 交付资料"),
                opt("result", "string", "验收结论"),
                opt("fileUrls", "string", "交付资料链接，每行一个"),
                opt("deptId", "integer", "所属门店编号"),
                opt("remark", "string", "备注")
        ));

        DEFS.put("customer.campaign.create", List.of(
                must("name", "string", "活动名称"),
                opt("channel", "string", "渠道，如 门店自然客 / 老客转介绍 / 线上内容"),
                opt("status", "integer", "状态：0 草稿 / 1 进行中 / 2 已结束"),
                opt("budget", "number", "预算"),
                opt("leadCount", "integer", "累计线索数"),
                opt("deptId", "integer", "所属门店编号"),
                opt("remark", "string", "备注")
        ));

        DEFS.put("aftersale.ticket.create", List.of(
                must("customerId", "integer", "客户编号"),
                must("typeId", "integer", "售后类型编号"),
                must("problemDesc", "string", "问题描述"),
                opt("projectId", "integer", "项目编号"),
                opt("contactName", "string", "联系人"),
                opt("contactPhone", "string", "联系电话"),
                opt("address", "string", "地址"),
                opt("urgency", "integer", "紧急度"),
                opt("remark", "string", "备注")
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

        // 分享页回执（1.0.10）：与 PlanShareReceiptListTool / PlanShareReceiptStatsTool 读取的参数一一对应

        DEFS.put("plan.share.receipt.list", List.of(
                opt("planId", "integer", "方案编号；不填按当前账号数据范围查全部有权限的方案"),
                opt("status", "integer", "处理状态：0=待处理 1=已处理；不填查全部"),
                opt("receiptType", "integer", "回执类型：1=确认方案 2=有疑问 3=想调整方案 4=预约沟通；不填查全部"),
                opt("limit", "integer", "返回条数，默认 20，上限 50")
        ));

        DEFS.put("plan.share.receipt.stats", List.of(
                opt("planId", "integer", "方案编号；不填按当前账号数据范围汇总全店。"
                        + "方案确认率 = 已确认方案数 ÷ 已分享方案数 × 100%，另含有效链接 / 打开次数 / 回执总数 / 待处理数 / 各类型计数")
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

        DEFS.put("customer.reception.query", List.of(
                opt("keyword", "string", "客户姓名 / 电话 / 接待单号 / 需求关键词，支持模糊"),
                opt("status", "integer", "接待状态：0 待跟进 1 跟进中 2 已转方案 3 已成交 4 已流失"),
                opt("source", "string", "接待来源，如 到店 / 来电 / 线上咨询"),
                opt("customerId", "integer", "客户编号"),
                opt("projectId", "integer", "关联项目编号"),
                opt("ownerUserId", "integer", "跟进人用户编号"),
                opt("deptId", "integer", "所属门店编号"),
                opt("includeTranscripts", "boolean", "true 时附带每条接待的语音转写列表（原文/校对稿/摘要），默认 false"),
                opt("pageSize", "integer", "每页条数，默认 10，上限 50")
        ));

        DEFS.put("customer.context.query", List.of(
                opt("customerId", "integer", "客户编号（与 mobile/name 至少填一个）"),
                opt("mobile", "string", "客户手机号（精确匹配）"),
                opt("name", "string", "客户姓名（模糊匹配，精确同名优先）")
        ));

        DEFS.put("customer.qa.archive", List.of(
                must("question", "string", "用户问题原文"),
                must("answer", "string", "助手回答原文"),
                opt("customerId", "integer", "归档客户编号"),
                opt("projectId", "integer", "归档项目编号；不传 customerId 时可仅传项目由项目反推客户"),
                opt("mobile", "string", "客户手机号，用于定位客户"),
                opt("name", "string", "客户姓名，用于定位客户"),
                opt("receptionId", "integer", "关联接待编号（可选，来自接待转写/复盘）"),
                opt("refs", "string", "引用来源 JSON 数组，如 [{\"title\":\"资料名\",\"score\":0.82}]")
        ));

        DEFS.put("customer.qa.list", List.of(
                opt("customerId", "integer", "客户编号（与 projectId/receptionId 至少填一个）"),
                opt("projectId", "integer", "项目编号"),
                opt("receptionId", "integer", "接待编号"),
                opt("source", "string", "来源：chat / mcp / manual"),
                opt("keyword", "string", "问题或回答关键词"),
                opt("pageNo", "integer", "页码，默认 1"),
                opt("pageSize", "integer", "每页条数，默认 10，上限 50")
        ));

        DEFS.put("customer.reception.create", List.of(
                must("customerName", "string", "客户姓名"),
                opt("customerId", "integer", "已建档客户编号，关联后客户旅程可串联；不填时若 mobile 命中已有客户会自动关联"),
                opt("projectId", "integer", "关联项目编号（可选）"),
                opt("mobile", "string", "联系电话"),
                opt("source", "string", "接待来源，如 到店 / 来电 / 线上咨询，默认 到店"),
                opt("status", "integer", "接待状态：0 待跟进 1 跟进中 2 已转方案 3 已成交 4 已流失，默认 0"),
                opt("budgetMin", "number", "预算下限，单位元"),
                opt("budgetMax", "number", "预算上限，单位元"),
                opt("houseType", "string", "户型，如 三室两厅"),
                opt("areaSqm", "number", "面积，单位平方米"),
                opt("decisionMaker", "string", "决策人"),
                opt("demand", "string", "初步需求描述"),
                opt("priority", "integer", "优先级：1 普通 2 重要 3 紧急"),
                opt("ownerUserId", "integer", "跟进人用户编号"),
                opt("deptId", "integer", "所属门店编号，不填取当前登录人部门"),
                opt("nextAction", "string", "下一步跟进动作"),
                opt("remark", "string", "备注")
        ));

        DEFS.put("customer.reception.update", List.of(
                must("receptionId", "integer", "接待登记编号"),
                opt("status", "integer", "接待状态：0 待跟进 1 跟进中 2 已转方案 3 已成交 4 已流失"),
                opt("nextAction", "string", "下一步跟进动作"),
                opt("demand", "string", "初步需求描述"),
                opt("budgetMin", "number", "预算下限，单位元"),
                opt("budgetMax", "number", "预算上限，单位元"),
                opt("houseType", "string", "户型"),
                opt("areaSqm", "number", "面积，单位平方米"),
                opt("decisionMaker", "string", "决策人"),
                opt("priority", "integer", "优先级：1 普通 2 重要 3 紧急"),
                opt("ownerUserId", "integer", "跟进人用户编号"),
                opt("customerId", "integer", "关联客户编号"),
                opt("projectId", "integer", "关联项目编号"),
                opt("mobile", "string", "联系电话"),
                opt("source", "string", "接待来源")
        ));

        DEFS.put("customer.requirement.save", List.of(
                must("receptionId", "integer", "接待登记编号"),
                opt("customerId", "integer", "客户编号，不填沿用接待关联客户"),
                opt("budgetMin", "number", "预算下限，单位元"),
                opt("budgetMax", "number", "预算上限，单位元"),
                opt("houseType", "string", "户型"),
                opt("rooms", "string", "房间清单，如 客厅/主卧/次卧/厨房"),
                opt("areaSqm", "number", "面积，单位平方米"),
                opt("stylePref", "string", "风格偏好"),
                opt("smartFocus", "string", "智能重点，如 灯光/遮阳/安防/影音/暖通"),
                opt("painPoints", "string", "客户痛点"),
                opt("decisionMaker", "string", "决策人"),
                opt("decisionRole", "string", "决策角色，如 业主/设计师/项目经理"),
                opt("timeline", "string", "时间计划，如 入住前完成联调"),
                opt("mustHave", "string", "必备项"),
                opt("excludeItems", "string", "排除项"),
                opt("confirmStatus", "integer", "确认状态：0 草稿 1 已确认 2 已作废，默认 0"),
                opt("remark", "string", "备注")
        ));

        DEFS.put("customer.requirement.planDraft", List.of(
                must("requirementId", "integer", "需求确认单编号，需 confirmStatus=1 已确认"),
                opt("force", "boolean", "关联方案草稿已被删除时是否强制重新生成，默认 false")
        ));

        DEFS.put("customer.journey.query", List.of(
                must("customerId", "integer", "客户编号")
        ));

        DEFS.put("stats.overview.query", List.of());

        DEFS.put("edu.course.query", List.of(
                opt("name", "string", "课程名称，支持模糊"),
                opt("category", "string", "课程分类"),
                opt("level", "integer", "课程等级"),
                opt("status", "integer", "状态：0 下架 1 上架"),
                opt("pageSize", "integer", "每页条数，默认 10，上限 50")
        ));

        // ============ 1.0.14 3D 空间包 ============

        DEFS.put("package.list", List.of(
                opt("keyword", "string", "标题 / 包标识关键词，支持模糊"),
                opt("projectId", "integer", "关联项目编号"),
                opt("pageSize", "integer", "每页条数，默认 10，上限 50")
        ));

        DEFS.put("package.get", List.of(
                must("packageId", "integer", "空间包记录编号（package.list 返回的 id）")
        ));

        DEFS.put("binding.propose", List.of(
                must("packageId", "integer", "空间包记录编号"),
                opt("objectIds", "string", "对象标识列表，逗号分隔；不传为包内全部对象"),
                opt("instanceId", "integer", "HA 实例编号；不传则全实例候选"),
                opt("minConfidence", "number", "最低置信度 0.00~1.00，默认 0.5")
        ));

        DEFS.put("binding.set", List.of(
                must("packageId", "integer", "空间包记录编号"),
                must("objectId", "string", "包内对象标识"),
                opt("deviceId", "integer", "绑定的本地设备编号（来自 binding.propose 候选）；与 entityId 至少一个"),
                opt("instanceId", "integer", "绑定设备所属 HA 实例；不传取设备所属实例"),
                opt("entityId", "string", "HA 实体 ID；deviceId 缺省时按 (instanceId, entityId) 定位"),
                opt("force", "boolean", "true 时跨域绑定不做域校验"),
                opt("unbind", "boolean", "true 表示解绑当前对象"),
                opt("expectedRevision", "integer", "提交时的记录版本号；用于乐观锁冲突校验")
        ));

        DEFS.put("object.transform", List.of(
                must("packageId", "integer", "空间包记录编号"),
                must("objectId", "string", "包内对象标识"),
                opt("anchor", "object", "嵌套锚点对象 {x,y,z}；非空时优先于扁平 anchorX/Y/Z"),
                opt("anchorX", "number", "锚点 X（米，-10000~10000）"),
                opt("anchorY", "number", "锚点 Y（米，-10000~10000）"),
                opt("anchorZ", "number", "锚点 Z（米，-10000~10000）"),
                opt("rotYDeg", "number", "绕 Y 轴旋转角（度，-360~360）"),
                opt("rotX", "number", "绕 X 轴旋转角（度，-360~360）"),
                opt("rotZ", "number", "绕 Z 轴旋转角（度，-360~360）"),
                opt("scaleX", "number", "X 缩放系数（0.001~1000）"),
                opt("scaleY", "number", "Y 缩放系数（0.001~1000）"),
                opt("scaleZ", "number", "Z 缩放系数（0.001~1000）"),
                opt("expectedRevision", "integer", "提交时的记录版本号；用于乐观锁冲突校验")
        ));

        DEFS.put("scene.bind", List.of(
                must("packageId", "integer", "空间包记录编号"),
                must("sceneKey", "string", "包内场景标识"),
                opt("sceneId", "integer", "绑定的本地场景编号；与 nativeEntityId 至少填一个"),
                opt("nativeEntityId", "string", "HA 原生场景实体 ID（scene.xxx）"),
                opt("expectedRevision", "integer", "提交时的记录版本号；用于乐观锁冲突校验")
        ));

        DEFS.put("scene.activate", List.of(
                must("packageId", "integer", "空间包记录编号"),
                must("sceneKey", "string", "包内场景标识"),
                opt("instanceId", "integer", "执行场景的 HA 实例；不传取包绑定实例"),
                opt("dryRun", "boolean", "true 只做解析与校验，不实际调用 HA")
        ));

        // ============ 1.0.15 Agent 全板块指南（无参数） ============

        DEFS.put("workspace.guide", List.of());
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
