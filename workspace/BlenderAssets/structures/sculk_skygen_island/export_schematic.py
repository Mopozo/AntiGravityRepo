"""Ready-to-run Blender -> Minecraft Schematic Exporter (.schem v2 + .litematic v6).

DO NOT run until the user approves the Sculk Skygen Island inside Blender!
Supports both:
  1) Live Blender GUI: open embedded Text Editor script `Export_MC_Schematic.py` -> Run Script.
  2) CLI via blender_local:
     python3.15 instructions/scripts/ag.py tool run blender_local \
         workspace/BlenderAssets/structures/sculk_skygen_island/export_schematic.py \
         --blend workspace/BlenderAssets/structures/sculk_skygen_island/output/sculk_skygen_island.blend \
         --args --out workspace/BlenderAssets/structures/sculk_skygen_island/output/sculk_skygen_island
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

_WORKSPACE_CANDS = list(_CANDIDATES)
for _c in list(_CANDIDATES):
    if _c:
        _WORKSPACE_CANDS.append(os.path.normpath(os.path.join(_c, "..", "..", "..", "MedievalFishingSpawn")))
        _WORKSPACE_CANDS.append(os.path.normpath(os.path.join(_c, "..", "..", "..", "..", "MedievalFishingSpawn")))
_WORKSPACE_CANDS.append(r"c:\Users\ajwer\Downloads\AntiGravity\workspace\MedievalFishingSpawn")
_WORKSPACE_CANDS.append(r"c:\Users\ajwer\Downloads\AntiGravity\workspace\BlenderAssets\structures\sculk_skygen_island")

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
    return "minecraft:deepslate"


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

    added = 0
    for bx in range(x0, x1 + 1):
        for by in range(y0, y1 + 1):
            for bz in range(z0, z1 + 1):
                p = Vector((bx, by, bz))
                loc, norm, idx, dist = bvh.find_nearest(p)
                if loc is not None and dist <= 0.52:
                    mx, my, mz = bx, bz, -by
                    out_voxels[(mx, my, mz)] = blockstate
                    added += 1
    eval_obj.to_mesh_clear()
    return added


def collect_scene_voxels() -> Dict[Tuple[int, int, int], str]:
    out: Dict[Tuple[int, int, int], str] = {}
    for obj in bpy.data.objects:
        if obj.type != "MESH" or obj.hide_viewport:
            continue
        if any(c.name.startswith("07_") for c in obj.users_collection):
            continue
        bstate = _get_object_mc_block(obj)
        loc = obj.matrix_world.translation
        dx, dy, dz = int(round(loc.x)), int(round(loc.z)), int(round(-loc.y))
        z_rot = obj.matrix_world.to_euler().z
        rot_state = _rotate_blockstate(bstate, z_rot)

        if "mc_voxels_b64" in obj:
            coords = _unpack_voxels_b64(str(obj["mc_voxels_b64"]))
            steps = int(round((-z_rot) / (math.pi / 2.0))) % 4
            for x, y, z in coords:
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
    schem_path = f"{out_prefix}.schem"
    lite_path = f"{out_prefix}.litematic"
    os.makedirs(os.path.dirname(os.path.abspath(schem_path)), exist_ok=True)
    write_sponge_schem(voxels, schem_path, spawn_offset=(0, 0, 8))
    write_litematic(
        voxels,
        lite_path,
        name="SculkSkygenIsland",
        author="SculkSkygenIsland Builder",
        description="Sculk Ancient City Skygen Island",
        region_name="SculkSkygenIsland",
    )
    print("[EXPORT] .schem:", verify_schem(schem_path))
    print("[EXPORT] .litematic:", verify_litematic(lite_path))


def _main() -> None:
    out_prefix = os.path.join(
        _THIS_DIR or r"c:\Users\ajwer\Downloads\AntiGravity\workspace\BlenderAssets\structures\sculk_skygen_island",
        "output",
        "sculk_skygen_island",
    )
    if "--" in sys.argv:
        args = sys.argv[sys.argv.index("--") + 1:]
        if "--out" in args:
            out_prefix = args[args.index("--out") + 1]
    export_both(out_prefix)


if __name__ == "__main__":
    _main()
