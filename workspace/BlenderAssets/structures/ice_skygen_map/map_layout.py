"""Master coordinate layout, organic island shapes, jump crossings, and shared helpers for ice_skygen_map.

Winding S-curve tier progression (7 islands, ~48-block diameter each, flat-bottomed caps at y=0,
walkable PvP deck at y=2, 2 asymmetric beacon generators per island, simple 2-3 block jumps between islands).
"""
from __future__ import annotations

import math
from dataclasses import dataclass
from typing import Dict, List, Optional, Sequence, Tuple

from voxel_core import VoxelWorld, fbm_2d, format_blockstate, value_noise_2d

DECK_Y = 2  # Flat-bottomed cap y=0, glacial crust y=1, main PvP walkable deck y=2


@dataclass(frozen=True)
class IslandSpec:
    idx: int
    slug: str
    title: str
    cx: int
    cz: int
    seed: int
    base_r: float
    # Polar harmonics: (amp2, ph2, amp3, ph3, amp4, ph4, amp5, ph5)
    harmonics: Tuple[float, float, float, float, float, float, float, float]
    # 2 asymmetric beacon generator offsets (dx, dz) relative to (cx, cz)
    gen_offsets: Tuple[Tuple[int, int], Tuple[int, int]]
    # Subtheme pedestal materials: (core_under, rim_floor, step_slab, corner_block)
    gen_theme: Tuple[str, str, str, str]


ISLANDS: Tuple[IslandSpec, ...] = (
    IslandSpec(
        idx=1,
        slug="frost_village",
        title="Frost Village & Sweeping Ice Spires",
        cx=-116,
        cz=78,
        seed=101,
        base_r=23.6,
        harmonics=(2.2, 0.4, 1.9, 1.2, 1.1, 2.5, 0.7, 0.8),
        gen_offsets=((-8, 9), (10, 6)),
        gen_theme=("blue_ice", "packed_ice", "smooth_quartz", "spruce_planks"),
    ),
    IslandSpec(
        idx=2,
        slug="crystal_grove",
        title="Crystal Ice-Canopy Grove",
        cx=-54,
        cz=62,
        seed=202,
        base_r=23.8,
        harmonics=(2.5, 1.3, 1.7, 2.7, 1.2, 0.6, 0.8, 1.9),
        gen_offsets=((-7, -10), (9, 8)),
        gen_theme=("blue_ice", "polished_diorite", "polished_diorite", "packed_ice"),
    ),
    IslandSpec(
        idx=3,
        slug="glacial_citadel",
        title="Glacial Citadel Ruins",
        cx=-4,
        cz=24,
        seed=303,
        base_r=23.7,
        harmonics=(2.1, 2.2, 2.0, 0.5, 1.3, 1.8, 0.7, 2.9),
        gen_offsets=((-10, -6), (9, 7)),
        gen_theme=("blue_ice", "polished_deepslate", "deepslate_brick", "chiseled_deepslate"),
    ),
    IslandSpec(
        idx=4,
        slug="amethyst_cavern",
        title="Amethyst Ice Cavern",
        cx=-26,
        cz=-36,
        seed=404,
        base_r=23.9,
        harmonics=(2.6, 0.9, 1.8, 2.1, 1.1, 3.1, 0.8, 0.4),
        gen_offsets=((-6, 10), (11, -5)),
        gen_theme=("amethyst_block", "calcite", "polished_deepslate", "budding_amethyst"),
    ),
    IslandSpec(
        idx=5,
        slug="shipwreck_cove",
        title="Frozen Nordic Shipwreck Cove",
        cx=28,
        cz=-70,
        seed=505,
        base_r=23.8,
        harmonics=(2.4, 2.7, 1.9, 1.5, 1.2, 0.9, 0.6, 2.2),
        gen_offsets=((-9, 7), (10, 5)),
        gen_theme=("sea_lantern", "packed_ice", "spruce", "blue_ice"),
    ),
    IslandSpec(
        idx=6,
        slug="thermal_springs",
        title="Thermal Ice Springs",
        cx=90,
        cz=-56,
        seed=606,
        base_r=23.7,
        harmonics=(2.3, 1.7, 2.1, 3.0, 1.0, 1.2, 0.7, 1.1),
        gen_offsets=((-8, -9), (10, -4)),
        gen_theme=("oxidized_copper", "prismarine_bricks", "oxidized_cut_copper", "polished_basalt"),
    ),
    IslandSpec(
        idx=7,
        slug="aurora_sanctum",
        title="Aurora Obelisk Sanctum",
        cx=128,
        cz=-4,
        seed=707,
        base_r=24.0,
        harmonics=(2.0, 0.6, 1.9, 2.4, 1.4, 0.4, 0.9, 1.6),
        gen_offsets=((-9, 8), (10, -7)),
        gen_theme=("blue_ice", "crying_obsidian", "smooth_quartz", "quartz_pillar"),
    ),
)

ISLAND_BY_IDX: Dict[int, IslandSpec] = {isl.idx: isl for isl in ISLANDS}

