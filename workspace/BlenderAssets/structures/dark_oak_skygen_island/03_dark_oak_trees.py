"""Section 03: Two rim-hugging gnarled Dark Oak trees with high vaulted canopies for open PvP headroom."""
from __future__ import annotations

import math
from typing import Tuple

from voxel_core import (
    GEN_EAST_CENTER,
    GEN_WEST_CENTER,
    VoxelWorld,
    fbm_2d,
    hash2,
    in_island_footprint,
)

ZONE = "03_Dark_Oak_Trees"


def _in_gen_sky_column(x: int, z: int) -> bool:
    """Keep direct sky above both 3x3 gen pedestals completely unobstructed."""
    for gx, _, gz in (GEN_WEST_CENTER, GEN_EAST_CENTER):
        if abs(x - gx) <= 1 and abs(z - gz) <= 1:
            return True
    return False


def _pick_canopy_leaf(x: int, y: int, z: int, cy: float, ry: float) -> str:
    """Organic multi-tone dark oak canopy palette (deep core, sunlit crown highlights)."""
    n = fbm_2d(x * 0.42 + y * 0.19, z * 0.42 - y * 0.17, 2, seed=211)
    h = hash2(x * 13 + y * 7, z * 11 - y * 5, 223)
    rel_y = (y - cy) / max(ry, 1.0)
    if rel_y < -0.25 and h > 0.64:
        return "spruce"
    if rel_y > 0.25 and n > 0.58:
        return "azalea" if h > 0.68 else "oak"
    if h > 0.88:
        return "oak"
    if h < 0.10:
        return "spruce"
    return "dark_oak"


def _add_leaf_cloud(
    world: VoxelWorld,
    cx: float, cy: float, cz: float,
    rx: float, ry: float, rz: float,
    seed: int = 300,
    min_y: int = 7,
) -> None:
    """Sculpts a billowing, asymmetrical dark-oak canopy cloud with generous PvP headroom below."""
    x0, x1 = math.floor(cx - rx - 1), math.ceil(cx + rx + 1)
    y0, y1 = max(min_y, math.floor(cy - ry - 1)), math.ceil(cy + ry + 1)
    z0, z1 = math.floor(cz - rz - 1), math.ceil(cz + rz + 1)

    for y in range(y0, y1 + 1):
        for z in range(z0, z1 + 1):
            for x in range(x0, x1 + 1):
                if _in_gen_sky_column(x, z):
                    continue
                dy = (y - cy) / ry
                dy *= 1.15 if dy > 0.0 else 1.28
                dist_sq = ((x - cx) / rx) ** 2 + dy ** 2 + ((z - cz) / rz) ** 2
                n = fbm_2d(x * 0.48 + y * 0.23, z * 0.48 + y * 0.17, 2, seed=seed)
                thresh = 0.92 + (n - 0.5) * 0.44
                if dist_sq <= thresh:
                    if world.get(x, y, z) is None:
                        kind = _pick_canopy_leaf(x, y, z, cy, ry)
                        world.leaf(x, y, z, kind, ZONE, overwrite=False)


def _add_leaf_drapes_and_vines(
    world: VoxelWorld,
    x_range: Tuple[int, int],
    z_range: Tuple[int, int],
    y_min: int,
    y_max: int,
    seed: int,
) -> None:
    """Adds subtle high-clearance (y>=6) leaf fringes & face-attached vines under outer canopy edges."""
    for z in range(z_range[0], z_range[1] + 1):
        for x in range(x_range[0], x_range[1] + 1):
            if _in_gen_sky_column(x, z):
                continue
            lowest_leaf_y = None
            for y in range(y_min, y_max + 1):
                b = world.get(x, y, z)
                if b and b.endswith("_leaves[persistent=true]"):
                    lowest_leaf_y = y
                    break
            if lowest_leaf_y is None or lowest_leaf_y <= y_min:
                continue
            air_sides = sum(
                1 for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))
                if world.get(x + dx, lowest_leaf_y, z + dz) is None
            )
            if air_sides == 0:
                continue
            h = hash2(x, z, seed)
            if h > 0.78 and world.get(x, lowest_leaf_y - 1, z) is None:
                # Keep at least 5 full blocks of open air above y=1 PvP floor
                if lowest_leaf_y - 1 >= 7:
                    world.leaf(x, lowest_leaf_y - 1, z, "dark_oak", ZONE, overwrite=False)
            elif h < 0.14 and lowest_leaf_y >= 7:
                for dx, dz in ((0, 1), (1, 0), (-1, 0), (0, -1)):
                    vx, vz = x + dx, z + dz
                    if _in_gen_sky_column(vx, vz):
                        continue
                    if world.get(vx, lowest_leaf_y, vz) is None:
                        if world.vine_auto(vx, lowest_leaf_y, vz, ZONE):
                            if h < 0.06 and lowest_leaf_y - 1 >= 6 and world.get(vx, lowest_leaf_y - 1, vz) is None:
                                world.vine_auto(vx, lowest_leaf_y - 1, vz, ZONE)
                        break


