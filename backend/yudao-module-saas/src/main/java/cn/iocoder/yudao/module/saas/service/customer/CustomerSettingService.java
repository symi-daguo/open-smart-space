/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSettingDictSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSettingGroupRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSortItemReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerSettingDictDO;
import jakarta.validation.Valid;

import java.util.List;
import java.util.Map;

/**
 * 客户设置字典 Service
 *
 * 固定 6 组（见 {@link #getDictGroups()}）：
 *   客户等级 / 意向程度 / 客户来源 / 跟进状态 / 房屋类型 / 装修阶段
 *
 * 分组键是**代码里的常量**而不是数据库里的另一张表：
 *   分组是产品定义的一部分（前端 tab、客户表单的字段位置都依赖它），
 *   允许租户随意新建分组，最后会出现「客户等级」和「客户级别」两组，
 *   没人说得清该往哪组加选项。租户能改的只有「每组里有哪些选项」。
 */
public interface CustomerSettingService {

    /** 分组键 → 分组显示名（6 组，顺序固定） */
    Map<String, String> getDictGroups();

    /** 全部 6 组，每组带选项（含停用项），设置页左侧 tab + 右侧列表 */
    List<CustomerSettingGroupRespVO> getGroupList();

    /** 某一组的选项（含停用），设置页右侧列表 */
    List<CustomerSettingDictDO> getOptionList(String dictKey);

    /** 某一组启用中的选项（客户表单下拉用） */
    List<CustomerSettingDictDO> getEnabledOptions(String dictKey);

    /** 新增选项，返回编号 */
    Long createOption(@Valid CustomerSettingDictSaveReqVO reqVO);

    /** 修改选项 */
    void updateOption(@Valid CustomerSettingDictSaveReqVO reqVO);

    /** 删除选项（纯字典，删了不影响已填在客户上的历史值） */
    void deleteOption(Long id);

    /** 批量排序（同组内上下移 / 拖拽后整体提交） */
    void updateSort(List<CustomerSortItemReqVO> list);
}
