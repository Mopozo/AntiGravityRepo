"""Central Spawn Plaza, Lantern Fountain Monument, Leaderboards Hall, Crates Vault Rotunda, and Hilltop Citadel Keep.

Zones emitted:
  - 04_Spawn_And_Leaderboards
  - 05_Crates_Sanctuary
  - 06_Hilltop_Citadel_Keep
"""
from __future__ import annotations

import math
import random
from typing import Dict, List, Tuple

from voxel_engine import (
    VoxelWorld,
    build_lantern_post,
    build_market_stall,
    build_pennant_flag,
)

Z_SPAWN = "04_Spawn_And_Leaderboards"
Z_CRATES = "05_Crates_Sanctuary"
Z_CASTLE = "06_Hilltop_Citadel_Keep"


def _stone_mix(rng: random.Random) -> str:
    r = rng.random()
    if r < 0.45:
        return "stone_bricks"
    if r < 0.65:
        return "andesite"
    if r < 0.80:
        return "mossy_stone_bricks"
    if r < 0.92:
        return "cracked_stone_bricks"
    return "cobblestone"


def _conical_roof(world: VoxelWorld, cx: int, y_base: int, cz: int, r_base: float, height: int, zone: str, trim: str = "stone_bricks") -> None:
    """Steep overhanging gothic conical deepslate-tile spire."""
    for i in range(height + 1):
        t = i / max(1, height)
        r = r_base * ((1.0 - t) ** 0.78)
        ir = int(math.ceil(r))
        y = y_base + i
        for dz in range(-ir, ir + 1):
            for dx in range(-ir, ir + 1):
                d = math.hypot(dx, dz)
                if d <= r + 0.35 and (i == height or d >= r - 1.15):
                    if i == 0:
                        b = trim
                    elif i == height:
                        b = "gold_block"
                    elif (dx + dz + i) % 5 == 0:
                        b = "cobbled_deepslate"
                    else:
                        b = "deepslate_tiles"
                    world.set(cx + dx, y, cz + dz, b, zone)


def _gable_roof(
    world: VoxelWorld,
    x0: int,
    x1: int,
    z0: int,
    z1: int,
    y_eave: int,
    ridge_axis: str,
    roof_block: str,
    stair_base: str,
    gable_fill: str,
    trim_block: str,
    zone: str,
) -> int:
    """Build a crisp steep overhanging gabled roof and return the ridge Y."""
    if ridge_axis == "x":
        cz = (z0 + z1) / 2.0
        half = (z1 - z0) / 2.0
        peak_h = int(math.ceil(half)) + 2
        for x in range(x0 - 1, x1 + 2):
            is_gable = x in (x0 - 1, x1 + 1)
            for z in range(z0 - 1, z1 + 2):
                dist = abs(z - cz)
                ry = y_eave + int(round((half + 1.0 - dist) * 1.15))
                if is_gable:
                    world.set(x, ry, z, trim_block, zone)
                else:
                    if z < cz:
                        world.stair(x, ry, z, stair_base, "south", "bottom", zone)
                    elif z > cz:
                        world.stair(x, ry, z, stair_base, "north", "bottom", zone)
                    else:
                        world.set(x, ry, z, roof_block, zone)
                    world.set(x, ry - 1, z, roof_block, zone)
            # Fill interior gable wall triangles
            if x in (x0, x1):
                for z in range(z0, z1 + 1):
                    dist = abs(z - cz)
                    ry = y_eave + int(round((half + 1.0 - dist) * 1.15))
                    for y in range(y_eave, ry):
                        world.set(x, y, z, gable_fill, zone)
        return y_eave + int(round((half + 1.0) * 1.15))
    else:
        cx = (x0 + x1) / 2.0
        half = (x1 - x0) / 2.0
        for z in range(z0 - 1, z1 + 2):
            is_gable = z in (z0 - 1, z1 + 1)
            for x in range(x0 - 1, x1 + 2):
                dist = abs(x - cx)
                ry = y_eave + int(round((half + 1.0 - dist) * 1.15))
                if is_gable:
                    world.set(x, ry, z, trim_block, zone)
                else:
                    if x < cx:
                        world.stair(x, ry, z, stair_base, "east", "bottom", zone)
                    elif x > cx:
                        world.stair(x, ry, z, stair_base, "west", "bottom", zone)
                    else:
                        world.set(x, ry, z, roof_block, zone)
                    world.set(x, ry - 1, z, roof_block, zone)
            if z in (z0, z1):
                for x in range(x0, x1 + 1):
                    dist = abs(x - cx)
                    ry = y_eave + int(round((half + 1.0 - dist) * 1.15))
                    for y in range(y_eave, ry):
                        world.set(x, y, z, gable_fill, zone)
        return y_eave + int(round((half + 1.0) * 1.15))


