"""Section 02: Two staggered, asymmetric cherry/calcite-stone gen pedestals with glowing beacons."""
from __future__ import annotations

from voxel_core import GEN_EAST_CENTER, GEN_WEST_CENTER, VoxelWorld

ZONE = "02_Gen_Pedestals"


def _clear_pedestal_zone(world: VoxelWorld, cx: int, cy: int, cz: int) -> None:
    """Ensure open walkable step-up ring at y=1..5 and an unobstructed sky beam column."""
    for y in range(cy, cy + 5):
        for dz in range(-2, 3):
            for dx in range(-2, 3):
                world.clear(cx + dx, y, cz + dz)
    for y in range(cy + 5, 25):
        world.clear(cx, y, cz)


def _build_sw_west_pedestal(world: VoxelWorld, cx: int, cy: int, cz: int) -> None:
    """SW Gen (-6, 2, 3): calcite & polished-diorite pedestal with cherry slab accents."""
    _clear_pedestal_zone(world, cx, cy, cz)

    base_layout = {
        (-1, -1): "calcite",            (0, -1): "polished_diorite",      (1, -1): "stone_bricks",
        (-1,  0): "polished_diorite",   (0,  0): "chiseled_quartz_block", (1,  0): "calcite",
        (-1,  1): "mossy_stone_bricks", (0,  1): "calcite",               (1,  1): "polished_diorite",
    }
    for (dx, dz), blk in base_layout.items():
        world.set(cx + dx, cy - 1, cz + dz, blk, ZONE)

    # Low 0.5-block auto-step rim facing inward toward PvP ring (NE)
    world.stair(cx, cy, cz - 1, "polished_diorite", "south", "bottom", ZONE)
    world.stair(cx - 1, cy, cz, "polished_diorite", "east", "bottom", ZONE)
    world.slab(cx + 1, cy, cz, "cherry", "bottom", ZONE)
    world.slab(cx, cy, cz + 1, "smooth_quartz", "bottom", ZONE)

    world.slab(cx - 1, cy, cz - 1, "polished_diorite", "bottom", ZONE)
    world.slab(cx + 1, cy, cz + 1, "cherry", "bottom", ZONE)
    world.set(cx + 1, cy, cz - 1, "moss_carpet", ZONE)
    world.set(cx - 1, cy, cz + 1, "pink_carpet", ZONE)

    # Glowing Beacon Gen Marker
    world.set(cx, cy, cz, "beacon", ZONE)


def _build_ne_east_pedestal(world: VoxelWorld, cx: int, cy: int, cz: int) -> None:
    """NE Gen (5, 2, -3): distinct asymmetric quartz/cherry-trimmed pedestal."""
    _clear_pedestal_zone(world, cx, cy, cz)

    base_layout = {
        (-1, -1): "polished_diorite",   (0, -1): "calcite",               (1, -1): "mossy_stone_bricks",
        (-1,  0): "calcite",            (0,  0): "chiseled_quartz_block", (1,  0): "polished_diorite",
        (-1,  1): "stone_bricks",       (0,  1): "polished_diorite",      (1,  1): "calcite",
    }
    for (dx, dz), blk in base_layout.items():
        world.set(cx + dx, cy - 1, cz + dz, blk, ZONE)

    # Distinct step-up rim opening cleanly toward West/South PvP lanes
    world.stair(cx, cy, cz - 1, "polished_diorite", "south", "bottom", ZONE)
    world.stair(cx + 1, cy, cz, "polished_diorite", "west", "bottom", ZONE)
    world.stair(cx, cy, cz + 1, "cherry", "north", "bottom", ZONE)
    world.slab(cx - 1, cy, cz, "smooth_quartz", "bottom", ZONE)

    world.slab(cx + 1, cy, cz - 1, "polished_diorite", "bottom", ZONE)
    world.slab(cx + 1, cy, cz + 1, "cherry", "bottom", ZONE)
    world.set(cx - 1, cy, cz - 1, "pink_carpet", ZONE)
    world.set(cx - 1, cy, cz + 1, "moss_carpet", ZONE)

    # Glowing Beacon Gen Marker
    world.set(cx, cy, cz, "beacon", ZONE)


def build(world: VoxelWorld) -> None:
    _build_sw_west_pedestal(world, *GEN_WEST_CENTER)
    _build_ne_east_pedestal(world, *GEN_EAST_CENTER)
