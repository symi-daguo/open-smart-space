/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.pay;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.pay.vo.PayVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.pay.PayOrderDO;
import cn.iocoder.yudao.module.saas.dal.mysql.pay.SaasPayOrderMapper;
import cn.iocoder.yudao.module.saas.framework.wxpay.WxPayClient;
import cn.iocoder.yudao.module.saas.framework.wxpay.WxPayProperties;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 支付订单 Service 实现
 *
 * <p><b>两个必须做对的点</b>：
 * <ol>
 *   <li><b>回调必须幂等</b>：微信失败会重试 15 次，同一条通知处理两次不能重复发货。
 *       靠 {@code UPDATE ... WHERE status=0} 条件更新，第二次影响 0 行就当已处理，照样回 SUCCESS；</li>
 *   <li><b>先落库再调微信</b>：用户看到付款弹窗后点取消，微信侧没单、我们侧也没记录，
 *       事后完全查不到「他想付但没付」。先落 PENDING 再调，未付款客户不丢。</li>
 * </ol>
 */
@Service
@Validated
@Slf4j
public class PayServiceImpl implements PayService {

    private static final ErrorCode ORDER_NOT_EXISTS = new ErrorCode(1_003_011_001, "支付订单不存在");
    private static final ErrorCode PAY_NOT_CONFIGURED = new ErrorCode(1_003_011_003,
            "微信支付还没开通：请在 yudao.wxpay 下配置商户号与证书后再试");
    // 微信支付失败必须把上游原因带出来，否则对账时只有「失败」两个字，无从排查。
    private static final ErrorCode PAY_CALL_FAILED = new ErrorCode(1_003_011_004, "调用微信支付失败：{}");

    private static final int STATUS_PENDING = 0;
    private static final int STATUS_PAID = 1;
    private static final int STATUS_CLOSED = 2;
    private static final int STATUS_FAILED = 4;

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    @Resource
    private SaasPayOrderMapper orderMapper;
    @Resource
    private WxPayClient wxPayClient;
    @Resource
    private WxPayProperties wxPayProperties;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PayVO.CreateResp createOrder(PayVO.CreateReq reqVO) {
        return TenantUtils.execute(reqVO.getTenantId(), () -> doCreateOrder(reqVO));
    }

    private PayVO.CreateResp doCreateOrder(PayVO.CreateReq reqVO) {
        // 未配置就直接拒，不落库：一张注定付不了的 PENDING 订单只会污染对账
        if (!wxPayProperties.isReady()) {
            throw exception(PAY_NOT_CONFIGURED);
        }
        PayOrderDO order = new PayOrderDO();
        order.setOrderNo(nextOrderNo());
        order.setBizType(reqVO.getBizType() == null ? 9 : reqVO.getBizType());
        order.setBizRef(reqVO.getBizRef());
        order.setSubject(reqVO.getSubject());
        order.setAmount(reqVO.getAmount());
        order.setCurrency("CNY");
        order.setOpenid(reqVO.getOpenid());
        order.setStatus(STATUS_PENDING);
        order.setExpireTime(LocalDateTime.now().plusHours(2));
        order.setRemark(reqVO.getRemark());
        // 先落库：用户后面点取消，我们至少知道「他发起过支付但没付」
        orderMapper.insert(order);

        // 走到这里说明配置齐了；证书读不到 / 微信返回错误时转成可读提示，
        // 不要让它变成「系统异常」—— 运维看到那句话根本不知道该去哪改
        String prepayId;
        try {
            prepayId = wxPayClient.jsapiPrepay(
                    order.getOrderNo(), order.getSubject(), order.getAmount(), order.getOpenid());
        } catch (IllegalStateException e) {
            log.warn("[createOrder][调用微信失败] orderNo={} err={}", order.getOrderNo(), e.getMessage());
            throw exception(PAY_CALL_FAILED, e.getMessage());
        }

        PayOrderDO update = new PayOrderDO();
        update.setId(order.getId());
        update.setPrepayId(prepayId);
        orderMapper.updateById(update);

        PayVO.CreateResp resp = new PayVO.CreateResp();
        resp.setOrderNo(order.getOrderNo());
        resp.setPrepayId(prepayId);
        resp.setAmount(order.getAmount());
        resp.setPayParams(wxPayClient.buildJsapiPayParams(prepayId));
        return resp;
    }

