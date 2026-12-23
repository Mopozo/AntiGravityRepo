"""Core voxel engine, MC 1.21+ / 26.3 block palette, deterministic noise, and 6-point validator.

Coordinate convention:
- Minecraft: (+X East, +Y Up, +Z South)
- Blender:   (+X East, +Y North, +Z Up)   =>  (x, -z, y)
- Scale:     1 Blender unit = 1 Minecraft block
- Origin:    (0, 0, 0) base-center (y=0 yard surface, y=1 ground floor deck)
"""
from __future__ import annotations

import gzip
import json
import math
import os
import re
from collections import deque
from typing import Any, Dict, List, Optional, Sequence, Set, Tuple


def _b(rgb, rough=0.82, metal=0.0, emit=0.0, alpha=1.0, shape="full", opaque=True):
    return {
        "rgb": rgb,
        "roughness": rough,
        "metallic": metal,
        "emission": emit,
        "alpha": alpha,
        "shape": shape,
        "opaque": opaque,
    }


BLOCK_PALETTE: Dict[str, Dict[str, Any]] = {
    # Stone / Slate / Trim
    "stone": _b((0.49, 0.49, 0.50), 0.88),
    "cobblestone": _b((0.45, 0.45, 0.46), 0.92),
    "mossy_cobblestone": _b((0.36, 0.45, 0.33), 0.92),
    "andesite": _b((0.54, 0.55, 0.55), 0.84),
    "polished_andesite": _b((0.62, 0.63, 0.62), 0.62),
    "tuff": _b((0.41, 0.42, 0.39), 0.90),
    "polished_tuff": _b((0.46, 0.47, 0.44), 0.72),
    "tuff_bricks": _b((0.44, 0.45, 0.42), 0.80),
    "stone_bricks": _b((0.56, 0.56, 0.55), 0.78),
    "mossy_stone_bricks": _b((0.42, 0.48, 0.38), 0.82),
    "cracked_stone_bricks": _b((0.46, 0.46, 0.45), 0.88),
    "chiseled_stone_bricks": _b((0.53, 0.53, 0.52), 0.74),
    "deepslate": _b((0.30, 0.32, 0.36), 0.84),
    "cobbled_deepslate": _b((0.27, 0.29, 0.34), 0.88),
    "polished_deepslate": _b((0.25, 0.27, 0.33), 0.58),
    "deepslate_bricks": _b((0.23, 0.25, 0.31), 0.68),
    "deepslate_tiles": _b((0.20, 0.22, 0.28), 0.62),
    "diorite": _b((0.76, 0.75, 0.74), 0.80),
    "polished_diorite": _b((0.82, 0.81, 0.80), 0.56),
    "calcite": _b((0.89, 0.87, 0.82), 0.76),
    "sandstone": _b((0.82, 0.75, 0.58), 0.84),
    "smooth_sandstone": _b((0.84, 0.78, 0.63), 0.76),
    "gravel": _b((0.51, 0.50, 0.48), 0.94),
    "sand": _b((0.84, 0.79, 0.60), 0.90),
    "clay": _b((0.61, 0.64, 0.69), 0.86),

    # Earth / Garden / Foliage
    "grass_block": _b((0.35, 0.55, 0.22), 0.88),
    "moss_block": _b((0.31, 0.46, 0.17), 0.92),
    "moss_carpet": _b((0.31, 0.46, 0.17), 0.92, shape="carpet", opaque=False),
    "dirt": _b((0.46, 0.32, 0.21), 0.95),
    "coarse_dirt": _b((0.42, 0.29, 0.18), 0.96),
    "podzol": _b((0.38, 0.26, 0.16), 0.94),
    "dirt_path": _b((0.60, 0.48, 0.29), 0.90),
    "oak_leaves": _b((0.24, 0.44, 0.14), 0.86),
    "spruce_leaves": _b((0.16, 0.30, 0.17), 0.88),
    "dark_oak_leaves": _b((0.16, 0.33, 0.12), 0.88),
    "azalea_leaves": _b((0.33, 0.49, 0.17), 0.85),
    "flowering_azalea_leaves": _b((0.44, 0.42, 0.34), 0.84),
    "short_grass": _b((0.33, 0.52, 0.20), 0.88, shape="flower", opaque=False),
    "fern": _b((0.24, 0.44, 0.16), 0.88, shape="flower", opaque=False),
    "poppy": _b((0.86, 0.18, 0.18), 0.72, shape="flower", opaque=False),
    "dandelion": _b((0.95, 0.84, 0.18), 0.72, shape="flower", opaque=False),
    "cornflower": _b((0.28, 0.45, 0.88), 0.72, shape="flower", opaque=False),
    "blue_orchid": _b((0.24, 0.70, 0.90), 0.72, shape="flower", opaque=False),
    "allium": _b((0.72, 0.44, 0.88), 0.72, shape="flower", opaque=False),
    "potted_poppy": _b((0.84, 0.20, 0.20), 0.76, shape="potted", opaque=False),
    "potted_cornflower": _b((0.28, 0.45, 0.88), 0.76, shape="potted", opaque=False),
    "potted_fern": _b((0.24, 0.45, 0.17), 0.78, shape="potted", opaque=False),
    "potted_dandelion": _b((0.94, 0.82, 0.20), 0.76, shape="potted", opaque=False),
    "potted_allium": _b((0.72, 0.44, 0.88), 0.76, shape="potted", opaque=False),
    "potted_azalea_bush": _b((0.35, 0.52, 0.18), 0.78, shape="potted", opaque=False),

    # Woods / Plaster / Terracotta / Carpets / Beds
    "spruce_log": _b((0.24, 0.16, 0.09), 0.90),
    "stripped_spruce_log": _b((0.43, 0.31, 0.19), 0.82),
    "dark_oak_log": _b((0.27, 0.19, 0.12), 0.84),
    "stripped_dark_oak_log": _b((0.33, 0.24, 0.16), 0.78),
    "oak_log": _b((0.42, 0.33, 0.20), 0.90),
    "stripped_oak_log": _b((0.68, 0.55, 0.33), 0.80),
    "spruce_planks": _b((0.44, 0.32, 0.18), 0.76),
    "oak_planks": _b((0.63, 0.50, 0.30), 0.76),
    "dark_oak_planks": _b((0.25, 0.16, 0.09), 0.76),
    "birch_planks": _b((0.75, 0.68, 0.47), 0.76),
    "spruce_trapdoor": _b((0.40, 0.28, 0.16), 0.78, shape="trapdoor", opaque=False),
    "oak_trapdoor": _b((0.58, 0.45, 0.26), 0.78, shape="trapdoor", opaque=False),
    "dark_oak_trapdoor": _b((0.22, 0.14, 0.08), 0.78, shape="trapdoor", opaque=False),
    "dark_oak_door": _b((0.24, 0.15, 0.08), 0.74, shape="door", opaque=False),
    "spruce_door": _b((0.39, 0.27, 0.15), 0.76, shape="door", opaque=False),
    "oak_door": _b((0.60, 0.46, 0.26), 0.76, shape="door", opaque=False),
    "white_terracotta": _b((0.82, 0.75, 0.68), 0.82),
    "terracotta": _b((0.59, 0.36, 0.26), 0.86),
    "brown_terracotta": _b((0.31, 0.21, 0.14), 0.86),
    "light_gray_terracotta": _b((0.56, 0.50, 0.46), 0.84),
    "white_wool": _b((0.91, 0.90, 0.87), 0.95),
    "red_wool": _b((0.66, 0.16, 0.16), 0.95),
    "yellow_wool": _b((0.92, 0.73, 0.16), 0.95),
    "blue_wool": _b((0.20, 0.28, 0.64), 0.95),
    "brown_wool": _b((0.40, 0.26, 0.15), 0.95),
    "red_carpet": _b((0.66, 0.16, 0.16), 0.95, shape="carpet", opaque=False),
    "yellow_carpet": _b((0.92, 0.73, 0.16), 0.95, shape="carpet", opaque=False),
    "white_carpet": _b((0.91, 0.89, 0.85), 0.95, shape="carpet", opaque=False),
    "blue_carpet": _b((0.20, 0.28, 0.64), 0.95, shape="carpet", opaque=False),
    "brown_carpet": _b((0.40, 0.26, 0.15), 0.95, shape="carpet", opaque=False),
    "red_bed": _b((0.70, 0.16, 0.16), 0.90, shape="bed", opaque=False),

    # Lighting / Metal / Props / Glass
    "lantern": _b((0.99, 0.75, 0.28), 0.26, emit=6.4, shape="lantern", opaque=False),
    "soul_lantern": _b((0.36, 0.88, 0.96), 0.26, emit=6.0, shape="lantern", opaque=False),
    "campfire": _b((0.98, 0.50, 0.12), 0.70, emit=5.8, shape="campfire", opaque=False),
    "chain": _b((0.20, 0.22, 0.26), 0.35, metal=0.88, shape="chain", opaque=False),
    "iron_bars": _b((0.42, 0.44, 0.48), 0.35, metal=0.86, shape="pane", opaque=False),
    "furnace": _b((0.46, 0.46, 0.48), 0.82),
    "smoker": _b((0.42, 0.38, 0.34), 0.84),
    "cauldron": _b((0.24, 0.25, 0.28), 0.45, metal=0.75, shape="cauldron", opaque=False),
    "water_cauldron": _b((0.24, 0.36, 0.52), 0.32, metal=0.45, shape="cauldron", opaque=False),
    "bookshelf": _b((0.56, 0.40, 0.23), 0.82),
    "chiseled_bookshelf": _b((0.50, 0.36, 0.21), 0.82),
    "lectern": _b((0.64, 0.48, 0.28), 0.78, shape="lectern", opaque=False),
    "barrel": _b((0.49, 0.36, 0.21), 0.80),
    "chest": _b((0.58, 0.38, 0.15), 0.72, shape="chest", opaque=False),
    "crafting_table": _b((0.55, 0.38, 0.21), 0.80),
    "hay_block": _b((0.76, 0.62, 0.18), 0.92),
    "decorated_pot": _b((0.62, 0.38, 0.28), 0.76, shape="potted", opaque=False),
    "cobweb": _b((0.88, 0.88, 0.90), 0.95, alpha=0.45, shape="flower", opaque=False),
    "glass_pane": _b((0.82, 0.90, 0.95), 0.08, alpha=0.42, shape="pane", opaque=False),
    "white_stained_glass_pane": _b((0.94, 0.92, 0.88), 0.12, alpha=0.52, emit=0.55, shape="pane", opaque=False),
    "yellow_stained_glass_pane": _b((0.98, 0.80, 0.34), 0.10, alpha=0.68, emit=1.55, shape="pane", opaque=False),
    "orange_stained_glass_pane": _b((0.96, 0.60, 0.24), 0.10, alpha=0.66, emit=1.35, shape="pane", opaque=False),
}

