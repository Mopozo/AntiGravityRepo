"""Unified voxel engine, Woodland Dark Oak palette (MC 1.21+/26.3), noise, and placement helpers.

Coordinate convention:
- Minecraft: (+X East, +Y Up, +Z South)
- Blender:   (+X East, +Y North, +Z Up)   =>  (x, -z, y)
- Scale:     1 Blender unit = 1 Minecraft block
"""
from __future__ import annotations

import gzip
import json
import math
import os
from typing import Any, Dict, List, Optional, Sequence, Set, Tuple

ISLAND_CX = -0.5
ISLAND_CZ = -0.5
ISLAND_RADIUS = 10.0

GEN_WEST_CENTER = (-5, 2, 4)
GEN_EAST_CENTER = (4, 2, -2)

# Sculpted asymmetric rim-hugging woodland grove trunk centers (MC X, Z):
# 1) Hero Ancient Dark Oak (NNW outer rim), 2) East Leaning Dark Oak (ENE outer rim)
TRUNK_HERO = (-3.5, -7.5)
TRUNK_EAST = (6.5, -5.5)
TRUNK_CENTERS = (TRUNK_HERO, TRUNK_EAST)


def _b(rgb, rough=0.82, metal=0.0, emit=0.0, alpha=1.0, shape="full", opaque=True, special=None):
    return {
        "rgb": rgb,
        "roughness": rough,
        "metallic": metal,
        "emission": emit,
        "alpha": alpha,
        "shape": shape,
        "opaque": opaque,
        "special": special,
    }


