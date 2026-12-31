/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSceneRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDocRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSharePublicRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanShareDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PointIconDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PointIconMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 分享页数据组装：从方案的内部数据里挑出「客户可以看的那一份」
 *
 * <p>单独成类的原因：这是<b>唯一一处需要绷紧神经的地方</b>。
 * 装配逻辑写错顶多页面缺块，裁剪写错就是把成本和内部备注发给客户。
 * 把裁剪集中在一个文件里，review 时只需要看这一份。
 *
 * <p>场景匹配不在这里写第二遍 —— 交付册也要用同一套规则，
 * 统一走 {@link PlanSceneMatchSupport}。两处各写一套，迟早出现
 * 「册子写了 5 步、分享页只动 3 盏灯」，而且不报错。
 */
@Component
@Slf4j
public class PlanShareDataBuilder {

    /**
     * 金额识别（分享出口的最后一道闸）
     *
     * <p>只认两种写法：带货币符号的「￥12,345.00」，和带「元」的「12345 元」。
     * <b>不匹配裸数字</b> —— 「6 个空间」「81.4 ㎡」「14 个点位」都是正常文案，
     * 一律当成金额洗掉的话，客户看到的会是一整页「（面议）」。
     */
    private static final Pattern MONEY_PATTERN = Pattern.compile(
            "(?:[¥￥]\\s*[\\d,]+(?:\\.\\d+)?)|(?:[\\d,]{3,}(?:\\.\\d+)?\\s*元)");

    @Resource
    private PlanDesignerService planDesignerService;
    @Resource
    private PlanSceneMatchSupport sceneMatchSupport;
    @Resource
    private PlanDocService planDocService;
    @Resource
    private PointIconMapper pointIconMapper;
    @Resource
    private ProductMapper productMapper;

    /**
     * 组装分享页数据
     *
     * @param share 已通过 token 校验的分享记录
     */
    public PlanSharePublicRespVO build(PlanShareDO share) {
        PlanDesignerRespVO plan = planDesignerService.getPublicDesignerData(share.getPlanId());
        // 家具归属要在裁价格之前算：要用 designer_json 的墙端点对齐 mm→px 原点。
        // 结果写进 room.furnitureCount / floorplan.furnitureTotal，PPTX 与分享响应共用这一份。
        assignFurnitureRooms(plan);
        stripPrices(plan, !Boolean.FALSE.equals(share.getAllowPrice()));

        Map<String, Long> entityItemMap = sceneMatchSupport.entityItemMap(plan);

        PlanSharePublicRespVO vo = new PlanSharePublicRespVO();
        vo.setToken(share.getToken());
        vo.setMode(share.getMode());
        vo.setAllowDevice(share.getAllowDevice());
        vo.setAllowPrice(!Boolean.FALSE.equals(share.getAllowPrice()));
        vo.setExpireTime(share.getExpireTime());
        fillItemIcons(plan);
        vo.setPlan(plan);
        vo.setEntityItemMap(entityItemMap);
        /*
         * 场景用**和演示页同一套**解析（模板库 × 当前方案），不用 sceneMatchSupport（读 iot_scene）。
         *
         * 原因：iot_scene 存的是「已实例化到某个方案」的场景，库里那 10 条全是「·三居」的。
         * 两居方案因为虚拟设备 entityId 重名，会误匹配到这些三居场景 ——
         * 客户在两居的分享页上看到「回家模式·三居」，一眼就觉得不专业。
         * 换成模板解析后，两居也能看到标准的 12 个场景，名字干净。
         */
        vo.setScenes(toSceneVOsFromPlan(planDesignerService.getPlanScenes(plan)));
        // 册子内部自己走 getForShare 剥离价格；这里再对**文案**洗一遍金额
        boolean allowPrice = !Boolean.FALSE.equals(share.getAllowPrice());
        vo.setDoc(docForShare(share.getPlanId(), allowPrice));
        return vo;
    }

