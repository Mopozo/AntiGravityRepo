"""Composable Medieval Slate House Architecture Engine.

Generates standalone (no grass pad) 1-story and 2-story medieval village houses
matching the Aethelgard `medieval_slate_house` visual language and palette:
- Grounded masonry plinth at y=0 (easy to paste onto any terrain/street)
- Multi-plane facade depth (recessed walls, proud timber/stone pillars,
  corner buttress flares, bay-corner corbels, unbroken y=6 / y=11 dark-oak belts)
- 6 concave swept deepslate roof profiles: swept gable, gambrel, saltbox,
  jerkinhead (half-hipped), hip, and turret spire, with automatic mitered valleys
- Modular attachments: covered porches, gabled porticos, stone stoops, upper
  balconies, cantilevered oriel bays, physically anchored dormers, tapered
  corbelled chimneys, and side lean-to sheds
- Empty ready-to-furnish plank interiors with verified staircases (2-story) and
  warm hanging lighting
- Built-in 6-point conversion + 7-point architectural hygiene validation
"""
from __future__ import annotations

import math
import os
import sys
from dataclasses import dataclass, field
from typing import Any, Dict, List, Optional, Sequence, Set, Tuple

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from voxel_core import (
    VoxelWorld,
    base_block_name,
    fbm_2d,
    get_block_meta,
    grad_pick,
    parse_props,
    run_six_conversion_checks,
)

# ---------------------------------------------------------------------------
# Signature Medieval Slate Palette (shared across all 20 houses for cohesion)
# ---------------------------------------------------------------------------

ROOF_BLOCKS = (
    "deepslate_tiles", "deepslate_tiles", "deepslate_tiles", "deepslate_tiles",
    "deepslate_bricks", "deepslate_bricks",
    "cobbled_deepslate", "polished_deepslate",
)
ROOF_STAIR_BASES = ("deepslate_tile", "deepslate_tile", "deepslate_tile", "deepslate_brick")
STONE_WALL_LOW = (
    "cobblestone", "mossy_cobblestone", "cobblestone",
    "tuff_bricks", "andesite", "stone_bricks",
)
STONE_WALL_HIGH = (
    "stone_bricks", "stone_bricks", "cracked_stone_bricks",
    "andesite", "mossy_stone_bricks", "cobblestone",
)
PLASTER_WALL = (
    "calcite", "calcite", "calcite", "calcite", "calcite",
    "smooth_sandstone", "smooth_sandstone", "white_terracotta",
)
TRIM_STONE = ("stone_bricks", "stone_bricks", "polished_andesite", "stone_bricks")

DIR_VEC: Dict[str, Tuple[int, int]] = {
    "north": (0, -1),
    "south": (0, 1),
    "east": (1, 0),
    "west": (-1, 0),
}
DIR_OPP: Dict[str, str] = {
    "north": "south",
    "south": "north",
    "east": "west",
    "west": "east",
}
DIR_TANGENT: Dict[str, Tuple[int, int, str, str, str]] = {
    # out_dir -> (tx, tz, wall_axis, left_dir, right_dir)
    "north": (1, 0, "x", "west", "east"),
    "south": (1, 0, "x", "west", "east"),
    "east": (0, 1, "z", "north", "south"),
    "west": (0, 1, "z", "north", "south"),
}


# ---------------------------------------------------------------------------
# Spec Dataclasses
# ---------------------------------------------------------------------------

@dataclass
class WingSpec:
    x0: int
    x1: int
    z0: int
    z1: int
    stories: int = 2
    ridge_axis: str = "x"          # "x" (E-W), "z" (N-S), "hip", "spire"
    roof_style: str = "swept"      # "swept", "gambrel", "saltbox", "jerkinhead", "hip", "spire"
    wall_style: str = "auto"       # "auto", "half_plaster", "stone_cottage", "timber_cottage"
    trim_ends: Optional[Tuple[str, ...]] = None  # exposed gable ends: subset of ("west","east","north","south")
    saltbox_ridge_z: Optional[int] = None        # only for roof_style="saltbox" (ridge z coordinate)
    gable_windows: bool = True
    eave_flare: bool = True        # include outermost slab_top flare at d=H+3
    extra_height: int = 0          # extra vertical wall height (e.g. +3 for tall corner spire turret!)


@dataclass
class DoorSpec:
    x: int
    z: int
    out_dir: str = "south"
    style: str = "stoop"           # "stoop", "portico", "porch_flush"
    y_floor: int = 1
    hinge: str = "left"


@dataclass
class PorchSpec:
    x0: int
    x1: int
    z0: int
    z1: int
    stairs_side: str = "south"     # "south", "north", "east", "west"
    stairs_span: Tuple[int, int] = (-1, 1)  # inclusive coord range along stair edge
    attach_sides: Tuple[str, ...] = ("north",)  # sides touching house walls
    has_roof: bool = True
    roof_slope_dir: str = "south"  # direction water sheds toward (opposite of stair facing)
    upper_balcony: bool = False    # 2nd-story covered balcony above porch
    balcony_door: Optional[Tuple[int, int, str]] = None  # (x, z, out_dir) on floor 2


@dataclass
class OrielSpec:
    cx: int
    cz: int
    out_dir: str = "south"         # outward direction from wall (cx, cz sits ON recessed wall)
    width: int = 3                 # 3 or 5 (outer posts at +-2 for width 5, +-1 for width 3)
    y_floor: int = 7


@dataclass
class DormerSpec:
    wing_idx: int
    center: int                    # x coord if side in (south,north), z coord if side in (east,west)
    side: str                      # "south", "north", "east", "west"


@dataclass
class ChimneySpec:
    wx: int                        # x on recessed wall (or corner inner coord)
    wz: int                        # z on recessed wall
    out_dir: str                   # "west", "east", "north", "south"
    top_y: Optional[int] = None


@dataclass
class LeanToSpec:
    x0: int
    x1: int
    z0: int
    z1: int
    out_dir: str                   # side extending away from house wall
    style: str = "firewood"        # "firewood" or "shed"


@dataclass
class StairSpec:
    x0: int
    z0: int
    dx: int                        # +1, -1, or 0
    dz: int                        # +1, -1, or 0
    rail_side: Tuple[int, int]     # normal direction (rx, rz) from stair toward open room


@dataclass
class HouseSpec:
    slug: str
    title: str
    stories_label: str             # "1-story", "2-story", "2+1-story"
    shape_label: str
    description: str
    seed: int
    wings: List[WingSpec]
    doors: List[DoorSpec]
    porches: List[PorchSpec] = field(default_factory=list)
    oriels: List[OrielSpec] = field(default_factory=list)
    dormers: List[DormerSpec] = field(default_factory=list)
    chimneys: List[ChimneySpec] = field(default_factory=list)
    leantos: List[LeanToSpec] = field(default_factory=list)
    stair: Optional[StairSpec] = None
    courtyard_floor: Optional[Tuple[int, int, int, int]] = None  # (x0,x1,z0,z1) paved entry court


# ---------------------------------------------------------------------------
# Deterministic Palette Samplers
# ---------------------------------------------------------------------------

class PaletteSampler:
    def __init__(self, seed: int):
        self.seed = seed

    def roof(self, x: int, y: int, z: int) -> str:
        return grad_pick(ROOF_BLOCKS, fbm_2d(x * 0.45 + y * 0.12, z * 0.45, octaves=2, seed=401 + self.seed))

    def roof_stair(self, x: int, y: int, z: int) -> str:
        return grad_pick(ROOF_STAIR_BASES, fbm_2d(x * 0.5 + y * 0.1, z * 0.5, octaves=2, seed=407 + self.seed))

    def stone_wall(self, x: int, y: int, z: int) -> str:
        n = fbm_2d(x * 0.55 + y * 0.3, z * 0.55 - y * 0.2, octaves=2, seed=101 + self.seed)
        return grad_pick(STONE_WALL_LOW if y <= 2 else STONE_WALL_HIGH, n)

    def plaster(self, x: int, y: int, z: int) -> str:
        n = fbm_2d(x * 0.65 + y * 0.25, z * 0.65 + y * 0.18, octaves=2, seed=205 + self.seed)
        return grad_pick(PLASTER_WALL, n)

    def trim(self, x: int, y: int, z: int) -> str:
        n = fbm_2d(x * 0.5, z * 0.5 + y * 0.3, octaves=2, seed=313 + self.seed)
        return grad_pick(TRIM_STONE, n)


# ---------------------------------------------------------------------------
# Footprint & Geometry Helpers
# ---------------------------------------------------------------------------

