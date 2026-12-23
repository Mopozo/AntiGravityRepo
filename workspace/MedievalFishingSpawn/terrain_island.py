"""Floating Medieval Sky-Island Terrain, Waterfalls, Lagoon, Grotto, Cavern Shell, and Road Network.

Zones emitted:
  - 01_Terrain_Island
  - 02_Water_And_Waterfalls
  - 03_Roads_And_Bridges
"""
from __future__ import annotations

import math
import random
from typing import Dict, List, Set, Tuple

from voxel_engine import (
    VoxelWorld,
    build_arched_stone_bridge,
    build_lantern_post,
    build_staircase_path,
    fbm_2d,
    fbm_3d,
    grad_pick,
    ridged_2d,
    smoothstep,
)

WATER_Y = 44
SPAWN_POS = (0, 52, 0)

Z_TERRAIN = "01_Terrain_Island"
Z_WATER = "02_Water_And_Waterfalls"
Z_ROADS = "03_Roads_And_Bridges"


# ---------------------------------------------------------------------------
# Island Footprint & Elevation Field
# ---------------------------------------------------------------------------

def _island_mask(x: int, z: int) -> float:
    """Returns > 0 inside the floating sky-island, <= 0 outside."""
    # Asymmetric organic radius shaped around our districts
    ang = math.atan2(z, x)
    base_r = 60.5
    # Promontories for Castle (N), Dungeon Mtn (NE), Lighthouse (SE), Enchanter (SW), Blacksmith (W)
    base_r += 6.5 * math.exp(-((ang - (-math.pi / 2)) % math.tau - 0.0) ** 2 / 0.35) if abs(math.sin(ang) + 1) < 0.7 else 0.0
    # Smooth directional lobes
    ang_n = math.atan2(z + 4, x - 4)
    lobe_castle = 7.0 * math.exp(-((z + 48) ** 2) / 900.0) * math.exp(-((x - 8) ** 2) / 1100.0)
    lobe_dungeon = 10.5 * math.exp(-((x - 46) ** 2 + (z + 30) ** 2) / 900.0)
    lobe_crates = 6.5 * math.exp(-((x - 40) ** 2 + (z - 6) ** 2) / 700.0)
    lobe_lighthouse = 8.5 * math.exp(-((x - 37) ** 2 + (z - 43) ** 2) / 500.0)
    lobe_enchanter = 7.5 * math.exp(-((x + 38) ** 2 + (z - 25) ** 2) / 600.0)
    lobe_smithy = 6.5 * math.exp(-((x + 38) ** 2 + (z + 4) ** 2) / 600.0)
    # Trim far south slightly to frame the open harbor cove mouth cleanly
    south_cut = 5.5 * math.exp(-((x - 2) ** 2) / 500.0) * smoothstep(28.0, 62.0, z)

    noise = (fbm_2d(x * 0.055, z * 0.055, octaves=3, seed=101) - 0.5) * 10.0
    eff_r = base_r + lobe_castle + lobe_dungeon + lobe_crates + lobe_lighthouse + lobe_enchanter + lobe_smithy - south_cut + noise
    d = math.hypot(x * 1.0, z * 1.02)
    return eff_r - d


def _plateau_blend(x: int, z: int, cx: float, cz: float, rx: float, rz: float, target_y: float, falloff: float, cur_y: float) -> float:
    dx = (x - cx) / max(rx, 0.1)
    dz = (z - cz) / max(rz, 0.1)
    d = math.hypot(dx, dz)
    if d <= 1.0:
        return target_y
    t = 1.0 - smoothstep(1.0, 1.0 + falloff / max(min(rx, rz), 1.0), d)
    return cur_y * (1.0 - t) + target_y * t


