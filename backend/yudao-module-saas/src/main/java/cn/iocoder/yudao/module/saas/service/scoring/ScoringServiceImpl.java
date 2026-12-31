/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.scoring;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoreSubmitReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoringEventRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoringEventSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoringResultRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoringSessionRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.scoring.vo.ScoringSessionSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduScheduleDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduTeacherDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.scoring.ScoreRecordDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.scoring.ScoringDrawDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.scoring.ScoringEventDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.scoring.ScoringResultDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.scoring.ScoringSessionDO;
import cn.iocoder.yudao.module.saas.dal.mysql.scoring.ScoreRecordMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.scoring.ScoringDrawMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.scoring.ScoringEventMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.scoring.ScoringResultMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.scoring.ScoringSessionMapper;
import cn.iocoder.yudao.module.saas.service.edu.schedule.EduScheduleService;
import cn.iocoder.yudao.module.saas.service.edu.teacher.EduTeacherService;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 导师评分 Service 实现
 *
 * <p><b>打分窗口为什么不用定时任务</b>：窗口是否关闭由
 * 「已显式关闭 或 现在超过 开始时间 + 窗口秒数」判断，读的时候现算。
 * 定时任务会在重启、时钟漂移、任务漏跑时留下不一致；现算永远只有一个答案。
 * 原文要求「永久关闭本场打分权限」，靠 score_close_time 落库 + 校验时取 max(显式关闭, 自动到时) 保证。
 */
@Service
@Validated
@Slf4j
public class ScoringServiceImpl implements ScoringService {

    private static final ErrorCode EVENT_NOT_EXISTS = new ErrorCode(1_003_008_001, "评分活动不存在");
    private static final ErrorCode SESSION_NOT_EXISTS = new ErrorCode(1_003_008_002, "评分场次不存在");
    private static final ErrorCode SCORING_NOT_OPEN = new ErrorCode(1_003_008_003, "本场打分已关闭，不能提交");
    private static final ErrorCode ALREADY_SCORED = new ErrorCode(1_003_008_004, "你在本场已经打过分了，一场一人一票");
    private static final ErrorCode RECORD_NOT_EXISTS = new ErrorCode(1_003_008_005, "打分记录不存在");
    private static final ErrorCode DRAW_NOT_EXISTS = new ErrorCode(1_003_008_006, "抽奖记录不存在");
    private static final ErrorCode NO_CANDIDATE = new ErrorCode(1_003_008_007, "本场还没有有效打分，无法开奖");
    private static final ErrorCode TEACHER_NOT_EXISTS = new ErrorCode(1_003_008_008, "讲师不存在");
    private static final ErrorCode TENANT_REQUIRED = new ErrorCode(1_003_008_009, "缺少租户标识：小程序扫码链接里应带 tenantId");
    private static final ErrorCode SCORING_NOT_STARTED = new ErrorCode(1_003_008_010,
            "本场打分还没开始：等讲师讲完、主持人在后台开启后才能打分");
    private static final ErrorCode SESSION_ALREADY_OPENED = new ErrorCode(1_003_008_011,
            "本场已经开启过打分，不能重复开启（重复开启会把倒计时重置）");
    private static final ErrorCode OTHER_SESSION_IN_PROGRESS = new ErrorCode(1_003_008_012,
            "第 {} 场还在打分，先把它关掉再开这一场");
    private static final ErrorCode PREV_SESSION_NOT_DONE = new ErrorCode(1_003_008_013,
            "第 {} 场还没结束，不能跳过它先开后面的场次");
    private static final ErrorCode SESSION_ALREADY_DRAWN = new ErrorCode(1_003_008_014,
            "本场不能开奖：打分还没关闭，或场次已结束");
    private static final ErrorCode DRAW_PENDING_EXISTS = new ErrorCode(1_003_008_017,
            "上一位中奖人还没确认到场，请先点「确认到场」或「未到场弃奖」再抽下一位");
    private static final ErrorCode ALL_WINNERS_DRAWN = new ErrorCode(1_003_008_016,
            "本场打分的人都已经中过奖了，没有可抽的候选人");
    private static final ErrorCode SCORE_DUPLICATE = new ErrorCode(1_003_008_015,
            "你已经为这位讲师打过分了，不能重复提交");

    private static final int EVENT_DRAFT = 0;
    private static final int EVENT_RUNNING = 1;
    private static final int EVENT_SETTLED = 3;

    private static final int SESSION_IDLE = 0;
    private static final int SESSION_SCORING = 1;
    private static final int SESSION_CLOSED = 2;
    private static final int SESSION_DRAWN = 3;

    private static final int RECORD_VALID = 0;
    private static final int RECORD_INVALID = 1;

    private static final int DRAW_PENDING = 0;
    private static final int DRAW_CONFIRMED = 1;
    private static final int DRAW_ABANDONED = 2;

