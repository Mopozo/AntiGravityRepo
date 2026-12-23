"""03_island2_crystal_grove.py — Island 2: Crystal Ice-Canopy Grove (Reference #2 inspired).

Features:
  - 5 tall pale-trunked (diorite/calcite/andesite/pale_oak) umbrella ice-canopy trees around the outer ring
  - High vaulted layered ice/packed_ice/blue_ice/stained_glass canopies (y=10..14, 7+ blocks PvP headroom!)
  - Delicate hanging icicles (light_blue_stained_glass_pane, white_stained_glass_pane, end_rod tips)
  - Frosted fallen pale log, rim glacial boulders, twin flanking crystal spurs, and open central PvP glade
"""
from __future__ import annotations

import math

from map_layout import (
    DECK_Y,
    ISLAND_BY_IDX,
    draw_6conn_voxels,
    draw_sweeping_ice_spire,
    island_contains,
    island_radius,
    place_pillar_lantern,
)
from voxel_core import VoxelWorld, value_noise_2d

ZONE = "03_I2_Crystal_Grove"
ISL = ISLAND_BY_IDX[2]


def _build_crystal_umbrella_tree(
    world: VoxelWorld,
    bx: int,
    bz: int,
    trunk_h: int = 8,
    canopy_r: float = 6.4,
    lean_x: float = 1.2,
    lean_z: float = -0.8,
    seed: int = 211,
) -> None:
    """Reference #2 hero crystal tree: tall pale stone/wood trunk + wide flat ice/snow umbrella canopy."""
    y0 = DECK_Y + 1  # y=3

    # Flared pale root buttresses at base (y=3..4)
    for dx, dz, fdir in ((-1, 0, "east"), (1, 0, "west"), (0, -1, "south"), (0, 1, "north")):
        if world.get(bx + dx, DECK_Y, bz + dz) is not None:
            world.set(bx + dx, y0, bz + dz, "diorite" if (dx + dz) % 2 == 0 else "calcite", ZONE)
            world.stair(bx + dx, y0 + 1, bz + dz, "diorite", facing=fdir, zone=ZONE)

    # Slightly curving pale 2x2 -> 1x2 trunk rising cleanly to y0 + trunk_h (giving 7+ blocks PvP clearance!)
    top_x, top_z = bx, bz
    pts = []
    for dy in range(trunk_h + 1):
        t = dy / float(trunk_h)
        cx = int(round(bx + lean_x * (t ** 1.4)))
        cz = int(round(bz + lean_z * (t ** 1.4)))
        cy = y0 + dy
        pts.append((cx, cy, cz))
        top_x, top_z = cx, cz

    def _trunk_blk(t: float, x: int, y: int, z: int) -> str:
        n = value_noise_2d(x * 0.6 + y * 0.4, z * 0.6 - y * 0.3, seed=seed)
        if n < 0.32:
            return "cobblestone"
        if n < 0.60:
            return "andesite"
        if n < 0.84:
            return "diorite"
        return "pale_oak_wood"

    draw_6conn_voxels(world, pts, _trunk_blk, ZONE)
    # Thicken lower half of trunk (2-block cross thickness for sturdy silhouette)
    for dy in range(0, trunk_h - 1):
        t = dy / float(trunk_h)
        cx = int(round(bx + lean_x * (t ** 1.4)))
        cz = int(round(bz + lean_z * (t ** 1.4)))
        cy = y0 + dy
        world.set(cx + 1, cy, cz, _trunk_blk(t, cx + 1, cy, cz), ZONE)
        if dy < trunk_h // 2:
            world.set(cx, cy, cz + 1, _trunk_blk(t, cx, cy, cz + 1), ZONE)

    # 4 sturdy upper boughs fanning horizontally under the umbrella canopy (y = top_y - 1 .. top_y)
    canopy_y = y0 + trunk_h
    bough_len = max(2, int(canopy_r * 0.55))
    for b_ang in (0.3, 1.85, 3.45, 5.0):
        ex = int(round(top_x + math.cos(b_ang) * bough_len))
        ez = int(round(top_z + math.sin(b_ang) * bough_len))
        draw_6conn_voxels(
            world,
            [(top_x, canopy_y - 1, top_z), (ex, canopy_y, ez)],
            lambda _t, x, y, z: "calcite" if (x + z) % 2 == 0 else "diorite",
            ZONE,
        )

    # Layered umbrella ice crystal canopy (y = canopy_y .. canopy_y + 3)
    ri = int(math.ceil(canopy_r)) + 1
    for dx in range(-ri, ri + 1):
        for dz in range(-ri, ri + 1):
            d = math.hypot(dx, dz)
            ang = math.atan2(dz, dx)
            lobe = 0.85 * math.cos(3.0 * ang + seed) + 0.55 * math.sin(5.0 * ang - seed)
            n = value_noise_2d((top_x + dx) * 0.35, (top_z + dz) * 0.35, seed=seed + 7)
            eff_r = canopy_r + lobe * 0.7 + (n - 0.5) * 1.4
            if d > eff_r:
                continue

            wx, wz = top_x + dx, top_z + dz
            rel = d / max(1.0, eff_r)
            # Dome thickness: flat-ish wide acacia crown (2-3 blocks thick in center, 1 at rim)
            layers = 3 if rel < 0.42 else (2 if rel < 0.78 else 1)
            for ly in range(layers):
                wy = canopy_y + ly
                nv = value_noise_2d(wx * 0.42 + ly, wz * 0.42 - ly, seed=seed + 31)
                if ly == 0:
                    # Deep blue_ice & packed_ice underside shadows so umbrella canopies pop against snow!
                    blk = "blue_ice" if nv < 0.62 else "packed_ice"
                elif ly == layers - 1 and rel < 0.78 and nv > 0.48:
                    blk = "snow_block" if nv > 0.68 else "packed_ice"
                elif rel > 0.74:
                    blk = "light_blue_stained_glass" if nv > 0.42 else "blue_ice"
                else:
                    blk = "blue_ice" if nv < 0.48 else ("packed_ice" if nv < 0.82 else "ice")
                world.set(wx, wy, wz, blk, ZONE)

            # Crisp snow cap frosting on top of the umbrella canopy
            top_wy = canopy_y + layers
            if rel < 0.72 and n > 0.38:
                world.snow_layer(wx, top_wy, wz, layers=2 if rel < 0.4 else 1, zone=ZONE, overwrite=False)

            # Delicate hanging icicles dripping beneath outer canopy rim (strictly y >= 7 for PvP!)
            if 0.52 <= rel <= 0.96 and canopy_y >= 10:
                ic_n = value_noise_2d(wx * 0.85, wz * 0.85, seed=seed + 97)
                if ic_n > 0.76:
                    drop = 2 if ic_n > 0.89 else 1
                    for k in range(1, drop + 1):
                        iy = canopy_y - k
                        if iy >= 7 and world.get(wx, iy, wz) is None:
                            if k == drop and ic_n > 0.92:
                                world.end_rod(wx, iy, wz, facing="down", zone=ZONE)
                            else:
                                pane = "light_blue_stained_glass_pane" if (wx + wz) % 2 == 0 else "white_stained_glass_pane"
                                world.set(wx, iy, wz, pane, ZONE)


