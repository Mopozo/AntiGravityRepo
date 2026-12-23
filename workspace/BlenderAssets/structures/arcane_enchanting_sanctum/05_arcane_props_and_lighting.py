"""05_arcane_props_and_lighting.py — Lush flowering azalea draping, warm hanging lanterns,
lily pads, and scholarly courtyard props.

Reference grounding:
- 953de2 / 5c5156 / 49a688: Lush flowering_azalea_leaves & azalea_leaves draping over arches, waterfall cliffs, and base planters, paired with warm hanging lanterns and lily pads on the glowing pool.
"""
from __future__ import annotations

from voxel_core import VoxelWorld

ZONE = "05_Arcane_Props_And_Lighting"


def _place_foliage_cluster(world: VoxelWorld, cx: int, cy: int, cz: int, offsets: list[tuple[int, int, int]]) -> None:
    for idx, (dx, dy, dz) in enumerate(offsets):
        x, y, z = cx + dx, cy + dy, cz + dz
        if world.get(x, y, z) is None:
            blk = "flowering_azalea_leaves" if idx % 2 == 0 else "azalea_leaves"
            world.set(x, y, z, blk, ZONE)


def build(world: VoxelWorld) -> None:
    # 1. Lush flowering azalea clusters framing the arch piers, waterfall grotto, and planters
    #    (directly inspired by 953de2, 5c5156, and 49a688)
    eave_clusters = [
        # SW pier lush canopy drape
        (-8, 9, 7, [(1, 0, 0), (0, 0, 1), (-1, 0, 0), (1, -1, 0), (0, -1, 1), (0, 1, 1), (-1, 1, 0)]),
        # SE pier lush canopy drape
        (5, 9, 8, [(-1, 0, 0), (0, 0, 1), (1, 0, 0), (-1, -1, 0), (0, -1, 1), (1, 1, 0)]),
        # Waterfall grotto hanging vines & azalea crown
        (9, 12, -5, [(0, 0, -1), (-1, 0, 0), (-1, -1, 0), (-1, -2, 0), (0, -1, -1), (0, -2, -1)]),
        (9, 12, -2, [(0, 0, 1), (-1, 0, 0), (-1, -1, 0), (-1, -2, 0), (0, -1, 1), (0, -2, 1)]),
        # Courtyard base shrubbery (framed along perimeter moss beds — keeps center wide open!)
        (-11, 2, 2, [(0, 0, 0), (0, 1, 0), (0, 0, 1), (1, 0, 1)]),
        (-9, 2, 6, [(0, 0, 0), (1, 0, 1), (0, 1, 0), (-1, 0, -1)]),
        (5, 2, -6, [(0, 0, 0), (1, 0, 0), (0, 1, 0), (1, 1, 0)]),
        (11, 2, -1, [(0, 0, 0), (0, 0, 1), (0, 1, 0), (0, 0, -1)]),
        (-6, 2, 8, [(0, 0, 0), (1, 0, 0), (0, 1, 0)]),
        (4, 2, 8, [(0, 0, 0), (1, 0, 0), (0, 1, 0)]),
    ]
    for cx, cy, cz, offs in eave_clusters:
        _place_foliage_cluster(world, cx, cy, cz, offs)

    # 2. Warm hanging lanterns suspended asymmetrically under the vaulted arches (from 953de2 & 49a688)
    hanging_lanterns = [
        (-5, 13, 4, 2),
        (3, 13, -2, 2),
        (2, 13, 5, 3),
        (-4, 13, -1, 2),
    ]
    for lx, top_y, lz, drop in hanging_lanterns:
        for i in range(drop):
            y = top_y - i
            if world.get(lx, y, lz) is None:
                world.set(lx, y, lz, "chain", ZONE)
        ly = top_y - drop
        if world.get(lx, ly, lz) is None:
            world.set(lx, ly, lz, "lantern[hanging=true]", ZONE)

    # 3. Lily pads floating on the sunken glowing pool (from 49a688)
    for px, pz in [(8, -1), (9, 0), (7, 2), (10, 1), (8, 6)]:
        if world.get(px, 1, pz) == "water" and world.get(px, 2, pz) is None:
            world.set(px, 2, pz, "lily_pad", ZONE)

    # 4. Scholarly reading lecterns & warm candles around the spacious perimeter
    if world.get(3, 2, 6) is None and world.get(3, 1, 6) not in (None, "water"):
        world.set(3, 2, 6, "lectern[facing=north]", ZONE)
    if world.get(-6, 2, 4) is None and world.get(-6, 1, 4) not in (None, "water"):
        world.set(-6, 2, 4, "lectern[facing=east]", ZONE)
    if world.get(4, 2, -4) is None and world.get(4, 1, -4) not in (None, "water"):
        world.set(4, 2, -4, "lectern[facing=south]", ZONE)

    for cx, cz in [(-5, 6), (2, 7), (4, 1), (-6, -1)]:
        if world.get(cx, 2, cz) is None and world.get(cx, 1, cz) not in (None, "water"):
            world.set(cx, 2, cz, "purple_candle[candles=3,lit=true]", ZONE)
