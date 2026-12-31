/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerFieldDefRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerFieldDefSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerFieldSortReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerFieldDefDO;
import cn.iocoder.yudao.module.saas.service.customer.CustomerFieldService;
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

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 客户自定义字段（原平台 /customer/customer-field）
 *
 * 独立 Controller 而不是往 CustomerController 里塞：
 *   CustomerController 已经 220 行、管着客户 CRUD + 客户池 + 离职转移 + 导入导出四件事，
 *   再挂 5 个字段配置端点会把它推过 400 行的维护线，且权限前缀本来就不一样
 *   （saas:customer:field:* 与 saas:customer:* 分开授权，运营可以只给「配字段」不给「改客户」）。
 *
 * 权限串与 sql/menu-customer-field.sql 里的菜单逐字一致。
 */
@Tag(name = "管理后台 - 客户自定义字段")
@RestController
@RequestMapping("/saas/customer/field")
@Validated
public class CustomerFieldController {

    @Resource
    private CustomerFieldService customerFieldService;

    @GetMapping("/list")
    @Operation(summary = "获得客户字段定义列表",
            description = "返回全部字段（含停用），按 sort 升序。客户表单请用 ?onlyEnabled=true 只取启用项")
    @Parameter(name = "onlyEnabled", description = "是否只返回启用中的字段", example = "false")
    // 这里故意放宽到「有客户查询权限也行」：客户新增/编辑弹窗要渲染扩展字段，
    // 但业务员只有 saas:customer:*，没有字段配置权限。只认 field:query 的话，
    // 业务员打开新增客户时扩展字段整块消失（前端 catch 掉 403 后当成没有字段），
    // 而且不会有任何报错提示，属于最难查的那种「功能悄悄不见」。
    @PreAuthorize("@ss.hasAnyPermissions('saas:customer:field:query', 'saas:customer:query')")
    public CommonResult<List<CustomerFieldDefRespVO>> getFieldList(
            @RequestParam(value = "onlyEnabled", required = false) Boolean onlyEnabled) {
        List<CustomerFieldDefDO> list = Boolean.TRUE.equals(onlyEnabled)
                ? customerFieldService.getEnabledFieldList()
                : customerFieldService.getFieldList();
        List<CustomerFieldDefRespVO> result = new ArrayList<>(list.size());
        for (CustomerFieldDefDO field : list) {
            result.add(buildRespVO(field));
        }
        return success(result);
    }

    @PostMapping("/create")
    @Operation(summary = "创建客户字段定义",
            description = "字段编码在租户内唯一；单选/多选必须配置至少 2 个选项")
    @PreAuthorize("@ss.hasPermission('saas:customer:field:create')")
    public CommonResult<Long> createField(@Valid @RequestBody CustomerFieldDefSaveReqVO createReqVO) {
        return success(customerFieldService.createField(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改客户字段定义",
            description = "改字段编码会连带迁移历史值；改类型不会回头校验历史值（下次保存时按新类型校验）")
    @PreAuthorize("@ss.hasPermission('saas:customer:field:update')")
    public CommonResult<Boolean> updateField(@Valid @RequestBody CustomerFieldDefSaveReqVO updateReqVO) {
        customerFieldService.updateField(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除客户字段定义",
            description = "连带清理该字段在所有客户上的值（同一事务，逻辑删除）")
    @Parameter(name = "id", description = "字段编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:field:delete')")
    public CommonResult<Boolean> deleteField(@RequestParam("id") Long id) {
        customerFieldService.deleteField(id);
        return success(true);
    }

    @PutMapping("/sort")
    @Operation(summary = "批量排序", description = "上下移 / 拖拽结束后一次性提交 [{id, sort}]")
    @PreAuthorize("@ss.hasPermission('saas:customer:field:update')")
    public CommonResult<Boolean> updateSort(@RequestBody List<CustomerFieldSortReqVO> list) {
        customerFieldService.updateSort(list);
        return success(true);
    }

    /**
     * DO -> VO
     *
     * options 在 DO 里是 jsonb 字符串（optionsJson），在 VO 里是 List&lt;String&gt;，
     * 两边刻意不同名，BeanUtils 不会做「字符串转集合」这种不可控的隐式转换，
     * 编解码显式写在这里（同 AftersaleServiceImpl 对 images 的处理）。
     */
    private CustomerFieldDefRespVO buildRespVO(CustomerFieldDefDO field) {
        CustomerFieldDefRespVO respVO = BeanUtils.toBean(field, CustomerFieldDefRespVO.class);
        String json = field.getOptionsJson();
        if (json == null || json.isBlank()) {
            respVO.setOptions(Collections.emptyList());
        } else {
            try {
                List<String> options = JsonUtils.parseArray(json, String.class);
                respVO.setOptions(options == null ? Collections.emptyList() : options);
            } catch (Exception e) {
                respVO.setOptions(Collections.emptyList());
            }
        }
        return respVO;
    }
}
