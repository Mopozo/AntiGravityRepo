"""Aethelgard L-Shaped Two-Story Medieval Slate-Roof Village House Blueprint (Remodeled).

Collision-free modular grid edition:
- Clean vertical layering with unbroken continuous dark-oak girders at y=6 and y=11
- 100% connected front & side-return garden fence anchored into full stone piers
- Unobstructed centered 1x2 windows on every facade (zero pillars, braces, or roofs blocking glass)
- Clean unobstructed front doorway framed by flanking jamb pillars (no center post)
- Hall + Cross-Wing L-roof with smooth continuous ridge, matching N/S upturned horns,
  3 physically anchored dormers (front-S, rear-N, East), and corbelled chimney crown
- Furnished 2-story interior + partial attic loft over vaulted Wing B gallery

Exact block-grid design:
- 1 Blender unit = 1 Minecraft block
- Base-center origin (0, 0, 0), front faces South (+Z_mc / -Y_b)
- y=0 yard ground, y=1 ground deck, y=6 floor 2 & jetty girder, y=11 attic deck & wall plate,
  y=12..21 concave swept roof, y=22..23 gable horns & chimney crown
"""
from __future__ import annotations

import os
import sys
from typing import Any, Dict, List, Set, Tuple

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from voxel_core import (
    VoxelWorld,
    base_block_name,
    fbm_2d,
    get_block_meta,
    grad_pick,
    parse_props,
    run_six_conversion_checks,
)

# ---------------------------------------------------------------------------
# Color-Balanced Palettes (Floating Island Village Reference)
# ---------------------------------------------------------------------------

ROOF_BLOCKS = (
    "deepslate_tiles", "deepslate_tiles", "deepslate_tiles", "deepslate_tiles",
    "deepslate_bricks", "deepslate_bricks",
    "cobbled_deepslate", "polished_deepslate",
)
ROOF_STAIR_BASES = ("deepslate_tile", "deepslate_tile", "deepslate_tile", "deepslate_brick")
STONE_WALL_LOW = (
    "cobblestone", "mossy_cobblestone", "cobblestone",
    "tuff_bricks", "andesite", "stone_bricks",
)
STONE_WALL_HIGH = (
    "stone_bricks", "stone_bricks", "cracked_stone_bricks",
    "andesite", "mossy_stone_bricks", "cobblestone",
)
PLASTER_WALL = (
    "calcite", "calcite", "calcite", "calcite", "calcite",
    "smooth_sandstone", "smooth_sandstone", "white_terracotta",
)
TRIM_STONE = ("stone_bricks", "stone_bricks", "polished_andesite", "stone_bricks")
PATH_BLOCKS = ("cobblestone", "andesite", "gravel", "stone_bricks", "mossy_cobblestone")


def _pick_roof(x: int, y: int, z: int) -> str:
    return grad_pick(ROOF_BLOCKS, fbm_2d(x * 0.45 + y * 0.12, z * 0.45, octaves=2, seed=401))


def _pick_roof_stair(x: int, y: int, z: int) -> str:
    return grad_pick(ROOF_STAIR_BASES, fbm_2d(x * 0.5 + y * 0.1, z * 0.5, octaves=2, seed=407))


def _pick_stone_wall(x: int, y: int, z: int) -> str:
    n = fbm_2d(x * 0.55 + y * 0.3, z * 0.55 - y * 0.2, octaves=2, seed=101)
    return grad_pick(STONE_WALL_LOW if y <= 2 else STONE_WALL_HIGH, n)


def _pick_plaster(x: int, y: int, z: int) -> str:
    n = fbm_2d(x * 0.65 + y * 0.25, z * 0.65 + y * 0.18, octaves=2, seed=205)
    return grad_pick(PLASTER_WALL, n)


def _pick_trim(x: int, y: int, z: int) -> str:
    n = fbm_2d(x * 0.5, z * 0.5 + y * 0.3, octaves=2, seed=313)
    return grad_pick(TRIM_STONE, n)


# Concave swept roof column profile (shifted +1 above y=11 wall plate, smooth ridge).
def _roof_column_layers(d: int) -> List[Tuple[int, str]]:
    if d == 6:
        return [(11, "slab_top")]
    if d == 5:
        return [(12, "slab_bottom")]
    if d == 4:
        return [(12, "stair_in")]
    if d == 3:
        return [(12, "full_inner"), (13, "full"), (14, "stair_in")]
    if d == 2:
        return [(14, "full_inner"), (15, "full"), (16, "stair_in")]
    if d == 1:
        return [(16, "full_inner"), (17, "full"), (18, "stair_in")]
    if d == 0:
        return [(18, "full_inner"), (19, "full"), (20, "full"), (21, "slab_bottom")]
    return []


# Shared structural perimeter helpers (d=3 recessed wall, d=4 proud frame).
def _is_inside_ground_wall(x: int, z: int) -> bool:
    wing_a = (-7 <= x <= 7 and -5 <= z <= 1)
    wing_b = (1 <= x <= 7 and 1 <= z <= 5)
    if not (wing_a or wing_b):
        return False
    if z == -5 and -7 <= x <= 7:
        return True
    if x == -7 and -5 <= z <= 1:
        return True
    if x == 7 and -5 <= z <= 5:
        return True
    if z == 1 and -7 <= x <= 1:
        return True
    if x == 1 and 1 <= z <= 5:
        return True
    if z == 5 and 1 <= x <= 7:
        return True
    return False


def _frame_perimeter_coords() -> List[Tuple[int, int, str]]:
    """Every (x, z, axis) coordinate on the proud d=4 perimeter ring."""
    seen: Set[Tuple[int, int]] = set()
    out: List[Tuple[int, int, str]] = []
    segments = [
        [(x, -6, "x") for x in range(-8, 9)],
        [(x, 2, "x") for x in range(-8, 1)],
        [(x, 6, "x") for x in range(0, 9)],
        [(-8, z, "z") for z in range(-6, 3)],
        [(8, z, "z") for z in range(-6, 7)],
        [(0, z, "z") for z in range(2, 7)],
    ]
    for seg in segments:
        for x, z, axis in seg:
            if (x, z) not in seen:
                seen.add((x, z))
                out.append((x, z, axis))
    return out


# ---------------------------------------------------------------------------
# Zone 1: Ground Pad, Path, Connected Yard Fence, Hedges & Firewood Lean-to
# ---------------------------------------------------------------------------

def _place_fence_pier(w: VoxelWorld, x: int, z: int, lantern_top: bool, zone: str) -> None:
    """Full opaque stone_bricks pier base at y=1 so adjacent spruce_fence connects cleanly."""
    w.set(x, 1, z, "stone_bricks", zone)
    if lantern_top:
        w.set(x, 2, z, "stone_brick_wall", zone)
        w.lantern(x, 3, z, hanging=False, zone=zone)
    else:
        w.slab(x, 2, z, "stone_brick", stype="bottom", zone=zone)