    /**
     * 分享用的册子
     *
     * <p>{@code getForShare} 只保证 {@code quoteData} 里没有金额，管不到<b>文案</b>。
     * 此前实测发现报价页的 bullets 里直接写着「应付合计 ￥5246.00」——
     * 那是初稿生成时把金额写进文案留下的，客户打开链接就看见了。
     *
     * <p>已经改掉生成逻辑，但**存量的册子还在库里**，门店也可能手写「预算 3 万」进正文。
     * 所以出口这里再做一道清洗，宁可把一句正常的话洗得别扭，也不能把价格发出去。
     *
     * <p>只匹配带货币符号或「元」的数字：裸数字不能动 ——
     * 「6 个空间」「14 个点位」「81.4 ㎡」都会被打成「（面议）」。
     */
    /**
     * 分享用的册子
     *
     * @param allowPrice 是否展示报价。false 时把价格也从**文案**里洗掉
     *                   （报价页的 bullets 里可能直接写着「应付合计 ￥5246.00」）
     *
     * <p>讲解稿（narration）**永远置空**：那是给销售念的话术，客户不该看到。
     */
    private PlanDocRespVO docForShare(Long planId, boolean allowPrice) {
        PlanDocRespVO doc = planDocService.getForShare(planId, !allowPrice);
        if (doc == null) {
            return null;
        }
        if (!allowPrice) {
            for (PlanDocRespVO.PageVO page : doc.getPages()) {
                page.setHeading(maskMoney(page.getHeading()));
                page.setSubtitle(maskMoney(page.getSubtitle()));
                page.setBody(maskMoney(page.getBody()));
                page.setQuote(maskMoney(page.getQuote()));
                if (page.getBullets() != null) {
                    List<String> masked = new ArrayList<>(page.getBullets().size());
                    for (String bullet : page.getBullets()) {
                        masked.add(maskMoney(bullet));
                    }
                    page.setBullets(masked);
                }
            }
        }
        // 讲解稿是给销售念的，客户不该看到，也不该多传一份话术出去
        for (PlanDocRespVO.PageVO page : doc.getPages()) {
            page.setNarration(null);
        }
        return doc;
    }

    private String maskMoney(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        return MONEY_PATTERN.matcher(text).replaceAll("（面议）");
    }

    // ==================== 家具归属 ====================

    /**
     * 给每间房回填家具件数
     *
     * <p>只读计算，不改库：家具 JSON 没有 room_id，必须按坐标投到房间多边形里
     * （见 {@link FurnitureRoomAssigner}）。放在分享出口算一次，
     * 演示册 PPTX 直接读 VO 上的字段，不再自己解析一遍家具数组 ——
     * 两个出口各算一套迟早出现「封面 37 件、清单合计 35 件」。
     */
    private void assignFurnitureRooms(PlanDesignerRespVO plan) {
        if (plan == null || plan.getFloorplans() == null) {
            return;
        }
        for (PlanDesignerRespVO.FloorplanVO floorplan : plan.getFloorplans()) {
            if (floorplan == null) {
                continue;
            }
            FurnitureRoomAssigner.Summary summary = FurnitureRoomAssigner.assign(floorplan);
            if (summary.getUnassigned() > 0) {
                log.info("[assignFurnitureRooms] 家具未归属 floorplanId={} total={} unassigned={}",
                        floorplan.getId(), summary.getTotal(), summary.getUnassigned());
            }
        }
    }

    // ==================== 裁剪 ====================

