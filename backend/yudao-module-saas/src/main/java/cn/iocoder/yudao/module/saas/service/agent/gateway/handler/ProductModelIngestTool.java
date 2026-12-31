/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductModelIngestReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductModelIngestRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.product.ProductModelService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_PARAM_INVALID;
import static cn.iocoder.yudao.module.saas.enums.ProductModelErrorCode.PRODUCT_MODEL_BASE64_INVALID;

/**
 * product.model.ingest —— 上传产品 3D 模型（写操作，高风险）
 *
 * <p><b>为什么走 base64 而不是 URL/文件流</b>
 * 网关对外只有 JSON（一把 Key + 一个 POST），没有 multipart 通道；
 * 设计师本机导出 GLB 后 base64 内联是最少环节的做法。L2 上限 500KB，base64 后约 667KB，
 * 单次 2MB 的入参上限足够覆盖，且在上限处直接拒，不做「先解码再发现太大」的无用功。
 *
 * <p><b>校验为什么不在这里做</b>
 * 尺寸/面数/体积/包围盒的判定全部由 {@link ProductModelService#ingest} 统一负责，
 * REST 上传与 Agent 上传走同一条实现 —— 两条入口两套校验，迟早会有一条漏掉。
 */
@Component
public class ProductModelIngestTool implements AgentToolHandler {

    /** glbBase64 单次上限：2MB（字符数）。L2 的 500KB 文件 base64 后约 667KB */
    private static final int MAX_BASE64_CHARS = 2 * 1024 * 1024;

    @Resource
    private ProductModelService productModelService;

    @Override
    public String toolName() {
        return "product.model.ingest";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Long productId = ctx.requireLong(params, "productId");
        int lod = ctx.requireLong(params, "lod").intValue();

        ProductModelIngestReqVO reqVO = new ProductModelIngestReqVO();
        reqVO.setProductId(productId);
        reqVO.setLod(lod);
        reqVO.setExpectW(ctx.requireDecimal(params, "expectW"));
        reqVO.setExpectH(ctx.requireDecimal(params, "expectH"));
        reqVO.setExpectD(ctx.requireDecimal(params, "expectD"));
        reqVO.setMaterialStyle(ctx.optString(params, "materialStyle"));

        String glbBase64 = ctx.requireString(params, "glbBase64");
        if (glbBase64.length() > MAX_BASE64_CHARS) {
            // 先看长度再解码：2MB 的 base64 解出来就是 1.5MB 字节，白占一次内存
            throw exception(AGENT_GATEWAY_PARAM_INVALID, "glbBase64",
                    "超过单次 2MB 上限（当前 " + glbBase64.length() + " 字符）");
        }
        byte[] glb = decodeBase64(glbBase64);

        ProductModelIngestRespVO resp = productModelService.ingest(reqVO, glb);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", resp.getId());
        data.put("productId", productId);
        data.put("lod", resp.getLod());
        data.put("fileUrl", resp.getFileUrl());
        data.put("fileSize", resp.getFileSize());
        data.put("fileHash", resp.getFileHash());
        data.put("triangles", resp.getTriangles());
        data.put("bbox", resp.getBbox());

        String paramsText = "product.model.ingest|productId=" + productId
                + "|lod=" + lod
                + "|expect=" + reqVO.getExpectW() + "x" + reqVO.getExpectH() + "x" + reqVO.getExpectD() + "mm"
                + "|style=" + reqVO.getMaterialStyle()
                // 只记 base64 长度，绝不把文件内容写进审计表
                + "|glbBase64Chars=" + glbBase64.length();
        return AgentToolResult.ofWrite(data, resp.getId(), paramsText);
    }

    /**
     * 解码 base64
     *
     * <p>容忍两种常见形态：纯 base64，以及 {@code data:model/gltf-binary;base64,...} 的 data URI
     * （设计师从浏览器/工具里复制出来经常带前缀，直接报「非法 Base64」会让人排查半天）。
     */
    private byte[] decodeBase64(String raw) {
        String value = raw.trim();
        int comma = value.indexOf(',');
        if (value.startsWith("data:") && comma > 0) {
            value = value.substring(comma + 1);
        }
        value = value.replaceAll("\\s", "");
        if (value.isEmpty()) {
            throw exception(PRODUCT_MODEL_BASE64_INVALID, "内容为空");
        }
        try {
            return Base64.getDecoder().decode(value);
        } catch (IllegalArgumentException e) {
            throw exception(PRODUCT_MODEL_BASE64_INVALID, e.getMessage());
        }
    }

}
