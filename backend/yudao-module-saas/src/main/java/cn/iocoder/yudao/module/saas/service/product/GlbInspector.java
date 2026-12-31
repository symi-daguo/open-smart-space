/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import tools.jackson.databind.JsonNode;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * GLB（glTF 2.0 二进制容器）校验器 —— 纯 Java，零新增依赖。
 *
 * <p><b>为什么自己解析而不用 gltf-validator / 几何库</b>
 * GLB 容器只有「12 字节头 + JSON chunk + BIN chunk」，面数与包围盒都能直接从 glTF JSON 读出，
 * 不需要解三角面、不需要 200MB 的几何库；服务端只做「能不能入库」的判定。
 *
 * <p><b>与 scripts/validate-glb.py 的关系</b>
 * 口径同源（容器 / JSON / 面数 / 包围盒 / 尺寸 / 贴图 / 体积 / 材质），但这里是 Java 重写：
 * 服务端不装 python，也不该为了校验去 fork 一个进程。差异点见下方各方法注释。
 *
 * <p><b>轴向约定（必须与建模脚本一致，否则 86×86×12 会被判成 86×12×86）</b>
 * glTF 是 Y-up：accessor 的 (x, y, z) = (宽, 高, 厚)。
 * 本项目对外统一说「宽×高×厚」，因此输出 {@code w = x 跨度, h = y 跨度, d = z 跨度}。
 */
public final class GlbInspector {

    /** GLB 头 magic："glTF" 的小端 int */
    private static final int MAGIC_GLTF = 0x46546C67;
    /** chunk 类型：JSON */
    private static final int CHUNK_TYPE_JSON = 0x4E4F534A;
    /** chunk 类型："BIN\0" */
    private static final int CHUNK_TYPE_BIN = 0x004E4942;

    /** glTF primitive.mode = TRIANGLES */
    private static final int MODE_TRIANGLES = 4;
    /** glTF primitive.mode = TRIANGLE_STRIP / TRIANGLE_FAN */
    private static final int MODE_TRIANGLE_STRIP = 5;
    private static final int MODE_TRIANGLE_FAN = 6;

    /** 贴图单边上限（品牌色设备用纯色材质就够，超了只会拖慢首屏） */
    public static final int MAX_TEXTURE_SIZE = 512;

    /** 尺寸容差 5%（与 validate-glb.py 的 SIZE_TOLERANCE 一致） */
    public static final double SIZE_TOLERANCE = 0.05;

    private GlbInspector() {
    }

    /** LOD 档位的面数 / 体积上限 */
    public record Limits(int maxTriangles, long maxBytes) {
    }

    /** glTF Y-up 下的包围盒跨度，单位米：w=x、h=y、d=z */
    public record Bbox(double w, double h, double d) {

        /** 存库用的 JSON 字符串，字段顺序固定，保留 4 位小数（毫米后一位） */
        public String toJson() {
            return String.format(Locale.ROOT, "{\"w\":%.4f,\"h\":%.4f,\"d\":%.4f}", w, h, d);
        }

        public double maxSpan() {
            return Math.max(w, Math.max(h, d));
        }
    }

    /** 校验结果。errors 非空即不允许入库；其余字段供落库与人工核对 */
    public record Inspection(int version, int jsonChunkBytes, long triangles, Bbox bbox,
                             List<String> materialNames, boolean hasTexture, Integer textureMaxSize,
                             List<String> errors) {

        public boolean ok() {
            return errors.isEmpty();
        }
    }

    /**
     * 按 LOD 取上限：L1 品类共享低模 ≤2000 面 / ≤100KB；L2 单品精模 ≤15000 面 / ≤500KB
     *
     * @throws IllegalArgumentException lod 不在 {1,2}
     */
    public static Limits limitsForLod(int lod) {
        if (lod == 1) {
            return new Limits(2000, 100L * 1024L);
        }
        if (lod == 2) {
            return new Limits(15000, 500L * 1024L);
        }
        throw new IllegalArgumentException("lod 只能是 1 或 2，实际 " + lod);
    }

