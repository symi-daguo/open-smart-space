/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductBulkPriceReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductBulkPriceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImportExecuteRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImportPrecheckRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductPriceLogRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductBundleItemRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductSeriesRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductSeriesSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductSpecRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.BrandDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.CategoryDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PointIconDO;
import cn.iocoder.yudao.module.saas.service.product.PointIconService;
import cn.iocoder.yudao.module.saas.service.product.ProductCatalogService;
import cn.iocoder.yudao.module.saas.service.product.ProductExportService;
import cn.iocoder.yudao.module.saas.service.product.ProductImportService;
import cn.iocoder.yudao.module.saas.service.product.ProductService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 产品库")
@RestController
@RequestMapping("/saas/product")
@Validated
public class ProductController {

    @Resource
    private ProductService productService;

    @Resource
    private ProductImportService productImportService;

    @Resource
    private ProductCatalogService productCatalogService;

    @Resource
    private ProductExportService productExportService;

    @Resource
    private PointIconService pointIconService;

    @Resource
    private PermissionApi permissionApi;

    /** 查看成本价（成本价 / 等级基准价 / 毛利）的独立权限点 */
    public static final String PERM_PRODUCT_COST = "saas:product:cost";

    /** 选品接口单次返回上限：再大就不是「精简列表」了 */
    private static final int MAX_SIMPLE_LIST_LIMIT = 1000;