    /**
     * 商户订单号：P + 14 位时间 + 6 位随机
     *
     * <p>不用数据库自增：订单号会出现在微信账单和对账文件里，自增号能把日单量看光。
     */
    private String nextOrderNo() {
        return "P" + LocalDateTime.now().format(NO_FMT)
                + String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String handleNotify(String timestamp, String nonce, String body, String signature) {
        // 验签不过一律拒。回调是「给钱就发货」的入口，宁可漏处理也不能放行伪造通知
        if (!wxPayClient.verifyNotify(timestamp, nonce, body, signature)) {
            log.warn("[handleNotify][验签失败，拒绝] ts={} nonce={}", timestamp, nonce);
            return "{\"code\":\"FAIL\",\"message\":\"验签失败\"}";
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            String orderNo = root.path("resource").path("out_trade_no").asText();
            // v3 回调的 resource 是加密的；这里只在解密后才有 out_trade_no。
            // 未配 APIv3 密钥时拿不到，直接按「已受理但不处理」应答，避免微信无限重试。
            if (StrUtil.isBlank(orderNo)) {
                String plainOrderNo = root.path("out_trade_no").asText();
                if (StrUtil.isBlank(plainOrderNo)) {
                    log.warn("[handleNotify][报文里没有订单号，无法处理] body={}", StrUtil.maxLength(body, 200));
                    return "{\"code\":\"SUCCESS\",\"message\":\"已受理\"}";
                }
                orderNo = plainOrderNo;
            }
            String transactionId = root.path("resource").path("transaction_id").asText();
            PayOrderDO order = orderMapper.selectByOrderNo(orderNo);
            if (order == null) {
                log.warn("[handleNotify][订单不存在] orderNo={}", orderNo);
                return "{\"code\":\"SUCCESS\",\"message\":\"订单不存在，已忽略\"}";
            }

            // 幂等：只有 PENDING 才改得动。重复通知影响 0 行，照样回 SUCCESS，微信就不重试了
            int rows = orderMapper.update(null, new LambdaUpdateWrapper<PayOrderDO>()
                    .set(PayOrderDO::getStatus, STATUS_PAID)
                    .set(PayOrderDO::getPayTime, LocalDateTime.now())
                    .set(PayOrderDO::getTransactionId, transactionId)
                    .set(PayOrderDO::getCallbackRaw, body)
                    .eq(PayOrderDO::getId, order.getId())
                    .eq(PayOrderDO::getStatus, STATUS_PENDING));
            if (rows == 0) {
                log.info("[handleNotify][重复通知，已忽略] orderNo={}", orderNo);
            } else {
                log.info("[handleNotify][支付成功] orderNo={} transactionId={}", orderNo, transactionId);
            }
            return "{\"code\":\"SUCCESS\",\"message\":\"成功\"}";
        } catch (Exception e) {
            log.error("[handleNotify][处理回调异常]", e);
            return "{\"code\":\"FAIL\",\"message\":\"处理失败\"}";
        }
    }

    @Override
    public PayOrderDO query(String orderNo) {
        return validateOrder(orderNo);
    }

    @Override
    public void close(String orderNo) {
        PayOrderDO order = validateOrder(orderNo);
        if (order.getStatus() != null && order.getStatus() == STATUS_PAID) {
            throw exception(new ErrorCode(1_003_011_002, "已支付的订单不能关闭"));
        }
        // 微信侧也关一次；未配置时只改本地状态，不阻断后台操作
        try {
            wxPayClient.closeOrder(orderNo);
        } catch (Exception e) {
            log.warn("[close][微信侧关单失败，仅改本地状态] orderNo={} err={}", orderNo, e.getMessage());
        }
        orderMapper.update(null, new LambdaUpdateWrapper<PayOrderDO>()
                .set(PayOrderDO::getStatus, STATUS_CLOSED)
                .eq(PayOrderDO::getId, order.getId())
                .ne(PayOrderDO::getStatus, STATUS_PAID));
    }

    @Override
    public List<PayOrderDO> getMyOrders(String openid, int limit) {
        return orderMapper.selectListByOpenid(openid, limit <= 0 ? 20 : limit);
    }

    private PayOrderDO validateOrder(String orderNo) {
        PayOrderDO order = StrUtil.isBlank(orderNo) ? null : orderMapper.selectByOrderNo(orderNo);
        if (order == null) {
            throw exception(ORDER_NOT_EXISTS);
        }
        return order;
    }
}