    @Resource
    private ScoringEventMapper eventMapper;
    @Resource
    private ScoringSessionMapper sessionMapper;
    @Resource
    private ScoreRecordMapper recordMapper;
    @Resource
    private ScoringDrawMapper drawMapper;
    @Resource
    private ScoringResultMapper resultMapper;

    @Resource
    private TransactionTemplate transactionTemplate;

    @Resource
    private EduTeacherService teacherService;
    @Resource
    private EduScheduleService scheduleService;

    // ==================== 活动 ====================

    @Override
    public Long createEvent(ScoringEventSaveReqVO reqVO) {
        ScoringEventDO event = BeanUtils.toBean(reqVO, ScoringEventDO.class);
        event.setId(null);
        event.setStatus(EVENT_DRAFT);
        if (event.getScoreSeconds() == null || event.getScoreSeconds() <= 0) {
            event.setScoreSeconds(120);
        }
        eventMapper.insert(event);
        return event.getId();
    }

    @Override
    public void updateEvent(ScoringEventSaveReqVO reqVO) {
        validateEvent(reqVO.getId());
        ScoringEventDO update = BeanUtils.toBean(reqVO, ScoringEventDO.class);
        // 状态与结算结果只能由 start / settle 改，编辑表单不许覆盖
        update.setStatus(null);
        update.setBaseN(null);
        update.setSettleTime(null);
        eventMapper.updateById(update);
    }

    @Override
    public void deleteEvent(Long id) {
        validateEvent(id);
        eventMapper.deleteById(id);
    }

    @Override
    public List<ScoringEventRespVO> getEventList() {
        List<ScoringEventDO> events = eventMapper.selectListAll();
        if (events.isEmpty()) {
            return List.of();
        }
        List<ScoringEventRespVO> result = new ArrayList<>(events.size());
        for (ScoringEventDO e : events) {
            ScoringEventRespVO vo = BeanUtils.toBean(e, ScoringEventRespVO.class);
            List<ScoringSessionDO> sessions = sessionMapper.selectListByEvent(e.getId());
            vo.setSessionCount(sessions.size());
            int votes = 0;
            for (ScoringSessionDO s : sessions) {
                votes += countValidVotes(s.getId());
            }
            vo.setVoteCount(votes);
            result.add(vo);
        }
        return result;
    }

    @Override
    public void startEvent(Long id) {
        validateEvent(id);
        eventMapper.update(null, new LambdaUpdateWrapper<ScoringEventDO>()
                .set(ScoringEventDO::getStatus, EVENT_RUNNING)
                .eq(ScoringEventDO::getId, id));
    }

    // ==================== 场次 ====================

    @Override
    public Long createSession(ScoringSessionSaveReqVO reqVO) {
        validateEvent(reqVO.getEventId());

        ScoringSessionDO session = BeanUtils.toBean(reqVO, ScoringSessionDO.class);
        session.setId(null);
        session.setStatus(SESSION_IDLE);
        // 从排课带出讲师：选了课次就不该再让人手动挑一次讲师，容易挑错
        if (session.getScheduleId() != null && session.getTeacherId() == null) {
            EduScheduleDO schedule = scheduleService.getSchedule(session.getScheduleId());
            session.setTeacherId(schedule.getTeacherId());
        }
        // 讲师校验必须放在带出之后：先校验会让「只选课次不选讲师」的主流程直接报讲师不存在
        EduTeacherDO teacher = requireTeacher(session.getTeacherId());
        // 讲师名留快照：讲师改名或离职后，历史榜单仍显示当时的名字
        session.setTeacherName(teacher.getName());
        if (session.getSessionNo() == null) {
            List<ScoringSessionDO> exists = sessionMapper.selectListByEvent(reqVO.getEventId());
            session.setSessionNo(exists.size() + 1);
        }
        sessionMapper.insert(session);
        return session.getId();
    }

    @Override
    public void updateSession(ScoringSessionSaveReqVO reqVO) {
        validateSession(reqVO.getId());
        if (reqVO.getTeacherId() != null) {
            EduTeacherDO teacher = requireTeacher(reqVO.getTeacherId());
            ScoringSessionDO update = BeanUtils.toBean(reqVO, ScoringSessionDO.class);
            update.setTeacherName(teacher == null ? null : teacher.getName());
            update.setStatus(null);
            sessionMapper.updateById(update);
            return;
        }
        ScoringSessionDO update = BeanUtils.toBean(reqVO, ScoringSessionDO.class);
        update.setStatus(null);
        sessionMapper.updateById(update);
    }

    @Override
    public void deleteSession(Long id) {
        validateSession(id);
        sessionMapper.deleteById(id);
    }

