"""Section 05: Fallen pink petals beneath the cherry canopy and outer-rim floral accents."""
from __future__ import annotations

import math

from voxel_core import (
    BENCH_ORIGIN,
    LAMP_SPOTS,
    SWING_SPOTS,
    VoxelWorld,
    dist_from_center,
    fbm_2d,
    format_blockstate,
    hash2,
    in_gen_pedestal,
    in_island_footprint,
    is_spawn_landing,
    is_trail,
)

ZONE = "05_Flora_And_Petals"
_FACINGS = ("north", "east", "south", "west")


def _occupied_ground(world: VoxelWorld, x: int, z: int) -> bool:
    if (x, 2, z) in world.cells:
        return True
    if (x, 1, z) not in world.cells:
        return True
    if in_gen_pedestal(x, z, pad=1):
        return True
    if (x, z) in SWING_SPOTS:
        return True
    if z == BENCH_ORIGIN[1] and BENCH_ORIGIN[0] - 1 <= x <= BENCH_ORIGIN[0] + 3:
        return True
    for lx, lz, dx, dz in LAMP_SPOTS:
        if (x, z) in ((lx, lz), (lx + dx, lz + dz)):
            return True
    return False


def build(world: VoxelWorld) -> None:
    """Places zero-obstruction pink_petals beneath the canopy and compact outer-rim flowers."""
    # 1. Fallen pink_petals (walk-through carpet-like blossom drifts) — keep ~24 clusters so PvP stays crisp
    for z in range(-10, 10):
        for x in range(-10, 10):
            if not in_island_footprint(x, z) or _occupied_ground(world, x, z):
                continue
            if is_trail(x, z) or is_spawn_landing(x, z):
                continue
            d = dist_from_center(x, z)
            if d < 2.6 or d > 9.3:
                continue
            n = fbm_2d(x * 0.48, z * 0.48, 2, seed=211)
            h = hash2(x, z, 223)
            # Natural petal drifts concentrated near bench, swing, and outer rim (preserving >=75% open PvP)
            if (d <= 3.1 and h > 0.72) or (d >= 7.8 and n > 0.56 and h > 0.62):
                amt = 1 + int(h * 4) % 4
                facing = _FACINGS[int(hash2(x, z, 229) * 4) % 4]
                world.set(
                    x, 2, z,
                    format_blockstate("pink_petals", {"facing": facing, "flower_amount": str(amt)}),
                    ZONE,
                    overwrite=False,
                )
            elif 2.3 <= d <= 3.4 and h > 0.78:
                world.set(x, 2, z, "moss_carpet", ZONE, overwrite=False)

    # 2. Compact outer-rim botanical accents (r >= 8.3 only, never in PvP lanes)
    rim_accents = [
        (-8, -4, "flowering_azalea"),
        (-9, -1, "pink_tulip"),
        (-7,  6, "pink_tulip"),
        ( 7, -6, "flowering_azalea"),
        ( 8, -3, "white_tulip"),
        ( 6,  7, "pink_tulip"),
        (-2, -9, "short_grass"),
        ( 2, -9, "short_grass"),
        ( 8,  3, "short_grass"),
    ]
    for fx, fz, blk in rim_accents:
        if in_island_footprint(fx, fz) and not _occupied_ground(world, fx, fz):
            world.set(fx, 2, fz, blk, ZONE, overwrite=False)

    # 3. Two lush 2-tall peony bushes strictly on far outer rim ledges
    peony_spots = [
        (-8, 5),
        (6, -7),
    ]
    for px, pz in peony_spots:
        if in_island_footprint(px, pz) and not _occupied_ground(world, px, pz):
            if (px, 3, pz) not in world.cells:
                world.set(px, 2, pz, "minecraft:peony[half=lower]", ZONE)
                world.set(px, 3, pz, "minecraft:peony[half=upper]", ZONE)
