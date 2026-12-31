/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.idempotency;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.idempotency.SaasIdempotencyRecordDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;

@Mapper
public interface SaasIdempotencyRecordMapper extends BaseMapperX<SaasIdempotencyRecordDO> {

    /**
     * 取同一租户 + 用户 + 幂等键下未过期的有效记录。
     *
     * <p>唯一索引（tenant_id, user_id, idem_key）保证不会并存两条；这里再按
     * expire_time > now 过滤，过期记录视为不存在，允许同 key 重新提交。
     */
    default SaasIdempotencyRecordDO selectActiveByKey(Long tenantId, Long userId, String idemKey) {
        return selectOne(new LambdaQueryWrapperX<SaasIdempotencyRecordDO>()
                .eq(SaasIdempotencyRecordDO::getTenantId, tenantId)
                .eq(SaasIdempotencyRecordDO::getUserId, userId)
                .eq(SaasIdempotencyRecordDO::getIdemKey, idemKey)
                .gt(SaasIdempotencyRecordDO::getExpireTime, LocalDateTime.now()));
    }
}