    /**
     * 校验一个 GLB 字节流
     *
     * <p>容器级错误（magic / version / 长度 / chunk 结构 / JSON 解析）会提前返回 ——
     * 结构都不对时继续读 meshes 只会拿到一串「空指针式」的次生错误，反而掩盖真正原因。
     *
     * @param glb 完整文件内容，允许为 null（返回「文件为空」错误而不是抛异常，调用方统一看 errors）
     */
    public static Inspection inspect(byte[] glb) {
        List<String> errors = new ArrayList<>();
        List<String> materials = new ArrayList<>();
        boolean hasTexture = false;
        Integer textureMaxSize = null;
        long triangles = 0L;
        Bbox bbox = null;
        int version = 0;
        int jsonChunkBytes = 0;

        if (glb == null || glb.length < 20) {
            errors.add("文件过小（" + (glb == null ? 0 : glb.length) + " 字节），不是有效 GLB");
            return new Inspection(version, jsonChunkBytes, triangles, null, materials, false, null, errors);
        }

        ByteBuffer buf = ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN);
        int magic = buf.getInt();
        version = buf.getInt();
        long declaredLength = Integer.toUnsignedLong(buf.getInt());

        if (magic != MAGIC_GLTF) {
            errors.add(String.format(Locale.ROOT,
                    "magic 不是 glTF（实际 0x%08X），可能是 .gltf 文本格式或损坏文件", magic));
        }
        if (version != 2) {
            errors.add("只支持 glTF 2.0，实际 version=" + version);
        }
        if (declaredLength != glb.length) {
            errors.add("头部声明长度 " + declaredLength + " 与实际 " + glb.length + " 不一致（文件被截断？）");
        }
        if (!errors.isEmpty()) {
            return new Inspection(version, jsonChunkBytes, triangles, null, materials, false, null, errors);
        }

        // ---- chunk 遍历：第一块必须 JSON，第二块（若有）必须 BIN ----
        JsonNode gltf = null;
        byte[] bin = null;
        int offset = 12;
        int chunkIndex = 0;
        while (offset + 8 <= glb.length) {
            int chunkLength = buf.getInt(offset);
            int chunkType = buf.getInt(offset + 4);
            offset += 8;
            if (chunkLength < 0 || (long) offset + chunkLength > glb.length) {
                errors.add("chunk 越界（声明 " + Integer.toUnsignedString(chunkLength)
                        + " 字节，剩余 " + (glb.length - offset) + "）");
                break;
            }
            if (chunkIndex == 0 && chunkType != CHUNK_TYPE_JSON) {
                errors.add(String.format(Locale.ROOT,
                        "第一块必须是 JSON chunk（0x%08X），实际 0x%08X", CHUNK_TYPE_JSON, chunkType));
            }
            if (chunkIndex == 1 && chunkType != CHUNK_TYPE_BIN) {
                errors.add(String.format(Locale.ROOT,
                        "第二块必须是 BIN chunk（0x%08X），实际 0x%08X", CHUNK_TYPE_BIN, chunkType));
            }
            if (chunkType == CHUNK_TYPE_JSON && gltf == null) {
                jsonChunkBytes = chunkLength;
                String text = new String(glb, offset, chunkLength, StandardCharsets.UTF_8);
                try {
                    gltf = JsonUtils.parseTree(text);
                } catch (Exception e) {
                    errors.add("JSON chunk 解析失败：" + e.getMessage());
                }
            } else if (chunkType == CHUNK_TYPE_BIN && bin == null) {
                bin = new byte[chunkLength];
                System.arraycopy(glb, offset, bin, 0, chunkLength);
            }
            offset += chunkLength;
            chunkIndex++;
        }
        if (gltf == null) {
            if (errors.isEmpty()) {
                errors.add("没有找到 JSON chunk");
            }
            return new Inspection(version, jsonChunkBytes, triangles, null, materials, false, null, errors);
        }
        if (jsonChunkBytes == 0) {
            errors.add("JSON chunk 为空");
        }

        // ---- 面数 ----
        triangles = countTriangles(gltf);
        if (triangles <= 0) {
            errors.add("模型没有三角面（meshes 为空或 accessor 缺失）");
        }

