/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.product;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.CustomerProductDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

@Mapper
public interface CustomerProductMapper extends BaseMapperX<CustomerProductDO> {

    /**
     * 某客户的产品清单分页
     *
     * @param productIdFilter 关键字命中的产品编号集合；null 表示不按产品过滤，
     *                        空集合表示「关键字一个都没命中」，直接返回空页
     *                        （不要写成 in(空集合)，MyBatis-Plus 会拼出 in () 这种非法 SQL）
     */
    default PageResult<CustomerProductDO> selectPageByCustomer(CustomerProductPageReqVO reqVO,
                                                              Collection<Long> productIdFilter) {
        if (productIdFilter != null && productIdFilter.isEmpty()) {
            return PageResult.empty();
        }
        LambdaQueryWrapperX<CustomerProductDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eq(CustomerProductDO::getCustomerId, reqVO.getCustomerId());
        if (productIdFilter != null) {
            wrapper.in(CustomerProductDO::getProductId, productIdFilter);
        }
        // 推荐的排前面，再按人工排序；同序时按 id 倒序，保证翻页不重复不漏
        wrapper.orderByDesc(CustomerProductDO::getRecommended)
                .orderByAsc(CustomerProductDO::getSort)
                .orderByDesc(CustomerProductDO::getId);
        return selectPage(reqVO, wrapper);
    }

    default Long selectCountByCustomerId(Long customerId) {
        return selectCount(new LambdaQueryWrapperX<CustomerProductDO>()
                .eq(CustomerProductDO::getCustomerId, customerId));
    }

    default CustomerProductDO selectByCustomerAndProduct(Long customerId, Long productId) {
        if (customerId == null || productId == null) {
            return null;
        }
        List<CustomerProductDO> list = selectList(new LambdaQueryWrapperX<CustomerProductDO>()
                .eq(CustomerProductDO::getCustomerId, customerId)
                .eq(CustomerProductDO::getProductId, productId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 批量版：一页 20 个产品判断「哪些已经是这个客户的」，逐个查就是 20 次往返 */
    default List<CustomerProductDO> selectListByCustomerAndProducts(Long customerId, Collection<Long> productIds) {
        if (customerId == null || productIds == null || productIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<CustomerProductDO>()
                .eq(CustomerProductDO::getCustomerId, customerId)
                .in(CustomerProductDO::getProductId, productIds));
    }

    /**
     * 按产品反查引用（把产品设为私有时的拦截依据）
     *
     * 只取 customer_id / product_id 两列：这个方法只为回答「被谁引用」，
     * 把 20 列的整行拉回来纯属浪费。
     */
    default List<CustomerProductDO> selectListByProductIds(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return List.of();
        }
        LambdaQueryWrapperX<CustomerProductDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(CustomerProductDO::getCustomerId, CustomerProductDO::getProductId);
        wrapper.in(CustomerProductDO::getProductId, productIds);
        return selectList(wrapper);
    }

}
