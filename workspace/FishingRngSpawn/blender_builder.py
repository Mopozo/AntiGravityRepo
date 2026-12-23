"""Blender 5.x scene builder for the Coastal / Archipelago Fishing RNG Spawn Map.

Run headless via:
  python3.15 instructions/scripts/ag.py tool run blender_local workspace/FishingRngSpawn/blender_builder.py \
      --clear --save workspace/FishingRngSpawn/output/fishing_rng_spawn.blend \
      --export workspace/FishingRngSpawn/output/fishing_rng_spawn.glb

Features:
- Exact 6-neighbor face culling for opaque blocks (ultra-fast crisp geometry).
- Sub-voxel Minecraft shapes (stairs, slabs, fences, walls, lanterns, glass panes, flowers, lily pads).
- Zone-organized Blender Collections (`01_Terrain_Ocean` .. `09_Cameras_And_Lighting`).
- Blender 5.x PBR + Emissive materials (no deprecated `mat.use_nodes = True`).
- Embeds lossless voxel list (`mc_voxels_b64`) & `mc_orig_verts` on every mesh for 1:1 re-export.
- Embeds `Export_MC_Schematic.py` in Blender's Text Editor.
- Renders 5 camera views via BLENDER_EEVEE into `output/renders/`.
"""
from __future__ import annotations

import base64
import gzip
import json
import math
import os
import struct
import sys
import time
import zlib
from typing import Dict, List, Tuple

import bpy
from mathutils import Vector

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from voxel_engine import get_block_meta, parse_props

OUT_DIR = os.path.join(SCRIPT_DIR, "output")
VOXEL_FILE = os.path.join(OUT_DIR, "spawn_voxels.json.gz")
RENDERS_DIR = os.path.join(OUT_DIR, "renders")


def mc_to_blender(x: float, y: float, z: float) -> Tuple[float, float, float]:
    """MC (+X East, +Y Up, +Z South) -> Blender (+X East, +Y North, +Z Up)."""
    return (x, -z, y)


def _add_box(verts: List, faces: List, x0, y0, z0, x1, y1, z1) -> None:
    """Add an axis-aligned box in Blender coordinates."""
    base = len(verts)
    verts.extend([
        (x0, y0, z0),
        (x1, y0, z0),
        (x1, y1, z0),
        (x0, y1, z0),
        (x0, y0, z1),
        (x1, y0, z1),
        (x1, y1, z1),
        (x0, y1, z1),
    ])
    faces.extend([
        (base + 0, base + 3, base + 2, base + 1),  # -Z bottom
        (base + 4, base + 5, base + 6, base + 7),  # +Z top
        (base + 0, base + 1, base + 5, base + 4),  # -Y south
        (base + 2, base + 3, base + 7, base + 6),  # +Y north
        (base + 0, base + 4, base + 7, base + 3),  # -X west
        (base + 1, base + 2, base + 6, base + 5),  # +X east
    ])


# 6 neighbor directions in MC space -> quad vertex offsets in Blender space (relative to block min corner (bx, by, bz))
_DIRS = [
    # (dx_mc, dy_mc, dz_mc, 4 corners in Blender space relative to (x_mc, -z_mc, y_mc))
    (1, 0, 0, ((1, 0, 0), (1, 1, 0), (1, 1, 1), (1, 0, 1))),    # +X East
    (-1, 0, 0, ((0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1))),   # -X West
    (0, 1, 0, ((0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1))),    # +Y Up -> +Z_b
    (0, -1, 0, ((0, 1, 0), (1, 1, 0), (1, 0, 0), (0, 0, 0))),   # -Y Down -> -Z_b
    (0, 0, -1, ((1, 1, 0), (0, 1, 0), (0, 1, 1), (1, 1, 1))),   # -Z North -> +Y_b
    (0, 0, 1, ((0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1))),    # +Z South -> -Y_b
]


