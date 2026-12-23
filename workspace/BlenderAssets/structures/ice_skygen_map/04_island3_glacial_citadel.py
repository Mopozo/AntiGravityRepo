"""04_island3_glacial_citadel.py — Island 3: Glacial Citadel Ruins.

Features:
  - Half-collapsed glacial deepslate watchtower on the NE outer arc, pierced by a jagged blue-ice shard
  - Monumental broken gothic ice-fortress archway spanning along the SE rim with hanging soul lanterns
  - 4 weathered fractured colonnade pillars & safe elevated soul-campfire braziers along the W/S rim
  - Wide-open frozen stone-brick PvP courtyard connecting SW entry, NNW exit, and both beacon gens
"""
from __future__ import annotations

import math

from map_layout import (
    DECK_Y,
    ISLAND_BY_IDX,
    draw_6conn_voxels,
    draw_sweeping_ice_spire,
    island_contains,
)
from voxel_core import VoxelWorld, value_noise_2d

ZONE = "04_I3_Glacial_Citadel"
ISL = ISLAND_BY_IDX[3]


def _masonry(x: int, y: int, z: int, seed: int = 301) -> str:
    n = value_noise_2d(x * 0.45 + y * 0.31, z * 0.45 - y * 0.27, seed=seed)
    if n < 0.20:
        return "cracked_deepslate_bricks"
    if n < 0.58:
        return "deepslate_bricks"
    if n < 0.78:
        return "polished_deepslate"
    return "stone_bricks" if n < 0.90 else "packed_ice"


def _build_ruined_watchtower(world: VoxelWorld, ox: int, oz: int) -> None:
    """7x7 ruined corner glacial keep tower (y=3..17) with breached upper rim and piercing ice shard."""
    y0 = DECK_Y + 1  # y=3
    x0, x1 = ox, ox + 6
    z0, z1 = oz, oz + 6
    mid_x, mid_z = ox + 3, oz + 3

    # Ensure solid tower base on island
    world.fill(x0, DECK_Y, z0, x1, DECK_Y, z1, "polished_deepslate", ZONE)
    world.clear_box(x0 + 1, y0, z0 + 1, x1 - 1, y0 + 14, z1 - 1)

    for dy in range(15):
        y = y0 + dy
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                on_edge = x in (x0, x1) or z in (z0, z1)
                if not on_edge:
                    continue
                is_corner = x in (x0, x1) and z in (z0, z1)
                # Diagonal ruined collapse: SW/South half broken lower, NE corner stands tallest!
                ruin_h = 14 - int(max(0, (x1 - x) * 0.7 + (z - z0) * 0.85))
                if dy > ruin_h:
                    continue
                # Open arched doorway facing West & South into courtyard (y0..y0+2)
                if dy <= 2 and ((x == x0 and abs(z - mid_z) <= 1) or (z == z1 and abs(x - mid_x) <= 1)):
                    continue
                # Arrow-slit windows mid-height
                if 5 <= dy <= 7 and ((x in (x0, x1) and z == mid_z) or (z in (z0, z1) and x == mid_x)):
                    continue
                if is_corner:
                    world.set(x, y, z, "chiseled_deepslate" if dy % 4 == 0 else "polished_deepslate", ZONE)
                else:
                    world.set(x, y, z, _masonry(x, y, z, seed=311), ZONE)

        # Mid-level stone cornice belt at dy == 4 & dy == 9
        if dy in (4, 9):
            for x in range(x0 - 1, x1 + 2):
                for z in (z0 - 1, z1 + 1):
                    if (x == x0 - 1 or x == x1 + 1) and (z == z0 - 1 or z == z1 + 1):
                        continue
                    if world.get(x, y, z) is None and (world.get(x, y, z + (1 if z < z0 else -1)) is not None):
                        world.stair(x, y, z, "deepslate_brick", facing="south" if z < z0 else "north", half="top", zone=ZONE)

    # Interior ruined timber floor beam & hanging soul lantern
    for x in range(x0 + 1, x1):
        world.set(x, y0 + 5, mid_z, "deepslate_bricks", ZONE)
    world.chain(mid_x, y0 + 4, y0 + 4, mid_z, zone=ZONE)
    world.lantern(mid_x, y0 + 3, mid_z, soul=True, hanging=True, zone=ZONE)

    # Massive glacial ice shard piercing diagonally up and out of the breached watchtower!
    draw_sweeping_ice_spire(
        world,
        bx=mid_x + 1,
        by=y0 + 5,
        bz=mid_z - 1,
        out_dx=0.75,
        out_dz=-0.66,
        height=13,
        lean=5.5,
        base_r=2.1,
        zone=ZONE,
    )


