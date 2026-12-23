"""Section 01: Top-only 20-block circular crust (flat y=0 bottom, y=1 deck, y=2 rim/mounds)."""
from __future__ import annotations

import math

from voxel_core import (
    GEN_EAST_CENTER,
    GEN_WEST_CENTER,
    ISLAND_CX,
    ISLAND_CZ,
    ISLAND_RADIUS,
    VoxelWorld,
    dist_from_center,
    fbm_2d,
    in_gen_clearance,
)

ZONE = "01_Terrain_Crust"

# Anchored 1-2 block rim buttress pads at pillar angles & rear portal (strictly y >= 0)
_RIM_BUTTRESSES = [
    # North portal rear buttress (slight organic bulge behind arch)
    (-5, -10), (-4, -10), (-3, -10), (2, -10), (3, -10), (4, -10),
    (-2, -11), (-1, -11), (0, -11), (1, -11),
    # NW / NE / SW / SE subtle anchored rim outcroppings
    (-9, -6), (-10, -5), (-10, -4), (-9, -7),
    (8, -6), (9, -5), (9, -4), (8, -7),
    (-10, 3), (-10, 4), (-9, 5), (-9, 6),
    (9, 3), (9, 4), (8, 5), (8, 6),
    # West & East rib base anchors (+1 block outward at z = -2..1)
    (-11, -1), (-11, 0), (-11, 1),
    (10, -2), (10, -1), (10, 0),
]


def _cardinal_inward_facing(x: int, z: int) -> str:
    dx = ISLAND_CX - x
    dz = ISLAND_CZ - z
    if abs(dx) >= abs(dz):
        return "east" if dx > 0 else "west"
    return "south" if dz > 0 else "north"


def _is_conduit_cell(x: int, z: int) -> bool:
    # Central glowing Ancient City soul-glass channel running N-S (stops cleanly at z=3 fork)
    if x in (-1, 0) and -5 <= z <= 3:
        return True
    # East-West branches directly into the inner edges of both gen pedestals (z=1)
    if z == 1 and (-3 <= x <= -2 or 1 <= x <= 2):
        return True
    return False


