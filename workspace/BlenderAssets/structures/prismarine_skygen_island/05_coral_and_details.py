"""Section 05: Live coral blocks/fans strictly adjacent to structure_void tide pools,
sea pickles, and rim soul_lantern accents (zero center PvP clutter).
"""
from __future__ import annotations

from voxel_core import VoxelWorld

ZONE = "05_Coral_Details"


def build(world: VoxelWorld) -> None:
    # 1. NNW Shrine Pool rim coral & standing soul lanterns (adjacent to NNW_POOL)
    world.set(-4, 1, -6, "tube_coral_block", ZONE)
    world.coral_fan(-4, 2, -6, "tube", ZONE, overwrite=True)
    world.set(1, 1, -7, "brain_coral_block", ZONE)
    world.coral(1, 2, -7, "brain", ZONE, overwrite=True)
    world.coral_fan(-3, 2, -9, "tube", ZONE, overwrite=False)
    world.coral_wall_fan(-3, 2, -8, "brain", "east", ZONE, overwrite=False)
    world.coral_wall_fan(1, 2, -8, "tube", "west", ZONE, overwrite=False)

    # Standing soul lanterns on Temple Arch outer plinths (solid y=2 oxidized_copper bases)
    world.lantern(-5, 3, -8, soul=True, hanging=False, zone=ZONE)
    world.lantern(3, 3, -8, soul=True, hanging=False, zone=ZONE)

    # 2. ESE Reef Pool rim corals & sea pickles (adjacent to ESE_POOL)
    world.coral(8, 3, 4, "tube", ZONE, overwrite=True)
    world.coral_fan(9, 3, 5, "brain", ZONE, overwrite=True)
    world.coral_fan(8, 3, 1, "horn", ZONE, overwrite=True)
    world.coral(7, 3, 6, "bubble", ZONE, overwrite=True)
    world.coral_wall_fan(8, 2, 3, "tube", "west", ZONE, overwrite=False)
    world.sea_pickle(9, 3, 2, pickles=3, zone=ZONE, overwrite=True)
    world.sea_pickle(6, 2, 6, pickles=2, zone=ZONE, overwrite=False)

    # 3. WSW Colonnade Pool rim corals & sea pickles (adjacent to WSW_POOL)
    world.coral(-9, 3, 2, "tube", ZONE, overwrite=True)
    world.coral_fan(-10, 2, 1, "brain", ZONE, overwrite=False)
    world.coral_wall_fan(-8, 2, -1, "tube", "south", ZONE, overwrite=False)
    world.sea_pickle(-9, 2, -3, pickles=2, zone=ZONE, overwrite=False)
    world.sea_pickle(-10, 2, 0, pickles=3, zone=ZONE, overwrite=False)

    # 4. Subtle non-obstructive rim lighting on NNE flank (balances NNW arch + ESE reef)
    world.set(5, 1, -7, "dark_prismarine", ZONE)
    world.wall(5, 2, -7, "prismarine", ZONE)
    world.lantern(5, 3, -7, soul=True, hanging=False, zone=ZONE)
