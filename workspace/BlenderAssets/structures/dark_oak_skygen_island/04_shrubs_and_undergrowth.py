"""Section 04: Rim-hugging woodland shrub accents & zero-collision PvP meadow groundcover."""
from __future__ import annotations

import math

from voxel_core import (
    VoxelWorld,
    base_block_name,
    dist_from_center,
    fbm_2d,
    hash2,
    in_gen_clearance,
    in_island_footprint,
    is_spawn_landing,
    is_trail,
    island_edge_radius,
)

ZONE = "04_Shrubs_And_Undergrowth"

_SOIL_BASES = {"grass_block", "moss_block", "podzol", "dirt", "coarse_dirt", "rooted_dirt"}


def _can_place_rim_shrub(x: int, z: int) -> bool:
    if not in_island_footprint(x, z):
        return False
    if in_gen_clearance(x, z, margin=1) or is_spawn_landing(x, z) or is_trail(x, z):
        return False
    # Strictly keep solid bushes on the outer perimeter (r >= 7.5) so the PvP arena stays wide open!
    if dist_from_center(x, z) < 7.5:
        return False
    return True


def _pick_shrub_leaf(x: int, y: int, z: int, seed: int, flowering_bias: float = 0.28) -> str:
    h = hash2(x * 17 + y * 5, z * 13 - y * 7, seed)
    if h < flowering_bias:
        return "flowering_azalea"
    if h < flowering_bias + 0.34:
        return "azalea"
    if h < flowering_bias + 0.50:
        return "oak"
    return "dark_oak"


def _place_rim_bush(
    world: VoxelWorld,
    cx: float, cz: float,
    rx: float, rz: float,
    max_height: int,
    seed: int,
    flowering_bias: float = 0.28,
) -> None:
    """Sculpts a compact outer-rim shrub accent (never encroaching into the central PvP floor)."""
    x0, x1 = math.floor(cx - rx - 1), math.ceil(cx + rx + 1)
    z0, z1 = math.floor(cz - rz - 1), math.ceil(cz + rz + 1)

    for z in range(z0, z1 + 1):
        for x in range(x0, x1 + 1):
            if not _can_place_rim_shrub(x, z):
                continue
            d = math.hypot((x - cx) / rx, (z - cz) / rz)
            n = fbm_2d(x * 0.55, z * 0.55, 2, seed=seed)
            if d > 1.0 + (n - 0.5) * 0.30:
                continue
            surf_y = world.top_solid_y(x, z, max_y=3)
            if surf_y is None:
                continue
            below = world.get(x, surf_y, z)
            if not below or base_block_name(below) not in _SOIL_BASES:
                continue
            if world.get(x, surf_y + 1, z) is not None:
                continue

            h_col = max_height if d < 0.45 else 1
            for dy in range(1, h_col + 1):
                y = surf_y + dy
                if world.get(x, y, z) is not None:
                    break
                kind = _pick_shrub_leaf(x, y, z, seed + dy * 31, flowering_bias=flowering_bias)
                world.leaf(x, y, z, kind, ZONE, overwrite=False)

            top_y = surf_y + h_col + 1
            if world.get(x, top_y, z) is None and h_col == 1 and hash2(x, z, seed + 71) > 0.72:
                world.set(x, top_y, z, "moss_carpet", ZONE, overwrite=False)


def _populate_open_meadow_flora(world: VoxelWorld) -> None:
    """Adds zero-collision PvP-safe ground details (sparse ferns, short grass, moss carpet & rim azaleas)."""
    for z in range(-10, 10):
        for x in range(-10, 10):
            if not in_island_footprint(x, z):
                continue
            if in_gen_clearance(x, z, margin=1) or is_spawn_landing(x, z) or is_trail(x, z):
                continue
            surf_y = world.top_solid_y(x, z, max_y=3)
            if surf_y is None or world.get(x, surf_y + 1, z) is not None:
                continue
            below = world.get(x, surf_y, z)
            if not below:
                continue
            bname = base_block_name(below)
            if bname not in _SOIL_BASES:
                continue

            d_center = dist_from_center(x, z)
            edge_gap = island_edge_radius(x, z) - d_center
            h = hash2(x, z, 653)
            n = fbm_2d(x * 0.38, z * 0.38, 2, seed=677)

            # Deep North back rim (z <= -7): shaded woodland ferns & subtle rim azalea accents
            # Keep foreground directly in front of the North fallen log (x in [1..4], z == -7) low & readable
            if z <= -7:
                if z == -7 and 1 <= x <= 4:
                    if h < 0.45:
                        world.set(x, surf_y + 1, z, "moss_carpet", ZONE)
                    elif h < 0.70:
                        world.set(x, surf_y + 1, z, "fern", ZONE)
                    continue
                if h < 0.24:
                    if not world.tall_plant(x, surf_y + 1, z, "large_fern", ZONE):
                        world.set(x, surf_y + 1, z, "fern", ZONE)
                elif h < 0.44:
                    world.set(x, surf_y + 1, z, "fern", ZONE)
                elif h < 0.60 and edge_gap < 1.6:
                    world.set(x, surf_y + 1, z, "azalea" if n > 0.45 else "flowering_azalea", ZONE)
                elif h < 0.76:
                    world.set(x, surf_y + 1, z, "moss_carpet", ZONE)
                continue

            # Outer meadow lip (non-blocking pass-through ferns, flowers & moss carpets — NO berry bushes!)
            if edge_gap < 1.5:
                if h < 0.22:
                    world.set(x, surf_y + 1, z, "fern", ZONE)
                elif h < 0.38:
                    world.set(x, surf_y + 1, z, "short_grass", ZONE)
                elif h < 0.52:
                    world.set(x, surf_y + 1, z, "moss_carpet", ZONE)
                elif h < 0.62 and bname == "grass_block":
                    world.set(x, surf_y + 1, z, "allium" if n > 0.55 else "lily_of_the_valley", ZONE)
                continue

            # Open PvP fighting glade: ultra-clean, sparse zero-collision tufts only (~18% coverage)
            if h < 0.08:
                world.set(x, surf_y + 1, z, "short_grass", ZONE)
            elif h < 0.13:
                world.set(x, surf_y + 1, z, "fern", ZONE)
            elif h < 0.17:
                world.set(x, surf_y + 1, z, "moss_carpet", ZONE)
            elif h < 0.20 and bname == "grass_block" and d_center > 4.2:
                world.set(x, surf_y + 1, z, "lily_of_the_valley", ZONE)


def build(world: VoxelWorld) -> None:
    # Only compact outer-rim woodland shrub accents (zero enclosing SW/SE/W/E walls!)
    # 1. Back North rim pockets tucked tightly behind & between the 2 oaks (z <= -7)
    _place_rim_bush(world, -6.8, -7.2, 1.7, 1.3, max_height=2, seed=709, flowering_bias=0.25)
    _place_rim_bush(world, -0.6, -9.0, 1.8, 1.2, max_height=2, seed=719, flowering_bias=0.22)
    _place_rim_bush(world, 4.6, -8.2, 1.7, 1.3, max_height=2, seed=727, flowering_bias=0.28)

    # 2. Subtle single-block asymmetric rim accents on far WNW and far ESE lips
    _place_rim_bush(world, -9.0, -3.5, 1.3, 1.5, max_height=1, seed=659, flowering_bias=0.35)
    _place_rim_bush(world, 8.2, 4.6, 1.4, 1.3, max_height=1, seed=683, flowering_bias=0.35)

    # 3. Clean zero-collision PvP meadow details
    _populate_open_meadow_flora(world)