def _build_gothic_ice_arch(world: VoxelWorld, ax: int, az: int, bx: int, bz: int, peak_y: int = 15) -> None:
    """Monumental broken gothic fortress archway connecting two stout masonry piers with hanging soul lanterns."""
    y0 = DECK_Y + 1
    # Two stout 3x3 piers anchored at (ax, az) and (bx, bz)
    for px, pz in ((ax, az), (bx, bz)):
        for dx in range(-1, 2):
            for dz in range(-1, 2):
                world.set(px + dx, DECK_Y, pz + dz, "polished_deepslate", ZONE)
                for y in range(y0, y0 + 7):
                    if abs(dx) == 1 and abs(dz) == 1 and y >= y0 + 5:
                        continue
                    blk = "blue_ice" if (y >= y0 + 4 and (dx + dz + y) % 3 == 0) else _masonry(px + dx, y, pz + dz, 333)
                    world.set(px + dx, y, pz + dz, blk, ZONE)

    # Thick 6-connected gothic pointed arch rib from pier A to pier B
    steps = 36
    pts = []
    for i in range(steps + 1):
        t = i / float(steps)
        fx = ax + (bx - ax) * t
        fz = az + (bz - az) * t
        # Pointed gothic curve
        arch_h = (1.0 - abs(2.0 * t - 1.0) ** 1.65) * (peak_y - (y0 + 5))
        fy = (y0 + 5) + arch_h
        pts.append((int(round(fx)), int(round(fy)), int(round(fz))))

    draw_6conn_voxels(world, pts, lambda t, x, y, z: "chiseled_deepslate" if abs(t - 0.5) < 0.08 else _masonry(x, y, z, 344), ZONE)
    # Second thickness layer above arch + blue ice frost crest
    upper_pts = [(x, y + 1, z) for (x, y, z) in pts]
    draw_6conn_voxels(
        world,
        upper_pts,
        lambda t, x, y, z: "blue_ice" if (x + z) % 3 == 0 else ("packed_ice" if (x + y) % 4 == 0 else "deepslate_tiles"),
        ZONE,
    )

    # Hang 3 soul lanterns on chains under the arch (from full arch blocks — zero half-gaps!)
    for frac in (0.30, 0.50, 0.70):
        idx = int(round(frac * (len(pts) - 1)))
        lx, ly, lz = pts[idx]
        if world.is_full_opaque(lx, ly, lz):
            clen = 3 if frac == 0.50 else 2
            world.chain(lx, ly - clen, ly - 1, lz, zone=ZONE)
            world.lantern(lx, ly - clen - 1, lz, soul=True, hanging=True, zone=ZONE)


def _build_ruined_pillar(world: VoxelWorld, cx: int, cz: int, h: int, has_brazier: bool = False) -> None:
    y0 = DECK_Y + 1
    world.fill(cx - 1, DECK_Y, cz - 1, cx + 1, DECK_Y, cz + 1, "polished_deepslate", ZONE)
    # 3x3 plinth base
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            if abs(dx) + abs(dz) <= 1:
                world.set(cx + dx, y0, cz + dz, "deepslate_bricks", ZONE)
            elif value_noise_2d((cx + dx) * 0.7, (cz + dz) * 0.7, seed=366) > 0.45:
                world.slab(cx + dx, y0, cz + dz, "deepslate_brick", stype="bottom", zone=ZONE)
    # Central shaft
    for dy in range(1, h):
        y = y0 + dy
        blk = "chiseled_deepslate" if dy == h - 1 else _masonry(cx, y, cz, 377)
        world.set(cx, y, cz, blk, ZONE)
        if dy <= 2 or dy == h - 1:
            for dx, dz in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                if dy == h - 1 and (dx + dz) > 0 and not has_brazier:
                    continue
                if dy <= 1:
                    world.stair(cx + dx, y, cz + dz, "deepslate_brick", facing="east" if dx < 0 else ("west" if dx > 0 else ("south" if dz < 0 else "north")), zone=ZONE)
    if has_brazier:
        world.set(cx, y0 + h, cz, "blue_ice", ZONE)
        world.campfire(cx, y0 + h + 1, cz, soul=True, lit=True, zone=ZONE)
    else:
        world.set(cx, y0 + h, cz, "packed_ice", ZONE)
        world.snow_layer(cx, y0 + h + 1, cz, layers=2, zone=ZONE)


