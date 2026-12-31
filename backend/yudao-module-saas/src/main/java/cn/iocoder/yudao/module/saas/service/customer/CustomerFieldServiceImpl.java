/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerFieldDefSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerFieldSortReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerFieldDefDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerFieldValueDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerFieldDefMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerFieldValueMapper;
import cn.iocoder.yudao.module.saas.enums.CustomerFieldTypeEnum;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.CustomerFieldErrorCode.*;

/**
 * 客户自定义字段 Service 实现
 *
 * 几条口径写在这里，改代码前先看：
 *   1. 字段类型只认 CustomerFieldTypeEnum 里的 5 种，未知类型直接报错，不做「当文本处理」兜底
 *      —— 兜底会让配置错误静默通过，等到导出的 CSV 里出现一列乱码才发现。
 *   2. 值的归一化集中在 normalizeValue：写库前一定过一遍，所以库里不会出现
 *      "1,000"、"yyyy/MM/dd"、" 现代简约 " 这类同一含义的不同写法。
 *   3. 保存是按 key 覆盖，不整体清空（原因见接口注释）——所以停用字段、老字段的值不会被误删。
 *   4. 值的写入走「先逻辑删除该 key 的旧行，再插新行」，配合
 *      sql/crm-customer-field-index.sql 里 WHERE deleted = 0 的部分唯一索引，天然幂等。
 */
@Service
@Validated
@Slf4j
public class CustomerFieldServiceImpl implements CustomerFieldService {

    /** 文本字段长度上限：客户扩展字段是「补充信息」，不是第二个备注框 */
    private static final int TEXT_MAX_LENGTH = 500;
    /** 选项文案长度上限 */
    private static final int OPTION_MAX_LENGTH = 64;
    /** 状态：启用（对齐 CommonStatusEnum.ENABLE） */
    private static final Integer STATUS_ENABLE = 0;