        // ---- 包围盒 ----
        bbox = unionBbox(gltf);
        if (bbox == null) {
            errors.add("拿不到包围盒：POSITION accessor 缺少 min/max（Draco 压缩或导出异常），无法核对尺寸");
        } else if (bbox.maxSpan() <= 0) {
            errors.add("包围盒跨度为 0，模型是退化的（所有顶点重合）");
            bbox = null;
        }

        // ---- 材质 ----
        for (JsonNode material : gltf.path("materials")) {
            materials.add(material.path("name").asText(""));
        }

        // ---- 贴图 ----
        JsonNode images = gltf.path("images");
        hasTexture = images.isArray() && !images.isEmpty();
        JsonNode bufferViews = gltf.path("bufferViews");
        for (JsonNode image : images) {
            String name = image.path("name").asText("");
            String uri = image.path("uri").asText("");
            if (!uri.isBlank()) {
                // 静态服务只发 GLB 这一个文件，外部贴图在运行时必然是 404，必须内嵌
                errors.add("贴图「" + name + "」使用外部 URI（" + uri + "），GLB 必须内嵌贴图");
                continue;
            }
            int bvIndex = image.path("bufferView").asInt(-1);
            if (bvIndex < 0 || bvIndex >= bufferViews.size()) {
                errors.add("贴图「" + name + "」没有内嵌 bufferView");
                continue;
            }
            JsonNode view = bufferViews.get(bvIndex);
            int start = view.path("byteOffset").asInt(0);
            int length = view.path("byteLength").asInt(0);
            if (bin == null || start < 0 || length <= 0 || (long) start + length > bin.length) {
                errors.add("贴图「" + name + "」的数据超出 BIN chunk 范围");
                continue;
            }
            int[] size = readImageSize(bin, start, length);
            if (size == null) {
                // 估不出就跳过尺寸判定（validate-glb.py 同样只对可解析头部的 PNG/JPEG 判）
                continue;
            }
            int side = Math.max(size[0], size[1]);
            textureMaxSize = textureMaxSize == null ? side : Math.max(textureMaxSize, side);
            if (side > MAX_TEXTURE_SIZE) {
                errors.add("贴图「" + name + "」" + size[0] + "x" + size[1] + " 超过 "
                        + MAX_TEXTURE_SIZE + " 上限（品牌色建议用纯色材质，不要贴图）");
            }
        }