def build_ground_and_garden(w: VoxelWorld) -> None:
    Z = "01_Ground_And_Garden"
    # Generous turf vignette pad (x=-12..12, z=-10..11) with gently clipped outer corners
    for x in range(-12, 13):
        for z in range(-10, 12):
            nx = abs(x) / 12.6
            nz = abs(z - 0.5) / 11.2
            if (nx ** 4.0 + nz ** 4.0) > 1.38:
                continue
            n = fbm_2d(x * 0.35, z * 0.35, octaves=2, seed=17)
            if n < 0.24:
                blk = "moss_block"
            elif n > 0.78:
                blk = "coarse_dirt"
            else:
                blk = "grass_block"
            w.set(x, 0, z, blk, Z)

    # Sub-base stone skirt beneath footprint so corners sit solidly on masonry
    w.fill(-8, 0, -6, 8, 0, 2, "cobblestone", Z)
    w.fill(0, 0, 2, 8, 0, 6, "cobblestone", Z)
    w.fill(-8, 0, 2, -1, 0, 5, "cobblestone", Z)

    # Continuous 3-wide stone garden path from z=11 through gateway (x=-5..-3, z=9) to porch stairs (z=6)
    for z in range(7, 12):
        for x in (-5, -4, -3):
            w.set(x, 0, z, grad_pick(PATH_BLOCKS, fbm_2d(x * 0.8, z * 0.8, seed=91)), Z)
    # Soft garden stepping stones along East walk
    for px, pz in [(9, 4), (9, 2), (9, 0), (9, -2), (9, -4)]:
        if w.get(px, 0, pz) is not None:
            w.set(px, 0, pz, "andesite", Z)

    # 100% Connected front & side-return garden fence (z=9 front, x=-10 & x=+10 side returns)
    lantern_piers = {(-10, 9), (-6, 9), (-2, 9), (10, 9)}
    slab_piers = {(-10, 6), (4, 9), (10, 6)}
    fence_coords = (
        [(-10, z) for z in (7, 8)]
        + [(x, 9) for x in (-9, -8, -7)]
        + [(x, 9) for x in (-1, 0, 1, 2, 3)]
        + [(x, 9) for x in (5, 6, 7, 8, 9)]
        + [(10, z) for z in (7, 8)]
    )
    for fx, fz in fence_coords:
        w.set(fx, 1, fz, "spruce_fence", Z)
    for px, pz in sorted(lantern_piers):
        _place_fence_pier(w, px, pz, lantern_top=True, zone=Z)
    for px, pz in sorted(slab_piers):
        _place_fence_pier(w, px, pz, lantern_top=False, zone=Z)

    # Rear firewood lean-to rack along windowless North-Center wall (x=-4..0, z=-7)
    # End posts connect South into solid stone bay pillars (-4, 1..2, -6) and (0, 1..2, -6)
    for px in (-4, 0):
        w.set(px, 1, -7, "spruce_fence", Z)
        w.set(px, 2, -7, "spruce_fence", Z)
    for lx in (-3, -2, -1):
        w.log(lx, 1, -7, "oak", axis="x", zone=Z)
        w.log(lx, 2, -7, "spruce", axis="x", zone=Z)
    for lx in range(-4, 1):
        w.stair(lx, 3, -7, "spruce", facing="south", half="bottom", zone=Z)
    w.set(1, 1, -7, "barrel", Z)

    # Foundation hedges & flowering azaleas (full margin clear of buttresses, fence & gate!)
    hedge_spots = [
        # West yard (clear of chimney buttress at -10,-3..-1 and corner flare -9,-6)
        (-9, 1, 3), (-9, 1, 4), (-9, 1, 5), (-9, 2, 4),
        (-9, 1, -5), (-9, 1, -4),
        # North rear (clear of firewood rack -4..0,-7 and corner buttress flares)
        (-7, 1, -7), (-6, 1, -7), (-5, 1, -7),
        (2, 1, -7), (3, 1, -7), (5, 1, -7), (6, 1, -7), (7, 1, -7),
        # East side
        (9, 1, -5), (9, 1, -3), (9, 1, 1), (9, 1, 3), (9, 1, 5),
        # South-East yard below oriel bay (clear of fence z=9 and porch path x=-5..-3)
        (1, 1, 7), (2, 1, 7), (6, 1, 7), (7, 1, 7),
        (-8, 1, 7), (-7, 1, 7),
    ]
    for i, (hx, hy, hz) in enumerate(hedge_spots):
        leaf = "flowering_azalea_leaves" if i % 4 == 0 else ("azalea_leaves" if i % 3 == 0 else "oak_leaves")
        w.set(hx, hy, hz, leaf, Z)

    # Subtle flower accents on open grass tiles
    flower_spots = [
        (-8, 8, "poppy"), (-7, 8, "cornflower"), (-1, 8, "dandelion"),
        (0, 8, "poppy"), (3, 7, "cornflower"), (5, 7, "fern"),
        (8, 8, "allium"), (-11, 2, "fern"), (-11, 3, "poppy"),
        (-6, -8, "fern"), (-5, -8, "dandelion"), (3, -8, "blue_orchid"),
        (10, -1, "cornflower"), (10, 1, "poppy"), (10, 3, "fern"),
    ]
    for fx, fz, fblk in flower_spots:
        if w.get(fx, 0, fz) is not None and w.get(fx, 1, fz) is None:
            w.set(fx, 1, fz, fblk, Z)


# ---------------------------------------------------------------------------
# Zone 2: Stone Masonry Base, Buttressed Pillars, Windows & y=6 Girder Belt
# ---------------------------------------------------------------------------

def _place_ground_window(
    w: VoxelWorld, cx: int, cy: int, cz: int, wall_axis: str, out_dir: str,
    height: int = 2, shutter_left: bool = True, shutter_right: bool = True
) -> None:
    """Places a centered 1x2 recessed stone window (y=3..4) strictly inside a bay.

    Sill slab sits at y=2 (d=4), glass at y=3..4 (d=3), flanking open shutters at y=3..4 (d=4),
    lintel slab at y=5 (d=4) — never overwriting structural pillars or blocking glass.
    """
    Z = "02_Stone_Base_And_Pillars"
    ox, oz = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}[out_dir]
    if wall_axis == "x":
        left_sh = (cx - 1 + ox, cz + oz)
        right_sh = (cx + 1 + ox, cz + oz)
    else:
        left_sh = (cx + ox, cz - 1 + oz)
        right_sh = (cx + ox, cz + 1 + oz)

    for wy in range(cy, cy + height):
        w.set(cx, wy, cz, "yellow_stained_glass_pane", Z)
    # Sill slab at y=2 and lintel slab at y=5 (both on d=4)
    w.slab(cx + ox, cy - 1, cz + oz, "stone_brick", stype="top", zone=Z)
    w.slab(cx + ox, cy + height, cz + oz, "stone_brick", stype="top", zone=Z)

    if shutter_left:
        for wy in range(cy, cy + height):
            w.trapdoor(left_sh[0], wy, left_sh[1], "spruce", facing=out_dir, half="bottom", open_=True, zone=Z)
    if shutter_right:
        for wy in range(cy, cy + height):
            w.trapdoor(right_sh[0], wy, right_sh[1], "spruce", facing=out_dir, half="bottom", open_=True, zone=Z)


def build_stone_base_and_pillars(w: VoxelWorld) -> None:
    Z = "02_Stone_Base_And_Pillars"

    # Recessed stone masonry walls (y=1..5 at d=3)
    for x in range(-7, 8):
        for z in range(-5, 6):
            if _is_inside_ground_wall(x, z):
                for y in range(1, 6):
                    w.set(x, y, z, _pick_stone_wall(x, y, z), Z)

    # Modular structural stone/timber pillars (y=1..5 at d=4)
    # Note: South Wing A uses flanking jamb pillars at x=-5 and x=-3 (NO center post at x=-4!)
    # Note: West Wing A z=-2 is integrated directly into the stone chimney breast.
    pillars: List[Tuple[int, int]] = [
        # North
        (-8, -6), (-4, -6), (0, -6), (4, -6), (8, -6),
        # East
        (8, -2), (8, 2), (8, 6),
        # South Wing B
        (0, 6), (4, 6),
        # West Wing B
        (0, 2),
        # South Wing A (flanking front doorway at x=-4)
        (-8, 2), (-5, 2), (-3, 2),
    ]
    for px, pz in pillars:
        w.set(px, 1, pz, "chiseled_stone_bricks", Z)
        w.set(px, 2, pz, "stone_bricks", Z)
        w.set(px, 3, pz, "dark_oak_log[axis=y]" if (px in (-4, 4) or pz == -2) else "stone_bricks", Z)
        w.set(px, 4, pz, "dark_oak_log[axis=y]", Z)
        w.set(px, 5, pz, "polished_andesite", Z)

    # Clean outer corner buttresses only at (-8, -6), (8, -6), (8, 6)
    corner_buttresses = [
        (-8, -6, "north"),
        (8, -6, "north"),
        (8, 6, "south"),
    ]
    for px, pz, out_dir in corner_buttresses:
        ox, oz = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}[out_dir]
        in_dir = {"north": "south", "south": "north", "east": "west", "west": "east"}[out_dir]
        w.stair(px + ox, 1, pz + oz, "stone_brick", facing=in_dir, half="bottom", zone=Z)
        w.set(px + ox, 2, pz + oz, "stone_brick_wall", Z)
        w.slab(px + ox, 3, pz + oz, "stone_brick", stype="bottom", zone=Z)
    # Matching side stair flares
    w.stair(-9, 1, -6, "stone_brick", facing="east", half="bottom", zone=Z)
    w.stair(9, 1, -6, "stone_brick", facing="west", half="bottom", zone=Z)
    w.stair(9, 1, 6, "stone_brick", facing="west", half="bottom", zone=Z)

    # Solid base pier at (0, 2, 5) beneath Wing B's West shutter so porch railing connects solidly
    w.set(0, 1, 5, "stone_bricks", Z)
    w.set(0, 2, 5, "stone_bricks", Z)

    # Horizontal stone plinth skirt along y=1 outer perimeter (doesn't overwrite pillars)
    for x, z, _ in _frame_perimeter_coords():
        w.slab(x, 1, z, "stone_brick", stype="top", zone=Z, overwrite=False)

    # Ground-floor frieze corbels at y=5 ONLY in bay corners (above shutters, never over glass!)
    corbels: List[Tuple[int, int, str]] = [
        # North bays: (-8..-4), (-4..0), (0..4), (4..8)
        (-7, -6, "west"), (-5, -6, "east"),
        (-3, -6, "west"), (-1, -6, "east"),
        (1, -6, "west"), (3, -6, "east"),
        (5, -6, "west"), (7, -6, "east"),
        # East bays: (-6..-2), (-2..2), (2..6)
        (8, -5, "north"), (8, -3, "south"),
        (8, -1, "north"), (8, 1, "south"),
        (8, 3, "north"), (8, 5, "south"),
        # South Wing B bays: (0..4), (4..8)
        (1, 6, "west"), (3, 6, "east"),
        (5, 6, "west"), (7, 6, "east"),
        # West Wing B bay: (2..6) — (0, 5, 5) becomes dark_oak_log tie-block for porch beam!
        (0, 3, "north"),
        # West Wing A North bay (-6..-2) & South bay (-2..2)
        (-8, -5, "north"), (-8, 1, "south"),
        # South Wing A porch wall bay corners (x=-7, -1; center is door arch at -4)
        (-7, 2, "west"), (-1, 2, "east"),
    ]
    for cx, cz, facing in corbels:
        w.stair(cx, 5, cz, "spruce", facing=facing, half="top", zone=Z)
    # Tie-block where front porch beam terminates cleanly into Wing B West wall
    w.log(0, 5, 5, "dark_oak", axis="x", zone=Z)

    # Continuous unbroken dark-oak jetty girder belt at y=6 around the ENTIRE d=4 perimeter
    for x, z, axis in _frame_perimeter_coords():
        w.log(x, 6, z, "dark_oak", axis=axis, zone=Z)

    # Centered 1x2 recessed ground-floor windows (y=3..4, ZERO support/shutter overlap)
    _place_ground_window(w, -6, 3, -5, "x", "north")
    _place_ground_window(w, 6, 3, -5, "x", "north")
    _place_ground_window(w, 7, 3, -4, "z", "east")
    _place_ground_window(w, 7, 3, 4, "z", "east")
    _place_ground_window(w, 2, 3, 5, "x", "south")
    _place_ground_window(w, 6, 3, 5, "x", "south")
    _place_ground_window(w, 1, 3, 4, "z", "west")
    # Flanking front porch windows next to doorway (inner side bordered by door jamb pillars)
    _place_ground_window(w, -6, 3, 1, "x", "south", shutter_left=True, shutter_right=False)
    _place_ground_window(w, -2, 3, 1, "x", "south", shutter_left=False, shutter_right=True)


