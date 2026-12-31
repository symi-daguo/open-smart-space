/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiUsageRecordPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiUsageRecordReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiUsageRecordRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiUsageSummaryRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.ai.AiCapabilityConfigDO;
import cn.iocoder.yudao.module.saas.framework.module.ModuleRegistry;
import cn.iocoder.yudao.module.saas.dal.dataobject.ai.AiUsageRecordDO;
import cn.iocoder.yudao.module.saas.dal.mysql.ai.AiCapabilityConfigMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.ai.AiUsageRecordMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AI_SCENE_REQUIRED;

/**
 * AI 调用用量账本 Service 实现。
 *
 * <p>幂等口径：requestId 非空时先查重，命中直接返回已有编号；并发撞唯一索引
 * {@code DuplicateKeyException} 后再查一次兜底，保证同一次调用只记一条账。
 *
 * <p>说明：本版只提供记账接口；对话链路（AgentLlmClient / AgentChatLoop）暂不自动写账本，
 * 待后续版本在能稳妥拿到 usage（prompt/completion/total tokens）时接入，当前 LLM 行为保持不变。
 */
@Slf4j
@Service
public class AiUsageServiceImpl implements AiUsageService {

    private static final BigDecimal THOUSAND = BigDecimal.valueOf(1000);
    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final int MIN_DAYS = 1;
    private static final int MAX_DAYS = 90;
    private static final int MAX_ERROR_MSG = 255;

    @Resource
    private AiUsageRecordMapper usageRecordMapper;
    @Resource
    private AiCapabilityConfigMapper capabilityConfigMapper;

    @Override
    public Long record(AiUsageRecordReqVO reqVO, Long userId) {
        if (reqVO.getScene() == null || reqVO.getScene().isBlank()) {
            throw exception(AI_SCENE_REQUIRED);
        }
        Long tenantId = TenantContextHolder.getTenantId();
        String requestId = reqVO.getRequestId() == null || reqVO.getRequestId().isBlank()
                ? null : reqVO.getRequestId().trim();

        // 1. 同 requestId 已有记录：直接返回，不重复记账
        if (requestId != null) {
            AiUsageRecordDO existed = usageRecordMapper.selectByRequestId(tenantId, requestId);
            if (existed != null) {
                return existed.getId();
            }
        }

        // 2. 汇总 token：空 / 0 时 = prompt + completion
        int promptTokens = reqVO.getPromptTokens() == null ? 0 : reqVO.getPromptTokens();
        int completionTokens = reqVO.getCompletionTokens() == null ? 0 : reqVO.getCompletionTokens();
        int totalTokens = reqVO.getTotalTokens() == null || reqVO.getTotalTokens() == 0
                ? promptTokens + completionTokens : reqVO.getTotalTokens();

        // 3. 费用：显式传入优先；为空按 llm 能力配置的单价计算，无配置按 0
        BigDecimal amount = reqVO.getAmount();
        if (amount == null) {
            amount = calcAmount(promptTokens, completionTokens);
        }

        AiUsageRecordDO record = new AiUsageRecordDO();
        record.setUserId(userId);
        record.setScene(reqVO.getScene().trim());
        record.setProvider(trim(reqVO.getProvider(), 32));
        record.setModel(trim(reqVO.getModel(), 96));
        record.setRequestId(requestId);
        record.setPromptTokens(promptTokens);
        record.setCompletionTokens(completionTokens);
        record.setTotalTokens(totalTokens);
        record.setAmount(amount.setScale(6, RoundingMode.HALF_UP));
        record.setCurrency(reqVO.getCurrency() == null || reqVO.getCurrency().isBlank()
                ? "CNY" : reqVO.getCurrency().trim());
        record.setStatus(reqVO.getStatus() == null ? AiUsageRecordDO.STATUS_SUCCESS : reqVO.getStatus());
        record.setDurationMs(reqVO.getDurationMs());
        record.setErrorMsg(trim(reqVO.getErrorMsg(), MAX_ERROR_MSG));

        try {
            usageRecordMapper.insert(record);
        } catch (DuplicateKeyException e) {
            // 并发同 requestId 撞唯一键：再查一次返回已有记录
            AiUsageRecordDO existed = requestId == null ? null
                    : usageRecordMapper.selectByRequestId(tenantId, requestId);
            if (existed != null) {
                return existed.getId();
            }
            throw e;
        }
        return record.getId();
    }