def build(world: VoxelWorld) -> None:
    # ------------------------------------------------------------------
    # Layer y = 0 : Flat-bottom 20-block diameter circle base + anchors
    # ------------------------------------------------------------------
    base_coords = set()
    for z in range(-11, 11):
        for x in range(-11, 11):
            if dist_from_center(x, z) <= ISLAND_RADIUS:
                base_coords.add((x, z))
    for bx, bz in _RIM_BUTTRESSES:
        base_coords.add((bx, bz))

    for x, z in sorted(base_coords):
        r = dist_from_center(x, z)
        n = fbm_2d(x * 0.24, z * 0.24, octaves=3, seed=17)
        if _is_conduit_cell(x, z):
            world.set(x, 0, z, "sea_lantern", ZONE)
        elif r >= 9.0:
            blk = "cobbled_deepslate" if n < 0.48 else "deepslate_bricks"
            world.set(x, 0, z, blk, ZONE)
        else:
            if n < 0.36:
                blk = "deepslate"
            elif n < 0.72:
                blk = "cobbled_deepslate"
            else:
                blk = "deepslate_bricks"
            world.set(x, 0, z, blk, ZONE)

    # Support glowing sea_lanterns directly under both gen sockets at y = 0
    for gx, _, gz in (GEN_WEST_CENTER, GEN_EAST_CENTER):
        world.set(gx, 0, gz, "sea_lantern", ZONE)

    # ------------------------------------------------------------------
    # Layer y = 1 : Main Ancient City deck, runner, conduit, & sculk spread
    # ------------------------------------------------------------------
    for x, z in sorted(base_coords):
        r = dist_from_center(x, z)
        n = fbm_2d(x * 0.22, z * 0.22, octaves=3, seed=43)
        sculk_n = fbm_2d(x * 0.28 + 3.1, z * 0.28 - 1.7, octaves=3, seed=91)

        if _is_conduit_cell(x, z):
            world.set(x, 1, z, "cyan_stained_glass", ZONE)
            continue

        # Outer 1-block chamfered rim trim (except wide South arrival opening)
        is_south_entry = (-3 <= x <= 2 and z >= 7)
        if (x, z) in _RIM_BUTTRESSES and r > ISLAND_RADIUS:
            blk = "sculk" if (sculk_n > 0.56 and not is_south_entry) else (
                "polished_deepslate" if n > 0.55 else "cobbled_deepslate"
            )
            world.set(x, 1, z, blk, ZONE)
            continue

        # South arrival acoustic gray_wool runner leading into central conduit fork
        if x in (-1, 0) and 4 <= z <= 9:
            world.set(x, 1, z, "gray_wool", ZONE)
            continue
        if x in (-2, 1) and 4 <= z <= 8:
            world.set(x, 1, z, "polished_deepslate", ZONE)
            continue

        # Central promenade border framing
        if x in (-2, 1) and -3 <= z <= 3:
            world.set(x, 1, z, "chiseled_deepslate" if z % 3 == 0 else "polished_deepslate", ZONE)
            continue

        # Keep clean Ancient City tile ring around South entry & both gen clearings
        in_south_plaza = (-3 <= x <= 2 and 3 <= z <= 9)
        near_gen = in_gen_clearance(x, z, margin=1)

        # Creeping sculk from West, East, and North edges
        edge_bias = max(0.0, (r - 5.2) / 4.8)
        north_bias = max(0.0, (-z - 1.5) / 8.5)
        sculk_score = sculk_n * 0.68 + edge_bias * 0.42 + north_bias * 0.25

        if not in_south_plaza and not near_gen and sculk_score > 0.68:
            world.set(x, 1, z, "sculk", ZONE)
        elif not in_south_plaza and not near_gen and sculk_score > 0.60 and r > 7.2:
            world.set(x, 1, z, "cyan_terracotta" if n > 0.5 else "sculk", ZONE)
        elif r >= 8.9 and not is_south_entry:
            blk = "polished_deepslate" if n > 0.55 else "deepslate_bricks"
            world.set(x, 1, z, blk, ZONE)
        else:
            if n < 0.40:
                blk = "deepslate_tiles"
            elif n < 0.60:
                blk = "cracked_deepslate_tiles" if sculk_n > 0.48 else "deepslate_bricks"
            elif n < 0.80:
                blk = "cracked_deepslate_bricks"
            else:
                blk = "deepslate_tiles"
            world.set(x, 1, z, blk, ZONE)

    # Flush reinforced entrance threshold framing at the South lip
    world.set(-3, 1, 8, "chiseled_deepslate", ZONE)
    world.set(2, 1, 8, "chiseled_deepslate", ZONE)
    world.set(-3, 1, 9, "polished_deepslate", ZONE)
    world.set(2, 1, 9, "polished_deepslate", ZONE)
    world.set(-2, 1, 9, "deepslate_bricks", ZONE)
    world.set(1, 1, 9, "deepslate_bricks", ZONE)

    # Subtle dark_prismarine inlaid accents flanking the central conduit
    for px, pz in ((-3, 4), (2, 4), (-3, -2), (2, -2)):
        world.set(px, 1, pz, "dark_prismarine", ZONE)

    # ------------------------------------------------------------------
    # Layer y = 2 : Sculpted circular rim curbing & organic sculk mounds
    # ------------------------------------------------------------------
    for x, z in sorted(base_coords):
        r = dist_from_center(x, z)
        is_south_entry = (-3 <= x <= 2 and z >= 6)
        if is_south_entry or in_gen_clearance(x, z, margin=1):
            continue

        # Subtle creeping sculk mounds in NW and NE back corners
        if z <= -4 and 5.8 <= r <= 9.6:
            mn = fbm_2d(x * 0.35, z * 0.35, octaves=2, seed=131)
            if mn > 0.60 and not (-5 <= x <= 4 and z >= -7):
                world.set(x, 2, z, "sculk", ZONE)
                continue

        # Sculpted outer rim curbing along r in [8.8..10.4]
        if 8.85 <= r <= 10.45:
            ang = math.atan2(z - ISLAND_CZ, x - ISLAND_CX)
            rn = fbm_2d(x * 0.45, z * 0.45, octaves=2, seed=211)
            # Leave slight natural broken gaps in the rim
            if 0.25 < rn < 0.36:
                continue
            # Ensure buttress edge slabs sit cleanly on y=1 full blocks
            if world.get(x, 1, z) is None:
                continue
            if abs(math.sin(ang * 4.0)) > 0.86 and rn > 0.52:
                world.wall(x, 2, z, "cobbled_deepslate", ZONE)
            elif rn > 0.68:
                world.stair(x, 2, z, "polished_deepslate", _cardinal_inward_facing(x, z), "bottom", ZONE)
            else:
                world.slab(x, 2, z, "deepslate_tile", "bottom", ZONE)

    # South arrival flanking low curb piers (framing open 6-block entrance)
    world.set(-4, 2, 8, "chiseled_deepslate", ZONE)
    world.set(3, 2, 8, "chiseled_deepslate", ZONE)
    world.slab(-4, 2, 7, "deepslate_tile", "bottom", ZONE)
    world.slab(3, 2, 7, "deepslate_tile", "bottom", ZONE)
    world.slab(-5, 2, 8, "polished_deepslate", "bottom", ZONE)
    world.slab(4, 2, 8, "polished_deepslate", "bottom", ZONE)

    # Small recessed step bevel along the South lip of the circle
    for sx in (-2, 1):
        world.slab(sx, 2, 9, "deepslate_tile", "bottom", ZONE)
    world.set(-3, 2, 9, "cobbled_deepslate_wall", ZONE)
    world.set(2, 2, 9, "cobbled_deepslate_wall", ZONE)