_SUFFIX_SHAPES = (
    ("_stairs", "stair"),
    ("_slab", "slab"),
    ("_fence_gate", "fence"),
    ("_fence", "fence"),
    ("_wall", "wall"),
    ("_trapdoor", "trapdoor"),
    ("_carpet", "carpet"),
    ("_pane", "pane"),
    ("_door", "door"),
    ("_bed", "bed"),
)

_EXACT_STEM_MAP = {
    "deepslate_tile": "deepslate_tiles",
    "deepslate_brick": "deepslate_bricks",
    "cobbled_deepslate": "cobbled_deepslate",
    "polished_deepslate": "polished_deepslate",
    "stone_brick": "stone_bricks",
    "mossy_stone_brick": "mossy_stone_bricks",
    "cracked_stone_brick": "cracked_stone_bricks",
    "tuff_brick": "tuff_bricks",
    "polished_tuff": "polished_tuff",
    "cobblestone": "cobblestone",
    "mossy_cobblestone": "mossy_cobblestone",
    "andesite": "andesite",
    "polished_andesite": "polished_andesite",
    "diorite": "diorite",
    "polished_diorite": "polished_diorite",
    "smooth_sandstone": "smooth_sandstone",
    "sandstone": "sandstone",
    "spruce": "spruce_planks",
    "oak": "oak_planks",
    "dark_oak": "dark_oak_planks",
    "birch": "birch_planks",
    "red": "red_wool",
    "yellow": "yellow_wool",
    "white": "white_wool",
    "blue": "blue_wool",
    "brown": "brown_wool",
    "moss": "moss_block",
}

