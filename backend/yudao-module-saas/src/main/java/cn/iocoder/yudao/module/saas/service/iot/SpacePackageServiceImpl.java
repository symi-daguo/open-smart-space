/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d.SpacePackageRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpaceObjectBindingDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpaceObjectTransformDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpacePackageDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpaceSceneBindingDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.SpaceObjectBindingMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.SpaceObjectTransformMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.SpacePackageMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.SpaceSceneBindingMapper;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.*;

/**
 * 3D 空间包服务实现（spec §2.3 / §3 / §4）
 *
 * 校验顺序：空包 → 上传大小 → 条目数 / 解压大小 / 安全条目 → 顶层目录剥离 →
 * manifest schema → 资产白名单 → 校验和对账 → 同版本冲突 → 落盘入库。
 * 落盘走 staging 目录 + 原子 rename，包二进制不写进数据库。
 */
@Slf4j
@Service
public class SpacePackageServiceImpl implements SpacePackageService {

    /** 上传 ZIP 上限：64MB */
    private static final long MAX_UPLOAD_BYTES = 64L * 1024 * 1024;
    /** 单包条目数上限 */
    private static final int MAX_ENTRY_COUNT = 3000;
    /** 解压后总字节上限：300MB */
    private static final long MAX_DECOMPRESSED_BYTES = 300L * 1024 * 1024;
    /** 单条目解压字节上限（防御 zip 炸弹） */
    private static final long MAX_ENTRY_BYTES = 80L * 1024 * 1024;

