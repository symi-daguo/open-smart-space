/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.contract;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleSealRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleSealSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleSealDO;
import cn.iocoder.yudao.module.saas.service.contract.EleSealService;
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
 * 管理后台 - 电子印章
 *
 * 印章图片上传不在这里开接口：复用 {@code /infra/file/upload}（前端 uploadContractAsset），
 * 那边已经有类型校验、租户隔离、五种存储器支持。再造一个上传接口，
 * 等于把「文件放哪儿、谁能读」这件事分裂成两套。
 */
@Tag(name = "管理后台 - 电子印章")
@RestController
@RequestMapping("/saas/contract/seal")
@Validated
public class EleSealController {

    @Resource
    private EleSealService eleSealService;

    @GetMapping("/list")
    @Operation(summary = "获得印章列表", description = "不分页：印章是个位数资产，前端是卡片墙")
    @PreAuthorize("@ss.hasPermission('saas:contract:seal:query')")
    public CommonResult<List<EleSealRespVO>> getSealList() {
        List<EleSealDO> list = eleSealService.getSealList();
        return success(list.stream().map(EleSealController::toRespVO).toList());
    }

    @GetMapping("/get")
    @Operation(summary = "获得印章详情")
    @Parameter(name = "id", description = "印章编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:contract:seal:query')")
    public CommonResult<EleSealRespVO> getSeal(@RequestParam("id") Long id) {
        return success(toRespVO(eleSealService.getSeal(id)));
    }

    @PostMapping("/create")
    @Operation(summary = "创建印章", description = "同租户第一枚印章自动成为默认章")
    @PreAuthorize("@ss.hasPermission('saas:contract:seal:create')")
    public CommonResult<Long> createSeal(@Valid @RequestBody EleSealSaveReqVO reqVO) {
        return success(eleSealService.createSeal(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改印章", description = "改默认章请走 set-default：从普通印章直接改成默认会让两枚章同时是默认")
    @PreAuthorize("@ss.hasPermission('saas:contract:seal:update')")
    public CommonResult<Boolean> updateSeal(@Valid @RequestBody EleSealSaveReqVO reqVO) {
        eleSealService.updateSeal(reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除印章", description = "逻辑删除；已签署的合同里嵌的是当时的图片字节，不受影响")
    @Parameter(name = "id", description = "印章编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:contract:seal:delete')")
    public CommonResult<Boolean> deleteSeal(@RequestParam("id") Long id) {
        eleSealService.deleteSeal(id);
        return success(true);
    }

    @PutMapping("/set-default")
    @Operation(summary = "设为默认印章", description = "同租户同时只有一枚默认章，由唯一索引 uk_ele_seal_default 兜底")
    @Parameter(name = "id", description = "印章编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:contract:seal:update')")
    public CommonResult<Boolean> setDefaultSeal(@RequestParam("id") Long id) {
        eleSealService.setDefaultSeal(id);
        return success(true);
    }

    // ==================== 私有 ====================

    /**
     * DO → VO
     *
     * 字段名要跟前端对（type / width / height / isDefault），DO 里叫 sealType / imageWidth …
     * 所以这里是显式赋值而不是 BeanUtils.toBean —— BeanUtils 遇到不同名会静默留空，
     * 表现为「列表里印章类型全是未分类」，很难第一眼发现。
     */
    private static EleSealRespVO toRespVO(EleSealDO seal) {
        EleSealRespVO vo = new EleSealRespVO();
        vo.setId(seal.getId());
        vo.setName(seal.getName());
        vo.setType(seal.getSealType());
        vo.setImageUrl(seal.getImageUrl());
        vo.setWidth(seal.getImageWidth());
        vo.setHeight(seal.getImageHeight());
        vo.setOpacity(seal.getOpacity());
        vo.setIsDefault(Integer.valueOf(1).equals(seal.getDefaultFlag()));
        vo.setEnabled(seal.getEnabled());
        vo.setCreateTime(seal.getCreateTime());
        return vo;
    }

}
