/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.finance;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceSettlementMethodSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceSettlementMethodDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.VoucherDO;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.FinanceSettlementMethodMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.VoucherMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.FinanceSettingErrorCode.*;

/**
 * 结算方式 Service 实现
 *
 * 「默认结算方式」是这里唯一有状态的地方：
 *   · 设为默认时要先清掉别人的默认标记（同一事务，库里那条部分唯一索引会兜底）；
 *   · 默认项不能停用、不能删除，否则新凭证的「收付方式」初始值会指向一个不可选项。
 */
@Service
@Validated
@Slf4j
public class FinanceSettlementServiceImpl implements FinanceSettlementService {

    private static final int STATUS_ENABLED = 0;
    private static final int STATUS_DISABLED = 1;
    /** fin_voucher.pay_method 是 SMALLINT，编码必须能落进这个范围 */
    private static final int CODE_MIN = 1;
    private static final int CODE_MAX = 32767;

    @Resource
    private FinanceSettlementMethodMapper financeSettlementMethodMapper;
    @Resource
    private VoucherMapper financeVoucherMapper;

    @Override
    public List<FinanceSettlementMethodDO> getList() {
        return financeSettlementMethodMapper.selectListAll();
    }

    @Override
    public List<FinanceSettlementMethodDO> getSimpleList() {
        List<FinanceSettlementMethodDO> list = financeSettlementMethodMapper.selectListEnabled();
        return list.isEmpty() ? builtInFallback() : list;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createMethod(FinanceSettlementMethodSaveReqVO reqVO) {
        String code = normalizeCode(reqVO.getCode());
        String name = reqVO.getName().trim();
        validateCodeUnique(code, null);
        validateNameUnique(name, null);

        FinanceSettlementMethodDO method = BeanUtils.toBean(reqVO, FinanceSettlementMethodDO.class);
        method.setId(null);
        method.setCode(code);
        method.setName(name);
        method.setSort(reqVO.getSort() == null ? 0 : reqVO.getSort());
        method.setStatus(reqVO.getStatus() == null ? STATUS_ENABLED : reqVO.getStatus());

        boolean asDefault = Boolean.TRUE.equals(reqVO.getIsDefault())
                // 一条默认都没有时，新建的第一条自动成为默认，省掉「建完还得再点一次」的坑
                || financeSettlementMethodMapper.selectDefault() == null;
        if (asDefault) {
            financeSettlementMethodMapper.clearDefault(null);
        }
        method.setIsDefault(asDefault);
        financeSettlementMethodMapper.insert(method);
        return method.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMethod(FinanceSettlementMethodSaveReqVO reqVO) {
        FinanceSettlementMethodDO existing = validateMethodExists(reqVO.getId());
        String code = normalizeCode(reqVO.getCode());
        String name = reqVO.getName().trim();

        // code 是写进历史凭证 pay_method 的值，改了那些凭证就翻译不出中文名了
        if (!Objects.equals(code, existing.getCode())) {
            Long used = countVoucherUsage(existing.getCode());
            if (used != null && used > 0) {
                throw exception(FINANCE_SETTLEMENT_IN_USE, used);
            }
        }
        validateCodeUnique(code, existing.getId());
        validateNameUnique(name, existing.getId());

        FinanceSettlementMethodDO updateObj = BeanUtils.toBean(reqVO, FinanceSettlementMethodDO.class);
        updateObj.setCode(code);
        updateObj.setName(name);
        // isDefault 单独处理：先清别人的默认，再把自己置为默认（顺序反了会撞唯一索引）
        updateObj.setIsDefault(null);
        if (Boolean.TRUE.equals(reqVO.getIsDefault())) {
            financeSettlementMethodMapper.clearDefault(existing.getId());
            updateObj.setIsDefault(Boolean.TRUE);
        } else if (Boolean.FALSE.equals(reqVO.getIsDefault()) && Boolean.TRUE.equals(existing.getIsDefault())) {
            // 一个租户只有一个默认（库里是部分唯一索引），所以「取消我的默认」必然导致
            // 一条默认都没有 —— 直接拒，让用户走「把别人设为默认」这条路
            throw exception(FINANCE_SETTLEMENT_DEFAULT_CANNOT_DISABLE);
        }
        financeSettlementMethodMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteMethod(Long id) {
        FinanceSettlementMethodDO method = validateMethodExists(id);
        if (Boolean.TRUE.equals(method.getIsDefault())) {
            throw exception(FINANCE_SETTLEMENT_DEFAULT_CANNOT_DISABLE);
        }
        Long used = countVoucherUsage(method.getCode());
        if (used != null && used > 0) {
            throw exception(FINANCE_SETTLEMENT_IN_USE, used);
        }
        financeSettlementMethodMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long id, Integer status) {
        FinanceSettlementMethodDO method = validateMethodExists(id);
        if (status == null || (status != STATUS_ENABLED && status != STATUS_DISABLED)) {
            throw exception(FINANCE_SETTLEMENT_STATUS_INVALID);
        }
        if (status == STATUS_DISABLED && Boolean.TRUE.equals(method.getIsDefault())) {
            throw exception(FINANCE_SETTLEMENT_DEFAULT_CANNOT_DISABLE);
        }
        FinanceSettlementMethodDO updateObj = new FinanceSettlementMethodDO();
        updateObj.setId(id);
        updateObj.setStatus(status);
        financeSettlementMethodMapper.updateById(updateObj);
    }

    // ==================== 私有方法 ====================

    private FinanceSettlementMethodDO validateMethodExists(Long id) {
        FinanceSettlementMethodDO method = id == null ? null : financeSettlementMethodMapper.selectById(id);
        if (method == null) {
            throw exception(FINANCE_SETTLEMENT_NOT_EXISTS);
        }
        return method;
    }

    private void validateCodeUnique(String code, Long excludeId) {
        FinanceSettlementMethodDO exists = financeSettlementMethodMapper.selectByCode(code);
        if (exists != null && !Objects.equals(exists.getId(), excludeId)) {
            throw exception(FINANCE_SETTLEMENT_CODE_DUPLICATE, code);
        }
    }

    private void validateNameUnique(String name, Long excludeId) {
        FinanceSettlementMethodDO exists = financeSettlementMethodMapper.selectByName(name);
        if (exists != null && !Objects.equals(exists.getId(), excludeId)) {
            throw exception(FINANCE_SETTLEMENT_NAME_DUPLICATE, name);
        }
    }

    private Long countVoucherUsage(String code) {
        Integer payMethod;
        try {
            payMethod = Integer.valueOf(code);
        } catch (NumberFormatException ex) {
            // 非数字编码理论上写不进 pay_method，也就不会有凭证在用
            return 0L;
        }
        return financeVoucherMapper.selectCount(new LambdaQueryWrapperX<VoucherDO>()
                .eq(VoucherDO::getPayMethod, payMethod));
    }

    /**
     * 编码归一 + 校验
     *
     * 必须是 1 ~ 32767 的数字：它会被原样写进 fin_voucher.pay_method（SMALLINT）。
     * 去空格之后按 Integer 解析，超过范围会在写库时被 PG 拒掉（报 500），所以在这里拦住。
     */
    private static String normalizeCode(String code) {
        String value = code == null ? "" : code.trim();
        int number;
        try {
            number = Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            throw exception(FINANCE_SETTLEMENT_CODE_INVALID);
        }
        if (number < CODE_MIN || number > CODE_MAX) {
            throw exception(FINANCE_SETTLEMENT_CODE_INVALID);
        }
        // 去掉 '007' 这种前导零：否则 '007' 和 '7' 会变成两条指向同一个 pay_method 的记录
        return String.valueOf(number);
    }

    /** 字典为空时的内存兜底：与 SQL 预置一致，只用于下拉展示，不落库 */
    private static List<FinanceSettlementMethodDO> builtInFallback() {
        List<FinanceSettlementMethodDO> list = new ArrayList<>(6);
        list.add(fallback("1", "现金", true, 1));
        list.add(fallback("2", "银行转账", false, 2));
        list.add(fallback("3", "微信", false, 3));
        list.add(fallback("4", "支付宝", false, 4));
        list.add(fallback("5", "承兑", false, 5));
        list.add(fallback("6", "POS 刷卡", false, 6));
        return list;
    }

    private static FinanceSettlementMethodDO fallback(String code, String name, boolean isDefault, int sort) {
        FinanceSettlementMethodDO method = new FinanceSettlementMethodDO();
        method.setCode(code);
        method.setName(name);
        method.setIsDefault(isDefault);
        method.setSort(sort);
        method.setStatus(STATUS_ENABLED);
        return method;
    }

}
