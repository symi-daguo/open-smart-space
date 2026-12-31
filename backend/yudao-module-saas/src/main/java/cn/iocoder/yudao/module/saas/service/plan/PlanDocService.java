/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDocRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDocSaveReqVO;

import java.util.List;

/**
 * 方案交付册
 *
 * <p>一套方案一本册子：结构（页型 + 页序）+ 可编辑文案 + 主题 + 版本 + 校对版本。
 * 数据页（空间 / 场景 / 设备 / 户型）的正文不存库，读取时实时装配。
 */
public interface PlanDocService {

    /**
     * 页型配图列表
     */
    java.util.List<cn.iocoder.yudao.module.saas.dal.dataobject.plan.DocPageImageDO> listPageImages();

    /**
     * 保存页型配图（同页型覆盖）
     */
    void savePageImage(cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDocPageImageSaveReqVO reqVO);

    /**
     * 取册子
     *
     * <p>没有就<b>自动生成一份初稿</b>并落库 —— 让用户先点「新建册子」再等生成，
     * 中间多一步且没意义。打开就该看到东西。
     */
    PlanDocRespVO getByPlanId(Long planId);

    /**
     * 重新生成初稿（保留主题，页序与启停状态按当前数据重排）
     *
     * <p>什么时候用：方案大改之后（加了一个房间、重排了点位），
     * 原来的文案已经不匹配了。重新生成会覆盖手改的文案，所以前端必须二次确认。
     */
    PlanDocRespVO regenerate(Long planId);

    /** 保存文案与主题；内容有变化时版本号 +1（校对状态随之失效） */
    void save(PlanDocSaveReqVO reqVO);

    /** 标记「这一版已逐页校对」 */
    void review(Long planId);

    /**
     * 客户分享用的册子（价格一律剥掉）
     *
     * <p>独立入口而不是给 {@link #getByPlanId} 加参数：加参数的话，
     * 以后任何一处误传 true 就把单价发给客户了，而且不会报错。
     */
    PlanDocRespVO getForShare(Long planId);

    /**
     * 分享用的册子
     *
     * @param stripPrice 是否剥离报价。false 时保留售价（客户要的就是报价单）
     */
    PlanDocRespVO getForShare(Long planId, boolean stripPrice);

    /** 页面清单（前端渲染与 PDF 共用同一份页序） */
    List<PlanDocRespVO.PageVO> pagesOf(PlanDocRespVO doc);
}
