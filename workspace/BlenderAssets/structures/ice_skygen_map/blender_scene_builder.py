"""Blender 5.3+ dual-mode scene builder for ice_skygen_map (lighting preset: daylight).

Auto-frames a 6-camera verification rig directly from the loaded voxel bounding box.
- Headless CLI: python3.15 instructions/scripts/ag.py tool run blender_local <this_file> --clear --save output/ice_skygen_map.blend --export output/ice_skygen_map.glb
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
DEFAULT_VOXEL_FILE = os.path.join(OUT_DIR, "ice_skygen_map_voxels.json.gz")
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
    elif shape == "door":
        facing, is_open, hinge = props.get("facing", "south"), props.get("open", "false") == "true", props.get("hinge", "left")
        side = _DIR_OPP[facing] if not is_open else (_DIR_RIGHT[facing] if hinge == "left" else _DIR_LEFT[facing])
        t = 0.1875
        boxes = {
            "north": (bx, by + 1 - t, bz, bx + 1, by + 1, bz + 1),
            "south": (bx, by, bz, bx + 1, by + t, bz + 1),
            "east": (bx + 1 - t, by, bz, bx + 1, by + 1, bz + 1),
            "west": (bx, by, bz, bx + t, by + 1, bz + 1),
        }
        _add_box(verts, faces, *boxes[side])
    elif shape == "bed":
        _add_box(verts, faces, bx, by, bz + 0.19, bx + 1, by + 1, bz + 0.56)
        for lx in (0.0, 0.81):
            for ly in (0.0, 0.81):
                _add_box(verts, faces, bx + lx, by + ly, bz, bx + lx + 0.19, by + ly + 0.19, bz + 0.19)
        if props.get("part") == "head":
            f = props.get("facing", "west")
            hb = {"west": (bx, by, bz + 0.56, bx + 0.25, by + 1, bz + 0.72),
                  "east": (bx + 0.75, by, bz + 0.56, bx + 1, by + 1, bz + 0.72),
                  "north": (bx, by + 0.75, bz + 0.56, bx + 1, by + 1, bz + 0.72),
                  "south": (bx, by, bz + 0.56, bx + 1, by + 0.25, bz + 0.72)}
            _add_box(verts, faces, *hb[f])
    elif shape == "potted":
        _add_box(verts, faces, bx + 0.31, by + 0.31, bz, bx + 0.69, by + 0.69, bz + 0.38)
        _add_box(verts, faces, bx + 0.36, by + 0.36, bz + 0.38, bx + 0.64, by + 0.64, bz + 0.72)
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
    elif shape == "pane":
        _add_box(verts, faces, bx + 0.4375, by + 0.4375, bz, bx + 0.5625, by + 0.5625, bz + 1.0)
        conn = False
        for dx, dz, dirn in _CARDINALS:
            if _should_connect(all_block_at.get((x + dx, y, z + dz)), "pane", meta_cache):
                conn = True
                if dirn == "east":
                    _add_box(verts, faces, bx + 0.5625, by + 0.4375, bz, bx + 1.0, by + 0.5625, bz + 1.0)
                elif dirn == "west":
                    _add_box(verts, faces, bx, by + 0.4375, bz, bx + 0.4375, by + 0.5625, bz + 1.0)
                elif dirn == "north":
                    _add_box(verts, faces, bx + 0.4375, by + 0.5625, bz, bx + 0.5625, by + 1.0, bz + 1.0)
                else:
                    _add_box(verts, faces, bx + 0.4375, by, bz, bx + 0.5625, by + 0.4375, bz + 1.0)
        if not conn:
            _add_box(verts, faces, bx + 0.4375, by, bz, bx + 0.5625, by + 1.0, bz + 1.0)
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
        _add_box(verts, faces, bx + 0.31, by + 0.31, bz + zo, bx + 0.69, by + 0.69, bz + zo + 0.52)
        if hanging:
            _add_box(verts, faces, bx + 0.46, by + 0.46, bz + zo + 0.52, bx + 0.54, by + 0.54, bz + 1.0)
    elif shape == "campfire":
        _add_box(verts, faces, bx + 0.05, by + 0.12, bz, bx + 0.95, by + 0.32, bz + 0.22)
        _add_box(verts, faces, bx + 0.05, by + 0.68, bz, bx + 0.95, by + 0.88, bz + 0.22)
        _add_box(verts, faces, bx + 0.15, by + 0.15, bz + 0.12, bx + 0.85, by + 0.85, bz + 0.35)
        _add_box(verts, faces, bx + 0.30, by + 0.30, bz + 0.35, bx + 0.70, by + 0.70, bz + 0.88)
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
    elif shape == "azalea":
        _add_box(verts, faces, bx + 0.36, by + 0.36, bz, bx + 0.64, by + 0.64, bz + 0.40)
        _add_box(verts, faces, bx + 0.04, by + 0.04, bz + 0.34, bx + 0.96, by + 0.96, bz + 0.98)
        _add_box(verts, faces, bx + 0.14, by + 0.14, bz + 0.94, bx + 0.86, by + 0.86, bz + 1.02)
    elif shape == "berry_bush":
        age = int(props.get("age", "3"))
        pad = 0.22 if age <= 1 else (0.12 if age == 2 else 0.08)
        top = 0.56 if age <= 1 else (0.78 if age == 2 else 0.88)
        _add_box(verts, faces, bx + pad, by + pad, bz + 0.02, bx + 1.0 - pad, by + 1.0 - pad, bz + top)
        _add_box(verts, faces, bx + pad + 0.10, by + pad + 0.10, bz + top - 0.06, bx + 1.0 - pad - 0.10, by + 1.0 - pad - 0.10, bz + top + 0.08)
    elif shape == "fern":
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
        _add_box(verts, faces, bx + 0.42, by + 0.42, bz, bx + 0.58, by + 0.58, bz + 0.26)
        _add_box(verts, faces, bx + 0.24, by + 0.24, bz + 0.24, bx + 0.76, by + 0.76, bz + 0.44)
        _add_box(verts, faces, bx + 0.32, by + 0.32, bz + 0.44, bx + 0.68, by + 0.68, bz + 0.52)
    elif shape == "flower":
        _add_box(verts, faces, bx + 0.44, by + 0.44, bz, bx + 0.56, by + 0.56, bz + 0.38)
        _add_box(verts, faces, bx + 0.30, by + 0.30, bz + 0.36, bx + 0.70, by + 0.70, bz + 0.58)
    elif shape == "tall_flower":
        half = props.get("half", "lower")
        if half == "lower":
            _add_box(verts, faces, bx + 0.16, by + 0.16, bz, bx + 0.84, by + 0.84, bz + 0.92)
        else:
            _add_box(verts, faces, bx + 0.22, by + 0.22, bz, bx + 0.78, by + 0.78, bz + 0.62)
    elif shape == "pink_petals":
        amt = max(1, min(4, int(props.get("flower_amount", "3"))))
        for px, py, pw in ((0.14, 0.16, 0.28), (0.56, 0.20, 0.26), (0.22, 0.58, 0.26), (0.58, 0.56, 0.28))[:amt]:
            _add_box(verts, faces, bx + px, by + py, bz, bx + px + pw, by + py + pw, bz + 0.06)
    elif shape == "spore_blossom":
        _add_box(verts, faces, bx + 0.16, by + 0.16, bz + 0.74, bx + 0.84, by + 0.84, bz + 1.0)
        _add_box(verts, faces, bx + 0.30, by + 0.30, bz + 0.54, bx + 0.70, by + 0.70, bz + 0.76)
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
    elif shape == "sensor":
        _add_box(verts, faces, bx, by, bz, bx + 1.0, by + 1.0, bz + 0.50)
        for tx, ty in ((0.12, 0.12), (0.72, 0.12), (0.12, 0.72), (0.72, 0.72)):
            _add_box(verts, faces, bx + tx, by + ty, bz + 0.50, bx + tx + 0.16, by + ty + 0.16, bz + 0.90)
    elif shape == "shrieker":
        _add_box(verts, faces, bx, by, bz, bx + 1.0, by + 1.0, bz + 0.50)
        _add_box(verts, faces, bx + 0.22, by + 0.22, bz + 0.50, bx + 0.78, by + 0.78, bz + 0.66)
        for tx, ty in ((0.06, 0.06), (0.78, 0.06), (0.06, 0.78), (0.78, 0.78)):
            _add_box(verts, faces, bx + tx, by + ty, bz + 0.50, bx + tx + 0.16, by + ty + 0.16, bz + 0.96)
    elif shape == "candle":
        count = max(1, min(4, int(props.get("candles", "3"))))
        for cx, cy, ch in ((0.28, 0.34, 0.42), (0.56, 0.28, 0.54), (0.46, 0.58, 0.36), (0.24, 0.62, 0.48))[:count]:
            _add_box(verts, faces, bx + cx, by + cy, bz, bx + cx + 0.16, by + cy + 0.16, bz + ch)
            _add_box(verts, faces, bx + cx + 0.05, by + cy + 0.05, bz + ch, bx + cx + 0.11, by + cy + 0.11, bz + ch + 0.12)
    elif shape == "beacon":
        _add_box(verts, faces, bx + 0.06, by + 0.06, bz, bx + 0.94, by + 0.94, bz + 0.18)
        _add_box(verts, faces, bx + 0.18, by + 0.18, bz + 0.18, bx + 0.82, by + 0.82, bz + 0.84)
        _add_box(verts, faces, bx + 0.02, by + 0.02, bz + 0.02, bx + 0.98, by + 0.98, bz + 0.98)
    elif shape == "grate":
        t = 0.14
        for ax, ay in ((0.0, 0.0), (1.0 - t, 0.0), (0.0, 1.0 - t), (1.0 - t, 1.0 - t)):
            _add_box(verts, faces, bx + ax, by + ay, bz, bx + ax + t, by + ay + t, bz + 1.0)
        for cz0 in (0.0, 0.44, 1.0 - t):
            _add_box(verts, faces, bx, by, bz + cz0, bx + 1.0, by + t, bz + cz0 + t)
            _add_box(verts, faces, bx, by + 1.0 - t, bz + cz0, bx + 1.0, by + 1.0, bz + cz0 + t)
            _add_box(verts, faces, bx, by, bz + cz0, bx + t, by + 1.0, bz + cz0 + t)
            _add_box(verts, faces, bx + 1.0 - t, by, bz + cz0, bx + 1.0, by + 1.0, bz + cz0 + t)
    elif shape == "end_rod":
        _add_box(verts, faces, bx + 0.34, by + 0.34, bz, bx + 0.66, by + 0.66, bz + 0.14)
        _add_box(verts, faces, bx + 0.42, by + 0.42, bz + 0.14, bx + 0.58, by + 0.58, bz + 1.0)
    elif shape == "coral":
        _add_box(verts, faces, bx + 0.16, by + 0.44, bz, bx + 0.84, by + 0.56, bz + 0.64)
        _add_box(verts, faces, bx + 0.44, by + 0.16, bz, bx + 0.56, by + 0.84, bz + 0.64)
        _add_box(verts, faces, bx + 0.24, by + 0.24, bz + 0.44, bx + 0.76, by + 0.76, bz + 0.82)
    elif shape == "coral_fan":
        _add_box(verts, faces, bx + 0.12, by + 0.12, bz, bx + 0.88, by + 0.88, bz + 0.16)
        _add_box(verts, faces, bx + 0.28, by + 0.28, bz + 0.16, bx + 0.72, by + 0.72, bz + 0.28)
    elif shape == "coral_wall_fan":
        f = props.get("facing", "north")
        wb = {
            "north": (bx + 0.14, by + 0.36, bz + 0.36, bx + 0.86, by + 1.0, bz + 0.54),
            "south": (bx + 0.14, by, bz + 0.36, bx + 0.86, by + 0.64, bz + 0.54),
            "east": (bx + 0.36, by + 0.14, bz + 0.36, bx + 1.0, by + 0.86, bz + 0.54),
            "west": (bx, by + 0.14, bz + 0.36, bx + 0.64, by + 0.86, bz + 0.54),
        }
        _add_box(verts, faces, *wb.get(f, wb["north"]))
    elif shape == "sea_pickle":
        count = max(1, min(4, int(props.get("pickles", "2"))))
        for px, py, ph in ((0.26, 0.30, 0.40), (0.56, 0.24, 0.48), (0.44, 0.58, 0.34), (0.24, 0.60, 0.42))[:count]:
            _add_box(verts, faces, bx + px, by + py, bz, bx + px + 0.18, by + py + 0.18, bz + ph)
    elif shape == "void":
        _add_box(verts, faces, bx + 0.03, by + 0.03, bz + 0.02, bx + 0.97, by + 0.97, bz + 0.88)
    elif shape == "snow_layer":
        layers = max(1, min(8, int(props.get("layers", "1"))))
        _add_box(verts, faces, bx, by, bz, bx + 1.0, by + 1.0, bz + (layers / 8.0))
    elif shape == "amethyst_cluster":
        _add_box(verts, faces, bx + 0.34, by + 0.34, bz, bx + 0.66, by + 0.66, bz + 0.72)
        _add_box(verts, faces, bx + 0.16, by + 0.38, bz, bx + 0.42, by + 0.62, bz + 0.48)
        _add_box(verts, faces, bx + 0.56, by + 0.20, bz, bx + 0.82, by + 0.46, bz + 0.52)
    else:
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 1)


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
    special = meta.get("special")

    if special == "sculk":
        vor = nt.nodes.new("ShaderNodeTexVoronoi")
        vor.inputs["Scale"].default_value = 4.6
        nt.links.new(tex_coord.outputs["Object"], vor.inputs["Vector"])
        ramp_e = nt.nodes.new("ShaderNodeValToRGB")
        ramp_e.color_ramp.elements[0].position, ramp_e.color_ramp.elements[0].color = 0.0, (0.14, 0.88, 0.96, 1.0)
        ramp_e.color_ramp.elements[1].position, ramp_e.color_ramp.elements[1].color = 0.30, (0.0, 0.0, 0.0, 1.0)
        nt.links.new(vor.outputs["Distance"], ramp_e.inputs["Fac"])
        noise = nt.nodes.new("ShaderNodeTexNoise")
        noise.inputs["Scale"].default_value = 2.8
        nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])
        mix_c = nt.nodes.new("ShaderNodeMix")
        mix_c.data_type = "RGBA"
        mix_c.inputs["A"].default_value = (0.012, 0.055, 0.075, 1.0)
        mix_c.inputs["B"].default_value = (0.032, 0.14, 0.19, 1.0)
        nt.links.new(noise.outputs["Fac"], mix_c.inputs["Factor"])
        nt.links.new(mix_c.outputs["Result"], bsdf.inputs["Base Color"])
        nt.links.new(ramp_e.outputs["Color"], bsdf.inputs["Emission Color"])
        bsdf.inputs["Emission Strength"].default_value = 2.6
    elif special == "sculk_vein":
        vor = nt.nodes.new("ShaderNodeTexVoronoi")
        vor.inputs["Scale"].default_value = 5.4
        nt.links.new(tex_coord.outputs["Object"], vor.inputs["Vector"])
        ramp_v = nt.nodes.new("ShaderNodeValToRGB")
        ramp_v.color_ramp.elements[0].position, ramp_v.color_ramp.elements[0].color = 0.0, (0.14, 0.86, 0.96, 1.0)
        ramp_v.color_ramp.elements[1].position, ramp_v.color_ramp.elements[1].color = 0.36, (0.015, 0.08, 0.11, 1.0)
        nt.links.new(vor.outputs["Distance"], ramp_v.inputs["Fac"])
        nt.links.new(ramp_v.outputs["Color"], bsdf.inputs["Base Color"])
        nt.links.new(ramp_v.outputs["Color"], bsdf.inputs["Emission Color"])
        bsdf.inputs["Emission Strength"].default_value = 1.65
    elif special == "diamond_ore":
        vor = nt.nodes.new("ShaderNodeTexVoronoi")
        vor.inputs["Scale"].default_value = 5.2
        nt.links.new(tex_coord.outputs["Object"], vor.inputs["Vector"])
        ramp_d = nt.nodes.new("ShaderNodeValToRGB")
        ramp_d.color_ramp.elements[0].position, ramp_d.color_ramp.elements[0].color = 0.0, (0.28, 0.96, 1.0, 1.0)
        ramp_d.color_ramp.elements[1].position, ramp_d.color_ramp.elements[1].color = 0.36, (0.0, 0.0, 0.0, 1.0)
        nt.links.new(vor.outputs["Distance"], ramp_d.inputs["Fac"])
        mix_c = nt.nodes.new("ShaderNodeMix")
        mix_c.data_type = "RGBA"
        mix_c.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
        mix_c.inputs["B"].default_value = (0.18, 0.94, 1.0, 1.0)
        nt.links.new(ramp_d.outputs["Color"], mix_c.inputs["Factor"])
        nt.links.new(mix_c.outputs["Result"], bsdf.inputs["Base Color"])
        nt.links.new(ramp_d.outputs["Color"], bsdf.inputs["Emission Color"])
        bsdf.inputs["Emission Strength"].default_value = 4.2
    elif special in ("prismarine", "oxidized_copper"):
        noise = nt.nodes.new("ShaderNodeTexNoise")
        noise.inputs["Scale"].default_value = 3.4 if special == "prismarine" else 4.8
        noise.inputs["Detail"].default_value = 5.0
        noise.inputs["Roughness"].default_value = 0.60
        nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])
        mix_c = nt.nodes.new("ShaderNodeMix")
        mix_c.data_type = "RGBA"
        if special == "prismarine":
            mix_c.inputs["A"].default_value = (lin_r * 1.10, lin_g * 1.12, lin_b * 1.10, 1.0)
            mix_c.inputs["B"].default_value = (lin_r * 0.66, lin_g * 0.78, lin_b * 0.84, 1.0)
        else:
            mix_c.inputs["A"].default_value = (lin_r * 1.08, lin_g * 1.08, lin_b * 1.06, 1.0)
            mix_c.inputs["B"].default_value = (lin_r * 0.72, lin_g * 0.80, lin_b * 0.74, 1.0)
        nt.links.new(noise.outputs["Fac"], mix_c.inputs["Factor"])
        ao = nt.nodes.new("ShaderNodeAmbientOcclusion")
        ao.samples = 8
        ao.inputs["Distance"].default_value = 1.6
        nt.links.new(mix_c.outputs["Result"], ao.inputs["Color"])
        mix_ao = nt.nodes.new("ShaderNodeMix")
        mix_ao.data_type = "RGBA"
        mix_ao.blend_type = "MULTIPLY"
        mix_ao.inputs["Factor"].default_value = 0.42
        nt.links.new(mix_c.outputs["Result"], mix_ao.inputs["A"])
        nt.links.new(ao.outputs["AO"], mix_ao.inputs["B"])
        nt.links.new(mix_ao.outputs["Result"], bsdf.inputs["Base Color"])
        bump = nt.nodes.new("ShaderNodeBump")
        bump.inputs["Strength"].default_value = 0.09
        bump.inputs["Distance"].default_value = 0.05
        nt.links.new(noise.outputs["Fac"], bump.inputs["Height"])
        nt.links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])
    elif special == "structure_void":
        bsdf.inputs["Base Color"].default_value = (lin_r, lin_g, lin_b, 1.0)
        bsdf.inputs["Emission Color"].default_value = (0.14, 0.78, 0.94, 1.0)
        bsdf.inputs["Emission Strength"].default_value = 0.25
        bsdf.inputs["Alpha"].default_value = 0.34
    elif special == "ice_crystal":
        vor = nt.nodes.new("ShaderNodeTexVoronoi")
        vor.inputs["Scale"].default_value = 3.8
        nt.links.new(tex_coord.outputs["Object"], vor.inputs["Vector"])
        mix_c = nt.nodes.new("ShaderNodeMix")
        mix_c.data_type = "RGBA"
        mix_c.inputs["A"].default_value = (min(1.0, lin_r * 1.18), min(1.0, lin_g * 1.14), min(1.0, lin_b * 1.08), 1.0)
        mix_c.inputs["B"].default_value = (lin_r * 0.72, lin_g * 0.78, lin_b * 0.90, 1.0)
        nt.links.new(vor.outputs["Distance"], mix_c.inputs["Factor"])
        nt.links.new(mix_c.outputs["Result"], bsdf.inputs["Base Color"])
        bump = nt.nodes.new("ShaderNodeBump")
        bump.inputs["Strength"].default_value = 0.08
        bump.inputs["Distance"].default_value = 0.04
        nt.links.new(vor.outputs["Distance"], bump.inputs["Height"])
        nt.links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])
        if meta["emission"] > 0.0:
            bsdf.inputs["Emission Color"].default_value = (lin_r, lin_g, lin_b, 1.0)
            bsdf.inputs["Emission Strength"].default_value = meta["emission"]
    elif special == "aurora_glass":
        bsdf.inputs["Base Color"].default_value = (lin_r, lin_g, lin_b, 1.0)
        bsdf.inputs["Emission Color"].default_value = (lin_r, lin_g, lin_b, 1.0)
        bsdf.inputs["Emission Strength"].default_value = max(0.35, meta["emission"] * 1.15)
        bsdf.inputs["Alpha"].default_value = meta["alpha"]
    elif special == "snow_surface":
        noise = nt.nodes.new("ShaderNodeTexNoise")
        noise.inputs["Scale"].default_value = 5.5
        nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])
        mix_c = nt.nodes.new("ShaderNodeMix")
        mix_c.data_type = "RGBA"
        mix_c.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
        mix_c.inputs["B"].default_value = (lin_r * 0.86, lin_g * 0.90, lin_b * 0.98, 1.0)
        nt.links.new(noise.outputs["Fac"], mix_c.inputs["Factor"])
        ao = nt.nodes.new("ShaderNodeAmbientOcclusion")
        ao.samples = 8
        ao.inputs["Distance"].default_value = 1.6
        nt.links.new(mix_c.outputs["Result"], ao.inputs["Color"])
        mix_ao = nt.nodes.new("ShaderNodeMix")
        mix_ao.data_type = "RGBA"
        mix_ao.blend_type = "MULTIPLY"
        mix_ao.inputs["Factor"].default_value = 0.34
        nt.links.new(mix_c.outputs["Result"], mix_ao.inputs["A"])
        nt.links.new(ao.outputs["AO"], mix_ao.inputs["B"])
        nt.links.new(mix_ao.outputs["Result"], bsdf.inputs["Base Color"])
    elif special in ("amethyst_crystal", "crying_obsidian", "magma"):
        vor = nt.nodes.new("ShaderNodeTexVoronoi")
        vor.inputs["Scale"].default_value = 4.8
        nt.links.new(tex_coord.outputs["Object"], vor.inputs["Vector"])
        ramp_e = nt.nodes.new("ShaderNodeValToRGB")
        ec = (1.0, 0.34, 0.04, 1.0) if special == "magma" else ((0.56, 0.14, 0.96, 1.0) if special == "crying_obsidian" else (0.76, 0.42, 0.98, 1.0))
        ramp_e.color_ramp.elements[0].position, ramp_e.color_ramp.elements[0].color = 0.0, ec
        ramp_e.color_ramp.elements[1].position, ramp_e.color_ramp.elements[1].color = 0.42, (0.0, 0.0, 0.0, 1.0)
        nt.links.new(vor.outputs["Distance"], ramp_e.inputs["Fac"])
        bsdf.inputs["Base Color"].default_value = (lin_r, lin_g, lin_b, 1.0)
        nt.links.new(ramp_e.outputs["Color"], bsdf.inputs["Emission Color"])
        bsdf.inputs["Emission Strength"].default_value = max(0.8, meta["emission"] * 1.1)
    elif special == "catalyst":
        noise = nt.nodes.new("ShaderNodeTexNoise")
        noise.inputs["Scale"].default_value = 5.2
        nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])
        ramp = nt.nodes.new("ShaderNodeValToRGB")
        ramp.color_ramp.elements[0].position, ramp.color_ramp.elements[0].color = 0.32, (0.04, 0.22, 0.26, 1.0)
        ramp.color_ramp.elements[1].position, ramp.color_ramp.elements[1].color = 0.64, (0.48, 0.50, 0.42, 1.0)
        nt.links.new(noise.outputs["Fac"], ramp.inputs["Fac"])
        nt.links.new(ramp.outputs["Color"], bsdf.inputs["Base Color"])
        bsdf.inputs["Emission Color"].default_value = (0.09, 0.58, 0.66, 1.0)
        bsdf.inputs["Emission Strength"].default_value = 0.55
    elif special in ("grass_block", "podzol", "dirt_path", "dark_oak_log", "cherry_log", "cherry_leaves", "flowering_azalea", "berry_bush", "emerald_ore", "mossy_stone", "leaves"):
        noise = nt.nodes.new("ShaderNodeTexNoise")
        noise.inputs["Scale"].default_value = 4.2
        noise.inputs["Detail"].default_value = 5.0
        noise.inputs["Roughness"].default_value = 0.62
        nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])
        if special in ("grass_block", "podzol", "dirt_path", "dark_oak_log", "cherry_log"):
            geom = nt.nodes.new("ShaderNodeNewGeometry")
            sep = nt.nodes.new("ShaderNodeSeparateXYZ")
            nt.links.new(geom.outputs["Normal"], sep.inputs["Vector"])
            ramp_top = nt.nodes.new("ShaderNodeValToRGB")
            lo_p, hi_p = (0.55, 0.65) if special in ("dark_oak_log", "cherry_log") else (0.45, 0.55)
            ramp_top.color_ramp.elements[0].position, ramp_top.color_ramp.elements[0].color = lo_p, (0.0, 0.0, 0.0, 1.0)
            ramp_top.color_ramp.elements[1].position, ramp_top.color_ramp.elements[1].color = hi_p, (1.0, 1.0, 1.0, 1.0)
            nt.links.new(sep.outputs["Z"], ramp_top.inputs["Fac"])
            a_mix = nt.nodes.new("ShaderNodeMix")
            a_mix.data_type = "RGBA"
            if special in ("dark_oak_log", "cherry_log"):
                a_mix.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
                a_mix.inputs["B"].default_value = (lin_r * 0.65, lin_g * 0.65, lin_b * 0.65, 1.0)
                nt.links.new(noise.outputs["Fac"], a_mix.inputs["Factor"])
                split = nt.nodes.new("ShaderNodeMix")
                split.data_type = "RGBA"
                nt.links.new(ramp_top.outputs["Color"], split.inputs["Factor"])
                nt.links.new(a_mix.outputs["Result"], split.inputs["A"])
                split.inputs["B"].default_value = (0.84 ** 2.2, 0.58 ** 2.2, 0.55 ** 2.2, 1.0) if special == "cherry_log" else (0.48 ** 2.2, 0.35 ** 2.2, 0.22 ** 2.2, 1.0)
            else:
                dirt_col = (0.45 ** 2.2, 0.31 ** 2.2, 0.20 ** 2.2, 1.0)
                a_mix.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
                a_mix.inputs["B"].default_value = (lin_r * 0.74, lin_g * 0.74, lin_b * 0.74, 1.0)
                nt.links.new(noise.outputs["Fac"], a_mix.inputs["Factor"])
                s_mix = nt.nodes.new("ShaderNodeMix")
                s_mix.data_type = "RGBA"
                s_mix.inputs["A"].default_value = dirt_col
                s_mix.inputs["B"].default_value = (dirt_col[0] * 0.75, dirt_col[1] * 0.75, dirt_col[2] * 0.75, 1.0)
                nt.links.new(noise.outputs["Fac"], s_mix.inputs["Factor"])
                split = nt.nodes.new("ShaderNodeMix")
                split.data_type = "RGBA"
                nt.links.new(ramp_top.outputs["Color"], split.inputs["Factor"])
                nt.links.new(s_mix.outputs["Result"], split.inputs["A"])
                nt.links.new(a_mix.outputs["Result"], split.inputs["B"])
            col_out = split.outputs["Result"]
        elif special in ("flowering_azalea", "berry_bush", "emerald_ore"):
            vor = nt.nodes.new("ShaderNodeTexVoronoi")
            vor.inputs["Scale"].default_value = 6.2 if special == "berry_bush" else 5.2
            nt.links.new(tex_coord.outputs["Object"], vor.inputs["Vector"])
            ramp_v = nt.nodes.new("ShaderNodeValToRGB")
            cut = 0.28 if special == "berry_bush" else (0.36 if special == "emerald_ore" else 0.34)
            col_hi = (0.12, 0.94, 0.42, 1.0) if special == "emerald_ore" else (1.0, 1.0, 1.0, 1.0)
            ramp_v.color_ramp.elements[0].position, ramp_v.color_ramp.elements[0].color = 0.0, col_hi
            ramp_v.color_ramp.elements[1].position, ramp_v.color_ramp.elements[1].color = cut, (0.0, 0.0, 0.0, 1.0)
            nt.links.new(vor.outputs["Distance"], ramp_v.inputs["Fac"])
            mix_c = nt.nodes.new("ShaderNodeMix")
            mix_c.data_type = "RGBA"
            mix_c.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
            mix_c.inputs["B"].default_value = (
                (0.10, 0.88, 0.38, 1.0) if special == "emerald_ore"
                else ((0.86 ** 2.2, 0.14 ** 2.2, 0.16 ** 2.2, 1.0) if special == "berry_bush" else (0.88 ** 2.2, 0.36 ** 2.2, 0.68 ** 2.2, 1.0))
            )
            nt.links.new(ramp_v.outputs["Color"], mix_c.inputs["Factor"])
            col_out = mix_c.outputs["Result"]
            if special == "emerald_ore":
                nt.links.new(col_out, bsdf.inputs["Base Color"])
                nt.links.new(ramp_v.outputs["Color"], bsdf.inputs["Emission Color"])
                bsdf.inputs["Emission Strength"].default_value = 3.2
                col_out = None
        else:
            mix_c = nt.nodes.new("ShaderNodeMix")
            mix_c.data_type = "RGBA"
            if special == "mossy_stone":
                mix_c.inputs["A"].default_value = (0.48 ** 2.2, 0.48 ** 2.2, 0.48 ** 2.2, 1.0)
                mix_c.inputs["B"].default_value = (0.28 ** 2.2, 0.46 ** 2.2, 0.20 ** 2.2, 1.0)
            elif special == "cherry_leaves":
                mix_c.inputs["A"].default_value = (0.98 ** 2.2, 0.72 ** 2.2, 0.85 ** 2.2, 1.0)
                mix_c.inputs["B"].default_value = (0.86 ** 2.2, 0.45 ** 2.2, 0.67 ** 2.2, 1.0)
            else:
                mix_c.inputs["A"].default_value = (lin_r * 1.12, lin_g * 1.12, lin_b * 1.08, 1.0)
                mix_c.inputs["B"].default_value = (lin_r * 0.62, lin_g * 0.65, lin_b * 0.62, 1.0)
            nt.links.new(noise.outputs["Fac"], mix_c.inputs["Factor"])
            col_out = mix_c.outputs["Result"]
        if col_out is not None:
            ao = nt.nodes.new("ShaderNodeAmbientOcclusion")
            ao.samples = 8
            ao.inputs["Distance"].default_value = 1.8
            nt.links.new(col_out, ao.inputs["Color"])
            mix_ao = nt.nodes.new("ShaderNodeMix")
            mix_ao.data_type = "RGBA"
            mix_ao.blend_type = "MULTIPLY"
            mix_ao.inputs["Factor"].default_value = 0.42
            nt.links.new(col_out, mix_ao.inputs["A"])
            nt.links.new(ao.outputs["AO"], mix_ao.inputs["B"])
            nt.links.new(mix_ao.outputs["Result"], bsdf.inputs["Base Color"])
            bump = nt.nodes.new("ShaderNodeBump")
            bump.inputs["Strength"].default_value = 0.10
            bump.inputs["Distance"].default_value = 0.05
            nt.links.new(noise.outputs["Fac"], bump.inputs["Height"])
            nt.links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])
    else:
        noise = nt.nodes.new("ShaderNodeTexNoise")
        noise.inputs["Scale"].default_value = 3.8
        noise.inputs["Detail"].default_value = 5.0
        noise.inputs["Roughness"].default_value = 0.62
        nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])
        mul = nt.nodes.new("ShaderNodeMath")
        mul.operation = "MULTIPLY"
        mul.inputs[1].default_value = 0.28 if meta["alpha"] >= 0.99 else 0.08
        nt.links.new(noise.outputs["Fac"], mul.inputs[0])
        mix_c = nt.nodes.new("ShaderNodeMix")
        mix_c.data_type = "RGBA"
        mix_c.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
        mix_c.inputs["B"].default_value = (lin_r * 0.68, lin_g * 0.68, lin_b * 0.68, 1.0)
        nt.links.new(mul.outputs["Value"], mix_c.inputs["Factor"])
        if meta["alpha"] >= 0.99 and meta["emission"] <= 0.5:
            ao = nt.nodes.new("ShaderNodeAmbientOcclusion")
            ao.samples = 8
            ao.inputs["Distance"].default_value = 1.6
            nt.links.new(mix_c.outputs["Result"], ao.inputs["Color"])
            mix_ao = nt.nodes.new("ShaderNodeMix")
            mix_ao.data_type = "RGBA"
            mix_ao.blend_type = "MULTIPLY"
            mix_ao.inputs["Factor"].default_value = 0.45
            nt.links.new(mix_c.outputs["Result"], mix_ao.inputs["A"])
            nt.links.new(ao.outputs["AO"], mix_ao.inputs["B"])
            nt.links.new(mix_ao.outputs["Result"], bsdf.inputs["Base Color"])
            bump = nt.nodes.new("ShaderNodeBump")
            bump.inputs["Strength"].default_value = 0.08
            bump.inputs["Distance"].default_value = 0.05
            nt.links.new(noise.outputs["Fac"], bump.inputs["Height"])
            nt.links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])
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
    cd.lens, cd.clip_end = lens, 1500.0
    co = bpy.data.objects.new(name, cd)
    co.location = mc_to_blender(*loc_mc)
    _aim_camera(co, mc_to_blender(*target_mc))
    col.objects.link(co)
    return co


def setup_world_and_lighting(cam_col: bpy.types.Collection, center_mc: Tuple[float, float, float], span: float) -> None:
    scene = bpy.context.scene
    world = scene.world or bpy.data.worlds.new(f"{LIGHTING_PRESET}_Sky")
    scene.world = world
    nt = world.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputWorld")
    bg = nt.nodes.new("ShaderNodeBackground")
    tc = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    if LIGHTING_PRESET == "deep_dark":
        ramp.color_ramp.elements[0].position, ramp.color_ramp.elements[0].color = 0.0, (0.04, 0.12, 0.18, 1.0)
        ramp.color_ramp.elements[1].position, ramp.color_ramp.elements[1].color = 0.55, (0.08, 0.14, 0.28, 1.0)
        bg.inputs["Strength"].default_value = 0.88
        key_col, key_e, fill_col, fill_e, exp = (0.76, 0.88, 1.0), 3.0, (0.48, 0.82, 0.88), 1.5, 0.20
    else:
        ramp.color_ramp.elements[0].position, ramp.color_ramp.elements[0].color = 0.0, (0.64, 0.76, 0.90, 1.0)
        ramp.color_ramp.elements[1].position, ramp.color_ramp.elements[1].color = 0.48, (0.16, 0.36, 0.74, 1.0)
        bg.inputs["Strength"].default_value = 0.95
        key_col, key_e, fill_col, fill_e, exp = (1.0, 0.91, 0.76), 3.6, (0.72, 0.85, 1.0), 1.15, 0.05
    nt.links.new(tc.outputs["Generated"], sep.inputs["Vector"])
    nt.links.new(sep.outputs["Z"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], bg.inputs["Color"])
    nt.links.new(bg.outputs["Background"], out.inputs["Surface"])

    try:
        scene.view_settings.view_transform = "AgX"
        scene.view_settings.look = "AgX - Medium High Contrast"
    except Exception:
        scene.view_settings.view_transform = "Standard"
    scene.view_settings.exposure = exp

    cx, cy, cz = center_mc
    d = max(20.0, span * 1.4)
    for lname, loc, col, energy, ang in (
        ("Sun_Key", (cx - d, cy + d, cz + d), key_col, key_e, 1.8),
        ("Sun_Fill", (cx + d, cy + d * 0.75, cz - d * 0.9), fill_col, fill_e, 20.0),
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
                    space.clip_end = 1500.0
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
        prefixes = ("01_", "02_", "03_", "04_", "05_", "06_", "07_", "08_", "09_", "10_")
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
            elif shape == "full" and not meta["opaque"]:
                same_set = set(coords)
                for x, y, z in coords:
                    bx, by, bz = x - 0.5, -z - 0.5, y - 0.5
                    for dx, dy, dz, quad in _DIRS:
                        np = (x + dx, y + dy, z + dz)
                        if np not in opaque_set and np not in same_set:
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

    cam_col = bpy.data.collections.new("10_Cameras_And_Lighting")
    root_col.children.link(cam_col)
    setup_world_and_lighting(cam_col, (cx, cy, cz), span)
    d = span * 0.92
    cameras = {
        "Cam_Hero_Front_34": _create_camera("Cam_Hero_Front_34", (cx - d * 0.42, cy + d * 0.56, cz + d * 0.96), (cx, cy * 0.35, cz), 30.0, cam_col),
        "Cam_Front_East_34": _create_camera("Cam_Front_East_34", (cx + d * 0.62, cy + d * 0.54, cz + d * 0.84), (cx, cy * 0.35, cz), 30.0, cam_col),
        "Cam_Top_Plan": _create_camera("Cam_Top_Plan", (cx, cy + d * 1.48, cz + 0.5), (cx, cy * 0.25, cz), 35.0, cam_col),
        "Cam_Side_Profile": _create_camera("Cam_Side_Profile", (cx + d * 1.12, cy + d * 0.28, cz + d * 0.12), (cx, cy * 0.35, cz), 32.0, cam_col),
        "Cam_Rear_North_34": _create_camera("Cam_Rear_North_34", (cx + d * 0.36, cy + d * 0.56, cz - d * 0.96), (cx, cy * 0.35, cz), 30.0, cam_col),
        "Cam_Close_Focus": _create_camera("Cam_Close_Focus", (cx - 46, cy + 52, cz + 78), (cx - 10, 4.0, cz + 4), 28.0, cam_col),
    }
    try:
        import map_layout
        island_cams = {}
        for isl in map_layout.ISLANDS:
            icx, icz = isl.cx, isl.cz
            cname = f"Cam_I{isl.idx}_{isl.slug}"
            if isl.idx == 7:
                island_cams[cname] = _create_camera(cname, (icx - 38.0, 34.0, icz + 44.0), (icx, 11.0, icz), 26.0, cam_col)
            else:
                island_cams[cname] = _create_camera(cname, (icx - 30.0, 29.0, icz + 34.0), (icx, 5.5, icz), 28.0, cam_col)
    except Exception:
        island_cams = {}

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
        if island_cams:
            scene.render.resolution_x, scene.render.resolution_y = 960, 540
            for cname, cam_obj in island_cams.items():
                scene.camera = cam_obj
                out_png = os.path.join(render_dir, f"{cname}.png")
                scene.render.filepath = out_png
                bpy.ops.render.render(write_still=True)
                rendered.append(out_png)
            scene.render.resolution_x, scene.render.resolution_y = 1280, 720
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
    build_into_current_scene(
        voxel_json_path=DEFAULT_VOXEL_FILE,
        clear_default_only=True,
        render_dir=DEFAULT_RENDERS_DIR,
        configure_viewport=True,
    )
    return 0


if __name__ == "__main__":
    main()
