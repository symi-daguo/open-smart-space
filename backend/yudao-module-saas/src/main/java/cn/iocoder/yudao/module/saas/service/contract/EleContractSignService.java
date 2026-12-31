/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.contract;

import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractPdfRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractSignReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractVerifyRespVO;

/**
 * 电子合同 Service（签署链路：生成 PDF / 签署 / 验真 / 下载）
 *
 * 这条链路的每一步都在产生「证据」，所以每一步都要落 hash 与日志：
 *   generate-pdf → PDF 是内容快照
 *   sign         → 印章 + 手写签名 + 新的 hash（prev_hash 指向上一步）
 *   verify       → 用现读的文件重算 hash，与档案比
 */
public interface EleContractSignService {

    /**
     * 生成 PDF：模板填充 → 存文件 → 回写 pdf_url + content_hash
     *
     * 已签署（status ≥ 3）直接拒绝 —— 签过的文件再生成一次就是换了一版合同。
     */
    EleContractPdfRespVO generatePdf(Long id);

    /**
     * 签署：盖印章 + 叠签名 → 重算 hash → 写证据链
     *
     * 并发防护靠条件更新 {@code UPDATE ... SET status=3 WHERE id=? AND status=2}：
     * 影响 0 行说明别人先签了，本次签署整体失败。
     */
    void sign(EleContractSignReqVO reqVO);

    /**
     * 验真
     *
     * @param contractNo  合同编号，与 contentHash 二选一（都传时以编号为准）
     * @param contentHash 待核验的文件 SHA-256
     */
    EleContractVerifyRespVO verify(String contractNo, String contentHash);

    /** 下载：已签署给签章版，否则给未签署版 */
    EleContractFile download(Long id);

}
