/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.ocr;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.VoucherSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ocr.OcrConfirmReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ocr.OcrRecordCreateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ocr.OcrRecordUpdateReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.ai.AiCapabilityConfigDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.OcrRecordDO;
import cn.iocoder.yudao.module.saas.dal.mysql.ai.AiCapabilityConfigMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.OcrRecordMapper;
import cn.iocoder.yudao.module.saas.service.finance.VoucherService;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.saas.finance.FinanceErrorCode.OCR_RECORD_DEPT_NO_PERMISSION;

@Slf4j
@Service
public class OcrServiceImpl implements OcrService {

    @Resource private OcrRecordMapper ocrRecordMapper;
    @Resource private AiCapabilityConfigMapper capabilityConfigMapper;
    @Resource private VoucherService voucherService;

    @Override
    public PageResult<OcrRecordDO> page(PageParam page, Integer ocrStatus, Integer confirmStatus, String keyword, Long deptId) {
        return ocrRecordMapper.selectScopedPage(page, ocrStatus, confirmStatus, keyword, deptId);
    }

    @Override
    public OcrRecordDO get(Long id) {
        OcrRecordDO record = requireRecord(id);
        assertRecordDept(record);
        return record;
    }

    @Override
    public Long createAndRecognize(OcrRecordCreateReqVO reqVO) {
        OcrRecordDO record = new OcrRecordDO();
        record.setSourceType(reqVO.getSourceType() == null ? 1 : reqVO.getSourceType());
        record.setFileUrl(reqVO.getFileUrl().trim());
        record.setBizType(reqVO.getBizType() == null ? 2 : reqVO.getBizType());
        record.setDeptId(DeptScopeUtils.resolveScopeDeptId(reqVO.getDeptId()));
        record.setRemark(reqVO.getRemark());
        record.setOcrStatus(0);
        record.setConfirmStatus(0);
        ocrRecordMapper.insert(record);

        recognize(record);
        ocrRecordMapper.updateById(record);
        return record.getId();
    }

    @Override
    public void updateManual(OcrRecordUpdateReqVO reqVO) {
        OcrRecordDO record = requireRecord(reqVO.getId());
        assertRecordDept(record);
        if (record.getConfirmStatus() != null && record.getConfirmStatus() == 1) {
            throw exception0(400, "该票据已确认入账，不能再修改");
        }
        if (reqVO.getTotalAmount() != null && reqVO.getTotalAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw exception0(400, "票据金额必须大于 0");
        }
        if (reqVO.getTotalAmount() != null) {
            record.setTotalAmount(reqVO.getTotalAmount().setScale(2, RoundingMode.HALF_UP));
        }
        if (reqVO.getTaxAmount() != null) {
            record.setTaxAmount(reqVO.getTaxAmount().setScale(2, RoundingMode.HALF_UP));
        }
        if (reqVO.getInvoiceNo() != null) {
            record.setInvoiceNo(reqVO.getInvoiceNo().trim());
        }
        if (reqVO.getBizType() != null) {
            record.setBizType(reqVO.getBizType());
        }
        if (reqVO.getRemark() != null) {
            record.setRemark(reqVO.getRemark());
        }
        record.setOcrStatus(1);
        record.setErrorMsg(null);
        ocrRecordMapper.updateById(record);
    }

    @Override
    public Long confirmBooking(Long id, OcrConfirmReqVO reqVO) {
        OcrRecordDO record = requireRecord(id);
        assertRecordDept(record);
        if (record.getConfirmStatus() != null && record.getConfirmStatus() == 1) {
            throw exception0(400, "该票据已确认入账，不能重复确认");
        }
        if (record.getTotalAmount() == null || record.getTotalAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw exception0(400, "请先补全票据金额并保存校正结果");
        }
        Long deptId = record.getDeptId() != null ? record.getDeptId() : reqVO.getDeptId();
        if (deptId == null) {
            throw exception0(400, "入账部门不能为空");
        }
        int bizType = reqVO.getBizType() != null ? reqVO.getBizType() : (record.getBizType() == null ? 2 : record.getBizType());
        if (bizType != 1 && bizType != 2) {
            throw exception0(400, "收支类型只能是收入或支出");
        }
        VoucherSaveReqVO voucher = new VoucherSaveReqVO();
        voucher.setDeptId(deptId);
        voucher.setBizType(bizType);
        voucher.setAmount(record.getTotalAmount().setScale(2, RoundingMode.HALF_UP));
        if (bizType == 1) {
            voucher.setIncomeType(reqVO.getIncomeType() == null || reqVO.getIncomeType().isBlank() ? "其他" : reqVO.getIncomeType());
        } else {
            voucher.setExpenseType(reqVO.getExpenseType() == null || reqVO.getExpenseType().isBlank() ? "其他" : reqVO.getExpenseType());
        }
        voucher.setProjectId(reqVO.getProjectId());
        voucher.setContractId(reqVO.getContractId());
        voucher.setCustomerId(reqVO.getCustomerId());
        voucher.setPayTime(reqVO.getPayTime() == null ? LocalDateTime.now() : reqVO.getPayTime());
        voucher.setAccount("票据 OCR");
        voucher.setRemark(buildVoucherRemark(record, reqVO.getRemark()));
        Long voucherId = voucherService.createVoucher(voucher);
        record.setBizType(bizType);
        record.setDeptId(deptId);
        record.setVoucherId(voucherId);
        record.setConfirmStatus(1);
        record.setOcrStatus(1);
        record.setErrorMsg(null);
        ocrRecordMapper.updateById(record);
        return voucherId;
    }

