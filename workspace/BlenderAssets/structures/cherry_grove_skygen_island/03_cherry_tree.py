"""Section 03: Natural centerpiece Cherry Blossom Tree (3-4 block trunk diameter, high vaulted sweeping boughs)."""
from __future__ import annotations

import math
from typing import Dict, List, Sequence, Tuple

from voxel_core import (
    GEN_CENTERS,
    ISLAND_CX,
    ISLAND_CZ,
    SWING_BRANCH_Y,
    SWING_SPOTS,
    VoxelWorld,
    fbm_2d,
    format_blockstate,
    hash2,
)

ZONE = "03_Hero_Cherry_Tree"


def _set_wood(world: VoxelWorld, x: int, y: int, z: int, bark_all_around: bool = True) -> None:
    blk = "cherry_wood" if bark_all_around else format_blockstate("cherry_log", {"axis": "y"})
    world.set(x, y, z, blk, ZONE)


def _draw_thick_6conn_bough(
    world: VoxelWorld,
    pts: Sequence[Tuple[int, int, int]],
    thick_until_idx: int = 1,
) -> List[Tuple[int, int, int]]:
    """Draws a strictly 6-connected cherry_wood bough and returns all centerline voxels."""
    path: List[Tuple[int, int, int]] = []
    for i, p in enumerate(pts):
        if i == 0:
            path.append(p)
            _set_wood(world, *p, bark_all_around=True)
            continue
        px, py, pz = pts[i - 1]
        cx, cy, cz = p
        while py != cy:
            py += 1 if cy > py else -1
            path.append((px, py, pz))
            _set_wood(world, px, py, pz, bark_all_around=True)
            if i <= thick_until_idx:
                _set_wood(world, px, py - 1 if cy > py else py + 1, pz, bark_all_around=True)
        while px != cx:
            px += 1 if cx > px else -1
            path.append((px, py, pz))
            _set_wood(world, px, py, pz, bark_all_around=True)
            if i <= thick_until_idx:
                _set_wood(world, px, py + 1, pz, bark_all_around=True)
        while pz != cz:
            pz += 1 if cz > pz else -1
            path.append((px, py, pz))
            _set_wood(world, px, py, pz, bark_all_around=True)
            if i <= thick_until_idx:
                _set_wood(world, px, py + 1, pz, bark_all_around=True)
    return path


def _near_gen_column(x: int, z: int) -> bool:
    return any(x == gx and z == gz for gx, _, gz in GEN_CENTERS)


def _add_blossom_pad(
    world: VoxelWorld,
    cx: float,
    cy: float,
    cz: float,
    rx: float,
    ry: float,
    rz: float,
    seed: int,
    droop_rim: bool = True,
    min_leaf_y: int = 8,
) -> None:
    """Places an airy, layered sakura cherry_leaves cloud kept strictly high for PvP headroom."""
    min_x, max_x = math.floor(cx - rx - 1), math.ceil(cx + rx + 1)
    min_y, max_y = max(min_leaf_y, math.floor(cy - ry - 1)), math.ceil(cy + ry + 1)
    min_z, max_z = math.floor(cz - rz - 1), math.ceil(cz + rz + 1)

    placed: List[Tuple[int, int, int]] = []
    for y in range(min_y, max_y + 1):
        for z in range(min_z, max_z + 1):
            for x in range(min_x, max_x + 1):
                if _near_gen_column(x, z):
                    continue
                # Keep canopy slightly smaller than the 20-block island from above (r <= 8.5)
                if math.hypot(x - ISLAND_CX, z - ISLAND_CZ) > 8.55:
                    continue
                dx = (x - cx) / max(0.5, rx)
                dy = (y - cy) / max(0.5, ry)
                dz = (z - cz) / max(0.5, rz)
                ell = dx * dx + dy * dy + dz * dz
                n = fbm_2d(x * 0.44 + y * 0.25, z * 0.44 - y * 0.21, 2, seed=seed)
                thresh = 0.92 + (n - 0.5) * 0.34
                if ell <= thresh:
                    world.set(x, y, z, "minecraft:cherry_leaves[persistent=true]", ZONE, overwrite=False)
                    placed.append((x, y, z))

    if droop_rim:
        for x, y, z in placed:
            if y >= min_leaf_y + 1 and (x, y - 1, z) not in world.cells and not _near_gen_column(x, z):
                if (x, z) in SWING_SPOTS or (x, z) == (8, 5):
                    continue
                r_c = math.hypot(x - ISLAND_CX, z - ISLAND_CZ)
                if r_c >= 4.5 and hash2(x, z, seed + y * 13) > 0.79:
                    world.set(x, y - 1, z, "minecraft:cherry_leaves[persistent=true]", ZONE, overwrite=False)