# ---------------------------------------------------------------------------
# 04: Spawn Plaza, Glowing Lantern Fountain & Leaderboards Hall
# ---------------------------------------------------------------------------

def build_spawn_and_leaderboards(world: VoxelWorld) -> None:
    rng = random.Random(42)
    sy = 52

    # Circular compass-rose medieval plaza (radius 13 around (0, 52, 0))
    for dz in range(-14, 15):
        for dx in range(-14, 15):
            d = math.hypot(dx, dz)
            if d > 13.5:
                continue
            # Clear headroom
            for hy in range(1, 10):
                world.clear(dx, sy + hy, dz)
            # Solid stone foundation down slightly
            world.set(dx, sy - 1, dz, "stone_bricks", Z_SPAWN)
            # Compass-rose mosaic pattern
            if d <= 1.2:
                b = "gold_block"
            elif d <= 2.6:
                b = "chiseled_stone_bricks"
            elif abs(dx) == 0 or abs(dz) == 0:
                b = "polished_andesite" if d <= 11.5 else "stone_bricks"
            elif abs(abs(dx) - abs(dz)) <= 0 and d <= 9.5:
                b = "polished_tuff"
            elif 4.5 <= d <= 5.5 or 9.2 <= d <= 10.2:
                b = "deepslate_bricks"
            elif d >= 12.2:
                b = "stone_bricks"
            else:
                b = "stone_bricks" if (dx + dz) % 2 == 0 else "andesite"
            world.set(dx, sy, dz, b, Z_SPAWN)

    # Low decorative curb walls with wide gaps at N/S/E/W/NW/NE/SW avenues
    for dz in range(-13, 14):
        for dx in range(-13, 14):
            d = math.hypot(dx, dz)
            if 12.4 <= d <= 13.3:
                # Leave generous openings for every road
                if abs(dx) <= 3 or abs(dz) <= 3:
                    continue
                if dx < -5 and dz < -5 and abs(dx - dz) < 5:
                    continue
                if dx > 5 and dz < -5 and abs(dx + dz) < 5:
                    continue
                if dx < -5 and dz > 5 and abs(dx + dz) < 5:
                    continue
                world.set(dx, sy + 1, dz, "stone_brick_wall", Z_SPAWN)

    # Grand Medieval Lantern Fountain Monument at (0, 52, -8) (homage to 7f1b82bd!)
    fx, fy, fz = 0, sy, -8
    # Octagonal stone basin + water ring
    for dz in range(-3, 4):
        for dx in range(-3, 4):
            d = math.hypot(dx, dz)
            if d <= 3.3:
                world.set(fx + dx, fy, fz + dz, "polished_deepslate", Z_SPAWN)
                if d >= 2.2:
                    world.set(fx + dx, fy + 1, fz + dz, "stone_brick_wall", Z_SPAWN)
                elif d >= 1.1:
                    world.set(fx + dx, fy + 1, fz + dz, "water", Z_SPAWN)
                else:
                    world.set(fx + dx, fy + 1, fz + dz, "chiseled_stone_bricks", Z_SPAWN)
    # 4 corner stone pillars framing the elevated glowing lantern core
    for ox, oz in ((-2, -2), (2, -2), (-2, 2), (2, 2)):
        for h in range(1, 7):
            world.set(fx + ox, fy + h, fz + oz, "stone_bricks" if h in (1, 6) else "chiseled_stone_bricks", Z_SPAWN)
        world.lantern(fx + ox, fy + 7, fz + oz, soul=False, hanging=False, zone=Z_SPAWN)
    # Pedestal & glowing golden lantern tower
    world.set(fx, fy + 2, fz, "polished_deepslate", Z_SPAWN)
    world.fill(fx - 1, fy + 3, fz - 1, fx + 1, fy + 5, fz + 1, "yellow_stained_glass", Z_SPAWN)
    world.fill(fx, fy + 3, fz, fx, fy + 5, fz, "glowstone", Z_SPAWN)
    world.set(fx, fy + 4, fz, "ochre_froglight", Z_SPAWN)
    # Decorative iron bars band
    for ox, oz in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
        for h in range(3, 6):
            world.set(fx + ox, fy + h, fz + oz, "iron_bars", Z_SPAWN)
    # Tiered deepslate-tile cap + gold finial
    world.fill(fx - 2, fy + 6, fz - 2, fx + 2, fy + 6, fz + 2, "deepslate_tiles", Z_SPAWN)
    world.fill(fx - 1, fy + 7, fz - 1, fx + 1, fy + 7, fz + 1, "deepslate_tile_slab[type=bottom]", Z_SPAWN)
    world.set(fx, fy + 7, fz, "deepslate_tiles", Z_SPAWN)
    world.set(fx, fy + 8, fz, "gold_block", Z_SPAWN)
    world.set(fx, fy + 9, fz, "lantern[hanging=false]", Z_SPAWN)

    # 4 Cozy Medieval Market Stalls ringing the plaza perimeter (979ec9f6 ref)
    build_market_stall(world, -9, sy + 1, -6, facing="east", stripe_color="red_wool", zone=Z_SPAWN)
    build_market_stall(world, 9, sy + 1, -6, facing="west", stripe_color="yellow_wool", zone=Z_SPAWN)
    build_market_stall(world, -9, sy + 1, 6, facing="east", stripe_color="blue_wool", zone=Z_SPAWN)
    build_market_stall(world, 9, sy + 1, 6, facing="west", stripe_color="red_wool", zone=Z_SPAWN)

    # Info Lectern & Wooden Benches near Spawn (keeping (0, 52, 0) wide open!)
    world.set(-5, sy + 1, 3, "lectern[facing=east,has_book=true]", Z_SPAWN)
    world.set(5, sy + 1, 3, "spruce_stairs[facing=north,half=bottom]", Z_SPAWN)
    world.set(6, sy + 1, 3, "spruce_stairs[facing=north,half=bottom]", Z_SPAWN)
    world.set(-5, sy + 1, -3, "spruce_stairs[facing=south,half=bottom]", Z_SPAWN)
    world.set(5, sy + 1, -3, "spruce_stairs[facing=south,half=bottom]", Z_SPAWN)

    # -----------------------------------------------------------------------
    # Leaderboards Hall & Champions Podium at (0, 53, 18), facing North (-Z)
    # -----------------------------------------------------------------------
    ly = 53
    world.fill(-11, ly - 2, 13, 11, ly, 24, "stone_bricks", Z_SPAWN)
    for z in range(13, 25):
        for x in range(-11, 12):
            for hy in range(1, 12):
                world.clear(x, ly + hy, z)
            # Polished marble-stone portico floor
            if (x + z) % 2 == 0:
                world.set(x, ly, z, "polished_andesite", Z_SPAWN)
            else:
                world.set(x, ly, z, "stone_bricks", Z_SPAWN)
    # Approach stairs from Spawn Plaza (Z=12..13)
    for x in range(-4, 5):
        world.stair(x, ly, 12, "stone_brick", "south", "bottom", Z_SPAWN)
    # Red royal runner carpet leading to podiums
    for z in range(13, 19):
        for x in (-1, 0, 1):
            world.set(x, ly + 1, z, "red_carpet", Z_SPAWN)

    # Champions Podium (#1 Gold, #2 Iron, #3 Copper)
    # #1 Center (0, 55, 18) -> NPC stands on top of gold plinth
    world.fill(-1, ly + 1, 17, 1, ly + 1, 19, "chiseled_stone_bricks", Z_SPAWN)
    world.set(0, ly + 2, 18, "gold_block", Z_SPAWN)
    world.set(-1, ly + 1, 18, "gold_block", Z_SPAWN)
    world.set(1, ly + 1, 18, "gold_block", Z_SPAWN)
    # #2 West (-4, 54, 17)
    world.set(-4, ly + 1, 17, "iron_block", Z_SPAWN)
    world.set(-5, ly + 1, 17, "stone_brick_slab[type=bottom]", Z_SPAWN)
    world.set(-3, ly + 1, 17, "stone_brick_slab[type=bottom]", Z_SPAWN)
    # #3 East (4, 54, 17)
    world.set(4, ly + 1, 17, "copper_block", Z_SPAWN)
    world.set(3, ly + 1, 17, "stone_brick_slab[type=bottom]", Z_SPAWN)
    world.set(5, ly + 1, 17, "stone_brick_slab[type=bottom]", Z_SPAWN)

    # 3 Tall Framed Leaderboard Display Walls behind podiums (for holograms / signs)
    for bx, bw, bh, bz, accent in (
        (-7, 2, 5, 22, "diamond_block"),   # Richest Anglers
        (0, 3, 6, 23, "gold_block"),       # Top Catches
        (7, 2, 5, 22, "amethyst_block"),   # Dungeon Champions
    ):
        for x in range(bx - bw - 1, bx + bw + 2):
            for y in range(ly + 1, ly + bh + 2):
                is_frame = (x in (bx - bw - 1, bx + bw + 1)) or (y in (ly + 1, ly + bh + 1))
                if is_frame:
                    b = accent if (x in (bx - bw - 1, bx + bw + 1) and y == ly + bh + 1) else "spruce_log[axis=y]"
                else:
                    b = "polished_deepslate" if (x + y) % 2 == 0 else "deepslate_tiles"
                world.set(x, y, bz, b, Z_SPAWN)
        world.lantern(bx, ly + bh + 1, bz - 1, soul=False, hanging=True, zone=Z_SPAWN)

    # Open colonnade stone-brick pillars & dark-oak beams supporting vaulted gabled roof
    for px in (-10, -5, 5, 10):
        for pz in (14, 23):
            for h in range(1, 8):
                b = "chiseled_stone_bricks" if h in (1, 7) else "stone_bricks"
                world.set(px, ly + h, pz, b, Z_SPAWN)
            world.set(px, ly + 7, pz - (1 if pz == 14 else -1), "spruce_log[axis=z]", Z_SPAWN)
    # Cross tie beams
    for z in range(14, 24):
        for x in (-10, 10):
            world.set(x, ly + 7, z, "spruce_log[axis=z]", Z_SPAWN)
    for x in range(-10, 11):
        for z in (14, 23):
            world.set(x, ly + 7, z, "spruce_log[axis=x]", Z_SPAWN)
    # Hanging lanterns inside hall
    for hx in (-5, 0, 5):
        world.chain(hx, ly + 7, ly + 9, 17, zone=Z_SPAWN)
        world.lantern(hx, ly + 6, 17, soul=False, hanging=True, zone=Z_SPAWN)
    # Banners flanking entrance
    for bx in (-10, 10):
        for by in range(ly + 3, ly + 6):
            world.set(bx, by, 13, "red_wool" if by != ly + 4 else "yellow_wool", Z_SPAWN)

    # Steep deepslate-tile gabled roof (ridge along X so front & back read boldly!)
    ridge_y = _gable_roof(
        world, -10, 10, 14, 23, ly + 8,
        ridge_axis="x",
        roof_block="deepslate_tiles",
        stair_base="deepslate_tile",
        gable_fill="calcite",
        trim_block="stone_bricks",
        zone=Z_SPAWN,
    )
    # Small gold crown peak atop center of Leaderboards roof
    world.set(0, ridge_y + 1, 18, "spruce_fence", Z_SPAWN)
    world.set(0, ridge_y + 2, 18, "gold_block", Z_SPAWN)


