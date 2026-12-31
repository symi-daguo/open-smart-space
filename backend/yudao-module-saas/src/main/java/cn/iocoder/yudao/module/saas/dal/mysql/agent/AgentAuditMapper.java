/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.agent;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentAuditPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentAuditDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;

/**
 * Agent 审计日志 Mapper
 *
 * 故意继承普通 BaseMapper 而不是 BaseMapperX：这张表没有 deleted 字段，
 * 也没有 selectOne / 批量插入这类管理面才需要的动作 —— 本轮只读。
 * 分页也自己拼 Page 再转 PageResult，不为了一个方法去用带逻辑删除语义的基类。
 */
@Mapper
public interface AgentAuditMapper extends BaseMapper<AgentAuditDO> {

    default PageResult<AgentAuditDO> selectPage(AgentAuditPageReqVO reqVO) {
        LambdaQueryWrapperX<AgentAuditDO> wrapper = new LambdaQueryWrapperX<AgentAuditDO>()
                .eqIfPresent(AgentAuditDO::getApiKeyId, reqVO.getApiKeyId())
                .eqIfPresent(AgentAuditDO::getToolName, reqVO.getToolName())
                .geIfPresent(AgentAuditDO::getCreateTime, reqVO.getStartTime())
                .leIfPresent(AgentAuditDO::getCreateTime, reqVO.getEndTime())
                .orderByDesc(AgentAuditDO::getCreateTime)
                .orderByDesc(AgentAuditDO::getId);
        Page<AgentAuditDO> page = selectPage(
                new Page<>(reqVO.getPageNo(), reqVO.getPageSize()), wrapper);
        return new PageResult<>(page.getRecords(), page.getTotal());
    }

}