# ---------------------------------------------------------------------------
# Zone 3: Upper Half-Timber Plaster Walls, Frame, Oriel Bay & Gables
# ---------------------------------------------------------------------------

def _place_upper_window(
    w: VoxelWorld, cx: int, cy: int, cz: int, wall_axis: str, out_dir: str,
    height: int = 2, flower_box: bool = True,
    shutter_left: bool = True, shutter_right: bool = True,
    wrap_left: bool = True, wrap_right: bool = True,
) -> None:
    """Places a centered 1x2 upper window (y=8..9) with sill/flower box at y=7 on y=6 girder."""
    Z = "03_Upper_Timber_And_Jetty"
    ox, oz = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}[out_dir]
    in_dir = {"north": "south", "south": "north", "east": "west", "west": "east"}[out_dir]
    if wall_axis == "x":
        left_pos = (cx - 1 + ox, cz + oz)
        right_pos = (cx + 1 + ox, cz + oz)
        left_face, right_face = "west", "east"
    else:
        left_pos = (cx + ox, cz - 1 + oz)
        right_pos = (cx + ox, cz + 1 + oz)
        left_face, right_face = "north", "south"

    for i, wy in enumerate(range(cy, cy + height)):
        w.set(cx, wy, cz, "yellow_stained_glass_pane" if i == 0 else "white_stained_glass_pane", Z)

    # Sill or 3-side-wrapped flower box at y=7 resting directly on unbroken y=6 girder
    if flower_box:
        w.set(cx + ox, cy - 1, cz + oz, "dirt", Z)
        flower = "poppy" if ((cx + cz) % 2 == 0) else "cornflower"
        w.set(cx + ox, cy, cz + oz, flower, Z)
        w.trapdoor(cx + 2 * ox, cy - 1, cz + 2 * oz, "spruce", facing=out_dir, half="bottom", open_=True, zone=Z)
        if wrap_left and w.get(left_pos[0], cy - 1, left_pos[1]) is None:
            w.trapdoor(left_pos[0], cy - 1, left_pos[1], "spruce", facing=left_face, half="bottom", open_=True, zone=Z)
        if wrap_right and w.get(right_pos[0], cy - 1, right_pos[1]) is None:
            w.trapdoor(right_pos[0], cy - 1, right_pos[1], "spruce", facing=right_face, half="bottom", open_=True, zone=Z)
    else:
        w.stair(cx + ox, cy - 1, cz + oz, "spruce", facing=in_dir, half="top", zone=Z)

    # Spruce rain eyebrow slab above window at y=10 (d=4)
    w.slab(cx + ox, cy + height, cz + oz, "spruce", stype="bottom", zone=Z)

    # Flanking open shutters at y=8..9 strictly inside the bay
    if shutter_left:
        for wy in range(cy, cy + height):
            if w.get(left_pos[0], wy, left_pos[1]) is None:
                w.trapdoor(left_pos[0], wy, left_pos[1], "spruce", facing=out_dir, half="bottom", open_=True, zone=Z)
    if shutter_right:
        for wy in range(cy, cy + height):
            if w.get(right_pos[0], wy, right_pos[1]) is None:
                w.trapdoor(right_pos[0], wy, right_pos[1], "spruce", facing=out_dir, half="bottom", open_=True, zone=Z)


def _gable_wall_max_y(d: int) -> int:
    """Highest interior wall y beneath the shifted +1 swept roof at distance d from ridge."""
    return {3: 12, 2: 14, 1: 16, 0: 18}.get(d, 11)