def _compute_top_y(x: int, z: int) -> int:
    # Base gently rolling highland plateau around Y=50..53
    n = fbm_2d(x * 0.045, z * 0.045, octaves=4, seed=17)
    r = ridged_2d(x * 0.038, z * 0.038, octaves=3, seed=29)
    y = 50.5 + (n - 0.45) * 7.5 + (r - 0.4) * 3.0

    # Raised rocky ridge behind the North edge & NE Dungeon Mountain
    north_rise = smoothstep(-18.0, -38.0, z) * smoothstep(-32.0, -10.0, x)
    y = max(y, 53.0 + north_rise * 15.0 + (n - 0.5) * 4.0)

    # Eastern Dungeon Mountain (rises above cavern ceiling so dungeon is carved inside rock!)
    d_mtn = math.hypot((x - 48) / 17.5, (z + 32) / 15.5)
    if d_mtn < 1.35:
        mt = 1.0 - smoothstep(0.45, 1.35, d_mtn)
        y = y * (1.0 - mt) + (71.5 + (r - 0.4) * 5.0) * mt

    # Hilltop Citadel Castle Peak (steep dramatic crag behind Spawn)
    d_cast_x = max(0.0, abs(x - 7.5) - 15.0)
    d_cast_z = max(0.0, abs(z + 48.0) - 12.5)
    d_cast = math.hypot(d_cast_x, d_cast_z)
    if d_cast < 10.0:
        ct = 1.0 - smoothstep(0.0, 10.0, d_cast)
        y = y * (1.0 - ct) + 68.5 * ct

    # Upper Alpine Spring Pond plateau & rim (NW of Spawn)
    d_pond = math.hypot((x + 18) / 10.5, (z + 40) / 9.5)
    if d_pond < 1.55:
        pt = 1.0 - smoothstep(0.85, 1.55, d_pond)
        y = y * (1.0 - pt) + 59.5 * pt

    # Key flat district plateaus (applied last so architecture always sits flush)
    y = _plateau_blend(x, z, 0, 0, 13.5, 13.5, 52.0, 6.0, y)            # Spawn Plaza
    y = _plateau_blend(x, z, 0, 18, 11.5, 6.5, 53.0, 4.5, y)            # Leaderboards Terrace
    y = _plateau_blend(x, z, 38, 6, 13.0, 13.0, 52.0, 6.0, y)           # Crates Rotunda Terrace
    y = _plateau_blend(x, z, -36, -4, 11.5, 11.0, 51.0, 5.5, y)         # Blacksmith Terrace
    y = _plateau_blend(x, z, -36, 24, 12.5, 11.5, 54.0, 5.5, y)         # Enchanter Plateau
    y = _plateau_blend(x, z, 28, -20, 7.5, 7.0, 52.0, 4.5, y)           # Dungeon Bastion Gate
    y = _plateau_blend(x, z, 37, 43, 9.5, 9.5, 47.0, 5.5, y)            # Lighthouse Headland

    # Harbor Quay band (X:-22..26, Z:26..34)
    qx = max(0.0, abs(x - 2) - 21.0)
    qz = max(0.0, abs(z - 29.5) - 3.5)
    dq = math.hypot(qx, qz)
    if dq < 6.0:
        qt = 1.0 - smoothstep(0.0, 6.0, dq)
        y = y * (1.0 - qt) + 46.0 * qt

    return int(round(y))


def _compute_bot_y(x: int, z: int, margin: float, top_y: int) -> int:
    """Inverted craggy multi-peak sky-island underside matching Reference e9b0c33e."""
    # Stronger depth under Castle, Spawn, and central mass
    norm_d = max(0.0, min(1.0, margin / 55.0))
    cone = (norm_d ** 0.72) * 36.0
    # Sculpt deep vertical crags & spires underneath
    rib = ridged_2d(x * 0.06, z * 0.06, octaves=3, seed=71)
    n3 = fbm_2d(x * 0.09, z * 0.09, octaves=2, seed=83)
    # Deep root keel under Castle and Spawn center
    keel1 = 9.0 * math.exp(-((x - 6) ** 2 + (z + 32) ** 2) / 550.0)
    keel2 = 7.5 * math.exp(-((x + 4) ** 2 + (z - 2) ** 2) / 480.0)
    keel3 = 6.0 * math.exp(-((x - 36) ** 2 + (z + 20) ** 2) / 380.0)

    depth = 4.0 + cone + rib * 11.0 * smoothstep(2.0, 18.0, margin) + (n3 - 0.5) * 6.0 + keel1 + keel2 + keel3
    bot_y = int(round(top_y - depth))
    return max(3, min(top_y - 4, bot_y))


