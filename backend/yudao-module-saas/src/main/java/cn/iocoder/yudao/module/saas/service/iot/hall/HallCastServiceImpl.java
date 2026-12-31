/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot.hall;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HallCastReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HallCastRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HallConfigSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareCreateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.HallConfigDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanShareDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.HallConfigMapper;
import cn.iocoder.yudao.module.saas.service.iot.ha.HaEndpoint;
import cn.iocoder.yudao.module.saas.service.iot.ha.HaEndpointResolver;
import cn.iocoder.yudao.module.saas.service.iot.ha.HaServiceClient;
import cn.iocoder.yudao.module.saas.service.plan.PlanShareService;
import tools.jackson.databind.JsonNode;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 展厅投屏演示 Service 实现
 *
 * <p><b>为什么整条链路只有两步</b>：门店现场的诉求是「点一下就演」，
 * 中间的编排越少越稳。电视自己打开页面、自己播讲解词，
 * 页面里的场景动画与设备动作由前端播放器负责（0.0.20 已打通）。
 * 这里只负责「把电视叫醒并对准那个页面」。
 */
@Service
@Validated
@Slf4j
public class HallCastServiceImpl implements HallCastService {

    /*
     * 号段：1_110_016（自研集中段）。
     *
     * 原来用的是 1_003_007_001~005，但 1_003 是 yudao-module-report 的段
     * （report 的 ErrorCodeConstants 用 1_003_000_000）。今天不冲突，
     * 上游 report 一旦加 1_003_007_00x 就是静默串号：前端按码分支会走错，
     * 而报错文案还是「展厅投屏xxx」，排查时根本想不到是报错码撞了。
     * 已核对 1_110_001~015 全被占，016 空闲。
     */
    private static final ErrorCode HALL_NOT_CONFIGURED = new ErrorCode(1_110_016_001, "展厅投屏还没配置：先填电视实体与演示页地址");
    private static final ErrorCode HALL_DISABLED = new ErrorCode(1_110_016_002, "展厅投屏已停用");
    private static final ErrorCode HALL_TV_ENTITY_MISSING = new ErrorCode(1_110_016_003, "没有配置电视实体（HA 里 androidtv 集成生成的 media_player.xxx）");
    private static final ErrorCode HALL_CAST_URL_MISSING = new ErrorCode(1_110_016_004, "没有配置演示页地址，例如 http://YOUR-HOST:18080/plan/viewer?id={planId}");
    private static final ErrorCode HALL_INSTANCE_MISSING = new ErrorCode(1_110_016_005, "没有指定 HA 实例：展厅配置里选一个，或在请求里带上 instanceId");

    /** HA 的 androidtv 集成提供的服务：在电视上执行任意 adb 命令 */
    private static final String ANDROIDTV_DOMAIN = "androidtv";
    private static final String ANDROIDTV_SERVICE = "adb_command";

    /** 投屏自动创建的分享有效期；过期后下次投屏会再建一条，不会把老链接续命 */
    private static final int CAST_SHARE_EXPIRE_DAYS = 365;

    @Resource
    private HallConfigMapper hallConfigMapper;

    @Resource
    private HaServiceClient haServiceClient;

    @Resource
    private PlanShareService planShareService;

    @Autowired
    private List<HaEndpointResolver> haEndpointResolvers;

    @Override
    public HallConfigDO getConfig() {
        return hallConfigMapper.selectCurrent();
    }

    @Override
    public Long saveConfig(HallConfigSaveReqVO reqVO) {
        HallConfigDO exists = hallConfigMapper.selectCurrent();
        HallConfigDO target = BeanUtils.toBean(reqVO, HallConfigDO.class);
        if (exists == null) {
            target.setId(null);
            hallConfigMapper.insert(target);
            return target.getId();
        }
        // 一租户一行：忽略请求里的 id，永远更新已存在的那行，避免插出第二行
        target.setId(exists.getId());
        hallConfigMapper.updateById(target);
        return exists.getId();
    }

