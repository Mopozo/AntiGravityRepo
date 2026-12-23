"""Section 05: Compact outer-rim woodland accents (north-rim fallen log, lip boulders, warm rim lanterns & mushrooms)."""
from __future__ import annotations

from voxel_core import (
    VoxelWorld,
    base_block_name,
    in_gen_clearance,
    in_island_footprint,
    is_spawn_landing,
    is_trail,
)

ZONE = "05_Boulders_Log_And_Flora"


def _build_north_rim_fallen_log(world: VoxelWorld) -> None:
    """Hollow mossy fallen dark oak log tucked neatly along the far North rim (x=1..4, z=-8, y=2) — out of PvP lanes."""
    for x in range(1, 5):
        if not in_island_footprint(x, -8):
            continue
        world.set(x, 1, -8, "moss_block" if x in (2, 4) else "podzol", ZONE)
        world.clear(x, 2, -8)
        world.clear(x, 3, -8)
        world.clear(x, 4, -8)

    # Continuous level horizontal fallen trunk hugging the North rim
    if in_island_footprint(1, -8):
        world.stair(1, 2, -8, "dark_oak", "east", "bottom", ZONE)
    if in_island_footprint(2, -8):
        world.set(2, 2, -8, "minecraft:dark_oak_log[axis=x]", ZONE)
        world.set(2, 3, -8, "moss_carpet", ZONE)
    if in_island_footprint(3, -8):
        world.set(3, 2, -8, "minecraft:stripped_dark_oak_log[axis=x]", ZONE)
        world.set(3, 3, -8, "red_mushroom", ZONE)
    if in_island_footprint(4, -8):
        world.slab(4, 2, -8, "dark_oak", "bottom", ZONE)
    # Keep immediate front of the fallen log clear of 2-tall ferns so it reads cleanly from the glade
    for x in range(1, 5):
        b = world.get(x, 2, -7)
        if b and base_block_name(b) in ("large_fern", "tall_grass", "azalea", "flowering_azalea"):
            world.clear(x, 2, -7)
            world.clear(x, 3, -7)


def _build_outer_rim_boulders_and_lanterns(world: VoxelWorld) -> None:
    """Two small asymmetric outer-rim rock/stump accents with warm perimeter lanterns (zero PvP floor blocking)."""
    # 1. Far West-Northwest lip mossy stump + low stone accent at (-9, -1) & (-9, -2)
    if in_island_footprint(-9, -1) and world.is_full_opaque(-9, 1, -1):
        world.clear(-9, 2, -1)
        world.clear(-9, 3, -1)
        world.log(-9, 2, -1, "dark_oak", "y", ZONE)
        world.lantern(-9, 3, -1, hanging=False, zone=ZONE)
    if in_island_footprint(-9, -2) and world.is_full_opaque(-9, 1, -2):
        world.clear(-9, 2, -2)
        world.clear(-9, 3, -2)
        world.set(-9, 2, -2, "mossy_cobblestone", ZONE)
        world.set(-9, 3, -2, "moss_carpet", ZONE)
    if in_island_footprint(-8, -2) and world.is_full_opaque(-8, 1, -2):
        world.clear(-8, 2, -2)
        world.slab(-8, 2, -2, "mossy_cobblestone", "bottom", ZONE)

    # 2. Far East-Southeast lip mossy boulder + warm rim lantern at (8, 3) & (7, 4)
    if in_island_footprint(8, 3) and world.is_full_opaque(8, 1, 3):
        world.clear(8, 2, 3)
        world.clear(8, 3, 3)
        world.set(8, 2, 3, "mossy_cobblestone", ZONE)
        world.lantern(8, 3, 3, hanging=False, zone=ZONE)
    if in_island_footprint(7, 4) and world.is_full_opaque(7, 1, 4):
        world.clear(7, 2, 4)
        world.clear(7, 3, 4)
        world.slab(7, 2, 4, "mossy_cobblestone", "bottom", ZONE)
    if in_island_footprint(8, 2) and world.is_full_opaque(8, 1, 2):
        world.clear(8, 2, 2)
        world.stair(8, 2, 2, "mossy_cobblestone", "south", "bottom", ZONE)


def _scatter_small_forest_mushrooms(world: VoxelWorld) -> None:
    """Zero-collision woodland mushrooms tucked beside rim tree roots, fallen log & lip boulders."""
    hero_spots = [
        (-5, -6, "red_mushroom"),
        (-4, -5, "brown_mushroom"),
        (-2, -6, "brown_mushroom"),
        (1, -7, "red_mushroom"),
        (3, -7, "brown_mushroom"),
        (5, -5, "red_mushroom"),
        (-8, -1, "red_mushroom"),
        (-8, 0, "brown_mushroom"),
        (7, 3, "brown_mushroom"),
        (6, 5, "red_mushroom"),
        (-7, 6, "brown_mushroom"),
    ]
    for x, z, mtype in hero_spots:
        if not in_island_footprint(x, z) or in_gen_clearance(x, z, margin=1) or is_spawn_landing(x, z) or is_trail(x, z):
            continue
        surf_y = world.top_solid_y(x, z, max_y=3)
        if surf_y is None:
            continue
        below = world.get(x, surf_y, z)
        if not below or base_block_name(below) not in ("podzol", "moss_block", "grass_block", "rooted_dirt", "coarse_dirt", "dirt"):
            continue
        existing = world.get(x, surf_y + 1, z)
        if existing is None or base_block_name(existing) in ("short_grass", "moss_carpet"):
            world.set(x, surf_y + 1, z, mtype, ZONE)


def build(world: VoxelWorld) -> None:
    _build_north_rim_fallen_log(world)
    _build_outer_rim_boulders_and_lanterns(world)
    _scatter_small_forest_mushrooms(world)
