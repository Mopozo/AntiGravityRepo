"""08_island7_aurora_sanctum.py — Island 7: Aurora Obelisk Sanctum (Endgame Climax).

Features:
  - 5 towering runic frost obelisks (deepslate_tiles, crying_obsidian, blue_ice, sea_lantern, end_rod crowns)
    arranged around the outer perimeter, leaving the central 8-point star PvP arena wide open
  - Two sweeping multi-colored translucent Aurora Borealis crystal ribbons (lime, cyan, light_blue,
    magenta, purple stained glass) arching high overhead (y=17..29), 6-connected into the obelisk peaks
  - Grand NW Sanctum Triumph Entry Arch welcoming players from the final Island 6 -> Island 7 jump
"""
from __future__ import annotations

import math
from typing import List, Tuple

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

ZONE = "08_I7_Aurora_Sanctum"
ISL = ISLAND_BY_IDX[7]


def _build_runic_obelisk(world: VoxelWorld, ox: int, oz: int, height: int = 18) -> Tuple[int, int, int]:
    """Monumental tapered runic frost obelisk (y=3..3+height), returning its crown anchor (ox, top_y, oz)."""
    y0 = DECK_Y + 1  # y=3

    # 3x3 stepped ceremonial base plinth
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            wx, wz = ox + dx, oz + dz
            if world.get(wx, DECK_Y, wz) is None:
                continue
            world.set(wx, DECK_Y, wz, "deepslate_tiles", ZONE)
            if abs(dx) + abs(dz) <= 1:
                world.set(wx, y0, wz, "chiseled_deepslate", ZONE)
                world.set(wx, y0 + 1, wz, "deepslate_tiles", ZONE)
            else:
                world.slab(wx, y0, wz, "smooth_quartz", stype="bottom", zone=ZONE)

    # Lower shaft (3x3 cross section up to y0 + 5)
    for dy in range(2, 6):
        wy = y0 + dy
        world.set(ox, wy, oz, "sea_lantern" if dy % 2 == 0 else "blue_ice", ZONE)
        for dx, dz in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            blk = "crying_obsidian" if dy == 4 else ("deepslate_tiles" if dy % 2 == 0 else "polished_deepslate")
            world.set(ox + dx, wy, oz + dz, blk, ZONE)

    # Mid tapered shaft (single core with alternating corner/cardinal rune fins up to height - 3)
    for dy in range(6, height - 2):
        wy = y0 + dy
        # Glowing vertical rune core + dark crystal casing
        if dy % 3 == 0:
            world.set(ox, wy, oz, "sea_lantern", ZONE)
            for dx, dz in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                world.set(ox + dx, wy, oz + dz, "light_blue_stained_glass" if dy > height // 2 else "blue_ice", ZONE)
        else:
            world.set(ox, wy, oz, "crying_obsidian" if dy % 2 == 0 else "deepslate_tiles", ZONE)
            if dy < height - 5:
                for dx, dz in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                    if (dx + dz + dy) % 2 == 0:
                        world.set(ox + dx, wy, oz + dz, "deepslate_tiles", ZONE)

    # Upper crystal crown (y0 + height - 2 .. y0 + height + 1)
    top_y = y0 + height
    world.set(ox, top_y - 2, oz, "blue_ice", ZONE)
    world.set(ox, top_y - 1, oz, "sea_lantern", ZONE)
    world.set(ox, top_y, oz, "light_blue_stained_glass", ZONE)
    world.end_rod(ox, top_y + 1, oz, facing="up", zone=ZONE)
    return (ox, top_y, oz)


def _draw_aurora_ribbon(
    world: VoxelWorld,
    anchors: List[Tuple[int, int, int]],
    ribbon_height: int = 3,
    phase: float = 0.0,
) -> None:
    """Sweeping translucent Aurora Borealis crystal ribbon arching smoothly between obelisk crowns.

    Strictly 6-connected to every obelisk crown anchor so zero floating orphans exist!
    """
    aurora_grad = (
        "lime_stained_glass",
        "cyan_stained_glass",
        "light_blue_stained_glass",
        "purple_stained_glass",
        "magenta_stained_glass",
    )

    for seg in range(len(anchors) - 1):
        a = anchors[seg]
        b = anchors[seg + 1]
        steps = 44
        spine: List[Tuple[int, int, int]] = []
        for i in range(steps + 1):
            t = i / float(steps)
            # Smooth horizontal wave + graceful overhead arch peaking 5-7 blocks higher than obelisk crowns
            arch_lift = math.sin(t * math.pi) * 6.5
            wave_x = math.sin(t * math.pi * 2.0 + phase + seg) * 2.2
            wave_z = math.cos(t * math.pi * 2.0 + phase - seg) * 2.2
            fx = a[0] + (b[0] - a[0]) * t + wave_x * math.sin(t * math.pi)
            fy = a[1] + (b[1] - a[1]) * t + arch_lift
            fz = a[2] + (b[2] - a[2]) * t + wave_z * math.sin(t * math.pi)
            spine.append((int(round(fx)), int(round(fy)), int(round(fz))))

        # Draw bottom aurora spine strictly 6-connected between obelisk anchors
        def _aurora_blk(t_loc: float, x: int, y: int, z: int) -> str:
            idx = int((t_loc * 2.5 + seg * 0.7 + phase) * 2.0) % len(aurora_grad)
            return aurora_grad[idx]

        draw_6conn_voxels(world, spine, _aurora_blk, ZONE)

        # Extrude shimmering vertical aurora curtain upward by ribbon_height (each block anchored directly above spine!)
        for i, (sx, sy, sz) in enumerate(spine):
            t = i / float(steps)
            extra = max(1, int(round(ribbon_height * (0.45 + 0.55 * math.sin(t * math.pi)))))
            for dy in range(1, extra + 1):
                c_idx = (int((t * 3.0 + seg + dy * 0.55 + phase) * 1.4)) % len(aurora_grad)
                world.set(sx, sy + dy, sz, aurora_grad[c_idx], ZONE)


def _build_triumph_entry_arch(world: VoxelWorld, cx: int, cz: int) -> None:
    """Grand glacial archway framing the NW arrival jump from Island 6 (10 blocks wide, 12 blocks tall)."""
    # Entry bearing from Island 6 -> Island 7 is approximately (-0.59, -0.81) from I7 center
    ux, uz = -0.59, -0.81
    px, pz = -uz, ux  # perpendicular across the entrance lane

    # Two piers flanking the entrance at dist ~15.5, lateral ±5.2 (10+ block clear PvP span!)
    ax = int(round(cx + ux * 15.5 + px * 5.2))
    az = int(round(cz + uz * 15.5 + pz * 5.2))
    bx = int(round(cx + ux * 15.5 - px * 5.2))
    bz = int(round(cz + uz * 15.5 - pz * 5.2))

    y0 = DECK_Y + 1
    for tx, tz in ((ax, az), (bx, bz)):
        for dx in range(-1, 2):
            for dz in range(-1, 2):
                if abs(dx) + abs(dz) <= 1:
                    world.set(tx + dx, DECK_Y, tz + dz, "deepslate_tiles", ZONE)
                    for dy in range(0, 7):
                        blk = "quartz_pillar" if (dx == 0 and dz == 0) else ("blue_ice" if dy >= 4 else "deepslate_tiles")
                        world.set(tx + dx, y0 + dy, tz + dz, blk, ZONE)

    # Sweeping crystal arch lintel spanning between piers at y = 10..14
    steps = 28
    pts = []
    for i in range(steps + 1):
        t = i / float(steps)
        fx = ax + (bx - ax) * t
        fz = az + (bz - az) * t
        fy = (y0 + 6) + math.sin(t * math.pi) * 5.0
        pts.append((int(round(fx)), int(round(fy)), int(round(fz))))

    draw_6conn_voxels(
        world,
        pts,
        lambda t, x, y, z: "sea_lantern" if abs(t - 0.5) < 0.08 else ("blue_ice" if (x + z) % 2 == 0 else "smooth_quartz"),
        ZONE,
    )
    # Crest crown
    top_pts = [(x, y + 1, z) for (x, y, z) in pts]
    draw_6conn_voxels(
        world,
        top_pts,
        lambda t, x, y, z: "cyan_stained_glass" if (x + y) % 2 == 0 else "light_blue_stained_glass",
        ZONE,
    )


def build(world: VoxelWorld) -> None:
    cx, cz = ISL.cx, ISL.cz

    # 1. Five towering runic frost obelisks around the outer arc (clear of NW entry ~ -2.20 rad & gens (-9,8)/(10,-7))
    obelisk_specs = [
        (-1.12, 18),  # NNE obelisk
        (-0.18, 20),  # East hero obelisk
        (0.85, 19),   # SE obelisk
        (1.92, 20),   # SSW hero obelisk
        (2.88, 17),   # WSW obelisk
    ]
    crowns: List[Tuple[int, int, int]] = []
    for ang, h in obelisk_specs:
        dist = min(17.8, island_radius(ISL, ang) - 3.6)
        ox = int(round(cx + math.cos(ang) * dist))
        oz = int(round(cz + math.sin(ang) * dist))
        crowns.append(_build_runic_obelisk(world, ox, oz, height=h))

    # 2. Sweeping overhead Aurora Borealis crystal ribbons connecting the 5 obelisk crowns high in the sky!
    if len(crowns) >= 5:
        # Outer sweeping ring ribbon: 0 -> 1 -> 2 -> 3 -> 4
        _draw_aurora_ribbon(world, crowns, ribbon_height=3, phase=0.0)
        # Dramatic high cross-sky aurora arc sweeping overhead from NNE (0) -> SE (2) -> WSW (4)!
        _draw_aurora_ribbon(world, [crowns[0], crowns[2], crowns[4]], ribbon_height=3, phase=1.7)

    # 3. Grand NW Triumph Entry Arch welcoming players from Island 6
    _build_triumph_entry_arch(world, cx, cz)

    # 4. Outward-sweeping glacial flank spires between the obelisks for an epic endgame crown silhouette
    for ang, h, lean in ((-0.65, 17, 8.0), (0.35, 18, 8.5), (1.38, 17, 8.0), (2.42, 16, 7.5)):
        rmax = island_radius(ISL, ang) - 2.3
        sx = int(round(cx + math.cos(ang) * rmax))
        sz = int(round(cz + math.sin(ang) * rmax))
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
                tip_block="cyan_stained_glass",
                mid_glass="light_blue_stained_glass",
                base_block="blue_ice",
                mid_block="packed_ice",
            )

    # 5. Sanctum soul-lantern pillars tucked along inner perimeter corners (zero center obstruction)
    for ang in (-0.62, 0.35, 1.38, 2.40):
        lx = int(round(cx + math.cos(ang) * 14.5))
        lz = int(round(cz + math.sin(ang) * 14.5))
        if island_contains(ISL, lx, lz, margin=3.0)[0]:
            place_pillar_lantern(
                world,
                lx,
                lz,
                base_y=DECK_Y,
                post_block="deepslate_brick_wall",
                base_block="crying_obsidian",
                soul=True,
                height=3,
                zone=ZONE,
            )