def build_upper_timber_and_jetty(w: VoxelWorld) -> None:
    Z = "03_Upper_Timber_And_Jetty"

    # Recessed cream half-timber plaster walls (y=7..10 at d=3)
    for x in range(-7, 8):
        for z in range(-5, 6):
            if _is_inside_ground_wall(x, z):
                for y in range(7, 11):
                    w.set(x, y, z, _pick_plaster(x, y, z), Z)

    # Protruding dark-oak vertical structural posts (y=7..10 at d=4, aligned 1:1 over ground pillars)
    # Note: South Wing B omits x=4 because the cantilevered Oriel Bay spans x=2..6!
    posts = [
        # North
        (-8, -6), (-4, -6), (0, -6), (4, -6), (8, -6),
        # East
        (8, -2), (8, 2), (8, 6),
        # South Wing B corners
        (0, 6),
        # West Wing B
        (0, 2),
        # West Wing A corners (z=-2 is chimney flue)
        (-8, 2),
        # South Wing A (aligned over front door jamb pillars)
        (-5, 2), (-3, 2),
    ]
    for px, pz in posts:
        for y in range(7, 11):
            w.log(px, y, pz, "dark_oak", axis="y", zone=Z)

    # Continuous unbroken dark-oak wall-plate belt at y=11 around the ENTIRE d=4 perimeter
    for x, z, axis in _frame_perimeter_coords():
        w.log(x, 11, z, "dark_oak", axis=axis, zone=Z)

    # Upper knee-brace frieze at y=10 STRICTLY in bay corners (above shutters, never over glass!)
    knee_braces: List[Tuple[int, int, str]] = [
        # North bays
        (-7, -6, "west"), (-5, -6, "east"),
        (-3, -6, "west"), (-1, -6, "east"),
        (1, -6, "west"), (3, -6, "east"),
        (5, -6, "west"), (7, -6, "east"),
        # East bays
        (8, -5, "north"), (8, -3, "south"),
        (8, -1, "north"), (8, 1, "south"),
        (8, 3, "north"), (8, 5, "south"),
        # West Wing B bay
        (0, 3, "north"), (0, 5, "south"),
        # West Wing A bays
        (-8, -5, "north"), (-8, -3, "south"),
        (-8, -1, "north"), (-8, 1, "south"),
        # South Wing A outer corners
        (-7, 2, "west"), (-1, 2, "east"),
        # South Wing B flanking oriel bay
        (1, 6, "west"), (7, 6, "east"),
    ]
    for bx, bz, facing in knee_braces:
        w.stair(bx, 10, bz, "dark_oak", facing=facing, half="top", zone=Z)

    # Centered 1x2 upper windows (y=8..9, flower boxes/sills at y=7 resting on y=6 girder)
    # North facade
    _place_upper_window(w, -6, 8, -5, "x", "north", flower_box=True)
    _place_upper_window(w, -2, 8, -5, "x", "north", flower_box=False)
    _place_upper_window(w, 2, 8, -5, "x", "north", flower_box=True)
    _place_upper_window(w, 6, 8, -5, "x", "north", flower_box=False)
    # East facade
    _place_upper_window(w, 7, 8, -4, "z", "east", flower_box=True)
    _place_upper_window(w, 7, 8, 0, "z", "east", flower_box=False)
    _place_upper_window(w, 7, 8, 4, "z", "east", flower_box=True)
    # West Wing B overlooking porch (flower box trapdoor cleanly above porch roof y=6)
    _place_upper_window(w, 1, 8, 4, "z", "west", flower_box=True)
    # South Wing A (3 balanced bays over porch; inner sides enclosed cleanly by -5 and -3 posts)
    _place_upper_window(w, -6, 8, 1, "x", "south", flower_box=True, shutter_left=True, shutter_right=False, wrap_right=False)
    _place_upper_window(w, -4, 8, 1, "x", "south", flower_box=True, shutter_left=False, shutter_right=False, wrap_left=False, wrap_right=False)
    _place_upper_window(w, -2, 8, 1, "x", "south", flower_box=True, shutter_left=False, shutter_right=True, wrap_left=False)
    # West Wing A (symmetric north & south of tapered chimney flue at z=-2)
    _place_upper_window(w, -7, 8, -4, "z", "west", flower_box=True)
    _place_upper_window(w, -7, 8, 0, "z", "west", flower_box=True)

    # Exterior hanging lantern brackets at d=5 (connected to opaque d=4 dark-oak posts!)
    for lx, ly, lz in [(0, 9, -7), (9, 9, 2), (-9, 9, 2)]:
        w.set(lx, ly, lz, "spruce_fence", Z)
        w.lantern(lx, ly - 1, lz, hanging=True, zone=Z)

    # -----------------------------------------------------------------------
    # REMODELED CANTILEVERED ORIEL BAY WINDOW (South Wing B: x=2..6, z=6..7)
    # -----------------------------------------------------------------------
    # Corbel brackets at y=6 (flush with y=6 girder, zero ground window overlap!)
    for ox in (2, 4, 6):
        w.stair(ox, 6, 7, "dark_oak", facing="north", half="top", zone=Z)
    for ox in (3, 5):
        w.stair(ox, 6, 7, "spruce", facing="north", half="top", zone=Z)
    w.stair(4, 6, 8, "dark_oak", facing="north", half="top", zone=Z)

    # Solid wainscot base at y=7 (exterior sill wall z=7 & corners; open step-in at x=3..5, z=5)
    w.fill(2, 7, 5, 6, 7, 7, "dark_oak_planks", Z)
    for ox in (3, 4, 5):
        w.set(ox, 7, 7, "spruce_planks", Z)
    # Clear opening in Wing B South plaster wall behind oriel (step-free interior sightline)
    w.clear_box(3, 7, 5, 5, 9, 5)
    w.clear_box(3, 8, 6, 5, 9, 6)

    # Outer spruce corner posts (y=8..10) & panoramic wraparound glass (y=8..9)
    for wy in (8, 9, 10):
        w.log(2, wy, 7, "spruce", axis="y", zone=Z)
        w.log(6, wy, 7, "spruce", axis="y", zone=Z)
    for ox in (3, 4, 5):
        w.set(ox, 8, 7, "yellow_stained_glass_pane", Z)
        w.set(ox, 9, 7, "white_stained_glass_pane", Z)
    for wy in (8, 9):
        w.set(2, wy, 6, "yellow_stained_glass_pane", Z)
        w.set(6, wy, 6, "yellow_stained_glass_pane", Z)

    # Wrapped flower box centered below oriel pane (supported by corbel at (4, 6, 8))
    w.set(4, 7, 8, "dirt", Z)
    w.set(4, 8, 8, "poppy", Z)
    w.trapdoor(4, 7, 9, "spruce", facing="south", half="bottom", open_=True, zone=Z)
    w.trapdoor(3, 7, 8, "spruce", facing="west", half="bottom", open_=True, zone=Z)
    w.trapdoor(5, 7, 8, "spruce", facing="east", half="bottom", open_=True, zone=Z)

    # Flared dark-slate oriel rooflet at y=10..11 merging seamlessly into y=11 wall plate
    w.fill(2, 10, 6, 6, 10, 7, "deepslate_tiles", Z)
    for ox in (2, 3, 4, 5, 6):
        w.stair(ox, 10, 8, "deepslate_tile", facing="north", half="bottom", zone=Z)
    w.stair(1, 10, 7, "stone_brick", facing="east", half="bottom", zone=Z)
    w.stair(7, 10, 7, "stone_brick", facing="west", half="bottom", zone=Z)
    for ox in (2, 3, 4, 5, 6):
        w.slab(ox, 11, 7, "deepslate_tile", stype="bottom", zone=Z)

    # -----------------------------------------------------------------------
    # TIMBER-FRAMED GABLE TRIANGLES (West, North Wing B, South Wing B)
    # -----------------------------------------------------------------------
    # West gable (Wing A, ridge z=-2, plaster x=-7, framing x=-8)
    for z in range(-5, 2):
        d = abs(z - (-2))
        y_max = _gable_wall_max_y(d)
        for y in range(12, y_max + 1):
            w.set(-7, y, z, _pick_plaster(-7, y, z), Z)
    # Collar beams on West gable flanking central stone chimney flue (z=-2)
    for z in (-5, -4, -3, -1, 0, 1):
        w.log(-8, 12, z, "dark_oak", axis="z", zone=Z)
    for z in (-4, -3, -1, 0):
        w.log(-8, 15, z, "dark_oak", axis="z", zone=Z)

    # North gable (Wing B, ridge x=4, plaster z=-5, framing z=-6)
    for x in range(1, 8):
        d = abs(x - 4)
        y_max = _gable_wall_max_y(d)
        for y in range(12, y_max + 1):
            w.set(x, y, -5, _pick_plaster(x, y, -5), Z)
    for x in range(1, 8):
        w.log(x, 12, -6, "dark_oak", axis="x", zone=Z)
    for x in (2, 3, 5, 6):
        w.log(x, 15, -6, "dark_oak", axis="x", zone=Z)
    for y in (17, 18):
        w.log(4, y, -6, "dark_oak", axis="y", zone=Z)
    # Tall arched attic window on North gable (x=4, y=13..15)
    for wy in (13, 14):
        w.set(4, wy, -5, "yellow_stained_glass_pane", Z)
    w.set(4, 15, -5, "white_stained_glass_pane", Z)
    for wy in (13, 14, 15):
        w.clear(4, wy, -6)
    w.slab(4, 12, -6, "stone_brick", stype="top", zone=Z)
    w.stair(4, 16, -6, "stone_brick", facing="south", half="top", zone=Z)
    for wy in (13, 14):
        w.trapdoor(3, wy, -6, "spruce", facing="north", half="bottom", open_=True, zone=Z)
        w.trapdoor(5, wy, -6, "spruce", facing="north", half="bottom", open_=True, zone=Z)

    # South gable (Wing B, ridge x=4, plaster z=+5, framing z=+6)
    for x in range(1, 8):
        d = abs(x - 4)
        y_max = _gable_wall_max_y(d)
        for y in range(12, y_max + 1):
            w.set(x, y, 5, _pick_plaster(x, y, 5), Z)
    for x in range(1, 8):
        w.log(x, 12, 6, "dark_oak", axis="x", zone=Z)
    for x in (2, 3, 5, 6):
        w.log(x, 15, 6, "dark_oak", axis="x", zone=Z)
    for y in (17, 18):
        w.log(4, y, 6, "dark_oak", axis="y", zone=Z)
    # Tall arched attic window on South gable (x=4, y=13..15)
    for wy in (13, 14):
        w.set(4, wy, 5, "yellow_stained_glass_pane", Z)
    w.set(4, 15, 5, "white_stained_glass_pane", Z)
    for wy in (13, 14, 15):
        w.clear(4, wy, 6)
    w.slab(4, 12, 6, "stone_brick", stype="top", zone=Z)
    w.stair(4, 16, 6, "stone_brick", facing="north", half="top", zone=Z)
    for wy in (13, 14):
        w.trapdoor(3, wy, 6, "spruce", facing="south", half="bottom", open_=True, zone=Z)
        w.trapdoor(5, wy, 6, "spruce", facing="south", half="bottom", open_=True, zone=Z)


# ---------------------------------------------------------------------------
# Zone 4: Hall + Cross-Wing Concave Swept L-Roof & 3 Anchored Dormers
# ---------------------------------------------------------------------------

