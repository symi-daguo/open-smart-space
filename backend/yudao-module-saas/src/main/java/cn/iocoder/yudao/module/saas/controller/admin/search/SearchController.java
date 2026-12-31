/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.search;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.search.vo.GlobalSearchRespVO;
import cn.iocoder.yudao.module.saas.service.search.GlobalSearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 全局命令面板搜索接口。
 *
 * <p>端点本身仅要求登录；客户 / 项目 / 产品 / 接待 / 任务各类型的可见性
 * 在服务层按既有权限码判断，无权限类型不查询、不返回。</p>
 */
@Tag(name = "管理后台 - 全局搜索")
@RestController
@RequestMapping("/saas/search")
@Validated
public class SearchController {

    @Resource
    private GlobalSearchService globalSearchService;

    @GetMapping("/global")
    @Operation(summary = "全局命令面板搜索", description = "按当前用户权限与数据范围检索客户 / 项目 / 产品 / 接待 / 任务")
    public CommonResult<GlobalSearchRespVO> globalSearch(
            @Parameter(description = "关键词") @RequestParam(required = false) String keyword,
            @Parameter(description = "单类结果上限（1..20）") @RequestParam(required = false) Integer limit) {
        return success(globalSearchService.globalSearch(keyword, limit));
    }
}
