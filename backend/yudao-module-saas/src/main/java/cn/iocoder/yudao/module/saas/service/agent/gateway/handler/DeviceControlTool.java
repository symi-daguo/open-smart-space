/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceControlReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceControlRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.iot.DeviceService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_TOOL_FAILED;

/**
 * device.control —— 控制单台设备（高风险，默认标记 needConfirm）
 *
 * 三条边界：
 *   ① 一次只控一台。批量控制的正确形态是建一个场景再 scene.dispatch，
 *      而不是让网关循环调 HA —— 那样中途失败无法回滚，调用方也不知道哪台没成；
 *   ② HA 服务白名单在 DeviceService.controlDevice 内部（按 domain 校验），
 *      这里不重复实现，否则两处白名单会漂移；
 *   ③ 执行完回读一次状态（DeviceService 内部已做），返回值里带 state，
 *      调用方不用再查一遍就知道有没有生效。
 */
@Component
public class DeviceControlTool implements AgentToolHandler {

    @Resource
    private DeviceService deviceService;

    @Override
    public String toolName() {
        return "device.control";
    }

    @Override
    @SuppressWarnings("unchecked")
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        DeviceControlReqVO reqVO = new DeviceControlReqVO();
        reqVO.setDeviceId(ctx.requireLong(params, "deviceId"));
        reqVO.setService(ctx.requireString(params, "service"));
        Object data = params == null ? null : params.get("data");
        if (data instanceof Map<?, ?> map) {
            reqVO.setData((Map<String, Object>) map);
        }

        DeviceControlRespVO resp = deviceService.controlDevice(reqVO);
        if (Boolean.FALSE.equals(resp.getSuccess())) {
            // 不能抛裸 RuntimeException：那会被全局异常处理器包成「系统异常」，
            // 调用方拿到 500 + 一句「系统异常」，既不能判断是设备离线、实例不可达
            // 还是 HA 拒绝了这个服务，也没法据此决定「重试」还是「告警」。
            // 这里转成带原因的业务异常，把 HA 的原始消息透出去。
            throw exception(AGENT_GATEWAY_TOOL_FAILED, "device.control",
                    StrUtil.blankToDefault(resp.getMessage(), "设备无响应")
                            + "（httpStatus=" + resp.getHttpStatus() + "）");
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("deviceId", reqVO.getDeviceId());
        result.put("service", reqVO.getService());
        result.put("success", resp.getSuccess());
        result.put("stateAfter", resp.getState());

        String paramsText = "device.control|device=" + reqVO.getDeviceId()
                + "|service=" + reqVO.getService()
                + "|data=" + reqVO.getData();
        return AgentToolResult.ofWrite(result, reqVO.getDeviceId(), paramsText);
    }

}