def _add_shaped_voxel(verts: List, faces: List, bx: float, by: float, bz: float, shape: str, props: Dict[str, str]) -> None:
    if shape == "slab":
        st = props.get("type", "bottom")
        if st == "top":
            _add_box(verts, faces, bx, by, bz + 0.5, bx + 1, by + 1, bz + 1)
        elif st == "double":
            _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 1)
        else:
            _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.5)
    elif shape == "slab_bottom":
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.55)
    elif shape == "stair":
        half = props.get("half", "bottom")
        facing = props.get("facing", "north")
        if half == "top":
            _add_box(verts, faces, bx, by, bz + 0.5, bx + 1, by + 1, bz + 1)
            z0, z1 = bz, bz + 0.5
        else:
            _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.5)
            z0, z1 = bz + 0.5, bz + 1.0
        # Raised step back matches Minecraft facing direction
        if facing == "north":     # high back on -Z_mc (+Y_b)
            _add_box(verts, faces, bx, by + 0.5, z0, bx + 1, by + 1, z1)
        elif facing == "south":   # high back on +Z_mc (-Y_b)
            _add_box(verts, faces, bx, by, z0, bx + 1, by + 0.5, z1)
        elif facing == "east":    # high back on +X
            _add_box(verts, faces, bx + 0.5, by, z0, bx + 1, by + 1, z1)
        else:                     # west -X
            _add_box(verts, faces, bx, by, z0, bx + 0.5, by + 1, z1)
    elif shape == "fence":
        _add_box(verts, faces, bx + 0.375, by + 0.375, bz, bx + 0.625, by + 0.625, bz + 1.0)
    elif shape == "wall":
        _add_box(verts, faces, bx + 0.25, by + 0.25, bz, bx + 0.75, by + 0.75, bz + 1.0)
    elif shape == "pane":
        _add_box(verts, faces, bx + 0.42, by, bz, bx + 0.58, by + 1.0, bz + 1.0)
    elif shape == "lantern":
        hanging = props.get("hanging", "false") == "true"
        z_off = 0.25 if hanging else 0.0
        _add_box(verts, faces, bx + 0.31, by + 0.31, bz + z_off, bx + 0.69, by + 0.69, bz + z_off + 0.52)
        if hanging:
            _add_box(verts, faces, bx + 0.46, by + 0.46, bz + 0.75, bx + 0.54, by + 0.54, bz + 1.0)
    elif shape == "carpet":
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.08)
    elif shape == "lily":
        _add_box(verts, faces, bx + 0.08, by + 0.08, bz + 0.02, bx + 0.92, by + 0.92, bz + 0.08)
    elif shape == "trapdoor":
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.19)
    elif shape == "chest":
        _add_box(verts, faces, bx + 0.06, by + 0.06, bz, bx + 0.94, by + 0.94, bz + 0.88)
    elif shape == "anvil":
        _add_box(verts, faces, bx + 0.18, by + 0.12, bz, bx + 0.82, by + 0.88, bz + 0.30)
        _add_box(verts, faces, bx + 0.25, by + 0.25, bz + 0.30, bx + 0.75, by + 0.75, bz + 0.62)
        _add_box(verts, faces, bx + 0.12, by + 0.08, bz + 0.62, bx + 0.88, by + 0.92, bz + 1.0)
    elif shape == "lectern":
        _add_box(verts, faces, bx + 0.25, by + 0.25, bz, bx + 0.75, by + 0.75, bz + 0.78)
        _add_box(verts, faces, bx + 0.12, by + 0.12, bz + 0.78, bx + 0.88, by + 0.88, bz + 0.96)
    elif shape == "flower":
        _add_box(verts, faces, bx + 0.32, by + 0.32, bz, bx + 0.68, by + 0.68, bz + 0.65)
    elif shape == "water":
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.88)
    else:
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 1)


