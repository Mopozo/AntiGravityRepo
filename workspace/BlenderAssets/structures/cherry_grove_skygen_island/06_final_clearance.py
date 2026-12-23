"""Section 06: Final PvP arena clearances, beacon sky-columns, plant support & 6-connected hygiene."""
from __future__ import annotations

from collections import deque
from typing import Set, Tuple

from voxel_core import (
    GEN_CENTERS,
    LAMP_SPOTS,
    SWING_BRANCH_Y,
    SWING_SPOTS,
    VoxelWorld,
    base_block_name,
    dist_from_center,
    parse_props,
)

ZONE = "06_Final_Clearance"


def _prune_orphans(world: VoxelWorld) -> int:
    """Removes any accidental floating leaf/block disconnected from y=0."""
    seeds = [p for p in world.cells if p[1] == 0]
    visited: Set[Tuple[int, int, int]] = set(seeds)
    q = deque(seeds)
    while q:
        cx, cy, cz = q.popleft()
        for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            np = (cx + dx, cy + dy, cz + dz)
            if np in world.cells and np not in visited:
                visited.add(np)
                q.append(np)
    orphans = [p for p in world.cells if p not in visited]
    for p in orphans:
        world.cells.pop(p, None)
    return len(orphans)


def build(world: VoxelWorld) -> None:
    """Enforces open PvP ring headroom, beacon sky shafts, and clean plant/lantern supports."""
    # 1. Keep gen pedestal sky-columns and step-up rings open
    for gx, gy, gz in GEN_CENTERS:
        for y in range(gy + 1, gy + 5):
            for dz in range(-1, 2):
                for dx in range(-1, 2):
                    world.clear(gx + dx, y, gz + dz)
        for y in range(gy + 1, 25):
            world.clear(gx, y, gz)

    # 2. Keep PvP ring headroom (y=3..6) clear away from trunk, swing, bench, lamps, and far-rim peonies
    lamp_cols = {(lx, lz) for lx, lz, _, _ in LAMP_SPOTS} | {(lx + dx, lz + dz) for lx, lz, dx, dz in LAMP_SPOTS}
    swing_cols = set(SWING_SPOTS) | {(8, 5)}
    for (x, y, z) in list(world.cells.keys()):
        if y in (3, 4, 5, 6):
            d = dist_from_center(x, z)
            if d > 2.6 and (x, z) not in lamp_cols and (x, z) not in swing_cols:
                blk = base_block_name(world.cells[(x, y, z)][0])
                if blk == "cherry_leaves" or (blk not in ("peony", "potted_pink_tulip") and y <= 5):
                    world.clear(x, y, z)

    # 3. Verify peony lower/upper pairing
    for (x, y, z), (b, zone) in list(world.cells.items()):
        if base_block_name(b) == "peony":
            props = parse_props(b)
            if props.get("half") == "lower" and base_block_name(world.get(x, y + 1, z) or "") != "peony":
                world.clear(x, y, z)
            elif props.get("half") == "upper" and base_block_name(world.get(x, y - 1, z) or "") != "peony":
                world.clear(x, y, z)

    # 4. Verify swing chains remain strictly intact
    for sx, sz in SWING_SPOTS:
        for y in range(3, SWING_BRANCH_Y):
            world.set(sx, y, sz, "minecraft:chain[axis=y]", "04_Side_Decorations")

    # 5. Prune any 6-connected leaf/twig orphans if sky-clearing detached a tip
    _prune_orphans(world)
