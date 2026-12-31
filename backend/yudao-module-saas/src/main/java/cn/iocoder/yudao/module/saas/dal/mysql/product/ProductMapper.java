/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.product;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

@Mapper
public interface ProductMapper extends BaseMapperX<ProductDO> {

    /** 可见范围：私有 */
    int SCOPE_PRIVATE = 1;
    /** 可见范围：公开（所有租户可见） */
    int SCOPE_PUBLIC = 2;

    /**
     * 加「本租户 + 公开产品」的可见性条件
     *
     * 必须手写：调用方用 TenantUtils.executeIgnore() 关掉了租户拦截器，
     * 拦截器不会再自动加 tenant_id，不手写就是「查全部租户的数据」。
     */
    default void withVisibleScope(LambdaQueryWrapperX<ProductDO> wrapper,
                                  Long tenantId, Integer scopeFilter) {
        // 注意 lambda 里的 w 是父类型 LambdaQueryWrapper，所以这个方法不能返回 wrapper
        wrapper.and(w -> w.eq(ProductDO::getTenantId, tenantId)
                .or().eq(ProductDO::getScope, SCOPE_PUBLIC));
        // 光看公开 / 光看私有 是二次筛选，和上面的可见性条件是 AND 关系
        if (scopeFilter != null) {
            wrapper.eq(ProductDO::getScope, scopeFilter);
        }
    }

    default PageResult<ProductDO> selectPage(ProductPageReqVO reqVO, Long tenantId) {
        LambdaQueryWrapperX<ProductDO> wrapper = new LambdaQueryWrapperX<ProductDO>()
                .likeIfPresent(ProductDO::getName, reqVO.getName())
                .likeIfPresent(ProductDO::getModel, reqVO.getModel())
                .likeIfPresent(ProductDO::getBarcode, reqVO.getBarcode())
                .eqIfPresent(ProductDO::getCategoryId, reqVO.getCategoryId())
                .eqIfPresent(ProductDO::getBrandId, reqVO.getBrandId())
                .eqIfPresent(ProductDO::getSeriesId, reqVO.getSeriesId())
                .eqIfPresent(ProductDO::getStatus, reqVO.getStatus())
                .eqIfPresent(ProductDO::getIsCommon, reqVO.getIsCommon());
        if (reqVO.getKeyword() != null && !reqVO.getKeyword().isBlank()) {
            String kw = "%" + reqVO.getKeyword().trim().toLowerCase(Locale.ROOT) + "%";
            wrapper.and(w -> w.apply("LOWER(name) LIKE {0}", kw)
                    .or().apply("LOWER(model) LIKE {0}", kw)
                    .or().apply("LOWER(barcode) LIKE {0}", kw)
                    .or().apply("LOWER(COALESCE(pinyin, '')) LIKE {0}", kw)
                    .or().apply("LOWER(COALESCE(pinyin_abbr, '')) LIKE {0}", kw));
        }
        // orderByDesc 是父类方法、返回父类型，不能挂在上面的链式赋值里
        wrapper.orderByDesc(ProductDO::getId);
        withVisibleScope(wrapper, tenantId, reqVO.getScope());
        return selectPage(reqVO, wrapper);
    }

    /**
     * 按条码查单个产品
     *
     * 注意：这里刻意不用 selectOne(wrapper)。
     * MyBatis-Plus 3.5.17 的 selectOne(wrapper) 内部走 DefaultSqlSession.selectCursor，
     * 在 PostgreSQL 上会触发游标，导致 Druid/Hikari 拿到已关闭的 statement，
     * 报 "这个 statement 已经被关闭"。改用 selectList + LIMIT 1 从根上避开。
     */
    default ProductDO selectByBarcode(String barcode) {
        List<ProductDO> list = selectList(new LambdaQueryWrapperX<ProductDO>()
                .eq(ProductDO::getBarcode, barcode)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 选品用的产品列表（只取有效产品）
     *
     * keyword / limit 是必须的：原系统搬进来 1.2 万条 SKU 之后，选品页一次性拉全量，
     * 首屏就是 1.2 万 × 20 字段的 JSON，浏览器直接卡死。
     * 现在按关键字搜（名称 / 型号 / 条码）+ 硬上限，前端输入才发请求。
     *
     * 排序：常用产品优先（is_common），再按 id 升序 —— 客户最常点的那批排在最前面，
     * 光靠 id 排序的话，新导入的产品永远压在后面。
     */
    default List<ProductDO> selectListByStatus(Integer status, Long tenantId, String keyword, int limit) {
        LambdaQueryWrapperX<ProductDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eqIfPresent(ProductDO::getStatus, status);
        if (keyword != null && !keyword.isBlank()) {
            // PostgreSQL 的 LIKE 区分大小写：型号 QBKG12LM 用小写 qbkg 搜不到。
            // 这里统一转小写比较（参数走 {0} 占位符绑定，不是拼进 SQL）。
            String kw = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
            wrapper.and(w -> w.apply("LOWER(name) LIKE {0}", kw)
                    .or().apply("LOWER(model) LIKE {0}", kw)
                    .or().apply("LOWER(barcode) LIKE {0}", kw)
                    .or().apply("LOWER(COALESCE(pinyin, '')) LIKE {0}", kw)
                    .or().apply("LOWER(COALESCE(pinyin_abbr, '')) LIKE {0}", kw));
        }
        wrapper.orderByDesc(ProductDO::getIsCommon).orderByAsc(ProductDO::getId);
        wrapper.last("LIMIT " + limit);
        withVisibleScope(wrapper, tenantId, null);
        return selectList(wrapper);
    }

    /**
     * 按 id 批量查「本租户 + 公开库」的产品
     *
     * 只能在 TenantUtils.executeIgnore() 里调用：拦截器关掉之后不会再自动补 tenant_id，
     * 可见性完全靠 withVisibleScope() 手写的那两个条件。
     *
     * 为什么不能用 selectByIds()：那是走拦截器的，普通租户选公开产品（scope = 2、
     * 属于平台租户）时会被过滤成 0 行，报价直接报「产品不存在」。
     */
    default List<ProductDO> selectVisibleByIds(Collection<Long> ids, Long tenantId) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        LambdaQueryWrapperX<ProductDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.in(ProductDO::getId, ids);
        withVisibleScope(wrapper, tenantId, null);
        return selectList(wrapper);
    }
}
