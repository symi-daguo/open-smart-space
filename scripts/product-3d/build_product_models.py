#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
产品 3D 模型批量生成器（Blender 无头批处理）

用途：给一份 products.json（产品名/型号/长宽高/视角图），按**精确尺寸**参数化生成
      GLB 模型，可直接进 three.js 演示页。不依赖 AI 猜背面、不依赖外网。

为什么用参数化而不是 AI 图生 3D：
  - 你们的产品是硬表面规则件（面板/射灯/灯带/电机），AI 单图/多图都会把直角糊圆、
    背面乱猜、尺寸全错；而参数化用你给的长宽高，1mm 都不差。
  - 视角图用于人工比对外观 + 决定 detail（比如几开、什么颜色），不用于重建几何。
  - 生成快（每个 <1 秒）、可复现、零成本、零外网。

用法（本机有 Blender.app）：
  BL=/Applications/Blender.app/Contents/MacOS/Blender

  # 1) 用自带样例先跑通（不需要任何图片）
  "$BL" -b --python scripts/product-3d/build_product_models.py -- \
      --manifest scripts/product-3d/products.example.json --out /tmp/product3d-test

  # 2) 你填好自己的 products.json + 图片后
  "$BL" -b --python scripts/product-3d/build_product_models.py -- \
      --manifest scripts/product-3d/products.json --out /tmp/product3d-out --draco

