/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SceneTemplateDO;
import cn.iocoder.yudao.module.saas.service.iot.SceneTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 场景模板（配方库）
 *
 * 和 {@code /saas/iot/scene} 的分工：
 *   那边是「这个项目实际要执行的场景」，是租户数据，可改可发；
 *   这边是「行业标配的 10 套配方」，是平台预置，只读（复制成本租户数据才可改）。
 */
@Tag(name = "管理后台 - IoT 场景模板")
@RestController
@RequestMapping("/saas/iot/scene-template")
@Validated
public class SceneTemplateController {

    @Resource
    private SceneTemplateService sceneTemplateService;

    @GetMapping("/list")
    @Operation(summary = "模板列表", description = "平台级模板（全租户共享）+ 本租户自建，按 sort 排序")
    @PreAuthorize("@ss.hasPermission('saas:iot:scene:create')")
    public CommonResult<List<Map<String, Object>>> list() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (SceneTemplateDO t : sceneTemplateService.listVisibleTemplates()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", t.getId());
            row.put("code", t.getCode());
            row.put("name", t.getName());
            row.put("category", t.getCategory());
            row.put("description", t.getDescription());
            row.put("iconKey", t.getIconKey());
            row.put("sort", t.getSort());
            // 平台级（tenant_id=0）前端要标「官方」，租户自建的可以删改
            row.put("official", t.getTenantId() == null || t.getTenantId() == 0L);
            row.put("actions", parseActions(t.getActionsJson()));
            out.add(row);
        }
        return success(out);
    }

    @GetMapping("/preview")
    @Operation(summary = "预演：该模板应用到该项目能匹配到几台设备",
            description = "先看再点。哪些动作找不到设备会明确列出来，不让用户点完才发现一半是空的")
    @PreAuthorize("@ss.hasPermission('saas:iot:scene:create')")
    public CommonResult<Map<String, Object>> preview(
            @Parameter(description = "模板编号", required = true) @RequestParam("templateId") @NotNull Long templateId,
            @Parameter(description = "项目编号", required = true) @RequestParam("projectId") @NotNull Long projectId) {
        return success(sceneTemplateService.previewApply(templateId, projectId));
    }

    @PostMapping("/apply")
    @Operation(summary = "把模板应用到项目，生成一条草稿场景")
    @PreAuthorize("@ss.hasPermission('saas:iot:scene:create')")
    public CommonResult<Long> apply(@RequestBody @Validated ApplyReqVO reqVO) {
        return success(sceneTemplateService.applyToProject(reqVO.getTemplateId(), reqVO.getProjectId()));
    }

    /** 模板里的动作原样回给前端展示（前端要知道「这个模板干了什么」才敢点应用） */
    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> parseActions(String json) {
        try {
            Map<String, Object> root = JsonUtils.parseObject(json, Map.class);
            Object list = root == null ? null : root.get("actions");
            return list instanceof List<?> l ? (List<Map<String, Object>>) l : List.of();
        } catch (Exception e) {
            return List.of();
        }
    }

    @Data
    public static class ApplyReqVO {
        @NotNull(message = "模板编号不能为空")
        private Long templateId;
        @NotNull(message = "项目编号不能为空")
        private Long projectId;
    }
}
