/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductModelIngestReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductModelIngestRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductModelRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.PrdProduct3dModelDO;
import cn.iocoder.yudao.module.saas.service.product.ProductModelService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.module.saas.enums.ProductModelErrorCode.PRODUCT_MODEL_FILE_READ_FAILED;

/**
 * 产品 3D 模型
 *
 * <p>给管理员与建模师手工排查用的两个口子：传一个 GLB 看它到底哪里不过；
 * 列一个产品的全部模型版本看当前生效的是哪一版。
 *
 * <p>权限串直接沿用产品库的 {@code saas:product:update / query}：
 * 模型是产品主数据的一部分，另造一套权限只会在角色授权时漏勾，出现「列表能看、上传 403」。
 */
@Tag(name = "管理后台 - 产品 3D 模型")
@RestController
@RequestMapping("/saas/product/model")
@Validated
public class ProductModelController {

    @Resource
    private ProductModelService productModelService;

    @PostMapping("/upload")
    @Operation(summary = "上传并入库 3D 模型（GLB）",
            description = "multipart 表单：file=GLB 文件，productId / lod / expectW / expectH / expectD（毫米）/ materialStyle。"
                    + "服务端会校验容器、面数、体积、包围盒（与声明尺寸偏差 >5% 拒绝）后落盘入库；"
                    + "同产品同 LOD 同内容重复上传直接返回已有记录")
    @PreAuthorize("@ss.hasPermission('saas:product:update')")
    public CommonResult<ProductModelIngestRespVO> upload(
            @RequestParam("file") MultipartFile file,
            @Valid ProductModelIngestReqVO reqVO) {
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw exception(PRODUCT_MODEL_FILE_READ_FAILED, e.getMessage());
        }
        return success(productModelService.ingest(reqVO, bytes));
    }

    @GetMapping("/list")
    @Operation(summary = "获得产品的 3D 模型列表",
            description = "返回该产品全部 LOD 记录，含被新版本顶掉的历史版本（status=0），status=1 为当前启用")
    @Parameter(name = "productId", description = "产品编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('saas:product:query')")
    public CommonResult<List<ProductModelRespVO>> list(@RequestParam("productId") Long productId) {
        List<PrdProduct3dModelDO> rows = productModelService.listByProduct(productId);
        List<ProductModelRespVO> list = new ArrayList<>(rows.size());
        for (PrdProduct3dModelDO row : rows) {
            list.add(toRespVO(row));
        }
        return success(list);
    }

    /**
     * DO → VO
     *
     * bbox 在库里是 JSON 字符串，直接下发字符串的话前端每次都要 JSON.parse；
     * 这里解析成对象（解析失败就置 null，不让一条脏数据把整个列表打成 500）。
     */
    private ProductModelRespVO toRespVO(PrdProduct3dModelDO row) {
        ProductModelRespVO vo = new ProductModelRespVO();
        vo.setId(row.getId());
        vo.setProductId(row.getProductId());
        vo.setCategoryId(row.getCategoryId());
        vo.setLod(row.getLod());
        vo.setFileUrl(row.getFileUrl());
        vo.setFileHash(row.getFileHash());
        vo.setFileSize(row.getFileSize());
        vo.setTriangles(row.getTriangles());
        vo.setMaterialStyle(row.getMaterialStyle());
        vo.setStatus(row.getStatus());
        vo.setCreateTime(row.getCreateTime());
        if (row.getBbox() != null && !row.getBbox().isBlank()) {
            try {
                vo.setBbox(JsonUtils.parseTree(row.getBbox()));
            } catch (Exception ignored) {
                // 历史脏数据：bbox 置 null，其余字段照常返回
            }
        }
        return vo;
    }

}
