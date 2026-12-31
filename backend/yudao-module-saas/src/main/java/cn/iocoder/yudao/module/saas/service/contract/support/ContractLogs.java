/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.contract.support;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.type.TypeReference;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 签署证据链（sign_log）的构造
 *
 * <h3>记什么、为什么</h3>
 * 每条记录 = 一次「对合同的动作」：动作名、发生时间、操作人（id + 姓名）、IP、UA、当时的 hash、备注。
 * 这几项在纠纷里各有用处：
 * <ul>
 *   <li>时间 + hash：证明「这个版本的文件在什么时候就已经存在」</li>
 *   <li>操作人 + IP + UA：证明「是谁在什么设备上点的」——「不是我签的」是最常见的抗辩</li>
 *   <li>备注：作废原因、重新生成的原因，事后没人记得</li>
 * </ul>
 *
 * <h3>只追加，不改写</h3>
 * 永远在数组尾部 append，不修改历史条目 —— 证据链一旦允许编辑，就等于没有。
 * （真正的防篡改靠 content_hash 哈希链，sign_log 是「给人看的上下文」，
 *   两者互补：hash 证明文件没变，sign_log 说明文件为什么变成这样。）
 */
@Slf4j
public final class ContractLogs {

    public static final String ACTION_GENERATE = "generate";
    public static final String ACTION_SIGN = "sign";
    public static final String ACTION_VOID = "void";

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    /** UA 常见 150~250 字符，留 255 足够，再长就是探测流量 */
    private static final int UA_MAX_LENGTH = 255;

    private ContractLogs() {
    }

    /**
     * 追加一条记录，返回新的 JSON 数组字符串
     *
     * @param existingJson 现有 sign_log（可为空 / null / 脏数据）
     * @param action       动作，见本类常量
     * @param contentHash  该动作完成时的文件 hash，可为 null（作废时没有新文件）
     * @param remark       备注
     */
    public static String append(String existingJson, String action, String contentHash, String remark) {
        List<Map<String, Object>> logs = parse(existingJson);
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("action", action);
        entry.put("time", LocalDateTime.now().format(TIME_FMT));
        entry.put("userId", safeUserId());
        entry.put("userName", safeUserName());
        entry.put("ip", safeClientIp());
        entry.put("userAgent", safeUserAgent());
        entry.put("contentHash", contentHash);
        entry.put("remark", remark);
        logs.add(entry);
        return JsonUtils.toJsonString(logs);
    }

    /** 历史数据可能是 null / 空串 / 半截 JSON：一律当空数组，不让一次追加把整条链丢掉 */
    private static List<Map<String, Object>> parse(String existingJson) {
        if (!StringUtils.hasText(existingJson)) {
            return new ArrayList<>();
        }
        try {
            // 用 TypeReference 而不是 parseArray(json, Map.class)：
            // 后者推断出的元素类型是原始 Map，赋给 List<Map<String,Object>> 会报
            // 「推论变量 T 具有不兼容的等式约束条件」。这里要做元素级泛型，必须走 TypeReference。
            List<Map<String, Object>> list = JsonUtils.parseObject(existingJson,
                    new TypeReference<List<Map<String, Object>>>() {
                    });
            return list == null ? new ArrayList<>() : new ArrayList<>(list);
        } catch (Exception e) {
            log.warn("[parse][sign_log 解析失败，按空数组重建] json={}", existingJson, e);
            return new ArrayList<>();
        }
    }

    private static Long safeUserId() {
        try {
            return SecurityFrameworkUtils.getLoginUserId();
        } catch (Exception e) {
            return null;
        }
    }

    private static String safeUserName() {
        try {
            return SecurityFrameworkUtils.getLoginUserNickname();
        } catch (Exception e) {
            return null;
        }
    }

    /** 无请求上下文（定时任务 / 内部调用）时 ServletUtils 会抛异常，这里静默降级 */
    private static String safeClientIp() {
        try {
            return ServletUtils.getClientIP();
        } catch (Exception e) {
            return null;
        }
    }

    private static String safeUserAgent() {
        try {
            String ua = ServletUtils.getUserAgent();
            if (ua == null) {
                return null;
            }
            return ua.length() > UA_MAX_LENGTH ? ua.substring(0, UA_MAX_LENGTH) : ua;
        } catch (Exception e) {
            return null;
        }
    }

}
