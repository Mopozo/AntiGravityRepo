"""Section 06: Final PvP arena clearances, plant/vine support verification & zero-orphan hygiene pass."""
from __future__ import annotations

from collections import deque
from typing import Set, Tuple

from voxel_core import (
    GEN_EAST_CENTER,
    GEN_WEST_CENTER,
    VoxelWorld,
    base_block_name,
    dist_from_center,
    in_gen_pedestal,
    is_spawn_landing,
    is_trail,
    parse_props,
)

ZONE = "06_Final_Clearance"

_GROUND_SUPPORTED = {
    "short_grass", "tall_grass", "fern", "large_fern",
    "lily_of_the_valley", "allium", "poppy", "dandelion", "cornflower", "blue_orchid",
    "red_mushroom", "brown_mushroom", "sweet_berry_bush",
    "azalea", "flowering_azalea", "moss_carpet",
}

_PASS_THROUGH_GROUND = {
    "short_grass", "fern", "lily_of_the_valley", "allium",
    "poppy", "dandelion", "cornflower", "blue_orchid",
    "red_mushroom", "brown_mushroom", "moss_carpet",
}


def build(world: VoxelWorld) -> None:
    # 1. Guarantee wide-open South arrival pad & generous headroom (y=2..6)
    for z in range(7, 10):
        for x in range(-3, 3):
            if is_spawn_landing(x, z):
                for y in range(2, 7):
                    world.clear(x, y, z)

    # 2. Guarantee clear walking headroom (y=2..5) along the asymmetric woodland trail
    for z in range(-3, 10):
        for x in range(-6, 6):
            if is_trail(x, z) and not in_gen_pedestal(x, z):
                for y in range(2, 6):
                    world.clear(x, y, z)

    # 3. Guarantee clear walking ring (y=2..6) & open sky above both staggered gen pedestals (y=3..18)
    for gx, gy, gz in (GEN_WEST_CENTER, GEN_EAST_CENTER):
        for dz in range(-2, 3):
            for dx in range(-2, 3):
                if abs(dx) <= 1 and abs(dz) <= 1:
                    for y in range(gy + 1, 19):
                        world.clear(gx + dx, y, gz + dz)
                else:
                    for y in range(gy, gy + 5):
                        world.clear(gx + dx, y, gz + dz)

    # 4. Guarantee unobstructed vertical PvP headroom (y=2..6) across the open central arena (r <= 6.5)
    for z in range(-7, 9):
        for x in range(-8, 8):
            if dist_from_center(x, z) <= 6.5 and not in_gen_pedestal(x, z):
                for y in range(2, 7):
                    b = world.get(x, y, z)
                    if b is None:
                        continue
                    bn = base_block_name(b)
                    # Keep gentle zero-collision ground foliage at y=2 only; clear any stray solid blocks/low leaves
                    if y == 2 and bn in _PASS_THROUGH_GROUND:
                        continue
                    world.clear(x, y, z)

    # 5. Verify 2-tall plant pairs (large_fern / tall_grass) and remove broken halves
    for (x, y, z), (b, _) in list(world.cells.items()):
        bn = base_block_name(b)
        if bn in ("large_fern", "tall_grass"):
            props = parse_props(b)
            half = props.get("half")
            if half == "lower":
                up = world.get(x, y + 1, z)
                if not up or base_block_name(up) != bn or parse_props(up).get("half") != "upper":
                    world.clear(x, y, z)
            elif half == "upper":
                lo = world.get(x, y - 1, z)
                if not lo or base_block_name(lo) != bn or parse_props(lo).get("half") != "lower":
                    world.clear(x, y, z)

    # 6. Verify ground-supported flora & hanging/standing lanterns & face-attached vines
    for (x, y, z), (b, _) in list(world.cells.items()):
        bn = base_block_name(b)
        props = parse_props(b)
        if bn in _GROUND_SUPPORTED:
            if bn in ("large_fern", "tall_grass") and props.get("half") == "upper":
                continue
            if not world.is_full_opaque(x, y - 1, z):
                world.clear(x, y, z)
                if bn in ("large_fern", "tall_grass"):
                    world.clear(x, y + 1, z)
        elif bn == "lantern":
            if props.get("hanging") == "true":
                if not world.is_full_opaque(x, y + 1, z):
                    world.clear(x, y, z)
            else:
                if not world.is_full_opaque(x, y - 1, z):
                    world.clear(x, y, z)
        elif bn == "vine":
            face_offsets = {"north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0)}
            valid = any(
                props.get(fn) == "true" and world.is_full_opaque(x + dx, y + dy, z + dz)
                for fn, (dx, dy, dz) in face_offsets.items()
            )
            if not valid:
                world.clear(x, y, z)

    # 7. Prune any 6-connected orphan voxels disconnected from y=0
    seeds = [p for p in world.cells if p[1] == 0]
    visited: Set[Tuple[int, int, int]] = set(seeds)
    q = deque(seeds)
    dirs_6 = ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1))
    while q:
        cx, cy, cz = q.popleft()
        for dx, dy, dz in dirs_6:
            np = (cx + dx, cy + dy, cz + dz)
            if np in world.cells and np not in visited:
                visited.add(np)
                q.append(np)
    for pos in list(world.cells.keys()):
        if pos not in visited:
            world.clear(*pos)