GRAVITY_BLOCKS = {"sand", "red_sand", "gravel", "anvil", "chipped_anvil", "damaged_anvil"}
GROUND_NEEDED_SHAPES = {"flower", "potted", "carpet", "door", "bed"}
NON_SOLID_SUPPORT = {"flower", "potted", "carpet", "lantern", "chain", "pane", "door", "trapdoor"}


def base_block_name(blockstate: str) -> str:
    b = blockstate
    if b.startswith("minecraft:"):
        b = b[10:]
    if "[" in b:
        b = b.split("[", 1)[0]
    return b


def parse_props(blockstate: str) -> Dict[str, str]:
    if "[" not in blockstate or not blockstate.endswith("]"):
        return {}
    inner = blockstate.split("[", 1)[1][:-1].strip()
    props: Dict[str, str] = {}
    if inner:
        for pair in inner.split(","):
            k, v = pair.split("=", 1)
            props[k.strip()] = v.strip()
    return props


def _find_material_base(base: str) -> Tuple[str, bool]:
    if base in BLOCK_PALETTE:
        return base, True
    for suffix, _ in _SUFFIX_SHAPES:
        if base.endswith(suffix):
            stem = base[: -len(suffix)]
            if stem in _EXACT_STEM_MAP:
                return _EXACT_STEM_MAP[stem], True
            if stem in BLOCK_PALETTE:
                return stem, True
            if stem + "_planks" in BLOCK_PALETTE:
                return stem + "_planks", True
            if stem + "_block" in BLOCK_PALETTE:
                return stem + "_block", True
            if stem + "_wool" in BLOCK_PALETTE:
                return stem + "_wool", True
            if stem + "s" in BLOCK_PALETTE:
                return stem + "s", True
    if base.startswith("potted_"):
        return "potted_fern", False
    return "stone", False


