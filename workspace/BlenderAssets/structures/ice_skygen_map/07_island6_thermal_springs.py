"""07_island6_thermal_springs.py — Island 6: Thermal Ice Springs.

Features:
  - 4 dramatic dark basalt/blackstone geothermal crags & steaming fumaroles on the outer rim
    (elevated safe magma/campfire vents + wispy 6-connected ascending white_stained_glass/cobweb steam)
  - Warm open-air timber & oxidized-copper hot-spring gazebo along the SW rim overlooking the teal pools
  - Contrast-rich amber lantern posts & oxidized copper walkways framing the wide-open PvP floor
"""
from __future__ import annotations

import math

from map_layout import (
    DECK_Y,
    ISLAND_BY_IDX,
    draw_6conn_voxels,
    island_contains,
    island_radius,
    place_pillar_lantern,
)
from voxel_core import VoxelWorld, value_noise_2d

ZONE = "07_I6_Thermal_Springs"
ISL = ISLAND_BY_IDX[6]


def _build_thermal_fumarole_crag(
    world: VoxelWorld,
    bx: int,
    bz: int,
    base_r: float = 4.2,
    height: int = 10,
    has_steam: bool = True,
    seed: int = 611,
) -> None:
    """Dark basalt/blackstone volcanic crag capped with snow, glowing magma crater & wispy steam plume."""
    y0 = DECK_Y + 1
    ri = int(math.ceil(base_r)) + 1

    # Stepped tapering rocky cone with recessed glowing vent at top
    for dy in range(height):
        t = dy / float(max(1, height - 1))
        rad = base_r * (1.0 - 0.72 * t)
        wy = y0 + dy
        for dx in range(-ri, ri + 1):
            for dz in range(-ri, ri + 1):
                d = math.hypot(dx, dz)
                n = value_noise_2d((bx + dx) * 0.45 + dy * 0.25, (bz + dz) * 0.45 - dy * 0.2, seed=seed)
                eff_r = rad + (n - 0.5) * 1.15
                if d > eff_r:
                    continue
                wx, wz = bx + dx, bz + dz
                if dy == 0 and world.get(wx, DECK_Y, wz) is None:
                    continue
                # Recessed glowing caldera at the top center
                if dy >= height - 2 and d < 1.15:
                    if dy == height - 2:
                        world.set(wx, wy, wz, "magma_block", ZONE)
                    elif has_steam and dx == 0 and dz == 0:
                        world.campfire(wx, wy, wz, soul=False, lit=True, zone=ZONE)
                    continue
                # Material blend: dark basalt/blackstone base, oxidized copper mineral seams, snow caps
                if n < 0.34:
                    blk = "basalt"
                elif n < 0.62:
                    blk = "blackstone"
                elif n < 0.78:
                    blk = "polished_basalt"
                elif n < 0.89:
                    blk = "oxidized_copper"
                else:
                    blk = "packed_ice"
                world.set(wx, wy, wz, blk, ZONE)

    # Snow-frosted shoulders on outer rock ledges
    for dx in range(-ri, ri + 1):
        for dz in range(-ri, ri + 1):
            if abs(dx) <= 1 and abs(dz) <= 1:
                continue
            wx, wz = bx + dx, bz + dz
            for wy in range(y0 + height, y0, -1):
                if world.is_full_opaque(wx, wy - 1, wz) and world.get(wx, wy, wz) is None:
                    if value_noise_2d(wx * 0.5, wz * 0.5, seed=seed + 5) > 0.48:
                        world.snow_layer(wx, wy, wz, layers=2, zone=ZONE)
                    break

    # Wispy 6-connected ascending geothermal steam plume anchored directly above crater campfire!
    if has_steam:
        py0 = y0 + height - 1
        plume_pts = [(bx, py0 + 1, bz)]
        for k in range(1, 7):
            drift_x = int(round(math.sin(k * 0.65 + seed) * 1.15))
            drift_z = int(round(math.cos(k * 0.55 - seed) * 1.05))
            plume_pts.append((bx + drift_x, py0 + 1 + k, bz + drift_z))
        draw_6conn_voxels(
            world,
            plume_pts,
            lambda t, x, y, z: "white_stained_glass" if (y % 2 == 0) else "cobweb",
            ZONE,
        )


