/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.mkt;

import cn.iocoder.yudao.module.saas.controller.admin.mkt.vo.GameVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.mkt.GameActivityDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.mkt.GameDrawDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.mkt.GamePrizeDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.mkt.GameUserDO;

import java.util.List;
import java.util.Map;

/**
 * 签到 / 抽奖 Service
 *
 * <p>玩法：签到得积分与抽奖次数，抽奖消耗次数（可再消耗积分）。
 * 奖品图标一律用自绘 SVG 存库，不使用任何第三方图片素材。
 */
public interface GameService {

    // ==================== 活动 ====================

    Long createActivity(GameVO.ActivitySave reqVO);

    void updateActivity(GameVO.ActivitySave reqVO);

    void deleteActivity(Long id);

    List<GameActivityDO> getActivityList();

    GameActivityDO getActivity(Long id);

    /** 开始 / 结束活动 */
    void updateStatus(Long id, Integer status);

    // ==================== 奖品 ====================

    Long createPrize(GameVO.PrizeSave reqVO);

    void updatePrize(GameVO.PrizeSave reqVO);

    void deletePrize(Long id);

    List<GamePrizeDO> getPrizeList(Long activityId);

    // ==================== H5 ====================

    /** 签到：一天一次，连签有加成 */
    GameVO.SignResp signIn(GameVO.SignReq reqVO);

    /** 抽奖：按权重轮盘，扣次数与积分，扣奖品库存 */
    GameVO.DrawResp draw(GameVO.DrawReq reqVO);

    /** 我的状态：积分、次数、今天签没签、近期中奖记录 */
    Map<String, Object> getMyState(Long activityId, String openid);

    /**
     * 公开：活动基本信息 + 奖品列表（转盘渲染用，不含概率）
     *
     * <p>必须带 tenantId：这个接口是匿名的，没有登录态就没有租户上下文，
     * 而活动查询走的是带租户条件的 mapper，不带租户会查不到（表现为「活动不存在」）。
     */
    Map<String, Object> getPublicActivity(Long activityId, Long tenantId);

    List<GameDrawDO> getDrawList(Long activityId, int limit);
}
