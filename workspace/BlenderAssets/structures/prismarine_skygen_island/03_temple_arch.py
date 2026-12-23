"""Section 03: Hero NNW Prismarine Temple Arch, Guardian Crest Spire, and contained structure_void cascade."""
from __future__ import annotations

from voxel_core import VoxelWorld

ZONE = "03_Temple_Arch_Spire"


def build(world: VoxelWorld) -> None:
    # 1. Contained cascade back wall at z=-10 (solid behind the z=-9 cascade)
    for x in range(-3, 2):
        for y in range(1, 7):
            blk = "dark_prismarine" if (x in (-3, 1) or y in (1, 6)) else "prismarine_bricks"
            world.set(x, y, -10, blk, ZONE)
    # Recessed back crest behind the Guardian eye
    for x in range(-2, 1):
        world.set(x, 7, -10, "dark_prismarine", ZONE)
        world.set(x, 8, -10, "prismarine_bricks", ZONE)
    world.set(-1, 9, -10, "dark_prismarine", ZONE)
    world.set(-1, 10, -10, "prismarine_bricks", ZONE)

    # Dorsal Guardian fin buttress on the North rear (z=-11) for 360-degree depth
    world.set(-1, 1, -11, "dark_prismarine", ZONE)
    world.set(-1, 2, -11, "dark_prismarine", ZONE)
    world.stair(-1, 3, -11, "prismarine_brick", "south", "bottom", ZONE)
    world.wall(-1, 4, -10, "prismarine", ZONE, overwrite=False)
    world.stair(0, 2, -11, "dark_prismarine", "west", "bottom", ZONE)
    world.stair(-2, 2, -11, "dark_prismarine", "east", "bottom", ZONE)
    world.slab(-1, 7, -11, "oxidized_cut_copper", "top", ZONE)
    world.wall(-1, 8, -11, "prismarine", ZONE)
    world.slab(-1, 9, -11, "dark_prismarine", "bottom", ZONE)

    # Side walls enclosing the cascade shaft at x=-2 and x=0, z=-9
    for y in range(1, 6):
        world.set(-2, y, -9, "prismarine_bricks" if y % 2 == 0 else "dark_prismarine", ZONE)
        world.set(0, y, -9, "prismarine_bricks" if y % 2 == 0 else "dark_prismarine", ZONE)

    # Cascade spout + structure_void water veil at (-1, 1..5, -9)
    world.stair(-1, 6, -9, "smooth_quartz", "south", "top", ZONE)
    for y in range(1, 6):
        world.void_water(-1, y, -9, ZONE)
    # Ensure y=0 under cascade is solid sea_lantern glow
    world.set(-1, 0, -9, "sea_lantern", ZONE)

    # 2. Twin Fluted Multi-Plane Temple Arch Piers (West pier at x=-4, East pier at x=2)
    for px, outer_x, face_dir in ((-4, -5, "west"), (2, 3, "east")):
        # Base plinth at y=1..2
        for z in (-9, -8):
            world.set(px, 1, z, "dark_prismarine", ZONE)
            world.set(px, 2, z, "dark_prismarine", ZONE)
        world.set(outer_x, 1, -8, "dark_prismarine", ZONE)
        world.set(outer_x, 2, -8, "oxidized_copper", ZONE)
        world.stair(px, 2, -7, "prismarine_brick", "north", "bottom", ZONE)

        # Pier shafts y=3..6
        for y in range(3, 7):
            world.set(px, y, -9, "dark_prismarine" if y in (3, 6) else "prismarine_bricks", ZONE)
            if y == 4:
                world.set(px, y, -8, "oxidized_copper_grate", ZONE)
                world.set(px, y, -9, "sea_lantern", ZONE)
            elif y == 6:
                world.set(px, y, -8, "oxidized_cut_copper", ZONE)
            else:
                world.set(px, y, -8, "quartz_pillar" if y == 5 else "prismarine_bricks", ZONE)

        # Outer buttress wall anchored directly onto solid oxidized_copper at y=2 (zero disconnects)
        world.wall(outer_x, 3, -8, "prismarine", ZONE)
        world.wall(outer_x, 4, -8, "prismarine", ZONE)
        world.slab(outer_x, 5, -8, "oxidized_cut_copper", "bottom", ZONE)

    # Extra asymmetric weathered ruin flare on West outer flank (-5, 1..2, -7) & East step (3, 2, -7)
    world.set(-5, 1, -7, "dark_prismarine", ZONE)
    world.slab(-5, 2, -7, "dark_prismarine", "bottom", ZONE)
    world.set(3, 1, -7, "prismarine_bricks", ZONE)
    world.slab(3, 2, -7, "oxidized_cut_copper", "bottom", ZONE)

    # 3. Swept Arch Span & Guardian Eye Crown (y=7..14)
    # Inverted soffit corbels under arch shoulders
    world.stair(-3, 7, -8, "prismarine_brick", "west", "top", ZONE)
    world.stair(1, 7, -8, "prismarine_brick", "east", "top", ZONE)
    world.stair(-3, 7, -9, "dark_prismarine", "west", "top", ZONE)
    world.stair(1, 7, -9, "dark_prismarine", "east", "top", ZONE)

    # Pier tops y=7
    for px in (-4, 2):
        world.set(px, 7, -9, "dark_prismarine", ZONE)
        world.set(px, 7, -8, "dark_prismarine", ZONE)

    # Continuous arch beam y=8
    for x in range(-4, 3):
        world.set(x, 8, -9, "dark_prismarine" if abs(x + 1) % 2 == 1 else "prismarine_bricks", ZONE)
        world.set(x, 8, -8, "oxidized_cut_copper" if x in (-3, 1) else "dark_prismarine", ZONE)

    # Guardian horn tips flaring outward at y=8..10
    world.stair(-5, 8, -8, "dark_prismarine", "east", "top", ZONE)
    world.slab(-5, 9, -8, "oxidized_cut_copper", "bottom", ZONE)
    world.stair(3, 8, -8, "dark_prismarine", "west", "top", ZONE)
    world.slab(3, 9, -8, "oxidized_cut_copper", "bottom", ZONE)

    # Guardian Eye housing at y=9..10 (centered at x=-1)
    world.set(-3, 9, -8, "prismarine_bricks", ZONE)
    world.set(-2, 9, -8, "oxidized_copper_grate", ZONE)
    world.set(-1, 9, -8, "sea_lantern", ZONE)
    world.set(0, 9, -8, "oxidized_copper_grate", ZONE)
    world.set(1, 9, -8, "prismarine_bricks", ZONE)
    for x in range(-3, 2):
        world.set(x, 9, -9, "dark_prismarine", ZONE)

    # Crown cornice & swept horn tips at y=10..11
    world.stair(-3, 10, -8, "dark_prismarine", "east", "bottom", ZONE)
    world.set(-2, 10, -8, "dark_prismarine", ZONE)
    world.set(-1, 10, -8, "chiseled_quartz_block", ZONE)
    world.set(0, 10, -8, "dark_prismarine", ZONE)
    world.stair(1, 10, -8, "dark_prismarine", "west", "bottom", ZONE)
    for x in range(-2, 1):
        world.set(x, 10, -9, "prismarine_bricks", ZONE)

    # Central Guardian Crest Spire y=11..15 (strictly 6-connected)
    world.set(-1, 11, -9, "dark_prismarine", ZONE)
    world.copper_bulb(-1, 11, -8, lit=True, zone=ZONE)
    world.slab(-2, 11, -9, "smooth_quartz", "bottom", ZONE)
    world.slab(0, 11, -9, "smooth_quartz", "bottom", ZONE)
    world.set(-1, 12, -9, "prismarine_bricks", ZONE)
    world.wall(-1, 13, -9, "prismarine", ZONE)
    world.wall(-1, 14, -9, "prismarine", ZONE)
    world.end_rod(-1, 15, -9, facing="up", zone=ZONE)