# Consecutive S-curve progression jump crossings
JUMP_PAIRS: Tuple[Tuple[int, int], ...] = (
    (1, 2),
    (2, 3),
    (3, 4),
    (4, 5),
    (5, 6),
    (6, 7),
)


def island_radius(isl: IslandSpec, angle: float) -> float:
    """Organic non-circular polar radius (~20.5..26.8, diameter ~48 blocks)."""
    a2, p2, a3, p3, a4, p4, a5, p5 = isl.harmonics
    r = (
        isl.base_r
        + a2 * math.cos(2.0 * angle + p2)
        + a3 * math.sin(3.0 * angle + p3)
        + a4 * math.cos(4.0 * angle + p4)
        + a5 * math.sin(5.0 * angle + p5)
    )
    # Add deterministic organic coastal noise along perimeter
    nx = math.cos(angle) * 1.45
    nz = math.sin(angle) * 1.45
    n = (fbm_2d(nx + isl.seed * 0.13, nz + isl.seed * 0.29, octaves=3, seed=isl.seed) - 0.5) * 3.4
    return max(19.0, min(27.5, r + n))


def island_contains(isl: IslandSpec, x: int, z: int, margin: float = 0.0) -> Tuple[bool, float, float]:
    """Returns (inside, edge_dist, radial_dist) for integer (x, z)."""
    dx = x - isl.cx
    dz = z - isl.cz
    dist = math.hypot(dx, dz)
    ang = math.atan2(dz, dx)
    rmax = island_radius(isl, ang) - margin
    return (dist <= rmax), (rmax - dist), dist


def jump_bearing(idx_a: int, idx_b: int) -> Tuple[float, float, float]:
    """Unit direction (ux, uz) and center-to-center distance from island A to island B."""
    a, b = ISLAND_BY_IDX[idx_a], ISLAND_BY_IDX[idx_b]
    dx, dz = float(b.cx - a.cx), float(b.cz - a.cz)
    dist = math.hypot(dx, dz)
    return dx / dist, dz / dist, dist


def island_jump_anchors(isl: IslandSpec) -> List[Tuple[float, float, float, float]]:
    """Returns list of (edge_x, edge_z, ux, uz) for every jump exit/entry connected to this island."""
    anchors: List[Tuple[float, float, float, float]] = []
    for a_id, b_id in JUMP_PAIRS:
        if a_id == isl.idx:
            ux, uz, _ = jump_bearing(a_id, b_id)
            ang = math.atan2(uz, ux)
            rmax = island_radius(isl, ang)
            anchors.append((isl.cx + ux * rmax, isl.cz + uz * rmax, ux, uz))
        elif b_id == isl.idx:
            ux, uz, _ = jump_bearing(b_id, a_id)
            ang = math.atan2(uz, ux)
            rmax = island_radius(isl, ang)
            anchors.append((isl.cx + ux * rmax, isl.cz + uz * rmax, ux, uz))
    return anchors


def world_gens(isl: IslandSpec) -> List[Tuple[int, int]]:
    return [(isl.cx + dx, isl.cz + dz) for dx, dz in isl.gen_offsets]


def dist_to_segment(px: float, pz: float, ax: float, az: float, bx: float, bz: float) -> float:
    vx, vz = bx - ax, bz - az
    wx, wz = px - ax, pz - az
    c1 = vx * wx + vz * wz
    if c1 <= 0.0:
        return math.hypot(px - ax, pz - az)
    c2 = vx * vx + vz * vz
    if c2 <= c1:
        return math.hypot(px - bx, pz - bz)
    t = c1 / c2
    return math.hypot(px - (ax + t * vx), pz - (az + t * vz))


def is_in_jump_corridor(isl: IslandSpec, x: int, z: int, half_width: float = 4.6) -> bool:
    """True if (x, z) is on an entry/exit jump landing pad or the lane connecting it to center."""
    for ex, ez, ux, uz in island_jump_anchors(isl):
        # Protect from 3 blocks outside rim inward toward center (r~6)
        ax, az = ex + ux * 3.0, ez + uz * 3.0
        bx, bz = isl.cx + ux * 6.0, isl.cz + uz * 6.0
        if dist_to_segment(x, z, ax, az, bx, bz) <= half_width:
            return True
    return False


def is_near_gen(isl: IslandSpec, x: int, z: int, radius: float = 4.2) -> bool:
    for gx, gz in world_gens(isl):
        if math.hypot(x - gx, z - gz) <= radius:
            return True
    return False


def is_safe_rim_spot(isl: IslandSpec, x: int, z: int, min_r: float = 13.0, edge_pad: float = 1.2) -> bool:
    """True if (x, z) sits on the island's scenic outer band away from gens and jump lanes."""
    inside, edge_d, dist = island_contains(isl, x, z, margin=edge_pad)
    if not inside or dist < min_r:
        return False
    if is_near_gen(isl, x, z, radius=5.0):
        return False
    if is_in_jump_corridor(isl, x, z, half_width=5.5):
        return False
    return True


