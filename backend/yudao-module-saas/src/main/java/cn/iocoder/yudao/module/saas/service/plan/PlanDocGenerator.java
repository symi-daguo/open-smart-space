/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDocRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 交付册初稿生成
 *
 * <p>原则：<b>只写从数据里能推出来的话</b>。
 * 不生成「我们将为您打造高品质的智能生活」这类看起来完整、实际什么也没说的句子 ——
 * 那种文案门店第一件事就是全删掉，等于白做一版。
 *
 * <p>所以概览页写的是「覆盖 4 个空间、22 个点位、36 台设备，其中灯光 10 个点位占 45%」，
 * 需求页写的是「配置重心在灯光与遮阳」—— 都是可以从方案里核对的。
 * 门店要改就改成客户原话，不改也能直接发。
 */
@Component
public class PlanDocGenerator {

    private static final Map<String, String> DOMAIN_LABELS = new LinkedHashMap<>();

    static {
        DOMAIN_LABELS.put("light", "灯光");
        DOMAIN_LABELS.put("switch", "开关");
        DOMAIN_LABELS.put("cover", "窗帘");
        DOMAIN_LABELS.put("climate", "空调");
        DOMAIN_LABELS.put("fan", "风扇");
        DOMAIN_LABELS.put("media_player", "影音");
        DOMAIN_LABELS.put("lock", "门锁");
        DOMAIN_LABELS.put("vacuum", "扫地机");
        DOMAIN_LABELS.put("sensor", "传感器");
        DOMAIN_LABELS.put("binary_sensor", "探测");
    }

    /**
     * 生成一整套初稿
     *
     * @param plan    方案聚合数据（房间 / 点位 / 底图）
     * @param scenes  已匹配到本方案的场景（可为空）
     * @param planDO  方案主表（金额在它身上，设计器 VO 里没有）
     */
    public List<PlanDocRespVO.PageVO> draft(PlanDesignerRespVO plan, List<PlanSceneMatchSupport.MatchedScene> scenes,
                                            PlanDO planDO) {
        List<PlanDocRespVO.PageVO> pages = new ArrayList<>();
        Stats stats = collect(plan);

        pages.add(cover(plan, stats));
        pages.add(overview(plan, stats, scenes));
        pages.add(needs(stats));
        pages.add(dataPage(PlanDocPageType.SPACES, "空间规划", "每个空间配了什么"));
        pages.add(dataPage(PlanDocPageType.SCENES, "核心场景", "点一下会发生的动作顺序"));
        pages.add(dataPage(PlanDocPageType.DEVICES, "设备清单", "按设备类型分组"));
        pages.add(floorplanPage(plan));
        pages.add(quote(planDO, stats));
        pages.add(delivery());
        return pages;
    }

    // ==================== 统计 ====================

    /** 从方案里能数出来的东西，文案都基于它 */
    record Stats(int roomCount, int itemCount, int deviceCount,
                 Map<String, Integer> domainCount, BigDecimal areaSqm,
                 List<String> roomNames) {
    }

    private Stats collect(PlanDesignerRespVO plan) {
        Map<String, Integer> domainCount = new LinkedHashMap<>();
        List<String> roomNames = new ArrayList<>();
        BigDecimal area = BigDecimal.ZERO;
        int items = 0;
        int devices = 0;
        for (PlanDesignerRespVO.FloorplanVO floorplan : plan.getFloorplans()) {
            for (PlanDesignerRespVO.RoomVO room : floorplan.getRooms()) {
                roomNames.add(room.getName());
                if (room.getAreaSqm() != null) {
                    area = area.add(room.getAreaSqm());
                }
            }
            for (PlanDesignerRespVO.ItemVO item : floorplan.getItems()) {
                items++;
                if (item.getDeviceId() != null) {
                    devices++;
                }
                // 产品名里带「灯」，但更准的是点位类型；这里按产品名关键词兜底分类
                String label = guessDomain(item.getProductName());
                domainCount.merge(label, 1, Integer::sum);
            }
        }
        return new Stats(roomNames.size(), items, devices, domainCount, area, roomNames);
    }

