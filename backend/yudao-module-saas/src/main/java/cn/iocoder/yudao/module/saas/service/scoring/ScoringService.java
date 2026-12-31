/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.scoring;

import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoreSubmitReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoringEventRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoringEventSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoringResultRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoringSessionRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoringSessionSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.scoring.ScoreRecordDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.scoring.ScoringDrawDO;

import java.util.List;

/**
 * 导师评分 Service
 *
 * <p>业务取自 {@code docs/plan/主站导师打分小程序-完整工作流程图.md}，四条口径已定：
 * 本场扫码即到场、场次复用排课课次、有效票做机械清洗、0 票导师不进榜。
 */
public interface ScoringService {

    // ==================== 活动 ====================

    Long createEvent(ScoringEventSaveReqVO reqVO);

    void updateEvent(ScoringEventSaveReqVO reqVO);

    void deleteEvent(Long id);

    List<ScoringEventRespVO> getEventList();

    /** 活动开始：草稿/已结束 → 进行中 */
    void startEvent(Long id);

    // ==================== 场次 ====================

    Long createSession(ScoringSessionSaveReqVO reqVO);

    void updateSession(ScoringSessionSaveReqVO reqVO);

    void deleteSession(Long id);

    List<ScoringSessionRespVO> getSessionList(Long eventId);

    /**
     * 公开查场次（H5 打分页用）
     *
     * <p>扫码进来的页面没有登录态，只能拿到 sessionId。这里只回导师名、剩余秒数、状态，
     * 不回场次下的票数、参与者这些数据 —— 打分的人不需要看，也不该看。
     */
    ScoringSessionRespVO getPublicSession(Long sessionId, Long tenantId, String openid);

    /** 开启打分窗口：记开始时间，窗口长度取活动的 scoreSeconds */
    void openScoring(Long sessionId);

    /** 提前关闭打分（倒计时没到也可以手动关） */
    void closeScoring(Long sessionId);

    // ==================== 打分 ====================

    /** 小程序提交打分；窗口已关 / 已投过票都会被拒 */
    Long submitScore(ScoreSubmitReqVO reqVO);

    /** 后台作废一条打分（机械清洗之外的例外处理，需留原因） */
    void invalidateScore(Long recordId, String reason);

    List<ScoreRecordDO> getScoreList(Long sessionId);

    // ==================== 抽奖 ====================

    /** 从本场有效打分名单里随机开一位；未到场弃奖后可重新开 */
    ScoringDrawDO draw(Long sessionId, String prizeName);

    /** 确认到场（发奖）或未到场弃奖 */
    /**
     * 确认中奖人是否到场。
     *
     * @return 弃奖时返回「自动重新抽出」的新记录；到场或无法重抽时返回 null。
     *         对应流程图：未到场 → 自动弃奖 → 重新开奖
     */
    ScoringDrawDO confirmDraw(Long drawId, boolean arrived, String remark);

    /** 定时调用：把到点的场次自动关闭，有票的自动抽一次（流程图「自动关闭打分入口」→「自动现场抽奖」） */
    void autoCloseExpired();

    List<ScoringDrawDO> getDrawList(Long sessionId);

    /**
     * 大屏转盘用：本场候选人名单 + 最新中奖人。
     *
     * <p>为什么要单独一个方法：大屏页是免登录的独立页面（投在投影上，不可能带着后台会话），
     * 但它需要「候选人列表」来渲染转盘扇区，而 {@link #getDrawList} 只有中奖记录、拿不到候选人。
     * 只回昵称，不回 openid 与分数——大屏是给全场看的，暴露 openid 没有意义且有隐私风险。
     *
     * @param sessionId 场次编号
     * @param tenantId  租户编号（大屏链接里带过来；为空按 1 处理，与 H5 打分页一致）
     */
    java.util.Map<String, Object> getDrawScreen(Long sessionId, Long tenantId);


    // ==================== 结算 ====================

    /**
     * 结算整个活动：按讲师合并票 → 取基准 N（有票者最低票数）→ 剔除差额低分票 → 排名。
     * 可重复执行（重算覆盖上一次结果）。
     */
    List<ScoringResultRespVO> settle(Long eventId);

    List<ScoringResultRespVO> getResultList(Long eventId);
}
