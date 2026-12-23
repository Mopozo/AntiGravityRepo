"""Section 06: PvP arena openness enforcement, structure_void containment check, and support hygiene."""
from __future__ import annotations

import math

from voxel_core import GEN_EAST_CENTER, GEN_WEST_CENTER, ISLAND_CX, ISLAND_CZ, VoxelWorld, base_block_name

ZONE = "06_Final_Clearance"


def build(world: VoxelWorld) -> None:
    # 1. Guarantee central PvP combat arena (r <= 6.2) is 100% unobstructed above y=1 (except the 2 gen pedestals)
    gen_footprint = set()
    for gx, _, gz in (GEN_WEST_CENTER, GEN_EAST_CENTER):
        for dz in range(-1, 2):
            for dx in range(-1, 2):
                gen_footprint.add((gx + dx, gz + dz))

    for z in range(-11, 11):
        for x in range(-11, 11):
            r = math.hypot(x - ISLAND_CX, z - ISLAND_CZ)
            if r <= 6.1 and (x, z) not in gen_footprint:
                for y in range(2, 7):
                    world.clear(x, y, z)
            # Keep wide South PvP entryway open
            if -3 <= x <= 2 and 5 <= z <= 10:
                for y in range(2, 7):
                    world.clear(x, y, z)

    # 2. Verify every coral, fan, sea_pickle, lantern has solid support
    to_remove = []
    for (x, y, z), (b, _) in world.cells.items():
        short = base_block_name(b)
        if short in {"tube_coral", "brain_coral", "bubble_coral", "horn_coral", "tube_coral_fan", "brain_coral_fan", "horn_coral_fan", "sea_pickle"}:
            if not world.is_full_opaque(x, y - 1, z):
                to_remove.append((x, y, z))
        elif short.endswith("_wall_fan"):
            # Must attach to a solid neighbor
            if not any(world.is_full_opaque(x + dx, y, z + dz) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                to_remove.append((x, y, z))
    for pos in to_remove:
        world.clear(*pos)

    # 3. Verify structure_void cells sit above solid y=0 bed (never open underneath)
    for (x, y, z), (b, _) in list(world.cells.items()):
        if base_block_name(b) == "structure_void":
            if world.get(x, y - 1, z) is None:
                world.set(x, y - 1, z, "prismarine", ZONE)
