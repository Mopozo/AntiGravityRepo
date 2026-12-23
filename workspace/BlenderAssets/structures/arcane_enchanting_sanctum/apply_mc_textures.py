"""Apply crisp 16x16 official Minecraft 26.3 block textures to arcane_enchanting_sanctum.blend.

- Generates world-aligned 1-block-per-tile box UVs on every mesh.
- Splits top/bottom vs side faces for iconic multi-face MC blocks (enchanting_table, bookshelf, logs, barrel, etc.).
- Crops animated vertical strip PNGs (height > width) to frame 0 so both .blend and .glb look crisp.
- Uses Closest (nearest-neighbor) filtering, proper alpha/emission, and packs all textures into the .blend.
"""
from __future__ import annotations

import os
import sys
import bpy

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
TEX_SRC_DIR = os.path.abspath(os.path.join(SCRIPT_DIR, "..", "..", "_mc_textures", "block"))
TEX_FLAT_DIR = os.path.abspath(os.path.join(SCRIPT_DIR, "..", "..", "_mc_textures", "block_flat"))
BLEND_PATH = os.path.join(SCRIPT_DIR, "output", "arcane_enchanting_sanctum.blend")
GLB_PATH = os.path.join(SCRIPT_DIR, "output", "arcane_enchanting_sanctum.glb")
RENDERS_DIR = os.path.join(SCRIPT_DIR, "output", "renders")

# Base block -> (side_tex, top_tex_or_None)
EXACT_TEX_MAP = {
    "barrel": ("barrel_side", "barrel_top"),
    "basalt": ("basalt_side", "basalt_top"),
    "bookshelf": ("bookshelf", "oak_planks"),
    "chain": ("iron_chain", None),
    "chest": ("oak_planks", None),
    "chiseled_bookshelf": ("chiseled_bookshelf_occupied", "chiseled_bookshelf_top"),
    "crafting_table": ("crafting_table_front", "crafting_table_top"),
    "cyan_stained_glass_pane": ("cyan_stained_glass", None),
    "dark_oak_fence": ("dark_oak_planks", None),
    "dark_oak_log": ("dark_oak_log", "dark_oak_log_top"),
    "dark_oak_slab": ("dark_oak_planks", None),
    "dark_oak_stairs": ("dark_oak_planks", None),
    "decorated_pot": ("terracotta", None),
    "deepslate_brick_slab": ("deepslate_bricks", None),
    "deepslate_brick_stairs": ("deepslate_bricks", None),
    "deepslate_brick_wall": ("deepslate_bricks", None),
    "enchanting_table": ("enchanting_table_side", "enchanting_table_top"),
    "flowering_azalea": ("flowering_azalea_side", "flowering_azalea_top"),
    "lectern": ("lectern_front", "lectern_top"),
    "lodestone": ("lodestone_side", "lodestone_top"),
    "magenta_stained_glass_pane": ("magenta_stained_glass", None),
    "moss_carpet": ("moss_block", None),
    "ochre_froglight": ("ochre_froglight_side", "ochre_froglight_top"),
    "oxidized_cut_copper_slab": ("oxidized_cut_copper", None),
    "oxidized_cut_copper_stairs": ("oxidized_cut_copper", None),
    "polished_blackstone_brick_stairs": ("polished_blackstone_bricks", None),
    "polished_blackstone_brick_wall": ("polished_blackstone_bricks", None),
    "potted_allium": ("allium", None),
    "purple_stained_glass_pane": ("purple_stained_glass", None),
    "purpur_pillar": ("purpur_pillar_side", "purpur_pillar_top"),
    "purpur_stairs": ("purpur_block", None),
    "quartz_slab": ("quartz_block_bottom", None),
    "quartz_stairs": ("quartz_block_bottom", None),
    "reinforced_deepslate": ("reinforced_deepslate_side", "reinforced_deepslate_top"),
    "sculk_catalyst": ("sculk_catalyst_side", "sculk_catalyst_top"),
    "sculk_sensor": ("sculk_sensor_side", "sculk_sensor_top"),
    "smooth_quartz": ("quartz_block_bottom", None),
    "soul_campfire": ("soul_campfire_log_lit", None),
    "spruce_stairs": ("spruce_planks", None),
    "stripped_dark_oak_log": ("stripped_dark_oak_log", "stripped_dark_oak_log_top"),
    "tuff_brick_wall": ("tuff_bricks", None),
    "water": ("water_still", None),
    "water_cauldron": ("cauldron_side", None),
}

EMISSIVE_STRENGTH = {
    "sea_lantern": 2.4,
    "ochre_froglight": 2.6,
    "soul_lantern": 3.5,
    "lantern": 3.5,
    "crying_obsidian": 1.4,
    "amethyst_cluster": 2.0,
    "amethyst_block": 0.25,
    "budding_amethyst": 0.4,
    "beacon": 3.2,
    "end_rod": 2.6,
    "purple_candle": 2.8,
    "cyan_candle": 2.8,
    "oxidized_copper_bulb": 2.2,
    "purple_stained_glass": 0.9,
    "purple_stained_glass_pane": 0.9,
    "magenta_stained_glass": 1.1,
    "magenta_stained_glass_pane": 1.1,
    "white_stained_glass": 0.55,
    "cyan_stained_glass": 0.85,
    "cyan_stained_glass_pane": 0.85,
    "water": 0.2,
    "sculk_catalyst": 0.55,
    "sculk_sensor": 1.4,
    "sculk": 0.35,
    "soul_campfire": 3.2,
    "enchanting_table": 0.65,
    "gilded_blackstone": 0.3,
}

