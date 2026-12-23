"""Apply crisp 16x16 official Minecraft block textures to frozen_ravine_skygen_island.blend.

- Generates world-aligned 1-block-per-tile box UVs on every mesh.
- Preserves translucent alpha for stained glass encasement & cracked-ice ravine windows so the
  darker-blue core and deep chasm glow remain clearly visible in Blender.
- Packs all textures into the .blend, bakes MATERIAL viewport shading, re-renders 6 views, and exports .glb.
"""
from __future__ import annotations

import os
import bpy

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
TEX_SRC_DIR = os.path.abspath(os.path.join(SCRIPT_DIR, "..", "..", "_mc_textures", "block"))
TEX_FLAT_DIR = os.path.abspath(os.path.join(SCRIPT_DIR, "..", "..", "_mc_textures", "block_flat"))
BLEND_PATH = os.path.join(SCRIPT_DIR, "output", "frozen_ravine_skygen_island.blend")
GLB_PATH = os.path.join(SCRIPT_DIR, "output", "frozen_ravine_skygen_island.glb")
RENDERS_DIR = os.path.join(SCRIPT_DIR, "output", "renders")

EXACT_TEX_MAP = {
    "acacia_wood": ("acacia_log", "acacia_log"),
    "oak_wood": ("oak_log", "oak_log"),
    "stripped_spruce_wood": ("stripped_spruce_log", "stripped_spruce_log"),
    "spruce_stairs": ("spruce_planks", None),
    "spruce_slab": ("spruce_planks", None),
    "oak_stairs": ("oak_planks", None),
    "oak_slab": ("oak_planks", None),
    "snow_block": ("snow", None),
    "quartz_stairs": ("quartz_block_bottom", None),
    "quartz_slab": ("quartz_block_bottom", None),
    "prismarine_wall": ("prismarine", None),
    "prismarine_brick_slab": ("prismarine_bricks", None),
    "prismarine_brick_stairs": ("prismarine_bricks", None),
    "spruce_fence": ("spruce_planks", None),
    "chain": ("iron_chain", None),
    "light_blue_stained_glass_pane": ("light_blue_stained_glass", None),
    "blue_stained_glass_pane": ("blue_stained_glass", None),
    "cyan_stained_glass_pane": ("cyan_stained_glass", None),
    "deepslate": ("deepslate", "deepslate_top"),
}

EMISSIVE_STRENGTH = {
    "sea_lantern": 2.2,
    "soul_lantern": 3.4,
    "beacon": 3.0,
    "end_rod": 2.4,
    "blue_ice": 0.12,
}

GLASS_BLOCKS = {
    "ice",
    "blue_stained_glass",
    "blue_stained_glass_pane",
    "cyan_stained_glass",
    "cyan_stained_glass_pane",
    "light_blue_stained_glass",
    "light_blue_stained_glass_pane",
    "white_stained_glass",
    "gray_stained_glass",
    "black_stained_glass",
}

CUTOUT_BLOCKS = {
    "chain",
    "soul_lantern",
    "lantern",
    "beacon",
    "end_rod",
}


def _resolve_tex_path(tex_name: str) -> str | None:
    cand = os.path.join(TEX_SRC_DIR, f"{tex_name}.png")
    if os.path.isfile(cand):
        return cand
    for suffix in ("_side", "_front", "_top", "_on", "_lit"):
        c2 = os.path.join(TEX_SRC_DIR, f"{tex_name}{suffix}.png")
        if os.path.isfile(c2):
            return c2
    return None


def _load_square_image(tex_name: str, img_cache: dict[str, bpy.types.Image]) -> bpy.types.Image | None:
    if tex_name in img_cache:
        return img_cache[tex_name]
    src = _resolve_tex_path(tex_name)
    if not src:
        return None
    os.makedirs(TEX_FLAT_DIR, exist_ok=True)
    img = bpy.data.images.load(src, check_existing=True)
    w, h = img.size[0], img.size[1]
    if w > 0 and h > w:
        flat_path = os.path.join(TEX_FLAT_DIR, f"{tex_name}.png")
        new_img = bpy.data.images.new(name=f"mc_{tex_name}", width=w, height=w, alpha=True)
        px = list(img.pixels[:])
        start_row = h - w
        row_stride = w * 4
        new_img.pixels[:] = px[start_row * row_stride : h * row_stride]
        new_img.filepath_raw = flat_path
        new_img.file_format = "PNG"
        new_img.save()
        bpy.data.images.remove(img)
        img = bpy.data.images.load(flat_path, check_existing=True)
    img.colorspace_settings.name = "sRGB"
    img_cache[tex_name] = img
    return img


