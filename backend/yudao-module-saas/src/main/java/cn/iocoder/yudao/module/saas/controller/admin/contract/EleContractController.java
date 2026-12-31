/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.contract;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.infra.framework.file.core.utils.FileTypeUtils;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.ContractPaymentRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractPdfRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractSignReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractVerifyRespVO;
import cn.iocoder.yudao.module.saas.service.contract.EleContractFile;
import cn.iocoder.yudao.module.saas.service.contract.EleContractService;
import cn.iocoder.yudao.module.saas.service.contract.EleContractSignService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 电子合同
 *
 * 端点分组：
 *   单据   /saas/contract/{page,get,create,update,void}
 *   签署   /saas/contract/{generate-pdf,sign,verify,download}
 *
 * 每个动作一个端点、一个权限点，不做成 update?id=&status=：
 *   签署要盖图、算 hash、写证据链；验真要读文件重算；作废要记原因。
 *   合并成一个「改状态」接口，这三件事一定会在某次改动里漏掉。
 */
@Tag(name = "管理后台 - 电子合同")
@RestController
@RequestMapping("/saas/contract")
@Validated
public class EleContractController {

    @Resource
    private EleContractService eleContractService;
    @Resource
    private EleContractSignService eleContractSignService;

    // ==================== 单据 ====================

    @GetMapping("/page")
    @Operation(summary = "获得合同分页", description = "按部门范围收束：不传 deptId 时限定到本部门及其下级")
    @PreAuthorize("@ss.hasPermission('saas:contract:query')")
    public CommonResult<PageResult<EleContractRespVO>> getContractPage(@Valid EleContractPageReqVO reqVO) {
        return success(eleContractService.getContractPage(reqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得合同详情", description = "含字段值、hash、签署证据链")
    @Parameter(name = "id", description = "合同编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:contract:query')")
    public CommonResult<EleContractRespVO> getContract(@RequestParam("id") Long id) {
        return success(eleContractService.getContract(id));
    }

    @PostMapping("/create")
    @Operation(summary = "创建合同（草稿）", description = "选模板 + 填字段值；此时还没有 PDF")
    @PreAuthorize("@ss.hasPermission('saas:contract:create')")
    public CommonResult<Long> createContract(@Valid @RequestBody EleContractSaveReqVO reqVO) {
        return success(eleContractService.createContract(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改合同", description = "仅草稿 / 待签署可改；改待签署的合同会作废旧 PDF 并退回草稿")
    @PreAuthorize("@ss.hasPermission('saas:contract:update')")
    public CommonResult<Boolean> updateContract(@Valid @RequestBody EleContractSaveReqVO reqVO) {
        eleContractService.updateContract(reqVO);
        return success(true);
    }

    @GetMapping("/payment-summary")
    @Operation(summary = "获得合同收款汇总",
            description = "合同金额快照 / 已收 / 未收；已收只算未冲正的收入凭证")
    @Parameter(name = "id", description = "合同编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:contract:query')")
    public CommonResult<ContractPaymentRespVO> getPaymentSummary(@RequestParam("id") Long id) {
        return success(eleContractService.getPaymentSummary(id));
    }

    @PutMapping("/void")
    @Operation(summary = "作废合同", description = "仅草稿 / 待签署可作废；已签署不可作废（客户手里那份必须和库里一致）")
    @Parameter(name = "id", description = "合同编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:contract:delete')")
    public CommonResult<Boolean> voidContract(@RequestParam("id") Long id,
                                              @RequestParam(value = "reason", required = false) String reason) {
        eleContractService.voidContract(id, reason);
        return success(true);
    }

    // ==================== 签署 ====================

    @PostMapping("/generate-pdf")
    @Operation(summary = "生成 PDF",
            description = "模板填充 → 存文件 → 回写 pdf_url 与 content_hash。已签署 / 已作废直接拒绝")
    @Parameter(name = "id", description = "合同编号", required = true)
    // 签署台在调用 sign 前必须先调它生成 PDF；只给 sign 不给 update 的账号会在这里 403。
    // 生成 PDF 是签署的必经步骤，不能再要求「修改合同」权限。
    @PreAuthorize("@ss.hasAnyPermissions('saas:contract:update', 'saas:contract:sign')")
    public CommonResult<EleContractPdfRespVO> generatePdf(@RequestParam("id") Long id) {
        return success(eleContractSignService.generatePdf(id));
    }

    @PostMapping("/sign")
    @Operation(summary = "签署合同",
            description = "盖印章 + 叠手写签名 → 重算 hash → 写证据链。"
                    + "盖章坐标是 PDF 点、原点左下（屏幕坐标换算：pdfY = pageHeight - screenY - height）")
    @PreAuthorize("@ss.hasPermission('saas:contract:sign')")
    public CommonResult<Boolean> signContract(@Valid @RequestBody EleContractSignReqVO reqVO) {
        eleContractSignService.sign(reqVO);
        return success(true);
    }

    @GetMapping("/verify")
    @Operation(summary = "合同验真",
            description = "按合同编号或文件哈希核验：现读文件重算 SHA-256，与签署时的存档比对，不一致即被判为被篡改")
    @PreAuthorize("@ss.hasPermission('saas:contract:verify')")
    public CommonResult<EleContractVerifyRespVO> verifyContract(
            @Parameter(description = "合同编号") @RequestParam(value = "contractNo", required = false) String contractNo,
            @Parameter(description = "文件 SHA-256") @RequestParam(value = "contentHash", required = false) String contentHash) {
        return success(eleContractSignService.verify(contractNo, contentHash));
    }

    @GetMapping("/download")
    @Operation(summary = "下载合同 PDF", description = "已签署给签章版，否则给未签署版")
    @Parameter(name = "id", description = "合同编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:contract:query')")
    public void downloadContract(@RequestParam("id") Long id, HttpServletResponse response) throws IOException {
        // 先在内存里准备好整份文件再写 response：中途抛业务异常还能正常返回 JSON 错误，
        // 而不是给用户一个下载了一半、打不开的 PDF
        EleContractFile file = eleContractSignService.download(id);
        FileTypeUtils.writeAttachment(response, file.getFileName(), file.getContent());
    }

}
