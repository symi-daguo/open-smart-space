/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 告警通知发送器（群机器人 Webhook）
 *
 * 只做一件事：把一段文本 POST 到群机器人 webhook。
 *   POST {webhook}
 *   {"msgtype":"text","text":{"content":"..."}}
 *   返回 {"errcode":0,"errmsg":"ok"}
 *
 * webhook 从配置读，不硬编码：
 *   saas.iot.alert.wecom-webhook: https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=xxx
 * 没配时**不报错**，返回「未配置」状态 —— 告警事件照样落库，
 * 只是 notify_status = 2。理由：告警首先要能查到，通知是锦上添花；
 * 因为没配 webhook 就整条告警不落库，等于把最关键的证据丢了。
 *
 * 注意 webhook 里的 key 等同于群机器人口令，任何时候都不要打进日志。
 */
@Slf4j
@Component
public class AlertNotifier {

    /** 配置项名，写在这里是为了让运维搜得到（也便于 test-notify 报错时提示改哪里） */
    public static final String WEBHOOK_CONFIG_KEY = "saas.iot.alert.wecom-webhook";

    /** 群机器人响应很快，5 秒足够；超时不能太长，否则会拖住整轮扫描 */
    private static final int TIMEOUT_MS = 5_000;

    @Value("${saas.iot.alert.wecom-webhook:}")
    private String webhook;

    /** 是否配置了 webhook */
    public boolean isConfigured() {
        return StringUtils.hasText(webhook);
    }

    /**
     * 发送一条文本消息
     *
     * 不抛异常：通知失败只是事件上的一个字段（notify_status=3 + notify_error），
     * 让异常冒出去会打断整轮告警扫描。
     */
    public NotifyResult sendText(String content) {
        if (!isConfigured()) {
            return NotifyResult.notConfigured();
        }
        Map<String, Object> text = new LinkedHashMap<>();
        text.put("content", content);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("msgtype", "text");
        body.put("text", text);
        try {
            String response = cn.hutool.http.HttpRequest.post(webhook.trim())
                    .header("Content-Type", "application/json")
                    .timeout(TIMEOUT_MS)
                    .body(JsonUtils.toJsonString(body))
                    .execute()
                    .body();
            if (!StringUtils.hasText(response)) {
                return NotifyResult.failed("群机器人返回空响应");
            }
            JSONObject json = JSONUtil.parseObj(response);
            int errcode = json.getInt("errcode", -1);
            if (errcode == 0) {
                return NotifyResult.ok();
            }
            return NotifyResult.failed("errcode=" + errcode + "，errmsg=" + json.getStr("errmsg"));
        } catch (RuntimeException e) {
            // 网络不通 / 响应不是 JSON / DNS 失败都走这里。日志里只说原因，不带 webhook
            log.warn("[sendText][群机器人通知发送失败] {}", e.getMessage());
            return NotifyResult.failed(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
    }

    /** 发送结果，status 与 iot_alert_event.notify_status 一套取值 */
    @Data
    public static class NotifyResult {

        private int status;
        private String error;

        public static NotifyResult ok() {
            NotifyResult result = new NotifyResult();
            result.setStatus(1);
            return result;
        }

        public static NotifyResult notConfigured() {
            NotifyResult result = new NotifyResult();
            result.setStatus(2);
            result.setError("未配置 " + WEBHOOK_CONFIG_KEY);
            return result;
        }

        public static NotifyResult failed(String error) {
            NotifyResult result = new NotifyResult();
            result.setStatus(3);
            result.setError(error);
            return result;
        }

        public boolean isSent() {
            return status == 1;
        }
    }

}
