/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSearchFieldRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSearchFieldSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSortItemReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerSearchFieldDO;
import cn.iocoder.yudao.module.saas.service.customer.CustomerSearchFieldService;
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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 客户搜索字段（原平台 /customer/search-field）
 *
 * 独立 Controller 的理由同 CustomerFieldController：
 *   CustomerController 已经管着客户 CRUD + 客户池 + 离职转移 + 导入导出，
 *   权限前缀也不一样（saas:customer:search-field:* vs saas:customer:*），
 *   运营可以只给「配筛选条件」不给「改客户」。
 *
 * 权限串与 sql/menu-customer-extra.sql 的 902101-902104 逐字一致。
 */
@Tag(name = "管理后台 - 客户搜索字段")
@RestController
@RequestMapping("/saas/customer/search-field")
@Validated
public class CustomerSearchFieldController {

    @Resource
    private CustomerSearchFieldService customerSearchFieldService;

    @GetMapping("/list")
    @Operation(summary = "获得搜索字段配置列表",
            description = "返回全部配置（含停用），按 sort 升序。客户列表筛选项请用 ?onlyEnabled=true")
    @Parameter(name = "onlyEnabled", description = "是否只返回启用中的配置", example = "false")
    // 放宽到「有客户查询权限也行」：客户列表页要靠它渲染动态筛选区，
    // 但业务员只有 saas:customer:*，没有配置权限。只认 search-field:query 的话，
    // 业务员打开列表看到的是一片空的筛选区，且不会有任何报错提示（最难查的那种）。
    @PreAuthorize("@ss.hasAnyPermissions('saas:customer:search-field:query', 'saas:customer:query')")
    public CommonResult<List<CustomerSearchFieldRespVO>> getList(
            @RequestParam(value = "onlyEnabled", required = false) Boolean onlyEnabled) {
        List<CustomerSearchFieldDO> list = Boolean.TRUE.equals(onlyEnabled)
                ? customerSearchFieldService.getEnabledFieldList()
                : customerSearchFieldService.getFieldList();
        List<CustomerSearchFieldRespVO> result = new ArrayList<>(list.size());
        for (CustomerSearchFieldDO field : list) {
            result.add(buildRespVO(field));
        }
        return success(result);
    }

    @GetMapping("/supported-keys")
    @Operation(summary = "获得可用的筛选维度",
            description = "返回 fieldKey 与该维度固定的字段类型。前端用它渲染「维度」下拉，不再自己抄一份白名单")
    @PreAuthorize("@ss.hasPermission('saas:customer:search-field:query')")
    public CommonResult<Map<String, Integer>> getSupportedKeys() {
        return success(customerSearchFieldService.getSupportedKeys());
    }

    @PostMapping("/create")
    @Operation(summary = "创建搜索字段配置",
            description = "fieldKey 只能是内置维度之一；类型由维度决定，前端传的 type 不生效")
    @PreAuthorize("@ss.hasPermission('saas:customer:search-field:create')")
    public CommonResult<Long> create(@Valid @RequestBody CustomerSearchFieldSaveReqVO reqVO) {
        return success(customerSearchFieldService.createField(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改搜索字段配置")
    @PreAuthorize("@ss.hasPermission('saas:customer:search-field:update')")
    public CommonResult<Boolean> update(@Valid @RequestBody CustomerSearchFieldSaveReqVO reqVO) {
        customerSearchFieldService.updateField(reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除搜索字段配置", description = "纯配置，删除不影响任何业务数据")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:search-field:delete')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        customerSearchFieldService.deleteField(id);
        return success(true);
    }

    @PutMapping("/sort")
    @Operation(summary = "批量排序", description = "上下移 / 拖拽结束后一次性提交 [{id, sort}]")
    @PreAuthorize("@ss.hasPermission('saas:customer:search-field:update')")
    public CommonResult<Boolean> updateSort(@RequestBody List<CustomerSortItemReqVO> list) {
        customerSearchFieldService.updateSort(list);
        return success(true);
    }

    /**
     * DO -> VO
     *
     * options 在 DO 里是 jsonb 字符串（optionsJson）、在 VO 里是 List&lt;String&gt;，
     * 两边刻意不同名，编解码显式写在这里（同 CustomerFieldController.buildRespVO）。
     */
    private CustomerSearchFieldRespVO buildRespVO(CustomerSearchFieldDO field) {
        CustomerSearchFieldRespVO respVO = BeanUtils.toBean(field, CustomerSearchFieldRespVO.class);
        String json = field.getOptionsJson();
        if (json == null || json.isBlank()) {
            respVO.setOptions(Collections.emptyList());
            return respVO;
        }
        try {
            List<String> options = JsonUtils.parseArray(json, String.class);
            respVO.setOptions(options == null ? Collections.emptyList() : options);
        } catch (Exception e) {
            // 选项坏了不该让整页 500：前端拿到空数组会回退到内置选项，页面仍然可用
            respVO.setOptions(Collections.emptyList());
        }
        return respVO;
    }
}