def _build_hero_ancient_dark_oak(world: VoxelWorld) -> None:
    """Grand Ancient Dark Oak anchored tight on the NNW outer rim (x in [-4..-3], z in [-8..-7], y=2..14)."""
    # Sturdy grounded 2x2 trunk core on the NNW outer rim
    for y in range(2, 6):
        for dz in (-8, -7):
            for dx in (-4, -3):
                world.wood(dx, y, dz, "dark_oak", "y", ZONE)

    # Organic upper trunk twist rising cleanly overhead at y=6..8
    for dx, dz in ((-4, -8), (-3, -8), (-4, -7), (-3, -7)):
        world.wood(dx, 6, dz, "dark_oak", "y", ZONE)
    for dx, dz in ((-4, -8), (-3, -8), (-3, -7), (-2, -7)):
        world.wood(dx, 7, dz, "dark_oak", "y", ZONE)
    for dx, dz in ((-3, -8), (-3, -7), (-2, -7)):
        world.wood(dx, 8, dz, "dark_oak", "y", ZONE)

    # Compact organic buttress roots hugging the rim mound (zero arena encroachment!)
    roots = [
        ((-4, 4, -7), (-5, 3, -7), (-5, 2, -7)),
        ((-3, 4, -7), (-2, 3, -7), (-2, 2, -7)),
        ((-3, 3, -7), (-3, 2, -6)),
        ((-4, 3, -8), (-5, 2, -8)),
    ]
    if in_island_footprint(-4, -9):
        roots.append(((-4, 3, -8), (-4, 2, -9)))
    if in_island_footprint(-2, -8):
        roots.append(((-3, 3, -8), (-2, 2, -8)))
    for rpts in roots:
        world.draw_6conn_limb(rpts, "dark_oak_wood", ZONE)

    # Smooth wooden root-toe flares & upper trunk collar knees (sculpted gnarled silhouette)
    if world.is_full_opaque(-4, 1, -6):
        world.stair(-4, 2, -6, "dark_oak", "north", "bottom", ZONE, overwrite=False)
    if world.is_full_opaque(-2, 1, -6):
        world.slab(-2, 2, -6, "dark_oak", "bottom", ZONE, overwrite=False)
    if world.is_full_opaque(-5, 1, -6):
        world.slab(-5, 2, -6, "dark_oak", "bottom", ZONE, overwrite=False)
    # Inverted collar braces strictly tucked directly beneath solid bough blocks for organic taper
    world.stair(-5, 7, -7, "dark_oak", "east", "top", ZONE, overwrite=False)
    world.stair(-2, 6, -7, "dark_oak", "west", "top", ZONE, overwrite=False)

    # High vaulted organic boughs (all y >= 7 so players fight effortlessly underneath!)
    world.draw_6conn_limb([(-4, 7, -7), (-6, 8, -7), (-7, 9, -6)], "dark_oak_wood", ZONE)
    world.draw_6conn_limb([(-2, 7, -7), (0, 8, -7), (1, 9, -7)], "dark_oak_wood", ZONE)
    world.draw_6conn_limb([(-3, 8, -7), (-3, 9, -5), (-2, 10, -4)], "dark_oak_wood", ZONE)
    world.draw_6conn_limb([(-3, 8, -8), (-3, 10, -7), (-4, 10, -7)], "dark_oak_wood", ZONE)

    # Layered billowing dark-oak canopy clouds (min_y >= 7..8 for massive clearance!)
    _add_leaf_cloud(world, -3.2, 11.4, -7.2, 3.6, 2.3, 3.0, seed=301, min_y=8)
    _add_leaf_cloud(world, -6.5, 9.8, -6.2, 2.7, 1.9, 2.5, seed=317, min_y=7)
    _add_leaf_cloud(world, 0.6, 10.1, -7.2, 2.9, 1.9, 2.4, seed=331, min_y=7)
    _add_leaf_cloud(world, -2.2, 10.6, -4.5, 2.4, 1.6, 2.0, seed=347, min_y=8)

    # Warm hanging woodland lantern tucked cleanly under high South bough (-3, 9, -5)
    world.lantern(-3, 8, -5, hanging=True, zone=ZONE, overwrite=True)