def draw_sweeping_ice_spire(
    world: VoxelWorld,
    bx: int,
    by: int,
    bz: int,
    out_dx: float,
    out_dz: float,
    height: int,
    lean: float,
    base_r: float,
    zone: str,
    tip_block: str = "white_stained_glass",
    mid_glass: str = "light_blue_stained_glass",
    base_block: str = "blue_ice",
    mid_block: str = "packed_ice",
) -> None:
    """Draws a dramatic 6-connected outward-sweeping curved glacial spire (Reference #1 style).

    Thick icy root at base_r tapering smoothly to a crisp stained-glass & snow needle tip.
    All steps along the spine are strictly 6-connected so zero orphans ever occur.
    """
    nlen = math.hypot(out_dx, out_dz) or 1.0
    ux, uz = out_dx / nlen, out_dz / nlen
    steps = max(height * 3, 24)
    prev_cell: Optional[Tuple[int, int, int]] = None

    def _choose_block(t: float, rx: float, ry: float, rz: float) -> str:
        n = value_noise_2d(rx * 0.45 + ry * 0.23, rz * 0.45 - ry * 0.19, seed=713)
        if t < 0.28:
            return base_block if n < 0.62 else mid_block
        if t < 0.62:
            if n < 0.28:
                return base_block
            if n < 0.72:
                return mid_block
            return mid_glass
        if t < 0.84:
            if n < 0.35:
                return mid_block
            if n < 0.78:
                return mid_glass
            return "cyan_stained_glass"
        return tip_block if n < 0.68 else "snow_block"

    for i in range(steps + 1):
        t = i / float(steps)
        # Slight upward curve that sweeps progressively outward
        curve = t * t * lean
        fx = bx + ux * curve
        fy = by + t * height
        fz = bz + uz * curve
        rad = base_r * ((1.0 - t) ** 1.18)

        cx, cy, cz = int(round(fx)), int(round(fy)), int(round(fz))
        if prev_cell is not None:
            px, py, pz = prev_cell
            while py != cy:
                py += 1 if cy > py else -1
                world.set(px, py, pz, _choose_block(t, px, py, pz), zone)
            while px != cx:
                px += 1 if cx > px else -1
                world.set(px, py, pz, _choose_block(t, px, py, pz), zone)
            while pz != cz:
                pz += 1 if cz > pz else -1
                world.set(px, py, pz, _choose_block(t, px, py, pz), zone)
        prev_cell = (cx, cy, cz)

        ri = int(math.ceil(rad))
        if ri <= 0:
            world.set(cx, cy, cz, _choose_block(t, cx, cy, cz), zone)
        else:
            for dx in range(-ri, ri + 1):
                for dz in range(-ri, ri + 1):
                    for dy in range(-1, 2):
                        d = math.sqrt(dx * dx + dz * dz + (dy * 0.9) ** 2)
                        if d <= rad + 0.15:
                            wx, wy, wz = cx + dx, cy + dy, cz + dz
                            if wy >= by:
                                world.set(wx, wy, wz, _choose_block(t, wx, wy, wz), zone)


def place_pillar_lantern(
    world: VoxelWorld,
    x: int,
    z: int,
    base_y: int = DECK_Y,
    post_block: str = "spruce_fence",
    base_block: str = "packed_ice",
    soul: bool = True,
    height: int = 3,
    zone: str = "01_Terrain_And_Jumps",
) -> None:
    """Places a clean, validation-safe lantern post (solid plinth + fences + standing lantern)."""
    world.set(x, base_y, z, base_block, zone)
    for dy in range(1, height + 1):
        world.set(x, base_y + dy, z, post_block, zone)
    world.lantern(x, base_y + height + 1, z, soul=soul, hanging=False, zone=zone)


def place_snow_cap_if_open(world: VoxelWorld, x: int, y: int, z: int, layers: int, zone: str) -> None:
    if world.get(x, y, z) is None and world.is_full_opaque(x, y - 1, z):
        world.snow_layer(x, y, z, layers=layers, zone=zone)


def draw_6conn_voxels(
    world: VoxelWorld,
    pts: Sequence[Tuple[int, int, int]],
    block_fn,
    zone: str,
    overwrite: bool = True,
) -> None:
    """Connects a sequence of 3D integer points strictly via 6-way face-connected steps."""
    if not pts:
        return
    for i, p in enumerate(pts):
        if i == 0:
            world.set(p[0], p[1], p[2], block_fn(0.0, p[0], p[1], p[2]), zone, overwrite=overwrite)
            continue
        px, py, pz = pts[i - 1]
        cx, cy, cz = p
        t = i / float(max(1, len(pts) - 1))
        while py != cy:
            py += 1 if cy > py else -1
            world.set(px, py, pz, block_fn(t, px, py, pz), zone, overwrite=overwrite)
        while px != cx:
            px += 1 if cx > px else -1
            world.set(px, py, pz, block_fn(t, px, py, pz), zone, overwrite=overwrite)
        while pz != cz:
            pz += 1 if cz > pz else -1
            world.set(px, py, pz, block_fn(t, px, py, pz), zone, overwrite=overwrite)
