/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.product;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductImageGroupDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface ProductImageGroupMapper extends BaseMapperX<ProductImageGroupDO> {

    /**
     * 全部分组，按 sort / id 排序
     *
     * 组树在内存里拼（Service 里一次拿全量），不做「按父级递归查库」：
     * 递归查库是 N+1，分组上百个时左树要转好几秒；分组总量天然很小（几十个），
     * 一次全查再内存组树是唯一合理的做法。
     */
    default List<ProductImageGroupDO> selectListAllOrdered() {
        return selectList(new LambdaQueryWrapperX<ProductImageGroupDO>()
                .orderByAsc(ProductImageGroupDO::getSort)
                .orderByAsc(ProductImageGroupDO::getId));
    }

    /** 同一父级下按名称查重（新增/改名时用），excludeId 非空时排除自己 */
    default ProductImageGroupDO selectByParentAndName(Long parentId, String name, Long excludeId) {
        // 不用 selectOne(wrapper)：MyBatis-Plus 3.5.17 在 PostgreSQL 上走游标会报
        // "这个 statement 已经被关闭"，统一改成 selectList + LIMIT 1（见 ProductMapper 的同款注释）
        List<ProductImageGroupDO> list = selectList(new LambdaQueryWrapperX<ProductImageGroupDO>()
                .eq(ProductImageGroupDO::getParentId, parentId)
                .eq(ProductImageGroupDO::getName, name)
                .neIfPresent(ProductImageGroupDO::getId, excludeId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 有没有子分组（删除前拦截） */
    default Long selectCountByParentId(Long parentId) {
        return selectCount(ProductImageGroupDO::getParentId, parentId);
    }
}
