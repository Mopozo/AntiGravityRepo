"""01_Terrain — 3-lobe ~66-block floating ice island with 3 deep fluted stalactite cones,
snow-draped overhangs, stepped snowy terraces, and an open cracked-ice central ravine.
"""
from __future__ import annotations

import math
from voxel_core import VoxelWorld

ZONE = "01_Terrain"


def _hash2(x: int, z: int) -> float:
    n = (x * 374761393 + z * 668265263) ^ (x * 1274126177)
    n = (n ^ (n >> 13)) * 1274126177
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def ravine_center_x(z: float) -> float:
    """Gentle S-curve running from back-center (z=-22) down to front-center (z=+15)."""
    return -1.2 + 3.0 * math.sin((z + 5.0) * 0.145)


def ravine_half_width(z: float) -> float:
    """Ravine width tapers slightly at the north exit and opens cleanly in the front-center chasm."""
    if z > 15.5 or z < -21.5:
        return 0.0
    base = 4.6 + 1.15 * math.sin((z - 1.0) * 0.21)
    if z > 11.5:
        t = max(0.0, (15.5 - z) / 4.0)
        base *= t
    elif z < -15.5:
        t = max(0.0, (z + 21.5) / 6.0)
        base *= (0.55 + 0.45 * t)
    return base


def _lobe_sdf(x: float, z: float, cx: float, cz: float, rx: float, rz: float, phase: float) -> float:
    dx = (x - cx) / rx
    dz = (z - cz) / rz
    ang = math.atan2(dz, dx)
    wobble = 1.0 + 0.065 * math.sin(ang * 3.0 + phase) + 0.04 * math.cos(ang * 5.0 - phase * 0.7)
    return math.hypot(dx, dz) / wobble


def island_sdf(x: float, z: float) -> float:
    """Smooth union of 3 lobes: West (castle/gazebo/spikes), East (frost trees), Front-Center peninsula."""
    d_west = _lobe_sdf(x, z, -15.0, -2.0, 17.5, 19.5, 0.4)
    d_east = _lobe_sdf(x, z, 16.0, 1.5, 16.5, 18.5, 1.9)
    d_front = _lobe_sdf(x, z, 0.0, 18.5, 11.5, 10.5, 3.1)
    d_bridge = _lobe_sdf(x, z, 0.5, -6.0, 14.5, 13.5, 1.1)
    # Smooth-min (k=0.18) so lobes fuse organically without blocky seams
    k = 0.18
    vals = [d_west, d_east, d_front, d_bridge]
    m = min(vals)
    s = sum(math.exp(-(v - m) / k) for v in vals)
    return m - k * math.log(s) + 0.09


def surface_elevation(x: int, z: int) -> int:
    """Stepped snowy terrace height (y=1..3) matching the reference island's crisp contours."""
    # Back-left Castle plinth (raised stepped plateau)
    d_castle = math.hypot((x + 15.0) / 11.5, (z + 13.0) / 10.5)
    if d_castle <= 0.88:
        return 3
    if d_castle <= 1.12:
        return 2

    # East Frost Tree grove gentle raised terrace
    d_grove = math.hypot((x - 18.5) / 11.5, (z + 0.5) / 12.5)
    if d_grove <= 0.92:
        return 2

    # West outer rim slight rise near ice spikes
    if x <= -20 and -2 <= z <= 12:
        return 2

    return 1


def _cone_depth(x: float, z: float, cx: float, cz: float, r: float, depth: float, flutes: int, phase: float) -> float:
    dx = x - cx
    dz = z - cz
    dist = math.hypot(dx, dz)
    if dist >= r:
        return 0.0
    ang = math.atan2(dz, dx)
    flute = 1.0 + 0.14 * math.cos(ang * flutes + phase) + 0.07 * math.sin(ang * (flutes + 3) - phase)
    eff = min(1.0, dist / max(1.0, r * flute))
    # Steep concave stalactite taper down to a crisp needle tip
    t = 1.0 - eff
    return -depth * (t ** 1.38)


