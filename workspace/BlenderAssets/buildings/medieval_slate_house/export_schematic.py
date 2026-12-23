"""Ready-to-run Blender -> Minecraft Schematic Exporter (.schem v2 + .litematic v6).

DO NOT run until the user approves the house inside Blender!
Supports both:
  1) Live Blender GUI: open embedded Text Editor script `Export_MC_Schematic.py` -> Run Script.
  2) CLI via blender_local:
     python3.15 instructions/scripts/ag.py tool run blender_local \
         workspace/BlenderAssets/buildings/medieval_slate_house/export_schematic.py \
         --blend workspace/BlenderAssets/buildings/medieval_slate_house/output/medieval_slate_house.blend \
         --args --out workspace/BlenderAssets/buildings/medieval_slate_house/output/medieval_slate_house
"""
from __future__ import annotations

import base64
import math
import os
import struct
import sys
import zlib
from typing import Dict, List, Tuple

import bpy
from mathutils import Vector
from mathutils.bvhtree import BVHTree

_THIS_DIR = ""
try:
    _THIS_DIR = os.path.dirname(os.path.abspath(__file__))
except NameError:
    pass

_CANDIDATES = [_THIS_DIR]
if bpy.data.filepath:
    _bd = os.path.dirname(bpy.data.filepath)
    _CANDIDATES.extend([_bd, os.path.dirname(_bd)])

# Resolve local voxel_core.py and shared schematic_io.py
_WORKSPACE_CANDS = list(_CANDIDATES)
for _c in list(_CANDIDATES):
    if _c:
        _WORKSPACE_CANDS.append(os.path.normpath(os.path.join(_c, "..", "..", "..", "MedievalFishingSpawn")))
        _WORKSPACE_CANDS.append(os.path.normpath(os.path.join(_c, "..", "..", "..", "..", "MedievalFishingSpawn")))
_WORKSPACE_CANDS.append(r"c:\Users\ajwer\Downloads\AntiGravity\workspace\MedievalFishingSpawn")
_WORKSPACE_CANDS.append(r"c:\Users\ajwer\Downloads\AntiGravity\workspace\BlenderAssets\buildings\medieval_slate_house")

for _d in _WORKSPACE_CANDS:
    if _d and os.path.isdir(_d) and _d not in sys.path:
        sys.path.insert(0, _d)

from schematic_io import (
    format_blockstate,
    parse_blockstate,
    verify_litematic,
    verify_schem,
    write_litematic,
    write_sponge_schem,
)
from voxel_core import closest_mc_block

_FACING_CYCLE = ["north", "east", "south", "west"]


def _rotate_blockstate(blockstate: str, z_rot_rad: float) -> str:
    steps = int(round((-z_rot_rad) / (math.pi / 2.0))) % 4
    if steps == 0:
        return blockstate
    name, props = parse_blockstate(blockstate)
    changed = False
    if "facing" in props and props["facing"] in _FACING_CYCLE:
        idx = _FACING_CYCLE.index(props["facing"])
        props["facing"] = _FACING_CYCLE[(idx + steps) % 4]
        changed = True
    if "axis" in props and props["axis"] in ("x", "z") and (steps % 2 == 1):
        props["axis"] = "z" if props["axis"] == "x" else "x"
        changed = True
    return format_blockstate(name, props) if changed else blockstate


def _get_object_mc_block(obj: bpy.types.Object) -> str:
    if "mc_block" in obj:
        return str(obj["mc_block"])
    if obj.data and obj.data.materials:
        mat = obj.data.materials[0]
        if mat and "mc_block" in mat:
            return str(mat["mc_block"])
        if mat and mat.node_tree:
            bsdf = mat.node_tree.nodes.get("Principled BSDF")
            if bsdf:
                c = bsdf.inputs["Base Color"].default_value
                a = bsdf.inputs["Alpha"].default_value
                return closest_mc_block((c[0], c[1], c[2]), a)
    return "minecraft:stone"


def _unpack_voxels_b64(b64_str: str) -> List[Tuple[int, int, int]]:
    raw = zlib.decompress(base64.b64decode(b64_str.encode("ascii")))
    n = len(raw) // 6
    return [struct.unpack_from("<hhh", raw, i * 6) for i in range(n)]


