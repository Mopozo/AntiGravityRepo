"""Ready-to-run Blender -> Minecraft Schematic Exporter (.schem v2 + .litematic v6).

DO NOT run until the user approves prismarine_skygen_island inside Blender!
Supports live GUI Text Editor (`Export_MC_Schematic.py`) or CLI via `blender_local`.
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

_THIS_DIR = os.path.dirname(os.path.abspath(__file__)) if "__file__" in globals() else ""
_CANDS = [_THIS_DIR]
if bpy.data.filepath:
    _bd = os.path.dirname(bpy.data.filepath)
    _CANDS.extend([_bd, os.path.dirname(_bd)])
for _c in list(_CANDS):
    if _c:
        _CANDS.append(os.path.normpath(os.path.join(_c, "..", "..", "..", "MedievalFishingSpawn")))
        _CANDS.append(os.path.normpath(os.path.join(_c, "..", "..", "..", "..", "MedievalFishingSpawn")))
for _d in _CANDS:
    if _d and os.path.isdir(_d) and _d not in sys.path:
        sys.path.insert(0, _d)

from schematic_io import format_blockstate, parse_blockstate, verify_litematic, verify_schem, write_litematic, write_sponge_schem
from voxel_core import closest_mc_block

_FACING_CYCLE = ["north", "east", "south", "west"]


def _rotate_blockstate(blockstate: str, z_rot_rad: float) -> str:
    steps = int(round((-z_rot_rad) / (math.pi / 2.0))) % 4
    if steps == 0:
        return blockstate
    name, props = parse_blockstate(blockstate)
    changed = False
    if "facing" in props and props["facing"] in _FACING_CYCLE:
        props["facing"] = _FACING_CYCLE[(_FACING_CYCLE.index(props["facing"]) + steps) % 4]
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
                return closest_mc_block((c[0], c[1], c[2]), bsdf.inputs["Alpha"].default_value)
    return "minecraft:stone"


def _unpack_voxels_b64(b64_str: str) -> List[Tuple[int, int, int]]:
    raw = zlib.decompress(base64.b64decode(b64_str.encode("ascii")))
    return [struct.unpack_from("<hhh", raw, i * 6) for i in range(len(raw) // 6)]


def _voxelize_mesh_object(obj: bpy.types.Object, blockstate: str, out_voxels: Dict[Tuple[int, int, int], str]) -> int:
    depsgraph = bpy.context.evaluated_depsgraph_get()
    eval_obj = obj.evaluated_get(depsgraph)
    mesh = eval_obj.to_mesh()
    if not mesh or not mesh.polygons:
        eval_obj.to_mesh_clear()
        return 0
    mesh.calc_loop_triangles()
    mw = obj.matrix_world
    wv = [mw @ v.co for v in mesh.vertices]
    tris = [(t.vertices[0], t.vertices[1], t.vertices[2]) for t in mesh.loop_triangles]
    bvh = BVHTree.FromPolygons(wv, tris)
    xs, ys, zs = [v.x for v in wv], [v.y for v in wv], [v.z for v in wv]
    added = 0
    for bx in range(math.floor(min(xs)), math.ceil(max(xs)) + 1):
        for by in range(math.floor(min(ys)), math.ceil(max(ys)) + 1):
            for bz in range(math.floor(min(zs)), math.ceil(max(zs)) + 1):
                loc, _, _, dist = bvh.find_nearest(Vector((bx, by, bz)))
                if loc is not None and dist <= 0.52:
                    out_voxels[(bx, bz, -by)] = blockstate
                    added += 1
    eval_obj.to_mesh_clear()
    return added


def collect_scene_voxels() -> Dict[Tuple[int, int, int], str]:
    out: Dict[Tuple[int, int, int], str] = {}
    for obj in bpy.data.objects:
        if obj.type != "MESH" or obj.hide_viewport or any(c.name.startswith("07_") for c in obj.users_collection):
            continue
        loc, z_rot = obj.matrix_world.translation, obj.matrix_world.to_euler().z
        dx, dy, dz = int(round(loc.x)), int(round(loc.z)), int(round(-loc.y))
        rot_state = _rotate_blockstate(_get_object_mc_block(obj), z_rot)
        if "mc_voxels_b64" in obj:
            steps = int(round((-z_rot) / (math.pi / 2.0))) % 4
            for x, y, z in _unpack_voxels_b64(str(obj["mc_voxels_b64"])):
                rx, rz = x, z
                for _ in range(steps):
                    rx, rz = -rz, rx
                out[(rx + dx, y + dy, rz + dz)] = rot_state
        else:
            _voxelize_mesh_object(obj, rot_state, out)
    return out


def export_both(out_prefix: str) -> None:
    voxels = collect_scene_voxels()
    if not voxels:
        raise RuntimeError("No voxels collected from current Blender scene.")
    sp, lp = f"{out_prefix}.schem", f"{out_prefix}.litematic"
    os.makedirs(os.path.dirname(os.path.abspath(sp)), exist_ok=True)
    write_sponge_schem(voxels, sp, origin=(0, 0, 0), spawn_offset=(0, 0, 0))
    write_litematic(
        voxels,
        lp,
        name="prismarine_skygen_island",
        author="BlenderAssets",
        description="Aquatic/Prismarine 22-block Skygen PvP Island",
        region_name="prismarine_skygen_island",
    )
    print("[EXPORT] .schem:", verify_schem(sp))
    print("[EXPORT] .litematic:", verify_litematic(lp))


if __name__ == "__main__":
    prefix = os.path.join(_THIS_DIR or os.getcwd(), "output", "prismarine_skygen_island")
    if "--" in sys.argv:
        args = sys.argv[sys.argv.index("--") + 1:]
        if "--out" in args:
            prefix = args[args.index("--out") + 1]
    export_both(prefix)
