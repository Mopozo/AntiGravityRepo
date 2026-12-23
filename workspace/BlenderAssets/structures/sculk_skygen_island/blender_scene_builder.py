"""Blender 5.3+ scene builder for the Sculk Ancient City Skygen Island Top.

Dual-mode:
  1) Headless CLI via blender_local:
     python3.15 instructions/scripts/ag.py tool run blender_local \
         workspace/BlenderAssets/structures/sculk_skygen_island/blender_scene_builder.py \
         --clear --save workspace/BlenderAssets/structures/sculk_skygen_island/output/sculk_skygen_island.blend \
         --export workspace/BlenderAssets/structures/sculk_skygen_island/output/sculk_skygen_island.glb
  2) Live Blender GUI (via MCP `execute_code`):
     from blender_scene_builder import build_into_current_scene
     build_into_current_scene(voxel_json_path, save_blend_path=..., configure_viewport=True)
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
from typing import Dict, List, Optional, Set, Tuple

import bpy
from mathutils import Vector

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from voxel_core import base_block_name, get_block_meta, parse_props

OUT_DIR = os.path.join(SCRIPT_DIR, "output")
DEFAULT_VOXEL_FILE = os.path.join(OUT_DIR, "sculk_skygen_voxels.json.gz")
DEFAULT_RENDERS_DIR = os.path.join(OUT_DIR, "renders")


def mc_to_blender(x: float, y: float, z: float) -> Tuple[float, float, float]:
    """MC (+X East, +Y Up, +Z South) -> Blender (+X East, +Y North, +Z Up)."""
    return (x, -z, y)


def _add_box(verts: List, faces: List, x0, y0, z0, x1, y1, z1) -> None:
    base = len(verts)
    verts.extend([
        (x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0),
        (x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1),
    ])
    faces.extend([
        (base + 0, base + 3, base + 2, base + 1),  # -Z
        (base + 4, base + 5, base + 6, base + 7),  # +Z
        (base + 0, base + 1, base + 5, base + 4),  # -Y south
        (base + 2, base + 3, base + 7, base + 6),  # +Y north
        (base + 0, base + 4, base + 7, base + 3),  # -X west
        (base + 1, base + 2, base + 6, base + 5),  # +X east
    ])


_DIRS = [
    (1, 0, 0, ((1, 0, 0), (1, 1, 0), (1, 1, 1), (1, 0, 1))),    # +X East
    (-1, 0, 0, ((0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1))),   # -X West
    (0, 1, 0, ((0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1))),    # +Y Up -> +Z_b
    (0, -1, 0, ((0, 1, 0), (1, 1, 0), (1, 0, 0), (0, 0, 0))),   # -Y Down -> -Z_b
    (0, 0, -1, ((1, 1, 0), (0, 1, 0), (0, 1, 1), (1, 1, 1))),   # -Z North -> +Y_b
    (0, 0, 1, ((0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1))),    # +Z South -> -Y_b
]

_CARDINALS = [
    (1, 0, "east"),
    (-1, 0, "west"),
    (0, -1, "north"),
    (0, 1, "south"),
]

_DIR_VEC = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}
_DIR_LEFT = {"north": "west", "west": "south", "south": "east", "east": "north"}
_DIR_RIGHT = {"north": "east", "east": "south", "south": "west", "west": "north"}


def _should_connect(nb_state: Optional[str], shape: str, meta_cache: Dict[str, dict]) -> bool:
    if nb_state is None:
        return False
    m = meta_cache[nb_state]
    if m["opaque"] and m["shape"] == "full":
        return True
    return m["shape"] == shape


def _compute_stair_shape(
    x: int, y: int, z: int, facing: str, half: str,
    all_block_at: Dict[Tuple[int, int, int], str],
    meta_cache: Dict[str, dict],
) -> str:
    fx, fz = _DIR_VEC[facing]
    front_nb = all_block_at.get((x + fx, y, z + fz))
    if front_nb and meta_cache[front_nb]["shape"] == "stair":
        fp = parse_props(front_nb)
        if fp.get("half", "bottom") == half:
            ff = fp.get("facing", facing)
            if ff == _DIR_LEFT[facing]:
                return "outer_left"
            if ff == _DIR_RIGHT[facing]:
                return "outer_right"
    back_nb = all_block_at.get((x - fx, y, z - fz))
    if back_nb and meta_cache[back_nb]["shape"] == "stair":
        bp = parse_props(back_nb)
        if bp.get("half", "bottom") == half:
            bf = bp.get("facing", facing)
            if bf == _DIR_LEFT[facing]:
                return "inner_left"
            if bf == _DIR_RIGHT[facing]:
                return "inner_right"
    return "straight"


def _add_stair_geometry(
    verts: List, faces: List, bx: float, by: float, bz: float,
    facing: str, half: str, stair_shape: str
) -> None:
    if half == "top":
        _add_box(verts, faces, bx, by, bz + 0.5, bx + 1, by + 1, bz + 1)
        z0, z1 = bz, bz + 0.5
    else:
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.5)
        z0, z1 = bz + 0.5, bz + 1.0

    def add_quad(ix: int, iy: int) -> None:
        _add_box(verts, faces, bx + ix * 0.5, by + iy * 0.5, z0, bx + (ix + 1) * 0.5, by + (iy + 1) * 0.5, z1)

    base_quads = {
        "north": {(0, 1), (1, 1)},
        "south": {(0, 0), (1, 0)},
        "east": {(1, 0), (1, 1)},
        "west": {(0, 0), (0, 1)},
    }
    qset = set(base_quads[facing])
    if stair_shape == "outer_left":
        qset &= base_quads[_DIR_LEFT[facing]]
    elif stair_shape == "outer_right":
        qset &= base_quads[_DIR_RIGHT[facing]]
    elif stair_shape == "inner_left":
        qset |= base_quads[_DIR_LEFT[facing]]
    elif stair_shape == "inner_right":
        qset |= base_quads[_DIR_RIGHT[facing]]

    for ix, iy in sorted(qset):
        add_quad(ix, iy)


def _add_shaped_voxel(
    verts: List,
    faces: List,
    x: int,
    y: int,
    z: int,
    shape: str,
    props: Dict[str, str],
    all_block_at: Dict[Tuple[int, int, int], str],
    meta_cache: Dict[str, dict],
) -> None:
    bx, by, bz = x - 0.5, -z - 0.5, y - 0.5

    if shape == "slab":
        st = props.get("type", "bottom")
        if st == "top":
            _add_box(verts, faces, bx, by, bz + 0.5, bx + 1, by + 1, bz + 1)
        elif st == "double":
            _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 1)
        else:
            _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.5)
    elif shape == "stair":
        half = props.get("half", "bottom")
        facing = props.get("facing", "north")
        sshape = props.get("shape") or _compute_stair_shape(x, y, z, facing, half, all_block_at, meta_cache)
        _add_stair_geometry(verts, faces, bx, by, bz, facing, half, sshape)
    elif shape == "wall":
        _add_box(verts, faces, bx + 0.25, by + 0.25, bz, bx + 0.75, by + 0.75, bz + 1.0)
        for dx, dz, dirn in _CARDINALS:
            if _should_connect(all_block_at.get((x + dx, y, z + dz)), "wall", meta_cache):
                if dirn == "east":
                    _add_box(verts, faces, bx + 0.75, by + 0.31, bz, bx + 1.0, by + 0.69, bz + 0.875)
                elif dirn == "west":
                    _add_box(verts, faces, bx, by + 0.31, bz, bx + 0.25, by + 0.69, bz + 0.875)
                elif dirn == "north":
                    _add_box(verts, faces, bx + 0.31, by + 0.75, bz, bx + 0.69, by + 1.0, bz + 0.875)
                elif dirn == "south":
                    _add_box(verts, faces, bx + 0.31, by, bz, bx + 0.69, by + 0.25, bz + 0.875)
    elif shape == "chain":
        _add_box(verts, faces, bx + 0.44, by + 0.44, bz, bx + 0.56, by + 0.56, bz + 1.0)
    elif shape == "lantern":
        hanging = props.get("hanging", "false") == "true"
        z_off = 0.22 if hanging else 0.0
        _add_box(verts, faces, bx + 0.31, by + 0.31, bz + z_off, bx + 0.69, by + 0.69, bz + z_off + 0.52)
        if hanging:
            _add_box(verts, faces, bx + 0.46, by + 0.46, bz + z_off + 0.52, bx + 0.54, by + 0.54, bz + 1.0)
    elif shape == "campfire":
        _add_box(verts, faces, bx + 0.05, by + 0.12, bz, bx + 0.95, by + 0.32, bz + 0.22)
        _add_box(verts, faces, bx + 0.05, by + 0.68, bz, bx + 0.95, by + 0.88, bz + 0.22)
        _add_box(verts, faces, bx + 0.15, by + 0.15, bz + 0.12, bx + 0.85, by + 0.85, bz + 0.35)
        _add_box(verts, faces, bx + 0.30, by + 0.30, bz + 0.35, bx + 0.70, by + 0.70, bz + 0.88)
    elif shape == "carpet":
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.08)
    elif shape == "vein":
        t = 0.06
        any_face = False
        if props.get("down") == "true":
            _add_box(verts, faces, bx + 0.05, by + 0.05, bz, bx + 0.95, by + 0.95, bz + t)
            any_face = True
        if props.get("up") == "true":
            _add_box(verts, faces, bx + 0.05, by + 0.05, bz + 1.0 - t, bx + 0.95, by + 0.95, bz + 1.0)
            any_face = True
        if props.get("north") == "true":  # -Z MC -> +Y Blender
            _add_box(verts, faces, bx + 0.05, by + 1.0 - t, bz + 0.05, bx + 0.95, by + 1.0, bz + 0.95)
            any_face = True
        if props.get("south") == "true":  # +Z MC -> -Y Blender
            _add_box(verts, faces, bx + 0.05, by, bz + 0.05, bx + 0.95, by + t, bz + 0.95)
            any_face = True
        if props.get("east") == "true":
            _add_box(verts, faces, bx + 1.0 - t, by + 0.05, bz + 0.05, bx + 1.0, by + 0.95, bz + 0.95)
            any_face = True
        if props.get("west") == "true":
            _add_box(verts, faces, bx, by + 0.05, bz + 0.05, bx + t, by + 0.95, bz + 0.95)
            any_face = True
        if not any_face:
            _add_box(verts, faces, bx + 0.1, by + 0.1, bz, bx + 0.9, by + 0.9, bz + t)
    elif shape == "sensor":
        # 0.5-tall base + 4 glowing corner tendrils
        _add_box(verts, faces, bx, by, bz, bx + 1.0, by + 1.0, bz + 0.50)
        for tx, ty in ((0.12, 0.12), (0.72, 0.12), (0.12, 0.72), (0.72, 0.72)):
            _add_box(verts, faces, bx + tx, by + ty, bz + 0.50, bx + tx + 0.16, by + ty + 0.16, bz + 0.90)
    elif shape == "shrieker":
        # 0.5-tall base + curved ivory-ish corner spikes + inner soul core
        _add_box(verts, faces, bx, by, bz, bx + 1.0, by + 1.0, bz + 0.50)
        _add_box(verts, faces, bx + 0.22, by + 0.22, bz + 0.50, bx + 0.78, by + 0.78, bz + 0.66)
        for tx, ty in ((0.06, 0.06), (0.78, 0.06), (0.06, 0.78), (0.78, 0.78)):
            _add_box(verts, faces, bx + tx, by + ty, bz + 0.50, bx + tx + 0.16, by + ty + 0.16, bz + 0.96)
    elif shape == "candle":
        count = int(props.get("candles", "3"))
        positions = [
            (0.28, 0.34, 0.42),
            (0.56, 0.28, 0.54),
            (0.46, 0.58, 0.36),
            (0.24, 0.62, 0.48),
        ]
        for cx, cy, ch in positions[:max(1, min(4, count))]:
            _add_box(verts, faces, bx + cx, by + cy, bz, bx + cx + 0.16, by + cy + 0.16, bz + ch)
            _add_box(verts, faces, bx + cx + 0.05, by + cy + 0.05, bz + ch, bx + cx + 0.11, by + cy + 0.11, bz + ch + 0.12)
    else:
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 1)


def _get_or_create_material(mat_cache: Dict[str, bpy.types.Material], meta: dict) -> bpy.types.Material:
    mat_key = meta["mat_key"]
    if mat_key in mat_cache:
        return mat_cache[mat_key]
    mat = bpy.data.materials.new(name=f"MC_{mat_key}")
    # Do NOT set deprecated mat.use_nodes = True on Blender 5.x+
    mat["mc_block"] = f"minecraft:{mat_key}"
    r, g, b = meta["rgb"]
    lin_r, lin_g, lin_b = r ** 2.2, g ** 2.2, b ** 2.2
    mat.diffuse_color = (lin_r, lin_g, lin_b, meta["alpha"])
    mat.roughness = meta["roughness"]
    mat.metallic = meta["metallic"]

    nt = mat.node_tree
    bsdf = nt.nodes.get("Principled BSDF")
    if bsdf is None:
        bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")

    special = meta.get("special")
    tex_coord = nt.nodes.new("ShaderNodeTexCoord")

    if special == "sculk":
        # Procedural speckled bioluminescent Sculk shader (Voronoi aqua dots on deep teal-slate)
        vor = nt.nodes.new("ShaderNodeTexVoronoi")
        vor.inputs["Scale"].default_value = 4.6
        nt.links.new(tex_coord.outputs["Object"], vor.inputs["Vector"])

        ramp_emit = nt.nodes.new("ShaderNodeValToRGB")
        ramp_emit.color_ramp.elements[0].position = 0.0
        ramp_emit.color_ramp.elements[0].color = (0.14, 0.88, 0.96, 1.0)
        ramp_emit.color_ramp.elements[1].position = 0.30
        ramp_emit.color_ramp.elements[1].color = (0.0, 0.0, 0.0, 1.0)
        nt.links.new(vor.outputs["Distance"], ramp_emit.inputs["Fac"])

        noise = nt.nodes.new("ShaderNodeTexNoise")
        noise.inputs["Scale"].default_value = 2.8
        noise.inputs["Detail"].default_value = 4.0
        nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])

        mix_col = nt.nodes.new("ShaderNodeMix")
        mix_col.data_type = "RGBA"
        mix_col.inputs["A"].default_value = (0.012, 0.055, 0.075, 1.0)
        mix_col.inputs["B"].default_value = (0.032, 0.14, 0.19, 1.0)
        nt.links.new(noise.outputs["Fac"], mix_col.inputs["Factor"])
        nt.links.new(mix_col.outputs["Result"], bsdf.inputs["Base Color"])

        nt.links.new(ramp_emit.outputs["Color"], bsdf.inputs["Emission Color"])
        bsdf.inputs["Emission Strength"].default_value = 2.6
        bsdf.inputs["Roughness"].default_value = 0.45
    elif special == "diamond_ore":
        # Distinct bright glowing diamond cyan patches on deepslate so both gen blocks pop!
        vor = nt.nodes.new("ShaderNodeTexVoronoi")
        vor.inputs["Scale"].default_value = 5.2
        nt.links.new(tex_coord.outputs["Object"], vor.inputs["Vector"])

        ramp_d = nt.nodes.new("ShaderNodeValToRGB")
        ramp_d.color_ramp.elements[0].position = 0.0
        ramp_d.color_ramp.elements[0].color = (0.28, 0.96, 1.0, 1.0)
        ramp_d.color_ramp.elements[1].position = 0.36
        ramp_d.color_ramp.elements[1].color = (0.0, 0.0, 0.0, 1.0)
        nt.links.new(vor.outputs["Distance"], ramp_d.inputs["Fac"])

        mix_col = nt.nodes.new("ShaderNodeMix")
        mix_col.data_type = "RGBA"
        mix_col.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
        mix_col.inputs["B"].default_value = (0.18, 0.94, 1.0, 1.0)
        nt.links.new(ramp_d.outputs["Color"], mix_col.inputs["Factor"])
        nt.links.new(mix_col.outputs["Result"], bsdf.inputs["Base Color"])
        nt.links.new(ramp_d.outputs["Color"], bsdf.inputs["Emission Color"])
        bsdf.inputs["Emission Strength"].default_value = 4.2
        bsdf.inputs["Roughness"].default_value = 0.35
    elif special == "sculk_vein":
        # Organic speckled bioluminescent vein lattice instead of a flat cyan square
        vor = nt.nodes.new("ShaderNodeTexVoronoi")
        vor.inputs["Scale"].default_value = 5.4
        nt.links.new(tex_coord.outputs["Object"], vor.inputs["Vector"])

        ramp_v = nt.nodes.new("ShaderNodeValToRGB")
        ramp_v.color_ramp.elements[0].position = 0.0
        ramp_v.color_ramp.elements[0].color = (0.14, 0.86, 0.96, 1.0)
        ramp_v.color_ramp.elements[1].position = 0.36
        ramp_v.color_ramp.elements[1].color = (0.015, 0.08, 0.11, 1.0)
        nt.links.new(vor.outputs["Distance"], ramp_v.inputs["Fac"])

        nt.links.new(ramp_v.outputs["Color"], bsdf.inputs["Base Color"])
        nt.links.new(ramp_v.outputs["Color"], bsdf.inputs["Emission Color"])
        bsdf.inputs["Emission Strength"].default_value = 1.65
        bsdf.inputs["Roughness"].default_value = 0.44
    elif special == "catalyst":
        noise = nt.nodes.new("ShaderNodeTexNoise")
        noise.inputs["Scale"].default_value = 5.2
        nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])
        ramp = nt.nodes.new("ShaderNodeValToRGB")
        ramp.color_ramp.elements[0].position = 0.32
        ramp.color_ramp.elements[0].color = (0.04, 0.22, 0.26, 1.0)
        ramp.color_ramp.elements[1].position = 0.64
        ramp.color_ramp.elements[1].color = (0.48, 0.50, 0.42, 1.0)
        nt.links.new(noise.outputs["Fac"], ramp.inputs["Fac"])
        nt.links.new(ramp.outputs["Color"], bsdf.inputs["Base Color"])
        bsdf.inputs["Emission Color"].default_value = (0.09, 0.58, 0.66, 1.0)
        bsdf.inputs["Emission Strength"].default_value = 0.55
    else:
        noise = nt.nodes.new("ShaderNodeTexNoise")
        noise.inputs["Scale"].default_value = 3.8
        noise.inputs["Detail"].default_value = 5.0
        noise.inputs["Roughness"].default_value = 0.62
        nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])

        mul_noise = nt.nodes.new("ShaderNodeMath")
        mul_noise.operation = "MULTIPLY"
        mul_noise.inputs[1].default_value = 0.28 if meta["alpha"] >= 0.99 else 0.08
        nt.links.new(noise.outputs["Fac"], mul_noise.inputs[0])

        mix_col = nt.nodes.new("ShaderNodeMix")
        mix_col.data_type = "RGBA"
        mix_col.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
        mix_col.inputs["B"].default_value = (lin_r * 0.68, lin_g * 0.68, lin_b * 0.68, 1.0)
        nt.links.new(mul_noise.outputs["Value"], mix_col.inputs["Factor"])

        if meta["alpha"] >= 0.99 and meta["emission"] <= 0.5:
            ao = nt.nodes.new("ShaderNodeAmbientOcclusion")
            ao.samples = 8
            ao.inputs["Distance"].default_value = 1.6
            nt.links.new(mix_col.outputs["Result"], ao.inputs["Color"])

            mix_ao = nt.nodes.new("ShaderNodeMix")
            mix_ao.data_type = "RGBA"
            mix_ao.blend_type = "MULTIPLY"
            mix_ao.inputs["Factor"].default_value = 0.45
            nt.links.new(mix_col.outputs["Result"], mix_ao.inputs["A"])
            nt.links.new(ao.outputs["AO"], mix_ao.inputs["B"])
            nt.links.new(mix_ao.outputs["Result"], bsdf.inputs["Base Color"])

            bump = nt.nodes.new("ShaderNodeBump")
            bump.inputs["Strength"].default_value = 0.08
            bump.inputs["Distance"].default_value = 0.05
            nt.links.new(noise.outputs["Fac"], bump.inputs["Height"])
            nt.links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])
        else:
            nt.links.new(mix_col.outputs["Result"], bsdf.inputs["Base Color"])

        if meta["emission"] > 0.0:
            bsdf.inputs["Emission Color"].default_value = (lin_r, lin_g, lin_b, 1.0)
            bsdf.inputs["Emission Strength"].default_value = meta["emission"] * 0.95

    bsdf.inputs["Roughness"].default_value = meta["roughness"]
    bsdf.inputs["Metallic"].default_value = meta["metallic"]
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


def _aim_camera(obj: bpy.types.Object, target: Tuple[float, float, float]) -> None:
    direction = Vector(target) - obj.location
    obj.rotation_euler = direction.to_track_quat("-Z", "Y").to_euler()


def _create_camera(
    name: str, loc_mc: Tuple[float, float, float], target_mc: Tuple[float, float, float],
    lens: float, col: bpy.types.Collection
) -> bpy.types.Object:
    cam_data = bpy.data.cameras.new(name=name)
    cam_data.lens = lens
    cam_data.clip_end = 300.0
    cam_obj = bpy.data.objects.new(name, cam_data)
    cam_obj.location = mc_to_blender(*loc_mc)
    _aim_camera(cam_obj, mc_to_blender(*target_mc))
    col.objects.link(cam_obj)
    return cam_obj


def _add_point_light(
    name: str, loc_mc: Tuple[float, float, float], color: Tuple[float, float, float],
    energy: float, radius: float, col: bpy.types.Collection
) -> None:
    ldata = bpy.data.lights.new(name=name, type="POINT")
    ldata.color = color
    ldata.energy = energy
    ldata.shadow_soft_size = radius
    ldata.use_shadow = False
    lobj = bpy.data.objects.new(name, ldata)
    lobj.location = mc_to_blender(*loc_mc)
    col.objects.link(lobj)


def setup_world_and_lighting(cam_col: bpy.types.Collection) -> None:
    scene = bpy.context.scene
    world = scene.world or bpy.data.worlds.new("DeepDarkSky")
    scene.world = world
    nt = world.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputWorld")
    bg = nt.nodes.new("ShaderNodeBackground")
    tex_coord = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position = 0.0
    ramp.color_ramp.elements[0].color = (0.04, 0.12, 0.18, 1.0)
    ramp.color_ramp.elements[1].position = 0.55
    ramp.color_ramp.elements[1].color = (0.08, 0.14, 0.28, 1.0)
    bg.inputs["Strength"].default_value = 0.88
    nt.links.new(tex_coord.outputs["Generated"], sep.inputs["Vector"])
    nt.links.new(sep.outputs["Z"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], bg.inputs["Color"])
    nt.links.new(bg.outputs["Background"], out.inputs["Surface"])

    try:
        scene.view_settings.view_transform = "AgX"
        scene.view_settings.look = "AgX - Medium High Contrast"
    except Exception:
        scene.view_settings.view_transform = "Standard"
    scene.view_settings.exposure = 0.20

    # Cool moonlight key from South-West
    sun_data = bpy.data.lights.new(name="Sun_Key", type="SUN")
    sun_data.energy = 3.0
    sun_data.color = (0.76, 0.88, 1.0)
    sun_data.angle = math.radians(2.0)
    sun_obj = bpy.data.objects.new("Sun_Key", sun_data)
    sun_obj.location = mc_to_blender(-28, 30, 28)
    _aim_camera(sun_obj, mc_to_blender(-0.5, 3.0, -0.5))
    cam_col.objects.link(sun_obj)

    # Misty teal sky fill from North-East so dark deepslate stays super readable
    fill_data = bpy.data.lights.new(name="Sun_Fill", type="SUN")
    fill_data.energy = 1.5
    fill_data.color = (0.48, 0.82, 0.88)
    fill_data.angle = math.radians(22.0)
    fill_obj = bpy.data.objects.new("Sun_Fill", fill_data)
    fill_obj.location = mc_to_blender(26, 20, -24)
    _aim_camera(fill_obj, mc_to_blender(-0.5, 3.0, -0.5))
    cam_col.objects.link(fill_obj)

    # Localized soul-cyan accent lights over gens, portal, braziers, & entry
    _add_point_light("Light_Gen_West", (-5.0, 4.0, 1.0), (0.28, 0.94, 1.0), 120.0, 0.9, cam_col)
    _add_point_light("Light_Gen_East", (4.0, 4.0, 1.0), (0.28, 0.94, 1.0), 120.0, 0.9, cam_col)
    _add_point_light("Light_Portal_Core", (-0.5, 6.2, -5.5), (0.22, 0.92, 0.98), 200.0, 1.2, cam_col)
    _add_point_light("Light_West_Brazier", (-5.0, 13.0, -6.0), (0.30, 0.90, 1.0), 140.0, 0.8, cam_col)
    _add_point_light("Light_NW_Pillar", (-8.0, 9.8, -5.0), (0.30, 0.90, 1.0), 120.0, 0.8, cam_col)
    _add_point_light("Light_Entry_West", (-4.0, 3.8, 8.0), (0.30, 0.92, 1.0), 110.0, 0.7, cam_col)
    _add_point_light("Light_Entry_East", (3.0, 3.8, 8.0), (0.30, 0.92, 1.0), 110.0, 0.7, cam_col)


def configure_live_viewport(cam_obj: Optional[bpy.types.Object] = None) -> None:
    """Switches open VIEW_3D areas to Material Preview with scene lights & frames the island."""
    for screen in bpy.data.screens:
        for area in screen.areas:
            if area.type == "VIEW_3D":
                space = area.spaces.active
                if space and hasattr(space, "shading"):
                    space.shading.type = "MATERIAL"
                    space.shading.use_scene_lights = True
                    space.shading.use_scene_world = False
                    space.shading.show_cavity = True
                if space and hasattr(space, "clip_end"):
                    space.clip_end = 500.0
                if cam_obj and space and space.region_3d:
                    space.region_3d.view_perspective = "CAMERA"


def build_into_current_scene(
    voxel_json_path: str = DEFAULT_VOXEL_FILE,
    clear_default_only: bool = True,
    clear_house_collections: bool = False,
    render_dir: Optional[str] = DEFAULT_RENDERS_DIR,
    save_blend_path: Optional[str] = None,
    export_glb_path: Optional[str] = None,
    configure_viewport: bool = False,
) -> dict:
    t0 = time.perf_counter()

    if clear_default_only:
        for name in ("Cube", "Camera", "Light"):
            obj = bpy.data.objects.get(name)
            if obj is not None:
                bpy.data.objects.remove(obj, do_unlink=True)

    if clear_house_collections:
        prefixes = ("01_", "02_", "03_", "04_", "05_", "06_", "07_")
        to_remove = [c for c in list(bpy.data.collections) if c.name.startswith(prefixes)]
        for col in to_remove:
            for obj in list(col.objects):
                bpy.data.objects.remove(obj, do_unlink=True)
            bpy.data.collections.remove(col)
        for pool in (bpy.data.meshes, bpy.data.lights, bpy.data.cameras, bpy.data.materials):
            for datablock in list(pool):
                if datablock.users == 0:
                    pool.remove(datablock)

    with gzip.open(voxel_json_path, "rt", encoding="utf-8") as f:
        data = json.load(f)

    palette: List[str] = data["palette"]
    zones: Dict[str, List[List[int]]] = data["zones"]

    opaque_set: Set[Tuple[int, int, int]] = set()
    all_block_at: Dict[Tuple[int, int, int], str] = {}
    meta_cache: Dict[str, dict] = {b: get_block_meta(b) for b in palette}

    for entries in zones.values():
        for x, y, z, pidx in entries:
            b = palette[pidx]
            pos = (x, y, z)
            all_block_at[pos] = b
            m = meta_cache[b]
            if m["opaque"] and m["shape"] == "full":
                opaque_set.add(pos)

    mat_cache: Dict[str, bpy.types.Material] = {}
    root_col = bpy.context.scene.collection
    total_objs = total_verts = total_faces = 0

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

            safe_name = f"{zname[:2]}_{bstate.replace('minecraft:', '').replace('[', '_').replace(']', '').replace('=', '_').replace(',', '_')}"[:58]
            mesh = bpy.data.meshes.new(safe_name)
            mesh.from_pydata(verts, [], faces)
            mesh.update()

            obj = bpy.data.objects.new(safe_name, mesh)
            obj.data.materials.append(_get_or_create_material(mat_cache, meta))
            obj["mc_block"] = bstate
            obj["mc_zone"] = zname
            obj["mc_voxels_b64"] = _pack_voxels_b64(coords)
            obj["mc_orig_verts"] = len(verts)
            col.objects.link(obj)
            total_objs += 1
            total_verts += len(verts)
            total_faces += len(faces)

    cam_col = bpy.data.collections.new("07_Cameras_And_Lighting")
    root_col.children.link(cam_col)
    setup_world_and_lighting(cam_col)

    cameras = {
        "Cam_Hero_Front_34": _create_camera("Cam_Hero_Front_34", (-21, 15.5, 25), (-0.5, 3.6, -1.0), 30.0, cam_col),
        "Cam_Front_East_34": _create_camera("Cam_Front_East_34", (23, 15.0, 23), (-0.5, 3.6, -1.0), 30.0, cam_col),
        "Cam_Top_Plan": _create_camera("Cam_Top_Plan", (-0.5, 38.0, 0.2), (-0.5, 1.5, -0.5), 35.0, cam_col),
        "Cam_Side_Profile": _create_camera("Cam_Side_Profile", (35.0, 4.5, -0.5), (-0.5, 3.8, -0.5), 34.0, cam_col),
        "Cam_Rear_North_34": _create_camera("Cam_Rear_North_34", (21, 14.5, -24), (-0.5, 4.0, -1.5), 30.0, cam_col),
        "Cam_Gen_Closeup": _create_camera("Cam_Gen_Closeup", (-0.5, 7.2, 11.5), (-0.5, 2.2, 0.5), 24.0, cam_col),
    }

    scene = bpy.context.scene
    scene.camera = cameras["Cam_Hero_Front_34"]

    # Embed ready-to-run schematic exporter inside the .blend Text Editor
    exporter_src = os.path.join(SCRIPT_DIR, "export_schematic.py")
    if os.path.isfile(exporter_src):
        if "Export_MC_Schematic.py" in bpy.data.texts:
            bpy.data.texts.remove(bpy.data.texts["Export_MC_Schematic.py"])
        txt = bpy.data.texts.new("Export_MC_Schematic.py")
        with open(exporter_src, "r", encoding="utf-8") as ef:
            txt.write(ef.read())

    elapsed = time.perf_counter() - t0
    print(f"[SCULK_BLENDER] Built {total_objs} meshes | {total_verts:,} verts | {total_faces:,} faces in {elapsed:.2f}s")

    rendered: List[str] = []
    if render_dir:
        os.makedirs(render_dir, exist_ok=True)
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
            out_png = os.path.join(render_dir, f"{cname}.png")
            scene.render.filepath = out_png
            bpy.ops.render.render(write_still=True)
            rendered.append(out_png)
            print(f"[RENDER] Saved {out_png}")
        scene.camera = cameras["Cam_Hero_Front_34"]

    if export_glb_path:
        os.makedirs(os.path.dirname(os.path.abspath(export_glb_path)), exist_ok=True)
        bpy.ops.export_scene.gltf(filepath=export_glb_path, export_format="GLB", export_image_format="AUTO")
        print(f"[GLB] Saved {export_glb_path}")

    if save_blend_path:
        os.makedirs(os.path.dirname(os.path.abspath(save_blend_path)), exist_ok=True)
        bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(save_blend_path))
        print(f"[BLEND] Saved {save_blend_path}")

    if configure_viewport:
        configure_live_viewport(cameras["Cam_Hero_Front_34"])

    return {
        "meshes": total_objs,
        "verts": total_verts,
        "faces": total_faces,
        "renders": rendered,
        "save_blend_path": save_blend_path,
        "elapsed_s": round(elapsed, 2),
    }


def main() -> int:
    build_into_current_scene(
        voxel_json_path=DEFAULT_VOXEL_FILE,
        clear_default_only=True,
        render_dir=DEFAULT_RENDERS_DIR,
        save_blend_path=None,
        export_glb_path=None,
        configure_viewport=False,
    )
    return 0


if __name__ == "__main__":
    main()
