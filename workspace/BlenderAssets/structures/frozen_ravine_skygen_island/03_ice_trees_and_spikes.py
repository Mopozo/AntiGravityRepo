"""Section 03: Sweeping Outward-Leaning Faceted Ice Spikes & Natural Frost Trees.

Upgraded from user reference images:
- Dramatic outward-leaning faceted ice spikes (3D tilted tapered spikes with directional snow/packed_ice
  sunlit crests, icy mid-facets, and deep blue_ice/stained-glass underside ridges, strictly 6-connected).
- Natural sculpted Frost Trees with mixed-block organic roots/trunks (oak_wood, stripped_spruce_wood,
  packed_mud, mud_bricks, spruce_stairs, oak_stairs, spruce_slab) and thick billowy multi-lobe icy
  canopies (snow_block, packed_ice, ice, blue_ice, light_blue_stained_glass, cyan_stained_glass) with
  draped icicle fringes and glowing hanging end_rod pendants.
"""
from __future__ import annotations

import math
from voxel_core import VoxelWorld, value_noise_2d

ZONE = "03_Ice_Trees_Spikes"


def _build_sweeping_ice_spike(
    world: VoxelWorld,
    bx: int,
    bz: int,
    length: float,
    base_rad: float,
    dir_x: float,
    dir_y: float,
    dir_z: float,
    seed: int = 131,
) -> None:
    """Builds a dramatic outward-leaning sculpted ice spike strictly 6-connected to the island rim.

    Uses a 3D tilted axis with directional shading:
    - Top/sunlit crest facets: snow_block & packed_ice
    - Mid crystal body: packed_ice, ice, blue_ice, light_blue_stained_glass
    - Lower/shadowed underside ridge: blue_ice & blue_stained_glass / cyan_stained_glass
    """
    y_start = world.top_solid_y(bx, bz, max_y=4)
    if y_start is None:
        return

    # Normalize direction vector
    mag = math.sqrt(dir_x * dir_x + dir_y * dir_y + dir_z * dir_z)
    ux, uy, uz = dir_x / mag, dir_y / mag, dir_z / mag

    # Sample tightly along the 3D axis so every voxel step is strictly 6-connected
    steps = int(math.ceil(length * 2.5))
    prev_spine: tuple[int, int, int] | None = None
    placed: set[tuple[int, int, int]] = set()

    for i in range(steps + 1):
        s = (i / steps) * length
        t = s / max(1.0, length)
        # Slight upward-to-outward sweep curve for natural crystalline grace
        cx = bx + ux * s
        cy = (y_start - 0.5) + uy * s
        cz = bz + uz * s
        icx, icy, icz = int(round(cx)), int(round(cy)), int(round(cz))

        # Clamp strictly inside world bounds
        if not world.in_bounds(icx, icy, icz):
            break

        # Taper radius cleanly from broad faceted base to razor-sharp 1-block needle tip
        r = base_rad * ((1.0 - t) ** 0.92)

        # Guarantee strict 6-connectivity along the central spine even at the 1-block tip
        if prev_spine is not None and prev_spine != (icx, icy, icz):
            px, py, pz = prev_spine
            cur_x, cur_y, cur_z = px, py, pz
            while (cur_x, cur_y, cur_z) != (icx, icy, icz):
                if cur_y != icy:
                    cur_y += 1 if icy > cur_y else -1
                elif cur_x != icx:
                    cur_x += 1 if icx > cur_x else -1
                elif cur_z != icz:
                    cur_z += 1 if icz > cur_z else -1
                if world.in_bounds(cur_x, cur_y, cur_z):
                    tip_blk = "snow_block" if t > 0.88 else ("packed_ice" if t > 0.65 else "blue_ice")
                    world.set(cur_x, cur_y, cur_z, tip_blk, ZONE)
                    placed.add((cur_x, cur_y, cur_z))
        prev_spine = (icx, icy, icz)

        if r < 0.55:
            blk = "snow_block" if t > 0.86 else ("ice" if (i % 3 == 0) else "packed_ice")
            world.set(icx, icy, icz, blk, ZONE)
            placed.add((icx, icy, icz))
            continue

        ir = int(math.ceil(r)) + 1
        for dx in range(-ir, ir + 1):
            for dy in range(-ir, ir + 1):
                for dz in range(-ir, ir + 1):
                    tx, ty, tz = icx + dx, icy + dy, icz + dz
                    if ty < y_start - 1 or not world.in_bounds(tx, ty, tz):
                        continue
                    # Perpendicular distance from voxel to the 3D tilted axis
                    vx, vy, vz = tx - cx, ty - cy, tz - cz
                    proj = vx * ux + vy * uy + vz * uz
                    if abs(proj) > 0.85:
                        continue
                    px_v = vx - proj * ux
                    py_v = vy - proj * uy
                    pz_v = vz - proj * uz
                    pdist = math.sqrt(px_v * px_v + py_v * py_v + pz_v * pz_v)

                    # Subtle faceted crystalline ridge modulation
                    facet = (value_noise_2d(tx * 0.55 + ty * 0.25, tz * 0.55 - ty * 0.25, seed=seed) - 0.5) * 0.45
                    if pdist <= r + facet:
                        is_surface = pdist >= r - 0.85
                        if not is_surface:
                            blk = "blue_ice"
                        else:
                            # Directional top-vs-underside shading matching reference 6
                            n = value_noise_2d(tx * 0.6 + ty * 0.35, tz * 0.6, seed=seed + 17)
                            if py_v > r * 0.32:
                                # Sunlit upper ridge: snow_block & bright packed_ice
                                if t > 0.55 or n > 0.52:
                                    blk = "snow_block"
                                elif n > 0.30:
                                    blk = "packed_ice"
                                else:
                                    blk = "ice"
                            elif py_v < -r * 0.25:
                                # Shadowed lower underside ridge: deep blue_ice & stained glass
                                if n > 0.62:
                                    blk = "blue_stained_glass"
                                elif n > 0.42:
                                    blk = "cyan_stained_glass"
                                else:
                                    blk = "blue_ice"
                            else:
                                # Side crystalline facets
                                if n > 0.66:
                                    blk = "light_blue_stained_glass"
                                elif n > 0.40:
                                    blk = "packed_ice"
                                elif n > 0.22:
                                    blk = "ice"
                                else:
                                    blk = "blue_ice"
                        world.set(tx, ty, tz, blk, ZONE)
                        placed.add((tx, ty, tz))

    # Anchor base collar solidly into the snow/ice surface so no overhang gaps exist at the foot
    ir0 = int(math.ceil(base_rad))
    for dx in range(-ir0, ir0 + 1):
        for dz in range(-ir0, ir0 + 1):
            if math.hypot(dx, dz) <= base_rad + 0.2:
                tx, tz = bx + dx, bz + dz
                if (tx, y_start, tz) in placed or (tx, y_start + 1, tz) in placed:
                    for fy in range(y_start - 2, y_start + 1):
                        if world.in_bounds(tx, fy, tz) and world.get(tx, fy, tz) is None:
                            world.set(tx, fy, tz, "blue_ice", ZONE)


