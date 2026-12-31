/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.finance;

import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceSubjectRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceSubjectSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceSubjectDO;

import java.util.List;

/**
 * 收支科目 Service
 *
 * 三条约定的作用：
 *   1) 内置科目（收入/支出 + 回款/预收/其他/采购/人工/材料/差旅）不可删，只可停用 ——
 *      删掉之后历史凭证的 income_type / expense_type 就再也翻译不出中文名；
 *   2) 内置科目的 code 不可改 —— 它就是凭证里存的那个值；
 *   3) 被凭证引用过的科目也不可删 —— 同上，且这类删除的后悔成本极高。
 */
public interface FinanceSubjectService {

    /**
     * 科目树（两级，含停用项）
     *
     * 配置页要看得到停用项（否则停了之后再也启不回来），所以这里不过滤 status。
     */
    List<FinanceSubjectRespVO> getSubjectTree();

    /**
     * 启用中的科目，供凭证表单的「收支类别」下拉使用
     *
     * @param direction 1 收入 2 支出；为空返回全部
     *
     * 字典为空时返回内存兜底的内置项：新租户还没有种子数据时若返回空列表，
     * 凭证表单的类别下拉会一片空白，用户看到的是「系统坏了」而不是「没配」。
     */
    List<FinanceSubjectDO> getSubjectOptions(Integer direction);

    Long createSubject(FinanceSubjectSaveReqVO reqVO);

    void updateSubject(FinanceSubjectSaveReqVO reqVO);

    /** 删除：内置项拒绝；有子科目拒绝；已被凭证引用拒绝（请改用停用） */
    void deleteSubject(Long id);

    /** 启用 / 停用。内置项允许停用 —— 门店不想用「预收」时，只能停不能删 */
    void updateStatus(Long id, Integer status);

}