def _build_ice_boulder(world: VoxelWorld, cx: int, cz: int, rad: float, seed: int) -> None:
    ri = int(math.ceil(rad))
    for dx in range(-ri, ri + 1):
        for dz in range(-ri, ri + 1):
            for dy in range(0, ri + 1):
                d = math.sqrt((dx / rad) ** 2 + (dz / rad) ** 2 + (dy / (rad * 0.85)) ** 2)
                n = value_noise_2d((cx + dx) * 0.5 + dy, (cz + dz) * 0.5, seed=seed)
                if d <= 0.95 + (n - 0.5) * 0.35:
                    wx, wy, wz = cx + dx, DECK_Y + 1 + dy, cz + dz
                    if dy == 0 and world.get(wx, DECK_Y, wz) is None:
                        continue
                    blk = "blue_ice" if n < 0.35 else ("packed_ice" if n < 0.72 else "calcite")
                    world.set(wx, wy, wz, blk, ZONE)


def build(world: VoxelWorld) -> None:
    cx, cz = ISL.cx, ISL.cz

    # 1. Five hero crystal umbrella trees around the perimeter (away from WNW entry, NE exit, and both gens!)
    # Gen offsets on I2 are (-7, -10) and (9, 8); entry ~2.88 rad (WNW); exit ~-0.65 rad (NE)
    trees = [
        (-2.25, 16.0, 9, 6.8, 1.5, 1.0, 221),   # NW sentinel hero tree
        (-1.35, 17.0, 8, 6.2, -0.8, 1.4, 222),  # North canopy tree
        (0.22, 16.5, 9, 6.6, -1.6, -0.5, 223),  # East canopy tree
        (1.38, 16.8, 8, 6.0, -0.6, -1.4, 224),  # South-SE canopy tree
        (2.15, 16.2, 8, 6.3, 1.2, -1.2, 225),   # SW canopy tree
    ]
    for ang, dist, th, cr, lx, lz, sd in trees:
        tx = int(round(cx + math.cos(ang) * dist))
        tz = int(round(cz + math.sin(ang) * dist))
        inside, _, _ = island_contains(ISL, tx, tz, margin=2.2)
        if inside:
            _build_crystal_umbrella_tree(world, tx, tz, trunk_h=th, canopy_r=cr, lean_x=lx, lean_z=lz, seed=sd)

    # 2. Twin slender crystalline rim spurs on far NNW & SSE edges (echoing Ref #2 background silhouettes)
    for ang, h, lean in ((-1.78, 16, 7.0), (1.72, 15, 6.5)):
        rmax = island_radius(ISL, ang) - 2.2
        sx = int(round(cx + math.cos(ang) * rmax))
        sz = int(round(cz + math.sin(ang) * rmax))
        draw_sweeping_ice_spire(
            world,
            bx=sx,
            by=DECK_Y,
            bz=sz,
            out_dx=math.cos(ang),
            out_dz=math.sin(ang),
            height=h,
            lean=lean,
            base_r=2.0,
            zone=ZONE,
        )

    # 3. Frosted rim glacial boulders & fallen pale trunk (pushed tightly to perimeter)
    for bx, bz, br, sd in (
        (cx - 17, cz - 8, 2.5, 241),
        (cx + 16, cz + 11, 2.7, 242),
        (cx - 2, cz + 18, 2.4, 243),
    ):
        if island_contains(ISL, bx, bz, margin=2.5)[0]:
            _build_ice_boulder(world, bx, bz, br, sd)

    # Fallen frosted pale-oak trunk seated cleanly at y=DECK_Y+1 along the far SE/S rim
    for k in range(-3, 4):
        fx, fz = cx + 3 + k, cz + 16 + (k // 3)
        if world.get(fx, DECK_Y, fz) is not None:
            world.log(fx, DECK_Y + 1, fz, "pale_oak", axis="x", zone=ZONE)
            if k % 2 == 0:
                world.snow_layer(fx, DECK_Y + 2, fz, layers=1, zone=ZONE)

    # Soft blue-glow frost lanterns near the sunken pond & outer glade
    for lx, lz in ((cx + 5, cz - 5), (cx - 11, cz + 10)):
        place_pillar_lantern(
            world,
            lx,
            lz,
            base_y=DECK_Y,
            post_block="diorite_wall",
            base_block="packed_ice",
            soul=True,
            height=3,
            zone=ZONE,
        )