def _build_thermal_gazebo(world: VoxelWorld, cx: int, cz: int) -> None:
    """Open 7x7 timber & oxidized-copper hot-spring pavilion perched on the SW rim (100% open PvP pass-through)."""
    y0 = DECK_Y + 1  # y=3
    r = 3
    # Solid stone/copper floor plinth
    for dx in range(-r, r + 1):
        for dz in range(-r, r + 1):
            wx, wz = cx + dx, cz + dz
            if world.get(wx, DECK_Y, wz) is not None:
                blk = "oxidized_cut_copper" if (abs(dx) == r or abs(dz) == r) else "polished_basalt"
                world.set(wx, DECK_Y, wz, blk, ZONE)

    # 4 corner spruce timber columns (completely open sides so players fight freely through!)
    for sx in (-r, r):
        for sz in (-r, r):
            wx, wz = cx + sx, cz + sz
            world.set(wx, y0, wz, "polished_basalt", ZONE)
            for dy in range(1, 5):
                world.log(wx, y0 + dy, wz, "spruce", axis="y", zone=ZONE)
            # Warm hanging lanterns inward from corner roof beams
            in_x = wx - (1 if sx > 0 else -1)
            in_z = wz - (1 if sz > 0 else -1)
            world.set(in_x, y0 + 5, in_z, "spruce_planks", ZONE)
            world.lantern(in_x, y0 + 4, in_z, soul=False, hanging=True, zone=ZONE)

    # Unbroken horizontal eaves beam ring at y0+5
    for dx in range(-r, r + 1):
        world.log(cx + dx, y0 + 5, cz - r, "spruce", axis="x", zone=ZONE)
        world.log(cx + dx, y0 + 5, cz + r, "spruce", axis="x", zone=ZONE)
    for dz in range(-r + 1, r):
        world.log(cx - r, y0 + 5, cz + dz, "spruce", axis="z", zone=ZONE)
        world.log(cx + r, y0 + 5, cz + dz, "spruce", axis="z", zone=ZONE)

    # Swept tiered oxidized-copper pagoda roof (y0+5..y0+9) with overhanging eaves & snow frosting
    for tier, tr in ((0, r + 1), (1, r), (2, r - 1), (3, 1)):
        ry = y0 + 5 + tier
        for dx in range(-tr, tr + 1):
            for dz in range(-tr, tr + 1):
                on_edge = abs(dx) == tr or abs(dz) == tr
                if not on_edge:
                    if tier >= 1:
                        world.set(cx + dx, ry, cz + dz, "oxidized_cut_copper", ZONE, overwrite=False)
                    continue
                if tier == 0 and abs(dx) == tr and abs(dz) == tr:
                    # Upturned corner eaves block
                    world.set(cx + dx, ry, cz + dz, "prismarine_bricks", ZONE)
                    world.slab(cx + dx, ry + 1, cz + dz, "oxidized_cut_copper", stype="bottom", zone=ZONE)
                    continue
                if abs(dx) == tr and abs(dz) < tr:
                    world.stair(cx + dx, ry, cz + dz, "oxidized_cut_copper", facing="west" if dx > 0 else "east", zone=ZONE)
                elif abs(dz) == tr and abs(dx) < tr:
                    world.stair(cx + dx, ry, cz + dz, "oxidized_cut_copper", facing="north" if dz > 0 else "south", zone=ZONE)
                else:
                    world.set(cx + dx, ry, cz + dz, "oxidized_cut_copper", ZONE)

    # Finial crown
    world.set(cx, y0 + 9, cz, "prismarine_bricks", ZONE)
    world.lantern(cx, y0 + 10, cz, soul=False, hanging=False, zone=ZONE)


def build(world: VoxelWorld) -> None:
    cx, cz = ISL.cx, ISL.cz

    # 1. Four dramatic dark basalt thermal crags & steaming fumaroles along N, NE, E, and S rims
    # Avoid WNW entry (~ -2.92 rad), SE exit (~ 0.94 rad), and gens (-8, -9) & (10, -4)
    crags = [
        (-1.45, 17.5, 4.4, 11, True, 621),   # North towering steaming caldera
        (-0.55, 17.8, 3.9, 9, True, 622),    # NE basalt crag + steam
        (0.18, 18.2, 3.6, 8, False, 623),    # East frosted basalt ridge
        (1.92, 17.5, 4.1, 10, True, 624),    # South-SW thermal fumarole
    ]
    for ang, dist, br, h, steam, sd in crags:
        fx = int(round(cx + math.cos(ang) * dist))
        fz = int(round(cz + math.sin(ang) * dist))
        if island_contains(ISL, fx, fz, margin=2.5)[0]:
            _build_thermal_fumarole_crag(world, fx, fz, base_r=br, height=h, has_steam=steam, seed=sd)

    # 2. Warm timber & oxidized-copper hot-spring gazebo along the WSW rim
    _build_thermal_gazebo(world, cx - 14, cz + 8)

    # 3. Warm amber lantern bollards framing the glowing cyan thermal pools (striking teal vs amber!)
    for lx, lz in ((cx - 1, cz - 14), (cx + 14, cz + 6), (cx - 10, cz + 14), (cx + 2, cz + 12)):
        if island_contains(ISL, lx, lz, margin=2.2)[0]:
            place_pillar_lantern(
                world,
                lx,
                lz,
                base_y=DECK_Y,
                post_block="spruce_fence",
                base_block="polished_basalt",
                soul=False,
                height=3,
                zone=ZONE,
            )

    # 4. Stepped auto-step oxidized-copper & basalt terrace rim stones around the glowing cyan pools
    for pcx, pcz in ((cx - 4, cz + 5), (cx + 5, cz - 4), (cx - 7, cz - 5)):
        for ang_i in range(0, 16, 2):
            a = ang_i * (math.pi / 8.0)
            rx = int(round(pcx + math.cos(a) * 4.5))
            rz = int(round(pcz + math.sin(a) * 4.5))
            if world.get(rx, DECK_Y, rz) is not None and world.get(rx, DECK_Y + 1, rz) is None:
                if ang_i % 4 == 0:
                    world.slab(rx, DECK_Y + 1, rz, "oxidized_cut_copper", stype="bottom", zone=ZONE)
                else:
                    world.slab(rx, DECK_Y + 1, rz, "polished_basalt", stype="bottom", zone=ZONE)

    # 5. Small contrasting cyan-ice & basalt rim clusters around far perimeter
    for bx, bz in ((cx + 15, cz - 10), (cx - 16, cz - 10)):
        if island_contains(ISL, bx, bz, margin=2.0)[0]:
            world.set(bx, DECK_Y + 1, bz, "basalt", ZONE)
            world.set(bx + 1, DECK_Y + 1, bz, "oxidized_copper", ZONE)
            world.set(bx, DECK_Y + 2, bz, "blue_ice", ZONE)
            world.set(bx, DECK_Y + 3, bz, "light_blue_stained_glass", ZONE)
