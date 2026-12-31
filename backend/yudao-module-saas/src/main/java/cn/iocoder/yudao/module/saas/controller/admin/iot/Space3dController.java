/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceBindingProposeResultVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceBindingRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceBindingSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpacePackagePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpacePackageRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceSceneActivateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceSceneActivateRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceSceneBindReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceSceneRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceTransformRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpaceTransformSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpacePackageDO;
import cn.iocoder.yudao.module.saas.service.iot.SpaceBindingService;
import cn.iocoder.yudao.module.saas.service.iot.SpacePackageService;
import cn.iocoder.yudao.module.saas.service.iot.SpaceSceneService;
import cn.iocoder.yudao.module.saas.service.iot.SpaceTransformService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 3D 空间包管理后台接口（spec §5）
 *
 * 路径前缀 /saas/iot/space3d；REST 权限码 saas:iot:space3d:*。
 */
@Tag(name = "管理后台 - 3D 空间包")
@RestController
@RequestMapping("/saas/iot/space3d")
@Validated
public class Space3dController {

    @Resource
    private SpacePackageService packageService;
    @Resource
    private SpaceBindingService bindingService;
    @Resource
    private SpaceTransformService transformService;
    @Resource
    private SpaceSceneService sceneService;

    // ==================== 空间包 CRUD / 导入 / 导出 / 资产下载 ====================

    @PostMapping("/package/import")
    @Operation(summary = "导入空间包", description = "ZIP 安全校验 → manifest 校验 → 资产白名单 → 校验和对账 → 落盘入库；重复导入同版本且校验和一致时复用既有记录")
    @PreAuthorize("@ss.hasPermission('saas:iot:space3d:import')")
    public CommonResult<SpacePackageRespVO> importPackage(
            @Parameter(name = "file", description = "空间包 ZIP", required = true) @RequestParam("file") MultipartFile file,
            @Parameter(name = "projectId", description = "关联项目编号") @RequestParam(value = "projectId", required = false) Long projectId,
            @Parameter(name = "instanceId", description = "HA 实例编号") @RequestParam(value = "instanceId", required = false) Long instanceId,
            @Parameter(name = "remark", description = "备注") @RequestParam(value = "remark", required = false) String remark) {
        SpacePackageDO pkg = packageService.importPackage(instanceId, projectId, remark, file);
        return success(packageService.buildDetail(pkg));
    }

    @GetMapping("/package/page")
    @Operation(summary = "获得空间包分页")
    @PreAuthorize("@ss.hasPermission('saas:iot:space3d:query')")
    public CommonResult<PageResult<SpacePackageRespVO>> getPackagePage(@Valid SpacePackagePageReqVO reqVO) {
        PageResult<SpacePackageDO> page = packageService.getPackagePage(reqVO, reqVO.getKeyword(), reqVO.getProjectId());
        List<SpacePackageRespVO> voList = page.getList().stream().map(this::toRespVO).toList();
        return success(new PageResult<>(voList, page.getTotal()));
    }

    @GetMapping("/package/get")
    @Operation(summary = "获得空间包详情", description = "返回 manifest、合并绑定 / 变换后的对象清单与场景清单")
    @PreAuthorize("@ss.hasPermission('saas:iot:space3d:query')")
    public CommonResult<SpacePackageRespVO> getPackage(@Parameter(name = "id", description = "空间包编号", required = true)
                                                       @RequestParam("id") Long id) {
        return success(packageService.buildDetail(packageService.getPackage(id)));
    }

    @DeleteMapping("/package/delete")
    @Operation(summary = "删除空间包", description = "存在绑定 / 变换 / 场景记录时拒绝；删除落盘目录并清库")
    @PreAuthorize("@ss.hasPermission('saas:iot:space3d:delete')")
    public CommonResult<Boolean> deletePackage(@Parameter(name = "id", description = "空间包编号", required = true)
                                              @RequestParam("id") Long id) {
        packageService.deletePackage(id);
        return success(Boolean.TRUE);
    }

    @GetMapping("/package/export")
    @Operation(summary = "导出空间包", description = "回写变换覆盖 → 重算校验和 → 重新打包 ZIP；X-Bundle-Sha256 响应头回传包校验和")
    @PreAuthorize("@ss.hasPermission('saas:iot:space3d:export')")
    public ResponseEntity<byte[]> exportPackage(@Parameter(name = "id", description = "空间包编号", required = true)
                                                @RequestParam("id") Long id) {
        SpacePackageService.ExportBundle bundle = packageService.exportPackage(id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + URLEncoder.encode(bundle.fileName(), StandardCharsets.UTF_8) + "\"")
                .header("X-Bundle-Sha256", bundle.sha256() == null ? "" : bundle.sha256())
                .body(bundle.bytes());
    }