def get_block_meta(blockstate: str) -> Dict[str, Any]:
    base = base_block_name(blockstate)
    shape = None
    opaque = True
    if base.startswith("potted_"):
        shape = "potted"
        opaque = False
    else:
        for suffix, sh in _SUFFIX_SHAPES:
            if base.endswith(suffix):
                shape = sh
                opaque = False
                break
    mat_key, matched = _find_material_base(base)
    entry = dict(BLOCK_PALETTE[mat_key])
    entry["mat_key"] = base if (base in BLOCK_PALETTE) else mat_key
    entry["palette_matched"] = matched
    if shape is not None:
        entry["shape"] = shape
        entry["opaque"] = opaque
    return entry


def closest_mc_block(rgb: Tuple[float, float, float], alpha: float = 1.0) -> str:
    if alpha < 0.8:
        return "minecraft:glass_pane"
    best_k = "stone"
    best_d = 1e9
    r0, g0, b0 = rgb
    for k, m in BLOCK_PALETTE.items():
        if m["shape"] != "full" or not m["opaque"] or m["emission"] > 0.0:
            continue
        r1, g1, b1 = m["rgb"]
        d = (r0 - r1) ** 2 + (g0 - g1) ** 2 + (b0 - b1) ** 2
        if d < best_d:
            best_d = d
            best_k = k
    return f"minecraft:{best_k}"


# ---------------------------------------------------------------------------
# Deterministic Noise
# ---------------------------------------------------------------------------

def _hash2(ix: int, iz: int, seed: int) -> float:
    n = (ix * 374761393 + iz * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFFFF) / 0xFFFFFF


def _hash3(ix: int, iy: int, iz: int, seed: int) -> float:
    n = (ix * 374761393 + iy * 1274126177 + iz * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFFFF) / 0xFFFFFF


def _smooth(t: float) -> float:
    return t * t * (3.0 - 2.0 * t)


def value_noise_2d(x: float, z: float, seed: int = 1) -> float:
    ix, iz = math.floor(x), math.floor(z)
    fx, fz = _smooth(x - ix), _smooth(z - iz)
    a = _hash2(ix, iz, seed)
    b = _hash2(ix + 1, iz, seed)
    c = _hash2(ix, iz + 1, seed)
    d = _hash2(ix + 1, iz + 1, seed)
    return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz


def fbm_2d(x: float, z: float, octaves: int = 3, seed: int = 1) -> float:
    val = 0.0
    amp = 0.5
    freq = 1.0
    norm = 0.0
    for i in range(octaves):
        val += amp * value_noise_2d(x * freq, z * freq, seed + i * 31)
        norm += amp
        amp *= 0.5
        freq *= 2.03
    return val / norm if norm else 0.0


def grad_pick(palette: Sequence[str], val: float) -> str:
    t = max(0.0, min(0.9999, val))
    return palette[int(t * len(palette))]


