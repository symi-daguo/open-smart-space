/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.mkt;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.mkt.vo.GameVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.mkt.GameActivityDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.mkt.GameDrawDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.mkt.GamePrizeDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.mkt.GameSignDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.mkt.GameUserDO;
import cn.iocoder.yudao.module.saas.dal.mysql.mkt.GameActivityMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.mkt.GameDrawMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.mkt.GamePrizeMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.mkt.GameSignMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.mkt.GameUserMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 签到 / 抽奖 Service 实现
 *
 * <p><b>三个必须做对的点</b>：
 * <ol>
 *   <li><b>签到一天一次</b>：靠库上的唯一索引 (tenant, activity, openid, sign_date) 兜底，
 *       代码里先查只是给个友好提示，并发下真正拦住的是索引；</li>
 *   <li><b>抽奖次数与库存都是「条件更新」</b>：先 select 判断再 update，
 *       两个人同时点最后一张奖券会都通过判断，各自扣一次变成负库存；</li>
 *   <li><b>权重是相对值不是百分比</b>：所有可中奖奖品的 weight 之和做轮盘，
 *       运营改一个权重不用去调其他奖品让总和等于 100。</li>
 * </ol>
 *
 * <p><b>奖品图标</b>：默认用 Iconify 的 MDI 集合（Apache 2.0，可商用），
 * 存 <code>mkt_game_prize.icon_name</code>，前端按名渲染。
 * 不使用任何来源不明的图片素材；需要自定义图时再走 icon_svg 兜底。
 */
@Service
@Validated
@Slf4j
public class GameServiceImpl implements GameService {

    private static final ErrorCode ACTIVITY_NOT_EXISTS = new ErrorCode(1_003_009_001, "签到活动不存在");
    private static final ErrorCode ACTIVITY_NOT_RUNNING = new ErrorCode(1_003_009_002, "活动未在进行中");
    private static final ErrorCode PRIZE_NOT_EXISTS = new ErrorCode(1_003_009_003, "奖品不存在");
    private static final ErrorCode NO_CHANCE = new ErrorCode(1_003_009_004, "抽奖次数不够，先去签到攒次数");
    private static final ErrorCode NO_POINTS = new ErrorCode(1_003_009_005, "积分不够，先去签到攒积分");
    private static final ErrorCode NO_PRIZE = new ErrorCode(1_003_009_006, "奖品都发完了，联系主办方补货");

    private static final int STATUS_RUNNING = 1;

    @Resource
    private GameActivityMapper activityMapper;
    @Resource
    private GameUserMapper userMapper;
    @Resource
    private GameSignMapper signMapper;
    @Resource
    private GamePrizeMapper prizeMapper;
    @Resource
    private GameDrawMapper drawMapper;
    @Resource
    private PlatformTransactionManager transactionManager;

