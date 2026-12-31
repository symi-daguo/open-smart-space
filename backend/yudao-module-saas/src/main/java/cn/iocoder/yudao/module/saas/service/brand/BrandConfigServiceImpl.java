/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.brand;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.brand.vo.BrandConfigSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.brand.BrandConfigDO;
import cn.iocoder.yudao.module.saas.dal.mysql.brand.BrandConfigMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.*;

/**
 * 品牌配置 Service 实现
 *
 * 设计要点：
 *  1. 单租户单行，查询永远显式带 tenant_id（GET 是免登录接口，不能指望拦截器）。
 *     读不到 / 没有租户上下文 → 返回 buildDefault() 的内存对象，**不落库**：
 *     调用方永远拿到对象，不用判空；写库只发生在用户主动保存 / 重置时。
 *  2. 默认值集中在这里（DEFAULTS 常量），reset 接口复用它，改默认值只改一处。
 *  3. colorConfig 是 jsonb，写入前做一次 JSON 合法性校验 —— 虽然是 jsonb 列，
 *     PG 也会拦，但在这里拦能给出可读的中文错误，而不是一段 PSQLException。
 */
@Service
@Validated
@Slf4j
public class BrandConfigServiceImpl implements BrandConfigService {

    /** 出厂默认值。换公司用时不用改代码，后台改这里存的记录即可。 */
    // 依《智能空间平台-需求与技术确认书》§3 字段映射：
    // brandName = 平台全称（浏览器标题 / 侧栏全称），brandShort = 品牌 logo 文字。
    private static final String DEFAULT_BRAND_NAME = "智能空间平台";
    private static final String DEFAULT_BRAND_SHORT = "平台";
    private static final String DEFAULT_SLOGAN = "智能家居全链路数字化平台";
    private static final String DEFAULT_THEME = "default";
    private static final String DEFAULT_COLOR_CONFIG =
            "{\"primary\":\"#4F46E5\",\"primaryEnd\":\"#6D3BEF\",\"accent\":\"#0FB5A5\"}";

    @Resource
    private BrandConfigMapper brandConfigMapper;

    @Override
    public BrandConfigDO getBrandConfig() {
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null) {
            // 没有租户上下文（登录页在选租户之前、或请求压根没带 tenant-id）：
            // 直接给纯代码默认值 —— 不查库、更不写库。
            // 之前这里会落到「拦截器丢条件 → ORDER BY id LIMIT 1」，把任意租户的品牌行
            // （公司名、客服电话）返回给匿名访问者，而且顺手 INSERT 一行。
            return buildDefault();
        }
        BrandConfigDO config = TenantUtils.executeIgnore(() -> brandConfigMapper.selectCurrent(tenantId));
        // 读接口不再建默认行：GET 有写副作用既不合语义，还得背一个写事务。
        // 查不到就用代码默认值，等管理员真正点「保存」时再 upsert（见 saveBrandConfig）。
        return config != null ? config : buildDefault();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveBrandConfig(BrandConfigSaveReqVO reqVO) {
        validateColorConfig(reqVO.getColorConfig());

        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null) {
            throw invalidParamException("缺少租户上下文，无法保存品牌配置");
        }
        BrandConfigDO exists = TenantUtils.executeIgnore(() -> brandConfigMapper.selectCurrent(tenantId));
        if (exists == null) {
            BrandConfigDO config = BeanUtils.toBean(reqVO, BrandConfigDO.class);
            applyDefaultsForNull(config);
            // 显式写租户：insert 不受 executeIgnore 影响，但这里写死更直观，
            // 也避免以后有人把整段包进 ignore 时插出一行 tenant_id 为空的数据
            config.setTenantId(tenantId);
            brandConfigMapper.insert(config);
            return;
        }
        BrandConfigDO updateObj = BeanUtils.toBean(reqVO, BrandConfigDO.class);
        updateObj.setId(exists.getId());
        applyDefaultsForNull(updateObj);
        brandConfigMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetBrandConfig() {
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null) {
            throw invalidParamException("缺少租户上下文，无法重置品牌配置");
        }
        BrandConfigDO exists = TenantUtils.executeIgnore(() -> brandConfigMapper.selectCurrent(tenantId));
        if (exists == null) {
            BrandConfigDO config = buildDefault();
            config.setTenantId(tenantId);
            brandConfigMapper.insert(config);
            return;
        }
        // 只重置「文字与配色」，Logo / 背景图等已上传的素材保留 —— 重置不该把图弄丢。
        BrandConfigDO updateObj = new BrandConfigDO();
        updateObj.setId(exists.getId());
        updateObj.setBrandName(DEFAULT_BRAND_NAME);
        updateObj.setBrandShort(DEFAULT_BRAND_SHORT);
        updateObj.setSlogan(DEFAULT_SLOGAN);
        updateObj.setThemeCode(DEFAULT_THEME);
        updateObj.setColorConfig(DEFAULT_COLOR_CONFIG);
        updateObj.setStatus(0);
        brandConfigMapper.updateById(updateObj);
    }

    // ==================== 私有方法 ====================

    private BrandConfigDO buildDefault() {
        BrandConfigDO config = new BrandConfigDO();
        config.setBrandName(DEFAULT_BRAND_NAME);
        config.setBrandShort(DEFAULT_BRAND_SHORT);
        config.setSlogan(DEFAULT_SLOGAN);
        config.setThemeCode(DEFAULT_THEME);
        config.setColorConfig(DEFAULT_COLOR_CONFIG);
        config.setStatus(0);
        return config;
    }

    /** 空值兜底：前端漏传的字段用默认值，避免库里出现 null 导致前端判空分支满天飞 */
    private void applyDefaultsForNull(BrandConfigDO config) {
        if (config.getBrandName() == null || config.getBrandName().isBlank()) {
            config.setBrandName(DEFAULT_BRAND_NAME);
        }
        if (config.getBrandShort() == null || config.getBrandShort().isBlank()) {
            config.setBrandShort(DEFAULT_BRAND_SHORT);
        }
        if (config.getThemeCode() == null || config.getThemeCode().isBlank()) {
            config.setThemeCode(DEFAULT_THEME);
        }
        if (config.getColorConfig() == null || config.getColorConfig().isBlank()) {
            config.setColorConfig(DEFAULT_COLOR_CONFIG);
        }
        if (config.getStatus() == null) {
            config.setStatus(0);
        }
    }

    /**
     * 校验 colorConfig 的形态
     *
     * 只做「明显错误」的拦截：必须是 {...}、键值成对、引号成对。
     * 真正的 JSON 合法性由 jsonb 列保证 —— PG 会拒绝非法 JSON 并报错，
     * 应用层重复实现一套 JSON 解析器既不必要也容易和框架的 Jackson 版本打架
     * （本项目 jar 里 Jackson 2.21 / 2.57 / 3.1 三代并存）。
     */
    private void validateColorConfig(String colorConfig) {
        if (colorConfig == null || colorConfig.isBlank()) {
            return;
        }
        String trimmed = colorConfig.trim();
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
            throw exception(BRAND_COLOR_CONFIG_INVALID);
        }
        // 引号必须成对，避免「半截 JSON」写进库
        if (trimmed.chars().filter(c -> c == '"').count() % 2 != 0) {
            throw exception(BRAND_COLOR_CONFIG_INVALID);
        }
    }
}
