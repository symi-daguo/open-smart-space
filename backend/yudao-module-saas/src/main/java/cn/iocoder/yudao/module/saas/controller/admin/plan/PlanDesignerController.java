/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerImportReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerImportRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanFloorplanRenderReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSceneRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanFloorplanSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemAddReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemControlReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemControlRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanWallSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanOpeningSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanFloorplanVariantRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemBindDeviceReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemPositionSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemStyleReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanRoomShapeSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSnapshotSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSnapshotSaveRespVO;
import cn.iocoder.yudao.module.saas.service.plan.PlanDesignerService;
import cn.iocoder.yudao.module.saas.service.plan.PlanSnapshotService;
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
 * 管理后台 - 方案设计器（户型图 + 房间轮廓 + 点位坐标）
 *
 * 权限点只有两个，复用方案模块已有的：
 *   saas:plan:query  → 读设计器
 *   saas:plan:update → 改设计器（图、轮廓、点位都算"改方案"）
 * 不新造 saas:plan:designer:* —— 菜单里没有对应按钮行，前后端权限串会立刻对不上。
 *
 * 单独一个 Controller 而不是往 PlanController 里加：
 * PlanController 的端点都是"整单"语义（create/update 会删除重建房间与明细），
 * 设计器是"单点局部更新"，两套语义混在一个类里，新人很容易在设计器里调错成 updatePlan。
 */
@Tag(name = "管理后台 - 方案设计器")
@RestController
@RequestMapping("/saas/plan/designer")
@Validated
public class PlanDesignerController {

    @Resource
    private PlanDesignerService planDesignerService;

    @Resource
    private PlanSnapshotService planSnapshotService;

    @GetMapping("/get")
    @Operation(summary = "获得设计器数据",
            description = "一次返回方案头 + 每张户型图（含房间轮廓与点位）+ 未放置的房间/点位。只读聚合。")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PlanDesignerRespVO> getDesignerData(@RequestParam("planId") Long planId) {
        return success(planDesignerService.getDesignerData(planId));
    }

    @PutMapping("/snapshot")
    @Operation(summary = "整层事务快照保存",
            description = "乐观锁校验 expectedRevision 后增量 upsert 户型图/房间/墙/门窗/点位并显式删除；版本冲突返回 409。")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<PlanSnapshotSaveRespVO> saveSnapshot(@Valid @RequestBody PlanSnapshotSaveReqVO reqVO) {
        return success(planSnapshotService.saveSnapshot(reqVO));
    }

    @PostMapping("/floorplan/save")
    @Operation(summary = "新增或修改户型图", description = "id 为空即新增；已存在时不允许把图搬到别的方案")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Long> saveFloorplan(@Valid @RequestBody PlanFloorplanSaveReqVO reqVO) {
        return success(planDesignerService.saveFloorplan(reqVO));
    }

    @DeleteMapping("/floorplan/delete")
    @Operation(summary = "删除户型图", description = "图上还有房间时拒绝，错误信息里会带房间数")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> deleteFloorplan(@RequestParam("id") Long id) {
        planDesignerService.deleteFloorplan(id);
        return success(true);
    }

    @PutMapping("/room/shape")
    @Operation(summary = "保存房间轮廓", description = "id 为空表示在画布上新建房间；矩形传 rect*，多边形传 polygon")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Long> saveRoomShape(@Valid @RequestBody PlanRoomShapeSaveReqVO reqVO) {
        return success(planDesignerService.saveRoomShape(reqVO));
    }

    @DeleteMapping("/room/delete")
    @Operation(summary = "删除房间", description = "房间内还有点位时拒绝")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> deleteRoom(@RequestParam("id") Long id) {
        planDesignerService.deleteRoom(id);
        return success(true);
    }

    @GetMapping("/scenes")
    @Operation(summary = "方案可播放的场景",
            description = "场景模板库按「房间名 + 设备域」现场解析到本方案的点位上；演示页用")
    @Parameter(name = "planId", description = "方案编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<List<PlanSceneRespVO>> getPlanScenes(@RequestParam("planId") Long planId) {
        return success(planDesignerService.getPlanScenes(planId));
    }

    @PutMapping("/floorplan/render-images")
    @Operation(summary = "保存装修效果图",
            description = "只换浅色/深色两张效果图，不动底图、房间、点位；传空表示清空")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> saveRenderImages(@Valid @RequestBody PlanFloorplanRenderReqVO reqVO) {
        planDesignerService.saveRenderImages(reqVO);
        return success(true);
    }

    @PutMapping("/item/position")
    @Operation(summary = "保存单个点位坐标",
            description = "拖拽结束立刻调，不要等整页保存 —— 整页保存失败会把用户摆好的点位全丢掉")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> saveItemPosition(@Valid @RequestBody PlanItemPositionSaveReqVO reqVO) {
        planDesignerService.saveItemPosition(reqVO);
        return success(true);
    }

    // ==================== 户型图风格变体 ====================

