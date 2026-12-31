/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.wanshifu;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.wanshifu.WanshifuCallbackLogDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 万师傅回调日志 Mapper。
 */
@Mapper
public interface WanshifuCallbackLogMapper extends BaseMapperX<WanshifuCallbackLogDO> {
}
