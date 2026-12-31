/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.PointIconPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.PointIconRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.PointIconSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PointIconDO;
import cn.iocoder.yudao.module.saas.service.product.PointIconService;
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
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 点位图图标库
 *
 * 路径前缀 /saas/product/point-icon 刻意插在 /saas/product 下面：
 * 图标是产品主数据的一部分，权限串跟着走 saas:product:point-icon:*，
 * 角色授权时勾「产品库」能一起勾到，不会出现「菜单给了但接口调不通」。
 *
 * list-all 不带 @PreAuthorize：设计器面板和产品表单都要用它，
 * 而这两个地方的使用者本来就已经有方案 / 产品的查询权限；
 * 再挂一道权限只会让「能画图但选不了图标」这种怪事出现。
 */
@Tag(name = "管理后台 - 点位图图标库")
@RestController
@RequestMapping("/saas/product/point-icon")
@Validated
public class PointIconController {

    /** 点位类型 → 中文，和前端 constants.ts 的 POINT_TYPES 一一对应 */
    private static final Map<Integer, String> POINT_TYPE_NAMES = Map.of(
            1, "灯", 2, "开关", 3, "插座", 4, "传感器",
            5, "窗帘", 6, "空调", 7, "面板", 8, "其他");

    @Resource
    private PointIconService pointIconService;

    @GetMapping("/page")
    @Operation(summary = "获得点位图标分页")
    @PreAuthorize("@ss.hasPermission('saas:product:point-icon:query')")
    public CommonResult<PageResult<PointIconRespVO>> getPointIconPage(@Valid PointIconPageReqVO pageReqVO) {
        PageResult<PointIconDO> pageResult = pointIconService.getPointIconPage(pageReqVO);
        PageResult<PointIconRespVO> voPage = new PageResult<>(
                convertList(pageResult.getList()), pageResult.getTotal());
        return success(voPage);
    }

    @GetMapping("/list-all")
    @Operation(summary = "获得点位图标全部列表",
            description = "只返回启用的图标，供产品表单下拉与方案设计器图标面板使用；pointType 不传表示全部类型")
    @Parameter(name = "pointType", description = "点位类型 1~8", example = "1")
    public CommonResult<List<PointIconRespVO>> getPointIconListAll(
            @RequestParam(value = "pointType", required = false) Integer pointType) {
        return success(convertList(pointIconService.getPointIconListAll(pointType)));
    }

    @PostMapping("/create")
    @Operation(summary = "创建点位图标")
    @PreAuthorize("@ss.hasPermission('saas:product:point-icon:create')")
    public CommonResult<Long> createPointIcon(@Valid @RequestBody PointIconSaveReqVO createReqVO) {
        return success(pointIconService.createPointIcon(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改点位图标")
    @PreAuthorize("@ss.hasPermission('saas:product:point-icon:update')")
    public CommonResult<Boolean> updatePointIcon(@Valid @RequestBody PointIconSaveReqVO updateReqVO) {
        pointIconService.updatePointIcon(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除点位图标", description = "逻辑删除；已引用它的产品会回到「未选图标」，不报错")
    @Parameter(name = "id", description = "图标编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('saas:product:point-icon:delete')")
    public CommonResult<Boolean> deletePointIcon(@RequestParam("id") Long id) {
        pointIconService.deletePointIcon(id);
        return success(true);
    }

    @PostMapping("/upload-image")
    @Operation(summary = "上传点位图标图片",
            description = "PNG / JPG / SVG / WEBP，≤ 512KB；返回文件地址，前端把它填进 imageUrl 再保存")
    @Parameter(name = "file", description = "图片文件", required = true)
    @PreAuthorize("@ss.hasPermission('saas:product:point-icon:create')")
    public CommonResult<String> uploadImage(@RequestParam("file") MultipartFile file) {
        return success(pointIconService.uploadImage(file));
    }

    // ==================== 私有方法 ====================

    private List<PointIconRespVO> convertList(List<PointIconDO> list) {
        List<PointIconRespVO> result = new ArrayList<>(list == null ? 0 : list.size());
        if (list == null) {
            return result;
        }
        for (PointIconDO icon : list) {
            PointIconRespVO vo = new PointIconRespVO();
            vo.setId(icon.getId());
            vo.setName(icon.getName());
            vo.setIconKey(icon.getIconKey());
            vo.setImageUrl(icon.getImageUrl());
            vo.setSvgContent(icon.getSvgContent());
            vo.setPointType(icon.getPointType());
            vo.setPointTypeName(POINT_TYPE_NAMES.getOrDefault(icon.getPointType(), "其他"));
            vo.setSort(icon.getSort());
            vo.setEnabled(icon.getEnabled());
            vo.setCreateTime(icon.getCreateTime());
            result.add(vo);
        }
        return result;
    }
}
