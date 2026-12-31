/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.pay;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.pay.PayOrderDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface SaasPayOrderMapper extends BaseMapperX<PayOrderDO> {

    default PayOrderDO selectByOrderNo(String orderNo) {
        List<PayOrderDO> list = selectList(new LambdaQueryWrapperX<PayOrderDO>()
                .eq(PayOrderDO::getOrderNo, orderNo)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    default List<PayOrderDO> selectListByOpenid(String openid, int limit) {
        return selectList(new LambdaQueryWrapperX<PayOrderDO>()
                .eq(PayOrderDO::getOpenid, openid)
                .orderByDesc(PayOrderDO::getId)
                .last("LIMIT " + limit));
    }
}