def _build_trunk_and_roots(world: VoxelWorld) -> None:
    """Flared 4-block root base tapering smoothly into an organically curved 3-block cherry trunk."""
    for z in range(-2, 2):
        for x in range(-2, 2):
            world.set(x, 1, z, "cherry_wood", ZONE)
            if abs(x - ISLAND_CX) + abs(z - ISLAND_CZ) <= 2.3:
                world.set(x, 2, z, "cherry_wood", ZONE)

    # Organic surface root buttress toes gripping the mossy collar at y=1..2
    root_toes = [
        (-3, 2, -1), (-3, 1, -1),
        (2, 2, 0),   (2, 1, 0),
        (-1, 2, 2),  (-1, 1, 2),
        (0, 2, -3),  (0, 1, -3),
        (-2, 2, 1),  (1, 2, -2),
    ]
    for rx, ry, rz in root_toes:
        world.set(rx, ry, rz, "cherry_wood", ZONE)

    # Gnarled, gently leaning S-curve 3-block diameter trunk rising cleanly from y=3 to y=8
    trunk_layers: Dict[int, Tuple[float, float, float]] = {
        3: (-0.50, -0.50, 1.56),  # ~3-4 block flared collar
        4: (-0.80, -0.80, 1.44),  # ~3 blocks wide, natural NNW bend
        5: (-0.65, -0.95, 1.36),  # ~3 blocks wide
        6: (-0.25, -0.75, 1.30),  # sweeps gently E before branching
        7: (-0.15, -0.55, 1.24),  # natural fork crown
        8: (-0.25, -0.50, 0.96),  # upper heartwood core
    }
    for y, (cx, cz, rad) in trunk_layers.items():
        for z in range(-3, 3):
            for x in range(-3, 3):
                d = math.hypot(x - cx, z - cz)
                if d <= rad:
                    is_inner = d <= rad - 0.65
                    _set_wood(world, x, y, z, bark_all_around=not is_inner)


def build(world: VoxelWorld) -> None:
    """Builds the hero cherry tree: 3-4 block trunk base, tucked sweeping boughs, and layered canopy."""
    _build_trunk_and_roots(world)

    # 8 sweeping natural boughs (tips tucked inside blossom cloud cores so bark never pokes through tops)
    boughs = [
        # 1. SW primary bough
        [(-1, 7, 0), (-3, 9, 1), (-5, 11, 3)],
        # 2. WNW primary bough
        [(-1, 7, -1), (-3, 9, -2), (-5, 11, -2)],
        # 3. NNW high bough
        [(-1, 7, -1), (-2, 10, -3), (-3, 12, -5)],
        # 4. NE primary bough
        [(0, 7, -1), (2, 9, -3), (4, 11, -4)],
        # 5. East mid bough
        [(0, 8, -1), (3, 10, -1), (5, 11, -1)],
        # 6. ESE Swing Bough — clean bare wood arch down to y=6 crossbar (6..7, 6, 4) & lantern tip (8, 7, 5)
        [(0, 7, 0), (2, 8, 1), (4, 8, 3), (5, 7, 4), (6, SWING_BRANCH_Y, 4), (7, SWING_BRANCH_Y, 4), (8, 7, 5)],
        # 7. South bough
        [(0, 8, 0), (1, 10, 2), (1, 12, 5)],
        # 8. Central upper crown boughs
        [(0, 8, -1), (-1, 11, 0), (-1, 14, 1), (1, 15, 0)],
        [(0, 9, -1), (1, 12, -2), (1, 14, -2)],
    ]
    for idx, pts in enumerate(boughs):
        _draw_thick_6conn_bough(world, pts, thick_until_idx=1 if idx < 6 else 0)

    # Secondary twigs supporting blossom shelves cleanly from underneath
    twigs = [
        [(-5, 11, 3), (-4, 12, 5)],
        [(-5, 11, -2), (-6, 12, -4)],
        [(4, 11, -4), (3, 13, -5)],
        [(1, 12, 5), (-2, 12, 5)],
    ]
    for pts in twigs:
        _draw_thick_6conn_bough(world, pts, thick_until_idx=0)

    # Layered sakura blossom shelves (diameter ~15-17 blocks, slightly smaller than the 20-block island)
    pads = [
        # Lower/outer sakura shelf (y=9..13) — high above PvP ring (min_leaf_y=8..9)
        (-5.6, 12.0,  3.2, 3.0, 1.8, 2.8, 101, True, 8),
        (-6.2, 12.2, -2.0, 2.8, 1.8, 2.9, 103, True, 8),
        (-3.8, 13.2, -5.2, 3.1, 1.9, 2.8, 107, True, 9),
        ( 4.4, 12.5, -4.6, 3.0, 1.9, 2.8, 109, True, 9),
        ( 5.8, 11.8, -0.8, 2.8, 1.8, 2.9, 113, True, 9),
        ( 6.6, 10.6,  4.2, 2.5, 1.6, 2.4, 127, False, 9),  # hovers cleanly above swing bough (no low blob)
        ( 1.2, 12.8,  5.6, 3.1, 1.9, 2.7, 131, True, 9),
        (-2.8, 12.8,  5.2, 2.8, 1.8, 2.6, 137, True, 9),
        # Mid-crown shelf (y=13..16)
        (-3.0, 14.3,  0.6, 3.2, 1.9, 3.1, 139, True, 11),
        ( 2.8, 14.3,  1.4, 3.1, 1.9, 3.0, 149, True, 11),
        (-1.8, 15.0, -2.6, 3.0, 1.9, 2.9, 151, True, 12),
        ( 2.2, 14.8, -2.4, 3.0, 1.9, 2.9, 157, True, 12),
        # Upper apex crown (y=16..18)
        (-0.3, 16.4, -0.5, 3.3, 1.8, 3.3, 163, False, 14),
        ( 0.4, 17.4, -0.3, 2.1, 1.3, 2.1, 167, False, 15),
    ]
    for cx, cy, cz, rx, ry, rz, seed, droop, min_ly in pads:
        _add_blossom_pad(world, cx, cy, cz, rx, ry, rz, seed, droop_rim=droop, min_leaf_y=min_ly)

    # Subtle spore blossoms tucked underneath high limbs
    spore_spots = [
        (-3, 10, 2),
        (3, 10, -3),
        (-2, 11, -3),
        (4, 9, 2),
    ]
    for sx, sy, sz in spore_spots:
        if (sx, sy + 1, sz) in world.cells and (sx, sy, sz) not in world.cells:
            world.set(sx, sy, sz, "minecraft:spore_blossom", ZONE)