    /** 产品名 → 域中文。够用就好，产品库有标准 domain 时优先用它（见 Assembler） */
    private String guessDomain(String productName) {
        String name = productName == null ? "" : productName;
        if (name.contains("帘") || name.contains("晾衣")) {
            return DOMAIN_LABELS.get("cover");
        }
        if (name.contains("空调") || name.contains("温控") || name.contains("新风") || name.contains("地暖")) {
            return DOMAIN_LABELS.get("climate");
        }
        if (name.contains("传感") || name.contains("探测")) {
            return DOMAIN_LABELS.get("sensor");
        }
        if (name.contains("面板") || name.contains("开关") || name.contains("插座")) {
            return DOMAIN_LABELS.get("switch");
        }
        if (name.contains("灯")) {
            return DOMAIN_LABELS.get("light");
        }
        return "其他";
    }

    // ==================== 各页 ====================

    private PlanDocRespVO.PageVO cover(PlanDesignerRespVO plan, Stats stats) {
        PlanDocRespVO.PageVO page = textPage(PlanDocPageType.COVER, "封面");
        page.setHeading(plan.getPlanName() == null ? "智能家居方案" : plan.getPlanName());
        List<String> parts = new ArrayList<>();
        if (plan.getCustomerName() != null && !plan.getCustomerName().isBlank()) {
            parts.add(plan.getCustomerName());
        }
        if (plan.getProjectName() != null && !plan.getProjectName().isBlank()) {
            parts.add(plan.getProjectName());
        }
        page.setSubtitle(String.join(" · ", parts));
        List<String> bullets = new ArrayList<>();
        if (stats.roomCount() > 0) {
            bullets.add(stats.roomCount() + " 个空间 · " + stats.itemCount() + " 个点位");
        }
        if (stats.deviceCount() > 0) {
            bullets.add(stats.deviceCount() + " 台设备在线可控");
        }
        if (stats.areaSqm().compareTo(BigDecimal.ZERO) > 0) {
            bullets.add("覆盖面积 " + stats.areaSqm().stripTrailingZeros().toPlainString() + " ㎡");
        }
        page.setBullets(bullets);
        return page;
    }

    private PlanDocRespVO.PageVO overview(PlanDesignerRespVO plan, Stats stats,
                                          List<PlanSceneMatchSupport.MatchedScene> scenes) {
        PlanDocRespVO.PageVO page = textPage(PlanDocPageType.OVERVIEW, "方案概览");
        page.setHeading("方案概览");
        StringBuilder body = new StringBuilder();
        if (!stats.roomNames().isEmpty()) {
            body.append("本方案覆盖 ").append(String.join("、", stats.roomNames()))
                    .append(" 共 ").append(stats.roomCount()).append(" 个空间，");
        }
        body.append("布置 ").append(stats.itemCount()).append(" 个点位");
        if (stats.deviceCount() > 0) {
            body.append("，其中 ").append(stats.deviceCount()).append(" 个已绑定设备");
        }
        body.append("。");
        if (!stats.domainCount().isEmpty()) {
            body.append("按类型分：").append(formatDomainCounts(stats.domainCount())).append("。");
        }
        if (scenes != null && !scenes.isEmpty()) {
            body.append("可演示场景 ").append(scenes.size()).append(" 个。");
        }
        page.setBody(body.toString());

        List<String> bullets = new ArrayList<>();
        for (PlanDesignerRespVO.FloorplanVO floorplan : plan.getFloorplans()) {
            for (PlanDesignerRespVO.RoomVO room : floorplan.getRooms()) {
                String line = room.getName();
                if (room.getAreaSqm() != null) {
                    line += " " + room.getAreaSqm().stripTrailingZeros().toPlainString() + " ㎡";
                }
                int count = floorplan.getItems() == null ? 0 : (int) floorplan.getItems().stream()
                        .filter(it -> room.getId() != null && room.getId().equals(it.getRoomId()))
                        .count();
                if (count > 0) {
                    line += " · " + count + " 个点位";
                }
                bullets.add(line);
            }
        }
        page.setBullets(bullets);
        page.setNarration("先讲覆盖了哪些空间、每个空间布了几个点位，再带到后面的场景页 —— "
                + "客户最关心的是「我家每个房间会发生什么」，不是参数。");
        return page;
    }

