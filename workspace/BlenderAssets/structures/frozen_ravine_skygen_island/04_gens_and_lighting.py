"""Section 04: Staggered Asymmetric Skygen Pedestals & Ice-Themed Lantern Posts.

- 2 staggered asymmetric Skygen beacon pedestals (one on the West plaza, one on the East grove),
  each with 0.5-block auto-step quartz_slab rims, blue_ice/sea_lantern framing, and guaranteed open sky shafts.
- Slim ice-themed lantern posts lining both banks of the central ravine and plaza paths.
"""
from __future__ import annotations

from voxel_core import VoxelWorld

ZONE = "04_Gens_Lighting"


def _build_gen_pedestal(world: VoxelWorld, gx: int, gz: int) -> None:
    """3x3 asymmetric-friendly Skygen beacon pedestal with 0.5-block step-up rim and open sky shaft."""
    y_ground = world.top_solid_y(gx, gz, max_y=2)
    if y_ground is None:
        y_ground = 0
    y0 = y_ground  # Base flush at y=0, pedestal top at y=1

    # Ensure solid 5x5 support underneath at y0
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            if abs(dx) == 2 and abs(dz) == 2:
                continue
            if world.get(gx + dx, y0, gz + dz) is None:
                world.set(gx + dx, y0, gz + dz, "packed_ice", ZONE)

    # Clear vertical sky shaft directly above the beacon (3x3 clear air up to sky)
    world.clear_box(gx - 1, y0 + 1, gz - 1, gx + 1, world.bounds_y[1], gz + 1)

    # 3x3 framed pedestal at y0 + 1
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            if dx == 0 and dz == 0:
                world.set(gx, y0, gz, "sea_lantern", ZONE)
                world.set(gx, y0 + 1, gz, "beacon", ZONE)
            elif abs(dx) == 1 and abs(dz) == 1:
                world.set(gx + dx, y0 + 1, gz + dz, "blue_ice", ZONE)
            else:
                world.slab(gx + dx, y0 + 1, gz + dz, "quartz", "bottom", ZONE)

    # Subtle icy accent slabs on cardinal outer edges
    for dx, dz in ((2, 0), (-2, 0), (0, 2), (0, -2)):
        if world.get(gx + dx, y0 + 1, gz + dz) is None:
            world.slab(gx + dx, y0 + 1, gz + dz, "prismarine_brick", "bottom", ZONE, overwrite=False)


def _build_lantern_post(world: VoxelWorld, lx: int, lz: int) -> None:
    """Tall slim frost lantern post matching the pathway lamps in the last reference image."""
    y_ground = world.top_solid_y(lx, lz, max_y=3)
    if y_ground is None:
        return
    y = y_ground + 1
    # Skip if occupied
    if world.get(lx, y, lz) is not None:
        return
    world.set(lx, y, lz, "prismarine_wall", ZONE)
    world.set(lx, y + 1, lz, "spruce_fence", ZONE)
    world.set(lx, y + 2, lz, "spruce_fence", ZONE)
    world.set(lx, y + 3, lz, "sea_lantern", ZONE)
    world.slab(lx, y + 4, lz, "quartz", "bottom", ZONE)


def build(world: VoxelWorld) -> None:
    # 1. Two staggered asymmetric Skygen pedestals (1 West side, 1 East side of the ravine)
    _build_gen_pedestal(world, gx=-9, gz=11)   # SW Plaza Gen
    _build_gen_pedestal(world, gx=9, gz=-1)    # East Grove Gen

    # 2. Pathway & ravine-bank lantern posts
    lantern_spots = [
        (-6, 3),    # West bank near Gazebo
        (-5, -4),   # West bank near Citadel stairs
        (6, -5),    # East bank north
        (7, 4),     # East bank south
        (3, 10),    # South-East ravine bank
        (-13, 8),   # West plaza outer accent
    ]
    for lx, lz in lantern_spots:
        _build_lantern_post(world, lx, lz)
