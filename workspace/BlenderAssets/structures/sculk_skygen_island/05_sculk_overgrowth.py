"""Section 05: Sculk catalysts, shriekers, sensors, crystals, lanterns, candles, carpets, and auto-veins."""
from __future__ import annotations

from voxel_core import (
    VoxelWorld,
    base_block_name,
    dist_from_center,
    fbm_2d,
    in_gen_clearance,
)

ZONE = "05_Sculk_Overgrowth_And_Props"


def _place_if_supported(world: VoxelWorld, x: int, y: int, z: int, block: str, overwrite: bool = False) -> bool:
    if not overwrite and world.get(x, y, z) is not None:
        return False
    if not world.is_full_opaque(x, y - 1, z):
        return False
    world.set(x, y, z, block, ZONE, overwrite=overwrite)
    return True


def build(world: VoxelWorld) -> None:
    # ------------------------------------------------------------------
    # Sculk Catalysts (organic corruption nodes)
    # ------------------------------------------------------------------
    catalyst_spots = [
        (-2, 3, -7),
        (1, 3, -7),
        (-6, 3, -7),
        (5, 3, -7),
        (-9, 2, -2),
        (8, 2, -1),
        (-7, 2, -4),
        (6, 2, -4),
    ]
    for cx, cy, cz in catalyst_spots:
        if world.is_full_opaque(cx, cy - 1, cz):
            world.set(cx, cy, cz, "sculk_catalyst", ZONE)

    # ------------------------------------------------------------------
    # Ceremonial Sculk Shriekers flanking the dais opening
    # ------------------------------------------------------------------
    for sx, sy, sz in ((-3, 3, -5), (2, 3, -5)):
        _place_if_supported(world, sx, sy, sz, "sculk_shrieker", overwrite=True)

    # ------------------------------------------------------------------
    # Sculk Sensors nestled on back/rim sculk patches
    # ------------------------------------------------------------------
    sensor_spots = [
        (-7, 2, -3),
        (6, 2, -3),
        (-6, 2, 6),
        (5, 2, 6),
        (-7, 2, 4),
        (6, 2, 4),
        (-3, 2, -9),
        (2, 2, -9),
    ]
    for sx, sy, sz in sensor_spots:
        if in_gen_clearance(sx, sz, margin=1):
            continue
        _place_if_supported(world, sx, sy, sz, "sculk_sensor", overwrite=False)

    # ------------------------------------------------------------------
    # Dark Prismarine & Sculk Crystalline Outcrops (rear & flanks)
    # ------------------------------------------------------------------
    crystals = [
        # Behind NW arch
        [(-7, 2, -7), (-7, 3, -7), (-7, 4, -7)],
        [(-6, 2, -8), (-6, 3, -8)],
        # Behind NE arch
        [(6, 2, -7), (6, 3, -7), (6, 4, -7)],
        [(5, 2, -8), (5, 3, -8)],
        # West & East deep flanks (strictly outside gen clearance)
        [(-9, 2, 3), (-9, 3, 3)],
        [(8, 2, 2), (8, 3, 2)],
    ]
    for chain_pts in crystals:
        base_x, base_y, base_z = chain_pts[0]
        if not world.is_full_opaque(base_x, base_y - 1, base_z):
            continue
        for i, (x, y, z) in enumerate(chain_pts):
            if world.get(x, y, z) is not None:
                continue
            blk = "prismarine_bricks" if i == len(chain_pts) - 1 else "dark_prismarine"
            world.set(x, y, z, blk, ZONE)

    # ------------------------------------------------------------------
    # Standing Soul Lanterns flanking South arrival & dais front corners
    # ------------------------------------------------------------------
    for lx, ly, lz in ((-4, 3, 8), (3, 3, 8), (-6, 3, -4), (5, 3, -4)):
        if world.is_full_opaque(lx, ly - 1, lz):
            world.lantern(lx, ly, lz, soul=True, hanging=False, zone=ZONE)

    # ------------------------------------------------------------------
    # Lit Cyan Candle Clusters on sanctum dais & side plinth ledges
    # ------------------------------------------------------------------
    candle_spots = [
        (-2, 3, -5, 3),
        (1, 3, -5, 3),
        (-5, 3, -7, 2),
        (4, 3, -7, 2),
        (-5, 3, 8, 2),  # check support below
        (4, 3, 8, 2),
    ]
    for cx, cy, cz, count in candle_spots:
        if world.is_full_opaque(cx, cy - 1, cz) and world.get(cx, cy, cz) is None:
            world.candle(cx, cy, cz, color="cyan", candles=count, lit=True, zone=ZONE)

    # ------------------------------------------------------------------
    # Acoustic Gray & Cyan Carpet Touches on South Runner & Dais
    # ------------------------------------------------------------------
    for z in (5, 6, 7, 8):
        for x in (-1, 0):
            if world.is_full_opaque(x, 1, z) and world.get(x, 2, z) is None:
                world.set(x, 2, z, "gray_carpet", ZONE)
    for x in (-1, 0):
        if world.is_full_opaque(x, 1, 9) and world.get(x, 2, 9) is None:
            world.set(x, 2, 9, "cyan_carpet", ZONE)

    # ------------------------------------------------------------------
    # Auto-Computed Creeping Sculk Veins (strictly onto real solid faces)
    # ------------------------------------------------------------------
    for y in range(2, 10):
        for z in range(-10, 8):
            for x in range(-10, 10):
                if world.get(x, y, z) is not None:
                    continue
                if in_gen_clearance(x, z, margin=1):
                    continue
                # Keep South arrival entrance open & tidy
                if -3 <= x <= 2 and z >= 5:
                    continue
                r = dist_from_center(x, z)
                if r > 10.6:
                    continue
                vn = fbm_2d(x * 0.62 + y * 0.37, z * 0.62 - y * 0.29, octaves=2, seed=313)
                # Horizontal deck veins creeping from sculk blocks onto nearby slate
                if y == 2:
                    below = world.get(x, 1, z)
                    if below and base_block_name(below) not in ("sculk", "cyan_stained_glass", "gray_wool"):
                        has_sculk_nb = any(
                            (nb := world.get(x + dx, 1, z + dz)) and "sculk" in nb
                            for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))
                        )
                        if has_sculk_nb and vn > 0.44:
                            world.vein_auto(x, y, z, zone=ZONE, allowed_faces=["down"])
                else:
                    # Vertical vein creeps hugging the portal jambs, buttresses, & ruined pillars
                    near_arch_or_pillar = (
                        (-6 <= x <= 5 and -8 <= z <= -4 and y <= 9)
                        or (abs(x - (-8)) <= 1 and abs(z - (-5)) <= 1 and y <= 6)
                        or (abs(x - 7) <= 1 and abs(z - (-5)) <= 1 and y <= 5)
                        or (abs(x - (-8)) <= 1 and abs(z - 5) <= 1 and y <= 4)
                        or (abs(x - 7) <= 1 and abs(z - 5) <= 1 and y <= 4)
                    )
                    if near_arch_or_pillar and vn > 0.64:
                        world.vein_auto(x, y, z, zone=ZONE, allowed_faces=["north", "south", "east", "west"])
