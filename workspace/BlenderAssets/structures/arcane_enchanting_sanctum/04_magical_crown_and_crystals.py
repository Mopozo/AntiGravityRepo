"""04_magical_crown_and_crystals.py — Tiered Amethyst & End-Rod Chandelier hanging from the overhead arch,
plus floating Wizard-Tower crystal spire with orbiting magenta/purple energy rings.

Reference grounding:
- 367a80 (Interior Chandelier): Layered amethyst_cluster crown, white/purple stained-glass ring, and staggered hanging end_rod crystal icicles suspended right over the enchanting table.
- ff466a (Wizard Tower): Floating glowing amethyst crystal spire above the NW tower crown surrounded by tilted orbiting magenta/purple stained-glass magical rings.
- 5c5156 (Interior Hall): Vertical glowing amethyst crystal columns beside the water grotto.
"""
from __future__ import annotations

import math
from voxel_core import VoxelWorld

ZONE = "04_Magical_Crown_And_Crystals"


def _build_amethyst_chandelier(world: VoxelWorld) -> None:
    """Tiered Amethyst & End-Rod Chandelier suspended from overhead arch apex (-1, 16, 1).
    Lowest icicle ends at y=8, leaving 5+ blocks of clear headroom above the enchanting table!
    """
    ax, az = -1, 1

    # Top suspension rod from arch keystone (-1, 16, 1)
    world.set(ax, 15, az, "end_rod[facing=down]", ZONE)

    # Tier 1 (y=14): Lush Amethyst Crown Dome
    world.set(ax, 14, az, "amethyst_block", ZONE)
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        world.set(ax + dx, 14, az + dz, "amethyst_block", ZONE)
        world.set(ax + dx, 15, az + dz, "amethyst_cluster[facing=up]", ZONE)
    for dx, dz in ((1, 1), (1, -1), (-1, 1), (-1, -1)):
        world.set(ax + dx, 14, az + dz, "amethyst_cluster[facing=up]", ZONE)

    # Tier 2 (y=13): Translucent White Glass Collar Ring + Outer Staggered End-Rod Drops
    world.set(ax, 13, az, "sea_lantern", ZONE)  # Radiant inner chandelier core!
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        world.set(ax + dx, 13, az + dz, "white_stained_glass", ZONE)
    for dx, dz in ((1, 1), (1, -1), (-1, 1), (-1, -1)):
        world.set(ax + dx, 13, az + dz, "white_stained_glass", ZONE)
        # Outer long hanging end-rod icicles (from 367a80!)
        world.set(ax + dx, 12, az + dz, "end_rod[facing=down]", ZONE)
        world.set(ax + dx, 11, az + dz, "end_rod[facing=down]", ZONE)
        world.set(ax + dx, 10, az + dz, "end_rod[facing=down]", ZONE)

    # Tier 3 (y=12..11): Glowing Purple Glass Heart + Cardinal End-Rod Icicles + Amethyst Buds
    world.set(ax, 12, az, "purple_stained_glass", ZONE)
    world.set(ax, 11, az, "sea_lantern", ZONE)
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        world.set(ax + dx, 12, az + dz, "purple_stained_glass", ZONE)
        world.set(ax + dx, 11, az + dz, "amethyst_block", ZONE)
        world.set(ax + dx, 10, az + dz, "end_rod[facing=down]", ZONE)
        world.set(ax + dx, 9, az + dz, "end_rod[facing=down]", ZONE)

    # Tier 4 (y=10..8): Tapered Central Crystal Finial
    world.set(ax, 10, az, "purple_stained_glass", ZONE)
    world.set(ax, 9, az, "end_rod[facing=down]", ZONE)
    world.set(ax, 8, az, "end_rod[facing=down]", ZONE)


def _build_tower_floating_crystal_and_rings(world: VoxelWorld) -> None:
    """Floating glowing amethyst crystal spire + orbiting magenta/purple energy rings
    hovering above the NW Wizard Tower (-8, 23..30, -7) — directly from ff466a!
    """
    cx, cy, cz = -8, 27, -7

    # Faceted floating crystal diamond (y=24..30)
    crystal_layers = {
        24: [(0, 0)],
        25: [(0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)],
        26: [(0, 0), (1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (-1, -1)],
        27: [(0, 0), (1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (1, -1), (-1, 1), (-1, -1)],
        28: [(0, 0), (1, 0), (-1, 0), (0, 1), (0, -1), (1, -1), (-1, 1)],
        29: [(0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)],
        30: [(0, 0)],
    }
    for y, offsets in crystal_layers.items():
        for dx, dz in offsets:
            if dx == 0 and dz == 0 and y in (26, 27, 28):
                blk = "sea_lantern"
            elif y in (24, 30):
                blk = "white_stained_glass"
            elif (dx + dz + y) % 3 == 0:
                blk = "purple_stained_glass"
            else:
                blk = "amethyst_block"
            world.set(cx + dx, y, cz + dz, blk, ZONE)

    # Tip cluster & bottom spark
    world.set(cx, 31, cz, "amethyst_cluster[facing=up]", ZONE)
    world.set(cx, 23, cz, "end_rod[facing=down]", ZONE)

    # Two tilted interlocking orbiting energy rings (radius ~4.8, magenta & purple stained glass)
    for ring_idx, (tilt_x, tilt_z) in enumerate([(0.55, 0.35), (-0.45, 0.65)]):
        steps = 44
        r = 4.6 if ring_idx == 0 else 5.2
        for s in range(steps):
            ang = 2.0 * math.pi * s / steps
            # Base circle in XZ plane
            px = r * math.cos(ang)
            pz = r * math.sin(ang)
            py = px * tilt_x + pz * tilt_z
            vx, vy, vz = round(cx + px), round(cy + py), round(cz + pz)
            # Keep organic wispy gaps like ff466a
            if s % 7 == 0:
                continue
            blk = "magenta_stained_glass" if (s + ring_idx) % 2 == 0 else "purple_stained_glass"
            world.set(vx, vy, vz, blk, ZONE)


def _build_grotto_crystal_columns(world: VoxelWorld) -> None:
    """Two slender glowing amethyst crystal pillars flanking the waterfall pool (from 5c5156)."""
    pillars = [
        (7, -4, 6),  # Tall amethyst crystal spire beside waterfall
        (6, 0, 4),   # Shorter companion spire beside pool edge
    ]
    for px, pz, h in pillars:
        for y in range(2, 2 + h):
            blk = "purple_stained_glass" if y == 2 + h - 1 else "amethyst_block"
            world.set(px, y, pz, blk, ZONE)
        world.set(px, 2 + h, pz, "amethyst_cluster[facing=up]", ZONE)


def build(world: VoxelWorld) -> None:
    _build_amethyst_chandelier(world)
    _build_tower_floating_crystal_and_rings(world)
    _build_grotto_crystal_columns(world)