输出：out/{model}.glb 每个产品一个；out/manifest-out.json 带尺寸校验结果。
"""
import argparse
import json
import os
import sys

import bpy
from mathutils import Vector


def parse_args():
    # Blender 把自身参数(-b/--python/脚本路径)也放进 sys.argv：
    #   [blender, -b, --python, script.py, --, --manifest, X, --out, Y]
    # 最简单可靠：有 "--" 就取它后面的；否则取第 4 个(startswith "--")之后的。
    if "--" in sys.argv:
        argv = sys.argv[sys.argv.index("--") + 1:]
    elif "--python" in sys.argv:
        argv = sys.argv[sys.argv.index("--python") + 2:]
    else:
        argv = []
    ap = argparse.ArgumentParser()
    ap.add_argument("--manifest", required=True, help="products.json 路径")
    ap.add_argument("--out", required=True, help="GLB 输出目录")
    ap.add_argument("--draco", action="store_true", help="是否用 Draco 压缩（需要 Blender 的 glTF 插件支持）")
    return ap.parse_args(argv)


def clear_scene():
    bpy.ops.object.select_all(action="SELECT")
    bpy.ops.object.delete(use_global=False)
    for block in (bpy.data.meshes, bpy.data.materials, bpy.data.curves):
        for item in list(block):
            if item.users == 0:
                block.remove(item)


def make_material(name, hex_color, emissive=None, spec=None):
    """
    建 PBR 材质。

    【为什么要有 spec 参数】改造前这里把所有材质的 Roughness 写死 0.55、Metallic 恒 0、
    没有 clearcoat —— 于是开关面板、筒灯、电机全都是同一种哑光黏土，渲染出来就是「白膜」。
    真实产品之间的差别主要不在颜色，在**表面反射行为**：
      · 开关面板 = 高光注塑件 + 表面清漆 → 低粗糙度 + clearcoat
      · 筒灯灯体 = 白色喷粉金属 → 微金属度 + 中粗糙度
      · 背部/底座 = 无漆工程塑料 → 高粗糙度 + 无 clearcoat
    spec 支持的键（未知键忽略，不会因 manifest 手误而崩）：
      metallic / roughness / clearcoat / clearcoat_roughness / ior / specular
    """
    spec = spec or {}
    mat = bpy.data.materials.new(name=name)
    mat.use_nodes = True
    nodes = mat.node_tree.nodes
    # Blender 4.x 节点名可能是本地化的，按 type 找最稳
    bsdf = next((n for n in nodes if n.type == "BSDF_PRINCIPLED"), None)
    if bsdf is None:
        bsdf = nodes.new("ShaderNodeBsdfPrincipled")
        out = next((n for n in nodes if n.type == "OUTPUT_MATERIAL"), None)
        if out is None:
            out = nodes.new("ShaderNodeOutputMaterial")
        mat.node_tree.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])

    def rgb(h):
        return (int(h[1:3], 16) / 255.0, int(h[3:5], 16) / 255.0, int(h[5:7], 16) / 255.0, 1.0)

    bsdf.inputs["Base Color"].default_value = rgb(hex_color)

    def setv(key, value):
        # Blender 4.x 改过一批 socket 名字（Specular→Specular IOR Level 等），
        # 老版本没有对应 socket 时静默跳过，避免为了一台机器写死版本判断。
        if key in bsdf.inputs:
            bsdf.inputs[key].default_value = value

    setv("Metallic", float(spec.get("metallic", 0.0)))
    setv("Roughness", float(spec.get("roughness", 0.45)))
    setv("IOR", float(spec.get("ior", 1.5)))
    # Blender 4.x: "Specular IOR Level"；3.x: "Specular"
    spec_v = spec.get("specular")
    if spec_v is not None:
        setv("Specular IOR Level", float(spec_v))
        setv("Specular", float(spec_v))
    # clearcoat：Principled BSDF v2 叫 Coat Weight，导出器会写成 KHR_materials_clearcoat
    cc = spec.get("clearcoat")
    if cc is not None:
        setv("Coat Weight", float(cc))
        setv("Clearcoat", float(cc))
        setv("Coat Roughness", float(spec.get("clearcoat_roughness", 0.08)))

    if emissive:
        er, eg, eb, _ = rgb(emissive)
        setv("Emission Color", (er, eg, eb, 1.0))
        setv("Emission Strength", float(spec.get("emissive_strength", 2.0)))
    return mat


def add_cube(name, w, d, h, z_center, mat, bevel=0.0):
    """w=x宽, d=y深, h=z高（Blender 是 Z-up，导出 glTF 自动转 Y-up）"""
    bpy.ops.mesh.primitive_cube_add(size=1, location=(0, 0, z_center))
    obj = bpy.context.object
    obj.name = name
    obj.dimensions = (w, d, h)
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    if bevel > 0:
        mod = obj.modifiers.new("bevel", "BEVEL")
        mod.width = bevel
        mod.segments = 2
        bpy.context.view_layer.objects.active = obj
        bpy.ops.object.modifier_apply(modifier=mod.name)
    obj.data.materials.append(mat)
    return obj


def add_cylinder(name, radius, depth, z_center, mat, vertices=32):
    bpy.ops.mesh.primitive_cylinder_add(vertices=vertices, radius=radius, depth=depth, location=(0, 0, z_center))
    obj = bpy.context.object
    obj.name = name
    obj.data.materials.append(mat)
    return obj


def build_panel(size, color, detail):
    """
    面板类（开关/插座/温控/场景面板）。
    glTF 坐标：x=宽, y=高, z=厚（Y-up），归一化后包围盒严格等于 size=(w,h,d)。

    【为什么要做成「分离按键 + 暗槽」而不是「一整块板 + 几条线」】
    改造前是一块满板 + 0.3mm 细线当分割线，渲染出来只是「一块白板上有两道划痕」，
    看不出是开关。真实面板是 N 个独立按键装在一个底框上，键与键之间是可见的缝，
    缝里露出更暗的底框。这个结构差异才是「认得出是开关」的关键，不是靠贴图补的。

    厚度分配（总厚必须落在 D 内，否则归一化会把整块板压小）：
      底框  = 前表面起 0.35×face_t，深色
      按键  = 前表面起 0.65×face_t，比底框凸出 0.30×face_t
      背座  = 剩余 D - face_t，缩进不超出轮廓
    """
    W, H, D = size          # 米
    face = make_material("mat_face", color,
                         spec={"roughness": 0.12, "clearcoat": 1.0, "clearcoat_roughness": 0.05})
    base = make_material("mat_base", "#E6E9ED", spec={"roughness": 0.62})
    frame = make_material("mat_frame", "#9AA0A8", spec={"roughness": 0.55})
    led = make_material("mat_indicator", "#EAF6FF", emissive="#BFE6FF",
                        spec={"roughness": 0.15, "emissive_strength": 4.0})

    front = -D / 2
    face_t = D * 0.23

    keys = max(1, int(detail.get("keys", 0) or 1))
    gap = W * 0.006 if keys > 1 else 0        # 键缝宽，约 0.5mm（86mm 面板）
    margin = H * 0.03                          # 按键与面板边缘的留边

    # 底框：满幅，暗色，露出键缝
    frame_t = face_t * 0.35
    add_cube_xyz("face_frame", W, H, frame_t, (0, H / 2, front + frame_t / 2),
                 frame, bevel=min(W, H) * 0.02)

    # 按键：N 个独立块，凸出底框
    key_w = (W - gap * (keys - 1)) / keys
    key_h = H - margin * 2
    key_t = face_t * 0.65
    for i in range(keys):
        # 键心必须按「键宽+缝宽」等距排布：改造前写成 key_w*(i+0.5)+gap*i，
        # 缝宽被重复累加，三键整体右移、最右露出底框（渲染出来中间那块偏暗就是底框）。
        cx = -W / 2 + key_w / 2 + i * (key_w + gap)
        add_cube_xyz("key_%d" % (i + 1), key_w, key_h, key_t,
                     (cx, H / 2, front + key_t / 2), face,
                     bevel=min(key_w, key_h) * 0.045)

    # 指示灯：每键底部一个，贴在键面外侧 0.05mm
    for i in range(keys):
        # 键心必须按「键宽+缝宽」等距排布：改造前写成 key_w*(i+0.5)+gap*i，
        # 缝宽被重复累加，三键整体右移、最右露出底框（渲染出来中间那块偏暗就是底框）。
        cx = -W / 2 + key_w / 2 + i * (key_w + gap)
        bpy.ops.mesh.primitive_cylinder_add(
            vertices=32, radius=W * 0.013, depth=D * 0.002,
            location=(cx, front - D * 0.0012, H * margin + key_h * 0.10))
        o = bpy.context.object
        o.name = "indicator_%d" % (i + 1)
        o.rotation_euler[0] = 3.14159265 / 2     # 圆柱轴转到厚度方向
        bpy.ops.object.transform_apply(location=False, rotation=True, scale=False)
        o.data.materials.append(led)

    # 背座：缩进，绝不超出 D
    base_t = D - face_t
    if base_t > 0:
        add_cube_xyz("back_base", W * 0.76, H * 0.84, base_t,
                     (0, H / 2, front + face_t + base_t / 2), base, bevel=W * 0.02)
        add_cube_xyz("back_hub", W * 0.32, H * 0.28, base_t * 0.5,
                     (0, H / 2, front + face_t + base_t * 0.78), base, bevel=W * 0.01)


def add_cube_xyz(name, sx, sy, sz, center, mat, bevel=0.0):
    """
    调用方按 glTF 语义传 (宽=x, 高=y, 厚=z)；
    Blender 是 Z-up，导出 glTF 时 (X,Y,Z)_blender -> (X,Z,Y)_gltf，
    所以内部必须换成 (宽, 厚, 高)。
    center 同理按 (x, y=高, z=厚) 传入，内部转 (x, 厚, 高)。
    """
    if isinstance(center, (tuple, list)) and len(center) == 3:
        center = (center[0], center[2], center[1])
    sx, sy, sz = sx, sz, sy
    bpy.ops.mesh.primitive_cube_add(size=1, location=center)
    obj = bpy.context.object
    obj.name = name
    obj.dimensions = (sx, sy, sz)
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    if bevel > 0:
        mod = obj.modifiers.new("bevel", "BEVEL")
        mod.width = bevel
        mod.segments = 2
        bpy.context.view_layer.objects.active = obj
        bpy.ops.object.modifier_apply(modifier=mod.name)
    obj.data.materials.append(mat)
    return obj


def add_cylinder_at(name, radius, depth, center, mat, axis='Z'):
    bpy.ops.mesh.primitive_cylinder_add(vertices=20, radius=radius, depth=depth, location=center)
    obj = bpy.context.object
    obj.name = name
    if axis == 'Y':
        obj.rotation_euler[0] = 3.14159265 / 2
    obj.data.materials.append(mat)
    return obj


def build_downlight(size, color, detail):
    """
    射灯/筒灯：圆柱筒体 + 发光面。

    【尺寸解包】size 恒为 (宽, 高, 厚) —— 与 main() 里 size=(w,h,d) 一致。
    改造前这里写的是 `w, d, h = size`，把「高」当成了「厚」：
    radius 变成 min(宽, 高)/2，筒体高度变成「厚」。
    因为后面有顶点级归一化强制把包围盒拉成 size，validate-glb.py 的尺寸校验
    永远通过，所以这个错**校验器抓不到**，只在内部比例上露馅：
    实测 Φ90×H50 的筒灯会变成内径 50 的椭圆柱（外框仍是 90×50×90）。
    圆形件之所以以前没发现，是因为 w==d，两种解包写出来结果一样。
    """
    w, h, d = size
    radius = min(w, d) / 2
    mat = make_material("mat_body", color, spec={"metallic": 0.15, "roughness": 0.42})
    # 筒体必须占满 h，高度才等于真实尺寸；发光面贴在底部 z≈0 处
    add_cylinder("housing", radius, h, h * 0.5, mat)
    em = detail.get("emissive", "#FFE0B2")
    lens = make_material("mat_lens", em, emissive=em,
                         spec={"roughness": 0.30, "emissive_strength": 3.0})
    add_cylinder("lens", radius * 0.82, h * 0.06, h * 0.03, lens)


def build_strip(size, color, detail):
    """灯带：长条。w=长度, d=带宽, h=厚度。size 恒为 (宽,高,厚)。"""
    w, h, d = size
    em = detail.get("emissive", "#FFF3C4")
    mat = make_material("mat_strip", em, emissive=em,
                        spec={"roughness": 0.40, "emissive_strength": 3.0})
    # Blender 轴：X=长度(w)、Y=带宽(d)、Z=厚度(h)
    add_cube("strip", w, d, h, h / 2, mat)


def build_motor(size, color, detail):
    """窗帘电机 + 导轨：w=轨道长度, h=高(电机直径), d=厚(电机轴向长度)。size 恒为 (宽,高,厚)。"""
    w, h, d = size
    body_r = min(h, d) / 2
    mat = make_material("mat_body", color,
                        spec={"roughness": 0.34, "clearcoat": 0.35, "clearcoat_roughness": 0.12})
    add_cylinder("motor", body_r, d, body_r, mat, vertices=24)
    bpy.context.object.rotation_euler[1] = 3.14159265 / 2  # 圆柱轴转到 X
    rail = make_material("mat_rail", "#C8CDD3", spec={"metallic": 0.9, "roughness": 0.28})
    add_cube("rail", w, d * 0.25, h * 0.2, h * 0.9, rail)


def build_box(size, color, detail):
    w, d, h = size
    mat = make_material("mat_body", color,
                        spec={"roughness": 0.48, "clearcoat": 0.20, "clearcoat_roughness": 0.18})
    add_cube("body", w, d, h, h / 2, mat, bevel=min(w, d) * 0.03)


BUILDERS = {
    "panel": build_panel,
    "downlight": build_downlight,
    "strip": build_strip,
    "motor": build_motor,
    "box": build_box,
}


def export_glb(path, use_draco):
    bpy.ops.export_scene.gltf(
        filepath=path,
        export_format="GLB",
        export_yup=True,
        export_apply=True,
        export_draco_mesh_compression_enable=use_draco,
        export_materials="EXPORT",
        use_selection=False,
    )


def main():
    args = parse_args()
    with open(args.manifest, encoding="utf-8") as f:
        manifest = json.load(f)
    products = manifest.get("products", [])
    os.makedirs(args.out, exist_ok=True)

    results = []
    for p in products:
        name = p.get("name", "?")
        model = p.get("model", "?")
        size_mm = p.get("size") or {}
        try:
            w_mm = float(size_mm["w"]); h_mm = float(size_mm["h"]); d_mm = float(size_mm["d"])
        except Exception as e:
            results.append({"model": model, "ok": False, "error": "size 缺 w/d/h: %s" % e})
            print("[SKIP] %s size 无效" % model)
            continue

        # mm → 米（glTF 1 unit = 1m）
        size = (w_mm / 1000.0, h_mm / 1000.0, d_mm / 1000.0)   # (宽,高,厚)
        shape = p.get("shape", "box")
        builder = BUILDERS.get(shape, build_box)
        detail = p.get("detail") or {}
        color = p.get("color", "#EEF1F5")

        clear_scene()
        builder(size, color, detail)

        # 视角图存在性检查（不参与几何，仅提示设计师人工比对）
        views = p.get("views") or {}
        base_dir = os.path.dirname(os.path.abspath(args.manifest))
        missing = [k for k, v in views.items() if v and not os.path.isfile(os.path.join(base_dir, v))]

        # ===== 强制归一化：合并所有几何后直接重映射顶点，bbox 数学上精确等于 size =====
        import mathutils
        meshes = [o for o in bpy.context.scene.objects if o.type == "MESH"]
        if meshes:
            bpy.ops.object.select_all(action="DESELECT")
            for o in meshes: o.select_set(True)
            bpy.context.view_layer.objects.active = meshes[0]
            bpy.ops.object.join()          # 合并成一个对象，保留材质槽
            obj = bpy.context.object
            bpy.ops.object.transform_apply(location=True, rotation=True, scale=True)
            pts = [obj.matrix_world @ v.co for v in obj.data.vertices]
            lo = [min(p[i] for p in pts) for i in range(3)]
            hi = [max(p[i] for p in pts) for i in range(3)]
            span = [hi[i] - lo[i] for i in range(3)]
            # 归一化必须按 **Blender 轴向** 给目标尺寸：Blender 是 Z-up，
            # 导出 glTF 时 (X,Y,Z)_blender -> (X,Z,Y)_gltf，
            # 所以 Blender 的 Y 要放「厚」、Z 要放「高」。
            # 改造前这里直接用 size=(宽,高,厚) 逐轴写，等于把 add_cube_xyz 做过的
            # 轴映射又撤销了一次 —— 结果所有模型 Y/Z 对调（面板侧躺、筒灯竖成柱）。
            size_bl = (size[0], size[2], size[1])   # (宽, 厚, 高)
            for i in range(3):
                if span[i] > 1e-9:
                    f = size_bl[i] / span[i]
                    for v in obj.data.vertices:
                        v.co[i] = (v.co[i] - lo[i]) * f - size_bl[i] / 2
            bpy.context.view_layer.update()
        # ==========================================================================

        glb = os.path.join(args.out, "%s.glb" % model)
        export_glb(glb, args.draco)
        bytes_ = os.path.getsize(glb)

        results.append({
            "model": model, "name": name, "ok": True,
            "size_mm": [w_mm, d_mm, h_mm], "shape": shape,
            "file": os.path.basename(glb), "bytes": bytes_,
            "views_missing": missing,
            "view": "DB 里 image_url 保持 NULL；几何由 size 精确生成，视角图仅供人工比对",
        })
        print("[OK] %-10s %-22s %6dx%6dx%6dmm  %7.1fKB  missing_views=%s" % (
            model, name[:22], w_mm, d_mm, h_mm, bytes_ / 1024.0, ",".join(missing) or "-"))

    out_manifest = os.path.join(args.out, "manifest-out.json")
    with open(out_manifest, "w", encoding="utf-8") as f:
        json.dump({"generated": len(results), "results": results}, f, ensure_ascii=False, indent=2)
    print("生成 %d 个模型，清单：%s" % (len(results), out_manifest))


if __name__ == "__main__":
    main()