    @Override
    public PageResult<AiUsageRecordRespVO> page(AiUsageRecordPageReqVO reqVO) {
        PageResult<AiUsageRecordDO> page = usageRecordMapper.selectPage(reqVO, reqVO.getScene());
        List<AiUsageRecordRespVO> list = new ArrayList<>(page.getList().size());
        for (AiUsageRecordDO row : page.getList()) {
            list.add(toRespVO(row));
        }
        return new PageResult<>(list, page.getTotal());
    }

    @Override
    public AiUsageSummaryRespVO summary(Integer days) {
        int range = days == null ? 7 : days;
        range = Math.min(MAX_DAYS, Math.max(MIN_DAYS, range));
        LocalDateTime cutoff = LocalDateTime.now().minusDays(range);

        List<AiUsageRecordDO> rows = usageRecordMapper.selectListSince(cutoff, null);
        AiUsageSummaryRespVO summary = new AiUsageSummaryRespVO();
        summary.setTotalCount((long) rows.size());

        long totalTokens = 0;
        BigDecimal totalAmount = BigDecimal.ZERO;
        long successCount = 0;
        long failCount = 0;
        Map<String, long[]> sceneTokens = new HashMap<>();
        Map<String, BigDecimal> sceneAmount = new HashMap<>();
        Map<String, Long> sceneCount = new HashMap<>();
        Map<String, long[]> dayTokens = new HashMap<>();
        Map<String, BigDecimal> dayAmount = new HashMap<>();
        Map<String, Long> dayCount = new HashMap<>();
        Map<String, long[]> moduleTokens = new HashMap<>();
        Map<String, BigDecimal> moduleAmount = new HashMap<>();
        Map<String, Long> moduleCount = new HashMap<>();

        for (AiUsageRecordDO row : rows) {
            int tokens = row.getTotalTokens() == null ? 0 : row.getTotalTokens();
            BigDecimal amount = row.getAmount() == null ? BigDecimal.ZERO : row.getAmount();
            totalTokens += tokens;
            totalAmount = totalAmount.add(amount);
            if (Objects.equals(row.getStatus(), AiUsageRecordDO.STATUS_SUCCESS)) {
                successCount++;
            } else {
                failCount++;
            }

            String scene = row.getScene() == null ? "" : row.getScene();
            sceneCount.merge(scene, 1L, Long::sum);
            sceneTokens.computeIfAbsent(scene, k -> new long[1])[0] += tokens;
            sceneAmount.merge(scene, amount, BigDecimal::add);

            String module = ModuleRegistry.moduleOfTool(scene);
            if (module == null || module.isBlank()) {
                module = "other";
            }
            moduleCount.merge(module, 1L, Long::sum);
            moduleTokens.computeIfAbsent(module, k -> new long[1])[0] += tokens;
            moduleAmount.merge(module, amount, BigDecimal::add);

            String day = row.getCreateTime() == null ? "" : DAY_FORMAT.format(row.getCreateTime());
            dayCount.merge(day, 1L, Long::sum);
            dayTokens.computeIfAbsent(day, k -> new long[1])[0] += tokens;
            dayAmount.merge(day, amount, BigDecimal::add);
        }

        summary.setTotalTokens(totalTokens);
        summary.setTotalAmount(totalAmount.setScale(6, RoundingMode.HALF_UP));
        summary.setSuccessCount(successCount);
        summary.setFailCount(failCount);

        List<AiUsageSummaryRespVO.SceneItem> byScene = new ArrayList<>();
        sceneCount.forEach((scene, count) -> {
            AiUsageSummaryRespVO.SceneItem item = new AiUsageSummaryRespVO.SceneItem();
            item.setScene(scene);
            item.setCount(count);
            item.setTokens(sceneTokens.get(scene)[0]);
            item.setAmount(sceneAmount.get(scene).setScale(6, RoundingMode.HALF_UP));
            byScene.add(item);
        });
        summary.setByScene(byScene);

        List<AiUsageSummaryRespVO.DayItem> byDay = new ArrayList<>();
        dayCount.forEach((day, count) -> {
            AiUsageSummaryRespVO.DayItem item = new AiUsageSummaryRespVO.DayItem();
            item.setDay(day);
            item.setCount(count);
            item.setTokens(dayTokens.get(day)[0]);
            item.setAmount(dayAmount.get(day).setScale(6, RoundingMode.HALF_UP));
            byDay.add(item);
        });
        summary.setByDay(byDay);

        List<AiUsageSummaryRespVO.ModuleItem> byModule = new ArrayList<>();
        moduleCount.forEach((module, count) -> {
            AiUsageSummaryRespVO.ModuleItem item = new AiUsageSummaryRespVO.ModuleItem();
            item.setModule(module);
            String moduleName = ModuleRegistry.nameOf(module);
            item.setModuleName(moduleName == null || moduleName.isBlank() ? "其他" : moduleName);
            item.setCount(count);
            item.setTokens(moduleTokens.get(module)[0]);
            item.setAmount(moduleAmount.get(module).setScale(6, RoundingMode.HALF_UP));
            byModule.add(item);
        });
        summary.setByModule(byModule);
        return summary;
    }

