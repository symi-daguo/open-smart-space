/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanConfigDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import java.util.HashSet;
import java.util.stream.Collectors;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.DeviceVisualVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDocRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.DocPageImageDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.DocPageImageMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 交付册数据页装配
 *
 * <p>每次读取时实时算，不存库。理由：房间、点位、设备、场景每天都在变，
 * 存进 JSON 就要人手动同步；忘了之后册子和图纸对不上，而这种不一致不报错，
 * 只有客户当场翻到才发现。
 *
 * <p>顺带一个好处：门店只改文案，改完不用点「刷新数据」——
 * 数据页的内容本来就不是存下来的。
 */
@Slf4j
@Component
public class PlanDocAssembler {

    /**
     * 每个设备域在册子上最多列几行
     *
     * 4 而不是 6：一页要放 5 个设备域，6 行时最后两组会被裁掉半截（实测过）。
     * 超出的靠「共 N 台（此处列前 4 台）」交代，完整清单走输出中心导出。
     */
    private static final int MAX_ROWS_PER_DOMAIN = 4;

    @Resource
    private DeviceMapper deviceMapper;

    @Resource
    private DocPageImageMapper docPageImageMapper;

    @Resource
    private PlanConfigService planConfigService;

    @Resource
    private ProductMapper productMapper;

    /**
     * 把数据页内容补进 pages
     *
     * @param stripPrice 分享模式为 true：金额一律不出现（客户看到的册子不该带内部价）
     */
    public void fill(List<PlanDocRespVO.PageVO> pages, PlanDesignerRespVO plan,
                     List<PlanSceneMatchSupport.MatchedScene> scenes, PlanDO planDO, boolean stripPrice) {
        Map<Long, DeviceDO> deviceMap = loadDevices(plan);
        // 页型配图：表很小，一次全取再按页型取，不要每页查一次
        Map<String, String> pageImages = loadPageImages();
        for (PlanDocRespVO.PageVO page : pages) {
            if (page.getType() != null) {
                page.setImageUrl(pageImages.get(page.getType().toLowerCase()));
            }
            if (page.getType() == null) {
                continue;
            }
            /*
             * 数据页副标题兜底
             *
             * 老册子（保存时被清成 null 的那批）读出来是空的，这里按页型补回来，
             * 不用等用户重新生成。补的是「这页看什么」的一句话说明，
             * 属于页面固定文案，不是实时数据。
             */
            if (Boolean.FALSE.equals(page.getEditable())
                    && (page.getSubtitle() == null || page.getSubtitle().isBlank())) {
                String fallback = PlanDocPageType.defaultSubtitle(page.getType());
                if (!fallback.isBlank()) {
                    page.setSubtitle(fallback);
                }
                if (page.getBody() == null || page.getBody().isBlank()) {
                    String bodyFallback = PlanDocPageType.defaultBody(page.getType());
                    if (!bodyFallback.isBlank()) {
                        page.setBody(bodyFallback);
                    }
                }
            }
            switch (page.getType()) {
                case PlanDocPageType.OVERVIEW -> page.setMetrics(buildMetrics(plan, scenes, deviceMap));
                case PlanDocPageType.SPACES -> page.setSpaces(buildSpaces(plan, deviceMap));
                case PlanDocPageType.SCENES -> page.setScenes(buildScenes(scenes));
                case PlanDocPageType.DEVICES -> page.setDevices(buildDevices(plan, deviceMap));
                case PlanDocPageType.FLOORPLAN -> page.setFloorplan(buildFloorplan(plan));
                case PlanDocPageType.QUOTE -> page.setQuoteData(buildQuote(planDO, plan, stripPrice));
                default -> {
                    // 文案页没有数据内容
                }
            }
            // 数据页没有内容时自动隐藏：一页只有标题的空白页比没有这一页更难看
            if (Boolean.FALSE.equals(page.getEditable()) && isEmptyData(page)) {
                page.setEnabled(false);
            }
        }
    }

    // ==================== 页型配图 ====================

