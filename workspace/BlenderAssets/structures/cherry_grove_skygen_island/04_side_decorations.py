"""Section 04: Side decorations — branch-hung cherry swing, NW cherry blossom bench, and sakura lamps."""
from __future__ import annotations

from voxel_core import (
    BENCH_ORIGIN,
    BENCH_Y,
    LAMP_SPOTS,
    SWING_BRANCH_Y,
    SWING_SPOTS,
    VoxelWorld,
)

ZONE = "04_Side_Decorations"


def _build_branch_swing(world: VoxelWorld) -> None:
    """Cozy 2-wide cherry swing hanging on iron chains from the SE cherry tree limb."""
    for sx, sz in SWING_SPOTS:
        for y in range(2, SWING_BRANCH_Y):
            world.clear(sx, y, sz)
        world.set(sx, SWING_BRANCH_Y, sz, "minecraft:cherry_wood", "03_Hero_Cherry_Tree")
        world.chain(sx, 3, SWING_BRANCH_Y - 1, sz, zone=ZONE)
        world.slab(sx, 2, sz, "cherry", "top", zone=ZONE)

    # Lantern hanging neatly from the curved swing branch tip with a natural blossom tuft above
    world.set(8, 7, 5, "minecraft:cherry_wood", "03_Hero_Cherry_Tree")
    for lx, ly, lz in ((8, 8, 5), (7, 8, 5), (8, 8, 4), (8, 9, 5)):
        world.set(lx, ly, lz, "minecraft:cherry_leaves[persistent=true]", "03_Hero_Cherry_Tree", overwrite=False)
    world.lantern(8, 6, 5, soul=False, hanging=True, zone=ZONE)


def _build_cherry_bench(world: VoxelWorld) -> None:
    """3-seat cherry blossom garden bench along the NW outer rim facing the central tree."""
    bx0, bz = BENCH_ORIGIN
    # Dark plum cherry_wood end pillar + potted pink tulip
    world.set(bx0 - 1, BENCH_Y, bz, "minecraft:cherry_wood", ZONE)
    world.set(bx0 - 1, BENCH_Y + 1, bz, "minecraft:potted_pink_tulip", ZONE)

    # 3-wide sculpted cherry stair seat (facing=north puts backrest on North edge, seat opens South)
    for dx in range(3):
        world.stair(bx0 + dx, BENCH_Y, bz, "cherry", "north", "bottom", ZONE)

    # Right dark-wood armrest post
    world.set(bx0 + 3, BENCH_Y, bz, "minecraft:cherry_fence", ZONE)


def _build_sakura_lamp(world: VoxelWorld, lx: int, lz: int, dx: int, dz: int) -> None:
    """Sakura-themed lantern post: diorite plinth, cherry fence post, dark cherry_wood hub, pink roof & lantern."""
    world.set(lx, 2, lz, "minecraft:polished_diorite", ZONE)
    for y in (3, 4, 5):
        world.set(lx, y, lz, "minecraft:cherry_fence", ZONE)
    world.set(lx, 6, lz, "minecraft:cherry_wood", ZONE)
    world.slab(lx, 7, lz, "cherry", "bottom", zone=ZONE)

    # Overhanging inward cherry_fence arm + warm glowing lantern
    ax, az = lx + dx, lz + dz
    world.set(ax, 6, az, "minecraft:cherry_fence", ZONE)
    world.lantern(ax, 5, az, soul=False, hanging=True, zone=ZONE)


def _build_branch_lanterns(world: VoxelWorld) -> None:
    """Subtle warm lanterns tucked directly beneath outer cherry boughs for ambient canopy glow."""
    canopy_lanterns = [
        (-5, 10, 3),   # beneath SW bough (-5, 11, 3)
        ( 4, 10, -4),  # beneath NE bough (4, 11, -4)
        (-3,  8, -2),  # beneath WNW bough (-3, 9, -2)
    ]
    for lx, ly, lz in canopy_lanterns:
        if (lx, ly + 1, lz) in world.cells and (lx, ly, lz) not in world.cells:
            world.lantern(lx, ly, lz, soul=False, hanging=True, zone=ZONE)


def build(world: VoxelWorld) -> None:
    _build_branch_swing(world)
    _build_cherry_bench(world)
    for lx, lz, dx, dz in LAMP_SPOTS:
        _build_sakura_lamp(world, lx, lz, dx, dz)
    _build_branch_lanterns(world)