def _is_in_lagoon(x: int, z: int) -> Tuple[bool, float]:
    """Curved South-Central Harbor Cove opening out to the southern cliff edge."""
    # Main rounded harbor basin + open southern rim lip at Z=61..63
    cx, cz = 2.0, 48.0
    dx = (x - cx) / 26.5
    dz = (z - cz) / 17.5
    warp = (fbm_2d(x * 0.08, z * 0.08, octaves=2, seed=211) - 0.5) * 0.24
    d = math.hypot(dx, dz) + warp
    # Exclude quay north edge (Z <= 32) and lighthouse rocky headland
    if z < 32:
        return False, 2.0
    if math.hypot(x - 37, z - 43) < 10.5:
        return False, 2.0
    if math.hypot(x + 36, z - 24) < 14.5:
        return False, 2.0
    return d <= 1.0, d


def _is_in_upper_pond(x: int, z: int) -> Tuple[bool, float]:
    cx, cz = -18.0, -40.0
    dx = (x - cx) / 8.8
    dz = (z - cz) / 7.8
    warp = (fbm_2d(x * 0.12, z * 0.12, octaves=2, seed=307) - 0.5) * 0.20
    d = math.hypot(dx, dz) + warp
    return d <= 1.0, d


def _is_in_millstream(x: int, z: int) -> bool:
    """Winding narrow stream carrying water from Grotto (-22,-18) under bridge & waterwheel into Lagoon."""
    if z < -22 or z > 35:
        return False
    # Gentle S-curve centered around X=-22..-20, hugging X=-21 at waterwheel (Z=6)
    center_x = -21.0 + 1.4 * math.sin((z + 10) * 0.11)
    if -8 <= z <= 12:
        center_x = -20.5  # Straighten cleanly through arched bridge & beside waterwheel at X=-24
    half_w = 2.6 if z > 18 else 2.1
    return abs(x - center_x) <= half_w


def _millstream_water_y(z: int) -> int:
    if z <= -18:
        return 46
    if z <= 14:
        return 46
    if z <= 22:
        return 45
    return 44


def _is_near_protected_interior(x: int, z: int) -> bool:
    """Keep solid rock walls (never hollow) around carved cavern, grotto, lagoon, pond, or stream."""
    # Dungeon cavern + staircase region (generous margin)
    if 24 <= x <= 68 and -50 <= z <= -12:
        return True
    # Waterfall grotto region
    if -38 <= x <= -12 and -38 <= z <= -14:
        return True
    # Upper pond
    if -31 <= x <= -5 and -52 <= z <= -27:
        return True
    # Harbor lagoon
    if -28 <= x <= 32 and 27 <= z <= 68:
        return True
    # Millstream corridor
    if -27 <= x <= -14 and -24 <= z <= 36:
        return True
    # West void waterfall brook
    if -56 <= x <= -38 and 5 <= z <= 16:
        return True
    return False


# ---------------------------------------------------------------------------
# Geological Material Gradient
# ---------------------------------------------------------------------------

def _cliff_stone(x: int, y: int, z: int, top_y: int) -> str:
    # Warp vertical strata thresholds organically so cliff bands never form uniform stripes
    warp = (fbm_2d(x * 0.08, z * 0.08, octaves=2, seed=419) - 0.5) * 9.0
    wy = y + warp
    n = fbm_3d(x * 0.14, y * 0.11, z * 0.14, octaves=3, seed=409)
    if wy < 19:
        return grad_pick(["blackstone", "deepslate", "basalt", "deepslate", "blackstone"], n)
    if wy < 31:
        return grad_pick(["deepslate", "cobbled_deepslate", "tuff", "deepslate", "andesite"], n)
    if wy < top_y - 3:
        # Mix vertical rock veins cleanly without noisy cobblestone polka-dots
        return grad_pick(["stone", "andesite", "stone", "tuff", "andesite", "stone"], n)
    if n > 0.72:
        return "mossy_cobblestone"
    if n > 0.52:
        return "cobblestone"
    return "stone" if n > 0.25 else "andesite"