    /**
     * 读页型配图
     *
     * <p>为什么需要：交付册之前每页都是同一种卡片版式，需求/报价/交付长得一模一样，
     * 客户翻着像看表格。配一张场景图之后，文案页变成「左文右图」，页面才有视觉锚点。
     *
     * <p>按页型取而不是按页：门店换一次图，全套方案立刻生效。
     */
    private Map<String, String> loadPageImages() {
        Map<String, String> map = new LinkedHashMap<>();
        for (DocPageImageDO image : docPageImageMapper.selectList()) {
            if (image.getPageType() != null && image.getImageUrl() != null) {
                map.put(image.getPageType(), image.getImageUrl());
            }
        }
        return map;
    }

    // ==================== 设备 ====================

    private Map<Long, DeviceDO> loadDevices(PlanDesignerRespVO plan) {
        Set<Long> ids = new LinkedHashSet<>();
        for (PlanDesignerRespVO.FloorplanVO floorplan : plan.getFloorplans()) {
            for (PlanDesignerRespVO.ItemVO item : floorplan.getItems()) {
                if (item.getDeviceId() != null) {
                    ids.add(item.getDeviceId());
                }
            }
        }
        Map<Long, DeviceDO> map = new LinkedHashMap<>();
        if (ids.isEmpty()) {
            return map;
        }
        for (DeviceDO device : deviceMapper.selectBatchIds(ids)) {
            map.put(device.getId(), device);
        }
        return map;
    }

    // ==================== 概览指标 ====================

    /**
     * 概览页指标块
     *
     * <p>存在的理由：概览页是文案页，以前只有一段正文 + 每间房一行「客厅 20.7㎡ · 4 个点位」。
     * 放进 16:9 的一页里，下半页必然是空的。给一组实时算出来的指标卡，
     * 客户第一眼就知道这套方案多大，页面也有了内容可排。
     *
     * <p>面积用字符串格式化而不是 {@code stripTrailingZeros().toPlainString()} ——
     * 后者对 81.0 会输出「8.1E+1」（科学计数法），客户看着莫名其妙。
     */
    private List<PlanDocRespVO.MetricVO> buildMetrics(PlanDesignerRespVO plan,
            List<PlanSceneMatchSupport.MatchedScene> scenes, Map<Long, DeviceDO> deviceMap) {
        int rooms = 0;
        int items = 0;
        BigDecimal area = BigDecimal.ZERO;
        Set<Long> deviceIds = new LinkedHashSet<>();
        for (PlanDesignerRespVO.FloorplanVO floorplan : plan.getFloorplans()) {
            rooms += floorplan.getRooms() == null ? 0 : floorplan.getRooms().size();
            for (PlanDesignerRespVO.RoomVO room : floorplan.getRooms()) {
                if (room.getAreaSqm() != null) {
                    area = area.add(room.getAreaSqm());
                }
            }
            for (PlanDesignerRespVO.ItemVO item : floorplan.getItems()) {
                items++;
                if (item.getDeviceId() != null) {
                    deviceIds.add(item.getDeviceId());
                }
            }
        }

        List<PlanDocRespVO.MetricVO> metrics = new ArrayList<>();
        metrics.add(metric("空间", String.valueOf(rooms), ""));
        metrics.add(metric("点位", String.valueOf(items), ""));
        metrics.add(metric("设备", String.valueOf(deviceIds.size()), ""));
        /*
         * 「场景」这项**先不展示**（此前）。
         *
         * 分享链接走 getPublicDesignerData，那条链路上 entityItemMap 是空的，
         * matchScenes 返回 0 —— 于是客户打开册子第一眼看到「场景 0」，
         * 而同一份分享页底下明明有 10 个场景能点。宁可少一项，也不能显示错数。
         * 修法在装配层（public 路径改用分享侧已算好的 scenes），属独立改造。
         */
        if (area.signum() > 0) {
            String text = String.format("%.1f", area);
            if (text.endsWith(".0")) {
                text = text.substring(0, text.length() - 2);
            }
            metrics.add(metric("覆盖面积", text, "㎡"));
        }
        return metrics;
    }

    private PlanDocRespVO.MetricVO metric(String label, String value, String unit) {
        PlanDocRespVO.MetricVO vo = new PlanDocRespVO.MetricVO();
        vo.setLabel(label);
        vo.setValue(value);
        vo.setUnit(unit);
        return vo;
    }

    // ==================== 空间 ====================