    private String buildVoucherRemark(OcrRecordDO record, String extra) {
        String no = record.getInvoiceNo() == null || record.getInvoiceNo().isBlank() ? "" : " 票据号 " + record.getInvoiceNo();
        String base = "票据 OCR 确认入账" + no;
        String merged = extra == null || extra.isBlank() ? base : base + "；" + extra.trim();
        return merged.length() > 500 ? merged.substring(0, 500) : merged;
    }

    private void recognize(OcrRecordDO record) {
        AiCapabilityConfigDO config = capabilityConfigMapper.selectByCapability(AiCapabilityConfigDO.CAPABILITY_OCR);
        if (config == null || !Boolean.TRUE.equals(config.getEnabled())
                || config.getBaseUrl() == null || config.getBaseUrl().isBlank()) {
            markFailed(record, "未配置可用的 OCR 能力，已降级为人工录入");
            return;
        }
        int timeoutMs = config.getTimeoutMs() == null ? 15000 : Math.max(1000, Math.min(120000, config.getTimeoutMs()));
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("fileUrl", record.getFileUrl());
            body.put("sourceType", record.getSourceType());
            body.put("bizType", record.getBizType());
            if (config.getModel() != null && !config.getModel().isBlank()) {
                body.put("model", config.getModel());
            }
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(config.getBaseUrl().trim()))
                    .timeout(Duration.ofMillis(timeoutMs))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(JsonUtils.toJsonString(body)));
            if (config.getApiKey() != null && !config.getApiKey().isBlank()) {
                builder.header("Authorization", "Bearer " + config.getApiKey().trim());
            }
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(Math.min(timeoutMs, 5000))).build();
            HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                markFailed(record, "OCR 服务返回 HTTP " + response.statusCode());
                return;
            }
            JsonNode root = JsonUtils.parseObject(response.body(), JsonNode.class);
            if (root == null) {
                markFailed(record, "OCR 服务返回为空");
                return;
            }
            JsonNode data = root.has("data") && root.get("data").isObject() ? root.get("data") : root;
            record.setProvider(config.getProvider());
            record.setExtractedJson(JsonUtils.toJsonString(root));
            record.setOcrText(textOf(data, "text", "ocrText", "content"));
            String invoiceNo = textOf(data, "invoiceNo", "invoice_no", "number", "invoiceNumber");
            if (invoiceNo == null) {
                invoiceNo = textOf(root, "invoiceNo", "invoice_no", "number");
            }
            record.setInvoiceNo(invoiceNo == null ? null : invoiceNo.length() > 64 ? invoiceNo.substring(0, 64) : invoiceNo.trim());
            record.setTotalAmount(decimalOf(data, "totalAmount", "total_amount", "amount", "total"));
            record.setTaxAmount(decimalOf(data, "taxAmount", "tax_amount", "tax"));
            record.setOcrStatus(1);
            record.setErrorMsg(null);
        } catch (Exception e) {
            log.warn("[recognize][票据识别失败，降级人工录入] {}", e.getMessage());
            markFailed(record, "OCR 调用失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
    }

    private void markFailed(OcrRecordDO record, String message) {
        record.setOcrStatus(2);
        record.setErrorMsg(message != null && message.length() > 500 ? message.substring(0, 500) : message);
    }

    private static String textOf(JsonNode node, String... keys) {
        if (node == null) {
            return null;
        }
        for (String key : keys) {
            JsonNode v = node.get(key);
            if (v != null && !v.isNull()) {
                String text = v.asText();
                if (text != null && !text.isBlank()) {
                    return text.trim();
                }
            }
        }
        return null;
    }

    private static BigDecimal decimalOf(JsonNode node, String... keys) {
        String text = textOf(node, keys);
        if (text == null) {
            return null;
        }
        try {
            return new BigDecimal(text.replace(",", "").replace("¥", "").replace("￥", "").trim())
                    .setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private OcrRecordDO requireRecord(Long id) {
        OcrRecordDO record = ocrRecordMapper.selectById(id);
        if (record == null) {
            throw exception0(404, "票据识别记录不存在");
        }
        return record;
    }

    /** v1.1.2：把通用 IllegalArgumentException 翻译成 OCR 业务错误码，不裸抛 500 */
    private void assertRecordDept(OcrRecordDO record) {
        try {
            DeptScopeUtils.assertSameDept(record.getDeptId());
        } catch (IllegalArgumentException e) {
            throw exception(OCR_RECORD_DEPT_NO_PERMISSION);
        }
    }
}