def _surface_block(x: int, z: int, top_y: int, slope: int) -> str:
    n = fbm_2d(x * 0.12, z * 0.12, octaves=3, seed=521)
    if slope >= 2:
        return "mossy_cobblestone" if n > 0.72 else ("andesite" if n > 0.42 else ("tuff" if n > 0.20 else "stone"))
    if top_y >= 65 and slope >= 1:
        return "mossy_cobblestone" if n > 0.65 else ("stone" if n > 0.35 else "tuff")
    if n > 0.76:
        return "moss_block"
    if n > 0.68 and top_y >= 54:
        return "podzol"
    if n < 0.14:
        return "coarse_dirt"
    return "grass_block"


# ---------------------------------------------------------------------------
# Build Floating Island, Satellite Shards, Waterfalls & Roads
# ---------------------------------------------------------------------------

def build_terrain_and_water(world: VoxelWorld) -> Dict[Tuple[int, int], int]:
    """Builds the floating island, water network, grotto shell, satellite shards, and roads.
    Returns heightmap {(x, z): top_y} for downstream structure/forest placement.
    """
    margin_map: Dict[Tuple[int, int], float] = {}
    top_map: Dict[Tuple[int, int], int] = {}
    bot_map: Dict[Tuple[int, int], int] = {}

    for z in range(-76, 74):
        for x in range(-76, 76):
            m = _island_mask(x, z)
            if m <= 0.0:
                continue
            ty = _compute_top_y(x, z)
            # Carve lagoon & millstream notches right into top_map
            in_lagoon, lag_d = _is_in_lagoon(x, z)
            in_pond, pond_d = _is_in_upper_pond(x, z)
            in_stream = _is_in_millstream(x, z)

            if in_lagoon:
                depth = int(round(2.0 + (1.0 - lag_d) * 5.2 + fbm_2d(x * 0.16, z * 0.16, 2, 701) * 1.4))
                ty = max(36, WATER_Y - depth)
                # Natural thin southern rim dam except at the two spillway notches
                if z >= 60 and not (-15 <= x <= -12 or 10 <= x <= 13):
                    ty = max(ty, WATER_Y)
            elif in_pond:
                depth = int(round(1.5 + (1.0 - pond_d) * 3.0))
                ty = max(53, 58 - depth)
            elif in_stream:
                wy = _millstream_water_y(z)
                ty = min(ty, wy - 2)

            by = _compute_bot_y(x, z, m, ty)
            margin_map[(x, z)] = m
            top_map[(x, z)] = ty
            bot_map[(x, z)] = by

    # Determine edge columns for watertight 3-block hollowing
    solid_coords = set(top_map.keys())
    for (x, z), ty in top_map.items():
        by = bot_map[(x, z)]
        m = margin_map[(x, z)]
        in_lagoon, _ = _is_in_lagoon(x, z)
        in_pond, _ = _is_in_upper_pond(x, z)
        in_stream = _is_in_millstream(x, z)

        max_nb_drop = 0
        near_void = False
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1), (2, 0), (-2, 0), (0, 2), (0, -2), (3, 0), (-3, 0), (0, 3), (0, -3)):
            nb = top_map.get((x + dx, z + dz))
            if nb is None:
                near_void = True
                break
            max_nb_drop = max(max_nb_drop, ty - nb)

        # Also check neighbor bottom height so overhangs stay sealed
        max_bot_diff = 0
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nbb = bot_map.get((x + dx, z + dz))
            if nbb is not None:
                max_bot_diff = max(max_bot_diff, abs(by - nbb))

        fill_full = near_void or max_nb_drop >= 3 or max_bot_diff >= 4 or m < 5.0 or _is_near_protected_interior(x, z)

        slope = 0
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nb = top_map.get((x + dx, z + dz))
            if nb is not None:
                slope = max(slope, abs(ty - nb))

        # Place stone & underside strata
        if fill_full:
            y_ranges = [(by, ty - 1)]
        else:
            bot_hi = min(ty - 1, by + 2)
            top_lo = max(bot_hi + 1, ty - 3)
            y_ranges = [(by, bot_hi), (top_lo, ty - 1)]

        for y0, y1 in y_ranges:
            for y in range(y0, y1 + 1):
                if y == ty - 1 and not in_lagoon and not in_pond and not in_stream and slope <= 2:
                    world.set(x, y, z, "dirt", Z_TERRAIN)
                else:
                    world.set(x, y, z, _cliff_stone(x, y, z, ty), Z_TERRAIN)

        # Cap surface / seabed
        if in_lagoon:
            rn = fbm_2d(x * 0.2, z * 0.2, 2, 809)
            if rn > 0.72:
                bed = "sand"
            elif rn > 0.50:
                bed = "gravel"
            elif rn > 0.30:
                bed = "clay"
            else:
                bed = "mossy_cobblestone"
            if (x * 7 + z * 13) % 53 == 0 and ty <= WATER_Y - 3:
                bed = "sea_lantern"
            world.set(x, ty, z, bed, Z_TERRAIN)
            # Fill lagoon water up to WATER_Y
            for wy in range(ty + 1, WATER_Y + 1):
                world.set(x, wy, z, "water", Z_WATER)
            # Underwater flora
            if ty <= WATER_Y - 3 and (x * 11 + z * 17) % 19 == 0:
                world.set(x, ty + 1, z, "seagrass", Z_WATER)
            if ty <= WATER_Y - 4 and (x * 23 + z * 7) % 37 == 0:
                world.set(x, ty + 1, z, "kelp", Z_WATER)
                world.set(x, ty + 2, z, "kelp", Z_WATER)
            if (x * 17 + z * 29) % 79 == 0 and not (-12 <= x <= 12 and z >= 45):
                world.set(x, WATER_Y + 1, z, "lily_pad", Z_WATER)
        elif in_pond:
            rn = fbm_2d(x * 0.25, z * 0.25, 2, 811)
            world.set(x, ty, z, "sand" if rn > 0.55 else ("gravel" if rn > 0.25 else "mossy_cobblestone"), Z_TERRAIN)
            for wy in range(ty + 1, 59):
                world.set(x, wy, z, "water", Z_WATER)
            if (x * 13 + z * 19) % 23 == 0:
                world.set(x, 59, z, "lily_pad", Z_WATER)
        elif in_stream:
            wy_top = _millstream_water_y(z)
            world.set(x, ty, z, "gravel" if (x + z) % 2 == 0 else "mossy_cobblestone", Z_TERRAIN)
            for wy in range(ty + 1, wy_top + 1):
                world.set(x, wy, z, "water", Z_WATER)
        else:
            world.set(x, ty, z, _surface_block(x, z, ty, slope), Z_TERRAIN)

    # Extra hanging rock stalactite roots beneath floating island
    rng = random.Random(2026)
    root_centers = [
        (6, -34, 4), (-14, -18, 3), (-34, 16, 3), (36, 4, 3), (2, 16, 4),
        (42, -26, 3), (28, 34, 2), (-28, -32, 3), (-8, 28, 2), (18, -14, 3),
    ]
    for rx, rz, rad in root_centers:
        by = bot_map.get((rx, rz))
        if by is None:
            continue
        length = rng.randint(6, 13)
        for i in range(length):
            t = i / max(1, length - 1)
            cr = max(0.7, rad * (1.0 - t * 0.85))
            ir = int(math.ceil(cr))
            y = by - i
            if y < 2:
                break
            for dz in range(-ir, ir + 1):
                for dx in range(-ir, ir + 1):
                    if dx * dx + dz * dz <= cr * cr:
                        world.set(rx + dx, y, rz + dz, "blackstone" if i > length // 2 else "deepslate", Z_TERRAIN)

    # 16 Jagged Inverted-Spire Floating Satellite Rock Shards around perimeter & underside
    shards = [
        (-62, 24, 26, 4.2, True), (-58, 16, -24, 3.4, False), (-48, 18, 52, 3.6, True),
        (-30, 12, 66, 2.8, False), (22, 16, 68, 3.4, True), (58, 28, 52, 4.4, True),
        (66, 22, 16, 3.8, True), (68, 30, -14, 4.0, True), (52, 14, -56, 3.6, False),
        (16, 10, -68, 4.2, True), (-28, 18, -62, 3.6, True), (-64, 34, 2, 2.8, False),
        (-16, 8, 18, 2.6, False), (18, 9, -6, 2.5, False), (40, 12, 24, 3.0, False),
        (-40, 11, -40, 2.7, False),
    ]
    for si, (sx, sy, sz, sr, has_cap) in enumerate(shards):
        ir = int(math.ceil(sr))
        cone_depth = int(round(sr * 2.3))
        for dy in range(-cone_depth, 3):
            if dy >= 0:
                layer_r = sr * (1.0 - dy * 0.25)
            else:
                t = (-dy) / cone_depth
                layer_r = sr * ((1.0 - t) ** 1.35)
            ilr = int(math.ceil(layer_r + 1))
            for dz in range(-ilr, ilr + 1):
                for dx in range(-ilr, ilr + 1):
                    d = math.hypot(dx, dz)
                    n = fbm_3d((sx + dx) * 0.30, (sy + dy) * 0.22, (sz + dz) * 0.30, 2, 900 + si)
                    if d <= layer_r + (n - 0.5) * 1.4:
                        if has_cap and dy == 2:
                            b = "grass_block" if n > 0.38 else "moss_block"
                        elif dy == 1 and has_cap:
                            b = "dirt"
                        elif dy < -cone_depth // 2:
                            b = "blackstone" if n < 0.5 else "deepslate"
                        elif dy < 0:
                            b = "deepslate" if n < 0.45 else "tuff"
                        else:
                            b = "stone" if n > 0.45 else "andesite"
                        world.set(sx + dx, sy + dy, sz + dz, b, Z_TERRAIN)
        if has_cap:
            world.set(sx, sy + 3, sz, "spruce_leaves", Z_TERRAIN, overwrite=False)
            world.set(sx + 1, sy + 3, sz, "moss_carpet", Z_TERRAIN, overwrite=False)

    # -----------------------------------------------------------------------
    # Dramatic Waterfall System (Castle -> Pond -> Grotto -> Millstream -> Void)
    # -----------------------------------------------------------------------

    # 1) Castle Cliff Waterfall dropping into Upper Alpine Spring Pond (X=-11..-9, Z=-46..-44)
    for y in range(58, 70):
        for wx in (-11, -10, -9):
            world.set(wx, y, -45, "water", Z_WATER)
            world.set(wx, y, -44, "water", Z_WATER)
            # Stone spout lip at Castle top
            if y == 69:
                world.set(wx, y, -46, "water", Z_WATER)
                world.set(wx, y - 1, -46, "stone_bricks", Z_TERRAIN)
    for wx in (-12, -8):
        world.fill(wx, 68, -46, wx, 70, -44, "stone_bricks", Z_TERRAIN)
    # Splash foam accents at pond impact
    for fx, fz in ((-11, -43), (-10, -42), (-9, -43)):
        world.set(fx, 58, fz, "white_stained_glass", Z_WATER)

    # 2) Upper Pond overflow trough -> Secret Waterfall Grotto curtain (Y=58 -> 46)
    for z in range(-36, -28):
        for wx in (-22, -21, -20, -19):
            world.clear(wx, 59, z)
            world.clear(wx, 60, z)
            world.set(wx, 57, z, "mossy_cobblestone", Z_TERRAIN)
            world.set(wx, 58, z, "water", Z_WATER)
    # Carve dramatic Waterfall Grotto chamber behind the curtain waterfall!
    # Interior cavity: X=-32..-17, Y=46..54, Z=-31..-19
    for y in range(46, 55):
        for z in range(-31, -18):
            for x in range(-32, -16):
                # Rounded cavern ceiling
                d = math.sqrt(((x + 24) / 8.0) ** 2 + ((y - 46) / 8.8) ** 2 + ((z + 25) / 6.8) ** 2)
                if d <= 1.0:
                    world.clear(x, y, z)
    # Grotto pool floor (Y=43..45) & water (Y=46)
    for z in range(-30, -19):
        for x in range(-30, -20):
            if math.hypot((x + 25) / 5.5, (z + 24.5) / 5.2) <= 1.05:
                world.set(x, 43, z, "prismarine_bricks" if (x + z) % 3 == 0 else "mossy_cobblestone", Z_TERRAIN)
                world.set(x, 44, z, "sea_lantern" if (x == -25 and z == -24) else "water", Z_WATER)
                world.set(x, 45, z, "water", Z_WATER)
                world.set(x, 46, z, "water", Z_WATER)
    # Grotto natural rock roof + stalactites + glow lichen + amethyst pockets
    for x in range(-30, -17):
        for z in range(-30, -20):
            if (x * 7 + z * 11) % 13 == 0:
                world.set(x, 53, z, "pointed_dripstone[vertical_direction=down,thickness=tip]", Z_TERRAIN, overwrite=False)
            if (x * 5 + z * 19) % 17 == 0:
                world.set(x, 52, z, "amethyst_cluster[facing=down]", Z_TERRAIN, overwrite=False)
    # Curtain waterfall plunging across the Grotto north-west rim down into the pool!
    for y in range(46, 59):
        for wx in (-23, -22, -21, -20, -19):
            world.set(wx, y, -29, "water", Z_WATER)
            world.set(wx, y, -28, "water", Z_WATER)
    # Splash foam at grotto plunge pool
    for wx in (-23, -21, -19):
        world.set(wx, 46, -27, "white_stained_glass", Z_WATER)

    # Ensure millstream exit channel from Grotto (-22..-19, Z=-20..-14) is carved open
    for z in range(-22, -13):
        for x in range(-23, -18):
            world.clear(x, 47, z)
            world.clear(x, 48, z)
            world.clear(x, 49, z)
            world.clear(x, 50, z)
            world.set(x, 44, z, "mossy_cobblestone", Z_TERRAIN)
            world.set(x, 45, z, "water", Z_WATER)
            world.set(x, 46, z, "water", Z_WATER)

    # 3) West Void Waterfall brook + tall void drop (X=-56..-45, Z=10..12, Y=48 -> 2)
    for x in range(-66, -42):
        for wz in (10, 11, 12):
            ty = top_map.get((x, wz))
            if ty is None:
                continue
            world.set(x, 47, wz, "mossy_cobblestone", Z_TERRAIN)
            world.set(x, 48, wz, "water", Z_WATER)
            for cy in range(49, 54):
                world.clear(x, cy, wz)
    # Find actual western lip edge around Z=11
    lip_x = -56
    for tx in range(-45, -74, -1):
        if (tx, 11) not in top_map:
            lip_x = tx + 1
            break
    for x in range(lip_x - 1, -42):
        for wz in (10, 11, 12):
            world.set(x, 47, wz, "stone_bricks", Z_TERRAIN)
            world.set(x, 48, wz, "water", Z_WATER)
            world.clear(x, 49, wz)
            world.clear(x, 50, wz)
    for y in range(2, 49):
        for wz in (10, 11, 12):
            world.set(lip_x - 1, y, wz, "water", Z_WATER)
            world.set(lip_x - 2, y, wz, "water", Z_WATER)

    # 4) Two dramatic South Void Lagoon Spillways plunging off the floating island to Y=2
    for sx0, sx1 in ((-15, -12), (10, 13)):
        # Find southern rim edge where lagoon ends
        lip_z = 61
        for tz in range(52, 72):
            if (sx0, tz) not in top_map:
                lip_z = tz
                break
        for wx in range(sx0, sx1 + 1):
            for wz in range(55, lip_z + 1):
                world.set(wx, 43, wz, "stone_bricks" if wz == lip_z - 1 else "mossy_cobblestone", Z_TERRAIN)
                world.set(wx, WATER_Y, wz, "water", Z_WATER)
                for cy in range(WATER_Y + 1, WATER_Y + 4):
                    world.clear(wx, cy, wz)
            for y in range(2, WATER_Y + 1):
                world.set(wx, y, lip_z, "water", Z_WATER)
                world.set(wx, y, lip_z + 1, "water", Z_WATER)
        # Flank each spillway with carved stone lip blocks
        for wx in (sx0 - 1, sx1 + 1):
            world.fill(wx, 43, lip_z - 1, wx, 45, lip_z - 1, "mossy_stone_bricks", Z_TERRAIN)

    # -----------------------------------------------------------------------
    # Medieval Road Network, Arched Bridges & Stepped Staircases
    # -----------------------------------------------------------------------

    # 1) Spawn -> East Market Avenue to Crates Rotunda (0,52,0) -> (26,52,6)
    build_staircase_path(world, 11, 52, 2, 26, 52, 5, half_width=2, zone=Z_ROADS, with_walls=True)

    # 2) Spawn -> West Arched Stone Bridge over the Millstream to Blacksmith Yard!
    build_staircase_path(world, -11, 52, -2, -15, 52, -2, half_width=2, zone=Z_ROADS, with_walls=False)
    build_arched_stone_bridge(world, -26, -2, -15, -2, deck_y=51, arch_rise=2, half_width=2, zone=Z_ROADS)

    # 3) Blacksmith Yard (-30,51,5) -> Curved stepped path South to Enchanter Cottage (-28,54,22)
    build_staircase_path(world, -32, 51, 5, -31, 54, 18, half_width=2, zone=Z_ROADS, with_walls=True)

    # 4) Direct Secondary Arched Bridge from SW Spawn (-12,52,12) -> Enchanter (-27,54,20)
    build_arched_stone_bridge(world, -25, 16, -15, 16, deck_y=52, arch_rise=2, half_width=1, zone=Z_ROADS)
    build_staircase_path(world, -15, 52, 16, -10, 52, 11, half_width=1, zone=Z_ROADS, with_walls=False)
    build_staircase_path(world, -25, 52, 16, -28, 54, 21, half_width=1, zone=Z_ROADS, with_walls=False)

    # 5) Twin flanking stone staircases descending Spawn/Leaderboards -> Harbor Quay (Y=52 -> 46)
    build_staircase_path(world, -11, 52, 14, -11, 46, 27, half_width=2, zone=Z_ROADS, with_walls=True)
    build_staircase_path(world, 11, 52, 14, 11, 46, 27, half_width=2, zone=Z_ROADS, with_walls=True)

    # 6) Spawn -> North grand switchback mountain stair up to Castle Forecourt Overlook (Y=52 -> 68)
    build_staircase_path(world, 0, 52, -13, 6, 59, -22, half_width=2, zone=Z_ROADS, with_walls=True)
    build_staircase_path(world, 6, 59, -22, 6, 68, -32, half_width=2, zone=Z_ROADS, with_walls=True)

    # 7) Spawn -> North-West trail to Upper Alpine Spring Pond + branch down to Waterfall Grotto!
    build_staircase_path(world, -9, 52, -11, -13, 59, -32, half_width=1, zone=Z_ROADS, with_walls=False)
    build_staircase_path(world, -12, 54, -15, -17, 47, -23, half_width=1, zone=Z_ROADS, with_walls=False)

    # 8) Spawn -> North-East cobbled approach to Dungeon Bastion Gatehouse (28,52,-20)
    build_staircase_path(world, 10, 52, -9, 25, 52, -19, half_width=2, zone=Z_ROADS, with_walls=True)

    # 9) Crates -> South-East cliff trail descending to Coastal Lighthouse Headland (Y=52 -> 47)
    build_staircase_path(world, 38, 52, 18, 37, 47, 36, half_width=2, zone=Z_ROADS, with_walls=True)

    # Extra warm lampposts along Spawn approach & Quay corners
    for lx, ly, lz, fac in (
        (-13, 53, -3, "east"), (-13, 53, 3, "east"),
        (13, 53, -3, "west"), (13, 53, 3, "west"),
        (-17, 47, 29, "south"), (17, 47, 29, "south"),
    ):
        build_lantern_post(world, lx, ly, lz, soul=False, facing=fac, zone=Z_ROADS)

    return top_map
