"""Section 04: Four ruined Ancient City perimeter pillars & 6-connected fossil bone ribs."""
from __future__ import annotations

from typing import List, Tuple

from voxel_core import VoxelWorld

ZONE = "04_Ruined_Pillars_And_Ribs"


def _build_ruined_pillar(
    world: VoxelWorld, x: int, z: int, height: int,
    cap_style: str = "lantern", broken_side: str = "east"
) -> None:
    """Multi-plane stepped Ancient City pillar anchored from y=2 up to height."""
    # Ensure solid ground support below center
    if world.get(x, 1, z) is None:
        world.set(x, 0, z, "cobbled_deepslate", ZONE)
        world.set(x, 1, z, "deepslate_bricks", ZONE)

    # Stepped plinth stairs on cardinal sides (only if grounded on y=1)
    card_stairs = [
        (1, 0, "west"),
        (-1, 0, "east"),
        (0, 1, "north"),
        (0, -1, "south"),
    ]
    for dx, dz, facing in card_stairs:
        px, pz = x + dx, z + dz
        if world.get(px, 1, pz) is not None and world.get(px, 2, pz) is None:
            world.stair(px, 2, pz, "polished_deepslate", facing, "bottom", ZONE)

    # Shaft from y=2 to height
    for y in range(2, height + 1):
        if y == 2:
            blk = "chiseled_deepslate"
        elif y == height and cap_style != "broken":
            blk = "polished_deepslate"
        elif y == height - 1:
            blk = "chiseled_deepslate"
        elif y % 2 == 0:
            blk = "deepslate_bricks"
        else:
            blk = "cracked_deepslate_bricks"
        world.set(x, y, z, blk, ZONE)

    # Flared capital / ruined crown details
    if cap_style == "campfire":
        world.campfire(x, height + 1, z, soul=True, lit=True, zone=ZONE)
        # Bracket trim stairs below the top band
        for dx, dz, facing in card_stairs:
            px, pz = x + dx, z + dz
            if abs(dx) + abs(dz) == 1 and world.get(px, height - 1, pz) is None:
                world.stair(px, height - 1, pz, "deepslate_brick", facing, "top", ZONE)
    elif cap_style == "lantern":
        world.lantern(x, height + 1, z, soul=True, hanging=False, zone=ZONE)
        # Single asymmetric corbel tooth
        offset = (1, 0, "west") if broken_side == "east" else (-1, 0, "east")
        world.stair(x + offset[0], height, z + offset[1], "polished_deepslate", offset[2], "top", ZONE)
    elif cap_style == "sculk":
        world.set(x, height + 1, z, "sculk", ZONE)
        offset = (1, 0, "west") if broken_side == "east" else (-1, 0, "east")
        world.stair(x + offset[0], height, z + offset[1], "cracked_deepslate_brick", offset[2], "bottom", ZONE)
    else:
        world.slab(x, height + 1, z, "deepslate_tile", "bottom", ZONE)
        offset = (-1, 0) if broken_side == "west" else (1, 0)
        world.set(x + offset[0], height, z + offset[1], "cracked_deepslate_bricks", ZONE)
        world.slab(x + offset[0], height + 1, z + offset[1], "deepslate_tile", "bottom", ZONE)


def _draw_6conn_bone_curve(world: VoxelWorld, pts: List[Tuple[int, int, int]]) -> None:
    """Places bone_block segments with strict 6-way face adjacency (zero diagonal gaps)."""
    for i, p in enumerate(pts):
        if i == 0:
            # Grounded calcite root collar
            x, y, z = p
            world.set(x, y, z, "calcite", ZONE)
            continue
        px, py, pz = pts[i - 1]
        cx, cy, cz = p
        # Step orthogonally along Y, then X, then Z so every transition shares a full face
        while py != cy:
            py += 1 if cy > py else -1
            world.bone(px, py, pz, axis="y", zone=ZONE)
        while px != cx:
            px += 1 if cx > px else -1
            world.bone(px, py, pz, axis="x", zone=ZONE)
        while pz != cz:
            pz += 1 if cz > pz else -1
            world.bone(px, py, pz, axis="z", zone=ZONE)


def build(world: VoxelWorld) -> None:
    # ------------------------------------------------------------------
    # 4 Weathered Ancient City Perimeter Pillars (varied ruined heights)
    # ------------------------------------------------------------------
    _build_ruined_pillar(world, -8, -5, height=8, cap_style="campfire", broken_side="east")
    _build_ruined_pillar(world, 7, -5, height=6, cap_style="lantern", broken_side="west")
    _build_ruined_pillar(world, -8, 5, height=6, cap_style="lantern", broken_side="east")
    _build_ruined_pillar(world, 7, 5, height=5, cap_style="sculk", broken_side="west")

    # ------------------------------------------------------------------
    # Ancient Fossil Bone Ribs (6-connected, strictly outside gen rings)
    # ------------------------------------------------------------------
    # West Rim Ribs (x <= -8 below y=6; sweeping curved ribcage arching overhead at y=7)
    _draw_6conn_bone_curve(world, [
        (-10, 2, -1),
        (-10, 3, -1),
        (-9, 4, -1),
        (-9, 5, -1),
        (-8, 6, -1),
        (-7, 7, -1),
    ])
    _draw_6conn_bone_curve(world, [
        (-10, 2, 2),
        (-9, 3, 2),
        (-9, 4, 2),
        (-8, 5, 2),
    ])
    _draw_6conn_bone_curve(world, [
        (-9, 2, -3),
        (-9, 3, -3),
        (-8, 4, -3),
        (-8, 5, -3),
        (-7, 6, -3),
    ])

    # East Rim Ribs (shorter jagged sweeping silhouette, x >= 7 below y=6)
    _draw_6conn_bone_curve(world, [
        (9, 2, -2),
        (9, 3, -2),
        (8, 4, -2),
        (7, 5, -2),
    ])
    _draw_6conn_bone_curve(world, [
        (9, 2, 0),
        (8, 3, 0),
        (8, 4, 0),
    ])
    _draw_6conn_bone_curve(world, [
        (9, 2, -4),
        (8, 3, -4),
        (8, 4, -4),
        (7, 5, -4),
    ])

    # Rear North Bone Spine Stubs kept low & angled outside the portal sightline
    _draw_6conn_bone_curve(world, [
        (-3, 2, -10),
        (-3, 3, -10),
        (-4, 4, -9),
    ])
    _draw_6conn_bone_curve(world, [
        (2, 2, -10),
        (2, 3, -10),
        (3, 4, -9),
    ])
    # Subtle rear fossil root ridge linking the two rear buttress sides along z=-10
    for rx in (-2, -1, 0, 1):
        if world.get(rx, 1, -10) is not None:
            world.set(rx, 2, -10, "calcite" if rx in (-2, 1) else "sculk", ZONE)