def _build_dormer(w: VoxelWorld, center: int, side: str) -> None:
    """Builds a physically anchored swept gable dormer (side in {'south','north','east'})."""
    Z = "04_Swept_Roof_And_Dormers"
    is_ns = side in ("south", "north")
    sgn = 1 if side in ("south", "east") else -1
    out_dir = side

    # Coordinate mapper: (u along dormer width, y, d distance from wing ridge) -> (x, y, z)
    def pos(u: int, y: int, d: int) -> Tuple[int, int, int]:
        if is_ns:
            return (center + u, y, -2 + d * sgn)
        return (4 + d * sgn, y, center + u)

    def stair_facing_side(u_sign: int) -> str:
        if is_ns:
            return "east" if u_sign < 0 else "west"
        return "south" if u_sign < 0 else "north"

    left_wrap = "west" if is_ns else "north"
    right_wrap = "east" if is_ns else "south"
    log_axis = "x" if is_ns else "z"

    # Clear attic interior cavity behind dormer (d=1..4, y=13..16)
    for u in (-1, 0, 1):
        for y in range(13, 17):
            for d in (1, 2, 3, 4):
                w.clear(*pos(u, y, d))

    # Dormer side cheeks (corner dark-oak posts down to y=12 wall plate)
    for u in (-1, 1):
        for d in (1, 2, 3, 4):
            for y in range(12, 17):
                if d == 4:
                    w.log(*pos(u, y, d), "dark_oak", axis="y", zone=Z)
                elif y >= 13:
                    w.set(*pos(u, y, d), _pick_plaster(*pos(u, y, d)), Z)

    # Center dormer sill beam, glowing window (y=14..15), header
    w.log(*pos(0, 12, 4), "dark_oak", axis=log_axis, zone=Z)
    w.log(*pos(0, 13, 4), "dark_oak", axis=log_axis, zone=Z)
    w.set(*pos(0, 14, 4), "yellow_stained_glass_pane", Z)
    w.set(*pos(0, 15, 4), "white_stained_glass_pane", Z)
    w.set(*pos(0, 16, 4), "calcite", Z)

    # Physically anchored flower box at d=5, y=13 resting on SOLID deepslate_tiles at d=5, y=12!
    w.set(*pos(0, 12, 5), "deepslate_tiles", Z)
    w.set(*pos(0, 13, 5), "dirt", Z)
    w.set(*pos(0, 14, 5), "poppy" if side in ("south", "east") else "cornflower", Z)
    w.trapdoor(*pos(0, 13, 6), "spruce", facing=out_dir, half="bottom", open_=True, zone=Z)
    w.trapdoor(*pos(-1, 13, 5), "spruce", facing=left_wrap, half="bottom", open_=True, zone=Z)
    w.trapdoor(*pos(1, 13, 5), "spruce", facing=right_wrap, half="bottom", open_=True, zone=Z)

    # Dormer mini swept gable roof (pale stone bargeboards at d=5, dark deepslate field at d=1..4)
    for d in (1, 2, 3, 4, 5):
        is_trim = (d == 5)
        st = (lambda p: "stone_brick") if is_trim else (lambda p: _pick_roof_stair(*p))
        blk = (lambda p: _pick_trim(*p)) if is_trim else (lambda p: _pick_roof(*p))
        slab_b = "stone_brick" if is_trim else "deepslate_tile"

        p = pos(-2, 16, d); w.stair(*p, st(p), facing=stair_facing_side(-1), half="bottom", zone=Z)
        p = pos(-1, 16, d); w.set(*p, blk(p), Z)
        p = pos(-1, 17, d); w.stair(*p, st(p), facing=stair_facing_side(-1), half="bottom", zone=Z)
        p = pos(0, 17, d); w.set(*p, blk(p), Z)
        p = pos(0, 18, d); w.set(*p, "stone_bricks" if is_trim else blk(p), Z)
        p = pos(0, 19, d); w.slab(*p, slab_b, stype="bottom", zone=Z)
        p = pos(1, 17, d); w.stair(*p, st(p), facing=stair_facing_side(1), half="bottom", zone=Z)
        p = pos(1, 16, d); w.set(*p, blk(p), Z)
        p = pos(2, 16, d); w.stair(*p, st(p), facing=stair_facing_side(1), half="bottom", zone=Z)

    # Warm attic hanging lantern anchored directly under solid dormer roof block at (0, 17, 3)
    w.lantern(*pos(0, 16, 3), hanging=True, zone=Z)


def build_swept_roof_and_dormers(w: VoxelWorld) -> None:
    Z = "04_Swept_Roof_And_Dormers"

    # Clean Hall + Cross-Wing L-Roof (eliminates East gable/eave collision permanently!)
    #   Wing A (West Hall):       E-W ridge z=-2, x in [-9..+4], z in [-8..+4] (West trim x=-9)
    #   Wing B (East Cross-Wing): N-S ridge x=+4, x in [-2..+10], z in [-7..+7] (N trim z=-7, S trim z=+7)
    for x in range(-9, 11):
        for z in range(-8, 8):
            in_a = (-9 <= x <= 4 and -8 <= z <= 4)
            in_b = (-2 <= x <= 10 and -7 <= z <= 7)
            if not (in_a or in_b):
                continue

            d_a = abs(z - (-2)) if in_a else 99
            d_b = abs(x - 4) if in_b else 99
            use_a = (d_a <= d_b)
            d = d_a if use_a else d_b
            if d > 6:
                continue

            if use_a:
                up_facing = "south" if z < -2 else "north"
                is_trim = (x == -9)
            else:
                up_facing = "east" if x < 4 else "west"
                is_trim = (z in (-7, 7))

            for y, kind in _roof_column_layers(d):
                if kind == "full_inner":
                    w.set(x, y, z, "dark_oak_planks" if is_trim else _pick_roof(x, y, z), Z)
                elif kind == "full":
                    w.set(x, y, z, _pick_trim(x, y, z) if is_trim else _pick_roof(x, y, z), Z)
                elif kind == "slab_top":
                    w.slab(x, y, z, "stone_brick" if is_trim else "deepslate_tile", stype="top", zone=Z)
                elif kind == "slab_bottom":
                    w.slab(x, y, z, "stone_brick" if is_trim else "deepslate_tile", stype="bottom", zone=Z)
                elif kind == "stair_in":
                    if d == 0:
                        w.set(x, y, z, _pick_trim(x, y, z) if is_trim else _pick_roof(x, y, z), Z)
                    else:
                        base = "stone_brick" if is_trim else _pick_roof_stair(x, y, z)
                        w.stair(x, y, z, base, facing=up_facing, half="bottom", zone=Z)

            # Underside corbels along pale stone bargeboard gable overhangs
            if is_trim and d in (4, 2):
                # On North bargeboard (z=-7), keep x=0 clean where it meets Wing A's NW valley
                if not (z == -7 and x == 0):
                    out_dir = "west" if (use_a and x == -9) else ("north" if z == -7 else "south")
                    in_dir = {"west": "east", "north": "south", "south": "north"}[out_dir]
                    y_corb = 11 if d == 4 else 14
                    w.stair(x, y_corb, z, "stone_brick", facing=in_dir, half="top", zone=Z)

            # Eave soffit brackets under flared outer eaves (d=5, y=11), skipping dormers & trim
            if d == 5 and not is_trim:
                if use_a and x % 2 == 0 and (-8 <= x <= -2) and not (-5 <= x <= -3):
                    w.stair(x, 11, z, "dark_oak", facing=up_facing, half="top", zone=Z)
                elif (not use_a) and z % 2 == 0 and (-6 <= z <= 6) and not (-1 <= z <= 1 and x == 9):
                    w.stair(x, 11, z, "dark_oak", facing=up_facing, half="top", zone=Z)

    # Flush stone crest accents along smooth continuous ridge spine (no jagged teeth!)
    for rx in (-6, -2, 2):
        w.slab(rx, 21, -2, "stone_brick", stype="bottom", zone=Z)
    for rz in (-4, 0, 4):
        w.slab(4, 21, rz, "stone_brick", stype="bottom", zone=Z)
    w.slab(4, 21, -2, "stone_brick", stype="bottom", zone=Z)

    # Matching upturned pale-stone gable horn finials at North & South peaks of Wing B
    # North horn (x=4, z=-7..-8)
    w.set(4, 21, -7, "stone_bricks", Z)
    w.stair(4, 21, -8, "stone_brick", facing="south", half="top", zone=Z)
    w.set(4, 22, -8, "stone_brick_wall", Z)
    w.set(4, 22, -7, "polished_andesite", Z)
    w.set(4, 23, -7, "stone_brick_wall", Z)
    # South horn (x=4, z=7..8)
    w.set(4, 21, 7, "stone_bricks", Z)
    w.stair(4, 21, 8, "stone_brick", facing="north", half="top", zone=Z)
    w.set(4, 22, 8, "stone_brick_wall", Z)
    w.set(4, 22, 7, "polished_andesite", Z)
    w.set(4, 23, 7, "stone_brick_wall", Z)

    # 3 Balanced Physically Anchored Dormers (front-S, rear-N, centered East)
    _build_dormer(w, -4, "south")
    _build_dormer(w, -4, "north")
    _build_dormer(w, 0, "east")

    # Exposed dark-oak attic collar beams (strictly inside d<=1, y=15, zero roof poke-through!)
    for tx in (-4, 0, 4):
        for tz in (-3, -2, -1):
            w.log(tx, 15, tz, "dark_oak", axis="z", zone=Z)
        w.log(tx, 16, -2, "dark_oak", axis="y", zone=Z)
        w.log(tx, 17, -2, "dark_oak", axis="y", zone=Z)
    for tz in (1, 3):
        for tx in (3, 4, 5):
            w.log(tx, 15, tz, "dark_oak", axis="x", zone=Z)

    # Attic hanging lanterns anchored straight under solid full ridge/backing blocks at y=18
    w.chain(4, 17, 17, -5, zone=Z)
    w.lantern(4, 16, -5, hanging=True, zone=Z)
    w.chain(4, 17, 17, 4, zone=Z)
    w.lantern(4, 16, 4, hanging=True, zone=Z)
    w.chain(-2, 17, 17, -2, zone=Z)
    w.lantern(-2, 16, -2, hanging=True, zone=Z)


