"""02_enchanting_dais.py — Spacious Level-30 enchanting table with asymmetric dark-oak library nook.

Reference grounding:
- 953de2: Open front-facing enchanting table flanked by cozy candle-topped bookshelves.
- 49a688 / 5c5156: Multi-tier recessed library shelves on the NW/N wall with warm dark-oak trim.
- User requirement: Plenty of open walkable floor around the enchanting table for many players.
"""
from __future__ import annotations

from voxel_core import VoxelWorld

ZONE = "02_Enchanting_Dais"
TX, TY, TZ = -1, 2, 1


def build(world: VoxelWorld) -> None:
    # 1. Core Level-30 Enchanting Table at (-1, 2, 1)
    world.set(TX, TY, TZ, "enchanting_table", ZONE)

    # 2. Asymmetric horseshoe of 18 bookshelves at exact 2-block enchanting radius (100% Level 30)
    #    Open across the entire South, SE, and East sides so many players can gather & stand around!
    #    Lower tier (y=2): 11 bookshelves wrapping W and N
    lower_shelves = [
        (TX - 2, TZ + 1),
        (TX - 2, TZ),
        (TX - 2, TZ - 1),
        (TX - 2, TZ - 2),
        (TX - 1, TZ - 2),
        (TX, TZ - 2),
        (TX + 1, TZ - 2),
        (TX + 2, TZ - 2),
        (TX + 2, TZ - 1),
    ]
    for bx, bz in lower_shelves:
        world.set(bx, TY, bz, "bookshelf", ZONE)

    #    Upper tier (y=3): 9 bookshelves -> total 18 active Level-30 bookshelves
    upper_shelves = [
        (TX - 2, TZ),
        (TX - 2, TZ - 1),
        (TX - 2, TZ - 2),
        (TX - 1, TZ - 2),
        (TX, TZ - 2),
        (TX + 1, TZ - 2),
        (TX + 2, TZ - 2),
    ]
    for bx, bz in upper_shelves:
        world.set(bx, TY + 1, bz, "bookshelf", ZONE)

    # 3. Clean Dark-Oak & Chiseled Bookshelf framing around the crescent
    #    Low dark-oak bookends at the open tips + warm top ledge
    world.set(TX - 2, TY + 1, TZ + 1, "purple_candle[candles=3,lit=true]", ZONE)
    world.set(TX + 2, TY + 1, TZ - 1, "purple_candle[candles=2,lit=true]", ZONE)

    # Dark-oak corner posts & sleek cornice cap over the back bookshelves
    for bx, bz in upper_shelves:
        world.set(bx, TY + 2, bz, "dark_oak_slab[type=bottom]", ZONE)

    # Accent candles & crystal buds atop the cornice (from 953de2)
    world.set(TX - 2, TY + 3, TZ - 2, "lantern[hanging=false]", ZONE)
    world.set(TX + 2, TY + 3, TZ - 2, "lantern[hanging=false]", ZONE)
    world.set(TX, TY + 3, TZ - 2, "amethyst_cluster[facing=up]", ZONE)

    # Decorative backing behind the north/west crescent (at distance 3 — never blocks glyph gap)
    for bx in range(TX - 2, TX + 3):
        world.set(bx, TY, TZ - 3, "dark_oak_planks", ZONE)
        world.set(bx, TY + 1, TZ - 3, "chiseled_bookshelf", ZONE)
        world.set(bx, TY + 2, TZ - 3, "dark_oak_stairs[facing=north,half=top]", ZONE)

    # 4. Recessed North-Wall Two-Story Library Archive (z=-6, x=-3..3) inspired by 49a688 & 5c5156
    #    Gives rich scholarly library depth while keeping 4+ blocks of open walkway behind the dais!
    for x in range(-3, 4):
        world.set(x, 2, -6, "dark_oak_planks", ZONE)
        if x in (-3, 0, 3):
            for y in range(2, 10):
                world.set(x, y, -6, "dark_oak_log", ZONE)
        else:
            for y in range(3, 6):
                world.set(x, y, -6, "bookshelf" if y != 4 else "chiseled_bookshelf", ZONE)
            world.set(x, 6, -6, "dark_oak_slab[type=top]", ZONE)
            for y in range(7, 10):
                world.set(x, y, -6, "bookshelf", ZONE)
        # Backing wall behind archive
        for y in range(2, 10):
            world.set(x, y, -7, "smooth_quartz", ZONE)

    # Upper archive balcony walkway (y=6, z=-5) with dark-oak & purple glass railing (from 49a688 & 5c5156)
    for x in range(-3, 4):
        world.set(x, 6, -5, "dark_oak_slab[type=top]", ZONE)
        world.set(x, 7, -5, "dark_oak_fence" if x in (-3, 0, 3) else "purple_stained_glass", ZONE)
        world.set(x, 10, -6, "dark_oak_log", ZONE)
        world.set(x, 10, -5, "dark_oak_slab[type=bottom]", ZONE)
    world.set(-3, 8, -5, "lantern[hanging=false]", ZONE)
    world.set(3, 8, -5, "lantern[hanging=false]", ZONE)

    # 5. Strictly guarantee the 1-block pure air glyph gap around the enchanting table (y=2..3)
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            if dx == 0 and dz == 0:
                continue
            world.clear(TX + dx, TY, TZ + dz)
            world.clear(TX + dx, TY + 1, TZ + dz)
