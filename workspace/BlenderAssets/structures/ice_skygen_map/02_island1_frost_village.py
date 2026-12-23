"""02_island1_frost_village.py — Island 1: Frost Village & Sweeping Ice Spires (Reference #1 inspired).

Features:
  - 5 dramatic sweeping outward-curving ice spires framing the outer rim (6-connected, zero orphans)
  - 2 multi-plane Nordic timber cottages pushed to the rear NW/NNE perimeter (deepslate swept roofs,
    upturned horns, recessed plaster walls, spruce timber beams, shutters, chimneys, unobstructed doors)
  - Frosted stone well on the SW rim + frozen stream cascade teeth + perimeter snow pines & crates
  - Wide-open central & southern PvP plaza connecting to both asymmetric beacon generators and the I2 exit jump
"""
from __future__ import annotations

import math

from map_layout import (
    DECK_Y,
    ISLAND_BY_IDX,
    draw_sweeping_ice_spire,
    island_contains,
    island_radius,
    place_pillar_lantern,
)
from voxel_core import VoxelWorld, format_blockstate, value_noise_2d

ZONE = "02_I1_Frost_Village"
ISL = ISLAND_BY_IDX[1]


def _build_nordic_cottage(
    world: VoxelWorld,
    ox: int,
    oz: int,
    w: int,
    d: int,
    wall_h: int,
    door_side: str = "south",
    has_porch: bool = False,
    chimney_side: str = "east",
) -> None:
    """Multi-plane Nordic cottage with protruding spruce corner posts, recessed plaster,
    swept deepslate roof with upturned gable horns, stone chimney, and zero validation defects.

    Footprint spans x in [ox..ox+w-1], z in [oz..oz+d-1], base floor at y=DECK_Y+1 (plinth y=DECK_Y).
    """
    y0 = DECK_Y + 1  # Floor / plinth row (y=3)
    x0, x1 = ox, ox + w - 1
    z0, z1 = oz, oz + d - 1
    mid_x = (x0 + x1) // 2
    mid_z = (z0 + z1) // 2

    # Solid foundation pad anchored onto island deck
    world.fill(x0, DECK_Y, z0, x1, DECK_Y, z1, "cobblestone", ZONE)
    world.fill(x0 + 1, DECK_Y, z0 + 1, x1 - 1, DECK_Y, z1 - 1, "spruce_planks", ZONE)

    # Clear interior headroom cleanly
    world.clear_box(x0 + 1, y0, z0 + 1, x1 - 1, y0 + wall_h + 4, z1 - 1)

    # Perimeter stone plinth (y0) & plaster walls (y0+1..y0+wall_h-1)
    for y in range(y0, y0 + wall_h):
        for x in range(x0, x1 + 1):
            for z in (z0, z1):
                is_corner = x in (x0, x1)
                if is_corner:
                    world.log(x, y, z, "spruce", axis="y", zone=ZONE)
                elif y == y0:
                    world.set(x, y, z, "stone_bricks" if (x + z) % 2 == 0 else "cobblestone", ZONE)
                elif y == y0 + wall_h - 1:
                    world.log(x, y, z, "spruce", axis="x", zone=ZONE)
                else:
                    world.set(x, y, z, "calcite" if (x + y) % 3 != 0 else "diorite", ZONE)
        for z in range(z0 + 1, z1):
            for x in (x0, x1):
                if y == y0:
                    world.set(x, y, z, "stone_bricks" if (x + z) % 2 == 0 else "cobblestone", ZONE)
                elif y == y0 + wall_h - 1:
                    world.log(x, y, z, "spruce", axis="z", zone=ZONE)
                else:
                    world.set(x, y, z, "calcite" if (z + y) % 3 != 0 else "diorite", ZONE)

    # Protruding timber corner buttress plinths & eaves lanterns (multi-plane depth)
    for cx in (x0, x1):
        for cz in (z0, z1):
            sx = -1 if cx == x0 else 1
            sz = -1 if cz == z0 else 1
            if world.get(cx + sx, DECK_Y, cz) is not None:
                world.stair(cx + sx, y0, cz, "cobblestone", facing="east" if sx < 0 else "west", zone=ZONE)
            if world.get(cx, DECK_Y, cz + sz) is not None:
                world.stair(cx, y0, cz + sz, "cobblestone", facing="south" if sz < 0 else "north", zone=ZONE)

    # Windows on front, back, and sides (recessed warm glowing panes with shutters)
    win_y = y0 + 2 if wall_h >= 5 else y0 + 1
    for wx in (x0 + 2, x1 - 2):
        if abs(wx - mid_x) >= 2:
            for wz, fdir in ((z1, "south"), (z0, "north")):
                world.set(wx, win_y, wz, "yellow_stained_glass_pane", ZONE)
                if wall_h >= 6:
                    world.set(wx, win_y + 2, wz, "yellow_stained_glass_pane", ZONE)
                # Shutters on flanking wall face (outside)
                off_z = 1 if wz == z1 else -1
                if world.get(wx - 1, win_y, wz + off_z) is None:
                    world.trapdoor(wx - 1, win_y, wz + off_z, "spruce", facing="west", open_=True, zone=ZONE)
                if world.get(wx + 1, win_y, wz + off_z) is None:
                    world.trapdoor(wx + 1, win_y, wz + off_z, "spruce", facing="east", open_=True, zone=ZONE)
    for wz in (mid_z,):
        for wx in (x0, x1):
            world.set(wx, win_y, wz, "yellow_stained_glass_pane", ZONE)
            if wall_h >= 6:
                world.set(wx, win_y + 2, wz, "yellow_stained_glass_pane", ZONE)

    # Front door (unobstructed front & back!)
    dz_door = z1 if door_side == "south" else z0
    out_dz = 1 if door_side == "south" else -1
    world.clear(mid_x, y0, dz_door)
    world.clear(mid_x, y0 + 1, dz_door)
    world.clear(mid_x, y0, dz_door + out_dz)
    world.clear(mid_x, y0 + 1, dz_door + out_dz)
    world.clear(mid_x, y0, dz_door - out_dz)
    world.clear(mid_x, y0 + 1, dz_door - out_dz)
    world.door(mid_x, y0, dz_door, wood="spruce", facing=door_side, hinge="left", open_=False, zone=ZONE)
    # Stone stoop slab flush outside door (at DECK_Y so door front y0 is 100% clear)
    world.set(mid_x, DECK_Y, dz_door + out_dz, "polished_andesite", ZONE)
    # Warm lantern hanging above door from protruding beam
    beam_y = y0 + 3
    world.log(mid_x, beam_y, dz_door + out_dz, "spruce", axis="z", zone=ZONE)
    world.lantern(mid_x, beam_y - 1, dz_door + out_dz, soul=False, hanging=True, zone=ZONE)

    # Optional side porch with spruce fence anchored to full spruce logs
    if has_porch:
        px0, px1 = x1 + 1, x1 + 3
        pz0, pz1 = z0 + 1, z1 - 1
        world.fill(px0, DECK_Y, pz0, px1, DECK_Y, pz1, "spruce_planks", ZONE)
        for pz in (pz0, pz1):
            for py in range(y0, y0 + 3):
                world.log(px1, py, pz, "spruce", axis="y", zone=ZONE)
        for pz in range(pz0 + 1, pz1):
            world.set(px1, y0, pz, "minecraft:spruce_fence", ZONE)
        for px in range(px0, px1):
            world.set(px, y0, pz0, "minecraft:spruce_fence", ZONE)
        # Lean-to porch roof
        for pz in range(pz0, pz1 + 1):
            world.stair(px1, y0 + 3, pz, "deepslate_tile", facing="west", zone=ZONE)
            world.set(px0 + 1, y0 + 3, pz, "deepslate_tiles", ZONE)
            world.stair(px0, y0 + 4, pz, "deepslate_tile", facing="west", zone=ZONE)
            world.set(px0, y0 + 3, pz, "spruce_planks", ZONE)

    # Steep swept Nordic gable roof (ridge runs along X; gables on East/West OR ridge along Z)
    # Let's run ridge along Z (gables facing South & North so the classic Nordic A-frame faces the plaza!)
    roof_base_y = y0 + wall_h - 1
    half_w = (w - 1) / 2.0
    max_step = int(math.ceil(half_w)) + 1

    for step in range(max_step + 1):
        ry = roof_base_y + step
        lx = x0 - 1 + step
        rx = x1 + 1 - step
        if lx > rx:
            break
        for z in range(z0 - 1, z1 + 2):
            is_gable_overhang = z in (z0 - 1, z1 + 1)
            mat_stair = "deepslate_brick" if is_gable_overhang else "deepslate_tile"
            mat_full = "deepslate_bricks" if is_gable_overhang else "deepslate_tiles"

            if lx == rx:
                # Peak ridge: full block + snow/slab crest on full block
                world.set(lx, ry, z, mat_full, ZONE)
                if is_gable_overhang:
                    # Upturned Nordic gable horn!
                    world.set(lx, ry + 1, z, "deepslate_bricks", ZONE)
                    world.slab(lx, ry + 2, z, "deepslate_brick", stype="bottom", zone=ZONE)
                else:
                    world.slab(lx, ry + 1, z, "deepslate_tile", stype="bottom", zone=ZONE)
            else:
                # Slope flanks
                world.stair(lx, ry, z, mat_stair, facing="east", zone=ZONE)
                world.stair(rx, ry, z, mat_stair, facing="west", zone=ZONE)
                # Solid backing under slope inside roof so zero sky holes
                if not is_gable_overhang and step >= 1:
                    world.set(lx + 1, ry, z, "deepslate_tiles", ZONE, overwrite=False)
                    world.set(rx - 1, ry, z, "deepslate_tiles", ZONE, overwrite=False)
                # Fill gable triangular wall faces on z0 and z1
                if z in (z0, z1) and lx + 1 <= rx - 1:
                    for gx in range(lx + 1, rx):
                        blk = "spruce_planks" if step == max_step - 1 else "calcite"
                        world.set(gx, ry, z, blk, ZONE)
                        if step == 1 and gx == mid_x:
                            world.set(gx, ry, z, "yellow_stained_glass_pane", ZONE)

        # Gentle snow frosting on lower eaves
        if step == 0:
            for z in range(z0, z1 + 1):
                if (z + ox) % 2 == 0:
                    world.snow_layer(lx, ry + 1, z, layers=1, zone=ZONE, overwrite=False)
                if (z + ox) % 3 == 0:
                    world.snow_layer(rx, ry + 1, z, layers=1, zone=ZONE, overwrite=False)

    # Interior cozy table + grounded lantern (zero floating lantern)
    world.set(mid_x, y0, mid_z, "spruce_planks", ZONE)
    world.lantern(mid_x, y0 + 1, mid_z, soul=False, hanging=False, zone=ZONE)

    # Stone chimney rising cleanly through the roof with cobweb smoke
    ch_x = x1 - 1 if chimney_side == "east" else x0 + 1
    ch_z = z0 + 1
    ch_top = roof_base_y + max_step + 2
    for cy in range(y0, ch_top + 1):
        world.set(ch_x, cy, ch_z, "cobblestone" if cy % 2 == 0 else "stone_bricks", ZONE)
    world.set(ch_x, ch_top + 1, ch_z, "cobblestone_wall", ZONE)
    world.set(ch_x, ch_top + 2, ch_z, "cobweb", ZONE)
    world.set(ch_x, ch_top + 3, ch_z, "cobweb", ZONE)


