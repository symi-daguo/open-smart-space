/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSearchFieldSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSortItemReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerSearchFieldDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerSearchFieldMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.CustomerExtraErrorCode.*;

/**
 * 客户搜索字段 Service 实现
 *
 * <h3>三条口径，改代码前先看</h3>
 * 1. fieldKey 只能取白名单里的 6 个：每个 key 都要能翻译成 crm_customer 上
 *    真实存在的列（见 CustomerMapper.selectPage 的 eqIfPresent 那几行）。
 *    不认识的 key 直接报错，不兜底成「当文本处理」—— 兜底的结果是
 *    用户填了筛选条件、点搜索没反应，排查成本比报错高得多。
 * 2. fieldType 由白名单决定，**不听前端的**：把「客户状态」配成文本类型，
 *    客户列表就会渲染成一个输入框，用户输入「签约」永远搜不到东西。
 *    所以前端表单里的类型是只读展示，不是选择器。
 * 3. options 只在「下拉」维度有意义；非下拉维度一律落 "[]"，
 *    避免从下拉改成文本后旧选项还留在库里（同 CustomerFieldServiceImpl 的理由）。
 */
@Service
@Validated
@Slf4j
public class CustomerSearchFieldServiceImpl implements CustomerSearchFieldService {

    /** 字段类型：文本 */
    public static final int TYPE_TEXT = 1;
    /** 字段类型：下拉 */
    public static final int TYPE_SELECT = 2;
    /** 字段类型：日期 */
    public static final int TYPE_DATE = 3;
    /** 字段类型：数值 */
    public static final int TYPE_NUMBER = 4;

    /** 启用 */
    private static final Integer ENABLED_YES = 1;
    /** 选项文案长度上限：筛选区的下拉项，写太长会把筛选行撑开 */
    private static final int OPTION_MAX_LENGTH = 32;

    /**
     * 支持的筛选维度 → 固定类型
     *
     * 只放「客户列表上还没有的」维度。
     * 客户姓名 / 联系电话 / 项目名称 / 客户状态 / 归属人 这 5 个条件在客户列表里
     * 是**常驻**筛选（它们是最核心的查询路径，不该允许被配置页误关掉），
     * 所以不在这里重复定义 —— 重复定义了，列表上就会出现两个「客户状态」下拉框，
     * 绑的是同一列，用户不知道该填哪个。
     *
     * 用 LinkedHashMap 而不是 Map.of：Map.of 的迭代顺序不稳定，
     * 错误提示里「可用维度」的排列每次刷新都不一样，看起来像 bug。
     *
     * nextFollowTime 用日期类型：客户列表已经有 followTimeBegin/End 两个字段，
     * 前端传 [当天 00:00, 当天 23:59:59] 就是「下次跟进在这一天」。
     */
    private static final Map<String, Integer> SUPPORTED_KEYS = new LinkedHashMap<>();

    static {
        // 与 CustomerPageReqVO 的字段名逐字一致（前端按 fieldKey 直接塞进 query 对象）
        SUPPORTED_KEYS.put("level", TYPE_SELECT);
        SUPPORTED_KEYS.put("channelId", TYPE_SELECT);
        SUPPORTED_KEYS.put("houseType", TYPE_SELECT);
        SUPPORTED_KEYS.put("stage", TYPE_SELECT);
        SUPPORTED_KEYS.put("areaSize", TYPE_NUMBER);
        SUPPORTED_KEYS.put("nextFollowTime", TYPE_DATE);
    }

    @Resource
    private CustomerSearchFieldMapper searchFieldMapper;

    @Override
    public List<CustomerSearchFieldDO> getFieldList() {
        return searchFieldMapper.selectListOrdered();
    }

    @Override
    public List<CustomerSearchFieldDO> getEnabledFieldList() {
        return searchFieldMapper.selectListEnabled();
    }