    private PlanDocRespVO.PageVO needs(Stats stats) {
        PlanDocRespVO.PageVO page = textPage(PlanDocPageType.NEEDS, "需求与响应");
        page.setHeading("需求与响应");
        page.setBody(buildNeedsBody(stats));
        List<String> bullets = new ArrayList<>();
        // 写「需求 → 响应」而不是「灯光 8 个点位」：
        // 后者和正文里的分布统计完全重复，而且只有 7 个字，放进一页 16:9 的
        // 四列卡里会是一根空柱子。这里每条 20-30 字，说的是「做到什么程度」。
        for (Map.Entry<String, Integer> entry : stats.domainCount().entrySet()) {
            bullets.add(needsLine(entry.getKey(), entry.getValue()));
        }
        page.setBullets(bullets);
        return page;
    }

    /** 按设备域给一句「客户要什么、我们怎么做」的响应 */
    private String needsLine(String domain, int count) {
        return switch (domain) {
            case "灯光" -> "灯光 " + count + " 个点位全部接入，按空间分组控制，"
                    + "支持亮度调节与场景联动";
            case "窗帘" -> "窗帘 " + count + " 个回路电动化，支持一键开合、"
                    + "开合比例设定与场景联动";
            case "空调" -> "空调 " + count + " 台接入统一控制，支持温度设定、"
                    + "模式切换与回家前提前开启";
            case "开关" -> "开关 " + count + " 个面板替换为智能面板，保留原有按键习惯，"
                    + "同时可被场景调用";
            case "传感器" -> "传感器 " + count + " 个接入，用于状态回传与自动触发，"
                    + "不依赖人工操作";
            case "影音" -> "影音设备 " + count + " 台接入，观影场景下与灯光、窗帘同步";
            default -> domain + " " + count + " 个点位接入，纳入统一控制与场景调用";
        };
    }

    /** 用配置结构反推「重心在哪」，这是唯一不靠猜能写出来的需求描述 */
    private String buildNeedsBody(Stats stats) {
        if (stats.domainCount().isEmpty()) {
            return "本方案尚未配置点位，先在设计器里布点，这里会自动生成需求描述。";
        }
        Map.Entry<String, Integer> top = stats.domainCount().entrySet().stream()
                .max(Map.Entry.comparingByValue()).orElse(null);
        StringBuilder sb = new StringBuilder("从配置结构看，本方案的重心在");
        if (top != null) {
            int pct = stats.itemCount() == 0 ? 0 : Math.round(top.getValue() * 100f / stats.itemCount());
            sb.append(top.getKey()).append("（").append(top.getValue()).append(" 个点位，占 ").append(pct).append("%）");
        }
        sb.append("，其余按空间补齐。");
        if (stats.domainCount().containsKey("灯光") && stats.domainCount().containsKey("窗帘")) {
            sb.append("灯光与遮阳都做了配置，可以直接进场景联动。");
        }
        sb.append("客户明确提过的诉求请补充在本页正文里 —— 这一页会原样出现在给客户的册子上。");
        return sb.toString();
    }

