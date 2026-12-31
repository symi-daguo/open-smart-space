/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockInoutTypePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockInoutTypeSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockInoutTypeDO;

import java.util.List;

/**
 * 出入库类型字典 Service
 *
 * 三条约定的作用：
 *   1) 内置 4 种（IN/OUT/TRANSFER/PICKOUT）不可删，只可停用 —— 删掉之后历史流水的
 *      biz_type 就再也翻译不出中文名；
 *   2) code 一经使用不可修改 —— 它直接写进 stock_flow.biz_type，改了等于让老流水对不上号；
 *   3) 已被流水引用的自定义类型也不可删 —— 同上，且这类删除的后悔成本极高。
 */
public interface StockInoutTypeService {

    PageResult<StockInoutTypeDO> getTypePage(StockInoutTypePageReqVO reqVO);

    /**
     * 启用中的类型，供单据表单下拉使用
     *
     * 字典为空时返回内置 4 种（内存兜底，不落库）：
     * 新租户还没有种子数据时，若返回空列表，入库/出库表单的类型下拉会一片空白，
     * 用户看到的是「系统坏了」，而不是「这条数据没配」。
     */
    List<StockInoutTypeDO> getSimpleList();

    Long createType(StockInoutTypeSaveReqVO reqVO);

    void updateType(StockInoutTypeSaveReqVO reqVO);

    /** 删除：内置项拒绝；已被流水引用的拒绝（请改用停用） */
    void deleteType(Long id);

    /** 启用 / 停用。内置项允许停用 —— 门店不想用「领料」时，只能停不能删 */
    void updateStatus(Long id, Integer status);

}
