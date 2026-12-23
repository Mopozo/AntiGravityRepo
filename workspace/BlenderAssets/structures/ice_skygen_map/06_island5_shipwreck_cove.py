"""06_island5_shipwreck_cove.py — Island 5: Frozen Nordic Shipwreck Cove.

Features:
  - Half-entombed 21-block Nordic timber longship wedged into jagged blue-ice pressure ridges on the N rim
  - Upturned dragon-prow bow, walkable snow-dusted spruce deck with south ice ramp for PvP verticality,
    broken main mast & wind-frozen tattered wool sail (6-connected, zero orphans)
  - Broken frozen timber harbor pier on the S rim with crates, barrels, and warm lantern mooring posts
  - Wide-open frozen cove ice sheet in the center for smooth PvP around both beacon generators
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

ZONE = "06_I5_Shipwreck_Cove"
ISL = ISLAND_BY_IDX[5]


def _build_nordic_longship(world: VoxelWorld, sx: int, sz: int) -> None:
    """21-block frozen Nordic longship aligned along X (x in [sx-10..sx+10], z in [sz-3..sz+3]).

    Stern on West (sx-10), upturned dragon prow on East (sx+10), tilted gently upward toward bow
    as if thrust up onto the frozen cove pressure ridge.
    """
    y0 = DECK_Y + 1  # y=3

    # Ice pressure mound cradling the hull base (grounded at DECK_Y)
    for dx in range(-11, 12):
        for dz in range(-4, 5):
            if abs(dx) * 0.10 + abs(dz) * 0.25 < 1.35:
                wx, wz = sx + dx, sz + dz
                if world.get(wx, DECK_Y, wz) is not None:
                    world.set(wx, DECK_Y, wz, "packed_ice" if (dx + dz) % 2 == 0 else "blue_ice", ZONE)

    # Hull body: half-width tapers smoothly from 3 at midship (dx=0) to 0 at stern/bow (|dx|=10)
    for dx in range(-10, 11):
        t = dx / 10.0  # -1 stern .. +1 bow
        # Slight upward pitch toward the crashed bow
        lift = int(round(max(0.0, (t + 0.35) * 1.6)))
        half_w = max(0, int(round(3.15 * math.sqrt(max(0.0, 1.0 - t * t)))))
        wx = sx + dx
        ky = y0 + lift

        # Solid dark-oak keel & supporting packed-ice cradle underneath
        for fill_y in range(y0, ky):
            world.set(wx, fill_y, sz, "packed_ice" if (dx + fill_y) % 2 == 0 else "blue_ice", ZONE)
        world.log(wx, ky, sz, "dark_oak", axis="x", zone=ZONE)

        # Curved hull floor & spruce planking
        for dz in range(-half_w, half_w + 1):
            wz = sz + dz
            if world.get(wx, DECK_Y, wz) is None:
                continue
            ad = abs(dz)
            # Support under curved hull bottom with ice/dark_oak so nothing floats
            if ad < half_w:
                for fy in range(y0, ky + 1):
                    world.set(wx, fy, wz, "packed_ice", ZONE, overwrite=False)
                world.set(wx, ky + 1, wz, "spruce_planks", ZONE)
                # Walkable deck at ky+2 (dust with snow near bow)
                if ad <= max(0, half_w - 1):
                    world.set(wx, ky + 2, wz, "spruce_planks", ZONE)
                    if dx > 2 and (dx + dz) % 3 == 0:
                        world.snow_layer(wx, ky + 3, wz, layers=1, zone=ZONE)
            if ad == half_w and half_w >= 1:
                # Raised gunwale hull side walls
                for fy in range(y0, ky + 1):
                    world.set(wx, fy, wz, "blue_ice" if ad == half_w else "packed_ice", ZONE, overwrite=False)
                world.set(wx, ky + 1, wz, "dark_oak_planks", ZONE)
                world.set(wx, ky + 2, wz, "spruce_planks" if (dx % 2 == 0) else "dark_oak_planks", ZONE)
                # Shield-style dark-oak rail & top trim
                world.set(wx, ky + 3, wz, "spruce_slab[type=bottom]" if dx % 2 == 0 else "dark_oak_planks", ZONE)
                # Norse round shield accent on hull exterior (skip boarding ramp zone on south flank)
                if dx in (-5, -2, 1, 4):
                    s_off = 1 if dz > 0 else -1
                    if not (s_off > 0 and -2 <= dx <= 1):
                        world.trapdoor(wx, ky + 2, wz + s_off, "spruce", facing="south" if s_off > 0 else "north", open_=True, zone=ZONE)

    # Sweeping upturned Nordic dragon prow at East bow (sx+10..sx+13)
    prow_pts = [
        (sx + 9, y0 + 4, sz),
        (sx + 10, y0 + 5, sz),
        (sx + 11, y0 + 6, sz),
        (sx + 12, y0 + 8, sz),
        (sx + 12, y0 + 9, sz),
        (sx + 11, y0 + 10, sz),
    ]
    draw_6conn_voxels(world, prow_pts, lambda t, x, y, z: "dark_oak_planks" if t < 0.7 else "spruce_planks", ZONE)
    world.lantern(sx + 12, y0 + 7, sz, soul=False, hanging=True, zone=ZONE)

    # Raised sternpost at West stern (sx-10..-11)
    stern_pts = [
        (sx - 9, y0 + 3, sz),
        (sx - 10, y0 + 4, sz),
        (sx - 11, y0 + 6, sz),
        (sx - 10, y0 + 7, sz),
    ]
    draw_6conn_voxels(world, stern_pts, lambda t, x, y, z: "dark_oak_planks", ZONE)
    world.lantern(sx - 10, y0 + 8, sz, soul=False, hanging=False, zone=ZONE)

    # Fractured main mast (sx - 1, sz) rising cleanly to y = 20 with angled cross-yardarm
    mast_x, mast_z = sx - 1, sz
    for my in range(y0 + 2, 20):
        world.log(mast_x, my, mast_z, "spruce", axis="y", zone=ZONE)
    # Cross-yardarm spanning Z at y=16 (wider Nordic square sail yardarm, with slight wind-snapped tilt)
    for dz in range(-5, 6):
        yy = 16 if dz <= 1 else 15
        world.log(mast_x, yy, mast_z + dz, "spruce", axis="z", zone=ZONE)
        if dz == 2:
            world.log(mast_x, 16, mast_z + dz, "spruce", axis="z", zone=ZONE)  # 6-conn step

    # Wind-billowing tattered frozen Nordic striped sail hanging down from the yardarm (6-connected!)
    for dz in range(-5, 6):
        top_y = 15 if dz <= 1 else 14
        sail_len = 7 if abs(dz) <= 2 else (6 if abs(dz) <= 4 else 3)
        if dz == 4:
            sail_len = 4
        for dy in range(sail_len):
            sy = top_y - dy
            billow = 1 if (dy >= 1 and abs(dz) <= 3) else 0
            if billow == 1 and dy == 1:
                world.set(mast_x, sy, mast_z + dz, "white_wool" if dz % 2 == 0 else "light_blue_wool", ZONE)
            n = value_noise_2d((mast_x + billow) * 0.6 + sy, (mast_z + dz) * 0.6, seed=551)
            if dy == sail_len - 1 and n > 0.62:
                blk = "light_blue_stained_glass"
            elif dz % 2 == 0:
                blk = "white_wool" if n > 0.25 else "snow_block"
            else:
                blk = "light_blue_wool" if n > 0.28 else "light_gray_wool"
            world.set(mast_x + billow, sy, mast_z + dz, blk, ZONE)

    # Cargo barrels on deck + gentle south snow/ice boarding ramp onto midship
    world.set(sx - 4, y0 + 3, sz - 1, "barrel", ZONE)
    world.set(sx - 4, y0 + 3, sz + 1, "barrel", ZONE)
    world.set(sx - 5, y0 + 3, sz, "barrel", ZONE)
    world.set(sx - 4, y0 + 4, sz - 1, "barrel", ZONE)
    for rx in range(sx - 2, sx + 2):
        world.set(rx, y0, sz + 4, "packed_ice", ZONE)
        world.slab(rx, y0 + 1, sz + 4, "spruce", stype="bottom", zone=ZONE)
        world.set(rx, y0 + 1, sz + 3, "spruce_planks", ZONE)
        world.clear(rx, y0 + 2, sz + 3)
        world.clear(rx, y0 + 3, sz + 3)


def _build_frozen_pier(world: VoxelWorld, px: int, pz: int) -> None:
    """Broken frozen wooden harbor dock on the south cove rim with barrels & lantern mooring post."""
    y0 = DECK_Y + 1
    for dx in range(-4, 5):
        for dz in range(-1, 3):
            wx, wz = px + dx, pz + dz
            if world.get(wx, DECK_Y, wz) is None:
                continue
            # Skip a couple of broken planks on one end for weathered look
            if dx == 4 and dz == 2:
                continue
            world.set(wx, DECK_Y, wz, "packed_ice", ZONE)
            world.slab(wx, y0, wz, "spruce", stype="bottom", zone=ZONE)
    # Mooring log pilings
    for mx, mz, mh in ((px - 4, pz - 1, 3), (px + 4, pz - 1, 2), (px - 4, pz + 2, 2), (px + 1, pz + 2, 3)):
        if world.get(mx, DECK_Y, mz) is not None:
            for dy in range(1, mh + 1):
                world.log(mx, DECK_Y + dy, mz, "spruce", axis="y", zone=ZONE)
            if mh == 3:
                world.lantern(mx, DECK_Y + mh + 1, mz, soul=False, hanging=False, zone=ZONE)
    # Harbor barrels tucked beside the pier
    world.set(px - 2, y0, pz + 1, "barrel", ZONE)
    world.set(px - 1, y0, pz + 1, "barrel", ZONE)
    world.set(px - 2, y0 + 1, pz + 1, "barrel", ZONE)


def build(world: VoxelWorld) -> None:
    cx, cz = ISL.cx, ISL.cz

    # 1. Half-entombed Nordic longship along the northern cove arc (clear of SW entry, ESE exit, and both gens!)
    _build_nordic_longship(world, sx=cx - 1, sz=cz - 13)

    # 2. Jagged packed-ice pressure ridges crushing the ship's bow & framing the cove rim
    ridges = [
        (-0.52, 16, 7.5, 2.5),   # NE bow-crushing iceberg spike
        (-2.38, 17, 8.0, 2.4),   # NW stern iceberg spike
        (-1.48, 14, 5.5, 2.1),   # N rear ice crag
        (1.05, 16, 7.5, 2.3),    # SE cove framing spike
        (2.05, 14, 6.5, 2.1),    # SSW framing spike
    ]
    for ang, h, lean, br in ridges:
        rmax = island_radius(ISL, ang) - 2.6
        rx = int(round(cx + math.cos(ang) * rmax))
        rz = int(round(cz + math.sin(ang) * rmax))
        if island_contains(ISL, rx, rz, margin=1.5)[0]:
            draw_sweeping_ice_spire(
                world,
                bx=rx,
                by=DECK_Y,
                bz=rz,
                out_dx=math.cos(ang),
                out_dz=math.sin(ang),
                height=h,
                lean=lean,
                base_r=br,
                zone=ZONE,
            )

    # 3. Broken frozen timber pier along the southern rim (clear of gens (-9,7) & (10,5))
    _build_frozen_pier(world, px=cx + 1, pz=cz + 16)

    # 4. Warm harbor lantern posts framing the ice rink perimeter
    for lx, lz in ((cx - 16, cz - 4), (cx + 16, cz - 5)):
        if island_contains(ISL, lx, lz, margin=2.5)[0]:
            place_pillar_lantern(
                world,
                lx,
                lz,
                base_y=DECK_Y,
                post_block="spruce_fence",
                base_block="blue_ice",
                soul=False,
                height=3,
                zone=ZONE,
            )
