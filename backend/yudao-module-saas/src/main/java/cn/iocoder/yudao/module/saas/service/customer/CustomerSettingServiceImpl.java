/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSettingDictRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSettingDictSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSettingGroupRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSortItemReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerSettingDictDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerSettingDictMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.CustomerExtraErrorCode.*;

/**
 * 客户设置字典 Service 实现
 *
 * 口径：
 *   1. 分组键固定 6 个，未知 key 直接报错（不新建分组）。
 *   2. 同组内选项名唯一（唯一索引 + 预检双保险）；两个「别墅」在客户表单下拉里
 *      分不出哪个是哪个。
 *   3. 空组也要出现在 {@link #getGroupList()} 里：左侧 tab 是固定的 6 个，
 *      某组暂时没有选项就显示空列表 + 引导语，而不是整个 tab 消失。
 */
@Service
@Validated
@Slf4j
public class CustomerSettingServiceImpl implements CustomerSettingService {

    /** 启用 */
    private static final Integer ENABLED_YES = 1;
    /** 选项文案长度上限（与表结构 VARCHAR(64) 对齐） */
    private static final int LABEL_MAX_LENGTH = 64;

    /**
     * 分组定义：键 → 显示名，顺序即页面 tab 顺序
     *
     * 用 LinkedHashMap 固定顺序：tab 顺序每次刷新都不一样的话，
     * 用户会怀疑自己点错了。
     */
    private static final Map<String, String> DICT_GROUPS = new LinkedHashMap<>();

    static {
        DICT_GROUPS.put("customer_level", "客户等级");
        DICT_GROUPS.put("customer_intent", "意向程度");
        DICT_GROUPS.put("customer_source", "客户来源");
        DICT_GROUPS.put("follow_status", "跟进状态");
        DICT_GROUPS.put("house_type", "房屋类型");
        DICT_GROUPS.put("decoration_stage", "装修阶段");
    }

    @Resource
    private CustomerSettingDictMapper customerSettingDictMapper;

    @Override
    public Map<String, String> getDictGroups() {
        return Collections.unmodifiableMap(DICT_GROUPS);
    }

    @Override
    public List<CustomerSettingGroupRespVO> getGroupList() {
        List<CustomerSettingDictDO> all = customerSettingDictMapper.selectListOrdered();
        List<CustomerSettingGroupRespVO> groups = new ArrayList<>(DICT_GROUPS.size());
        for (Map.Entry<String, String> entry : DICT_GROUPS.entrySet()) {
            CustomerSettingGroupRespVO group = new CustomerSettingGroupRespVO();
            group.setDictKey(entry.getKey());
            group.setDictLabel(entry.getValue());
            List<CustomerSettingDictRespVO> options = new ArrayList<>();
            for (CustomerSettingDictDO dict : all) {
                if (entry.getKey().equals(dict.getDictKey())) {
                    options.add(BeanUtils.toBean(dict, CustomerSettingDictRespVO.class));
                }
            }
            group.setOptions(options);
            groups.add(group);
        }
        return groups;
    }

    @Override
    public List<CustomerSettingDictDO> getOptionList(String dictKey) {
        validateDictKey(dictKey);
        return customerSettingDictMapper.selectListByKey(dictKey);
    }