    // ==================== 活动 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createActivity(GameVO.ActivitySave reqVO) {
        GameActivityDO activity = BeanUtils.toBean(reqVO, GameActivityDO.class);
        activity.setId(null);
        activity.setStatus(0);
        if (activity.getType() == null) {
            activity.setType(3);
        }
        if (activity.getSignPoints() == null || activity.getSignPoints() <= 0) {
            activity.setSignPoints(1);
        }
        if (activity.getDrawCost() == null) {
            activity.setDrawCost(0);
        }
        activityMapper.insert(activity);
        // 建活动时送一套默认奖品（含自绘 SVG），否则转盘是空的、运营不知道怎么起
        insertDefaultPrizes(activity.getId());
        return activity.getId();
    }

    /**
     * 默认奖品：8 个扇区，权重合计 100，其中「谢谢参与」占大头
     *
     * <p>图标全是手写的几何 SVG（圆/矩形/多边形拼的），没有一处来自第三方素材。
     * 运营后续要换成品牌图，直接在奖品里改 iconSvg 字段即可。
     */
    private void insertDefaultPrizes(Long activityId) {
        // 图标用 MDI（Apache 2.0，可商用）—— 含义准确、矢量高清，换图只改名字
        String[][] presets = {
                // 名称, 类型, 积分, 数量, 权重, 图标名
                {"一等奖 保温杯", "1", "0", "1", "2", "mdi:trophy-variant"},
                {"二等奖 笔记本", "1", "0", "3", "6", "mdi:notebook"},
                {"积分 50", "2", "50", "0", "10", "mdi:star-circle"},
                {"积分 20", "2", "20", "0", "16", "mdi:star-circle-outline"},
                {"积分 10", "2", "10", "0", "20", "mdi:star-outline"},
                {"优惠券 200", "1", "0", "5", "8", "mdi:ticket-percent"},
                {"钥匙扣", "1", "0", "10", "8", "mdi:key-chain-variant"},
                {"谢谢参与", "3", "0", "0", "30", "mdi:emoticon-sad-outline"}
        };
        int sort = 0;
        for (String[] p : presets) {
            GamePrizeDO prize = new GamePrizeDO();
            prize.setActivityId(activityId);
            prize.setName(p[0]);
            prize.setPrizeType(Integer.valueOf(p[1]));
            prize.setPoints(Integer.valueOf(p[2]));
            int total = Integer.parseInt(p[3]);
            // total=0 表示不限量（积分与谢谢参与属于这类）
            prize.setTotal(total);
            prize.setRemaining(total);
            prize.setWeight(Integer.valueOf(p[4]));
            prize.setIconName(p[5]);
            prize.setSort(sort++);
            prize.setStatus(1);
            prizeMapper.insert(prize);
        }
    }

    @Override
    public void updateActivity(GameVO.ActivitySave reqVO) {
        validateActivity(reqVO.getId());
        GameActivityDO update = BeanUtils.toBean(reqVO, GameActivityDO.class);
        update.setStatus(null);
        activityMapper.updateById(update);
    }

    @Override
    public void deleteActivity(Long id) {
        validateActivity(id);
        activityMapper.deleteById(id);
    }

    @Override
    public List<GameActivityDO> getActivityList() {
        return activityMapper.selectListAll();
    }

    @Override
    public GameActivityDO getActivity(Long id) {
        return validateActivity(id);
    }

    @Override
    public void updateStatus(Long id, Integer status) {
        validateActivity(id);
        activityMapper.update(null, new LambdaUpdateWrapper<GameActivityDO>()
                .set(GameActivityDO::getStatus, status)
                .eq(GameActivityDO::getId, id));
    }

    // ==================== 奖品 ====================

    @Override
    public Long createPrize(GameVO.PrizeSave reqVO) {
        validateActivity(reqVO.getActivityId());
        GamePrizeDO prize = BeanUtils.toBean(reqVO, GamePrizeDO.class);
        prize.setId(null);
        if (prize.getTotal() == null) {
            prize.setTotal(0);
        }
        prize.setRemaining(prize.getTotal());
        if (prize.getWeight() == null || prize.getWeight() <= 0) {
            prize.setWeight(100);
        }
        if (prize.getStatus() == null) {
            prize.setStatus(1);
        }
        prizeMapper.insert(prize);
        return prize.getId();
    }

    @Override
    public void updatePrize(GameVO.PrizeSave reqVO) {
        GamePrizeDO exists = prizeMapper.selectById(reqVO.getId());
        if (exists == null) {
            throw exception(PRIZE_NOT_EXISTS);
        }
        GamePrizeDO update = BeanUtils.toBean(reqVO, GamePrizeDO.class);
        // 库存只由抽奖扣减；编辑时改总量要同步剩余量，否则「把总数从 10 改成 20」后剩余仍是旧的
        if (reqVO.getTotal() != null && !reqVO.getTotal().equals(exists.getTotal())) {
            int used = (exists.getTotal() == null ? 0 : exists.getTotal())
                    - (exists.getRemaining() == null ? 0 : exists.getRemaining());
            update.setRemaining(Math.max(0, reqVO.getTotal() - used));
        } else {
            update.setRemaining(null);
        }
        prizeMapper.updateById(update);
    }

    @Override
    public void deletePrize(Long id) {
        prizeMapper.deleteById(id);
    }

    @Override
    public List<GamePrizeDO> getPrizeList(Long activityId) {
        return prizeMapper.selectListByActivity(activityId);
    }

    // ==================== 签到 ====================

    /**
     * 签到。
     *
     * <p>并发首次签到会在 mkt_game_user / mkt_game_sign 的唯一索引上撞车。
     * 这里刻意把事务放进 TransactionTemplate、在事务外捕获 DuplicateKeyException：
     * PG 里语句报错后整个事务已经中止，catch 在事务内回查会再抛
     * "current transaction is aborted"，等于没兜住（与 StockServiceImpl 同一口径）。
     * 撞索引说明另一个请求已经签成功了，直接按「已签到」返回，不再 500。
     */
    @Override
    public GameVO.SignResp signIn(GameVO.SignReq reqVO) {
        return TenantUtils.execute(reqVO.getTenantId(), () -> {
            try {
                return new TransactionTemplate(transactionManager).execute(status -> doSignIn(reqVO));
            } catch (DuplicateKeyException e) {
                log.info("[signIn][并发首次签到命中唯一索引，按已签到返回] activityId={} openid={}",
                        reqVO.getActivityId(), reqVO.getOpenid());
                return buildAlreadySigned(reqVO);
            }
        });
    }

    /** 并发首次签到的兜底响应；必须在事务外查询，才能看到对方已提交的记录 */
    private GameVO.SignResp buildAlreadySigned(GameVO.SignReq reqVO) {
        GameVO.SignResp resp = new GameVO.SignResp();
        resp.setAlreadySigned(true);
        resp.setGainedPoints(0);
        GameUserDO user = userMapper.selectByActivityAndOpenid(reqVO.getActivityId(), reqVO.getOpenid());
        resp.setTotalPoints(user == null ? 0 : user.getPoints());
        resp.setDrawChances(user == null ? 0 : user.getDrawChances());
        GameSignDO sign = signMapper.selectByDate(reqVO.getActivityId(), reqVO.getOpenid(), LocalDate.now());
        if (sign != null) {
            resp.setStreak(sign.getStreak());
        } else {
            resp.setStreak(user == null || user.getSignDays() == null ? 0 : user.getSignDays());
        }
        return resp;
    }

    private GameVO.SignResp doSignIn(GameVO.SignReq reqVO) {
        GameActivityDO activity = validateRunning(reqVO.getActivityId());
        LocalDate today = LocalDate.now();

        GameVO.SignResp resp = new GameVO.SignResp();
        GameUserDO user = getOrCreateUser(reqVO.getActivityId(), reqVO.getOpenid(), reqVO.getNickname());

        // 今天已签：不报错，返回 alreadySigned=true，前端显示「今天已签到」而不是弹红字
        GameSignDO exists = signMapper.selectByDate(reqVO.getActivityId(), reqVO.getOpenid(), today);
        if (exists != null) {
            resp.setAlreadySigned(true);
            resp.setStreak(exists.getStreak());
            resp.setGainedPoints(0);
            resp.setTotalPoints(user.getPoints());
            resp.setDrawChances(user.getDrawChances());
            return resp;
        }

        // 连续天数：昨天签过就 +1，否则从 1 重新开始
        int streak = 1;
        if (user.getLastSignDate() != null && user.getLastSignDate().plusDays(1).equals(today)) {
            streak = (user.getSignDays() == null ? 0 : user.getSignDays()) + 1;
        }

        int points = activity.getSignPoints() == null ? 1 : activity.getSignPoints();
        points += streakBonus(activity.getStreakBonus(), streak);

        GameSignDO sign = new GameSignDO();
        sign.setActivityId(reqVO.getActivityId());
        sign.setOpenid(reqVO.getOpenid());
        sign.setSignDate(today);
        sign.setStreak(streak);
        sign.setPoints(points);
        signMapper.insert(sign);

        // 积分与次数用 SQL 自增，避免并发下「读出来加一再写回」丢更新
        userMapper.update(null, new LambdaUpdateWrapper<GameUserDO>()
                .setSql("points = points + " + points)
                .setSql("draw_chances = draw_chances + 1")
                .set(GameUserDO::getSignDays, streak)
                .set(GameUserDO::getLastSignDate, today)
                .eq(GameUserDO::getId, user.getId()));

        GameUserDO fresh = userMapper.selectById(user.getId());
        resp.setAlreadySigned(false);
        resp.setStreak(streak);
        resp.setGainedPoints(points);
        resp.setTotalPoints(fresh.getPoints());
        resp.setDrawChances(fresh.getDrawChances());
        return resp;
    }

    /** 连签加成：streakBonus 形如 {"3":10,"7":30}，第 3 天额外 10 分 */
    private int streakBonus(String json, int streak) {
        if (StrUtil.isBlank(json)) {
            return 0;
        }
        try {
            Map<String, Object> map = JsonUtils.parseObject(json, Map.class);
            if (map == null) {
                return 0;
            }
            Object v = map.get(String.valueOf(streak));
            return v == null ? 0 : Integer.parseInt(String.valueOf(v));
        } catch (Exception e) {
            // 配置写坏了不能把签到功能带崩，按没有加成处理并留日志
            log.warn("[streakBonus][连签配置解析失败，按无加成处理] json={} err={}", json, e.getMessage());
            return 0;
        }
    }

    // ==================== 抽奖 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public GameVO.DrawResp draw(GameVO.DrawReq reqVO) {
        return TenantUtils.execute(reqVO.getTenantId(), () -> doDraw(reqVO));
    }

    private GameVO.DrawResp doDraw(GameVO.DrawReq reqVO) {
        GameActivityDO activity = validateRunning(reqVO.getActivityId());
        GameUserDO user = userMapper.selectByActivityAndOpenid(reqVO.getActivityId(), reqVO.getOpenid());
        if (user == null) {
            throw exception(NO_CHANCE);
        }
        int cost = activity.getDrawCost() == null ? 0 : activity.getDrawCost();

        // 次数用条件更新扣：两个人同时点最后一次，后到的影响 0 行
        int rows = userMapper.update(null, new LambdaUpdateWrapper<GameUserDO>()
                .setSql("draw_chances = draw_chances - 1")
                .setSql(cost > 0 ? "points = points - " + cost : "points = points")
                .eq(GameUserDO::getId, user.getId())
                .gt(GameUserDO::getDrawChances, 0)
                .apply(cost > 0, "points >= {0}", cost));
        if (rows == 0) {
            // 区分是次数不够还是积分不够，否则用户不知道该去干什么
            GameUserDO now = userMapper.selectById(user.getId());
            if (now != null && cost > 0 && (now.getPoints() == null || now.getPoints() < cost)) {
                throw exception(NO_POINTS);
            }
            throw exception(NO_CHANCE);
        }

        List<GamePrizeDO> all = prizeMapper.selectListByActivity(reqVO.getActivityId());
        // 可中奖：启用 + 还有库存（total=0 视为不限量）
        List<GamePrizeDO> pool = all.stream()
                .filter(p -> p.getStatus() != null && p.getStatus() == 1)
                .filter(p -> p.getTotal() == null || p.getTotal() == 0
                        || (p.getRemaining() != null && p.getRemaining() > 0))
                .sorted(Comparator.comparingInt(p -> p.getSort() == null ? 0 : p.getSort()))
                .collect(Collectors.toList());
        if (pool.isEmpty()) {
            throw exception(NO_PRIZE);
        }

        /*
         * 选奖 + 扣库存。
         *
         * 库存用「remaining > 0」条件更新；扣不到说明这一瞬间被抢光，换下一个奖品重抽。
         * 重抽结果必须再走一次条件扣减，不能只在第一次扣：
         * 原来重抽后直接返回，中奖记录写了、库存没减，重抽命中的实物会超发。
         */
        GamePrizeDO won = null;
        List<GamePrizeDO> candidates = new ArrayList<>(pool);
        while (!candidates.isEmpty()) {
            GamePrizeDO candidate = pickByWeight(candidates);
            if (candidate == null) {
                break;
            }
            if (candidate.getTotal() == null || candidate.getTotal() <= 0) {
                // 不限量奖品（积分 / 谢谢参与）不用扣库存
                won = candidate;
                break;
            }
            int stockRows = prizeMapper.update(null, new LambdaUpdateWrapper<GamePrizeDO>()
                    .setSql("remaining = remaining - 1")
                    .eq(GamePrizeDO::getId, candidate.getId())
                    .gt(GamePrizeDO::getRemaining, 0));
            if (stockRows > 0) {
                won = candidate;
                break;
            }
            // 这个奖品刚被抢光，从候选里剔除后按权重重抽
            candidates.remove(candidate);
        }
        if (won == null) {
            throw exception(NO_PRIZE);
        }

        // 积分奖品把分加回去
        int gained = (won.getPrizeType() != null && won.getPrizeType() == 2 && won.getPoints() != null)
                ? won.getPoints() : 0;
        if (gained > 0) {
            userMapper.update(null, new LambdaUpdateWrapper<GameUserDO>()
                    .setSql("points = points + " + gained)
                    .eq(GameUserDO::getId, user.getId()));
        }

        GameDrawDO record = new GameDrawDO();
        record.setActivityId(reqVO.getActivityId());
        record.setOpenid(reqVO.getOpenid());
        record.setPrizeId(won.getId());
        record.setPrizeName(won.getName());
        record.setPrizeType(won.getPrizeType());
        record.setPoints(gained);
        drawMapper.insert(record);

        GameUserDO fresh = userMapper.selectById(user.getId());
        GameVO.DrawResp resp = new GameVO.DrawResp();
        resp.setPrizeId(won.getId());
        resp.setPrizeName(won.getName());
        resp.setPrizeType(won.getPrizeType());
        resp.setGainedPoints(gained);
        resp.setRemainingChances(fresh.getDrawChances());
        resp.setTotalPoints(fresh.getPoints());
        // 前端要把指针停在这一格，所以返回可中奖列表里的下标
        resp.setPrizeIndex(pool.indexOf(won));
        return resp;
    }

    /**
     * 按权重轮盘选一个奖品
     *
     * <p>weight 是相对权重：三个奖品权重 2/6/2，则中奖概率 20%/60%/20%。
     * 运营调一个值不用管其他奖品，比「百分比加起来必须 100」好维护。
     */
    private GamePrizeDO pickByWeight(List<GamePrizeDO> pool) {
        int totalWeight = pool.stream()
                .mapToInt(p -> p.getWeight() == null || p.getWeight() <= 0 ? 1 : p.getWeight())
                .sum();
        if (totalWeight <= 0) {
            return null;
        }
        int r = ThreadLocalRandom.current().nextInt(totalWeight);
        int acc = 0;
        for (GamePrizeDO p : pool) {
            acc += (p.getWeight() == null || p.getWeight() <= 0 ? 1 : p.getWeight());
            if (r < acc) {
                return p;
            }
        }
        return pool.get(pool.size() - 1);
    }

    // ==================== 查询 ====================

    @Override
    public Map<String, Object> getMyState(Long activityId, String openid) {
        Map<String, Object> result = new LinkedHashMap<>();
        GameUserDO user = userMapper.selectByActivityAndOpenid(activityId, openid);
        LocalDate today = LocalDate.now();
        boolean signedToday = signMapper.selectByDate(activityId, openid, today) != null;
        result.put("signedToday", signedToday);
        result.put("points", user == null ? 0 : user.getPoints());
        result.put("drawChances", user == null ? 0 : user.getDrawChances());
        result.put("signDays", user == null ? 0 : user.getSignDays());
        result.put("recentDraws", drawMapper.selectListByActivity(activityId, 10).stream()
                .filter(d -> openid.equals(d.getOpenid()))
                .limit(5)
                .map(this::drawToMap)
                .collect(Collectors.toList()));
        return result;
    }

    @Override
    public Map<String, Object> getPublicActivity(Long activityId, Long tenantId) {
        // 匿名接口没有租户上下文，必须显式进；否则活动查不到，前端只会看到「活动不存在」
        return TenantUtils.execute(tenantId == null ? 1L : tenantId, () -> doGetPublicActivity(activityId));
    }

    private Map<String, Object> doGetPublicActivity(Long activityId) {
        GameActivityDO activity = validateActivity(activityId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", activity.getId());
        result.put("name", activity.getName());
        result.put("type", activity.getType());
        result.put("startDate", activity.getStartDate());
        result.put("endDate", activity.getEndDate());
        result.put("signPoints", activity.getSignPoints());
        result.put("drawCost", activity.getDrawCost());
        result.put("status", activity.getStatus());
        // 不返回 weight：概率不对外，避免有人拿权重反推再挂脚本
        List<Map<String, Object>> prizes = new ArrayList<>();
        for (GamePrizeDO p : prizeMapper.selectListByActivity(activityId)) {
            if (p.getStatus() == null || p.getStatus() != 1) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", p.getId());
            item.put("name", p.getName());
            item.put("prizeType", p.getPrizeType());
            item.put("points", p.getPoints());
            item.put("iconName", p.getIconName());
            item.put("iconSvg", p.getIconSvg());
            item.put("soldOut", p.getTotal() != null && p.getTotal() > 0
                    && (p.getRemaining() == null || p.getRemaining() <= 0));
            prizes.add(item);
        }
        result.put("prizes", prizes);
        return result;
    }

    @Override
    public List<GameDrawDO> getDrawList(Long activityId, int limit) {
        return drawMapper.selectListByActivity(activityId, limit);
    }

    private Map<String, Object> drawToMap(GameDrawDO d) {
        Map<String, Object> m = new HashMap<>();
        m.put("prizeName", d.getPrizeName());
        m.put("createTime", d.getCreateTime());
        return m;
    }

    // ==================== 内部 ====================

    private GameUserDO getOrCreateUser(Long activityId, String openid, String nickname) {
        GameUserDO user = userMapper.selectByActivityAndOpenid(activityId, openid);
        if (user != null) {
            return user;
        }
        GameUserDO created = new GameUserDO();
        created.setActivityId(activityId);
        created.setOpenid(openid);
        created.setNickname(nickname);
        created.setPoints(0);
        created.setDrawChances(0);
        created.setSignDays(0);
        userMapper.insert(created);
        return created;
    }

    private GameActivityDO validateActivity(Long id) {
        GameActivityDO activity = id == null ? null : activityMapper.selectById(id);
        if (activity == null) {
            throw exception(ACTIVITY_NOT_EXISTS);
        }
        return activity;
    }

    private GameActivityDO validateRunning(Long id) {
        GameActivityDO activity = validateActivity(id);
        if (activity.getStatus() == null || activity.getStatus() != STATUS_RUNNING) {
            throw exception(ACTIVITY_NOT_RUNNING);
        }
        LocalDate today = LocalDate.now();
        if (activity.getStartDate() != null && today.isBefore(activity.getStartDate())) {
            throw exception(ACTIVITY_NOT_RUNNING);
        }
        if (activity.getEndDate() != null && today.isAfter(activity.getEndDate())) {
            throw exception(ACTIVITY_NOT_RUNNING);
        }
        return activity;
    }
}
