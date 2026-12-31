/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerChannelRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerChannelSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerChannelStatRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerChannelDO;
import cn.iocoder.yudao.module.saas.service.customer.CustomerChannelService;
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
 * 管理后台 - 渠道客户（原平台 /customer/channel）
 *
 * 页面由两部分组成：
 *   上方渠道卡片 → GET /stat（每个渠道的客户数 / 成交数 / 成交金额 / 转化率）
 *   下方客户列表 → 直接复用 /saas/customer/page?channelId=xxx（不另开接口）
 *
 * 这里刻意**不**提供「按渠道分页」的独立端点：客户列表的筛选、导出、字段补全逻辑
 * 已经在 CustomerController 里跑通了，再抄一份只会两边口径漂。
 *
 * 权限串与 sql/menu-customer-extra.sql 的 902106-902109 逐字一致。
 */
@Tag(name = "管理后台 - 渠道客户")
@RestController
@RequestMapping("/saas/customer/channel")
@Validated
public class CustomerChannelController {

    @Resource
    private CustomerChannelService customerChannelService;

    @GetMapping("/list")
    @Operation(summary = "获得渠道列表",
            description = "返回全部渠道（含停用），按 sort 升序。客户表单下拉请用 ?onlyEnabled=true")
    @Parameter(name = "onlyEnabled", description = "是否只返回启用中的渠道", example = "false")
    @PreAuthorize("@ss.hasPermission('saas:customer:channel:query')")
    public CommonResult<List<CustomerChannelRespVO>> getChannelList(
            @RequestParam(value = "onlyEnabled", required = false) Boolean onlyEnabled) {
        List<CustomerChannelDO> list = Boolean.TRUE.equals(onlyEnabled)
                ? customerChannelService.getEnabledChannelList()
                : customerChannelService.getChannelList();
        return success(BeanUtils.toBean(list, CustomerChannelRespVO.class));
    }

    @GetMapping("/stat")
    @Operation(summary = "渠道转化统计",
            description = "每个渠道一行：客户数、签约客户数、成交金额（签约客户名下方案金额之和）、转化率。"
                    + "零客户的渠道也返回（值是 0），前端卡片据此判断「渠道没拉到人」而不是「渠道没建」")
    @PreAuthorize("@ss.hasPermission('saas:customer:channel:query')")
    public CommonResult<List<CustomerChannelStatRespVO>> getChannelStat() {
        return success(customerChannelService.getChannelStat());
    }

    @PostMapping("/create")
    @Operation(summary = "创建渠道", description = "名称租户内唯一；编码可为空，有值时也必须唯一")
    @PreAuthorize("@ss.hasPermission('saas:customer:channel:create')")
    public CommonResult<Long> createChannel(@Valid @RequestBody CustomerChannelSaveReqVO reqVO) {
        return success(customerChannelService.createChannel(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改渠道")
    @PreAuthorize("@ss.hasPermission('saas:customer:channel:update')")
    public CommonResult<Boolean> updateChannel(@Valid @RequestBody CustomerChannelSaveReqVO reqVO) {
        customerChannelService.updateChannel(reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除渠道",
            description = "还有客户挂在渠道上时拒绝删除（会返回具体客户数），请改用「停用」")
    @Parameter(name = "id", description = "渠道编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:customer:channel:delete')")
    public CommonResult<Boolean> deleteChannel(@RequestParam("id") Long id) {
        customerChannelService.deleteChannel(id);
        return success(true);
    }
}