def underside_bottom_y(x: int, z: int, sdf_val: float) -> int:
    """Returns bottom Y of the 3-cone stalactite underside for any point inside the island."""
    # 3 primary cones + subtle secondary stalactite spurs
    depths = [
        _cone_depth(x, z, 0.0, 17.5, 13.5, 50.0, 6, 0.3),     # Front-Center Hero Cone (deepest)
        _cone_depth(x, z, -16.5, -1.0, 19.5, 36.0, 7, 1.2),   # West Broad Cone
        _cone_depth(x, z, -23.5, 5.0, 9.5, 29.0, 5, 2.4),     # West-Front sub-peak
        _cone_depth(x, z, -11.5, -11.5, 11.5, 31.0, 5, 0.8),  # Castle underside sub-peak
        _cone_depth(x, z, 16.5, 2.5, 17.5, 40.0, 6, 2.1),     # East Sleek Cone
        _cone_depth(x, z, 22.5, -4.5, 9.0, 27.0, 5, 0.2),     # East-Back sub-peak
        _cone_depth(x, z, 0.0, -4.0, 12.0, 18.0, 5, 1.5),     # Central under-ravine keel
    ]
    d = min(depths)
    # Ensure rim thickness tapers cleanly from -4 at the edge
    rim_floor = -4.0 - max(0.0, (1.0 - sdf_val)) * 12.0
    return int(round(min(d, rim_floor)))


def _underside_block(x: int, y: int, z: int, bot_y: int, is_outer: bool) -> str:
    """Cohesive vertical glacial gradient matching the reference image (light ice -> blue ice -> teal -> dark)."""
    # Vertical flute modulation so ridges stay slightly lighter and valleys darker
    ang_ridge = math.sin(x * 0.42 + z * 0.37) + 0.5 * math.cos(x * 0.23 - z * 0.48)
    y_eff = y + ang_ridge * 2.2

    if not is_outer:
        if y >= -12:
            return "packed_ice"
        if y >= -26:
            return "blue_ice"
        return "deepslate"

    # Outer faceted cliff gradient
    if y_eff >= -8:
        if ang_ridge > 0.55 and y <= -2:
            return "light_blue_stained_glass"
        return "packed_ice" if (y + x + z) % 3 != 0 else "blue_ice"
    if y_eff >= -18:
        if ang_ridge > 0.65:
            return "blue_stained_glass"
        return "blue_ice" if ang_ridge > -0.3 else "prismarine"
    if y_eff >= -30:
        if ang_ridge > 0.55:
            return "cyan_stained_glass"
        return "prismarine" if ang_ridge > 0.0 else "dark_prismarine"
    if y_eff >= -40:
        return "dark_prismarine" if ang_ridge > -0.35 else "deepslate"
    return "deepslate" if y > bot_y + 2 else "dark_prismarine"


