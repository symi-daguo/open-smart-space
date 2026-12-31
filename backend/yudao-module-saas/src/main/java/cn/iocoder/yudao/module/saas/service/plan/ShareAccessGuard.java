/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil;
import cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 分享页访问限流
 *
 * <p><b>为什么要自己做，而不是用 {@code @RateLimiter} 注解</b>：
 * 注解只支持单窗口。分享页需要**三层**同时生效（分钟防刷 / IP 日限 / 单链接日限），
 * 而且超限时要给客户一句人话（「链接今天的访问次数用完了」），
 * 不是抛一个通用的 429。
 *
 * <h3>三层限额，各拦一种情况</h3>
 * <table>
 *   <tr><th>维度</th><th>拦什么</th></tr>
 *   <tr><td>单 IP / 分钟</td><td>反复刷新、脚本轮询</td></tr>
 *   <tr><td>单 IP + 单链接 / 天</td><td>同一个销售反复演示同一份方案（也防单点滥用）</td></tr>
 *   <tr><td>单链接 / 天</td><td>token 被猜到后大规模轮询（单链接总量兜底）</td></tr>
 * </table>
 *
 * <p><b>额度是「给人看」的量级</b>：正常打开一次分享页只调这一个接口，
 * 客户看一遍 1~3 次。门店给客户演示同一份方案，一天几十次也远没到上限。
 * 所以额度卡的是「机器」不是「人」。
 *
 * <p>Redis 计数，进程重启不清零；key 带 TTL，不会无限堆积。
 */
@Slf4j
@Component
public class ShareAccessGuard {

    private static final String KEY_MINUTE = "saas:share:rl:m:";
    private static final String KEY_IP_DAY = "saas:share:rl:id:";
    private static final String KEY_TOKEN_DAY = "saas:share:rl:td:";

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /** 单 IP 每分钟上限：防「反复刷新」和脚本。正常浏览 1~3 次/分钟。 */
    @Value("${yudao.plan.share.rate-limit.per-minute:30}")
    private int perMinute;

    /** 单 IP + 单链接每天上限：防单点滥用（含同一办公室 NAT 共用出口的宽容量） */
    @Value("${yudao.plan.share.rate-limit.per-ip-per-day:400}")
    private int perIpPerDay;

    /** 单链接每天总访问上限：token 泄露后的总量兜底 */
    @Value("${yudao.plan.share.rate-limit.per-token-per-day:3000}")
    private int perTokenPerDay;

    /** 分享页设备控制每分钟上限：独立额度，不吃「看方案」的 30 次/分钟 */
    @Value("${yudao.plan.share.rate-limit.control-per-minute:60}")
    private int controlPerMinute;

    /** 分享页回执提交每分钟上限：正常客户 1~2 次，脚本刷回执没有意义，卡 10 次 */
    @Value("${yudao.plan.share.rate-limit.receipt-per-minute:10}")
    private int receiptPerMinute;

    /** 分享页活动上报每分钟上限：翻页 / 停留轨迹，正常浏览每分钟十几次，卡 120 次兜底 */
    @Value("${yudao.plan.share.rate-limit.activity-per-minute:120}")
    private int activityPerMinute;

    /**
     * 分享页活动上报限流
     *
     * <p>独立分钟桶（key 前缀 {@code act:}）：活动轨迹是前端定时上报的写操作，
     * 被脚本刷会淹没时间线；与看方案 / 控设备 / 回执各用一个额度，互不挤占。
     *
     * @param ip 客户端 IP
     */
    public void checkActivity(String ip) {
        hit(KEY_MINUTE + "act:" + StrUtil.blankToDefault(ip, "unknown"),
                Duration.ofMinutes(1), activityPerMinute,
                PlanDesignerErrorCode.SHARE_RATE_LIMITED_MINUTE);
    }

