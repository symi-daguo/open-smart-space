/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSearchFieldSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSortItemReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerSearchFieldDO;
import jakarta.validation.Valid;

import java.util.List;
import java.util.Map;

/**
 * 客户搜索字段 Service
 *
 * 「搜索字段」= 客户列表能做哪些筛选。管理员在配置页维护元数据，
 * 业务员在客户列表页看到的是渲染结果（见 CustomerDynamicFilter.vue）。
 *
 * 与 CustomerFieldService 的区别（两个名字很像，别混）：
 *   CustomerFieldService  → crm_field_def，决定客户**表单里额外填什么**；
 *   CustomerSearchFieldService → crm_search_field，决定客户**列表里能按什么筛**。
 * 两者互不依赖：一个字段可以只在表单里填、不参与筛选，反之亦然。
 */
public interface CustomerSearchFieldService {

    /** 全部配置（配置页用，含停用项），按 sort 升序 */
    List<CustomerSearchFieldDO> getFieldList();

    /** 启用中的配置（客户列表筛选区渲染用） */
    List<CustomerSearchFieldDO> getEnabledFieldList();

    /** 新增，返回编号 */
    Long createField(@Valid CustomerSearchFieldSaveReqVO reqVO);

    /** 修改 */
    void updateField(@Valid CustomerSearchFieldSaveReqVO reqVO);

    /** 删除（纯配置，删了不影响任何业务数据） */
    void deleteField(Long id);

    /** 批量排序（上下移 / 拖拽后整体提交） */
    void updateSort(List<CustomerSortItemReqVO> list);

    /**
     * 支持的筛选维度：fieldKey → 该维度固定的字段类型
     *
     * 暴露出来是为了让 Controller 能回给前端渲染「可选维度」下拉，
     * 避免前端再抄一份白名单（抄了必然漂，最后表现为「选了一个后端不认的维度」）。
     */
    Map<String, Integer> getSupportedKeys();
}