# ---------------------------------------------------------------------------
# Zone 5: Connected Covered Front Entry Porch & Corbelled Stone Chimney
# ---------------------------------------------------------------------------

def build_porch_and_chimney(w: VoxelWorld) -> None:
    Z = "05_Porch_And_Chimney"

    # ---- Covered L-Nook Front Entry Porch (x=-8..-1, z=2..5) ----
    # Raised stone-rimmed spruce deck at y=1
    for x in range(-8, 0):
        for z in range(2, 6):
            if x == -8 or z == 5:
                w.set(x, 1, z, "stone_bricks", Z)
            else:
                w.set(x, 1, z, "spruce_planks", Z)

    # 3-wide stone entrance stairs descending from porch (z=5) to front garden path (z=7)
    for sx in (-5, -4, -3):
        w.stair(sx, 1, 6, "stone_brick", facing="north", half="bottom", zone=Z)
    # Step newel posts with standing warm lanterns
    for nx in (-6, -2):
        w.set(nx, 1, 6, "stone_bricks", Z)
        w.set(nx, 2, 6, "stone_brick_wall", Z)
        w.lantern(nx, 3, 6, hanging=False, zone=Z)

    # Porch timber columns on chiseled stone plinths
    for px in (-8, -6, -2):
        w.set(px, 2, 5, "chiseled_stone_bricks", Z)
        w.log(px, 3, 5, "dark_oak", axis="y", zone=Z)
        w.log(px, 4, 5, "dark_oak", axis="y", zone=Z)

    # Continuous front porch header beam (ties solidly into Wing B at (0, 5, 5))
    for x in range(-8, 0):
        w.log(x, 5, 5, "dark_oak", axis="x", zone=Z)

    # 100% Connected porch railings at y=2 (zero loose slabs above fences!)
    w.set(-8, 2, 3, "spruce_fence", Z)   # connects (-8,2,2) <-> (-8,2,4)
    w.set(-8, 2, 4, "spruce_fence", Z)   # connects (-8,2,3) <-> (-8,2,5)
    w.set(-7, 2, 5, "spruce_fence", Z)   # connects (-8,2,5) <-> (-6,2,5)
    w.set(-1, 2, 5, "spruce_fence", Z)   # connects (-2,2,5) <-> (0,2,5) stone pier

    # Porch entry arch knee braces
    w.stair(-5, 4, 5, "spruce", facing="west", half="top", zone=Z)
    w.stair(-3, 4, 5, "spruce", facing="east", half="top", zone=Z)

    # Non-overlapping porch roof (stops at x=-1 cleanly against Wing B's y=6 girder at x=0!)
    # z=6,y=5 slab[top] (5.0..5.5) -> z=5,y=6 slab[bottom] (5.5..6.0) -> z=4,y=6 stair -> z=3,y=6 full (5.5..6.5)
    for x in range(-8, 0):
        is_edge = (x == -8)
        w.slab(x, 5, 6, "stone_brick" if is_edge else "deepslate_tile", stype="top", zone=Z)
        w.slab(x, 6, 5, "stone_brick" if is_edge else "deepslate_tile", stype="bottom", zone=Z)
        w.stair(x, 6, 4, "stone_brick" if is_edge else "deepslate_tile", facing="north", half="bottom", zone=Z)
        w.set(x, 6, 3, "stone_bricks" if is_edge else "deepslate_tiles", Z)

    # Hanging porch lantern centered on front doorway (anchored under flush y=6.0 underside!)
    w.chain(-4, 5, 5, 4, zone=Z)
    w.lantern(-4, 4, 4, hanging=True, zone=Z)

    # Unobstructed grand front doorway at x=-4, z=1 (flanked by solid jamb pillars at -5 and -3)
    w.door(-4, 2, 1, wood="dark_oak", facing="south", hinge="left", open_=False, zone=Z)
    w.clear(-4, 2, 2)
    w.clear(-4, 3, 2)
    w.clear(-4, 4, 2)
    w.clear(-4, 4, 1)
    w.stair(-4, 4, 1, "stone_brick", facing="south", half="top", zone=Z)
    w.slab(-4, 5, 2, "stone_brick", stype="top", zone=Z)

    # Tidy porch storytelling props (clear of doorway & all ground windows!)
    w.set(-7, 2, 3, "barrel", Z)
    w.set(-7, 3, 3, "potted_fern", Z)
    w.set(-1, 2, 3, "barrel", Z)

    # ---- Tall Tapered & Corbelled Stone Chimney (West Gable: x=-10..-8, z=-3..-1) ----
    # Grounded wide hearth base (y=0..6)
    for y in range(0, 7):
        for z in (-3, -2, -1):
            w.set(-8, y, z, _pick_stone_wall(-8, y, z), Z)
            if y <= 6:
                w.set(-9, y, z, _pick_stone_wall(-9, y, z), Z)
    # Flared chimney buttress feet at y=0..1
    for z in (-3, -2, -1):
        w.set(-10, 0, z, "cobblestone", Z)
        w.stair(-10, 1, z, "stone_brick", facing="east", half="bottom", zone=Z)
    # Clean shoulder taper at y=7
    w.stair(-9, 7, -3, "stone_brick", facing="south", half="bottom", zone=Z)
    w.stair(-9, 7, -1, "stone_brick", facing="north", half="bottom", zone=Z)
    # Clean continuous vertical flue (y=7..21 at (-9, -2))
    for y in range(7, 21):
        w.set(
            -9, y, -2,
            "cobblestone" if y % 3 == 0 else ("cracked_stone_bricks" if y % 2 == 0 else "tuff_bricks"),
            Z,
        )
        if y <= 14:
            w.set(-10, y, -2, "tuff_bricks" if y % 2 == 0 else "cobblestone", Z)
    w.stair(-10, 15, -2, "stone_brick", facing="east", half="bottom", zone=Z)

    # Physically corbelled chimney crown (y=21..23, ZERO floating wall blocks!)
    w.set(-9, 21, -2, "stone_bricks", Z)
    w.stair(-10, 21, -2, "stone_brick", facing="east", half="top", zone=Z)
    w.stair(-8, 21, -2, "stone_brick", facing="west", half="top", zone=Z)
    w.stair(-9, 21, -3, "stone_brick", facing="south", half="top", zone=Z)
    w.stair(-9, 21, -1, "stone_brick", facing="north", half="top", zone=Z)

    w.set(-9, 22, -2, "campfire[facing=south,lit=true]", Z)
    w.set(-10, 22, -2, "stone_brick_wall", Z)
    w.set(-8, 22, -2, "stone_brick_wall", Z)
    w.set(-9, 22, -3, "stone_brick_wall", Z)
    w.set(-9, 22, -1, "stone_brick_wall", Z)

    for cx, cz in [(-9, -2), (-10, -2), (-8, -2), (-9, -3), (-9, -1)]:
        w.slab(cx, 23, cz, "deepslate_tile", stype="bottom", zone=Z)


# ---------------------------------------------------------------------------
# Zone 6: Full Furnished Interior (Ground, Floor 2 & Partial Attic Loft)
# ---------------------------------------------------------------------------