    /**
     * 分享页回执提交限流
     *
     * <p>和「看方案」「控设备」各用一个分钟桶（key 前缀 {@code rcpt:}）：
     * 回执会落库并出现在销售的回执列表里，属于「写」操作 ——
     * 被脚本刷几千条会把销售的回执队列淹没，但正常客户填一次就该成功，
     * 所以额度按人（10 次/分钟，够改三次错别字 + 换三种回执类型）。
     *
     * @param ip 客户端 IP
     */
    public void checkReceipt(String ip) {
        hit(KEY_MINUTE + "rcpt:" + StrUtil.blankToDefault(ip, "unknown"),
                Duration.ofMinutes(1), receiptPerMinute,
                PlanDesignerErrorCode.SHARE_RECEIPT_RATE_LIMITED);
    }

    /**
     * 分享页设备控制限流
     *
     * <p>为什么要和 {@link #check} 分开：<b>「看方案」和「控真机」的滥用代价差一个量级</b>。
     * 看方案刷太快最多是带宽和计数；控设备刷太快是真的把客户家的继电器反复通断。
     * 所以控设备单独一个分钟桶（key 前缀 {@code ctl:}），
     * 既不会被看方案的 30 次/分钟拦掉正常操作，也不会让控设备的脚本吃掉看方案的额度。
     *
     * <p>日额度不套用这里的 400/3000 —— 那是「人看页面」的量级，
     * 客户在现场调光调色可能点上百次，用同一个上限会把正常验收锁死。
     *
     * <p>按 IP 计而不是按 token 计：脚本换个 token 就绕过 token 维度，
     * 而同一出口 IP 是它绕不掉的那个。
     *
     * @param ip 客户端 IP
     */
    public void checkControl(String ip) {
        hit(KEY_MINUTE + "ctl:" + StrUtil.blankToDefault(ip, "unknown"),
                Duration.ofMinutes(1), controlPerMinute,
                PlanDesignerErrorCode.SHARE_RATE_LIMITED_MINUTE);
    }

    /**
     * 访问前调用；超限直接抛业务异常（带客户能看懂的话）
     *
     * @param token 分享 token
     * @param ip    客户端 IP
     */
    public void check(String token, String ip) {
        String clientIp = StrUtil.blankToDefault(ip, "unknown");

        // 1) 分钟级：单 IP —— 拦「反复刷新」和脚本轮询
        hit(KEY_MINUTE + clientIp, Duration.ofMinutes(1), perMinute,
                PlanDesignerErrorCode.SHARE_RATE_LIMITED_MINUTE);

        // 2) 日级：单 IP + 单链接 —— 拦单点滥用（含 NAT 共用出口的宽容量）
        hit(KEY_IP_DAY + clientIp + ":" + token, Duration.ofDays(1), perIpPerDay,
                PlanDesignerErrorCode.SHARE_RATE_LIMITED_IP_DAY);

        // 3) 日级：单链接总量 —— token 泄露后的兜底
        hit(KEY_TOKEN_DAY + token, Duration.ofDays(1), perTokenPerDay,
                PlanDesignerErrorCode.SHARE_RATE_LIMITED_TOKEN_DAY);
    }

    /**
     * 计数 + 判断
     *
     * <p>用 INCR 而不是「GET 再 SET」：并发下 GET/SET 会丢计数，INCR 是原子的。
     */
    private void hit(String key, Duration ttl, int limit, ErrorCode errorCode) {
        Long count;
        try {
            count = stringRedisTemplate.opsForValue().increment(key);
            // 第一次访问才设 TTL：每次访问都刷新 TTL 会变成「滑动窗口永不过期」
            if (count != null && count == 1L) {
                stringRedisTemplate.expire(key, ttl);
            }
        } catch (RuntimeException e) {
            /*
             * Redis 挂了不能把客户挡在门外 —— 分享页是给人看的，不是登录入口。
             * 记一条 warn，放行这一次（限流是防滥用，不是安全边界）。
             */
            log.warn("[share-guard] Redis 计数失败，本次放行：{}", e.getMessage());
            return;
        }
        if (count != null && count > limit) {
            log.warn("[share-guard] 访问超限 key={} count={} limit={}", key, count, limit);
            throw ServiceExceptionUtil.exception(errorCode);
        }
    }
}
