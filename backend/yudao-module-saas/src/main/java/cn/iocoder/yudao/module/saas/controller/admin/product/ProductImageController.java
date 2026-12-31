/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImageBatchCreateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImageGroupRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImageGroupSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImageRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImageSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImageSetMainReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImageSortReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImageUpdateReqVO;
import cn.iocoder.yudao.module.saas.service.product.ProductImageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 产品图片管理（图片分组 + 产品多图）
 *
 * 路径前缀 /saas/product/image 是刻意插在 /saas/product 下面的：
 * 权限串跟着走 saas:product:image:*，和现有 9 个产品接口同属一个模块，
 * 角色授权时勾「产品库」就能一起勾到，不会出现「按钮勾了但接口调不通」。
 */
@Tag(name = "管理后台 - 产品图片")
@RestController
@RequestMapping("/saas/product/image")
@Validated
public class ProductImageController {

    @Resource
    private ProductImageService productImageService;

    // ==================== 图片分组 ====================

    @GetMapping("/group/list")
    @Operation(summary = "获得图片分组树", description = "一次返回整棵树，含每个分组的图片数（imageCount 本组 / totalImageCount 含子组）")
    @PreAuthorize("@ss.hasPermission('saas:product:image:group:query')")
    public CommonResult<List<ProductImageGroupRespVO>> getGroupList() {
        return success(productImageService.getGroupTree());
    }

    @PostMapping("/group/create")
    @Operation(summary = "创建图片分组")
    @PreAuthorize("@ss.hasPermission('saas:product:image:group:create')")
    public CommonResult<Long> createGroup(@Valid @RequestBody ProductImageGroupSaveReqVO createReqVO) {
        return success(productImageService.createGroup(createReqVO));
    }

    @PutMapping("/group/update")
    @Operation(summary = "修改图片分组", description = "不允许把父分组改成自己或自己的子分组（防环）")
    @PreAuthorize("@ss.hasPermission('saas:product:image:group:update')")
    public CommonResult<Boolean> updateGroup(@Valid @RequestBody ProductImageGroupSaveReqVO updateReqVO) {
        productImageService.updateGroup(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/group/delete")
    @Operation(summary = "删除图片分组", description = "有子分组或有图片时拒绝，错误信息里会说明还剩几个")
    @Parameter(name = "id", description = "分组编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('saas:product:image:group:delete')")
    public CommonResult<Boolean> deleteGroup(@RequestParam("id") Long id) {
        productImageService.deleteGroup(id);
        return success(true);
    }

    // ==================== 产品图片 ====================

    @GetMapping("/list")
    @Operation(summary = "获得图片列表",
            description = "传 productId 拿某个产品的图（产品编辑弹窗用）；传 groupId 拿某个分组的图（分组页用，顺带填产品名）。按 sort 排序")
    @Parameter(name = "productId", description = "产品编号", example = "1024")
    @Parameter(name = "groupId", description = "图片分组编号", example = "2048")
    @PreAuthorize("@ss.hasPermission('saas:product:image:query')")
    public CommonResult<List<ProductImageRespVO>> getImageList(
            @RequestParam(value = "productId", required = false) Long productId,
            @RequestParam(value = "groupId", required = false) Long groupId) {
        return success(productImageService.getImageList(productId, groupId));
    }

    @PostMapping("/create")
    @Operation(summary = "新增产品图片",
            description = "产品还没有任何图时，这张会自动成为主图并同步 prd_product.image_url")
    @PreAuthorize("@ss.hasPermission('saas:product:image:create')")
    public CommonResult<Long> createImage(@Valid @RequestBody ProductImageSaveReqVO createReqVO) {
        return success(productImageService.createImage(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改产品图片", description = "只改类型 / 分组 / 排序，换图请删掉重传")
    @PreAuthorize("@ss.hasPermission('saas:product:image:update')")
    public CommonResult<Boolean> updateImage(@Valid @RequestBody ProductImageUpdateReqVO updateReqVO) {
        productImageService.updateImage(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除产品图片", description = "删的是主图时会自动把排序最前的一张顶上来")
    @Parameter(name = "id", description = "图片编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('saas:product:image:delete')")
    public CommonResult<Boolean> deleteImage(@RequestParam("id") Long id) {
        productImageService.deleteImage(id);
        return success(true);
    }

    @PostMapping("/set-main")
    @Operation(summary = "设为主图", description = "旧主图降级为「其他」，同时把 prd_product.image_url 改成这张图的地址")
    @PreAuthorize("@ss.hasPermission('saas:product:image:set-main')")
    public CommonResult<Boolean> setMain(@Valid @RequestBody ProductImageSetMainReqVO reqVO) {
        productImageService.setMain(reqVO);
        return success(true);
    }

    @PostMapping("/batch-create")
    @Operation(summary = "批量挂图", description = "第一张作为主图，其余落「其他」；导入和多选上传都用它")
    @PreAuthorize("@ss.hasPermission('saas:product:image:batch-create')")
    public CommonResult<List<Long>> batchCreate(@Valid @RequestBody ProductImageBatchCreateReqVO reqVO) {
        return success(productImageService.batchCreate(reqVO));
    }

    @PutMapping("/sort")
    @Operation(summary = "批量排序", description = "拖拽结束后一次性提交 [{id, sort}]")
    @PreAuthorize("@ss.hasPermission('saas:product:image:sort')")
    public CommonResult<Boolean> updateSort(@RequestBody List<ProductImageSortReqVO> list) {
        productImageService.updateSort(list);
        return success(true);
    }
}