def _build_stone_well(world: VoxelWorld, cx: int, cz: int) -> None:
    """Frosted cobblestone well with pitched deepslate roof (Reference #1 foreground detail)."""
    y0 = DECK_Y + 1
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            wx, wz = cx + dx, cz + dz
            if dx == 0 and dz == 0:
                world.set(wx, DECK_Y, wz, "blue_ice", ZONE)
                world.set(wx, y0, wz, "light_blue_stained_glass", ZONE)
            else:
                world.set(wx, y0, wz, "cobblestone" if (dx + dz) % 2 == 0 else "andesite", ZONE)
                if abs(dx) + abs(dz) == 1:
                    world.slab(wx, y0 + 1, wz, "cobblestone", stype="bottom", zone=ZONE)
    # Twin spruce posts supporting pitched roof
    for sx in (-1, 1):
        world.set(cx + sx, y0 + 1, cz, "minecraft:spruce_fence", ZONE)
        world.set(cx + sx, y0 + 2, cz, "minecraft:spruce_fence", ZONE)
        world.set(cx + sx, y0 + 3, cz, "spruce_planks", ZONE)
    world.set(cx, y0 + 3, cz, "spruce_planks", ZONE)
    world.chain(cx, y0 + 2, y0 + 2, cz, zone=ZONE)
    # Pitched well roof
    for dx in range(-2, 3):
        world.stair(cx + dx, y0 + 3, cz - 1, "deepslate_tile", facing="south", zone=ZONE)
        world.stair(cx + dx, y0 + 3, cz + 1, "deepslate_tile", facing="north", zone=ZONE)
        world.set(cx + dx, y0 + 4, cz, "deepslate_tiles", ZONE)
        world.slab(cx + dx, y0 + 5, cz, "deepslate_tile", stype="bottom", zone=ZONE)