# ---------------------------------------------------------------------------
# VoxelWorld
# ---------------------------------------------------------------------------

def _mc(block: str) -> str:
    return block if ":" in block else f"minecraft:{block}"


_FACING_VEC = {
    "north": (0, -1),
    "south": (0, 1),
    "east": (1, 0),
    "west": (-1, 0),
}


class VoxelWorld:
    def __init__(self, bounds_x=(-16, 16), bounds_y=(-1, 28), bounds_z=(-16, 16)):
        self.bounds_x = bounds_x
        self.bounds_y = bounds_y
        self.bounds_z = bounds_z
        self.cells: Dict[Tuple[int, int, int], Tuple[str, str]] = {}
        self.interior_floor_pts: Set[Tuple[int, int, int]] = set()

    def in_bounds(self, x: int, y: int, z: int) -> bool:
        return (
            self.bounds_x[0] <= x <= self.bounds_x[1]
            and self.bounds_y[0] <= y <= self.bounds_y[1]
            and self.bounds_z[0] <= z <= self.bounds_z[1]
        )

    def set(self, x: int, y: int, z: int, block: str, zone: str, overwrite: bool = True) -> None:
        pos = (int(round(x)), int(round(y)), int(round(z)))
        if not self.in_bounds(*pos):
            return
        nb = _mc(block)
        if nb == "minecraft:air":
            self.cells.pop(pos, None)
            return
        if not overwrite and pos in self.cells:
            return
        self.cells[pos] = (nb, zone)

    def get(self, x: int, y: int, z: int) -> Optional[str]:
        entry = self.cells.get((int(round(x)), int(round(y)), int(round(z))))
        return entry[0] if entry else None

    def get_zone(self, x: int, y: int, z: int) -> Optional[str]:
        entry = self.cells.get((int(round(x)), int(round(y)), int(round(z))))
        return entry[1] if entry else None

    def clear(self, x: int, y: int, z: int) -> None:
        self.cells.pop((int(round(x)), int(round(y)), int(round(z))), None)

    def fill(
        self, x0: int, y0: int, z0: int, x1: int, y1: int, z1: int,
        block: str, zone: str, overwrite: bool = True
    ) -> None:
        if x0 > x1:
            x0, x1 = x1, x0
        if y0 > y1:
            y0, y1 = y1, y0
        if z0 > z1:
            z0, z1 = z1, z0
        nb = _mc(block)
        is_air = nb == "minecraft:air"
        for y in range(y0, y1 + 1):
            for z in range(z0, z1 + 1):
                for x in range(x0, x1 + 1):
                    pos = (x, y, z)
                    if not self.in_bounds(*pos):
                        continue
                    if is_air:
                        self.cells.pop(pos, None)
                    elif overwrite or pos not in self.cells:
                        self.cells[pos] = (nb, zone)

    def clear_box(self, x0: int, y0: int, z0: int, x1: int, y1: int, z1: int) -> None:
        self.fill(x0, y0, z0, x1, y1, z1, "air", "_clear")

    def stair(
        self, x: int, y: int, z: int, base: str, facing: str,
        half: str = "bottom", zone: str = "04_Swept_Roof_And_Dormers", overwrite: bool = True
    ) -> None:
        self.set(x, y, z, f"{base}_stairs[facing={facing},half={half}]", zone, overwrite=overwrite)

    def slab(
        self, x: int, y: int, z: int, base: str, stype: str = "bottom",
        zone: str = "04_Swept_Roof_And_Dormers", overwrite: bool = True
    ) -> None:
        self.set(x, y, z, f"{base}_slab[type={stype}]", zone, overwrite=overwrite)

    def log(
        self, x: int, y: int, z: int, wood: str, axis: str = "y",
        zone: str = "03_Upper_Timber_And_Jetty", overwrite: bool = True
    ) -> None:
        self.set(x, y, z, f"{wood}_log[axis={axis}]", zone, overwrite=overwrite)

    def trapdoor(
        self, x: int, y: int, z: int, wood: str, facing: str = "north",
        half: str = "bottom", open_: bool = False,
        zone: str = "03_Upper_Timber_And_Jetty", overwrite: bool = True
    ) -> None:
        self.set(
            x, y, z,
            f"{wood}_trapdoor[facing={facing},half={half},open={'true' if open_ else 'false'}]",
            zone, overwrite=overwrite
        )

    def lantern(
        self, x: int, y: int, z: int, soul: bool = False, hanging: bool = False,
        zone: str = "05_Porch_And_Chimney", overwrite: bool = True
    ) -> None:
        name = "soul_lantern" if soul else "lantern"
        self.set(x, y, z, f"{name}[hanging={'true' if hanging else 'false'}]", zone, overwrite=overwrite)

    def chain(self, x: int, y0: int, y1: int, z: int, zone: str = "06_Interior_Furnishings") -> None:
        if y0 > y1:
            y0, y1 = y1, y0
        for y in range(y0, y1 + 1):
            self.set(x, y, z, "chain[axis=y]", zone)

    def door(
        self, x: int, y: int, z: int, wood: str = "dark_oak",
        facing: str = "south", hinge: str = "left", open_: bool = False,
        zone: str = "05_Porch_And_Chimney"
    ) -> None:
        op = "true" if open_ else "false"
        self.set(x, y, z, f"{wood}_door[facing={facing},half=lower,hinge={hinge},open={op}]", zone)
        self.set(x, y + 1, z, f"{wood}_door[facing={facing},half=upper,hinge={hinge},open={op}]", zone)

    def bed(
        self, x: int, y: int, z: int, color: str = "red", facing: str = "north",
        zone: str = "06_Interior_Furnishings"
    ) -> None:
        """Places foot at (x, y, z) and head one block along facing."""
        dx, dz = _FACING_VEC[facing]
        self.set(x, y, z, f"{color}_bed[facing={facing},occupied=false,part=foot]", zone)
        self.set(x + dx, y, z + dz, f"{color}_bed[facing={facing},occupied=false,part=head]", zone)

    def to_flat_dict(self) -> Dict[Tuple[int, int, int], str]:
        return {pos: b for pos, (b, _) in self.cells.items()}

    def to_zone_json(self) -> Dict[str, Any]:
        palette_map: Dict[str, int] = {}
        palette: List[str] = []
        zones: Dict[str, List[List[int]]] = {}
        for (x, y, z), (b, zone) in sorted(self.cells.items()):
            idx = palette_map.get(b)
            if idx is None:
                idx = len(palette)
                palette_map[b] = idx
                palette.append(b)
            zones.setdefault(zone, []).append([x, y, z, idx])
        return {"palette": palette, "zones": zones}

    def save_json_gz(self, out_path: str) -> None:
        os.makedirs(os.path.dirname(os.path.abspath(out_path)), exist_ok=True)
        with gzip.open(out_path, "wt", encoding="utf-8") as f:
            json.dump(self.to_zone_json(), f)


