"""Specialized Districts: Blacksmith Forge & Waterwheel, Enchanter Cottage-Tower & Relic,
Harbor Pier / Moored Cog / Lighthouse / Grotto & Pond Fishing Spots, and Cavern Dungeon Descent.

Zones emitted:
  - 07_Blacksmith_Forge_And_Waterwheel
  - 08_Enchanter_Tower_And_Relic
  - 09_Harbor_Fishing_And_Lighthouse
  - 10_Dungeon_Cavern
"""
from __future__ import annotations

import math
import random
from typing import List, Tuple

from voxel_engine import (
    VoxelWorld,
    build_lantern_post,
    build_market_stall,
    build_pennant_flag,
)

WATER_Y = 44

Z_SMITH = "07_Blacksmith_Forge_And_Waterwheel"
Z_ENCH = "08_Enchanter_Tower_And_Relic"
Z_HARBOR = "09_Harbor_Fishing_And_Lighthouse"
Z_DUNGEON = "10_Dungeon_Cavern"


# ---------------------------------------------------------------------------
# 07: Blacksmith Lava Forge, Chimney, Anvil Yard & Turning Waterwheel
# ---------------------------------------------------------------------------

def build_blacksmith_and_waterwheel(world: VoxelWorld) -> None:
    by = 51
    # Level cobbled yard (X:-46..-26, Z:-14..8)
    for z in range(-14, 9):
        for x in range(-46, -25):
            # Don't pave over the millstream (X >= -24 near Z=2..10)
            if x >= -24:
                continue
            world.set(x, by - 1, z, "stone_bricks", Z_SMITH)
            world.set(x, by, z, "cobblestone" if (x + z) % 3 else "andesite", Z_SMITH)
            for hy in range(1, 16):
                world.clear(x, by + hy, z)

    # Main Smithy Building (X:-45..-33, Z:-12..2)
    x0, x1, z0, z1 = -45, -33, -12, 2
    for y in range(by + 1, by + 6):
        for z in range(z0, z1 + 1):
            for x in range(x0, x1 + 1):
                if x in (x0, x1) or z in (z0, z1):
                    is_corner = x in (x0, x1) and z in (z0, z1)
                    b = "spruce_log[axis=y]" if is_corner else ("cobblestone" if (x + y + z) % 3 else "stone_bricks")
                    world.set(x, y, z, b, Z_SMITH)
                elif y == by + 1:
                    world.set(x, y, z, "cobblestone", Z_SMITH)

    # Wide open Forge Front Arch facing East onto Anvil Courtyard
    world.clear_box(x1, by + 1, -8, x1, by + 4, -2)
    world.set(x1, by + 4, -8, "spruce_stairs[facing=south,half=top]", Z_SMITH)
    world.set(x1, by + 4, -2, "spruce_stairs[facing=north,half=top]", Z_SMITH)

    # Upper Half-Timbered Story (Y=57..61) overhanging 1 block with calcite + spruce framing
    for y in range(by + 6, by + 10):
        for z in range(z0 - 1, z1 + 2):
            for x in range(x0 - 1, x1 + 2):
                if x in (x0 - 1, x1 + 1) or z in (z0 - 1, z1 + 1):
                    frame = (x in (x0 - 1, x1 + 1) and z in (z0 - 1, z1 + 1)) or y == by + 6 or (x in (x0 - 1, x1 + 1) and z == -5) or (z in (z0 - 1, z1 + 1) and x == -39)
                    world.set(x, y, z, "spruce_log[axis=y]" if frame else "calcite", Z_SMITH)
                elif y == by + 6:
                    world.set(x, y, z, "spruce_planks", Z_SMITH)
    # Glowing upper windows
    for wz in (-9, -1):
        world.set(x1 + 1, by + 8, wz, "yellow_stained_glass_pane", Z_SMITH)
        world.set(x1, by + 8, wz, "ochre_froglight", Z_SMITH)

    # Steep Red-Terracotta / Spruce Overhanging Gable Roof (ridge along Z)
    cx = (x0 + x1) / 2.0
    half = (x1 - x0) / 2.0 + 1.0
    eave_y = by + 10
    for z in range(z0 - 2, z1 + 3):
        is_gable = z in (z0 - 2, z1 + 2)
        for x in range(x0 - 2, x1 + 3):
            dist = abs(x - cx)
            ry = eave_y + int(round((half + 1.0 - dist) * 0.95))
            if is_gable:
                world.set(x, ry, z, "spruce_planks", Z_SMITH)
            else:
                b_stair = "spruce" if (abs(x - cx) > half - 0.5) else "brick"
                # Use terracotta/spruce mix (no unverified brick id risk: terracotta full + spruce stairs trim)
                if dist > half - 0.3:
                    world.stair(x, ry, z, "spruce", "east" if x < cx else "west", "bottom", Z_SMITH)
                elif x < cx:
                    world.set(x, ry, z, "red_terracotta" if (x + z) % 2 == 0 else "orange_terracotta", Z_SMITH)
                elif x > cx:
                    world.set(x, ry, z, "red_terracotta" if (x + z) % 2 == 0 else "orange_terracotta", Z_SMITH)
                else:
                    world.set(x, ry, z, "dark_oak_planks", Z_SMITH)
                world.set(x, ry - 1, z, "spruce_planks", Z_SMITH)
        if z in (z0 - 1, z1 + 1):
            for x in range(x0 - 1, x1 + 2):
                dist = abs(x - cx)
                ry = eave_y + int(round((half + 1.0 - dist) * 0.95))
                for y in range(eave_y, ry):
                    world.set(x, y, z, "spruce_log[axis=y]" if x == -39 else "calcite", Z_SMITH)

    # Tall Stone-Brick Forge Chimney (-43, 51..74, -5) with smoking campfire crown
    for y in range(by + 1, by + 23):
        for cz in (-7, -6, -5, -4, -3):
            for cx_c in (-45, -44, -43):
                is_edge = cx_c in (-45, -43) or cz in (-7, -3)
                if is_edge and not (y >= by + 20 and cx_c == -44 and cz == -5):
                    world.set(cx_c, y, cz, "cobblestone" if (y + cz) % 3 == 0 else "stone_bricks", Z_SMITH)
    world.fill(-45, by + 22, -7, -43, by + 22, -3, "cobblestone_wall", Z_SMITH)
    world.set(-44, by + 21, -5, "campfire[facing=east,lit=true,signal_fire=true]", Z_SMITH)

    # Roaring Lava Forge Hearth & Magma Quench Trench inside West wall
    world.fill(-43, by + 1, -8, -40, by + 1, -2, "polished_blackstone", Z_SMITH)
    world.fill(-43, by + 1, -7, -41, by + 1, -3, "lava", Z_SMITH)
    world.fill(-40, by + 1, -7, -40, by + 1, -3, "iron_bars", Z_SMITH)
    world.fill(-40, by + 2, -7, -40, by + 2, -3, "iron_bars", Z_SMITH)
    # Recessed magma ember trench leading out toward anvil yard
    for tx in range(-39, -31):
        world.set(tx, by, -5, "magma_block", Z_SMITH)
        world.set(tx, by + 1, -5, "iron_bars" if tx % 2 == 0 else "air", Z_SMITH)
    # Interior blast furnaces & forge glow
    world.set(-37, by + 1, -11, "blast_furnace[facing=south,lit=true]", Z_SMITH)
    world.set(-36, by + 1, -11, "blast_furnace[facing=south,lit=true]", Z_SMITH)
    world.set(-35, by + 1, -11, "furnace[facing=south,lit=true]", Z_SMITH)

    # Open Covered Anvil Courtyard (X:-32..-26, Z:-9..2) facing the Arched Bridge
    for px, pz in ((-27, -9), (-27, -5), (-27, 2), (-32, -9), (-32, 2)):
        for h in range(1, 5):
            world.set(px, by + h, pz, "spruce_fence" if h < 4 else "spruce_log[axis=y]", Z_SMITH)
    # Sloped awning roof over anvil yard
    for z in range(-9, 3):
        for x in range(-32, -26):
            ry = by + 5 if x <= -30 else by + 4
            world.set(x, ry, z, "spruce_slab[type=bottom]" if x == -27 else "spruce_planks", Z_SMITH)
    # Functional Blacksmith stations (Anvils, Smithing Table, Grindstone, Quench Cauldron)
    world.set(-29, by + 1, -7, "anvil[facing=north]", Z_SMITH)
    world.set(-29, by + 1, -3, "anvil[facing=south]", Z_SMITH)
    world.set(-31, by + 1, -7, "smithing_table", Z_SMITH)
    world.set(-31, by + 1, -3, "grindstone[facing=east,face=floor]", Z_SMITH)
    world.set(-30, by + 1, -1, "water_cauldron[level=3]", Z_SMITH)
    world.set(-31, by + 1, 0, "barrel[facing=up]", Z_SMITH)
    world.set(-31, by + 1, 1, "barrel[facing=up]", Z_SMITH)
    world.lantern(-27, by + 3, -5, soul=False, hanging=True, zone=Z_SMITH)
    world.lantern(-29, by + 3, -5, soul=False, hanging=True, zone=Z_SMITH)

    # Timber Mill Annex & Turning Waterwheel dipping into the Millstream!
    # Annex connects Smithy south-east edge to wheel axle at (-24, 50, 6)
    world.fill(-32, by - 3, 2, -25, by + 5, 9, "stone_bricks", Z_SMITH)
    world.fill(-31, by + 1, 3, -26, by + 4, 8, "spruce_planks", Z_SMITH)
    for z in range(2, 10):
        for x in range(-32, -24):
            ry = by + 6 if abs(z - 5.5) <= 2 else by + 5
            world.set(x, ry, z, "spruce_planks", Z_SMITH)
    # Axle protruding East directly over the Millstream
    for ax in range(-26, -21):
        world.set(ax, 50, 6, "spruce_log[axis=x]", Z_SMITH)
    # Waterwheel centered at (-23..-22, 50, 6), radius 4.2 (Y=46..54, Z=2..10)
    wcx, wcy, wcz = -22, 50, 6
    wheel_r = 4.2
    for dy in range(-5, 6):
        for dz in range(-5, 6):
            d = math.hypot(dy, dz)
            ang = math.atan2(dy, dz)
            # Solid rim + 8 radial spokes + protruding paddles
            is_rim = 3.2 <= d <= wheel_r
            is_spoke = d < 3.5 and (abs(math.sin(ang * 4.0)) < 0.22)
            if is_rim:
                world.set(wcx, wcy + dy, wcz + dz, "dark_oak_planks", Z_SMITH)
                world.set(wcx - 1, wcy + dy, wcz + dz, "spruce_planks", Z_SMITH)
                # Protruding paddles around rim
                if (int(round(ang * 8 / math.pi)) % 2 == 0) and d >= 3.7:
                    world.set(wcx + 1, wcy + dy, wcz + dz, "oak_planks", Z_SMITH)
            elif is_spoke:
                world.set(wcx, wcy + dy, wcz + dz, "spruce_log[axis=y]", Z_SMITH)
    # Splash foam beneath dipping bottom paddles
    for fz in (4, 5, 6, 7, 8):
        world.set(wcx, 46, fz, "white_stained_glass", Z_SMITH)
        world.set(wcx + 1, 46, fz, "water", "02_Water_And_Waterfalls")


