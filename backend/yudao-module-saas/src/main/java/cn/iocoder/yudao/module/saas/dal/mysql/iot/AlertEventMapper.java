/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.iot;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.AlertEventPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.AlertEventDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;

/**
 * 告警事件 Mapper
 *
 * 这张表没有 deleted 列，但 BaseMapperX 只提供分页/计数这类通用能力，
 * 不给实体拼逻辑删除条件（那是 BaseDO 上 @TableLogic 的事），所以可以放心用。
 */
@Mapper
public interface AlertEventMapper extends BaseMapperX<AlertEventDO> {

    default PageResult<AlertEventDO> selectPage(AlertEventPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AlertEventDO>()
                .eqIfPresent(AlertEventDO::getRuleId, reqVO.getRuleId())
                .eqIfPresent(AlertEventDO::getObjectType, reqVO.getObjectType())
                .eqIfPresent(AlertEventDO::getObjectId, reqVO.getObjectId())
                .likeIfPresent(AlertEventDO::getObjectName, reqVO.getObjectName())
                .eqIfPresent(AlertEventDO::getLevel, reqVO.getLevel())
                .eqIfPresent(AlertEventDO::getNotifyStatus, reqVO.getNotifyStatus())
                .geIfPresent(AlertEventDO::getCreateTime, reqVO.getCreateTimeBegin())
                .leIfPresent(AlertEventDO::getCreateTime, reqVO.getCreateTimeEnd())
                .orderByDesc(AlertEventDO::getCreateTime)
                .orderByDesc(AlertEventDO::getId));
    }

    /**
     * 去重判断：同一规则同一对象在 since 之后有没有落过事件
     *
     * 「同一规则同一对象 10 分钟内只落一条」就是靠这个查询实现的（见 AlertServiceImpl）。
     * 走 idx_iot_alert_event_dedup (tenant_id, rule_id, object_id, create_time DESC)。
     *
     * 已知边界：两台机器在同一毫秒各查到 0 条时可能各插一条（读已提交下没有行锁）。
     * 这是刻意不修的 —— 加唯一约束会误伤「同一个对象连续两天各报一次」，
     * 而重复一条日志的代价远小于漏报。单实例部署下不存在这个问题。
     */
    default Long countRecent(Long ruleId, Long objectId, LocalDateTime since) {
        return selectCount(new LambdaQueryWrapperX<AlertEventDO>()
                .eq(AlertEventDO::getRuleId, ruleId)
                .eq(AlertEventDO::getObjectId, objectId)
                .ge(AlertEventDO::getCreateTime, since));
    }

}