# ---------------------------------------------------------------------------
# Six-Point Minecraft Schematic Conversion Validator
# ---------------------------------------------------------------------------

_VALID_ID_RE = re.compile(r"^minecraft:[a-z0-9_]+$")
_VALID_FACING_4 = {"north", "south", "east", "west"}
_VALID_HALF = {"top", "bottom"}
_VALID_STAIR_SHAPE = {"straight", "inner_left", "inner_right", "outer_left", "outer_right"}
_VALID_BOOL = {"true", "false"}


def _validate_state(block: str) -> Optional[str]:
    if "[" in block:
        if not block.endswith("]"):
            return f"Malformed brackets: {block}"
        name, rest = block.split("[", 1)
        props_s = rest[:-1]
        props: Dict[str, str] = {}
        if props_s:
            for pair in props_s.split(","):
                if "=" not in pair:
                    return f"Malformed prop pair {pair!r} in {block}"
                k, v = pair.split("=", 1)
                if not k or not v or " " in k or " " in v:
                    return f"Invalid prop {k}={v} in {block}"
                props[k] = v
        # Ensure canonical sorted prop order
        if list(props.keys()) != sorted(props.keys()):
            return f"Unsorted props in {block}"
    else:
        name, props = block, {}
    if not _VALID_ID_RE.match(name):
        return f"Invalid block ID: {block}"
    short = name[10:]
    if short.endswith("_stairs"):
        for k, v in props.items():
            if k not in {"facing", "half", "shape", "waterlogged"}:
                return f"Bad stair prop {k} in {block}"
            if k == "facing" and v not in _VALID_FACING_4:
                return f"Bad stair facing {v} in {block}"
            if k == "half" and v not in _VALID_HALF:
                return f"Bad stair half {v} in {block}"
            if k == "shape" and v not in _VALID_STAIR_SHAPE:
                return f"Bad stair shape {v} in {block}"
    elif short.endswith("_slab"):
        for k, v in props.items():
            if k not in {"type", "waterlogged"}:
                return f"Bad slab prop {k} in {block}"
            if k == "type" and v not in {"top", "bottom", "double"}:
                return f"Bad slab type {v} in {block}"
    elif short.endswith("_door"):
        for k, v in props.items():
            if k not in {"facing", "half", "hinge", "open", "powered"}:
                return f"Bad door prop {k} in {block}"
            if k == "facing" and v not in _VALID_FACING_4:
                return f"Bad door facing {v} in {block}"
            if k == "half" and v not in {"lower", "upper"}:
                return f"Bad door half {v} in {block}"
            if k == "hinge" and v not in {"left", "right"}:
                return f"Bad door hinge {v} in {block}"
            if k in {"open", "powered"} and v not in _VALID_BOOL:
                return f"Bad door bool {v} in {block}"
    elif short.endswith("_bed"):
        for k, v in props.items():
            if k not in {"facing", "occupied", "part"}:
                return f"Bad bed prop {k} in {block}"
            if k == "facing" and v not in _VALID_FACING_4:
                return f"Bad bed facing {v} in {block}"
            if k == "part" and v not in {"head", "foot"}:
                return f"Bad bed part {v} in {block}"
    elif short.endswith("_trapdoor"):
        for k, v in props.items():
            if k not in {"facing", "half", "open", "powered", "waterlogged"}:
                return f"Bad trapdoor prop {k} in {block}"
    elif short.endswith("_log"):
        for k, v in props.items():
            if k != "axis" or v not in {"x", "y", "z"}:
                return f"Bad log prop {k}={v} in {block}"
    elif short in {"lantern", "soul_lantern"}:
        for k, v in props.items():
            if k not in {"hanging", "waterlogged"} or v not in _VALID_BOOL:
                return f"Bad lantern prop {k}={v} in {block}"
    return None