def _story_sets(wings: Sequence[WingSpec], min_stories: int) -> Tuple[Set[Tuple[int, int]], Set[Tuple[int, int]], Set[Tuple[int, int]], Dict[Tuple[int, int], str]]:
    """Returns (union_cells, wall_cells, interior_cells, frame_axis_map)."""
    union: Set[Tuple[int, int]] = set()
    for wg in wings:
        if wg.stories >= min_stories:
            for x in range(wg.x0, wg.x1 + 1):
                for z in range(wg.z0, wg.z1 + 1):
                    union.add((x, z))
    walls: Set[Tuple[int, int]] = set()
    interior: Set[Tuple[int, int]] = set()
    for x, z in union:
        if any((x + dx, z + dz) not in union for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            walls.add((x, z))
        else:
            interior.add((x, z))
    frame: Dict[Tuple[int, int], str] = {}
    for x, z in walls:
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                if dx == 0 and dz == 0:
                    continue
                p = (x + dx, z + dz)
                if p in union:
                    continue
                # Determine log axis: along X if directly N/S of a wall cell, else Z
                has_ns = ((p[0], p[1] - 1) in union) or ((p[0], p[1] + 1) in union)
                has_ew = ((p[0] - 1, p[1]) in union) or ((p[0] + 1, p[1]) in union)
                if has_ns and not has_ew:
                    frame[p] = "x"
                elif has_ew and not has_ns:
                    frame[p] = "z"
                else:
                    frame.setdefault(p, "x")
    return union, walls, interior, frame


def _extract_wall_segments(
    union: Set[Tuple[int, int]],
    walls: Set[Tuple[int, int]],
) -> List[Tuple[str, int, int, int]]:
    """Extracts maximal straight exterior wall segments as (out_dir, fixed_coord, start_u, end_u).

    For out_dir in ('north','south'): fixed_coord = z, u = x.
    For out_dir in ('east','west'):   fixed_coord = x, u = z.
    """
    segs: List[Tuple[str, int, int, int]] = []
    for out_dir, (dx, dz) in DIR_VEC.items():
        buckets: Dict[int, List[int]] = {}
        for x, z in walls:
            if (x + dx, z + dz) not in union:
                if out_dir in ("north", "south"):
                    buckets.setdefault(z, []).append(x)
                else:
                    buckets.setdefault(x, []).append(z)
        for fixed, us in sorted(buckets.items()):
            us_s = sorted(set(us))
            start = prev = us_s[0]
            for u in us_s[1:]:
                if u == prev + 1:
                    prev = u
                else:
                    segs.append((out_dir, fixed, start, prev))
                    start = prev = u
            segs.append((out_dir, fixed, start, prev))
    return segs


def _seg_to_xz(out_dir: str, fixed: int, u: int, offset: int = 0) -> Tuple[int, int]:
    dx, dz = DIR_VEC[out_dir]
    if out_dir in ("north", "south"):
        return (u + dx * offset, fixed + dz * offset)
    return (fixed + dx * offset, u + dz * offset)


def _choose_bay_pillars(
    u_start: int,
    u_end: int,
    door_us: Set[int],
    blocked_us: Set[int],
    is_outer_left: bool,
    is_outer_right: bool,
) -> List[int]:
    """Computes clean pillar/bay-divider u-coordinates along the proud frame ring for a wall segment.

    Always anchors both endpoints (u_start - 1 and u_end + 1) as bay boundaries even at
    concave inner L/T/U corners so concave walls still subdivide into full framed bays & windows!
    """
    p_left = u_start - 1
    p_right = u_end + 1
    pillars: Set[int] = {p_left, p_right}

    # Door jamb pillars
    for du in door_us:
        for jp in (du - 1, du + 1):
            if p_left <= jp <= p_right and jp not in blocked_us and jp not in door_us:
                pillars.add(jp)

    # Subdivide any wide clear span (>= 7 blocks between consecutive boundaries) into ~4-block bays
    changed = True
    while changed:
        changed = False
        sp = sorted(pillars)
        for a, b in zip(sp, sp[1:]):
            gap = b - a
            if gap >= 7:
                n_bays = max(2, round(gap / 4.0))
                step = gap / n_bays
                added_any = False
                for k in range(1, n_bays):
                    cand = int(round(a + k * step))
                    if cand in blocked_us or cand in door_us or (cand - 1) in door_us or (cand + 1) in door_us:
                        continue
                    if abs(cand - a) >= 3 and abs(b - cand) >= 3:
                        pillars.add(cand)
                        added_any = True
                if added_any:
                    changed = True
                    break
    return sorted(pillars)


# ---------------------------------------------------------------------------
# Roof Column Profiles (Watertight, Zero 0.5-Block Gaps, Concave Swept)
# ---------------------------------------------------------------------------

def _swept_profile(d: int, half_span: int, base_y: int, eave_flare: bool = True) -> List[Tuple[int, str]]:
    """Exact generalization of medieval_slate_house's concave swept roof profile."""
    if d < 0:
        return []
    if d == half_span + 3:
        return [(base_y, "slab_top")] if eave_flare else []
    if d == half_span + 2:
        return [(base_y + 1, "slab_bottom")]
    if d == half_span + 1:
        return [(base_y + 1, "stair_in")]
    if 1 <= d <= half_span:
        k = half_span - d
        y_lo = base_y + 1 + 2 * k
        return [(y_lo, "full_inner"), (y_lo + 1, "full"), (y_lo + 2, "stair_in")]
    if d == 0:
        y_lo = base_y + 1 + 2 * half_span
        if half_span <= 3:
            return [(y_lo, "full_inner"), (y_lo + 1, "full"), (y_lo + 2, "full"), (y_lo + 3, "slab_bottom")]
        return [(y_lo, "full_inner"), (y_lo + 1, "full"), (y_lo + 2, "slab_bottom")]
    return []


def _gambrel_profile(d: int, half_span: int, base_y: int, eave_flare: bool = True) -> List[Tuple[int, str]]:
    """Steep lower pitch + gentler upper bell pitch (classic medieval gambrel roof)."""
    if d < 0:
        return []
    if d == half_span + 3:
        return [(base_y, "slab_top")] if eave_flare else []
    if d == half_span + 2:
        return [(base_y + 1, "slab_bottom")]
    if d == half_span + 1:
        return [(base_y + 1, "stair_in")]
    if d == half_span:
        return [
            (base_y + 1, "full_inner"),
            (base_y + 2, "full"),
            (base_y + 3, "full"),
            (base_y + 4, "stair_in"),
        ]
    if d == half_span - 1:
        return [
            (base_y + 4, "full_inner"),
            (base_y + 5, "full"),
            (base_y + 6, "full"),
            (base_y + 7, "stair_in"),
        ]
    # Upper gentler slope (1 block rise per step!)
    steps_above = (half_span - 2) - d
    y_lo = base_y + 7 + steps_above
    if d >= 1:
        return [(y_lo, "full_inner"), (y_lo + 1, "stair_in")]
    if d == 0:
        return [(y_lo, "full_inner"), (y_lo + 1, "full"), (y_lo + 2, "slab_bottom")]
    return []


def _spire_profile(d: int, half_span: int, base_y: int) -> List[Tuple[int, str]]:
    """Steep concave 4-sided turret spire profile."""
    if d < 0:
        return []
    if d == half_span + 2:
        return [(base_y + 1, "slab_bottom")]
    if d == half_span + 1:
        return [(base_y + 1, "stair_in")]
    if d == 2:
        return [(base_y + 1, "full_inner"), (base_y + 2, "full"), (base_y + 3, "full"), (base_y + 4, "stair_in")]
    if d == 1:
        return [(base_y + 4, "full_inner"), (base_y + 5, "full"), (base_y + 6, "full"), (base_y + 7, "stair_in")]
    if d == 0:
        return [
            (base_y + 7, "full_inner"),
            (base_y + 8, "full"),
            (base_y + 9, "full"),
            (base_y + 10, "full"),
            (base_y + 11, "wall_finial"),
            (base_y + 12, "wall_finial"),
        ]
    return []


def _saltbox_profile(dz: int, h_front: int, h_back: int, base_y: int) -> List[Tuple[int, str]]:
    """Asymmetric saltbox/catslide profile: dz > 0 is South (steep front), dz < 0 is North (long low catslide)."""
    if dz >= 0:
        return _swept_profile(dz, h_front, base_y, eave_flare=True)
    # Rear catslide sweeps down from ridge peak at dz=0 to a lower rear eave
    ridge_top = base_y + 1 + 2 * h_front + 2  # matches d=0 full top
    db = -dz
    if db == h_back + 2:
        return [(base_y - 1, "slab_bottom")]
    if db == h_back + 1:
        return [(base_y - 1, "stair_in")]
    if 1 <= db <= h_back:
        # Linearly interpolate smoothly from (db=1 -> ridge_top-1) down to (db=h_back -> base_y)
        # Ensure contiguous overlap so there are ZERO sky gaps!
        y_hi = int(round(ridge_top - 1 - (db - 1) * (ridge_top - 1 - (base_y + 1)) / max(1, h_back - 1)))
        y_prev = int(round(ridge_top - 1 - db * (ridge_top - 1 - (base_y + 1)) / max(1, h_back - 1))) if db < h_back else base_y - 1
        y_lo = min(y_hi - 1, max(base_y - 1, y_prev))
        layers = [(y, "full_inner" if y == y_lo else "full") for y in range(y_lo, y_hi)]
        layers.append((y_hi, "stair_in"))
        return layers
    return []


def _wing_roof_info(wg: WingSpec) -> Dict[str, Any]:
    """Precomputes wing roof geometry constants."""
    base_y = (11 if wg.stories == 2 else 6) + wg.extra_height
    if wg.roof_style == "saltbox":
        ridge_z = wg.saltbox_ridge_z if wg.saltbox_ridge_z is not None else (wg.z0 + wg.z1) // 2 + 1
        h_front = wg.z1 - ridge_z
        h_back = ridge_z - wg.z0
        peak_y = base_y + 1 + 2 * h_front + 3
        return {
            "base_y": base_y,
            "ridge_z": ridge_z,
            "h_front": h_front,
            "h_back": h_back,
            "half_span": h_front,
            "peak_y": peak_y,
        }
    if wg.ridge_axis == "x":
        center = (wg.z0 + wg.z1) // 2
        half_span = (wg.z1 - wg.z0) // 2
    elif wg.ridge_axis == "z":
        center = (wg.x0 + wg.x1) // 2
        half_span = (wg.x1 - wg.x0) // 2
    else:
        cx = (wg.x0 + wg.x1) // 2
        cz = (wg.z0 + wg.z1) // 2
        hx = (wg.x1 - wg.x0) // 2
        hz = (wg.z1 - wg.z0) // 2
        half_span = min(hx, hz)
        prof0 = _spire_profile(0, half_span, base_y) if wg.roof_style == "spire" else _swept_profile(0, half_span, base_y)
        return {
            "base_y": base_y,
            "cx": cx,
            "cz": cz,
            "hx": hx,
            "hz": hz,
            "half_span": half_span,
            "peak_y": prof0[-1][0] if prof0 else base_y + 8,
        }
    if wg.roof_style == "gambrel":
        prof0 = _gambrel_profile(0, half_span, base_y, wg.eave_flare)
    else:
        prof0 = _swept_profile(0, half_span, base_y, wg.eave_flare)
    peak_y = prof0[-1][0] if prof0 else base_y + 10
    return {
        "base_y": base_y,
        "center": center,
        "half_span": half_span,
        "peak_y": peak_y,
    }


def _eval_wing_roof_col(
    wg: WingSpec,
    info: Dict[str, Any],
    x: int,
    z: int,
    trim_ends: Set[str],
) -> Optional[Tuple[int, int, str, bool, List[Tuple[int, str]]]]:
    """Evaluates a wing's roof column at (x, z).

    Returns (top_y, d_eff, up_facing, is_trim, layers) or None if (x, z) is outside wing roof bounds.
    """
    base_y = info["base_y"]
    if wg.roof_style == "spire":
        cx, cz, hs = info["cx"], info["cz"], info["half_span"]
        dx, dz = x - cx, z - cz
        d = max(abs(dx), abs(dz))
        if d > hs + 2:
            return None
        layers = _spire_profile(d, hs, base_y)
        if not layers:
            return None
        if abs(dx) >= abs(dz):
            up_facing = "east" if dx < 0 else "west"
        else:
            up_facing = "south" if dz < 0 else "north"
        return (layers[-1][0], d, up_facing, False, layers)

    if wg.roof_style == "hip":
        cx, cz, hx, hz = info["cx"], info["cz"], info["hx"], info["hz"]
        hs = min(hx, hz)
        rx_ridge = max(0, hx - hs)
        rz_ridge = max(0, hz - hs)
        dx_r = max(0, abs(x - cx) - rx_ridge)
        dz_r = max(0, abs(z - cz) - rz_ridge)
        d = max(dx_r, dz_r)
        max_d = hs + (3 if wg.eave_flare else 2)
        if d > max_d:
            return None
        layers = _swept_profile(d, hs, base_y, wg.eave_flare)
        if not layers:
            return None
        if dx_r > dz_r:
            up_facing = "east" if x < cx else "west"
        else:
            up_facing = "south" if z < cz else "north"
        return (layers[-1][0], d, up_facing, False, layers)

    if wg.roof_style == "saltbox":
        ridge_z = info["ridge_z"]
        hf, hb = info["h_front"], info["h_back"]
        x_min = wg.x0 - (2 if "west" in trim_ends else 0)
        x_max = wg.x1 + (2 if "east" in trim_ends else 0)
        z_min = ridge_z - (hb + 2)
        z_max = ridge_z + (hf + 3)
        if not (x_min <= x <= x_max and z_min <= z <= z_max):
            return None
        dz = z - ridge_z
        layers = _saltbox_profile(dz, hf, hb, base_y)
        if not layers:
            return None
        up_facing = "south" if dz < 0 else "north"
        is_trim = (("west" in trim_ends and x == x_min) or ("east" in trim_ends and x == x_max))
        return (layers[-1][0], abs(dz), up_facing, is_trim, layers)

    hs = info["half_span"]
    max_d = hs + (3 if wg.eave_flare else 2)
    is_x = (wg.ridge_axis == "x")
    center = info["center"]

    if is_x:
        u, u0, u1 = x, wg.x0, wg.x1
        end_lo, end_hi = "west", "east"
        d_perp = abs(z - center)
        up_facing = "south" if z < center else "north"
    else:
        u, u0, u1 = z, wg.z0, wg.z1
        end_lo, end_hi = "north", "south"
        d_perp = abs(x - center)
        up_facing = "east" if x < center else "west"

    # Exposed gable trim sits 2 blocks past recessed wall (1 block past proud frame)
    u_min = u0 - (2 if end_lo in trim_ends else 0)
    u_max = u1 + (2 if end_hi in trim_ends else 0)
    if not (u_min <= u <= u_max and d_perp <= max_d):
        return None

    # Jerkinhead (half-hipped): clip upper 2 steps near exposed gable ends
    d_eff = d_perp
    is_trim = ((end_lo in trim_ends and u == u_min) or (end_hi in trim_ends and u == u_max))
    if wg.roof_style == "jerkinhead":
        # Clip top at exposed ends: at end trim u==u_min -> d_clip = 2, u==u_min+1 -> d_clip = 1
        d_clip = 0
        clip_dir = None
        if end_lo in trim_ends and (u - u_min) <= 2:
            cand = 2 - (u - u_min)
            if cand > d_clip:
                d_clip = cand
                clip_dir = "east" if is_x else "south"
        if end_hi in trim_ends and (u_max - u) <= 2:
            cand = 2 - (u_max - u)
            if cand > d_clip:
                d_clip = cand
                clip_dir = "west" if is_x else "north"
        if d_clip > d_eff:
            d_eff = d_clip
            if clip_dir:
                up_facing = clip_dir
            is_trim = True

    if wg.roof_style == "gambrel":
        layers = _gambrel_profile(d_eff, hs, base_y, wg.eave_flare)
    else:
        layers = _swept_profile(d_eff, hs, base_y, wg.eave_flare)
    if not layers:
        return None
    return (layers[-1][0], d_eff, up_facing, is_trim, layers)


def _gable_wall_max_y(wg: WingSpec, info: Dict[str, Any], d_or_dz: int) -> int:
    """Highest interior gable plaster wall y beneath the swept roof."""
    base_y = info["base_y"]
    if wg.roof_style == "saltbox":
        layers = _saltbox_profile(d_or_dz, info["h_front"], info["h_back"], base_y)
        return layers[0][0] if layers else base_y
    hs = info["half_span"]
    if wg.roof_style == "gambrel":
        layers = _gambrel_profile(abs(d_or_dz), hs, base_y, wg.eave_flare)
    else:
        layers = _swept_profile(abs(d_or_dz), hs, base_y, wg.eave_flare)
    return layers[0][0] if layers else base_y


# ---------------------------------------------------------------------------
# Main Builder Engine
# ---------------------------------------------------------------------------

def _auto_trim_ends(wings: Sequence[WingSpec], idx: int) -> Set[str]:
    """Automatically detects which gable ends of wing[idx] are exposed (not meeting another same/taller wing)."""
    wg = wings[idx]
    if wg.trim_ends is not None:
        return set(wg.trim_ends)
    if wg.roof_style in ("hip", "spire"):
        return set()
    ends: Set[str] = set()
    if wg.ridge_axis == "x" or wg.roof_style == "saltbox":
        cz = wg.saltbox_ridge_z if (wg.roof_style == "saltbox" and wg.saltbox_ridge_z is not None) else (wg.z0 + wg.z1) // 2
        # Check west end (x = wg.x0 - 1, cz) and east end (x = wg.x1 + 1, cz)
        w_blocked = any(
            j != idx and o.stories >= wg.stories and o.x0 <= wg.x0 - 1 <= o.x1 and o.z0 <= cz <= o.z1
            for j, o in enumerate(wings)
        )
        e_blocked = any(
            j != idx and o.stories >= wg.stories and o.x0 <= wg.x1 + 1 <= o.x1 and o.z0 <= cz <= o.z1
            for j, o in enumerate(wings)
        )
        # Also check if ridge T-terminates INSIDE a taller/equal cross wing at wg.x0 or wg.x1
        w_inside = any(
            j != idx and o.stories >= wg.stories and o.x0 < wg.x0 <= o.x1 and o.z0 <= cz <= o.z1
            for j, o in enumerate(wings)
        )
        e_inside = any(
            j != idx and o.stories >= wg.stories and o.x0 <= wg.x1 < o.x1 and o.z0 <= cz <= o.z1
            for j, o in enumerate(wings)
        )
        if not (w_blocked or w_inside):
            ends.add("west")
        if not (e_blocked or e_inside):
            ends.add("east")
    else:
        cx = (wg.x0 + wg.x1) // 2
        n_blocked = any(
            j != idx and o.stories >= wg.stories and o.z0 <= wg.z0 - 1 <= o.z1 and o.x0 <= cx <= o.x1
            for j, o in enumerate(wings)
        )
        s_blocked = any(
            j != idx and o.stories >= wg.stories and o.z0 <= wg.z1 + 1 <= o.z1 and o.x0 <= cx <= o.x1
            for j, o in enumerate(wings)
        )
        n_inside = any(
            j != idx and o.stories >= wg.stories and o.z0 < wg.z0 <= o.z1 and o.x0 <= cx <= o.x1
            for j, o in enumerate(wings)
        )
        s_inside = any(
            j != idx and o.stories >= wg.stories and o.z0 <= wg.z1 < o.z1 and o.x0 <= cx <= o.x1
            for j, o in enumerate(wings)
        )
        if not (n_blocked or n_inside):
            ends.add("north")
        if not (s_blocked or s_inside):
            ends.add("south")
    return ends


def build_house_from_spec(spec: HouseSpec) -> Tuple[VoxelWorld, Dict[str, Any]]:
    """Builds a complete standalone medieval slate house from a HouseSpec."""
    w = VoxelWorld(bounds_x=(-20, 20), bounds_y=(0, 32), bounds_z=(-20, 20))
    pal = PaletteSampler(spec.seed)

    u1, w1, i1, f1 = _story_sets(spec.wings, 1)
    has_story2 = any(wg.stories >= 2 for wg in spec.wings)
    u2, w2, i2, f2 = _story_sets(spec.wings, 2) if has_story2 else (set(), set(), set(), {})

    wing_infos = [_wing_roof_info(wg) for wg in spec.wings]
    wing_trims = [_auto_trim_ends(spec.wings, i) for i in range(len(spec.wings))]
    max_roof_y = max(info["peak_y"] for info in wing_infos)

    # Track exterior window normals & doors for the strict validator
    window_normals: Dict[Tuple[int, int, int], Tuple[int, int]] = {}
    door_cells: Set[Tuple[int, int]] = {(d.x, d.z) for d in spec.doors}

    # Precompute reserved wall & frame cells (chimneys, oriels, lean-tos, balcony doors, porches)
    chimney_wall_cells: Set[Tuple[int, int]] = set()
    chimney_frame_cells: Set[Tuple[int, int]] = set()
    for ch in spec.chimneys:
        dx, dz = DIR_VEC[ch.out_dir]
        tx, tz = (0, 1) if dx != 0 else (1, 0)
        for s in (-1, 0, 1):
            chimney_wall_cells.add((ch.wx + tx * s, ch.wz + tz * s))
            chimney_frame_cells.add((ch.wx + dx + tx * s, ch.wz + dz + tz * s))

    oriel_upper_wall: Set[Tuple[int, int]] = set()
    oriel_upper_frame: Set[Tuple[int, int]] = set()
    for ori in spec.oriels:
        dx, dz = DIR_VEC[ori.out_dir]
        tx, tz = (0, 1) if dx != 0 else (1, 0)
        hw = ori.width // 2
        for s in range(-hw, hw + 1):
            oriel_upper_wall.add((ori.cx + tx * s, ori.cz + tz * s))
            oriel_upper_frame.add((ori.cx + dx + tx * s, ori.cz + dz + tz * s))

    leanto_ground_frame: Set[Tuple[int, int]] = set()
    for lt in spec.leantos:
        for x in range(lt.x0, lt.x1 + 1):
            for z in range(lt.z0, lt.z1 + 1):
                leanto_ground_frame.add((x, z))

    porch_area: Set[Tuple[int, int]] = set()
    balcony_doors_upper: Set[Tuple[int, int]] = set()
    for pr in spec.porches:
        for x in range(pr.x0, pr.x1 + 1):
            for z in range(pr.z0, pr.z1 + 1):
                porch_area.add((x, z))
        if pr.upper_balcony and pr.balcony_door:
            balcony_doors_upper.add((pr.balcony_door[0], pr.balcony_door[1]))

    # Reserve interior stair footprint so no window is ever placed directly behind rising steps
    stair_reserved_xz: Set[Tuple[int, int]] = set()
    if has_story2 and spec.stair is not None:
        st = spec.stair
        for step in range(5):
            stair_reserved_xz.add((st.x0 + st.dx * step, st.z0 + st.dz * step))
        stair_reserved_xz.add((st.x0 - st.dx, st.z0 - st.dz))

    # For split-height houses: any F2 cell inside U1 sits above Wing B's 1-story interior/roof
    split_overlap_f2: Set[Tuple[int, int]] = {p for p in f2 if p in u1}

    # Helper to determine ground wall style for any (x, z)
    def ground_wall_style_at(x: int, z: int) -> str:
        # Prefer 2-story wing style if cell belongs to a 2-story wing
        for wg in spec.wings:
            if wg.stories >= 2 and wg.x0 <= x <= wg.x1 and wg.z0 <= z <= wg.z1:
                return "stone_full"
        for wg in spec.wings:
            if wg.x0 <= x <= wg.x1 and wg.z0 <= z <= wg.z1:
                if wg.wall_style == "auto":
                    return "half_plaster"
                return wg.wall_style
        return "stone_full"

    # =======================================================================
    # ZONE 1: Grounded Masonry Foundation (y=0) & Interior Plank Floors
    # =======================================================================
    Z1 = "01_Foundation_And_Floors"
    for x, z in u1:
        w.set(x, 0, z, "cobblestone", Z1)
    for x, z in f1:
        w.set(x, 0, z, "cobblestone", Z1)
    if spec.courtyard_floor:
        cx0, cx1, cz0, cz1 = spec.courtyard_floor
        for x in range(cx0, cx1 + 1):
            for z in range(cz0, cz1 + 1):
                w.set(x, 0, z, "cobblestone", Z1)
                w.set(x, 1, z, "stone_bricks" if (x in (cx0, cx1) or z in (cz0, cz1)) else "andesite", Z1)

    # Interior Floor 1 (y=1)
    for x, z in i1:
        is_border = any((x + dx, z + dz) in w1 for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        w.set(x, 1, z, "dark_oak_planks" if is_border else "spruce_planks", Z1)
        w.interior_floor_pts.add((x, 1, z))

    # Interior Floor 2 (y=6) for 2-story wings
    if has_story2:
        for x, z in i2:
            is_border = any((x + dx, z + dz) in w2 for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            w.set(x, 6, z, "spruce_planks" if is_border else "oak_planks", Z1)
            w.interior_floor_pts.add((x, 6, z))
        # Attic floor deck at y=11
        for x, z in i2:
            w.set(x, 11, z, "spruce_planks", Z1)
    else:
        # 1-story loft/ceiling deck (optional open rafters or clean spruce ceiling beams)
        for x, z in i1:
            # Leave attic open with dark-oak rafters for cozy vaulted 1-story ceilings!
            pass

    # =======================================================================
    # ZONE 2: Ground Walls, Modular Pillars, Buttresses, Windows & y=6 Belt
    # =======================================================================
    Z2 = "02_Stone_Base_And_Pillars"

    # Recessed ground walls (y=1..6 so wall runs solidly through y=6 floor/tie-beam level!)
    for x, z in w1:
        st = ground_wall_style_at(x, z)
        for y in range(1, 7):
            if y == 6:
                blk = "dark_oak_planks"
            elif st == "stone_full" or st == "stone_cottage":
                blk = pal.stone_wall(x, y, z)
            elif st == "timber_cottage":
                blk = pal.stone_wall(x, y, z) if y == 1 else pal.plaster(x, y, z)
            else:  # "half_plaster"
                blk = pal.stone_wall(x, y, z) if y <= 2 else pal.plaster(x, y, z)
            w.set(x, y, z, blk, Z2)

    # Extract straight exterior ground wall segments
    segs_g = _extract_wall_segments(u1, w1)
    ground_pillar_coords: Set[Tuple[int, int]] = set()
    ground_window_specs: List[Tuple[int, int, str, bool, bool, bool]] = []  # (x, z, out_dir, sh_l, sh_r, fbox)
    ground_corbels: List[Tuple[int, int, str]] = []

    for out_dir, fixed, u_start, u_end in segs_g:
        dx, dz = DIR_VEC[out_dir]
        _, _, wall_axis, left_dir, right_dir = DIR_TANGENT[out_dir]

        # Collect doors and blocked u-coords along this segment
        seg_doors: Set[int] = set()
        seg_blocked: Set[int] = set()
        for u in range(u_start - 1, u_end + 2):
            wx, wz = _seg_to_xz(out_dir, fixed, u, 0)
            fx, fz = _seg_to_xz(out_dir, fixed, u, 1)
            if (wx, wz) in door_cells:
                seg_doors.add(u)
            if (fx, fz) in chimney_frame_cells or (fx, fz) in u1:
                seg_blocked.add(u)

        pillars_u = _choose_bay_pillars(u_start, u_end, seg_doors, seg_blocked, True, True)
        for pu in pillars_u:
            fx, fz = _seg_to_xz(out_dir, fixed, pu, 1)
            if (fx, fz) in f1 and (fx, fz) not in chimney_frame_cells:
                ground_pillar_coords.add((fx, fz))

        # Place centered windows & bay-corner corbels in every clear bay between pillars
        for a, b in zip(pillars_u, pillars_u[1:]):
            bay_us = list(range(a + 1, b))
            if not bay_us:
                continue
            # Skip bays containing a door, chimney, or lean-to
            if any(u in seg_doors for u in bay_us):
                continue
            if any(_seg_to_xz(out_dir, fixed, u, 1) in chimney_frame_cells for u in bay_us):
                continue
            if any(_seg_to_xz(out_dir, fixed, u, 1) in leanto_ground_frame for u in bay_us):
                continue
            # Skip bays where any cell is outside the actual wall segment
            if any(u < u_start or u > u_end for u in bay_us):
                continue

            # Bay corner corbels at y=5 (only in bay corners, never over centered glass!)
            if len(bay_us) >= 3:
                c_left = _seg_to_xz(out_dir, fixed, a + 1, 1)
                c_right = _seg_to_xz(out_dir, fixed, b - 1, 1)
                if c_left in f1 and c_left not in chimney_frame_cells:
                    ground_corbels.append((c_left[0], c_left[1], left_dir))
                if c_right in f1 and c_right not in chimney_frame_cells:
                    ground_corbels.append((c_right[0], c_right[1], right_dir))

            # Centered 1x2 window if bay_width >= 3
            if len(bay_us) >= 3:
                mid = (a + b) // 2
                wx, wz = _seg_to_xz(out_dir, fixed, mid, 0)
                fx, fz = _seg_to_xz(out_dir, fixed, mid, 1)
                # Ensure inside cell is actually in interior i1 (not a solid corner or staircase!)
                in_x, in_z = wx - dx, wz - dz
                if (in_x, in_z) not in i1 or (in_x, in_z) in stair_reserved_xz:
                    continue
                # Ensure outside cell is not in u1 or blocked by porch post/chimney
                if (fx, fz) in u1 or (fx, fz) in chimney_frame_cells:
                    continue
                sh_l = (mid - 1) > a and (_seg_to_xz(out_dir, fixed, mid - 1, 1) not in u1)
                sh_r = (mid + 1) < b and (_seg_to_xz(out_dir, fixed, mid + 1, 1) not in u1)
                # 1-story cottages get charming ground flower boxes on select non-porch windows!
                in_porch = (fx, fz) in porch_area or (_seg_to_xz(out_dir, fixed, mid, 2) in porch_area)
                fbox = (not has_story2) and (not in_porch) and ((wx + wz) % 2 == 0) and (
                    _seg_to_xz(out_dir, fixed, mid, 2) not in u1
                )
                ground_window_specs.append((wx, wz, out_dir, sh_l, sh_r, fbox))

    # Build ground pillars on F1
    for px, pz in sorted(ground_pillar_coords):
        st = "stone_full"
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (-1, -1), (1, -1), (-1, 1)):
            if (px + dx, pz + dz) in w1:
                st = ground_wall_style_at(px + dx, pz + dz)
                break
        if st == "half_plaster" or st == "timber_cottage":
            w.set(px, 1, pz, "chiseled_stone_bricks", Z2)
            w.set(px, 2, pz, "stone_bricks", Z2)
            w.log(px, 3, pz, "dark_oak", axis="y", zone=Z2)
            w.log(px, 4, pz, "dark_oak", axis="y", zone=Z2)
            w.log(px, 5, pz, "dark_oak", axis="y", zone=Z2)
        else:
            w.set(px, 1, pz, "chiseled_stone_bricks", Z2)
            w.set(px, 2, pz, "stone_bricks", Z2)
            w.set(px, 3, pz, "dark_oak_log[axis=y]" if ((px + pz) % 2 == 0) else "stone_bricks", Z2)
            w.set(px, 4, pz, "dark_oak_log[axis=y]", Z2)
            w.set(px, 5, pz, "polished_andesite", Z2)

    # Horizontal stone plinth skirt along y=1 outer perimeter (doesn't overwrite pillars)
    for (fx, fz) in f1:
        if (fx, fz) in chimney_frame_cells:
            continue
        w.slab(fx, 1, fz, "stone_brick", stype="top", zone=Z2, overwrite=False)

    # Convex outer corner buttresses (only where completely clear of porches, chimneys, lean-tos, doors, courtyard!)
    for (fx, fz) in sorted(f1):
        if (fx, fz) not in ground_pillar_coords:
            continue
        if (fx, fz) in porch_area or (fx, fz) in chimney_frame_cells or (fx, fz) in leanto_ground_frame:
            continue
        # Convex outer corner of F1 has exactly ONE 8-neighbor in U1 (the diagonal wall corner!)
        u1_diag = [(fx + dx, fz + dz) for dx in (-1, 1) for dz in (-1, 1) if (fx + dx, fz + dz) in u1]
        u1_card = [(fx + dx, fz + dz) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)) if (fx + dx, fz + dz) in u1]
        if len(u1_diag) == 1 and len(u1_card) == 0:
            ux, uz = u1_diag[0]
            out_x = fx - ux  # +1 or -1
            out_z = fz - uz  # +1 or -1
            # Place neat stone stair flares on the two outward cardinal sides if clear
            for (bx, bz, in_face) in [
                (fx + out_x, fz, "west" if out_x > 0 else "east"),
                (fx, fz + out_z, "north" if out_z > 0 else "south"),
            ]:
                if (bx, bz) in u1 or (bx, bz) in f1 or (bx, bz) in porch_area or (bx, bz) in leanto_ground_frame:
                    continue
                if any(abs(bx - ch.wx) <= 2 and abs(bz - ch.wz) <= 2 for ch in spec.chimneys):
                    continue
                if any(abs(bx - d.x) <= 2 and abs(bz - d.z) <= 2 for d in spec.doors):
                    continue
                if spec.courtyard_floor:
                    cx0, cx1, cz0, cz1 = spec.courtyard_floor
                    if cx0 - 1 <= bx <= cx1 + 1 and cz0 - 1 <= bz <= cz1 + 1:
                        continue
                w.set(bx, 0, bz, "cobblestone", Z1)
                w.stair(bx, 1, bz, "stone_brick", facing=in_face, half="bottom", zone=Z2)
                # Tall wall cap only on the N/S buttress face for signature medieval buttress rhythm
                if bx == fx:
                    w.set(bx, 2, bz, "stone_brick_wall", Z2)
                    w.slab(bx, 3, bz, "stone_brick", stype="bottom", zone=Z2)

    # Ground frieze corbels at y=5
    for cx, cz, facing in ground_corbels:
        if (cx, cz) not in ground_pillar_coords:
            w.stair(cx, 5, cz, "spruce", facing=facing, half="top", zone=Z2, overwrite=False)

    # Continuous unbroken dark-oak girder belt at y=6 around ENTIRE F1 perimeter
    # (For saltbox North low rear eave, tuck girder cleanly at y=5 so catslide slope flows uninterrupted!)
    saltbox_north_z = {wg.z0 - 1 for wg in spec.wings if wg.roof_style == "saltbox"}
    for (fx, fz), axis in f1.items():
        if fz in saltbox_north_z:
            w.log(fx, 5, fz, "dark_oak", axis=axis, zone=Z2)
        else:
            w.log(fx, 6, fz, "dark_oak", axis=axis, zone=Z2)

    # Ground windows (y=3..4)
    for wx, wz, out_dir, sh_l, sh_r, fbox in ground_window_specs:
        ox, oz = DIR_VEC[out_dir]
        tx, tz, _, left_face, right_face = DIR_TANGENT[out_dir]
        for wy in (3, 4):
            w.set(wx, wy, wz, "yellow_stained_glass_pane", Z2)
            window_normals[(wx, wy, wz)] = (ox, oz)
        # Sill & lintel on F1
        if fbox:
            # Grounded 1-story flower box resting on solid y=1 stone plinth block!
            w.set(wx + ox, 1, wz + oz, "stone_bricks", Z2)
            w.set(wx + ox, 2, wz + oz, "dirt", Z2)
            flower = "poppy" if ((wx + wz) % 2 == 0) else "cornflower"
            w.set(wx + ox, 3, wz + oz, flower, Z2)
            w.trapdoor(wx + 2 * ox, 2, wz + 2 * oz, "spruce", facing=out_dir, half="bottom", open_=True, zone=Z2)
            if sh_l and w.get(wx + ox - tx, 2, wz + oz - tz) is None:
                w.trapdoor(wx + ox - tx, 2, wz + oz - tz, "spruce", facing=left_face, half="bottom", open_=True, zone=Z2)
            if sh_r and w.get(wx + ox + tx, 2, wz + oz + tz) is None:
                w.trapdoor(wx + ox + tx, 2, wz + oz + tz, "spruce", facing=right_face, half="bottom", open_=True, zone=Z2)
        else:
            w.slab(wx + ox, 2, wz + oz, "stone_brick", stype="top", zone=Z2)
        w.slab(wx + ox, 5, wz + oz, "stone_brick", stype="top", zone=Z2)
        if sh_l:
            for wy in (3, 4):
                w.trapdoor(wx + ox - tx, wy, wz + oz - tz, "spruce", facing=out_dir, half="bottom", open_=True, zone=Z2, overwrite=False)
        if sh_r:
            for wy in (3, 4):
                w.trapdoor(wx + ox + tx, wy, wz + oz + tz, "spruce", facing=out_dir, half="bottom", open_=True, zone=Z2, overwrite=False)

    # =======================================================================
    # ZONE 3: Upper Half-Timber Story (y=7..11), Oriel Bays & Gable Triangles
    # =======================================================================
    Z3 = "03_Upper_Timber_And_Jetty"

    if has_story2:
        # Recessed cream plaster walls (y=7..10 at W2, plus y=11 dark-oak wall plate tying attic deck solidly!)
        for x, z in w2:
            for y in range(7, 11):
                w.set(x, y, z, pal.plaster(x, y, z), Z3)
            w.set(x, 11, z, "dark_oak_planks", Z3)

        # Ensure continuous y=6 dark-oak base under W2 even along split-height interior walls
        for x, z in w2:
            if (x, z) not in w1:
                w.log(x, 6, z, "dark_oak", axis="x", zone=Z3)

        segs_u = _extract_wall_segments(u2, w2)
        upper_pillar_coords: Set[Tuple[int, int]] = set()
        upper_window_specs: List[Tuple[int, int, str, bool, bool, bool]] = []
        upper_corbels: List[Tuple[int, int, str]] = []

        for out_dir, fixed, u_start, u_end in segs_u:
            dx, dz = DIR_VEC[out_dir]
            _, _, wall_axis, left_dir, right_dir = DIR_TANGENT[out_dir]

            seg_doors_u: Set[int] = set()
            seg_blocked_u: Set[int] = set()
            for u in range(u_start - 1, u_end + 2):
                wx, wz = _seg_to_xz(out_dir, fixed, u, 0)
                fx, fz = _seg_to_xz(out_dir, fixed, u, 1)
                if (wx, wz) in balcony_doors_upper:
                    seg_doors_u.add(u)
                if (
                    (fx, fz) in chimney_frame_cells
                    or (fx, fz) in oriel_upper_frame
                    or (fx, fz) in u2
                    or (fx, fz) in split_overlap_f2
                ):
                    seg_blocked_u.add(u)

            pillars_u = _choose_bay_pillars(u_start, u_end, seg_doors_u, seg_blocked_u, True, True)
            for pu in pillars_u:
                fx, fz = _seg_to_xz(out_dir, fixed, pu, 1)
                if (fx, fz) in f2 and (fx, fz) not in chimney_frame_cells and (fx, fz) not in oriel_upper_frame and (fx, fz) not in split_overlap_f2:
                    upper_pillar_coords.add((fx, fz))

            for a, b in zip(pillars_u, pillars_u[1:]):
                bay_us = list(range(a + 1, b))
                if not bay_us:
                    continue
                if any(u in seg_doors_u for u in bay_us):
                    continue
                if any(u < u_start or u > u_end for u in bay_us):
                    continue
                if any(_seg_to_xz(out_dir, fixed, u, 1) in chimney_frame_cells for u in bay_us):
                    continue
                if any(_seg_to_xz(out_dir, fixed, u, 1) in oriel_upper_frame for u in bay_us):
                    continue
                if any(_seg_to_xz(out_dir, fixed, u, 1) in split_overlap_f2 for u in bay_us):
                    continue

                if len(bay_us) >= 3:
                    c_left = _seg_to_xz(out_dir, fixed, a + 1, 1)
                    c_right = _seg_to_xz(out_dir, fixed, b - 1, 1)
                    if c_left in f2:
                        upper_corbels.append((c_left[0], c_left[1], left_dir))
                    if c_right in f2:
                        upper_corbels.append((c_right[0], c_right[1], right_dir))

                    mid = (a + b) // 2
                    wx, wz = _seg_to_xz(out_dir, fixed, mid, 0)
                    fx, fz = _seg_to_xz(out_dir, fixed, mid, 1)
                    in_x, in_z = wx - dx, wz - dz
                    if (in_x, in_z) not in i2 or (in_x, in_z) in stair_reserved_xz or (fx, fz) in u2:
                        continue
                    sh_l = (mid - 1) > a and (_seg_to_xz(out_dir, fixed, mid - 1, 1) not in u2)
                    sh_r = (mid + 1) < b and (_seg_to_xz(out_dir, fixed, mid + 1, 1) not in u2)
                    # Check if cell 2 blocks out is clear for flower box front trapdoor
                    f2_out = _seg_to_xz(out_dir, fixed, mid, 2)
                    can_fbox = (f2_out not in u2) and (f2_out not in f2) and (f2_out not in u1) and ((wx + wz) % 2 == 0)
                    upper_window_specs.append((wx, wz, out_dir, sh_l, sh_r, can_fbox))

        # Upper dark-oak vertical posts (y=7..10 on F2)
        for px, pz in sorted(upper_pillar_coords):
            for y in range(7, 11):
                w.log(px, y, pz, "dark_oak", axis="y", zone=Z3)

        # Continuous unbroken dark-oak wall-plate belt at y=11 around F2 (skipping split_overlap where lower roof meets)
        for (fx, fz), axis in f2.items():
            if (fx, fz) not in split_overlap_f2:
                w.log(fx, 11, fz, "dark_oak", axis=axis, zone=Z3)

        # Upper knee-brace frieze at y=10
        for bx, bz, facing in upper_corbels:
            if (bx, bz) not in upper_pillar_coords and (bx, bz) not in oriel_upper_frame and (bx, bz) not in chimney_frame_cells:
                w.stair(bx, 10, bz, "dark_oak", facing=facing, half="top", zone=Z3, overwrite=False)

        # Upper windows (y=8..9) with flower boxes/sills at y=7 resting on unbroken y=6 girder!
        for wx, wz, out_dir, sh_l, sh_r, fbox in upper_window_specs:
            ox, oz = DIR_VEC[out_dir]
            in_dir = DIR_OPP[out_dir]
            tx, tz, _, left_face, right_face = DIR_TANGENT[out_dir]
            w.set(wx, 8, wz, "yellow_stained_glass_pane", Z3)
            w.set(wx, 9, wz, "white_stained_glass_pane", Z3)
            window_normals[(wx, 8, wz)] = (ox, oz)
            window_normals[(wx, 9, wz)] = (ox, oz)
            if fbox and w.get(wx + ox, 6, wz + oz) is not None:
                w.set(wx + ox, 7, wz + oz, "dirt", Z3)
                flower = "poppy" if ((wx + wz) % 2 == 0) else "cornflower"
                w.set(wx + ox, 8, wz + oz, flower, Z3)
                w.trapdoor(wx + 2 * ox, 7, wz + 2 * oz, "spruce", facing=out_dir, half="bottom", open_=True, zone=Z3)
                if sh_l and w.get(wx + ox - tx, 7, wz + oz - tz) is None:
                    w.trapdoor(wx + ox - tx, 7, wz + oz - tz, "spruce", facing=left_face, half="bottom", open_=True, zone=Z3)
                if sh_r and w.get(wx + ox + tx, 7, wz + oz + tz) is None:
                    w.trapdoor(wx + ox + tx, 7, wz + oz + tz, "spruce", facing=right_face, half="bottom", open_=True, zone=Z3)
            else:
                w.stair(wx + ox, 7, wz + oz, "spruce", facing=in_dir, half="top", zone=Z3)
            w.slab(wx + ox, 10, wz + oz, "spruce", stype="bottom", zone=Z3)
            if sh_l:
                for wy in (8, 9):
                    w.trapdoor(wx + ox - tx, wy, wz + oz - tz, "spruce", facing=out_dir, half="bottom", open_=True, zone=Z3, overwrite=False)
            if sh_r:
                for wy in (8, 9):
                    w.trapdoor(wx + ox + tx, wy, wz + oz + tz, "spruce", facing=out_dir, half="bottom", open_=True, zone=Z3, overwrite=False)

        # Cantilevered Oriel Bay Windows
        for ori in spec.oriels:
            _build_oriel_bay(w, ori, window_normals)

        # Extra-height turret upper belfry / lantern tier (when wg.extra_height > 0, e.g. #17 spire turret!)
        for wg in spec.wings:
            if wg.extra_height <= 0:
                continue
            top_wall_y = 11 + wg.extra_height
            cx = (wg.x0 + wg.x1) // 2
            cz = (wg.z0 + wg.z1) // 2
            # Plaster turret shaft walls + dark-oak corner posts + upper wall plate
            for x in range(wg.x0, wg.x1 + 1):
                for z in range(wg.z0, wg.z1 + 1):
                    if x in (wg.x0, wg.x1) or z in (wg.z0, wg.z1):
                        for y in range(11, top_wall_y):
                            w.set(x, y, z, pal.plaster(x, y, z), Z3)
                        w.set(x, top_wall_y, z, "dark_oak_planks", Z3)
            # Outer proud dark-oak corner posts & upper wall plate ring at top_wall_y (only outside other wings' interiors!)
            for x in range(wg.x0 - 1, wg.x1 + 2):
                for z in range(wg.z0 - 1, wg.z1 + 2):
                    if (x in (wg.x0 - 1, wg.x1 + 1) or z in (wg.z0 - 1, wg.z1 + 1)) and (x, z) not in i2:
                        axis = "x" if z in (wg.z0 - 1, wg.z1 + 1) else "z"
                        w.log(x, top_wall_y, z, "dark_oak", axis=axis, zone=Z3)
            for px in (wg.x0 - 1, wg.x1 + 1):
                for pz in (wg.z0 - 1, wg.z1 + 1):
                    if (px, pz) not in i2:
                        for y in range(11, top_wall_y):
                            w.log(px, y, pz, "dark_oak", axis="y", zone=Z3)
            # Glowing belfry slit windows on exposed South & West faces of turret
            for wy in (12, 13):
                if wy < top_wall_y:
                    w.set(cx, wy, wg.z1, "yellow_stained_glass_pane", Z3)
                    window_normals[(cx, wy, wg.z1)] = (0, 1)
                    w.set(wg.x0, wy, cz, "yellow_stained_glass_pane", Z3)
                    window_normals[(wg.x0, wy, cz)] = (-1, 0)
            # Warm turret belfry lantern anchored inside top_wall_y deck
            for x in range(wg.x0 + 1, wg.x1):
                for z in range(wg.z0 + 1, wg.z1):
                    w.set(x, top_wall_y, z, "spruce_planks", Z3)
            w.lantern(cx, top_wall_y - 1, cz, hanging=True, zone=Z3)

    # Timber-Framed Gable Triangles (for BOTH 1-story and 2-story exposed gable ends!)
    for idx, wg in enumerate(spec.wings):
        if wg.roof_style in ("hip", "spire"):
            continue
        info = wing_infos[idx]
        trims = wing_trims[idx]
        base_y = info["base_y"]
        is_x = (wg.ridge_axis == "x" or wg.roof_style == "saltbox")

        for end in trims:
            if is_x:
                wall_u = wg.x0 if end == "west" else wg.x1
                out_d = -1 if end == "west" else 1
                frame_u = wall_u + out_d
                center = info["ridge_z"] if wg.roof_style == "saltbox" else info["center"]
                span_range = range(wg.z0, wg.z1 + 1)
                beam_axis = "z"
                out_dir = end
                in_dir = DIR_OPP[end]
            else:
                wall_u = wg.z0 if end == "north" else wg.z1
                out_d = -1 if end == "north" else 1
                frame_u = wall_u + out_d
                center = info["center"]
                span_range = range(wg.x0, wg.x1 + 1)
                beam_axis = "x"
                out_dir = end
                in_dir = DIR_OPP[end]

            def gpos(v: int, y: int, off: int = 0) -> Tuple[int, int, int]:
                if is_x:
                    return (wall_u + off * out_d, y, v)
                return (v, y, wall_u + off * out_d)

            # Check if a chimney runs up the center of this gable
            has_center_chimney = any(
                (gpos(center, base_y, 1)[0], gpos(center, base_y, 1)[2]) in chimney_frame_cells
                for _ in (0,)
            )

            for v in span_range:
                dv = v - center
                y_max = _gable_wall_max_y(wg, info, dv)
                # For jerkinhead, clip gable wall top beneath the half-hip
                if wg.roof_style == "jerkinhead":
                    y_max = min(y_max, _gable_wall_max_y(wg, info, max(abs(dv), 1)))
                for y in range(base_y + 1, y_max + 1):
                    px, py, pz = gpos(v, y, 0)
                    w.set(px, py, pz, pal.plaster(px, py, pz), Z3)

            # Horizontal dark-oak collar beams on proud gable frame (skip chimney flue!)
            for v in span_range:
                dv = abs(v - center)
                fx, _, fz = gpos(v, base_y + 1, 1)
                if (fx, fz) in chimney_frame_cells:
                    continue
                if _gable_wall_max_y(wg, info, v - center) >= base_y + 1:
                    w.log(fx, base_y + 1, fz, "dark_oak", axis=beam_axis, zone=Z3)
                if dv >= 1 and _gable_wall_max_y(wg, info, v - center) >= base_y + 4:
                    w.log(fx, base_y + 4, fz, "dark_oak", axis=beam_axis, zone=Z3)

            # Tall arched attic gable window (if wide enough, not blocked by chimney, and gable_windows=True)
            peak_wall_y = _gable_wall_max_y(wg, info, 0)
            if wg.gable_windows and not has_center_chimney and (peak_wall_y >= base_y + 5):
                win_h = 3 if peak_wall_y >= base_y + 6 else 2
                ox, oz = DIR_VEC[out_dir]
                for dy in range(win_h):
                    wy = base_y + 2 + dy
                    gx, gy, gz = gpos(center, wy, 0)
                    w.set(gx, gy, gz, "yellow_stained_glass_pane" if dy < win_h - 1 else "white_stained_glass_pane", Z3)
                    window_normals[(gx, gy, gz)] = (ox, oz)
                    # Clear outside frame block in front of glass
                    w.clear(*gpos(center, wy, 1))
                w.slab(*gpos(center, base_y + 1, 1), "stone_brick", stype="top", zone=Z3)
                if peak_wall_y >= base_y + 2 + win_h:
                    w.stair(*gpos(center, base_y + 2 + win_h, 1), "stone_brick", facing=in_dir, half="top", zone=Z3)
                # Flanking shutters
                for sv in (center - 1, center + 1):
                    for dy in range(min(2, win_h)):
                        sx, sy, sz = gpos(sv, base_y + 2 + dy, 1)
                        if (sx, sz) not in chimney_frame_cells:
                            w.trapdoor(sx, sy, sz, "spruce", facing=out_dir, half="bottom", open_=True, zone=Z3)
                # Vertical kingpost above window if room
                for ky in range(base_y + 3 + win_h, peak_wall_y + 1):
                    w.log(*gpos(center, ky, 1), "dark_oak", axis="y", zone=Z3)

    # =======================================================================
    # ZONE 4: Multi-Wing Concave Swept Slate Roof, Horns, Dormers & Rafters
    # =======================================================================
    Z4 = "04_Swept_Roof_And_Dormers"

    # Determine bounding box of all roof cells
    rx_min = min(wg.x0 for wg in spec.wings) - 7
    rx_max = max(wg.x1 for wg in spec.wings) + 7
    rz_min = min(wg.z0 for wg in spec.wings) - 7
    rz_max = max(wg.z1 for wg in spec.wings) + 7

    # Resolve best (highest) wing roof column at every (x, z) -> exact mitered valleys!
    roof_winner: Dict[Tuple[int, int], Tuple[int, int, int, str, bool, List[Tuple[int, str]]]] = {}
    for x in range(rx_min, rx_max + 1):
        for z in range(rz_min, rz_max + 1):
            best = None
            for idx, wg in enumerate(spec.wings):
                res = _eval_wing_roof_col(wg, wing_infos[idx], x, z, wing_trims[idx])
                if res is None:
                    continue
                top_y, d_eff, up_facing, is_trim, layers = res
                # Do NOT let a 1-story wing's roof extend inside a 2-story wing's walls (U2)
                if wg.stories == 1 and has_story2 and (x, z) in u2:
                    continue
                if best is None or (top_y, -d_eff) > (best[1], -best[2]):
                    best = (idx, top_y, d_eff, up_facing, is_trim, layers)
            if best is not None:
                roof_winner[(x, z)] = best

    # Place roof columns
    for (x, z), (idx, top_y, d_eff, up_facing, is_trim, layers) in roof_winner.items():
        wg = spec.wings[idx]
        base_y = wing_infos[idx]["base_y"]
        hs = wing_infos[idx]["half_span"]

        # Skip roof overhang trim that collides with chimney flue on same wing
        in_chimney = any(
            (x, z) in chimney_frame_cells and y >= base_y + 1
            for y, _ in layers
        )
        for y, kind in layers:
            if kind == "full_inner":
                w.set(x, y, z, "dark_oak_planks" if is_trim else pal.roof(x, y, z), Z4)
            elif kind == "full":
                w.set(x, y, z, pal.trim(x, y, z) if is_trim else pal.roof(x, y, z), Z4)
            elif kind == "slab_top":
                w.slab(x, y, z, "stone_brick" if is_trim else "deepslate_tile", stype="top", zone=Z4)
            elif kind == "slab_bottom":
                w.slab(x, y, z, "stone_brick" if is_trim else "deepslate_tile", stype="bottom", zone=Z4)
            elif kind == "wall_finial":
                w.set(x, y, z, "stone_brick_wall", Z4)
            elif kind == "stair_in":
                if d_eff == 0:
                    w.set(x, y, z, pal.trim(x, y, z) if is_trim else pal.roof(x, y, z), Z4)
                else:
                    base = "stone_brick" if is_trim else pal.roof_stair(x, y, z)
                    w.stair(x, y, z, base, facing=up_facing, half="bottom", zone=Z4)

        # Underside stone corbels along pale-stone bargeboard overhangs
        if is_trim and not in_chimney and wg.roof_style in ("swept", "gambrel", "saltbox"):
            is_x = (wg.ridge_axis == "x" or wg.roof_style == "saltbox")
            if d_eff in (hs + 1, max(1, hs - 1)):
                if is_x:
                    in_dir = "east" if x < (wg.x0 + wg.x1) // 2 else "west"
                else:
                    in_dir = "south" if z < (wg.z0 + wg.z1) // 2 else "north"
                y_corb = layers[0][0] - 1
                if y_corb >= base_y and w.get(x, y_corb, z) is None:
                    w.stair(x, y_corb, z, "stone_brick", facing=in_dir, half="top", zone=Z4)

        # Eave soffit brackets under flared outer eaves (d_eff == hs + 2)
        if d_eff == hs + 2 and not is_trim and wg.roof_style in ("swept", "gambrel", "jerkinhead", "hip"):
            if (x + z) % 2 == 0 and w.get(x, base_y, z) is None:
                # Only place if adjacent inward block at base_y is solid (e.g. wall plate)
                ix, iz = DIR_VEC[up_facing]
                if w.get(x + ix, base_y, z + iz) is not None:
                    w.stair(x, base_y, z, "dark_oak", facing=up_facing, half="top", zone=Z4)

    # Smooth ridge crest accents & matching upturned pale-stone gable horn finials
    for idx, wg in enumerate(spec.wings):
        info = wing_infos[idx]
        trims = wing_trims[idx]
        peak_y = info["peak_y"]

        if wg.roof_style == "hip":
            # Hip roof gets 2 subtle stone-brick pinnacle caps at ridge ends
            cx, cz, hx, hz = info["cx"], info["cz"], info["hx"], info["hz"]
            hs = min(hx, hz)
            rx_r = max(0, hx - hs)
            rz_r = max(0, hz - hs)
            for px, pz in {(cx - rx_r, cz - rz_r), (cx + rx_r, cz + rz_r)}:
                w.set(px, peak_y, pz, "stone_bricks", Z4)
                w.set(px, peak_y + 1, pz, "stone_brick_wall", Z4)
            continue

        if wg.roof_style == "spire":
            continue

        is_x = (wg.ridge_axis == "x" or wg.roof_style == "saltbox")
        center = info["ridge_z"] if wg.roof_style == "saltbox" else info["center"]

        # Flush stone ridge accents every 4 blocks (no jagged teeth!)
        if is_x:
            for rx in range(wg.x0 + 1, wg.x1, 4):
                if roof_winner.get((rx, center), (None,))[0] == idx:
                    w.slab(rx, peak_y, center, "stone_brick", stype="bottom", zone=Z4)
        else:
            for rz in range(wg.z0 + 1, wg.z1, 4):
                if roof_winner.get((center, rz), (None,))[0] == idx:
                    w.slab(center, peak_y, rz, "stone_brick", stype="bottom", zone=Z4)

        # Upturned pale-stone gable horn finials (skipped on jerkinhead clipped ends & chimney ends!)
        if wg.roof_style in ("swept", "gambrel", "saltbox"):
            for end in trims:
                if is_x:
                    ex = (wg.x0 - 2) if end == "west" else (wg.x1 + 2)
                    ez = center
                    ox, oz = (-1, 0) if end == "west" else (1, 0)
                    in_dir = "east" if end == "west" else "west"
                else:
                    ex = center
                    ez = (wg.z0 - 2) if end == "north" else (wg.z1 + 2)
                    ox, oz = (0, -1) if end == "north" else (0, 1)
                    in_dir = "south" if end == "north" else "north"
                # Skip horn if a chimney runs directly at this gable peak
                if any(abs(ex - ch.wx) <= 2 and abs(ez - ch.wz) <= 2 for ch in spec.chimneys):
                    continue
                if roof_winner.get((ex, ez), (None,))[0] != idx:
                    continue
                w.set(ex, peak_y, ez, "stone_bricks", Z4)
                w.stair(ex + ox, peak_y, ez + oz, "stone_brick", facing=in_dir, half="top", zone=Z4)
                w.set(ex + ox, peak_y + 1, ez + oz, "stone_brick_wall", Z4)
                w.set(ex, peak_y + 1, ez, "polished_andesite", Z4)
                w.set(ex, peak_y + 2, ez, "stone_brick_wall", Z4)

    # Physically Anchored Swept Gable Dormers
    for dorm in spec.dormers:
        _build_dormer(w, spec.wings[dorm.wing_idx], wing_infos[dorm.wing_idx], dorm, pal, window_normals)

    # Exposed dark-oak attic collar beams (strictly inside d <= 1, anchored into ridge rafters!)
    for idx, wg in enumerate(spec.wings):
        if wg.roof_style in ("spire", "hip"):
            continue
        info = wing_infos[idx]
        base_y = info["base_y"]
        hs = info["half_span"]
        if hs < 2:
            continue
        # Anchor collar beam cleanly at the d=1 roof underside so kingpost connects straight into ridge!
        prof_d1 = (
            _gambrel_profile(1, hs, base_y, wg.eave_flare)
            if wg.roof_style == "gambrel"
            else _swept_profile(1, hs, base_y, wg.eave_flare)
        )
        collar_y = (prof_d1[0][0] - 1) if prof_d1 else (base_y + 4)
        is_x = (wg.ridge_axis == "x" or wg.roof_style == "saltbox")
        center = info["ridge_z"] if wg.roof_style == "saltbox" else info["center"]
        if is_x:
            for tx in range(wg.x0 + 2, wg.x1 - 1, 4):
                # Only place truss if kingpost reaches solid ridge roof directly above
                if any(w.get(tx, ky, center) is not None for ky in range(collar_y + 1, info["peak_y"] + 1)):
                    for tz in (center - 1, center, center + 1):
                        if w.get(tx, collar_y, tz) is None:
                            w.log(tx, collar_y, tz, "dark_oak", axis="z", zone=Z4)
                    for ky in range(collar_y + 1, info["peak_y"]):
                        if w.get(tx, ky, center) is not None:
                            break
                        w.log(tx, ky, center, "dark_oak", axis="y", zone=Z4)
        else:
            for tz in range(wg.z0 + 2, wg.z1 - 1, 4):
                if any(w.get(center, ky, tz) is not None for ky in range(collar_y + 1, info["peak_y"] + 1)):
                    for tx in (center - 1, center, center + 1):
                        if w.get(tx, collar_y, tz) is None:
                            w.log(tx, collar_y, tz, "dark_oak", axis="x", zone=Z4)
                    for ky in range(collar_y + 1, info["peak_y"]):
                        if w.get(center, ky, tz) is not None:
                            break
                        w.log(center, ky, tz, "dark_oak", axis="y", zone=Z4)

    # =======================================================================
    # ZONE 5: Porches, Porticos, Stoops, Balconies, Doors, Chimneys & Lean-Tos
    # =======================================================================
    Z5 = "05_Porches_And_Chimneys"

    for pr in spec.porches:
        _build_porch(w, pr, u1, f1, has_story2, pal, window_normals)

    for dr in spec.doors:
        _build_door_and_stoop(w, dr, pal)

    for ch in spec.chimneys:
        _build_chimney(w, ch, max_roof_y, pal)

    for lt in spec.leantos:
        _build_leanto(w, lt, pal)

    # =======================================================================
    # ZONE 6: Interior Staircase (2-Story), Beams & Warm Lighting
    # =======================================================================
    Z6 = "06_Interior_Stairs_And_Lighting"

    # Ground ceiling beams at y=5 (skipping stairwell opening!)
    stair_clearance_xz: Set[Tuple[int, int]] = set()
    if has_story2 and spec.stair is not None:
        st = spec.stair
        for step in range(5):
            sx = st.x0 + st.dx * step
            sz = st.z0 + st.dz * step
            stair_clearance_xz.add((sx, sz))
            # Also clear 1 block before bottom step for clean entry
        stair_clearance_xz.add((st.x0 - st.dx, st.z0 - st.dz))

    # Build verified 4-step interior spruce staircase on 2-story houses
    stair_steps: List[Tuple[int, int, int]] = []
    if has_story2 and spec.stair is not None:
        st = spec.stair
        s_facing = {(1, 0): "east", (-1, 0): "west", (0, 1): "south", (0, -1): "north"}[(st.dx, st.dz)]
        # Carve Floor 2 opening cleanly above steps 0..3
        for step in range(4):
            sx = st.x0 + st.dx * step
            sz = st.z0 + st.dz * step
            w.clear(sx, 6, sz)
        # Place 5 rising stairs y=2..6 (step 4 lands flush into y=6 Floor 2!)
        for step in range(5):
            sx = st.x0 + st.dx * step
            sz = st.z0 + st.dz * step
            sy = 2 + step
            w.stair(sx, sy, sz, "spruce", facing=s_facing, half="bottom", zone=Z6)
            stair_steps.append((sx, sy, sz))
            # Ensure >= 3 blocks of headroom above each step
            for dy in (1, 2, 3):
                if sy + dy <= 10:
                    w.clear(sx, sy + dy, sz)
        # Connected spruce_fence safety railing along the open room side of stairwell on Floor 2 (y=7)
        rx, rz = st.rail_side
        # Back end cap at step=-1 (anchored into wall on opposite side of rail!)
        back_x = st.x0 - st.dx
        back_z = st.z0 - st.dz
        if (back_x, back_z) in i2:
            w.set(back_x, 7, back_z, "spruce_fence", Z6)
        if (back_x + rx, back_z + rz) in i2:
            w.set(back_x + rx, 7, back_z + rz, "spruce_fence", Z6)
        for step in range(4):
            fx = st.x0 + st.dx * step + rx
            fz = st.z0 + st.dz * step + rz
            if (fx, fz) in i2:
                w.set(fx, 7, fz, "spruce_fence", Z6)

    # Interior warm hanging lanterns (anchored ONLY under solid full blocks / bottom slabs!)
    for idx, wg in enumerate(spec.wings):
        cx = (wg.x0 + wg.x1) // 2
        cz = (wg.z0 + wg.z1) // 2
        # Floor 1 warm hanging lantern
        if (cx, cz) in i1 and (cx, cz) not in stair_clearance_xz:
            if has_story2 and wg.stories >= 2 and w.get(cx, 6, cz) is not None:
                w.chain(cx, 5, 5, cz, zone=Z6)
                w.lantern(cx, 4, cz, hanging=True, zone=Z6)
            elif wg.stories == 1:
                # Place a dark-oak ceiling tie beam across the narrow span at y=6 and hang lantern cleanly from it!
                if wg.ridge_axis == "x" or wg.roof_style == "saltbox":
                    for bz in range(wg.z0 + 1, wg.z1):
                        w.log(cx, 6, bz, "dark_oak", axis="z", zone=Z6, overwrite=False)
                else:
                    for bx in range(wg.x0 + 1, wg.x1):
                        w.log(bx, 6, cz, "dark_oak", axis="x", zone=Z6, overwrite=False)
                if w.get(cx, 6, cz) is not None:
                    w.chain(cx, 5, 5, cz, zone=Z6)
                    w.lantern(cx, 4, cz, hanging=True, zone=Z6)

        # Floor 2 warm hanging lantern (strictly under solid y=11 attic deck)
        if wg.stories >= 2 and (cx, cz) in i2 and (cx, cz) not in stair_clearance_xz:
            if w.get(cx, 11, cz) is not None:
                w.lantern(cx, 10, cz, hanging=True, zone=Z6)

        # Attic warm hanging lantern (under solid ridge backing block)
        info = wing_infos[idx]
        if wg.roof_style not in ("spire",):
            # Find highest full solid block directly above (cx, cz) inside roof
            for ay in range(info["peak_y"] - 1, info["base_y"] + 2, -1):
                above = w.get(cx, ay, cz)
                if above is not None and _can_support_hanging(above) and w.get(cx, ay - 1, cz) is None and w.get(cx, ay - 2, cz) is None:
                    w.lantern(cx, ay - 1, cz, hanging=True, zone=Z6)
                    break

    # Extra Floor 1 & Floor 2 corner lanterns on long wings (length >= 11) so entire interior glows evenly
    for wg in spec.wings:
        if (wg.x1 - wg.x0) >= 11:
            cz = (wg.z0 + wg.z1) // 2
            for lx in (wg.x0 + 3, wg.x1 - 3):
                if (lx, cz) in i1 and (lx, cz) not in stair_clearance_xz:
                    if wg.stories == 1:
                        for bz in range(wg.z0 + 1, wg.z1):
                            w.log(lx, 6, bz, "dark_oak", axis="z", zone=Z6, overwrite=False)
                    if w.get(lx, 6, cz) is not None and w.get(lx, 5, cz) is None and w.get(lx, 4, cz) is None:
                        w.chain(lx, 5, 5, cz, zone=Z6)
                        w.lantern(lx, 4, cz, hanging=True, zone=Z6)
                if wg.stories >= 2 and (lx, cz) in i2 and (lx, cz) not in stair_clearance_xz:
                    if w.get(lx, 11, cz) is not None and w.get(lx, 10, cz) is None:
                        w.lantern(lx, 10, cz, hanging=True, zone=Z6)

    meta = {
        "window_normals": window_normals,
        "stair_steps": stair_steps,
    }
    return w, meta