    private List<PlanDocRespVO.SpaceVO> buildSpaces(PlanDesignerRespVO plan, Map<Long, DeviceDO> deviceMap) {
        List<PlanDocRespVO.SpaceVO> result = new ArrayList<>();
        for (PlanDesignerRespVO.FloorplanVO floorplan : plan.getFloorplans()) {
            List<PlanDesignerRespVO.RoomVO> rooms = new ArrayList<>(floorplan.getRooms());
            rooms.sort(Comparator.comparing(r -> r.getSort() == null ? 0 : r.getSort()));
            for (PlanDesignerRespVO.RoomVO room : rooms) {
                PlanDocRespVO.SpaceVO vo = new PlanDocRespVO.SpaceVO();
                vo.setRoomName(room.getName());
                vo.setAreaSqm(room.getAreaSqm());
                // 同产品合并计数：「筒灯 ×4」而不是四行筒灯
                Map<String, Integer> productCount = new LinkedHashMap<>();
                int itemCount = 0;
                for (PlanDesignerRespVO.ItemVO item : floorplan.getItems()) {
                    if (room.getId() == null || !room.getId().equals(item.getRoomId())) {
                        continue;
                    }
                    itemCount++;
                    String name = StringUtils.hasText(item.getProductName())
                            ? item.getProductName() : "未命名设备";
                    productCount.merge(name, item.getQuantity() == null ? 1 : item.getQuantity(), Integer::sum);
                }
                vo.setItemCount(itemCount);
                List<String> products = new ArrayList<>();
                productCount.forEach((name, qty) -> products.add(name + " ×" + qty));
                vo.setProducts(products);
                if (itemCount > 0) {
                    result.add(vo);
                }
            }
        }
        return result;
    }

    // ==================== 场景 ====================

    private List<PlanDocRespVO.SceneVO> buildScenes(List<PlanSceneMatchSupport.MatchedScene> scenes) {
        List<PlanDocRespVO.SceneVO> result = new ArrayList<>();
        if (scenes == null) {
            return result;
        }
        for (PlanSceneMatchSupport.MatchedScene scene : scenes) {
            PlanDocRespVO.SceneVO vo = new PlanDocRespVO.SceneVO();
            vo.setId(scene.id());
            vo.setName(scene.name());
            vo.setCategory(scene.category());
            vo.setDescription(scene.description());
            vo.setMatchedActions(scene.matchedActions());
            vo.setTotalActions(scene.totalActions());
            List<String> steps = new ArrayList<>();
            for (PlanSceneMatchSupport.MatchedAction action : scene.actions()) {
                steps.add(action.delayMs() + "ms " + describeAction(action));
            }
            vo.setSteps(steps);
            result.add(vo);
        }
        return result;
    }

    /** 把 HA service 翻译成客户读得懂的一句话 */
    private String describeAction(PlanSceneMatchSupport.MatchedAction action) {
        String domain = action.domain() == null ? "" : action.domain();
        String service = action.service() == null ? "" : action.service();
        Map<String, Object> data = action.data() == null ? Map.of() : action.data();
        Integer brightness = intOf(data.get("brightness"));
        Integer position = intOf(data.get("position"));
        Integer temperature = intOf(data.get("temperature"));
        Object mode = data.get("hvac_mode");

        return switch (domain) {
            case "light" -> switch (service) {
                case "turn_on" -> brightness == null ? "开灯" : "开灯（亮度 " + pct(brightness, 255) + "%）";
                case "turn_off" -> "关灯";
                case "toggle" -> "切换灯光";
                default -> "灯光：" + service;
            };
            case "cover" -> switch (service) {
                case "open_cover", "open" -> "打开窗帘";
                case "close_cover", "close" -> "关闭窗帘";
                case "stop_cover", "stop" -> "窗帘暂停";
                case "set_cover_position" -> position == null ? "调整窗帘" : "窗帘开到 " + position + "%";
                default -> "窗帘：" + service;
            };
            case "climate" -> switch (service) {
                case "set_hvac_mode" -> "空调切到" + hvacLabel(mode);
                case "set_temperature" -> temperature == null ? "设定温度" : "空调设定 " + temperature + "℃";
                case "turn_off" -> "关空调";
                case "turn_on" -> "开空调";
                default -> "空调：" + service;
            };
            case "switch" -> switch (service) {
                case "turn_on" -> "打开开关";
                case "turn_off" -> "关闭开关";
                default -> "开关：" + service;
            };
            case "fan" -> "turn_on".equals(service) ? "开风扇" : "关风扇";
            default -> PlanDocGenerator.domainLabel(domain) + "：" + service;
        };
    }