# AgX-calibrated RGB values (dark wood/stone lifted slightly so silhouettes & details stay rich)
BLOCK_PALETTE: Dict[str, Dict[str, Any]] = {
    # Earth / Woodland Forest Floor
    "grass_block": _b((0.30, 0.50, 0.19), 0.88, special="grass_block"),
    "moss_block": _b((0.32, 0.49, 0.17), 0.92, special="moss"),
    "moss_carpet": _b((0.33, 0.50, 0.18), 0.92, shape="carpet", opaque=False, special="moss"),
    "dirt": _b((0.46, 0.32, 0.21), 0.95),
    "coarse_dirt": _b((0.41, 0.28, 0.18), 0.96),
    "rooted_dirt": _b((0.47, 0.33, 0.22), 0.95, special="rooted_dirt"),
    "podzol": _b((0.40, 0.27, 0.15), 0.94, special="podzol"),
    "dirt_path": _b((0.61, 0.49, 0.30), 0.90, special="dirt_path"),

    # Dark Oak / Woodland Foliage & Shrubs
    "dark_oak_leaves": _b((0.16, 0.34, 0.12), 0.86, special="leaves"),
    "spruce_leaves": _b((0.14, 0.28, 0.15), 0.88, special="leaves"),
    "oak_leaves": _b((0.23, 0.44, 0.14), 0.86, special="leaves"),
    "azalea_leaves": _b((0.31, 0.49, 0.17), 0.84, special="leaves"),
    "flowering_azalea_leaves": _b((0.32, 0.50, 0.18), 0.82, special="flowering_azalea"),
    "azalea": _b((0.31, 0.49, 0.17), 0.84, shape="azalea", opaque=False, special="leaves"),
    "flowering_azalea": _b((0.32, 0.50, 0.18), 0.82, shape="azalea", opaque=False, special="flowering_azalea"),
    "sweet_berry_bush": _b((0.19, 0.37, 0.14), 0.86, shape="berry_bush", opaque=False, special="berry_bush"),
    "short_grass": _b((0.31, 0.51, 0.19), 0.88, shape="fern", opaque=False),
    "tall_grass": _b((0.30, 0.50, 0.19), 0.88, shape="tall_fern", opaque=False),
    "fern": _b((0.22, 0.43, 0.15), 0.88, shape="fern", opaque=False),
    "large_fern": _b((0.21, 0.42, 0.15), 0.88, shape="tall_fern", opaque=False),
    "lily_of_the_valley": _b((0.92, 0.95, 0.89), 0.72, shape="flower", opaque=False),
    "allium": _b((0.76, 0.48, 0.90), 0.72, shape="flower", opaque=False),
    "poppy": _b((0.86, 0.18, 0.18), 0.72, shape="flower", opaque=False),
    "dandelion": _b((0.95, 0.84, 0.18), 0.72, shape="flower", opaque=False),
    "cornflower": _b((0.28, 0.45, 0.88), 0.72, shape="flower", opaque=False),
    "blue_orchid": _b((0.24, 0.70, 0.90), 0.72, shape="flower", opaque=False),
    "brown_mushroom": _b((0.58, 0.43, 0.29), 0.80, shape="mushroom", opaque=False),
    "red_mushroom": _b((0.82, 0.18, 0.15), 0.78, shape="mushroom", opaque=False),
    "vine": _b((0.20, 0.41, 0.13), 0.88, shape="vein", opaque=False),

    # Woods / Logs / Bark (AgX-lifted warm umber so trunks, roots & fallen log read richly)
    "dark_oak_log": _b((0.32, 0.23, 0.15), 0.86, special="dark_oak_log"),
    "dark_oak_wood": _b((0.31, 0.22, 0.14), 0.86, special="bark"),
    "stripped_dark_oak_log": _b((0.43, 0.31, 0.20), 0.80),
    "stripped_dark_oak_wood": _b((0.43, 0.31, 0.20), 0.80),
    "dark_oak_planks": _b((0.26, 0.17, 0.10), 0.78),
    "spruce_log": _b((0.25, 0.17, 0.10), 0.90, special="bark"),
    "spruce_wood": _b((0.25, 0.17, 0.10), 0.90, special="bark"),
    "stripped_spruce_log": _b((0.44, 0.32, 0.19), 0.82),
    "spruce_planks": _b((0.44, 0.32, 0.18), 0.78),
    "oak_log": _b((0.42, 0.33, 0.20), 0.90, special="bark"),
    "stripped_oak_log": _b((0.68, 0.55, 0.33), 0.80),
    "oak_planks": _b((0.63, 0.50, 0.30), 0.78),
    "dark_oak_trapdoor": _b((0.25, 0.17, 0.10), 0.78, shape="trapdoor", opaque=False),
    "spruce_trapdoor": _b((0.40, 0.28, 0.16), 0.78, shape="trapdoor", opaque=False),
    "oak_trapdoor": _b((0.58, 0.45, 0.26), 0.78, shape="trapdoor", opaque=False),

    # Stone / Mossy Boulders / Gen Pedestals
    "stone": _b((0.49, 0.49, 0.50), 0.88),
    "cobblestone": _b((0.45, 0.45, 0.46), 0.92),
    "mossy_cobblestone": _b((0.36, 0.46, 0.32), 0.90, special="mossy_stone"),
    "andesite": _b((0.54, 0.55, 0.55), 0.84),
    "polished_andesite": _b((0.62, 0.63, 0.62), 0.62),
    "tuff": _b((0.41, 0.42, 0.40), 0.88),
    "stone_bricks": _b((0.54, 0.54, 0.53), 0.80),
    "mossy_stone_bricks": _b((0.40, 0.49, 0.35), 0.82, special="mossy_stone"),
    "cracked_stone_bricks": _b((0.46, 0.46, 0.45), 0.88),
    "chiseled_stone_bricks": _b((0.52, 0.52, 0.51), 0.74),
    "emerald_ore": _b((0.46, 0.48, 0.47), 0.64, emit=1.6, special="emerald_ore"),

    # Subtle Warm Woodland Lighting
    "lantern": _b((0.99, 0.76, 0.30), 0.28, emit=5.2, shape="lantern", opaque=False),
    "soul_lantern": _b((0.36, 0.90, 0.98), 0.24, emit=5.0, shape="lantern", opaque=False),
    "chain": _b((0.24, 0.27, 0.32), 0.35, metal=0.88, shape="chain", opaque=False),
    "shroomlight": _b((0.96, 0.64, 0.30), 0.60, emit=2.6),
    "campfire": _b((0.98, 0.50, 0.12), 0.70, emit=5.0, shape="campfire", opaque=False),
    "potted_fern": _b((0.24, 0.45, 0.17), 0.78, shape="potted", opaque=False),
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
    ("_candle", "candle"),
)

_EXACT_STEM_MAP = {
    "stone_brick": "stone_bricks",
    "mossy_stone_brick": "mossy_stone_bricks",
    "cracked_stone_brick": "cracked_stone_bricks",
    "cobblestone": "cobblestone",
    "mossy_cobblestone": "mossy_cobblestone",
    "andesite": "andesite",
    "polished_andesite": "polished_andesite",
    "tuff": "tuff",
    "spruce": "spruce_planks",
    "oak": "oak_planks",
    "dark_oak": "dark_oak_planks",
    "moss": "moss_block",
}

