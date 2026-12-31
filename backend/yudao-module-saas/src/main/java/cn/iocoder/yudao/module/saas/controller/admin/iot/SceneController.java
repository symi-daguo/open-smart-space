/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DispatchReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.ScenePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.ScenePreviewReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SceneRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SceneSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SceneTriggerCheckRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SceneDO;
import cn.iocoder.yudao.module.saas.service.iot.DispatchService;
import cn.iocoder.yudao.module.saas.service.iot.SceneService;
import cn.iocoder.yudao.module.saas.service.iot.SceneTriggerService;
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
 * 场景模板 Controller
 *
 * 注意 /dispatch 虽然挂在 scene 路径下（语义上是「把这个场景发下去」），
 * 实际执行与落库都由 DispatchService 负责，下发记录本身的查询/重试在 DispatchController。
 */
@Tag(name = "管理后台 - IoT 场景模板")
@RestController
@RequestMapping("/saas/iot/scene")
@Validated
public class SceneController {

    @Resource
    private SceneService sceneService;
    @Resource
    private DispatchService dispatchService;
    @Resource
    private SceneTriggerService sceneTriggerService;

    @PostMapping("/create")
    @Operation(summary = "创建场景", description = "创建后为草稿状态，需再调用发布接口")
    @PreAuthorize("@ss.hasPermission('saas:iot:scene:create')")
    public CommonResult<Long> createScene(@Valid @RequestBody SceneSaveReqVO createReqVO) {
        return success(sceneService.createScene(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改场景")
    @PreAuthorize("@ss.hasPermission('saas:iot:scene:update')")
    public CommonResult<Boolean> updateScene(@Valid @RequestBody SceneSaveReqVO updateReqVO) {
        sceneService.updateScene(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除场景", description = "只有草稿能删；已发布/已停用请走停用，保留审计线索")
    @Parameter(name = "id", description = "场景编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:scene:delete')")
    public CommonResult<Boolean> deleteScene(@RequestParam("id") Long id) {
        sceneService.deleteScene(id);
        return success(true);
    }

    @PutMapping("/publish")
    @Operation(summary = "发布场景", description = "草稿 → 已发布；已停用也可以重新发布")
    @Parameter(name = "id", description = "场景编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:scene:publish')")
    public CommonResult<Boolean> publishScene(@RequestParam("id") Long id) {
        sceneService.publishScene(id);
        return success(true);
    }

    @PutMapping("/disable")
    @Operation(summary = "停用场景", description = "已发布 → 已停用；停用后不能再下发，但历史下发记录保留")
    @Parameter(name = "id", description = "场景编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:scene:disable')")
    public CommonResult<Boolean> disableScene(@RequestParam("id") Long id) {
        sceneService.disableScene(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得场景详情")
    @Parameter(name = "id", description = "场景编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:scene:query')")
    public CommonResult<SceneRespVO> getScene(@RequestParam("id") Long id) {
        SceneDO scene = sceneService.getScene(id);
        return success(sceneService.buildRespVO(scene));
    }

    @GetMapping("/page")
    @Operation(summary = "获得场景分页")
    @PreAuthorize("@ss.hasPermission('saas:iot:scene:query')")
    public CommonResult<PageResult<SceneRespVO>> getScenePage(@Valid ScenePageReqVO pageReqVO) {
        PageResult<SceneDO> page = sceneService.getScenePage(pageReqVO);
        PageResult<SceneRespVO> voPage = BeanUtils.toBean(page, SceneRespVO.class);
        // actionCount 不是表字段，按行从 definition 里数出来
        voPage.getList().forEach(sceneService::fillActionCount);
        return success(voPage);
    }

    @GetMapping("/preview")
    @Operation(summary = "场景预览", description = "把变量替换后的实际下发内容返回，不执行、不落库")
    @PreAuthorize("@ss.hasPermission('saas:iot:scene:preview')")
    public CommonResult<SceneRespVO> preview(@Valid ScenePreviewReqVO reqVO) {
        return success(sceneService.preview(reqVO));
    }

    @GetMapping("/statistics")
    @Operation(summary = "场景统计", description = "各分类场景数 + 近 7 天下发成功/失败数")
    @PreAuthorize("@ss.hasPermission('saas:iot:scene:statistics')")
    public CommonResult<SceneRespVO.StatisticsRespVO> getStatistics() {
        return success(sceneService.getStatistics());
    }

    @PostMapping("/dispatch")
    @Operation(summary = "下发场景", description = "串行执行，整体最长 60 秒；返回下发记录编号")
    @PreAuthorize("@ss.hasPermission('saas:iot:scene:dispatch')")
    public CommonResult<Long> dispatch(@Valid @RequestBody DispatchReqVO reqVO) {
        return success(dispatchService.dispatch(reqVO));
    }

    /**
     * 立即跑一次触发条件判断
     *
     * 存在的意义：定时任务是 30 秒一轮的，排查「为什么没自动触发」时不能让人干等。
     * 这个接口返回的是**和定时任务同一套代码**的结论（同一个 evaluate），
     * 因此也能用来验证阈值 / forSeconds / 冷却是否配得对。
     *
     * 权限用 dispatch 而不是 preview：fire=true 时会真的把命令发给 HA，
     * 只读账号不该通过「自检」绕开下发权限。
     */
    @PostMapping("/{id}/trigger-check")
    @Operation(summary = "立即检查场景触发条件",
            description = "同步跑一次判断并返回是否满足与原因；fire=true 时条件成立会真的下发（含实例授权校验）")
    @Parameter(name = "id", description = "场景编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:scene:dispatch')")
    public CommonResult<SceneTriggerCheckRespVO> triggerCheck(
            @PathVariable("id") Long id,
            @RequestParam(value = "fire", required = false, defaultValue = "false") Boolean fire) {
        return success(sceneTriggerService.check(id, Boolean.TRUE.equals(fire)));
    }

}