    @PostMapping("/floorplan/variant/generate")
    @Operation(summary = "生成户型图风格变体",
            description = "服务端滤镜生成，不依赖外部生图账号；style 传 all 一次出全部风格")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<List<PlanFloorplanVariantRespVO>> generateVariants(
            @RequestParam("floorplanId") Long floorplanId,
            @RequestParam(value = "style", defaultValue = "all") String style) {
        return success(planDesignerService.generateVariants(floorplanId, style));
    }

    @GetMapping("/floorplan/variant/list")
    @Operation(summary = "列出户型图的全部风格变体")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<List<PlanFloorplanVariantRespVO>> listVariants(
            @RequestParam("floorplanId") Long floorplanId) {
        return success(planDesignerService.listVariants(floorplanId));
    }

    @PutMapping("/floorplan/variant/apply")
    @Operation(summary = "应用某个风格为当前底图", description = "只换底图 URL，房间与点位坐标不动")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> applyVariant(@RequestParam("floorplanId") Long floorplanId,
                                              @RequestParam("variantId") Long variantId) {
        planDesignerService.applyVariant(floorplanId, variantId);
        return success(true);
    }

    // ==================== 墙体 / 门窗 / 比例尺 ====================

    @PutMapping("/item/control")
    @Operation(summary = "控制点位设备",
            description = "HA 是可选能力：绑了实体走真实下发，没绑则写本地状态（虚拟设备）。"
                    + "失败原因放在 message 里返回，不抛异常（令牌过期 / 设备离线需要让用户看见）")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<PlanItemControlRespVO> controlItem(@Valid @RequestBody PlanItemControlReqVO reqVO) {
        return success(planDesignerService.controlItem(reqVO));
    }

    @PostMapping("/wall/save")
    @Operation(summary = "新增或修改墙段", description = "id 为空即新增；两点重合会被拒绝")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Long> saveWall(@Valid @RequestBody PlanWallSaveReqVO reqVO) {
        return success(planDesignerService.saveWall(reqVO));
    }

    @DeleteMapping("/wall/delete")
    @Operation(summary = "删除墙段", description = "连带删除它上面的门窗开口")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> deleteWall(@RequestParam("id") Long id) {
        planDesignerService.deleteWall(id);
        return success(true);
    }

    @PostMapping("/opening/save")
    @Operation(summary = "新增或修改门窗开口", description = "offsetRatio 是沿墙段的位置 0~1")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Long> saveOpening(@Valid @RequestBody PlanOpeningSaveReqVO reqVO) {
        return success(planDesignerService.saveOpening(reqVO));
    }

    @DeleteMapping("/opening/delete")
    @Operation(summary = "删除门窗开口")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> deleteOpening(@RequestParam("id") Long id) {
        planDesignerService.deleteOpening(id);
        return success(true);
    }

    @PutMapping("/item/style")
    @Operation(summary = "保存点位外观", description = "图标与尺寸；不传的字段保持原值")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> saveItemStyle(@Valid @RequestBody PlanItemStyleReqVO reqVO) {
        planDesignerService.saveItemStyle(reqVO.getItemId(), reqVO.getIconKey(), reqVO.getPointSize());
        return success(true);
    }

    @PutMapping("/item/bind-device")
    @Operation(summary = "点位绑定 / 解绑真实设备",
            description = "deviceId 传 null 表示解绑。绑定后画布上该点位会显示真实设备状态")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> bindItemDevice(@Valid @RequestBody PlanItemBindDeviceReqVO reqVO) {
        planDesignerService.bindItemDevice(reqVO.getItemId(), reqVO.getDeviceId());
        return success(true);
    }

    @PutMapping("/item/positions")
    @Operation(summary = "批量保存点位坐标", description = "整页保存用；任一条不属于同一方案则整批拒绝")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> batchSavePositions(
            @Valid @RequestBody List<@Valid PlanItemPositionSaveReqVO> items) {
        planDesignerService.batchSavePositions(items);
        return success(true);
    }

    @PostMapping("/item/add")
    @Operation(summary = "从产品面板放置点位",
            description = "一次创建明细 + 写坐标，价格按方案折扣计算且不得击穿最低零售价")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Long> addPoint(@Valid @RequestBody PlanItemAddReqVO reqVO) {
        return success(planDesignerService.addPoint(reqVO));
    }

    @DeleteMapping("/item/delete")
    @Operation(summary = "删除点位", description = "物理删除明细行，与方案删除时删明细的口径一致")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<Boolean> deleteItem(@RequestParam("id") Long id) {
        planDesignerService.deleteItem(id);
        return success(true);
    }

    // ==================== 外部设计器 JSON 导入 ====================

    @PostMapping("/import-designer-json")
    @Operation(summary = "导外部户型设计器方案 JSON",
            description = "解析 house-plan-designer 导出的 v2 JSON，写入当前方案的房间与点位；"
                    + "点位按类型匹配产品库，匹配不上的跳过并记警告")
    @PreAuthorize("@ss.hasPermission('saas:plan:update')")
    public CommonResult<PlanDesignerImportRespVO> importDesignerJson(@Valid @RequestBody PlanDesignerImportReqVO reqVO) {
        return success(planDesignerService.importDesignerJson(reqVO));
    }
}
