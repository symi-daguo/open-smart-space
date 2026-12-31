/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.pay;

import cn.iocoder.yudao.module.saas.controller.admin.pay.vo.PayVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.pay.PayOrderDO;

import java.util.List;

/**
 * 支付订单 Service
 *
 * <p><b>本模块只准备接口，不做真机验证</b>。未配置商户号时下单会抛出带明确原因的异常，
 * 不会静默失败，也不会因为缺配置而空指针。
 */
public interface PayService {

    /** 下单：落库 + 调微信 JSAPI 预下单 + 返回前端调起参数 */
    PayVO.CreateResp createOrder(PayVO.CreateReq reqVO);

    /**
     * 处理微信回调
     *
     * @return 给微信的应答 JSON（成功 {"code":"SUCCESS"}，失败 {"code":"FAIL","message":"..."}）
     */
    String handleNotify(String timestamp, String nonce, String body, String signature);

    PayOrderDO query(String orderNo);

    void close(String orderNo);

    List<PayOrderDO> getMyOrders(String openid, int limit);
}
