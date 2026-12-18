package cn.iocoder.yudao.module.saas.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareCreateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareRespVO;
import cn.iocoder.yudao.module.saas.service.plan.PlanShareService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 方案客户分享")
@RestController
@RequestMapping("/saas/plan/share")
@Validated
public class PlanShareController {

    @Resource
    private PlanShareService planShareService;

    @PostMapping("/create")
    @Operation(summary = "生成分享链接",
            description = "同一方案可生成多条（有效期互不影响）。演示模式下即使请求 allowDevice=true 也会被强制关掉")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<PlanShareRespVO> create(@Valid @RequestBody PlanShareCreateReqVO reqVO) {
        return success(planShareService.create(reqVO));
    }

    @GetMapping("/list")
    @Operation(summary = "方案下的分享记录（含已撤销，便于追溯）")
    @Parameter(name = "planId", description = "方案编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<List<PlanShareRespVO>> list(@RequestParam("planId") Long planId) {
        return success(planShareService.listByPlanId(planId));
    }

    @DeleteMapping("/revoke")
    @Operation(summary = "撤销分享", description = "链接立刻失效，记录保留可追溯")
    @Parameter(name = "id", description = "分享记录编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> revoke(@RequestParam("id") Long id) {
        planShareService.revoke(id);
        return success(true);
    }
}