    @Override
    public List<ScoringSessionRespVO> getSessionList(Long eventId) {
        List<ScoringSessionDO> sessions = sessionMapper.selectListByEvent(eventId);
        if (sessions.isEmpty()) {
            return List.of();
        }
        ScoringEventDO event = eventMapper.selectById(eventId);
        List<ScoringSessionRespVO> result = new ArrayList<>(sessions.size());
        LocalDateTime now = LocalDateTime.now();
        for (ScoringSessionDO s : sessions) {
            ScoringSessionRespVO vo = BeanUtils.toBean(s, ScoringSessionRespVO.class);
            vo.setVoteCount(countValidVotes(s.getId()));
            vo.setRemainSeconds(remainSeconds(s, windowOf(s, event), now));
            result.add(vo);
        }
        return result;
    }

    @Override
    public ScoringSessionRespVO getPublicSession(Long sessionId, Long tenantId, String openid) {
        return TenantUtils.execute(tenantId == null ? 1L : tenantId, () -> {
            ScoringSessionDO session = validateSession(sessionId);
            ScoringEventDO event = validateEvent(session.getEventId());
            ScoringSessionRespVO vo = new ScoringSessionRespVO();
            vo.setId(session.getId());
            vo.setTeacherName(session.getTeacherName());
            vo.setSessionNo(session.getSessionNo());
            vo.setStatus(session.getStatus());
            vo.setRemainSeconds(remainSeconds(session, windowOf(session, event), LocalDateTime.now()));
            // 票数不回：打分的人看到「已经 30 人打了」会影响判断
            // 但「我是否已经打过」要回：否则重复扫码会看到完整表单，填完 5 个维度才被后端拒
            vo.setScored(StrUtil.isNotBlank(openid)
                    && recordMapper.selectBySessionAndOpenid(sessionId, openid) != null);
            return vo;
        });
    }

    @Override
    public void openScoring(Long sessionId) {
        ScoringSessionDO session = validateSession(sessionId);
        // 窗口秒数在开启时快照到本场：之后有人改活动配置，不会把正在跑的这一场改短或改长
        ScoringEventDO event = validateEvent(session.getEventId());

        /*
         * 开窗的三道硬约束。现场流程是「讲师讲完 → 主持人开窗 → 学员打分 → 关闭 → 下一场」，
         * 少了任何一道，都会出现「还没讲的也能打」或「两场混着打」：
         *   ① 只能开「未开始」的场次 —— 否则重复点会把倒计时重置，等于无限延长；
         *   ② 同一活动下只能有一场在打分 —— 否则学员不知道自己在给谁打；
         *   ③ 必须按场次顺序 —— 前面的场次没结束，不能跳过去开后面的。
         */
        if (session.getStatus() != null && session.getStatus() != SESSION_IDLE) {
            throw exception(SESSION_ALREADY_OPENED);
        }
        List<ScoringSessionDO> all = sessionMapper.selectListByEvent(session.getEventId());
        for (ScoringSessionDO other : all) {
            if (other.getId().equals(sessionId)) {
                continue;
            }
            if (other.getStatus() != null && other.getStatus() == SESSION_SCORING) {
                throw exception(OTHER_SESSION_IN_PROGRESS, other.getSessionNo());
            }
        }
        if (session.getSessionNo() != null) {
            for (ScoringSessionDO prev : all) {
                if (prev.getSessionNo() == null || prev.getSessionNo() >= session.getSessionNo()) {
                    continue;
                }
                // 上一场必须已经关闭或已抽奖（status >= 2）才允许开下一场
                if (prev.getStatus() == null || prev.getStatus() < SESSION_CLOSED) {
                    throw exception(PREV_SESSION_NOT_DONE, prev.getSessionNo());
                }
            }
        }
        int seconds = event.getScoreSeconds() == null || event.getScoreSeconds() <= 0
                ? 120 : event.getScoreSeconds();
        sessionMapper.update(null, new LambdaUpdateWrapper<ScoringSessionDO>()
                .set(ScoringSessionDO::getStatus, SESSION_SCORING)
                .set(ScoringSessionDO::getScoringSeconds, seconds)
                .set(ScoringSessionDO::getScoreOpenTime, LocalDateTime.now())
                .set(ScoringSessionDO::getScoreCloseTime, null)
                .eq(ScoringSessionDO::getId, sessionId));
    }

    @Override
    public void closeScoring(Long sessionId) {
        validateSession(sessionId);
        sessionMapper.update(null, new LambdaUpdateWrapper<ScoringSessionDO>()
                .set(ScoringSessionDO::getStatus, SESSION_CLOSED)
                .set(ScoringSessionDO::getScoreCloseTime, LocalDateTime.now())
                .eq(ScoringSessionDO::getId, sessionId));
    }

