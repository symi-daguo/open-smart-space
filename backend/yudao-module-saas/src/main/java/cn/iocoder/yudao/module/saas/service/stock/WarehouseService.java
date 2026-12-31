/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.WarehousePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.WarehouseSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.WarehouseDO;
import jakarta.validation.Valid;

import java.util.List;

public interface WarehouseService {

    Long createWarehouse(@Valid WarehouseSaveReqVO reqVO);

    void updateWarehouse(@Valid WarehouseSaveReqVO reqVO);

    void deleteWarehouse(Long id);

    WarehouseDO getWarehouse(Long id);

    /** 校验仓库存在并返回，库存变更前必须先过这一关 */
    WarehouseDO validateWarehouseExists(Long id);

    PageResult<WarehouseDO> getWarehousePage(WarehousePageReqVO reqVO);

    /** 仓库下拉列表，默认仓排最前 */
    List<WarehouseDO> getWarehouseList();

    /** 设为默认仓（会把其他仓库的默认标记清掉） */
    void setDefaultWarehouse(Long id);

}