    @Override
    public HallCastRespVO cast(HallCastReqVO reqVO) {
        long start = System.currentTimeMillis();
        HallConfigDO cfg = getConfig();
        if (cfg == null) {
            throw exception(HALL_NOT_CONFIGURED);
        }
        if (!Integer.valueOf(1).equals(cfg.getEnabled())) {
            throw exception(HALL_DISABLED);
        }
        if (StrUtil.isBlank(cfg.getTvEntityId())) {
            throw exception(HALL_TV_ENTITY_MISSING);
        }
        if (StrUtil.isBlank(cfg.getCastUrl())) {
            throw exception(HALL_CAST_URL_MISSING);
        }
        Long instanceId = reqVO.getInstanceId() != null ? reqVO.getInstanceId() : cfg.getInstanceId();
        if (instanceId == null) {
            throw exception(HALL_INSTANCE_MISSING);
        }
        HaEndpoint endpoint = resolveEndpoint(instanceId);

        HallCastRespVO resp = new HallCastRespVO();

        // ---- 第 1 步：让电视打开演示页全屏 ----
        String url = cfg.getCastUrl().replace("{planId}", String.valueOf(reqVO.getPlanId()));
        /*
         * 必须把分享 token 拼进 URL。
         *
         * /plan/viewer 不在登录白名单里，电视浏览器没有登录态，原样的 ?id={planId}
         * 只会被重定向到 /login，大屏打不开。分享链接的 token 走 @PermitAll 的
         * /saas/plan/share/public/{token}，是电视唯一能免登录拿到方案数据的入口。
         */
        String shareToken = resolveCastToken(reqVO.getPlanId());
        if (StrUtil.isNotBlank(shareToken)) {
            // 用户自己配了 ?token={token} 时先替换掉占位符，避免 URL 里留个 {token} 字面量
            url = url.replace("{token}", shareToken);
            if (!url.contains("token=")) {
                url = url + (url.contains("?") ? "&" : "?") + "token=" + shareToken;
            }
        }
        resp.setTvUrl(url);
        // 不打印 url 本身：它里面就是 token，等于分享链接的全部权限
        log.info("[cast][投屏] planId={} token={} urlHasToken={}", reqVO.getPlanId(),
                maskToken(shareToken), url.contains("token="));
        // 双引号必须带上：URL 里有 ? 和 =，adb shell 不认会截断成两个参数
        String command = "am start -a android.intent.action.VIEW -d \"" + url + "\"";
        Map<String, Object> tvData = new LinkedHashMap<>();
        tvData.put("command", command);
        JsonNode tvPayload = JsonUtils.convertObject(tvData, JsonNode.class);
        HaServiceClient.HaCallResult tvResult = haServiceClient.callService(
                endpoint, ANDROIDTV_DOMAIN, ANDROIDTV_SERVICE, cfg.getTvEntityId(),
                tvPayload, 15_000);
        resp.setTvOk(tvResult.isSuccess());
        resp.setTvMessage(tvResult.isSuccess() ? "电视已切到演示页" : tvResult.getError());
        if (!tvResult.isSuccess()) {
            // 不打印 url 原文：它整串就是分享链接（含 32 位 token），能看日志的人可以直接打开客户方案
            log.warn("[cast][电视投屏失败] entity={} urlHasToken={} token={} msg={}",
                    cfg.getTvEntityId(), url.contains("token="), maskToken(shareToken), tvResult.getError());
        }

        // ---- 第 2 步：播报讲解词（可选）----
        if (StrUtil.isNotBlank(reqVO.getTtsText()) && StrUtil.isNotBlank(cfg.getTtsEntityId())) {
            String domain = StrUtil.isNotBlank(cfg.getTtsDomain()) ? cfg.getTtsDomain() : "tts";
            String service = StrUtil.isNotBlank(cfg.getTtsService()) ? cfg.getTtsService() : "speak";
            // 部分智能音箱用 text，HA 通用 tts.speak 用 message —— 参数名可配，避免为不同厂商写两套分支
            String param = StrUtil.isNotBlank(cfg.getTtsParam()) ? cfg.getTtsParam() : "message";
            Map<String, Object> ttsData = new LinkedHashMap<>();
            ttsData.put(param, reqVO.getTtsText());
            JsonNode ttsPayload = JsonUtils.convertObject(ttsData, JsonNode.class);
            HaServiceClient.HaCallResult ttsResult = haServiceClient.callService(
                    endpoint, domain, service, cfg.getTtsEntityId(),
                    ttsPayload, 15_000);
            resp.setTtsOk(ttsResult.isSuccess());
            resp.setTtsMessage(ttsResult.isSuccess() ? "已播报讲解词" : ttsResult.getError());
            if (!ttsResult.isSuccess()) {
                log.warn("[cast][播报失败] entity={} {}.{} msg={}", cfg.getTtsEntityId(), domain, service, ttsResult.getError());
            }
        } else {
            resp.setTtsOk(false);
            resp.setTtsMessage(StrUtil.isBlank(reqVO.getTtsText()) ? "未填讲解词，跳过播报" : "未配置播报设备，跳过播报");
        }

        resp.setTotalMs(System.currentTimeMillis() - start);
        return resp;
    }

