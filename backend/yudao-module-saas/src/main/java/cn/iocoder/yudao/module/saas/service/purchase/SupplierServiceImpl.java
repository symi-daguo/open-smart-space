/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.SupplierPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.SupplierSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.SupplierDO;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseOrderMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.SupplierMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.purchase.PurchaseErrorCode.*;

/**
 * 供应商 Service 实现
 *
 * 三条约束：
 *  1. 同租户内名称唯一（唯一索引兜底，这里先查一次给出人话提示）
 *  2. 停用不是删除：合作中止用 status=1，历史采购单还要能显示供应商名字
 *  3. 已被采购单引用的供应商不许删，只能停用
 */
@Service
@Validated
@Slf4j
public class SupplierServiceImpl implements SupplierService {

    /** 0 合作中 1 已停用 */
    private static final int STATUS_ACTIVE = 0;
    private static final int STATUS_DISABLED = 1;

    @Resource
    private SupplierMapper supplierMapper;
    @Resource
    private PurchaseOrderMapper purchaseOrderMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createSupplier(SupplierSaveReqVO reqVO) {
        String name = trim(reqVO.getName());
        validateNameUnique(name, null);

        SupplierDO supplier = BeanUtils.toBean(reqVO, SupplierDO.class);
        supplier.setId(null);
        supplier.setName(name);
        if (supplier.getStatus() == null) {
            supplier.setStatus(STATUS_ACTIVE);
        }
        supplierMapper.insert(supplier);
        return supplier.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSupplier(SupplierSaveReqVO reqVO) {
        validateSupplierExists(reqVO.getId());
        String name = trim(reqVO.getName());
        validateNameUnique(name, reqVO.getId());

        SupplierDO updateObj = BeanUtils.toBean(reqVO, SupplierDO.class);
        updateObj.setName(name);
        // 状态只走 updateSupplierStatus，避免编辑表单顺手把停用的供应商又改回合作中
        updateObj.setStatus(null);
        supplierMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSupplier(Long id) {
        SupplierDO supplier = validateSupplierExists(id);
        Long usedCount = purchaseOrderMapper.selectCountBySupplierId(id);
        if (usedCount != null && usedCount > 0) {
            throw exception(SUPPLIER_IN_USE, supplier.getName());
        }
        supplierMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSupplierStatus(Long id, Integer status) {
        validateSupplierExists(id);
        if (status == null || (status != STATUS_ACTIVE && status != STATUS_DISABLED)) {
            throw exception(SUPPLIER_STATUS_INVALID);
        }
        SupplierDO updateObj = new SupplierDO();
        updateObj.setId(id);
        updateObj.setStatus(status);
        supplierMapper.updateById(updateObj);
    }

    @Override
    public SupplierDO getSupplier(Long id) {
        return supplierMapper.selectById(id);
    }

    @Override
    public PageResult<SupplierDO> getSupplierPage(SupplierPageReqVO reqVO) {
        return supplierMapper.selectPage(reqVO);
    }

    @Override
    public List<SupplierDO> getSimpleSupplierList() {
        return supplierMapper.selectListByStatus(STATUS_ACTIVE);
    }

    // ==================== 私有方法 ====================

    private SupplierDO validateSupplierExists(Long id) {
        SupplierDO supplier = id == null ? null : supplierMapper.selectById(id);
        if (supplier == null) {
            throw exception(SUPPLIER_NOT_EXISTS);
        }
        return supplier;
    }

    private void validateNameUnique(String name, Long excludeId) {
        SupplierDO exists = supplierMapper.selectByName(name);
        if (exists != null && !Objects.equals(exists.getId(), excludeId)) {
            throw exception(SUPPLIER_NAME_DUPLICATE, name);
        }
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
    }
}