_FACING_VEC = {
    "north": (0, -1),
    "south": (0, 1),
    "east": (1, 0),
    "west": (-1, 0),
}


def base_block_name(blockstate: str) -> str:
    b = blockstate[10:] if blockstate.startswith("minecraft:") else blockstate
    return b.split("[", 1)[0] if "[" in b else b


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


def format_blockstate(name: str, props: Optional[Dict[str, str]] = None) -> str:
    full = name if ":" in name else f"minecraft:{name}"
    if not props:
        return full
    items = ",".join(f"{k}={props[k]}" for k in sorted(props.keys()))
    return f"{full}[{items}]"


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
            for ext in ("_planks", "_bricks", "_block", "_wool", "s"):
                if stem + ext in BLOCK_PALETTE:
                    return stem + ext, True
    if base.startswith("potted_"):
        return "potted_fern", False
    return "stone", False


def get_block_meta(blockstate: str) -> Dict[str, Any]:
    base = base_block_name(blockstate)
    shape = None
    opaque = True
    if base.startswith("potted_"):
        shape, opaque = "potted", False
    else:
        for suffix, sh in _SUFFIX_SHAPES:
            if base.endswith(suffix):
                shape, opaque = sh, False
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
    best_k, best_d = "stone", 1e9
    r0, g0, b0 = rgb
    for k, m in BLOCK_PALETTE.items():
        if m["shape"] != "full" or not m["opaque"] or m["emission"] > 0.5:
            continue
        r1, g1, b1 = m["rgb"]
        d = (r0 - r1) ** 2 + (g0 - g1) ** 2 + (b0 - b1) ** 2
        if d < best_d:
            best_d, best_k = d, k
    return f"minecraft:{best_k}"


# ---------------------------------------------------------------------------
# Deterministic 2D Noise & Spatial Queries
# ---------------------------------------------------------------------------

def hash2(ix: int, iz: int, seed: int) -> float:
    n = (ix * 374761393 + iz * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFFFF) / 0xFFFFFF


def _smooth(t: float) -> float:
    return t * t * (3.0 - 2.0 * t)


def value_noise_2d(x: float, z: float, seed: int = 1) -> float:
    ix, iz = math.floor(x), math.floor(z)
    fx, fz = _smooth(x - ix), _smooth(z - iz)
    a = hash2(ix, iz, seed)
    b = hash2(ix + 1, iz, seed)
    c = hash2(ix, iz + 1, seed)
    d = hash2(ix + 1, iz + 1, seed)
    return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz


def fbm_2d(x: float, z: float, octaves: int = 3, seed: int = 1) -> float:
    val = norm = 0.0
    amp = 0.5
    freq = 1.0
    for i in range(octaves):
        val += amp * value_noise_2d(x * freq, z * freq, seed + i * 31)
        norm += amp
        amp *= 0.5
        freq *= 2.03
    return val / norm if norm else 0.0


def dist_from_center(x: float, z: float) -> float:
    return math.hypot(x - ISLAND_CX, z - ISLAND_CZ)


def island_edge_radius(x: float, z: float) -> float:
    """Organic scalloped radius around R=10.0 (20-block diameter) with sturdy South landing."""
    dx = x - ISLAND_CX
    dz = z - ISLAND_CZ
    theta = math.atan2(dz, dx)
    wobble = (
        0.48 * math.sin(3.0 * theta + 0.35)
        + 0.32 * math.cos(5.0 * theta - 0.70)
        + 0.45 * (fbm_2d(x * 0.22, z * 0.22, 2, seed=41) - 0.5)
    )
    # Keep South spawn arrival full and rounded around (-1..0, 8..9)
    if dz > 5.0 and abs(dx) < 3.5:
        wobble = max(wobble, 0.05)
    return max(9.15, min(10.35, ISLAND_RADIUS - 0.15 + wobble))


def in_island_footprint(x: int, z: int) -> bool:
    return dist_from_center(x, z) <= island_edge_radius(x, z)


def in_gen_pedestal(x: int, z: int) -> bool:
    for gx, _, gz in (GEN_WEST_CENTER, GEN_EAST_CENTER):
        if abs(x - gx) <= 1 and abs(z - gz) <= 1:
            return True
    return False


