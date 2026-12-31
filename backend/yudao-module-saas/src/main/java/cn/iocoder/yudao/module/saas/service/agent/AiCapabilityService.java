/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiCapabilityRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiCapabilitySaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiCapabilityStatusRespVO;

import java.util.List;

/**
 * AI 能力配置（llm / asr / ocr）Service。
 */
public interface AiCapabilityService {

    /** 固定按 llm / asr / ocr 顺序返回三项；未配置也返回默认行，apiKey 仅掩码 */
    List<AiCapabilityRespVO> list();

    /** 按 (租户, 能力) upsert；apiKey 留空保留原值，__CLEAR__ 清空 */
    Boolean save(AiCapabilitySaveReqVO reqVO);

    /** 探测三项能力可用性：llm 已配置即 available；asr / ocr 探 /health */
    AiCapabilityStatusRespVO status();
}
