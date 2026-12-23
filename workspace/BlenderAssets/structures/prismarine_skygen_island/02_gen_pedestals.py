"""Section 02: Two staggered, organically asymmetric prismarine & oxidized-copper Skygen pedestals."""
from __future__ import annotations

from voxel_core import GEN_EAST_CENTER, GEN_WEST_CENTER, VoxelWorld

ZONE = "02_Gen_Pedestals"


def _clear_pedestal_headroom(world: VoxelWorld, cx: int, cy: int, cz: int) -> None:
    """Keep immediate 3x3 ring walkable and open sky/headroom above the gen socket."""
    for y in range(cy, cy + 8):
        for dz in range(-1, 2):
            for dx in range(-1, 2):
                world.clear(cx + dx, y, cz + dz)


def _build_sw_pedestal(world: VoxelWorld, cx: int, cy: int, cz: int) -> None:
    """SW Gen Pedestal at (-5, 2, 4) — prismarine & oxidized-copper 0.5-block step-up pad."""
    _clear_pedestal_headroom(world, cx, cy, cz)

    # Embedded y=1 base (y = cy - 1)
    base_layout = {
        (-1, -1): "dark_prismarine", (0, -1): "prismarine_bricks", (1, -1): "oxidized_cut_copper",
        (-1,  0): "prismarine_bricks", (0,  0): "sea_lantern", (1,  0): "prismarine_bricks",
        (-1,  1): "oxidized_cut_copper", (0,  1): "prismarine_bricks", (1,  1): "dark_prismarine",
    }
    for (dx, dz), blk in base_layout.items():
        world.set(cx + dx, cy - 1, cz + dz, blk, ZONE)

    # Smooth 0.5-block step-up rim at y=2 (open toward NE center)
    world.stair(cx, cy, cz - 1, "prismarine_brick", "south", "bottom", ZONE)
    world.stair(cx + 1, cy, cz, "prismarine_brick", "west", "bottom", ZONE)
    world.slab(cx - 1, cy, cz, "oxidized_cut_copper", "bottom", ZONE)
    world.slab(cx, cy, cz + 1, "dark_prismarine", "bottom", ZONE)
    world.slab(cx - 1, cy, cz - 1, "dark_prismarine", "bottom", ZONE)
    world.slab(cx + 1, cy, cz + 1, "oxidized_cut_copper", "bottom", ZONE)
    world.sea_pickle(cx - 1, cy, cz + 1, pickles=2, zone=ZONE, overwrite=True)
    world.slab(cx + 1, cy, cz - 1, "smooth_quartz", "bottom", ZONE)

    # Center 1x1 Skygen socket
    world.set(cx, cy, cz, "beacon", ZONE)


def _build_ne_pedestal(world: VoxelWorld, cx: int, cy: int, cz: int) -> None:
    """NE Gen Pedestal at (5, 2, -3) — distinct orientation & calcite/copper trim."""
    _clear_pedestal_headroom(world, cx, cy, cz)

    base_layout = {
        (-1, -1): "oxidized_cut_copper", (0, -1): "prismarine_bricks", (1, -1): "dark_prismarine",
        (-1,  0): "prismarine_bricks", (0,  0): "sea_lantern", (1,  0): "prismarine_bricks",
        (-1,  1): "dark_prismarine", (0,  1): "prismarine_bricks", (1,  1): "oxidized_cut_copper",
    }
    for (dx, dz), blk in base_layout.items():
        world.set(cx + dx, cy - 1, cz + dz, blk, ZONE)

    # Opens cleanly toward SW central arena
    world.stair(cx - 1, cy, cz, "dark_prismarine", "east", "bottom", ZONE)
    world.stair(cx, cy, cz + 1, "dark_prismarine", "north", "bottom", ZONE)
    world.slab(cx, cy, cz - 1, "oxidized_cut_copper", "bottom", ZONE)
    world.slab(cx + 1, cy, cz, "prismarine_brick", "bottom", ZONE)
    world.slab(cx + 1, cy, cz - 1, "dark_prismarine", "bottom", ZONE)
    world.slab(cx - 1, cy, cz + 1, "smooth_quartz", "bottom", ZONE)
    world.slab(cx - 1, cy, cz - 1, "oxidized_cut_copper", "bottom", ZONE)
    world.sea_pickle(cx + 1, cy, cz + 1, pickles=3, zone=ZONE, overwrite=True)

    # Center 1x1 Skygen socket
    world.set(cx, cy, cz, "beacon", ZONE)


def build(world: VoxelWorld) -> None:
    _build_sw_pedestal(world, *GEN_WEST_CENTER)
    _build_ne_pedestal(world, *GEN_EAST_CENTER)
