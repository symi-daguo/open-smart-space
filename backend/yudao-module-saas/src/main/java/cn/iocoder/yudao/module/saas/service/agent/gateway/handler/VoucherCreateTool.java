/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.VoucherSaveReqVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.finance.VoucherService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * finance.voucher —— 登记一笔收支（高风险，默认标记 needConfirm）
 *
 * 为什么这条最危险：其余工具错了能改回来（灯再关一次、场景再发一次），
 * 唯独错账不能删 —— 会计流水只增不改不删，冲正要走反向凭证，
 * 一笔脏账会永久留在账上。所以它默认 needConfirm = true，管理员关掉这个开关
 * 才允许机器人直接写（网关按 need_confirm 拦）。
 *
 * 三个硬约束（与后台一致，不在这里重复实现，只保证参数传对）：
 *   ① bizType=1 收入必须有 incomeType，=2 支出必须有 expenseType；
 *   ② amount 必须 > 0；
 *   ③ payTime 必填，不让 agent 依赖服务器时钟 —— 补录昨天的账要能指定时间。
 */
@Component
public class VoucherCreateTool implements AgentToolHandler {

    @Resource
    private VoucherService voucherService;

    @Override
    public String toolName() {
        return "finance.voucher";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        VoucherSaveReqVO reqVO = new VoucherSaveReqVO();
        reqVO.setDeptId(ctx.requireLong(params, "deptId"));
        /*
         * 记账必须校验门店归属：deptId 是模型从对话里提取的，模型可能编一个别的门店。
         * 只靠参数不校验等于把「往任意门店记一笔账」的口子交给了模型。
         * 超管不限；普通账号只能记本人部门及下级（与后台凭证创建的 assertSameDept 同一套口径）。
         */
        ctx.assertDept(reqVO.getDeptId());
        reqVO.setAmount(ctx.requireDecimal(params, "amount"));
        reqVO.setProjectId(ctx.optLong(params, "projectId"));
        reqVO.setCustomerId(ctx.optLong(params, "customerId"));
        reqVO.setPayMethod(ctx.optInt(params, "payMethod"));
        reqVO.setAccount(ctx.optString(params, "account"));
        reqVO.setRemark(ctx.optString(params, "remark"));

        /*
         * payTime 不填就按「此刻」记账。
         *
         * 原来这里是硬性必填，结果模型被问「登记一笔 500 元收入」时经常不带时间，
         * 工具直接报「payTime 必填」，用户看到的是执行失败 —— 而他根本没打算补录历史账。
         * 「补录昨天的账」这种场景用户会明说时间，模型自然会带上 payTime，
         * 所以不填按当前时间才是符合直觉的默认。
         */
        /*
         * 类别兜底：收入填「其他」、支出填「其他」。
         *
         * 下游要求 bizType=1 必须有 incomeType、=2 必须有 expenseType，但模型经常只给金额。
         * 直接报「必须选择收入类别」对用户没意义 —— 他只是想记一笔账。
         * 「其他」是库里已有的合法值，且确认卡上会把类别显示出来，用户看得到、能纠正。
         */
        Integer bizType = ctx.optInt(params, "bizType");
        if (bizType == null) {
            bizType = 1;
        }
        String incomeType = ctx.optString(params, "incomeType");
        String expenseType = ctx.optString(params, "expenseType");
        if (bizType == 1 && (incomeType == null || incomeType.isBlank())) {
            incomeType = "其他";
        }
        if (bizType == 2 && (expenseType == null || expenseType.isBlank())) {
            expenseType = "其他";
        }
        reqVO.setBizType(bizType);
        reqVO.setIncomeType(incomeType);
        reqVO.setExpenseType(expenseType);

        String payTime = ctx.optString(params, "payTime");
        if (payTime == null || payTime.isBlank()) {
            payTime = LocalDateTime.now().withNano(0).toString().replace('T', ' ');
        }
        try {
            reqVO.setPayTime(LocalDateTime.parse(payTime.trim().replace(' ', 'T')));
        } catch (Exception e) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                    cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_PARAM_INVALID,
                    "payTime", "格式应为 yyyy-MM-dd HH:mm:ss，实际是「" + payTime + "」");
        }

        Long voucherId = voucherService.createVoucher(reqVO);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("voucherId", voucherId);
        result.put("bizType", reqVO.getBizType());
        result.put("amount", reqVO.getAmount());

        // 摘要里刻意不写 remark：备注可能含客户姓名/手机号等个人信息，
        // 摘要会永久留在审计表里，写进去等于给敏感信息又开了一个副本
        String paramsText = "finance.voucher|dept=" + reqVO.getDeptId()
                + "|bizType=" + reqVO.getBizType()
                + "|amount=" + reqVO.getAmount()
                + "|project=" + reqVO.getProjectId()
                + "|payTime=" + payTime;
        return AgentToolResult.ofWrite(result, voucherId, paramsText);
    }

}
