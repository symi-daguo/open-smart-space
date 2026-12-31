/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.finance;

import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceSettlementMethodSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceSettlementMethodDO;

import java.util.List;

/**
 * 结算方式 Service
 *
 * 这个字典的实际消费者是 fin_voucher.pay_method（SMALLINT）：
 * 凭证里只存数字，列表页的「现金 / 微信 / 银行转账」靠它翻译。
 * code 必须是数字字符串，就是写进 pay_method 的值。
 */
public interface FinanceSettlementService {

    /** 全量（含停用），配置页用 */
    List<FinanceSettlementMethodDO> getList();

    /**
     * 启用中的结算方式，供凭证表单下拉使用
     *
     * 字典为空时返回内存兜底的内置 6 种：新租户没有种子数据时，
     * 凭证表单的「收付方式」下拉不能是空白。
     */
    List<FinanceSettlementMethodDO> getSimpleList();

    Long createMethod(FinanceSettlementMethodSaveReqVO reqVO);

    void updateMethod(FinanceSettlementMethodSaveReqVO reqVO);

    /** 删除：默认项拒绝；已被凭证引用拒绝（请改用停用） */
    void deleteMethod(Long id);

    /** 启用 / 停用。默认项不允许停用 */
    void updateStatus(Long id, Integer status);

}