def _trunk_block(x: int, y: int, z: int, seed: int) -> str:
    """Natural weathered mixed-block bark palette matching the reference frost tree trunks."""
    n = value_noise_2d(x * 0.75 + y * 0.45, z * 0.75 - y * 0.35, seed=seed)
    if n > 0.68:
        return "stripped_spruce_wood"
    if n > 0.44:
        return "oak_wood"
    if n > 0.24:
        return "packed_mud"
    return "mud_bricks"


def _build_natural_frost_tree(
    world: VoxelWorld,
    tx: int,
    tz: int,
    trunk_h: int,
    canopy_r: float,
    lean_x: float = 0.0,
    lean_z: float = 0.0,
    seed: int = 211,
) -> None:
    """Natural sculpted frost tree modeled after reference images 7 & 8:
    - Wide flared multi-block roots with stairs & slabs
    - Organic curving mixed-block trunk (oak_wood, stripped_spruce_wood, packed_mud, mud_bricks)
    - Spreading gnarled upper boughs
    - Thick, billowy multi-lobe crystalline ice/snow/glass dome canopy with draped icicles & hanging end_rods
    """
    y_ground = world.top_solid_y(tx, tz, max_y=4)
    if y_ground is None:
        return
    y0 = y_ground + 1

    # 1. Wide flared organic roots spreading 2-3 blocks onto the snow with stairs & slabs
    root_dirs = [
        (1, 0, "west"), (-1, 0, "east"), (0, 1, "north"), (0, -1, "south"),
        (1, 1, "west"), (-1, 1, "east"), (1, -1, "west"), (-1, -1, "east"),
    ]
    # Core 2x2 foot pad
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            if abs(dx) + abs(dz) <= 1:
                world.set(tx + dx, y0, tz + dz, _trunk_block(tx + dx, y0, tz + dz, seed), ZONE)
                if world.get(tx + dx, y0 - 1, tz + dz) is None:
                    world.set(tx + dx, y0 - 1, tz + dz, "packed_mud", ZONE)

    # Flared stepping root spurs (blocks -> stairs -> slabs)
    for idx, (rdx, rdz, sface) in enumerate(root_dirs):
        if abs(rdx) == 1 and abs(rdz) == 1 and (idx + seed) % 2 == 0:
            continue
        r1x, r1z = tx + rdx, tz + rdz
        r2x, r2z = tx + rdx * 2, tz + rdz * 2
        if world.in_bounds(r1x, y0 + 1, r1z):
            world.set(r1x, y0, r1z, _trunk_block(r1x, y0, r1z, seed), ZONE)
            if world.get(r1x, y0 - 1, r1z) is None:
                world.set(r1x, y0 - 1, r1z, "packed_mud", ZONE)
            # Sloped root knee at y0+1 on cardinal axes
            if abs(rdx) + abs(rdz) == 1:
                stair_mat = "spruce" if (idx % 2 == 0) else "oak"
                world.stair(r1x, y0 + 1, r1z, stair_mat, sface, "bottom", ZONE)
        if abs(rdx) + abs(rdz) == 1 and world.in_bounds(r2x, y0, r2z):
            if world.get(r2x, y0 - 1, r2z) is not None:
                stair_mat = "oak" if (idx % 2 == 0) else "spruce"
                world.stair(r2x, y0, r2z, stair_mat, sface, "bottom", ZONE)
            r3x, r3z = tx + rdx * 3, tz + rdz * 3
            if (idx + seed) % 2 == 1 and world.in_bounds(r3x, y0, r3z) and world.get(r3x, y0 - 1, r3z) is not None:
                world.slab(r3x, y0, r3z, "spruce", "bottom", ZONE)

    # 2. Organic curving tapered trunk (thick lower 2x2 tapering to 2x1 and 1x1)
    prev_cx, prev_cz = tx, tz
    top_x, top_z = tx, tz
    for dy in range(0, trunk_h + 1):
        t = dy / max(1, trunk_h)
        y = y0 + dy
        # Gentle organic S-curve bend
        cx = int(round(tx + lean_x * (t ** 1.2) + math.sin(t * math.pi) * 0.6))
        cz = int(round(tz + lean_z * (t ** 1.2) + math.cos(t * math.pi) * 0.4))
        top_x, top_z = cx, cz

        # 6-connected transition if center shifted
        if dy > 0 and (cx != prev_cx or cz != prev_cz):
            world.set(prev_cx, y, prev_cz, _trunk_block(prev_cx, y, prev_cz, seed), ZONE)
            if cx != prev_cx and cz != prev_cz:
                world.set(cx, y, prev_cz, _trunk_block(cx, y, prev_cz, seed), ZONE)

        world.set(cx, y, cz, _trunk_block(cx, y, cz, seed), ZONE)
        # Thicken lower-to-mid trunk with organic asymmetric bark blocks
        if dy < trunk_h * 0.55:
            world.set(cx + 1, y, cz, _trunk_block(cx + 1, y, cz, seed), ZONE)
            if dy < trunk_h * 0.35:
                world.set(cx, y, cz + 1, _trunk_block(cx, y, cz + 1, seed), ZONE)
        elif dy < trunk_h * 0.80:
            # Occasional stair notch on trunk curve for organic bark tapering
            side_x = cx - 1 if lean_x >= 0 else cx + 1
            if dy % 2 == 0:
                world.stair(side_x, y, cz, "spruce", "east" if lean_x >= 0 else "west", "top", ZONE)
        prev_cx, prev_cz = cx, cz

    top_y = y0 + trunk_h

    # 3. 5 spreading gnarled upper boughs supporting overlapping billowy canopy lobes
    bough_specs = [
        (int(round(canopy_r * 0.52)), 1, int(round(canopy_r * 0.22)), 0.66),
        (-int(round(canopy_r * 0.48)), 1, int(round(canopy_r * 0.32)), 0.64),
        (int(round(canopy_r * 0.24)), 2, -int(round(canopy_r * 0.50)), 0.65),
        (-int(round(canopy_r * 0.38)), 1, -int(round(canopy_r * 0.42)), 0.62),
        (0, 2, int(round(canopy_r * 0.46)), 0.58),
    ]
    lobe_centers: list[tuple[int, int, int, float, float]] = [
        # (cx, cy, cz, rxz, ry) — central high dome
        (top_x, top_y + 2, top_z, canopy_r * 0.78, 2.7),
    ]
    for idx, (bdx, bdy, bdz, rscale) in enumerate(bough_specs):
        bx, by, bz = top_x + bdx, top_y + bdy, top_z + bdz
        world.draw_6conn_limb(
            [(top_x, top_y - 1, top_z), (bx, by, bz)],
            block="oak_wood" if (idx % 2 == 0) else "stripped_spruce_wood",
            zone=ZONE,
        )
        lobe_centers.append((bx, by + 1, bz, canopy_r * rscale, 2.2))

    # 4. Thick, billowy domed crystalline-ice canopy (matching reference images 7 & 8)
    canopy_cells: set[tuple[int, int, int]] = set()
    for lcx, lcy, lcz, rxz, ry in lobe_centers:
        ir = int(math.ceil(rxz)) + 1
        iry = int(math.ceil(ry)) + 1
        for dx in range(-ir, ir + 1):
            for dz in range(-ir, ir + 1):
                for dy in range(-1, iry + 1):
                    px, py, pz = lcx + dx, lcy + dy, lcz + dz
                    if py < y0 + 4 or not world.in_bounds(px, py, pz):
                        continue
                    # Asymmetric dome ellipsoid: flatter underside, lush rounded billowy top
                    eff_dy = (dy * 1.45) if dy < 0 else (dy * 0.95)
                    norm_d = math.sqrt((dx / rxz) ** 2 + (dz / rxz) ** 2 + (eff_dy / ry) ** 2)
                    n = (value_noise_2d(px * 0.42 + py * 0.25, pz * 0.42 - py * 0.2, seed=seed) - 0.5) * 0.30
                    if norm_d <= 1.0 + n:
                        h_frac = (dy + 1.0) / (ry + 1.0)
                        n2 = value_noise_2d(px * 0.65, pz * 0.65 + py * 0.4, seed=seed + 31)
                        if h_frac > 0.72:
                            # Sunlit upper crust: patchy snow_block drifts & bright packed_ice/ice
                            if n2 > 0.50:
                                blk = "snow_block"
                            elif n2 > 0.25:
                                blk = "packed_ice"
                            else:
                                blk = "ice"
                        elif norm_d > 0.78:
                            # Translucent crystalline outer rim (ice + light_blue / cyan stained glass)
                            if n2 > 0.64:
                                blk = "light_blue_stained_glass"
                            elif n2 > 0.44:
                                blk = "ice"
                            elif n2 > 0.26:
                                blk = "cyan_stained_glass"
                            else:
                                blk = "packed_ice"
                        else:
                            # Rich solid inner foliage body
                            if n2 > 0.58:
                                blk = "packed_ice"
                            elif n2 > 0.30:
                                blk = "blue_ice"
                            else:
                                blk = "ice"
                        # Don't overwrite the upper wood boughs if inside lower core
                        if dy <= 0 and world.get(px, py, pz) in ("oak_wood", "stripped_spruce_wood"):
                            continue
                        world.set(px, py, pz, blk, ZONE, overwrite=True)
                        canopy_cells.add((px, py, pz))

    # 5. Draped underside icicles & glowing hanging end_rod chimes (matching reference image 7!)
    for (cx, cy, cz) in sorted(canopy_cells):
        # Only hang from exposed bottom surfaces with generous walk headroom beneath
        if (cx, cy - 1, cz) in canopy_cells or cy < y0 + 5:
            continue
        if world.get(cx, cy - 1, cz) is not None:
            continue
        h = (cx * 31 + cz * 17 + seed) % 29
        if h in (0, 7, 14):
            # 1-2 block translucent crystalline icicle drip
            world.set(cx, cy - 1, cz, "ice" if h == 0 else "light_blue_stained_glass", ZONE)
            if h == 0 and cy >= y0 + 6 and world.get(cx, cy - 2, cz) is None:
                world.set(cx, cy - 2, cz, "light_blue_stained_glass_pane", ZONE)
        elif h in (3, 19) and cy >= y0 + 6:
            # Delicate glowing hanging end_rod pendant directly under canopy (strictly 6-connected)
            world.set(cx, cy - 1, cz, "end_rod", ZONE)
        elif h in (11, 23):
            # Slim glass-pane icicle tip
            world.set(cx, cy - 1, cz, "light_blue_stained_glass_pane", ZONE)


