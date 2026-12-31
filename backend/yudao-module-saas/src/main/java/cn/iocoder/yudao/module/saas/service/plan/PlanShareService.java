/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareCreateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSharePublicRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareRespVO;

import java.util.List;

/**
 * 方案客户分享 Service
 *
 * <p>职责只有两件：<b>发链接</b>与<b>凭链接换数据</b>。
 * 后者是免登录接口，安全边界全部压在 token 上，因此：
 * <ul>
 *   <li>token 用 SecureRandom 生成，不是 id 的变形（能猜出来的链接等于没有鉴权）</li>
 *   <li>返回数据必须经过剥离价格（{@link PlanSharePublicRespVO} 的注释里写了为什么）</li>
 *   <li>撤销立即生效，不是「软删了但缓存还能读」</li>
 * </ul>
 */
public interface PlanShareService {

    /** 为方案生成一条分享链接（同一方案可以有多条，有效期互不影响） */
    PlanShareRespVO create(PlanShareCreateReqVO reqVO);

    /** 某方案下的全部分享记录（含已撤销的，便于追溯） */
    List<PlanShareRespVO> listByPlanId(Long planId);

    /** 撤销：链接立刻失效，记录保留 */
    void revoke(Long id);

    /**
     * 凭 token 取分享页数据（免登录）
     *
     * @param token 分享令牌
     * @return 已剥离价格、只含本方案能演示的场景
     */
    PlanSharePublicRespVO getPublicData(String token);

    /**
     * 分享页的设备控制（免登录，用 token 授权）
     */
    cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemControlRespVO controlByToken(
            String token,
            cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemControlReqVO reqVO);
}