    private HaEndpoint resolveEndpoint(Long instanceId) {
        if (haEndpointResolvers == null || haEndpointResolvers.isEmpty()) {
            throw exception(HALL_INSTANCE_MISSING);
        }
        return haEndpointResolvers.get(0).resolve(instanceId);
    }

    /**
     * 取一个能给电视用的免登录 token：先复用方案下已有的有效演示分享，没有就新建一条。
     *
     * <p><b>为什么复用只筛 mode=1 而不筛 allowDevice=true</b>：{@code PlanShareServiceImpl#create}
     * 对演示模式强制把 allowDevice 置为 false（客户误点真机是事故）。投屏要的只是「能打开页面看到数据」，
     * 页面能不能控设备由 mode 决定，所以按 allowDevice=true 筛会一条都命中不了，
     * 结果每次投屏都新插一条 plan_share 记录。
     *
     * <p><b>失败不阻断投屏</b>：拿不到 token 就退化成不带的 URL（电视落到登录页），
     * 与改造前行为一致，不会比原来更差。
     */
    private String resolveCastToken(Long planId) {
        try {
            LocalDateTime now = LocalDateTime.now();
            PlanShareRespVO reusable = null;
            for (PlanShareRespVO share : planShareService.listByPlanId(planId)) {
                if (StrUtil.isBlank(share.getToken())) {
                    continue;
                }
                // 已撤销的不复用（status 为空按有效处理，与 PlanShareServiceImpl 的判断保持一致）
                if (Integer.valueOf(PlanShareDO.STATUS_REVOKED).equals(share.getStatus())) {
                    continue;
                }
                if (share.getExpireTime() != null && !share.getExpireTime().isAfter(now)) {
                    continue;
                }
                // 验收分享允许控真机，不适合长期挂在大屏上；只复用演示分享
                if (!Integer.valueOf(PlanShareDO.MODE_DEMO).equals(share.getMode())) {
                    continue;
                }
                // 同一方案可能有多条，取最新的一条，避免老链接被撤销后还在用
                if (reusable == null || (share.getId() != null && reusable.getId() != null
                        && share.getId() > reusable.getId())) {
                    reusable = share;
                }
            }
            if (reusable != null) {
                return reusable.getToken();
            }

            PlanShareCreateReqVO createReqVO = new PlanShareCreateReqVO();
            createReqVO.setPlanId(planId);
            createReqVO.setMode(PlanShareDO.MODE_DEMO);
            createReqVO.setAllowDevice(false); // 演示模式本来就会强制降级为 false，写清楚免得以为能控真机
            createReqVO.setAllowPrice(false);  // 大屏给客户看方案，不展示报价
            createReqVO.setExpireDays(CAST_SHARE_EXPIRE_DAYS);
            createReqVO.setRemark("投屏演示自动创建");
            PlanShareRespVO created = planShareService.create(createReqVO);
            if (created == null || StrUtil.isBlank(created.getToken())) {
                return null;
            }
            log.info("[cast][分享] 为方案 {} 新建投屏分享 token={}", planId, maskToken(created.getToken()));
            return created.getToken();
        } catch (Exception e) {
            log.warn("[cast][分享] 取 token 失败，本次投屏不带 token（电视可能落到登录页）：planId={} err={}",
                    planId, e.getMessage());
            return null;
        }
    }

    /** 日志里只留长度和前 4 位，够定位是哪条链接，又抄不走整串 */
    private static String maskToken(String token) {
        if (StrUtil.isBlank(token)) {
            return "none";
        }
        return "len" + token.length() + ":" + token.substring(0, Math.min(4, token.length())) + "***";
    }
}
