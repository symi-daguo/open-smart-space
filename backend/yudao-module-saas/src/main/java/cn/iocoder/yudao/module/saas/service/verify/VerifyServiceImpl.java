/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.verify;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.verify.vo.VerifyVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.verify.VerifyBatchDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.verify.VerifyCodeDO;
import cn.iocoder.yudao.module.saas.dal.mysql.verify.VerifyBatchMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.verify.VerifyCodeMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 核销码 Service 实现
 *
 * <p><b>三个必须做对的点</b>：
 * <ol>
 *   <li><b>码要够随机</b>：用 {@link SecureRandom} 而不是 Math.random，
 *       否则同一毫秒生成的码有可预测性，能被猜；</li>
 *   <li><b>核销必须原子</b>：{@code UPDATE ... WHERE status=0} 影响 0 行就说明已被用掉，
 *       先查再改会让两个人同时扫同一个码都判成功；</li>
 *   <li><b>字符集去掉易混淆字符</b>：0/O、1/I 在现场手抄时几乎必错，直接不生成。</li>
 * </ol>
 */
@Service
@Validated
@Slf4j
public class VerifyServiceImpl implements VerifyService {

    /** 32 个字符：去掉 0 O I 1；长度 8 → 32^8 ≈ 1.1 万亿，撞码概率可忽略 */
    private static final char[] ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final int CODE_LENGTH = 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    private static final int STATUS_UNUSED = 0;
    private static final int STATUS_USED = 1;
    private static final int STATUS_VOID = 2;

    private static final ErrorCode BATCH_NOT_EXISTS = new ErrorCode(1_003_010_001, "核销码批次不存在：{}");
    private static final ErrorCode CODE_NOT_EXISTS = new ErrorCode(1_003_010_002, "核销码不存在");
    private static final ErrorCode CODE_ALREADY_USED = new ErrorCode(1_003_010_003, "这个核销码已经被用过了");
    private static final ErrorCode CODE_VOIDED = new ErrorCode(1_003_010_004, "这个核销码已作废");
    private static final ErrorCode CODE_CANNOT_VOID = new ErrorCode(1_003_010_006, "已核销或已作废的码不能作废");

    @Resource
    private VerifyBatchMapper batchMapper;
    @Resource
    private VerifyCodeMapper codeMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long generate(VerifyVO.GenerateReq reqVO) {
        int count = reqVO.getCount() == null ? 0 : reqVO.getCount();
        if (count < 1 || count > 10000) {
            throw exception(new ErrorCode(1_003_010_005, "单次只能生成 1~10000 个"));
        }
        VerifyBatchDO batch = new VerifyBatchDO();
        batch.setName(reqVO.getName());
        batch.setBizType(reqVO.getBizType() == null ? 9 : reqVO.getBizType());
        batch.setBizRef(reqVO.getBizRef());
        batch.setTotal(count);
        batch.setRemark(reqVO.getRemark());
        batchMapper.insert(batch);

        // 本批内先自去重，避免生成阶段就撞；跨批撞库概率极低（1.1 万亿分之一），
        // 真撞了由 uk_biz_verify_code 兜底，这一批会整体回滚，重新生成即可
        Set<String> generated = new HashSet<>(count * 2);
        while (generated.size() < count) {
            generated.add(randomCode());
        }
        for (String code : generated) {
            VerifyCodeDO entity = new VerifyCodeDO();
            entity.setBatchId(batch.getId());
            entity.setCode(code);
            entity.setStatus(STATUS_UNUSED);
            codeMapper.insert(entity);
        }
        log.info("[generate][批次({}) 生成 {} 个核销码]", batch.getId(), count);
        return batch.getId();
    }

    private String randomCode() {
        char[] buf = new char[CODE_LENGTH];
        for (int i = 0; i < CODE_LENGTH; i++) {
            buf[i] = ALPHABET[RANDOM.nextInt(ALPHABET.length)];
        }
        return new String(buf);
    }

    @Override
    public List<VerifyBatchDO> getBatchList() {
        return batchMapper.selectListAll();
    }

    @Override
    public List<VerifyCodeDO> getCodeList(Long batchId) {
        return codeMapper.selectListByBatch(batchId);
    }

