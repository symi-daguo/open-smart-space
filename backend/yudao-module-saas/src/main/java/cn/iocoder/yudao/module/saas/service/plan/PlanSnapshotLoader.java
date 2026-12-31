/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanRoomDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.BrandDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.CategoryDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanRoomMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.SaasBrandMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.CategoryMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 方案快照加载器：一次把「方案 + 房间 + 明细 + 产品 + 类别 + 品牌 + 客户」取齐
 *
 * <p>一键下单和现场导出都要这份数据，且都要求「产品名/型号/品牌/类别」齐全 ——
 * 两处各写一遍的结果一定是某天一边补了字段、另一边还是旧口径
 * （现场师傅拿到的点位表少了品牌列，就是这类分叉的典型后果）。
 *
 * <h3>两个必须守住的点</h3>
 * <ol>
 *   <li>产品必须走 {@code selectVisibleByIds} 且关掉租户拦截器：
 *       公开产品（scope=2）属于平台租户，不关的话租户只能看到「产品 #123」，
 *       导出的表里全是编号，现场没法用。</li>
 *   <li>类别/品牌同理：公开产品的 category_id / brand_id 指向平台的类别行，
 *       带拦截器查就是空集合，导出的「点位类型」「品牌」两列会整列空白。</li>
 * </ol>
 *
 * <p>本类只读，不写库，不做权限判断 —— 权限（assertSameDept）由调用方在拿到 plan 后立刻做。
 */
@Component
public class PlanSnapshotLoader {

    @Resource
    private PlanMapper planSnapshotPlanMapper;
    @Resource
    private PlanRoomMapper planSnapshotRoomMapper;
    @Resource
    private PlanItemMapper planSnapshotItemMapper;
    @Resource
    private ProductMapper planSnapshotProductMapper;
    @Resource
    private CategoryMapper planSnapshotCategoryMapper;
    @Resource
    private SaasBrandMapper planSnapshotBrandMapper;
    @Resource
    private CustomerMapper planSnapshotCustomerMapper;

    /** 加载完整快照；方案不存在时返回 {@code null} */
    public Snapshot load(Long planId) {
        if (planId == null) {
            return null;
        }
        PlanDO plan = planSnapshotPlanMapper.selectById(planId);
        if (plan == null) {
            return null;
        }
        Snapshot snapshot = new Snapshot();
        snapshot.plan = plan;
        snapshot.customer = plan.getCustomerId() == null
                ? null : planSnapshotCustomerMapper.selectById(plan.getCustomerId());
        snapshot.rooms = planSnapshotRoomMapper.selectListByPlanId(planId);
        snapshot.items = planSnapshotItemMapper.selectListByPlanId(planId);

        Collection<Long> productIds = snapshot.items.stream()
                .map(PlanItemDO::getProductId).filter(Objects::nonNull).collect(Collectors.toSet());
        snapshot.products = loadVisibleProducts(productIds);
        snapshot.categoryNames = loadCategoryNames();
        snapshot.brandNames = loadBrandNames();
        return snapshot;
    }

    /**
     * 按 id 批量查产品，且包含公开库产品
     *
     * 与 PlanService.loadVisibleProductMap 同一口径（租户自己的 OR 公开库），
     * 关掉拦截器就必须自己写可见性条件，这一点不能省。
     */
    private Map<Long, ProductDO> loadVisibleProducts(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        Long tenantId = TenantContextHolder.getTenantId();
        List<ProductDO> list = TenantUtils.executeIgnore(
                () -> planSnapshotProductMapper.selectVisibleByIds(productIds, tenantId));
        return list.stream().collect(Collectors.toMap(ProductDO::getId, Function.identity(), (a, b) -> a));
    }

    private Map<Long, String> loadCategoryNames() {
        return TenantUtils.executeIgnore(() -> {
            List<CategoryDO> list = planSnapshotCategoryMapper.selectList();
            Map<Long, String> map = new HashMap<>(list.size() * 2);
            for (CategoryDO category : list) {
                if (category.getId() != null && category.getName() != null) {
                    map.putIfAbsent(category.getId(), category.getName());
                }
            }
            return map;
        });
    }

    private Map<Long, String> loadBrandNames() {
        return TenantUtils.executeIgnore(() -> {
            List<BrandDO> list = planSnapshotBrandMapper.selectList();
            Map<Long, String> map = new HashMap<>(list.size() * 2);
            for (BrandDO brand : list) {
                if (brand.getId() != null && brand.getName() != null) {
                    map.putIfAbsent(brand.getId(), brand.getName());
                }
            }
            return map;
        });
    }

    /** 方案快照：字段直接暴露，避免 getter 套 getter 把调用方写成一行 200 字 */
    public static class Snapshot {

        public PlanDO plan;
        public CustomerDO customer;
        public List<PlanRoomDO> rooms = new ArrayList<>();
        public List<PlanItemDO> items = new ArrayList<>();
        public Map<Long, ProductDO> products = Map.of();
        public Map<Long, String> categoryNames = Map.of();
        public Map<Long, String> brandNames = Map.of();

        /** 房间 id → 房间名；roomId 为空（未分配房间）返回「未分配区域」 */
        public String roomName(Long roomId) {
            if (roomId == null) {
                return "未分配区域";
            }
            for (PlanRoomDO room : rooms) {
                if (roomId.equals(room.getId())) {
                    return room.getName();
                }
            }
            return "未分配区域";
        }

        public ProductDO product(Long productId) {
            return productId == null ? null : products.get(productId);
        }

        public String productName(Long productId) {
            ProductDO product = product(productId);
            return product == null ? ("产品 #" + productId) : product.getName();
        }

        public String productModel(Long productId) {
            ProductDO product = product(productId);
            return product == null ? null : product.getModel();
        }

        public String productUnit(Long productId) {
            ProductDO product = product(productId);
            return product == null ? null : product.getUnit();
        }

        /** 点位类型：prd_product 没有「点位类型」列，这里用产品类别名代替（见报告说明） */
        public String pointType(Long productId) {
            ProductDO product = product(productId);
            if (product == null || product.getCategoryId() == null) {
                return null;
            }
            return categoryNames.get(product.getCategoryId());
        }

        public String brandName(Long productId) {
            ProductDO product = product(productId);
            if (product == null || product.getBrandId() == null) {
                return null;
            }
            return brandNames.get(product.getBrandId());
        }

        public String customerName() {
            return customer == null ? null : customer.getName();
        }
    }
}
