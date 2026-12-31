/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.product;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductImageDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

@Mapper
public interface ProductImageMapper extends BaseMapperX<ProductImageDO> {

    /** 某产品的全部图，按 sort 再按 id（sort 相同也有稳定顺序） */
    default List<ProductImageDO> selectListByProductId(Long productId) {
        return selectList(new LambdaQueryWrapperX<ProductImageDO>()
                .eq(ProductImageDO::getProductId, productId)
                .orderByAsc(ProductImageDO::getSort)
                .orderByAsc(ProductImageDO::getId));
    }

    /** 某分组的图（分组页右半边），同样带稳定排序 */
    default List<ProductImageDO> selectListByGroupId(Long groupId) {
        return selectList(new LambdaQueryWrapperX<ProductImageDO>()
                .eq(ProductImageDO::getGroupId, groupId)
                .orderByAsc(ProductImageDO::getSort)
                .orderByAsc(ProductImageDO::getId));
    }

    /**
     * 查产品是否已经挂了这张图（唯一索引的前置检查）
     *
     * 不用 selectOne(wrapper)：3.5.17 在 PostgreSQL 上会走游标，
     * 报 "这个 statement 已经被关闭"（见 ProductMapper 里同款注释）。
     */
    default ProductImageDO selectByProductAndUrl(Long productId, String url) {
        List<ProductImageDO> list = selectList(new LambdaQueryWrapperX<ProductImageDO>()
                .eq(ProductImageDO::getProductId, productId)
                .eq(ProductImageDO::getUrl, url)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 该产品的主图（image_type = 1） */
    default ProductImageDO selectMainByProductId(Long productId) {
        List<ProductImageDO> list = selectList(new LambdaQueryWrapperX<ProductImageDO>()
                .eq(ProductImageDO::getProductId, productId)
                .eq(ProductImageDO::getImageType, ProductImageDO.TYPE_MAIN)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 分组下有多少张图（删除分组前拦截） */
    default Long selectCountByGroupId(Long groupId) {
        return selectCount(ProductImageDO::getGroupId, groupId);
    }

    /** 组内最大 sort，新增时接着往后排 */
    default Integer selectMaxSortByProductId(Long productId) {
        List<ProductImageDO> list = selectList(new LambdaQueryWrapperX<ProductImageDO>()
                .eq(ProductImageDO::getProductId, productId)
                .orderByDesc(ProductImageDO::getSort)
                .last("LIMIT 1"));
        return list.isEmpty() || list.get(0).getSort() == null ? 0 : list.get(0).getSort();
    }

    /** 批量查（导入时判断哪些产品已经有图，一次查完避免逐行查） */
    default List<ProductImageDO> selectListByProductIds(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<ProductImageDO>()
                .in(ProductImageDO::getProductId, productIds));
    }

    /**
     * 每个分组各有几张图（分组树上的计数）
     *
     * 原生 GROUP BY 一次查完：12000 个产品可能有 5 万张图，
     * 按分组循环 selectCount 就是几十次查询。
     * tenant_id 由多租户拦截器自动补；deleted = 0 必须手写。
     */
    @Select("SELECT group_id, COUNT(*) AS image_count FROM prd_product_image "
            + "WHERE deleted = 0 AND group_id IS NOT NULL GROUP BY group_id")
    List<ProductImageGroupCount> selectCountGroupByGroupId();
}