def build(world: VoxelWorld) -> None:
    # 1. Sweeping Outward-Leaning Ice Spikes (modeled after reference image 6)
    # West flank framing the 4-Tower Ice Citadel (sweeping outward West/SW)
    _build_sweeping_ice_spike(world, -17, 2, length=18.5, base_rad=2.7, dir_x=-0.42, dir_y=0.92, dir_z=0.22, seed=131)
    _build_sweeping_ice_spike(world, -16, 7, length=13.5, base_rad=2.1, dir_x=-0.36, dir_y=0.92, dir_z=0.32, seed=149)
    _build_sweeping_ice_spike(world, -18, -5, length=15.0, base_rad=2.3, dir_x=-0.40, dir_y=0.93, dir_z=-0.18, seed=163)

    # North/Rear sweeping spikes behind the Citadel (sweeping outward North/NE)
    _build_sweeping_ice_spike(world, -11, -14, length=16.5, base_rad=2.4, dir_x=-0.12, dir_y=0.92, dir_z=-0.42, seed=179)
    _build_sweeping_ice_spike(world, -5, -13, length=15.5, base_rad=2.2, dir_x=0.26, dir_y=0.92, dir_z=-0.36, seed=191)

    # Crisp smaller outward-leaning crystal shards framing the South front lobe
    _build_sweeping_ice_spike(world, -5, 14, length=7.0, base_rad=1.5, dir_x=-0.28, dir_y=0.94, dir_z=0.30, seed=211)
    _build_sweeping_ice_spike(world, 2, 16, length=8.0, base_rad=1.6, dir_x=0.25, dir_y=0.94, dir_z=0.32, seed=223)
    _build_sweeping_ice_spike(world, 11, 8, length=6.0, base_rad=1.3, dir_x=0.28, dir_y=0.94, dir_z=0.25, seed=239)

    # 2. Natural Mixed-Block Frost Trees on the East Grove Lobe (modeled after reference images 7 & 8)
    _build_natural_frost_tree(world, tx=13, tz=-6, trunk_h=7, canopy_r=5.5, lean_x=0.8, lean_z=-0.5, seed=311)
    _build_natural_frost_tree(world, tx=15, tz=5, trunk_h=6, canopy_r=4.6, lean_x=0.6, lean_z=0.5, seed=357)
