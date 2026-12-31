/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceTransformRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceTransformSaveReqVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.iot.SpaceTransformService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * object.transform —— 保存对象位姿 / 缩放覆盖（中风险）
 */
@Component
public class ObjectTransformTool implements AgentToolHandler {

    @Resource
    private SpaceTransformService transformService;

    @Override
    public String toolName() {
        return "object.transform";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        SpaceTransformSaveReqVO reqVO = new SpaceTransformSaveReqVO();
        reqVO.setPackageId(ctx.requireLong(params, "packageId"));
        reqVO.setObjectId(ctx.requireString(params, "objectId"));

        // 兼容嵌套 anchor 对象 {x,y,z}；非空时服务端优先于扁平 anchorX/Y/Z
        Object anchorRaw = params.get("anchor");
        if (anchorRaw instanceof Map) {
            Map<String, Object> anchorMap = (Map<String, Object>) anchorRaw;
            SpaceTransformSaveReqVO.Anchor anchor = new SpaceTransformSaveReqVO.Anchor();
            anchor.setX(ctx.optDecimal(anchorMap, "x"));
            anchor.setY(ctx.optDecimal(anchorMap, "y"));
            anchor.setZ(ctx.optDecimal(anchorMap, "z"));
            reqVO.setAnchor(anchor);
        }
        reqVO.setAnchorX(ctx.optDecimal(params, "anchorX"));
        reqVO.setAnchorY(ctx.optDecimal(params, "anchorY"));
        reqVO.setAnchorZ(ctx.optDecimal(params, "anchorZ"));
        reqVO.setRotX(ctx.optDecimal(params, "rotX"));
        reqVO.setRotY(ctx.optDecimal(params, "rotY"));
        reqVO.setRotYDeg(ctx.optDecimal(params, "rotYDeg"));
        reqVO.setRotZ(ctx.optDecimal(params, "rotZ"));
        reqVO.setScaleX(ctx.optDecimal(params, "scaleX"));
        reqVO.setScaleY(ctx.optDecimal(params, "scaleY"));
        reqVO.setScaleZ(ctx.optDecimal(params, "scaleZ"));
        reqVO.setExpectedRevision(ctx.optInt(params, "expectedRevision"));

        SpaceTransformRespVO resp = transformService.upsert(reqVO);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("transformId", resp.getId());
        data.put("packageId", resp.getPackageId());
        data.put("objectId", resp.getObjectId());
        data.put("anchor", resp.getAnchor());
        data.put("anchorX", resp.getAnchorX());
        data.put("anchorY", resp.getAnchorY());
        data.put("anchorZ", resp.getAnchorZ());
        data.put("rotX", resp.getRotX());
        data.put("rotY", resp.getRotY());
        data.put("rotZ", resp.getRotZ());
        data.put("scaleX", resp.getScaleX());
        data.put("scaleY", resp.getScaleY());
        data.put("scaleZ", resp.getScaleZ());
        data.put("source", resp.getSource());
        data.put("revision", resp.getRevision());

        String paramsText = "object.transform|package=" + reqVO.getPackageId()
                + "|object=" + reqVO.getObjectId();
        return AgentToolResult.ofWrite(data, resp.getId(), paramsText);
    }
}
