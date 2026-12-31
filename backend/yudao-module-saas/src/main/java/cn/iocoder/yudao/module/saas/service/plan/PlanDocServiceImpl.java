/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDocRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDocSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.DocPageImageDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDocDO;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.DocPageImageMapper;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDocPageImageSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanDocMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_DOC_PAGE_IMAGE_TYPE_INVALID;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_DOC_VERSION_CONFLICT;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NOT_EXISTS;

/**
 * 方案交付册实现
 *
 * <p>两条铁律：
 * <ol>
 *   <li><b>数据页内容不落库</b>。存进去就要人手动同步，忘了册子就和图纸对不上，且不报错。</li>
 *   <li><b>分享出口单独一个方法</b>。给 {@code getByPlanId} 加个 boolean 参数，
 *       以后任何一处误传就把单价发出去了 —— 这种错不会报错，只会变成一次事故。</li>
 * </ol>
 */
@Slf4j
@Service
public class PlanDocServiceImpl implements PlanDocService {

    /** 主题默认值 */
    private static final String DEFAULT_THEME = PlanDocTheme.DEFAULT_KEY;

    @Resource
    private DocPageImageMapper docPageImageMapper;

    @Resource
    private PlanDocMapper planDocMapper;
    @Resource
    private PlanMapper planMapper;
    @Resource
    private PlanDesignerService planDesignerService;
    @Resource
    private PlanSceneMatchSupport sceneMatchSupport;
    @Resource
    private PlanDocGenerator generator;
    @Resource
    private PlanDocAssembler assembler;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PlanDocRespVO getByPlanId(Long planId) {
        PlanDocDO doc = planDocMapper.selectByPlanId(planId);
        if (doc == null) {
            doc = createDraft(planId);
        }
        return assemble(doc, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PlanDocRespVO regenerate(Long planId) {
        PlanDocDO exist = planDocMapper.selectByPlanId(planId);
        if (exist == null) {
            return assemble(createDraft(planId), false);
        }
        PlanDesignerRespVO plan = planDesignerService.getDesignerData(planId);
        PlanDO planDO = planMapper.selectById(planId);
        List<PlanSceneMatchSupport.MatchedScene> scenes = matchScenes(plan);
        List<PlanDocRespVO.PageVO> pages = generator.draft(plan, scenes, planDO);

        exist.setPages(toStoredJson(pages));
        exist.setVersionNo(nz(exist.getVersionNo()) + 1);
        // 重新生成必然覆盖手改内容，校对状态一并失效 —— 不失效的话
        // 用户会以为还是「刚校对过的那一版」
        exist.setReviewedVersion(0);
        planDocMapper.updateById(exist);
        return assemble(exist, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void save(PlanDocSaveReqVO reqVO) {
        Long planId = reqVO.getPlanId();
        PlanDocDO doc = planDocMapper.selectByPlanId(planId);
        if (doc == null) {
            doc = createDraft(planId);
        }
        List<PlanDocRespVO.PageVO> sanitized = sanitize(reqVO.getPages());
        String json = toStoredJson(sanitized);
        boolean changed = !json.equals(doc.getPages());
        if (reqVO.getTheme() != null && !reqVO.getTheme().isBlank()) {
            changed = changed || !reqVO.getTheme().equals(doc.getTheme());
            doc.setTheme(reqVO.getTheme().trim().toUpperCase());
        }
        if (!changed) {
            return;
        }
        /*
         * 带版本条件更新，防「后写的覆盖先写的」。
         *
         * 原来的写法是「读出来 → 内存 +1 → updateById」，两个标签页同时改不同页时：
         * A 读到 versionNo=5、B 也读到 5，A 先写 6，B 再把 A 的 pages 整段覆盖成自己的，
         * 版本号也停在 6 —— 门店改了五页，最后只剩一页生效，而且没有任何提示。
         *
         * 这里把「版本号还是不是读到的那个」作为更新条件：不等就是有人抢先保存了，
         * 直接报冲突让前端重读，而不是悄悄吃掉别人的修改。
         */
        int expectVersion = nz(doc.getVersionNo());
        /*
         * 用 update(entity, wrapper) 而不是 update(null, updateWrapper.set(...))：
         * pages 是 jsonb 列，值要靠 DO 字段上的 JsonbTypeHandler 转。
         * UpdateWrapper.set() 直接传 String，PG 会报
         * `column "pages" is of type jsonb but expression is of type character varying`。
         */
        PlanDocDO updating = new PlanDocDO();
        updating.setPages(json);
        updating.setVersionNo(expectVersion + 1);
        updating.setTheme(doc.getTheme());
        updating.setUpdater(loginUserName());
        LambdaQueryWrapper<PlanDocDO> where = new LambdaQueryWrapper<PlanDocDO>()
                .eq(PlanDocDO::getId, doc.getId())
                .eq(PlanDocDO::getVersionNo, expectVersion);
        if (planDocMapper.update(updating, where) == 0) {
            throw exception(PLAN_DOC_VERSION_CONFLICT);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void review(Long planId) {
        PlanDocDO doc = planDocMapper.selectByPlanId(planId);
        if (doc == null) {
            throw exception(PLAN_NOT_EXISTS);
        }
        doc.setReviewedVersion(nz(doc.getVersionNo()));
        doc.setUpdater(loginUserName());
        planDocMapper.updateById(doc);
    }

    @Override
    public PlanDocRespVO getForShare(Long planId) {
        return getForShare(planId, true);
    }

    @Override
    public PlanDocRespVO getForShare(Long planId, boolean stripPrice) {
        PlanDocDO doc = planDocMapper.selectByPlanId(planId);
        if (doc == null) {
            return null;
        }
        return assemble(doc, stripPrice, true);
    }

    @Override
    public List<PlanDocRespVO.PageVO> pagesOf(PlanDocRespVO doc) {
        return doc == null ? new ArrayList<>() : doc.getPages();
    }

    // ==================== 内部 ====================

    private PlanDocDO createDraft(Long planId) {
        PlanDesignerRespVO plan = planDesignerService.getDesignerData(planId);
        PlanDO planDO = planMapper.selectById(planId);
        List<PlanSceneMatchSupport.MatchedScene> scenes = matchScenes(plan);
        List<PlanDocRespVO.PageVO> pages = generator.draft(plan, scenes, planDO);

        PlanDocDO doc = new PlanDocDO();
        doc.setPlanId(planId);
        doc.setTheme(DEFAULT_THEME);
        doc.setVersionNo(1);
        doc.setReviewedVersion(0);
        doc.setPages(toStoredJson(pages));
        doc.setCreator(loginUserName());
        doc.setUpdater(loginUserName());
        planDocMapper.insert(doc);
        log.info("[plan-doc] 方案 {} 自动生成交付册初稿，{} 页", planId, pages.size());
        return doc;
    }

    /** 读取时补数据页内容；分享模式下金额一律不出现 */
    private PlanDocRespVO assemble(PlanDocDO doc, boolean stripPrice) {
        return assemble(doc, stripPrice, false);
    }

    /**
     * @param publicAccess 分享页访问（客户未登录）
     *
     * <p><b>为什么需要这个开关</b>：分享链路 getPublicData → build → getForShare → assemble
     * 最后取方案数据时用的是 {@code getDesignerData}，它内部有 {@code validatePlanAccess}
     * （{@code DeptScopeUtils.assertSameDept}）。客户没有登录态、没有部门，
     * 直接抛 PLAN_NO_PERMISSION「无权操作其他门店的方案」——
     * 实测：不带 Authorization 调 /saas/plan/share/public/{token} 返回 1100003008，
     * 带上设计师的 token 才 code=0。等于分享链接只有设计师自己能打开。
     *
     * <p>分享走 {@code getPublicDesignerData}：它只校验方案存在，不校验部门。
     * token 已经限定了「允许看这一份」，不需要再叠一层部门校验。
     */
    private PlanDocRespVO assemble(PlanDocDO doc, boolean stripPrice, boolean publicAccess) {
        List<PlanDocRespVO.PageVO> pages = fromStoredJson(doc.getPages());
        PlanDesignerRespVO plan = publicAccess
                ? planDesignerService.getPublicDesignerData(doc.getPlanId())
                : planDesignerService.getDesignerData(doc.getPlanId());
        PlanDO planDO = planMapper.selectById(doc.getPlanId());
        assembler.fill(pages, plan, matchScenes(plan), planDO, stripPrice);

        PlanDocRespVO vo = new PlanDocRespVO();
        vo.setPlanId(doc.getPlanId());
        vo.setTheme(doc.getTheme());
        vo.setThemeDetail(toThemeVO(doc.getTheme()));
        vo.setVersionNo(doc.getVersionNo());
        vo.setReviewedVersion(doc.getReviewedVersion());
        vo.setReviewed(nz(doc.getReviewedVersion()) == nz(doc.getVersionNo()));
        vo.setPages(pages);
        return vo;
    }

    private List<PlanSceneMatchSupport.MatchedScene> matchScenes(PlanDesignerRespVO plan) {
        return sceneMatchSupport.matchScenes(sceneMatchSupport.entityItemMap(plan));
    }

    private PlanDocRespVO.ThemeVO toThemeVO(String key) {
        PlanDocTheme.Theme theme = PlanDocTheme.of(key);
        PlanDocRespVO.ThemeVO vo = new PlanDocRespVO.ThemeVO();
        vo.setKey(theme.key());
        vo.setName(theme.name());
        vo.setDesc(theme.desc());
        vo.setBg(theme.bg());
        vo.setSurface(theme.surface());
        vo.setText(theme.text());
        vo.setSub(theme.sub());
        vo.setAccent(theme.accent());
        vo.setDark(theme.dark());
        return vo;
    }

    /**
     * 清洗前端的页数据
     *
     * <p>数据页只保留标题与启停，正文一律从输入里剥掉 —— 前端传什么都不采用。
     * 这层校验必须在服务端：前端不传只是约定，改了前端就绕过去了。
     */
    private List<PlanDocRespVO.PageVO> sanitize(List<PlanDocRespVO.PageVO> input) {
        List<PlanDocRespVO.PageVO> result = new ArrayList<>();
        if (input == null) {
            return result;
        }
        for (PlanDocRespVO.PageVO page : input) {
            if (page == null || !PlanDocPageType.isValid(page.getType())) {
                continue;
            }
            PlanDocRespVO.PageVO clean = new PlanDocRespVO.PageVO();
            clean.setType(page.getType());
            clean.setLabel(PlanDocPageType.label(page.getType()));
            clean.setHeading(truncate(page.getHeading(), 200));
            clean.setEnabled(page.getEnabled() == null ? Boolean.TRUE : page.getEnabled());
            boolean editable = !PlanDocPageType.isDataPage(page.getType());
            clean.setEditable(editable);
            if (editable) {
                clean.setSubtitle(truncate(page.getSubtitle(), 200));
                clean.setBody(truncate(page.getBody(), 8000));
                clean.setQuote(truncate(page.getQuote(), 400));
                clean.setNarration(truncate(page.getNarration(), 8000));
                List<String> bullets = new ArrayList<>();
                if (page.getBullets() != null) {
                    for (String bullet : page.getBullets()) {
                        if (bullet != null && !bullet.isBlank()) {
                            bullets.add(truncate(bullet, 300));
                        }
                        if (bullets.size() >= 8) {
                            break;
                        }
                    }
                }
                clean.setBullets(bullets);
            } else {
                /*
                 * 数据页的说明文案不接受用户输入（数据页本来就不可编辑）
                 *
                 * 这里置空、读取时按页型补（见 PlanDocAssembler#fill）——
                 * 好处是文案只有一份来源（PlanDocPageType），库里不会存过期副本；
                 * 代价是库里这几页的 subtitle/body 是 null，属于预期。
                 */
                clean.setSubtitle(null);
            }
            result.add(clean);
        }
        return result;
    }

    /** 落库前清掉数据字段：避免把实时数据写死进库 */
    private String toStoredJson(List<PlanDocRespVO.PageVO> pages) {
        List<PlanDocRespVO.PageVO> copy = new ArrayList<>();
        for (PlanDocRespVO.PageVO page : pages) {
            PlanDocRespVO.PageVO stored = new PlanDocRespVO.PageVO();
            stored.setType(page.getType());
            stored.setLabel(page.getLabel());
            stored.setHeading(page.getHeading());
            stored.setSubtitle(page.getSubtitle());
            stored.setBody(page.getBody());
            stored.setBullets(page.getBullets() == null ? new ArrayList<>() : page.getBullets());
            stored.setQuote(page.getQuote());
            stored.setNarration(page.getNarration());
            stored.setEnabled(page.getEnabled());
            stored.setEditable(page.getEditable());
            copy.add(stored);
        }
        return JsonUtils.toJsonString(copy);
    }

    private List<PlanDocRespVO.PageVO> fromStoredJson(String json) {
        List<PlanDocRespVO.PageVO> pages = new ArrayList<>();
        if (json == null || json.isBlank()) {
            return pages;
        }
        try {
            List<PlanDocRespVO.PageVO> parsed = JsonUtils.parseArray(json, PlanDocRespVO.PageVO.class);
            if (parsed != null) {
                pages = parsed;
            }
        } catch (RuntimeException e) {
            // 脏数据不能让整页打不开：退回空列表，前端会提示重新生成
            log.warn("[plan-doc] pages JSON 解析失败，按空处理：{}", e.getMessage());
        }
        return pages;
    }

    private String loginUserName() {
        String nickname = SecurityFrameworkUtils.getLoginUserNickname();
        return nickname == null ? "system" : nickname;
    }

    private static String truncate(String text, int max) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    private static int nz(Integer value) {
        return value == null ? 0 : value;
    }
    // ==================== 页型配图 ====================

    @Override
    public List<DocPageImageDO> listPageImages() {
        return docPageImageMapper.selectList();
    }

    /**
     * 保存页型配图
     *
     * <p>同一个页型只留一张：先按 pageType 查，有就更新 URL，没有才插 ——
     * 直接 insert 会撞唯一索引（uk_doc_page_image），而报错信息是数据库级的，门店看不懂。
     *
     * <p>传空串表示清掉这个页型的配图（回到无图版式），不是「更新成空字符串」。
     */
    /**
     * 允许配图的页型
     *
     * <p>白名单不是「写死」而是「防脏数据」：前端传错一个字（"Overview" / "overview "），
     * 库里就多一条永远匹配不上的记录，册子照旧没图，而门店以为已经配过了。
     *
     * <p>不含 floorplan（主体是客户户型图，页内已渲染）。
     *
     * <p>cover 必须在白名单里：doc-page-image-defaults.sql 给封面配了模板图，
     * PlanDocAssembler 装配时直接读表、不走白名单，所以封面能显示；
     * 但门店在管理端点「换/清封面图」时 savePageImage 会校验白名单 ——
     * 少了 cover 就变成「能看不能换」的死数据。此前补上。
     */
    private static final java.util.Set<String> PAGE_IMAGE_TYPES = java.util.Set.of(
            "cover", "overview", "needs", "spaces", "scenes", "devices", "quote", "delivery");

    @Override
    public void savePageImage(PlanDocPageImageSaveReqVO reqVO) {
        if (!PAGE_IMAGE_TYPES.contains(reqVO.getPageType())) {
            throw exception(PLAN_DOC_PAGE_IMAGE_TYPE_INVALID, reqVO.getPageType());
        }
        DocPageImageDO existing = docPageImageMapper.selectOne(
                DocPageImageDO::getPageType, reqVO.getPageType());
        boolean clear = reqVO.getImageUrl() == null || reqVO.getImageUrl().isBlank();
        if (existing == null) {
            if (clear) {
                return;
            }
            DocPageImageDO create = new DocPageImageDO();
            create.setPageType(reqVO.getPageType());
            create.setImageUrl(reqVO.getImageUrl());
            docPageImageMapper.insert(create);
            return;
        }
        if (clear) {
            docPageImageMapper.deleteById(existing.getId());
            return;
        }
        existing.setImageUrl(reqVO.getImageUrl());
        docPageImageMapper.updateById(existing);
    }

}
