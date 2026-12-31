/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanConfigVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanConfigDO;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanConfigMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.PlanExtraErrorCode.*;

/**
 * 配单配置 Service
 *
 * 这张配置是**算价规则**，不是展示开关：PlanService.calculate 每次算价都会读它。
 * 因此这里有两个必须守住的点：
 *
 *   1. 读不到配置行时返回「语义等价于旧行为」的默认值（不落库）。
 *      —— 否则任何一个还没跑 SQL 的租户，算价会直接 NPE 或金额全变。
 *   2. 保存时把 null 补成默认值，而不是写成 null。
 *      —— 前端少传一个字段就变成「该项无配置」，算价再走兜底分支，
 *         现场表现为「保存了但没生效」，极难查。
 */
@Service
@Validated
@Slf4j
public class PlanConfigService {

    /** 费用模式：按产品数 */
    public static final int MODE_BY_PRODUCT = 1;
    /** 费用模式：按金额比例 */
    public static final int MODE_BY_AMOUNT = 2;
    /** 费用模式：整单固定 */
    public static final int MODE_FIXED = 3;

    /** 默认最低毛利率（%）—— 与前端产品页/方案页的配色阈值保持一致 */
    private static final BigDecimal DEFAULT_MIN_GROSS_RATE = new BigDecimal("15.00");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    @Resource
    private PlanConfigMapper planConfigMapper;

    /**
     * 读生效配置（算价用）
     *
     * 没有配置行时返回默认对象（id 为 null，绝不 insert）——
     * 默认值 = 按产品数 + value 0，等价于「沿用产品档案里的安装费/调试费」，
     * 也就是改造前的行为，历史金额一分不变。
     */
    public PlanConfigDO getEffectiveConfig() {
        PlanConfigDO config = planConfigMapper.selectConfig();
        return config != null ? config : buildDefault();
    }

    /** 配置页用：返回 VO，并标记当前是不是兜底默认值 */
    public PlanConfigVO getConfig() {
        PlanConfigDO config = planConfigMapper.selectConfig();
        PlanConfigVO vo = BeanUtils.toBean(config != null ? config : buildDefault(), PlanConfigVO.class);
        vo.setUsingDefault(config == null);
        return vo;
    }

    /**
     * 保存配置（租户级单行 upsert）
     *
     * 不做「先查后插」的并发乐观锁：租户内只有管理员会改，撞了最多是两行里取第一行，
     * 而库上有 uk_plan_config_tenant 唯一索引兜底 —— 真并发时第二个会直接报唯一键冲突，
     * 比静默插出两行好。
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateConfig(PlanConfigVO reqVO) {
        validate(reqVO);

        PlanConfigDO update = BeanUtils.toBean(reqVO, PlanConfigDO.class);

        PlanConfigDO exists = planConfigMapper.selectConfig();
        if (exists == null) {
            // insert：tenant_id / deleted / 审计字段由框架自动填充
            planConfigMapper.insert(update);
            return;
        }
        // 用 update(entity, wrapper) 而不是 updateById：updateById 会跳过 null 字段，
        // 「把最低毛利率清空」就永远保存不下去（旧值一直生效，表现为"改了没反应"）。
        LambdaUpdateWrapper<PlanConfigDO> wrapper = new LambdaUpdateWrapper<PlanConfigDO>()
                .eq(PlanConfigDO::getId, exists.getId());
        if (update.getMinGrossRate() == null) {
            // 显式写 NULL：留空 = 不预警
            wrapper.set(PlanConfigDO::getMinGrossRate, null);
        }
        update.setId(null); // 主键只用于定位，不进 SET
        planConfigMapper.update(update, wrapper);
    }

    /**
     * 成本/毛利对当前用户是否可见
     *
     * 超管永远可见 —— 否则老板配了一个「不给业务员看」，
     * 自己也看不到成本，只能去改库，等于把开关做成了单向门。
     */
    public boolean isCostVisible() {
        return !Boolean.FALSE.equals(getEffectiveConfig().getShowCostToSalesman()) || DeptScopeUtils.isSuperAdmin();
    }

    // ==================== 私有 ====================

    private PlanConfigDO buildDefault() {
        PlanConfigDO config = new PlanConfigDO();
        config.setInstallFeeMode(MODE_BY_PRODUCT);
        config.setInstallFeeValue(BigDecimal.ZERO);
        config.setDebugFeeMode(MODE_BY_PRODUCT);
        config.setDebugFeeValue(BigDecimal.ZERO);
        config.setDiscountEnabled(Boolean.TRUE);
        config.setShowCostToSalesman(Boolean.TRUE);
        config.setMinGrossRate(DEFAULT_MIN_GROSS_RATE);
        return config;
    }

    private void validate(PlanConfigVO reqVO) {
        checkMode("安装费", reqVO.getInstallFeeMode(), reqVO.getInstallFeeValue());
        checkMode("调试费", reqVO.getDebugFeeMode(), reqVO.getDebugFeeValue());

        BigDecimal minRate = reqVO.getMinGrossRate();
        if (minRate != null && (minRate.compareTo(BigDecimal.ZERO) < 0 || minRate.compareTo(HUNDRED) > 0)) {
            throw exception(CONFIG_MIN_GROSS_RATE_INVALID);
        }
        // 两个开关不传时按「开启」处理：少传一个字段不该等于把折扣/成本悄悄关掉
        if (reqVO.getInstallFeeMode() == null) {
            reqVO.setInstallFeeMode(MODE_BY_PRODUCT);
        }
        if (reqVO.getDebugFeeMode() == null) {
            reqVO.setDebugFeeMode(MODE_BY_PRODUCT);
        }
        if (reqVO.getInstallFeeValue() == null) {
            reqVO.setInstallFeeValue(BigDecimal.ZERO);
        }
        if (reqVO.getDebugFeeValue() == null) {
            reqVO.setDebugFeeValue(BigDecimal.ZERO);
        }
        if (reqVO.getDiscountEnabled() == null) {
            reqVO.setDiscountEnabled(Boolean.TRUE);
        }
        if (reqVO.getShowCostToSalesman() == null) {
            reqVO.setShowCostToSalesman(Boolean.TRUE);
        }
    }

    private void checkMode(String label, Integer mode, BigDecimal value) {
        if (mode != null && mode != MODE_BY_PRODUCT && mode != MODE_BY_AMOUNT && mode != MODE_FIXED) {
            throw exception(CONFIG_FEE_MODE_INVALID, label, String.valueOf(mode));
        }
        if (value == null) {
            return;
        }
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            throw exception(CONFIG_FEE_VALUE_INVALID, label);
        }
        // 比例模式：0~100 的百分数。允许 0（等价于不收），但 >100 一定是把「元」填进了「%」
        if (mode != null && mode == MODE_BY_AMOUNT && value.compareTo(HUNDRED) > 0) {
            throw exception(CONFIG_FEE_RATIO_INVALID, label);
        }
    }
}
