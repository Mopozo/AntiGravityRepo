"""Blender 5.3+ dual-mode scene builder for dark_oak_skygen_island (rich woodland shapes & AgX shaders).

Auto-frames a 6-camera verification rig directly from the loaded voxel bounding box.
- Headless CLI: python3.15 instructions/scripts/ag.py tool run blender_local <this_file> --clear --save output/dark_oak_skygen_island.blend --export output/dark_oak_skygen_island.glb
- Live MCP GUI: build_into_current_scene(voxel_json_path, clear_collections=True, render_dir=None, save_blend_path=..., configure_viewport=True)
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

from voxel_core import get_block_meta, parse_props

OUT_DIR = os.path.join(SCRIPT_DIR, "output")
DEFAULT_VOXEL_FILE = os.path.join(OUT_DIR, "dark_oak_skygen_island_voxels.json.gz")
DEFAULT_RENDERS_DIR = os.path.join(OUT_DIR, "renders")
LIGHTING_PRESET = "daylight"


def mc_to_blender(x: float, y: float, z: float) -> Tuple[float, float, float]:
    return (x, -z, y)


def _add_box(verts: List, faces: List, x0, y0, z0, x1, y1, z1) -> None:
    base = len(verts)
    verts.extend([
        (x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0),
        (x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1),
    ])
    faces.extend([
        (base + 0, base + 3, base + 2, base + 1),
        (base + 4, base + 5, base + 6, base + 7),
        (base + 0, base + 1, base + 5, base + 4),
        (base + 2, base + 3, base + 7, base + 6),
        (base + 0, base + 4, base + 7, base + 3),
        (base + 1, base + 2, base + 6, base + 5),
    ])


_DIRS = [
    (1, 0, 0, ((1, 0, 0), (1, 1, 0), (1, 1, 1), (1, 0, 1))),
    (-1, 0, 0, ((0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1))),
    (0, 1, 0, ((0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1))),
    (0, -1, 0, ((0, 1, 0), (1, 1, 0), (1, 0, 0), (0, 0, 0))),
    (0, 0, -1, ((1, 1, 0), (0, 1, 0), (0, 1, 1), (1, 1, 1))),
    (0, 0, 1, ((0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1))),
]
_CARDINALS = [(1, 0, "east"), (-1, 0, "west"), (0, -1, "north"), (0, 1, "south")]
_DIR_VEC = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}
_DIR_LEFT = {"north": "west", "west": "south", "south": "east", "east": "north"}
_DIR_RIGHT = {"north": "east", "east": "south", "south": "west", "west": "north"}
_DIR_OPP = {"north": "south", "south": "north", "east": "west", "west": "east"}


def _should_connect(nb_state: Optional[str], shape: str, meta_cache: Dict[str, dict]) -> bool:
    if nb_state is None:
        return False
    m = meta_cache[nb_state]
    return bool(m["opaque"] and m["shape"] == "full") or m["shape"] == shape


def _compute_stair_shape(x: int, y: int, z: int, facing: str, half: str, all_block_at, meta_cache) -> str:
    fx, fz = _DIR_VEC[facing]
    fnb = all_block_at.get((x + fx, y, z + fz))
    if fnb and meta_cache[fnb]["shape"] == "stair":
        fp = parse_props(fnb)
        if fp.get("half", "bottom") == half:
            if fp.get("facing", facing) == _DIR_LEFT[facing]:
                return "outer_left"
            if fp.get("facing", facing) == _DIR_RIGHT[facing]:
                return "outer_right"
    bnb = all_block_at.get((x - fx, y, z - fz))
    if bnb and meta_cache[bnb]["shape"] == "stair":
        bp = parse_props(bnb)
        if bp.get("half", "bottom") == half:
            if bp.get("facing", facing) == _DIR_LEFT[facing]:
                return "inner_left"
            if bp.get("facing", facing) == _DIR_RIGHT[facing]:
                return "inner_right"
    return "straight"


def _add_stair_geometry(verts, faces, bx, by, bz, facing, half, sshape) -> None:
    if half == "top":
        _add_box(verts, faces, bx, by, bz + 0.5, bx + 1, by + 1, bz + 1)
        z0, z1 = bz, bz + 0.5
    else:
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.5)
        z0, z1 = bz + 0.5, bz + 1.0
    base_quads = {
        "north": {(0, 1), (1, 1)}, "south": {(0, 0), (1, 0)},
        "east": {(1, 0), (1, 1)}, "west": {(0, 0), (0, 1)},
    }
    qset = set(base_quads[facing])
    if sshape == "outer_left":
        qset &= base_quads[_DIR_LEFT[facing]]
    elif sshape == "outer_right":
        qset &= base_quads[_DIR_RIGHT[facing]]
    elif sshape == "inner_left":
        qset |= base_quads[_DIR_LEFT[facing]]
    elif sshape == "inner_right":
        qset |= base_quads[_DIR_RIGHT[facing]]
    for ix, iy in sorted(qset):
        _add_box(verts, faces, bx + ix * 0.5, by + iy * 0.5, z0, bx + (ix + 1) * 0.5, by + (iy + 1) * 0.5, z1)


def _add_shaped_voxel(verts, faces, x, y, z, shape, props, all_block_at, meta_cache) -> None:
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
        half, facing = props.get("half", "bottom"), props.get("facing", "north")
        sshape = props.get("shape") or _compute_stair_shape(x, y, z, facing, half, all_block_at, meta_cache)
        _add_stair_geometry(verts, faces, bx, by, bz, facing, half, sshape)
    elif shape == "azalea":
        # Authentic Minecraft Azalea / Flowering Azalea bush: central woody stem + lush full canopy box
        _add_box(verts, faces, bx + 0.36, by + 0.36, bz, bx + 0.64, by + 0.64, bz + 0.40)
        _add_box(verts, faces, bx + 0.04, by + 0.04, bz + 0.34, bx + 0.96, by + 0.96, bz + 0.98)
        _add_box(verts, faces, bx + 0.14, by + 0.14, bz + 0.94, bx + 0.86, by + 0.86, bz + 1.02)
    elif shape == "berry_bush":
        # Lush rounded woodland sweet berry shrub
        age = int(props.get("age", "3"))
        pad = 0.22 if age <= 1 else (0.12 if age == 2 else 0.08)
        top = 0.56 if age <= 1 else (0.78 if age == 2 else 0.88)
        _add_box(verts, faces, bx + pad, by + pad, bz + 0.02, bx + 1.0 - pad, by + 1.0 - pad, bz + top)
        _add_box(verts, faces, bx + pad + 0.10, by + pad + 0.10, bz + top - 0.06, bx + 1.0 - pad - 0.10, by + 1.0 - pad - 0.10, bz + top + 0.08)
    elif shape == "fern":
        # Wide arching woodland fern rosette (soft splaying fronds instead of stiff pillars)
        _add_box(verts, faces, bx + 0.08, by + 0.45, bz + 0.02, bx + 0.92, by + 0.55, bz + 0.34)
        _add_box(verts, faces, bx + 0.45, by + 0.08, bz + 0.02, bx + 0.55, by + 0.92, bz + 0.34)
        _add_box(verts, faces, bx + 0.18, by + 0.46, bz + 0.30, bx + 0.82, by + 0.54, bz + 0.54)
        _add_box(verts, faces, bx + 0.46, by + 0.18, bz + 0.30, bx + 0.54, by + 0.82, bz + 0.54)
    elif shape == "tall_fern":
        half = props.get("half", "lower")
        if half == "lower":
            _add_box(verts, faces, bx + 0.06, by + 0.45, bz, bx + 0.94, by + 0.55, bz + 0.65)
            _add_box(verts, faces, bx + 0.45, by + 0.06, bz, bx + 0.55, by + 0.94, bz + 0.65)
            _add_box(verts, faces, bx + 0.16, by + 0.46, bz + 0.60, bx + 0.84, by + 0.54, bz + 1.0)
            _add_box(verts, faces, bx + 0.46, by + 0.16, bz + 0.60, bx + 0.54, by + 0.84, bz + 1.0)
        else:
            _add_box(verts, faces, bx + 0.10, by + 0.46, bz, bx + 0.90, by + 0.54, bz + 0.36)
            _add_box(verts, faces, bx + 0.46, by + 0.10, bz, bx + 0.54, by + 0.90, bz + 0.36)
            _add_box(verts, faces, bx + 0.24, by + 0.46, bz + 0.32, bx + 0.76, by + 0.54, bz + 0.58)
            _add_box(verts, faces, bx + 0.46, by + 0.24, bz + 0.32, bx + 0.54, by + 0.76, bz + 0.58)
    elif shape == "mushroom":
        # Grounded Minecraft small forest mushroom (stem + wide domed cap)
        _add_box(verts, faces, bx + 0.42, by + 0.42, bz, bx + 0.58, by + 0.58, bz + 0.26)
        _add_box(verts, faces, bx + 0.24, by + 0.24, bz + 0.24, bx + 0.76, by + 0.76, bz + 0.44)
        _add_box(verts, faces, bx + 0.32, by + 0.32, bz + 0.44, bx + 0.68, by + 0.68, bz + 0.52)
    elif shape == "flower":
        _add_box(verts, faces, bx + 0.44, by + 0.44, bz, bx + 0.56, by + 0.56, bz + 0.38)
        _add_box(verts, faces, bx + 0.30, by + 0.30, bz + 0.36, bx + 0.70, by + 0.70, bz + 0.58)
    elif shape == "fence":
        _add_box(verts, faces, bx + 0.375, by + 0.375, bz, bx + 0.625, by + 0.625, bz + 1.0)
        for dx, dz, dirn in _CARDINALS:
            if _should_connect(all_block_at.get((x + dx, y, z + dz)), "fence", meta_cache):
                for z0, z1 in ((0.34, 0.46), (0.72, 0.84)):
                    if dirn == "east":
                        _add_box(verts, faces, bx + 0.625, by + 0.43, bz + z0, bx + 1.0, by + 0.57, bz + z1)
                    elif dirn == "west":
                        _add_box(verts, faces, bx, by + 0.43, bz + z0, bx + 0.375, by + 0.57, bz + z1)
                    elif dirn == "north":
                        _add_box(verts, faces, bx + 0.43, by + 0.625, bz + z0, bx + 0.57, by + 1.0, bz + z1)
                    else:
                        _add_box(verts, faces, bx + 0.43, by, bz + z0, bx + 0.57, by + 0.375, bz + z1)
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
                else:
                    _add_box(verts, faces, bx + 0.31, by, bz, bx + 0.69, by + 0.25, bz + 0.875)
    elif shape == "chain":
        _add_box(verts, faces, bx + 0.44, by + 0.44, bz, bx + 0.56, by + 0.56, bz + 1.0)
    elif shape == "trapdoor":
        is_open, half, facing = props.get("open", "false") == "true", props.get("half", "bottom"), props.get("facing", "north")
        if not is_open:
            _add_box(verts, faces, bx, by, bz + (0.81 if half == "top" else 0.0), bx + 1, by + 1, bz + (1.0 if half == "top" else 0.19))
        else:
            tb = {"north": (bx, by, bz, bx + 1, by + 0.19, bz + 1), "south": (bx, by + 0.81, bz, bx + 1, by + 1, bz + 1),
                  "east": (bx, by, bz, bx + 0.19, by + 1, bz + 1), "west": (bx + 0.81, by, bz, bx + 1, by + 1, bz + 1)}
            _add_box(verts, faces, *tb[facing])
    elif shape == "lantern":
        hanging = props.get("hanging", "false") == "true"
        zo = 0.22 if hanging else 0.0
        _add_box(verts, faces, bx + 0.31, by + 0.31, bz + zo, bx + 0.69, by + 0.69, bz + zo + 0.50)
        if hanging:
            _add_box(verts, faces, bx + 0.46, by + 0.46, bz + zo + 0.50, bx + 0.54, by + 0.54, bz + 1.0)
    elif shape == "carpet":
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.09)
    elif shape == "vein":
        t, any_f = 0.06, False
        fboxes = {
            "down": (bx + 0.05, by + 0.05, bz, bx + 0.95, by + 0.95, bz + t),
            "up": (bx + 0.05, by + 0.05, bz + 1.0 - t, bx + 0.95, by + 0.95, bz + 1.0),
            "north": (bx + 0.05, by + 1.0 - t, bz + 0.05, bx + 0.95, by + 1.0, bz + 0.95),
            "south": (bx + 0.05, by, bz + 0.05, bx + 0.95, by + t, bz + 0.95),
            "east": (bx + 1.0 - t, by + 0.05, bz + 0.05, bx + 1.0, by + 0.95, bz + 0.95),
            "west": (bx, by + 0.05, bz + 0.05, bx + t, by + 0.95, bz + 0.95),
        }
        for k, bcoords in fboxes.items():
            if props.get(k) == "true":
                _add_box(verts, faces, *bcoords)
                any_f = True
        if not any_f:
            _add_box(verts, faces, bx + 0.1, by + 0.1, bz, bx + 0.9, by + 0.9, bz + t)
    else:
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 1)


def _add_ao_and_bump(nt, bsdf, color_out, noise_out, bump_strength=0.08, ao_fac=0.45):
    ao = nt.nodes.new("ShaderNodeAmbientOcclusion")
    ao.samples = 8
    ao.inputs["Distance"].default_value = 1.8
    nt.links.new(color_out, ao.inputs["Color"])
    mix_ao = nt.nodes.new("ShaderNodeMix")
    mix_ao.data_type = "RGBA"
    mix_ao.blend_type = "MULTIPLY"
    mix_ao.inputs["Factor"].default_value = ao_fac
    nt.links.new(color_out, mix_ao.inputs["A"])
    nt.links.new(ao.outputs["AO"], mix_ao.inputs["B"])
    nt.links.new(mix_ao.outputs["Result"], bsdf.inputs["Base Color"])
    bump = nt.nodes.new("ShaderNodeBump")
    bump.inputs["Strength"].default_value = bump_strength
    bump.inputs["Distance"].default_value = 0.05
    nt.links.new(noise_out, bump.inputs["Height"])
    nt.links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])


def _get_or_create_material(mat_cache: Dict[str, bpy.types.Material], meta: dict) -> bpy.types.Material:
    mat_key = meta["mat_key"]
    if mat_key in mat_cache:
        return mat_cache[mat_key]
    mat = bpy.data.materials.new(name=f"MC_{mat_key}")
    mat["mc_block"] = f"minecraft:{mat_key}"
    r, g, b = meta["rgb"]
    lin_r, lin_g, lin_b = r ** 2.2, g ** 2.2, b ** 2.2
    mat.diffuse_color = (lin_r, lin_g, lin_b, meta["alpha"])
    mat.roughness = meta["roughness"]
    mat.metallic = meta["metallic"]

    nt = mat.node_tree
    bsdf = nt.nodes.get("Principled BSDF") or nt.nodes.new("ShaderNodeBsdfPrincipled")
    tex_coord = nt.nodes.new("ShaderNodeTexCoord")
    noise = nt.nodes.new("ShaderNodeTexNoise")
    noise.inputs["Scale"].default_value = 4.2
    noise.inputs["Detail"].default_value = 5.0
    noise.inputs["Roughness"].default_value = 0.62
    nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])
    special = meta.get("special")

    if special in ("grass_block", "podzol", "dirt_path"):
        # Authentic Minecraft top-surface + dirt-side split using face normal Z
        geom = nt.nodes.new("ShaderNodeNewGeometry")
        sep = nt.nodes.new("ShaderNodeSeparateXYZ")
        nt.links.new(geom.outputs["Normal"], sep.inputs["Vector"])
        ramp_top = nt.nodes.new("ShaderNodeValToRGB")
        ramp_top.color_ramp.elements[0].position, ramp_top.color_ramp.elements[0].color = 0.45, (0.0, 0.0, 0.0, 1.0)
        ramp_top.color_ramp.elements[1].position, ramp_top.color_ramp.elements[1].color = 0.55, (1.0, 1.0, 1.0, 1.0)
        nt.links.new(sep.outputs["Z"], ramp_top.inputs["Fac"])

        dirt_col = (0.45 ** 2.2, 0.31 ** 2.2, 0.20 ** 2.2, 1.0)
        top_mix = nt.nodes.new("ShaderNodeMix")
        top_mix.data_type = "RGBA"
        top_mix.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
        top_mix.inputs["B"].default_value = (lin_r * 0.74, lin_g * 0.74, lin_b * 0.74, 1.0)
        nt.links.new(noise.outputs["Fac"], top_mix.inputs["Factor"])

        side_mix = nt.nodes.new("ShaderNodeMix")
        side_mix.data_type = "RGBA"
        side_mix.inputs["A"].default_value = dirt_col
        side_mix.inputs["B"].default_value = (dirt_col[0] * 0.75, dirt_col[1] * 0.75, dirt_col[2] * 0.75, 1.0)
        nt.links.new(noise.outputs["Fac"], side_mix.inputs["Factor"])

        split = nt.nodes.new("ShaderNodeMix")
        split.data_type = "RGBA"
        nt.links.new(ramp_top.outputs["Color"], split.inputs["Factor"])
        nt.links.new(side_mix.outputs["Result"], split.inputs["A"])
        nt.links.new(top_mix.outputs["Result"], split.inputs["B"])
        _add_ao_and_bump(nt, bsdf, split.outputs["Result"], noise.outputs["Fac"], bump_strength=0.09, ao_fac=0.45)

    elif special == "flowering_azalea":
        # Rich azalea green dotted with pink/magenta blossoms
        vor = nt.nodes.new("ShaderNodeTexVoronoi")
        vor.inputs["Scale"].default_value = 5.0
        nt.links.new(tex_coord.outputs["Object"], vor.inputs["Vector"])
        ramp_f = nt.nodes.new("ShaderNodeValToRGB")
        ramp_f.color_ramp.elements[0].position, ramp_f.color_ramp.elements[0].color = 0.0, (1.0, 1.0, 1.0, 1.0)
        ramp_f.color_ramp.elements[1].position, ramp_f.color_ramp.elements[1].color = 0.34, (0.0, 0.0, 0.0, 1.0)
        nt.links.new(vor.outputs["Distance"], ramp_f.inputs["Fac"])
        mix_c = nt.nodes.new("ShaderNodeMix")
        mix_c.data_type = "RGBA"
        mix_c.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
        mix_c.inputs["B"].default_value = (0.88 ** 2.2, 0.36 ** 2.2, 0.68 ** 2.2, 1.0)
        nt.links.new(ramp_f.outputs["Color"], mix_c.inputs["Factor"])
        _add_ao_and_bump(nt, bsdf, mix_c.outputs["Result"], noise.outputs["Fac"], bump_strength=0.10, ao_fac=0.38)

    elif special == "berry_bush":
        # Dark woodland foliage dotted with bright ruby berries
        vor = nt.nodes.new("ShaderNodeTexVoronoi")
        vor.inputs["Scale"].default_value = 6.2
        nt.links.new(tex_coord.outputs["Object"], vor.inputs["Vector"])
        ramp_b = nt.nodes.new("ShaderNodeValToRGB")
        ramp_b.color_ramp.elements[0].position, ramp_b.color_ramp.elements[0].color = 0.0, (1.0, 1.0, 1.0, 1.0)
        ramp_b.color_ramp.elements[1].position, ramp_b.color_ramp.elements[1].color = 0.28, (0.0, 0.0, 0.0, 1.0)
        nt.links.new(vor.outputs["Distance"], ramp_b.inputs["Fac"])
        mix_c = nt.nodes.new("ShaderNodeMix")
        mix_c.data_type = "RGBA"
        mix_c.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
        mix_c.inputs["B"].default_value = (0.86 ** 2.2, 0.14 ** 2.2, 0.16 ** 2.2, 1.0)
        nt.links.new(ramp_b.outputs["Color"], mix_c.inputs["Factor"])
        _add_ao_and_bump(nt, bsdf, mix_c.outputs["Result"], noise.outputs["Fac"], bump_strength=0.10, ao_fac=0.38)

    elif special == "emerald_ore":
        # Stone matrix with luminous faceted emerald crystals for gen spot visibility
        vor = nt.nodes.new("ShaderNodeTexVoronoi")
        vor.inputs["Scale"].default_value = 5.2
        nt.links.new(tex_coord.outputs["Object"], vor.inputs["Vector"])
        ramp_e = nt.nodes.new("ShaderNodeValToRGB")
        ramp_e.color_ramp.elements[0].position, ramp_e.color_ramp.elements[0].color = 0.0, (0.12, 0.94, 0.42, 1.0)
        ramp_e.color_ramp.elements[1].position, ramp_e.color_ramp.elements[1].color = 0.36, (0.0, 0.0, 0.0, 1.0)
        nt.links.new(vor.outputs["Distance"], ramp_e.inputs["Fac"])
        mix_c = nt.nodes.new("ShaderNodeMix")
        mix_c.data_type = "RGBA"
        mix_c.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
        mix_c.inputs["B"].default_value = (0.10, 0.88, 0.38, 1.0)
        nt.links.new(ramp_e.outputs["Color"], mix_c.inputs["Factor"])
        nt.links.new(mix_c.outputs["Result"], bsdf.inputs["Base Color"])
        nt.links.new(ramp_e.outputs["Color"], bsdf.inputs["Emission Color"])
        bsdf.inputs["Emission Strength"].default_value = 3.2

    elif special == "mossy_stone":
        # Grey stone veined with organic woodland moss patches
        mix_c = nt.nodes.new("ShaderNodeMix")
        mix_c.data_type = "RGBA"
        mix_c.inputs["A"].default_value = (0.48 ** 2.2, 0.48 ** 2.2, 0.48 ** 2.2, 1.0)
        mix_c.inputs["B"].default_value = (0.28 ** 2.2, 0.46 ** 2.2, 0.20 ** 2.2, 1.0)
        nt.links.new(noise.outputs["Fac"], mix_c.inputs["Factor"])
        _add_ao_and_bump(nt, bsdf, mix_c.outputs["Result"], noise.outputs["Fac"], bump_strength=0.11, ao_fac=0.45)

    elif special == "dark_oak_log":
        # Rich dark oak bark on sides, warm heartwood cut-ring end-cap on top/cut faces
        geom = nt.nodes.new("ShaderNodeNewGeometry")
        sep = nt.nodes.new("ShaderNodeSeparateXYZ")
        nt.links.new(geom.outputs["Normal"], sep.inputs["Vector"])
        ramp_top = nt.nodes.new("ShaderNodeValToRGB")
        ramp_top.color_ramp.elements[0].position, ramp_top.color_ramp.elements[0].color = 0.55, (0.0, 0.0, 0.0, 1.0)
        ramp_top.color_ramp.elements[1].position, ramp_top.color_ramp.elements[1].color = 0.65, (1.0, 1.0, 1.0, 1.0)
        nt.links.new(sep.outputs["Z"], ramp_top.inputs["Fac"])
        bark_mix = nt.nodes.new("ShaderNodeMix")
        bark_mix.data_type = "RGBA"
        bark_mix.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
        bark_mix.inputs["B"].default_value = (lin_r * 0.65, lin_g * 0.65, lin_b * 0.65, 1.0)
        nt.links.new(noise.outputs["Fac"], bark_mix.inputs["Factor"])
        ring_col = (0.48 ** 2.2, 0.35 ** 2.2, 0.22 ** 2.2, 1.0)
        split = nt.nodes.new("ShaderNodeMix")
        split.data_type = "RGBA"
        nt.links.new(ramp_top.outputs["Color"], split.inputs["Factor"])
        nt.links.new(bark_mix.outputs["Result"], split.inputs["A"])
        split.inputs["B"].default_value = ring_col
        _add_ao_and_bump(nt, bsdf, split.outputs["Result"], noise.outputs["Fac"], bump_strength=0.11, ao_fac=0.42)

    elif special == "leaves":
        # Dappled organic leaf foliage variation
        mix_c = nt.nodes.new("ShaderNodeMix")
        mix_c.data_type = "RGBA"
        mix_c.inputs["A"].default_value = (lin_r * 1.12, lin_g * 1.12, lin_b * 1.08, 1.0)
        mix_c.inputs["B"].default_value = (lin_r * 0.62, lin_g * 0.65, lin_b * 0.62, 1.0)
        nt.links.new(noise.outputs["Fac"], mix_c.inputs["Factor"])
        _add_ao_and_bump(nt, bsdf, mix_c.outputs["Result"], noise.outputs["Fac"], bump_strength=0.12, ao_fac=0.42)

    else:
        mul = nt.nodes.new("ShaderNodeMath")
        mul.operation = "MULTIPLY"
        mul.inputs[1].default_value = 0.30 if meta["alpha"] >= 0.99 else 0.08
        nt.links.new(noise.outputs["Fac"], mul.inputs[0])
        mix_c = nt.nodes.new("ShaderNodeMix")
        mix_c.data_type = "RGBA"
        mix_c.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
        mix_c.inputs["B"].default_value = (lin_r * 0.66, lin_g * 0.66, lin_b * 0.66, 1.0)
        nt.links.new(mul.outputs["Value"], mix_c.inputs["Factor"])
        if meta["alpha"] >= 0.99 and meta["emission"] <= 0.5:
            _add_ao_and_bump(nt, bsdf, mix_c.outputs["Result"], noise.outputs["Fac"], bump_strength=0.09, ao_fac=0.45)
        else:
            nt.links.new(mix_c.outputs["Result"], bsdf.inputs["Base Color"])
        if meta["emission"] > 0.0:
            bsdf.inputs["Emission Color"].default_value = (lin_r, lin_g, lin_b, 1.0)
            bsdf.inputs["Emission Strength"].default_value = meta["emission"] * 0.95

    bsdf.inputs["Roughness"].default_value = meta["roughness"]
    bsdf.inputs["Metallic"].default_value = meta["metallic"]
    if meta["alpha"] < 0.99:
        bsdf.inputs["Alpha"].default_value = meta["alpha"]
    mat_cache[mat_key] = mat
    return mat


def _pack_voxels_b64(coords: List[Tuple[int, int, int]]) -> str:
    buf = bytearray()
    for x, y, z in coords:
        buf.extend(struct.pack("<hhh", x, y, z))
    return base64.b64encode(zlib.compress(bytes(buf), level=6)).decode("ascii")


def _aim_camera(obj: bpy.types.Object, target: Tuple[float, float, float]) -> None:
    obj.rotation_euler = (Vector(target) - obj.location).to_track_quat("-Z", "Y").to_euler()


def _create_camera(name: str, loc_mc: Tuple[float, float, float], target_mc: Tuple[float, float, float], lens: float, col) -> bpy.types.Object:
    cd = bpy.data.cameras.new(name=name)
    cd.lens, cd.clip_end = lens, 400.0
    co = bpy.data.objects.new(name, cd)
    co.location = mc_to_blender(*loc_mc)
    _aim_camera(co, mc_to_blender(*target_mc))
    col.objects.link(co)
    return co


def setup_world_and_lighting(cam_col: bpy.types.Collection, center_mc: Tuple[float, float, float], span: float) -> None:
    scene = bpy.context.scene
    world = scene.world or bpy.data.worlds.new("Woodland_Daylight_Sky")
    scene.world = world
    nt = world.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputWorld")
    bg = nt.nodes.new("ShaderNodeBackground")
    tc = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position, ramp.color_ramp.elements[0].color = 0.0, (0.68, 0.79, 0.90, 1.0)
    ramp.color_ramp.elements[1].position, ramp.color_ramp.elements[1].color = 0.50, (0.20, 0.42, 0.76, 1.0)
    bg.inputs["Strength"].default_value = 0.95
    nt.links.new(tc.outputs["Generated"], sep.inputs["Vector"])
    nt.links.new(sep.outputs["Z"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], bg.inputs["Color"])
    nt.links.new(bg.outputs["Background"], out.inputs["Surface"])

    try:
        scene.view_settings.view_transform = "AgX"
        scene.view_settings.look = "AgX - Medium High Contrast"
    except Exception:
        scene.view_settings.view_transform = "Standard"
    scene.view_settings.exposure = 0.08

    cx, cy, cz = center_mc
    d = max(22.0, span * 1.4)
    # Warm sunlit woodland key from SW + crisp sky fill from NE so bark & leaves model with depth
    for lname, loc, col, energy, ang in (
        ("Sun_Key", (cx - d * 0.9, cy + d * 0.85, cz + d * 1.0), (1.0, 0.92, 0.78), 3.7, 2.2),
        ("Sun_Fill", (cx + d * 0.95, cy + d * 0.75, cz - d * 0.85), (0.72, 0.86, 1.0), 1.25, 22.0),
    ):
        ld = bpy.data.lights.new(name=lname, type="SUN")
        ld.color, ld.energy, ld.angle = col, energy, math.radians(ang)
        lo = bpy.data.objects.new(lname, ld)
        lo.location = mc_to_blender(*loc)
        _aim_camera(lo, mc_to_blender(*center_mc))
        cam_col.objects.link(lo)


def configure_live_viewport(cam_obj: Optional[bpy.types.Object] = None) -> None:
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
                if cam_obj and space and space.region_3d:
                    space.region_3d.view_perspective = "CAMERA"


def build_into_current_scene(
    voxel_json_path: str = DEFAULT_VOXEL_FILE,
    clear_default_only: bool = True,
    clear_collections: bool = False,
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
    if clear_collections:
        prefixes = ("01_", "02_", "03_", "04_", "05_", "06_", "07_")
        for col in [c for c in list(bpy.data.collections) if c.name.startswith(prefixes)]:
            for obj in list(col.objects):
                bpy.data.objects.remove(obj, do_unlink=True)
            bpy.data.collections.remove(col)
        for pool in (bpy.data.meshes, bpy.data.lights, bpy.data.cameras, bpy.data.materials):
            for db in list(pool):
                if db.users == 0:
                    pool.remove(db)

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
            all_block_at[(x, y, z)] = b
            if meta_cache[b]["opaque"] and meta_cache[b]["shape"] == "full":
                opaque_set.add((x, y, z))

    xs = [p[0] for p in all_block_at]
    ys = [p[1] for p in all_block_at]
    zs = [p[2] for p in all_block_at]
    cx, cy, cz = (min(xs) + max(xs)) / 2.0, (min(ys) + max(ys)) / 2.0, (min(zs) + max(zs)) / 2.0
    span = max(8.0, float(max(max(xs) - min(xs) + 1, max(ys) - min(ys) + 1, max(zs) - min(zs) + 1)))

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
            shape, props = meta["shape"], parse_props(bstate)
            verts: List[Tuple[float, float, float]] = []
            faces: List[Tuple[int, int, int, int]] = []
            if shape == "full" and meta["opaque"]:
                for x, y, z in coords:
                    bx, by, bz = x - 0.5, -z - 0.5, y - 0.5
                    for dx, dy, dz, quad in _DIRS:
                        if (x + dx, y + dy, z + dz) not in opaque_set:
                            base = len(verts)
                            verts.extend((bx + qx, by + qy, bz + qz) for qx, qy, qz in quad)
                            faces.append((base, base + 1, base + 2, base + 3))
            else:
                for x, y, z in coords:
                    _add_shaped_voxel(verts, faces, x, y, z, shape, props, all_block_at, meta_cache)
            if not faces:
                continue
            safe = f"{zname[:2]}_{bstate.replace('minecraft:', '').replace('[', '_').replace(']', '').replace('=', '_').replace(',', '_')}"[:58]
            mesh = bpy.data.meshes.new(safe)
            mesh.from_pydata(verts, [], faces)
            mesh.update()
            obj = bpy.data.objects.new(safe, mesh)
            obj.data.materials.append(_get_or_create_material(mat_cache, meta))
            obj["mc_block"], obj["mc_zone"] = bstate, zname
            obj["mc_voxels_b64"] = _pack_voxels_b64(coords)
            obj["mc_orig_verts"] = len(verts)
            col.objects.link(obj)
            total_objs += 1
            total_verts += len(verts)
            total_faces += len(faces)

    cam_col = bpy.data.collections.new("07_Cameras_And_Lighting")
    root_col.children.link(cam_col)
    setup_world_and_lighting(cam_col, (cx, cy, cz), span)
    d = span * 1.15
    cameras = {
        "Cam_Hero_Front_34": _create_camera("Cam_Hero_Front_34", (cx - d * 0.82, cy + d * 0.50, cz + d * 1.05), (cx, cy * 0.78, cz), 30.0, cam_col),
        "Cam_Front_East_34": _create_camera("Cam_Front_East_34", (cx + d * 0.90, cy + d * 0.48, cz + d * 0.96), (cx, cy * 0.78, cz), 30.0, cam_col),
        "Cam_Top_Plan": _create_camera("Cam_Top_Plan", (cx, cy + d * 1.60, cz + 0.40), (cx, cy * 0.35, cz), 34.0, cam_col),
        "Cam_Side_Profile": _create_camera("Cam_Side_Profile", (cx + d * 1.45, cy + span * 0.08, cz), (cx, cy * 0.80, cz), 34.0, cam_col),
        "Cam_Rear_North_34": _create_camera("Cam_Rear_North_34", (cx + d * 0.82, cy + d * 0.50, cz - d * 1.02), (cx, cy * 0.80, cz), 30.0, cam_col),
        "Cam_Close_Focus": _create_camera("Cam_Close_Focus", (cx, cy + span * 0.28, cz + span * 0.68), (cx, cy * 0.52, cz - 0.5), 26.0, cam_col),
    }

    scene = bpy.context.scene
    scene.camera = cameras["Cam_Hero_Front_34"]
    exporter_src = os.path.join(SCRIPT_DIR, "export_schematic.py")
    if os.path.isfile(exporter_src):
        if "Export_MC_Schematic.py" in bpy.data.texts:
            bpy.data.texts.remove(bpy.data.texts["Export_MC_Schematic.py"])
        with open(exporter_src, "r", encoding="utf-8") as ef:
            bpy.data.texts.new("Export_MC_Schematic.py").write(ef.read())

    elapsed = time.perf_counter() - t0
    print(f"[BLENDER] Built {total_objs} meshes | {total_verts:,} verts | {total_faces:,} faces in {elapsed:.2f}s")
    rendered: List[str] = []
    if render_dir:
        os.makedirs(render_dir, exist_ok=True)
        for eng in ("BLENDER_EEVEE", "BLENDER_EEVEE_NEXT"):
            try:
                scene.render.engine = eng
                break
            except TypeError:
                continue
        scene.render.resolution_x, scene.render.resolution_y = 1280, 720
        scene.render.image_settings.file_format = "PNG"
        if hasattr(scene, "eevee") and hasattr(scene.eevee, "taa_render_samples"):
            scene.eevee.taa_render_samples = 24
        for cname, cam_obj in cameras.items():
            scene.camera = cam_obj
            out_png = os.path.join(render_dir, f"{cname}.png")
            scene.render.filepath = out_png
            bpy.ops.render.render(write_still=True)
            rendered.append(out_png)
        scene.camera = cameras["Cam_Hero_Front_34"]
    if export_glb_path:
        os.makedirs(os.path.dirname(os.path.abspath(export_glb_path)), exist_ok=True)
        bpy.ops.export_scene.gltf(filepath=export_glb_path, export_format="GLB", export_image_format="AUTO")
    if save_blend_path:
        os.makedirs(os.path.dirname(os.path.abspath(save_blend_path)), exist_ok=True)
        bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(save_blend_path))
    if configure_viewport:
        configure_live_viewport(cameras["Cam_Hero_Front_34"])
    return {"meshes": total_objs, "verts": total_verts, "faces": total_faces, "renders": rendered, "save_blend_path": save_blend_path, "elapsed_s": round(elapsed, 2)}


def main() -> int:
    build_into_current_scene(voxel_json_path=DEFAULT_VOXEL_FILE, clear_default_only=True, render_dir=DEFAULT_RENDERS_DIR)
    return 0


if __name__ == "__main__":
    main()
