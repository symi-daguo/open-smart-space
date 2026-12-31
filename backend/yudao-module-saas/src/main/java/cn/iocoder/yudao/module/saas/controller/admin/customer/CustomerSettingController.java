/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSettingDictRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSettingDictSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSettingGroupRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSortItemReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerSettingDictDO;
import cn.iocoder.yudao.module.saas.service.customer.CustomerSettingService;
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
 * 管理后台 - 客户设置（原平台 /customer/setting）
 *
 * 原平台这里挂 12 组字典，本期只做本项目实际用得到的 6 组
 * （见 CustomerSettingServiceImpl.DICT_GROUPS）。
 *
 * 权限串与 sql/menu-customer-extra.sql 的 902116-902119 逐字一致。
 * 例外：GET /enabled 用的是 hasAnyPermissions('saas:customer:setting:query','saas:customer:query')，
 * 因为客户表单要靠它渲染下拉，业务员只有 saas:customer:*。
 */
@Tag(name = "管理后台 - 客户设置")
@RestController
@RequestMapping("/saas/customer/setting")
@Validated
public class CustomerSettingController {

    @Resource
    private CustomerSettingService customerSettingService;

    @GetMapping("/groups")
    @Operation(summary = "获得全部字典分组",
            description = "固定 6 组（客户等级/意向程度/客户来源/跟进状态/房屋类型/装修阶段），"
                    + "每组带选项（含停用）。空组也会返回，前端 tab 才能保持 6 个")
    @PreAuthorize("@ss.hasPermission('saas:customer:setting:query')")
    public CommonResult<List<CustomerSettingGroupRespVO>> getGroups() {
        return success(customerSettingService.getGroupList());
    }

    @GetMapping("/list")
    @Operation(summary = "获得某一组的选项（含停用）")
    @Parameter(name = "dictKey", description = "分组键，如 house_type", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:setting:query')")
    public CommonResult<List<CustomerSettingDictRespVO>> getOptionList(
            @RequestParam("dictKey") String dictKey) {
        List<CustomerSettingDictDO> list = customerSettingService.getOptionList(dictKey);
        return success(BeanUtils.toBean(list, CustomerSettingDictRespVO.class));
    }

    @GetMapping("/enabled")
    @Operation(summary = "获得某一组启用中的选项", description = "客户表单下拉用")
    @Parameter(name = "dictKey", description = "分组键，如 house_type", required = true)
    @PreAuthorize("@ss.hasAnyPermissions('saas:customer:setting:query', 'saas:customer:query')")
    public CommonResult<List<CustomerSettingDictRespVO>> getEnabledOptions(
            @RequestParam("dictKey") String dictKey) {
        List<CustomerSettingDictDO> list = customerSettingService.getEnabledOptions(dictKey);
        return success(BeanUtils.toBean(list, CustomerSettingDictRespVO.class));
    }

    @PostMapping("/create")
    @Operation(summary = "新增字典选项", description = "同组内选项名不能重复")
    @PreAuthorize("@ss.hasPermission('saas:customer:setting:create')")
    public CommonResult<Long> create(@Valid @RequestBody CustomerSettingDictSaveReqVO reqVO) {
        return success(customerSettingService.createOption(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改字典选项")
    @PreAuthorize("@ss.hasPermission('saas:customer:setting:update')")
    public CommonResult<Boolean> update(@Valid @RequestBody CustomerSettingDictSaveReqVO reqVO) {
        customerSettingService.updateOption(reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除字典选项",
            description = "纯字典：客户档案上存的是文案快照，删除不会让历史值变空")
    @Parameter(name = "id", description = "选项编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:setting:delete')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        customerSettingService.deleteOption(id);
        return success(true);
    }

    @PutMapping("/sort")
    @Operation(summary = "批量排序", description = "同组内上下移 / 拖拽结束后一次性提交 [{id, sort}]")
    @PreAuthorize("@ss.hasPermission('saas:customer:setting:update')")
    public CommonResult<Boolean> updateSort(@RequestBody List<CustomerSortItemReqVO> list) {
        customerSettingService.updateSort(list);
        return success(true);
    }
}
