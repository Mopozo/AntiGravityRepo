"""Section 03: Raised North sanctum dais and broken multi-plane Ancient City portal arch."""
from __future__ import annotations

from voxel_core import VoxelWorld

ZONE = "03_Ancient_City_Arch"


def build(world: VoxelWorld) -> None:
    # ------------------------------------------------------------------
    # Raised North Sanctum Dais (y = 2, x in [-6..5], z in [-8..-4])
    # ------------------------------------------------------------------
    for z in range(-8, -4):
        for x in range(-6, 6):
            if world.get(x, 1, z) is None:
                continue
            if z == -5 and x in (-1, 0):
                # Glowing soul threshold step into the portal opening
                world.set(x, 2, z, "cyan_stained_glass", ZONE)
                world.set(x, 1, z, "sea_lantern", ZONE)
            elif (x in (-6, 5) and z in (-8, -5)) or (x in (-2, 1) and z == -5):
                world.set(x, 2, z, "chiseled_deepslate", ZONE)
            elif (x + z) % 3 == 0:
                world.set(x, 2, z, "cracked_deepslate_bricks", ZONE)
            else:
                world.set(x, 2, z, "deepslate_tiles", ZONE)

    # Dais front step row at z = -4 (leaving center x=-1..0 conduit open!)
    for x in range(-5, 5):
        if x in (-1, 0):
            continue
        world.stair(x, 2, -4, "deepslate_brick", "north", "bottom", ZONE)
    # Corner anchor plinth blocks flanking the stairs
    world.set(-6, 2, -4, "chiseled_deepslate", ZONE)
    world.set(5, 2, -4, "chiseled_deepslate", ZONE)

    # Solid sill under the Ancient City portal frame (x = -4..3, z = -6, y = 2)
    for x in range(-4, 4):
        world.set(x, 2, -6, "reinforced_deepslate", ZONE)

    # ------------------------------------------------------------------
    # Broken Multi-Plane Reinforced Deepslate Portal Frame (z = -6)
    # ------------------------------------------------------------------
    # Intact West jamb: x = -4, y = 3..10
    for y in range(3, 11):
        world.set(-4, y, -6, "reinforced_deepslate", ZONE)

    # Intact lintel sweeping East to x = 1, fracturing raggedly at x = 2
    for x in range(-4, 2):
        world.set(x, 10, -6, "reinforced_deepslate", ZONE)
    world.set(2, 10, -6, "cracked_deepslate_bricks", ZONE)
    world.set(2, 9, -6, "deepslate_bricks", ZONE)

    # Fractured East jamb: x = 3, y = 3..7 (broken open gap at y = 8..9)
    for y in range(3, 8):
        world.set(3, y, -6, "reinforced_deepslate", ZONE)
    world.set(3, 8, -6, "cracked_deepslate_bricks", ZONE)
    world.slab(3, 9, -6, "deepslate_tile", "bottom", ZONE)

    # ------------------------------------------------------------------
    # Deep Multi-Plane Buttresses & Corbels (x = -5 & x = 4, z = -7..-5)
    # ------------------------------------------------------------------
    # West Buttress (intact tall tower pier supporting brazier crown)
    for y in range(2, 12):
        for bz in (-7, -6, -5):
            if bz == -6:
                blk = "chiseled_deepslate" if y in (3, 6, 9) else (
                    "polished_deepslate" if y in (2, 11) else "deepslate_bricks"
                )
                world.set(-5, y, bz, blk, ZONE)
            else:
                if y <= 10:
                    if y in (3, 6, 9):
                        world.set(-5, y, bz, "polished_deepslate", ZONE)
                    elif y in (4, 8) and bz == -5:
                        world.wall(-5, y, bz, "deepslate_tile", ZONE)
                    else:
                        blk = "cracked_deepslate_bricks" if (y == 5 and bz == -7) else "deepslate_bricks"
                        world.set(-5, y, bz, blk, ZONE)

    # West outer wing plinth & step-up corbel
    for y in (2, 3, 4):
        world.set(-6, y, -6, "chiseled_deepslate" if y == 3 else "deepslate_bricks", ZONE)
    world.stair(-6, 5, -6, "polished_deepslate", "east", "bottom", ZONE)
    world.stair(-5, 11, -5, "deepslate_brick", "north", "bottom", ZONE)
    world.stair(-5, 11, -7, "deepslate_brick", "south", "bottom", ZONE)
    world.slab(-6, 11, -6, "deepslate_tile", "bottom", ZONE)
    world.set(-6, 10, -6, "polished_deepslate", ZONE)
    world.stair(-6, 9, -6, "deepslate_brick", "east", "top", ZONE)

    # Crown cornice over the intact West lintel span (multi-plane top relief)
    for x in range(-4, 2):
        if x in (-4, -1, 1):
            world.set(x, 11, -6, "polished_deepslate", ZONE)
            world.slab(x, 12, -6, "deepslate_tile", "bottom", ZONE)
        else:
            world.set(x, 11, -6, "deepslate_bricks", ZONE)
    # Front/back overhanging cornice trims
    for x in (-4, -2, 0):
        world.stair(x, 11, -5, "deepslate_brick", "north", "bottom", ZONE)
        world.stair(x, 11, -7, "deepslate_brick", "south", "bottom", ZONE)
    # Broken cornice stair cap at East fracture tip
    world.stair(2, 11, -6, "deepslate_brick", "west", "bottom", ZONE)

    # West buttress crown Soul Campfire brazier
    world.set(-5, 11, -6, "chiseled_deepslate", ZONE)
    world.campfire(-5, 12, -6, soul=True, lit=True, zone=ZONE)

    # East Buttress (ruined lower silhouette contrasting West)
    for y in range(2, 9):
        for bz in (-7, -6, -5):
            if bz == -6:
                blk = "chiseled_deepslate" if y in (3, 6) else (
                    "cracked_deepslate_bricks" if y == 8 else "deepslate_bricks"
                )
                world.set(4, y, bz, blk, ZONE)
            else:
                if y <= (6 if bz == -5 else 7):
                    if y == 3:
                        world.set(4, y, bz, "polished_deepslate", ZONE)
                    elif y == 5 and bz == -5:
                        world.wall(4, y, bz, "deepslate_tile", ZONE)
                    else:
                        blk = "cracked_deepslate_bricks" if (y >= 6) else "deepslate_bricks"
                        world.set(4, y, bz, blk, ZONE)

    # East outer wing plinth & ruined cap
    for y in (2, 3):
        world.set(5, y, -6, "chiseled_deepslate" if y == 3 else "deepslate_bricks", ZONE)
    world.stair(5, 4, -6, "polished_deepslate", "west", "bottom", ZONE)
    world.slab(4, 9, -6, "deepslate_tile", "bottom", ZONE)
    world.stair(4, 7, -5, "cracked_deepslate_brick", "north", "bottom", ZONE)
    world.stair(4, 8, -7, "deepslate_brick", "south", "bottom", ZONE)

    # Subtle inner jamb corner corbels beneath the intact lintel (anchored to solid blocks!)
    world.stair(-3, 9, -6, "polished_deepslate", "west", "top", ZONE)
    world.slab(-3, 3, -5, "deepslate_tile", "bottom", ZONE)
    world.slab(2, 3, -5, "deepslate_tile", "bottom", ZONE)

    # Grounded wall flutings on front inner edges of buttresses (y=2..3 on dais)
    world.wall(-4, 3, -5, "deepslate_tile", ZONE)
    world.wall(3, 3, -5, "deepslate_tile", ZONE)

    # Hanging soul lanterns on chains strictly below full solid reinforced_deepslate lintel
    world.chain(-2, 9, 9, -6, zone=ZONE)
    world.lantern(-2, 8, -6, soul=True, hanging=True, zone=ZONE)

    world.chain(0, 8, 9, -6, zone=ZONE)
    world.lantern(0, 7, -6, soul=True, hanging=True, zone=ZONE)

    # Rear stone reinforcement stepping down cleanly onto dais at z = -7
    world.stair(-4, 3, -7, "polished_deepslate", "south", "bottom", ZONE)
    world.stair(3, 3, -7, "polished_deepslate", "south", "bottom", ZONE)
    world.set(-4, 4, -7, "deepslate_bricks", ZONE)
    world.stair(-4, 5, -7, "deepslate_brick", "south", "bottom", ZONE)