def _get_or_create_material(mat_cache: Dict[str, bpy.types.Material], blockstate: str, meta: dict) -> bpy.types.Material:
    mat_key = meta["mat_key"]
    if mat_key in mat_cache:
        return mat_cache[mat_key]
    mat_name = f"MC_{mat_key}"
    mat = bpy.data.materials.new(name=mat_name)
    # Note: Do NOT set mat.use_nodes = True (deprecated in Blender 5.x, removed in 6.0)
    mat["mc_block"] = f"minecraft:{mat_key}"
    nt = mat.node_tree
    bsdf = nt.nodes.get("Principled BSDF")
    if bsdf is None:
        bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    r, g, b = meta["rgb"]
    # Convert sRGB palette values to Blender linear color space for rich, accurate MC colors
    lin_r = r ** 2.2
    lin_g = g ** 2.2
    lin_b = b ** 2.2

    # Subtle procedural noise variation so blocks look textured instead of flat plastic
    tex_coord = nt.nodes.new("ShaderNodeTexCoord")
    noise = nt.nodes.new("ShaderNodeTexNoise")
    noise.inputs["Scale"].default_value = 3.5
    noise.inputs["Detail"].default_value = 4.0
    nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])

    mix = nt.nodes.new("ShaderNodeMix")
    mix.data_type = "RGBA"
    mix.inputs["Factor"].default_value = 0.16 if meta["alpha"] >= 0.99 else 0.05
    mix.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
    mix.inputs["B"].default_value = (lin_r * 0.68, lin_g * 0.68, lin_b * 0.68, 1.0)
    nt.links.new(noise.outputs["Fac"], mix.inputs["Factor"])
    nt.links.new(mix.outputs["Result"], bsdf.inputs["Base Color"])

    bsdf.inputs["Roughness"].default_value = meta["roughness"]
    bsdf.inputs["Metallic"].default_value = meta["metallic"]
    if meta["emission"] > 0.0:
        bsdf.inputs["Emission Color"].default_value = (lin_r, lin_g, lin_b, 1.0)
        bsdf.inputs["Emission Strength"].default_value = meta["emission"] * 0.75
    if meta["alpha"] < 0.99:
        bsdf.inputs["Alpha"].default_value = meta["alpha"]
        if hasattr(mat, "blend_method"):
            mat.blend_method = "BLEND"

    mat_cache[mat_key] = mat
    return mat


def _pack_voxels_b64(coords: List[Tuple[int, int, int]]) -> str:
    buf = bytearray()
    for x, y, z in coords:
        buf.extend(struct.pack("<hhh", x, y, z))
    return base64.b64encode(zlib.compress(bytes(buf), level=6)).decode("ascii")


def _aim_camera(cam_obj: bpy.types.Object, target: Tuple[float, float, float]) -> None:
    direction = Vector(target) - cam_obj.location
    rot_quat = direction.to_track_quat("-Z", "Y")
    cam_obj.rotation_euler = rot_quat.to_euler()


def _create_camera(name: str, loc_mc: Tuple[float, float, float], target_mc: Tuple[float, float, float], lens: float, col: bpy.types.Collection) -> bpy.types.Object:
    cam_data = bpy.data.cameras.new(name=name)
    cam_data.lens = lens
    cam_data.clip_end = 600.0
    cam_obj = bpy.data.objects.new(name, cam_data)
    cam_obj.location = mc_to_blender(*loc_mc)
    _aim_camera(cam_obj, mc_to_blender(*target_mc))
    col.objects.link(cam_obj)
    return cam_obj


