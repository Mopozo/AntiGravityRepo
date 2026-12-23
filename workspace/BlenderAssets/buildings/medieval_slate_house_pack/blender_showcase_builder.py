"""Blender 5.3+ Combined Showcase Scene Builder for the 20-House Medieval Slate Pack.

Builds all 20 standalone houses into an organized 5x4 gallery grid (each house in its
own Blender collection), renders isolated Front-3/4 & Rear-3/4 thumbnails for all 20
houses plus a full-pack Overview Hero render, and saves `medieval_slate_house_pack.blend`.

Usage:
    python3.15 instructions/scripts/ag.py tool run blender_local \
        workspace/BlenderAssets/buildings/medieval_slate_house_pack/blender_showcase_builder.py \
        --clear --save workspace/BlenderAssets/buildings/medieval_slate_house_pack/output/medieval_slate_house_pack.blend
"""
from __future__ import annotations

import gzip
import json
import math
import os
import sys
import time
from typing import Dict, List, Set, Tuple

import bpy
from mathutils import Vector

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
BASE_HOUSE_DIR = os.path.normpath(os.path.join(SCRIPT_DIR, "..", "medieval_slate_house"))
for _d in (SCRIPT_DIR, BASE_HOUSE_DIR):
    if _d not in sys.path:
        sys.path.insert(0, _d)

from voxel_core import get_block_meta, parse_props
from blender_scene_builder import (
    _DIRS,
    _add_shaped_voxel,
    _aim_camera,
    _create_camera,
    _get_or_create_material,
    _pack_voxels_b64,
    mc_to_blender,
)

OUT_DIR = os.path.join(SCRIPT_DIR, "output")
MANIFEST_PATH = os.path.join(OUT_DIR, "pack_manifest.json")
RENDERS_DIR = os.path.join(OUT_DIR, "renders")
THUMBS_DIR = os.path.join(RENDERS_DIR, "thumbs")

GRID_COLS = 5
GRID_STEP_X = 32.0
GRID_STEP_Y = 32.0  # Blender +Y (North)


def _setup_pack_lighting_and_world(cam_col: bpy.types.Collection) -> None:
    scene = bpy.context.scene
    world = bpy.data.worlds.get("PackSkyWorld") or bpy.data.worlds.new("PackSkyWorld")
    scene.world = world
    nt = world.node_tree
    nt.nodes.clear()

    out = nt.nodes.new("ShaderNodeOutputWorld")
    bg = nt.nodes.new("ShaderNodeBackground")
    tex_coord = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position = 0.0
    ramp.color_ramp.elements[0].color = (0.68, 0.78, 0.90, 1.0)
    ramp.color_ramp.elements[1].position = 0.50
    ramp.color_ramp.elements[1].color = (0.18, 0.38, 0.74, 1.0)
    bg.inputs["Strength"].default_value = 1.0
    nt.links.new(tex_coord.outputs["Generated"], sep.inputs["Vector"])
    nt.links.new(sep.outputs["Z"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], bg.inputs["Color"])
    nt.links.new(bg.outputs["Background"], out.inputs["Surface"])

    try:
        scene.view_settings.view_transform = "AgX"
        scene.view_settings.look = "AgX - Medium High Contrast"
    except Exception:
        scene.view_settings.view_transform = "Standard"
    scene.view_settings.exposure = 0.08

    # Golden-hour Sun key from South-West
    sun_data = bpy.data.lights.new(name="Sun_Key", type="SUN")
    sun_data.energy = 3.5
    sun_data.color = (1.0, 0.92, 0.78)
    sun_data.angle = math.radians(1.5)
    sun_obj = bpy.data.objects.new("Sun_Key", sun_data)
    sun_obj.location = (0, 0, 80)
    _aim_camera(sun_obj, (30, 26, 0))
    cam_col.objects.link(sun_obj)

    # Soft cool sky fill from North-East
    fill_data = bpy.data.lights.new(name="Sun_Fill", type="SUN")
    fill_data.energy = 1.25
    fill_data.color = (0.74, 0.86, 1.0)
    fill_data.angle = math.radians(22.0)
    fill_obj = bpy.data.objects.new("Sun_Fill", fill_data)
    fill_obj.location = (60, 60, 60)
    _aim_camera(fill_obj, (20, 20, 0))
    cam_col.objects.link(fill_obj)