# ---------------------------------------------------------------------------
# Modular Feature Builders (Oriel, Dormer, Porch, Door/Stoop, Chimney, Lean-To)
# ---------------------------------------------------------------------------

def _build_oriel_bay(
    w: VoxelWorld,
    ori: OrielSpec,
    window_normals: Dict[Tuple[int, int, int], Tuple[int, int]],
) -> None:
    """Builds a cantilevered 2nd-story Oriel Bay Window (width 3 or 5) on any cardinal wall."""
    Z = "03_Upper_Timber_And_Jetty"
    ox, oz = DIR_VEC[ori.out_dir]
    in_dir = DIR_OPP[ori.out_dir]
    tx, tz, _, left_face, right_face = DIR_TANGENT[ori.out_dir]
    hw = ori.width // 2  # 1 for width 3, 2 for width 5
    yf = ori.y_floor     # 7

    def opos(u: int, y: int, d: int) -> Tuple[int, int, int]:
        # d=0 on recessed wall, d=1 on proud frame, d=2 outer bay wall, d=3 flower box
        return (ori.cx + tx * u + ox * d, y, ori.cz + tz * u + oz * d)

    # Corbel brackets at y=6 (flush with girder)
    for u in range(-hw, hw + 1):
        wood = "dark_oak" if (abs(u) == hw or u == 0) else "spruce"
        w.stair(*opos(u, yf - 1, 2), wood, facing=in_dir, half="top", zone=Z)
    w.stair(*opos(0, yf - 1, 3), "dark_oak", facing=in_dir, half="top", zone=Z)

    # Solid wainscot base at y=7
    for u in range(-hw, hw + 1):
        for d in (0, 1, 2):
            blk = "spruce_planks" if (d == 2 and abs(u) < hw) else "dark_oak_planks"
            w.set(*opos(u, yf, d), blk, Z)

    # Clear open interior sightline behind oriel (y=7..9 at d=0, y=8..9 at d=1)
    for u in range(-hw + 1, hw):
        for wy in (yf, yf + 1, yf + 2):
            w.clear(*opos(u, wy, 0))
        for wy in (yf + 1, yf + 2):
            w.clear(*opos(u, wy, 1))

    # Corner spruce posts at u=+-hw, d=2 (y=8..10)
    for u in (-hw, hw):
        for wy in (yf + 1, yf + 2, yf + 3):
            w.log(*opos(u, wy, 2), "spruce", axis="y", zone=Z)

    # Front panoramic wraparound glass (y=8..9 at d=2)
    for u in range(-hw + 1, hw):
        p0 = opos(u, yf + 1, 2)
        p1 = opos(u, yf + 2, 2)
        w.set(*p0, "yellow_stained_glass_pane", Z)
        w.set(*p1, "white_stained_glass_pane", Z)
        window_normals[p0] = (ox, oz)
        window_normals[p1] = (ox, oz)

    # Side panes at u=+-hw, d=1 (y=8..9)
    for u, s_norm in ((-hw, (-tx, -tz)), (hw, (tx, tz))):
        for wy in (yf + 1, yf + 2):
            sp = opos(u, wy, 1)
            w.set(*sp, "yellow_stained_glass_pane", Z)
            window_normals[sp] = s_norm

    # Centered wrapped flower box at d=3, y=7 (supported by corbel at (0, 6, 3))
    w.set(*opos(0, yf, 3), "dirt", Z)
    w.set(*opos(0, yf + 1, 3), "poppy", Z)
    w.trapdoor(*opos(0, yf, 4), "spruce", facing=ori.out_dir, half="bottom", open_=True, zone=Z)
    w.trapdoor(*opos(-1, yf, 3), "spruce", facing=left_face, half="bottom", open_=True, zone=Z)
    w.trapdoor(*opos(1, yf, 3), "spruce", facing=right_face, half="bottom", open_=True, zone=Z)

    # Flared dark-slate oriel rooflet at y=10..11
    for u in range(-hw, hw + 1):
        w.set(*opos(u, yf + 3, 1), "deepslate_tiles", Z)
        w.set(*opos(u, yf + 3, 2), "deepslate_tiles", Z)
        w.stair(*opos(u, yf + 3, 3), "deepslate_tile", facing=in_dir, half="bottom", zone=Z)
        w.slab(*opos(u, yf + 4, 2), "deepslate_tile", stype="bottom", zone=Z)
    w.stair(*opos(-hw - 1, yf + 3, 2), "stone_brick", facing=right_face, half="bottom", zone=Z)
    w.stair(*opos(hw + 1, yf + 3, 2), "stone_brick", facing=left_face, half="bottom", zone=Z)