    /**
     * 按 llm 能力配置的附加单价估算费用：inputPricePer1k / outputPricePer1k（元 / 千 token）。
     * 缺单价的一侧按 0 计；无 llm 配置时整体返回 0。
     */
    private BigDecimal calcAmount(int promptTokens, int completionTokens) {
        AiCapabilityConfigDO llm = capabilityConfigMapper.selectByCapability(AiCapabilityConfigDO.CAPABILITY_LLM);
        if (llm == null || llm.getExtraJson() == null || llm.getExtraJson().isBlank()) {
            return BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);
        }
        Map<String, Object> extra;
        try {
            extra = JsonUtils.parseObject(llm.getExtraJson(), Map.class);
        } catch (RuntimeException e) {
            log.warn("[calcAmount][llm 附加配置不是合法 JSON，按 0 计费]");
            return BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);
        }
        BigDecimal inPrice = priceOf(extra.get("inputPricePer1k"));
        BigDecimal outPrice = priceOf(extra.get("outputPricePer1k"));
        BigDecimal promptCost = BigDecimal.valueOf(promptTokens)
                .divide(THOUSAND, 10, RoundingMode.HALF_UP).multiply(inPrice);
        BigDecimal completionCost = BigDecimal.valueOf(completionTokens)
                .divide(THOUSAND, 10, RoundingMode.HALF_UP).multiply(outPrice);
        return promptCost.add(completionCost).setScale(6, RoundingMode.HALF_UP);
    }

    private static BigDecimal priceOf(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(value.toString());
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    private static String trim(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    private AiUsageRecordRespVO toRespVO(AiUsageRecordDO row) {

        AiUsageRecordRespVO vo = new AiUsageRecordRespVO();
        vo.setId(row.getId());
        vo.setUserId(row.getUserId());
        vo.setScene(row.getScene());
        vo.setProvider(row.getProvider());
        vo.setModel(row.getModel());
        vo.setRequestId(row.getRequestId());
        vo.setPromptTokens(row.getPromptTokens());
        vo.setCompletionTokens(row.getCompletionTokens());
        vo.setTotalTokens(row.getTotalTokens());
        vo.setAmount(row.getAmount());
        vo.setCurrency(row.getCurrency());
        vo.setStatus(row.getStatus());
        vo.setDurationMs(row.getDurationMs());
        vo.setErrorMsg(row.getErrorMsg());
        vo.setCreateTime(row.getCreateTime());
        return vo;
    }
}
