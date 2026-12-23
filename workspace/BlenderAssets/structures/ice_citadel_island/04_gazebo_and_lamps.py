"""04_Gazebo_And_Lamps — Front-left open-sided Ice Gazebo shrine and 5 crisp glowing
turquoise-ice lamp posts lining the West and East ravine paths, matching the image.
"""
from __future__ import annotations

from voxel_core import VoxelWorld

ZONE = "04_Gazebo_And_Lamps"


def _ground_y(world: VoxelWorld, x: int, z: int) -> int:
    for y in range(6, -6, -1):
        if world.get(x, y, z) is not None:
            return y
    return 1


def _build_ice_gazebo(world: VoxelWorld, cx: int, cz: int) -> None:
    """Small open-sided 5x5 Gothic ice gazebo/shrine on the front-left terrace."""
    gy = _ground_y(world, cx, cz)

    # 5x5 stepped ice & snow base platform anchored solidly to ground
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            x, z = cx + dx, cz + dz
            local_gy = _ground_y(world, x, z)
            for y in range(local_gy, gy + 1):
                world.set(x, y, z, "snow_block", ZONE)
            blk = "packed_ice" if (abs(dx) == 2 or abs(dz) == 2) else "blue_ice"
            world.set(x, gy + 1, z, blk, ZONE)

    # 4 corner pillars (y = gy+2 .. gy+4)
    for dx in (-2, 2):
        for dz in (-2, 2):
            world.set(cx + dx, gy + 2, cz + dz, "blue_ice", ZONE)
            world.set(cx + dx, gy + 3, cz + dz, "packed_ice", ZONE)
            world.set(cx + dx, gy + 4, cz + dz, "blue_ice", ZONE)

    # Upper arched lintel frame (y = gy+5)
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            if abs(dx) == 2 or abs(dz) == 2:
                blk = "packed_ice" if (dx + dz) % 2 == 0 else "blue_ice"
                world.set(cx + dx, gy + 5, cz + dz, blk, ZONE)

    # Peaked snow-trimmed pyramid roof (y = gy+6 .. gy+8)
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            if abs(dx) == 2 and abs(dz) == 2:
                world.slab(cx + dx, gy + 6, cz + dz, "quartz", "bottom", ZONE)
            elif abs(dx) == 2 or abs(dz) == 2:
                world.set(cx + dx, gy + 6, cz + dz, "snow_block", ZONE)
            else:
                world.set(cx + dx, gy + 6, cz + dz, "packed_ice", ZONE)

    for dx in range(-1, 2):
        for dz in range(-1, 2):
            world.set(cx + dx, gy + 7, cz + dz, "snow_block" if (dx == 0 or dz == 0) else "packed_ice", ZONE)
    world.set(cx, gy + 8, cz, "blue_ice", ZONE)
    world.slab(cx, gy + 9, cz, "quartz", "bottom", ZONE)


def _build_lamp_post(world: VoxelWorld, x: int, z: int) -> None:
    """Tall slim ice-path lamp post matching the glowing turquoise-white streetlamps in the image."""
    gy = _ground_y(world, x, z)
    # Wall base -> fence shaft -> glowing sea_lantern head -> quartz slab cap
    # (Vertical stack only: no horizontal fence-to-wall disconnect)
    world.wall(x, gy + 1, z, "prismarine", ZONE)
    world.set(x, gy + 2, z, "minecraft:warped_fence", ZONE)
    world.set(x, gy + 3, z, "minecraft:warped_fence", ZONE)
    world.set(x, gy + 4, z, "sea_lantern", ZONE)
    world.slab(x, gy + 5, z, "quartz", "bottom", ZONE)
    # Framing trapdoors around the glowing lantern head on E/W or N/S
    world.trapdoor(x + 1, gy + 4, z, "warped", "east", "bottom", True, ZONE, overwrite=False)
    world.trapdoor(x - 1, gy + 4, z, "warped", "west", "bottom", True, ZONE, overwrite=False)


def build(world: VoxelWorld) -> None:
    # Front-left Ice Gazebo (between the left spikes and the ravine path)
    _build_ice_gazebo(world, cx=-14, cz=7)

    # Path Lamp Posts along West and East ravine banks
    lamp_positions = [
        (-10, 4),   # Front-left next to gazebo
        (-10, -3),  # Mid-west near castle stairs
        (9, -5),    # Back-east near tall frost tree
        (10, 2),    # Mid-east along ravine bank
        (12, 9),    # Front-east approaching front lip
    ]
    for lx, lz in lamp_positions:
        _build_lamp_post(world, lx, lz)