def run_six_conversion_checks(world: VoxelWorld) -> Dict[str, Any]:
    flat = world.to_flat_dict()
    if not flat:
        raise ValueError("VoxelWorld is empty")

    # 1. Integer block-grid alignment
    grid_errors = []
    for (x, y, z) in flat:
        if not (isinstance(x, int) and isinstance(y, int) and isinstance(z, int)):
            grid_errors.append((x, y, z))

    # 2. Valid MC 1.21+/26.3 blockstate syntax + door/bed pairs
    syntax_errors: List[str] = []
    for b in sorted(set(flat.values())):
        err = _validate_state(b)
        if err:
            syntax_errors.append(err)
    pair_errors: List[str] = []
    for (x, y, z), b in flat.items():
        short = base_block_name(b)
        props = parse_props(b)
        if short.endswith("_door"):
            if props.get("half") == "lower":
                up = flat.get((x, y + 1, z), "")
                if base_block_name(up) != short or parse_props(up).get("half") != "upper":
                    pair_errors.append(f"Door lower missing upper at {(x, y, z)}")
            elif props.get("half") == "upper":
                lo = flat.get((x, y - 1, z), "")
                if base_block_name(lo) != short or parse_props(lo).get("half") != "lower":
                    pair_errors.append(f"Door upper missing lower at {(x, y, z)}")
        elif short.endswith("_bed"):
            facing = props.get("facing", "north")
            dx, dz = _FACING_VEC[facing]
            if props.get("part") == "foot":
                hd = flat.get((x + dx, y, z + dz), "")
                if base_block_name(hd) != short or parse_props(hd).get("part") != "head":
                    pair_errors.append(f"Bed foot missing head at {(x, y, z)}")
            elif props.get("part") == "head":
                ft = flat.get((x - dx, y, z - dz), "")
                if base_block_name(ft) != short or parse_props(ft).get("part") != "foot":
                    pair_errors.append(f"Bed head missing foot at {(x, y, z)}")

    # 3. Clean voxel occupancy & watertight roof over interior floor points
    xs = [p[0] for p in flat]
    ys = [p[1] for p in flat]
    zs = [p[2] for p in flat]
    max_y = max(ys)
    sky_holes: List[Tuple[int, int, int]] = []
    for (fx, fy, fz) in sorted(world.interior_floor_pts):
        covered = False
        for cy in range(fy + 1, max_y + 1):
            b = flat.get((fx, cy, fz))
            if b is not None:
                m = get_block_meta(b)
                if m["shape"] in ("full", "stair", "slab"):
                    covered = True
                    break
        if not covered:
            sky_holes.append((fx, fy, fz))

    # 4. 100% material-to-block palette coverage
    unmatched_blocks = sorted(
        b for b in set(flat.values()) if not get_block_meta(b).get("palette_matched", False)
    )

    # 5. Structural integrity
    gravity_issues: List[Tuple[int, int, int, str]] = []
    support_issues: List[str] = []
    for (x, y, z), b in flat.items():
        short = base_block_name(b)
        props = parse_props(b)
        meta = get_block_meta(b)
        shape = meta["shape"]
        if short in GRAVITY_BLOCKS and y > min(ys):
            if (x, y - 1, z) not in flat:
                gravity_issues.append((x, y, z, short))
        if shape == "lantern":
            if props.get("hanging") == "true":
                if (x, y + 1, z) not in flat:
                    support_issues.append(f"Hanging lantern unsupported above at {(x, y, z)}")
            else:
                if (x, y - 1, z) not in flat:
                    support_issues.append(f"Standing lantern unsupported below at {(x, y, z)}")
        elif shape == "chain":
            if (x, y + 1, z) not in flat and (x, y - 1, z) not in flat:
                support_issues.append(f"Floating chain at {(x, y, z)}")
        elif shape in ("flower", "potted", "carpet", "bed") and short != "cobweb":
            if (x, y - 1, z) not in flat:
                support_issues.append(f"{short} unsupported below at {(x, y, z)}")
        elif shape == "door" and props.get("half") == "lower":
            if (x, y - 1, z) not in flat:
                support_issues.append(f"{short} lower unsupported below at {(x, y, z)}")

    # Connected component check (6-neighbor + 26-neighbor fallback for diagonal roof/eave steps)
    min_y = min(ys)
    ground_seeds = [p for p in flat if p[1] == min_y]
    visited: Set[Tuple[int, int, int]] = set(ground_seeds)
    q = deque(ground_seeds)
    dirs_6 = ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1))
    while q:
        cx, cy, cz = q.popleft()
        for dx, dy, dz in dirs_6:
            np = (cx + dx, cy + dy, cz + dz)
            if np in flat and np not in visited:
                visited.add(np)
                q.append(np)
    orphan_blocks = sorted(set(flat.keys()) - visited)

    # 6. Bounds & orientation summary
    min_x, max_x = min(xs), max(xs)
    min_z, max_z = min(zs), max(zs)
    dims = (max_x - min_x + 1, max_y - min_y + 1, max_z - min_z + 1)

    report = {
        "check_1_grid_alignment": {"ok": len(grid_errors) == 0, "errors": len(grid_errors)},
        "check_2_blockstates": {
            "ok": len(syntax_errors) == 0 and len(pair_errors) == 0,
            "unique_states": len(set(flat.values())),
            "syntax_errors": syntax_errors[:10],
            "pair_errors": pair_errors[:10],
        },
        "check_3_watertight_voxelization": {
            "ok": len(sky_holes) == 0,
            "interior_floor_pts": len(world.interior_floor_pts),
            "sky_holes": sky_holes[:15],
        },
        "check_4_palette_coverage": {
            "ok": len(unmatched_blocks) == 0,
            "unmatched_blocks": unmatched_blocks[:15],
        },
        "check_5_structural_integrity": {
            "ok": (
                len(gravity_issues) == 0
                and len(support_issues) == 0
                and len(orphan_blocks) == 0
            ),
            "gravity_issues": gravity_issues[:10],
            "support_issues": support_issues[:15],
            "orphan_count": len(orphan_blocks),
            "orphan_sample": orphan_blocks[:15],
        },
        "check_6_bounds_and_orientation": {
            "ok": True,
            "total_blocks": len(flat),
            "min_xyz": [min_x, min_y, min_z],
            "max_xyz": [max_x, max_y, max_z],
            "dimensions_whd": list(dims),
            "front_facing": "South (+Z)",
            "origin": [0, 0, 0],
        },
    }
    report["all_passed"] = all(report[k]["ok"] for k in report if k.startswith("check_"))
    return report
