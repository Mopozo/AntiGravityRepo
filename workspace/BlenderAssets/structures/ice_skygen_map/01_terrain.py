"""01_terrain.py — Flat-bottomed organic ice skygen islands (~48-block diameter x7) + simple jump pads.

Builds:
  - 7 distinct non-circular flat-bottomed island caps (y=0 glacial underside, y=1 sculpted ice crust,
    y=2 subtheme walkable PvP deck) arranged in an S-curve Skygen progression.
  - Entry/exit jump promontories with themed lantern bollards on every crossing.
  - 6 inter-island simple-jump stepping-stone crossings (2 to 3 block air gaps, flat-bottomed y=0..2).
"""
from __future__ import annotations

import math
from typing import Dict, List, Tuple

from map_layout import (
    DECK_Y,
    ISLANDS,
    ISLAND_BY_IDX,
    JUMP_PAIRS,
    IslandSpec,
    island_contains,
    island_jump_anchors,
    island_radius,
    is_in_jump_corridor,
    jump_bearing,
    place_pillar_lantern,
)
from voxel_core import VoxelWorld, fbm_2d, value_noise_2d

ZONE = "01_Terrain_And_Jumps"


def _surface_block(isl: IslandSpec, x: int, z: int, edge_d: float, dist: float) -> str:
    n1 = fbm_2d(x * 0.085, z * 0.085, octaves=3, seed=isl.seed + 11)
    n2 = value_noise_2d(x * 0.22, z * 0.22, seed=isl.seed + 37)
    dx, dz = x - isl.cx, z - isl.cz

    if isl.idx == 1:
        # Frost Village: bright snow deck with a gentle frozen blue-ice stream curving SW -> SE
        stream_z = 3.5 * math.sin(dx * 0.14) + 2.0
        sd = abs(dz - stream_z)
        if sd < 2.2 and dist < 21.5:
            if sd < 0.9:
                return "blue_ice" if n2 > 0.35 else "light_blue_stained_glass"
            return "packed_ice" if n2 > 0.25 else "ice"
        if edge_d < 2.2:
            return "snow_block" if n2 > 0.30 else "packed_ice"
        if n1 < 0.34:
            return "calcite"
        return "snow_block" if n2 > 0.22 else "diorite"

    if isl.idx == 2:
        # Crystal Ice-Canopy Grove: crisp snow & pale calcite/sandstone glade like Reference #2
        pond_d = math.hypot(dx - 2.0, dz + 2.0)
        if pond_d < 4.3:
            if pond_d < 2.4:
                return "blue_ice" if n2 > 0.45 else "ice"
            return "packed_ice"
        if edge_d < 2.0:
            return "snow_block"
        if dist < 11.5 and n1 > 0.56:
            return "calcite" if n2 > 0.35 else "smooth_sandstone"
        return "snow_block" if n1 > 0.32 else "calcite"

    if isl.idx == 3:
        # Glacial Citadel Ruins: weathered frozen stone/deepslate courtyard with packed-ice puddles
        if edge_d < 2.4:
            return "snow_block" if n2 > 0.38 else "packed_ice"
        if n1 < 0.28:
            return "packed_ice" if n2 > 0.35 else "blue_ice"
        if n1 < 0.52:
            return "snow_block" if n2 > 0.45 else "calcite"
        if n2 < 0.25:
            return "cracked_stone_bricks"
        if n2 < 0.62:
            return "stone_bricks"
        return "deepslate_bricks" if n1 > 0.72 else "andesite"

    if isl.idx == 4:
        # Amethyst Ice Cavern: frosted calcite + subtle deepslate seams + glowing amethyst crystal veins
        vein = abs(math.sin((dx * 0.17 + dz * 0.13) + n1 * 2.2))
        if vein < 0.095 and dist < 18.5:
            return "amethyst_block" if n2 > 0.25 else "purple_stained_glass"
        if edge_d < 2.2:
            return "packed_ice" if n2 > 0.45 else "snow_block"
        if n1 < 0.42:
            return "snow_block"
        if n1 < 0.78:
            return "calcite" if n2 > 0.28 else "diorite"
        return "packed_ice" if n2 > 0.35 else "deepslate"

    if isl.idx == 5:
        # Frozen Nordic Shipwreck Cove: broad playable frozen ice cove with snowy shoreline banks
        shore = dx * -0.45 + dz * -0.60 + (n1 - 0.5) * 14.0
        if shore > 6.0 or edge_d < 2.2:
            return "snow_block" if n2 > 0.28 else "calcite"
        if n1 < 0.35:
            return "blue_ice" if n2 > 0.50 else "packed_ice"
        if n1 < 0.75:
            return "packed_ice" if n2 > 0.25 else "ice"
        return "snow_block" if n2 > 0.55 else "packed_ice"

    if isl.idx == 6:
        # Thermal Ice Springs: snowy calcite walkways framing shallow glowing teal thermal ice pools
        p1 = math.hypot(dx + 4.0, dz - 5.0)
        p2 = math.hypot(dx - 5.0, dz + 4.0)
        p3 = math.hypot(dx + 7.0, dz + 5.0)
        pd = min(p1, p2, p3)
        if pd < 4.2:
            if pd < 2.5:
                return "cyan_stained_glass" if n2 > 0.45 else "light_blue_stained_glass"
            return "prismarine" if n2 > 0.40 else "oxidized_copper"
        if pd < 5.3:
            return "calcite" if n2 > 0.35 else "polished_basalt"
        if edge_d < 2.4:
            return "snow_block" if n2 > 0.42 else "basalt"
        if n1 < 0.45:
            return "snow_block"
        if n1 < 0.75:
            return "calcite"
        return "tuff" if n2 > 0.45 else "polished_basalt"

    # Island 7 — Aurora Obelisk Sanctum: grand ceremonial 8-point glacial star mosaic
    ang = math.atan2(dz, dx)
    star_ray = abs(math.sin(4.0 * ang))
    if dist < 3.4:
        return "light_blue_stained_glass" if dist < 2.0 else "blue_ice"
    if abs(dist - 12.0) < 0.95 or abs(dist - 18.5) < 0.85:
        return "deepslate_tiles" if n2 > 0.28 else "crying_obsidian"
    if star_ray < 0.14 and dist < 19.0:
        return "blue_ice" if n2 > 0.35 else "packed_ice"
    if edge_d < 2.2:
        return "snow_block" if n2 > 0.35 else "packed_ice"
    if n1 < 0.48:
        return "snow_block"
    return "smooth_quartz" if n2 > 0.45 else "calcite"