def _build_dormer(
    w: VoxelWorld,
    wg: WingSpec,
    info: Dict[str, Any],
    dorm: DormerSpec,
    pal: PaletteSampler,
    window_normals: Dict[Tuple[int, int, int], Tuple[int, int]],
) -> None:
    """Physically anchored swept gable dormer (works on both 1-story and 2-story roofs!)."""
    Z = "04_Swept_Roof_And_Dormers"
    base_y = info["base_y"]
    hs = info["half_span"]
    if wg.roof_style == "saltbox":
        ridge_c = info["ridge_z"]
        hs_side = info["h_front"] if dorm.side == "south" else info["h_back"]
    else:
        ridge_c = info["center"]
        hs_side = hs

    is_ns = dorm.side in ("south", "north")
    sgn = 1 if dorm.side in ("south", "east") else -1
    out_dir = dorm.side
    ox, oz = DIR_VEC[out_dir]
    left_wrap = "west" if is_ns else "north"
    right_wrap = "east" if is_ns else "south"
    log_axis = "x" if is_ns else "z"

    # Dormer front sits at d_front = hs_side + 1 (aligned cleanly above proud frame!)
    d_front = hs_side + 1
    d_inner = max(1, d_front - 3)
    y0 = base_y + 1  # dormer base y (12 on 2-story, 7 on 1-story)

    def pos(u: int, y: int, d: int) -> Tuple[int, int, int]:
        if is_ns:
            return (dorm.center + u, y, ridge_c + d * sgn)
        return (ridge_c + d * sgn, y, dorm.center + u)

    def stair_facing_side(u_sign: int) -> str:
        if is_ns:
            return "east" if u_sign < 0 else "west"
        return "south" if u_sign < 0 else "north"

    # Clear attic cavity behind dormer
    for u in (-1, 0, 1):
        for y in range(y0 + 1, y0 + 5):
            for d in range(d_inner, d_front + 1):
                w.clear(*pos(u, y, d))

    # Dormer side cheeks (dark-oak front posts + plaster inner cheeks)
    for u in (-1, 1):
        for d in range(d_inner, d_front + 1):
            for y in range(y0, y0 + 5):
                if d == d_front:
                    w.log(*pos(u, y, d), "dark_oak", axis="y", zone=Z)
                elif y >= y0 + 1:
                    p = pos(u, y, d)
                    w.set(*p, pal.plaster(*p), Z)

    # Sill beam, glowing window (y0+2..y0+3), header
    w.log(*pos(0, y0, d_front), "dark_oak", axis=log_axis, zone=Z)
    w.log(*pos(0, y0 + 1, d_front), "dark_oak", axis=log_axis, zone=Z)
    p0 = pos(0, y0 + 2, d_front)
    p1 = pos(0, y0 + 3, d_front)
    w.set(*p0, "yellow_stained_glass_pane", Z)
    w.set(*p1, "white_stained_glass_pane", Z)
    window_normals[p0] = (ox, oz)
    window_normals[p1] = (ox, oz)
    w.set(*pos(0, y0 + 4, d_front), "calcite", Z)

    # Physically anchored flower box at d_front+1, y0+1 resting on SOLID deepslate_tiles at y0!
    w.set(*pos(0, y0, d_front + 1), "deepslate_tiles", Z)
    w.set(*pos(0, y0 + 1, d_front + 1), "dirt", Z)
    w.set(*pos(0, y0 + 2, d_front + 1), "poppy" if dorm.side in ("south", "east") else "cornflower", Z)
    w.trapdoor(*pos(0, y0 + 1, d_front + 2), "spruce", facing=out_dir, half="bottom", open_=True, zone=Z)
    w.trapdoor(*pos(-1, y0 + 1, d_front + 1), "spruce", facing=left_wrap, half="bottom", open_=True, zone=Z)
    w.trapdoor(*pos(1, y0 + 1, d_front + 1), "spruce", facing=right_wrap, half="bottom", open_=True, zone=Z)

    # Mini swept gable dormer roof (pale stone bargeboards at d_front+1, deepslate field behind)
    for d in range(d_inner, d_front + 2):
        is_trim = (d == d_front + 1)
        st = (lambda p: "stone_brick") if is_trim else (lambda p: pal.roof_stair(*p))
        blk = (lambda p: pal.trim(*p)) if is_trim else (lambda p: pal.roof(*p))
        slab_b = "stone_brick" if is_trim else "deepslate_tile"

        p = pos(-2, y0 + 4, d); w.stair(*p, st(p), facing=stair_facing_side(-1), half="bottom", zone=Z)
        p = pos(-1, y0 + 4, d); w.set(*p, blk(p), Z)
        p = pos(-1, y0 + 5, d); w.stair(*p, st(p), facing=stair_facing_side(-1), half="bottom", zone=Z)
        p = pos(0, y0 + 5, d); w.set(*p, blk(p), Z)
        p = pos(0, y0 + 6, d); w.set(*p, "stone_bricks" if is_trim else blk(p), Z)
        p = pos(0, y0 + 7, d); w.slab(*p, slab_b, stype="bottom", zone=Z)
        p = pos(1, y0 + 5, d); w.stair(*p, st(p), facing=stair_facing_side(1), half="bottom", zone=Z)
        p = pos(1, y0 + 4, d); w.set(*p, blk(p), Z)
        p = pos(2, y0 + 4, d); w.stair(*p, st(p), facing=stair_facing_side(1), half="bottom", zone=Z)

    # Warm hanging lantern under solid dormer roof
    w.lantern(*pos(0, y0 + 4, d_front - 1), hanging=True, zone=Z)