def setup_world_and_lighting(cam_col: bpy.types.Collection) -> None:
    scene = bpy.context.scene
    world = scene.world
    if world is None:
        world = bpy.data.worlds.new("HarborSky")
        scene.world = world
    nt = world.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputWorld")
    bg = nt.nodes.new("ShaderNodeBackground")
    tex_coord = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position = 0.0
    ramp.color_ramp.elements[0].color = (0.42, 0.64, 0.92, 1.0)  # Soft bright MC horizon blue
    ramp.color_ramp.elements[1].position = 0.55
    ramp.color_ramp.elements[1].color = (0.14, 0.34, 0.78, 1.0)  # Crisp MC zenith sky blue
    bg.inputs["Strength"].default_value = 0.95
    nt.links.new(tex_coord.outputs["Generated"], sep.inputs["Vector"])
    nt.links.new(sep.outputs["Z"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], bg.inputs["Color"])
    nt.links.new(bg.outputs["Background"], out.inputs["Surface"])

    # Clean exposure & rich color management
    try:
        scene.view_settings.view_transform = "AgX"
        scene.view_settings.look = "AgX - Medium High Contrast"
    except Exception:
        scene.view_settings.view_transform = "Standard"
    scene.view_settings.exposure = -0.35

    # Warm crisp Sun key light + soft cool sky fill
    sun_data = bpy.data.lights.new(name="Sun_Key", type="SUN")
    sun_data.energy = 2.8
    sun_data.color = (1.0, 0.95, 0.86)
    sun_data.angle = math.radians(1.8)
    sun_obj = bpy.data.objects.new("Sun_Key", sun_data)
    sun_obj.location = mc_to_blender(55, 85, 45)
    _aim_camera(sun_obj, mc_to_blender(0, 14, 0))
    cam_col.objects.link(sun_obj)

    fill_data = bpy.data.lights.new(name="Sun_Fill", type="SUN")
    fill_data.energy = 0.65
    fill_data.color = (0.72, 0.84, 1.0)
    fill_data.angle = math.radians(14.0)
    fill_obj = bpy.data.objects.new("Sun_Fill", fill_data)
    fill_obj.location = mc_to_blender(-60, 50, -50)
    _aim_camera(fill_obj, mc_to_blender(0, 14, 0))
    cam_col.objects.link(fill_obj)


