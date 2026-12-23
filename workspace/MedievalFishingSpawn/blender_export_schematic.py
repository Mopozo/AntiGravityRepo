"""Live Blender-to-Minecraft Schematic Re-Exporter (.schem + .litematic).

Works both:
  1) CLI via blender_local:
     python3.15 instructions/scripts/ag.py tool run blender_local \
         workspace/MedievalFishingSpawn/blender_export_schematic.py \
         --blend workspace/MedievalFishingSpawn/output/medieval_fishing_spawn.blend \
         --args --out workspace/MedievalFishingSpawn/output/reexported_spawn
  2) Inside Blender GUI (Text Editor -> Run Script on embedded `Export_MC_Schematic.py`).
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

_CANDIDATES = []
try:
    _CANDIDATES.append(os.path.dirname(os.path.abspath(__file__)))
except NameError:
    pass
if bpy.data.filepath:
    _blend_dir = os.path.dirname(bpy.data.filepath)
    _CANDIDATES.extend([_blend_dir, os.path.dirname(_blend_dir)])
for _d in _CANDIDATES:
    if _d and _d not in sys.path and os.path.isfile(os.path.join(_d, "schematic_io.py")):
        sys.path.insert(0, _d)

from schematic_io import (
    format_blockstate,
    parse_blockstate,
    write_litematic,
    write_sponge_schem,
)
from voxel_engine import closest_mc_block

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


def _voxelize_mesh_object(obj: bpy.types.Object, blockstate: str, out_voxels: Dict[Tuple[int, int, int], str]) -> int:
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


def export_scene_to_schematics(
    out_prefix: str,
    spawn_offset: Tuple[int, int, int] = (0, 52, 0),
    data_version: int = 3955,
) -> Dict[str, object]:
    voxels: Dict[Tuple[int, int, int], str] = {}
    lossless_count = 0
    voxelized_count = 0

    for obj in bpy.context.scene.objects:
        if obj.type != "MESH" or obj.hide_viewport:
            continue
        bstate = _get_object_mc_block(obj)
        orig_verts = int(obj.get("mc_orig_verts", -1))
        has_b64 = "mc_voxels_b64" in obj
        sx, sy, sz = obj.scale
        unscaled = abs(sx - 1.0) < 1e-3 and abs(sy - 1.0) < 1e-3 and abs(sz - 1.0) < 1e-3
        vert_match = orig_verts >= 0 and len(obj.data.vertices) == orig_verts

        if has_b64 and vert_match and unscaled:
            mw = obj.matrix_world
            rot_z = mw.to_euler().z
            rb = _rotate_blockstate(bstate, rot_z)
            for mx, my, mz in _unpack_voxels_b64(str(obj["mc_voxels_b64"])):
                bw = mw @ Vector((mx, -mz, my))
                out_pos = (int(round(bw.x)), int(round(bw.z)), int(round(-bw.y)))
                voxels[out_pos] = rb
                lossless_count += 1
        else:
            voxelized_count += _voxelize_mesh_object(obj, bstate, voxels)

    schem_path = f"{out_prefix}.schem"
    lite_path = f"{out_prefix}.litematic"
    schem_info = write_sponge_schem(voxels, schem_path, spawn_offset=spawn_offset, data_version=data_version)
    lite_info = write_litematic(
        voxels,
        lite_path,
        name="Aethelgard Medieval Fishing Spawn",
        region_name="MedievalFishingSpawn",
        data_version=data_version,
    )
    print(f"[EXPORT] lossless={lossless_count:,} voxelized={voxelized_count:,} total={len(voxels):,}")
    print(f"[EXPORT] .schem     -> {schem_info['path']} ({schem_info['bytes']:,} B)")
    print(f"[EXPORT] .litematic -> {lite_info['path']} ({lite_info['bytes']:,} B)")
    return {"schem": schem_info, "litematic": lite_info, "lossless": lossless_count, "voxelized": voxelized_count}


def _parse_cli_out_prefix() -> str:
    if "--out" in sys.argv:
        idx = sys.argv.index("--out")
        if idx + 1 < len(sys.argv):
            return sys.argv[idx + 1]
    base = bpy.data.filepath
    if base:
        return os.path.splitext(base)[0] + "_reexported"
    return os.path.join(os.getcwd(), "medieval_fishing_spawn_reexported")


if __name__ == "__main__":
    export_scene_to_schematics(_parse_cli_out_prefix())