    /** 允许的资产扩展名（spec §3）；manifest.json / checksums.sha256 单独放行 */
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "glb", "gltf", "bin", "webp", "png", "jpg", "jpeg", "md", "json", "txt");

    private static final String MANIFEST_NAME = "manifest.json";
    private static final String CHECKSUMS_NAME = "checksums.sha256";

    /** 未配置 storage-root 时的默认本地目录（spec §2.3） */
    private static final String DEFAULT_STORAGE_ROOT = "/app/data/space-packages";

    private static final Pattern PACKAGE_ID_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9._-]*$");
    private static final Pattern VERSION_PATTERN = Pattern.compile("^\\d+\\.\\d+\\.\\d+([\\-+].+)?$");
    private static final Pattern OBJECT_ID_PATTERN = Pattern.compile("^obj_[a-z0-9_]+$");
    private static final Set<String> KINDS = Set.of("reference", "generated", "custom");
    private static final Set<String> SCALE_MODES = Set.of("display", "real");
    private static final Set<String> REQUIRED_TOP_FIELDS = Set.of(
            "schema_version", "package_id", "version", "kind", "title", "units", "coordinate_system",
            "scale_mode", "created_at", "stats", "rooms", "zones", "objects", "scenes", "assets", "docs");

    @Resource
    private SpacePackageMapper spacePackageMapper;
    @Resource
    private SpaceObjectBindingMapper bindingMapper;
    @Resource
    private SpaceObjectTransformMapper transformMapper;
    @Resource
    private SpaceSceneBindingMapper spaceSceneBindingMapper;
    @Resource
    private HaInstanceService haInstanceService;

    @Value("${saas.iot.space-package.storage-root:}")
    private String configuredStorageRoot;

    // ==================== 导入 ====================

    @Override
    public SpacePackageDO importPackage(Long instanceId, Long projectId, String remark, MultipartFile file) {
        // 1) 空包校验
        if (file == null || file.isEmpty()) {
            throw exception(SPACE_PACKAGE_EMPTY);
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            log.warn("[importPackage][读取上传包失败] {}", e.getMessage());
            throw exception(SPACE_PACKAGE_EMPTY);
        }
        // 2) 上传大小
        if (bytes.length > MAX_UPLOAD_BYTES) {
            throw exception(SPACE_PACKAGE_TOO_LARGE, "64MB");
        }

        // 2.5) 解析原始 ZIP 中央目录：提前拒绝符号链接、非法条目名、重复条目
        scanCentralDirectory(bytes);

        // 3) 解包：条目数 / 解压大小 / 安全条目校验
        Map<String, byte[]> entries = extractSafely(bytes);

        // 4) 剥离单一公共顶层目录；manifest 必须在根
        stripCommonTopLevel(entries);
        if (!entries.containsKey(MANIFEST_NAME)) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "缺少 manifest.json");
        }

        // 5) manifest 解析与 schema 校验
        JsonNode manifest = parseManifest(entries.get(MANIFEST_NAME));
        validateManifest(manifest, entries.keySet());

        // 6) 资产白名单
        assertAssetsAllowed(entries.keySet());

        // 7) 校验和对账（checksums.sha256 逐文件 SHA-256）
        verifyChecksums(entries);

        // 8) 同版本冲突：sha 一致复用既有记录，不一致拒绝
        String packageId = text(manifest, "package_id");
        String version = text(manifest, "version");
        String sha256 = sha256(bytes);
        SpacePackageDO existing = spacePackageMapper.selectByPackageIdAndVersion(packageId, version);
        if (existing != null) {
            if (sha256.equals(existing.getBundleSha256())) {
                return existing;
            }
            throw exception(SPACE_PACKAGE_VERSION_MISMATCH);
        }

        // 9) 实例存在性（实例可空，导入后仍可绑定）
        if (instanceId != null) {
            haInstanceService.validateInstanceExists(instanceId);
        }

        // 10) 组装入库记录
        SpacePackageDO pkg = new SpacePackageDO();
        pkg.setInstanceId(instanceId);
        pkg.setProjectId(projectId);
        pkg.setPackageId(packageId);
        pkg.setVersion(version);
        pkg.setSchemaVersion(text(manifest, "schema_version"));
        pkg.setKind(text(manifest, "kind"));
        pkg.setTitle(text(manifest, "title"));
        pkg.setUnits(text(manifest, "units"));
        pkg.setCoordinateSystem(text(manifest, "coordinate_system"));
        pkg.setScaleMode(text(manifest, "scale_mode"));
        pkg.setMinHaVersion(text(manifest, "min_ha_version"));
        pkg.setBundleSha256(sha256);
        pkg.setBundleBytes((long) bytes.length);
        pkg.setFileCount(entries.size());
        pkg.setStatsJson(JsonUtils.toJsonString(buildStats(manifest)));
        pkg.setManifestJson(JsonUtils.toJsonString(manifest));
        pkg.setStatus(1);
        pkg.setRevision(0);
        pkg.setImportedAt(LocalDateTime.now());
        pkg.setRemark(remark);
        spacePackageMapper.insert(pkg);

        // 11) 落盘：staging → 原子 rename 到最终目录
        storeEntries(pkg, entries);
        return pkg;
    }

    // ==================== 查询 / 删除 / 下载 / 导出 ====================

    @Override
    public SpacePackageDO getPackage(Long id) {
        SpacePackageDO pkg = spacePackageMapper.selectById(id);
        if (pkg == null) {
            throw exception(SPACE_PACKAGE_NOT_EXISTS);
        }
        return pkg;
    }

    @Override
    public SpacePackageDO getPackage(String packageKey, String version) {
        SpacePackageDO pkg = spacePackageMapper.selectByPackageIdAndVersion(packageKey, version);
        if (pkg == null) {
            throw exception(SPACE_PACKAGE_NOT_EXISTS);
        }
        return pkg;
    }

    @Override
    public PageResult<SpacePackageDO> getPackagePage(PageParam pageParam, String keyword, Long projectId) {
        return spacePackageMapper.selectPage(pageParam, keyword, projectId);
    }

    @Override
    public void deletePackage(Long id) {
        SpacePackageDO pkg = getPackage(id);
        long bindings = bindingMapper.countByPackageId(id);
        long transforms = transformMapper.countByPackageId(id);
        long scenes = spaceSceneBindingMapper.countByPackageId(id);
        if (bindings > 0 || transforms > 0 || scenes > 0) {
            throw exception(SPACE_PACKAGE_NOT_EMPTY);
        }
        deleteDirectory(resolvePackageDir(pkg));
        spacePackageMapper.deleteById(id);
    }

    @Override
    public byte[] readAsset(Long packageId, String relPath) {
        SpacePackageDO pkg = getPackage(packageId);
        if (!StringUtils.hasText(relPath)) {
            throw exception(SPACE_PACKAGE_ASSET_NOT_FOUND, relPath);
        }
        Path dir = resolvePackageDir(pkg);
        Path target = dir.resolve(relPath).normalize();
        if (!target.startsWith(dir) || !Files.isRegularFile(target)) {
            throw exception(SPACE_PACKAGE_ASSET_NOT_FOUND, relPath);
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException e) {
            log.warn("[readAsset][读取资产失败] packageId={} path={} {}", packageId, relPath, e.getMessage());
            throw exception(SPACE_PACKAGE_ASSET_NOT_FOUND, relPath);
        }
    }

    @Override
    public ExportBundle exportPackage(Long packageId) {
        SpacePackageDO pkg = getPackage(packageId);
        Path dir = resolvePackageDir(pkg);
        if (!Files.isDirectory(dir)) {
            throw exception(SPACE_PACKAGE_ASSET_NOT_FOUND, pkg.getPackageId());
        }

        // 1) 读盘全部文件，回写 transform 覆盖行到 manifest 副本
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (var stream = Files.walk(dir)) {
            stream.filter(Files::isRegularFile).forEach(file -> {
                String rel = dir.relativize(file).toString().replace('\\', '/');
                try {
                    entries.put(rel, Files.readAllBytes(file));
                } catch (IOException e) {
                    log.warn("[exportPackage][读取文件失败] {} {}", rel, e.getMessage());
                    throw exception(SPACE_PACKAGE_ASSET_NOT_FOUND, rel);
                }
            });
        } catch (IOException e) {
            throw exception(SPACE_PACKAGE_ASSET_NOT_FOUND, pkg.getPackageId());
        }

        JsonNode manifest = JsonUtils.parseTree(pkg.getManifestJson());
        applyTransformsToManifest(manifest, pkg.getId());
        entries.put(MANIFEST_NAME, JsonUtils.toJsonByte(manifest));

        // 2) 重算 checksums.sha256（除自身外全部文件，POSIX 路径字典序，LF）
        entries.put(CHECKSUMS_NAME, buildChecksums(entries));

        // 3) 二次校验条目路径安全
        for (String rel : entries.keySet()) {
            assertSafeEntryName(rel);
        }

        // 4) 打包：单顶层目录 {packageId}-{version}/，固定时间戳，deflate
        String topDir = pkg.getPackageId() + "-" + pkg.getVersion();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<String> relPaths = new ArrayList<>(entries.keySet());
        relPaths.sort(Comparator.naturalOrder());
        try (ZipOutputStream zos = new ZipOutputStream(out)) {
            for (String rel : relPaths) {
                String entryName = topDir + "/" + rel;
                ZipEntry entry = new ZipEntry(entryName);
                entry.setTime(946684800000L); // 2000-01-01 00:00:00 UTC
                zos.putNextEntry(entry);
                zos.write(entries.get(rel));
                zos.closeEntry();
            }
        } catch (IOException e) {
            log.warn("[exportPackage][打包失败] packageId={} {}", packageId, e.getMessage());
            throw exception(SPACE_PACKAGE_ASSET_NOT_FOUND, pkg.getPackageId());
        }

        byte[] zipBytes = out.toByteArray();
        String fileName = topDir + ".zip";
        return new ExportBundle(fileName, sha256(zipBytes), zipBytes);
    }

    @Override
    public SpacePackageRespVO buildDetail(SpacePackageDO pkg) {
        SpacePackageRespVO resp = toRespVO(pkg);
        JsonNode manifest = JsonUtils.parseTree(pkg.getManifestJson());
        resp.setManifest(JsonUtils.convertObject(manifest, Map.class));

        List<SpaceObjectBindingDO> bindings = bindingMapper.selectListByPackageId(pkg.getId());
        List<SpaceObjectTransformDO> transforms = transformMapper.selectListByPackageId(pkg.getId());
        Map<String, SpaceObjectBindingDO> bindingMap = new HashMap<>();
        bindings.forEach(b -> bindingMap.put(b.getObjectId(), b));
        Map<String, SpaceObjectTransformDO> transformMap = new HashMap<>();
        transforms.forEach(t -> transformMap.put(t.getObjectId(), t));

        List<Map<String, Object>> objectViews = new ArrayList<>();
        JsonNode objects = manifest.path("objects");
        if (objects.isArray()) {
            for (JsonNode object : objects) {
                objectViews.add(buildObjectView(pkg.getId(), object, bindingMap.get(text(object, "object_id")),
                        transformMap.get(text(object, "object_id"))));
            }
        }
        resp.setObjects(objectViews);

        List<SpaceSceneBindingDO> sceneRows = spaceSceneBindingMapper.selectListByPackageId(pkg.getId());
        Map<String, SpaceSceneBindingDO> sceneMap = new HashMap<>();
        sceneRows.forEach(s -> sceneMap.put(s.getSceneKey(), s));
        List<Map<String, Object>> sceneViews = new ArrayList<>();
        JsonNode scenes = manifest.path("scenes");
        if (scenes.isArray()) {
            for (JsonNode scene : scenes) {
                sceneViews.add(buildSceneView(scene, sceneMap.get(text(scene, "scene_key")), bindingMap));
            }
        }
        resp.setScenes(sceneViews);
        resp.setShell(buildShellInfo(manifest));
        resp.setHandoff(buildHandoffInfo(resp));
        return resp;
    }

    /**
     * 墙体/户型壳层摘要：告诉前端与 Agent 本次视口从哪里得到墙体。
     * 优先级：shell.glb > shell.walls > zones[].bounds 自动生成 > 无墙体数据。
     */
    private Map<String, Object> buildShellInfo(JsonNode manifest) {
        JsonNode shell = manifest.path("shell");
        boolean shellObj = shell.isObject();
        String mode = shellObj ? text(shell, "mode") : null;
        String glb = shellObj ? text(shell, "glb") : null;
        if (!StringUtils.hasText(glb) && shellObj) {
            glb = text(shell, "asset_ref");
        }
        int wallDefs = shellObj && shell.path("walls").isArray() ? shell.path("walls").size() : 0;
        double height = shellObj && shell.path("height_m").isNumber()
                ? shell.path("height_m").asDouble() : 2.8;
        double thickness = shellObj && shell.path("wall_thickness_m").isNumber()
                ? shell.path("wall_thickness_m").asDouble() : 0.1;

        int zonesWithBounds = 0;
        Set<String> zoneSegments = new LinkedHashSet<>();
        JsonNode zones = manifest.path("zones");
        if (zones.isArray()) {
            for (JsonNode zone : zones) {
                JsonNode bounds = zone.path("bounds");
                if (!(bounds.isObject() && bounds.path("x0").isNumber() && bounds.path("z0").isNumber()
                        && bounds.path("x1").isNumber() && bounds.path("z1").isNumber())) {
                    continue;
                }
                double x0 = bounds.path("x0").asDouble();
                double z0 = bounds.path("z0").asDouble();
                double x1 = bounds.path("x1").asDouble();
                double z1 = bounds.path("z1").asDouble();
                if (x1 <= x0 || z1 <= z0) {
                    continue;
                }
                zonesWithBounds++;
                addZoneEdge(zoneSegments, x0, z0, x1, z0);
                addZoneEdge(zoneSegments, x1, z0, x1, z1);
                addZoneEdge(zoneSegments, x1, z1, x0, z1);
                addZoneEdge(zoneSegments, x0, z1, x0, z0);
            }
        }

        String source;
        String label;
        int wallCount;
        String effectiveMode = mode == null ? "auto" : mode;
        if ("none".equals(effectiveMode)) {
            source = "none";
            label = "无墙体数据（仅对象标记与参考网格）";
            wallCount = 0;
        } else if ("glb".equals(effectiveMode) || ("auto".equals(effectiveMode) && StringUtils.hasText(glb))) {
            source = "shell_glb";
            label = "壳层 GLB";
            wallCount = 1;
        } else if ("walls".equals(effectiveMode) || ("auto".equals(effectiveMode) && wallDefs > 0)) {
            source = "shell_walls";
            label = "自定义墙段";
            wallCount = wallDefs;
        } else if ("zones".equals(effectiveMode) || "auto".equals(effectiveMode)) {
            if (zonesWithBounds > 0) {
                source = "zone_bounds";
                label = "按分区边界自动生成";
                wallCount = zoneSegments.size();
            } else {
                source = "none";
                label = "无墙体数据（仅对象标记与参考网格）";
                wallCount = 0;
            }
        } else {
            source = "none";
            label = "无墙体数据（仅对象标记与参考网格）";
            wallCount = 0;
        }

        Map<String, Object> info = new LinkedHashMap<>();
        info.put("source", source);
        info.put("label", label);
        info.put("mode", mode);
        info.put("zoneWithBounds", zonesWithBounds);
        info.put("wallCount", wallCount);
        info.put("heightM", height);
        info.put("thicknessM", thickness);
        info.put("glb", StringUtils.hasText(glb) ? glb : null);
        return info;
    }

    private void addZoneEdge(Set<String> segments, double ax, double az, double bx, double bz) {
        String a = String.format("%.2f,%.2f", ax, az);
        String b = String.format("%.2f,%.2f", bx, bz);
        segments.add(a.compareTo(b) <= 0 ? a + "|" + b : b + "|" + a);
    }

    /** Agent 接管摘要：进度、场景动作映射与按顺序可执行的下一步 */
    @SuppressWarnings("unchecked")
    private Map<String, Object> buildHandoffInfo(SpacePackageRespVO resp) {
        List<Map<String, Object>> objects = resp.getObjects() == null ? List.of() : resp.getObjects();
        int total = objects.size();
        int physical = 0;
        int virtual = 0;
        int boundPhysical = 0;
        int boundVirtual = 0;
        int transformOverrides = 0;
        for (Map<String, Object> object : objects) {
            boolean isVirtual = "virtual_light_group".equals(object.get("objectType"));
            if (isVirtual) {
                virtual++;
            } else {
                physical++;
            }
            boolean bound = object.get("binding") != null;
            if (bound) {
                if (isVirtual) {
                    boundVirtual++;
                } else {
                    boundPhysical++;
                }
            }
            Object transformObj = object.get("transform");
            if (transformObj instanceof Map<?, ?> transform
                    && transform.get("source") != null
                    && !"manifest".equals(transform.get("source"))) {
                transformOverrides++;
            }
        }
        int unboundPhysical = physical - boundPhysical;

        List<Map<String, Object>> scenes = resp.getScenes() == null ? List.of() : resp.getScenes();
        int sceneTotal = scenes.size();
        int sceneBound = 0;
        int sceneBoundNative = 0;
        int sceneBoundLocal = 0;
        int totalActions = 0;
        int unmappedActions = 0;
        for (Map<String, Object> scene : scenes) {
            Object bindingObj = scene.get("binding");
            if (bindingObj instanceof Map<?, ?> binding) {
                sceneBound++;
                if (binding.get("nativeEntityId") != null
                        && StringUtils.hasText(String.valueOf(binding.get("nativeEntityId")))) {
                    sceneBoundNative++;
                }
                if (binding.get("sceneId") != null) {
                    sceneBoundLocal++;
                }
            }
            Object actionCount = scene.get("actionCount");
            if (actionCount instanceof Number n) {
                totalActions += n.intValue();
            }
            Object unmapped = scene.get("unmapped");
            if (unmapped instanceof List<?> list) {
                unmappedActions += list.size();
            }
        }
        int mappedActions = Math.max(0, totalActions - unmappedActions);
        int unboundScenes = sceneTotal - sceneBound;

        String shellSource = "none";
        Object shellObj = resp.getShell();
        if (shellObj instanceof Map<?, ?> shellMap && shellMap.get("source") != null) {
            shellSource = String.valueOf(shellMap.get("source"));
        }

        List<Map<String, Object>> nextActions = new ArrayList<>();
        int step = 1;
        if ("none".equals(shellSource)) {
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("step", step++);
            a.put("action", "package.shell.missing");
            a.put("tool", "package.get");
            a.put("reason", "包内没有 zones[].bounds 或 shell 壳层，3D 视口只能显示对象与网格；请补充分区边界 / shell 后重新导入，或联系项目方定制 3D 空间");
            a.put("next", "import_package");
            nextActions.add(a);
        }
        if (unboundPhysical > 0) {
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("step", step++);
            a.put("action", "binding.propose");
            a.put("tool", "binding.propose");
            a.put("reason", "还有 " + unboundPhysical + " 个物理对象未绑定 HA 实体，先批量生成候选与差距说明");
            a.put("next", "binding.set");
            nextActions.add(a);
            Map<String, Object> b = new LinkedHashMap<>();
            b.put("step", step++);
            b.put("action", "binding.set");
            b.put("tool", "binding.set");
            b.put("reason", "人工确认候选后写入绑定；域不匹配或版本冲突会被拒绝，禁止自动确认低置信度候选");
            b.put("next", "object.transform");
            nextActions.add(b);
        }
        if (sceneTotal > 0 && sceneBound == 0) {
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("step", step++);
            a.put("action", "scene.bind");
            a.put("tool", "scene.bind");
            a.put("reason", "还有 " + sceneTotal + " 个场景未绑定本地场景或原生 HA scene 实体；可先用派生动作直接激活");
            a.put("next", "scene.activate");
            nextActions.add(a);
        }
        Map<String, Object> transformAction = new LinkedHashMap<>();
        transformAction.put("step", step++);
        transformAction.put("action", "object.transform");
        transformAction.put("tool", "object.transform");
        transformAction.put("reason", "按现场实测微调对象位置 / 旋转 / 缩放；保存后回读校验，未覆盖项回退 manifest");
        transformAction.put("next", "scene.activate");
        nextActions.add(transformAction);
        Map<String, Object> activateAction = new LinkedHashMap<>();
        activateAction.put("step", step);
        activateAction.put("action", "scene.activate");
        activateAction.put("tool", "scene.activate");
        activateAction.put("reason", "先传 dryRun=true 校验动作与绑定，再由人工确认后执行；虚拟实例拒绝执行，不能伪造控制成功");
        activateAction.put("next", "export");
        nextActions.add(activateAction);

        Map<String, Object> objectsSummary = new LinkedHashMap<>();
        objectsSummary.put("total", total);
        objectsSummary.put("physical", physical);
        objectsSummary.put("virtual", virtual);
        objectsSummary.put("bound", boundPhysical + boundVirtual);
        objectsSummary.put("boundPhysical", boundPhysical);
        objectsSummary.put("boundVirtual", boundVirtual);
        objectsSummary.put("unboundPhysical", unboundPhysical);
        objectsSummary.put("unboundVirtual", virtual - boundVirtual);

        Map<String, Object> scenesSummary = new LinkedHashMap<>();
        scenesSummary.put("total", sceneTotal);
        scenesSummary.put("bound", sceneBound);
        scenesSummary.put("boundNative", sceneBoundNative);
        scenesSummary.put("boundLocal", sceneBoundLocal);
        scenesSummary.put("unbound", unboundScenes);
        scenesSummary.put("totalActions", totalActions);
        scenesSummary.put("mappedActions", mappedActions);
        scenesSummary.put("unmappedActions", unmappedActions);

        List<String> checklist = List.of(
                "先调用 package.get（或 workspace.guide）读取 handoff 与 shell，确认墙体和对象来源",
                "用 iot.instance.query / device.query 确认目标 HA 实例与可用实体",
                "用 binding.propose 生成候选，人工确认后调用 binding.set；不要自动确认低置信度候选",
                "用 object.transform 调整位置/旋转/缩放，保存后重新 package.get 校验",
                "用 scene.bind 绑定场景，scene.activate(dryRun=true) 校验后再由人工确认执行",
                "完成后由管理员在 3D 空间页点击导出；不要把 HA 令牌/entity 绑定写回模型包"
        );
        List<String> mcpTools = List.of(
                "workspace.guide", "package.list", "package.get", "binding.propose",
                "binding.set", "object.transform", "scene.bind", "scene.activate");

        Map<String, Object> handoff = new LinkedHashMap<>();
        handoff.put("ready", unboundPhysical == 0);
        handoff.put("shellSource", shellSource);
        handoff.put("objects", objectsSummary);
        handoff.put("scenes", scenesSummary);
        handoff.put("transformOverrides", transformOverrides);
        handoff.put("nextActions", nextActions);
        handoff.put("checklist", checklist);
        handoff.put("mcpTools", mcpTools);
        return handoff;
    }

    // ==================== manifest 校验（spec §3） ====================

    private JsonNode parseManifest(byte[] manifestBytes) {
        try {
            JsonNode node = JsonUtils.parseTree(manifestBytes);
            if (node == null || !node.isObject()) {
                throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "manifest.json 不是合法 JSON 对象");
            }
            return node;
        } catch (RuntimeException e) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "manifest.json 解析失败：" + e.getMessage());
        }
    }

    private void validateManifest(JsonNode manifest, Set<String> filePaths) {
        for (String field : REQUIRED_TOP_FIELDS) {
            if (manifest.get(field) == null || manifest.get(field).isNull()) {
                throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "缺少必填字段 " + field);
            }
        }

        // schema_version：主版本必须为 1，否则 VERSION_MISMATCH
        String schemaVersion = text(manifest, "schema_version");
        String major = schemaVersion == null ? "" : schemaVersion.split("\\.")[0];
        if (!"1".equals(major)) {
            throw exception(SPACE_PACKAGE_VERSION_MISMATCH, "schema_version 主版本须为 1，实际 " + schemaVersion);
        }

        String packageId = text(manifest, "package_id");
        if (packageId == null || !PACKAGE_ID_PATTERN.matcher(packageId).matches() || packageId.length() > 64) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "package_id 不合法（^[a-z0-9][a-z0-9._-]*$，≤64）：" + packageId);
        }
        String version = text(manifest, "version");
        if (version == null || !VERSION_PATTERN.matcher(version).matches() || version.length() > 32) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "version 不合法（semver 风格，≤32）：" + version);
        }
        String kind = text(manifest, "kind");
        if (!KINDS.contains(kind)) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "kind 只能是 reference / generated / custom：" + kind);
        }
        String title = text(manifest, "title");
        if (title == null || title.isBlank() || title.length() > 128) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "title 非空且 ≤128");
        }
        if (!"meter".equals(text(manifest, "units"))) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "units 必须为 meter");
        }
        if (!"three.js-y-up".equals(text(manifest, "coordinate_system"))) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "coordinate_system 必须为 three.js-y-up");
        }
        String scaleMode = text(manifest, "scale_mode");
        if (!SCALE_MODES.contains(scaleMode)) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "scale_mode 只能是 display / real：" + scaleMode);
        }
        if (text(manifest, "created_at") == null) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "created_at 不能为空");
        }

        JsonNode assets = manifest.path("assets");
        if (!assets.isObject()) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "assets 必须为对象");
        }
        String assetRoot = text(assets, "root");
        if (assetRoot == null || assetRoot.isBlank()) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "assets.root 不能为空");
        }
        if (!assets.path("count").isIntegralNumber()) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "assets.count 必须为整数");
        }

        JsonNode zones = manifest.path("zones");
        Set<String> zoneIds = new LinkedHashSet<>();
        if (zones.isArray()) {
            for (int i = 0; i < zones.size(); i++) {
                JsonNode z = zones.get(i);
                zoneIds.add(text(z, "zone_id"));
                JsonNode bounds = z.path("bounds");
                if (!bounds.isNull() && !bounds.isMissingNode()) {
                    if (!bounds.isObject()
                            || !bounds.path("x0").isNumber() || !bounds.path("z0").isNumber()
                            || !bounds.path("x1").isNumber() || !bounds.path("z1").isNumber()) {
                        throw exception(SPACE_PACKAGE_SCHEMA_INVALID,
                                "zones[" + i + "].bounds 必须为 {x0,z0,x1,z1} 数字");
                    }
                    if (bounds.path("x1").asDouble() <= bounds.path("x0").asDouble()
                            || bounds.path("z1").asDouble() <= bounds.path("z0").asDouble()) {
                        throw exception(SPACE_PACKAGE_SCHEMA_INVALID,
                                "zones[" + i + "].bounds 范围不合法：x1 必须大于 x0，z1 必须大于 z0");
                    }
                }
            }
        }

        // 对象校验
        JsonNode objects = manifest.path("objects");
        if (!objects.isArray()) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "objects 必须为数组");
        }
        Set<String> objectIds = new LinkedHashSet<>();
        Set<String> deviceUids = new LinkedHashSet<>();
        for (JsonNode object : objects) {
            String objectId = text(object, "object_id");
            if (objectId == null || !OBJECT_ID_PATTERN.matcher(objectId).matches()) {
                throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "object_id 不合法（^obj_[a-z0-9_]+$）：" + objectId);
            }
            if (!objectIds.add(objectId)) {
                throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "object_id 重复：" + objectId);
            }
            String deviceUid = text(object, "device_uid");
            if (deviceUid == null || deviceUid.isBlank()) {
                throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "对象 " + objectId + " 缺少 device_uid");
            }
            if (!deviceUids.add(deviceUid)) {
                throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "device_uid 重复：" + deviceUid);
            }
            String zoneId = text(object, "zone_id");
            if (zoneId != null && !zoneId.isBlank() && !zoneIds.contains(zoneId)) {
                throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "对象 " + objectId + " 引用的 zone_id 不存在：" + zoneId);
            }
            String name = text(object, "name");
            if (name == null || name.isBlank()) {
                throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "对象 " + objectId + " 缺少 name");
            }
            if (!object.path("suggested_domains").isArray() || !object.path("capabilities").isArray()) {
                throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "对象 " + objectId + " 的 suggested_domains / capabilities 必须为数组");
            }
            // 可选字段：省略（MissingNode）与显式 null 都视为未设置，不要误判成非法值
            JsonNode assetRef = object.path("asset_ref");
            if (!assetRef.isNull() && !assetRef.isMissingNode()) {
                String ref = assetRef.asText();
                // 兼容两种写法：ref 本身已含 assets.root 前缀（相对包根），或仅为根下相对路径
                String prefixed = assetRoot + (assetRoot.endsWith("/") ? "" : "/") + ref;
                if (!filePaths.contains(ref) && !filePaths.contains(prefixed)) {
                    throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "对象 " + objectId
                            + " 引用的模型文件不存在：" + ref + "（或 " + prefixed + "）");
                }
            }
            JsonNode anchor = object.path("anchor");
            if (!anchor.isNull() && !anchor.isMissingNode()) {
                if (!(anchor.isObject() && anchor.path("x").isNumber() && anchor.path("y").isNumber()
                        && anchor.path("z").isNumber())) {
                    throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "对象 " + objectId + " 的 anchor 必须为 {x,y,z} 数字");
                }
            }
            JsonNode rotY = object.path("rot_y_deg");
            if (!rotY.isNull() && !rotY.isMissingNode() && !rotY.isNumber()) {
                throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "对象 " + objectId + " 的 rot_y_deg 必须为数字");
            }
        }

        // 场景校验
        JsonNode scenes = manifest.path("scenes");
        if (!scenes.isArray()) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "scenes 必须为数组");
        }
        Set<String> sceneKeys = new LinkedHashSet<>();
        for (JsonNode scene : scenes) {
            String sceneKey = text(scene, "scene_key");
            if (sceneKey == null || sceneKey.isBlank()) {
                throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "场景缺少 scene_key");
            }
            if (!sceneKeys.add(sceneKey)) {
                throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "scene_key 重复：" + sceneKey);
            }
            JsonNode actions = scene.path("actions");
            if (!actions.isArray()) {
                throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "场景 " + sceneKey + " 的 actions 必须为数组");
            }
            for (JsonNode action : actions) {
                if (!"set".equals(text(action, "action"))) {
                    throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "场景 " + sceneKey + " 的动作 action 必须为 set");
                }
                String actionObjectId = text(action, "object_id");
                if (actionObjectId == null || !objectIds.contains(actionObjectId)) {
                    throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "场景 " + sceneKey + " 引用的 object_id 不存在：" + actionObjectId);
                }
                if (!action.path("params").isObject()) {
                    throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "场景 " + sceneKey + " 的动作 params 必须为对象");
                }
            }
        }

        // 可选墙体/户型壳层：可由 shell.glb / shell.walls 提供；未提供时前端按 zones[].bounds 生成
        validateShell(manifest, filePaths, assetRoot);

        // stats 对账
        JsonNode stats = manifest.path("stats");
        if (!stats.isObject()) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "stats 必须为对象");
        }
        reconcileCount(stats, "object_count", objects.size());
        reconcileCount(stats, "room_count", manifest.path("rooms").size());
        reconcileCount(stats, "zone_count", zones.size());
        reconcileCount(stats, "scene_count", scenes.size());
        reconcileCount(stats, "model_count", assets.path("count").asInt());
    }

    /** 校验可选墙体/壳层声明；未提供 shell 时允许由前端按 zones[].bounds 自动生成 */
    private void validateShell(JsonNode manifest, Set<String> filePaths, String assetRoot) {
        JsonNode shell = manifest.path("shell");
        if (shell.isMissingNode() || shell.isNull()) {
            return;
        }
        if (!shell.isObject()) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "shell 必须为对象");
        }
        String mode = text(shell, "mode");
        if (mode != null && !Set.of("auto", "zones", "walls", "glb", "none").contains(mode)) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID,
                    "shell.mode 只能是 auto / zones / walls / glb / none：" + mode);
        }
        validateOptionalRange(shell, "height_m", 0.5, 20, "shell.height_m");
        validateOptionalRange(shell, "wall_thickness_m", 0.02, 1, "shell.wall_thickness_m");

        String glb = text(shell, "glb");
        if (!StringUtils.hasText(glb)) {
            glb = text(shell, "asset_ref");
        }
        if (StringUtils.hasText(glb)) {
            String lower = glb.toLowerCase();
            if (glb.contains("..") || glb.startsWith("/") || glb.contains("\\")
                    || glb.contains("://") || (!lower.endsWith(".glb") && !lower.endsWith(".gltf"))) {
                throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "shell.glb 必须是包内相对 .glb/.gltf 路径：" + glb);
            }
            String prefixed = assetRoot + (assetRoot.endsWith("/") ? "" : "/") + glb;
            if (!filePaths.contains(glb) && !filePaths.contains(prefixed)) {
                throw exception(SPACE_PACKAGE_SCHEMA_INVALID,
                        "shell.glb 引用的壳层文件不存在：" + glb + "（或 " + prefixed + "）");
            }
        }
        if ("glb".equals(mode) && !StringUtils.hasText(glb)) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "shell.mode=glb 时必须提供 shell.glb");
        }

        JsonNode walls = shell.path("walls");
        if (!walls.isNull() && !walls.isMissingNode()) {
            if (!walls.isArray() || walls.size() > 2000) {
                throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "shell.walls 必须为数组且不超过 2000 段");
            }
            for (int i = 0; i < walls.size(); i++) {
                JsonNode wall = walls.get(i);
                if (!wall.isObject() || !wall.path("x1").isNumber() || !wall.path("z1").isNumber()
                        || !wall.path("x2").isNumber() || !wall.path("z2").isNumber()) {
                    throw exception(SPACE_PACKAGE_SCHEMA_INVALID,
                            "shell.walls[" + i + "] 必须包含数字 x1,z1,x2,z2");
                }
                double dx = wall.path("x2").asDouble() - wall.path("x1").asDouble();
                double dz = wall.path("z2").asDouble() - wall.path("z1").asDouble();
                if (Math.hypot(dx, dz) < 0.01) {
                    throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "shell.walls[" + i + "] 长度过短");
                }
                validateOptionalRange(wall, "height_m", 0.5, 20, "shell.walls[" + i + "].height_m");
                validateOptionalRange(wall, "thickness_m", 0.02, 1, "shell.walls[" + i + "].thickness_m");
            }
        }
        if ("walls".equals(mode) && (!walls.isArray() || walls.isEmpty())) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "shell.mode=walls 时必须提供非空 shell.walls");
        }
    }

    private void validateOptionalRange(JsonNode node, String field, double min, double max, String label) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return;
        }
        if (!value.isNumber() || value.asDouble() < min || value.asDouble() > max) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, label + " 必须为 " + min + "~" + max + " 的数字");
        }
    }

    private void reconcileCount(JsonNode stats, String field, int expected) {
        if (!stats.path(field).isIntegralNumber()) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID, "stats." + field + " 必须为整数");
        }
        if (stats.path(field).asInt() != expected) {
            throw exception(SPACE_PACKAGE_SCHEMA_INVALID,
                    "stats." + field + " 对账不一致：声明 " + stats.path(field).asInt() + "，实际 " + expected);
        }
    }

    private void assertAssetsAllowed(Set<String> names) {
        for (String name : names) {
            if (MANIFEST_NAME.equals(name) || CHECKSUMS_NAME.equals(name)) {
                continue;
            }
            String ext = extension(name);
            if (!ALLOWED_EXTENSIONS.contains(ext)) {
                throw exception(SPACE_PACKAGE_ASSET_UNSUPPORTED, name);
            }
        }
    }

    /** 校验和对账：checksums.sha256 逐文件 SHA-256；缺文件 / 多文件 / 哈希不符均拒绝 */
    private void verifyChecksums(Map<String, byte[]> entries) {
        byte[] checksumsBytes = entries.get(CHECKSUMS_NAME);
        if (checksumsBytes == null) {
            throw exception(SPACE_PACKAGE_CHECKSUM_MISMATCH, "缺少 checksums.sha256");
        }
        String text = new String(checksumsBytes, StandardCharsets.UTF_8);
        Map<String, String> listed = new LinkedHashMap<>();
        for (String line : text.split("\\r?\\n")) {
            if (line.isBlank()) {
                continue;
            }
            String[] parts = line.split("  ", 2);
            if (parts.length != 2 || !parts[0].matches("[0-9a-f]{64}")) {
                throw exception(SPACE_PACKAGE_CHECKSUM_MISMATCH, "校验和行格式不合法：" + line);
            }
            String rel = parts[1].trim();
            if (CHECKSUMS_NAME.equals(rel)) {
                throw exception(SPACE_PACKAGE_CHECKSUM_MISMATCH, "checksums.sha256 不能自列");
            }
            if (listed.put(rel, parts[0]) != null) {
                throw exception(SPACE_PACKAGE_CHECKSUM_MISMATCH, "校验和路径重复：" + rel);
            }
        }
        for (Map.Entry<String, String> entry : listed.entrySet()) {
            byte[] bytes = entries.get(entry.getKey());
            if (bytes == null) {
                throw exception(SPACE_PACKAGE_CHECKSUM_MISMATCH, "校验和在册但包内缺失：" + entry.getKey());
            }
            if (!entry.getValue().equals(sha256(bytes))) {
                throw exception(SPACE_PACKAGE_CHECKSUM_MISMATCH, "文件哈希不符：" + entry.getKey());
            }
        }
        for (String rel : entries.keySet()) {
            if (!CHECKSUMS_NAME.equals(rel) && !listed.containsKey(rel)) {
                throw exception(SPACE_PACKAGE_CHECKSUM_MISMATCH, "包内文件未在校验和清单：" + rel);
            }
        }
    }

    // ==================== 解包与落盘 ====================

    private Map<String, byte[]> extractSafely(byte[] bytes) {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        long decompressed = 0;
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String name = entry.getName();
                assertSafeEntryName(name);
                if (entry.isDirectory() || name.endsWith("/")) {
                    continue;
                }
                if (isMacOsjunk(name)) {
                    continue;
                }
                // 符号链接判定已在解压前由 scanCentralDirectory 解析中央目录完成；
                // 此处兜底拒绝绝对路径、..、反斜杠、盘符、NUL、重复条目。
                if (entries.containsKey(name)) {
                    throw exception(SPACE_PACKAGE_UNSAFE_ARCHIVE, "重复条目：" + name);
                }
                if (entries.size() >= MAX_ENTRY_COUNT) {
                    throw exception(SPACE_PACKAGE_TOO_MANY_FILES, String.valueOf(MAX_ENTRY_COUNT));
                }
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                int read;
                long entrySize = 0;
                while ((read = zis.read(chunk)) != -1) {
                    entrySize += read;
                    if (entrySize > MAX_ENTRY_BYTES || decompressed + entrySize > MAX_DECOMPRESSED_BYTES) {
                        throw exception(SPACE_PACKAGE_TOO_LARGE, "解压后不得超过 300MB");
                    }
                    buf.write(chunk, 0, read);
                }
                decompressed += entrySize;
                entries.put(name, buf.toByteArray());
            }
        } catch (IOException e) {
            log.warn("[extractSafely][解包失败] {}", e.getMessage());
            throw exception(SPACE_PACKAGE_UNSAFE_ARCHIVE, "ZIP 无法解析");
        }
        if (entries.isEmpty()) {
            throw exception(SPACE_PACKAGE_UNSAFE_ARCHIVE, "包内无有效文件条目");
        }
        return entries;
    }

    /** 拒绝绝对路径、目录穿越、反斜杠、盘符、NUL 等不安全条目 */
    private void assertSafeEntryName(String name) {
        if (name == null || name.isBlank() || name.indexOf('\0') >= 0
                || name.indexOf('\\') >= 0 || name.startsWith("/")) {
            throw exception(SPACE_PACKAGE_UNSAFE_ARCHIVE, name);
        }
        if (name.matches("^[A-Za-z]:.*")) {
            throw exception(SPACE_PACKAGE_UNSAFE_ARCHIVE, name);
        }
        String normalized = name.replace('\\', '/');
        for (String seg : normalized.split("/")) {
            if ("..".equals(seg)) {
                throw exception(SPACE_PACKAGE_UNSAFE_ARCHIVE, name);
            }
        }
    }

    /**
     * 解压前扫描原始 ZIP 中央目录（EOCD 0x06054b50 → 中央条目 0x02014b50）。
     * JDK ZipEntry 不暴露 Unix 模式位，这里直接解析字节：versionMadeBy 高字节==3(UNIX) 时
     * 取 externalAttrs 高 16 位 st_mode，(mode & 0xF000)==0xA000 即符号链接；同时提前拒绝
     * 非法条目名与重复条目。
     */
    private void scanCentralDirectory(byte[] bytes) {
        int n = bytes.length;
        int eocd = -1;
        int min = Math.max(0, n - 22 - 65535);
        for (int i = n - 22; i >= min; i--) {
            if (i >= 0 && bytes[i] == 0x50 && bytes[i + 1] == 0x4B
                    && bytes[i + 2] == 0x05 && bytes[i + 3] == 0x06) {
                eocd = i;
                break;
            }
        }
        if (eocd < 0) {
            throw exception(SPACE_PACKAGE_UNSAFE_ARCHIVE, "缺少 ZIP 中央目录记录（EOCD）");
        }
        int totalEntries = readShortLE(bytes, eocd + 10);
        int cdSize = (int) (readIntLE(bytes, eocd + 12) & 0xFFFFFFFFL);
        int cdOffset = (int) (readIntLE(bytes, eocd + 16) & 0xFFFFFFFFL);
        if (cdOffset < 0 || cdOffset + cdSize > n) {
            throw exception(SPACE_PACKAGE_UNSAFE_ARCHIVE, "ZIP 中央目录越界");
        }

        Set<String> names = new HashSet<>();
        int pos = cdOffset;
        for (int i = 0; i < totalEntries; i++) {
            if (pos + 46 > n) {
                throw exception(SPACE_PACKAGE_UNSAFE_ARCHIVE, "ZIP 中央目录条目截断");
            }
            if (bytes[pos] != 0x50 || bytes[pos + 1] != 0x4B
                    || bytes[pos + 2] != 0x01 || bytes[pos + 3] != 0x02) {
                throw exception(SPACE_PACKAGE_UNSAFE_ARCHIVE, "ZIP 中央目录签名非法");
            }
            // versionMadeBy(2, pos+4) 高字节=hostOS：3=UNIX；externalAttrs(4, pos+38)；
            // localHeaderOffset(4, pos+42)；文件名自 pos+46 起
            int hostOs = (readShortLE(bytes, pos + 4) >> 8) & 0xFF;
            int nameLen = readShortLE(bytes, pos + 28);
            int extraLen = readShortLE(bytes, pos + 30);
            int commentLen = readShortLE(bytes, pos + 32);
            long externalAttrs = readIntLE(bytes, pos + 38) & 0xFFFFFFFFL;
            int mode = (int) (externalAttrs >>> 16);
            if (hostOs == 3 && (mode & 0xF000) == 0xA000) {
                throw exception(SPACE_PACKAGE_UNSAFE_ARCHIVE, "符号链接不允许："
                        + new String(bytes, pos + 46, nameLen, StandardCharsets.UTF_8));
            }
            int nameStart = pos + 46;
            if (nameStart + nameLen > n) {
                throw exception(SPACE_PACKAGE_UNSAFE_ARCHIVE, "ZIP 条目名截断");
            }
            String name = new String(bytes, nameStart, nameLen, StandardCharsets.UTF_8);
            assertSafeEntryName(name);
            if (!names.add(name)) {
                throw exception(SPACE_PACKAGE_UNSAFE_ARCHIVE, "重复条目：" + name);
            }
            pos = nameStart + nameLen + extraLen + commentLen;
        }
        if (pos > cdOffset + cdSize) {
            throw exception(SPACE_PACKAGE_UNSAFE_ARCHIVE, "ZIP 中央目录长度越界");
        }
    }

    private static int readShortLE(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
    }

    private static long readIntLE(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8)
                | ((b[off + 2] & 0xFF) << 16) | ((b[off + 3] & 0xFF) << 24);
    }

    private static boolean isMacOsjunk(String name) {
        return name.startsWith("__MACOSX/") || ".DS_Store".equals(name) || name.startsWith("._");
    }

    /** 剥离所有条目共享的单一公共顶层目录；manifest 必须随后落在根 */
    private void stripCommonTopLevel(Map<String, byte[]> entries) {
        String commonPrefix = null;
        for (String name : entries.keySet()) {
            int slash = name.indexOf('/');
            if (slash < 0) {
                commonPrefix = null;
                break;
            }
            String first = name.substring(0, slash);
            commonPrefix = commonPrefix == null ? first : commonPrefix.equals(first) ? commonPrefix : null;
        }
        if (commonPrefix == null) {
            return;
        }
        Map<String, byte[]> stripped = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> e : entries.entrySet()) {
            stripped.put(e.getKey().substring(commonPrefix.length() + 1), e.getValue());
        }
        entries.clear();
        entries.putAll(stripped);
    }

    private void storeEntries(SpacePackageDO pkg, Map<String, byte[]> entries) {
        Path finalDir = resolvePackageDir(pkg);
        Path stagingDir = storageRoot().resolve("staging")
                .resolve(String.valueOf(TenantContextHolder.getRequiredTenantId()))
                .resolve(UUID.randomUUID().toString());
        try {
            Files.createDirectories(stagingDir);
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                Path target = stagingDir.resolve(e.getKey()).normalize();
                if (!target.startsWith(stagingDir)) {
                    throw exception(SPACE_PACKAGE_UNSAFE_ARCHIVE, e.getKey());
                }
                Files.createDirectories(target.getParent());
                Files.write(target, e.getValue());
            }
            Files.createDirectories(finalDir.getParent());
            Files.move(stagingDir, finalDir, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            pkg.setStorageRoot(String.valueOf(finalDir.getFileName()));
            spacePackageMapper.updateById(pkg);
        } catch (IOException e) {
            log.warn("[storeEntries][落盘失败] packageId={} {}", pkg.getPackageId(), e.getMessage());
            deleteDirectory(stagingDir);
            throw exception(SPACE_PACKAGE_UNSAFE_ARCHIVE, "落盘目录写入失败");
        }
    }

    private Path resolvePackageDir(SpacePackageDO pkg) {
        long tenantId = TenantContextHolder.getRequiredTenantId();
        return storageRoot().resolve(String.valueOf(tenantId)).resolve(String.valueOf(pkg.getId()));
    }

    private Path storageRoot() {
        String root = StringUtils.hasText(configuredStorageRoot) ? configuredStorageRoot : DEFAULT_STORAGE_ROOT;
        return Paths.get(root);
    }

    private void deleteDirectory(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return;
        }
        try (var walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // 单个文件删不掉不阻断整体清理，记录日志即可
                }
            });
        } catch (IOException e) {
            log.warn("[deleteDirectory][清理目录失败] {} {}", dir, e.getMessage());
        }
    }

    // ==================== 导出视图组装 ====================

    /** 把 transform 覆盖行回写到 manifest 副本：anchor / rot_y_deg / scale */
    private void applyTransformsToManifest(JsonNode manifest, Long packageId) {
        JsonNode objects = manifest.path("objects");
        if (!objects.isArray()) {
            return;
        }
        List<SpaceObjectTransformDO> transforms = transformMapper.selectListByPackageId(packageId);
        Map<String, SpaceObjectTransformDO> map = new HashMap<>();
        transforms.forEach(t -> map.put(t.getObjectId(), t));
        for (JsonNode object : objects) {
            String objectId = text(object, "object_id");
            SpaceObjectTransformDO row = map.get(objectId);
            if (row == null || !(object instanceof ObjectNode objectNode)) {
                continue;
            }
            ObjectNode anchor = objectNode.putObject("anchor");
            anchor.put("x", row.getAnchorX());
            anchor.put("y", row.getAnchorY());
            anchor.put("z", row.getAnchorZ());
            objectNode.put("rot_y_deg", row.getRotY());
            ObjectNode scale = objectNode.putObject("scale");
            scale.put("x", row.getScaleX());
            scale.put("y", row.getScaleY());
            scale.put("z", row.getScaleZ());
        }
    }

    private Map<String, Object> buildObjectView(Long packageId, JsonNode object,
                                                SpaceObjectBindingDO binding, SpaceObjectTransformDO transform) {
        Map<String, Object> view = new LinkedHashMap<>();
        String objectId = text(object, "object_id");
        view.put("objectId", objectId);
        view.put("deviceUid", text(object, "device_uid"));
        view.put("name", text(object, "name"));
        view.put("room", text(object, "room"));
        view.put("roomId", text(object, "room_id"));
        view.put("zoneId", text(object, "zone_id"));
        view.put("zoneName", text(object, "zone_name"));
        view.put("semanticClass", text(object, "semantic_class"));
        view.put("suggestedDomains", JsonUtils.convertList(object.path("suggested_domains"), String.class));
        view.put("capabilities", JsonUtils.convertList(object.path("capabilities"), String.class));
        JsonNode assetRef = object.path("asset_ref");
        view.put("assetRef", assetRef.isNull() ? null : assetRef.asText());
        view.put("bbox", JsonUtils.convertObject(object.path("bbox"), Map.class));

        // D2：对象类型 / 标记类型 / 能力模式
        JsonNode sourceMeta = object.path("source_meta");
        String objectType = text(sourceMeta, "object_type");
        if (!"virtual_light_group".equals(objectType)) {
            objectType = "physical";
        }
        view.put("objectType", objectType);
        view.put("markerKind", "virtual_light_group".equals(objectType) ? "virtual_light_group" : "anchor");
        boolean hasAssetRef = assetRef != null && !assetRef.isNull() && StringUtils.hasText(assetRef.asText());
        view.put("capabilityMode", hasAssetRef ? "model" : "marker");

        // transform 视图：覆盖行优先，否则回退 manifest anchor / rot_y_deg / scale=1
        Map<String, Object> transformView = new LinkedHashMap<>();
        JsonNode anchor = object.path("anchor");
        java.math.BigDecimal ax;
        java.math.BigDecimal ay;
        java.math.BigDecimal az;
        if (transform != null) {
            ax = transform.getAnchorX();
            ay = transform.getAnchorY();
            az = transform.getAnchorZ();
            transformView.put("anchorX", ax);
            transformView.put("anchorY", ay);
            transformView.put("anchorZ", az);
            transformView.put("rotX", transform.getRotX());
            transformView.put("rotY", transform.getRotY());
            transformView.put("rotZ", transform.getRotZ());
            transformView.put("scaleX", transform.getScaleX());
            transformView.put("scaleY", transform.getScaleY());
            transformView.put("scaleZ", transform.getScaleZ());
            transformView.put("source", transform.getSource());
            transformView.put("revision", transform.getRevision());
        } else {
            ax = anchor.path("x").isNumber() ? anchor.path("x").decimalValue() : java.math.BigDecimal.ZERO;
            ay = anchor.path("y").isNumber() ? anchor.path("y").decimalValue() : java.math.BigDecimal.ZERO;
            az = anchor.path("z").isNumber() ? anchor.path("z").decimalValue() : java.math.BigDecimal.ZERO;
            transformView.put("anchorX", ax);
            transformView.put("anchorY", ay);
            transformView.put("anchorZ", az);
            transformView.put("rotX", java.math.BigDecimal.ZERO);
            transformView.put("rotY", object.path("rot_y_deg").isNumber() ? object.path("rot_y_deg").decimalValue() : java.math.BigDecimal.ZERO);
            transformView.put("rotZ", java.math.BigDecimal.ZERO);
            transformView.put("scaleX", java.math.BigDecimal.ONE);
            transformView.put("scaleY", java.math.BigDecimal.ONE);
            transformView.put("scaleZ", java.math.BigDecimal.ONE);
            transformView.put("source", "manifest");
            transformView.put("revision", 0);
        }
        Map<String, Object> anchorMap = new LinkedHashMap<>();
        anchorMap.put("x", ax);
        anchorMap.put("y", ay);
        anchorMap.put("z", az);
        transformView.put("anchor", anchorMap);
        view.put("transform", transformView);

        Map<String, Object> bindingView = null;
        if (binding != null) {
            bindingView = new LinkedHashMap<>();
            bindingView.put("deviceId", binding.getDeviceId());
            bindingView.put("instanceId", binding.getInstanceId());
            bindingView.put("entityId", binding.getEntityId());
            bindingView.put("domain", binding.getDomain());
            bindingView.put("friendlyName", binding.getFriendlyName());
            bindingView.put("source", binding.getSource());
            bindingView.put("confidence", binding.getConfidence());
            bindingView.put("bindStatus", binding.getBindStatus());
            bindingView.put("revision", binding.getRevision());
        }
        view.put("binding", bindingView);
        return view;
    }

    private Map<String, Object> buildSceneView(JsonNode scene, SpaceSceneBindingDO row,
                                                Map<String, SpaceObjectBindingDO> bindingMap) {
        Map<String, Object> view = new LinkedHashMap<>();
        String sceneKey = text(scene, "scene_key");
        view.put("sceneKey", sceneKey);
        view.put("name", text(scene, "name"));
        view.put("nativeTarget", text(scene, "native_target"));
        JsonNode actions = scene.path("actions");
        view.put("actionCount", actions.isArray() ? actions.size() : 0);
        view.put("actions", JsonUtils.convertList(actions, Map.class));

        List<Map<String, Object>> unmapped = new ArrayList<>();
        if (actions.isArray()) {
            for (JsonNode action : actions) {
                String objectId = text(action, "object_id");
                SpaceObjectBindingDO binding = bindingMap.get(objectId);
                if (binding == null) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("objectId", objectId);
                    item.put("name", action.path("object_name").asText(objectId));
                    unmapped.add(item);
                }
            }
        }
        view.put("unmapped", unmapped);

        Map<String, Object> bindingView = null;
        if (row != null) {
            bindingView = new LinkedHashMap<>();
            bindingView.put("sceneId", row.getSceneId());
            bindingView.put("nativeEntityId", row.getNativeEntityId());
            bindingView.put("revision", row.getRevision());
        }
        view.put("binding", bindingView);
        return view;
    }

    // ==================== 工具方法 ====================

    private byte[] buildChecksums(Map<String, byte[]> entries) {
        StringBuilder sb = new StringBuilder();
        List<String> relPaths = new ArrayList<>();
        for (String rel : entries.keySet()) {
            if (!CHECKSUMS_NAME.equals(rel)) {
                relPaths.add(rel);
            }
        }
        relPaths.sort(Comparator.naturalOrder());
        for (String rel : relPaths) {
            sb.append(sha256(entries.get(rel))).append("  ").append(rel).append("\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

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

    private Map<String, Object> buildStats(JsonNode manifest) {
        JsonNode stats = manifest.path("stats");
        return stats.isObject() ? JsonUtils.convertObject(stats, Map.class) : new LinkedHashMap<>();
    }

    private static String text(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        JsonNode v = node.get(field);
        if (v == null || v.isNull()) {
            return null;
        }
        return v.isTextual() ? v.asText() : v.toString();
    }

    private static String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] out = digest.digest(bytes);
            StringBuilder sb = new StringBuilder(out.length * 2);
            for (byte b : out) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    private static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase();
    }
}