    private String hvacLabel(Object mode) {
        if (mode == null) {
            return "设定模式";
        }
        return switch (String.valueOf(mode)) {
            case "cool" -> "制冷";
            case "heat" -> "制热";
            case "auto" -> "自动";
            case "dry" -> "除湿";
            case "fan_only" -> "送风";
            case "off" -> "关闭";
            default -> String.valueOf(mode);
        };
    }

    // ==================== 设备清单 ====================

    private List<PlanDocRespVO.DeviceGroupVO> buildDevices(PlanDesignerRespVO plan,
                                                          Map<Long, DeviceDO> deviceMap) {
        Map<String, PlanDocRespVO.DeviceGroupVO> groups = new LinkedHashMap<>();
        for (PlanDesignerRespVO.FloorplanVO floorplan : plan.getFloorplans()) {
            for (PlanDesignerRespVO.ItemVO item : floorplan.getItems()) {
                if (item.getDeviceId() == null) {
                    continue;
                }
                DeviceDO device = deviceMap.get(item.getDeviceId());
                if (device == null) {
                    continue;
                }
                String domain = StringUtils.hasText(device.getDomain()) ? device.getDomain() : "other";
                PlanDocRespVO.DeviceGroupVO group = groups.computeIfAbsent(domain, key -> {
                    PlanDocRespVO.DeviceGroupVO g = new PlanDocRespVO.DeviceGroupVO();
                    g.setDomain(key);
                    g.setLabel(PlanDocGenerator.domainLabel(key));
                    g.setCount(0);
                    return g;
                });
                group.setCount(group.getCount() + 1);
                // 每域最多列 6 行：一页纸放得下才是册子，放不下就成了缩略图。
                // 总数仍然照实给（count），前端会注明「此处列前 6 台」。
                if (group.getRows().size() >= MAX_ROWS_PER_DOMAIN) {
                    continue;
                }
                PlanDocRespVO.DeviceRowVO row = new PlanDocRespVO.DeviceRowVO();
                row.setName(StringUtils.hasText(device.getFriendlyName())
                        ? device.getFriendlyName() : item.getProductName());
                row.setRoomName(roomNameOf(floorplan, item.getRoomId()));
                row.setEntityId(device.getEntityId());
                row.setStateText(stateText(device));
                group.getRows().add(row);
            }
        }
        return new ArrayList<>(groups.values());
    }

    private String roomNameOf(PlanDesignerRespVO.FloorplanVO floorplan, Long roomId) {
        if (roomId == null) {
            return null;
        }
        for (PlanDesignerRespVO.RoomVO room : floorplan.getRooms()) {
            if (roomId.equals(room.getId())) {
                return room.getName();
            }
        }
        return null;
    }

    /** 设备当前状态一句话：灯是「开 · 亮度 90%」，窗帘是「已开 · 位置 100%」 */
    private String stateText(DeviceDO device) {
        String state = device.getState() == null ? "" : device.getState();
        Map<String, Object> attrs = parseAttrs(device.getAttributes());
        return switch (device.getDomain() == null ? "" : device.getDomain()) {
            case "light" -> {
                if (!"on".equals(state)) {
                    yield "已关";
                }
                Integer brightness = intOf(attrs.get("brightness"));
                yield brightness == null ? "已开" : "已开 · 亮度 " + pct(brightness, 255) + "%";
            }
            case "cover" -> {
                Integer position = intOf(attrs.get("current_position"));
                String open = "open".equals(state) ? "已开" : "已关";
                yield position == null ? open : open + " · 位置 " + position + "%";
            }
            case "climate" -> {
                Integer temp = intOf(attrs.get("temperature"));
                String mode = "off".equals(state) ? "已关" : hvacLabel(state);
                yield temp == null ? mode : mode + " · 设定 " + temp + "℃";
            }
            default -> "on".equals(state) ? "已开" : ("off".equals(state) ? "已关" : state);
        };
    }