def _build_porch(
    w: VoxelWorld,
    pr: PorchSpec,
    u1: Set[Tuple[int, int]],
    f1: Set[Tuple[int, int]],
    has_story2: bool,
    pal: PaletteSampler,
    window_normals: Dict[Tuple[int, int, int], Tuple[int, int]],
) -> None:
    """Builds a grounded covered timber porch (and optional 2nd-story covered corner balcony!)."""
    Z = "05_Porches_And_Chimneys"
    x0, x1, z0, z1 = pr.x0, pr.x1, pr.z0, pr.z1
    attach = set(pr.attach_sides)

    # 1. Grounded masonry footing (y=0) & stone-rimmed spruce deck (y=1)
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if (x, z) in u1:
                continue
            w.set(x, 0, z, "cobblestone", "01_Foundation_And_Floors")
            is_rim = (x in (x0, x1) or z in (z0, z1))
            w.set(x, 1, z, "stone_bricks" if is_rim else "spruce_planks", Z)

    # 2. Entrance stairs & flanking stone-pier lanterns
    s0, s1 = pr.stairs_span
    stair_coords: Set[Tuple[int, int]] = set()
    post_coords: Set[Tuple[int, int]] = set()
    if pr.stairs_side == "south":
        for sx in range(s0, s1 + 1):
            w.set(sx, 0, z1 + 1, "cobblestone", "01_Foundation_And_Floors")
            w.stair(sx, 1, z1 + 1, "stone_brick", facing="north", half="bottom", zone=Z)
            stair_coords.add((sx, z1))
        for nx in (s0 - 1, s1 + 1):
            if x0 <= nx <= x1:
                w.set(nx, 0, z1 + 1, "cobblestone", "01_Foundation_And_Floors")
                w.set(nx, 1, z1 + 1, "stone_bricks", Z)
                w.set(nx, 2, z1 + 1, "stone_brick_wall", Z)
                w.lantern(nx, 3, z1 + 1, hanging=False, zone=Z)
                post_coords.add((nx, z1))
    elif pr.stairs_side == "east":
        for sz in range(s0, s1 + 1):
            w.set(x1 + 1, 0, sz, "cobblestone", "01_Foundation_And_Floors")
            w.stair(x1 + 1, 1, sz, "stone_brick", facing="west", half="bottom", zone=Z)
            stair_coords.add((x1, sz))
        for nz in (s0 - 1, s1 + 1):
            if z0 <= nz <= z1:
                w.set(x1 + 1, 0, nz, "cobblestone", "01_Foundation_And_Floors")
                w.set(x1 + 1, 1, nz, "stone_bricks", Z)
                w.set(x1 + 1, 2, nz, "stone_brick_wall", Z)
                w.lantern(x1 + 1, 3, nz, hanging=False, zone=Z)
                post_coords.add((x1, nz))

    # Corner posts on exposed porch corners
    for cx in (x0, x1):
        for cz in (z0, z1):
            is_exposed_x = (cx == x0 and "west" not in attach) or (cx == x1 and "east" not in attach)
            is_exposed_z = (cz == z0 and "north" not in attach) or (cz == z1 and "south" not in attach)
            if is_exposed_x and is_exposed_z and (cx, cz) not in u1:
                post_coords.add((cx, cz))

    # Place timber porch columns (y=2 chiseled stone, y=3..4 dark oak)
    for px, pz in sorted(post_coords):
        w.set(px, 2, pz, "chiseled_stone_bricks", Z)
        w.log(px, 3, pz, "dark_oak", axis="y", zone=Z)
        w.log(px, 4, pz, "dark_oak", axis="y", zone=Z)

    # Header beams at y=5 along exposed perimeter edges
    if "south" not in attach:
        for x in range(x0, x1 + 1):
            w.log(x, 5, z1, "dark_oak", axis="x", zone=Z)
    if "west" not in attach:
        for z in range(z0, z1 + 1):
            if (x0, z) not in u1:
                w.log(x0, 5, z, "dark_oak", axis="z", zone=Z)
    if "east" not in attach:
        for z in range(z0, z1 + 1):
            if (x1, z) not in u1:
                w.log(x1, 5, z, "dark_oak", axis="z", zone=Z)

    # Ensure solid anchor piers at y=2 wherever a porch perimeter meets a house wall/frame!
    # So spruce_fence railings connect 100% into opaque stone/log piers (NEVER to stone_brick_wall!)
    def _ensure_rail_anchor(ax: int, az: int) -> None:
        if (ax, az) not in u1:
            b = w.get(ax, 2, az)
            if b is None or base_block_name(b).endswith("_wall") or get_block_meta(b)["shape"] != "full":
                w.set(ax, 1, az, "stone_bricks", Z)
                w.set(ax, 2, az, "stone_bricks", Z)

    # Connected porch railings at y=2 along exposed edges (skipping stair openings and posts!)
    rail_edges: List[Tuple[int, int]] = []
    if "south" not in attach:
        for x in range(x0, x1 + 1):
            if (x, z1) not in post_coords and (x, z1) not in stair_coords and (x, z1) not in u1:
                rail_edges.append((x, z1))
        if "east" in attach:
            _ensure_rail_anchor(x1 + 1, z1)
        if "west" in attach:
            _ensure_rail_anchor(x0 - 1, z1)
    if "west" not in attach:
        for z in range(z0 + (1 if "north" in attach else 0), z1):
            if (x0, z) not in post_coords and (x0, z) not in stair_coords and (x0, z) not in u1:
                rail_edges.append((x0, z))
        if "north" in attach:
            _ensure_rail_anchor(x0, z0)
    if "east" not in attach:
        for z in range(z0 + (1 if "north" in attach else 0), z1):
            if (x1, z) not in post_coords and (x1, z) not in stair_coords and (x1, z) not in u1:
                rail_edges.append((x1, z))
        if "north" in attach:
            _ensure_rail_anchor(x1, z0)

    for rx, rz in rail_edges:
        # Never place a fence directly adjacent to a *_wall block
        adj_wall = any(
            (w.get(rx + dx, 2, rz + dz) is not None and base_block_name(w.get(rx + dx, 2, rz + dz)).endswith("_wall"))
            for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))
        )
        if not adj_wall:
            w.set(rx, 2, rz, "spruce_fence", Z)

    # Optional 2nd-story covered balcony directly above porch!
    if pr.upper_balcony and has_story2:
        # Solid oak/spruce balcony deck at y=6
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if (x, z) in u1:
                    continue
                is_edge = (x in (x0, x1) or z in (z0, z1))
                w.set(x, 6, z, "dark_oak_planks" if is_edge else "spruce_planks", Z)
        # Upper corner & edge dark-oak posts (y=7..10) + wall plate at y=10
        balc_posts: Set[Tuple[int, int]] = set(post_coords)
        for px, pz in sorted(balc_posts):
            for y in range(7, 11):
                w.log(px, y, pz, "dark_oak", axis="y", zone=Z)
        if "south" not in attach:
            for x in range(x0, x1 + 1):
                w.log(x, 10, z1, "dark_oak", axis="x", zone=Z)
        if "east" not in attach:
            for z in range(z0, z1 + 1):
                if (x1, z) not in u1:
                    w.log(x1, 10, z, "dark_oak", axis="z", zone=Z)
        if "west" not in attach:
            for z in range(z0, z1 + 1):
                if (x0, z) not in u1:
                    w.log(x0, 10, z, "dark_oak", axis="z", zone=Z)
        # Connected balcony railings at y=7
        if "south" not in attach:
            for x in range(x0, x1 + 1):
                if (x, z1) not in balc_posts and (x, z1) not in u1:
                    w.set(x, 7, z1, "spruce_fence", Z)
            if "west" in attach:
                w.log(x0 - 1, 7, z1, "dark_oak", axis="y", zone=Z, overwrite=False)
            if "east" in attach:
                w.log(x1 + 1, 7, z1, "dark_oak", axis="y", zone=Z, overwrite=False)
        if "east" not in attach:
            for z in range(z0 + (1 if "north" in attach else 0), z1):
                if (x1, z) not in balc_posts and (x1, z) not in u1:
                    w.set(x1, 7, z, "spruce_fence", Z)
        if "west" not in attach:
            for z in range(z0 + (1 if "north" in attach else 0), z1):
                if (x0, z) not in balc_posts and (x0, z) not in u1:
                    w.set(x0, 7, z, "spruce_fence", Z)
        # Sloped slate balcony roof at y=10..11
        for x in range(x0, x1 + 1):
            is_trim = ((x == x0 and "west" not in attach) or (x == x1 and "east" not in attach))
            w.slab(x, 10, z1 + 1, "stone_brick" if is_trim else "deepslate_tile", stype="top", zone=Z)
            above_z1 = w.get(x, 12, z1)
            if above_z1 and get_block_meta(above_z1)["shape"] == "slab" and parse_props(above_z1).get("type", "bottom") == "bottom":
                w.set(x, 11, z1, "stone_bricks" if is_trim else "deepslate_tiles", Z)
            else:
                w.slab(x, 11, z1, "stone_brick" if is_trim else "deepslate_tile", stype="bottom", zone=Z)
            for z in range(z0 + 1, z1):
                if z == z1 - 1:
                    w.stair(x, 11, z, "stone_brick" if is_trim else "deepslate_tile", facing="north", half="bottom", zone=Z)
                else:
                    w.set(x, 11, z, "stone_bricks" if is_trim else "deepslate_tiles", Z)
        # Balcony doorway on Floor 2
        if pr.balcony_door:
            bx, bz, bdir = pr.balcony_door
            ox, oz = DIR_VEC[bdir]
            w.door(bx, 7, bz, wood="dark_oak", facing=bdir, hinge="left", open_=False, zone=Z)
            for dy in (7, 8):
                w.clear(bx + ox, dy, bz + oz)
                w.clear(bx - ox, dy, bz - oz)
            # Clear any flower box / sill directly in front of balcony door
            w.clear(bx + ox, 9, bz + oz)
            # Remove any overwritten window normal records at balcony door
            for dy in (7, 8, 9):
                window_normals.pop((bx, dy, bz), None)
        # Hanging lantern under porch ceiling & balcony ceiling
        mid_x = (x0 + x1) // 2
        mid_z = (z0 + z1) // 2
        if w.get(mid_x, 6, mid_z) is not None and w.get(mid_x, 5, mid_z) is None:
            w.chain(mid_x, 5, 5, mid_z, zone=Z)
            w.lantern(mid_x, 4, mid_z, hanging=True, zone=Z)
        if w.get(mid_x, 11, mid_z) is not None and w.get(mid_x, 10, mid_z) is None:
            w.lantern(mid_x, 10, mid_z, hanging=True, zone=Z)
        return

    # 3. Standard Sloped Porch Roof (stops cleanly against house y=6 girder!)
    if pr.has_roof and pr.roof_slope_dir == "south":
        for x in range(x0, x1 + 1):
            is_trim = ((x == x0 and "west" not in attach) or (x == x1 and "east" not in attach))
            w.slab(x, 5, z1 + 1, "stone_brick" if is_trim else "deepslate_tile", stype="top", zone=Z)
            above_z1 = w.get(x, 7, z1)
            if above_z1 and get_block_meta(above_z1)["shape"] == "slab" and parse_props(above_z1).get("type", "bottom") == "bottom":
                w.set(x, 6, z1, "stone_bricks" if is_trim else "deepslate_tiles", Z)
            else:
                w.slab(x, 6, z1, "stone_brick" if is_trim else "deepslate_tile", stype="bottom", zone=Z)
            if z1 - 1 >= z0 + 1:
                w.stair(x, 6, z1 - 1, "stone_brick" if is_trim else "deepslate_tile", facing="north", half="bottom", zone=Z)
            for z in range(z0 + 1, z1 - 1):
                w.set(x, 6, z, "stone_bricks" if is_trim else "deepslate_tiles", Z)
        # Hanging porch lantern centered on stairs
        mid_x = (s0 + s1) // 2
        if z1 - 1 >= z0 + 1 and w.get(mid_x, 6, z1 - 1) is not None:
            w.chain(mid_x, 5, 5, z1 - 1, zone=Z)
            w.lantern(mid_x, 4, z1 - 1, hanging=True, zone=Z)


