/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpacePackageDO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.iot.SpacePackageService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * package.list —— 列出已导入的 3D 空间包（只读，低风险）
 */
@Component
public class PackageListTool implements AgentToolHandler {

    @Resource
    private SpacePackageService packageService;

    @Override
    public String toolName() {
        return "package.list";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        int pageSize = Math.max(1, Math.min(ctx.pageSize(params), 50));
        PageParam pageParam = new PageParam();
        pageParam.setPageNo(1);
        pageParam.setPageSize(pageSize);
        String keyword = ctx.optString(params, "keyword");
        Long projectId = ctx.optLong(params, "projectId");

        PageResult<SpacePackageDO> page = packageService.getPackagePage(pageParam, keyword, projectId);
        List<Map<String, Object>> list = new ArrayList<>(page.getList().size());
        for (SpacePackageDO pkg : page.getList()) {
            Map<String, Object> stats = JsonUtils.parseMap(pkg.getStatsJson());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", pkg.getId());
            row.put("packageKey", pkg.getPackageId());
            row.put("version", pkg.getVersion());
            row.put("title", pkg.getTitle());
            row.put("projectId", pkg.getProjectId());
            row.put("objectCount", stats == null ? null : stats.get("object_count"));
            row.put("sceneCount", stats == null ? null : stats.get("scene_count"));
            row.put("revision", pkg.getRevision());
            row.put("status", pkg.getStatus());
            row.put("importedAt", pkg.getImportedAt());
            list.add(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", page.getTotal());
        data.put("list", list);

        String paramsText = "package.list|keyword=" + keyword + "|project=" + projectId;
        return AgentToolResult.ofQuery(data, paramsText);
    }
}
