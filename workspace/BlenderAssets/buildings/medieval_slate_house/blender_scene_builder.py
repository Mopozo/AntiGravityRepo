"""Blender 5.3+ scene builder for the Aethelgard L-Shaped Medieval Slate-Roof House.

Dual-mode:
  1) Headless CLI via blender_local:
     python3.15 instructions/scripts/ag.py tool run blender_local \
         workspace/BlenderAssets/buildings/medieval_slate_house/blender_scene_builder.py \
         --clear --save workspace/BlenderAssets/buildings/medieval_slate_house/output/medieval_slate_house.blend \
         --export workspace/BlenderAssets/buildings/medieval_slate_house/output/medieval_slate_house.glb
  2) Live Blender GUI (via MCP `execute_code`):
     from blender_scene_builder import build_into_current_scene
     build_into_current_scene(voxel_json_path, save_blend_path=..., configure_viewport=True)

Upgrades:
- Auto-connected corner stairs (inner_left/inner_right/outer_left/outer_right) for crisp swept L-roof valleys
- Dedicated door, bed, and potted-plant shapes in addition to walls, fences, panes, trapdoors, lanterns, campfires
- Blender 5.3+ PBR materials with diffuse_color (Solid view), noise/Voronoi stone/wood variation, AO crevices & subtle bump
- No deprecated Material.use_nodes = True; uses BLENDER_EEVEE & MULTIPLE_SCATTERING sky
- Golden-hour Sun key + cool fill + localized warm hearth/porch/interior lights
- 6 curated verification cameras + embedded Export_MC_Schematic.py Text datablock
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
DEFAULT_VOXEL_FILE = os.path.join(OUT_DIR, "house_voxels.json.gz")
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


# 6 neighbor directions in MC space -> quad vertex offsets in Blender space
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
_DIR_OPP = {"north": "south", "south": "north", "east": "west", "west": "east"}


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
    """Computes Minecraft automatic corner stair shape (straight, inner_left/right, outer_left/right)."""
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

    # Quadrant helper in Blender XY: (ix in {0=west,1=east}, iy in {0=south,1=north})
    def add_quad(ix: int, iy: int) -> None:
        _add_box(verts, faces, bx + ix * 0.5, by + iy * 0.5, z0, bx + (ix + 1) * 0.5, by + (iy + 1) * 0.5, z1)

    # Which two quadrants are raised for the base facing?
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
    elif shape == "door":
        facing = props.get("facing", "south")
        is_open = props.get("open", "false") == "true"
        hinge = props.get("hinge", "left")
        # Closed door sits on the edge facing toward the player (opposite `facing`)
        side = _DIR_OPP[facing] if not is_open else (_DIR_RIGHT[facing] if hinge == "left" else _DIR_LEFT[facing])
        t = 0.1875
        if side == "north":
            _add_box(verts, faces, bx, by + 1 - t, bz, bx + 1, by + 1, bz + 1)
        elif side == "south":
            _add_box(verts, faces, bx, by, bz, bx + 1, by + t, bz + 1)
        elif side == "east":
            _add_box(verts, faces, bx + 1 - t, by, bz, bx + 1, by + 1, bz + 1)
        else:
            _add_box(verts, faces, bx, by, bz, bx + t, by + 1, bz + 1)
    elif shape == "bed":
        part = props.get("part", "foot")
        # Mattress (9/16 tall) + 4 stubby corner legs
        _add_box(verts, faces, bx, by, bz + 0.19, bx + 1, by + 1, bz + 0.56)
        for lx in (0.0, 0.81):
            for ly in (0.0, 0.81):
                _add_box(verts, faces, bx + lx, by + ly, bz, bx + lx + 0.19, by + ly + 0.19, bz + 0.19)
        if part == "head":
            # Subtle headboard trim strip at pillow edge
            facing = props.get("facing", "west")
            if facing == "west":
                _add_box(verts, faces, bx, by, bz + 0.56, bx + 0.25, by + 1, bz + 0.72)
            elif facing == "east":
                _add_box(verts, faces, bx + 0.75, by, bz + 0.56, bx + 1, by + 1, bz + 0.72)
            elif facing == "north":
                _add_box(verts, faces, bx, by + 0.75, bz + 0.56, bx + 1, by + 1, bz + 0.72)
            else:
                _add_box(verts, faces, bx, by, bz + 0.56, bx + 1, by + 0.25, bz + 0.72)
    elif shape == "potted":
        # Terracotta flower pot base + lush bloom cube on top
        _add_box(verts, faces, bx + 0.31, by + 0.31, bz, bx + 0.69, by + 0.69, bz + 0.38)
        _add_box(verts, faces, bx + 0.36, by + 0.36, bz + 0.38, bx + 0.64, by + 0.64, bz + 0.72)
    elif shape == "fence":
        _add_box(verts, faces, bx + 0.375, by + 0.375, bz, bx + 0.625, by + 0.625, bz + 1.0)
        for dx, dz, dirn in _CARDINALS:
            if _should_connect(all_block_at.get((x + dx, y, z + dz)), "fence", meta_cache):
                if dirn == "east":
                    _add_box(verts, faces, bx + 0.625, by + 0.43, bz + 0.34, bx + 1.0, by + 0.57, bz + 0.46)
                    _add_box(verts, faces, bx + 0.625, by + 0.43, bz + 0.72, bx + 1.0, by + 0.57, bz + 0.84)
                elif dirn == "west":
                    _add_box(verts, faces, bx, by + 0.43, bz + 0.34, bx + 0.375, by + 0.57, bz + 0.46)
                    _add_box(verts, faces, bx, by + 0.43, bz + 0.72, bx + 0.375, by + 0.57, bz + 0.84)
                elif dirn == "north":
                    _add_box(verts, faces, bx + 0.43, by + 0.625, bz + 0.34, bx + 0.57, by + 1.0, bz + 0.46)
                    _add_box(verts, faces, bx + 0.43, by + 0.625, bz + 0.72, bx + 0.57, by + 1.0, bz + 0.84)
                elif dirn == "south":
                    _add_box(verts, faces, bx + 0.43, by, bz + 0.34, bx + 0.57, by + 0.375, bz + 0.46)
                    _add_box(verts, faces, bx + 0.43, by, bz + 0.72, bx + 0.57, by + 0.375, bz + 0.84)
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
    elif shape == "pane":
        _add_box(verts, faces, bx + 0.4375, by + 0.4375, bz, bx + 0.5625, by + 0.5625, bz + 1.0)
        connected = False
        for dx, dz, dirn in _CARDINALS:
            if _should_connect(all_block_at.get((x + dx, y, z + dz)), "pane", meta_cache):
                connected = True
                if dirn == "east":
                    _add_box(verts, faces, bx + 0.5625, by + 0.4375, bz, bx + 1.0, by + 0.5625, bz + 1.0)
                elif dirn == "west":
                    _add_box(verts, faces, bx, by + 0.4375, bz, bx + 0.4375, by + 0.5625, bz + 1.0)
                elif dirn == "north":
                    _add_box(verts, faces, bx + 0.4375, by + 0.5625, bz, bx + 0.5625, by + 1.0, bz + 1.0)
                elif dirn == "south":
                    _add_box(verts, faces, bx + 0.4375, by, bz, bx + 0.5625, by + 0.4375, bz + 1.0)
        if not connected:
            _add_box(verts, faces, bx + 0.4375, by, bz, bx + 0.5625, by + 1.0, bz + 1.0)
    elif shape == "chain":
        _add_box(verts, faces, bx + 0.44, by + 0.44, bz, bx + 0.56, by + 0.56, bz + 1.0)
    elif shape == "trapdoor":
        is_open = props.get("open", "false") == "true"
        half = props.get("half", "bottom")
        facing = props.get("facing", "north")
        if not is_open:
            if half == "top":
                _add_box(verts, faces, bx, by, bz + 0.81, bx + 1, by + 1, bz + 1.0)
            else:
                _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.19)
        else:
            if facing == "north":
                _add_box(verts, faces, bx, by, bz, bx + 1, by + 0.19, bz + 1)
            elif facing == "south":
                _add_box(verts, faces, bx, by + 0.81, bz, bx + 1, by + 1, bz + 1)
            elif facing == "east":
                _add_box(verts, faces, bx, by, bz, bx + 0.19, by + 1, bz + 1)
            else:
                _add_box(verts, faces, bx + 0.81, by, bz, bx + 1, by + 1, bz + 1)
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
        _add_box(verts, faces, bx + 0.32, by + 0.32, bz + 0.35, bx + 0.68, by + 0.68, bz + 0.85)
    elif shape == "cauldron":
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.25)
        _add_box(verts, faces, bx, by, bz, bx + 0.16, by + 1, bz + 1)
        _add_box(verts, faces, bx + 0.84, by, bz, bx + 1, by + 1, bz + 1)
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 0.16, bz + 1)
        _add_box(verts, faces, bx, by + 0.84, bz, bx + 1, by + 1, bz + 1)
    elif shape == "carpet":
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.08)
    elif shape == "chest":
        _add_box(verts, faces, bx + 0.06, by + 0.06, bz, bx + 0.94, by + 0.94, bz + 0.88)
    elif shape == "lectern":
        _add_box(verts, faces, bx + 0.25, by + 0.25, bz, bx + 0.75, by + 0.75, bz + 0.78)
        _add_box(verts, faces, bx + 0.12, by + 0.12, bz + 0.78, bx + 0.88, by + 0.88, bz + 0.96)
    elif shape == "flower":
        # Stylized Minecraft cross-plant: slim green stem + delicate bloom crown
        _add_box(verts, faces, bx + 0.44, by + 0.44, bz, bx + 0.56, by + 0.56, bz + 0.34)
        _add_box(verts, faces, bx + 0.30, by + 0.30, bz + 0.34, bx + 0.70, by + 0.70, bz + 0.54)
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
    # Solid viewport color so Material Preview AND Solid shading both look vivid!
    mat.diffuse_color = (lin_r, lin_g, lin_b, meta["alpha"])
    mat.roughness = meta["roughness"]
    mat.metallic = meta["metallic"]

    nt = mat.node_tree
    bsdf = nt.nodes.get("Principled BSDF")
    if bsdf is None:
        bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")

    tex_coord = nt.nodes.new("ShaderNodeTexCoord")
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
    mix_col.inputs["B"].default_value = (lin_r * 0.66, lin_g * 0.66, lin_b * 0.66, 1.0)
    nt.links.new(mul_noise.outputs["Value"], mix_col.inputs["Factor"])

    if meta["alpha"] >= 0.99 and meta["emission"] <= 0.5:
        ao = nt.nodes.new("ShaderNodeAmbientOcclusion")
        ao.samples = 8
        ao.inputs["Distance"].default_value = 1.65
        nt.links.new(mix_col.outputs["Result"], ao.inputs["Color"])

        mix_ao = nt.nodes.new("ShaderNodeMix")
        mix_ao.data_type = "RGBA"
        mix_ao.blend_type = "MULTIPLY"
        mix_ao.inputs["Factor"].default_value = 0.48
        nt.links.new(mix_col.outputs["Result"], mix_ao.inputs["A"])
        nt.links.new(ao.outputs["AO"], mix_ao.inputs["B"])
        nt.links.new(mix_ao.outputs["Result"], bsdf.inputs["Base Color"])

        # Subtle micro-relief bump for crisp stone/timber tactility
        bump = nt.nodes.new("ShaderNodeBump")
        bump.inputs["Strength"].default_value = 0.08
        bump.inputs["Distance"].default_value = 0.05
        nt.links.new(noise.outputs["Fac"], bump.inputs["Height"])
        nt.links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])
    else:
        nt.links.new(mix_col.outputs["Result"], bsdf.inputs["Base Color"])

    bsdf.inputs["Roughness"].default_value = meta["roughness"]
    bsdf.inputs["Metallic"].default_value = meta["metallic"]
    if meta["emission"] > 0.0:
        bsdf.inputs["Emission Color"].default_value = (lin_r, lin_g, lin_b, 1.0)
        bsdf.inputs["Emission Strength"].default_value = meta["emission"] * 0.95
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
    world = scene.world or bpy.data.worlds.new("MedievalHouseSky")
    scene.world = world
    nt = world.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputWorld")
    bg = nt.nodes.new("ShaderNodeBackground")
    tex_coord = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position = 0.0
    ramp.color_ramp.elements[0].color = (0.64, 0.76, 0.90, 1.0)
    ramp.color_ramp.elements[1].position = 0.48
    ramp.color_ramp.elements[1].color = (0.16, 0.36, 0.74, 1.0)
    bg.inputs["Strength"].default_value = 0.95
    nt.links.new(tex_coord.outputs["Generated"], sep.inputs["Vector"])
    nt.links.new(sep.outputs["Z"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], bg.inputs["Color"])
    nt.links.new(bg.outputs["Background"], out.inputs["Surface"])

    try:
        scene.view_settings.view_transform = "AgX"
        scene.view_settings.look = "AgX - Medium High Contrast"
    except Exception:
        scene.view_settings.view_transform = "Standard"
    scene.view_settings.exposure = 0.05

    # Crisp golden-hour Sun key from South-West for strong pillar/eave/shutter shadow relief
    sun_data = bpy.data.lights.new(name="Sun_Key", type="SUN")
    sun_data.energy = 3.6
    sun_data.color = (1.0, 0.91, 0.76)
    sun_data.angle = math.radians(1.5)
    sun_obj = bpy.data.objects.new("Sun_Key", sun_data)
    sun_obj.location = mc_to_blender(-32, 34, 30)
    _aim_camera(sun_obj, mc_to_blender(0, 8, 0))
    cam_col.objects.link(sun_obj)

    # Soft cool sky fill from North-East so rear & shadow faces stay crisp and readable
    fill_data = bpy.data.lights.new(name="Sun_Fill", type="SUN")
    fill_data.energy = 1.15
    fill_data.color = (0.72, 0.85, 1.0)
    fill_data.angle = math.radians(20.0)
    fill_obj = bpy.data.objects.new("Sun_Fill", fill_data)
    fill_obj.location = mc_to_blender(30, 22, -28)
    _aim_camera(fill_obj, mc_to_blender(0, 8, 0))
    cam_col.objects.link(fill_obj)

    # Warm localized interior & porch accent lights
    _add_point_light("Light_Porch_Lantern", (-4, 4.0, 4.2), (1.0, 0.76, 0.36), 140.0, 0.8, cam_col)
    _add_point_light("Light_Hearth_Fire", (-5.5, 2.8, -2.0), (1.0, 0.48, 0.14), 260.0, 0.9, cam_col)
    _add_point_light("Light_Dining_Chandelier", (4.0, 4.1, 2.0), (1.0, 0.78, 0.40), 190.0, 0.9, cam_col)
    _add_point_light("Light_Hall_Lantern", (-2.0, 4.0, -2.0), (1.0, 0.80, 0.44), 160.0, 0.9, cam_col)
    _add_point_light("Light_Upper_Bedroom", (-3.5, 9.2, -2.0), (1.0, 0.78, 0.44), 200.0, 1.0, cam_col)
    _add_point_light("Light_Upper_Study", (4.5, 9.2, -1.5), (1.0, 0.80, 0.48), 180.0, 1.0, cam_col)
    _add_point_light("Light_Oriel_Window", (4.0, 8.8, 5.5), (1.0, 0.78, 0.38), 180.0, 0.9, cam_col)
    _add_point_light("Light_Attic_Glow", (0.0, 14.5, -2.0), (1.0, 0.78, 0.42), 200.0, 1.2, cam_col)


def configure_live_viewport(cam_obj: Optional[bpy.types.Object] = None) -> None:
    """Switches open VIEW_3D areas to Material Preview with scene lights & frames the house."""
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
        "Cam_Hero_Front_34": _create_camera("Cam_Hero_Front_34", (-33, 18.5, 40), (-0.5, 10.6, -0.5), 29.0, cam_col),
        "Cam_Front_East_34": _create_camera("Cam_Front_East_34", (36, 18.5, 37), (0.5, 11.1, -0.5), 29.0, cam_col),
        "Cam_Rear_34": _create_camera("Cam_Rear_34", (32, 19.5, -37), (-0.5, 11.1, -1.0), 29.0, cam_col),
        "Cam_Rear_West_34": _create_camera("Cam_Rear_West_34", (-33, 18.5, -33), (-0.5, 11.2, -1.0), 29.0, cam_col),
        "Cam_Side_Roof_Profile": _create_camera("Cam_Side_Roof_Profile", (54, 13.5, -2), (0, 11.2, -2), 35.0, cam_col),
        "Cam_Interior_Ground": _create_camera("Cam_Interior_Ground", (0.5, 3.8, 0.2), (-5.2, 3.3, -2.0), 20.0, cam_col),
        "Cam_Interior_Upper": _create_camera("Cam_Interior_Upper", (3.6, 9.6, -2.5), (4.0, 8.8, 6.5), 19.0, cam_col),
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
    print(f"[HOUSE_BLENDER] Built {total_objs} meshes | {total_verts:,} verts | {total_faces:,} faces in {elapsed:.2f}s")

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
        save_blend_path=None,  # blender_local --save handles saving cleanly after run
        export_glb_path=None,  # blender_local --export handles export cleanly after run
        configure_viewport=False,
    )
    return 0


if __name__ == "__main__":
    main()