def in_gen_clearance(x: int, z: int, margin: int = 1) -> bool:
    """True if (x, z) lies inside either 3x3 gen pedestal plus walking ring."""
    for gx, _, gz in (GEN_WEST_CENTER, GEN_EAST_CENTER):
        if abs(x - gx) <= 1 + margin and abs(z - gz) <= 1 + margin:
            return True
    return False


def is_spawn_landing(x: int, z: int) -> bool:
    return -3 <= x <= 2 and 7 <= z <= 9


def is_trail(x: int, z: int) -> bool:
    """Organic asymmetric woodland trail from wide South entry curving to staggered SW & NE gen spots."""
    # Main curved entry from South arrival (z=9) sweeping North-Northeast toward central glade & NE Gen (4, -2)
    if -1 <= z <= 9:
        t = (9.0 - z) / 10.0  # 0 at South z=9 -> 1 at North z=-1
        # Starts near x=-0.5 at South, drifts smoothly East toward x=2.3 near Gen 2
        center_x = -0.5 + 2.8 * (t ** 1.35) + 0.45 * math.sin(t * math.pi)
        half_w = 1.15 if z >= 6 else 0.95
        if abs(x - center_x) <= half_w:
            return True
    # Natural asymmetric fork West-Southwest from (x=-1, z=6) into SW Gen (-5, 4)
    if -4 <= x <= 0 and 4 <= z <= 7:
        # Sweeps smoothly from (-0.5, 6.2) to (-3.5, 4.4)
        u = (0.0 - x) / 4.0
        target_z = 6.2 - 1.9 * u + 0.3 * math.sin(u * math.pi)
        if abs(z - target_z) <= 0.85:
            return True
    # Soft stepping link into West side of NE Gen (4, -2)
    if 1 <= x <= 3 and z in (-2, -1):
        return True
    return False


def near_trunk(x: float, z: float, r: float = 3.2) -> bool:
    return any(math.hypot(x - tx, z - tz) <= r for tx, tz in TRUNK_CENTERS)


def terrain_surface_y(x: int, z: int) -> int:
    """Open flat PvP glade (y=1 across ~92% of island) with compact outer-rim root mounds (y=2) under the 2 oaks."""
    if in_gen_clearance(x, z, margin=1) or is_spawn_landing(x, z) or is_trail(x, z):
        return 1
    # Compact mossy root rise strictly beneath the Hero Ancient Dark Oak on the NNW outer rim
    d_hero = math.hypot(x - TRUNK_HERO[0], z - TRUNK_HERO[1])
    if d_hero <= 2.25 and z <= -6:
        return 2
    # Compact mossy root rise strictly beneath the ENE Leaning Dark Oak on the ENE outer rim
    d_east = math.hypot(x - TRUNK_EAST[0], z - TRUNK_EAST[1])
    if d_east <= 1.85 and z <= -5 and x >= 5:
        return 2
    return 1


# ---------------------------------------------------------------------------
# VoxelWorld
# ---------------------------------------------------------------------------

