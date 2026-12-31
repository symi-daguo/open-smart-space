/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.kb;

import cn.iocoder.yudao.module.saas.controller.admin.kb.vo.BrandKbAskRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.BrandKbConfigDO;

/**
 * 问答引擎抽象：把「怎么回答」和「配置怎么管」拆开
 *
 * 现在有两类实现：
 *   1. {@link BuiltinKbAnswerEngine} —— provider = "builtin"，文档在本地库里，
 *      检索 + 大模型都在本进程内完成（本文件所在方案）；
 *   2. 品牌方自建的 WeKnora —— provider = "weknora"，只做转发（见 BrandKbServiceImpl）。
 *
 * 为什么要接口而不是 if/else：两类实现的依赖完全不同（一个要 pgvector + Tika，
 * 一个要 HttpClient + SSE 解析），塞在一个类里会让那个类同时依赖两条链路；
 * 而且以后接第三个引擎（比如云厂商知识库 API）时，只需要新增一个实现，
 * 分发处一行不用改。
 */
public interface KbAnswerEngine {

    /**
     * 这个引擎能不能处理该 provider
     *
     * 用字符串而不是枚举：provider 存在库里的 brand_kb_config.provider 是文本列，
     * 加新引擎不需要改枚举 + 改表里的历史数据。
     */
    boolean supports(String provider);

    /**
     * 回答一个问题
     *
     * @param cfg   知识库配置（含品牌、租户、上游地址等）
     * @param query 用户问题
     * @return 固定的响应形状（answer / references / costMs），前端已按它渲染
     */
    BrandKbAskRespVO ask(BrandKbConfigDO cfg, String query);
}
