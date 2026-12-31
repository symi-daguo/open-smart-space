/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.kb;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.kb.vo.*;
import cn.iocoder.yudao.module.saas.service.kb.BrandKbService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import cn.iocoder.yudao.framework.ratelimiter.core.annotation.RateLimiter;
import cn.iocoder.yudao.framework.ratelimiter.core.keyresolver.impl.UserRateLimiterKeyResolver;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 品牌知识库：配置管理 + 问答转发。
 *
 * 引擎（WeKnora）不在本服务内，这里只做两件事：
 *   1. 存/读「怎么连」（地址、API Key、空间、限定知识库）
 *   2. 把提问转发过去、把答案取回来
 * 这样主项目内存零增量 —— 与「不给主项目加太多内存」的约束一致。
 */
@Tag(name = "管理后台 - 品牌知识库")
@RestController
@RequestMapping("/saas/kb")
// 开关由「板块管理」在运行时控制：关闭后 ModuleSwitchFilter 让所有 /saas/kb/** 直接 404。
// 不在启动时用 @ConditionalOnProperty 摘 Bean —— 那样客户在界面上重新打开必须重启才生效。
public class BrandKbController {

    @Resource
    private BrandKbService brandKbService;

    @GetMapping("/config/page")
    @Operation(summary = "获得知识库配置分页")
    @PreAuthorize("@ss.hasPermission('saas:kb:config:query')")
    public CommonResult<PageResult<BrandKbConfigRespVO>> getConfigPage(@Valid BrandKbConfigPageReqVO reqVO) {
        return success(brandKbService.getConfigPage(reqVO));
    }

    @GetMapping("/config/enabled")
    @Operation(summary = "获得可用配置列表", description = "优先返回该品牌自己的，其次公共的")
    @PreAuthorize("@ss.hasPermission('saas:kb:chat:query')")
    public CommonResult<List<BrandKbConfigRespVO>> getEnabledConfigs(
            @RequestParam(value = "brandId", required = false) Long brandId) {
        return success(brandKbService.getEnabledConfigs(brandId));
    }

    @PostMapping("/config/create")
    @Operation(summary = "新增知识库配置")
    @PreAuthorize("@ss.hasPermission('saas:kb:config:create')")
    public CommonResult<Long> createConfig(@Valid @RequestBody BrandKbConfigSaveReqVO reqVO) {
        return success(brandKbService.createConfig(reqVO));
    }

    @PutMapping("/config/update")
    @Operation(summary = "修改知识库配置", description = "apiKey 留空表示不修改")
    @PreAuthorize("@ss.hasPermission('saas:kb:config:update')")
    public CommonResult<Boolean> updateConfig(@Valid @RequestBody BrandKbConfigSaveReqVO reqVO) {
        brandKbService.updateConfig(reqVO);
        return success(true);
    }

    @DeleteMapping("/config/delete")
    @Operation(summary = "删除知识库配置")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:kb:config:delete')")
    public CommonResult<Boolean> deleteConfig(@RequestParam("id") Long id) {
        brandKbService.deleteConfig(id);
        return success(true);
    }

    @GetMapping("/config/test")
    @Operation(summary = "测试连通性", description = "调 WeKnora 的 /health 与知识库列表，返回一句话结论")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:kb:config:test')")
    public CommonResult<String> testConnection(@RequestParam("id") Long id) {
        return success(brandKbService.testConnection(id));
    }

    @PostMapping("/ask")
    @Operation(summary = "知识库提问",
            description = "转发到品牌方部署的 WeKnora，读完 SSE 流后返回完整答案与引用")
    @PreAuthorize("@ss.hasPermission('saas:kb:chat:query')")
    // 按用户限流：每 60 秒 20 次。这个接口每次都会去打上游的 LLM，
    // 上游是按 token 计费的，不限流等于把计费开关交给用户手里。
    @RateLimiter(time = 60, count = 20, keyResolver = UserRateLimiterKeyResolver.class,
            message = "提问过于频繁，请稍后再试")
    public CommonResult<BrandKbAskRespVO> ask(@Valid @RequestBody BrandKbAskReqVO reqVO) {
        return success(brandKbService.ask(reqVO));
    }
}
