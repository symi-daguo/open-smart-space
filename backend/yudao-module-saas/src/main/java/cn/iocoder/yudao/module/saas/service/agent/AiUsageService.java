/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiUsageRecordPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiUsageRecordReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiUsageRecordRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiUsageSummaryRespVO;

/**
 * AI 调用用量账本 Service。
 */
public interface AiUsageService {

    /**
     * 记一条用量。同 {@code requestId} 幂等：已有记录直接返回已有编号，不重复累计。
     *
     * @param reqVO  用量内容
     * @param userId 调用用户编号（可空）
     * @return 记录编号
     */
    Long record(AiUsageRecordReqVO reqVO, Long userId);

    /** 用量分页查询 */
    PageResult<AiUsageRecordRespVO> page(AiUsageRecordPageReqVO reqVO);

    /** 用量汇总（按天 / 按场景聚合），days 夹到 1..90 */
    AiUsageSummaryRespVO summary(Integer days);
}
