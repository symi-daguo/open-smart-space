/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.brand;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.brand.BrandConfigDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 品牌配置 Mapper
 *
 * 一个租户只有一行，但这里仍用 selectList + LIMIT 1 而不是 selectOne，
 * 与模块内其它 Mapper 保持同一写法（原因见 ProductMapper.selectByBarcode 注释）。
 */
@Mapper
public interface BrandConfigMapper extends BaseMapperX<BrandConfigDO> {

    /**
     * 按指定租户取品牌配置
     *
     * **必须显式带 tenantId**，不能只靠 TenantDatabaseInterceptor：
     * /saas/brand/get 是免登录接口，请求没带 tenant-id（或带空值）时
     * WebFrameworkUtils.getTenantId 返回 null、拦截器就把租户条件整个丢掉，
     * 于是 `ORDER BY id LIMIT 1` 会返回**任意租户**的品牌行 ——
     * 匿名访问者就能读到别家的公司名与客服电话。
     *
     * 调用方用 TenantUtils.executeIgnore() 包住再调用（与 ProductMapper 同一口径）：
     * 条件由这里显式给，拦截器不再重复拼接。
     *
     * @param tenantId 租户编号；null 直接返回 null（没有租户上下文时不该返回任何行）
     */
    default BrandConfigDO selectCurrent(Long tenantId) {
        if (tenantId == null) {
            return null;
        }
        List<BrandConfigDO> list = selectList(new LambdaQueryWrapperX<BrandConfigDO>()
                .eq(BrandConfigDO::getTenantId, tenantId)
                .orderByAsc(BrandConfigDO::getId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }
}