    @PostMapping("/create")
    @Operation(summary = "创建产品")
    @PreAuthorize("@ss.hasPermission('saas:product:create')")
    public CommonResult<Long> createProduct(@Valid @RequestBody ProductSaveReqVO createReqVO) {
        return success(productService.createProduct(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改产品")
    @PreAuthorize("@ss.hasPermission('saas:product:update')")
    public CommonResult<Boolean> updateProduct(@Valid @RequestBody ProductSaveReqVO updateReqVO) {
        productService.updateProduct(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除产品")
    @PreAuthorize("@ss.hasPermission('saas:product:delete')")
    public CommonResult<Boolean> deleteProduct(@RequestParam("id") Long id) {
        productService.deleteProduct(id);
        return success(true);
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量删除产品")
    @PreAuthorize("@ss.hasPermission('saas:product:delete')")
    public CommonResult<Boolean> deleteProductList(@RequestParam("ids") List<Long> ids) {
        productService.deleteProductList(ids);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得产品", description = "成本价 / 等级基准价仅在拥有 saas:product:cost 权限时下发")
    @PreAuthorize("@ss.hasPermission('saas:product:query')")
    public CommonResult<ProductRespVO> getProduct(@RequestParam("id") Long id) {
        ProductDO product = productService.getProduct(id);
        if (product == null) {
            return success(null);
        }
        List<ProductRespVO> list = enrich(List.of(product));
        if (!canViewCost()) {
            stripCost(list);
        }
        return success(list.get(0));
    }

    @GetMapping("/page")
    @Operation(summary = "获得产品分页", description = "成本价 / 等级基准价仅在拥有 saas:product:cost 权限时下发")
    @PreAuthorize("@ss.hasPermission('saas:product:query')")
    public CommonResult<PageResult<ProductRespVO>> getProductPage(@Valid ProductPageReqVO pageReqVO) {
        PageResult<ProductDO> pageResult = productService.getProductPage(pageReqVO);
        PageResult<ProductRespVO> voPage = BeanUtils.toBean(pageResult, ProductRespVO.class);
        // 一次批量查类别与品牌名，避免 N+1
        List<ProductRespVO> enriched = enrich(pageResult.getList(), false);
        if (!canViewCost()) {
            stripCost(enriched);
        }
        voPage.setList(enriched);
        return success(voPage);
    }

    @GetMapping("/list-all-simple")
    @Operation(summary = "获得产品精简列表",
            description = "供方案选品使用，只返回有效产品；不含成本价。"
                    + "keyword 匹配名称/型号/条码，limit 默认 200、最大 1000")
    @PreAuthorize("@ss.hasPermission('saas:product:query')")
    public CommonResult<List<ProductRespVO>> getProductSimpleList(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "limit", required = false, defaultValue = "200") Integer limit) {
        // 上限必须卡死：原系统 1.2 万条 SKU 全量返回，首屏 JSON 就能把浏览器打挂
        int safeLimit = limit == null || limit < 1 ? 200 : Math.min(limit, MAX_SIMPLE_LIST_LIMIT);
        List<ProductRespVO> list = enrich(productService.getProductList(keyword, safeLimit), false);
        // 选品只用来算报价，成本价一个字节都不该出现在这个响应里
        stripCost(list);
        return success(list);
    }

    @GetMapping("/brand-list")
    @Operation(summary = "获得品牌列表", description = "供产品表单下拉使用")
    // 下拉数据也要鉴权：不校验的话任何登录账号都能读到全部品牌/类别，
    // 虽然只是元数据，但「能进产品页」和「能读产品元数据」应该一致。
    @PreAuthorize("@ss.hasPermission('saas:product:query')")
    public CommonResult<List<BrandDO>> getBrandList() {
        return success(productService.getBrandList());
    }

    @GetMapping("/category-list")
    @Operation(summary = "获得类别列表", description = "供产品表单下拉使用，扁平结构前端自组装树")
    @PreAuthorize("@ss.hasPermission('saas:product:query')")
    public CommonResult<List<CategoryDO>> getCategoryList() {
        return success(productService.getCategoryList());
    }

    // ==================== 系列 / 规格 / 套餐 / 批量改价 ====================

    @GetMapping("/series/list")
    @Operation(summary = "获得产品系列列表")
    @PreAuthorize("@ss.hasPermission('saas:product:query')")
    public CommonResult<List<ProductSeriesRespVO>> getSeriesList() {
        return success(productCatalogService.getSeriesList());
    }

    @PostMapping("/series/create")
    @Operation(summary = "新增产品系列")
    @PreAuthorize("@ss.hasPermission('saas:product:create')")
    public CommonResult<Long> createSeries(@Valid @RequestBody ProductSeriesSaveReqVO reqVO) {
        return success(productCatalogService.createSeries(reqVO));
    }

    @PutMapping("/series/update")
    @Operation(summary = "修改产品系列")
    @PreAuthorize("@ss.hasPermission('saas:product:update')")
    public CommonResult<Boolean> updateSeries(@Valid @RequestBody ProductSeriesSaveReqVO reqVO) {
        productCatalogService.updateSeries(reqVO);
        return success(true);
    }

    @DeleteMapping("/series/delete")
    @Operation(summary = "删除产品系列")
    @PreAuthorize("@ss.hasPermission('saas:product:delete')")
    public CommonResult<Boolean> deleteSeries(@RequestParam("id") Long id) {
        productCatalogService.deleteSeries(id);
        return success(true);
    }

    @GetMapping("/spec/list")
    @Operation(summary = "获得产品规格行")
    @PreAuthorize("@ss.hasPermission('saas:product:query')")
    public CommonResult<List<ProductSpecRespVO>> getSpecList(@RequestParam("productId") Long productId) {
        return success(productCatalogService.getProductSpecs(productId));
    }

    @GetMapping("/bundle/list")
    @Operation(summary = "获得套餐子项")
    @PreAuthorize("@ss.hasPermission('saas:product:query')")
    public CommonResult<List<ProductBundleItemRespVO>> getBundleList(@RequestParam("productId") Long productId) {
        return success(productCatalogService.getBundleItems(productId));
    }

    @PostMapping("/bulk-price/preview")
    @Operation(summary = "批量改价预览", description = "只计算不落库，返回每个产品的前后值与不可改原因")
    @PreAuthorize("@ss.hasPermission('saas:product:update')")
    public CommonResult<ProductBulkPriceRespVO> previewBulkPrice(@RequestBody ProductBulkPriceReqVO reqVO) {
        return success(productCatalogService.bulkPrice(reqVO, false, canViewCost()));
    }

    @PostMapping("/bulk-price/apply")
    @Operation(summary = "批量改价提交", description = "仅对校验通过的产品生效，并记录改价审计")
    @PreAuthorize("@ss.hasPermission('saas:product:update')")
    public CommonResult<ProductBulkPriceRespVO> applyBulkPrice(@RequestBody ProductBulkPriceReqVO reqVO) {
        return success(productCatalogService.bulkPrice(reqVO, true, canViewCost()));
    }

    @GetMapping("/price-log/list")
    @Operation(summary = "获得产品改价审计")
    @PreAuthorize("@ss.hasPermission('saas:product:query')")
    public CommonResult<List<ProductPriceLogRespVO>> getPriceLogList(
            @RequestParam(value = "productId", required = false) Long productId,
            @RequestParam(value = "limit", required = false, defaultValue = "50") Integer limit) {
        List<ProductPriceLogRespVO> logs = productCatalogService.getPriceLogs(productId, limit == null ? 50 : limit);
        if (!canViewCost()) {
            logs.removeIf(l -> "costPrice".equals(l.getPriceField()) || "levelBasePrice".equals(l.getPriceField()));
        }
        return success(logs);
    }

    // ==================== 批量导入 ====================

    @GetMapping("/import/template")
    @Operation(summary = "下载产品导入模板", description = "CSV（UTF-8 带 BOM），表头与别名识别规则一致")
    @PreAuthorize("@ss.hasPermission('saas:product:query')")
    public void importTemplate(HttpServletResponse response) throws IOException {
        productImportService.writeTemplate(response);
    }

    @PostMapping("/import/precheck")
    @Operation(summary = "产品导入预检",
            description = "只解析校验不写库，返回列识别结果与前 100 条错误。"
                    + "mergeDuplicateRows=true 时同条码/型号/名称的多行会合并成一条（图片取并集），"
                    + "响应里的 mergedRows 是因此减少的行数")
    @PreAuthorize("@ss.hasPermission('saas:product:import')")
    public CommonResult<ProductImportPrecheckRespVO> precheck(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "mergeDuplicateRows", required = false, defaultValue = "false")
            Boolean mergeDuplicateRows) {
        return success(productImportService.precheck(file, Boolean.TRUE.equals(mergeDuplicateRows)));
    }

    @PostMapping("/import/execute")
    @Operation(summary = "产品导入执行",
            description = "内部按 500 行一批独立事务落库，部分成功也会保存；命中条码/型号/名称则更新。"
                    + "单次最多 10000 行，更多请分批调用（幂等，重复导不会产生重复产品）。"
                    + "mergeDuplicateRows=true 时同一条码多行合并成一条，适合「一个产品多张图各占一行」的导出文件")
    @PreAuthorize("@ss.hasPermission('saas:product:import')")
    public CommonResult<ProductImportExecuteRespVO> execute(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "updateExisting", required = false, defaultValue = "true") Boolean updateExisting,
            @RequestParam(value = "autoCreateCategory", required = false, defaultValue = "true") Boolean autoCreateCategory,
            @RequestParam(value = "scope", required = false, defaultValue = "1") Integer scope,
            @RequestParam(value = "mergeDuplicateRows", required = false, defaultValue = "false")
            Boolean mergeDuplicateRows) {
        return success(productImportService.execute(file,
                !Boolean.FALSE.equals(updateExisting), !Boolean.FALSE.equals(autoCreateCategory), scope,
                Boolean.TRUE.equals(mergeDuplicateRows)));
    }

    // ==================== 导出 ====================

    @GetMapping("/export")
    @Operation(summary = "导出产品库",
            description = "CSV（UTF-8 带 BOM），列顺序与导入模板一致，可直接再导入回来。"
                    + "成本价列仅在拥有 saas:product:cost 权限时填值，否则留空")
    @PreAuthorize("@ss.hasPermission('saas:product:query')")
    public void export(ProductPageReqVO reqVO, HttpServletResponse response) throws IOException {
        productExportService.export(reqVO, canViewCost(), response);
    }

    // ==================== 私有方法 ====================

    /**
     * 填充类别名与品牌名
     *
     * 用两次 IN 查询代替逐条查询，避免列表页 N+1。
     */
    private List<ProductRespVO> enrich(List<ProductDO> products) {
        return enrich(products, true);
    }

    /**
     * 填充类别名、品牌名、系列、规格数、套餐明细与合计价
     *
     * @param includeChildren true 时把 specs / bundleItems 明细也塞进响应（详情用）；
     *                        列表只保留数量与套餐合计价，降低响应体积
     */
    private List<ProductRespVO> enrich(List<ProductDO> products, boolean includeChildren) {
        List<ProductRespVO> list = BeanUtils.toBean(products, ProductRespVO.class);
        if (list.isEmpty()) {
            return list;
        }
        Map<Long, String> catMap = productService.getCategoryList().stream()
                .collect(Collectors.toMap(CategoryDO::getId, CategoryDO::getName, (a, b) -> a));
        Map<Long, String> brandMap = productService.getBrandList().stream()
                .collect(Collectors.toMap(BrandDO::getId, BrandDO::getName, (a, b) -> a));
        Map<Long, String> seriesMap = productCatalogService.getSeriesList().stream()
                .collect(Collectors.toMap(ProductSeriesRespVO::getId, ProductSeriesRespVO::getName, (a, b) -> a));
        // 点位图标：一次批量查，避免列表页 N+1（图标库是租户自建的小表，代价可忽略）
        Map<Long, PointIconDO> iconMap = pointIconService.getPointIconMap(
                list.stream().map(ProductRespVO::getPointIconId).filter(Objects::nonNull)
                        .collect(Collectors.toSet()));
        List<Long> productIds = list.stream().map(ProductRespVO::getId).filter(Objects::nonNull).toList();
        Map<Long, List<ProductSpecRespVO>> specMap = productCatalogService.getSpecsMap(productIds);
        Map<Long, List<ProductBundleItemRespVO>> bundleMap = productCatalogService.getBundleItemsMap(productIds);
        // 公开产品对「非平台租户」是只读：前端据此禁用编辑/删除按钮，
        // 后端 update/delete 那边还有一道 validateWritable 兜底。
        Long tenantId = cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getTenantId();
        boolean platformTenant = Long.valueOf(1L).equals(tenantId);
        list.forEach(vo -> {
            vo.setCategoryName(catMap.get(vo.getCategoryId()));
            vo.setBrandName(brandMap.get(vo.getBrandId()));
            vo.setSeriesName(vo.getSeriesId() == null ? null : seriesMap.get(vo.getSeriesId()));
            PointIconDO icon = vo.getPointIconId() == null ? null : iconMap.get(vo.getPointIconId());
            if (icon != null) {
                vo.setPointIconKey(icon.getIconKey());
                vo.setPointIconUrl(icon.getImageUrl());
                vo.setPointIconType(icon.getPointType());
            }
            List<ProductSpecRespVO> specs = specMap.getOrDefault(vo.getId(), List.of());
            vo.setSpecCount(specs.size());
            List<ProductBundleItemRespVO> bundleItems = bundleMap.getOrDefault(vo.getId(), List.of());
            vo.setBundleItemCount(bundleItems.size());
            vo.setBundlePrice(bundleItems.stream()
                    .map(ProductBundleItemRespVO::getSubtotal)
                    .filter(Objects::nonNull)
                    .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add));
            if (includeChildren) {
                vo.setSpecs(specs);
                vo.setBundleItems(bundleItems);
            }
            boolean isPublic = Integer.valueOf(2).equals(vo.getScope());
            vo.setScopeName(isPublic ? "公开" : "私有");
            vo.setReadonly(isPublic && !platformTenant);
        });
        return list;
    }

    /**
     * 去掉成本价与等级基准价
     *
     * 前端那个「显示成本价」开关只是把字改成 ****，接口 JSON 里照样带着数，
     * 打开 F12 就能看；把接口开给 Agent 之后，等于把成本开放给机器人 Key。
     * 所以真正的边界在服务端：没权限就不下发这个字段（VO 上是 @JsonInclude(NON_NULL)，
     * 置 null 等于字段整个消失）。
     */
    private void stripCost(List<ProductRespVO> list) {
        list.forEach(vo -> {
            vo.setCostPrice(null);
            vo.setLevelBasePrice(null);
        });
    }

    /** 当前登录用户有没有「查看成本」的权限（超管一律有） */
    private boolean canViewCost() {
        return permissionApi.hasAnyPermissions(SecurityFrameworkUtils.getLoginUserId(), PERM_PRODUCT_COST);
    }
}