# ---------------------------------------------------------------------------
# 05: Crates Sanctuary Vault Rotunda (6 MopoCrates Rarity Pedestals)
# ---------------------------------------------------------------------------

def build_crates_sanctuary(world: VoxelWorld) -> Tuple[List[Dict], Tuple[int, int, int]]:
    cx, cy, cz = 38, 52, 6

    # Circular paved terrace dais (radius 12)
    for dz in range(-12, 13):
        for dx in range(-12, 13):
            d = math.hypot(dx, dz)
            if d > 12.2:
                continue
            for hy in range(1, 18):
                world.clear(cx + dx, cy + hy, cz + dz)
            world.set(cx + dx, cy - 1, cz + dz, "deepslate_bricks", Z_CRATES)
            if d <= 2.2:
                b = "gilded_blackstone"
            elif 6.8 <= d <= 8.2:
                b = "polished_deepslate"
            elif d >= 11.2:
                b = "stone_bricks"
            else:
                b = "polished_andesite" if (dx + dz) % 2 == 0 else "stone_bricks"
            world.set(cx + dx, cy, cz + dz, b, Z_CRATES)

    # Low stone rim wall with wide West (spawn) and South (lighthouse) openings
    for dz in range(-12, 13):
        for dx in range(-12, 13):
            d = math.hypot(dx, dz)
            if 11.2 <= d <= 12.1:
                if dx < -8 and abs(dz) <= 4:
                    continue  # West entry from Spawn
                if dz > 8 and abs(dx) <= 3:
                    continue  # South exit to Lighthouse
                world.set(cx + dx, cy + 1, cz + dz, "stone_brick_wall", Z_CRATES)

    # 8 Carved Colonnade Pillars around radius 10.5 supporting octagonal domed lantern cupola
    pillar_angles = [i * (math.pi / 4.0) + math.pi / 8.0 for i in range(8)]
    pillar_pos = []
    for ang in pillar_angles:
        px = cx + int(round(math.cos(ang) * 10.5))
        pz = cz + int(round(math.sin(ang) * 10.5))
        pillar_pos.append((px, pz))
        for h in range(1, 9):
            b = "chiseled_stone_bricks" if h in (1, 8) else ("gold_block" if h == 7 else "stone_bricks")
            world.set(px, cy + h, pz, b, Z_CRATES)
        # Lantern hanging inward
        ix = int(round(px - math.cos(ang)))
        iz = int(round(pz - math.sin(ang)))
        world.set(ix, cy + 7, iz, "spruce_fence", Z_CRATES)
        world.lantern(ix, cy + 6, iz, soul=False, hanging=True, zone=Z_CRATES)

    # Ring beam & gothic arches connecting the 8 pillars
    for i in range(8):
        x0, z0 = pillar_pos[i]
        x1, z1 = pillar_pos[(i + 1) % 8]
        world.line(x0, cy + 8, z0, x1, cy + 8, z1, "stone_bricks", Z_CRATES)
        world.line(x0, cy + 9, z0, x1, cy + 9, z1, "deepslate_bricks", Z_CRATES)

    # Ornate open-ribbed octagonal deepslate-tile dome cupola (Y=62..69)
    for layer in range(8):
        t = layer / 7.0
        r = 10.2 * math.cos(t * math.pi * 0.46)
        ir = int(math.ceil(r))
        y = cy + 10 + layer
        for dz in range(-ir, ir + 1):
            for dx in range(-ir, ir + 1):
                d = math.hypot(dx, dz)
                if r - 1.15 <= d <= r + 0.35:
                    ang = math.atan2(dz, dx)
                    is_rib = abs(math.sin(ang * 4.0)) < 0.18
                    if is_rib:
                        b = "gold_block" if layer == 7 else "stone_bricks"
                    elif layer == 0:
                        b = "deepslate_bricks"
                    else:
                        b = "deepslate_tiles"
                    world.set(cx + dx, y, cz + dz, b, Z_CRATES)

    # Radiant skylight beacon crown on top of cupola
    world.fill(cx - 1, cy + 17, cz - 1, cx + 1, cy + 17, cz + 1, "gold_block", Z_CRATES)
    world.set(cx, cy + 17, cz, "sea_lantern", Z_CRATES)
    world.set(cx, cy + 18, cz, "gold_block", Z_CRATES)
    world.set(cx, cy + 19, cz, "beacon", Z_CRATES)
    world.set(cx, cy + 20, cz, "gold_block", Z_CRATES)

    # Center decorative inlaid compass altar (flush so players can walk right past it)
    world.set(cx, cy, cz, "lodestone", Z_CRATES)
    world.set(cx, cy + 1, cz, "sea_lantern", Z_CRATES)
    world.set(cx, cy + 2, cz, "yellow_stained_glass", Z_CRATES)

    # 6 MopoCrates Rarity Pedestals in a clear West-facing horseshoe (radius 6.6)
    crate_specs = [
        ("Common", -62, "light_gray_wool", "iron_block"),
        ("Uncommon", -36, "lime_wool", "emerald_block"),
        ("Rare", -12, "light_blue_wool", "diamond_block"),
        ("Epic", 12, "purple_wool", "amethyst_block"),
        ("Legendary", 36, "orange_wool", "gold_block"),
        ("Mythic", 62, "magenta_wool", "crying_obsidian"),
    ]
    crate_coords: List[Dict] = []
    for name, deg, wool, gem in crate_specs:
        rad = math.radians(deg)
        px = cx + int(round(math.cos(rad) * 6.8))
        pz = cz + int(round(math.sin(rad) * 6.8))
        # Elevated stepped stone pedestal trim under each crate
        for oz in (-1, 0, 1):
            for ox in (-1, 0, 1):
                if ox == 0 and oz == 0:
                    world.set(px, cy, pz, gem, Z_CRATES)
                elif abs(ox) + abs(oz) == 1:
                    world.set(px + ox, cy, pz + oz, "chiseled_stone_bricks", Z_CRATES)
                else:
                    world.set(px + ox, cy, pz + oz, wool, Z_CRATES)
        # Matching color banner carpet accent right beneath crate facing player
        world.set(px - 1, cy + 1, pz, f"{wool.replace('_wool', '')}_carpet", Z_CRATES)
        # Crate plinth block at Y=53 (MopoCrates hologram hovers at Y + 2.55 = 55.55)
        world.set(px, cy + 1, pz, "ender_chest" if name == "Mythic" else "chest[facing=west]", Z_CRATES)
        # Clear vertical column above crate for hologram text
        for hy in range(2, 7):
            world.clear(px, cy + hy, pz)
        crate_coords.append({
            "name": name,
            "x": px,
            "y": cy + 1,
            "z": pz,
            "gem": gem,
        })

    return crate_coords, (cx, cy, cz)


