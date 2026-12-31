/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DispatchPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DispatchRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DispatchDO;
import cn.iocoder.yudao.module.saas.service.iot.DispatchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 下发记录 Controller
 *
 * 只有「查」和「重试」，**没有修改和删除接口**：
 * 这是审计凭据，删除或改写等于把「当时到底发了什么」这一段历史抹掉。
 * 重试也是新建记录（remark 标注来源），原记录原样保留。
 */
@Tag(name = "管理后台 - IoT 场景下发记录")
@RestController
@RequestMapping("/saas/iot/dispatch")
@Validated
public class DispatchController {

    @Resource
    private DispatchService dispatchService;

    @GetMapping("/page")
    @Operation(summary = "获得下发记录分页")
    @PreAuthorize("@ss.hasPermission('saas:iot:dispatch:query')")
    public CommonResult<PageResult<DispatchRespVO>> getDispatchPage(@Valid DispatchPageReqVO pageReqVO) {
        PageResult<DispatchDO> page = dispatchService.getDispatchPage(pageReqVO);
        // 列表不带 payload / result（Mapper 里已经裁掉），BeanUtils 复制出来就是空，符合预期
        return success(BeanUtils.toBean(page, DispatchRespVO.class));
    }

    @GetMapping("/get")
    @Operation(summary = "获得下发详情", description = "含 payload（实际下发内容）与 result（逐条执行结果）")
    @Parameter(name = "id", description = "下发记录编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:dispatch:get')")
    public CommonResult<DispatchRespVO> getDispatch(@RequestParam("id") Long id) {
        return success(BeanUtils.toBean(dispatchService.getDispatch(id), DispatchRespVO.class));
    }

    @PostMapping("/{id}/retry")
    @Operation(summary = "重试下发", description = "仅失败记录可重试；会新建一条记录，原记录保留")
    @Parameter(name = "id", description = "原下发记录编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:dispatch:retry')")
    public CommonResult<Long> retry(@PathVariable("id") Long id) {
        return success(dispatchService.retry(id));
    }

}
