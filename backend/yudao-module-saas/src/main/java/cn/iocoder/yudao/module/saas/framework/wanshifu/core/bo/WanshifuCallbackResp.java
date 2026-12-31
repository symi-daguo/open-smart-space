/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.wanshifu.core.bo;

import lombok.Data;

/**
 * 万师傅回调响应的<b>固定格式</b>。
 *
 * <p>文档原文（服务节点通知 → 响应参数规范）：
 * <pre>
 * retCode  String  请求结果状态码. 200: 请求成功
 * retMsg   String  请求响应消息
 * retData  String  请求响应结果
 * </pre>
 *
 * <p><b>为什么不能用项目里的 CommonResult</b>：
 * CommonResult 序列化出来是 {@code {"code":0,"data":true}}，
 * 万师傅只认 {@code retCode == "200"}，拿不到就判定失败并**反复重试**。
 * 实测踩过一次：接口看着 200 返回成功，其实对方在疯狂重推。
 *
 * <p><b>retCode 是字符串不是数字</b>：文档给的是 String，用 "200" 而不是 200。
 *
 * <p><b>为什么即使处理失败也返回 200</b>：文档特别说明——
 * 业务上不允许操作时必须返回 200，否则对方会做无效重试，
 * 重试数量多了会给双方系统都带来压力。原文已经落日志，事后能补处理。
 */
@Data
public class WanshifuCallbackResp {

    private String retCode;

    private String retMsg;

    private String retData;

    public static WanshifuCallbackResp ok() {
        return of("200", "", "");
    }

    public static WanshifuCallbackResp ok(String msg) {
        return of("200", msg == null ? "" : msg, "");
    }

    public static WanshifuCallbackResp of(String retCode, String retMsg, String retData) {
        WanshifuCallbackResp r = new WanshifuCallbackResp();
        r.setRetCode(retCode);
        r.setRetMsg(retMsg == null ? "" : retMsg);
        r.setRetData(retData == null ? "" : retData);
        return r;
    }
}
