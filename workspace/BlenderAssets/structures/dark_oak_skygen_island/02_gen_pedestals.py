"""Section 02: Two staggered, organically asymmetric mossy-stone gen pedestals with smooth PvP step-up rims."""
from __future__ import annotations

from voxel_core import GEN_EAST_CENTER, GEN_WEST_CENTER, VoxelWorld

ZONE = "02_Gen_Pedestals"


def _clear_pedestal_zone(world: VoxelWorld, cx: int, cy: int, cz: int) -> None:
    """Guarantee flat walkable ring at y=1 and wide-open sky/headroom above pedestal."""
    for y in range(cy, cy + 5):
        for dz in range(-2, 3):
            for dx in range(-2, 3):
                world.clear(cx + dx, y, cz + dz)
    for y in range(cy + 5, cy + 12):
        for dz in range(-1, 2):
            for dx in range(-1, 2):
                world.clear(cx + dx, y, cz + dz)


def _build_sw_glade_pedestal(world: VoxelWorld, cx: int, cy: int, cz: int) -> None:
    """Organic weathered mossy-stone pedestal for SW Gen (-5, 2, 4) — smooth 0.5-block auto-step rim."""
    _clear_pedestal_zone(world, cx, cy, cz)

    # Embedded weathered stone base at y = cy - 1 (y = 1)
    base_layout = {
        (-1, -1): "mossy_cobblestone", (0, -1): "mossy_stone_bricks", (1, -1): "stone_bricks",
        (-1,  0): "mossy_stone_bricks", (0,  0): "chiseled_stone_bricks", (1,  0): "mossy_cobblestone",
        (-1,  1): "cracked_stone_bricks", (0,  1): "mossy_cobblestone", (1,  1): "mossy_stone_bricks",
    }
    for (dx, dz), blk in base_layout.items():
        world.set(cx + dx, cy - 1, cz + dz, blk, ZONE)

    # Asymmetric low sculpted rim at y = cy (y = 2) — open on NE/SW corners with flush moss
    world.stair(cx, cy, cz - 1, "mossy_stone_brick", "south", "bottom", ZONE)
    world.stair(cx - 1, cy, cz, "mossy_stone_brick", "east", "bottom", ZONE)
    world.slab(cx + 1, cy, cz, "mossy_cobblestone", "bottom", ZONE)
    world.slab(cx, cy, cz + 1, "mossy_stone_brick", "bottom", ZONE)

    world.slab(cx - 1, cy, cz - 1, "mossy_cobblestone", "bottom", ZONE)
    world.slab(cx + 1, cy, cz + 1, "mossy_cobblestone", "bottom", ZONE)
    world.set(cx - 1, cy, cz + 1, "moss_carpet", ZONE)
    world.set(cx + 1, cy, cz - 1, "moss_carpet", ZONE)

    # Center 1x1 gen placeholder block
    world.set(cx, cy, cz, "emerald_ore", ZONE)


def _build_ne_clearing_pedestal(world: VoxelWorld, cx: int, cy: int, cz: int) -> None:
    """Organic stone-brick & mossy-cobble pedestal for NE Gen (4, 2, -2) — distinct shape & orientation from SW Gen."""
    _clear_pedestal_zone(world, cx, cy, cz)

    # Embedded mossy stone base at y = cy - 1 (y = 1)
    base_layout = {
        (-1, -1): "stone_bricks", (0, -1): "mossy_stone_bricks", (1, -1): "mossy_cobblestone",
        (-1,  0): "mossy_cobblestone", (0,  0): "chiseled_stone_bricks", (1,  0): "mossy_stone_bricks",
        (-1,  1): "mossy_stone_bricks", (0,  1): "cracked_stone_bricks", (1,  1): "mossy_cobblestone",
    }
    for (dx, dz), blk in base_layout.items():
        world.set(cx + dx, cy - 1, cz + dz, blk, ZONE)

    # Distinct asymmetric low sculpted rim at y = cy (y = 2) — opens cleanly toward central PvP glade (-X)
    world.stair(cx, cy, cz - 1, "mossy_stone_brick", "south", "bottom", ZONE)
    world.stair(cx + 1, cy, cz, "mossy_stone_brick", "west", "bottom", ZONE)
    world.stair(cx, cy, cz + 1, "mossy_stone_brick", "north", "bottom", ZONE)
    world.slab(cx - 1, cy, cz, "stone_brick", "bottom", ZONE)

    world.slab(cx + 1, cy, cz - 1, "mossy_cobblestone", "bottom", ZONE)
    world.slab(cx + 1, cy, cz + 1, "mossy_stone_brick", "bottom", ZONE)
    world.set(cx - 1, cy, cz - 1, "moss_carpet", ZONE)
    world.set(cx - 1, cy, cz + 1, "moss_carpet", ZONE)

    # Center 1x1 gen placeholder block
    world.set(cx, cy, cz, "emerald_ore", ZONE)


def build(world: VoxelWorld) -> None:
    _build_sw_glade_pedestal(world, *GEN_WEST_CENTER)
    _build_ne_clearing_pedestal(world, *GEN_EAST_CENTER)