    @GetMapping("/package/asset")
    @Operation(summary = "下载包内资产文件", description = "Content-Type 按扩展名；nosniff；inline 内联展示；私有缓存 300 秒")
    @PreAuthorize("@ss.hasPermission('saas:iot:space3d:query')")
    public ResponseEntity<byte[]> downloadAsset(
            @Parameter(name = "packageId", description = "空间包编号", required = true) @RequestParam("packageId") Long packageId,
            @Parameter(name = "path", description = "包内相对路径", required = true) @RequestParam("path") String path) {
        byte[] bytes = packageService.readAsset(packageId, path);
        String fileName = path.substring(path.lastIndexOf('/') + 1);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType(path)))
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\""
                        + URLEncoder.encode(fileName, StandardCharsets.UTF_8) + "\"")
                .cacheControl(org.springframework.http.CacheControl.maxAge(java.time.Duration.ofSeconds(300)).cachePrivate())
                .body(bytes);
    }

    // ==================== 对象绑定 ====================

    @GetMapping("/binding/propose")
    @Operation(summary = "绑定提案", description = "按包内对象生成候选设备，附匹配置信度与差距说明")
    @PreAuthorize("@ss.hasPermission('saas:iot:space3d:binding')")
    public CommonResult<SpaceBindingProposeResultVO> propose(
            @Parameter(name = "packageId", description = "空间包编号", required = true) @RequestParam("packageId") Long packageId,
            @Parameter(name = "instanceId", description = "HA 实例编号（不传则全实例候选）") @RequestParam(value = "instanceId", required = false) Long instanceId,
            @Parameter(name = "minConfidence", description = "最低置信度，默认 0.5") @RequestParam(value = "minConfidence", required = false) BigDecimal minConfidence,
            @Parameter(name = "objectIds", description = "对象标识列表，逗号分隔；不传为包内全部对象") @RequestParam(value = "objectIds", required = false) String objectIds) {
        List<String> objectIdList = objectIds == null || objectIds.isBlank() ? null
                : Arrays.stream(objectIds.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        return success(bindingService.propose(packageId, instanceId, minConfidence, objectIdList));
    }

    @PutMapping("/object/binding")
    @Operation(summary = "保存对象绑定", description = "upsert 绑定；域不匹配 / 版本冲突抛业务异常；deviceId 与 entityId 均空时解绑")
    @PreAuthorize("@ss.hasPermission('saas:iot:space3d:binding')")
    public CommonResult<SpaceBindingRespVO> saveBinding(@Valid @RequestBody SpaceBindingSaveReqVO reqVO) {
        return success(bindingService.saveBinding(reqVO));
    }

    // ==================== 对象变换覆盖 ====================

    @PutMapping("/object/transform")
    @Operation(summary = "保存对象变换覆盖", description = "upsert 位姿 / 缩放覆盖；未覆盖项从 manifest 动态计算")
    @PreAuthorize("@ss.hasPermission('saas:iot:space3d:transform')")
    public CommonResult<SpaceTransformRespVO> saveTransform(@Valid @RequestBody SpaceTransformSaveReqVO reqVO) {
        return success(transformService.upsert(reqVO));
    }

    // ==================== 场景绑定 / 激活 ====================

    @GetMapping("/scene/list")
    @Operation(summary = "获得包内场景列表", description = "manifest 场景与已存绑定行合并返回")
    @PreAuthorize("@ss.hasPermission('saas:iot:space3d:query')")
    public CommonResult<List<SpaceSceneRespVO>> listScenes(
            @Parameter(name = "packageId", description = "空间包编号", required = true) @RequestParam("packageId") Long packageId) {
        return success(sceneService.listScenes(packageId));
    }

    @PutMapping("/scene/binding")
    @Operation(summary = "绑定场景", description = "绑本地场景 sceneId 或原生实体 nativeEntityId；两者均空表示解绑")
    @PreAuthorize("@ss.hasPermission('saas:iot:space3d:scene')")
    public CommonResult<SpaceSceneRespVO> bindScene(@Valid @RequestBody SpaceSceneBindReqVO reqVO) {
        return success(sceneService.bindScene(reqVO));
    }

    @PostMapping("/scene/activate")
    @Operation(summary = "激活场景", description = "原生场景调 HA 场景服务；派生通道按 manifest 动作逐条下发；虚拟实例拒绝执行；dryRun 只校验不下发")
    @PreAuthorize("@ss.hasPermission('saas:iot:space3d:scene')")
    public CommonResult<SpaceSceneActivateRespVO> activateScene(@Valid @RequestBody SpaceSceneActivateReqVO reqVO) {
        return success(sceneService.activateScene(reqVO.getPackageId(), reqVO.getSceneKey(),
                reqVO.getInstanceId(), reqVO.getDryRun()));
    }

    // ==================== DO → VO ====================

    private SpacePackageRespVO toRespVO(SpacePackageDO pkg) {
        SpacePackageRespVO resp = new SpacePackageRespVO();
        resp.setId(pkg.getId());
        resp.setInstanceId(pkg.getInstanceId());
        resp.setProjectId(pkg.getProjectId());
        resp.setPackageKey(pkg.getPackageId());
        resp.setVersion(pkg.getVersion());
        resp.setSchemaVersion(pkg.getSchemaVersion());
        resp.setKind(pkg.getKind());
        resp.setTitle(pkg.getTitle());
        resp.setUnits(pkg.getUnits());
        resp.setCoordinateSystem(pkg.getCoordinateSystem());
        resp.setScaleMode(pkg.getScaleMode());
        resp.setMinHaVersion(pkg.getMinHaVersion());
        resp.setBundleSha256(pkg.getBundleSha256());
        resp.setBundleBytes(pkg.getBundleBytes());
        resp.setFileCount(pkg.getFileCount());
        resp.setStats(JsonUtils.parseMap(pkg.getStatsJson()));
        resp.setStatus(pkg.getStatus());
        resp.setRevision(pkg.getRevision());
        resp.setImportedAt(pkg.getImportedAt());
        resp.setRemark(pkg.getRemark());
        return resp;
    }

    private static String contentType(String path) {
        String ext = path.contains(".") ? path.substring(path.lastIndexOf('.') + 1).toLowerCase() : "";
        return switch (ext) {
            case "glb" -> "model/gltf-binary";
            case "gltf" -> "model/gltf+json";
            case "bin" -> "application/octet-stream";
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            case "webp" -> "image/webp";
            case "md" -> "text/markdown; charset=UTF-8";
            case "json" -> "application/json; charset=UTF-8";
            case "txt" -> "text/plain; charset=UTF-8";
            default -> "application/octet-stream";
        };
    }
}