def _build_snow_pine(world: VoxelWorld, cx: int, cz: int, h: int = 7) -> None:
    """Compact frost-dusted alpine spruce pine pushed to the island rim."""
    for y in range(DECK_Y + 1, DECK_Y + h):
        world.log(cx, y, cz, "spruce", axis="y", zone=ZONE)
    for dy, rad in ((2, 2), (3, 1), (4, 2), (5, 1), (6, 1)):
        if dy >= h:
            break
        ry = DECK_Y + dy
        for dx in range(-rad, rad + 1):
            for dz in range(-rad, rad + 1):
                if abs(dx) + abs(dz) <= rad + (1 if rad == 2 else 0):
                    if dx == 0 and dz == 0 and dy < h - 1:
                        continue
                    world.leaf(cx + dx, ry, cz + dz, kind="spruce", zone=ZONE, overwrite=False)
    world.leaf(cx, DECK_Y + h, cz, kind="spruce", zone=ZONE)
    world.snow_layer(cx, DECK_Y + h + 1, cz, layers=2, zone=ZONE)


def build(world: VoxelWorld) -> None:
    cx, cz = ISL.cx, ISL.cz

    # 1. Five dramatic sweeping outward-curving ice spires along the outer perimeter (Reference #1!)
    # Angles chosen carefully away from the ESE exit jump (~ -0.25 rad) and cabins
    spires = [
        (2.45, 22, 11.5, 2.7),   # SW dramatic hero spire
        (3.25, 19, 9.5, 2.4),    # West spire
        (-2.20, 17, 7.5, 2.2),   # NW flank spire
        (-1.10, 18, 8.0, 2.3),   # NNE spire
        (1.05, 21, 10.5, 2.6),   # SE dramatic hero spire
    ]
    for ang, height, lean, base_r in spires:
        rmax = island_radius(ISL, ang) - 2.4
        sx = int(round(cx + math.cos(ang) * rmax))
        sz = int(round(cz + math.sin(ang) * rmax))
        draw_sweeping_ice_spire(
            world,
            bx=sx,
            by=DECK_Y,
            bz=sz,
            out_dx=math.cos(ang),
            out_dz=math.sin(ang),
            height=height,
            lean=lean,
            base_r=base_r,
            zone=ZONE,
        )

    # 2. Two multi-plane Nordic cottages along the rear NW & NNE arc (leaving central & south PvP open!)
    _build_nordic_cottage(
        world,
        ox=cx - 14,
        oz=cz - 17,
        w=9,
        d=7,
        wall_h=5,
        door_side="south",
        has_porch=False,
        chimney_side="west",
    )
    _build_nordic_cottage(
        world,
        ox=cx + 2,
        oz=cz - 18,
        w=9,
        d=8,
        wall_h=6,
        door_side="south",
        has_porch=True,
        chimney_side="east",
    )

    # 3. Frosted stone well on the open south-foreground bank (clearly visible like Reference #1!)
    _build_stone_well(world, cx - 2, cz + 15)

    # Low auto-step spruce footbridge crossing the frozen stream in the village center (0.5-block smooth PvP step!)
    for dz in range(-2, 4):
        wz = cz + 2 + dz
        for dx in (-1, 0, 1):
            wx = cx + 1 + dx
            if abs(dz) <= 1:
                world.slab(wx, DECK_Y + 1, wz, "spruce", stype="bottom", zone=ZONE)
            elif dz in (-2, 3):
                world.set(wx, DECK_Y, wz, "spruce_planks", ZONE)
    for sz in (cz + 1, cz + 3):
        world.set(cx - 1, DECK_Y + 1, sz, "minecraft:spruce_fence", ZONE)
        world.set(cx + 3, DECK_Y + 1, sz, "minecraft:spruce_fence", ZONE)
    world.lantern(cx - 1, DECK_Y + 2, cz + 1, soul=False, hanging=False, zone=ZONE)
    world.lantern(cx + 3, DECK_Y + 2, cz + 3, soul=False, hanging=False, zone=ZONE)

    # 4. Compact alpine snow pines & cozy barrel/crate accents along the outer rim
    for px, pz, ph in (
        (cx - 18, cz - 6, 7),
        (cx - 3, cz - 19, 8),
        (cx + 15, cz - 11, 7),
        (cx - 17, cz + 13, 6),
    ):
        inside, edge_d, _ = island_contains(ISL, px, pz, margin=2.0)
        if inside:
            _build_snow_pine(world, px, pz, h=ph)

    # Barrel & crate clusters beside the cottages & well (tucked out of PvP center)
    for bx, bz in ((cx - 4, cz - 11), (cx - 3, cz - 11), (cx + 12, cz - 9)):
        world.set(bx, DECK_Y + 1, bz, "barrel", ZONE)
    world.set(cx - 4, DECK_Y + 2, cz - 11, "barrel", ZONE)

    # Warm village lampposts framing the frozen stream & plaza edge
    for lx, lz in ((cx - 12, cz + 1), (cx + 2, cz + 14), (cx - 2, cz - 9)):
        place_pillar_lantern(
            world,
            lx,
            lz,
            base_y=DECK_Y,
            post_block="spruce_fence",
            base_block="cobblestone",
            soul=False,
            height=3,
            zone=ZONE,
        )

    # Frozen stream cascade crystal teeth where the stream reaches the S/SE rim (clamped y >= 0)
    for dx in range(-2, 4):
        wx = cx + 18 + dx
        for dz in range(0, 6):
            wz = cz + 8 + dz
            if world.get(wx, DECK_Y, wz) in ("minecraft:blue_ice", "minecraft:packed_ice", "minecraft:light_blue_stained_glass"):
                # Accent subtle crystalline rim boulders beside stream exit
                if value_noise_2d(wx * 0.5, wz * 0.5, seed=199) > 0.72:
                    world.set(wx, DECK_Y + 1, wz, "light_blue_stained_glass", ZONE, overwrite=False)