class VoxelWorld:
    def __init__(self, bounds_x=(-13, 12), bounds_y=(0, 22), bounds_z=(-13, 12)):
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
        nb = block if ":" in block else f"minecraft:{block}"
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

    def is_full_opaque(self, x: int, y: int, z: int) -> bool:
        b = self.get(x, y, z)
        if not b:
            return False
        m = get_block_meta(b)
        return bool(m["opaque"] and m["shape"] == "full")

    def top_solid_y(self, x: int, z: int, max_y: int = 8) -> Optional[int]:
        for y in range(max_y, -1, -1):
            if self.is_full_opaque(x, y, z):
                return y
        return None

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
        nb = block if ":" in block else f"minecraft:{block}"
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

    def stair(self, x: int, y: int, z: int, base: str, facing: str, half: str = "bottom", zone: str = "01_Terrain_Woodland", overwrite: bool = True) -> None:
        self.set(x, y, z, format_blockstate(f"{base}_stairs", {"facing": facing, "half": half}), zone, overwrite=overwrite)

    def slab(self, x: int, y: int, z: int, base: str, stype: str = "bottom", zone: str = "01_Terrain_Woodland", overwrite: bool = True) -> None:
        self.set(x, y, z, format_blockstate(f"{base}_slab", {"type": stype}), zone, overwrite=overwrite)

    def log(self, x: int, y: int, z: int, wood: str = "dark_oak", axis: str = "y", zone: str = "03_Dark_Oak_Trees", overwrite: bool = True) -> None:
        self.set(x, y, z, format_blockstate(f"{wood}_log", {"axis": axis}), zone, overwrite=overwrite)

    def wood(self, x: int, y: int, z: int, wood: str = "dark_oak", axis: str = "y", zone: str = "03_Dark_Oak_Trees", overwrite: bool = True) -> None:
        self.set(x, y, z, format_blockstate(f"{wood}_wood", {"axis": axis}), zone, overwrite=overwrite)

    def leaf(self, x: int, y: int, z: int, kind: str = "dark_oak", zone: str = "03_Dark_Oak_Trees", overwrite: bool = False) -> None:
        self.set(x, y, z, format_blockstate(f"{kind}_leaves", {"persistent": "true"}), zone, overwrite=overwrite)

    def lantern(self, x: int, y: int, z: int, hanging: bool = False, zone: str = "03_Dark_Oak_Trees", overwrite: bool = True) -> None:
        self.set(x, y, z, format_blockstate("lantern", {"hanging": "true" if hanging else "false"}), zone, overwrite=overwrite)

    def chain(self, x: int, y0: int, y1: int, z: int, zone: str = "03_Dark_Oak_Trees", overwrite: bool = True) -> None:
        if y0 > y1:
            y0, y1 = y1, y0
        for y in range(y0, y1 + 1):
            self.set(x, y, z, "minecraft:chain[axis=y]", zone, overwrite=overwrite)

    def tall_plant(self, x: int, y: int, z: int, name: str, zone: str = "04_Shrubs_And_Undergrowth") -> bool:
        """Places a properly paired 2-block-tall plant (large_fern / tall_grass) if both cells are empty."""
        if self.get(x, y, z) is not None or self.get(x, y + 1, z) is not None:
            return False
        below = self.get(x, y - 1, z)
        if not below or base_block_name(below) not in ("grass_block", "moss_block", "podzol", "dirt", "coarse_dirt", "rooted_dirt"):
            return False
        self.set(x, y, z, format_blockstate(name, {"half": "lower"}), zone)
        self.set(x, y + 1, z, format_blockstate(name, {"half": "upper"}), zone)
        return True

    def draw_6conn_limb(
        self, pts: Sequence[Tuple[int, int, int]], block: str = "dark_oak_wood",
        zone: str = "03_Dark_Oak_Trees", overwrite: bool = True
    ) -> None:
        """Draws a strictly 6-way face-connected organic tree branch/root (zero diagonal jumps)."""
        for i, p in enumerate(pts):
            if i == 0:
                self.set(p[0], p[1], p[2], format_blockstate(block, {"axis": "y"}), zone, overwrite=overwrite)
                continue
            px, py, pz = pts[i - 1]
            cx, cy, cz = p
            while py != cy:
                py += 1 if cy > py else -1
                self.set(px, py, pz, format_blockstate(block, {"axis": "y"}), zone, overwrite=overwrite)
            while px != cx:
                px += 1 if cx > px else -1
                self.set(px, py, pz, format_blockstate(block, {"axis": "x"}), zone, overwrite=overwrite)
            while pz != cz:
                pz += 1 if cz > pz else -1
                self.set(px, py, pz, format_blockstate(block, {"axis": "z"}), zone, overwrite=overwrite)

    def vine_auto(
        self, x: int, y: int, z: int, zone: str = "03_Dark_Oak_Trees",
        allowed_faces: Optional[Sequence[str]] = None, overwrite: bool = False
    ) -> bool:
        """Places a vine strictly attached to real opaque side/upper neighbor faces."""
        if not overwrite and self.get(x, y, z) is not None:
            return False
        face_offsets = {
            "north": (0, 0, -1), "south": (0, 0, 1),
            "west": (-1, 0, 0), "east": (1, 0, 0),
        }
        props: Dict[str, str] = {}
        for fname, (dx, dy, dz) in face_offsets.items():
            if allowed_faces is not None and fname not in allowed_faces:
                continue
            if self.is_full_opaque(x + dx, y + dy, z + dz):
                props[fname] = "true"
        if not props:
            return False
        self.set(x, y, z, format_blockstate("vine", props), zone, overwrite=overwrite)
        return True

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
        return {
            "palette": palette,
            "zones": zones,
            "interior_floor_pts": sorted(list(p) for p in self.interior_floor_pts),
        }

    def save_json_gz(self, path: str) -> Dict[str, Any]:
        os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
        payload = self.to_zone_json()
        with gzip.open(path, "wt", encoding="utf-8") as f:
            json.dump(payload, f, separators=(",", ":"))
        return payload
