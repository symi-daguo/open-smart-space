/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.PrdProduct3dModelDO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.product.ProductModelService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * product.model.list —— 查询产品的 3D 模型（只读，低风险）
 *
 * <p>为什么必须带 status：同一个产品同一 LOD 会有多行（换模型是「新增 + 旧行停用」），
 * 只回「有哪些文件」看不出当前生效的是哪一版，模型会拿着旧 hash 的地址去做判断。
 */
@Component
public class ProductModelListTool implements AgentToolHandler {

    @Resource
    private ProductModelService productModelService;

    @Override
    public String toolName() {
        return "product.model.list";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Long productId = ctx.requireLong(params, "productId");

        List<PrdProduct3dModelDO> rows = productModelService.listByProduct(productId);
        List<Map<String, Object>> list = new ArrayList<>(rows.size());
        for (PrdProduct3dModelDO row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.getId());
            item.put("lod", row.getLod());
            item.put("fileUrl", row.getFileUrl());
            item.put("fileHash", row.getFileHash());
            item.put("fileSize", row.getFileSize());
            item.put("triangles", row.getTriangles());
            item.put("bbox", parseBbox(row.getBbox()));
            item.put("materialStyle", row.getMaterialStyle());
            // 0=停用（历史版本） 1=启用
            item.put("status", row.getStatus());
            item.put("createTime", row.getCreateTime());
            list.add(item);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("productId", productId);
        data.put("total", list.size());
        data.put("list", list);

        return AgentToolResult.ofQuery(data, "product.model.list|productId=" + productId);
    }

    /** bbox 在库里是 JSON 字符串，回给模型时还原成对象；脏数据置 null，不抛异常 */
    private Object parseBbox(String bbox) {
        if (bbox == null || bbox.isBlank()) {
            return null;
        }
        try {
            return JsonUtils.parseTree(bbox);
        } catch (Exception ignored) {
            return null;
        }
    }

}
