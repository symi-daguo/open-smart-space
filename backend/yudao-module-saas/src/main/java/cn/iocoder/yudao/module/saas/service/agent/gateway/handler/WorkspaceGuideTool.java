/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolCatalogRespVO;
import cn.iocoder.yudao.module.saas.framework.module.ModuleRegistry;
import cn.iocoder.yudao.module.saas.service.agent.AgentKeyService;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.agent.mcp.AgentMcpService;
import cn.iocoder.yudao.module.saas.service.system.ModuleService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * workspace.guide —— 外部 Agent 的自描述指南（只读、低风险）。
 *
 * <p>外部客户 Agent 往往只能通过 MCP 访问平台，看不到仓库文档。本工具把
 * 「板块 -> 工具 -> 标准流程」和 3D 空间包接管步骤直接返回给它，避免
 * 靠猜字段、猜工具顺序来操作；板块关闭时 enabled=false，工具仍按既有门禁过滤。
 */
@Component
public class WorkspaceGuideTool implements AgentToolHandler {

    @Resource
    private ModuleService moduleService;

    @Resource
    private AgentKeyService agentKeyService;

    @Override
    public String toolName() {
        return "workspace.guide";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Set<String> disabled = moduleService.getDisabledCodes();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("platform", "open-smart-space");
        data.put("purpose", "智能家居 / 门店一体化运营平台的外部 Agent 指南：按板块列出工具与推荐流程，并给出 3D 空间包接管闭环");
        data.put("mcp", Map.of(
                "endpoint", "/admin-api/saas/agent/mcp",
                "transport", "JSON-RPC 2.0（无会话；服务端自动协商协议版本，兼容最新无状态协议与旧版 initialize）",
                "headers", Map.of(
                        "X-Api-Key", "sk-...（只用 API Key，不需要也禁止使用后台登录令牌）",
                        "tenant-id", "租户编号，如 1",
                        "MCP-Protocol-Version", "协议版本标识，可省略（服务端自动协商；支持版本见 supportedVersions）"),
                "protocolVersions", Map.of(
                        "mode", "自动协商",
                        "supported", AgentMcpService.supportedVersions(),
                        "discovery", "server/discover 返回 supportedVersions；客户端也可省略版本头按服务端默认版本处理"),
                "discovery", "先 tools/list 看当前 Key 实际被授权的工具；再调用 workspace.guide（本工具）获取流程，缺失工具时到管理端 Agent 授权页补授权"));

        List<Map<String, Object>> modules = new ArrayList<>();
        modules.add(module("customer", "客户管理",
                List.of("customer.query", "customer.create", "customer.update", "customer.reception.query",
                        "customer.reception.create", "customer.requirement.save", "customer.requirement.planDraft",
                        "customer.context.query", "customer.qa.archive", "customer.qa.list"),
                List.of("先 customer.query 查重（姓名 + 电话）", "新客户用 customer.create，必须带所属门店 deptId", "跟进阶段/需求变化用 customer.update，只传要改的字段",
                        "需求确认后用 customer.requirement.planDraft 幂等生成/复用方案草稿并推进接待为已转方案（仅 confirmStatus=1；草稿已删除时需 force=true 重建；不自动分享、不冻结报价）",
                        "专业问答 / 客户上下文：customer.context.query（客户 360 + 接待语音转写 + 需求 + 项目 + 归档）→ 资料口径再调 kb.search → 答完用 customer.qa.archive 归档到客户/项目；历史问答用 customer.qa.list",
                        "门店手机采集：管理端 / 接待工作台或 /capture/ 手机页录音上传转写，接待按手机号自动匹配已有客户，可用 projectId 关联项目"),
                "不返回备注自由文本；跨门店客户会被拒绝；客户上下文中手机号脱敏"));
        modules.add(module("product", "产品库", List.of("product.query", "product.create", "product.model.list", "product.model.ingest"),
                List.of("配单/方案前先 product.query 拿 productId", "新建产品用 product.create（条码重复或价格区间非法会拒绝）", "查看产品 3D 模型用 product.model.list", "导入本机导出的 GLB 用 product.model.ingest（base64，≤2MB，包围盒偏差 >5% 拒绝）"),
                "产品 3D 模型资产归客户自己或私有模型库所有，开源仓库不内置产品模型库"));
        modules.add(module("plan", "方案报价 / 方案设计",
                List.of("plan.floorplan.query", "plan.floorplan.style", "plan.preview", "plan.create", "plan.cost.query",
                        "plan.design.schema", "plan.design.validate", "plan.design.apply", "plan.design.inspect",
                        "plan.design.verify", "plan.design.share", "plan.share.receipt.list", "plan.share.receipt.stats"),
                List.of("需求确认单草稿：customer.requirement.planDraft 按已确认需求幂等创建或复用方案草稿，再进入方案设计器人工完善",
                        "扁平配单：product.query → plan.preview 试算 → plan.create（需确认）→ plan.cost.query",
                        "整套设计：plan.design.schema 读规格 → plan.design.validate → plan.design.apply（需确认）→ plan.design.inspect / plan.design.verify",
                        "客户确认：plan.design.share 生成演示链接 → plan.share.receipt.list / stats 看回执与确认率"),
                "坐标单位为原图像素，真实尺寸为米；写接口会校验字段与边界，失败时按返回 JSON 路径修正"));
        modules.add(module("contract", "电子合同", List.of("contract.query"),
                List.of("按合同号/标题/状态/客户/项目查询合同头信息"),
                "当前只读；合同起草、用印与签署在管理端页面完成"));
        modules.add(module("project", "项目管理", List.of("project.query", "project.create", "project.delivery.save"),
                List.of("按项目名/编号/客户/项目经理查项目、房间等基础资料", "新建项目用 project.create（门店 deptId 与项目名称必填，自动铺施工任务矩阵，同门店同名拒绝）", "保存水电交底/调试/验收/交付清单用 project.delivery.save"),
                "派工、巡检与验收在管理端页面完成"));
        modules.add(module("purchase", "采购管理", List.of("purchase.order.query"),
                List.of("按采购单号/供应商/状态查采购单头信息"),
                "不返回明细行与采购单价，避免把采购价当售价引用；下单/到货在管理端完成"));
        modules.add(module("stock", "库存管理", List.of("stock.query"),
                List.of("按仓库/产品/批次/预警过滤查询库存余额与流水"),
                "当前只读；入库、出库、调拨、盘点在管理端完成"));
        modules.add(module("iot", "设备管理 / 3D 空间包",
                List.of("device.query", "device.control", "iot.instance.query", "scene.query", "scene.dispatch",
                        "package.list", "package.get", "binding.propose", "binding.set", "object.transform",
                        "scene.bind", "scene.activate"),
                List.of("查实例：iot.instance.query（不返回令牌与内网地址）",
                        "查设备/状态：device.query；控制设备：device.control（高风险，需人工确认）",
                        "场景：scene.query → scene.dispatch（高风险，需人工确认）",
                        "3D 空间包：package.list → package.get（读 shell / handoff）→ binding.propose → binding.set → object.transform → scene.bind → scene.activate(dryRun=true 先校验) → 管理端导出"),
                "虚拟 HA 实例只做演示，场景激活会被明确拒绝；未配置真实实例令牌时不会伪造控制成功"));
        modules.add(module("aftersale", "安装维修", List.of("aftersale.ticket.query", "aftersale.ticket.create"),
                List.of("按工单号/联系人/状态/客户/处理人查售后工单", "为已有客户新建售后工单用 aftersale.ticket.create（客户编号、售后类型、问题描述必填）"),
                "联系电话中间四位脱敏；处理与结算在管理端完成"));
        modules.add(module("fms", "财务管理", List.of("finance.voucher"),
                List.of("登记收支前先核对客户/项目/合同，写操作需人工确认；大额阈值由策略控制"),
                "会改变账目，默认高风险确认；不支持删除凭证"));
        modules.add(module("stats", "数据统计", List.of("stats.overview.query"),
                List.of("读取工作台同口径经营总览与 12 个月趋势"),
                "按当前账号数据范围聚合，不接受部门参数"));
        modules.add(module("kb", "品牌知识库", List.of("kb.search"),
                List.of("按主题语义检索文档片段与相关度；资料没有就明确返回空，不要编造"),
                "适合查产品口径、验收标准、售后政策"));
        modules.add(module("edu", "教务管理（可选）",
                List.of("edu.course.query", "scoring.result.query", "verify.stat", "verify.code.consume",
                        "game.query", "game.draw.list", "game.activity.create"),
                List.of("课程/评分/核销/抽奖查询；核销码消费与建活动为高风险操作，需确认"),
                "默认关闭；需在管理端板块管理开启后工具才会出现在 tools/list"));
        // 工具清单以 AgentKeyService 的工具目录为唯一来源，避免指南里的工具列表与 tools/list 漂移；
        // 这里只按板块归组，具体可见性仍由 tools/list 的「Key 授权 ∩ 板块开关」决定。
        Map<String, List<String>> catalogToolsByModule = new LinkedHashMap<>();
        if (agentKeyService != null) {
            for (AgentToolCatalogRespVO item : agentKeyService.getToolCatalog()) {
                String moduleCode = item.getModule();
                if (moduleCode != null && item.getToolName() != null) {
                    catalogToolsByModule.computeIfAbsent(moduleCode, k -> new ArrayList<>()).add(item.getToolName());
                }
            }
        }
        for (Map<String, Object> m : modules) {
            String code = String.valueOf(m.get("code"));
            boolean isModule = ModuleRegistry.get(code) != null;
            m.put("enabled", !isModule || !disabled.contains(code));
            m.put("moduleName", ModuleRegistry.nameOf(code));
            List<String> catalogTools = catalogToolsByModule.get(code);
            if (catalogTools != null && !catalogTools.isEmpty()) {
                m.put("tools", catalogTools);
            }
        }
        data.put("modules", modules);

        Map<String, Object> space3d = new LinkedHashMap<>();
        space3d.put("workflow", List.of(
                "1. 管理端导入标准 3D Home Package ZIP（客户图纸由服务方加工成 manifest + GLB/标记）",
                "2. package.list 找 packageId；package.get 读取 package、objects、scenes、shell、handoff",
                "3. iot.instance.query / device.query 确认目标实例与实体；binding.propose 生成候选与差距",
                "4. 人工确认候选后 binding.set 保存绑定；域不匹配或版本冲突会被拒绝，低置信度不可自动确认",
                "5. object.transform 调整 position / rotY / scale，保存后重新 package.get 回读",
                "6. scene.bind 绑定本地场景或 HA 原生 scene；scene.activate(dryRun=true) 校验后人工确认执行",
                "7. 完成校准后由管理员在 3D 空间页导出更新 anchors 与 checksums 的新 ZIP"));
        space3d.put("wallShell", Map.of(
                "description", "3D 视口墙体/户型壳层来源按优先级确定：shell.glb > shell.walls > zones[].bounds 自动生成 > none",
                "zone_bounds", "manifest.zones[].bounds = {x0,z0,x1,z1}（米），视口自动生成楼板、墙体与分区标签",
                "shellExtension", "可选 manifest.shell: {mode: auto|zones|walls|glb|none, glb, walls:[{x1,z1,x2,z2,height_m,thickness_m}], height_m, wall_thickness_m}",
                "none", "若 shell.source=none，说明包内缺少墙体/分区边界；3D 视口仅显示对象与参考网格，应先补 zones[].bounds 或 shell 后重新导入，或联系项目方定制 3D 空间",
                "honesty", "3D 空间页是设备空间包查看/绑定视图；没有墙体数据时不伪造墙体，界面会明确标注 shell 来源"));
        space3d.put("handoffFields", Map.of(
                "ready", "物理对象是否已全部绑定",
                "objects", "total / physical / virtual / bound / unboundPhysical 等进度",
                "scenes", "total / bound / boundNative / boundLocal / totalActions / mappedActions 等进度",
                "nextActions", "按顺序建议的动作，含 action、tool、reason、next",
                "mcpTools", "接管所需工具清单",
                "shellSource", "本次墙体来源（shell_glb / shell_walls / zone_bounds / none）"));
        space3d.put("minimalSample", "仓库 scripts/space-package/gen_minimal_package.py 可生成最小可导入样例包（含 zones 墙体、3 个对象、2 个场景、checksums），用于理解 manifest 字段契约与联调");
        space3d.put("customDesign", "如果客户只有图纸、没有 3D 空间包，或包内缺少墙体/模型，可联系项目方按图纸定制 3D 空间（输出标准 Home Package 1.0 + shell / zones bounds），导入后仍由客户自己的 Agent 接管绑定与校准");
        space3d.put("assetBoundary", "开源仓库只提供包格式、校验、导入导出、渲染与绑定能力；自研 3D 模型库 / 样板间模型包 / 客户图纸不随开源代码分发");
        data.put("space3d", space3d);

        data.put("limits", List.of(
                "包 ZIP 的导入与导出在管理端 3D 空间页完成（MCP 只负责导入后的检查、绑定、变换与场景接管）",
                "写操作（binding.set / scene.activate / device.control 等）可能需要人工确认；高置信度也必须由人确认，禁止自动提交低置信度绑定",
                "工具是否可见取决于 API Key 授权与板块开关；以 tools/list 返回结果为准",
                "不会返回 HA 令牌、内网地址、服务器路径或堆栈；虚拟实例拒绝真实控制",
                "所有结论以工具真实返回为准，失败时不得编造成功"));
        data.put("checklist", List.of(
                "调用 tools/list 确认可用工具",
                "调用 workspace.guide 了解板块与 3D 接管流程",
                "查询类工具先确认对象编号（packageId / productId / customerId 等）再调用写工具",
                "写操作前说明影响并等待人工确认；保存后重新查询验证",
                "无法用现有工具完成时明确告知用户缺口，不要伪造结果"));

        return AgentToolResult.ofQuery(data, "workspace.guide");
    }

    private Map<String, Object> module(String code, String name, List<String> tools,
                                       List<String> workflow, String notes) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("name", name);
        m.put("tools", tools);
        m.put("workflow", workflow);
        m.put("notes", notes);
        return m;
    }
}