    @Override
    public Map<String, Object> statistics(Long batchId) {
        // COUNT/GROUP BY：不再把整批码（最多 1 万行）全部加载到内存
        long total = 0;
        long used = 0;
        long voided = 0;
        for (Map<String, Object> row : codeMapper.countByStatus(batchId)) {
            Object statusValue = row.get("status");
            Object countValue = row.get("cnt");
            if (statusValue == null || countValue == null) {
                continue;
            }
            int status = ((Number) statusValue).intValue();
            long count = ((Number) countValue).longValue();
            total += count;
            if (status == STATUS_USED) {
                used += count;
            } else if (status == STATUS_VOID) {
                voided += count;
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", total);
        result.put("used", used);
        result.put("unused", total - used - voided);
        result.put("voided", voided);
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public VerifyVO.ConsumeResp consume(VerifyVO.ConsumeReq reqVO) {
        return TenantUtils.execute(reqVO.getTenantId(), () -> doConsume(reqVO));
    }

    private VerifyVO.ConsumeResp doConsume(VerifyVO.ConsumeReq reqVO) {
        String code = StrUtil.trimToEmpty(reqVO.getCode()).toUpperCase();
        if (code.isEmpty()) {
            throw exception(CODE_NOT_EXISTS);
        }
        VerifyCodeDO exists = codeMapper.selectByCode(code);
        if (exists == null) {
            throw exception(CODE_NOT_EXISTS);
        }
        if (exists.getStatus() != null && exists.getStatus() == STATUS_VOID) {
            throw exception(CODE_VOIDED);
        }

        // 原子核销：只有还没被用掉时才更新得动。两个人同时扫同一个码，后到的影响 0 行
        int rows = codeMapper.update(null, new LambdaUpdateWrapper<VerifyCodeDO>()
                .set(VerifyCodeDO::getStatus, STATUS_USED)
                .set(VerifyCodeDO::getUsedTime, LocalDateTime.now())
                .set(VerifyCodeDO::getUsedBy, reqVO.getUsedBy())
                .set(VerifyCodeDO::getUsedRemark, reqVO.getRemark())
                .eq(VerifyCodeDO::getId, exists.getId())
                .eq(VerifyCodeDO::getStatus, STATUS_UNUSED));
        if (rows == 0) {
            // 走到这里只有一种可能：刚才那一瞬间被别人用掉了
            throw exception(CODE_ALREADY_USED);
        }

        VerifyBatchDO batch = batchMapper.selectById(exists.getBatchId());
        Map<String, Object> stat = statistics(exists.getBatchId());

        VerifyVO.ConsumeResp resp = new VerifyVO.ConsumeResp();
        resp.setCode(code);
        resp.setBatchName(batch == null ? null : batch.getName());
        resp.setBizType(batch == null ? null : batch.getBizType());
        resp.setUsedTime(LocalDateTime.now());
        resp.setUsedCount(((Number) stat.get("used")).intValue());
        resp.setTotalCount(((Number) stat.get("total")).intValue());
        return resp;
    }

    @Override
    public void invalidate(Long id) {
        validateCode(id);
        // 条件更新：只有仍是「未使用」才作废得动。先查再无条件改的话，
        // 与扫码核销并发时会把已核销的码改成已作废，统计少算一笔、票却已经放行
        int rows = codeMapper.update(null, new LambdaUpdateWrapper<VerifyCodeDO>()
                .set(VerifyCodeDO::getStatus, STATUS_VOID)
                .eq(VerifyCodeDO::getId, id)
                .eq(VerifyCodeDO::getStatus, STATUS_UNUSED));
        if (rows == 0) {
            throw exception(CODE_CANNOT_VOID);
        }
    }

    @Override
    public void reset(Long id) {
        validateCode(id);
        codeMapper.update(null, new LambdaUpdateWrapper<VerifyCodeDO>()
                .set(VerifyCodeDO::getStatus, STATUS_UNUSED)
                .set(VerifyCodeDO::getUsedTime, null)
                .set(VerifyCodeDO::getUsedBy, null)
                .set(VerifyCodeDO::getUsedRemark, null)
                .eq(VerifyCodeDO::getId, id));
    }

    @Override
    public void deleteCode(Long id) {
        verifyCodeExists(id);
        codeMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteBatch(Long batchId) {
        VerifyBatchDO batch = batchMapper.selectById(batchId);
        if (batch == null) {
            throw exception(BATCH_NOT_EXISTS);
        }
        // 同事务把码一起删，避免留下指向已删批次的孤儿码
        for (VerifyCodeDO code : codeMapper.selectCodesByBatch(batchId)) {
            codeMapper.deleteById(code.getId());
        }
        batchMapper.deleteById(batchId);
    }

    private VerifyCodeDO validateCode(Long id) {
        VerifyCodeDO exists = id == null ? null : codeMapper.selectById(id);
        if (exists == null) {
            throw exception(CODE_NOT_EXISTS);
        }
        return exists;
    }

    private void verifyCodeExists(Long id) {
        validateCode(id);
    }
}
