"""01_terrain.py — Crisp quartz & amethyst inlaid courtyard, sunken glowing pool, and curved dark-oak footbridge.

Reference grounding:
- 5c5156 / 953de2: Clean smooth_quartz & calcite plaza with geometric amethyst_block & ochre_froglight inlays.
- 49a688: Sunken glowing indoor/courtyard water pool with sea_lantern illumination and curved dark-oak footbridge.
- c7528d: Wide welcoming stepped entrance stairs with generous open player gathering space.
"""
from __future__ import annotations

import math
from voxel_core import VoxelWorld

ZONE = "01_Sanctum_Plaza"
TABLE_X, TABLE_Z = -1, 1


def _in_footprint(x: int, z: int) -> bool:
    """Asymmetrical multi-lobe terrace footprint (main octagonal hall + NW tower pad + E water grotto + S/E approaches)."""
    # Main spacious octagonal enchanting pavilion pad
    d_main = math.hypot((x + 1.0) / 10.5, (z - 0.5) / 9.5)
    # NW offset wizard tower lobe
    d_tower = math.hypot((x + 8.0) / 5.2, (z + 7.0) / 5.2)
    # East waterfall grotto & sunken pool lobe
    d_pool = math.hypot((x - 8.5) / 5.2, (z - 0.5) / 7.5)
    # Wide South entrance apron
    in_south = -4 <= x <= 2 and 8 <= z <= 12
    # East bridge landing apron
    in_east = 10 <= x <= 13 and 3 <= z <= 6
    return d_main <= 1.0 or d_tower <= 1.0 or d_pool <= 1.0 or in_south or in_east


def _in_pool(x: int, z: int) -> bool:
    """Sunken reflecting pool curving along the East/NE waterfall side."""
    if not (6 <= x <= 11 and -5 <= z <= 7):
        return False
    d = math.hypot((x - 8.6) / 2.7, (z - 1.0) / 5.6)
    return d <= 1.0