def _voxelize_mesh_object(
    obj: bpy.types.Object, blockstate: str, out_voxels: Dict[Tuple[int, int, int], str]
) -> int:
    depsgraph = bpy.context.evaluated_depsgraph_get()
    eval_obj = obj.evaluated_get(depsgraph)
    mesh = eval_obj.to_mesh()
    if not mesh or not mesh.polygons:
        eval_obj.to_mesh_clear()
        return 0
    mesh.calc_loop_triangles()
    mw = obj.matrix_world
    world_verts = [mw @ v.co for v in mesh.vertices]
    tris = [(t.vertices[0], t.vertices[1], t.vertices[2]) for t in mesh.loop_triangles]
    bvh = BVHTree.FromPolygons(world_verts, tris)

    xs = [v.x for v in world_verts]
    ys = [v.y for v in world_verts]
    zs = [v.z for v in world_verts]
    x0, x1 = math.floor(min(xs)), math.ceil(max(xs))
    y0, y1 = math.floor(min(ys)), math.ceil(max(ys))
    z0, z1 = math.floor(min(zs)), math.ceil(max(zs))

    placed = 0
    for bx in range(x0, x1 + 1):
        for by in range(y0, y1 + 1):
            for bz in range(z0, z1 + 1):
                p = Vector((bx, by, bz))
                loc, _norm, _idx, dist = bvh.find_nearest(p, 0.72)
                if loc is not None and dist <= 0.72:
                    mx, my, mz = bx, bz, -by
                    out_voxels[(mx, my, mz)] = blockstate
                    placed += 1
    eval_obj.to_mesh_clear()
    return placed


def export_scene_to_schematics(out_stem: str) -> Dict[str, dict]:
    voxels: Dict[Tuple[int, int, int], str] = {}
    for obj in bpy.data.objects:
        if obj.type != "MESH" or obj.hide_render:
            continue
        if obj.name.startswith("Cam_") or obj.name.startswith("Light_"):
            continue
        blockstate = _get_object_mc_block(obj)
        mw = obj.matrix_world
        loc = mw.to_translation()
        euler = mw.to_euler()
        scale = mw.to_scale()
        is_unscaled = (
            abs(scale.x - 1.0) < 1e-3 and abs(scale.y - 1.0) < 1e-3 and abs(scale.z - 1.0) < 1e-3
        )
        is_unmodified = (
            "mc_voxels_b64" in obj
            and "mc_orig_verts" in obj
            and len(obj.data.vertices) == int(obj["mc_orig_verts"])
            and is_unscaled
        )
        if is_unmodified:
            coords = _unpack_voxels_b64(str(obj["mc_voxels_b64"]))
            rot_b = _rotate_blockstate(blockstate, euler.z)
            dx, dy, dz = int(round(loc.x)), int(round(loc.z)), int(round(-loc.y))
            rot_z = mw.to_3x3()
            has_rot = abs(euler.x) > 1e-3 or abs(euler.y) > 1e-3 or abs(euler.z) > 1e-3
            for mx, my, mz in coords:
                if has_rot:
                    bv = rot_z @ Vector((mx, -mz, my))
                    tx = int(round(bv.x + loc.x))
                    ty = int(round(bv.z + loc.z))
                    tz = int(round(-bv.y - loc.y))
                else:
                    tx, ty, tz = mx + dx, my + dy, mz + dz
                voxels[(tx, ty, tz)] = rot_b
        else:
            _voxelize_mesh_object(obj, blockstate, voxels)

    if not voxels:
        raise RuntimeError("No voxelizable mesh objects found in Blender scene.")

    schem_path = f"{out_stem}.schem"
    lite_path = f"{out_stem}.litematic"

    write_sponge_schem(
        voxels,
        schem_path,
    )
    write_litematic(
        voxels,
        lite_path,
        name="Aethelgard Medieval Slate House",
        author="MedievalSlateHouse Builder",
        description="L-shaped two-story medieval village house with swept deepslate roof, oriel bay, porch, chimney & furnished interior",
        region_name="MedievalSlateHouse",
    )
    schem_info = verify_schem(schem_path)
    lite_info = verify_litematic(lite_path)
    print(f"[EXPORT] .schem verified: {schem_path} -> {schem_info}")
    print(f"[EXPORT] .litematic verified: {lite_path} -> {lite_info}")
    return {"schem": schem_info, "litematic": lite_info}


def main() -> int:
    argv = sys.argv
    out_stem = os.path.join(
        os.path.dirname(bpy.data.filepath) if bpy.data.filepath else (_THIS_DIR or "."),
        "medieval_slate_house",
    )
    if "--out" in argv:
        idx = argv.index("--out")
        if idx + 1 < len(argv):
            out_stem = argv[idx + 1]
    export_scene_to_schematics(out_stem)
    return 0


if __name__ == "__main__":
    main()