def _build_east_leaning_dark_oak(world: VoxelWorld) -> None:
    """Graceful rim-hugging leaning Dark Oak on the ENE outer rim (x in [6..7], z in [-6..-5], y=2..11)."""
    # Compact 3-block L-shaped gnarled trunk perched strictly on the ENE outer rim
    for y in range(2, 5):
        for dx, dz in ((6, -6), (6, -5), (7, -5)):
            world.wood(dx, y, dz, "dark_oak", "y", ZONE)

    # Organic lean gently East-North as it rises (no awkward floating shelf block under the lantern!)
    for dx, dz in ((6, -6), (6, -5), (7, -5)):
        world.wood(dx, 5, dz, "dark_oak", "y", ZONE)
    for dx, dz in ((6, -6), (7, -5), (7, -6)):
        if in_island_footprint(dx, dz):
            world.wood(dx, 6, dz, "dark_oak", "y", ZONE)
    world.wood(7, 7, -5, "dark_oak", "y", ZONE)

    # Tight rim root anchors (never entering NE Gen walking ring z in [-4..0])
    world.draw_6conn_limb([(6, 3, -6), (5, 2, -6)], "dark_oak_wood", ZONE)
    if in_island_footprint(8, -5):
        world.draw_6conn_limb([(7, 3, -5), (8, 2, -5)], "dark_oak_wood", ZONE)
    if world.is_full_opaque(6, 1, -4):
        world.stair(6, 2, -4, "dark_oak", "north", "bottom", ZONE, overwrite=False)
    if world.is_full_opaque(7, 1, -4):
        world.slab(7, 2, -4, "dark_oak", "bottom", ZONE, overwrite=False)

    # Two high sweeping boughs (all y >= 7)
    world.draw_6conn_limb([(7, 7, -5), (7, 7, -4), (8, 7, -3), (8, 8, -2)], "dark_oak_wood", ZONE)
    world.draw_6conn_limb([(6, 6, -6), (5, 7, -7), (4, 8, -7)], "dark_oak_wood", ZONE)

    # High billowing asymmetric canopy clouds (min_y = 7, keeping NE Gen sky 100% open)
    _add_leaf_cloud(world, 6.6, 9.2, -5.4, 2.9, 2.0, 2.6, seed=401, min_y=7)
    _add_leaf_cloud(world, 8.0, 8.7, -2.5, 2.1, 1.5, 2.0, seed=419, min_y=7)
    _add_leaf_cloud(world, 4.4, 9.1, -7.2, 2.4, 1.7, 2.1, seed=433, min_y=7)

    # Warm hanging woodland lantern dangling freely beneath high bough (7, 7, -4)
    world.lantern(7, 6, -4, hanging=True, zone=ZONE, overwrite=True)


def build(world: VoxelWorld) -> None:
    _build_hero_ancient_dark_oak(world)
    _build_east_leaning_dark_oak(world)
    # Soft high-clearance leaf fringes & attached vines well above PvP jump height
    _add_leaf_drapes_and_vines(world, (-11, 10), (-11, 0), 6, 12, seed=577)
