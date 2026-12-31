/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentApplyRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentDocReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentInspectRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentSchemaRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentShareReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentShareRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentValidateRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent.PlanAgentVerifyRespVO;
import cn.iocoder.yudao.module.saas.service.plan.PlanAgentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 方案 Agent API
 *
 * <p>与 {@link PlanDesignerController} 的分工：
 * 设计器是「人点一下存一个字段」的 55 个细粒度接口；这里是「一次交付整套设计」的 6 个接口。
 * 两套接口写的是同一批表（plan_main / plan_floorplan / plan_room / plan_wall / plan_opening / plan_item），
 * 所以权限点完全复用，不新造 {@code saas:plan:agent:*}：
 * <ul>
 *   <li>读（schema / validate / inspect / verify）→ {@code saas:plan:query}</li>
 *   <li>写（apply / share）→ {@code saas:plan:update}</li>
 * </ul>
 * 菜单里没有新按钮行，新造权限串会立刻与前后端权限配置对不上。
 *
 * <p><b>和 Agent 网关的关系</b>：本类是给人/后台调试用的 REST 面（后台登录态 + 权限点）；
 * 机器人走 {@code /saas/agent/gateway/invoke} 上的 {@code plan.design.*} 5 个工具
 * （{@code service/agent/gateway/handler/PlanDesign*Tool}）。两套入口共用
 * {@link PlanAgentService}，业务语义只有一份；区别只在鉴权、审计与授权模型。
 *
 * <p>validate 虽然是 POST，但**没有写操作**，所以按读权限处理 —— 让只有查询权的账号也能自检，
 * 不必为了跑一次校验去勾选编辑权限。
 */
@Tag(name = "管理后台 - 方案 Agent API")
@RestController
@RequestMapping("/saas/plan/agent")
@Validated
public class PlanAgentController {

    @Resource
    private PlanAgentService planAgentService;

    @GetMapping("/schema")
    @Operation(summary = "能力自描述",
            description = "返回文档版本、枚举取值、每个字段的类型/单位/必填、可直接跑通的示例与单次上限。"
                    + "Agent 读这一个响应就能写出合法文档，不需要看源码。")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PlanAgentSchemaRespVO> schema() {
        return success(planAgentService.schema());
    }

    @PostMapping("/validate")
    @Operation(summary = "校验设计文档（只校验不落库）",
            description = "返回带 JSON 路径的 issue 列表（ERROR / WARN）与统计。"
                    + "ok = 没有任何 ERROR。本接口零写操作，可反复调用。")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PlanAgentValidateRespVO> validate(@Valid @RequestBody PlanAgentDocReqVO reqVO) {
        return success(planAgentService.validate(reqVO));
    }

    @PostMapping("/apply")
    @Operation(summary = "一次交付整套设计",
            description = "事务内写完 plan / floorplan / rooms / walls / openings / items；"
                    + "mode=create 新建、replace 按 planNo 整方案替换、merge 按 key 合并。"
                    + "返回 planId / floorplanId / idMap 与落库后的 self-check。")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<PlanAgentApplyRespVO> apply(@Valid @RequestBody PlanAgentDocReqVO reqVO) {
        return success(planAgentService.apply(reqVO));
    }

    @GetMapping("/inspect")
    @Operation(summary = "反向导出设计文档",
            description = "把库里现有方案读成与 apply 入参同构的文档（key 用 room-{id} / wall-{id} / item-{id}）。"
                    + "只读，可用于 inspect → 修改 → apply(mode=replace) 的增量修订与 round-trip 对比。")
    @Parameter(name = "planId", description = "方案编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PlanAgentInspectRespVO> inspect(@RequestParam("planId") Long planId) {
        return success(planAgentService.inspect(planId));
    }

    @PostMapping("/share")
    @Operation(summary = "生成客户分享链接",
            description = "复用方案分享服务；返回 viewer / deck / pptx 三条链接。"
                    + "未配置 yudao.web-url 时前两条为相对路径，并在 warning 里提示。")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<PlanAgentShareRespVO> share(@Valid @RequestBody PlanAgentShareReqVO reqVO) {
        return success(planAgentService.share(reqVO));
    }

    @GetMapping("/verify")
    @Operation(summary = "端到端自检",
            description = "交付后确认「真的成了」：方案存在、底图可用、数量与期望一致、房间不越界、"
                    + "产品/设备有效、点位已放置、分享 token 能取到数据且价格已按开关剥离、没有孤儿行。"
                    + "ok = 没有任何 FAIL。")
    @Parameter(name = "planId", description = "方案编号", required = true)
    @Parameter(name = "token", description = "分享 token；传了才做 share.resolves 检查")
    @Parameter(name = "expectRooms", description = "期望房间数；不传则只报实际值并给 WARN")
    @Parameter(name = "expectWalls", description = "期望墙段数；不传则只报实际值并给 WARN")
    @Parameter(name = "expectItems", description = "期望点位数；不传则只报实际值并给 WARN")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PlanAgentVerifyRespVO> verify(
            @RequestParam("planId") Long planId,
            @RequestParam(value = "token", required = false) String token,
            @RequestParam(value = "expectRooms", required = false) Integer expectRooms,
            @RequestParam(value = "expectWalls", required = false) Integer expectWalls,
            @RequestParam(value = "expectItems", required = false) Integer expectItems) {
        return success(planAgentService.verify(planId, token, expectRooms, expectWalls, expectItems));
    }
}
