/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseContractPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseContractRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseContractSaveReqVO;
import cn.iocoder.yudao.module.saas.service.purchase.PurchaseContractService;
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

import java.math.BigDecimal;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 采购合同 Controller
 *
 * 金额变更（change-amount）与关联采购单（link-order）各占一个端点：
 * 两者都会触发额度校验与留痕，混进通用 update 里，
 * 就会出现「改金额时没校验已占用额度」这种只有在财务对账时才暴露的问题。
 */
@Tag(name = "管理后台 - 采购合同")
@RestController
@RequestMapping("/saas/purchase/contract")
@Validated
public class PurchaseContractController {

    @Resource
    private PurchaseContractService contractService;

    @PostMapping("/create")
    @Operation(summary = "创建采购合同", description = "合同号由后端生成，状态固定落草稿")
    @PreAuthorize("@ss.hasPermission('saas:purchase-contract:create')")
    public CommonResult<Long> createContract(@Valid @RequestBody PurchaseContractSaveReqVO createReqVO) {
        return success(contractService.createContract(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改采购合同", description = "仅草稿可改；金额改动会留痕")
    @PreAuthorize("@ss.hasPermission('saas:purchase-contract:update')")
    public CommonResult<Boolean> updateContract(@Valid @RequestBody PurchaseContractSaveReqVO updateReqVO) {
        contractService.updateContract(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除采购合同", description = "仅草稿且未关联采购单可删")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-contract:delete')")
    public CommonResult<Boolean> deleteContract(@RequestParam("id") Long id) {
        contractService.deleteContract(id);
        return success(true);
    }

    @PutMapping("/effect")
    @Operation(summary = "合同生效", description = "草稿 → 生效")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-contract:effect')")
    public CommonResult<Boolean> effectContract(@RequestParam("id") Long id) {
        contractService.effectContract(id);
        return success(true);
    }

    @PutMapping("/finish")
    @Operation(summary = "合同完结", description = "生效 → 已完结")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-contract:effect')")
    public CommonResult<Boolean> finishContract(@RequestParam("id") Long id) {
        contractService.finishContract(id);
        return success(true);
    }

    @PutMapping("/terminate")
    @Operation(summary = "合同终止", description = "草稿/生效 → 已终止，reason 为终止原因，可空")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-contract:effect')")
    public CommonResult<Boolean> terminateContract(@RequestParam("id") Long id,
                                                   @RequestParam(value = "reason", required = false) String reason) {
        contractService.terminateContract(id, reason);
        return success(true);
    }

    @PutMapping("/change-amount")
    @Operation(summary = "变更合同金额", description = "新额度不得低于已占用金额；改动前后额度写入审批留痕")
    @Parameter(name = "id", description = "编号", required = true)
    @Parameter(name = "amount", description = "新合同金额", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-contract:update')")
    public CommonResult<Boolean> changeAmount(@RequestParam("id") Long id,
                                              @RequestParam("amount") BigDecimal amount,
                                              @RequestParam(value = "reason", required = false) String reason) {
        contractService.changeAmount(id, amount, reason);
        return success(true);
    }

    @PutMapping("/link-order")
    @Operation(summary = "关联采购单", description = "累计金额超出合同额度会被拦截")
    @Parameter(name = "id", description = "合同编号", required = true)
    @Parameter(name = "orderId", description = "采购单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-contract:update')")
    public CommonResult<Boolean> linkOrder(@RequestParam("id") Long id, @RequestParam("orderId") Long orderId) {
        contractService.linkOrder(id, orderId);
        return success(true);
    }

    @PutMapping("/unlink-order")
    @Operation(summary = "解绑采购单", description = "只允许解绑本合同的采购单，解绑后重算已占用金额")
    @Parameter(name = "id", description = "合同编号", required = true)
    @Parameter(name = "orderId", description = "采购单编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-contract:update')")
    public CommonResult<Boolean> unlinkOrder(@RequestParam("id") Long id, @RequestParam("orderId") Long orderId) {
        contractService.unlinkOrder(id, orderId);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得采购合同详情", description = "含关联采购单与留痕")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:purchase-contract:query')")
    public CommonResult<PurchaseContractRespVO> getContract(@RequestParam("id") Long id) {
        return success(contractService.getContract(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得采购合同分页")
    @PreAuthorize("@ss.hasPermission('saas:purchase-contract:query')")
    public CommonResult<PageResult<PurchaseContractRespVO>> getContractPage(
            @Valid PurchaseContractPageReqVO pageReqVO) {
        return success(contractService.getContractPage(pageReqVO));
    }

}