    /**
     * 剥掉所有价格与内部备注
     *
     * <p><b>改 {@link PlanDesignerRespVO} 加字段时，必须回头看一眼这里</b> ——
     * 新加的敏感字段不会自动被剥，只会悄悄泄漏出去。
     *
     * <p>客户看到的是「装了什么、装在哪、点了会怎样」，
     * 不该看到「这套赚多少」。报价是另一份对外单据的事。
     */
    /**
     * 清洗给客户的数据
     *
     * @param allowPrice 是否展示报价。false 时连售价一起剥（只给方案）；
     *                   true 时保留售价 —— **客户要的就是报价单，没有金额的方案等于白给**
     *
     * <p>无论开关如何，`remark`（点位备注）**永远剥掉**：
     * 那里常写「走线改左侧，加 200」这类内部沟通，给客户看是事故。
     */
    private void stripPrices(PlanDesignerRespVO plan, boolean allowPrice) {
        /*
         * 客户姓名、方案编号一律不给。
         *
         * 这条接口是免登录的：链接被转发到业主群/中介群，
         * 「张伟 + 大锅小区 3 栋」就是一条能被拿去打电话的个人信息。
         * 页面本身不需要这两个字段（2D/3D 都不用），名字和小区留着客户认自己家就够了。
         */
        plan.setCustomerName(null);
        plan.setPlanNo(null);
        if (!allowPrice) {
            plan.setDiscount(null);
        }
        // 未放置的房间/点位是设计器侧栏用的堆料区，客户用不上，清掉也省带宽
        plan.getUnplacedRooms().clear();
        plan.getUnplacedItems().clear();
        for (PlanDesignerRespVO.FloorplanVO floorplan : plan.getFloorplans()) {
            /*
             * designer_json 是免登录下发的「整份设计器原文」，里面除了几何，
             * 还有 prices(单价)/comments(批注)/measures(测量备注)，name 也常被写成
             * 「张总-大锅小区3栋-2801」—— 和上面刚剥掉的 customerName 是同一份信息。
             * 不能置 null（客户页要靠它渲染 3D），只能按白名单裁剪。
             */
            floorplan.setDesignerJson(DesignerJsonSanitizer.sanitize(floorplan.getDesignerJson()));
            // 裁剪后必须重算：裁剪失败返回 null 时，不能让 hasDesigner 还停在 true（见 toFloorplanVO 注释）
            floorplan.setHasDesigner(floorplan.getDesignerJson() != null && !floorplan.getDesignerJson().isEmpty());
            /*
             * furniture_json 是独立于 designer_json 的另一份家具清单（导入时整段数组原样存档）。
             * designer_json 那条已经按白名单裁到家具项级别，这条以前是原样下发的 ——
             * 两条通道必须同一套白名单，否则设计器以后给家具加个 price / comment，
             * 就会从 furniture_json 这条路漏到免登录页。
             */
            floorplan.setFurnitureJson(DesignerJsonSanitizer.stripFurnitureArray(floorplan.getFurnitureJson()));
            for (PlanDesignerRespVO.ItemVO item : floorplan.getItems()) {
                if (!allowPrice) {
                    item.setOriginPrice(null);
                    item.setFinalPrice(null);
                    item.setAmount(null);
                }
                // 内部沟通永远不给客户看
                item.setRemark(null);
            }
        }
    }

    // ==================== 图标 ====================

    /**
     * 给分享点位解析出可直接 {@code <img src>} 的图标地址。
     *
     * <p>客户页免登录，不会加载图标库接口（防 401），所以自定义上传的产品图标
     * 必须在服务端就解析成 URL / base64 SVG 下发，不能只给一个 iconKey。
     * 图标只是装饰：整段 try-catch 兜底，查不到或异常都不影响分享数据其它字段。
     *
     * <p>一次拿全（图标库 + 产品各一次批量查询），不循环查库。
     * 所有查询都走各自 Mapper，由 TenantLineInnerInterceptor 自动补 tenant_id
     * （图标、产品都继承 TenantBaseDO），不手写 tenant、不 @TenantIgnore。
     */
    private void fillItemIcons(PlanDesignerRespVO plan) {
        try {
            // 1. 收集所有户型图下的点位（floorplans / items 可能为 null）
            List<PlanDesignerRespVO.ItemVO> items = new ArrayList<>();
            if (plan.getFloorplans() != null) {
                for (PlanDesignerRespVO.FloorplanVO floorplan : plan.getFloorplans()) {
                    if (floorplan.getItems() != null) {
                        items.addAll(floorplan.getItems());
                    }
                }
            }
            if (items.isEmpty()) {
                return;
            }

            // 2. 一次性取全部启用图标，按 iconKey / id 建索引
            List<PointIconDO> icons = pointIconMapper.selectEnabledList(null);
            Map<String, PointIconDO> byKey = new HashMap<>();
            Map<Long, PointIconDO> byId = new HashMap<>();
            if (icons != null) {
                for (PointIconDO icon : icons) {
                    if (icon.getIconKey() != null) {
                        byKey.put(icon.getIconKey(), icon);
                    }
                    byId.put(icon.getId(), icon);
                }
            }

            // 3. 收集非空 productId，一次批量查产品 → productId → pointIconId
            List<Long> productIds = new ArrayList<>();
            for (PlanDesignerRespVO.ItemVO item : items) {
                if (item.getProductId() != null) {
                    productIds.add(item.getProductId());
                }
            }
            Map<Long, Long> productIconId = new HashMap<>();
            if (!productIds.isEmpty()) {
                List<ProductDO> products = productMapper.selectByIds(productIds);
                if (products != null) {
                    for (ProductDO product : products) {
                        if (product.getPointIconId() != null) {
                            productIconId.put(product.getId(), product.getPointIconId());
                        }
                    }
                }
            }

            // 4. 逐点按优先级解析出目标图标
            for (PlanDesignerRespVO.ItemVO item : items) {
                String iconKey = item.getIconKey();
                boolean keyBlank = iconKey == null || iconKey.isEmpty();
                if (!keyBlank && iconKey.contains(":")) {
                    // iconify（如 mdi:ceiling-light）：前端离线子集自己渲染，保留 iconKey 即可
                    continue;
                }
                PointIconDO target;
                if (!keyBlank) {
                    target = byKey.get(iconKey);
                } else {
                    // 存量点位没回填 iconKey：改用产品的 pointIconId 反查
                    Long iconId = item.getProductId() == null ? null : productIconId.get(item.getProductId());
                    target = iconId == null ? null : byId.get(iconId);
                }
                if (target == null) {
                    continue;
                }
                // 5. 命中后下发可直接 <img src> 的地址
                if (target.getImageUrl() != null && !target.getImageUrl().isEmpty()) {
                    item.setIconUrl(target.getImageUrl());
                } else if (target.getSvgContent() != null && target.getSvgContent().startsWith("<svg")) {
                    // base64（不是 URLEncoder）：后者把空格编成 '+' 会让 SVG 破图
                    item.setIconUrl("data:image/svg+xml;base64," + Base64.getEncoder()
                            .encodeToString(target.getSvgContent().getBytes(StandardCharsets.UTF_8)));
                }
                // 原本 iconKey 为空时回填，前端也能走离线兜底
                if (keyBlank && target.getIconKey() != null) {
                    item.setIconKey(target.getIconKey());
                }
            }
        } catch (Exception e) {
            // 图标只是装饰：异常不能让客户分享页打不开
            log.warn("[fillItemIcons] 分享点位图标解析失败，planId={}", plan.getPlanId(), e);
        }
    }