def _build_door_and_stoop(w: VoxelWorld, dr: DoorSpec, pal: PaletteSampler) -> None:
    """Builds an unobstructed doorway + matching stoop or projecting gabled portico."""
    Z = "05_Porches_And_Chimneys"
    ox, oz = DIR_VEC[dr.out_dir]
    in_dir = DIR_OPP[dr.out_dir]
    tx, tz, _, left_face, right_face = DIR_TANGENT[dr.out_dir]

    # Door itself at y=2..3 on recessed wall
    w.door(dr.x, dr.y_floor + 1, dr.z, wood="dark_oak", facing=dr.out_dir, hinge=dr.hinge, open_=False, zone=Z)
    # Guarantee completely clear air both inside and outside door!
    for dy in (1, 2, 3):
        w.clear(dr.x + ox, dr.y_floor + dy, dr.z + oz)
        w.clear(dr.x - ox, dr.y_floor + dy, dr.z - oz)
    # Stone arch lintel at y=4..5
    w.stair(dr.x, dr.y_floor + 3, dr.z, "stone_brick", facing=dr.out_dir, half="top", zone=Z)
    w.slab(dr.x + ox, dr.y_floor + 4, dr.z + oz, "stone_brick", stype="top", zone=Z)
    # Solid threshold stone at y=1 directly under door & landing
    w.set(dr.x, dr.y_floor, dr.z, "stone_bricks", Z)

    if dr.style == "porch_flush":
        w.set(dr.x + ox, dr.y_floor, dr.z + oz, "spruce_planks", Z)
        return

    if dr.style == "stoop":
        # Compact grounded stone stoop (landing d=1, step d=2, flanking lantern newels, rain hood!)
        for u in (-1, 0, 1):
            lx, lz = dr.x + tx * u + ox, dr.z + tz * u + oz
            w.set(lx, 0, lz, "cobblestone", "01_Foundation_And_Floors")
            if u == 0:
                w.set(lx, 1, lz, "stone_bricks", Z)
        # Step at d=2
        sx, sz = dr.x + 2 * ox, dr.z + 2 * oz
        w.set(sx, 0, sz, "cobblestone", "01_Foundation_And_Floors")
        w.stair(sx, 1, sz, "stone_brick", facing=in_dir, half="bottom", zone=Z)
        # Flanking newels with standing warm lanterns at u=+-1, d=2
        for u in (-1, 1):
            nx, nz = dr.x + tx * u + 2 * ox, dr.z + tz * u + 2 * oz
            w.set(nx, 0, nz, "cobblestone", "01_Foundation_And_Floors")
            w.set(nx, 1, nz, "stone_bricks", Z)
            w.set(nx, 2, nz, "stone_brick_wall", Z)
            w.lantern(nx, 3, nz, hanging=False, zone=Z)
        # Compact timber + slate rain hood at y=5..6 (d=2)
        for u in (-1, 0, 1):
            hx, hz = dr.x + tx * u + 2 * ox, dr.z + tz * u + 2 * oz
            is_edge = (u != 0)
            w.slab(hx, 5, hz, "stone_brick" if is_edge else "deepslate_tile", stype="top", zone=Z)
            w.stair(dr.x + tx * u + ox, 5, dr.z + tz * u + oz, "dark_oak", facing=in_dir, half="top", zone=Z)
        return

    if dr.style == "portico":
        # Dramatic projecting gabled stone-and-slate entrance portico (width 3, depth 2..3)!
        for u in (-1, 0, 1):
            for d in (1, 2):
                px, pz = dr.x + tx * u + ox * d, dr.z + tz * u + oz * d
                w.set(px, 0, pz, "cobblestone", "01_Foundation_And_Floors")
                w.set(px, 1, pz, "stone_bricks" if (abs(u) == 1 or d == 2) else "spruce_planks", Z)
        # Entrance step at d=3
        for u in (-1, 0, 1):
            sx, sz = dr.x + tx * u + ox * 3, dr.z + tz * u + oz * 3
            w.set(sx, 0, sz, "cobblestone", "01_Foundation_And_Floors")
            if u == 0:
                w.stair(sx, 1, sz, "stone_brick", facing=in_dir, half="bottom", zone=Z)
            else:
                w.set(sx, 1, sz, "stone_bricks", Z)
                w.set(sx, 2, sz, "stone_brick_wall", Z)
                w.lantern(sx, 3, sz, hanging=False, zone=Z)
        # Front portico dark-oak columns at u=+-1, d=2
        for u in (-1, 1):
            px, pz = dr.x + tx * u + ox * 2, dr.z + tz * u + oz * 2
            w.set(px, 2, pz, "chiseled_stone_bricks", Z)
            w.log(px, 3, pz, "dark_oak", axis="y", zone=Z)
            w.log(px, 4, pz, "dark_oak", axis="y", zone=Z)
            # Clear side opening or spruce fence connecting back to house wall jamb
            w.set(dr.x + tx * u + ox, 2, dr.z + tz * u + oz, "spruce_fence", Z)
        # Portico header beam at y=5
        for u in (-1, 0, 1):
            w.log(dr.x + tx * u + ox * 2, 5, dr.z + tz * u + oz * 2, "dark_oak", axis="x" if tx != 0 else "z", zone=Z)
        # Mini gabled slate roof with pale-stone front bargeboard at d=3!
        for d in (1, 2, 3):
            is_trim = (d == 3)
            st = "stone_brick" if is_trim else "deepslate_tile"
            blk = "stone_bricks" if is_trim else "deepslate_tiles"
            w.stair(dr.x - 2 * tx + ox * d, 5, dr.z - 2 * tz + oz * d, st, facing=right_face, half="bottom", zone=Z)
            w.set(dr.x - tx + ox * d, 5, dr.z - tz + oz * d, blk, Z)
            w.stair(dr.x - tx + ox * d, 6, dr.z - tz + oz * d, st, facing=right_face, half="bottom", zone=Z)
            w.set(dr.x + ox * d, 6, dr.z + oz * d, blk, Z)
            if d >= 2:
                w.slab(dr.x + ox * d, 7, dr.z + oz * d, st, stype="bottom", zone=Z)
            w.stair(dr.x + tx + ox * d, 6, dr.z + tz + oz * d, st, facing=left_face, half="bottom", zone=Z)
            w.set(dr.x + tx + ox * d, 5, dr.z + tz + oz * d, blk, Z)
            w.stair(dr.x + 2 * tx + ox * d, 5, dr.z + 2 * tz + oz * d, st, facing=left_face, half="bottom", zone=Z)
        # Warm hanging portico lantern under solid center ridge block at (0, 6, d=2)
        w.clear(dr.x + ox * 2, 5, dr.z + oz * 2)
        w.lantern(dr.x + ox * 2, 5, dr.z + oz * 2, hanging=True, zone=Z)


