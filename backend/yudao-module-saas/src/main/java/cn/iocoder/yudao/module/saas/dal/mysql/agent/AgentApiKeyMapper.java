/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.agent;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentKeyPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentApiKeyDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Agent API Key Mapper
 *
 * 租户条件由 TenantLineInnerInterceptor 自动追加，这里不手写 tenant_id。
 * 可能拿多行的查询一律 selectList + LIMIT 1，不用 selectOne
 * （MP 3.5.17 + PG 下 selectOne 拿多行会抛 "statement closed"，与本模块其它 Mapper 保持一致）。
 */
@Mapper
public interface AgentApiKeyMapper extends BaseMapperX<AgentApiKeyDO> {

    default PageResult<AgentApiKeyDO> selectPage(AgentKeyPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AgentApiKeyDO>()
                .eqIfPresent(AgentApiKeyDO::getRobotUserId, reqVO.getRobotUserId())
                .eqIfPresent(AgentApiKeyDO::getStatus, reqVO.getStatus())
                .orderByDesc(AgentApiKeyDO::getId));
    }

    /**
     * 按前缀定位唯一候选行 —— 校验链路的入口。
     *
     * key_prefix 上有唯一索引，正常情况下最多命中一行；
     * 仍然用 LIMIT 1 兜底（索引可能是后加的、历史数据可能带重复），
     * 命中多行时取哪一行都不可接受，但至少不要抛异常把校验链路打挂。
     */
    default AgentApiKeyDO selectByKeyPrefix(String keyPrefix) {
        List<AgentApiKeyDO> list = selectList(new LambdaQueryWrapperX<AgentApiKeyDO>()
                .eq(AgentApiKeyDO::getKeyPrefix, keyPrefix)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

}