    // ==================== 场景 ====================

    /** 把「模板解析」的结果转成分享页 VO（字段名与前端已有契约保持一致） */
    private List<PlanSharePublicRespVO.SceneVO> toSceneVOsFromPlan(
            List<PlanSceneRespVO> scenes) {
        List<PlanSharePublicRespVO.SceneVO> result = new ArrayList<>();
        if (scenes == null) {
            return result;
        }
        for (PlanSceneRespVO scene : scenes) {
            PlanSharePublicRespVO.SceneVO vo = new PlanSharePublicRespVO.SceneVO();
            vo.setId(scene.getId());
            vo.setName(scene.getName());
            vo.setCategory(scene.getCategory());
            vo.setDescription(scene.getDescription());
            vo.setMatchedActions(scene.getMatchedActions());
            vo.setTotalActions(scene.getTotalActions());
            List<PlanSharePublicRespVO.ActionVO> actions = new ArrayList<>();
            for (PlanSceneRespVO.Action action : scene.getActions()) {
                PlanSharePublicRespVO.ActionVO actionVO = new PlanSharePublicRespVO.ActionVO();
                actionVO.setEntityId(action.getEntityId());
                actionVO.setDomain(action.getDomain());
                actionVO.setService(action.getService());
                actionVO.setDelayMs(action.getDelayMs());
                actionVO.setData(action.getData() == null ? new LinkedHashMap<>() : action.getData());
                actions.add(actionVO);
            }
            vo.setActions(actions);
            result.add(vo);
        }
        return result;
    }

    /** 把中立的匹配结果转成分享页 VO（字段名与前端已有契约保持一致） */
    private List<PlanSharePublicRespVO.SceneVO> toSceneVOs(List<PlanSceneMatchSupport.MatchedScene> matched) {
        List<PlanSharePublicRespVO.SceneVO> result = new ArrayList<>();
        for (PlanSceneMatchSupport.MatchedScene scene : matched) {
            PlanSharePublicRespVO.SceneVO vo = new PlanSharePublicRespVO.SceneVO();
            vo.setId(scene.id());
            vo.setName(scene.name());
            vo.setCategory(scene.category());
            vo.setDescription(scene.description());
            vo.setMatchedActions(scene.matchedActions());
            vo.setTotalActions(scene.totalActions());
            List<PlanSharePublicRespVO.ActionVO> actions = new ArrayList<>();
            for (PlanSceneMatchSupport.MatchedAction action : scene.actions()) {
                PlanSharePublicRespVO.ActionVO actionVO = new PlanSharePublicRespVO.ActionVO();
                actionVO.setEntityId(action.entityId());
                actionVO.setDomain(action.domain());
                actionVO.setService(action.service());
                actionVO.setDelayMs(action.delayMs());
                actionVO.setData(action.data() == null ? new LinkedHashMap<>() : action.data());
                actions.add(actionVO);
            }
            vo.setActions(actions);
            result.add(vo);
        }
        return result;
    }
}