def main() -> int:
    t0 = time.perf_counter()
    with gzip.open(VOXEL_FILE, "rt", encoding="utf-8") as f:
        data = json.load(f)

    palette: List[str] = data["palette"]
    zones: Dict[str, List[List[int]]] = data["zones"]

    # Build global occupancy lookups for fast exact 6-neighbor face culling
    opaque_set = set()
    all_block_at: Dict[Tuple[int, int, int], str] = {}
    meta_cache: Dict[str, dict] = {b: get_block_meta(b) for b in palette}
    for zname, entries in zones.items():
        for x, y, z, pidx in entries:
            b = palette[pidx]
            all_block_at[(x, y, z)] = b
            if meta_cache[b]["opaque"] and meta_cache[b]["shape"] == "full":
                opaque_set.add((x, y, z))

    mat_cache: Dict[str, bpy.types.Material] = {}
    root_col = bpy.context.scene.collection
    total_objs = 0
    total_verts = 0
    total_faces = 0

    for zname in sorted(zones.keys()):
        col = bpy.data.collections.new(zname)
        root_col.children.link(col)

        grouped: Dict[str, List[Tuple[int, int, int]]] = {}
        for x, y, z, pidx in zones[zname]:
            grouped.setdefault(palette[pidx], []).append((x, y, z))

        for bstate, coords in grouped.items():
            meta = meta_cache[bstate]
            shape = meta["shape"]
            is_full = shape == "full"
            is_water = shape == "water"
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
            elif is_water or (is_full and not meta["opaque"]):
                top_drop = 0.12 if is_water else 0.0
                for x, y, z in coords:
                    bx, by, bz = x - 0.5, -z - 0.5, y - 0.5
                    for dx, dy, dz, quad in _DIRS:
                        nb = all_block_at.get((x + dx, y + dy, z + dz))
                        if nb == bstate or (nb is not None and meta_cache[nb]["opaque"] and meta_cache[nb]["shape"] == "full"):
                            continue
                        base = len(verts)
                        verts.extend(
                            (bx + qx, by + qy, bz + (qz - top_drop if (is_water and qz == 1) else qz))
                            for qx, qy, qz in quad
                        )
                        faces.append((base, base + 1, base + 2, base + 3))
            else:
                for x, y, z in coords:
                    bx, by, bz = x - 0.5, -z - 0.5, y - 0.5
                    _add_shaped_voxel(verts, faces, bx, by, bz, shape, props)

            if not faces:
                continue

            safe_name = f"{zname[:2]}_{bstate.replace('minecraft:', '').replace('[', '_').replace(']', '').replace('=', '_').replace(',', '_')}"[:58]
            mesh = bpy.data.meshes.new(safe_name)
            mesh.from_pydata(verts, [], faces)
            mesh.update()

            obj = bpy.data.objects.new(safe_name, mesh)
            mat = _get_or_create_material(mat_cache, bstate, meta)
            obj.data.materials.append(mat)

            # Metadata tags for lossless 1:1 round-trip schematic re-export
            obj["mc_block"] = bstate
            obj["mc_zone"] = zname
            obj["mc_voxels_b64"] = _pack_voxels_b64(coords)
            obj["mc_orig_verts"] = len(verts)

            col.objects.link(obj)
            total_objs += 1
            total_verts += len(verts)
            total_faces += len(faces)

    # Lighting & 5 Named Cameras
    cam_col = bpy.data.collections.new("09_Cameras_And_Lighting")
    root_col.children.link(cam_col)
    setup_world_and_lighting(cam_col)

    cameras = {
        "Cam_Overview_Iso": _create_camera("Cam_Overview_Iso", (68, 60, 68), (0, 16, -2), 28.0, cam_col),
        "Cam_Harbor_Front": _create_camera("Cam_Harbor_Front", (0, 29, 25), (0, 18, -32), 26.0, cam_col),
        "Cam_Shop_Village": _create_camera("Cam_Shop_Village", (-15, 29, 2), (-29, 20, 2), 24.0, cam_col),
        "Cam_Crates_Shrine": _create_camera("Cam_Crates_Shrine", (18, 25, 0), (38, 19, 0), 24.0, cam_col),
        "Cam_Orbs_And_Docks": _create_camera("Cam_Orbs_And_Docks", (58, 38, 62), (-10, 22, -6), 28.0, cam_col),
    }
    scene = bpy.context.scene
    scene.camera = cameras["Cam_Overview_Iso"]

    # Embed live schematic re-exporter script inside Blender's Text Editor
    exporter_src_path = os.path.join(SCRIPT_DIR, "blender_export_schematic.py")
    if os.path.isfile(exporter_src_path):
        txt = bpy.data.texts.new("Export_MC_Schematic.py")
        with open(exporter_src_path, "r", encoding="utf-8") as ef:
            txt.write(ef.read())

    print(f"[BLENDER] Built {total_objs} mesh objects | {total_verts:,} verts | {total_faces:,} faces in {time.perf_counter()-t0:.2f}s")

    # Configure EEVEE & render all 5 preview views
    os.makedirs(RENDERS_DIR, exist_ok=True)
    for eng in ("BLENDER_EEVEE", "BLENDER_EEVEE_NEXT"):
        try:
            scene.render.engine = eng
            break
        except TypeError:
            continue
    scene.render.resolution_x = 1280
    scene.render.resolution_y = 720
    scene.render.image_settings.file_format = "PNG"
    if hasattr(scene, "eevee") and hasattr(scene.eevee, "taa_render_samples"):
        scene.eevee.taa_render_samples = 24

    for cname, cam_obj in cameras.items():
        scene.camera = cam_obj
        out_png = os.path.join(RENDERS_DIR, f"{cname}.png")
        scene.render.filepath = out_png
        bpy.ops.render.render(write_still=True)
        print(f"[RENDER] Saved {out_png}")

    scene.camera = cameras["Cam_Overview_Iso"]
    return 0


if __name__ == "__main__":
    main()
