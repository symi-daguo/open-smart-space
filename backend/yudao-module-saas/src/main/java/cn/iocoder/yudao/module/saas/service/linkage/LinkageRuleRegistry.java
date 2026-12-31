/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.linkage;

import java.util.List;

/**
 * 板块联动规则注册表（代码里的静态定义）
 *
 * <p>「规则是什么」写在代码里，「开不开、参数是什么、上次什么时候触发过」落在租户表
 * {@code saas_linkage_rule} 里。新增一条联动只需在这里登记一行 + 在对应业务流程里调一次
 * {@link LinkageService}，不需要给每个租户补数据（没配置过 = 未启用）。
 *
 * <p>每条规则都声明依赖的板块：依赖板块被关掉时规则不允许启用、也不会触发 ——
 * 否则会出现「工单板块关了，后台还在偷偷建工单」这种对不上的状态。
 */
public final class LinkageRuleRegistry {

    /** 项目验收通过 → 自动生成售后回访工单 */
    public static final String RULE_ACCEPTANCE_FOLLOWUP = "acceptance.followup";

    /** 设备严重告警 → 自动生成售后工单 */
    public static final String RULE_ALERT_AFTERSALE = "alert.aftersale";

    /**
     * 一条联动规则的定义
     *
     * @param code        规则编码（存表 saas_linkage_rule.rule_code）
     * @param name        规则名称
     * @param description 规则做什么
     * @param triggerDesc 什么时候触发
     * @param dependsOn   依赖的板块编码（ModuleRegistry 里的 code）
     */
    public record RuleDef(String code, String name, String description, String triggerDesc,
                          List<String> dependsOn) {
    }

    public static final List<RuleDef> ALL = List.of(
            new RuleDef(RULE_ACCEPTANCE_FOLLOWUP,
                    "验收通过 → 回访工单",
                    "项目验收单被确认「通过」时，自动为该项目客户建一张售后回访工单（来源记为项目转售后，状态待派单），提醒客服回访交付效果。",
                    "项目验收单确认通过（含最终阶段与中间阶段）",
                    List.of("project", "aftersale")),
            new RuleDef(RULE_ALERT_AFTERSALE,
                    "严重告警 → 售后工单",
                    "告警扫描产生「严重」级别的设备告警时，若设备挂在某客户项目下，自动为该客户建一张售后工单（来源记为内部创建，状态待派单）。",
                    "告警扫描落库「严重」级别设备告警事件（同一规则同一设备 10 分钟去重）",
                    List.of("iot", "aftersale")));

    private LinkageRuleRegistry() {
    }

    public static RuleDef get(String code) {
        if (code == null) {
            return null;
        }
        for (RuleDef def : ALL) {
            if (def.code().equals(code)) {
                return def;
            }
        }
        return null;
    }
}