# ---------------------------------------------------------------------------
# 08: Enchanter Half-Timbered Magic Cottage, Wizard Turret & Floating Relic
# (Faithful homage to Random/Screenshot 2026-12-22 015323.png)
# ---------------------------------------------------------------------------

def build_enchanter_tower_and_relic(world: VoxelWorld) -> None:
    ey = 54
    cx, cz = -34, 24
    x0, x1, z0, z1 = -40, -28, 18, 30

    # Level mossy stone garden pad
    for z in range(16, 33):
        for x in range(-47, -25):
            world.set(x, ey - 1, z, "cobblestone" if (x + z) % 2 else "stone_bricks", Z_ENCH)
            for hy in range(0, 18):
                world.clear(x, ey + hy, z)

    # Lower stone foundation story (Y=54..58)
    for y in range(ey, ey + 5):
        for z in range(z0, z1 + 1):
            for x in range(x0, x1 + 1):
                if x in (x0, x1) or z in (z0, z1):
                    is_corner = x in (x0, x1) and z in (z0, z1)
                    b = "spruce_log[axis=y]" if is_corner else ("mossy_cobblestone" if (x + y + z) % 4 == 0 else "stone_bricks")
                    world.set(x, y, z, b, Z_ENCH)
                elif y == ey:
                    world.set(x, y, z, "purple_wool" if math.hypot(x - cx, z - cz) <= 3.5 else "dark_oak_planks", Z_ENCH)

    # East front porch & grand arched doorway facing Spawn/Village
    world.clear_box(x1, ey + 1, cz - 1, x1, ey + 3, cz + 1)
    world.stair(x1 + 1, ey, cz - 1, "stone_brick", "west", "bottom", Z_ENCH)
    world.stair(x1 + 1, ey, cz, "stone_brick", "west", "bottom", Z_ENCH)
    world.stair(x1 + 1, ey, cz + 1, "stone_brick", "west", "bottom", Z_ENCH)
    world.stair(x1 + 2, ey - 1, cz, "stone_brick", "west", "bottom", Z_ENCH)
    # Front awning + standing soul-lantern post (echoing screenshot!)
    world.fill(x1 + 1, ey + 4, cz - 2, x1 + 2, ey + 4, cz + 2, "spruce_slab[type=bottom]", Z_ENCH)
    world.set(x1 + 2, ey + 1, cz - 2, "spruce_fence", Z_ENCH)
    world.set(x1 + 2, ey + 2, cz - 2, "spruce_fence", Z_ENCH)
    world.set(x1 + 2, ey + 3, cz - 2, "spruce_fence", Z_ENCH)
    world.set(x1 + 2, ey + 1, cz + 2, "spruce_fence", Z_ENCH)
    world.set(x1 + 2, ey + 2, cz + 2, "spruce_fence", Z_ENCH)
    world.set(x1 + 2, ey + 3, cz + 2, "spruce_fence", Z_ENCH)
    build_lantern_post(world, x1 + 4, ey, cz - 3, soul=True, facing="west", zone=Z_ENCH)

    # Upper Half-Timbered Story (Y=59..63) with proud spruce X-bracing & recessed calcite
    for y in range(ey + 5, ey + 10):
        for z in range(z0 - 1, z1 + 2):
            for x in range(x0 - 1, x1 + 2):
                if x in (x0 - 1, x1 + 1) or z in (z0 - 1, z1 + 1):
                    edge = (x in (x0 - 1, x1 + 1) and z in (z0 - 1, z1 + 1)) or y == ey + 5 or y == ey + 9
                    mid = (x in (x0 - 1, x1 + 1) and z in (cz - 2, cz + 2)) or (z in (z0 - 1, z1 + 1) and x in (cx - 2, cx + 2))
                    world.set(x, y, z, "spruce_log[axis=y]" if (edge or mid) else "calcite", Z_ENCH)
    # Recessed leaded windows with glowing arcane tint + flower boxes (pitcher_plant / allium!)
    for wz in (cz - 4, cz, cz + 4):
        if wz == cz:
            for wy in range(ey + 6, ey + 9):
                world.set(x1 + 1, wy, wz, "light_blue_stained_glass_pane", Z_ENCH)
                world.set(x1, wy, wz, "purple_stained_glass", Z_ENCH)
            world.set(x1 + 2, ey + 6, wz, "pitcher_plant", Z_ENCH)
            world.set(x1 + 2, ey + 5, wz, "spruce_trapdoor[facing=east,half=top,open=false]", Z_ENCH)
        else:
            world.set(x1 + 1, ey + 7, wz, "white_stained_glass_pane", Z_ENCH)
            world.set(x1 + 2, ey + 7, wz, "allium", Z_ENCH)
            world.set(x1 + 2, ey + 6, wz, "spruce_trapdoor[facing=east,half=top,open=false]", Z_ENCH)

    # Steep Curving Overhanging Deepslate-Tile Roof peaking ~Y=71 (signature silhouette!)
    eave_y = ey + 10
    half_z = (z1 - z0) / 2.0 + 1.0
    for x in range(x0 - 2, x1 + 3):
        is_gable = x in (x0 - 2, x1 + 2)
        for z in range(z0 - 2, z1 + 3):
            dist = abs(z - cz)
            t = max(0.0, (half_z + 1.0 - dist) / (half_z + 1.0))
            ry = eave_y + int(round((t ** 1.18) * 10.5))
            if is_gable:
                world.set(x, ry, z, "cobbled_deepslate", Z_ENCH)
            else:
                b = "deepslate_tiles" if (x + z) % 3 else "cobbled_deepslate"
                world.set(x, ry, z, b, Z_ENCH)
                world.set(x, ry - 1, z, "deepslate_bricks", Z_ENCH)
        if x in (x0 - 1, x1 + 1):
            for z in range(z0 - 1, z1 + 2):
                dist = abs(z - cz)
                t = max(0.0, (half_z + 1.0 - dist) / (half_z + 1.0))
                ry = eave_y + int(round((t ** 1.18) * 10.5))
                for y in range(eave_y, ry):
                    # Upper gable pitcher-plant display window with proud spruce frame!
                    if x == x1 + 1 and abs(z - cz) <= 1 and eave_y + 1 <= y <= eave_y + 4:
                        if y == eave_y + 4 and abs(z - cz) == 1:
                            world.set(x, y, z, "spruce_log[axis=z]", Z_ENCH)
                        elif y == eave_y + 1 and abs(z - cz) == 1:
                            world.set(x, y, z, "spruce_log[axis=y]", Z_ENCH)
                        else:
                            world.set(x, y, z, "light_blue_stained_glass_pane" if y > eave_y + 1 else "white_stained_glass_pane", Z_ENCH)
                    else:
                        world.set(x, y, z, "spruce_log[axis=y]" if abs(z - cz) == 2 else "calcite", Z_ENCH)
    # Pitcher plant visible inside upper gable arch
    world.set(x1, eave_y + 2, cz, "pitcher_plant", Z_ENCH)
    world.set(x1, eave_y + 1, cz, "moss_block", Z_ENCH)

    # Walkable Enchanting Room Interior
    world.set(cx, ey + 1, cz, "enchanting_table", Z_ENCH)
    # Ring of 16+ bookshelves (gap of 1 around table for full level-30 enchanting!)
    for ox, oz in (
        (-2, -2), (-1, -2), (0, -2), (1, -2), (2, -2),
        (-2, 2), (-1, 2), (0, 2), (1, 2), (2, 2),
        (-2, -1), (-2, 0), (-2, 1),
        (2, -1), (2, 1),
    ):
        world.set(cx + ox, ey + 1, cz + oz, "bookshelf" if (ox + oz) % 2 == 0 else "chiseled_bookshelf", Z_ENCH)
        if abs(ox) == 2 or oz in (-2, 2):
            world.set(cx + ox, ey + 2, cz + oz, "bookshelf", Z_ENCH)
    world.set(cx - 1, ey + 1, cz - 1, "brewing_stand", Z_ENCH)
    world.set(cx + 1, ey + 1, cz - 1, "lectern[facing=south,has_book=true]", Z_ENCH)
    world.set(cx - 1, ey + 1, cz + 1, "amethyst_cluster[facing=up]", Z_ENCH)
    world.chain(cx, ey + 5, ey + 8, cz, zone=Z_ENCH)
    world.lantern(cx, ey + 4, cz, soul=True, hanging=True, zone=Z_ENCH)

    # Attached Octagonal Wizard Turret (-43, 54..76, 29)
    tx, tz = -43, 29
    world.cylinder(tx, ey, ey + 14, tz, 4.2, "stone_bricks", Z_ENCH, hollow=True)
    world.cylinder(tx, ey + 14, ey + 15, tz, 4.9, "spruce_planks", Z_ENCH, hollow=True)
    # Glowing arcane lancet windows up the turret
    for wy in (ey + 4, ey + 9):
        for ox, oz in ((4, 0), (-4, 0), (0, 4), (0, -4)):
            world.set(tx + ox, wy, tz + oz, "purple_stained_glass_pane", Z_ENCH)
            world.set(tx + ox, wy + 1, tz + oz, "purple_stained_glass_pane", Z_ENCH)
    # Pointed Deepslate-Tile Spire crowning the turret (Y=69..79)
    for i in range(11):
        t = i / 10.0
        r = 5.2 * ((1.0 - t) ** 0.80)
        ir = int(math.ceil(r))
        y = ey + 15 + i
        for dz in range(-ir, ir + 1):
            for dx in range(-ir, ir + 1):
                d = math.hypot(dx, dz)
                if d <= r + 0.35 and (i == 10 or d >= r - 1.15):
                    world.set(tx + dx, y, tz + dz, "gold_block" if i == 10 else ("cobbled_deepslate" if i % 3 == 0 else "deepslate_tiles"), Z_ENCH)
    # Open iron/amethyst finial cradle below the floating relic
    world.set(tx, ey + 26, tz, "amethyst_block", Z_ENCH)

    # Subtle Floating Arcane Crystal Relic hovering above turret at (-43, 86, 29)!
    rx, ry, rz = tx, ey + 32, tz
    for dy in range(-3, 4):
        rad = max(0.0, 2.2 - abs(dy) * 0.68)
        ir = int(math.ceil(rad))
        for dz in range(-ir, ir + 1):
            for dx in range(-ir, ir + 1):
                if abs(dx) + abs(dz) <= rad + 0.25:
                    if dy == 0 and dx == 0 and dz == 0:
                        b = "sea_lantern"
                    elif (abs(dx) + abs(dy) + abs(dz)) % 3 == 0:
                        b = "budding_amethyst"
                    else:
                        b = "amethyst_block"
                    world.set(rx + dx, ry + dy, rz + dz, b, Z_ENCH)
    # Two delicate tilted orbit rings around the crystal relic
    for i in range(28):
        ang = (i / 28.0) * math.tau
        ox = int(round(math.cos(ang) * 4.2))
        oz = int(round(math.sin(ang) * 4.2))
        oy = int(round(math.sin(ang) * 1.4))
        world.set(rx + ox, ry + oy, rz + oz, "gold_block" if i % 7 == 0 else "dark_prismarine", Z_ENCH)
        ox2 = int(round(math.cos(ang) * 3.8))
        oz2 = int(round(math.sin(ang) * 3.8))
        oy2 = int(round(-math.cos(ang) * 1.6))
        world.set(rx + ox2, ry + oy2, rz + oz2, "crying_obsidian" if i % 5 == 0 else "purple_stained_glass", Z_ENCH)
    # Floating crystal tips above & below
    world.set(rx, ry + 4, rz, "amethyst_cluster[facing=up]", Z_ENCH)
    world.set(rx, ry - 4, rz, "amethyst_cluster[facing=down]", Z_ENCH)