def build(world: VoxelWorld) -> None:
    cx, cz = ISL.cx, ISL.cz

    # 1. Ruined glacial watchtower on the NE outer arc (clear of SW entry, NNW exit, and gens (-10,-6) & (9,7))
    _build_ruined_watchtower(world, ox=cx + 8, oz=cz - 15)

    # 2. Monumental broken gothic ice-fortress archway along the SE rim
    _build_gothic_ice_arch(world, ax=cx + 4, az=cz + 17, bx=cx + 16, bz=cz + 6, peak_y=15)

    # 3. Four fractured colonnade pillars & soul braziers around the W & S rim
    pillars = [
        (cx - 17, cz - 1, 9, True),
        (cx - 16, cz - 11, 7, False),
        (cx - 5, cz + 17, 10, True),
        (cx + 1, cz - 17, 8, True),
    ]
    for px, pz, ph, braz in pillars:
        if island_contains(ISL, px, pz, margin=2.2)[0]:
            _build_ruined_pillar(world, px, pz, h=ph, has_brazier=braz)

    # Low crumbling curtain wall linking the two western rim pillars (unmistakable ruined fortress arc!)
    for i in range(1, 10):
        t = i / 10.0
        wx = int(round((cx - 17) * (1.0 - t) + (cx - 16) * t))
        wz = int(round((cz - 1) * (1.0 - t) + (cz - 11) * t))
        wh = 3 if (i in (1, 2, 8, 9)) else (2 if i % 2 == 0 else 1)
        if world.get(wx, DECK_Y, wz) is not None:
            for dy in range(1, wh + 1):
                world.set(wx, DECK_Y + dy, wz, _masonry(wx, DECK_Y + dy, wz, 391), ZONE)
            if wh == 3 and i in (1, 9):
                world.slab(wx, DECK_Y + wh + 1, wz, "deepslate_brick", stype="bottom", zone=ZONE)
            else:
                world.snow_layer(wx, DECK_Y + wh + 1, wz, layers=2, zone=ZONE)

    # 4. Flanking glacial spikes jutting from the broken ruins
    for ang, h, lean in ((2.95, 16, 7.5), (0.35, 14, 6.0)):
        sx = int(round(cx + math.cos(ang) * 20.5))
        sz = int(round(cz + math.sin(ang) * 20.5))
        if island_contains(ISL, sx, sz, margin=1.5)[0]:
            draw_sweeping_ice_spire(
                world,
                bx=sx,
                by=DECK_Y,
                bz=sz,
                out_dx=math.cos(ang),
                out_dz=math.sin(ang),
                height=h,
                lean=lean,
                base_r=2.1,
                zone=ZONE,
            )

    # 5. Scattered frost-covered stone rubble accents tightly along the far rim (zero PvP clutter)
    for rx, rz in ((cx - 18, cz + 6), (cx + 15, cz - 2), (cx - 11, cz + 15)):
        if island_contains(ISL, rx, rz, margin=2.0)[0]:
            world.set(rx, DECK_Y + 1, rz, "deepslate_bricks", ZONE)
            world.set(rx + 1, DECK_Y + 1, rz, "packed_ice", ZONE)
            world.set(rx, DECK_Y + 2, rz, "cracked_deepslate_bricks", ZONE)
            world.snow_layer(rx + 1, DECK_Y + 2, rz, layers=2, zone=ZONE)
