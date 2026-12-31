/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.linkage;

import cn.iocoder.yudao.module.saas.controller.admin.system.vo.LinkageRuleRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.LinkageRuleUpdateReqVO;

import java.util.List;

/**
 * 板块联动规则配置服务
 *
 * <p>规则的静态定义在 {@link LinkageRuleRegistry}，租户级开关与最近触发结果存在
 * {@code saas_linkage_rule}。联动本身（建单）见 {@link LinkageService}。
 */
public interface LinkageRuleService {

    /** 当前租户的联动规则清单（含未配置过、走默认关闭的规则） */
    List<LinkageRuleRespVO> getRuleList();

    /** 修改规则开关 / 自动建单使用的售后类型 */
    void updateRule(LinkageRuleUpdateReqVO reqVO);

    /**
     * 规则在当前租户下是否真正生效：已启用 且 依赖板块全部开启。
     * 没配置过行 / 已关闭 / 依赖板块被关 → false。
     */
    boolean isEnabled(String ruleCode);

    /** 规则配置里的自动建单售后类型编号；未配置返回 null */
    Long getTypeId(String ruleCode);

    /** 记录一次触发：结果文案 + 产出单号（成功失败都记，方便在页面看到最近一次为什么没成） */
    void recordTrigger(String ruleCode, String result, String ref, boolean success);
}