def _create_studio_floor(col: bpy.types.Collection, cx: float, cy: float) -> bpy.types.Object:
    """Subtle neutral studio shadow-catcher plinth plane at z=-0.52 (non-exported showcase prop)."""
    mesh = bpy.data.meshes.new("Studio_Floor_Mesh")
    hw, hd = 130.0, 110.0
    z = -0.52
    verts = [
        (cx - hw, cy - hd, z),
        (cx + hw, cy - hd, z),
        (cx + hw, cy + hd, z),
        (cx - hw, cy + hd, z),
    ]
    mesh.from_pydata(verts, [], [(0, 1, 2, 3)])
    mesh.update()
    obj = bpy.data.objects.new("Studio_Gallery_Floor", mesh)
    mat = bpy.data.materials.new("Mat_Studio_Floor")
    mat.diffuse_color = (0.42, 0.45, 0.48, 1.0)
    bsdf = mat.node_tree.nodes.get("Principled BSDF")
    if bsdf:
        bsdf.inputs["Base Color"].default_value = (0.36, 0.39, 0.42, 1.0)
        bsdf.inputs["Roughness"].default_value = 0.92
    obj.data.materials.append(mat)
    col.objects.link(obj)
    return obj


def _build_house_meshes_into_collection(
    voxel_json_path: str,
    col: bpy.types.Collection,
    offset_b: Tuple[float, float, float],
    mat_cache: Dict[str, bpy.types.Material],
    slug: str,
) -> Tuple[int, int, int]:
    with gzip.open(voxel_json_path, "rt", encoding="utf-8") as f:
        data = json.load(f)

    palette: List[str] = data["palette"]
    zones: Dict[str, List[List[int]]] = data["zones"]

    opaque_set: Set[Tuple[int, int, int]] = set()
    all_block_at: Dict[Tuple[int, int, int], str] = {}
    meta_cache: Dict[str, dict] = {b: get_block_meta(b) for b in palette}

    # Combine all zones per blockstate inside each house collection for snappy Blender performance
    grouped: Dict[str, List[Tuple[int, int, int]]] = {}
    for entries in zones.values():
        for x, y, z, pidx in entries:
            b = palette[pidx]
            pos = (x, y, z)
            all_block_at[pos] = b
            grouped.setdefault(b, []).append(pos)
            m = meta_cache[b]
            if m["opaque"] and m["shape"] == "full":
                opaque_set.add(pos)

    objs = verts_n = faces_n = 0
    ox, oy, oz = offset_b
    for bstate, coords in grouped.items():
        meta = meta_cache[bstate]
        shape = meta["shape"]
        is_full = (shape == "full")
        props = parse_props(bstate)

        verts: List[Tuple[float, float, float]] = []
        faces: List[Tuple[int, int, int, int]] = []
        if is_full and meta["opaque"]:
            for x, y, z in coords:
                bx, by, bz = x - 0.5, -z - 0.5, y - 0.5
                for dx, dy, dz, quad in _DIRS:
                    if (x + dx, y + dy, z + dz) in opaque_set:
                        continue
                    base = len(verts)
                    verts.extend((bx + qx, by + qy, bz + qz) for qx, qy, qz in quad)
                    faces.append((base, base + 1, base + 2, base + 3))
        else:
            for x, y, z in coords:
                _add_shaped_voxel(verts, faces, x, y, z, shape, props, all_block_at, meta_cache)

        if not faces:
            continue

        short_b = bstate.replace("minecraft:", "").replace("[", "_").replace("]", "").replace("=", "_").replace(",", "_")
        safe_name = f"{slug[:8]}_{short_b}"[:58]
        mesh = bpy.data.meshes.new(safe_name)
        mesh.from_pydata(verts, [], faces)
        mesh.update()

        obj = bpy.data.objects.new(safe_name, mesh)
        obj.location = (ox, oy, oz)
        obj.data.materials.append(_get_or_create_material(mat_cache, meta))
        obj["mc_block"] = bstate
        obj["mc_house"] = slug
        obj["mc_voxels_b64"] = _pack_voxels_b64(coords)
        obj["mc_orig_verts"] = len(verts)
        col.objects.link(obj)
        objs += 1
        verts_n += len(verts)
        faces_n += len(faces)
    return objs, verts_n, faces_n


