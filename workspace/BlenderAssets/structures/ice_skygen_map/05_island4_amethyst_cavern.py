"""05_island4_amethyst_cavern.py — Island 4: Amethyst Ice Cavern.

Features:
  - Vaulted open geode cavern arch along the W/NW outer arc (smooth_basalt shell, calcite lining,
    sparkling amethyst & blue_ice inner ribs, sea_lantern crevices) leaving central PvP wide open
  - 6 giant blooming amethyst + blue-ice crystal clusters sprouting diagonally from outer crags
  - Glowing amethyst_cluster & end_rod crystalline accents and frosted basalt rim outcrops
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

ZONE = "05_I4_Amethyst_Cavern"
ISL = ISLAND_BY_IDX[4]


def _draw_amethyst_cluster(
    world: VoxelWorld,
    bx: int,
    by: int,
    bz: int,
    out_dx: float,
    out_dz: float,
    main_h: int = 13,
    seed: int = 411,
) -> None:
    """Builds a dramatic multi-shard diagonal amethyst + ice crystal cluster (6-connected, zero orphans)."""
    # Main primary crystal spire
    draw_sweeping_ice_spire(
        world,
        bx=bx,
        by=by,
        bz=bz,
        out_dx=out_dx,
        out_dz=out_dz,
        height=main_h,
        lean=main_h * 0.42,
        base_r=2.1,
        zone=ZONE,
        tip_block="magenta_stained_glass",
        mid_glass="purple_stained_glass",
        base_block="amethyst_block",
        mid_block="budding_amethyst",
    )
    # Two secondary angled flanking crystal shards (one amethyst, one blue-ice contrast)
    base_ang = math.atan2(out_dz, out_dx)
    for delta_ang, frac_h, is_ice in ((-0.58, 0.68, False), (0.62, 0.58, True)):
        ang = base_ang + delta_ang
        sh = max(5, int(main_h * frac_h))
        sx = bx + int(round(math.cos(ang) * 1.5))
        sz = bz + int(round(math.sin(ang) * 1.5))
        draw_sweeping_ice_spire(
            world,
            bx=sx,
            by=by,
            bz=sz,
            out_dx=math.cos(ang),
            out_dz=math.sin(ang),
            height=sh,
            lean=sh * 0.46,
            base_r=1.45,
            zone=ZONE,
            tip_block="light_blue_stained_glass" if is_ice else "purple_stained_glass",
            mid_glass="light_blue_stained_glass" if is_ice else "magenta_stained_glass",
            base_block="blue_ice" if is_ice else "amethyst_block",
            mid_block="packed_ice" if is_ice else "budding_amethyst",
        )
    # Calcite + smooth_basalt geode collar around base
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            d = math.hypot(dx, dz)
            if 1.4 <= d <= 2.6:
                wx, wz = bx + dx, bz + dz
                if world.get(wx, DECK_Y, wz) is not None and world.get(wx, by + 1, wz) is None:
                    n = value_noise_2d(wx * 0.5, wz * 0.5, seed=seed)
                    world.set(wx, by + 1, wz, "calcite" if n > 0.45 else "smooth_basalt", ZONE)
                    if n > 0.72:
                        world.amethyst_cluster(wx, by + 2, wz, facing="up", zone=ZONE)


def _build_geode_cavern_arch(world: VoxelWorld, cx: int, cz: int) -> None:
    """Vaulted split-geode cavern rib arch sweeping along the W -> NW -> N outer rim (y=3..20)."""
    # Anchor pier A at WSW (-18, 4), peak over NW (-14, -12), anchor pier B at N (-3, -19)
    p0 = (cx - 18, DECK_Y + 1, cz + 4)
    p1 = (cx - 15, 20, cz - 11)
    p2 = (cx - 3, DECK_Y + 1, cz - 19)

    # Thick grounded geode piers at both anchors
    for ax, _, az in (p0, p2):
        for dx in range(-3, 4):
            for dz in range(-3, 4):
                d = math.hypot(dx, dz)
                if d <= 3.2 and world.get(ax + dx, DECK_Y, az + dz) is not None:
                    h = int(round((3.4 - d) * 2.2))
                    for dy in range(1, h + 1):
                        blk = "smooth_basalt" if d > 2.0 else ("calcite" if d > 1.2 else "amethyst_block")
                        world.set(ax + dx, DECK_Y + dy, az + dz, blk, ZONE)

    # Quadratic Bezier vault spine with thick multi-layered geode cross-section
    steps = 48
    spine = []
    for i in range(steps + 1):
        t = i / float(steps)
        mt = 1.0 - t
        fx = mt * mt * p0[0] + 2 * mt * t * p1[0] + t * t * p2[0]
        fy = mt * mt * p0[1] + 2 * mt * t * p1[1] + t * t * p2[1]
        fz = mt * mt * p0[2] + 2 * mt * t * p1[2] + t * t * p2[2]
        spine.append((int(round(fx)), int(round(fy)), int(round(fz))))

    draw_6conn_voxels(world, spine, lambda t, x, y, z: "amethyst_block", ZONE)

    # Fleshed-out layered geode shell around the spine (outer basalt, mid calcite, inner amethyst + ice)
    for i, (sx, sy, sz) in enumerate(spine):
        t = i / float(steps)
        rad = 2.2 + 0.9 * math.sin(t * math.pi)
        ri = int(math.ceil(rad))
        # Outward normal from island center
        ox, oz = sx - cx, sz - cz
        olen = math.hypot(ox, oz) or 1.0
        ox, oz = ox / olen, oz / olen
        for dx in range(-ri, ri + 1):
            for dy in range(-ri, ri + 1):
                for dz in range(-ri, ri + 1):
                    d = math.sqrt(dx * dx + dy * dy + dz * dz)
                    if d > rad:
                        continue
                    wx, wy, wz = sx + dx, sy + dy, sz + dz
                    if wy < DECK_Y + 1:
                        continue
                    # Dot product with outward normal determines shell layer
                    dot = (dx * ox + dz * oz) + dy * 0.45
                    n = value_noise_2d(wx * 0.4 + wy * 0.2, wz * 0.4, seed=455)
                    if dot > 0.9:
                        blk = "snow_block" if (dy > 0 and n > 0.55) else ("smooth_basalt" if n < 0.65 else "deepslate")
                    elif dot > -0.1:
                        blk = "calcite" if n < 0.72 else "packed_ice"
                    else:
                        if n < 0.14:
                            blk = "sea_lantern"
                        elif n < 0.52:
                            blk = "amethyst_block"
                        elif n < 0.78:
                            blk = "budding_amethyst"
                        else:
                            blk = "blue_ice"
                    world.set(wx, wy, wz, blk, ZONE)

    # Hang sparkling amethyst / glass icicles from the underside of the high arch (y >= 9)
    for i in range(10, len(spine) - 10, 4):
        sx, sy, sz = spine[i]
        # Find lowest full block directly below (sx, sy, sz)
        ly = sy
        while ly > 8 and world.get(sx, ly - 1, sz) is not None:
            ly -= 1
        if ly >= 10 and world.is_full_opaque(sx, ly, sz):
            world.set(sx, ly - 1, sz, "purple_stained_glass_pane", ZONE)
            if i % 8 == 0:
                world.end_rod(sx, ly - 2, sz, facing="down", zone=ZONE)


def build(world: VoxelWorld) -> None:
    cx, cz = ISL.cx, ISL.cz

    # 1. Monumental split-geode cavern arch framing the W/NW outer arc
    _build_geode_cavern_arch(world, cx, cz)

    # 2. Six giant blooming amethyst + ice crystal clusters around the outer rim
    # Avoid SSE entry (~1.22 rad), NE exit (~-0.56 rad), and gens (-6, 10) & (11, -5)
    clusters = [
        (2.42, 15, 421),   # SW dramatic cluster
        (-2.85, 13, 422),  # WNW flanking cluster outside arch
        (-1.95, 14, 423),  # NNW crown cluster
        (-1.15, 12, 424),  # NNE cluster
        (0.28, 15, 425),   # ESE big crystal cluster
        (0.82, 11, 426),   # SE flanking cluster
    ]
    for ang, mh, sd in clusters:
        rmax = island_radius(ISL, ang) - 3.2
        kx = int(round(cx + math.cos(ang) * rmax))
        kz = int(round(cz + math.sin(ang) * rmax))
        if island_contains(ISL, kx, kz, margin=2.0)[0]:
            _draw_amethyst_cluster(world, kx, DECK_Y, kz, math.cos(ang), math.sin(ang), main_h=mh, seed=sd)

    # 3. Glowing crystalline geode rim sconces (zero clutter in central arena)
    for lx, lz in ((cx - 12, cz + 12), (cx + 4, cz - 14), (cx + 15, cz + 6)):
        if island_contains(ISL, lx, lz, margin=2.5)[0]:
            place_pillar_lantern(
                world,
                lx,
                lz,
                base_y=DECK_Y,
                post_block="deepslate_brick_wall",
                base_block="amethyst_block",
                soul=True,
                height=3,
                zone=ZONE,
            )