    // ==================== 打分 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long submitScore(ScoreSubmitReqVO reqVO) {
        /*
         * 小程序没有登录态、也不带 tenant-id 头（该 URL 已加进 yudao.tenant.ignore-urls），
         * 租户只能从请求体来。必须显式进租户上下文：
         * 否则 MyBatis 的租户拦截器拿不到租户，查询会直接失败或被拼成空条件。
         * 事务放在这一层，doSubmit 是同类的私有方法，注解在它上面不生效。
         */
        if (reqVO.getTenantId() == null) {
            throw exception(TENANT_REQUIRED);
        }
        return TenantUtils.execute(reqVO.getTenantId(), () -> doSubmitScore(reqVO));
    }

    private Long doSubmitScore(ScoreSubmitReqVO reqVO) {
        ScoringSessionDO session = validateSession(reqVO.getSessionId());
        ScoringEventDO event = validateEvent(session.getEventId());
        // 区分「还没开始」和「已经结束」：两者都拒，但提示不一样，
        // 否则学员看到「已关闭」会以为是自己来晚了，实际是讲师还没讲
        if (session.getStatus() != null && session.getStatus() == SESSION_IDLE) {
            throw exception(SCORING_NOT_STARTED);
        }
        if (!isScoringOpen(session, event)) {
            throw exception(SCORING_NOT_OPEN);
        }
        // 一人一场一票：先查再插，库上还有唯一索引兜底并发
        if (recordMapper.selectBySessionAndOpenid(reqVO.getSessionId(), reqVO.getOpenid()) != null) {
            throw exception(ALREADY_SCORED);
        }
        ScoreRecordDO record = BeanUtils.toBean(reqVO, ScoreRecordDO.class);
        record.setId(null);
        record.setEventId(session.getEventId());
        record.setTotal(reqVO.getD1Major() + reqVO.getD2Practical() + reqVO.getD3Expression()
                + reqVO.getD4Courseware() + reqVO.getD5Inspiring());
        record.setInvalid(RECORD_VALID);
        try {
            recordMapper.insert(record);
        } catch (DuplicateKeyException e) {
            // 唯一索引 uk_edu_score_record 兜底：并发下先查后插会两边都查不到，由库来判重
            throw exception(SCORE_DUPLICATE);
        }
        return record.getId();
    }

    @Override
    public void invalidateScore(Long recordId, String reason) {
        ScoreRecordDO record = recordId == null ? null : recordMapper.selectById(recordId);
        if (record == null) {
            throw exception(RECORD_NOT_EXISTS);
        }
        recordMapper.update(null, new LambdaUpdateWrapper<ScoreRecordDO>()
                .set(ScoreRecordDO::getInvalid, RECORD_INVALID)
                .set(ScoreRecordDO::getInvalidReason, StrUtil.blankToDefault(reason, "后台标记异常"))
                .eq(ScoreRecordDO::getId, recordId));
    }

    @Override
    public List<ScoreRecordDO> getScoreList(Long sessionId) {
        return recordMapper.selectListBySession(sessionId);
    }

    // ==================== 抽奖 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ScoringDrawDO draw(Long sessionId, String prizeName) {
        /*
         * 先锁场次行，把同场的开奖请求串行化。
         *
         * 为什么不能只靠条件更新：为了支持「一场抽多轮」，抢占条件从 =2 放宽成了 IN(2,3)，
         * 而目标值也是 3 —— 3->3 是合法更新，永远影响 1 行，抢占彻底失效。
         * 更糟的是第一次开奖(2->3)也丢了保护：并发的第二个请求阻塞在行锁上，
         * 第一个提交后它在 READ COMMITTED 下按新版本重新校验谓词，status 已是 3、仍满足 IN(2,3)，
         * 照样返回 1 行。两个人同时点，就是两个中奖人。
         */
        ScoringSessionDO session = sessionMapper.selectOne(new LambdaQueryWrapper<ScoringSessionDO>()
                .eq(ScoringSessionDO::getId, sessionId)
                .last("FOR UPDATE"));
        if (session == null) {
            throw exception(SESSION_NOT_EXISTS);
        }
        if (session.getStatus() == null
                || (session.getStatus() != SESSION_CLOSED && session.getStatus() != SESSION_DRAWN)) {
            throw exception(SESSION_ALREADY_DRAWN);
        }
        List<ScoringDrawDO> existing = drawMapper.selectListBySession(sessionId);
        /*
         * 同场同时只允许一条「待确认」。
         * 少了这条，两个「继续抽奖」请求会各插一条 PENDING：现场念两个名字、超发奖品，
         * 弃奖时还会把两条依次弃掉。行锁挡并发，这条不变量挡住「上一位还没确认就再抽」。
         */
        if (existing.stream().anyMatch(d -> d.getStatus() != null && d.getStatus() == DRAW_PENDING)) {
            throw exception(DRAW_PENDING_EXISTS);
        }
        // 候选 = 本场有效打分名单，排掉已经中过奖的人（含弃奖的：弃了也不再抽给他）
        java.util.Set<String> drawnOpenids = existing.stream()
                .map(ScoringDrawDO::getWinnerOpenid)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        List<ScoreRecordDO> validRecords = recordMapper.selectListBySession(sessionId).stream()
                .filter(r -> r.getInvalid() == null || r.getInvalid() == RECORD_VALID)
                .collect(Collectors.toList());
        List<ScoreRecordDO> candidates = validRecords.stream()
                .filter(r -> !drawnOpenids.contains(r.getOpenid()))
                .collect(Collectors.toList());
        if (candidates.isEmpty()) {
            // 两种空候选：本场没人打分，或所有人都已经中过奖
            if (!validRecords.isEmpty()) {
                throw exception(ALL_WINNERS_DRAWN);
            }
            throw exception(NO_CANDIDATE);
        }
        // 行锁已保证互斥，这里只需把状态推到「已抽奖」
        sessionMapper.update(null, new LambdaUpdateWrapper<ScoringSessionDO>()
                .set(ScoringSessionDO::getStatus, SESSION_DRAWN)
                .eq(ScoringSessionDO::getId, sessionId));
        ScoreRecordDO winner = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));

        ScoringDrawDO draw = new ScoringDrawDO();
        draw.setEventId(candidates.get(0).getEventId());
        draw.setSessionId(sessionId);
        draw.setWinnerOpenid(winner.getOpenid());
        draw.setWinnerNickname(winner.getNickname());
        draw.setPrizeName(prizeName);
        draw.setStatus(DRAW_PENDING);
        draw.setDrawTime(LocalDateTime.now());
        drawMapper.insert(draw);

        return draw;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ScoringDrawDO confirmDraw(Long drawId, boolean arrived, String remark) {
        ScoringDrawDO draw = drawId == null ? null : drawMapper.selectById(drawId);
        if (draw == null) {
            throw exception(DRAW_NOT_EXISTS);
        }
        // 原子抢占：只处理仍是 PENDING 的那一条。主持人双击「未到场」时，
        // 第二次影响 0 行直接返回，不会把重新抽出的下一位中奖人也作废掉
        int rows = drawMapper.update(null, new LambdaUpdateWrapper<ScoringDrawDO>()
                .set(ScoringDrawDO::getStatus, arrived ? DRAW_CONFIRMED : DRAW_ABANDONED)
                .set(ScoringDrawDO::getConfirmTime, LocalDateTime.now())
                .set(ScoringDrawDO::getRemark, remark)
                .eq(ScoringDrawDO::getId, drawId)
                .eq(ScoringDrawDO::getStatus, DRAW_PENDING));
        if (rows == 0) {
            log.info("[confirmDraw][抽奖记录({}) 已处理过，忽略重复提交]", drawId);
            return null;
        }
        if (!arrived) {
            /*
             * 弃奖后把场次退回「已关闭」。
             *
             * 开奖时场次被置成 SESSION_DRAWN(3)，而这个状态不允许再开奖 ——
             * 不退回的话「未到场弃奖，可重新开奖」只是句空话，主持人点第二次开奖会一直被拒。
             */
            sessionMapper.update(null, new LambdaUpdateWrapper<ScoringSessionDO>()
                    .set(ScoringSessionDO::getStatus, SESSION_CLOSED)
                    .eq(ScoringSessionDO::getId, draw.getSessionId())
                    .eq(ScoringSessionDO::getStatus, SESSION_DRAWN));
            /*
             * 流程图：未到场 → 自动弃奖 → 重新开奖。
             * 这里直接再抽一次并把新中奖者回给前端，弹窗原地刷新，不用主持人再点一次「开奖」。
             * 抽不到人（票都被弃完了）就返回 null，交给人工处理。
             */
            try {
                return draw(draw.getSessionId(), draw.getPrizeName());
            } catch (ServiceException e) {
                // 只吞「确实没候选人可抽」。其余异常（锁超时、DB 故障）必须冒出去回滚：
                // 场次已经退回 CLOSED，若无故返回 null，弹窗会把半截状态当成正常结果。
                Integer code = e.getCode();
                if (code != null && (code.equals(NO_CANDIDATE.getCode())
                        || code.equals(ALL_WINNERS_DRAWN.getCode())
                        || code.equals(DRAW_PENDING_EXISTS.getCode()))) {
                    log.info("[confirmDraw][场次({}) 弃奖后无可抽候选人] {}", draw.getSessionId(), e.getMessage());
                    return null;
                }
                throw e;
            }
        }
        return null;
    }

    @Override
    public void autoCloseExpired() {
        // 定时任务没有租户上下文，先忽略租户把「打分中」的场次全捞出来，再逐个进租户执行
        List<ScoringSessionDO> candidates = TenantUtils.executeIgnore(() ->
                sessionMapper.selectList(new LambdaQueryWrapperX<ScoringSessionDO>()
                        .eq(ScoringSessionDO::getStatus, SESSION_SCORING)
                        .isNotNull(ScoringSessionDO::getScoreOpenTime)));
        LocalDateTime now = LocalDateTime.now();
        for (ScoringSessionDO session : candidates) {
            Integer win = session.getScoringSeconds();
            // 没有窗口快照就不自动关：宁可留给人工，也不要误关正在打分的场次
            if (win == null || win <= 0 || session.getScoreOpenTime() == null) {
                continue;
            }
            if (now.isBefore(session.getScoreOpenTime().plusSeconds(win))) {
                continue;
            }
            try {
                TenantUtils.execute(session.getTenantId(), (Runnable) () -> {
                    // 条件更新：只有仍是「打分中」才关，避免和主持人手动点「关闭打分」打架导致重复开奖
                    int changed = sessionMapper.update(null, new LambdaUpdateWrapper<ScoringSessionDO>()
                            .set(ScoringSessionDO::getStatus, SESSION_CLOSED)
                            .set(ScoringSessionDO::getScoreCloseTime, LocalDateTime.now())
                            .eq(ScoringSessionDO::getId, session.getId())
                            .eq(ScoringSessionDO::getStatus, SESSION_SCORING));
                    if (changed == 0) {
                        return;
                    }
                    log.info("[autoCloseExpired][场次({}) 到点自动关闭]", session.getId());
                    // 流程图：自动关闭打分入口 → 自动现场抽奖。没票不抽，留在「已关闭」等人工
                    // draw() 是自调用，不走 Spring 代理拿不到事务；没有事务时 FOR UPDATE 即刻释放，
                    // 等于没锁。定时任务恰好和主持人手动开奖撞上，就会出两个中奖人。
                    transactionTemplate.executeWithoutResult(tx -> {
                        try {
                            draw(session.getId(), "现场奖品");
                            log.info("[autoCloseExpired][场次({}) 已自动开奖]", session.getId());
                        } catch (Exception e) {
                            log.info("[autoCloseExpired][场次({}) 无可抽候选人，跳过自动开奖] {}", session.getId(), e.getMessage());
                        }
                    });
                });
            } catch (Exception e) {
                log.error("[autoCloseExpired][场次({}) 自动关闭失败]", session.getId(), e);
            }
        }
    }

    @Override
    public List<ScoringDrawDO> getDrawList(Long sessionId) {
        return drawMapper.selectListBySession(sessionId);
    }

    @Override
    public Map<String, Object> getDrawScreen(Long sessionId, Long tenantId) {
        // 大屏免登录，没法走 TenantContextWebFilter，租户从链接参数带进来后显式进上下文
        return TenantUtils.execute(tenantId == null ? 1L : tenantId, () -> {
            ScoringSessionDO session = validateSession(sessionId);
            List<ScoreRecordDO> records = recordMapper.selectListBySession(sessionId);
            // selectListBySession 是 orderByDesc(id)，第一条才是最新的（一场可抽多轮）。
            // 优先未确认(status=0)：主持人正等着喊人上台。
            // 没有未确认的，只在最新一条「已确认」时才回它 —— 被弃奖的那条绝不能再显示，
            // 否则大屏会一直挂着一位已经被换掉的人，主持人照着喊会喊错。
            List<ScoringDrawDO> draws = drawMapper.selectListBySession(sessionId);
            // 一次赋值成 final：后面 candidates 的过滤 lambda 要引用它
            final ScoringDrawDO latest = draws.isEmpty() ? null
                    : draws.stream()
                        .filter(d -> d.getStatus() != null && d.getStatus() == DRAW_PENDING)
                        .findFirst()
                        .orElseGet(() -> {
                            ScoringDrawDO head = draws.get(0);
                            return (head.getStatus() != null && head.getStatus() == DRAW_CONFIRMED) ? head : null;
                        });
            /*
             * 转盘扇区只放「本轮还能被抽到的人」：作废票不算数，本轮之前中过奖的不再抽。
             *
             * 关键：当前这轮的中奖人（latest）必须留在盘上 —— 指针要停在他身上。
             * 如果把所有 draw 记录都排除掉，candidates 里就没有 winner，前端 indexOf 得 -1，
             * 指针每轮都错停到第一位。这是 0.1.1「过滤已中奖」引入的回归。
             */
            java.util.Set<String> drawnOpenids = draws.stream()
                    .filter(d -> latest == null || !d.getId().equals(latest.getId()))
                    .map(ScoringDrawDO::getWinnerOpenid)
                    .filter(java.util.Objects::nonNull)
                    .collect(Collectors.toSet());
            // 只回昵称：大屏给全场看，openid 和分数都不该出现在投影上。
            // 昵称缺失时用与扇区完全相同的兜底显示名，否则 winner 与 candidates 对不上，指针又停错。
            List<String> candidates = records.stream()
                    .filter(r -> r.getInvalid() == null || r.getInvalid() == RECORD_VALID)
                    .filter(r -> !drawnOpenids.contains(r.getOpenid()))
                    .map(r -> displayName(r.getNickname(), r.getOpenid()))
                    .filter(StrUtil::isNotBlank)
                    .distinct()
                    .collect(Collectors.toList());

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("sessionId", session.getId());
            result.put("sessionNo", session.getSessionNo());
            result.put("teacherName", session.getTeacherName());
            result.put("status", session.getStatus());
            result.put("candidates", candidates);
            result.put("candidateCount", candidates.size());
            if (latest != null) {
                Map<String, Object> winner = new LinkedHashMap<>();
                winner.put("id", latest.getId());
                winner.put("nickname", displayName(latest.getWinnerNickname(), latest.getWinnerOpenid()));
                winner.put("prizeName", latest.getPrizeName());
                winner.put("status", latest.getStatus());
                result.put("winner", winner);
            }
            return result;
        });
    }

    // ==================== 结算 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<ScoringResultRespVO> settle(Long eventId) {
        // 行锁固定活动：两个人同时点「结算」时，第二个会等第一个提交后再算，
        // 结果一致；不加锁则两边都能删到旧结果、各自插一份，榜单出现双份或名次错乱
        eventMapper.selectList(new LambdaQueryWrapperX<ScoringEventDO>()
                .eq(ScoringEventDO::getId, eventId)
                .last("FOR UPDATE"));
        validateEvent(eventId);
        List<ScoringSessionDO> sessions = sessionMapper.selectListByEvent(eventId);

        // 一位讲师在活动里可能有多场：按讲师合并票，而不是按场次各算各的
        Map<Long, List<ScoreRecordDO>> byTeacher = new LinkedHashMap<>();
        Map<Long, String> teacherNames = new LinkedHashMap<>();
        for (ScoringSessionDO s : sessions) {
            if (s.getTeacherId() == null) {
                continue;
            }
            teacherNames.putIfAbsent(s.getTeacherId(), s.getTeacherName());
            List<ScoreRecordDO> valid = recordMapper.selectListBySession(s.getId()).stream()
                    .filter(r -> r.getInvalid() == null || r.getInvalid() == RECORD_VALID)
                    .collect(Collectors.toList());
            byTeacher.computeIfAbsent(s.getTeacherId(), k -> new ArrayList<>()).addAll(valid);
        }

        // 基准 N = 有票导师里的最低有效票数。0 票导师不进榜，所以不参与取 min ——
        // 否则有人 0 票时 N=0，所有人得分都变 0，榜单直接失效
        int baseN = byTeacher.values().stream()
                .filter(list -> !list.isEmpty())
                .mapToInt(List::size)
                .min()
                .orElse(0);
        if (baseN <= 0) {
            log.warn("[settle][活动({}) 没有有效票，结算结果为空]", eventId);
            clearResults(eventId);
            return List.of();
        }

        LocalDateTime now = LocalDateTime.now();
        List<ScoringResultDO> results = new ArrayList<>();
        for (Map.Entry<Long, List<ScoreRecordDO>> entry : byTeacher.entrySet()) {
            List<ScoreRecordDO> votes = entry.getValue();
            if (votes.isEmpty()) {
                // 0 票导师不进榜（已确认口径），榜单末尾单独提示「未获得评分」
                continue;
            }
            int k = votes.size();
            // 按单票总分从低到高排序，剔除最低的 (K-N) 张差额票，保留 N 张
            List<ScoreRecordDO> sorted = votes.stream()
                    .sorted(Comparator.comparingInt(r -> r.getTotal() == null ? 0 : r.getTotal()))
                    .collect(Collectors.toList());
            int drop = Math.max(0, k - baseN);
            List<ScoreRecordDO> kept = sorted.subList(drop, k);

            ScoringResultDO result = new ScoringResultDO();
            result.setEventId(eventId);
            result.setTeacherId(entry.getKey());
            result.setTeacherName(teacherNames.get(entry.getKey()));
            result.setValidVotes(k);
            result.setBaseN(baseN);
            result.setDroppedVotes(drop);
            /*
             * 按「保留的 N 张票逐维求和」，不是平均。
             * 手册口径：每位导师最终成绩 = 5 个维度各自总分之和；
             * 导师也要能看到 5 个维度分别是多少分，所以分项一并落库。
             */
            int d1 = kept.stream().mapToInt(r -> r.getD1Major() == null ? 0 : r.getD1Major()).sum();
            int d2 = kept.stream().mapToInt(r -> r.getD2Practical() == null ? 0 : r.getD2Practical()).sum();
            int d3 = kept.stream().mapToInt(r -> r.getD3Expression() == null ? 0 : r.getD3Expression()).sum();
            int d4 = kept.stream().mapToInt(r -> r.getD4Courseware() == null ? 0 : r.getD4Courseware()).sum();
            int d5 = kept.stream().mapToInt(r -> r.getD5Inspiring() == null ? 0 : r.getD5Inspiring()).sum();
            result.setD1Total(d1);
            result.setD2Total(d2);
            result.setD3Total(d3);
            result.setD4Total(d4);
            result.setD5Total(d5);
            result.setFinalScore(d1 + d2 + d3 + d4 + d5);
            result.setSettleTime(now);
            results.add(result);
        }

        // 排名：总分从高到低；同分按有效票数多的在前（票多说明更受关注），再按讲师编号稳定排序
        results.sort(Comparator
                .comparingInt((ScoringResultDO r) -> r.getFinalScore() == null ? 0 : r.getFinalScore()).reversed()
                .thenComparing(Comparator.comparingInt((ScoringResultDO r) -> r.getValidVotes() == null ? 0 : r.getValidVotes()).reversed())
                .thenComparing(r -> r.getTeacherId() == null ? 0L : r.getTeacherId()));

        clearResults(eventId);
        int rank = 1;
        for (ScoringResultDO r : results) {
            r.setRankNo(rank++);
            resultMapper.insert(r);
        }

        eventMapper.update(null, new LambdaUpdateWrapper<ScoringEventDO>()
                .set(ScoringEventDO::getStatus, EVENT_SETTLED)
                .set(ScoringEventDO::getBaseN, baseN)
                .set(ScoringEventDO::getSettleTime, now)
                .eq(ScoringEventDO::getId, eventId));

        log.info("[settle][活动({}) 结算完成] 基准N={} 上榜导师={}", eventId, baseN, results.size());
        return BeanUtils.toBean(results, ScoringResultRespVO.class);
    }

    @Override
    public List<ScoringResultRespVO> getResultList(Long eventId) {
        return BeanUtils.toBean(resultMapper.selectListByEvent(eventId), ScoringResultRespVO.class);
    }

    // ==================== 内部 ====================

    private void clearResults(Long eventId) {
        List<ScoringResultDO> old = resultMapper.selectListByEvent(eventId);
        for (ScoringResultDO r : old) {
            resultMapper.deleteById(r.getId());
        }
    }

    private int countValidVotes(Long sessionId) {
        return (int) recordMapper.selectListBySession(sessionId).stream()
                .filter(r -> r.getInvalid() == null || r.getInvalid() == RECORD_VALID)
                .count();
    }

    /**
     * 剩余秒数
     *
     * <p>关闭时间取两者较晚的一个都不对 —— 语义是「关了就关了」，
     * 所以只要显式关闭过就直接 0；否则按 开始时间 + 窗口秒数 算。
     */
    private long remainSeconds(ScoringSessionDO session, int windowSeconds, LocalDateTime now) {
        if (session.getScoreCloseTime() != null) {
            return 0;
        }
        if (session.getScoreOpenTime() == null || session.getStatus() == null
                || session.getStatus() != SESSION_SCORING) {
            return 0;
        }
        long used = Duration.between(session.getScoreOpenTime(), now).getSeconds();
        return Math.max(0, windowSeconds - used);
    }

    private boolean isScoringOpen(ScoringSessionDO session, ScoringEventDO event) {
        if (session.getStatus() == null || session.getStatus() != SESSION_SCORING) {
            return false;
        }
        if (session.getScoreCloseTime() != null) {
            return false;
        }
        if (session.getScoreOpenTime() == null) {
            return false;
        }
        return !LocalDateTime.now().isAfter(session.getScoreOpenTime().plusSeconds(windowOf(session, event)));
    }

    /**
     * 本场窗口秒数：优先用开启时的快照，没有快照才回落活动配置。
     *
     * <p>快照的意义：活动里改「每场时长」不该影响已经在跑的场次，否则主持人把 120 改成 60，
     * 正在进行的这一场会突然被砍掉一半时间；改成更长又会让人以为「还能再打」，其实规则已经变了。
     */
    private int windowOf(ScoringSessionDO session, ScoringEventDO event) {
        if (session.getScoringSeconds() != null && session.getScoringSeconds() > 0) {
            return session.getScoringSeconds();
        }
        if (event != null && event.getScoreSeconds() != null && event.getScoreSeconds() > 0) {
            return event.getScoreSeconds();
        }
        return 120;
    }

    private ScoringEventDO validateEvent(Long id) {
        ScoringEventDO event = id == null ? null : eventMapper.selectById(id);
        if (event == null) {
            throw exception(EVENT_NOT_EXISTS);
        }
        return event;
    }

    /** 大屏上的显示名：昵称缺失时用 openid 后四位兜底，扇区与中奖卡必须用同一个算法 */
    private String displayName(String nickname, String openid) {
        return StrUtil.isNotBlank(nickname) ? nickname
                : "学员" + StrUtil.subSuf(StrUtil.nullToEmpty(openid), 4);
    }

    private ScoringSessionDO validateSession(Long id) {
        ScoringSessionDO session = id == null ? null : sessionMapper.selectById(id);
        if (session == null) {
            throw exception(SESSION_NOT_EXISTS);
        }
        return session;
    }

    private EduTeacherDO requireTeacher(Long teacherId) {
        if (teacherId == null) {
            throw exception(TEACHER_NOT_EXISTS);
        }
        EduTeacherDO teacher = teacherService.getTeacher(teacherId);
        if (teacher == null) {
            throw exception(TEACHER_NOT_EXISTS);
        }
        return teacher;
    }
}
