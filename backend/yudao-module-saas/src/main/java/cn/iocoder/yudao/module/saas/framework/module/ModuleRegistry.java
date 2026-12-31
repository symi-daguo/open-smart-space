/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.module;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 板块注册表：全项目唯一的板块清单。
 *
 * <p>以前「板块管理」页面里手写了一份路径数组，后端 Filter 里又手写了一份前缀表，
 * 结果两边对不上：页面漏了 /edu、/fms、/platform，Filter 里只有知识库一个开关。
 * 现在统一到这里：新增板块只改这个文件，菜单、接口门禁、Agent 工具下架、
 * 板块管理页都从同一份定义推导。
 *
 * <p>排序沿用现有侧边栏顺序，升级时不会打乱客户已经习惯的布局。
 */
public final class ModuleRegistry {

    private static final List<ModuleDefinition> MODULES;

    /** 接口前缀 → 板块编码，按前缀长度倒序，保证 /saas/stock/sale 先于 /saas/stock 命中 */
    private static final List<Map.Entry<String, String>> API_RULES;

    static {
        List<ModuleDefinition> list = new ArrayList<>();

        // 教务是可选板块：一般智能家居 / 门店公司用不到，默认关闭并排在菜单底部；需要时可在「板块管理」开启
        list.add(new ModuleDefinition("edu", "教务管理", "/edu",
                List.of("/saas/edu"), List.of("edu.", "scoring.", "verify.", "game."),
                false, false, 260,
                "课程、学员、讲师、排课、评分与核销（可选板块，默认关闭）", List.of("customer")));

        list.add(new ModuleDefinition("customer", "客户管理", "/customer",
                List.of("/saas/customer"), List.of("customer."),
                false, true, 20,
                "客户档案、跟进、预约与转化", List.of()));

        list.add(new ModuleDefinition("product", "产品库", "/product",
                List.of("/saas/product"), List.of("product."),
                false, true, 30,
                "产品、价格体系、3D 模型与门店", List.of()));

        list.add(new ModuleDefinition("plan", "方案报价", "/plan",
                List.of("/saas/plan"), List.of("plan."),
                false, true, 40,
                "户型、方案设计、报价、分享与 3D 数字孪生", List.of("customer", "product")));

        list.add(new ModuleDefinition("contract", "电子合同", "/contract",
                List.of("/saas/contract"), List.of("contract."),
                false, true, 50,
                "合同起草、签署与归档", List.of("customer", "plan")));

        list.add(new ModuleDefinition("project", "项目管理", "/project",
                List.of("/saas/project", "/saas/project-template"), List.of("project."),
                false, true, 60,
                "项目、任务、派工、巡检与验收", List.of("customer", "plan", "contract")));

        list.add(new ModuleDefinition("purchase", "采购管理", "/purchase",
                List.of("/saas/purchase"), List.of("purchase."),
                false, true, 70,
                "供应商、请购、采购单与到货", List.of("product", "project", "contract")));

        list.add(new ModuleDefinition("stock", "库存管理", "/stock",
                List.of("/saas/stock"), List.of("stock."),
                false, true, 80,
                "仓库、批次、出入库、调拨与盘点", List.of("product")));

        list.add(new ModuleDefinition("iot", "设备管理", "/iot",
                List.of("/saas/iot"), List.of("device.", "iot.", "scene.", "package.", "binding.", "object."),
                false, true, 100,
                "HA 实例、空间、设备、场景联动与 3D 空间包", List.of("product", "project")));

        list.add(new ModuleDefinition("aftersale", "安装维修", "/aftersale",
                List.of("/saas/aftersale"), List.of("aftersale."),
                false, true, 110,
                "安装、维修、回访与备件", List.of("customer", "project", "product")));

        list.add(new ModuleDefinition("fms", "财务管理", "/fms",
                List.of("/fms"), List.of("finance."),
                false, true, 120,
                "凭证、账簿、结账与财务报表", List.of("contract", "project", "customer")));

        list.add(new ModuleDefinition("stats", "数据统计", "/stats",
                List.of("/saas/stats", "/saas/screen"), List.of("stats."),
                false, true, 130,
                "经营看板、售后统计与数据大屏", List.of()));

        list.add(new ModuleDefinition("kb", "品牌知识库", "/kb",
                List.of("/saas/kb"), List.of("kb."),
                false, true, 140,
                "产品知识、故障库与智能问答", List.of()));

        list.add(new ModuleDefinition("agent", "Agent 授权", "/agent",
                List.of("/saas/agent"), List.of("agent."),
                false, true, 160,
                "大模型配置、API Key、工具授权与审计", List.of()));

        list.add(new ModuleDefinition("org", "组织架构", "/org",
                List.of("/saas/system"), List.of("org."),
                true, true, 170,
                "部门、岗位与数据权限（统计口径的基础，不可关闭）", List.of()));

        list.add(new ModuleDefinition("platform", "平台设置", "/platform",
                List.of("/saas/brand"), List.of("brand."),
                true, true, 180,
                "品牌白标、Logo 与对外展示（白标基础，不可关闭）", List.of()));

        list.add(new ModuleDefinition("system", "系统管理", "/system",
                List.of("/system"), List.of("system."),
                true, true, 190,
                "用户、角色、菜单、字典与租户（核心板块，不可关闭）", List.of()));

        list.add(new ModuleDefinition("infra", "基础设施", "/infra",
                List.of("/infra"), List.of("infra."),
                true, true, 200,
                "代码生成、定时任务、文件与日志（核心板块，不可关闭）", List.of()));

        MODULES = Collections.unmodifiableList(list);

        Map<String, String> rules = new LinkedHashMap<>();
        for (ModuleDefinition m : MODULES) {
            for (String prefix : m.apiPrefixes()) {
                rules.put(prefix, m.code());
            }
        }
        List<Map.Entry<String, String>> sorted = new ArrayList<>(rules.entrySet());
        sorted.sort((a, b) -> Integer.compare(b.getKey().length(), a.getKey().length()));
        API_RULES = Collections.unmodifiableList(sorted);
    }

    private ModuleRegistry() {
    }

    public static List<ModuleDefinition> all() {
        return MODULES;
    }

    public static ModuleDefinition get(String code) {
        return MODULES.stream().filter(m -> m.code().equals(code)).findFirst().orElse(null);
    }

    /**
     * 按接口路径找板块。路径需已去掉 /admin-api 或 /app-api 前缀。
     */
    public static String matchApi(String path) {
        if (path == null) {
            return null;
        }
        for (Map.Entry<String, String> e : API_RULES) {
            if (path.startsWith(e.getKey())) {
                return e.getValue();
            }
        }
        return null;
    }

    /**
     * 按工具名找板块。工具前缀来自各板块定义，最长前缀优先
     * （例如 {@code finance.voucher} 归 fms，而不是被更短的规则误判）。
     *
     * @return 板块编码；没有归属（例如内部工具）返回 null
     */
    public static String moduleOfTool(String toolName) {
        if (toolName == null) {
            return null;
        }
        String matched = null;
        int matchedLength = -1;
        for (ModuleDefinition module : MODULES) {
            for (String prefix : module.agentToolPrefixes()) {
                if (toolName.startsWith(prefix) && prefix.length() > matchedLength) {
                    matched = module.code();
                    matchedLength = prefix.length();
                }
            }
        }
        return matched;
    }

    /** 板块中文名；用于工具目录展示 */
    public static String nameOf(String code) {
        ModuleDefinition module = get(code);
        return module == null ? null : module.name();
    }

    public static List<String> codes() {
        return MODULES.stream().map(ModuleDefinition::code).toList();
    }
}