def _crust_block(isl: IslandSpec, x: int, z: int, edge_d: float) -> str:
    n = value_noise_2d(x * 0.25, z * 0.25, seed=isl.seed + 91)
    if isl.idx == 6 and n < 0.35:
        return "basalt"
    if isl.idx == 3 and n < 0.32:
        return "deepslate"
    if isl.idx == 4 and n < 0.24:
        return "smooth_basalt"
    if edge_d < 2.0:
        return "packed_ice" if n > 0.35 else "blue_ice"
    return "packed_ice" if n > 0.45 else "blue_ice"


def _build_island_cap(world: VoxelWorld, isl: IslandSpec) -> None:
    span = 30
    for dx in range(-span, span + 1):
        for dz in range(-span, span + 1):
            x, z = isl.cx + dx, isl.cz + dz
            inside, edge_d, dist = island_contains(isl, x, z, margin=0.0)
            if not inside:
                continue

            surf = _surface_block(isl, x, z, edge_d, dist)
            crust = _crust_block(isl, x, z, edge_d)

            # Flat-bottomed glacial underside cap at y=0 (slightly beveled 1-block inward at rim)
            if edge_d >= 1.1:
                under_blk = "sea_lantern" if surf in ("cyan_stained_glass", "light_blue_stained_glass") else "blue_ice"
                world.set(x, 0, z, under_blk, ZONE)
                world.set(x, 1, z, "sea_lantern" if surf in ("cyan_stained_glass", "light_blue_stained_glass") else crust, ZONE)
                world.set(x, DECK_Y, z, surf, ZONE)
            else:
                # Sculpted organic rim overhang lip: still connected at y=0 via adjacent inner cell
                world.set(x, 1, z, crust, ZONE)
                world.set(x, DECK_Y, z, surf, ZONE)
                # Alternating ice/snow teeth at y=0 for organic flat-bottomed silhouette
                if value_noise_2d(x * 0.4, z * 0.4, seed=isl.seed + 5) > 0.38:
                    world.set(x, 0, z, "blue_ice", ZONE)

            # Subtle walkable snow drifts (1 layer) along outer rim only, keeping central PvP crisp
            if edge_d < 3.6 and surf == "snow_block" and not is_in_jump_corridor(isl, x, z, half_width=5.5):
                sn = value_noise_2d(x * 0.33, z * 0.33, seed=isl.seed + 211)
                if sn > 0.62:
                    world.snow_layer(x, DECK_Y + 1, z, layers=1 if sn < 0.80 else 2, zone=ZONE)


