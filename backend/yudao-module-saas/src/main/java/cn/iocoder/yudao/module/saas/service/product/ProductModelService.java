/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductModelIngestReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductModelIngestRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.PrdProduct3dModelDO;

import java.util.List;

/**
 * 产品 3D 模型 Service
 *
 * <p>只做两件事：把一个 GLB 校验后落盘入库；把一个产品的模型版本列出来。
 * 不提供「删除模型」—— 换版是新增行 + 旧行停用，删了就回滚不了。
 */
public interface ProductModelService {

    /**
     * GLB 入库
     *
     * @param reqVO 产品 / LOD / 声明尺寸（毫米）/ 材质风格
     * @param file  GLB 完整字节
     * @return 入库结果（幂等命中已有记录时返回既有行）
     */
    ProductModelIngestRespVO ingest(ProductModelIngestReqVO reqVO, byte[] file);

    /** 某产品的全部模型版本（含已停用） */
    List<PrdProduct3dModelDO> listByProduct(Long productId);

}