GLASS_BLOCKS = {
    "purple_stained_glass", "purple_stained_glass_pane",
    "magenta_stained_glass", "magenta_stained_glass_pane",
    "white_stained_glass", "white_stained_glass_pane",
    "cyan_stained_glass", "cyan_stained_glass_pane",
    "water",
}

CUTOUT_BLOCKS = {
    "oxidized_copper_grate", "iron_bars", "chain", "amethyst_cluster",
    "spore_blossom", "allium", "blue_orchid", "fern", "potted_allium",
    "soul_lantern", "lantern", "soul_campfire", "flowering_azalea",
    "flowering_azalea_leaves", "azalea_leaves", "lily_pad",
}


def _resolve_tex_path(tex_name: str) -> str | None:
    cand = os.path.join(TEX_SRC_DIR, f"{tex_name}.png")
    if os.path.isfile(cand):
        return cand
    # Fallback variations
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
        # Animated vertical strip (e.g. 16x64): crop top WxW frame (in Blender pixels, y=0 is bottom, so top frame is rows h-w..h)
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

    # Subtle AO multiply so voxel corners stay crisp and readable
    emit_str = EMISSIVE_STRENGTH.get(base_block, 0.0)
    if base_block not in GLASS_BLOCKS and emit_str < 1.5:
        ao = nt.nodes.new("ShaderNodeAmbientOcclusion")
        ao.samples = 8
        ao.inputs["Distance"].default_value = 1.2
        mix_ao = nt.nodes.new("ShaderNodeMix")
        mix_ao.data_type = "RGBA"
        mix_ao.blend_type = "MULTIPLY"
        mix_ao.inputs["Factor"].default_value = 0.28
        nt.links.new(tex.outputs["Color"], mix_ao.inputs["A"])
        nt.links.new(ao.outputs["AO"], mix_ao.inputs["B"])
        nt.links.new(mix_ao.outputs["Result"], bsdf.inputs["Base Color"])
    else:
        nt.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])

    if emit_str > 0.0:
        nt.links.new(tex.outputs["Color"], bsdf.inputs["Emission Color"])
        bsdf.inputs["Emission Strength"].default_value = emit_str

    if base_block in GLASS_BLOCKS:
        bsdf.inputs["Roughness"].default_value = 0.12
        bsdf.inputs["Alpha"].default_value = 0.62
        mat.blend_method = "BLEND" if hasattr(mat, "blend_method") else "OPAQUE"
    elif base_block in CUTOUT_BLOCKS:
        nt.links.new(tex.outputs["Alpha"], bsdf.inputs["Alpha"])
        bsdf.inputs["Roughness"].default_value = 0.65
    else:
        bsdf.inputs["Roughness"].default_value = 0.72
        if "copper" in base_block or "iron" in base_block or "gilded" in base_block or "lodestone" in base_block:
            bsdf.inputs["Metallic"].default_value = 0.45

    mat_cache[key] = mat
    return mat


def _apply_box_uvs(mesh: bpy.types.Mesh) -> None:
    """Assign 1-block-per-tile world-aligned box UVs to every polygon loop."""
    uv_layer = mesh.uv_layers.active or mesh.uv_layers.new(name="UVMap")
    verts = mesh.vertices
    for poly in mesh.polygons:
        nx, ny, nz = abs(poly.normal.x), abs(poly.normal.y), abs(poly.normal.z)
        for loop_idx in poly.loop_indices:
            co = verts[mesh.loops[loop_idx].vertex_index].co
            if nz >= nx and nz >= ny:
                # Top / bottom face: project X, Y
                u, v = co.x + 0.5, co.y + 0.5
            elif nx >= ny:
                # East / West face: project Y, Z
                u, v = co.y + 0.5, co.z + 0.5
            else:
                # North / South face: project X, Z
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

    # Pack all images so .blend is 100% self-contained
    bpy.ops.file.pack_all()

    # Ensure VIEW_3D is set to MATERIAL shading with scene lights & cavity before saving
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

    # Re-render 6 camera views with real MC textures
    os.makedirs(RENDERS_DIR, exist_ok=True)
    for cname in ("Cam_Hero_Front_34", "Cam_Front_East_34", "Cam_Top_Plan", "Cam_Side_Profile", "Cam_Rear_North_34", "Cam_Close_Focus"):
        cobj = bpy.data.objects.get(cname)
        if cobj:
            scene.camera = cobj
            scene.render.filepath = os.path.join(RENDERS_DIR, f"{cname}.png")
            bpy.ops.render.render(write_still=True)
    if cam_hero:
        scene.camera = cam_hero

    # Export updated .glb with packed textures & save .blend
    bpy.ops.export_scene.gltf(filepath=GLB_PATH, export_format="GLB", export_image_format="AUTO")
    bpy.ops.wm.save_as_mainfile(filepath=BLEND_PATH)
    print(f"TEXTURES_APPLIED: objs={textured_objs} unique_imgs={len(img_cache)} unique_mats={len(mat_cache)} missing={sorted(missing_blocks)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
