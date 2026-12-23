"""Section 01: Flat-bottom (y=0) sculpted ~20x20 Dark Oak Woodland island terrain & organic forest trail."""
from __future__ import annotations

import math

from voxel_core import (
    TRUNK_CENTERS,
    TRUNK_HERO,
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

ZONE = "01_Terrain_Woodland"


def _pick_base_block(x: int, z: int, edge_gap: float) -> str:
    """Stratified rocky underside at y=0 (mossy cobble/andesite/tuff on rim, solid stone core)."""
    n = fbm_2d(x * 0.35, z * 0.35, 2, seed=11)
    h = hash2(x, z, 23)
    if edge_gap < 1.8:
        if n > 0.62:
            return "mossy_cobblestone"
        if h > 0.72:
            return "tuff"
        if h > 0.42:
            return "andesite"
        return "cobblestone"
    if n > 0.70:
        return "andesite"
    return "stone"


def _pick_subsurface_block(x: int, z: int, edge_gap: float) -> str:
    """Rich woodland earth/root layer below raised y=2..3 berms."""
    h = hash2(x, z, 37)
    if edge_gap < 1.6 and h > 0.74:
        return "mossy_cobblestone"
    if h > 0.66:
        return "rooted_dirt"
    if h > 0.36:
        return "coarse_dirt"
    return "dirt"


def _pick_surface_block(x: int, z: int, surf_y: int) -> str:
    """Organic forest floor: grass glade, podzol canopy shade, moss banks, and worn dirt trail."""
    if is_trail(x, z) and not in_gen_pedestal(x, z):
        h = hash2(x, z, 53)
        n = fbm_2d(x * 0.45, z * 0.45, 2, seed=59)
        if is_spawn_landing(x, z) and z >= 8 and x in (-1, 0):
            return "dirt_path"
        if h > 0.89:
            return "mossy_cobblestone"
        if h > 0.77 or n < 0.32:
            return "coarse_dirt"
        if h > 0.68:
            return "rooted_dirt"
        return "dirt_path"

    # Proximity to dark oak trunks creates natural rich podzol + rooted dirt + moss forest litter
    min_trunk_d = min(math.hypot(x - tx, z - tz) for tx, tz in TRUNK_CENTERS)
    n_moss = fbm_2d(x * 0.28, z * 0.28, 3, seed=67)
    n_podz = fbm_2d(x * 0.32, z * 0.32, 2, seed=83)
    h = hash2(x, z, 101)

    if surf_y >= 2 or min_trunk_d <= 2.6:
        if n_moss > 0.60:
            return "moss_block"
        if h > 0.72:
            return "rooted_dirt"
        if h > 0.52:
            return "coarse_dirt"
        return "podzol"

    if min_trunk_d <= 4.8 or z <= -6:
        if n_moss > 0.56:
            return "moss_block"
        if n_podz > 0.46:
            return "podzol"
        if h > 0.80:
            return "rooted_dirt"
        return "grass_block"

    # Open sunlit PvP glade: rich grass_block dappled with organic moss patches
    if n_moss > 0.62:
        return "moss_block"
    if n_moss < 0.25 and h > 0.78:
        return "coarse_dirt"
    return "grass_block"


def build(world: VoxelWorld) -> None:
    """Builds the watertight flat-bottom (y=0) woodland island base and gentle elevation tiers."""
    for z in range(-12, 12):
        for x in range(-12, 12):
            if not in_island_footprint(x, z):
                continue
            r_edge = island_edge_radius(x, z)
            edge_gap = r_edge - dist_from_center(x, z)
            surf_y = terrain_surface_y(x, z)

            # Layer y = 0: watertight flat underside
            world.set(x, 0, z, _pick_base_block(x, z, edge_gap), ZONE)

            # Intermediate subsurface strata for raised mounds/berms
            for y in range(1, surf_y):
                world.set(x, y, z, _pick_subsurface_block(x, z, edge_gap), ZONE)

            # Top surface block
            world.set(x, surf_y, z, _pick_surface_block(x, z, surf_y), ZONE)

    # Guarantee rich mossy podzol directly beneath the Hero Oak root crown at y=2
    hx, hz = int(round(TRUNK_HERO[0])), int(round(TRUNK_HERO[1]))
    for dz in (-1, 0):
        for dx in (-1, 0):
            if in_island_footprint(hx + dx, hz + dz):
                world.set(hx + dx, 2, hz + dz, "podzol", ZONE)