    @Override
    public Map<String, Integer> getSupportedKeys() {
        return Collections.unmodifiableMap(SUPPORTED_KEYS);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createField(CustomerSearchFieldSaveReqVO reqVO) {
        String fieldKey = normalizeFieldKey(reqVO.getFieldKey());
        validateKeyUnique(fieldKey, null);
        Integer fieldType = SUPPORTED_KEYS.get(fieldKey);

        CustomerSearchFieldDO field = new CustomerSearchFieldDO();
        field.setFieldKey(fieldKey);
        field.setFieldLabel(reqVO.getFieldLabel().trim());
        field.setFieldType(fieldType);
        field.setOptionsJson(buildOptionsJson(fieldType, reqVO.getFieldLabel(), reqVO.getOptions()));
        // 不传排序就接到末尾，避免新增的行全部 sort=0 挤到最前面
        field.setSort(reqVO.getSort() != null ? reqVO.getSort() : searchFieldMapper.selectMaxSort() + 1);
        field.setEnabled(reqVO.getEnabled() != null ? reqVO.getEnabled() : ENABLED_YES);
        try {
            searchFieldMapper.insert(field);
        } catch (DuplicateKeyException e) {
            // 预检和插入之间可能被另一个请求抢先，唯一索引是最后一道闸
            throw exception(SEARCH_FIELD_KEY_DUPLICATE, fieldKey);
        }
        return field.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateField(CustomerSearchFieldSaveReqVO reqVO) {
        validateExists(reqVO.getId());
        String fieldKey = normalizeFieldKey(reqVO.getFieldKey());
        validateKeyUnique(fieldKey, reqVO.getId());
        Integer fieldType = SUPPORTED_KEYS.get(fieldKey);

        CustomerSearchFieldDO updateObj = new CustomerSearchFieldDO();
        updateObj.setId(reqVO.getId());
        updateObj.setFieldKey(fieldKey);
        updateObj.setFieldLabel(reqVO.getFieldLabel().trim());
        updateObj.setFieldType(fieldType);
        // 非下拉统一落 "[]" 而不是 null：updateById 会跳过 null，
        // 从下拉改成文本时旧选项清不掉，前端会继续显示一批没意义的候选
        updateObj.setOptionsJson(buildOptionsJson(fieldType, reqVO.getFieldLabel(), reqVO.getOptions()));
        updateObj.setSort(reqVO.getSort());
        updateObj.setEnabled(reqVO.getEnabled());
        try {
            searchFieldMapper.updateById(updateObj);
        } catch (DuplicateKeyException e) {
            throw exception(SEARCH_FIELD_KEY_DUPLICATE, fieldKey);
        }
    }

    @Override
    public void deleteField(Long id) {
        validateExists(id);
        // 纯配置行，删掉只影响「列表上少一个筛选框」，不动任何业务数据，
        // 所以不需要像渠道那样拦引用
        searchFieldMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSort(List<CustomerSortItemReqVO> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        List<CustomerSearchFieldDO> updates = new ArrayList<>(list.size());
        for (CustomerSortItemReqVO item : list) {
            // 前端提交整个数组，个别空元素跳过即可，别为了一个空元素让整次拖动白拖
            if (item == null || item.getId() == null || item.getSort() == null) {
                continue;
            }
            CustomerSearchFieldDO updateObj = new CustomerSearchFieldDO();
            updateObj.setId(item.getId());
            updateObj.setSort(item.getSort());
            updates.add(updateObj);
        }
        if (!updates.isEmpty()) {
            searchFieldMapper.updateBatch(updates, 200);
        }
    }

    // ==================== 校验 / 归一化 ====================

    private CustomerSearchFieldDO validateExists(Long id) {
        CustomerSearchFieldDO field = id == null ? null : searchFieldMapper.selectById(id);
        if (field == null) {
            throw exception(SEARCH_FIELD_NOT_EXISTS);
        }
        return field;
    }

    private String normalizeFieldKey(String raw) {
        if (raw == null || raw.isBlank()) {
            throw exception(SEARCH_FIELD_KEY_UNSUPPORTED, "", String.join(" / ", SUPPORTED_KEYS.keySet()));
        }
        String key = raw.trim();
        if (!SUPPORTED_KEYS.containsKey(key)) {
            throw exception(SEARCH_FIELD_KEY_UNSUPPORTED, key, String.join(" / ", SUPPORTED_KEYS.keySet()));
        }
        return key;
    }

    private void validateKeyUnique(String fieldKey, Long excludeId) {
        Long count = searchFieldMapper.selectCountByFieldKey(fieldKey, excludeId);
        if (count != null && count > 0) {
            throw exception(SEARCH_FIELD_KEY_DUPLICATE, fieldKey);
        }
    }

    /**
     * 选项校验 + 序列化成 jsonb 字符串
     *
     * 非下拉返回 "[]"；下拉传空也返回 "[]"（表示「用系统内置选项」，前端自己回退），
     * 传了但不足 2 个则报错 —— 只配 1 个选项的下拉没有意义，多半是配置漏了。
     */
    private String buildOptionsJson(Integer fieldType, String fieldLabel, List<String> options) {
        if (fieldType == null || fieldType != TYPE_SELECT) {
            return "[]";
        }
        if (options == null || options.isEmpty()) {
            return "[]";
        }
        List<String> cleaned = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        Set<String> duplicated = new LinkedHashSet<>();
        for (String option : options) {
            if (option == null || option.isBlank()) {
                continue;
            }
            String value = option.trim();
            if (value.length() > OPTION_MAX_LENGTH) {
                // 复用字段文案错误码里的「值过长」不贴切，这里直接截断更实用：
                // 32 字已经比任何真实选项都长，截断不会丢失有效信息，也不会打断配置流程
                value = value.substring(0, OPTION_MAX_LENGTH);
            }
            if (!seen.add(value)) {
                duplicated.add(value);
            }
            cleaned.add(value);
        }
        if (!duplicated.isEmpty()) {
            throw exception(SEARCH_FIELD_OPTIONS_DUPLICATE, fieldLabel, String.join("、", duplicated));
        }
        if (cleaned.size() < 2) {
            throw exception(SEARCH_FIELD_OPTIONS_REQUIRED, fieldLabel);
        }
        return JsonUtils.toJsonString(cleaned);
    }
}
