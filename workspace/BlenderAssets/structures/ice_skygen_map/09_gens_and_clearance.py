"""09_gens_and_clearance.py — Places all 14 styled beacon generators (2 per island) & enforces PvP/sky clearances.

Guarantees:
  - 2 asymmetrically staggered 3x3 auto-step beacon pedestals on every island (14 beacons total)
  - 100% open sky column directly above every beacon (y >= 4)
  - Unobstructed 5x5 fighting buffer around every generator pedestal (y=3..6)
  - Unobstructed entry/exit jump landings & stepping-stone paths across all 6 inter-island crossings
"""
from __future__ import annotations

import math

from map_layout import (
    DECK_Y,
    ISLANDS,
    ISLAND_BY_IDX,
    JUMP_PAIRS,
    IslandSpec,
    island_jump_anchors,
    island_radius,
    jump_bearing,
    world_gens,
)
from voxel_core import VoxelWorld

ZONE = "09_Beacon_Generators"


def _place_island_beacon_gen(world: VoxelWorld, isl: IslandSpec, gx: int, gz: int) -> None:
    core_under, rim_floor, step_slab, corner_block = isl.gen_theme

    # 1. Clear a generous 5x5 PvP breathing zone (y=3..6) around the pedestal so combat never snags
    world.clear_box(gx - 2, DECK_Y + 1, gz - 2, gx + 2, DECK_Y + 4, gz + 2)
    # 2. Clear the entire open sky beam column above the beacon (y=4..38)
    world.clear_box(gx, DECK_Y + 2, gz, gx, world.bounds_y[1], gz)

    # 3. Solid flat-bottomed 3x3 foundation & styled floor inlay (y=0..2)
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            wx, wz = gx + dx, gz + dz
            world.set(wx, 0, wz, "blue_ice", ZONE)
            world.set(wx, 1, wz, "packed_ice", ZONE)
            if dx == 0 and dz == 0:
                world.set(wx, DECK_Y, wz, core_under, ZONE)
            elif abs(dx) == 1 and abs(dz) == 1:
                world.set(wx, DECK_Y, wz, corner_block, ZONE)
            else:
                world.set(wx, DECK_Y, wz, rim_floor, ZONE)

    # 4. Subtle glowing corner floor inlays at (±2, ±2) flush in the deck for unmistakable visibility
    for sx in (-2, 2):
        for sz in (-2, 2):
            wx, wz = gx + sx, gz + sz
            if world.get(wx, DECK_Y, wz) is not None:
                world.set(wx, DECK_Y, wz, "sea_lantern", ZONE)

    # 5. Auto-step 0.5-block slab frame at y=3 around the centered beacon (smooth step-up from any side)
    for dx, dz in ((-1, 0), (1, 0), (0, -1), (0, 1)):
        world.slab(gx + dx, DECK_Y + 1, gz + dz, step_slab, stype="bottom", zone=ZONE)
    for dx, dz in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
        # Subtle organic corner variation: alternating flush corners vs step slabs
        if (gx + gz + dx * 3 + dz * 5) % 2 == 0:
            world.slab(gx + dx, DECK_Y + 1, gz + dz, step_slab, stype="bottom", zone=ZONE)

    # 6. Centered Minecraft Beacon at (gx, 3, gz)
    world.set(gx, DECK_Y + 1, gz, "beacon", ZONE)


def _enforce_jump_clearance(world: VoxelWorld) -> None:
    """Ensures every entry/exit jump lip and stepping-stone crossing has clean 5-block vertical headroom."""
    for a_id, b_id in JUMP_PAIRS:
        a, b = ISLAND_BY_IDX[a_id], ISLAND_BY_IDX[b_id]
        ux, uz, dist = jump_bearing(a_id, b_id)
        ra = island_radius(a, math.atan2(uz, ux)) - 3.5
        rb = island_radius(b, math.atan2(-uz, -ux)) - 3.5
        px, pz = -uz, ux
        # Walk along the crossing corridor from inside Island A lip -> stepping stones -> inside Island B lip
        steps = int(math.ceil(dist - ra - rb)) + 4
        for s in range(steps + 1):
            along = ra + s
            cx = a.cx + ux * along
            cz = a.cz + uz * along
            for lat in (-2, -1, 0, 1, 2):
                wx = int(round(cx + px * lat))
                wz = int(round(cz + pz * lat))
                # Clear y=3..6 so players jump cleanly with zero overhanging snags
                for y in range(DECK_Y + 1, DECK_Y + 5):
                    blk = world.get(wx, y, wz)
                    if blk and blk != "minecraft:beacon":
                        world.clear(wx, y, wz)


def build(world: VoxelWorld) -> None:
    for isl in ISLANDS:
        for gx, gz in world_gens(isl):
            _place_island_beacon_gen(world, isl, gx, gz)
    _enforce_jump_clearance(world)
