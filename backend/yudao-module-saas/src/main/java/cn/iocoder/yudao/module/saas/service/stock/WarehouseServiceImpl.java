/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.WarehousePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.WarehouseSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseOrderDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockBatchDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockFlowDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockProjectOutDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockSaleOrderDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockTakeDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.WarehouseDO;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseOrderMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockBalanceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockBatchMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockFlowMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockProjectOutMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockSaleOrderMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockTakeMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.WarehouseMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.stock.StockErrorCode.*;

/**
 * 仓库 Service 实现
 *
 * 仓库看起来只是 CRUD，实际有两个坑：
 *   1. 默认仓必须唯一 —— 「设默认」是「全清 + 置一」两步，必须同事务；
 *   2. 有货的仓库不能删 —— 删了库存余额就成了孤儿行，流水也再也对不上。
 */
@Service
@Validated
@Slf4j
public class WarehouseServiceImpl implements WarehouseService {

    @Resource
    private WarehouseMapper warehouseMapper;
    @Resource
    private StockBalanceMapper stockBalanceMapper;
    @Resource
    private PurchaseOrderMapper purchaseOrderMapper;
    @Resource
    private StockSaleOrderMapper stockSaleOrderMapper;
    @Resource
    private StockProjectOutMapper stockProjectOutMapper;
    @Resource
    private StockTakeMapper stockTakeMapper;
    @Resource
    private StockFlowMapper stockFlowMapper;
    @Resource
    private StockBatchMapper stockBatchMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createWarehouse(WarehouseSaveReqVO reqVO) {
        validateNameUnique(reqVO.getName(), null);
        WarehouseDO warehouse = BeanUtils.toBean(reqVO, WarehouseDO.class);
        warehouse.setId(null);
        if (warehouse.getStatus() == null) {
            warehouse.setStatus(0);
        }
        if (warehouse.getIsDefault() == null) {
            warehouse.setIsDefault(Boolean.FALSE);
        }
        // 第一个仓库自动成为默认仓，否则前端下拉默认值是空的，录库存时还得手动选
        if (warehouseMapper.selectCount(new LambdaQueryWrapperX<WarehouseDO>()) == 0) {
            warehouse.setIsDefault(Boolean.TRUE);
        }
        if (Boolean.TRUE.equals(warehouse.getIsDefault())) {
            warehouseMapper.clearDefault();
        }
        warehouseMapper.insert(warehouse);
        return warehouse.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateWarehouse(WarehouseSaveReqVO reqVO) {
        validateWarehouseExists(reqVO.getId());
        validateNameUnique(reqVO.getName(), reqVO.getId());
        WarehouseDO updateObj = BeanUtils.toBean(reqVO, WarehouseDO.class);
        if (Boolean.TRUE.equals(updateObj.getIsDefault())) {
            warehouseMapper.clearDefault();
        }
        warehouseMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteWarehouse(Long id) {
        WarehouseDO warehouse = validateWarehouseExists(id);
        if (Boolean.TRUE.equals(warehouse.getIsDefault())) {
            throw exception(WAREHOUSE_DEFAULT_CANNOT_DELETE);
        }
        Long inStock = stockBalanceMapper.selectCountInStock(id);
        if (inStock != null && inStock > 0) {
            throw exception(WAREHOUSE_HAS_STOCK);
        }
        // 单据与流水引用同样要拦：已审核采购单还指着这个仓库，
        // 删掉后「标记入库」取不到仓库、流水页的仓库列变空，单据会永久卡死。
        long orderCount = count(purchaseOrderMapper.selectCount(PurchaseOrderDO::getWarehouseId, id));
        long saleCount = count(stockSaleOrderMapper.selectCount(StockSaleOrderDO::getWarehouseId, id));
        long projectOutCount = count(stockProjectOutMapper.selectCount(StockProjectOutDO::getWarehouseId, id));
        long takeCount = count(stockTakeMapper.selectCount(StockTakeDO::getWarehouseId, id));
        long flowCount = count(stockFlowMapper.selectCount(StockFlowDO::getWarehouseId, id));
        long batchCount = count(stockBatchMapper.selectCount(StockBatchDO::getWarehouseId, id));
        if (orderCount + saleCount + projectOutCount + takeCount + flowCount + batchCount > 0) {
            throw exception(WAREHOUSE_IN_USE, warehouse.getName(),
                    orderCount, saleCount, projectOutCount, takeCount, flowCount, batchCount);
        }
        warehouseMapper.deleteById(id);
    }

    private static long count(Long value) {
        return value == null ? 0 : value;
    }

    @Override
    public WarehouseDO getWarehouse(Long id) {
        WarehouseDO warehouse = id == null ? null : warehouseMapper.selectById(id);
        if (warehouse != null) {
            try {
                DeptScopeUtils.assertSameDept(warehouse.getDeptId());
            } catch (IllegalArgumentException e) {
                throw exception(WAREHOUSE_DEPT_NO_PERMISSION);
            }
        }
        return warehouse;
    }

    @Override
    public WarehouseDO validateWarehouseExists(Long id) {
        if (id == null) {
            throw exception(STOCK_WAREHOUSE_REQUIRED);
        }
        WarehouseDO warehouse = warehouseMapper.selectById(id);
        if (warehouse == null) {
            throw exception(WAREHOUSE_NOT_EXISTS);
        }
        return warehouse;
    }

    @Override
    public PageResult<WarehouseDO> getWarehousePage(WarehousePageReqVO reqVO) {
        // v1.1.2：仓库表带 dept_id，按当前用户部门子树收束；SELF 无归属人列返回空集
        DeptScopeUtils.RawScope scope = DeptScopeUtils.resolveRawScope();
        return warehouseMapper.selectPage(reqVO, scope.deptIds(), scope.selfOnly());
    }

    @Override
    public List<WarehouseDO> getWarehouseList() {
        DeptScopeUtils.RawScope scope = DeptScopeUtils.resolveRawScope();
        return warehouseMapper.selectListOrdered(scope.deptIds(), scope.selfOnly());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setDefaultWarehouse(Long id) {
        validateWarehouseExists(id);
        warehouseMapper.clearDefault();
        WarehouseDO updateObj = new WarehouseDO();
        updateObj.setId(id);
        updateObj.setIsDefault(Boolean.TRUE);
        warehouseMapper.updateById(updateObj);
    }

    // ==================== 私有方法 ====================

    private void validateNameUnique(String name, Long excludeId) {
        if (name == null || name.isBlank()) {
            return;
        }
        WarehouseDO exists = warehouseMapper.selectByName(name.trim());
        if (exists != null && !exists.getId().equals(excludeId)) {
            throw exception(WAREHOUSE_NAME_DUPLICATE);
        }
    }

}
