/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.contract;

import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleSealSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleSealDO;

import java.util.List;

/**
 * 电子印章 Service
 *
 * 印章是「一次性配置、长期复用」的资产：改了它不会影响已签署的合同
 * （已签的文件里嵌的是当时的图片字节），但会影响之后所有合同。
 */
public interface EleSealService {

    /** 印章列表（启用中，默认章在前） */
    List<EleSealDO> getSealList();

    EleSealDO getSeal(Long id);

    Long createSeal(EleSealSaveReqVO reqVO);

    void updateSeal(EleSealSaveReqVO reqVO);

    void deleteSeal(Long id);

    /**
     * 设为默认章（同租户互斥）
     *
     * @param id 印章编号
     */
    void setDefaultSeal(Long id);

    /**
     * 校验印章可用于签署，并返回印章
     *
     * @param sealId  指定印章编号，允许为空（取默认章）
     * @return 可用的印章；既没指定也没有默认章时抛 SEAL_NOT_EXISTS
     */
    EleSealDO validateSealForSign(Long sealId);

}
