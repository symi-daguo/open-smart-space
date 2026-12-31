/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.pay;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;

/**
 * 支付订单 DO（主站自建的微信支付 v3 通道，服务于课程报名 / 活动门票等自营业务）
 *
 * <p>金额单位是**分**（整数），与微信 v3 接口一致，避免元的小数精度问题。
 *
 * <p>表名为什么是 saas_pay_order 而不是 pay_order：启用商城模块后，yudao 官方
 * pay 模块（yudao-module-pay）的 PayOrderDO 也映射 pay_order，两套结构完全不同
 * （官方是 app_id/channel_code/price/no，这里是 order_no/amount/prepay_id/transaction_id），
 * 同表双映射必然读到不存在的列。改名后各走各表，互不干扰。
 *
 * <p>@Alias 同理：MyBatis 别名按简单类名去重（转小写后比较），两个 PayOrderDO
 * 会撞成同一个 key 导致 sqlSessionFactory 启动失败，这里显式给个唯一别名。
 */
@TableName("saas_pay_order")
@Alias("SaasPayOrderDO")
@Data
@EqualsAndHashCode(callSuper = true)
public class PayOrderDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 商户订单号，本项目生成 */
    private String orderNo;
    /** 1 课程报名 2 活动门票 3 商品 9 其它 */
    private Integer bizType;
    private String bizRef;
    private String subject;
    /** 金额，单位分 */
    private Long amount;
    private String currency;
    private String openid;
    /** 0 待支付 1 已支付 2 已关闭 3 已退款 4 支付失败 */
    private Integer status;
    private String prepayId;
    private String transactionId;
    private java.time.LocalDateTime payTime;
    private java.time.LocalDateTime expireTime;
    private String callbackRaw;
    private String remark;
}
