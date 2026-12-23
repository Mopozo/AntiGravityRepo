"""Section 01: Flat-bottom (y=0) 22-block diameter Aquatic/Prismarine Skygen island terrain,
open PvP arena floor mosaic, and contained outer-rim structure_void tide pools.
"""
from __future__ import annotations

import math
from typing import Set, Tuple

from voxel_core import ISLAND_CX, ISLAND_CZ, VoxelWorld, fbm_2d, format_blockstate

ZONE = "01_Terrain"

# Contained outer-rim tide pools (y=1 structure_void water placeholders over y=0 solid bed)
NNW_POOL: Set[Tuple[int, int]] = {
    (-3, -7), (-2, -7), (-1, -7), (0, -7),
    (-3, -8), (-2, -8), (-1, -8), (0, -8), (1, -8),
    (-2, -9), (-1, -9),
}
ESE_POOL: Set[Tuple[int, int]] = {
    (6, 2), (7, 2),
    (6, 3), (7, 3), (8, 3),
    (6, 4), (7, 4), (8, 4),
    (6, 5), (7, 5),
}
WSW_POOL: Set[Tuple[int, int]] = {
    (-8, -1), (-7, -1),
    (-9, 0), (-8, 0), (-7, 0),
    (-9, 1), (-8, 1), (-7, 1),
    (-8, 2),
}
ALL_POOLS: Set[Tuple[int, int]] = NNW_POOL | ESE_POOL | WSW_POOL


def island_radius_at(x: int, z: int) -> float:
    dx = x - ISLAND_CX
    dz = z - ISLAND_CZ
    theta = math.atan2(dz, dx)
    # Subtle organic shoreline lobes staying within [-11..10] (~22 block diameter)
    wobble = 0.45 * math.sin(3.0 * theta + 0.5) + 0.28 * math.cos(5.0 * theta - 0.9)
    return 10.65 + wobble


def in_footprint(x: int, z: int) -> bool:
    if not (-11 <= x <= 10 and -11 <= z <= 10):
        return False
    r = math.hypot(x - ISLAND_CX, z - ISLAND_CZ)
    return r <= island_radius_at(x, z)


def _ensure_pool_containment(footprint: Set[Tuple[int, int]]) -> Set[Tuple[int, int]]:
    """Guarantee every pool cell has all 4 cardinal neighbors inside the y=1 island deck."""
    contained: Set[Tuple[int, int]] = set()
    for x, z in ALL_POOLS:
        if (x, z) not in footprint:
            continue
        if all((x + dx, z + dz) in footprint for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            contained.add((x, z))
    return contained


def build(world: VoxelWorld) -> None:
    footprint: Set[Tuple[int, int]] = {
        (x, z) for z in range(-11, 11) for x in range(-11, 11) if in_footprint(x, z)
    }
    pool_cells = _ensure_pool_containment(footprint)

    # 1. Flat y=0 crust + y=1 main PvP arena deck
    for x, z in sorted(footprint):
        r = math.hypot(x - ISLAND_CX, z - ISLAND_CZ)
        n = fbm_2d(x * 0.28, z * 0.28, octaves=3, seed=42)

        # y=0 watertight bottom crust (never below y=0)
        if (x, z) in pool_cells:
            # Glowing sea_lantern hotspots under pool centers, prismarine bed otherwise
            bed_block = "sea_lantern" if ((x, z) in {(-1, -8), (7, 3), (-8, 0)}) else "prismarine"
            world.set(x, 0, z, bed_block, ZONE)
            world.void_water(x, 1, z, ZONE)
            continue

        # Solid foundation at y=0
        if r >= 9.3:
            world.set(x, 0, z, "dark_prismarine", ZONE)
        elif n > 0.56:
            world.set(x, 0, z, "prismarine_bricks", ZONE)
        else:
            world.set(x, 0, z, "prismarine", ZONE)

        # Walkable y=1 PvP deck with clean aquatic temple inlay
        if -1 <= x <= 0 and -1 <= z <= 0:
            # Central 2x2 sunken glow compass core (flush walkable grate over sea_lantern)
            world.set(x, 0, z, "sea_lantern", ZONE)
            world.set(x, 1, z, "oxidized_copper_grate", ZONE)
        elif abs(r - 2.3) <= 0.55:
            # Inner temple medallion ring
            world.set(x, 1, z, "dark_prismarine" if (x + z) % 2 == 0 else "chiseled_quartz_block", ZONE)
        elif abs(r - 5.4) <= 0.45:
            # Outer PvP arena ring border
            world.set(x, 1, z, "dark_prismarine" if n < 0.62 else "oxidized_copper", ZONE)
        elif (-2 <= x <= 1 and 2 <= z <= 9) or (2 <= abs(x) <= 7 and -1 <= z <= 0 and r <= 7.5):
            # Clean continuous temple walkway runners (avoid harsh zebra striping)
            if x in (-1, 0) and z >= 2:
                world.set(x, 1, z, "prismarine_bricks" if z < 8 else "calcite", ZONE)
            elif abs(x) in (1, 2) and z >= 3 and z % 3 == 0:
                world.set(x, 1, z, "dark_prismarine", ZONE)
            else:
                world.set(x, 1, z, "prismarine_bricks" if n > 0.36 else "prismarine", ZONE)
        elif r >= 9.2:
            # Outer shore ring
            world.set(x, 1, z, "dark_prismarine" if n < 0.55 else "oxidized_cut_copper", ZONE)
        else:
            # Clean primary arena stone blend
            if n > 0.64:
                world.set(x, 1, z, "prismarine_bricks", ZONE)
            elif n < 0.34:
                world.set(x, 1, z, "weathered_cut_copper" if r > 6.5 else "prismarine", ZONE)
            else:
                world.set(x, 1, z, "prismarine", ZONE)

    # 2. Gentle outer-rim step relief at y=2 (only at r >= 9.4, keeping South entry & pool edges clean)
    for x, z in sorted(footprint):
        if (x, z) in pool_cells:
            continue
        # Keep wide South PvP entryway (-3..2, z >= 6) completely flat at y=1
        if -3 <= x <= 2 and z >= 6:
            continue
        # Keep gen clearance zones flat
        if (abs(x - (-5)) <= 2 and abs(z - 4) <= 2) or (abs(x - 5) <= 2 and abs(z - (-3)) <= 2):
            continue
        # Do not block pool edges next to central arena
        r = math.hypot(x - ISLAND_CX, z - ISLAND_CZ)
        if r < 9.55:
            continue
        # Only place subtle 0.5-block rim curb on outer edge (never forming tall enclosing walls)
        n = fbm_2d(x * 0.45, z * 0.45, octaves=2, seed=91)
        if n > 0.50:
            mat = "oxidized_cut_copper" if n > 0.68 else ("dark_prismarine" if (x + z) % 2 == 0 else "prismarine_brick")
            world.slab(x, 2, z, mat, "bottom", ZONE)
        elif n < 0.25 and r >= 10.0:
            # Occasional stair facing inward toward center for smooth shoreline bevel
            dx, dz = ISLAND_CX - x, ISLAND_CZ - z
            facing = ("east" if dx > 0 else "west") if abs(dx) >= abs(dz) else ("south" if dz > 0 else "north")
            world.stair(x, 2, z, "prismarine", facing, "bottom", ZONE)
