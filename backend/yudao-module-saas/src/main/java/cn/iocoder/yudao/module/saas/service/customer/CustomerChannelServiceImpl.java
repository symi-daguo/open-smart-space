/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerChannelSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerChannelStatRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerChannelDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerChannelMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.CustomerExtraErrorCode.*;

/**
 * 获客渠道 Service 实现
 *
 * 命名前缀说明：字段叫 customerChannelMapper / customerMapper，
 * 不叫 mapper —— 本 Service 同时用两个 Mapper，靠名字区分，
 * 别在方法里再起局部变量覆盖它。
 */
@Service
@Validated
@Slf4j
public class CustomerChannelServiceImpl implements CustomerChannelService {

    /** 启用 */
    private static final Integer ENABLED_YES = 1;
    /** 名称 / 编码长度上限（与表结构 VARCHAR(64) 对齐） */
    private static final int NAME_MAX_LENGTH = 64;
    private static final int CODE_MAX_LENGTH = 64;
    /** 转化率精度：4 位小数足够表达 0.0001 的差异，多余的位数前端也不展示 */
    private static final int RATE_SCALE = 4;

    @Resource
    private CustomerChannelMapper customerChannelMapper;

    /** 删渠道前要数「还有多少客户挂着它」，所以必须能查客户 */
    @Resource
    private CustomerMapper customerMapper;

    @Override
    public List<CustomerChannelDO> getChannelList() {
        return customerChannelMapper.selectListOrdered();
    }

    @Override
    public List<CustomerChannelDO> getEnabledChannelList() {
        return customerChannelMapper.selectListEnabled();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createChannel(CustomerChannelSaveReqVO reqVO) {
        String name = normalizeName(reqVO.getName());
        String code = normalizeCode(reqVO.getCode());
        validateNameUnique(name, null);
        validateCodeUnique(code, null);

        CustomerChannelDO channel = new CustomerChannelDO();
        channel.setName(name);
        channel.setCode(code);
        // 不传排序就接到末尾，避免新渠道全部 sort=0 挤到最前面
        channel.setSort(reqVO.getSort() != null ? reqVO.getSort() : customerChannelMapper.selectMaxSort() + 1);
        channel.setEnabled(reqVO.getEnabled() != null ? reqVO.getEnabled() : ENABLED_YES);
        try {
            customerChannelMapper.insert(channel);
        } catch (DuplicateKeyException e) {
            // 预检和插入之间可能被另一个请求抢先，唯一索引是最后一道闸。
            // 报错按名称重复给——名称重复是最常见的，编码冲突会由下面的预检先拦住
            throw exception(CHANNEL_NAME_DUPLICATE, name);
        }
        return channel.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateChannel(CustomerChannelSaveReqVO reqVO) {
        validateChannelExists(reqVO.getId());
        String name = normalizeName(reqVO.getName());
        String code = normalizeCode(reqVO.getCode());
        validateNameUnique(name, reqVO.getId());
        validateCodeUnique(code, reqVO.getId());

        CustomerChannelDO updateObj = new CustomerChannelDO();
        updateObj.setId(reqVO.getId());
        updateObj.setName(name);
        // code 为空时归一化成 null，updateById 会跳过 null → 老编码保持不变。
        // 这是刻意的：产品上没有「清空渠道编码」的入口，而误传空串就把
        // 投放平台对接用的编码抹掉，代价远大于收益。
        updateObj.setCode(code);
        updateObj.setSort(reqVO.getSort());
        updateObj.setEnabled(reqVO.getEnabled());
        try {
            customerChannelMapper.updateById(updateObj);
        } catch (DuplicateKeyException e) {
            throw exception(CHANNEL_NAME_DUPLICATE, name);
        }
    }

    @Override
    public void deleteChannel(Long id) {
        CustomerChannelDO channel = validateChannelExists(id);
        Long used = customerMapper.selectCount(CustomerDO::getChannelId, id);
        long count = used == null ? 0L : used;
        if (count > 0) {
            // 不级联清空客户的 channel_id：那等于悄悄改动一批客户档案，
            // 而且统计里历史数据会瞬间归零。让用户自己改成「停用」。
            throw exception(CHANNEL_IN_USE, channel.getName(), count);
        }
        customerChannelMapper.deleteById(id);
    }

    @Override
    public List<CustomerChannelStatRespVO> getChannelStat() {
        List<CustomerChannelStatRespVO> list = customerChannelMapper.selectChannelStat();
        if (list == null) {
            return List.of();
        }
        for (CustomerChannelStatRespVO stat : list) {
            // 分母为 0 时给 0 而不是 null：前端画进度条时 null 会变成 NaN%
            stat.setConversionRate(calcRate(stat.getDealCount(), stat.getCustomerCount()));
            if (stat.getDealAmount() == null) {
                // LEFT JOIN + COALESCE 理论上一定非 null，这里兜住「原生 SQL 被改写」的意外
                stat.setDealAmount(BigDecimal.ZERO);
            }
        }
        return list;
    }

    // ==================== 校验 / 归一化 ====================

    /**
     * 转化率 = 成交数 / 客户数
     *
     * 在后端算而不是丢给前端除：
     *   1. 0 分母的处理只该有一处，前端每个用到的地方都要写一遍 ?? 0；
     *   2. 前端拿到的 null / 0 / NaN 在图表里表现完全不同，后端定死一个值最省事。
     */
    private static BigDecimal calcRate(Long dealCount, Long customerCount) {
        long deals = dealCount == null ? 0L : dealCount;
        long total = customerCount == null ? 0L : customerCount;
        if (total <= 0L) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(deals)
                .divide(BigDecimal.valueOf(total), RATE_SCALE, RoundingMode.HALF_UP);
    }

    private CustomerChannelDO validateChannelExists(Long id) {
        CustomerChannelDO channel = id == null ? null : customerChannelMapper.selectById(id);
        if (channel == null) {
            throw exception(CHANNEL_NOT_EXISTS);
        }
        return channel;
    }

    private String normalizeName(String raw) {
        String name = raw == null ? "" : raw.trim();
        if (name.isEmpty()) {
            // Controller 的 @NotBlank 已经拦过一次，这里兜住「服务内部调用没走校验」
            throw exception(CHANNEL_NAME_DUPLICATE, "");
        }
        return name.length() > NAME_MAX_LENGTH ? name.substring(0, NAME_MAX_LENGTH) : name;
    }

    /** 编码归一化：空串落 null（部分唯一索引只约束 code IS NOT NULL） */
    private String normalizeCode(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String code = raw.trim();
        return code.length() > CODE_MAX_LENGTH ? code.substring(0, CODE_MAX_LENGTH) : code;
    }

    private void validateNameUnique(String name, Long excludeId) {
        Long count = customerChannelMapper.selectCountByName(name, excludeId);
        if (count != null && count > 0) {
            throw exception(CHANNEL_NAME_DUPLICATE, name);
        }
    }

    private void validateCodeUnique(String code, Long excludeId) {
        if (code == null) {
            return;
        }
        Long count = customerChannelMapper.selectCountByCode(code, excludeId);
        if (count != null && count > 0) {
            throw exception(CHANNEL_CODE_DUPLICATE, code);
        }
    }
}