# ---------------------------------------------------------------------------
# 06: Hilltop Citadel Keep (crowning the North cliff peak)
# ---------------------------------------------------------------------------

def build_hilltop_citadel(world: VoxelWorld) -> None:
    rng = random.Random(1066)
    base_y = 69

    # Solidify stone cliff foundation walls deeply into the north mountain (zero floating curtain!)
    for z in range(-62, -31):
        for x in range(-11, 26):
            on_perimeter = (x in (-10, -9, 24, 25)) or (z in (-62, -61, -34, -33, -32))
            y_lo = 54 if on_perimeter else 62
            for y in range(y_lo, base_y):
                if on_perimeter or world.get(x, y, z) is None:
                    world.set(x, y, z, _stone_mix(rng), Z_CASTLE)

    # Terraced rocky stone cliff face + buttresses along South Castle hillside (organic noise, zero checkerboard!)
    for x in range(-11, 25):
        for z in range(-33, -21):
            if 2 <= x <= 10 and z >= -32:
                continue
            cliff_top = 69 - int((z + 33) * 1.15)
            for y in range(max(52, cliff_top - 4), cliff_top + 1):
                if y == cliff_top and (abs(x * 7 + z * 13) % 11 == 0):
                    world.set(x, y, z, "moss_block", Z_CASTLE)
                else:
                    world.set(x, y, z, _stone_mix(rng), Z_CASTLE)

    # Terraced Curtain Wall perimeter with battlements
    wx0, wx1, wz0, wz1 = -9, 24, -61, -34
    for z in range(wz0, wz1 + 1):
        for x in range(wx0, wx1 + 1):
            on_edge = x in (wx0, wx1) or z in (wz0, wz1)
            if not on_edge:
                continue
            # Leave South gate opening directly above grand mountain switchback stair (X=4..8, Z=-34)
            if z == wz1 and 4 <= x <= 8:
                continue
            wall_h = 5
            for y in range(base_y, base_y + wall_h):
                world.set(x, y, z, _stone_mix(rng), Z_CASTLE)
            # Crenellations (merlons every other block)
            if (x + z) % 2 == 0:
                world.set(x, base_y + wall_h, z, "stone_bricks", Z_CASTLE)
            # Walkway slab lip inside curtain
            ix = x + (1 if x == wx0 else (-1 if x == wx1 else 0))
            iz = z + (1 if z == wz0 else (-1 if z == wz1 else 0))
            world.set(ix, base_y + wall_h - 1, iz, "stone_bricks", Z_CASTLE)

    # Castle Forecourt Courtyard floor (ONLY inside curtain wall, leaving South wall Z=-34 solid!)
    for z in range(-40, -34):
        for x in range(-6, 18):
            world.set(x, base_y - 1, z, "stone_bricks" if (x + z) % 2 == 0 else "cobblestone", Z_CASTLE)
            for hy in range(0, 4):
                world.clear(x, base_y + hy, z)
    for z in range(-33, -31):
        for x in range(3, 10):
            world.set(x, base_y - 1, z, "stone_bricks" if (x + z) % 2 == 0 else "cobblestone", Z_CASTLE)
            for hy in range(0, 4):
                world.clear(x, base_y + hy, z)
    # South Gatehouse arch flanking the stair arrival (X=3..9, Z=-34)
    for gx in (3, 9):
        for h in range(0, 8):
            world.set(gx, base_y + h, -34, "chiseled_stone_bricks" if h in (0, 7) else "stone_bricks", Z_CASTLE)
        world.set(gx, base_y + 8, -34, "stone_brick_wall", Z_CASTLE)
        world.lantern(gx, base_y + 9, -34, soul=False, hanging=False, zone=Z_CASTLE)
    world.fill(4, base_y + 5, -34, 8, base_y + 7, -34, "stone_bricks", Z_CASTLE)
    world.set(6, base_y + 6, -33, "gold_block", Z_CASTLE)
    world.clear_box(4, base_y, -34, 8, base_y + 4, -34)
    # Castle cliff waterfall spout cutout at west rim (keep waterfall clear)
    for y in range(68, 72):
        for wx in (-11, -10, -9):
            world.clear(wx, y, -45)
            world.set(wx, 69, -45, "water", "02_Water_And_Waterfalls")

    # -----------------------------------------------------------------------
    # Central Keep (X=0..16, Z=-55..-41, Y=69..91)
    # -----------------------------------------------------------------------
    kx0, kx1, kz0, kz1 = 0, 16, -55, -41
    wall_top = 89
    for y in range(base_y, wall_top + 1):
        for z in range(kz0, kz1 + 1):
            for x in range(kx0, kx1 + 1):
                is_wall = x in (kx0, kx1) or z in (kz0, kz1)
                if not is_wall:
                    if y == base_y:
                        world.set(x, y, z, "red_wool" if 6 <= x <= 10 else "spruce_planks", Z_CASTLE)
                    continue
                is_corner = x in (kx0, kx1) and z in (kz0, kz1)
                is_band = y in (base_y + 7, base_y + 14, wall_top)
                if is_corner:
                    b = "chiseled_stone_bricks" if y % 3 == 0 else "deepslate_bricks"
                elif is_band:
                    b = "polished_andesite"
                else:
                    b = _stone_mix(rng)
                world.set(x, y, z, b, Z_CASTLE)

    # Corner stone buttresses on Central Keep
    for bx in (kx0 - 1, kx1 + 1):
        for bz in (kz0, kz1):
            for y in range(base_y, base_y + 14):
                world.set(bx, y, bz, "stone_bricks" if y % 2 == 0 else "andesite", Z_CASTLE)
            world.stair(bx, base_y + 14, bz, "stone_brick", "east" if bx < kx0 else "west", "bottom", Z_CASTLE)

    # Grand South Arched Entrance Doorway (X=6..10, Z=-41)
    world.clear_box(6, base_y + 1, kz1, 10, base_y + 5, kz1)
    world.set(6, base_y + 5, kz1, "stone_brick_stairs[facing=east,half=top]", Z_CASTLE)
    world.set(10, base_y + 5, kz1, "stone_brick_stairs[facing=west,half=top]", Z_CASTLE)
    for hx in (5, 11):
        world.lantern(hx, base_y + 3, kz1 + 1, soul=False, hanging=False, zone=Z_CASTLE)
    # Interior stone hearth & chandeliers inside Great Hall
    world.fill(6, base_y + 1, kz0 + 1, 10, base_y + 4, kz0 + 1, "deepslate_bricks", Z_CASTLE)
    world.fill(7, base_y + 1, kz0 + 2, 9, base_y + 1, kz0 + 2, "magma_block", Z_CASTLE)
    world.set(8, base_y + 2, kz0 + 2, "campfire[facing=south,lit=true]", Z_CASTLE)
    for cx_l in (5, 8, 11):
        world.chain(cx_l, base_y + 14, base_y + 18, -48, zone=Z_CASTLE)
        world.lantern(cx_l, base_y + 13, -48, soul=False, hanging=True, zone=Z_CASTLE)

    # Tall Glowing Mullioned Gothic Windows on all 4 Keep facades
    for wx in (3, 8, 13):
        for wz in (kz0, kz1):
            if wz == kz1 and wx == 8:
                # Tall upper rose/lancet window above main entrance
                for wy in range(base_y + 9, base_y + 17):
                    world.set(wx, wy, wz, "yellow_stained_glass_pane", Z_CASTLE)
                    world.set(wx - 1, wy, wz, "ochre_froglight" if wy % 3 == 0 else "yellow_stained_glass", Z_CASTLE)
                    world.set(wx + 1, wy, wz, "ochre_froglight" if wy % 3 == 0 else "yellow_stained_glass", Z_CASTLE)
                continue
            for wy in range(base_y + 9, base_y + 16):
                world.set(wx, wy, wz, "yellow_stained_glass_pane", Z_CASTLE)
                world.set(wx, wy, wz + (1 if wz == kz0 else -1), "ochre_froglight", Z_CASTLE)
    for wz in (-51, -45):
        for wx in (kx0, kx1):
            for wy in range(base_y + 9, base_y + 16):
                world.set(wx, wy, wz, "yellow_stained_glass_pane", Z_CASTLE)
                world.set(wx + (1 if wx == kx0 else -1), wy, wz, "ochre_froglight", Z_CASTLE)

    # Steep Gabled Deepslate-Tile Roof on Central Keep
    ridge_y = _gable_roof(
        world, kx0, kx1, kz0, kz1, wall_top + 1,
        ridge_axis="x",
        roof_block="deepslate_tiles",
        stair_base="deepslate_tile",
        gable_fill="stone_bricks",
        trim_block="polished_andesite",
        zone=Z_CASTLE,
    )
    # Towering Slender Central Gothic Spire reaching Y=112!
    scx, scz = 8, -48
    world.cylinder(scx, ridge_y - 3, ridge_y + 4, scz, 3.0, "stone_bricks", Z_CASTLE, hollow=False)
    for y in range(ridge_y + 1, ridge_y + 4):
        for ox, oz in ((3, 0), (-3, 0), (0, 3), (0, -3)):
            world.set(scx + ox, y, scz + oz, "yellow_stained_glass_pane", Z_CASTLE)
    _conical_roof(world, scx, ridge_y + 4, scz, r_base=3.8, height=11, zone=Z_CASTLE, trim="gold_block")
    build_pennant_flag(world, scx, ridge_y + 15, scz, color="yellow_wool", direction="east", length=6, zone=Z_CASTLE)

    # 3 Staggered Flanking Towers for authentic layered castle silhouette (e9b0c33e)
    # A) West Round Turret (-6, 69..96, -44)
    world.cylinder(-6, base_y, 86, -44, 3.8, "stone_bricks", Z_CASTLE, hollow=True)
    for y in range(base_y + 5, 86, 5):
        world.set(-6, y, -40, "yellow_stained_glass_pane", Z_CASTLE)
        world.set(-10, y, -44, "yellow_stained_glass_pane", Z_CASTLE)
    world.cylinder(-6, 86, 87, -44, 4.4, "polished_andesite", Z_CASTLE, hollow=True)
    _conical_roof(world, -6, 87, -44, r_base=4.8, height=10, zone=Z_CASTLE)
    build_pennant_flag(world, -6, 97, -44, color="yellow_wool", direction="east", length=4, zone=Z_CASTLE)

    # B) East Square Bell-Tower (21, 69..100, -45)
    bx0, bx1, bz0, bz1 = 18, 24, -48, -42
    for y in range(base_y, 90):
        for z in range(bz0, bz1 + 1):
            for x in range(bx0, bx1 + 1):
                if x in (bx0, bx1) or z in (bz0, bz1):
                    # Open belfry arches near top (Y=85..88)
                    if 85 <= y <= 88 and ((x == 21 and z in (bz0, bz1)) or (z == -45 and x in (bx0, bx1))):
                        continue
                    world.set(x, y, z, "deepslate_bricks" if (x in (bx0, bx1) and z in (bz0, bz1)) else _stone_mix(rng), Z_CASTLE)
    # Golden Bell suspended inside belfry
    world.chain(21, 87, 89, -45, zone=Z_CASTLE)
    world.set(21, 86, -45, "bell[attachment=ceiling,facing=south]", Z_CASTLE)
    _conical_roof(world, 21, 90, -45, r_base=4.6, height=10, zone=Z_CASTLE)
    build_pennant_flag(world, 21, 100, -45, color="red_wool", direction="east", length=4, zone=Z_CASTLE)

    # C) North Rear Tall Spire (8, 69..105, -58)
    world.cylinder(8, base_y, 92, -58, 4.2, "stone_bricks", Z_CASTLE, hollow=True)
    for y in range(base_y + 10, 91, 6):
        world.set(8, y, -54, "yellow_stained_glass_pane", Z_CASTLE)
        world.set(8, y, -62, "yellow_stained_glass_pane", Z_CASTLE)
    world.cylinder(8, 92, 93, -58, 4.8, "deepslate_bricks", Z_CASTLE, hollow=True)
    _conical_roof(world, 8, 93, -58, r_base=5.2, height=12, zone=Z_CASTLE, trim="gold_block")
    build_pennant_flag(world, 8, 105, -58, color="yellow_wool", direction="east", length=5, zone=Z_CASTLE)
