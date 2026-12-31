/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpConfigReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HaInstancePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HaInstanceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HaInstanceSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HaInstanceTestRespVO;
import cn.iocoder.yudao.module.saas.service.iot.HaInstanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - Home Assistant 实例
 *
 * 返回体一律是 HaInstanceRespVO，不直接吐 DO：
 * DO 里带着明文 access_token，一旦被 Jackson 序列化出去就等于泄露。
 */
@Tag(name = "管理后台 - HA 实例")
@RestController
@RequestMapping("/saas/iot/instance")
@Validated
public class HaInstanceController {

    @Resource
    private HaInstanceService haInstanceService;

    @GetMapping("/page")
    @Operation(summary = "获得 HA 实例分页")
    @PreAuthorize("@ss.hasPermission('saas:iot:instance:query')")
    public CommonResult<PageResult<HaInstanceRespVO>> getInstancePage(@Valid HaInstancePageReqVO pageReqVO) {
        return success(haInstanceService.getInstancePage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得 HA 实例")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:instance:query')")
    public CommonResult<HaInstanceRespVO> getInstance(@RequestParam("id") Long id) {
        return success(haInstanceService.getInstance(id));
    }

    @GetMapping("/list-all-simple")
    @Operation(summary = "获得 HA 实例精简列表", description = "供设备表单的「所属实例」下拉使用")
    @PreAuthorize("@ss.hasPermission('saas:iot:instance:query')")
    public CommonResult<List<HaInstanceRespVO>> getInstanceSimpleList() {
        return success(haInstanceService.getInstanceSimpleList());
    }

    @PostMapping("/create")
    @Operation(summary = "创建 HA 实例")
    @PreAuthorize("@ss.hasPermission('saas:iot:instance:create')")
    public CommonResult<Long> createInstance(@Valid @RequestBody HaInstanceSaveReqVO createReqVO) {
        return success(haInstanceService.createInstance(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改 HA 实例", description = "不修改访问令牌，改令牌请用 /update-token")
    @PreAuthorize("@ss.hasPermission('saas:iot:instance:update')")
    public CommonResult<Boolean> updateInstance(@Valid @RequestBody HaInstanceSaveReqVO updateReqVO) {
        haInstanceService.updateInstance(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-token")
    @Operation(summary = "修改访问令牌",
            description = "请求体 {\"id\":1,\"accessToken\":\"eyJ...\"}，accessToken 传空串表示清空")
    @PreAuthorize("@ss.hasPermission('saas:iot:instance:update')")
    public CommonResult<Boolean> updateAccessToken(@RequestBody Map<String, String> body) {
        // 令牌刻意放 body 不放 query：query 会进 nginx access log 和浏览器历史
        haInstanceService.updateAccessToken(parseId(body.get("id")), body.get("accessToken"));
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除 HA 实例",
            description = "默认在还有设备时拒绝，防止误删；force=true 时连同镜像设备一并移除")
    @Parameters({
            @Parameter(name = "id", description = "编号", required = true),
            @Parameter(name = "force", description = "是否连同镜像设备一起删（默认 false）")
    })
    @PreAuthorize("@ss.hasPermission('saas:iot:instance:delete')")
    public CommonResult<Boolean> deleteInstance(@RequestParam("id") Long id,
                                                @RequestParam(value = "force", required = false) Boolean force) {
        if (Boolean.TRUE.equals(force)) {
            haInstanceService.deleteInstanceForce(id);
        } else {
            haInstanceService.deleteInstance(id);
        }
        return success(true);
    }

    @PostMapping("/{id}/test")
    @Operation(summary = "测试连接", description = "探活并回填版本；连不上返回 success=false 并已落库 last_error")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:instance:test')")
    public CommonResult<HaInstanceTestRespVO> testConnection(@PathVariable("id") Long id) {
        return success(haInstanceService.testConnection(id));
    }

    @PostMapping("/health-check")
    @Operation(summary = "健康检查", description = "逐个测试全部实例，结果落库")
    @PreAuthorize("@ss.hasPermission('saas:iot:instance:health')")
    public CommonResult<List<HaInstanceTestRespVO>> healthCheck() {
        return success(haInstanceService.healthCheck());
    }

    @PostMapping("/{id}/frp-config")
    @Operation(summary = "生成 frp 配置", description = "生成 frpc 客户端配置，存进 frp_config 并返回配置文本")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:instance:frp')")
    public CommonResult<HaInstanceRespVO> generateFrpConfig(@PathVariable("id") Long id,
                                                           @Valid @RequestBody FrpConfigReqVO reqVO) {
        return success(haInstanceService.generateFrpConfig(id, reqVO));
    }

    private static Long parseId(String id) {
        if (id == null || id.isBlank()) {
            throw invalidParamException("id 不能为空");
        }
        try {
            return Long.valueOf(id.trim());
        } catch (NumberFormatException e) {
            throw invalidParamException("id 必须是数字");
        }
    }

}
