/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerAssignReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerBatchResultVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerImportExecuteRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerImportPrecheckRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerPoolPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerPoolStatVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerTransferReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerTransferResultVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.service.customer.CustomerExportService;
import cn.iocoder.yudao.module.saas.service.customer.CustomerFieldService;
import cn.iocoder.yudao.module.saas.service.customer.CustomerImportService;
import cn.iocoder.yudao.module.saas.service.customer.CustomerOverviewService;
import cn.iocoder.yudao.module.saas.service.customer.CustomerService;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 客户")
@RestController
@RequestMapping("/saas/customer")
@Validated
public class CustomerController {

    @Resource
    private CustomerService customerService;

    @Resource
    private CustomerImportService customerImportService;

    @Resource
    private CustomerExportService customerExportService;

    @Resource
    private CustomerFieldService customerFieldService;

    @Resource
    private CustomerOverviewService customerOverviewService;

    @PostMapping("/create")
    @Operation(summary = "创建客户")
    @PreAuthorize("@ss.hasPermission('saas:customer:create')")
    public CommonResult<Long> createCustomer(@Valid @RequestBody CustomerSaveReqVO createReqVO) {
        return success(customerService.createCustomer(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改客户")
    @PreAuthorize("@ss.hasPermission('saas:customer:update')")
    public CommonResult<Boolean> updateCustomer(@Valid @RequestBody CustomerSaveReqVO updateReqVO) {
        customerService.updateCustomer(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除客户")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:delete')")
    public CommonResult<Boolean> deleteCustomer(@RequestParam("id") Long id) {
        customerService.deleteCustomer(id);
        return success(true);
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量删除客户")
    @Parameter(name = "ids", description = "编号列表", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:delete')")
    public CommonResult<Boolean> deleteCustomerList(@RequestParam("ids") List<Long> ids) {
        customerService.deleteCustomerList(ids);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得客户")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:query')")
    public CommonResult<CustomerRespVO> getCustomer(@RequestParam("id") Long id) {
        CustomerDO customer = customerService.getCustomer(id);
        CustomerRespVO respVO = BeanUtils.toBean(customer, CustomerRespVO.class);
        // 扩展字段值（key = 字段编码）只在详情里带：编辑弹窗要靠它回填，
        // 列表页不展示也不该为 20 行多打 20 次查询
        if (respVO != null) {
            respVO.setFieldValues(customerFieldService.getCustomerFieldValues(id));
        }
        return success(respVO);
    }

    @GetMapping("/overview")
    @Operation(summary = "获得客户全景", description = "跨模块聚合：方案 / 合同 / 项目 / 售后 / 设备")
    @Parameter(name = "id", description = "客户编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:query')")
    public CommonResult<CustomerOverviewRespVO> getCustomerOverview(@RequestParam("id") Long id) {
        return success(customerOverviewService.getCustomerOverview(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得客户分页")
    @PreAuthorize("@ss.hasPermission('saas:customer:query')")
    public CommonResult<PageResult<CustomerRespVO>> getCustomerPage(@Valid CustomerPageReqVO pageReqVO) {
        PageResult<CustomerDO> pageResult = customerService.getCustomerPage(pageReqVO);
        PageResult<CustomerRespVO> result = BeanUtils.toBean(pageResult, CustomerRespVO.class);
        fillOwnerNames(result.getList());
        return success(result);
    }

    // ==================== 客户池 / 分配 / 离职转移 ====================

    @GetMapping("/pool/page")
    @Operation(summary = "获得客户池（公海）分页", description = "只返回 pool_status=2 的客户，按创建时间倒序")
    @PreAuthorize("@ss.hasPermission('saas:customer:pool:query')")
    public CommonResult<PageResult<CustomerRespVO>> getPoolPage(@Valid CustomerPoolPageReqVO pageReqVO) {
        PageResult<CustomerDO> pageResult = customerService.getPoolPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, CustomerRespVO.class));
    }

    @PostMapping("/pool/claim")
    @Operation(summary = "捞取客户", description = "把公海客户分配给当前登录人；非公海的跳过并返回失败明细")
    @Parameter(name = "ids", description = "客户编号列表", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:pool:claim')")
    public CommonResult<CustomerBatchResultVO> claimPoolCustomers(@RequestParam("ids") List<Long> ids) {
        return success(customerService.claimPoolCustomers(ids));
    }

    @PostMapping("/pool/assign")
    @Operation(summary = "分配客户", description = "把指定客户分配给某个业务员（公海/私海都可以）")
    @PreAuthorize("@ss.hasPermission('saas:customer:pool:assign')")
    public CommonResult<CustomerBatchResultVO> assignCustomers(@Valid @RequestBody CustomerAssignReqVO reqVO) {
        return success(customerService.assignCustomers(reqVO.getIds(), reqVO.getOwnerId()));
    }

    @PostMapping("/pool/release")
    @Operation(summary = "退回公海", description = "清空归属人并累加回收次数")
    @Parameter(name = "ids", description = "客户编号列表", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:pool:release')")
    public CommonResult<CustomerBatchResultVO> releaseCustomers(@RequestParam("ids") List<Long> ids) {
        return success(customerService.releaseCustomers(ids));
    }

    @GetMapping("/pool/stat")
    @Operation(summary = "客户池统计", description = "公海 / 私海 / 我的客户 / 今日新增未分配，全租户口径")
    @PreAuthorize("@ss.hasPermission('saas:customer:pool:query')")
    public CommonResult<CustomerPoolStatVO> getPoolStat() {
        return success(customerService.getPoolStat());
    }

    @GetMapping("/transfer/preview")
    @Operation(summary = "离职转移预览", description = "只统计不写库，确认弹窗里显示「将转移 N 个客户、N 个项目」")
    @PreAuthorize("@ss.hasPermission('saas:customer:transfer')")
    public CommonResult<CustomerTransferResultVO> previewTransfer(@Valid CustomerTransferReqVO reqVO) {
        return success(customerService.previewTransfer(reqVO));
    }

    @PostMapping("/transfer")
    @Operation(summary = "离职转移", description = "把某业务员名下的客户与项目整体转给另一人")
    @PreAuthorize("@ss.hasPermission('saas:customer:transfer')")
    public CommonResult<CustomerTransferResultVO> transferCustomers(@Valid @RequestBody CustomerTransferReqVO reqVO) {
        return success(customerService.transferCustomers(reqVO));
    }

    // ==================== 批量导入 / 导出 ====================

    @GetMapping("/import/template")
    @Operation(summary = "下载客户导入模板", description = "CSV（UTF-8 带 BOM），表头与导入侧的别名识别规则一致")
    @PreAuthorize("@ss.hasPermission('saas:customer:import')")
    public void importTemplate(HttpServletResponse response) throws IOException {
        customerImportService.writeTemplate(response);
    }

    @PostMapping("/import/precheck")
    @Operation(summary = "客户导入预检",
            description = "只解析校验不写库，返回总行数 / 可导入行数 / 手机号重复行数 / 前 100 条错误明细（含行号）。"
                    + "校验口径与表单新增一致：门店必须存在、手机号必须 11 位且租户内不重复、姓名必填")
    @PreAuthorize("@ss.hasPermission('saas:customer:import')")
    public CommonResult<CustomerImportPrecheckRespVO> precheck(@RequestParam("file") MultipartFile file) {
        return success(customerImportService.precheck(file));
    }

    @PostMapping("/import/execute")
    @Operation(summary = "客户导入执行",
            description = "内部按 500 行一批独立事务落库，部分成功也会保存；单次最多 8000 行。"
                    + "手机号重复的行计入失败明细并带行号，不会静默跳过")
    @PreAuthorize("@ss.hasPermission('saas:customer:import')")
    public CommonResult<CustomerImportExecuteRespVO> execute(@RequestParam("file") MultipartFile file) {
        return success(customerImportService.execute(file));
    }

    @GetMapping("/export")
    @Operation(summary = "导出客户",
            description = "CSV（UTF-8 带 BOM），按列表页同样的筛选条件导出当前结果，上限 5 万行。"
                    + "门店写名称不写 id，客户改完可直接用导入功能传回来")
    @PreAuthorize("@ss.hasPermission('saas:customer:export')")
    public void export(CustomerPageReqVO reqVO, HttpServletResponse response) throws IOException {
        customerExportService.export(reqVO, response);
    }

    /**
     * 批量填充归属人姓名
     *
     * 一次查用户表解决整页，避免每行查一次（N+1）。
     * 用户被删掉或跨租户时 map 里取不到，ownerName 留空，前端显示「—」。
     */
    private void fillOwnerNames(List<CustomerRespVO> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        Set<Long> ownerIds = new LinkedHashSet<>();
        for (CustomerRespVO vo : list) {
            if (vo.getOwnerId() != null) {
                ownerIds.add(vo.getOwnerId());
            }
        }
        if (ownerIds.isEmpty()) {
            return;
        }
        Map<Long, String> nicknameMap = customerService.getUserNicknameMap(ownerIds);
        for (CustomerRespVO vo : list) {
            if (vo.getOwnerId() != null) {
                vo.setOwnerName(nicknameMap.get(vo.getOwnerId()));
            }
        }
    }
}