# ---------------------------------------------------------------------------
# 09: Harbor Quay, Main Fishing Pier, Moored Cog, Lighthouse, Grotto & Upper Pond
# ---------------------------------------------------------------------------

def build_harbor_fishing_and_lighthouse(world: VoxelWorld) -> None:
    qy = 46

    # Curved stone-brick & oak-plank Harbor Quay along Z=27..33, X=-20..24
    for z in range(27, 34):
        for x in range(-20, 25):
            if z == 33 and (x < -16 or x > 20):
                continue
            for py in range(38, qy):
                world.set(x, py, z, "mossy_stone_bricks" if py < 43 else "stone_bricks", Z_HARBOR)
            world.set(x, qy, z, "oak_planks" if z >= 30 else "stone_bricks", Z_HARBOR)
            for hy in range(1, 7):
                world.clear(x, qy + hy, z)
    # Spruce harbor pilings driven down into lagoon bed
    for px in range(-18, 23, 6):
        for py in range(37, qy + 1):
            world.set(px, py, 33, "spruce_log[axis=y]", Z_HARBOR)
        world.set(px, qy + 1, 33, "spruce_fence", Z_HARBOR)

    # 3 Fishmonger / Sell Stalls along West Quay
    build_market_stall(world, -15, qy + 1, 30, facing="south", stripe_color="cyan_wool", zone=Z_HARBOR)
    build_market_stall(world, -9, qy + 1, 30, facing="south", stripe_color="orange_wool", zone=Z_HARBOR)
    build_market_stall(world, -3, qy + 1, 30, facing="south", stripe_color="blue_wool", zone=Z_HARBOR)

    # Grand T-Shaped Main Fishing Pier extending South into the Lagoon (Z=33..52)
    # Stem (X=-3..3, Z=33..46)
    for z in range(33, 47):
        for x in range(-3, 4):
            world.set(x, qy, z, "spruce_planks" if abs(x) == 3 else "oak_planks", Z_HARBOR)
            for hy in range(1, 6):
                world.clear(x, qy + hy, z)
            if abs(x) == 3 and z % 4 == 0:
                for py in range(37, qy + 1):
                    world.set(x, py, z, "spruce_log[axis=y]", Z_HARBOR)
                world.set(x, qy + 1, z, "spruce_fence", Z_HARBOR)
                if z in (36, 44):
                    world.lantern(x, qy + 2, z, soul=False, hanging=False, zone=Z_HARBOR)
    # Wide T-Head Casting Deck (X=-11..11, Z=47..52)
    for z in range(47, 53):
        for x in range(-11, 12):
            world.set(x, qy, z, "spruce_planks" if (x in (-11, 11) or z in (47, 52)) else "oak_planks", Z_HARBOR)
            for hy in range(1, 6):
                world.clear(x, qy + hy, z)
    # Support pilings + corner posts + open casting rails + tackle props
    for px, pz in ((-11, 47), (-11, 52), (-5, 52), (5, 52), (11, 47), (11, 52)):
        for py in range(37, qy + 1):
            world.set(px, py, pz, "spruce_log[axis=y]", Z_HARBOR)
        world.set(px, qy + 1, pz, "spruce_fence", Z_HARBOR)
        world.lantern(px, qy + 2, pz, soul=False, hanging=False, zone=Z_HARBOR)
    world.set(-9, qy + 1, 48, "barrel[facing=up]", Z_HARBOR)
    world.set(-8, qy + 1, 48, "chest[facing=south]", Z_HARBOR)
    world.set(-10, qy + 1, 49, "spruce_stairs[facing=east,half=bottom]", Z_HARBOR)

    # Wooden Cargo / Catch Hoist Crane on East Pier Corner (8, 46..55, 49)
    for y in range(qy + 1, qy + 9):
        world.set(8, y, 49, "spruce_log[axis=y]", Z_HARBOR)
    for k in range(1, 5):
        world.set(8 + k, qy + 8, 49, "spruce_log[axis=x]", Z_HARBOR)
    world.chain(12, qy + 4, qy + 7, 49, zone=Z_HARBOR)
    world.set(12, qy + 3, 49, "barrel[facing=up]", Z_HARBOR)

    # -----------------------------------------------------------------------
    # Moored Medieval Fishing Boat (Cog) floating in East Lagoon (18, 44, 46)
    # -----------------------------------------------------------------------
    bcx, bcz = 18, 45
    # Curved hull oriented N-S (Z=39..51, width 7 at beam)
    for dz in range(-6, 7):
        t = abs(dz) / 6.0
        half_w = 3.2 * (1.0 - (t ** 1.7))
        iw = int(round(half_w))
        z = bcz + dz
        for dx in range(-iw, iw + 1):
            x = bcx + dx
            # Hull keel & bottom
            world.set(x, WATER_Y - 1, z, "dark_oak_planks", Z_HARBOR)
            if abs(dx) == iw or abs(dz) >= 5:
                world.set(x, WATER_Y, z, "spruce_planks", Z_HARBOR)
                world.set(x, WATER_Y + 1, z, "dark_oak_planks", Z_HARBOR)
                if dz >= 4:  # Raised stern castle
                    world.set(x, WATER_Y + 2, z, "spruce_planks", Z_HARBOR)
                    world.set(x, WATER_Y + 3, z, "spruce_fence", Z_HARBOR)
            else:
                world.set(x, WATER_Y, z, "oak_planks", Z_HARBOR)
                # Clear water inside hull
                world.clear(x, WATER_Y + 1, z)
    # Bowsprit & deck props
    for i in range(1, 5):
        world.set(bcx, WATER_Y + 1 + (1 if i >= 3 else 0), bcz - 6 - i, "spruce_log[axis=z]", Z_HARBOR)
    world.set(bcx - 1, WATER_Y + 1, bcz + 2, "barrel[facing=up]", Z_HARBOR)
    world.set(bcx + 1, WATER_Y + 1, bcz + 2, "chest[facing=north]", Z_HARBOR)
    world.lantern(bcx, WATER_Y + 3, bcz + 5, soul=False, hanging=False, zone=Z_HARBOR)
    # Central Mast + Billowing Curved White Wool Square Sail + Yellow Pennant
    for y in range(WATER_Y + 1, WATER_Y + 14):
        world.set(bcx, y, bcz, "spruce_log[axis=y]", Z_HARBOR)
    # Horizontal yardarms
    for dx in range(-4, 5):
        world.set(bcx + dx, WATER_Y + 11, bcz - 1, "spruce_fence", Z_HARBOR)
        world.set(bcx + dx, WATER_Y + 4, bcz - 1, "spruce_fence", Z_HARBOR)
    # Billowing white sail with subtle medieval blue cross stripe
    for dy in range(4, 12):
        bulge = -2 if 6 <= dy <= 9 else -1
        for dx in range(-4, 5):
            if abs(dx) == 4 and (dy == 4 or dy == 11):
                continue
            sx = bcx + dx
            sz = bcz + bulge - (1 if abs(dx) <= 1 and 6 <= dy <= 9 else 0)
            b = "blue_wool" if (dx == 0 or dy == 8) else "white_wool"
            world.set(sx, WATER_Y + dy, sz, b, Z_HARBOR)
    build_pennant_flag(world, bcx, WATER_Y + 13, bcz, color="yellow_wool", direction="east", length=4, zone=Z_HARBOR)

    # -----------------------------------------------------------------------
    # Coastal Striped Medieval Lighthouse (37, 47..80, 43) (a7e1ad43 blend)
    # -----------------------------------------------------------------------
    lx, ly, lz = 37, 47, 43
    # Solid stone cliff base pad
    world.cylinder(lx, ly - 5, ly, lz, 6.2, "stone_bricks", Z_HARBOR, hollow=False)
    world.cylinder(lx, ly + 1, ly + 6, lz, 4.8, "stone_bricks", Z_HARBOR, hollow=True)
    # West doorway facing the Angler Jetty
    world.clear_box(lx - 5, ly + 1, lz - 1, lx - 3, ly + 3, lz + 1)
    # Striped weathered red-terracotta / calcite tapering shaft (Y=54..69)
    for y in range(ly + 7, ly + 23):
        t = (y - (ly + 7)) / 16.0
        r = 4.0 - t * 0.75
        stripe_red = ((y - (ly + 7)) // 4) % 2 == 0
        block = "red_terracotta" if stripe_red else "calcite"
        world.cylinder(lx, y, y, lz, r, block, Z_HARBOR, hollow=True)
        if y % 4 == 2:
            world.set(lx, y, lz + int(round(r)), "yellow_stained_glass_pane", Z_HARBOR)
            world.set(lx - int(round(r)), y, lz, "yellow_stained_glass_pane", Z_HARBOR)
    # Corbelled stone gallery deck + iron railing
    world.cylinder(lx, ly + 23, ly + 23, lz, 4.4, "stone_bricks", Z_HARBOR, hollow=False)
    world.cylinder(lx, ly + 24, ly + 24, lz, 4.4, "iron_bars", Z_HARBOR, hollow=True)
    # Lantern room with bright sea_lantern / glowstone / ochre_froglight beacon core
    world.cylinder(lx, ly + 24, ly + 27, lz, 2.4, "white_stained_glass", Z_HARBOR, hollow=True)
    world.fill(lx - 1, ly + 24, lz - 1, lx + 1, ly + 27, lz + 1, "sea_lantern", Z_HARBOR)
    world.set(lx, ly + 25, lz, "glowstone", Z_HARBOR)
    world.set(lx, ly + 26, lz, "ochre_froglight", Z_HARBOR)
    # Oxidized-copper conical cap + yellow pennant
    for i in range(6):
        r = 3.6 * ((1.0 - i / 5.5) ** 0.75)
        world.cylinder(lx, ly + 28 + i, ly + 28 + i, lz, r, "oxidized_copper" if i % 2 == 0 else "deepslate_tiles", Z_HARBOR, hollow=(i < 5))
    build_pennant_flag(world, lx, ly + 34, lz, color="yellow_wool", direction="east", length=4, zone=Z_HARBOR)

    # Lower Lighthouse Angler Jetty extending West into Lagoon (X=24..32, Z=41..45)
    for x in range(24, 33):
        for z in range(41, 46):
            world.set(x, qy, z, "oak_planks", Z_HARBOR)
            for hy in range(1, 5):
                world.clear(x, qy + hy, z)
    for px in (24, 28, 32):
        for pz in (41, 45):
            for py in range(38, qy + 1):
                world.set(px, py, pz, "spruce_log[axis=y]", Z_HARBOR)
    world.lantern(24, qy + 1, 41, soul=False, hanging=False, zone=Z_HARBOR)
    world.lantern(24, qy + 1, 45, soul=False, hanging=False, zone=Z_HARBOR)
    world.set(27, qy + 1, 42, "barrel[facing=up]", Z_HARBOR)

    # -----------------------------------------------------------------------
    # Secret Waterfall Grotto Fishing Deck (-18, 47, -23)
    # -----------------------------------------------------------------------
    for z in range(-26, -20):
        for x in range(-20, -15):
            world.set(x, 46, z, "mossy_stone_bricks", Z_HARBOR)
            world.set(x, 47, z, "spruce_planks" if x == -20 else "mossy_cobblestone", Z_HARBOR)
            for hy in range(48, 52):
                world.clear(x, hy, z)
    world.lantern(-19, 48, -25, soul=True, hanging=False, zone=Z_HARBOR)
    world.lantern(-19, 48, -21, soul=True, hanging=False, zone=Z_HARBOR)
    world.set(-16, 48, -24, "barrel[facing=up]", Z_HARBOR)
    world.set(-16, 48, -23, "chest[facing=west]", Z_HARBOR)

    # -----------------------------------------------------------------------
    # Upper Alpine Spring Pond Fishing Dock (-13, 59, -35)
    # -----------------------------------------------------------------------
    for z in range(-37, -32):
        for x in range(-16, -11):
            world.set(x, 58, z, "spruce_planks" if z == -37 else "oak_planks", Z_HARBOR)
            for hy in range(59, 64):
                world.clear(x, hy, z)
    for px, pz in ((-16, -37), (-11, -37)):
        for py in range(54, 60):
            world.set(px, py, pz, "spruce_log[axis=y]", Z_HARBOR)
        world.lantern(px, 60, pz, soul=False, hanging=False, zone=Z_HARBOR)
    world.set(-12, 59, -33, "barrel[facing=up]", Z_HARBOR)
    world.set(-14, 59, -33, "spruce_stairs[facing=north,half=bottom]", Z_HARBOR)


# ---------------------------------------------------------------------------
# 10: Ruined Bastion Gatehouse & Carved Cavern Dungeon Descent
# (Homage to SpawnImages/7f1b82bd2bbd259f742de084c1863c24.jpg)
# ---------------------------------------------------------------------------

def build_dungeon_cavern(world: VoxelWorld) -> None:
    rng = random.Random(666)
    gy = 52

    # 1) Ruined Medieval Bastion Gatehouse at (28, 52, -20) facing SW toward Spawn
    for tx, tz in ((24, -22), (31, -17)):
        for y in range(gy, gy + 12):
            for oz in range(-2, 3):
                for ox in range(-2, 3):
                    if abs(ox) == 2 or abs(oz) == 2:
                        b = "mossy_stone_bricks" if rng.random() < 0.35 else ("cracked_stone_bricks" if rng.random() < 0.35 else "stone_bricks")
                        world.set(tx + ox, y, tz + oz, b, Z_DUNGEON)
        # Crenellations + soul-fire brazier atop tower
        for oz in range(-2, 3):
            for ox in range(-2, 3):
                if (abs(ox) == 2 or abs(oz) == 2) and (ox + oz) % 2 == 0:
                    world.set(tx + ox, gy + 12, tz + oz, "deepslate_bricks", Z_DUNGEON)
        world.set(tx, gy + 12, tz, "soul_campfire[facing=south,lit=true]", Z_DUNGEON)

    # Spanning Gothic Gatehouse Arch + Raised Iron Portcullis Teeth
    world.line(25, gy + 7, -21, 30, gy + 7, -18, "deepslate_bricks", Z_DUNGEON, thickness=2)
    world.line(25, gy + 6, -21, 30, gy + 6, -18, "iron_bars", Z_DUNGEON)
    world.clear_box(25, gy + 1, -21, 30, gy + 5, -18)
    # Flanking entrance soul braziers
    world.set(25, gy + 1, -19, "polished_blackstone", Z_DUNGEON)
    world.set(25, gy + 2, -19, "soul_lantern[hanging=false]", Z_DUNGEON)
    world.set(29, gy + 1, -16, "polished_blackstone", Z_DUNGEON)
    world.set(29, gy + 2, -16, "soul_lantern[hanging=false]", Z_DUNGEON)

    # 2) Carved Vaulted Underground Cavern Chamber inside NE Mountain (X=32..61, Y=42..65, Z=-46..-18)
    ccx, ccy, ccz = 46, 52, -32
    rx, ry, rz = 15.0, 13.0, 13.0
    for y in range(41, 66):
        for z in range(-47, -17):
            for x in range(30, 62):
                d = math.sqrt(((x - ccx) / rx) ** 2 + ((y - ccy) / ry) ** 2 + ((z - ccz) / rz) ** 2)
                if d <= 0.96:
                    world.clear(x, y, z)
                elif d <= 1.12:
                    r = rng.random()
                    if y < 46:
                        b = "blackstone" if r < 0.4 else "deepslate"
                    elif y > 57:
                        b = "deepslate" if r < 0.5 else "tuff"
                    else:
                        b = "cobbled_deepslate" if r < 0.5 else "stone"
                    world.set(x, y, z, b, Z_DUNGEON)

    # Ensure staircase tunnel from Bastion Gate (28, 52, -20) -> Cavern Bridge (39, 45, -28)
    steps = 16
    for i in range(steps + 1):
        t = i / steps
        cx = int(round(28 + (39 - 28) * t))
        cy = int(round(52 + (45 - 52) * t))
        cz = int(round(-20 + (-28 - -20) * t))
        for oz in range(-2, 3):
            for ox in range(-2, 3):
                world.set(cx + ox, cy, cz + oz, "deepslate_bricks" if (ox + oz) % 2 == 0 else "stone_bricks", Z_DUNGEON)
                for hy in range(1, 6):
                    world.clear(cx + ox, cy + hy, cz + oz)
                # Ensure rock wall cap above tunnel ONLY outside the main vaulted cavern (cx <= 33)
                if cx + ox <= 33:
                    world.set(cx + ox, cy + 6, cz + oz, "deepslate", Z_DUNGEON, overwrite=False)

    # 3) Glowing Cavern Floor: Dual Subterranean Water Pool (North) & Lava Fissures (South-East)
    for z in range(-43, -21):
        for x in range(34, 58):
            if math.hypot((x - ccx) / 13.0, (z - ccz) / 11.2) > 0.96:
                continue
            if z <= -34 and x <= 48:
                # Subterranean glowing water pool (7f1b82bd!)
                world.set(x, 42, z, "prismarine_bricks" if (x + z) % 4 == 0 else "deepslate", Z_DUNGEON)
                world.set(x, 43, z, "sea_lantern" if (x == 42 and z == -37) else "water", Z_DUNGEON)
            elif z >= -26 and x >= 40:
                # Glowing lava fissure pool bordered by blackstone & magma
                if math.hypot(x - 47, z + 23) <= 3.6:
                    world.set(x, 42, z, "magma_block", Z_DUNGEON)
                    world.set(x, 43, z, "lava", Z_DUNGEON)
                else:
                    world.set(x, 43, z, "magma_block" if rng.random() < 0.28 else "blackstone", Z_DUNGEON)
            else:
                world.set(x, 43, z, "deepslate" if rng.random() < 0.6 else "tuff", Z_DUNGEON)

    # 4) Subterranean Stone-Brick Bridge & Dungeon Party Staging Platform (Y=45)
    # Bridge: X=38..44, Z=-31..-27
    for z in range(-32, -26):
        for x in range(37, 45):
            world.set(x, 45, z, "stone_bricks" if (x + z) % 2 == 0 else "polished_deepslate", Z_DUNGEON)
            if z in (-32, -27):
                world.set(x, 46, z, "deepslate_brick_wall", Z_DUNGEON)
            for hy in range(46, 51):
                if z not in (-32, -27) or hy > 46:
                    world.clear(x, hy, z)
    # Spacious Dungeon Party Staging Platform directly in front of Rune Portal (X=44..51, Z=-37..-27, Y=45)
    for z in range(-37, -26):
        for x in range(44, 52):
            world.set(x, 44, z, "deepslate_bricks", Z_DUNGEON)
            world.set(x, 45, z, "polished_blackstone_bricks" if (x + z) % 2 == 0 else "deepslate_tiles", Z_DUNGEON)
            for hy in range(46, 55):
                world.clear(x, hy, z)
    # Soul lanterns on staging corners
    for lx, lz in ((44, -36), (44, -27), (51, -36), (51, -27)):
        world.set(lx, 46, lz, "polished_blackstone", Z_DUNGEON)
        world.lantern(lx, 47, lz, soul=True, hanging=False, zone=Z_DUNGEON)

    # 5) Monumental Pointed Gothic Dungeon Rune Portal at (53, 45, -32), facing West (-X)
    px = 53
    for y in range(45, 59):
        for z in range(-38, -25):
            dz = abs(z + 31.5)
            # Pointed Gothic arch curve for outer frame & glowing inner portal!
            arch_outer = 5.4 - max(0, y - 52) * 0.72
            arch_inner = 3.2 - max(0, y - 51) * 0.55
            if dz <= arch_outer and y <= 58:
                in_core = (46 <= y <= 56) and dz <= arch_inner and arch_inner >= 0.4
                if in_core:
                    b = "magenta_stained_glass" if (y + z) % 3 == 0 else "purple_stained_glass"
                    world.set(px, y, z, b, Z_DUNGEON)
                    world.set(px + 1, y, z, "crying_obsidian", Z_DUNGEON)
                else:
                    b = "gilded_blackstone" if (y == 57 and dz < 1.2) else ("crying_obsidian" if (y + z) % 3 == 0 else ("amethyst_block" if (y + z) % 6 == 0 else "polished_blackstone"))
                    world.set(px, y, z, b, Z_DUNGEON)
                    if dz >= arch_inner:
                        world.set(px - 1, y, z, "deepslate_bricks", Z_DUNGEON)
    # Flanking soul-fire braziers before portal
    for bz in (-36, -27):
        world.set(px - 2, 46, bz, "gilded_blackstone", Z_DUNGEON)
        world.set(px - 2, 47, bz, "soul_campfire[facing=west,lit=true]", Z_DUNGEON)

    # 6) Dramatic Overhead Glowing Skylight Vents (7f1b82bd!) + Long Dripstone Stalactites + Hanging Soul Lanterns
    for vx, vz in ((43, -32), (49, -31)):
        for dy in range(60, 74):
            for ox in (-1, 0, 1):
                for oz in (-1, 0, 1):
                    if dy == 62:
                        world.set(vx + ox, dy, vz + oz, "glowstone" if (ox == 0 and oz == 0) else "iron_bars", Z_DUNGEON)
                    else:
                        world.clear(vx + ox, dy, vz + oz)

    # Small cave waterfall dropping into the North subterranean water pool
    for y in range(43, 61):
        world.set(40, y, -40, "water", Z_DUNGEON)
        world.set(41, y, -40, "water", Z_DUNGEON)

    # Hanging pointed_dripstone stalactites (dramatic 2-4 block clusters!)
    for z in range(-43, -21):
        for x in range(34, 54):
            if math.hypot((x - ccx) / 11.5, (z - ccz) / 9.5) > 0.9:
                continue
            if (x * 11 + z * 23) % 13 == 0:
                ceil_y = None
                for ty in range(54, 65):
                    if world.get(x, ty, z) is not None and world.get(x, ty - 1, z) is None:
                        ceil_y = ty - 1
                        break
                if ceil_y is not None:
                    dlen = rng.randint(2, 4)
                    for k in range(dlen):
                        thick = "tip" if k == dlen - 1 else ("frustum" if k == dlen - 2 else "base")
                        world.set(x, ceil_y - k, z, f"pointed_dripstone[vertical_direction=down,thickness={thick}]", Z_DUNGEON)
    for hx, hz in ((41, -29), (47, -34), (47, -29)):
        world.chain(hx, 52, 61, hz, zone=Z_DUNGEON)
        world.lantern(hx, 51, hz, soul=True, hanging=True, zone=Z_DUNGEON)