def _build_chimney(w: VoxelWorld, ch: ChimneySpec, max_roof_y: int, pal: PaletteSampler) -> None:
    """Builds a grounded, tapered, physically corbelled stone chimney with lit campfire crown."""
    Z = "05_Porches_And_Chimneys"
    ox, oz = DIR_VEC[ch.out_dir]
    in_dir = DIR_OPP[ch.out_dir]
    tx, tz, _, left_face, right_face = DIR_TANGENT[ch.out_dir]

    top_y = ch.top_y if ch.top_y is not None else (max_roof_y + 1)
    shoulder_y = min(7, max(4, top_y - 8))

    def cpos(u: int, y: int, d: int) -> Tuple[int, int, int]:
        # d=1 on proud frame, d=2 outer flue face, d=3 buttress foot
        return (ch.wx + tx * u + ox * d, y, ch.wz + tz * u + oz * d)

    # Wide grounded hearth breast (y=0..shoulder_y-1, u=-1..1, d=1..2)
    for y in range(0, shoulder_y):
        for u in (-1, 0, 1):
            for d in (1, 2):
                p = cpos(u, y, d)
                w.set(*p, pal.stone_wall(*p), Z)
    # Flared chimney buttress feet at d=3 (y=0..1)
    for u in (-1, 0, 1):
        w.set(*cpos(u, 0, 3), "cobblestone", "01_Foundation_And_Floors")
        w.stair(*cpos(u, 1, 3), "stone_brick", facing=in_dir, half="bottom", zone=Z)
    # Clean shoulder taper at y=shoulder_y
    w.stair(*cpos(-1, shoulder_y, 2), "stone_brick", facing=right_face, half="bottom", zone=Z)
    w.stair(*cpos(1, shoulder_y, 2), "stone_brick", facing=left_face, half="bottom", zone=Z)
    # Keep inner d=1 solid at shoulder_y
    w.set(*cpos(0, shoulder_y, 1), pal.stone_wall(*cpos(0, shoulder_y, 1)), Z)

    # Tapered vertical flue (y=shoulder_y..top_y-1 at u=0, d=2, plus lower spine at d=3)
    mid_taper = shoulder_y + max(3, (top_y - shoulder_y) // 2)
    for y in range(shoulder_y, top_y):
        blk = "cobblestone" if y % 3 == 0 else ("cracked_stone_bricks" if y % 2 == 0 else "tuff_bricks")
        w.set(*cpos(0, y, 2), blk, Z)
        if y <= mid_taper:
            w.set(*cpos(0, y, 3), "tuff_bricks" if y % 2 == 0 else "cobblestone", Z)
    w.stair(*cpos(0, mid_taper + 1, 3), "stone_brick", facing=in_dir, half="bottom", zone=Z)

    # Physically corbelled chimney crown (y = top_y..top_y+2, ZERO floating wall blocks!)
    cx, _, cz = cpos(0, top_y, 2)
    w.set(cx, top_y, cz, "stone_bricks", Z)
    w.stair(cx - 1, top_y, cz, "stone_brick", facing="east", half="top", zone=Z)
    w.stair(cx + 1, top_y, cz, "stone_brick", facing="west", half="top", zone=Z)
    w.stair(cx, top_y, cz - 1, "stone_brick", facing="south", half="top", zone=Z)
    w.stair(cx, top_y, cz + 1, "stone_brick", facing="north", half="top", zone=Z)

    w.set(cx, top_y + 1, cz, "campfire[facing=south,lit=true]", Z)
    for nx, nz in ((cx - 1, cz), (cx + 1, cz), (cx, cz - 1), (cx, cz + 1)):
        w.set(nx, top_y + 1, nz, "stone_brick_wall", Z)
    for nx, nz in ((cx, cz), (cx - 1, cz), (cx + 1, cz), (cx, cz - 1), (cx, cz + 1)):
        w.slab(nx, top_y + 2, nz, "deepslate_tile", stype="bottom", zone=Z)


def _build_leanto(w: VoxelWorld, lt: LeanToSpec, pal: PaletteSampler) -> None:
    """Builds a grounded side firewood lean-to or timber workshop awning."""
    Z = "05_Porches_And_Chimneys"
    in_dir = DIR_OPP[lt.out_dir]
    is_ew = lt.out_dir in ("east", "west")

    for x in range(lt.x0, lt.x1 + 1):
        for z in range(lt.z0, lt.z1 + 1):
            w.set(x, 0, z, "cobblestone", "01_Foundation_And_Floors")

    if lt.style == "firewood":
        # End spruce fence posts + stacked oak/spruce logs + sloped spruce stair awning
        if is_ew:
            outer_x = lt.x1 if lt.out_dir == "east" else lt.x0
            for pz in (lt.z0, lt.z1):
                w.set(outer_x, 1, pz, "stone_bricks", Z)
                w.set(outer_x, 2, pz, "spruce_fence", Z)
            for z in range(lt.z0 + 1, lt.z1):
                w.log(outer_x, 1, z, "oak", axis="z", zone=Z)
                w.log(outer_x, 2, z, "spruce", axis="z", zone=Z)
            for z in range(lt.z0, lt.z1 + 1):
                w.stair(outer_x, 3, z, "spruce", facing=in_dir, half="bottom", zone=Z)
        else:
            outer_z = lt.z1 if lt.out_dir == "south" else lt.z0
            for px in (lt.x0, lt.x1):
                w.set(px, 1, outer_z, "stone_bricks", Z)
                w.set(px, 2, outer_z, "spruce_fence", Z)
            for x in range(lt.x0 + 1, lt.x1):
                w.log(x, 1, outer_z, "oak", axis="x", zone=Z)
                w.log(x, 2, outer_z, "spruce", axis="x", zone=Z)
            for x in range(lt.x0, lt.x1 + 1):
                w.stair(x, 3, outer_z, "spruce", facing=in_dir, half="bottom", zone=Z)
        return

    # Full covered side workshop lean-to shed (2-3 blocks deep with slate sloped roof!)
    for x in range(lt.x0, lt.x1 + 1):
        for z in range(lt.z0, lt.z1 + 1):
            w.set(x, 1, z, "stone_bricks" if (x in (lt.x0, lt.x1) or z in (lt.z0, lt.z1)) else "spruce_planks", Z)
    if is_ew:
        outer_x = lt.x0 if lt.out_dir == "west" else lt.x1
        inner_x = lt.x1 if lt.out_dir == "west" else lt.x0
        for pz in (lt.z0, lt.z1):
            w.set(outer_x, 2, pz, "chiseled_stone_bricks", Z)
            w.log(outer_x, 3, pz, "dark_oak", axis="y", zone=Z)
        for z in range(lt.z0 + 1, lt.z1):
            if z % 2 == 0:
                w.set(inner_x, 2, z, "barrel", Z)
            else:
                w.log(inner_x, 2, z, "spruce", axis="z", zone=Z)
        for z in range(lt.z0, lt.z1 + 1):
            is_trim = (z in (lt.z0, lt.z1))
            w.slab(outer_x, 4, z, "stone_brick" if is_trim else "deepslate_tile", stype="bottom", zone=Z)
            for x in range(min(inner_x, outer_x), max(inner_x, outer_x) + 1):
                if x != outer_x:
                    w.stair(x, 4, z, "stone_brick" if is_trim else "deepslate_tile", facing=in_dir, half="bottom", zone=Z)


# ---------------------------------------------------------------------------
# Strict 7-Point Architectural Hygiene Validator (runs on EVERY house!)
# ---------------------------------------------------------------------------

def _is_full_opaque(b: Optional[str]) -> bool:
    if b is None:
        return False
    m = get_block_meta(b)
    return bool(m["opaque"] and m["shape"] == "full")


def _can_support_hanging(b: Optional[str]) -> bool:
    if b is None:
        return False
    m = get_block_meta(b)
    shape = m["shape"]
    props = parse_props(b)
    if shape in ("full", "chain", "fence"):
        return True
    if shape == "slab" and props.get("type", "bottom") in ("bottom", "double"):
        return True
    if shape == "stair" and props.get("half", "bottom") == "bottom":
        return True
    return False


def validate_house_hygiene(w: VoxelWorld, meta: Dict[str, Any]) -> Dict[str, Any]:
    flat = w.to_flat_dict()
    dirs_4 = ((1, 0), (-1, 0), (0, 1), (0, -1))
    window_normals: Dict[Tuple[int, int, int], Tuple[int, int]] = meta.get("window_normals", {})
    stair_steps: List[Tuple[int, int, int]] = meta.get("stair_steps", [])

    # 1. Zero blocked exterior windows
    blocked_windows: List[str] = []
    for (x, y, z), (dx, dz) in sorted(window_normals.items()):
        b = flat.get((x, y, z))
        if b is None or not base_block_name(b).endswith("_glass_pane"):
            continue
        out_blk = flat.get((x + dx, y, z + dz))
        in_blk = flat.get((x - dx, y, z - dz))
        if out_blk is not None:
            om = get_block_meta(out_blk)
            below_out = flat.get((x + dx, y - 1, z + dz))
            if not (om["shape"] == "flower" and below_out == "minecraft:dirt"):
                blocked_windows.append(f"Outside of pane {(x, y, z)} blocked by {out_blk}")
        if in_blk is not None:
            blocked_windows.append(f"Inside of pane {(x, y, z)} blocked by {in_blk}")

    # 2. Zero blocked doors
    blocked_doors: List[str] = []
    for (x, y, z), b in sorted(flat.items()):
        if not base_block_name(b).endswith("_door"):
            continue
        facing = parse_props(b).get("facing", "south")
        dx, dz = DIR_VEC[facing]
        for label, nb in (("outside", flat.get((x + dx, y, z + dz))), ("inside", flat.get((x - dx, y, z - dz)))):
            if nb is not None:
                blocked_doors.append(f"{label} of door {(x, y, z)} blocked by {nb}")

    # 3. Zero fence-adjacent-to-wall or isolated floating fences
    fence_issues: List[str] = []
    for (x, y, z), b in sorted(flat.items()):
        if not base_block_name(b).endswith("_fence"):
            continue
        card_nbs = [flat.get((x + dx, y, z + dz)) for dx, dz in dirs_4]
        for nb in card_nbs:
            if nb and base_block_name(nb).endswith("_wall"):
                fence_issues.append(f"Fence {(x, y, z)} adjacent to wall {nb}")
        conns = sum(
            1 for nb in card_nbs
            if nb is not None and (_is_full_opaque(nb) or get_block_meta(nb)["shape"] == "fence")
        )
        below = flat.get((x, y - 1, z))
        if conns == 0 and (below is None or not _is_full_opaque(below)):
            fence_issues.append(f"Floating isolated fence at {(x, y, z)}")

    # 4. Zero floating hanging lanterns/chains
    hanging_issues: List[str] = []
    for (x, y, z), b in sorted(flat.items()):
        shape = get_block_meta(b)["shape"]
        if shape == "chain" or (shape == "lantern" and parse_props(b).get("hanging") == "true"):
            above = flat.get((x, y + 1, z))
            if not _can_support_hanging(above):
                hanging_issues.append(f"{b} at {(x, y, z)} has bad support above: {above}")

    # 5. Zero unsupported *_wall blocks
    wall_issues: List[str] = []
    for (x, y, z), b in sorted(flat.items()):
        if not base_block_name(b).endswith("_wall"):
            continue
        below = flat.get((x, y - 1, z))
        if below is None or get_block_meta(below)["shape"] not in ("full", "stair", "wall"):
            wall_issues.append(f"Wall {b} at {(x, y, z)} unsupported below: {below}")

    # 6. Zero 0.5-block bottom-slab-over-bottom-slab gaps
    slab_issues: List[str] = []
    for (x, y, z), b in sorted(flat.items()):
        if get_block_meta(b)["shape"] != "slab":
            continue
        if parse_props(b).get("type", "bottom") == "bottom":
            below = flat.get((x, y - 1, z))
            if below and get_block_meta(below)["shape"] == "slab" and parse_props(below).get("type", "bottom") == "bottom":
                slab_issues.append(f"Floating 0.5-block slab gap at {(x, y, z)} over {below}")

    # 7. Zero stair headroom collisions
    stair_issues: List[str] = []
    for sx, sy, sz in stair_steps:
        for dy in (1, 2, 3):
            occ = flat.get((sx, sy + dy, sz))
            if occ is not None:
                stair_issues.append(f"Stair headroom at {(sx, sy + dy, sz)} blocked by {occ}")

    report = {
        "hygiene_1_windows_unblocked": {"ok": len(blocked_windows) == 0, "issues": blocked_windows[:10]},
        "hygiene_2_doors_unblocked": {"ok": len(blocked_doors) == 0, "issues": blocked_doors[:10]},
        "hygiene_3_fences_clean": {"ok": len(fence_issues) == 0, "issues": fence_issues[:10]},
        "hygiene_4_hanging_supports": {"ok": len(hanging_issues) == 0, "issues": hanging_issues[:10]},
        "hygiene_5_wall_supports": {"ok": len(wall_issues) == 0, "issues": wall_issues[:10]},
        "hygiene_6_no_slab_gaps": {"ok": len(slab_issues) == 0, "issues": slab_issues[:10]},
        "hygiene_7_stair_headroom": {"ok": len(stair_issues) == 0, "issues": stair_issues[:10]},
    }
    report["all_passed"] = all(report[k]["ok"] for k in report if k.startswith("hygiene_"))
    return report