def build(world: VoxelWorld) -> None:
    footprint: set[tuple[int, int]] = set()
    sdf_map: dict[tuple[int, int], float] = {}

    for z in range(-30, 33):
        for x in range(-34, 34):
            s = island_sdf(x, z)
            if s <= 1.0:
                footprint.add((x, z))
                sdf_map[(x, z)] = s

    # Precompute underside bottom Y for every footprint column
    bot_map: dict[tuple[int, int], int] = {
        (x, z): underside_bottom_y(x, z, sdf_map[(x, z)])
        for (x, z) in footprint
    }

    # 1) Build the 3-cone stalactite underside and snow-capped upper island
    for (x, z) in footprint:
        bot_y = bot_map[(x, z)]
        top_y = surface_elevation(x, z)
        # Check if this column is on the outer cliff edge
        is_rim = any((x + dx, z + dz) not in footprint for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))

        # Ravine carving test
        rcx = ravine_center_x(z)
        rhw = ravine_half_width(z)
        rdist = abs(x - rcx)
        in_ravine = rhw > 0.5 and rdist < rhw

        # Underside column up to y=0 (or ravine floor if inside ravine)
        chasm_floor = -14
        if in_ravine:
            # Stepped chasm profile: deepest in center, stepped walls along edges
            norm = rdist / max(1.0, rhw)
            wall_top = int(round(-14 + (norm ** 1.65) * 14.5))
            # Make sure underside stays thicker than chasm floor so no holes punch through bottom
            actual_bot = min(bot_y, wall_top - 4)
            for y in range(actual_bot, wall_top + 1):
                is_outer = (
                    is_rim
                    or y <= actual_bot + 1
                    or any(bot_map.get((x + dx, z + dz), 0) > y for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
                )
                if y == wall_top:
                    if y <= -10:
                        blk = "dark_prismarine" if (x + z) % 2 == 0 else "deepslate"
                    elif y <= -5:
                        blk = "blue_ice" if (x + z) % 3 != 0 else "prismarine"
                    else:
                        blk = "packed_ice" if (x + z) % 2 == 0 else "blue_ice"
                else:
                    blk = _underside_block(x, y, z, actual_bot, is_outer)
                world.set(x, y, z, blk, ZONE)

            # Subtle deep chasm glow beneath ice at the very bottom
            if norm < 0.28 and (x + z) % 4 == 0 and wall_top <= -12:
                world.set(x, wall_top, z, "sea_lantern", ZONE)
                world.set(x, wall_top + 1, z, "blue_stained_glass", ZONE)
        else:
            # Solid underside up to top_y
            for y in range(bot_y, top_y + 1):
                is_outer = (
                    is_rim
                    or y <= bot_y + 1
                    or any(bot_map.get((x + dx, z + dz), 0) > y for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
                )
                if y == top_y:
                    blk = "snow_block"
                elif y >= 0:
                    blk = "snow_block" if (is_rim or y == top_y - 1) else "packed_ice"
                else:
                    blk = _underside_block(x, y, z, bot_y, is_outer)
                world.set(x, y, z, blk, ZONE)

            # Crisp overhanging snow-drip lip around the outer cliff rim (y = -1..-3)
            if is_rim:
                h = _hash2(x, z)
                drip = 1 if h < 0.35 else (2 if h < 0.78 else 3)
                for dy in range(1, drip + 1):
                    if -dy >= bot_y:
                        world.set(x, -dy, z, "snow_block", ZONE)

    # 2) Build the cracked/layered ice ledges and spanning bridges inside the open ravine
    for z in range(-20, 15):
        rcx = ravine_center_x(z)
        rhw = ravine_half_width(z)
        if rhw <= 0.5:
            continue
        for x in range(int(math.floor(rcx - rhw)) - 1, int(math.ceil(rcx + rhw)) + 2):
            if (x, z) not in footprint:
                continue
            rdist = abs(x - rcx)
            if rdist >= rhw:
                continue
            norm = rdist / max(1.0, rhw)

            # Jagged ice shelf protruding from both ravine banks at y=0
            shelf_thresh = 0.62 + 0.16 * math.sin(z * 0.55 + (1.2 if x > rcx else 0.0))
            # Natural arched/cracked ice bridges at 4 staggered Z bands across the chasm
            bridge_wave = (
                math.exp(-((z + 11.0) / 2.2) ** 2)
                + math.exp(-((z + 2.5) / 2.0) ** 2)
                + math.exp(-((z - 4.5) / 1.8) ** 2)
                + math.exp(-((z - 12.0) / 2.2) ** 2)
            )
            is_bridge = bridge_wave > 0.52 and (abs(math.sin(x * 0.7 + z * 0.4)) > 0.15 or norm > 0.35)

            if norm >= shelf_thresh or is_bridge:
                # Upper ice crust at y=0 (slightly lower than y=1 snow bank)
                if norm > 0.80:
                    blk = "packed_ice"
                elif (x * 3 + z * 5) % 5 == 0:
                    blk = "blue_ice"
                elif (x + z) % 2 == 0:
                    blk = "ice"
                else:
                    blk = "light_blue_stained_glass"
                world.set(x, 0, z, blk, ZONE)
                # Supporting underside lip so ledges look thick & 6-connected to banks
                if norm >= shelf_thresh + 0.08 or (is_bridge and bridge_wave > 0.72):
                    world.set(x, -1, z, "packed_ice" if norm > 0.55 else "blue_ice", ZONE)

            # Secondary deeper jagged ice ribs at y=-5..-4 inside the chasm for visual depth
            deep_rib = math.exp(-((z - 1.0) / 1.5) ** 2) + math.exp(-((z - 8.0) / 1.5) ** 2)
            if deep_rib > 0.65 and norm > 0.25:
                world.set(x, -5, z, "blue_ice", ZONE)
                if norm > 0.55:
                    world.set(x, -4, z, "packed_ice", ZONE)

    # 3) Subtle curved icy paths tracing the West and East ravine rims (matching image)
    for z in range(-14, 15):
        rcx = ravine_center_x(z)
        rhw = ravine_half_width(z)
        if rhw <= 0.5:
            continue
        # West bank icy path
        wx = int(round(rcx - rhw - 2.3))
        for dx in (-1, 0, 1):
            px = wx + dx
            if (px, z) in footprint:
                ty = surface_elevation(px, z)
                if ty <= 2 and world.get(px, ty, z) == "minecraft:snow_block":
                    if dx == 0 or (px + z) % 3 == 0:
                        world.set(px, ty, z, "packed_ice" if (px + z) % 2 == 0 else "light_blue_stained_glass", ZONE)
        # East bank icy path
        ex = int(round(rcx + rhw + 2.3))
        for dx in (-1, 0, 1):
            px = ex + dx
            if (px, z) in footprint:
                ty = surface_elevation(px, z)
                if ty <= 2 and world.get(px, ty, z) == "minecraft:snow_block":
                    if dx == 0 or (px + z) % 3 == 0:
                        world.set(px, ty, z, "packed_ice" if (px + z) % 2 == 0 else "light_blue_stained_glass", ZONE)