def _make_mc_material(base_block: str, tex_name: str, img_cache: dict, mat_cache: dict) -> bpy.types.Material | None:
    key = f"MC_{base_block}__{tex_name}"
    if key in mat_cache:
        return mat_cache[key]
    img = _load_square_image(tex_name, img_cache)
    if img is None:
        return None

    mat = bpy.data.materials.new(name=key)
    nt = mat.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])

    tex = nt.nodes.new("ShaderNodeTexImage")
    tex.image = img
    tex.interpolation = "Closest"
    tex.extension = "REPEAT"

    emit_str = EMISSIVE_STRENGTH.get(base_block, 0.0)
    if base_block not in GLASS_BLOCKS and emit_str < 1.5:
        ao = nt.nodes.new("ShaderNodeAmbientOcclusion")
        ao.samples = 8
        ao.inputs["Distance"].default_value = 1.2
        mix_ao = nt.nodes.new("ShaderNodeMix")
        mix_ao.data_type = "RGBA"
        mix_ao.blend_type = "MULTIPLY"
        mix_ao.inputs["Factor"].default_value = 0.25
        nt.links.new(tex.outputs["Color"], mix_ao.inputs["A"])
        nt.links.new(ao.outputs["AO"], mix_ao.inputs["B"])
        nt.links.new(mix_ao.outputs["Result"], bsdf.inputs["Base Color"])
    else:
        nt.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])

    if emit_str > 0.0:
        nt.links.new(tex.outputs["Color"], bsdf.inputs["Emission Color"])
        bsdf.inputs["Emission Strength"].default_value = emit_str

    if base_block in GLASS_BLOCKS:
        bsdf.inputs["Roughness"].default_value = 0.10
        # Keep stained glass encasement crisp yet translucent so dark-blue core & ravine depth read clearly
        bsdf.inputs["Alpha"].default_value = 0.42 if base_block != "ice" else 0.58
        if hasattr(mat, "blend_method"):
            mat.blend_method = "BLEND"
    elif base_block in CUTOUT_BLOCKS:
        nt.links.new(tex.outputs["Alpha"], bsdf.inputs["Alpha"])
        bsdf.inputs["Roughness"].default_value = 0.55
    else:
        bsdf.inputs["Roughness"].default_value = 0.45 if "ice" in base_block else 0.72

    mat_cache[key] = mat
    return mat


def _apply_box_uvs(mesh: bpy.types.Mesh) -> None:
    uv_layer = mesh.uv_layers.active or mesh.uv_layers.new(name="UVMap")
    verts = mesh.vertices
    for poly in mesh.polygons:
        nx, ny, nz = abs(poly.normal.x), abs(poly.normal.y), abs(poly.normal.z)
        for loop_idx in poly.loop_indices:
            co = verts[mesh.loops[loop_idx].vertex_index].co
            if nz >= nx and nz >= ny:
                u, v = co.x + 0.5, co.y + 0.5
            elif nx >= ny:
                u, v = co.y + 0.5, co.z + 0.5
            else:
                u, v = co.x + 0.5, co.z + 0.5
            uv_layer.data[loop_idx].uv = (u, v)


def main() -> int:
    bpy.ops.wm.open_mainfile(filepath=BLEND_PATH)
    img_cache: dict[str, bpy.types.Image] = {}
    mat_cache: dict[str, bpy.types.Material] = {}
    textured_objs = 0
    missing_blocks = set()

    for obj in bpy.data.objects:
        if obj.type != "MESH" or "mc_block" not in obj:
            continue
        bstate = str(obj["mc_block"])
        base = bstate.replace("minecraft:", "").split("[")[0]
        if base in EXACT_TEX_MAP:
            side_tex, top_tex = EXACT_TEX_MAP[base]
        else:
            side_tex, top_tex = base, None

        side_mat = _make_mc_material(base, side_tex, img_cache, mat_cache)
        top_mat = _make_mc_material(base, top_tex, img_cache, mat_cache) if top_tex else None
        if side_mat is None:
            missing_blocks.add(base)
            continue

        mesh = obj.data
        _apply_box_uvs(mesh)
        mesh.materials.clear()
        mesh.materials.append(side_mat)
        if top_mat is not None:
            mesh.materials.append(top_mat)
            for poly in mesh.polygons:
                poly.material_index = 1 if abs(poly.normal.z) > 0.7 else 0
        else:
            for poly in mesh.polygons:
                poly.material_index = 0
        textured_objs += 1

    bpy.ops.file.pack_all()

    scene = bpy.context.scene
    cam_hero = bpy.data.objects.get("Cam_Hero_Front_34")
    if cam_hero:
        scene.camera = cam_hero
    for screen in bpy.data.screens:
        for area in screen.areas:
            if area.type == "VIEW_3D":
                space = area.spaces.active
                if space and hasattr(space, "shading"):
                    space.shading.type = "MATERIAL"
                    space.shading.use_scene_lights = True
                    space.shading.use_scene_world = False
                    space.shading.show_cavity = True
                    space.clip_end = 500.0
                if cam_hero and space and space.region_3d:
                    space.region_3d.view_perspective = "CAMERA"

    os.makedirs(RENDERS_DIR, exist_ok=True)
    for cname in (
        "Cam_Hero_Front_34",
        "Cam_Front_East_34",
        "Cam_Top_Plan",
        "Cam_Side_Profile",
        "Cam_Rear_North_34",
        "Cam_Close_Focus",
    ):
        cobj = bpy.data.objects.get(cname)
        if cobj:
            scene.camera = cobj
            scene.render.filepath = os.path.join(RENDERS_DIR, f"{cname}.png")
            bpy.ops.render.render(write_still=True)
    if cam_hero:
        scene.camera = cam_hero

    bpy.ops.export_scene.gltf(filepath=GLB_PATH, export_format="GLB", export_image_format="AUTO")
    bpy.ops.wm.save_as_mainfile(filepath=BLEND_PATH)
    print(f"[MC_TEX] Textured {textured_objs} mesh object(s) | Missing: {sorted(missing_blocks)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
