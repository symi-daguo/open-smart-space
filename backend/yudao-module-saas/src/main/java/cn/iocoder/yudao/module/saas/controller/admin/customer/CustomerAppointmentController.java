/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerAppointmentPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerAppointmentRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerAppointmentSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerAppointmentStatusReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerAppointmentDO;
import cn.iocoder.yudao.module.saas.service.customer.CustomerAppointmentService;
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

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 门店预约（原平台 /customer/appointment）
 *
 * 页面是「日历 + 列表」双视图，但**只有一个分页接口**：
 * 日历上点某一天时，前端把 appointDate 传进来，拿到的就是当天的预约列表。
 * 不另开 /calendar 接口 —— 那样两套 SQL 的日期边界（半开区间）迟早会写成两种。
 *
 * 权限串与 sql/menu-customer-extra.sql 的 902111-902114 逐字一致。
 */
@Tag(name = "管理后台 - 门店预约")
@RestController
@RequestMapping("/saas/customer/appointment")
@Validated
public class CustomerAppointmentController {

    @Resource
    private CustomerAppointmentService customerAppointmentService;

    @GetMapping("/page")
    @Operation(summary = "获得门店预约分页",
            description = "按日期（某一天）/ 门店 / 状态 / 关键字筛选。日历视图点某天时只传 appointDate")
    @PreAuthorize("@ss.hasPermission('saas:customer:appointment:query')")
    public CommonResult<PageResult<CustomerAppointmentRespVO>> getPage(
            @Valid CustomerAppointmentPageReqVO reqVO) {
        PageResult<CustomerAppointmentDO> pageResult = customerAppointmentService.getAppointmentPage(reqVO);
        return success(BeanUtils.toBean(pageResult, CustomerAppointmentRespVO.class));
    }

    @GetMapping("/get")
    @Operation(summary = "获得门店预约详情")
    @Parameter(name = "id", description = "预约编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:appointment:query')")
    public CommonResult<CustomerAppointmentRespVO> get(@RequestParam("id") Long id) {
        CustomerAppointmentDO appointment = customerAppointmentService.getAppointment(id);
        return success(BeanUtils.toBean(appointment, CustomerAppointmentRespVO.class));
    }

    @PostMapping("/create")
    @Operation(summary = "创建门店预约",
            description = "同一门店在预约时间前后 30 分钟内已有有效预约时返回冲突错误，不会静默写入")
    @PreAuthorize("@ss.hasPermission('saas:customer:appointment:create')")
    public CommonResult<Long> create(@Valid @RequestBody CustomerAppointmentSaveReqVO reqVO) {
        return success(customerAppointmentService.createAppointment(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改门店预约",
            description = "只有「待确认 / 已确认」的预约可改；改时间同样做冲突检测")
    @PreAuthorize("@ss.hasPermission('saas:customer:appointment:update')")
    public CommonResult<Boolean> update(@Valid @RequestBody CustomerAppointmentSaveReqVO reqVO) {
        customerAppointmentService.updateAppointment(reqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "门店预约状态流转",
            description = "条件更新：expectStatus 与库里不一致时返回「已被他人变更」，不会覆盖别人刚写的结果")
    @PreAuthorize("@ss.hasPermission('saas:customer:appointment:update')")
    public CommonResult<Boolean> updateStatus(
            @Valid @RequestBody CustomerAppointmentStatusReqVO reqVO) {
        customerAppointmentService.updateAppointmentStatus(reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除门店预约")
    @Parameter(name = "id", description = "预约编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:appointment:delete')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        customerAppointmentService.deleteAppointment(id);
        return success(true);
    }
}
