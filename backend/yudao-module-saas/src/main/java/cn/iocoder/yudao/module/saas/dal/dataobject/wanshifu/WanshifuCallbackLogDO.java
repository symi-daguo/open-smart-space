/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.wanshifu;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 万师傅回调日志 DO。
 *
 * <p><b>为什么不继承 TenantBaseDO</b>：
 * 万师傅回调是第三方服务器直接推过来的，<b>没有登录态、没有 tenant-id 请求头</b>，
 * 租户上下文是空的。继承 TenantBaseDO 会让拦截器尝试补 tenant_id 时取到 null 而报错。
 * 这里用独立的 tenant_id 字段（默认 0，表示"平台级日志"），
 * 由 Service 在落库前显式赋值——比让拦截器去猜更可控。
 *
 * <p>表结构见 {@code backend/sql/wanshifu-callback-log.sql}
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("biz_wanshifu_callback_log")
@KeySequence("biz_wanshifu_callback_log_seq")
public class WanshifuCallbackLogDO extends BaseDO {

    // ---------- BaseDO 已包含：creator / createTime / updater / updateTime / deleted ----------

    private Long id;

    /** 租户编号；回调场景固定 0（平台级） */
    private Long tenantId;

    /** 回调类型：order=下单结果  node=服务节点 */
    private String callbackType;

    /** 万师傅订单号（能从报文解析出来就填） */
    private String thirdOrderNo;

    /** 回调原文，原样保存 */
    private String rawBody;

    /** 验签结果：true=通过 false=不通过 null=未开启验签 */
    private Boolean signValid;

    /** 处理结果：success=已处理 skipped=跳过 failed=失败 */
    private String processResult;

    /** 失败原因 */
    private String errorMsg;
}
