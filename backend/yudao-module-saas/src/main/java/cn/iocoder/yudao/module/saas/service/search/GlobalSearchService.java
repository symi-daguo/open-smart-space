/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.search;

import cn.iocoder.yudao.module.saas.controller.admin.search.vo.GlobalSearchRespVO;

/**
 * 全局命令面板搜索服务
 *
 * <p>按当前登录用户被授权的实体类型分别检索；无权限的类型不查询、不返回。
 * 所有结果遵循既有数据范围（部门 / 租户），手机号等敏感字段出参前脱敏。</p>
 */
public interface GlobalSearchService {

    /**
     * 全局搜索
     *
     * @param keyword 关键词（可空，空白返回空结果）
     * @param limit   单类结果上限（服务端夹取到 1..20）
     * @return 聚合结果
     */
    GlobalSearchRespVO globalSearch(String keyword, Integer limit);
}
