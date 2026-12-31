/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.kb;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.kb.vo.*;

import java.util.List;

public interface BrandKbService {

    PageResult<BrandKbConfigRespVO> getConfigPage(BrandKbConfigPageReqVO reqVO);

    List<BrandKbConfigRespVO> getEnabledConfigs(Long brandId);

    Long createConfig(BrandKbConfigSaveReqVO reqVO);

    void updateConfig(BrandKbConfigSaveReqVO reqVO);

    void deleteConfig(Long id);

    /**
     * 连通性测试：调 WeKnora 的 /health，再试着取一次知识库列表。
     * 返回可直接展示给人的一句话结论。
     */
    String testConnection(Long id);

    /** 提问：转发到 WeKnora，把 SSE 流读完拼成完整答案返回 */
    BrandKbAskRespVO ask(BrandKbAskReqVO reqVO);
}
