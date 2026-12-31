/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.contract;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.ContractPaymentRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleContractDO;

/**
 * 电子合同 Service（单据链路：建 / 改 / 查 / 作废）
 *
 * 签署链路（生成 PDF / 签署 / 验真 / 下载）在 {@link EleContractSignService}，
 * 分成两个接口不是为了「看起来分层」，而是因为两条链路的写入语义完全不同：
 * 单据链路改的是内容，签署链路写的是证据（hash 链 + 证据链），
 * 混在一个类里，任何一次改动都要同时重新审视两类不变量。
 */
public interface EleContractService {

    PageResult<EleContractRespVO> getContractPage(EleContractPageReqVO reqVO);

    EleContractRespVO getContract(Long id);

    Long createContract(EleContractSaveReqVO reqVO);

    void updateContract(EleContractSaveReqVO reqVO);

    /**
     * 作废：只允许 1 草稿 / 2 待签署
     *
     * @param reason 作废原因，会写进证据链
     */
    void voidContract(Long id, String reason);

    /**
     * 取合同 DO 并校验部门归属（跨店操作直接抛 CONTRACT_DEPT_FORBIDDEN）
     *
     * 单独暴露给签署链路用：签署、生成 PDF、下载都必须先过这道门，
     * 各自复制一遍 assertSameDept 迟早会漏掉一处。
     */
    EleContractDO getContractForWrite(Long id);

    /** 合同对账：合同金额快照 / 已收 / 未收 */
    ContractPaymentRespVO getPaymentSummary(Long id);

}
