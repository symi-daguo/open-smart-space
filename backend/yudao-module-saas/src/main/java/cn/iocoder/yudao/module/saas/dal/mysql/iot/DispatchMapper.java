/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.iot;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DispatchPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DispatchDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;

/**
 * 下发记录 Mapper
 *
 * 只提供「插入 + 查询」，**刻意不提供 delete / update 的语义化封装**：
 * 业务代码唯一能改的一处是 DispatchServiceImpl#finishDispatch 的结果回填，
 * 且带 status 前置条件，从 SQL 层保证不会被覆盖第二次。
 */
@Mapper
public interface DispatchMapper extends BaseMapperX<DispatchDO> {

    default PageResult<DispatchDO> selectPage(DispatchPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<DispatchDO>()
                .eqIfPresent(DispatchDO::getSceneId, reqVO.getSceneId())
                .eqIfPresent(DispatchDO::getInstanceId, reqVO.getInstanceId())
                .eqIfPresent(DispatchDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(DispatchDO::getStatus, reqVO.getStatus())
                .geIfPresent(DispatchDO::getCreateTime, reqVO.getCreateTimeBegin())
                .leIfPresent(DispatchDO::getCreateTime, reqVO.getCreateTimeEnd())
                .orderByDesc(DispatchDO::getId)
                // 列表页不展示 payload / result 两个大 jsonb：几百条记录全带回来会让接口很慢，
                // 详情页再按 id 单独取。
                // 注意 select(...) 的返回类型是 LambdaQueryWrapper（不是 X），必须放在链尾，
                // 否则后面的 XxxIfPresent 方法就接不上了。
                .select(DispatchDO::getId, DispatchDO::getSceneId, DispatchDO::getInstanceId,
                        DispatchDO::getProjectId, DispatchDO::getStatus, DispatchDO::getTotalActions,
                        DispatchDO::getSuccessActions, DispatchDO::getFailedActions, DispatchDO::getErrorMsg,
                        DispatchDO::getOperator, DispatchDO::getRemark, DispatchDO::getDispatchedAt,
                        DispatchDO::getFinishedAt, DispatchDO::getCreateTime));
    }

    /** 统计用：某时间点之后，命中给定状态的下发条数 */
    default Long selectCountByStatusesSince(Collection<Integer> statuses, LocalDateTime since) {
        return selectCount(new LambdaQueryWrapperX<DispatchDO>()
                .in(DispatchDO::getStatus, statuses)
                .ge(DispatchDO::getCreateTime, since));
    }

}