def build(world: VoxelWorld) -> None:
    # 1. Foundation skirt (y=-1..0) and crisp quartz/amethyst floor (y=1)
    for x in range(-14, 15):
        for z in range(-13, 14):
            if not _in_footprint(x, z):
                continue

            # Solid foundation base
            world.set(x, -1, z, "smooth_quartz", ZONE)

            if _in_pool(x, z):
                # Sunken glowing water pool floor at y=0, water at y=1
                is_light = (x, z) in ((8, -2), (9, 1), (8, 5), (10, 3))
                world.set(x, 0, z, "sea_lantern" if is_light else "calcite", ZONE)
                world.set(x, 1, z, "water", ZONE)
                continue

            world.set(x, 0, z, "calcite", ZONE)

            # Determine clean, intentional floor inlay pattern (zero block slop)
            dx, dz = x - TABLE_X, z - TABLE_Z
            cheb = max(abs(dx), abs(dz))
            euclid = math.hypot(dx, dz)

            # Outer border trim in smooth_quartz; inner geometric amethyst rings & compass lines
            if cheb == 0:
                blk = "amethyst_block"
            elif cheb == 1:
                # 3x3 quartz + amethyst checkerboard right around the table (from 953de2)
                blk = "amethyst_block" if (dx + dz) % 2 == 0 else "smooth_quartz"
            elif cheb == 3 and (abs(dx) == 3 or abs(dz) == 3):
                # Crisp amethyst frame around the enchanting circle (from 5c5156)
                if abs(dx) == 3 and abs(dz) == 3:
                    blk = "ochre_froglight"
                else:
                    blk = "amethyst_block"
            elif 5.8 <= euclid <= 6.8 and x < 6:
                # Outer glowing rune arc on the main gathering floor
                if (abs(dx) in (0, 6) or abs(dz) in (0, 6)) and (x + z) % 2 == 0:
                    blk = "ochre_froglight"
                else:
                    blk = "amethyst_block"
            elif x == TABLE_X and z > TABLE_Z + 1 and z <= 10:
                # Ceremonial amethyst-and-quartz South entrance runner (from 953de2 & 5c5156)
                blk = "amethyst_block" if z % 2 == 0 else "smooth_quartz"
            elif abs(x - TABLE_X) == 1 and 5 <= z <= 10:
                blk = "smooth_quartz"
            elif (x + z) % 5 == 0 and euclid > 3.5:
                blk = "calcite"
            else:
                blk = "smooth_quartz"

            world.set(x, 1, z, blk, ZONE)

    # 2. Recessed glowing pool coping rim (crisp smooth_quartz border around water)
    for x in range(5, 13):
        for z in range(-6, 9):
            if _in_pool(x, z):
                continue
            adj_pool = any(_in_pool(x + ox, z + oz) for ox, oz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            if adj_pool and _in_footprint(x, z):
                world.set(x, 1, z, "smooth_quartz", ZONE)

    # 3. Wide Grand South Entrance Stairs (x=-3..1, z=11..12) with purple glass balustrades
    for x in range(-3, 2):
        world.set(x, 1, 12, "quartz_stairs[facing=north,half=bottom]", ZONE)
        world.set(x, 1, 11, "smooth_quartz" if x != -1 else "amethyst_block", ZONE)
    for sx in (-4, 2):
        world.set(sx, 2, 11, "smooth_quartz", ZONE)
        world.set(sx, 2, 10, "purple_stained_glass", ZONE)
        world.set(sx, 2, 9, "purple_stained_glass", ZONE)
        world.set(sx, 3, 11, "lantern[hanging=false]", ZONE)

    # 4. Curved Dark-Oak Footbridge crossing the East sunken pool (z=3..5, x=5..12)
    #    Directly inspired by 49a688 interior bridge!
    bridge_profile = [
        (5, 2, "dark_oak_stairs[facing=east,half=bottom]"),
        (6, 2, "dark_oak_planks"),
        (7, 2, "dark_oak_planks"),
        (8, 3, "dark_oak_slab[type=bottom]"),
        (9, 3, "dark_oak_slab[type=bottom]"),
        (10, 2, "dark_oak_planks"),
        (11, 2, "dark_oak_planks"),
        (12, 2, "dark_oak_stairs[facing=west,half=bottom]"),
    ]
    for bx, by, blk in bridge_profile:
        for bz in (3, 4, 5):
            # Support posts down to pool bed at edges
            if bx in (6, 11) and bz in (3, 5):
                world.set(bx, 1, bz, "dark_oak_log", ZONE)
            if by == 3:
                # Underside support planks at y=2 so bridge is structurally 6-connected
                world.set(bx, 2, bz, "dark_oak_slab[type=top]", ZONE)
            world.set(bx, by, bz, blk, ZONE)

        # Bridge railings on north (z=3) and south (z=5) sides
        if bx in (6, 7, 8, 9, 10, 11):
            rail_y = by + 1
            for rz in (3, 5):
                world.set(bx, rail_y, rz, "dark_oak_fence", ZONE)
                if bx in (6, 11):
                    world.set(bx, rail_y + 1, rz, "lantern[hanging=false]", ZONE)

    # 5. Clean moss planter pockets along perimeter edges for lush azalea foliage
    planter_spots = [
        (-11, 1, 2), (-11, 1, 3), (-10, 1, 5), (-9, 1, 6), (-8, 1, 7),
        (5, 1, -6), (6, 1, -6), (11, 1, -2), (11, 1, -1), (11, 1, 0),
        (4, 1, 8), (5, 1, 8), (-6, 1, 8), (-5, 1, 8),
    ]
    for px, py, pz in planter_spots:
        if _in_footprint(px, pz) and not _in_pool(px, pz):
            world.set(px, py, pz, "moss_block", ZONE)