        return new Inspection(version, jsonChunkBytes, triangles, bbox, materials,
                hasTexture, textureMaxSize, errors);
    }

    /**
     * 三角面数：遍历 meshes[].primitives[]，用 indices.accessor.count 换算；
     * 无 indices 时退回 POSITION accessor.count。
     *
     * <p>只统计三角形图元（mode=4 取 count/3，strip/fan 取 count-2），点/线图元不是面，不计。
     */
    private static long countTriangles(JsonNode gltf) {
        JsonNode accessors = gltf.path("accessors");
        long total = 0L;
        for (JsonNode mesh : gltf.path("meshes")) {
            for (JsonNode primitive : mesh.path("primitives")) {
                int mode = primitive.path("mode").asInt(MODE_TRIANGLES);
                JsonNode indices = primitive.get("indices");
                JsonNode accessorIndex = indices != null && indices.isInt() ? indices
                        : primitive.path("attributes").get("POSITION");
                if (accessorIndex == null || !accessorIndex.isInt()) {
                    continue;
                }
                int index = accessorIndex.asInt();
                if (index < 0 || index >= accessors.size()) {
                    continue;
                }
                int count = accessors.get(index).path("count").asInt(0);
                if (count <= 0) {
                    continue;
                }
                if (mode == MODE_TRIANGLES) {
                    total += count / 3L;
                } else if (mode == MODE_TRIANGLE_STRIP || mode == MODE_TRIANGLE_FAN) {
                    total += Math.max(0, count - 2);
                }
            }
        }
        return total;
    }

    /**
     * 包围盒：把所有被 primitive 引用的 POSITION accessor 的 min/max 取并集。
     *
     * <p>返回 {@code (w, h, d) = (x 跨度, y 跨度, z 跨度)} —— glTF 是 Y-up，
     * 这与 scripts/product-3d/build_product_models.py 里「glTF 坐标 x=宽, y=高, z=厚」一致。
     *
     * @return 没有任何可用 min/max 时返回 null
     */
    private static Bbox unionBbox(JsonNode gltf) {
        Set<Integer> positionAccessors = new LinkedHashSet<>();
        for (JsonNode mesh : gltf.path("meshes")) {
            for (JsonNode primitive : mesh.path("primitives")) {
                JsonNode position = primitive.path("attributes").get("POSITION");
                if (position != null && position.isInt()) {
                    positionAccessors.add(position.asInt());
                }
            }
        }
        if (positionAccessors.isEmpty()) {
            return null;
        }
        JsonNode accessors = gltf.path("accessors");
        double[] lo = {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY};
        double[] hi = {Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
        boolean any = false;
        for (Integer index : positionAccessors) {
            if (index < 0 || index >= accessors.size()) {
                continue;
            }
            JsonNode accessor = accessors.get(index);
            JsonNode min = accessor.path("min");
            JsonNode max = accessor.path("max");
            if (!min.isArray() || min.size() < 3 || !max.isArray() || max.size() < 3) {
                continue;
            }
            any = true;
            for (int axis = 0; axis < 3; axis++) {
                lo[axis] = Math.min(lo[axis], min.get(axis).asDouble());
                hi[axis] = Math.max(hi[axis], max.get(axis).asDouble());
            }
        }
        if (!any) {
            return null;
        }
        return new Bbox(hi[0] - lo[0], hi[1] - lo[1], hi[2] - lo[2]);
    }

    /**
     * 从内嵌图片的字节头读宽高（只认 PNG / JPEG，其他格式返回 null）
     *
     * <p>比「按 byteLength 粗估」准确得多，且不需要 ImageIO（ImageIO 会为了读个头把整张图解出来）。
     */
    private static int[] readImageSize(byte[] bin, int start, int length) {
        // PNG：89 50 4E 47 ... IHDR 的宽高在 16~23 字节，大端
        if (length >= 24
                && (bin[start] & 0xFF) == 0x89 && bin[start + 1] == 'P' && bin[start + 2] == 'N' && bin[start + 3] == 'G') {
            int width = readIntBigEndian(bin, start + 16);
            int height = readIntBigEndian(bin, start + 20);
            return width > 0 && height > 0 ? new int[]{width, height} : null;
        }
        // JPEG：FF D8 开头，扫到 SOF0/1/2 段（C0/C1/C2），段内 1 字节精度 + 2 字节高 + 2 字节宽
        if (length >= 4 && (bin[start] & 0xFF) == 0xFF && (bin[start + 1] & 0xFF) == 0xD8) {
            int i = start + 2;
            int end = start + length;
            while (i + 9 < end) {
                if ((bin[i] & 0xFF) != 0xFF) {
                    i++;
                    continue;
                }
                int marker = bin[i + 1] & 0xFF;
                if (marker == 0xC0 || marker == 0xC1 || marker == 0xC2) {
                    int height = readUnsignedShortBigEndian(bin, i + 5);
                    int width = readUnsignedShortBigEndian(bin, i + 7);
                    return width > 0 && height > 0 ? new int[]{width, height} : null;
                }
                int segmentLength = readUnsignedShortBigEndian(bin, i + 2);
                if (segmentLength < 2) {
                    return null;
                }
                i += 2 + segmentLength;
            }
        }
        return null;
    }

    private static int readIntBigEndian(byte[] bytes, int offset) {
        return ((bytes[offset] & 0xFF) << 24) | ((bytes[offset + 1] & 0xFF) << 16)
                | ((bytes[offset + 2] & 0xFF) << 8) | (bytes[offset + 3] & 0xFF);
    }

    private static int readUnsignedShortBigEndian(byte[] bytes, int offset) {
        return ((bytes[offset] & 0xFF) << 8) | (bytes[offset + 1] & 0xFF);
    }

}
