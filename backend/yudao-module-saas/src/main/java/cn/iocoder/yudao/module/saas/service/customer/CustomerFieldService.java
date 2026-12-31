/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerFieldDefSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerFieldSortReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerFieldDefDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 客户自定义字段 Service
 *
 * 两块职责分开看：
 *   1. 字段定义（crm_field_def）：租户在「客户字段」配置页里维护的元数据；
 *   2. 字段值（crm_customer_field_value）：客户表单里填的具体内容，
 *      key 用字段编码（不是 id），见 CustomerFieldDefDO.fieldKey 的注释。
 */
public interface CustomerFieldService {

    // ==================== 字段定义 ====================

    /** 全部字段定义（配置页用，含停用项），按 sort 升序 */
    List<CustomerFieldDefDO> getFieldList();

    /** 启用中的字段定义（客户表单渲染用） */
    List<CustomerFieldDefDO> getEnabledFieldList();

    /** 新增字段定义，返回编号 */
    Long createField(@Valid CustomerFieldDefSaveReqVO reqVO);

    /** 修改字段定义；改编码会连带迁移历史值 */
    void updateField(@Valid CustomerFieldDefSaveReqVO reqVO);

    /** 删除字段定义（连带清理该字段的所有值，同一个事务） */
    void deleteField(Long id);

    /** 批量排序（上下移 / 拖拽后整体提交） */
    void updateSort(List<CustomerFieldSortReqVO> list);

    // ==================== 字段值 ====================

    /**
     * 保存某客户的扩展字段值
     *
     * 语义：按 key 增量覆盖，不整体清空 ——
     *   - values 为 null 表示「本次不动扩展字段」（老调用方 / 导入不传）；
     *   - 某 key 传空串表示「清空这个字段的值」；
     *   - 未出现的 key 保持原值（停用字段的值不会因为表单只提交启用字段而丢掉）。
     *
     * @param customerId 客户编号
     * @param values     字段编码 -> 值
     */
    void saveCustomerFieldValues(Long customerId, Map<String, String> values);

    /** 读某客户的扩展字段值（字段编码 -> 值），空值不返回 */
    Map<String, String> getCustomerFieldValues(Long customerId);

    /** 删客户时连带清理（逻辑删除） */
    void deleteCustomerFieldValues(Collection<Long> customerIds);
}