    @Override
    public List<CustomerSettingDictDO> getEnabledOptions(String dictKey) {
        validateDictKey(dictKey);
        return customerSettingDictMapper.selectListEnabledByKey(dictKey);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createOption(CustomerSettingDictSaveReqVO reqVO) {
        validateDictKey(reqVO.getDictKey());
        String label = normalizeLabel(reqVO.getDictLabel());
        validateLabelUnique(reqVO.getDictKey(), label, null);

        CustomerSettingDictDO option = new CustomerSettingDictDO();
        option.setDictKey(reqVO.getDictKey());
        option.setDictLabel(label);
        // 不传排序就接到本组末尾，避免新选项全部 sort=0 挤到最前面
        option.setSort(reqVO.getSort() != null
                ? reqVO.getSort() : customerSettingDictMapper.selectMaxSortByKey(reqVO.getDictKey()) + 1);
        option.setEnabled(reqVO.getEnabled() != null ? reqVO.getEnabled() : ENABLED_YES);
        try {
            customerSettingDictMapper.insert(option);
        } catch (DuplicateKeyException e) {
            // 预检和插入之间可能被另一个请求抢先，唯一索引是最后一道闸
            throw exception(SETTING_LABEL_DUPLICATE, groupLabel(reqVO.getDictKey()), label);
        }
        return option.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateOption(CustomerSettingDictSaveReqVO reqVO) {
        validateExists(reqVO.getId());
        validateDictKey(reqVO.getDictKey());
        String label = normalizeLabel(reqVO.getDictLabel());
        validateLabelUnique(reqVO.getDictKey(), label, reqVO.getId());

        CustomerSettingDictDO updateObj = new CustomerSettingDictDO();
        updateObj.setId(reqVO.getId());
        updateObj.setDictKey(reqVO.getDictKey());
        updateObj.setDictLabel(label);
        updateObj.setSort(reqVO.getSort());
        updateObj.setEnabled(reqVO.getEnabled());
        try {
            customerSettingDictMapper.updateById(updateObj);
        } catch (DuplicateKeyException e) {
            throw exception(SETTING_LABEL_DUPLICATE, groupLabel(reqVO.getDictKey()), label);
        }
    }

    @Override
    public void deleteOption(Long id) {
        validateExists(id);
        // 纯字典行：客户档案上存的是文案快照，删掉字典不会让历史值变空，
        // 所以不做引用检查（与渠道不同：渠道是外键指向，删了才叫悬空）
        customerSettingDictMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSort(List<CustomerSortItemReqVO> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        List<CustomerSettingDictDO> updates = new ArrayList<>(list.size());
        for (CustomerSortItemReqVO item : list) {
            // 前端提交整个数组，个别空元素跳过即可，别为了一个空元素让整次拖动白拖
            if (item == null || item.getId() == null || item.getSort() == null) {
                continue;
            }
            CustomerSettingDictDO updateObj = new CustomerSettingDictDO();
            updateObj.setId(item.getId());
            updateObj.setSort(item.getSort());
            updates.add(updateObj);
        }
        if (!updates.isEmpty()) {
            customerSettingDictMapper.updateBatch(updates, 200);
        }
    }

    // ==================== 校验 / 归一化 ====================

    private CustomerSettingDictDO validateExists(Long id) {
        CustomerSettingDictDO option = id == null ? null : customerSettingDictMapper.selectById(id);
        if (option == null) {
            throw exception(SETTING_NOT_EXISTS);
        }
        return option;
    }

    private void validateDictKey(String dictKey) {
        if (dictKey == null || !DICT_GROUPS.containsKey(dictKey.trim())) {
            throw exception(SETTING_DICT_KEY_INVALID, dictKey);
        }
    }

    private String normalizeLabel(String raw) {
        if (raw == null || raw.isBlank()) {
            throw exception(SETTING_LABEL_REQUIRED);
        }
        String label = raw.trim();
        return label.length() > LABEL_MAX_LENGTH ? label.substring(0, LABEL_MAX_LENGTH) : label;
    }

    private void validateLabelUnique(String dictKey, String label, Long excludeId) {
        Long count = customerSettingDictMapper.selectCountByLabel(dictKey, label, excludeId);
        if (count != null && count > 0) {
            throw exception(SETTING_LABEL_DUPLICATE, groupLabel(dictKey), label);
        }
    }

    /** 错误提示里说「房屋类型」而不是「house_type」 */
    private static String groupLabel(String dictKey) {
        if (dictKey == null) {
            return "未知分类";
        }
        return DICT_GROUPS.getOrDefault(dictKey, dictKey);
    }
}
