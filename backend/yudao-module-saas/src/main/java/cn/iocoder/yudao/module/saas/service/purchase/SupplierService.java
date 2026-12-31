/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.SupplierPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.SupplierSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.SupplierDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 供应商 Service
 */
public interface SupplierService {

    Long createSupplier(@Valid SupplierSaveReqVO reqVO);

    void updateSupplier(@Valid SupplierSaveReqVO reqVO);

    /** 删除（已被采购单引用的话会被拒绝，应改为停用） */
    void deleteSupplier(Long id);

    /** 启用 / 停用 */
    void updateSupplierStatus(Long id, Integer status);

    SupplierDO getSupplier(Long id);

    PageResult<SupplierDO> getSupplierPage(SupplierPageReqVO reqVO);

    /** 下拉列表：只返回合作中的供应商 */
    List<SupplierDO> getSimpleSupplierList();
}