    private Map<String, Object> parseAttrs(String json) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (!StringUtils.hasText(json)) {
            return map;
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> parsed = cn.iocoder.yudao.framework.common.util.json.JsonUtils
                    .parseObject(json, Map.class);
            if (parsed != null) {
                map = parsed;
            }
        } catch (RuntimeException e) {
            log.debug("[doc] attributes 解析失败，按空处理：{}", e.getMessage());
        }
        return map;
    }

    // ==================== 户型与点位 ====================

    private PlanDocRespVO.FloorplanVO buildFloorplan(PlanDesignerRespVO plan) {
        if (plan.getFloorplans() == null || plan.getFloorplans().isEmpty()) {
            return null;
        }
        PlanDesignerRespVO.FloorplanVO picked = null;
        for (PlanDesignerRespVO.FloorplanVO floorplan : plan.getFloorplans()) {
            if (StringUtils.hasText(floorplan.getImageUrl())) {
                picked = floorplan;
                break;
            }
        }
        if (picked == null) {
            return null;
        }
        // 转成 final 局部变量：下面排序用的 lambda 要捕获它
        final PlanDesignerRespVO.FloorplanVO first = picked;
        PlanDocRespVO.FloorplanVO vo = new PlanDocRespVO.FloorplanVO();
        vo.setFloorplanId(first.getId());
        vo.setName(first.getName());
        vo.setImageUrl(first.getImageUrl());
        vo.setImageWidth(first.getImageWidth());
        vo.setImageHeight(first.getImageHeight());
        // 装修渲染图：有就优先用图，没有才由前端按房间矩形现画 SVG
        vo.setRenderImageLight(first.getRenderImageLight());
        vo.setRenderImageDark(first.getRenderImageDark());

        // 房间矩形：前端据此画带地板色的平面图（只有底图的话是白底黑线施工图）
        for (PlanDesignerRespVO.RoomVO room : first.getRooms()) {
            if (room.getRectW() == null || room.getRectH() == null) {
                continue;
            }
            PlanDocRespVO.RoomRectVO rect = new PlanDocRespVO.RoomRectVO();
            rect.setName(room.getName());
            rect.setRectX(room.getRectX());
            rect.setRectY(room.getRectY());
            rect.setRectW(room.getRectW());
            rect.setRectH(room.getRectH());
            rect.setAreaSqm(room.getAreaSqm());
            vo.getRooms().add(rect);
        }

        // 点位编号按「房间顺序 + 坐标」排，和图上的视觉顺序一致；客户按编号在现场对位
        List<PlanDesignerRespVO.ItemVO> items = new ArrayList<>(first.getItems());
        items.sort(Comparator
                .comparing((PlanDesignerRespVO.ItemVO it) -> roomSortOf(first, it.getRoomId()))
                .thenComparing(it -> it.getPosY() == null ? BigDecimal.ZERO : it.getPosY())
                .thenComparing(it -> it.getPosX() == null ? BigDecimal.ZERO : it.getPosX()));
        int no = 1;
        for (PlanDesignerRespVO.ItemVO item : items) {
            if (item.getPosX() == null || item.getPosY() == null) {
                continue;
            }
            PlanDocRespVO.PointVO point = new PlanDocRespVO.PointVO();
            point.setNo(no++);
            point.setName(StringUtils.hasText(item.getProductName()) ? item.getProductName() : "设备");
            point.setRoomName(roomNameOf(first, item.getRoomId()));
            point.setX(item.getPosX().setScale(0, RoundingMode.HALF_UP).intValue());
            point.setY(item.getPosY().setScale(0, RoundingMode.HALF_UP).intValue());
            fillPointDevice(point, item);
            vo.getPoints().add(point);
        }
        return vo;
    }

    /**
     * 把点位对应的「图标 + 设备域 + 状态」填进册子点位
     *
     * <p>为什么册子也要这些：客户看到的是一张图 + 右侧编号列表。以前编号只是一个绿点，
     * 客户看不出这个位置装的是筒灯还是窗帘电机，也不知道它现在是开是关。
     * 册子上的点位要能自带图标和状态，客户扫一眼就能对上。
     *
     * <p>状态取自设计器已经算好的 deviceVisual（绑定实体时是真实回读，
     * 未绑定时是本地模拟值），这里不再查一次设备 —— 一次装配里两次读同一台设备
     * 只会让状态前后不一致。
     */
    private void fillPointDevice(PlanDocRespVO.PointVO point, PlanDesignerRespVO.ItemVO item) {
        DeviceVisualVO visual = item.getDeviceVisual();
        String domain = item.getDeviceDomain();
        if (domain == null && visual != null) {
            domain = visual.getDomain();
        }
        point.setDomain(domain);
        point.setDeviceId(item.getDeviceId());
        // 图标：产品自己配的优先，没配就按设备域给一个通用图标
        point.setIconKey(StringUtils.hasText(item.getIconKey()) ? item.getIconKey() : defaultIconOf(domain));
        if (visual != null) {
            point.setStateText(visual.getStateText());
            point.setOn(visual.getOn());
            point.setSource(visual.getSource());
        }
    }

    /**
     * 设备域 → 通用图标
     *
     * <p>产品没配图标时的兜底，保证册子上永远有东西可画。
     * 名字必须是 mdi 里真实存在的 —— 配错不会报错，只是空白。
     */
    private static String defaultIconOf(String domain) {
        if (domain == null) {
            return "mdi:chip";
        }
        return switch (domain) {
            case "light" -> "mdi:ceiling-light";
            case "cover" -> "mdi:curtains";
            case "climate" -> "mdi:air-conditioner";
            case "sensor", "binary_sensor" -> "mdi:motion-sensor";
            case "media_player" -> "mdi:speaker";
            case "lock" -> "mdi:door-closed-lock";
            case "fan" -> "mdi:fan";
            default -> "mdi:light-switch";
        };
    }

    private int roomSortOf(PlanDesignerRespVO.FloorplanVO floorplan, Long roomId) {
        if (roomId == null) {
            return Integer.MAX_VALUE;
        }
        for (PlanDesignerRespVO.RoomVO room : floorplan.getRooms()) {
            if (roomId.equals(room.getId())) {
                return room.getSort() == null ? 0 : room.getSort();
            }
        }
        return Integer.MAX_VALUE;
    }

    // ==================== 报价 ====================

    /**
     * 报价汇总：设备 + 安装 + 调试 × 折扣
     *
     * <p><b>为什么要在读取时算</b>：安装费/调试费的计费方式存在方案配置里
     * （按台数 / 按金额比例 / 整单固定），门店改一次配置，所有册子和分享页要立刻跟着变。
     * 如果把算好的数字存进库，改配置就得批量刷历史方案，而且很容易漏。
     *
     * <p>收费标准复用 {@code plan_config} 那一套，不另起炉灶：
     * <ul>
     *   <li>mode=1 按台数：每台收 {@code value} 元；<b>value=0 时沿用产品档案里的费用</b></li>
     *   <li>mode=2 按金额比例：设备小计的 {@code value}%</li>
     *   <li>mode=3 整单固定：与台数、金额都无关</li>
     * </ul>
     *
     * <p>价格被剥离（分享模式关闭报价）时，只回台数和口径说明，一个金额都不给。
     */
    private PlanDocRespVO.QuoteVO buildQuote(PlanDO planDO, PlanDesignerRespVO plan, boolean stripPrice) {
        PlanDocRespVO.QuoteVO vo = new PlanDocRespVO.QuoteVO();
        int itemCount = 0;
        Set<Long> productIds = new HashSet<>();
        for (PlanDesignerRespVO.FloorplanVO floorplan : plan.getFloorplans()) {
            for (PlanDesignerRespVO.ItemVO item : floorplan.getItems() == null
                    ? List.<PlanDesignerRespVO.ItemVO>of() : floorplan.getItems()) {
                itemCount++;
                if (item.getProductId() != null) {
                    productIds.add(item.getProductId());
                }
            }
        }
        vo.setItemCount(itemCount);
        vo.setStripped(stripPrice);
        vo.setNote("设备 + 安装 + 调试；辅材与特殊工艺另计，最终以门店正式报价单为准");
        if (stripPrice || planDO == null) {
            return vo;
        }

        BigDecimal deviceAmount = nz(planDO.getTotalAmount());
        PlanConfigDO config = planConfigService.getEffectiveConfig();

        // 产品档案里的安装费/调试费：按台数计价且 value=0 时用它
        Map<Long, ProductDO> products = productIds.isEmpty()
                ? Map.of()
                : productMapper.selectBatchIds(productIds).stream()
                        .collect(Collectors.toMap(ProductDO::getId, p -> p, (a, b) -> a));
        BigDecimal productInstall = BigDecimal.ZERO;
        BigDecimal productDebug = BigDecimal.ZERO;
        for (PlanDesignerRespVO.FloorplanVO floorplan : plan.getFloorplans()) {
            for (PlanDesignerRespVO.ItemVO item : floorplan.getItems() == null
                    ? List.<PlanDesignerRespVO.ItemVO>of() : floorplan.getItems()) {
                ProductDO product = item.getProductId() == null ? null : products.get(item.getProductId());
                if (product == null) {
                    continue;
                }
                BigDecimal qty = BigDecimal.valueOf(item.getQuantity() == null ? 1 : item.getQuantity());
                productInstall = productInstall.add(nz(product.getInstallFee()).multiply(qty));
                productDebug = productDebug.add(nz(product.getDebugFee()).multiply(qty));
            }
        }

        FeeResult install = calcFee(config.getInstallFeeMode(), config.getInstallFeeValue(),
                itemCount, deviceAmount, productInstall);
        FeeResult debug = calcFee(config.getDebugFeeMode(), config.getDebugFeeValue(),
                itemCount, deviceAmount, productDebug);

        BigDecimal subtotal = deviceAmount.add(install.amount()).add(debug.amount());
        // 折扣异常值当不打折处理：0 或负数会让整单白送，>1 是加价，都不合理
        BigDecimal discount = nz(planDO.getDiscount());
        if (discount.compareTo(BigDecimal.ZERO) <= 0 || discount.compareTo(BigDecimal.ONE) > 0) {
            discount = BigDecimal.ONE;
        }
        BigDecimal finalAmount = subtotal.multiply(discount).setScale(2, RoundingMode.HALF_UP);

        vo.setTotalAmount(deviceAmount);
        vo.setInstallFee(install.amount());
        vo.setInstallFeeLabel(install.label());
        vo.setDebugFee(debug.amount());
        vo.setDebugFeeLabel(debug.label());
        vo.setDiscount(discount);
        vo.setFinalAmount(finalAmount);
        vo.setDiscountAmount(subtotal.subtract(finalAmount).max(BigDecimal.ZERO));
        return vo;
    }

    /** 一项附加费的计算结果（金额 + 给客户看的口径说明） */
    private record FeeResult(BigDecimal amount, String label) {
    }

    /**
     * 按计费方式算一项附加费
     *
     * @param productSum mode=1 且 value=0 时使用的「产品档案费用合计」
     */
    private FeeResult calcFee(Integer mode, BigDecimal value, int itemCount,
                              BigDecimal deviceAmount, BigDecimal productSum) {
        int m = mode == null ? 1 : mode;
        BigDecimal v = nz(value);
        return switch (m) {
            case 3 -> new FeeResult(v, "整单固定 " + plain(v) + " 元");
            case 2 -> new FeeResult(
                    deviceAmount.multiply(v).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP),
                    "按设备金额的 " + plain(v) + "%");
            default -> v.compareTo(BigDecimal.ZERO) == 0
                    // 0 表示沿用产品档案 —— 这是改造前的行为，历史金额一分不变
                    ? new FeeResult(productSum, "按产品档案 · " + itemCount + " 台")
                    : new FeeResult(v.multiply(BigDecimal.valueOf(itemCount)),
                            plain(v) + " 元/台 × " + itemCount + " 台");
        };
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }

    // ==================== 工具 ====================

    private boolean isEmptyData(PlanDocRespVO.PageVO page) {
        return switch (page.getType()) {
            case PlanDocPageType.SPACES -> page.getSpaces() == null || page.getSpaces().isEmpty();
            case PlanDocPageType.SCENES -> page.getScenes() == null || page.getScenes().isEmpty();
            case PlanDocPageType.DEVICES -> page.getDevices() == null || page.getDevices().isEmpty();
            case PlanDocPageType.FLOORPLAN -> page.getFloorplan() == null
                    || page.getFloorplan().getPoints().isEmpty();
            default -> false;
        };
    }

    private static Integer intOf(Object value) {
        if (value instanceof Number num) {
            return num.intValue();
        }
        if (value == null) {
            return null;
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static int pct(int value, int max) {
        return Math.round(value * 100f / max);
    }
}