def build_interior_furnishings(w: VoxelWorld) -> None:
    Z = "06_Interior_Furnishings"

    # ---- Floor 1 Deck (y=1) ----
    for x in range(-6, 7):
        for z in range(-4, 1):
            is_border = (x in (-6, 6) or z in (-4, 0))
            w.set(x, 1, z, "dark_oak_planks" if is_border else "spruce_planks", Z)
            w.interior_floor_pts.add((x, 1, z))
    for x in range(2, 7):
        for z in range(1, 5):
            is_border = (x in (2, 6) or z == 4)
            w.set(x, 1, z, "dark_oak_planks" if is_border else "spruce_planks", Z)
            w.interior_floor_pts.add((x, 1, z))

    # Ground floor cozy woven rug (entry/living hall, clears doorway at (-4, 2, 0))
    for x in range(-5, -1):
        for z in range(-3, 0):
            w.set(x, 2, z, "yellow_carpet" if (x in (-5, -2) and z in (-3, -1)) else "red_carpet", Z)

    # Working Stone Hearth & Fireplace on West wall (x=-7..-6, z=-3..-1)
    w.clear_box(-7, 2, -2, -7, 4, -2)
    w.set(-7, 1, -2, "cobblestone", Z)
    w.set(-7, 2, -2, "campfire[facing=east,lit=true]", Z)
    w.set(-6, 2, -3, "stone_bricks", Z)
    w.set(-6, 3, -3, "stone_bricks", Z)
    w.set(-6, 2, -1, "stone_bricks", Z)
    w.set(-6, 3, -1, "stone_bricks", Z)
    w.set(-6, 3, -2, "iron_bars", Z)
    for z in (-3, -2, -1):
        w.stair(-6, 4, z, "stone_brick", facing="west", half="top", zone=Z)
    w.lantern(-6, 5, -3, hanging=False, zone=Z)
    w.set(-6, 5, -1, "potted_fern", Z)

    # Dining Nook in Wing B South bay (x=3..5, z=1..3, keeps all windows clear!)
    w.set(4, 2, 2, "spruce_fence", Z)
    w.set(4, 2, 3, "spruce_fence", Z)
    w.trapdoor(4, 3, 2, "spruce", facing="north", half="bottom", open_=False, zone=Z)
    w.trapdoor(4, 3, 3, "spruce", facing="north", half="bottom", open_=False, zone=Z)
    w.stair(3, 2, 2, "spruce", facing="west", half="bottom", zone=Z)
    w.stair(3, 2, 3, "spruce", facing="west", half="bottom", zone=Z)
    w.stair(5, 2, 2, "spruce", facing="east", half="bottom", zone=Z)
    w.stair(5, 2, 3, "spruce", facing="east", half="bottom", zone=Z)
    for x in (3, 4, 5):
        w.set(x, 2, 1, "brown_carpet", Z)

    # Kitchen & Pantry in North-East corner (keeps North x=6,z=-5 and East x=7,z=-4 windows 100% clear!)
    w.set(6, 2, -2, "furnace[facing=west]", Z)
    w.set(6, 2, -1, "smoker[facing=west]", Z)
    w.set(6, 2, -4, "crafting_table", Z)
    w.set(5, 2, -4, "water_cauldron", Z)
    w.set(4, 2, -4, "barrel", Z)
    w.slab(6, 4, -2, "spruce", stype="top", zone=Z)
    w.slab(6, 4, -1, "spruce", stype="top", zone=Z)

    # Ground-floor ceiling beams (y=5; x=0 and x=4 stop at z=-3 to clear stairwell at z=-4!)
    for bz in range(-4, 1):
        w.log(-4, 5, bz, "dark_oak", axis="z", zone=Z)
    for bz in range(-3, 1):
        w.log(0, 5, bz, "dark_oak", axis="z", zone=Z)
    for bz in range(-3, 5):
        w.log(4, 5, bz, "dark_oak", axis="z", zone=Z)

    # Ground chandeliers anchored solidly to Floor 2 deck (y=6)
    w.chain(4, 5, 5, 2, zone=Z)
    w.lantern(4, 4, 2, hanging=True, zone=Z)
    w.chain(-3, 5, 5, -2, zone=Z)
    w.lantern(-3, 4, -2, hanging=True, zone=Z)

    # ---- Floor 2 Deck (y=6) ----
    for x in range(-6, 7):
        for z in range(-4, 1):
            is_border = (x in (-6, 6) or z in (-4, 0))
            w.set(x, 6, z, "spruce_planks" if is_border else "oak_planks", Z)
            w.interior_floor_pts.add((x, 6, z))
    for x in range(2, 7):
        for z in range(1, 5):
            is_border = (x in (2, 6) or z == 4)
            w.set(x, 6, z, "spruce_planks" if is_border else "oak_planks", Z)
            w.interior_floor_pts.add((x, 6, z))

    # Winding Spruce Staircase along North wall (x=-2..+2, z=-4 rising y=2 -> y=6, >=3 clear headroom)
    w.clear_box(-2, 6, -4, 1, 6, -4)
    w.stair(-2, 2, -4, "spruce", facing="east", half="bottom", zone=Z)
    w.stair(-1, 3, -4, "spruce", facing="east", half="bottom", zone=Z)
    w.stair(0, 4, -4, "spruce", facing="east", half="bottom", zone=Z)
    w.stair(1, 5, -4, "spruce", facing="east", half="bottom", zone=Z)
    w.stair(2, 6, -4, "spruce", facing="east", half="bottom", zone=Z)

    # Connected L-shaped stairwell safety railing on Floor 2 (anchors North into wall at (-3, 7, -5)!)
    w.set(-3, 7, -4, "spruce_fence", Z)
    for rx in (-3, -2, -1, 0, 1):
        w.set(rx, 7, -3, "spruce_fence", Z)

    # Bedroom rug & clean double red bed (all furniture at y=7, strictly below y=8..9 windows!)
    for x in range(-5, -1):
        for z in range(-2, 0):
            w.set(x, 7, z, "white_carpet" if (x == -4 and z == -1) else "blue_carpet", Z)
    w.bed(-5, 7, -2, color="red", facing="west", zone=Z)
    w.bed(-5, 7, -1, color="red", facing="west", zone=Z)
    w.set(-6, 7, -3, "barrel", Z)
    w.lantern(-6, 8, -3, hanging=False, zone=Z)
    w.set(-6, 7, 0, "chest", Z)

    # Scholar's Study (x=3..6, z=-4..-1; bookshelves strictly between x=2 and x=6 windows!)
    for lx in (4, 5):
        w.set(lx, 7, -4, "bookshelf", Z)
        w.set(lx, 8, -4, "chiseled_bookshelf" if lx == 5 else "bookshelf", Z)
    w.set(5, 7, -2, "lectern[facing=west]", Z)
    w.slab(6, 7, -3, "spruce", stype="top", zone=Z)
    w.set(6, 8, -3, "potted_cornflower", Z)
    w.stair(5, 7, -3, "spruce", facing="west", half="bottom", zone=Z)

    # South Oriel Window Reading Bench (x=2..6, z=5..6; keep panoramic glass 100% unobstructed!)
    for bx in (3, 4, 5):
        w.slab(bx, 7, 6, "spruce", stype="bottom", zone=Z)
    w.set(2, 7, 5, "bookshelf", Z)
    w.set(6, 7, 5, "bookshelf", Z)

    # ---- Attic Loft Deck (y=11, leaves Wing B South z=3..4 vaulted open over gallery!) ----
    for x in range(-6, 7):
        for z in range(-4, 1):
            w.set(x, 11, z, "spruce_planks", Z)
    for x in range(2, 7):
        for z in (1, 2):
            w.set(x, 11, z, "spruce_planks", Z)

    # Upper chandeliers (Bedroom hangs under y=11 deck; Wing B vaulted gallery hangs from y=15 beam)
    w.lantern(-3, 10, -2, hanging=True, zone=Z)
    w.chain(4, 11, 14, 3, zone=Z)
    w.lantern(4, 10, 3, hanging=True, zone=Z)

    # Attic storage props (clear of gable & dormer windows)
    w.set(-5, 12, -3, "hay_block", Z)
    w.set(-4, 12, -3, "barrel", Z)
    w.set(-5, 12, -2, "chest", Z)
    w.set(5, 12, -3, "barrel", Z)
    w.set(5, 13, -3, "barrel", Z)
    w.set(4, 12, -3, "chest", Z)


def build_house() -> VoxelWorld:
    w = VoxelWorld(bounds_x=(-16, 16), bounds_y=(-1, 28), bounds_z=(-16, 16))
    build_ground_and_garden(w)
    build_stone_base_and_pillars(w)
    build_upper_timber_and_jetty(w)
    build_swept_roof_and_dormers(w)
    build_porch_and_chimney(w)
    build_interior_furnishings(w)
    return w


# ---------------------------------------------------------------------------
# Automated Architectural Hygiene Validator (7 remodel invariants)
# ---------------------------------------------------------------------------

def _is_full_opaque(b: str | None) -> bool:
    if b is None:
        return False
    m = get_block_meta(b)
    return bool(m["opaque"] and m["shape"] == "full")


def _can_support_hanging(b: str | None) -> bool:
    """True if block's bottom face sits flush at bz=0 (no 0.5-block gap) or is fence/chain."""
    if b is None:
        return False
    m = get_block_meta(b)
    shape = m["shape"]
    props = parse_props(b)
    if shape in ("full", "chain", "fence"):
        return True
    if shape == "slab" and props.get("type", "bottom") in ("bottom", "double"):
        return True
    if shape == "stair" and props.get("half", "bottom") == "bottom":
        return True
    return False


