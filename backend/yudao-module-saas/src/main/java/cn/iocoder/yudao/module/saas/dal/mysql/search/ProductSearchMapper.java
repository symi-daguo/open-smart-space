/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.search;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Locale;

/**
 * 全局搜索 - 产品检索 Mapper
 *
 * <p>可见性与既有产品列表一致：本租户私有产品 + 所有租户公开产品；
 * 只返回有效（status = 0）产品。</p>
 */
@Mapper
public interface ProductSearchMapper extends BaseMapperX<ProductDO> {

    int SCOPE_PUBLIC = 2;
    int STATUS_VALID = 0;

    default List<ProductDO> searchByKeyword(String keyword, int limit) {
        Long tenantId = TenantContextHolder.getTenantId();
        String kw = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
        LambdaQueryWrapperX<ProductDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eq(ProductDO::getStatus, STATUS_VALID);
        wrapper.and(w -> w.apply("LOWER(name) LIKE {0}", kw)
                .or().apply("LOWER(model) LIKE {0}", kw)
                .or().apply("LOWER(barcode) LIKE {0}", kw)
                .or().apply("LOWER(COALESCE(pinyin, '')) LIKE {0}", kw)
                .or().apply("LOWER(COALESCE(pinyin_abbr, '')) LIKE {0}", kw));
        wrapper.and(w -> w.eq(ProductDO::getTenantId, tenantId)
                .or().eq(ProductDO::getScope, SCOPE_PUBLIC));
        wrapper.orderByDesc(ProductDO::getId);
        wrapper.last("LIMIT " + limit);
        return selectList(wrapper);
    }
}