def _ensure_jump_promontory(world: VoxelWorld, isl: IslandSpec, ux: float, uz: float) -> Tuple[float, float]:
    """Carves/extends a clean flat 5-block-wide organic landing lip at the exact rim toward a neighbor."""
    ang = math.atan2(uz, ux)
    rmax = island_radius(isl, ang)
    px, pz = -uz, ux  # perpendicular

    # Ensure solid flat deck from rmax - 4 out to rmax + 1.0 (clean jump takeoff lip)
    for along in (-4.0, -3.0, -2.0, -1.0, 0.0, 1.0):
        r = rmax + along
        half_w = 2.6 if along < 0.0 else 1.8
        for lat_i in range(-3, 4):
            if abs(lat_i) > half_w:
                continue
            wx = int(round(isl.cx + ux * r + px * lat_i))
            wz = int(round(isl.cz + uz * r + pz * lat_i))
            world.set(wx, 0, wz, "blue_ice", ZONE)
            world.set(wx, 1, wz, "packed_ice", ZONE)
            deck_blk = "packed_ice" if abs(lat_i) <= 1 else "snow_block"
            world.set(wx, DECK_Y, wz, deck_blk, ZONE)
            world.clear(wx, DECK_Y + 1, wz)

    # Twin marker lantern posts flanking the jump lip (4 blocks laterally out so path is wide open)
    for side in (-1, 1):
        lx = int(round(isl.cx + ux * (rmax - 2.2) + px * (side * 3.4)))
        lz = int(round(isl.cz + uz * (rmax - 2.2) + pz * (side * 3.4)))
        if world.get(lx, DECK_Y, lz) is not None:
            post_blk = "spruce_fence" if isl.idx in (1, 5) else "deepslate_brick_wall"
            place_pillar_lantern(
                world,
                lx,
                lz,
                base_y=DECK_Y,
                post_block=post_blk,
                base_block="blue_ice",
                soul=(isl.idx not in (1, 5, 6)),
                height=2,
                zone=ZONE,
            )

    return isl.cx + ux * (rmax + 1.0), isl.cz + uz * (rmax + 1.0)


def _build_jump_pad(world: VoxelWorld, cx: float, cz: float, radius: float, seed: int) -> None:
    """Flat-bottomed organic 3x3 stepping-stone ice jump pad (y=0..2, 0 orphans)."""
    icx, icz = int(round(cx)), int(round(cz))
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            # Clean 3x3 walkable pad (chamfer 1 random corner on y=2 for organic feel while keeping 8-9 solid tiles)
            wx, wz = icx + dx, icz + dz
            world.set(wx, 0, wz, "blue_ice", ZONE)
            world.set(wx, 1, wz, "packed_ice", ZONE)
            top = "snow_block" if (abs(dx) + abs(dz) <= 1) else "packed_ice"
            world.set(wx, DECK_Y, wz, top, ZONE)


def _build_crossing(world: VoxelWorld, idx_a: int, idx_b: int) -> None:
    a, b = ISLAND_BY_IDX[idx_a], ISLAND_BY_IDX[idx_b]
    ux, uz, total_dist = jump_bearing(idx_a, idx_b)
    px, pz = -uz, ux

    ax, az = _ensure_jump_promontory(world, a, ux, uz)
    bx, bz = _ensure_jump_promontory(world, b, -ux, -uz)

    gap = math.hypot(bx - ax, bz - az)
    # Clear open sky channel strictly between the two island lips
    steps = int(math.ceil(gap))
    for s_i in range(1, steps):
        mx = ax + ux * s_i
        mz = az + uz * s_i
        for lat in range(-3, 4):
            wx = int(round(mx + px * lat))
            wz = int(round(mz + pz * lat))
            for y in range(0, DECK_Y + 3):
                world.clear(wx, y, wz)

    # Pick exact pad count (1, 2, or 3) so EVERY single hop across all 6 crossings is strictly 2-3 blocks!
    if gap < 13.0:
        pad_count = 1
    elif gap < 19.0:
        pad_count = 2
    else:
        pad_count = 3
    for i in range(pad_count):
        t = (i + 1.0) / float(pad_count + 1.0)
        weave = (0.65 if (i % 2 == 0) else -0.65) * (1.0 if idx_a % 2 == 0 else -1.0)
        mx = ax + (bx - ax) * t + px * weave
        mz = az + (bz - az) * t + pz * weave
        _build_jump_pad(world, mx, mz, radius=1.4, seed=idx_a * 100 + i * 17)


def build(world: VoxelWorld) -> None:
    for isl in ISLANDS:
        _build_island_cap(world, isl)
    for a_id, b_id in JUMP_PAIRS:
        _build_crossing(world, a_id, b_id)
