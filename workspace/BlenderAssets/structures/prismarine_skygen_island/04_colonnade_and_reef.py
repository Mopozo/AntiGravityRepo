"""Section 04: Opposite outer-rim architecture — ESE Coral Reef & Obelisk Outcrop,
WSW Broken Sunken Colonnade, and SE Low Beacon Cairn (center PvP arena stays wide open).
"""
from __future__ import annotations

from voxel_core import VoxelWorld

ZONE = "04_Colonnade_Reef"


def _build_ese_reef_outcrop(world: VoxelWorld) -> None:
    """ESE Coral Reef Shelf, glowing Sea-Lantern pocket, and tilted Prismarine Obelisk (x=6..10, z=1..6)."""
    # Layered reef & calcite ridge wrapping behind ESE_POOL (x=8..10, z=1..5)
    shelf_blocks = [
        (9, 1, 2, "dark_prismarine"), (9, 2, 2, "calcite"),
        (9, 1, 3, "prismarine_bricks"), (9, 2, 3, "dark_prismarine"), (9, 3, 3, "prismarine_bricks"),
        (9, 1, 4, "dark_prismarine"), (9, 2, 4, "tube_coral_block"), (9, 3, 4, "prismarine"),
        (9, 1, 5, "prismarine"), (9, 2, 5, "brain_coral_block"),
        (8, 1, 1, "prismarine_bricks"), (8, 2, 1, "horn_coral_block"),
        (8, 1, 2, "dark_prismarine"), (8, 2, 2, "sea_lantern"),
        (8, 1, 5, "prismarine_bricks"), (8, 2, 5, "oxidized_copper_grate"),
        (7, 1, 6, "dark_prismarine"), (7, 2, 6, "tube_coral_block"),
        (8, 1, 6, "prismarine"), (8, 2, 6, "calcite"),
        (10, 1, 2, "dark_prismarine"), (10, 1, 3, "prismarine"), (10, 1, 4, "dark_prismarine"),
    ]
    for x, y, z, blk in shelf_blocks:
        world.set(x, y, z, blk, ZONE)

    # Smooth rim slabs around reef shelf
    world.slab(10, 2, 3, "prismarine", "bottom", ZONE)
    world.slab(10, 2, 4, "oxidized_cut_copper", "bottom", ZONE)
    world.slab(8, 3, 2, "oxidized_cut_copper", "bottom", ZONE)
    world.slab(7, 3, 6, "prismarine_brick", "bottom", ZONE)
    world.stair(8, 3, 5, "dark_prismarine", "west", "bottom", ZONE)

    # Tilted 6-connected Sunken Prismarine Obelisk rising from (9, 3, 3) up to y=8
    world.set(9, 4, 3, "dark_prismarine", ZONE)
    world.set(9, 5, 3, "sea_lantern", ZONE)
    world.set(9, 6, 3, "prismarine_bricks", ZONE)
    world.set(9, 6, 2, "dark_prismarine", ZONE)
    world.set(8, 6, 2, "oxidized_copper", ZONE)
    world.wall(8, 7, 2, "prismarine", ZONE)
    world.end_rod(8, 8, 2, facing="up", zone=ZONE)


def _build_wsw_broken_colonnade(world: VoxelWorld) -> None:
    """WSW Broken Sunken Colonnade framing WSW_POOL (x=-10..-7, z=-3..3), well clear of SW Gen."""
    # North column (tall, supporting broken oxidized-copper lintel + hanging soul_lantern)
    for x, z in ((-9, -2), (-9, -3), (-10, -2)):
        world.set(x, 1, z, "dark_prismarine", ZONE)
    world.set(-9, 2, -2, "dark_prismarine", ZONE)
    world.set(-9, 3, -2, "quartz_pillar", ZONE)
    world.set(-9, 4, -2, "prismarine_bricks", ZONE)
    world.set(-9, 5, -2, "dark_prismarine", ZONE)
    world.set(-9, 6, -2, "oxidized_copper", ZONE)

    # Outer buttress & lintel arm extending over pool edge
    world.wall(-10, 2, -2, "prismarine", ZONE)
    world.wall(-10, 3, -2, "prismarine", ZONE)
    world.slab(-10, 4, -2, "dark_prismarine", "bottom", ZONE)
    world.set(-8, 6, -2, "oxidized_copper", ZONE)
    world.slab(-8, 7, -2, "smooth_quartz", "bottom", ZONE)
    world.slab(-9, 7, -2, "dark_prismarine", "bottom", ZONE)
    world.set(-9, 6, -1, "prismarine_bricks", ZONE)
    world.stair(-9, 6, 0, "prismarine_brick", "north", "top", ZONE)
    # Hanging soul_lantern strictly below full oxidized_copper block at (-8, 6, -2)
    world.lantern(-8, 5, -2, soul=True, hanging=True, zone=ZONE)

    # South broken column stub (x=-10..-9, z=2..3) — clear of SW Gen (-5, 2, 4)
    for x, z in ((-10, 2), (-9, 2), (-10, 3), (-9, 3)):
        world.set(x, 1, z, "dark_prismarine", ZONE)
    world.set(-10, 2, 2, "prismarine_bricks", ZONE)
    world.set(-10, 3, 2, "quartz_pillar", ZONE)
    world.stair(-10, 4, 2, "dark_prismarine", "south", "bottom", ZONE)
    world.slab(-9, 2, 3, "oxidized_cut_copper", "bottom", ZONE)
    world.set(-9, 2, 2, "tube_coral_block", ZONE)
    world.set(-10, 1, 0, "calcite", ZONE)
    world.slab(-10, 2, 0, "oxidized_cut_copper", "bottom", ZONE)
    world.set(-10, 1, 1, "brain_coral_block", ZONE)


def _build_se_beacon_cairn(world: VoxelWorld) -> None:
    """Compact SE rim lantern cairn at (5..6, y, 7..8), keeping wide South entry completely open."""
    for x, z in ((5, 7), (6, 7), (5, 8)):
        world.set(x, 1, z, "dark_prismarine", ZONE)
    world.set(5, 2, 7, "prismarine_bricks", ZONE)
    world.copper_bulb(5, 3, 7, lit=True, zone=ZONE)
    world.slab(5, 4, 7, "oxidized_cut_copper", "bottom", ZONE)
    world.slab(6, 2, 7, "dark_prismarine", "bottom", ZONE)
    world.slab(5, 2, 8, "prismarine_brick", "bottom", ZONE)


def build(world: VoxelWorld) -> None:
    _build_ese_reef_outcrop(world)
    _build_wsw_broken_colonnade(world)
    _build_se_beacon_cairn(world)