def main() -> int:
    t0 = time.perf_counter()
    with open(MANIFEST_PATH, "r", encoding="utf-8") as mf:
        manifest = json.load(mf)
    houses = manifest["houses"]

    for name in ("Cube", "Camera", "Light"):
        obj = bpy.data.objects.get(name)
        if obj is not None:
            bpy.data.objects.remove(obj, do_unlink=True)

    root_col = bpy.context.scene.collection
    mat_cache: Dict[str, bpy.types.Material] = {}
    house_cols: List[Tuple[dict, bpy.types.Collection, Tuple[float, float, float]]] = []

    total_objs = total_verts = total_faces = 0
    for idx, h in enumerate(houses):
        col_i = idx % GRID_COLS
        row_i = idx // GRID_COLS
        # Row 0 (front-most South = smallest Y_b) -> Row 3 (North = largest Y_b)
        gx = (col_i - (GRID_COLS - 1) / 2.0) * GRID_STEP_X
        gy = (row_i - 1.5) * GRID_STEP_Y
        col = bpy.data.collections.new(h["slug"])
        root_col.children.link(col)
        vox_path = os.path.join(OUT_DIR, h["voxel_file"])
        o_n, v_n, f_n = _build_house_meshes_into_collection(vox_path, col, (gx, gy, 0.0), mat_cache, h["slug"])
        total_objs += o_n
        total_verts += v_n
        total_faces += f_n
        house_cols.append((h, col, (gx, gy, 0.0)))

    env_col = bpy.data.collections.new("99_Showcase_Environment_And_Cameras")
    root_col.children.link(env_col)
    _setup_pack_lighting_and_world(env_col)
    _create_studio_floor(env_col, 0.0, 0.0)

    # Create Overview Hero Camera framing the entire 5x4 village gallery with clean margins
    cam_hero = _create_camera("Cam_Pack_Overview_Hero", (-134, 96, 136), (0, 6, 0), 31.0, env_col)
    cam_hero.data.clip_end = 1000.0
    cam_thumb = _create_camera("Cam_Thumb_Rig", (-28, 16, 30), (0, 8, 0), 32.0, env_col)
    cam_thumb.data.clip_end = 600.0

    scene = bpy.context.scene
    for eng in ("BLENDER_EEVEE", "BLENDER_EEVEE_NEXT"):
        try:
            scene.render.engine = eng
            break
        except TypeError:
            continue
    scene.render.image_settings.file_format = "PNG"
    if hasattr(scene, "eevee") and hasattr(scene.eevee, "taa_render_samples"):
        scene.eevee.taa_render_samples = 16

    elapsed_build = time.perf_counter() - t0
    print(f"[SHOWCASE] Built {len(houses)} houses | {total_objs} meshes | {total_verts:,} verts | {total_faces:,} faces in {elapsed_build:.2f}s")

    # 1. Render isolated Front-3/4 and Rear-3/4 thumbnails for all 20 houses
    os.makedirs(THUMBS_DIR, exist_ok=True)
    scene.render.resolution_x = 560
    scene.render.resolution_y = 420
    scene.camera = cam_thumb

    for i, (h, col, (gx, gy, _)) in enumerate(house_cols):
        for j, (_, ocol, _) in enumerate(house_cols):
            ocol.hide_render = (j != i)
        w_dim, h_dim, d_dim = h["dimensions_whd"]
        span = max(w_dim, d_dim, h_dim * 0.92)
        dist = span * 1.48 + 4.0
        target_z = h_dim * 0.44

        # Front-SW 3/4 view (front faces -Y_b / South!)
        cam_thumb.location = (gx - dist * 0.72, gy - dist * 0.82, target_z + dist * 0.40)
        _aim_camera(cam_thumb, (gx, gy, target_z))
        scene.render.filepath = os.path.join(THUMBS_DIR, f"{h['slug']}_front.png")
        bpy.ops.render.render(write_still=True)

        # Rear-NE 3/4 view
        cam_thumb.location = (gx + dist * 0.72, gy + dist * 0.82, target_z + dist * 0.42)
        _aim_camera(cam_thumb, (gx, gy, target_z))
        scene.render.filepath = os.path.join(THUMBS_DIR, f"{h['slug']}_rear.png")
        bpy.ops.render.render(write_still=True)

    # Restore visibility of all 20 house collections!
    for _, col, _ in house_cols:
        col.hide_render = False

    # 2. Render Full 20-House Pack Overview Hero
    scene.render.resolution_x = 1600
    scene.render.resolution_y = 900
    scene.camera = cam_hero
    hero_path = os.path.join(RENDERS_DIR, "Pack_Overview_Hero.png")
    scene.render.filepath = hero_path
    bpy.ops.render.render(write_still=True)
    print(f"[RENDER] Saved {hero_path} + 40 isolated thumbnails in {time.perf_counter() - t0:.2f}s total")
    return 0


if __name__ == "__main__":
    main()