    private PlanDocRespVO.PageVO floorplanPage(PlanDesignerRespVO plan) {
        PlanDocRespVO.PageVO page = dataPage(PlanDocPageType.FLOORPLAN, "户型与点位", "图上编号与清单一一对应");
        page.setHeading("户型与点位");
        boolean hasImage = plan.getFloorplans() != null && plan.getFloorplans().stream()
                .anyMatch(f -> f.getImageUrl() != null && !f.getImageUrl().isBlank());
        page.setEnabled(hasImage);
        page.setBody(hasImage ? "图中编号对应下方点位清单，可按编号在现场对位。"
                : "本方案还没有上传户型图，上传后这一页会自动出现。");
        return page;
    }

    /**
     * 报价与口径
     *
     * <p><b>金额不写进文案。</b>此前发现这里曾经把「设备清单价 ￥5246」写进 bullets，
     * 而 bullets 是存库的文案、{@code stripPrice} 只管 {@code quoteData} ——
     * 结果是分享链接把内部单价原样发给了客户。<b>这种泄漏不报错，只会变成一次事故。</b>
     *
     * <p>现在金额只走 {@code quoteData}（读取时按当前报价实时装配，
     * 分享模式由 {@code PlanDocAssembler} 留空），文案只留口径说明，
     * 门店手改也不会把价格改进去（分享出口还有一道金额清洗兜底）。
     */
    private PlanDocRespVO.PageVO quote(PlanDO planDO, Stats stats) {
        PlanDocRespVO.PageVO page = textPage(PlanDocPageType.QUOTE, "报价与口径");
        page.setHeading("报价与口径");
        page.setBody("本页金额为设备清单价，不含辅材、人工与调试。"
                + "工程总价以正式报价单为准 —— 两处口径不同，避免按设备清单价理解整包费用。");
        List<String> bullets = new ArrayList<>();
        bullets.add("清单范围：本方案内 " + stats.itemCount() + " 个点位对应的设备采购、安装与接线");
        bullets.add("不含项：辅材（线缆、管材、底盒）、人工、开孔以及系统调试费用");
        bullets.add("工程总价：以门店正式报价单为准，本册只交代清单范围与计价口径");
        bullets.add("变更口径：点位增减或产品换型后重新出具报价单，按新单执行");
        page.setBullets(bullets);
        return page;
    }

    private PlanDocRespVO.PageVO delivery() {
        PlanDocRespVO.PageVO page = textPage(PlanDocPageType.DELIVERY, "落地交付");
        page.setHeading("落地交付");
        page.setBody("以下为交付范围与售后约定，按项目实际情况修改后随册子一起发给客户。");
        page.setBullets(List.of(
                "交付范围：本方案内已列点位对应的设备安装、接线与调试，含基础联动配置",
                "对接方式：开工前一次现场交底，施工期间由项目经理统一对接，变更走书面确认",
                "操作培训：交付时对家庭成员做一次使用培训，覆盖 App 控制、场景调用与常见问题处理",
                "售后服务：设备按厂家质保执行，系统调试问题提供远程支持，工作日 24 小时内响应"));
        return page;
    }

    // ==================== 工具 ====================

    private PlanDocRespVO.PageVO textPage(String type, String label) {
        PlanDocRespVO.PageVO page = new PlanDocRespVO.PageVO();
        page.setType(type);
        page.setLabel(label);
        page.setBullets(new ArrayList<>());
        page.setEnabled(true);
        page.setEditable(true);
        return page;
    }

    private PlanDocRespVO.PageVO dataPage(String type, String label, String subtitle) {
        PlanDocRespVO.PageVO page = textPage(type, label);
        page.setSubtitle(subtitle);
        page.setEditable(false);
        return page;
    }

    private String formatDomainCounts(Map<String, Integer> domainCount) {
        List<String> parts = new ArrayList<>();
        domainCount.forEach((k, v) -> parts.add(k + " " + v));
        return String.join("、", parts);
    }

    public static String domainLabel(String domain) {
        return DOMAIN_LABELS.getOrDefault(domain, domain);
    }
}
