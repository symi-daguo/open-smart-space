/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.TemplatePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.TemplateRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.TemplateSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectTemplateDO;
import cn.iocoder.yudao.module.saas.service.project.ProjectTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 施工模板
 *
 * 模板决定「建项目时铺哪 8 个阶段、每个阶段有哪 5 个操作」。
 * 权限单独一段（saas:project-template:*），和项目本身的增删改分开授权：
 * 模板是公司级配置，不该让每个项目经理都能改。
 */
@Tag(name = "管理后台 - 施工模板")
@RestController
@RequestMapping("/saas/project-template")
@Validated
public class ProjectTemplateController {

    @Resource
    private ProjectTemplateService projectTemplateService;

    @PostMapping("/create")
    @Operation(summary = "创建施工模板")
    @PreAuthorize("@ss.hasPermission('saas:project-template:create')")
    public CommonResult<Long> createTemplate(@Valid @RequestBody TemplateSaveReqVO createReqVO) {
        return success(projectTemplateService.createTemplate(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改施工模板")
    @PreAuthorize("@ss.hasPermission('saas:project-template:update')")
    public CommonResult<Boolean> updateTemplate(@Valid @RequestBody TemplateSaveReqVO updateReqVO) {
        projectTemplateService.updateTemplate(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除施工模板", description = "已用该模板建过的项目不受影响，任务已经独立成行")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project-template:delete')")
    public CommonResult<Boolean> deleteTemplate(@RequestParam("id") Long id) {
        projectTemplateService.deleteTemplate(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得施工模板")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:project-template:query')")
    public CommonResult<TemplateRespVO> getTemplate(@RequestParam("id") Long id) {
        return success(BeanUtils.toBean(projectTemplateService.getTemplate(id), TemplateRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得施工模板分页")
    @PreAuthorize("@ss.hasPermission('saas:project-template:query')")
    public CommonResult<PageResult<TemplateRespVO>> getTemplatePage(@Valid TemplatePageReqVO pageReqVO) {
        PageResult<ProjectTemplateDO> pageResult = projectTemplateService.getTemplatePage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, TemplateRespVO.class));
    }

    @GetMapping("/list")
    @Operation(summary = "获得启用的施工模板列表", description = "项目表单下拉用，只返回 status=0 的")
    @PreAuthorize("@ss.hasPermission('saas:project:query')")
    public CommonResult<List<TemplateRespVO>> getTemplateList() {
        return success(BeanUtils.toBean(projectTemplateService.getEnabledTemplateList(), TemplateRespVO.class));
    }
}
