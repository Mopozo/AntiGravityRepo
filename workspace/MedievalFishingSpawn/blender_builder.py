"""Blender 5.3+ scene builder for the Floating Medieval Sky-Island Fishing RNG Spawn Map.

Run headless via:
  python3.15 instructions/scripts/ag.py tool run blender_local \
      workspace/MedievalFishingSpawn/blender_builder.py \
      --clear --save workspace/MedievalFishingSpawn/output/medieval_fishing_spawn.blend \
      --export workspace/MedievalFishingSpawn/output/medieval_fishing_spawn.glb

Visual & Geometric Upgrades:
- Seamless waterfalls (water top face drops -0.12 only when no water is above).
- Connected fences, walls, glass panes & iron bars (cardinal neighbor detection).
- Oriented trapdoors, chains, pointed dripstone, amethyst clusters, campfires,
  torches, cauldrons, lava, bells, stairs, slabs, lanterns, chests, anvils, lecterns.
- Procedural noise variation + ShaderNodeAmbientOcclusion crevice shading (no deprecated use_nodes).
- Golden-hour Sun key + cool sky fill + localized warm/arcane point lights inside
  the Dungeon Cavern, Waterfall Grotto, Blacksmith Forge, and Enchanter Relic.
- 7 curated camera renders saved to output/renders/.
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
from typing import Dict, List, Set, Tuple

import bpy
from mathutils import Vector

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from voxel_engine import base_block_name, get_block_meta, parse_props

OUT_DIR = os.path.join(SCRIPT_DIR, "output")
VOXEL_FILE = os.path.join(OUT_DIR, "spawn_voxels.json.gz")
RENDERS_DIR = os.path.join(OUT_DIR, "renders")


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
        (base + 0, base + 3, base + 2, base + 1),  # -Z bottom
        (base + 4, base + 5, base + 6, base + 7),  # +Z top
        (base + 0, base + 1, base + 5, base + 4),  # -Y south
        (base + 2, base + 3, base + 7, base + 6),  # +Y north
        (base + 0, base + 4, base + 7, base + 3),  # -X west
        (base + 1, base + 2, base + 6, base + 5),  # +X east
    ])


def _add_tapered_spike(verts: List, faces: List, cx: float, cy: float, bz: float, base_r: float, height: float, down: bool = True) -> None:
    base = len(verts)
    if down:
        z_base, z_tip = bz + 1.0, bz + 1.0 - height
    else:
        z_base, z_tip = bz, bz + height
    verts.extend([
        (cx - base_r, cy - base_r, z_base),
        (cx + base_r, cy - base_r, z_base),
        (cx + base_r, cy + base_r, z_base),
        (cx - base_r, cy + base_r, z_base),
        (cx, cy, z_tip),
    ])
    if down:
        faces.extend([
            (base + 0, base + 1, base + 2, base + 3),
            (base + 0, base + 4, base + 1),
            (base + 1, base + 4, base + 2),
            (base + 2, base + 4, base + 3),
            (base + 3, base + 4, base + 0),
        ])
    else:
        faces.extend([
            (base + 3, base + 2, base + 1, base + 0),
            (base + 0, base + 1, base + 4),
            (base + 1, base + 2, base + 4),
            (base + 2, base + 3, base + 4),
            (base + 3, base + 0, base + 4),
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

# MC cardinal neighbor offsets (dx, dz) and Blender-space direction vectors
_CARDINALS = [
    (1, 0, "east"),    # +X
    (-1, 0, "west"),   # -X
    (0, -1, "north"),  # -Z_mc (+Y_b)
    (0, 1, "south"),   # +Z_mc (-Y_b)
]


def _should_connect(nb_state: str | None, shape: str, meta_cache: Dict[str, dict]) -> bool:
    if nb_state is None:
        return False
    m = meta_cache[nb_state]
    if m["opaque"] and m["shape"] == "full":
        return True
    return m["shape"] == shape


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
    elif shape == "slab_bottom":
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.72)
    elif shape == "stair":
        half = props.get("half", "bottom")
        facing = props.get("facing", "north")
        if half == "top":
            _add_box(verts, faces, bx, by, bz + 0.5, bx + 1, by + 1, bz + 1)
            z0, z1 = bz, bz + 0.5
        else:
            _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.5)
            z0, z1 = bz + 0.5, bz + 1.0
        if facing == "north":
            _add_box(verts, faces, bx, by + 0.5, z0, bx + 1, by + 1, z1)
        elif facing == "south":
            _add_box(verts, faces, bx, by, z0, bx + 1, by + 0.5, z1)
        elif facing == "east":
            _add_box(verts, faces, bx + 0.5, by, z0, bx + 1, by + 1, z1)
        else:
            _add_box(verts, faces, bx, by, z0, bx + 0.5, by + 1, z1)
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
        axis = props.get("axis", "y")
        if axis == "x":
            _add_box(verts, faces, bx, by + 0.44, bz + 0.44, bx + 1.0, by + 0.56, bz + 0.56)
        elif axis == "z":
            _add_box(verts, faces, bx + 0.44, by, bz + 0.44, bx + 0.56, by + 1.0, bz + 0.56)
        else:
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
        z_off = 0.20 if hanging else 0.0
        _add_box(verts, faces, bx + 0.31, by + 0.31, bz + z_off, bx + 0.69, by + 0.69, bz + z_off + 0.52)
        if hanging:
            _add_box(verts, faces, bx + 0.46, by + 0.46, bz + z_off + 0.52, bx + 0.54, by + 0.54, bz + 1.0)
    elif shape == "torch":
        _add_box(verts, faces, bx + 0.43, by + 0.43, bz, bx + 0.57, by + 0.57, bz + 0.64)
    elif shape == "campfire":
        _add_box(verts, faces, bx + 0.05, by + 0.12, bz, bx + 0.95, by + 0.32, bz + 0.22)
        _add_box(verts, faces, bx + 0.05, by + 0.68, bz, bx + 0.95, by + 0.88, bz + 0.22)
        _add_box(verts, faces, bx + 0.15, by + 0.15, bz + 0.12, bx + 0.85, by + 0.85, bz + 0.35)
        _add_box(verts, faces, bx + 0.32, by + 0.32, bz + 0.35, bx + 0.68, by + 0.68, bz + 0.85)
    elif shape == "dripstone":
        down = props.get("vertical_direction", "down") == "down"
        thick = props.get("thickness", "tip")
        r = 0.16 if thick == "tip" else (0.28 if thick == "frustum" else 0.38)
        _add_tapered_spike(verts, faces, bx + 0.5, by + 0.5, bz, r, 0.98 if thick == "tip" else 1.0, down=down)
    elif shape == "crystal":
        down = props.get("facing", "up") == "down"
        _add_tapered_spike(verts, faces, bx + 0.5, by + 0.5, bz, 0.22, 0.78, down=down)
        _add_tapered_spike(verts, faces, bx + 0.34, by + 0.62, bz, 0.12, 0.52, down=down)
        _add_tapered_spike(verts, faces, bx + 0.66, by + 0.38, bz, 0.12, 0.48, down=down)
    elif shape == "bell":
        _add_box(verts, faces, bx + 0.46, by + 0.46, bz + 0.78, bx + 0.54, by + 0.54, bz + 1.0)
        _add_box(verts, faces, bx + 0.26, by + 0.26, bz + 0.35, bx + 0.74, by + 0.74, bz + 0.78)
        _add_box(verts, faces, bx + 0.20, by + 0.20, bz + 0.20, bx + 0.80, by + 0.80, bz + 0.35)
    elif shape == "cauldron":
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 0.25, bz + 1)
        _add_box(verts, faces, bx, by, bz, bx + 0.16, by + 1, bz + 1)
        _add_box(verts, faces, bx + 0.84, by, bz, bx + 1, by + 1, bz + 1)
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 0.16, bz + 1)
        _add_box(verts, faces, bx, by + 0.84, bz, bx + 1, by + 1, bz + 1)
    elif shape == "carpet":
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.08)
    elif shape == "lily":
        _add_box(verts, faces, bx + 0.06, by + 0.06, bz + 0.02, bx + 0.94, by + 0.94, bz + 0.08)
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
        _add_box(verts, faces, bx + 0.32, by + 0.32, bz, bx + 0.68, by + 0.68, bz + 0.68)
    else:
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 1)


def _get_or_create_material(mat_cache: Dict[str, bpy.types.Material], meta: dict) -> bpy.types.Material:
    mat_key = meta["mat_key"]
    if mat_key in mat_cache:
        return mat_cache[mat_key]
    mat = bpy.data.materials.new(name=f"MC_{mat_key}")
    # Blender 5.x+: node trees are enabled by default; do NOT set deprecated mat.use_nodes = True
    mat["mc_block"] = f"minecraft:{mat_key}"
    nt = mat.node_tree
    bsdf = nt.nodes.get("Principled BSDF")
    if bsdf is None:
        bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")

    r, g, b = meta["rgb"]
    lin_r, lin_g, lin_b = r ** 2.2, g ** 2.2, b ** 2.2

    tex_coord = nt.nodes.new("ShaderNodeTexCoord")
    noise = nt.nodes.new("ShaderNodeTexNoise")
    noise.inputs["Scale"].default_value = 3.2
    noise.inputs["Detail"].default_value = 4.0
    nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])

    # Properly scaled procedural variation: Noise.Fac * 0.24 -> MixRGB.Factor
    mul_noise = nt.nodes.new("ShaderNodeMath")
    mul_noise.operation = "MULTIPLY"
    mul_noise.inputs[1].default_value = 0.24 if meta["alpha"] >= 0.99 else 0.08
    nt.links.new(noise.outputs["Fac"], mul_noise.inputs[0])

    mix_col = nt.nodes.new("ShaderNodeMix")
    mix_col.data_type = "RGBA"
    mix_col.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
    mix_col.inputs["B"].default_value = (lin_r * 0.64, lin_g * 0.64, lin_b * 0.64, 1.0)
    nt.links.new(mul_noise.outputs["Value"], mix_col.inputs["Factor"])

    # Ambient Occlusion crevice darkening for crisp medieval depth
    if meta["alpha"] >= 0.99 and meta["emission"] <= 0.5:
        ao = nt.nodes.new("ShaderNodeAmbientOcclusion")
        ao.samples = 8
        ao.inputs["Distance"].default_value = 1.8
        nt.links.new(mix_col.outputs["Result"], ao.inputs["Color"])

        mix_ao = nt.nodes.new("ShaderNodeMix")
        mix_ao.data_type = "RGBA"
        mix_ao.blend_type = "MULTIPLY"
        mix_ao.inputs["Factor"].default_value = 0.42
        nt.links.new(mix_col.outputs["Result"], mix_ao.inputs["A"])
        nt.links.new(ao.outputs["AO"], mix_ao.inputs["B"])
        nt.links.new(mix_ao.outputs["Result"], bsdf.inputs["Base Color"])
    else:
        nt.links.new(mix_col.outputs["Result"], bsdf.inputs["Base Color"])

    bsdf.inputs["Roughness"].default_value = meta["roughness"]
    bsdf.inputs["Metallic"].default_value = meta["metallic"]
    if meta["emission"] > 0.0:
        bsdf.inputs["Emission Color"].default_value = (lin_r, lin_g, lin_b, 1.0)
        bsdf.inputs["Emission Strength"].default_value = meta["emission"] * 0.90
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
    cam_obj.rotation_euler = direction.to_track_quat("-Z", "Y").to_euler()


def _create_camera(name: str, loc_mc: Tuple[float, float, float], target_mc: Tuple[float, float, float], lens: float, col: bpy.types.Collection) -> bpy.types.Object:
    cam_data = bpy.data.cameras.new(name=name)
    cam_data.lens = lens
    cam_data.clip_end = 800.0
    cam_obj = bpy.data.objects.new(name, cam_data)
    cam_obj.location = mc_to_blender(*loc_mc)
    _aim_camera(cam_obj, mc_to_blender(*target_mc))
    col.objects.link(cam_obj)
    return cam_obj


def _add_point_light(name: str, loc_mc: Tuple[float, float, float], color: Tuple[float, float, float], energy: float, radius: float, col: bpy.types.Collection, cast_shadow: bool = False) -> None:
    ldata = bpy.data.lights.new(name=name, type="POINT")
    ldata.color = color
    ldata.energy = energy
    ldata.shadow_soft_size = radius
    ldata.use_shadow = cast_shadow
    lobj = bpy.data.objects.new(name, ldata)
    lobj.location = mc_to_blender(*loc_mc)
    col.objects.link(lobj)


def setup_world_and_lighting(cam_col: bpy.types.Collection) -> None:
    scene = bpy.context.scene
    world = scene.world or bpy.data.worlds.new("SkyIsland")
    scene.world = world
    nt = world.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputWorld")
    bg = nt.nodes.new("ShaderNodeBackground")
    tex_coord = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position = 0.0
    ramp.color_ramp.elements[0].color = (0.58, 0.72, 0.90, 1.0)  # Soft atmospheric sky-island horizon
    ramp.color_ramp.elements[1].position = 0.55
    ramp.color_ramp.elements[1].color = (0.14, 0.34, 0.76, 1.0)  # Crisp zenith sky blue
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
    scene.view_settings.exposure = -0.25

    # Golden-hour crisp Sun key + cool atmospheric sky fill
    sun_data = bpy.data.lights.new(name="Sun_Key", type="SUN")
    sun_data.energy = 3.1
    sun_data.color = (1.0, 0.91, 0.76)
    sun_data.angle = math.radians(1.6)
    sun_obj = bpy.data.objects.new("Sun_Key", sun_data)
    sun_obj.location = mc_to_blender(-70, 95, 75)
    _aim_camera(sun_obj, mc_to_blender(4, 52, -4))
    cam_col.objects.link(sun_obj)

    fill_data = bpy.data.lights.new(name="Sun_Fill", type="SUN")
    fill_data.energy = 0.72
    fill_data.color = (0.68, 0.82, 1.0)
    fill_data.angle = math.radians(16.0)
    fill_obj = bpy.data.objects.new("Sun_Fill", fill_data)
    fill_obj.location = mc_to_blender(75, 55, -60)
    _aim_camera(fill_obj, mc_to_blender(0, 52, 0))
    cam_col.objects.link(fill_obj)

    # Localized atmospheric interior/accent lights
    _add_point_light("Light_Spawn_Fountain", (0, 56.5, -8), (1.0, 0.82, 0.44), 550.0, 1.4, cam_col, False)
    _add_point_light("Light_Blacksmith_Forge", (-41, 53.5, -5), (1.0, 0.46, 0.12), 1400.0, 1.6, cam_col, False)
    _add_point_light("Light_Enchanter_Relic", (-43, 86, 29), (0.76, 0.42, 1.0), 1100.0, 2.0, cam_col, False)
    _add_point_light("Light_Waterfall_Grotto", (-23, 50, -24), (0.34, 0.88, 1.0), 900.0, 1.6, cam_col, False)
    _add_point_light("Light_Dungeon_Skylight", (43, 58, -32), (1.0, 0.84, 0.48), 2400.0, 2.2, cam_col, False)
    _add_point_light("Light_Dungeon_Lava", (47, 45.5, -23), (1.0, 0.40, 0.08), 1800.0, 1.8, cam_col, False)
    _add_point_light("Light_Dungeon_Water", (42, 46, -37), (0.28, 0.86, 1.0), 1400.0, 1.8, cam_col, False)
    _add_point_light("Light_Dungeon_Portal", (49.5, 50.0, -31.5), (0.78, 0.28, 1.0), 1400.0, 2.4, cam_col, False)
    _add_point_light("Light_Lighthouse_Beacon", (37, 73, 43), (1.0, 0.94, 0.72), 1800.0, 1.8, cam_col, False)


def main() -> int:
    t0 = time.perf_counter()
    with gzip.open(VOXEL_FILE, "rt", encoding="utf-8") as f:
        data = json.load(f)

    palette: List[str] = data["palette"]
    zones: Dict[str, List[List[int]]] = data["zones"]

    opaque_set: Set[Tuple[int, int, int]] = set()
    all_block_at: Dict[Tuple[int, int, int], str] = {}
    meta_cache: Dict[str, dict] = {b: get_block_meta(b) for b in palette}
    water_set: Set[Tuple[int, int, int]] = set()

    for entries in zones.values():
        for x, y, z, pidx in entries:
            b = palette[pidx]
            pos = (x, y, z)
            all_block_at[pos] = b
            m = meta_cache[b]
            if m["opaque"] and m["shape"] == "full":
                opaque_set.add(pos)
            elif m["shape"] == "water":
                water_set.add(pos)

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
            is_water = shape == "water"
            is_lava = shape == "lava"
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
            elif is_water or is_lava or (is_full and not meta["opaque"]):
                for x, y, z in coords:
                    bx, by, bz = x - 0.5, -z - 0.5, y - 0.5
                    # Seamless waterfalls: only lower top face if NO matching water above!
                    top_drop = 0.12 if ((is_water and (x, y + 1, z) not in water_set) or is_lava) else 0.0
                    for dx, dy, dz, quad in _DIRS:
                        nb = all_block_at.get((x + dx, y + dy, z + dz))
                        if nb == bstate or (nb is not None and meta_cache[nb]["opaque"] and meta_cache[nb]["shape"] == "full"):
                            continue
                        base = len(verts)
                        verts.extend(
                            (bx + qx, by + qy, bz + (qz - top_drop if (top_drop > 0.0 and qz == 1) else qz))
                            for qx, qy, qz in quad
                        )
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

    cam_col = bpy.data.collections.new("12_Cameras_And_Lighting")
    root_col.children.link(cam_col)
    setup_world_and_lighting(cam_col)

    cameras = {
        "Cam_Hero_Floating_Island": _create_camera("Cam_Hero_Floating_Island", (-122, 62, 150), (2, 50, -2), 28.0, cam_col),
        "Cam_Overview_Iso": _create_camera("Cam_Overview_Iso", (98, 140, 118), (2, 54, -2), 27.0, cam_col),
        "Cam_Spawn_To_Castle": _create_camera("Cam_Spawn_To_Castle", (0, 56, 11), (6, 75, -45), 22.0, cam_col),
        "Cam_Harbor_And_Lighthouse": _create_camera("Cam_Harbor_And_Lighthouse", (74, 68, 98), (12, 55, 36), 26.0, cam_col),
        "Cam_Blacksmith_And_Enchanter": _create_camera("Cam_Blacksmith_And_Enchanter", (-4, 68, 38), (-36, 58, 8), 25.0, cam_col),
        "Cam_Crates_Sanctuary": _create_camera("Cam_Crates_Sanctuary", (24, 57, 9), (40, 54.5, 6), 22.0, cam_col),
        "Cam_Dungeon_Cavern": _create_camera("Cam_Dungeon_Cavern", (36.5, 50.0, -25.8), (52.5, 50.5, -32.0), 18.0, cam_col),
    }

    scene = bpy.context.scene
    scene.camera = cameras["Cam_Hero_Floating_Island"]

    # Embed live schematic re-exporter script
    exporter_src = os.path.join(SCRIPT_DIR, "blender_export_schematic.py")
    if os.path.isfile(exporter_src):
        txt = bpy.data.texts.new("Export_MC_Schematic.py")
        with open(exporter_src, "r", encoding="utf-8") as ef:
            txt.write(ef.read())

    print(f"[BLENDER] Built {total_objs} meshes | {total_verts:,} verts | {total_faces:,} faces in {time.perf_counter()-t0:.2f}s")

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
    if hasattr(scene, "eevee"):
        if hasattr(scene.eevee, "taa_render_samples"):
            scene.eevee.taa_render_samples = 24
        if hasattr(scene.eevee, "shadow_pool_size"):
            try:
                scene.eevee.shadow_pool_size = "1024"
            except Exception:
                pass

    for cname, cam_obj in cameras.items():
        scene.camera = cam_obj
        out_png = os.path.join(RENDERS_DIR, f"{cname}.png")
        scene.render.filepath = out_png
        bpy.ops.render.render(write_still=True)
        print(f"[RENDER] Saved {out_png}")

    scene.camera = cameras["Cam_Hero_Floating_Island"]
    return 0


if __name__ == "__main__":
    main()