def _window_out_dir(x: int, y: int, z: int) -> Tuple[int, int] | None:
    """Determines outward normal (dx, dz) for every exterior glass pane."""
    # Oriel bay panes
    if z == 7 and 3 <= x <= 5 and 8 <= y <= 9:
        return (0, 1)
    if x == 2 and z == 6 and 8 <= y <= 9:
        return (-1, 0)
    if x == 6 and z == 6 and 8 <= y <= 9:
        return (1, 0)
    # Dormer panes
    if z == 2 and x == -4 and 14 <= y <= 15:
        return (0, 1)
    if z == -6 and x == -4 and 14 <= y <= 15:
        return (0, -1)
    if x == 8 and z == 0 and 14 <= y <= 15:
        return (1, 0)
    # Gable attic panes
    if z == -5 and x == 4 and 13 <= y <= 15:
        return (0, -1)
    if z == 5 and x == 4 and 13 <= y <= 15:
        return (0, 1)
    # Ground & upper perimeter panes (d=3 walls)
    if z == -5 and -7 <= x <= 7:
        return (0, -1)
    if x == 7 and -5 <= z <= 5:
        return (1, 0)
    if z == 5 and 1 <= x <= 7:
        return (0, 1)
    if x == 1 and 1 <= z <= 5:
        return (-1, 0)
    if z == 1 and -7 <= x <= 1:
        return (0, 1)
    if x == -7 and -5 <= z <= 1:
        return (-1, 0)
    return None


def run_remodel_hygiene_checks(w: VoxelWorld) -> Dict[str, Any]:
    flat = w.to_flat_dict()
    dirs_4 = ((1, 0), (-1, 0), (0, 1), (0, -1))

    # 1. Zero blocked exterior windows (outward air or flower on lower sill; inward air)
    blocked_windows: List[str] = []
    for (x, y, z), b in sorted(flat.items()):
        if not base_block_name(b).endswith("_glass_pane"):
            continue
        nd = _window_out_dir(x, y, z)
        if nd is None:
            continue
        dx, dz = nd
        out_blk = flat.get((x + dx, y, z + dz))
        in_blk = flat.get((x - dx, y, z - dz))
        if out_blk is not None:
            om = get_block_meta(out_blk)
            # Only a delicate flower directly above a flower-box dirt block on lower pane is allowed
            below_out = flat.get((x + dx, y - 1, z + dz))
            if not (om["shape"] == "flower" and below_out == "minecraft:dirt"):
                blocked_windows.append(f"Outside of pane {(x, y, z)} blocked by {out_blk}")
        if in_blk is not None:
            blocked_windows.append(f"Inside of pane {(x, y, z)} blocked by {in_blk}")

    # 2. Zero blocked doors (both lower & upper halves clear inside & outside)
    blocked_doors: List[str] = []
    for (x, y, z), b in sorted(flat.items()):
        if not base_block_name(b).endswith("_door"):
            continue
        facing = parse_props(b).get("facing", "south")
        dx, dz = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}[facing]
        for label, nb in (("outside", flat.get((x + dx, y, z + dz))), ("inside", flat.get((x - dx, y, z - dz)))):
            if nb is not None:
                blocked_doors.append(f"{label} of door {(x, y, z)} blocked by {nb}")

    # 3. Zero disconnected fences or fence-adjacent-to-wall bugs
    fence_issues: List[str] = []
    for (x, y, z), b in sorted(flat.items()):
        if not base_block_name(b).endswith("_fence"):
            continue
        zone = w.get_zone(x, y, z) or ""
        card_nbs = [flat.get((x + dx, y, z + dz)) for dx, dz in dirs_4]
        for nb in card_nbs:
            if nb and base_block_name(nb).endswith("_wall"):
                fence_issues.append(f"Fence {(x, y, z)} adjacent to wall {nb}")
        conns = sum(
            1 for nb in card_nbs
            if nb is not None and (_is_full_opaque(nb) or get_block_meta(nb)["shape"] == "fence")
        )
        # Dining table legs in interior are intentionally freestanding pedestals
        if zone == "06_Interior_Furnishings" and y == 2 and x == 4 and z in (2, 3):
            continue
        # Lantern brackets need 1 wall/post connection + hanging lantern below
        if y == 9 and (x, z) in {(0, -7), (9, 2), (-9, 2)}:
            if conns < 1:
                fence_issues.append(f"Lantern bracket {(x, y, z)} not attached to post")
            below = flat.get((x, y - 1, z))
            if not (below and base_block_name(below).endswith("lantern") and parse_props(below).get("hanging") == "true"):
                fence_issues.append(f"Lantern bracket {(x, y, z)} missing hanging lantern below")
            continue
        # All yard fences, porch railings, firewood posts & stairwell railings need >= 2 connections
        # (Wait: stairwell railing east end (1, 7, -3) intentionally terminates as a newel post with 1 conn.)
        if zone == "06_Interior_Furnishings" and (x, y, z) == (1, 7, -3):
            if conns < 1:
                fence_issues.append(f"Stair rail end {(x, y, z)} disconnected")
        elif conns < 2:
            fence_issues.append(f"Fence {(x, y, z)} ({zone}) has only {conns} connection(s)")

    # 4. Zero broken structural rings (y=6 jetty girder & y=11 wall plate on entire d=4 perimeter)
    # Stone chimney breast legitimately spans (-8, 6, -3..-1) as solid opaque masonry.
    ring_gaps: List[str] = []
    for y in (6, 11):
        for x, z, _ in _frame_perimeter_coords():
            b = flat.get((x, y, z))
            is_chimney_breast = (y == 6 and x == -8 and z in (-3, -2, -1) and _is_full_opaque(b))
            if is_chimney_breast:
                continue
            if b is None or not base_block_name(b) == "dark_oak_log":
                ring_gaps.append(f"Missing dark_oak_log at {(x, y, z)} (got {b})")

    # 5. Zero floating hanging lanterns/chains (flush underside support check)
    hanging_issues: List[str] = []
    for (x, y, z), b in sorted(flat.items()):
        shape = get_block_meta(b)["shape"]
        if shape == "chain" or (shape == "lantern" and parse_props(b).get("hanging") == "true"):
            above = flat.get((x, y + 1, z))
            if not _can_support_hanging(above):
                hanging_issues.append(f"{b} at {(x, y, z)} has bad support above: {above}")

    # 6. Zero cantilevered floating *_wall blocks
    wall_issues: List[str] = []
    for (x, y, z), b in sorted(flat.items()):
        if not base_block_name(b).endswith("_wall"):
            continue
        below = flat.get((x, y - 1, z))
        if below is None or get_block_meta(below)["shape"] not in ("full", "stair", "wall"):
            wall_issues.append(f"Wall {b} at {(x, y, z)} unsupported below: {below}")

    # 7. Zero stair headroom collisions (interior staircase rising y=2..6 at z=-4, x=-2..+2)
    stair_issues: List[str] = []
    for sx, sy in [(-2, 2), (-1, 3), (0, 4), (1, 5), (2, 6)]:
        for dy in (1, 2, 3):
            occ = flat.get((sx, sy + dy, -4))
            if occ is not None:
                stair_issues.append(f"Stair headroom at {(sx, sy + dy, -4)} blocked by {occ}")

    report = {
        "hygiene_1_windows_unblocked": {"ok": len(blocked_windows) == 0, "issues": blocked_windows[:15]},
        "hygiene_2_doors_unblocked": {"ok": len(blocked_doors) == 0, "issues": blocked_doors[:10]},
        "hygiene_3_fences_connected": {"ok": len(fence_issues) == 0, "issues": fence_issues[:15]},
        "hygiene_4_structural_rings": {"ok": len(ring_gaps) == 0, "issues": ring_gaps[:15]},
        "hygiene_5_hanging_supports": {"ok": len(hanging_issues) == 0, "issues": hanging_issues[:15]},
        "hygiene_6_wall_supports": {"ok": len(wall_issues) == 0, "issues": wall_issues[:15]},
        "hygiene_7_stair_headroom": {"ok": len(stair_issues) == 0, "issues": stair_issues[:15]},
    }
    report["all_passed"] = all(report[k]["ok"] for k in report if k.startswith("hygiene_"))
    return report


def main() -> int:
    out_dir = os.path.join(SCRIPT_DIR, "output")
    os.makedirs(out_dir, exist_ok=True)
    out_file = os.path.join(out_dir, "house_voxels.json.gz")

    w = build_house()
    conv = run_six_conversion_checks(w)
    hyg = run_remodel_hygiene_checks(w)
    w.save_json_gz(out_file)

    print(f"[BLUEPRINT] Wrote {out_file}")
    print("--- Six Conversion Checks ---")
    for k, v in conv.items():
        if k == "all_passed":
            continue
        status = "PASS" if v["ok"] else "FAIL"
        print(f"  [{status}] {k}: {v}")
    print("--- Seven Architectural Hygiene Checks ---")
    for k, v in hyg.items():
        if k == "all_passed":
            continue
        status = "PASS" if v["ok"] else "FAIL"
        print(f"  [{status}] {k}: {v}")
    all_ok = bool(conv["all_passed"] and hyg["all_passed"])
    print(f"[BLUEPRINT] ALL_PASSED = {all_ok}")
    return 0 if all_ok else 1


if __name__ == "__main__":
    raise SystemExit(main())
