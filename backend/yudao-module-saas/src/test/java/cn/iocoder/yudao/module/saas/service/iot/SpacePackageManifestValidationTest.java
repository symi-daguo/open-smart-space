/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.lang.reflect.Method;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 3D 空间包 manifest 校验回归（v1.0.24）：
 * <p>
 * 对象上的 {@code asset_ref} / {@code anchor} / {@code rot_y_deg} 是可选字段。
 * 历史实现用 {@code object.path("x").isNull()} 判空，字段**省略**时 Jackson 返回的是
 * MissingNode（isNull=false），会被误判成非法值，导致「只写必填字段」的最小包导入失败。
 * 这里直接覆盖省略、显式 null、非法值、模型文件缺失与 stats 对账几条路径。
 */
public class SpacePackageManifestValidationTest {

    private final SpacePackageServiceImpl service = new SpacePackageServiceImpl();

    private static final Set<String> FILES = Set.of(
            "manifest.json", "checksums.sha256", "assets/models/demo.glb");

    private void validate(JsonNode manifest) throws Exception {
        Method method = SpacePackageServiceImpl.class.getDeclaredMethod(
                "validateManifest", JsonNode.class, Set.class);
        method.setAccessible(true);
        try {
            method.invoke(service, manifest, FILES);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException re) {
                throw re;
            }
            throw new RuntimeException(e.getCause());
        }
    }

    /** 构造最小合法 manifest；objectExtra 拼到对象字面量里，用于覆盖可选字段的不同写法 */
    private static JsonNode minimalManifest(String objectExtra, int objectCountInStats) {
        String objectFields = objectExtra == null || objectExtra.isBlank() ? "" : ", " + objectExtra;
        String json = """
                {
                  "schema_version": "1.0",
                  "package_id": "minimal-demo",
                  "version": "1.0.0",
                  "kind": "generated",
                  "title": "最小示例空间",
                  "units": "meter",
                  "coordinate_system": "three.js-y-up",
                  "scale_mode": "real",
                  "created_at": "2000-01-01T00:00:00Z",
                  "stats": {
                    "room_count": 1, "zone_count": 1,
                    "object_count": %d, "scene_count": 1, "model_count": 0
                  },
                  "rooms": [ { "room_id": "room_a", "name": "客厅" } ],
                  "zones": [ {
                    "zone_id": "living", "name": "客厅",
                    "bounds": { "x0": 0, "z0": 0, "x1": 4, "z1": 3 }
                  } ],
                  "objects": [ {
                    "object_id": "obj_living_light", "device_uid": "demo_light_01", "name": "客厅主灯",
                    "zone_id": "living", "suggested_domains": ["light"], "capabilities": ["on_off"]%s
                  } ],
                  "scenes": [ {
                    "scene_key": "home", "name": "回家",
                    "actions": [ { "action": "set", "object_id": "obj_living_light", "params": { "on": true } } ]
                  } ],
                  "assets": { "root": "assets/", "count": 0 },
                  "docs": { "agent_guide": "docs/AGENTS.md" }
                }
                """.formatted(objectCountInStats, objectFields);
        return JsonUtils.parseTree(json);
    }

    @Test
    public void omittedOptionalObjectFieldsShouldPass() {
        // 省略 asset_ref / anchor / rot_y_deg 三个可选字段：修复前会抛 MissingNode 误判
        assertDoesNotThrow(() -> validate(minimalManifest("", 1)));
    }

    @Test
    public void explicitNullOptionalObjectFieldsShouldPass() {
        assertDoesNotThrow(() -> validate(minimalManifest(
                "\"asset_ref\": null, \"anchor\": null, \"rot_y_deg\": null", 1)));
    }

    @Test
    public void validOptionalObjectFieldsShouldPass() {
        assertDoesNotThrow(() -> validate(minimalManifest(
                "\"asset_ref\": \"assets/models/demo.glb\", \"anchor\": {\"x\": 1.5, \"y\": 2.6, \"z\": 0.8}, \"rot_y_deg\": 90", 1)));
    }

    @Test
    public void illegalAnchorShouldReject() {
        ServiceException ex = assertThrows(ServiceException.class, () -> validate(minimalManifest(
                "\"anchor\": {\"x\": \"bad\", \"y\": 2.6, \"z\": 0.8}", 1)));
        assertTrue(ex.getMessage().contains("anchor"));
    }

    @Test
    public void illegalRotYShouldReject() {
        ServiceException ex = assertThrows(ServiceException.class, () -> validate(minimalManifest(
                "\"rot_y_deg\": \"north\"", 1)));
        assertTrue(ex.getMessage().contains("rot_y_deg"));
    }

    @Test
    public void assetRefMissingInZipShouldReject() {
        ServiceException ex = assertThrows(ServiceException.class, () -> validate(minimalManifest(
                "\"asset_ref\": \"assets/models/not-exist.glb\"", 1)));
        assertTrue(ex.getMessage().contains("模型文件不存在"));
    }

    @Test
    public void statsObjectCountMismatchShouldReject() {
        ServiceException ex = assertThrows(ServiceException.class, () -> validate(minimalManifest("", 2)));
        assertTrue(ex.getMessage().contains("object_count"));
    }
}