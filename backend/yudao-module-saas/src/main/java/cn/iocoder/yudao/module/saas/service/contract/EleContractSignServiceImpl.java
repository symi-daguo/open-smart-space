/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.contract;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.ContractFieldDef;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractPdfRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractSignReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractVerifyRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleContractDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleContractTemplateDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleSealDO;
import cn.iocoder.yudao.module.saas.dal.mysql.contract.EleContractMapper;
import cn.iocoder.yudao.module.saas.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.saas.service.contract.support.ContractLogs;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.CONTRACT_FILE_TAMPERED;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.CONTRACT_PDF_NOT_GENERATED;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.CONTRACT_SIGN_AREA_INVALID;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.CONTRACT_SIGN_CONFLICT;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.CONTRACT_SIGN_PAGE_INVALID;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.CONTRACT_STATUS_FORBIDDEN;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.CONTRACT_VERIFY_PARAM_REQUIRED;

/**
 * 电子合同签署链路实现
 *
 * <h3>顺序为什么是「先出文件，再改状态」</h3>
 * 生成/盖章都要读全量 PDF、算 hash、传文件，这几步几十毫秒到几百毫秒；
 * 如果先把状态改成「已签署」再出文件，中途失败就会留下一张「状态已签署、没有文件」
 * 的合同 —— 这种数据比「文件已生成、状态没改」难收拾得多（后者只是多一个孤儿文件）。
 * 所以统一是：<b>先算、先存，最后一步条件更新收口</b>。
 *
 * <h3>并发签署</h3>
 * {@code updateSignedIfPending} 的 WHERE 里带 {@code status = 2}：
 * 两个人同时点，只有一个能影响 1 行，另一个拿到 0 行直接报 CONTRACT_SIGN_CONFLICT。
 * 这个判断不能放在 Service 的 if 里 —— 「先查再改」在并发下必然双写。
 */
@Service
@Validated
@Slf4j
public class EleContractSignServiceImpl implements EleContractSignService {

    /** 签名图放在印章框正下方，留出这么高的间距（PDF 点）给签名栏文字 */
    private static final float SIGNATURE_GAP = 22f;
    /** 页面底部安全边界：低于它就不往下放，改放右侧 */
    private static final float PAGE_BOTTOM_SAFE = 60f;

    private static final DateTimeFormatter FILE_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    @Resource
    private EleContractMapper contractMapper;
    @Resource
    private EleContractService contractService;
    @Resource
    private EleContractTemplateService templateService;
    @Resource
    private EleSealService sealService;
    @Resource
    private PdfContractEngine pdfContractEngine;
    @Resource
    private ContractFileStore contractFileStore;

    // ==================== 生成 PDF ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public EleContractPdfRespVO generatePdf(Long id) {
        EleContractDO contract = contractService.getContractForWrite(id);
        assertEditable(contract, "生成 PDF");

        EleContractTemplateDO template = templateService.getTemplate(contract.getTemplateId());
        List<ContractFieldDef> fields = templateService.parseFields(template.getFieldsJson());
        Map<String, Object> values = parseValues(contract.getFieldValuesJson());

        // 模板 PDF → 填充 → 存文件。引擎按 URL 读字节（内部走 ContractFileStore），
        // 这里不需要先自己读一遍
        byte[] filled = pdfContractEngine.fillTemplate(template.getPdfUrl(), fields, values);
        String contentHash = PdfContractEngine.sha256(filled);
        String pdfUrl = contractFileStore.storePdf(filled,
                buildFileName(contract.getContractNo(), "draft"));

