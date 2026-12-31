/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.follow.CustomerFollowRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.follow.CustomerFollowSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.follow.CustomerLoseReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.follow.CustomerLostReasonStatVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerFollowRecordDO;
import cn.iocoder.yudao.module.saas.service.customer.CustomerFollowService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 客户跟进记录 / 丢单原因 Controller
 */
@Tag(name = "管理后台 - 客户跟进记录与丢单原因")
@RestController
@RequestMapping("/saas/customer")
@Validated
public class CustomerFollowController {

    @Resource
    private CustomerFollowService customerFollowService;

    @Resource
    private AdminUserApi adminUserApi;

    @GetMapping("/follow/list")
    @Operation(summary = "获得某客户的跟进记录", description = "按跟进时间倒序返回；校验客户存在且在当前账号数据范围内")
    @Parameter(name = "customerId", description = "客户编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:query')")
    public CommonResult<List<CustomerFollowRespVO>> getFollowList(@RequestParam("customerId") Long customerId) {
        List<CustomerFollowRecordDO> records = customerFollowService.listByCustomerId(customerId);
        List<CustomerFollowRespVO> result = BeanUtils.toBean(records, CustomerFollowRespVO.class);
        fillOwnerNames(result);
        return success(result);
    }

    @PostMapping("/follow/create")
    @Operation(summary = "新增跟进记录", description = "同时回填客户最近跟进时间与下次跟进时间")
    @PreAuthorize("@ss.hasPermission('saas:customer:update')")
    public CommonResult<Long> createFollow(@Valid @RequestBody CustomerFollowSaveReqVO reqVO) {
        return success(customerFollowService.createFollow(reqVO));
    }

    @DeleteMapping("/follow/delete")
    @Operation(summary = "删除跟进记录（逻辑删除）")
    @Parameter(name = "id", description = "跟进记录编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:update')")
    public CommonResult<Boolean> deleteFollow(@RequestParam("id") Long id) {
        customerFollowService.deleteFollow(id);
        return success(true);
    }

    @PostMapping("/lose")
    @Operation(summary = "标记流失（丢单）", description = "设置 status=4，写入丢单原因、补充说明与流失时间；原因必填")
    @PreAuthorize("@ss.hasPermission('saas:customer:update')")
    public CommonResult<Boolean> loseCustomer(@Valid @RequestBody CustomerLoseReqVO reqVO) {
        customerFollowService.loseCustomer(reqVO);
        return success(true);
    }

    @GetMapping("/lose/stat")
    @Operation(summary = "丢单原因统计", description = "按原因分组计数，仅统计流失客户；空原因归为 other")
    @PreAuthorize("@ss.hasPermission('saas:customer:query')")
    public CommonResult<List<CustomerLostReasonStatVO>> getLostReasonStat() {
        return success(customerFollowService.statLostReasons());
    }

    @GetMapping("/follow/overdue")
    @Operation(summary = "超期未跟进客户", description = "next_follow_time 早于当前时间且未流失，按下次跟进时间升序")
    @Parameter(name = "limit", description = "返回条数，默认 20，上限 100")
    @PreAuthorize("@ss.hasPermission('saas:customer:query')")
    public CommonResult<List<CustomerRespVO>> getOverdueCustomers(@RequestParam(value = "limit", required = false) Integer limit) {
        List<CustomerDO> list = customerFollowService.listOverdue(limit);
        List<CustomerRespVO> result = BeanUtils.toBean(list, CustomerRespVO.class);
        fillCustomerOwnerNames(result);
        return success(result);
    }

    /** 批量填充跟进人姓名，避免每条记录查一次用户表 */
    private void fillOwnerNames(List<CustomerFollowRespVO> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        Set<Long> ownerIds = new LinkedHashSet<>();
        for (CustomerFollowRespVO vo : list) {
            if (vo.getOwnerId() != null) {
                ownerIds.add(vo.getOwnerId());
            }
        }
        if (ownerIds.isEmpty()) {
            return;
        }
        Map<Long, String> nicknameMap = getUserNicknameMap(ownerIds);
        for (CustomerFollowRespVO vo : list) {
            if (vo.getOwnerId() != null) {
                vo.setOwnerName(nicknameMap.get(vo.getOwnerId()));
            }
        }
    }

    /** 批量填充客户归属人姓名（超期列表用） */
    private void fillCustomerOwnerNames(List<CustomerRespVO> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        Set<Long> ownerIds = new HashSet<>();
        for (CustomerRespVO vo : list) {
            if (vo.getOwnerId() != null) {
                ownerIds.add(vo.getOwnerId());
            }
        }
        if (ownerIds.isEmpty()) {
            return;
        }
        Map<Long, String> nicknameMap = getUserNicknameMap(ownerIds);
        for (CustomerRespVO vo : list) {
            if (vo.getOwnerId() != null) {
                vo.setOwnerName(nicknameMap.get(vo.getOwnerId()));
            }
        }
    }

    private Map<Long, String> getUserNicknameMap(Set<Long> userIds) {
        List<AdminUserRespDTO> users = adminUserApi.getUserList(userIds);
        Map<Long, String> result = new java.util.HashMap<>();
        if (users == null) {
            return result;
        }
        for (AdminUserRespDTO user : users) {
            if (user != null && user.getId() != null) {
                result.put(user.getId(), user.getNickname());
            }
        }
        return result;
    }
}
