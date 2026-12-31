/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ChangeOrderConfirmReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ChangeOrderPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ChangeOrderRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ChangeOrderSaveReqVO;

/**
 * 项目变更单 Service
 *
 * 状态机：1 草稿 → 2 待客户确认 → 3 已确认 / 4 已拒绝；1/2 → 5 已取消。
 * 每个动作一个方法，不做成 update-status?id=&status=：
 *   确认 / 拒绝要写确认时间与备注留痕，作废与删除要做状态前置校验，
 * 合并成一个「改状态」接口，留痕和前置校验一定会在某次改动里被漏掉。
 */
public interface ProjectChangeOrderService {

    /** 1 草稿 */
    int STATUS_DRAFT = 1;
    /** 2 待客户确认 */
    int STATUS_PENDING_CONFIRM = 2;
    /** 3 已确认 */
    int STATUS_CONFIRMED = 3;
    /** 4 已拒绝 */
    int STATUS_REJECTED = 4;
    /** 5 已取消 */
    int STATUS_CANCELLED = 5;

    /** 合法变更类型：add 增项 / reduce 减项 / brand 换品牌 / other 其他 */
    java.util.Set<String> CHANGE_TYPES = java.util.Set.of("add", "reduce", "brand", "other");

    /**
     * 创建变更单（1 草稿）
     *
     * @return 变更单编号
     */
    Long createChangeOrder(ChangeOrderSaveReqVO reqVO);

    /** 修改变更单：仅草稿可改 */
    void updateChangeOrder(ChangeOrderSaveReqVO reqVO);

    PageResult<ChangeOrderRespVO> getChangeOrderPage(ChangeOrderPageReqVO reqVO);

    /** 详情（含解析后的明细数组） */
    ChangeOrderRespVO getChangeOrder(Long id);

    /** 提交确认：1 草稿 → 2 待客户确认 */
    void submitChangeOrder(Long id);

    /** 客户确认：2 待客户确认 → 3 已确认 */
    void confirmChangeOrder(ChangeOrderConfirmReqVO reqVO);

    /** 客户拒绝：2 待客户确认 → 4 已拒绝 */
    void rejectChangeOrder(ChangeOrderConfirmReqVO reqVO);

    /** 作废：1 草稿 / 2 待客户确认 → 5 已取消 */
    void cancelChangeOrder(Long id);

    /** 逻辑删除：仅草稿 / 已取消可删除 */
    void deleteChangeOrder(Long id);

}
