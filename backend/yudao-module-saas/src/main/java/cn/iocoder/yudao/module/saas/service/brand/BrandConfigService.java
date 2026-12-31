/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.brand;

import cn.iocoder.yudao.module.saas.controller.admin.brand.vo.BrandConfigSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.brand.BrandConfigDO;
import jakarta.validation.Valid;

public interface BrandConfigService {

    /**
     * 获得当前租户的品牌配置
     *
     * 查不到时自动创建一条默认配置并返回 —— 新租户开箱即用，
     * 不会因为「还没配过品牌」导致前端拿不到标题、白屏或显示成硬编码值。
     */
    BrandConfigDO getBrandConfig();

    /**
     * 保存品牌配置（有则更新，无则创建）
     */
    void saveBrandConfig(@Valid BrandConfigSaveReqVO reqVO);

    /**
     * 恢复默认品牌
     *
     * 只重置「品牌标识」：名称、简称、标语、配色、启用状态。
     * 不清空公司主体、备案号、版权文案 —— 那些是租户的事实信息，
     * 「恢复默认品牌」不该把用户自己的备案号也抹掉。
     * Logo 与登录背景图等素材同样保留。
     */
    void resetBrandConfig();
}
