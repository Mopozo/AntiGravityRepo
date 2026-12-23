"""Live Blender-to-Minecraft Schematic Re-Exporter (.schem + .litematic).

Works both:
  1) CLI via blender_local:
     python3.15 instructions/scripts/ag.py tool run blender_local \
         workspace/FishingRngSpawn/blender_export_schematic.py \
         --blend workspace/FishingRngSpawn/output/fishing_rng_spawn.blend \
         --args --out workspace/FishingRngSpawn/output/reexported_spawn
  2) Inside Blender GUI (Text Editor -> Run Script on embedded `Export_MC_Schematic.py`).

Two-path lossless + arbitrary-mesh exporter:
- Path A (Unmodified voxel objects with `mc_voxels_b64` & matching vertex count):
  Unpacks exact (x,y,z) coords, applies `obj.matrix_world`, converts back to MC coords,
  and rotates `facing=` / `axis=` blockstate properties around Z if the object was rotated.
- Path B (Edited or brand-new custom Blender meshes):
  Voxelizes via BVHTree against the integer world grid and maps color to closest MC block.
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

# Resolve workspace directory when run from Text Editor OR CLI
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
    """Rotate MC `facing` / `axis` properties for multiples of 90 degrees around Blender Z (MC Y)."""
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
    if "mc_block" in obj and str(obj["mc_block"]).strip():
        return str(obj["mc_block"]).strip()
    if obj.data and hasattr(obj.data, "materials") and obj.data.materials:
        mat = obj.data.materials[0]
        if mat:
            if "mc_block" in mat and str(mat["mc_block"]).strip():
                return str(mat["mc_block"]).strip()
            nt = getattr(mat, "node_tree", None)
            if nt:
                bsdf = nt.nodes.get("Principled BSDF")
                if bsdf:
                    col = bsdf.inputs["Base Color"].default_value
                    alpha = bsdf.inputs["Alpha"].default_value if "Alpha" in bsdf.inputs else 1.0
                    return closest_mc_block((col[0], col[1], col[2]), alpha)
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
    mesh.transform(obj.matrix_world)
    verts = [v.co.copy() for v in mesh.vertices]
    polys = [list(p.vertices) for p in mesh.polygons]
    eval_obj.to_mesh_clear()

    bvh = BVHTree.FromPolygons(verts, polys)
    xs = [v.x for v in verts]
    ys = [v.y for v in verts]
    zs = [v.z for v in verts]
    x0, x1 = int(math.floor(min(xs))), int(math.ceil(max(xs)))
    y0, y1 = int(math.floor(min(ys))), int(math.ceil(max(ys)))
    z0, z1 = int(math.floor(min(zs))), int(math.ceil(max(zs)))

    placed = 0
    ray_dir = Vector((0.37, 0.59, 0.71)).normalized()
    for zb in range(z0, z1 + 1):
        for yb in range(y0, y1 + 1):
            for xb in range(x0, x1 + 1):
                p = Vector((xb, yb, zb))
                _, _, _, dist = bvh.find_nearest(p, 0.72)
                inside = False
                if dist is None:
                    # Odd-even raycast test for solid interior
                    hits = 0
                    cur = p.copy()
                    for _ in range(12):
                        loc, _, _, _ = bvh.ray_cast(cur, ray_dir)
                        if loc is None:
                            break
                        hits += 1
                        cur = loc + ray_dir * 0.002
                    inside = (hits % 2 == 1)
                if dist is not None or inside:
                    # Blender (x, y, z) -> MC (x, z, -y)
                    out_voxels[(xb, zb, -yb)] = blockstate
                    placed += 1
    return placed


def export_scene_to_schematics(
    out_prefix: str,
    export_schem: bool = True,
    export_litematic: bool = True,
    spawn_offset: Tuple[int, int, int] = (0, 16, 0),
    selected_only: bool = False,
) -> Dict:
    voxels: Dict[Tuple[int, int, int], str] = {}
    objs = bpy.context.selected_objects if selected_only else bpy.context.scene.objects
    path_a_objs = 0
    path_b_objs = 0

    for obj in objs:
        if obj.type != "MESH" or obj.hide_viewport or not obj.visible_get():
            continue
        bstate = _get_object_mc_block(obj)
        has_meta = (
            "mc_voxels_b64" in obj
            and "mc_orig_verts" in obj
            and obj.data is not None
            and len(obj.data.vertices) == int(obj["mc_orig_verts"])
        )
        if has_meta:
            z_rot = obj.matrix_world.to_euler().z
            rotated_b = _rotate_blockstate(bstate, z_rot)
            coords = _unpack_voxels_b64(str(obj["mc_voxels_b64"]))
            is_identity = (
                (obj.matrix_world.translation.length < 1e-5)
                and abs(z_rot) < 1e-5
                and (obj.scale - Vector((1.0, 1.0, 1.0))).length < 1e-5
            )
            if is_identity:
                for x, y, z in coords:
                    voxels[(x, y, z)] = rotated_b
            else:
                mw = obj.matrix_world
                for x, y, z in coords:
                    wp = mw @ Vector((float(x), float(-z), float(y)))
                    voxels[(int(round(wp.x)), int(round(wp.z)), int(round(-wp.y)))] = rotated_b
            path_a_objs += 1
        else:
            _voxelize_mesh_object(obj, bstate, voxels)
            path_b_objs += 1

    result = {
        "total_blocks": len(voxels),
        "lossless_objects": path_a_objs,
        "voxelized_objects": path_b_objs,
    }
    if export_schem:
        sp = out_prefix if out_prefix.endswith(".schem") else f"{out_prefix}.schem"
        result["schem"] = write_sponge_schem(voxels, sp, spawn_offset=spawn_offset, data_version=3955)
    if export_litematic:
        lp = out_prefix if out_prefix.endswith(".litematic") else f"{out_prefix}.litematic"
        result["litematic"] = write_litematic(voxels, lp, data_version=3955)
    return result


def _parse_cli_out_prefix() -> str:
    args = sys.argv[1:]
    if "--out" in args:
        idx = args.index("--out")
        if idx + 1 < len(args):
            return os.path.abspath(args[idx + 1])
    if bpy.data.filepath:
        return os.path.join(os.path.dirname(bpy.data.filepath), "fishing_rng_spawn_exported")
    return os.path.abspath("fishing_rng_spawn_exported")


if __name__ == "__main__":
    out_prefix = _parse_cli_out_prefix()
    res = export_scene_to_schematics(out_prefix=out_prefix, export_schem=True, export_litematic=True)
    print(
        f"[EXPORT] blocks={res['total_blocks']:,} | lossless={res['lossless_objects']} | voxelized={res['voxelized_objects']}"
    )
    if "schem" in res:
        s = res["schem"]
        print(f"[EXPORT .schem] {s['path']} | {s['width']}x{s['height']}x{s['length']} | palette={s['palette_size']} | {s['bytes']:,} B")
    if "litematic" in res:
        l = res["litematic"]
        print(f"[EXPORT .litematic] {l['path']} | {l['width']}x{l['height']}x{l['length']} | palette={l['palette_size']} | {l['bytes']:,} B")