    /** yyyy-MM-dd；带时间的写法（yyyy-MM-dd HH:mm:ss）在 normalizeDate 里截断，不在这里放宽 */
    private static final Pattern DATE_PREFIX = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}.*$");
    /** 多选值落库形态：JSON 数组字符串 */
    private static final String JSON_ARRAY_PREFIX = "[";

    @Resource
    private CustomerFieldDefMapper fieldDefMapper;

    @Resource
    private CustomerFieldValueMapper fieldValueMapper;

    // ==================== 字段定义 ====================

    @Override
    public List<CustomerFieldDefDO> getFieldList() {
        return fieldDefMapper.selectListOrdered();
    }

    @Override
    public List<CustomerFieldDefDO> getEnabledFieldList() {
        return fieldDefMapper.selectListEnabled();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createField(CustomerFieldDefSaveReqVO reqVO) {
        CustomerFieldTypeEnum type = validateFieldType(reqVO.getFieldType());
        String fieldKey = normalizeFieldKey(reqVO.getFieldKey());
        validateFieldKeyUnique(fieldKey, null);
        String optionsJson = buildOptionsJson(type, reqVO.getFieldName(), reqVO.getOptions());

        CustomerFieldDefDO field = new CustomerFieldDefDO();
        field.setFieldKey(fieldKey);
        field.setFieldName(reqVO.getFieldName().trim());
        field.setFieldType(type.getType());
        field.setOptionsJson(optionsJson);
        field.setRequired(Boolean.TRUE.equals(reqVO.getRequired()));
        field.setVisibleWeb(!Boolean.FALSE.equals(reqVO.getVisibleWeb()));
        field.setVisibleMp(!Boolean.FALSE.equals(reqVO.getVisibleMp()));
        // 不传排序就接到末尾，避免新增的字段全部 sort=0 排在最前面把老字段挤下去
        field.setSort(reqVO.getSort() != null ? reqVO.getSort() : fieldDefMapper.selectMaxSort() + 1);
        field.setStatus(reqVO.getStatus() != null ? reqVO.getStatus() : STATUS_ENABLE);
        try {
            fieldDefMapper.insert(field);
        } catch (DuplicateKeyException e) {
            // 预检和插入之间可能被另一个请求抢先，唯一索引是最后一道闸
            throw exception(FIELD_KEY_DUPLICATE, fieldKey);
        }
        return field.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateField(CustomerFieldDefSaveReqVO reqVO) {
        CustomerFieldDefDO existing = validateFieldExists(reqVO.getId());
        CustomerFieldTypeEnum type = validateFieldType(reqVO.getFieldType());
        String fieldKey = normalizeFieldKey(reqVO.getFieldKey());
        validateFieldKeyUnique(fieldKey, reqVO.getId());
        String optionsJson = buildOptionsJson(type, reqVO.getFieldName(), reqVO.getOptions());

        CustomerFieldDefDO updateObj = new CustomerFieldDefDO();
        updateObj.setId(reqVO.getId());
        updateObj.setFieldKey(fieldKey);
        updateObj.setFieldName(reqVO.getFieldName().trim());
        updateObj.setFieldType(type.getType());
        // 非选项类型统一落 "[]"，而不是 null：updateById 会跳过 null 字段，
        // 从「单选」改成「文本」时旧选项清不掉，前端会继续显示一批已经没意义的选项。
        updateObj.setOptionsJson(optionsJson);
        updateObj.setRequired(Boolean.TRUE.equals(reqVO.getRequired()));
        updateObj.setVisibleWeb(!Boolean.FALSE.equals(reqVO.getVisibleWeb()));
        updateObj.setVisibleMp(!Boolean.FALSE.equals(reqVO.getVisibleMp()));
        updateObj.setSort(reqVO.getSort());
        updateObj.setStatus(reqVO.getStatus());
        try {
            fieldDefMapper.updateById(updateObj);
        } catch (DuplicateKeyException e) {
            throw exception(FIELD_KEY_DUPLICATE, fieldKey);
        }
        // 编码是值表的关联键，改了编码必须连带迁值，否则用户看到「字段还在、值全空了」
        if (!Objects.equals(existing.getFieldKey(), fieldKey)) {
            int moved = fieldValueMapper.updateFieldKey(existing.getFieldKey(), fieldKey);
            log.info("[updateField][字段编码 {} -> {}，迁移历史值 {} 行]", existing.getFieldKey(), fieldKey, moved);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteField(Long id) {
        CustomerFieldDefDO existing = validateFieldExists(id);
        // 先清值再删定义：留着值等于留下永远读不出来的孤儿行（字段定义没了就没人认得这个 key）
        int cleared = fieldValueMapper.deleteByFieldKey(existing.getFieldKey());
        fieldDefMapper.deleteById(id);
        log.info("[deleteField][删除字段 {}，连带清理值 {} 行]", existing.getFieldKey(), cleared);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSort(List<CustomerFieldSortReqVO> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        List<CustomerFieldDefDO> updates = new ArrayList<>(list.size());
        for (CustomerFieldSortReqVO item : list) {
            // 前端提交的是整个数组，个别空元素跳过即可，不要为了一个空元素让整次拖动白拖
            if (item == null || item.getId() == null || item.getSort() == null) {
                continue;
            }
            CustomerFieldDefDO updateObj = new CustomerFieldDefDO();
            updateObj.setId(item.getId());
            updateObj.setSort(item.getSort());
            updates.add(updateObj);
        }
        if (!updates.isEmpty()) {
            fieldDefMapper.updateBatch(updates, 200);
        }
    }

    // ==================== 字段值 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveCustomerFieldValues(Long customerId, Map<String, String> values) {
        // null 表示「本次不动扩展字段」；客户导入、内部调用都不会传
        if (customerId == null || values == null) {
            return;
        }
        List<CustomerFieldDefDO> defs = fieldDefMapper.selectListOrdered();
        if (defs.isEmpty()) {
            log.warn("[saveCustomerFieldValues][客户 {} 提交了扩展字段，但租户未配置任何字段，已忽略]", customerId);
            return;
        }
        Map<String, CustomerFieldDefDO> defMap = new LinkedHashMap<>(defs.size());
        for (CustomerFieldDefDO def : defs) {
            defMap.put(def.getFieldKey(), def);
        }
        Map<String, String> existing = getCustomerFieldValues(customerId);

        // 必填校验用「本次提交 + 库里已有」的合并结果：
        // 前端只渲染启用字段，用户可能压根没动过这个字段，库里已有的值不该被判为空
        for (CustomerFieldDefDO def : defs) {
            if (!Boolean.TRUE.equals(def.getRequired()) || !STATUS_ENABLE.equals(def.getStatus())) {
                continue;
            }
            String effective = values.containsKey(def.getFieldKey())
                    ? values.get(def.getFieldKey()) : existing.get(def.getFieldKey());
            if (isBlank(effective)) {
                throw exception(FIELD_VALUE_REQUIRED, def.getFieldName());
            }
        }

        for (Map.Entry<String, String> entry : values.entrySet()) {
            String fieldKey = entry.getKey();
            CustomerFieldDefDO def = defMap.get(fieldKey);
            if (def == null) {
                // 页面打开后字段被删了：跳过而不是报错，否则用户填了半天保存不上还看不懂原因
                log.warn("[saveCustomerFieldValues][客户 {} 提交了不存在的字段 {}，已跳过]", customerId, fieldKey);
                continue;
            }
            String normalized = normalizeValue(def, entry.getValue());
            String old = existing.get(fieldKey);
            if (Objects.equals(normalized, old)) {
                continue;
            }
            // 先删后插（逻辑删除），配合部分唯一索引保证同一客户同一字段只有一行有效值
            fieldValueMapper.deleteByCustomerIdAndFieldKey(customerId, fieldKey);
            if (normalized == null) {
                continue;
            }
            CustomerFieldValueDO value = new CustomerFieldValueDO();
            value.setCustomerId(customerId);
            value.setFieldKey(fieldKey);
            value.setFieldValue(normalized);
            fieldValueMapper.insert(value);
        }
    }

    @Override
    public Map<String, String> getCustomerFieldValues(Long customerId) {
        List<CustomerFieldValueDO> list = fieldValueMapper.selectListByCustomerId(customerId);
        if (list.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, String> result = new LinkedHashMap<>(list.size());
        for (CustomerFieldValueDO value : list) {
            if (value.getFieldKey() != null && !isBlank(value.getFieldValue())) {
                result.put(value.getFieldKey(), value.getFieldValue());
            }
        }
        return result;
    }

    @Override
    public void deleteCustomerFieldValues(Collection<Long> customerIds) {
        if (customerIds == null || customerIds.isEmpty()) {
            return;
        }
        fieldValueMapper.deleteByCustomerIds(customerIds);
    }

    // ==================== 校验 / 归一化 ====================

    private CustomerFieldDefDO validateFieldExists(Long id) {
        CustomerFieldDefDO field = id == null ? null : fieldDefMapper.selectById(id);
        if (field == null) {
            throw exception(FIELD_NOT_EXISTS);
        }
        return field;
    }

    private CustomerFieldTypeEnum validateFieldType(String fieldType) {
        CustomerFieldTypeEnum type = CustomerFieldTypeEnum.parse(fieldType);
        if (type == null) {
            throw exception(FIELD_TYPE_UNSUPPORTED, fieldType);
        }
        return type;
    }

    private String normalizeFieldKey(String fieldKey) {
        if (fieldKey == null) {
            throw exception(FIELD_KEY_INVALID);
        }
        String key = fieldKey.trim();
        // Controller 的 @Pattern 已经拦过一次，这里兜住「服务内部调用没走校验」的情况
        if (!key.matches("^[a-z][a-z0-9_]{1,63}$")) {
            throw exception(FIELD_KEY_INVALID);
        }
        return key;
    }

    private void validateFieldKeyUnique(String fieldKey, Long excludeId) {
        if (fieldDefMapper.selectCountByFieldKey(fieldKey, excludeId) > 0) {
            throw exception(FIELD_KEY_DUPLICATE, fieldKey);
        }
    }

    /**
     * 选项校验 + 序列化成 jsonb 字符串
     *
     * 单选/多选至少要 2 个选项：只配 1 个的选择题没有意义，多半是配置漏了；
     * 0 个的话前端下拉是空的，用户会以为「这个字段坏了」。
     * 非选项类型一律落 "[]"，见 updateField 里关于 updateById 跳过 null 的说明。
     */
    private String buildOptionsJson(CustomerFieldTypeEnum type, String fieldName, List<String> options) {
        if (!type.isOptionType()) {
            return "[]";
        }
        List<String> cleaned = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        Set<String> duplicated = new LinkedHashSet<>();
        if (options != null) {
            for (String option : options) {
                if (option == null || option.isBlank()) {
                    continue;
                }
                String value = option.trim();
                if (value.length() > OPTION_MAX_LENGTH) {
                    throw exception(FIELD_VALUE_TOO_LONG, fieldName, OPTION_MAX_LENGTH, value.length());
                }
                if (!seen.add(value)) {
                    duplicated.add(value);
                }
                cleaned.add(value);
            }
        }
        if (!duplicated.isEmpty()) {
            throw exception(FIELD_OPTIONS_DUPLICATE, fieldName, String.join("、", duplicated));
        }
        if (cleaned.size() < 2) {
            throw exception(FIELD_OPTIONS_REQUIRED, fieldName);
        }
        return JsonUtils.toJsonString(cleaned);
    }

    /**
     * 按字段类型校验并归一化
     *
     * @return 归一化后的值；null 表示「清空」（调用方会删掉该 key 的行）
     */
    private String normalizeValue(CustomerFieldDefDO def, String raw) {
        CustomerFieldTypeEnum type = CustomerFieldTypeEnum.parse(def.getFieldType());
        if (type == null) {
            // 定义里存了不认识的类型（历史脏数据 / 手工改库），当成文本存，至少不丢用户输入
            log.warn("[normalizeValue][字段 {} 的类型 {} 不认识，按文本处理]", def.getFieldKey(), def.getFieldType());
            return truncateText(def, raw);
        }
        switch (type) {
            case TEXT:
                return truncateText(def, raw);
            case NUMBER:
                return normalizeNumber(def, raw);
            case DATE:
                return normalizeDate(def, raw);
            case SELECT:
                return normalizeSelect(def, raw);
            case MULTI_SELECT:
                return normalizeMultiSelect(def, raw);
            default:
                return truncateText(def, raw);
        }
    }

    private String truncateText(CustomerFieldDefDO def, String raw) {
        if (isBlank(raw)) {
            return null;
        }
        String value = raw.trim();
        if (value.length() > TEXT_MAX_LENGTH) {
            throw exception(FIELD_VALUE_TOO_LONG, def.getFieldName(), TEXT_MAX_LENGTH, value.length());
        }
        return value;
    }

    /** 数字：统一落 BigDecimal 的普通字符串，避免 "1E+3" 这种科学计数法进库 */
    private String normalizeNumber(CustomerFieldDefDO def, String raw) {
        if (isBlank(raw)) {
            return null;
        }
        String value = raw.trim().replace(",", "");
        try {
            BigDecimal number = new BigDecimal(value).stripTrailingZeros();
            return number.toPlainString();
        } catch (NumberFormatException e) {
            throw exception(FIELD_VALUE_NOT_NUMBER, def.getFieldName());
        }
    }

    /** 日期：只保留 yyyy-MM-dd，带时间的输入（前端 datetime 控件）截断到天 */
    private String normalizeDate(CustomerFieldDefDO def, String raw) {
        if (isBlank(raw)) {
            return null;
        }
        String value = raw.trim();
        if (!DATE_PREFIX.matcher(value).matches()) {
            throw exception(FIELD_VALUE_NOT_DATE, def.getFieldName());
        }
        String day = value.substring(0, 10);
        try {
            return LocalDate.parse(day).toString();
        } catch (DateTimeParseException e) {
            // yyyy-MM-dd 这种格式对但日期不存在的也要拦
            throw exception(FIELD_VALUE_NOT_DATE, def.getFieldName());
        }
    }

    private String normalizeSelect(CustomerFieldDefDO def, String raw) {
        if (isBlank(raw)) {
            return null;
        }
        String value = raw.trim();
        List<String> options = parseOptions(def);
        if (!options.isEmpty() && !options.contains(value)) {
            throw exception(FIELD_VALUE_NOT_IN_OPTIONS, def.getFieldName(), value);
        }
        return value;
    }

    /**
     * 多选：统一落 JSON 数组字符串
     *
     * 接受两种输入：JSON 数组（前端 el-select multiple 序列化后的写法）和逗号分隔
     * （CSV 导入 / 手工调接口更顺手）。输出永远是 JSON 数组，读的时候只需要一种解析方式。
     */
    private String normalizeMultiSelect(CustomerFieldDefDO def, String raw) {
        if (isBlank(raw)) {
            return null;
        }
        List<String> values = new ArrayList<>();
        String value = raw.trim();
        if (value.startsWith(JSON_ARRAY_PREFIX)) {
            try {
                List<String> parsed = JsonUtils.parseArray(value, String.class);
                if (parsed != null) {
                    values.addAll(parsed);
                }
            } catch (Exception e) {
                throw exception(FIELD_VALUE_NOT_IN_OPTIONS, def.getFieldName(), value);
            }
        } else {
            for (String item : value.split(",")) {
                values.add(item);
            }
        }
        List<String> options = parseOptions(def);
        Set<String> cleaned = new LinkedHashSet<>();
        for (String item : values) {
            if (item == null || item.isBlank()) {
                continue;
            }
            String one = item.trim();
            if (!options.isEmpty() && !options.contains(one)) {
                throw exception(FIELD_VALUE_NOT_IN_OPTIONS, def.getFieldName(), one);
            }
            cleaned.add(one);
        }
        if (cleaned.isEmpty()) {
            return null;
        }
        return JsonUtils.toJsonString(new ArrayList<>(cleaned));
    }

    /** 解析字段定义的选项；options 为空 / 老数据是 null 时返回空表（此时不做「必须在选项内」的校验） */
    private List<String> parseOptions(CustomerFieldDefDO def) {
        String json = def.getOptionsJson();
        if (isBlank(json)) {
            return Collections.emptyList();
        }
        try {
            List<String> list = JsonUtils.parseArray(json, String.class);
            return list == null ? Collections.emptyList() : list;
        } catch (Exception e) {
            log.warn("[parseOptions][字段 {} 的选项不是合法 JSON 数组：{}]", def.getFieldKey(), json);
            return Collections.emptyList();
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