        EleContractDO updateObj = new EleContractDO();
        updateObj.setId(contract.getId());
        updateObj.setStatus(ContractStatusEnum.PENDING_SIGN.getStatus());
        updateObj.setPdfUrl(pdfUrl);
        updateObj.setContentHash(contentHash);
        // 上一版的 hash 落进 prev_hash：重新生成时，旧内容的 hash 仍可追溯
        updateObj.setPrevHash(contract.getContentHash());
        updateObj.setSignLogJson(ContractLogs.append(contract.getSignLogJson(),
                ContractLogs.ACTION_GENERATE, contentHash, "生成 PDF"));
        int rows = contractMapper.updatePdfGeneratedIfEditable(updateObj);
        if (rows == 0) {
            throw exception(CONTRACT_STATUS_FORBIDDEN,
                    ContractStatusEnum.labelOf(contract.getStatus()), "生成 PDF");
        }
        log.info("[generatePdf][合同 {} 生成成功 hash={}]", contract.getContractNo(), contentHash);
        return new EleContractPdfRespVO(pdfUrl, contentHash);
    }

    // ==================== 签署 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void sign(EleContractSignReqVO reqVO) {
        EleContractDO contract = contractService.getContractForWrite(reqVO.getId());
        if (contract.getStatus() == null || contract.getStatus() != ContractStatusEnum.PENDING_SIGN.getStatus()) {
            throw exception(CONTRACT_STATUS_FORBIDDEN,
                    ContractStatusEnum.labelOf(contract.getStatus()), "签署");
        }
        if (contract.getPdfUrl() == null || contract.getPdfUrl().isBlank()) {
            throw exception(CONTRACT_PDF_NOT_GENERATED);
        }
        EleSealDO seal = sealService.validateSealForSign(reqVO.getSealId());

        byte[] pdfBytes = contractFileStore.read(contract.getPdfUrl());
        // 哈希链校验：签署前必须确认「库里的 content_hash 与实际文件字节一致」。
        // 原来只在生成/签署时写 hash，从不校验 —— 文件被替换（或存储层被覆盖）后
        // 照样能签，签出来的合同与存证 hash 永久不一致，事后无法自证没被改过。
        // 没写 hash 的旧数据（迁移前）放过：存量合同不能因为补校验就签不了。
        if (contract.getContentHash() != null && !contract.getContentHash().isBlank()) {
            String actualHash = PdfContractEngine.sha256(pdfBytes);
            if (!java.security.MessageDigest.isEqual(
                    contract.getContentHash().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    actualHash.getBytes(java.nio.charset.StandardCharsets.UTF_8))) {
                throw exception(CONTRACT_FILE_TAMPERED);
            }
        }
        assertSignArea(pdfBytes, reqVO);
        byte[] sealBytes = contractFileStore.read(seal.getImageUrl());
        float alpha = (seal.getOpacity() == null ? 100 : seal.getOpacity()) / 100f;

        byte[] signed = pdfContractEngine.applySeal(pdfBytes, reqVO.getSignPage(),
                reqVO.getSignX(), reqVO.getSignY(), reqVO.getSignW(), reqVO.getSignH(), sealBytes, alpha);
        signed = appendSignatureIfPresent(signed, contract, reqVO);

        String contentHash = PdfContractEngine.sha256(signed);
        String signedUrl = contractFileStore.storePdf(signed,
                buildFileName(contract.getContractNo(), "signed"));
        LocalDateTime signTime = LocalDateTime.now();

        EleContractDO updateObj = new EleContractDO();
        updateObj.setId(contract.getId());
        updateObj.setStatus(ContractStatusEnum.SIGNED.getStatus());
        updateObj.setSignedPdfUrl(signedUrl);
        updateObj.setSealId(seal.getId());
        updateObj.setSignUserId(SecurityFrameworkUtils.getLoginUserId());
        updateObj.setSignTime(signTime);
        // prev_hash 指向「未签署版」的 hash，content_hash 是签章版的 —— 两者串成一条链
        updateObj.setPrevHash(contract.getContentHash());
        updateObj.setContentHash(contentHash);
        updateObj.setSignLogJson(ContractLogs.append(contract.getSignLogJson(),
                ContractLogs.ACTION_SIGN, contentHash,
                "盖章「" + seal.getName() + "」于第 " + reqVO.getSignPage() + " 页"));
        int rows = contractMapper.updateSignedIfPending(updateObj);
        if (rows == 0) {
            // 走到这里说明别人先签了：刚存的那份文件成了孤儿（不删更安全，可能正是对方要的）
            log.warn("[sign][合同 {} 条件更新失败，判定为并发重复签署]", contract.getContractNo());
            throw exception(CONTRACT_SIGN_CONFLICT);
        }
        log.info("[sign][合同 {} 签署完成 hash={}]", contract.getContractNo(), contentHash);
    }

    // ==================== 验真 ====================

    @Override
    public EleContractVerifyRespVO verify(String contractNo, String contentHash) {
        String no = trimToNull(contractNo);
        String hash = trimToNull(contentHash);
        if (no == null && hash == null) {
            throw exception(CONTRACT_VERIFY_PARAM_REQUIRED);
        }
        EleContractDO contract = no != null
                ? contractMapper.selectByContractNo(no)
                : contractMapper.selectByContentHash(hash);
        EleContractVerifyRespVO resp = new EleContractVerifyRespVO();
        resp.setExists(false);
        resp.setMatch(false);
        if (contract == null) {
            resp.setRemark(no != null
                    ? "未查到编号为「" + no + "」的合同。请核对编号，或确认这份合同不是我方出具的"
                    : "未查到与该哈希对应的合同。若文件来自其他渠道，说明它并非本系统签署的版本");
            return resp;
        }
        resp.setExists(true);
        resp.setContractNo(contract.getContractNo());
        resp.setTitle(contract.getTitle());
        resp.setContentHash(contract.getContentHash());
        resp.setSignTime(contract.getSignTime());

        String archived = contract.getContentHash();
        if (archived == null || archived.isBlank()) {
            resp.setRemark("合同存在，但尚未签署（当前状态：" + ContractStatusEnum.labelOf(contract.getStatus())
                    + "），没有存证哈希可供核验");
            return resp;
        }
        // 关键一步：读「现在的文件」重算 hash，而不是信任库里的值。
        // 有人把 OSS 上的 PDF 换掉时，库里的 content_hash 不会变，这里立刻就露馅。
        String url = firstNonBlank(contract.getSignedPdfUrl(), contract.getPdfUrl());
        if (url == null) {
            resp.setRemark("合同存在且已存档哈希，但文件地址为空，无法核验");
            return resp;
        }
        String actual = PdfContractEngine.sha256(contractFileStore.read(url));
        resp.setActualHash(actual);

        boolean fileIntact = archived.equalsIgnoreCase(actual);
        boolean hashMatches = hash == null || archived.equalsIgnoreCase(hash);
        resp.setMatch(fileIntact && hashMatches);
        if (!fileIntact) {
            resp.setRemark("文件与存档哈希不一致：这份 PDF 在签署后被修改过，不能作为签署原件");
        } else if (!hashMatches) {
            resp.setRemark("文件完好，但你提供的哈希与本合同存档的哈希不一致（可能拿错了文件）");
        } else {
            resp.setRemark("验真通过：文件哈希与签署时的存档一致，签署时间 "
                    + (contract.getSignTime() == null ? "-" : contract.getSignTime().toString()));
        }
        return resp;
    }

    // ==================== 下载 ====================

    @Override
    public EleContractFile download(Long id) {
        EleContractDO contract = contractService.getContractForWrite(id);
        String url = firstNonBlank(contract.getSignedPdfUrl(), contract.getPdfUrl());
        if (url == null) {
            throw exception(CONTRACT_PDF_NOT_GENERATED);
        }
        byte[] content = contractFileStore.read(url);
        return new EleContractFile(content, contract.getContractNo() + ".pdf");
    }

    // ==================== 私有 ====================

    /** 只有草稿 / 待签署可以出 PDF；已签署、已作废一律拒绝 */
    private void assertEditable(EleContractDO contract, String action) {
        if (ContractStatusEnum.isSigned(contract.getStatus())
                || ContractStatusEnum.isVoided(contract.getStatus())) {
            throw exception(CONTRACT_STATUS_FORBIDDEN,
                    ContractStatusEnum.labelOf(contract.getStatus()), action);
        }
    }

    /** 盖章区域必须落在页面内：章盖到纸外时文件看着正常，打开什么都没有 */
    private void assertSignArea(byte[] pdfBytes, EleContractSignReqVO reqVO) {
        int pageCount = pdfContractEngine.pageCount(pdfBytes);
        if (reqVO.getSignPage() < 1 || reqVO.getSignPage() > pageCount) {
            throw exception(CONTRACT_SIGN_PAGE_INVALID, reqVO.getSignPage(), pageCount);
        }
        if (reqVO.getSignW() <= 0 || reqVO.getSignH() <= 0) {
            throw exception(CONTRACT_SIGN_AREA_INVALID);
        }
        float[] size = pdfContractEngine.pageSize(pdfBytes, reqVO.getSignPage());
        if (reqVO.getSignX() < 0 || reqVO.getSignY() < 0
                || reqVO.getSignX() + reqVO.getSignW() > size[0] + 1f
                || reqVO.getSignY() + reqVO.getSignH() > size[1] + 1f) {
            throw exception(CONTRACT_SIGN_AREA_INVALID);
        }
    }

    /** 有手写签名图就叠上去，顺带写签名栏（签署人 / 时间 / 合同编号） */
    private byte[] appendSignatureIfPresent(byte[] signed, EleContractDO contract, EleContractSignReqVO reqVO) {
        String signatureUrl = trimToNull(reqVO.getSignatureImageUrl());
        if (signatureUrl == null) {
            return signed;
        }
        byte[] signatureBytes = contractFileStore.read(signatureUrl);
        PdfContractEngine.SignMeta meta = new PdfContractEngine.SignMeta();
        meta.setSignerName(SecurityFrameworkUtils.getLoginUserNickname());
        meta.setSignTime(LocalDateTime.now());
        meta.setContractNo(contract.getContractNo());
        // 签名框落在印章框正下方；下方贴到页脚时改放右侧，避免签名跑出纸外
        float sigY = reqVO.getSignY() - SIGNATURE_GAP > PAGE_BOTTOM_SAFE
                ? reqVO.getSignY() - SIGNATURE_GAP - reqVO.getSignH()
                : reqVO.getSignY();
        float sigX = reqVO.getSignY() - SIGNATURE_GAP > PAGE_BOTTOM_SAFE
                ? reqVO.getSignX()
                : reqVO.getSignX() + reqVO.getSignW() + 10f;
        return pdfContractEngine.appendSignature(signed, reqVO.getSignPage(), sigX, sigY,
                reqVO.getSignW(), reqVO.getSignH(), signatureBytes, meta);
    }

    private String buildFileName(String contractNo, String stage) {
        String no = contractNo == null ? "contract" : contractNo.replaceAll("[\\\\/:*?\"<>|]", "_");
        return no + "_" + stage + "_" + LocalDateTime.now().format(FILE_TIME_FMT) + ".pdf";
    }

    private Map<String, Object> parseValues(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Object> values = JsonUtils.parseMap(json);
            return values == null ? Map.of() : values;
        } catch (Exception e) {
            log.warn("[parseValues][合同字段值解析失败] json={}", json, e);
            return Map.of();
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String firstNonBlank(String a, String b) {
        String first = trimToNull(a);
        return first != null ? first : trimToNull(b);
    }

}
