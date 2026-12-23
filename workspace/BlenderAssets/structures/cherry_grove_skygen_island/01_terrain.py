"""Section 01: Flat-bottom (y=0) sculpted 20-block diameter Cherry Grove island terrain & garden path."""
from __future__ import annotations

import math

from voxel_core import (
    ISLAND_CX,
    ISLAND_CZ,
    VoxelWorld,
    dist_from_center,
    fbm_2d,
    hash2,
    in_gen_pedestal,
    in_island_footprint,
    is_spawn_landing,
    is_trail,
    island_edge_radius,
    terrain_surface_y,
)

ZONE = "01_Terrain_CherryGrove"


def _pick_base_block(x: int, z: int, edge_gap: float) -> str:
    """Stratified stone/calcite/diorite underside at y=0."""
    n = fbm_2d(x * 0.34, z * 0.34, 2, seed=17)
    h = hash2(x, z, 29)
    if edge_gap < 1.8:
        if n > 0.64:
            return "mossy_cobblestone"
        if h > 0.72:
            return "diorite"
        if h > 0.44:
            return "andesite"
        return "cobblestone"
    if n > 0.72:
        return "andesite"
    return "stone"


def _pick_subsurface_block(x: int, z: int) -> str:
    """Earth and root strata under the central cherry tree root collar."""
    h = hash2(x, z, 41)
    if h > 0.52:
        return "rooted_dirt"
    if h > 0.24:
        return "coarse_dirt"
    return "dirt"


def _pick_surface_block(x: int, z: int, surf_y: int) -> str:
    """Lush cherry-grove meadow with subtle curved dirt/calcite/cherry stepping path."""
    if is_trail(x, z) and not in_gen_pedestal(x, z):
        h = hash2(x, z, 61)
        n = fbm_2d(x * 0.48, z * 0.48, 2, seed=67)
        if is_spawn_landing(x, z) and z >= 8 and x in (-1, 0):
            return "dirt_path"
        if h > 0.90:
            return "calcite"
        if h > 0.80:
            return "cherry_planks"
        if n < 0.30:
            return "coarse_dirt"
        return "dirt_path"

    d_trunk = dist_from_center(x, z)
    n_moss = fbm_2d(x * 0.30, z * 0.30, 3, seed=73)
    h = hash2(x, z, 97)

    if surf_y >= 2 or d_trunk <= 2.9:
        if n_moss > 0.52 or h > 0.68:
            return "moss_block"
        if h > 0.46:
            return "rooted_dirt"
        return "grass_block"

    if n_moss > 0.64:
        return "moss_block"
    if n_moss < 0.22 and h > 0.82:
        return "coarse_dirt"
    return "grass_block"


def build(world: VoxelWorld) -> None:
    """Builds the watertight flat-bottom (y=0) 20-block diameter cherry grove island."""
    for z in range(-11, 11):
        for x in range(-11, 11):
            if not in_island_footprint(x, z):
                continue
            r_edge = island_edge_radius(x, z)
            edge_gap = r_edge - dist_from_center(x, z)
            surf_y = terrain_surface_y(x, z)

            # Layer y = 0: watertight flat underside
            world.set(x, 0, z, _pick_base_block(x, z, edge_gap), ZONE)

            # Subsurface earth below root collar
            for y in range(1, surf_y):
                world.set(x, y, z, _pick_subsurface_block(x, z), ZONE)

            # Top ground block
            world.set(x, surf_y, z, _pick_surface_block(x, z, surf_y), ZONE)

    # Guarantee cozy mossy collar around central trunk anchor at (-0.5, -0.5)
    for z in range(-2, 2):
        for x in range(-2, 2):
            d = math.hypot(x - ISLAND_CX, z - ISLAND_CZ)
            if d <= 1.55:
                world.set(x, 1, z, "rooted_dirt", ZONE)
                world.set(x, 2, z, "moss_block" if (x + z) % 2 == 0 else "grass_block", ZONE)
            elif d <= 2.25:
                world.set(x, 1, z, "rooted_dirt" if (x + z) % 2 == 0 else "moss_block", ZONE)
