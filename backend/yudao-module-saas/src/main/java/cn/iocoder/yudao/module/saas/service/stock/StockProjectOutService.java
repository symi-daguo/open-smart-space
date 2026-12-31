/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockProjectOutPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockProjectOutRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockProjectOutSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnShipReqVO;

import java.util.List;

/**
 * 项目出货单 Service
 *
 * 状态机：1 草稿 → 2 待出货 → 3 已出货（终态，不回退、不作废）。
 * 出货后要退货走「项目退料」业务，而不是把单据抹掉 ——
 * 抹掉的话工地上那批货就成了没有来源的出库流水。
 */
public interface StockProjectOutService {

    /** 1 草稿 */
    int STATUS_DRAFT = 1;
    /** 2 待出货 */
    int STATUS_PENDING_OUT = 2;
    /** 3 已出货 */
    int STATUS_OUT = 3;

    Long createProjectOut(StockProjectOutSaveReqVO reqVO);

    /** 修改（仅草稿，整单重写明细） */
    void updateProjectOut(StockProjectOutSaveReqVO reqVO);

    PageResult<StockProjectOutRespVO> getProjectOutPage(StockProjectOutPageReqVO reqVO);

    /** 详情（含明细、产品名、按施工阶段的成本汇总） */
    StockProjectOutRespVO getProjectOut(Long id);

    /** 提交：1 草稿 → 2 待出货 */
    void submitProjectOut(Long id);

    /**
     * 出货：2 待出货 → 3 已出货，逐行 stockOut 并按出库瞬间的成本价快照写明细
     *
     * @param snItems 出货时扫的 SN，可为空
     */
    void shipProjectOut(Long id, List<StockSnShipReqVO> snItems);

    /** 删除草稿（只允许草稿；出货后只能靠业务单据冲销） */
    void deleteProjectOut(Long id);

}
