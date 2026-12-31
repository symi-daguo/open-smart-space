/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

/**
 * 数据范围（本模块自研，与框架 starter-biz-data-permission 无关）
 *
 * <h3>为什么不用框架的 DataPermission</h3>
 * 框架的 {@code yudao-spring-boot-starter-biz-data-permission} 在 MyBatis 拦截器层
 * 全局改写 SQL。本项目有 19 条原生聚合看板 SQL 和大量 {@code @Select} 注解 SQL，
 * 全局改写的行为面太大，回归成本高于收益（详见 {@code DeptScopeUtils} 类注释）。
 * 所以这里只定义「范围」这个业务概念，由各业务查询显式调用 {@code DeptScopeUtils} 收束。
 *
 * <h3>三种范围</h3>
 * <ul>
 *   <li>{@link #ALL}：全部数据，只给超管（system_role.code = 'super_admin'）。</li>
 *   <li>{@link #DEPT_SUB}：本部门及其所有下级部门，普通账号的默认范围。</li>
 *   <li>{@link #SELF}：仅本人创建/负责的数据，按角色配置开启（如纯业务员）。</li>
 * </ul>
 */
public enum DataScopeEnum {

    ALL(1, "全部数据"),
    DEPT_SUB(2, "本部门及下级"),
    SELF(3, "仅本人");

    private final Integer value;
    private final String label;

    DataScopeEnum(Integer value, String label) {
        this.value = value;
        this.label = label;
    }

    public Integer getValue() {
        return value;
    }

    public String getLabel() {
        return label;
    }
}
