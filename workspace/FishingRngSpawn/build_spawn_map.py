"""Generate the Coastal / Archipelago Harbor Fishing RNG Minecraft Spawn Map.

Outputs:
  - output/fishing_rng_spawn.schem      (Sponge Schematic v2, WorldEdit/FAWE)
  - output/fishing_rng_spawn.litematic  (Litematica v6)
  - output/spawn_voxels.json.gz         (Zone-grouped voxels for Blender builder)
  - output/map_coordinates.md           (Exact MC coordinates for server setup)
"""
from __future__ import annotations

import gzip
import json
import math
import os
import random
import sys
import time
from typing import Dict, List, Tuple

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from schematic_io import verify_litematic, verify_schem, write_litematic, write_sponge_schem
from voxel_engine import (
    VoxelWorld,
    build_arch_bridge,
    build_fantasy_tree,
    build_lamp_post,
    build_voronoi_orb,
    fbm_2d,
    grad_pick,
)

WATER_Y = 12
SPAWN_POS = (0, 16, 0)  # Player feet Y=16, floor block Y=15

# Zone names (matching Blender Collections)
Z_TERRAIN = "01_Terrain_Ocean"
Z_PLAZA = "02_Central_Spawn_Plaza"
Z_PIERS = "03_Fishing_Harbor_Piers"
Z_SHOPS = "04_Shop_District"
Z_CRATES = "05_Crates_Shrine"
Z_ORBS = "06_RNG_Orbs_And_Pools"
Z_PORTAL = "07_Portal_Dock_And_AFK"
Z_DECOR = "08_Trees_And_Decor"


# ---------------------------------------------------------------------------
# 1. Terrain & Coastal Archipelago Ocean
# ---------------------------------------------------------------------------

def _island_influence(x: int, z: int) -> Tuple[float, str]:
    """Return max island height target and biome style tag for (x, z)."""
    n = fbm_2d(x * 0.065, z * 0.065, octaves=3, seed=42)
    n2 = fbm_2d(x * 0.14, z * 0.14, octaves=2, seed=99)

    def disc(cx, cz, rx, rz, top_y, edge_soft=5.5):
        d = math.sqrt(((x - cx) / rx) ** 2 + ((z - cz) / rz) ** 2)
        d += (n - 0.5) * 0.34
        if d <= 0.78:
            return top_y + (n2 - 0.5) * 0.6
        if d < 1.0 + edge_soft / max(rx, rz):
            t = max(0.0, 1.0 - (d - 0.78) / (0.22 + edge_soft / max(rx, rz)))
            t = t * t * (3.0 - 2.0 * t)
            return 6.0 + (top_y - 6.0) * t
        return 0.0

    # Main Central Harbor Island (with carved crescent bay on North side for main fishing lagoon)
    h_central = disc(0, 2, 22, 18, 15.2, 6.0)
    bay_d = math.sqrt((x / 12.0) ** 2 + ((z + 15.5) / 8.5) ** 2) + (n2 - 0.5) * 0.22
    if bay_d < 1.0:
        bay_cut = max(0.0, 1.0 - bay_d) * 11.5
        h_central = min(h_central, 14.0 - bay_cut)

    # West Shop Peninsula (smoothly connected to Central Island)
    h_shop = disc(-28, 3, 14, 17, 15.4, 5.0)
    h_shop_link = disc(-16, 2, 10, 9, 15.2, 4.0)

    # East Crates Sanctuary Islet (separated by scenic channel at X ~ 19)
    h_crates = disc(35, 0, 15, 14, 16.0, 5.0)

    # NE Lighthouse Outcrop
    h_light = disc(19, -36, 7.5, 7.5, 15.0, 4.0)

    # NW Pale Spire Gazebo Islet
    h_nw_spire = disc(-47, -25, 6.5, 6.5, 14.2, 3.5)

    # SW Void Rift Landing Rock
    h_sw_void = disc(-36, 36, 8.5, 8.5, 13.0, 4.5)

    # NE Coral Reef Lagoon Ring
    h_ne_coral = disc(36, -36, 8.0, 8.0, 13.0, 4.5)

    candidates = [
        (h_central, "harbor"),
        (h_shop, "harbor"),
        (h_shop_link, "harbor"),
        (h_crates, "crates"),
        (h_light, "rock"),
        (h_nw_spire, "abyssal"),
        (h_sw_void, "void"),
        (h_ne_coral, "coral"),
    ]
    best_h, best_kind = max(candidates, key=lambda item: item[0])
    return best_h, best_kind


def build_terrain_and_ocean(world: VoxelWorld) -> None:
    rng = random.Random(2026)
    stone_grad = ["deepslate", "tuff", "andesite", "stone", "cobblestone"]

    for z in range(-60, 61):
        for x in range(-60, 61):
            r_map = math.sqrt(x * x + z * z)
            if r_map > 60.5:
                continue

            # Undulating seabed floor
            n_bed = fbm_2d(x * 0.08, z * 0.08, octaves=3, seed=11)
            seabed_y = int(round(4.0 + n_bed * 5.0))
            if r_map > 53.0:
                # Taper outer seabed gently toward edge
                seabed_y = max(2, seabed_y - int((r_map - 53.0) * 0.5))

            isl_h, kind = _island_influence(x, z)
            top_y = max(seabed_y, int(round(isl_h)))

            # Bedrock base
            world.set(x, 0, z, "bedrock", Z_TERRAIN)
            world.set(x, 1, z, "deepslate", Z_TERRAIN)

            # Solid rocky column
            for y in range(2, top_y + 1):
                if y < top_y - 2:
                    b = "deepslate" if y < 6 else "stone"
                elif y < top_y:
                    if top_y <= WATER_Y:
                        b = "gravel" if n_bed > 0.5 else "stone"
                    elif kind == "void":
                        b = "blackstone" if (x + y + z) % 2 == 0 else "deepslate"
                    else:
                        b = grad_pick(stone_grad, (y / max(1, top_y)) * 0.6 + n_bed * 0.4)
                else:
                    # Surface block
                    if top_y <= WATER_Y - 1:
                        # Underwater bed
                        if math.sqrt((x - 36) ** 2 + (z + 36) ** 2) < 16:
                            b = rng.choice(["sand", "brain_coral_block", "horn_coral_block", "tube_coral_block"])
                        elif math.sqrt((x + 34) ** 2 + (z + 36) ** 2) < 17:
                            b = rng.choice(["prismarine", "dark_prismarine", "sand", "clay"])
                        elif math.sqrt((x + 36) ** 2 + (z - 36) ** 2) < 16:
                            b = rng.choice(["blackstone", "obsidian", "crying_obsidian", "deepslate"])
                        else:
                            b = "sand" if n_bed > 0.52 else ("gravel" if n_bed > 0.30 else "clay")
                    elif top_y <= WATER_Y + 1:
                        if kind == "void":
                            b = "blackstone" if rng.random() < 0.7 else "obsidian"
                        elif kind == "coral":
                            b = "sand" if rng.random() < 0.65 else "pink_terracotta"
                        else:
                            b = "sand" if rng.random() < 0.72 else "gravel"
                    else:
                        if kind == "void":
                            b = "deepslate" if rng.random() < 0.65 else "blackstone"
                        elif kind == "rock":
                            b = "andesite" if rng.random() < 0.5 else "stone"
                        elif kind == "crates":
                            b = "grass_block" if rng.random() < 0.68 else "moss_block"
                        elif kind == "abyssal":
                            b = "moss_block" if rng.random() < 0.55 else "grass_block"
                        else:
                            b = "grass_block" if rng.random() < 0.75 else "moss_block"
                world.set(x, y, z, b, Z_TERRAIN)

            # Carve scenic channel between Central Island and Crates Islet at X=16..24, Z=-12..12
            # Fill open water up to WATER_Y
            if top_y < WATER_Y:
                for y in range(top_y + 1, WATER_Y + 1):
                    world.set(x, y, z, "water[level=0]", Z_TERRAIN)
                # Underwater glow accents (sea lanterns) & kelp/seagrass
                if top_y <= WATER_Y - 2:
                    if (x * 13 + z * 29) % 97 == 0:
                        world.set(x, top_y, z, "sea_lantern", Z_TERRAIN)
                    elif rng.random() < 0.045:
                        world.set(x, top_y + 1, z, "seagrass", Z_TERRAIN)

    # Flatten key building plateaus cleanly
    def flatten_disc(cx, cz, r, target_y, surface="grass_block"):
        ir = int(math.ceil(r))
        for dz in range(-ir, ir + 1):
            for dx in range(-ir, ir + 1):
                if dx * dx + dz * dz <= r * r:
                    px, pz = cx + dx, cz + dz
                    for y in range(target_y + 1, target_y + 8):
                        world.clear(px, y, pz)
                    for y in range(10, target_y):
                        world.set(px, y, pz, "stone" if y < target_y - 1 else "dirt", Z_TERRAIN)
                    world.set(px, target_y, pz, surface, Z_TERRAIN)

    flatten_disc(0, 1, 13.5, 15, "grass_block")      # Central Spawn Plaza
    flatten_disc(0, 13, 6.5, 15, "grass_block")      # Leaderboards
    flatten_disc(-14, 12, 6.0, 15, "grass_block")    # Info/Rules Pavilion
    flatten_disc(-29, -5, 8.5, 15, "grass_block")    # Hero Shop A (Tackle Forge)
    flatten_disc(-28, 12, 8.0, 16, "grass_block")    # Hero Shop B (Witch-Spire Boutique)
    flatten_disc(35, 0, 12.0, 16, "grass_block")     # Crates Sanctuary Islet
    flatten_disc(19, -36, 5.5, 15, "stone")          # Lighthouse Rock
    flatten_disc(-47, -25, 4.5, 14, "moss_block")    # NW Spire Gazebo Islet

    # Carve clear ocean channel at X=16..23, Z=-8..8 so the Crates Arch Bridge crosses real water!
    for z in range(-9, 10):
        for x in range(16, 23):
            dist_edge = min(x - 16, 22 - x)
            bed = max(7, 9 - dist_edge)
            for y in range(bed + 1, 22):
                world.clear(x, y, z)
            for y in range(bed + 1, WATER_Y + 1):
                world.set(x, y, z, "water[level=0]", Z_TERRAIN)
            world.set(x, bed, z, "sand" if (x + z) % 2 == 0 else "gravel", Z_TERRAIN)

    # Underwater glowing reef rings under the 3 RNG Orbs
    for cx, cz, r, palette in (
        (-34, -36, 13.5, ["prismarine", "prismarine_bricks", "dark_prismarine", "sea_lantern"]),
        (36, -36, 12.5, ["brain_coral_block", "fire_coral_block", "tube_coral_block", "pink_terracotta"]),
        (-36, 36, 12.5, ["blackstone", "obsidian", "crying_obsidian", "purple_concrete"]),
    ):
        for deg in range(0, 360, 6):
            ang = math.radians(deg)
            rx = int(round(cx + math.cos(ang) * r))
            rz = int(round(cz + math.sin(ang) * r))
            for oy in range(WATER_Y - 3, WATER_Y + 1):
                blk = palette[(deg // 6 + oy) % len(palette)]
                world.set(rx, oy, rz, blk, Z_TERRAIN)


# ---------------------------------------------------------------------------
# 2. Central Spawn Plaza, Roads, Leaderboards & Info Pavilion
# ---------------------------------------------------------------------------

def build_spawn_plaza(world: VoxelWorld) -> None:
    cx, py, cz = 0, 15, 0

    # Compass-Rose Circular Plaza (radius 10.5)
    for dz in range(-11, 12):
        for dx in range(-11, 12):
            d = math.sqrt(dx * dx + dz * dz)
            if d > 10.5:
                continue
            px, pz = cx + dx, cz + dz
            if d > 9.5:
                b = "polished_deepslate" if (abs(dx) + abs(dz)) % 2 == 0 else "stone_bricks"
            elif d > 8.4:
                b = "prismarine_bricks"
            elif d < 2.2:
                b = "sea_lantern" if (dx == 0 and dz == 0) else "calcite"
            elif abs(dx) == 0 or abs(dz) == 0:
                b = "calcite" if d < 7.5 else "sea_lantern"
            elif abs(abs(dx) - abs(dz)) <= 0 and d < 6.8:
                b = "prismarine_bricks" if d > 3.2 else "gold_block"
            elif d < 4.5:
                b = "polished_diorite"
            else:
                b = "stone_bricks" if (dx + dz) % 2 == 0 else "polished_andesite"
            world.set(px, py, pz, b, Z_PLAZA)
            # Clear headroom
            for cy in range(py + 1, py + 7):
                world.clear(px, cy, pz)

    # 4 Corner Ornate Soul-Lantern Pillars around Spawn Plaza
    for sx, sz in ((7, 7), (-7, 7), (7, -7), (-7, -7)):
        world.set(sx, py + 1, sz, "polished_deepslate", Z_PLAZA)
        world.set(sx, py + 2, sz, "deepslate_brick_wall", Z_PLAZA)
        world.set(sx, py + 3, sz, "prismarine_bricks", Z_PLAZA)
        world.set(sx, py + 4, sz, "spruce_fence", Z_PLAZA)
        world.lantern(sx, py + 5, sz, soul=True, hanging=False, zone=Z_PLAZA)

    # Radiating Stone-Brick Roads
    def paint_road(x0, z0, x1, z1, width=5, y=15):
        steps = max(abs(x1 - x0), abs(z1 - z0), 1)
        hw = width // 2
        for i in range(steps + 1):
            t = i / steps
            rx = int(round(x0 + (x1 - x0) * t))
            rz = int(round(z0 + (z1 - z0) * t))
            for ox in range(-hw, hw + 1):
                for oz in range(-hw, hw + 1):
                    if ox * ox + oz * oz > hw * hw + 1:
                        continue
                    px, pz = rx + ox, rz + oz
                    edge = max(abs(ox), abs(oz)) == hw
                    if edge:
                        b = "cobblestone" if (px + pz) % 2 == 0 else "mossy_cobblestone"
                    else:
                        b = grad_pick(["stone_bricks", "polished_andesite", "cracked_stone_bricks", "mossy_stone_bricks"], ((px * 7 + pz * 13) & 7) / 8.0)
                    world.set(px, y, pz, b, Z_PLAZA)
                    for cy in range(y + 1, y + 5):
                        world.clear(px, cy, pz)

    paint_road(0, -9, 0, -14, width=5, y=15)     # North -> Main Pier stairs
    paint_road(-9, 0, -24, 0, width=5, y=15)     # West -> Shop District
    paint_road(-24, 0, -24, 8, width=4, y=15)    # West branch -> Witch-Spire Boutique
    paint_road(9, 0, 15, 0, width=5, y=15)       # East -> Crates Bridge
    paint_road(0, 9, 0, 11, width=5, y=15)       # South -> Leaderboards
    paint_road(6, 6, 17, 17, width=4, y=15)      # SE -> Portal Dock path
    paint_road(-6, 6, -13, 10, width=4, y=15)    # SW -> Info Pavilion
    paint_road(0, 16, -6, 26, width=4, y=15)     # South-West -> AFK Gazebo bridge

    # Steps down from Spawn Road (Y=15) to Main Pier (Y=13) at Z=-14..-15
    for x in range(-2, 3):
        world.stair(x, 15, -13, "stone_brick", "north", "bottom", Z_PLAZA)
        world.stair(x, 14, -14, "stone_brick", "north", "bottom", Z_PLAZA)
        world.set(x, 13, -15, "spruce_planks", Z_PLAZA)

    # Leaderboards Podium at (0, 15, +13), facing North (-Z) toward Spawn
    for dz in (-1, 0, 1, 2):
        for dx in range(-5, 6):
            world.set(dx, 15, 13 + dz, "polished_deepslate", Z_PLAZA)
    # 3 Podium blocks for #1, #2, #3 top fishers
    world.set(0, 16, 13, "gold_block", Z_PLAZA)
    world.set(-3, 16, 12, "iron_block", Z_PLAZA)
    world.set(3, 16, 12, "copper_block", Z_PLAZA)
    # Framed display backdrop wall behind podiums
    for dx in range(-5, 6):
        world.set(dx, 16, 15, "deepslate_bricks", Z_PLAZA)
        for hy in range(17, 21):
            if dx in (-5, -2, 2, 5):
                world.log(dx, hy, 15, "dark_oak", "y", Z_PLAZA)
            else:
                world.set(dx, hy, 15, "deepslate_tiles", Z_PLAZA)
        world.slab(dx, 21, 15, "dark_oak", "bottom", Z_PLAZA)
    world.lantern(-5, 21, 14, soul=True, hanging=True, zone=Z_PLAZA)
    world.lantern(5, 21, 14, soul=True, hanging=True, zone=Z_PLAZA)
    world.lantern(0, 21, 14, soul=False, hanging=True, zone=Z_PLAZA)

    # Server Info & Rules Pavilion at (-14, 15, +12)
    px0, pz0, py0 = -14, 12, 15
    for dz in range(-3, 4):
        for dx in range(-3, 4):
            world.set(px0 + dx, py0, pz0 + dz, "spruce_planks" if (dx + dz) % 2 == 0 else "oak_planks", Z_PLAZA)
    for sx, sz in ((-3, -3), (3, -3), (-3, 3), (3, 3)):
        for hy in range(1, 5):
            world.log(px0 + sx, py0 + hy, pz0 + sz, "dark_oak", "y", Z_PLAZA)
    # Pitched deepslate tile roof
    for ry in range(0, 4):
        span = 4 - ry
        for dx in range(-span, span + 1):
            for dz in range(-4, 5):
                if abs(dx) == span:
                    facing = "west" if dx > 0 else "east"
                    world.stair(px0 + dx, py0 + 4 + ry, pz0 + dz, "deepslate_tile", facing, "bottom", Z_PLAZA)
                elif ry == 3:
                    world.set(px0 + dx, py0 + 4 + ry, pz0 + dz, "deepslate_tiles", Z_PLAZA)
    # Back Rules wall with bookshelves & lectern
    for dx in range(-2, 3):
        world.set(px0 + dx, py0 + 1, pz0 + 3, "bookshelf" if dx != 0 else "deepslate_tiles", Z_PLAZA)
        world.set(px0 + dx, py0 + 2, pz0 + 3, "deepslate_tiles", Z_PLAZA)
        world.set(px0 + dx, py0 + 3, pz0 + 3, "deepslate_tiles", Z_PLAZA)
    world.set(px0, py0 + 1, pz0, "lectern[facing=north]", Z_PLAZA)
    world.lantern(px0, py0 + 5, pz0, soul=False, hanging=True, zone=Z_PLAZA)


# ---------------------------------------------------------------------------
# 3. Grand Fishing Harbor Piers & Coastal Lighthouse
# ---------------------------------------------------------------------------

def build_harbor_piers_and_lighthouse(world: VoxelWorld) -> None:
    py = 13

    def deck_rect(x0, z0, x1, z1, rail_edges=()):
        if x0 > x1:
            x0, x1 = x1, x0
        if z0 > z1:
            z0, z1 = z1, z0
        for z in range(z0, z1 + 1):
            for x in range(x0, x1 + 1):
                b = "spruce_planks" if (x + z) % 3 else "oak_planks"
                world.set(x, py, z, b, Z_PIERS)
                for cy in range(py + 1, py + 5):
                    world.clear(x, cy, z)
                # Pilings at corners / every 5 blocks into seabed
                if (x in (x0, x1) and z in (z0, z1)) or (x in (x0, x1) and z % 5 == 0) or (z in (z0, z1) and x % 5 == 0):
                    for sy in range(4, py + 1):
                        world.log(x, sy, z, "dark_oak", "y", Z_PIERS)
                # Fence rails with open fishing bays
                if "n" in rail_edges and z == z0 and x % 4 != 0:
                    world.set(x, py + 1, z, "spruce_fence", Z_PIERS)
                if "s" in rail_edges and z == z1 and x % 4 != 0:
                    world.set(x, py + 1, z, "spruce_fence", Z_PIERS)
                if "w" in rail_edges and x == x0 and z % 4 != 0:
                    world.set(x, py + 1, z, "spruce_fence", Z_PIERS)
                if "e" in rail_edges and x == x1 and z % 4 != 0:
                    world.set(x, py + 1, z, "spruce_fence", Z_PIERS)

    # Grand Central Fishing Pier (North of Spawn)
    deck_rect(-3, -34, 3, -15, rail_edges=("w", "e"))
    # Wide T-Head Fishing Deck
    deck_rect(-18, -29, 18, -24, rail_edges=("n",))
    # Connector boardwalk from NE pier to Lighthouse islet
    deck_rect(16, -34, 21, -29, rail_edges=("w",))
    # Boardwalk to NE Coral Reef Lagoon fishing jetty
    deck_rect(22, -31, 31, -28, rail_edges=("n", "s"))
    # Boardwalk from NW Harbor to Abyssal Fishing Cove
    deck_rect(-30, -29, -18, -25, rail_edges=("n",))
    deck_rect(-34, -27, -27, -18, rail_edges=("w",))

    # Timber Lantern Arches along Main Pier
    for az in (-19, -24, -31):
        for sx in (-3, 3):
            for hy in range(1, 5):
                world.log(sx, py + hy, az, "dark_oak", "y", Z_PIERS)
        for bx in range(-3, 4):
            world.slab(bx, py + 4, az, "dark_oak", "top", Z_PIERS)
        world.lantern(-2, py + 3, az, soul=True, hanging=True, zone=Z_PIERS)
        world.lantern(2, py + 3, az, soul=True, hanging=True, zone=Z_PIERS)

    # Tackle barrels, chests & benches along fishing decks
    for bx, bz in ((-14, -25), (-8, -25), (8, -25), (14, -25), (-2, -33), (2, -33)):
        world.set(bx, py + 1, bz, "barrel", Z_PIERS)
        world.set(bx + 1, py + 1, bz, "chest[facing=south]", Z_PIERS)

    # Floating lily pads & fishing buoys in harbor bay
    for lx, lz in ((-9, -19), (-7, -20), (8, -19), (10, -21), (-11, -33), (6, -33)):
        world.set(lx, WATER_Y + 1, lz, "lily_pad", Z_PIERS)

    # Coastal Lighthouse at (+19, 15, -36)
    lcx, lby, lcz = 19, 15, -36
    # Stone foundation plinth
    world.cylinder(lcx, 14, 16, lcz, 4.6, "stone_bricks", Z_PIERS)
    # Tapered striped tower (Y = 17..35)
    for hy in range(19):
        y = 17 + hy
        r = 3.8 - hy * 0.085
        stripe_red = (hy // 4) % 2 == 1
        blk = "red_terracotta" if stripe_red else "calcite"
        world.cylinder(lcx, y, y, lcz, r, blk, Z_PIERS, hollow=True)
        if hy in (5, 11, 16):
            world.set(lcx, y, lcz - int(round(r)), "glass", Z_PIERS)
            world.set(lcx, y, lcz + int(round(r)), "glass", Z_PIERS)
    # Entrance door facing South toward pier
    world.clear(lcx, 17, lcz + 4)
    world.clear(lcx, 18, lcz + 4)
    world.set(lcx, 17, lcz + 3, "dark_oak_door[half=lower,facing=south]", Z_PIERS)
    # Observation balcony + Beacon lantern room (Y = 36..40)
    world.cylinder(lcx, 35, 35, lcz, 3.2, "polished_deepslate", Z_PIERS)
    world.cylinder(lcx, 36, 36, lcz, 3.2, "iron_bars", Z_PIERS, hollow=True)
    world.cylinder(lcx, 36, 39, lcz, 2.0, "glass", Z_PIERS, hollow=True)
    world.cylinder(lcx, 37, 38, lcz, 1.0, "sea_lantern", Z_PIERS)
    world.set(lcx, 37, lcz, "glowstone", Z_PIERS)
    # Conical oxidized copper / deepslate roof + spire finial
    for ry in range(5):
        world.cylinder(lcx, 40 + ry, 40 + ry, lcz, max(0.5, 3.3 - ry * 0.72), "oxidized_copper" if ry < 4 else "deepslate_tiles", Z_PIERS)
    world.set(lcx, 45, lcz, "dark_oak_fence", Z_PIERS)
    world.set(lcx, 46, lcz, "end_rod", Z_PIERS)


# ---------------------------------------------------------------------------
# 4. Shop District (Ref-2 Tackle Cottage + Ref-1 Witch-Spire + Market Stalls)
# ---------------------------------------------------------------------------

def build_tackle_forge_cottage(world: VoxelWorld, cx: int, by: int, cz: int) -> None:
    """Hero Building A inspired by Screenshot 2026-12-22 015323.png.
    Heavy spruce/dark-oak timber framing, recessed stone/diorite walls,
    steep pitched deepslate_tile roof, upper gable glass alcove with pitcher plant,
    side forge lean-to, and front birch/diorite lamp post.
    """
    hw, hd = 5, 4  # 11 x 9 core footprint facing East (+X)

    # Cobble/stone-brick foundation
    world.fill(cx - hw, by, cz - hd, cx + hw, by, cz + hd, "stone_bricks", Z_SHOPS)

    # Ground floor recessed stone/diorite walls & heavy log corner/bay pillars
    for y in range(by + 1, by + 5):
        for z in range(cz - hd, cz + hd + 1):
            for x in range(cx - hw, cx + hw + 1):
                on_x = x in (cx - hw, cx + hw)
                on_z = z in (cz - hd, cz + hd)
                if not (on_x or on_z):
                    continue
                is_corner = on_x and on_z
                is_mid_pillar = (on_z and x == cx) or (on_x and z == cz - 1)
                if is_corner or is_mid_pillar:
                    world.log(x, y, z, "spruce", "y", Z_SHOPS)
                else:
                    world.set(x, y, z, "andesite" if (x + y + z) % 3 else "stone", Z_SHOPS)

    # Front door facing East (+X) + stone-brick entry steps
    for dy in (1, 2):
        world.clear(cx + hw, by + dy, cz + 1)
    world.set(cx + hw + 1, by + 1, cz + 1, "stone_brick_stairs[facing=west,half=bottom]", Z_SHOPS)
    world.set(cx + hw + 1, by + 1, cz + 2, "stone_brick_stairs[facing=west,half=bottom]", Z_SHOPS)
    world.set(cx + hw, by + 1, cz + 1, "oak_planks", Z_SHOPS)
    # Front window bay
    world.fill(cx + hw, by + 2, cz - 2, cx + hw, by + 3, cz - 1, "light_blue_stained_glass", Z_SHOPS)

    # Second story overhang (1-block jut out on East/West facades like reference)
    for y in range(by + 5, by + 9):
        for z in range(cz - hd, cz + hd + 1):
            for x in range(cx - hw, cx + hw + 1):
                on_x = x in (cx - hw, cx + hw)
                on_z = z in (cz - hd, cz + hd)
                if not (on_x or on_z):
                    continue
                if on_x and on_z:
                    world.log(x, y, z, "spruce", "y", Z_SHOPS)
                elif y == by + 5:
                    world.log(x, y, z, "spruce", "z" if on_x else "x", Z_SHOPS)
                else:
                    world.set(x, y, z, "diorite" if (x + y) % 2 == 0 else "calcite", Z_SHOPS)

    # Upper East gable recessed glass window alcove with decorative flower/pitcher plant!
    world.fill(cx + hw, by + 6, cz - 2, cx + hw, by + 8, cz + 2, "light_blue_stained_glass", Z_SHOPS)
    world.set(cx + hw + 1, by + 6, cz, "pitcher_plant", Z_SHOPS)
    world.set(cx + hw + 1, by + 5, cz - 2, "spruce_fence", Z_SHOPS)
    world.set(cx + hw + 1, by + 5, cz + 2, "spruce_fence", Z_SHOPS)

    # Steep pitched deepslate_tile roof running East-West with bold overhangs
    for ry in range(0, 7):
        span_z = hd + 1 - ry
        if span_z < 0:
            break
        for x in range(cx - hw - 1, cx + hw + 2):
            if span_z == 0:
                world.set(x, by + 9 + ry, cz, "deepslate_tiles", Z_SHOPS)
            else:
                world.stair(x, by + 9 + ry, cz - span_z, "deepslate_tile", "south", "bottom", Z_SHOPS)
                world.stair(x, by + 9 + ry, cz + span_z, "deepslate_tile", "north", "bottom", Z_SHOPS)
        # Fill gable end walls inside roof triangle
        if span_z > 0:
            for gz in range(cz - span_z + 1, cz + span_z):
                for gx in (cx - hw, cx + hw):
                    if abs(gz - cz) <= 1 and ry in (1, 2):
                        world.set(gx, by + 9 + ry, gz, "light_blue_stained_glass", Z_SHOPS)
                    else:
                        world.set(gx, by + 9 + ry, gz, "diorite" if ry % 2 else "calcite", Z_SHOPS)

    # Side covered forge lean-to on South edge (cz + hd + 1..+3)
    for x in range(cx - 2, cx + 4):
        world.set(x, by, cz + hd + 1, "spruce_planks", Z_SHOPS)
        world.set(x, by, cz + hd + 2, "spruce_planks", Z_SHOPS)
        world.stair(x, by + 4, cz + hd + 1, "deepslate_tile", "north", "bottom", Z_SHOPS)
        world.stair(x, by + 3, cz + hd + 2, "deepslate_tile", "north", "bottom", Z_SHOPS)
    world.set(cx - 2, by + 1, cz + hd + 2, "spruce_fence", Z_SHOPS)
    world.set(cx - 2, by + 2, cz + hd + 2, "spruce_fence", Z_SHOPS)
    world.set(cx + 3, by + 1, cz + hd + 2, "spruce_fence", Z_SHOPS)
    world.set(cx + 3, by + 2, cz + hd + 2, "spruce_fence", Z_SHOPS)
    world.set(cx, by + 1, cz + hd + 1, "anvil", Z_SHOPS)
    world.set(cx + 1, by + 1, cz + hd + 1, "smithing_table", Z_SHOPS)
    world.set(cx + 2, by + 1, cz + hd + 1, "barrel", Z_SHOPS)

    # Iconic diorite/birch soul-lantern lamp post outside front door
    build_lamp_post(world, cx + hw + 3, by + 1, cz + 3, facing="west", soul=True, zone=Z_SHOPS)
    world.lantern(cx + hw + 1, by + 4, cz + 1, soul=True, hanging=True, zone=Z_SHOPS)


def build_witch_spire_boutique(world: VoxelWorld, cx: int, by: int, cz: int) -> None:
    """Hero Building B inspired by Screenshot 2026-04-05 015905.png.
    Calcite/diorite plaster walls, dark oak structural timber frame & veranda porch,
    and a tall curved pointed crimson/magenta witch spire roof!
    """
    hw, hd = 4, 4  # 9 x 9 core footprint

    # Foundation + open wraparound porch on East/North
    world.fill(cx - hw, by, cz - hd, cx + hw + 2, by, cz + hd, "stone_bricks", Z_SHOPS)
    world.fill(cx - hw + 1, by, cz - hd + 1, cx + hw - 1, by, cz + hd - 1, "spruce_planks", Z_SHOPS)

    # Plaster walls & dark oak pillars (Y = by+1 .. by+6)
    for y in range(by + 1, by + 6):
        for z in range(cz - hd, cz + hd + 1):
            for x in range(cx - hw, cx + hw + 1):
                on_x = x in (cx - hw, cx + hw)
                on_z = z in (cz - hd, cz + hd)
                if not (on_x or on_z):
                    continue
                if on_x and on_z:
                    world.log(x, y, z, "dark_oak", "y", Z_SHOPS)
                elif y == by + 5:
                    world.log(x, y, z, "dark_oak", "z" if on_x else "x", Z_SHOPS)
                else:
                    world.set(x, y, z, "calcite" if (x + y + z) % 3 else "white_concrete", Z_SHOPS)

    # Open porch columns & hanging soul lanterns on East front
    for pz in (cz - hd, cz - 1, cz + 1, cz + hd):
        for hy in range(1, 5):
            world.log(cx + hw + 2, by + hy, pz, "dark_oak", "y", Z_SHOPS)
    for pz in range(cz - hd, cz + hd + 1):
        world.slab(cx + hw + 2, by + 4, pz, "dark_oak", "top", Z_SHOPS)
        world.slab(cx + hw + 1, by + 4, pz, "dark_oak", "top", Z_SHOPS)
    world.lantern(cx + hw + 2, by + 3, cz - 2, soul=True, hanging=True, zone=Z_SHOPS)
    world.lantern(cx + hw + 2, by + 3, cz + 2, soul=True, hanging=True, zone=Z_SHOPS)

    # Doorway opening
    world.clear(cx + hw, by + 1, cz)
    world.clear(cx + hw, by + 2, cz)
    world.clear(cx + hw, by + 3, cz)
    world.set(cx, by + 1, cz, "enchanting_table", Z_SHOPS)

    # Tall curved pointed witch-hat crimson/magenta spire roof (16 blocks high!)
    roof_palette = ["crimson_planks", "nether_wart_block", "mangrove_planks", "crimson_hyphae"]
    for hy in range(17):
        t = hy / 16.0
        # Sweeping concave taper + subtle whimsical bend at the tip
        rad = max(0.4, (hw + 1.9) * ((1.0 - t) ** 1.38))
        bend_x = int(round(math.sin(t * math.pi * 0.9) * 1.4 * t))
        bend_z = int(round(-math.sin(t * math.pi * 0.7) * 0.8 * t))
        ry = by + 6 + hy
        ir = int(math.ceil(rad))
        for dz in range(-ir, ir + 1):
            for dx in range(-ir, ir + 1):
                d = math.sqrt(dx * dx + dz * dz)
                if d <= rad and (d >= rad - 1.35 or hy >= 12):
                    blk = grad_pick(roof_palette, (t * 0.55 + (dx + dz) * 0.08) % 1.0)
                    world.set(cx + bend_x + dx, ry, cz + bend_z + dz, blk, Z_SHOPS)


def build_fishmonger_stall(world: VoxelWorld, cx: int, by: int, cz: int, color_a: str, color_b: str) -> None:
    """Waterfront Fishmonger / Sell-Fish Market Stall with striped awning & ice trough."""
    world.fill(cx - 2, by, cz - 1, cx + 2, by, cz + 1, "spruce_planks", Z_SHOPS)
    for sx in (cx - 2, cx + 2):
        for sz in (cz - 1, cz + 1):
            for hy in (1, 2, 3):
                world.set(sx, by + hy, sz, "spruce_fence", Z_SHOPS)
    # Striped wool awning
    for dx in range(-2, 3):
        c = color_a if (dx + 2) % 2 == 0 else color_b
        world.set(cx + dx, by + 4, cz - 1, f"{c}_wool", Z_SHOPS)
        world.set(cx + dx, by + 3, cz, f"{c}_wool", Z_SHOPS)
        world.set(cx + dx, by + 3, cz + 1, f"{c}_carpet", Z_SHOPS)
    # Counter & packed-ice fish trough
    world.set(cx - 1, by + 1, cz - 1, "barrel", Z_SHOPS)
    world.set(cx, by + 1, cz - 1, "packed_ice", Z_SHOPS)
    world.set(cx + 1, by + 1, cz - 1, "barrel", Z_SHOPS)
    world.lantern(cx - 2, by + 3, cz - 1, soul=False, hanging=True, zone=Z_SHOPS)


def build_shop_district(world: VoxelWorld) -> None:
    # Hero Building A: Magic Tackle & Rod Forge (Ref-2)
    build_tackle_forge_cottage(world, -29, 15, -6)
    # Hero Building B: Witch-Spire Bait & Ring Boutique (Ref-1)
    build_witch_spire_boutique(world, -28, 16, 12)
    # 3 Waterfront Fishmonger / Sell-Fish Stalls along NW harbor boardwalk
    build_fishmonger_stall(world, -13, 14, -18, "cyan", "white")
    build_fishmonger_stall(world, -20, 14, -17, "red", "white")
    build_fishmonger_stall(world, -27, 14, -15, "yellow", "blue")
    # Small boardwalk deck under the stalls
    world.fill(-30, 13, -20, -10, 13, -13, "spruce_planks", Z_SHOPS)
    for sx in (-29, -22, -16, -11):
        for sy in range(5, 14):
            world.log(sx, sy, -20, "dark_oak", "y", Z_SHOPS)


# ---------------------------------------------------------------------------
# 5. Crates Sanctuary Islet (6 spaced MopoCrates pedestals + Shrine Canopy)
# ---------------------------------------------------------------------------

CRATE_SPECS = [
    ("Common", -78, "light_gray_concrete", "iron_block"),
    ("Uncommon", -46, "lime_concrete", "emerald_block"),
    ("Rare", -16, "light_blue_concrete", "diamond_block"),
    ("Epic", 16, "purple_concrete", "amethyst_block"),
    ("Legendary", 46, "orange_concrete", "gold_block"),
    ("Mythic", 78, "magenta_concrete", "crying_obsidian"),
]


def build_crates_shrine(world: VoxelWorld) -> Tuple[List[Dict], Tuple[int, int, int]]:
    cx, py, cz = 35, 16, 0

    # Arched stone-brick bridge across channel (X=14 -> X=25)
    build_arch_bridge(world, 14, 0, 25, 0, base_y=15, width=5, arch_h=2, style="stone", zone=Z_CRATES)

    # Raised circular Crates Sanctuary floor
    for dz in range(-11, 12):
        for dx in range(-11, 12):
            d = math.sqrt(dx * dx + dz * dz)
            if d > 11.2:
                continue
            px, pz = cx + dx, cz + dz
            if d > 10.2:
                b = "polished_deepslate"
            elif d > 9.0:
                b = "stone_bricks"
            elif d < 2.5:
                b = "sea_lantern" if (dx == 0 and dz == 0) else "calcite"
            else:
                b = "polished_andesite" if (dx + dz) % 2 == 0 else "diorite"
            world.set(px, py, pz, b, Z_CRATES)
            for cy in range(py + 1, py + 9):
                world.clear(px, cy, pz)

    # 6 Spaced MopoCrates Pedestals along East semicircle (radius 8.0, ~4.5-5.0 block spacing)
    crate_coords = []
    for name, deg, trim_block, core_block in CRATE_SPECS:
        ang = math.radians(deg)
        kx = int(round(cx + math.cos(ang) * 7.8))
        kz = int(round(cz + math.sin(ang) * 7.8))
        # 3x3 stepped pedestal
        world.fill(kx - 1, py, kz - 1, kx + 1, py, kz + 1, "polished_deepslate", Z_CRATES)
        world.set(kx - 1, py, kz - 1, trim_block, Z_CRATES)
        world.set(kx + 1, py, kz - 1, trim_block, Z_CRATES)
        world.set(kx - 1, py, kz + 1, trim_block, Z_CRATES)
        world.set(kx + 1, py, kz + 1, trim_block, Z_CRATES)
        world.set(kx, py + 1, kz, core_block, Z_CRATES)
        # Crate interaction anchor block (MopoCrates default chest sits at py+2)
        world.set(kx, py + 2, kz, "ender_chest" if name in ("Epic", "Mythic") else "chest[facing=west]", Z_CRATES)
        # Flanking corner lanterns
        world.lantern(kx, py + 1, kz - 1 if kz >= cz else kz + 1, soul=(name in ("Rare", "Mythic")), hanging=False, zone=Z_CRATES)
        crate_coords.append({"name": name, "x": kx, "y": py + 2, "z": kz})

    # Ornate Arched Shrine Canopy behind pedestals (X=41..46, Z=-6..6)
    for sz in (-6, -3, 3, 6):
        for hy in range(1, 9):
            world.log(44, py + hy, sz, "dark_oak", "y", Z_CRATES)
    for sz in (-5, 5):
        for hy in range(1, 7):
            world.log(39, py + hy, sz, "dark_oak", "y", Z_CRATES)
    # Sweeping curved deepslate & crimson canopy roof
    for rz in range(-7, 8):
        for rx in range(38, 47):
            t = abs(rz) / 7.0
            ry = py + 10 - int(round(t * t * 3.0))
            if rx in (38, 46):
                world.set(rx, ry, rz, "crimson_planks", Z_CRATES)
            else:
                world.set(rx, ry, rz, "deepslate_tiles" if (rx + rz) % 2 else "nether_wart_block", Z_CRATES)
    # Hanging amethyst + sea-lantern chandelier centerpiece
    world.set(40, py + 9, 0, "chain", Z_CRATES)
    world.set(40, py + 8, 0, "amethyst_block", Z_CRATES)
    world.set(40, py + 7, 0, "sea_lantern", Z_CRATES)
    world.lantern(40, py + 6, 0, soul=True, hanging=True, zone=Z_CRATES)

    return crate_coords, (cx, py + 1, cz)


# ---------------------------------------------------------------------------
# 6. RNG Voronoi Orbs & Mutation Side Pools (matching Random refs)
# ---------------------------------------------------------------------------

def build_rng_orbs_and_pools(world: VoxelWorld) -> None:
    # Orb 1: Abyssal / Diamond Orb (Screenshot 2026-12-22 015501.png)
    build_voronoi_orb(world, -34, 30, -36, radius=11.5, theme="abyssal", seed=17, zone=Z_ORBS)
    # Glowing cyan waterfall cascade pouring from orb into Abyssal pool
    for wz in (-37, -36, -35):
        for wy in range(WATER_Y + 1, 22):
            world.set(-34, wy, wz, "light_blue_stained_glass" if wy % 3 else "water[level=0]", Z_ORBS)
    # Pale quartz/diorite spire gazebo on NW islet (-47, 14, -25) (echoing left side of 015501.png)
    gx, gy, gz = -47, 14, -25
    world.cylinder(gx, gy, gy, gz, 3.8, "polished_diorite", Z_ORBS)
    for deg in range(0, 360, 60):
        px = int(round(gx + math.cos(math.radians(deg)) * 3.0))
        pz = int(round(gz + math.sin(math.radians(deg)) * 3.0))
        for hy in range(1, 6):
            world.set(px, gy + hy, pz, "quartz_pillar[axis=y]", Z_ORBS)
    for ry in range(4):
        world.cylinder(gx, gy + 6 + ry, gy + 6 + ry, gz, max(0.5, 3.5 - ry * 0.9), "calcite", Z_ORBS)
    world.set(gx, gy + 10, gz, "end_rod", Z_ORBS)
    world.lantern(gx, gy + 5, gz, soul=True, hanging=True, zone=Z_ORBS)

    # Orb 2: Coral / Mythic Reef Orb (Screenshot 2026-12-22 015422.png)
    build_voronoi_orb(world, 36, 29, -36, radius=10.8, theme="coral", seed=29, zone=Z_ORBS)
    # Coral fishing ring platform below
    world.cylinder(36, 13, 13, -25, 3.0, "spruce_planks", Z_ORBS)
    world.lantern(34, 14, -27, soul=False, hanging=False, zone=Z_ORBS)
    world.lantern(38, 14, -27, soul=False, hanging=False, zone=Z_ORBS)

    # Orb 3: Void / Mutation Rift Orb (Screenshot 2026-12-22 015445.png)
    build_voronoi_orb(world, -36, 28, 36, radius=10.5, theme="void", seed=43, zone=Z_ORBS)
    # Stone bridge connecting Shop Village / SW coast to Void Cove viewing deck
    build_arch_bridge(world, -24, 24, -32, 32, base_y=13, width=3, arch_h=1, style="stone", zone=Z_ORBS)
    world.cylinder(-32, 13, 13, 31, 3.2, "polished_deepslate", Z_ORBS)
    world.set(-32, 14, 34, "crying_obsidian", Z_ORBS)
    world.lantern(-32, 15, 34, soul=True, hanging=False, zone=Z_ORBS)


# ---------------------------------------------------------------------------
# 7. Portal / Warp Dock, Fishing Sailboat & AFK Fishing Gazebo
# ---------------------------------------------------------------------------

def build_portal_dock_and_afk(world: VoxelWorld) -> None:
    # Wide stone-and-timber Portal Dock (SE quadrant)
    world.fill(14, 13, 21, 29, 13, 41, "spruce_planks", Z_PORTAL)
    for sx in (14, 21, 29):
        for sz in (21, 28, 35, 41):
            for sy in range(4, 14):
                world.log(sx, sy, sz, "dark_oak", "y", Z_PORTAL)
    # Border stones
    for x in range(14, 30):
        world.set(x, 13, 21, "polished_deepslate", Z_PORTAL)
        world.set(x, 13, 41, "polished_deepslate", Z_PORTAL)
    # Stairs connecting SE path (Y=15) to Portal Dock (Y=13)
    for dx in range(16, 20):
        world.stair(dx, 15, 19, "stone_brick", "south", "bottom", Z_PORTAL)
        world.stair(dx, 14, 20, "stone_brick", "south", "bottom", Z_PORTAL)

    # Grand Warp Portal Archway at (+22, 13, +36) facing North
    px, py, pz = 22, 13, 36
    for dx in range(-4, 5):
        world.set(px + dx, py + 1, pz, "polished_deepslate", Z_PORTAL)
    for hy in range(1, 10):
        for sx in (-4, 4):
            b = "prismarine_bricks" if hy % 3 == 0 else ("crying_obsidian" if hy in (4, 7) else "deepslate_bricks")
            world.set(px + sx, py + hy, pz, b, Z_PORTAL)
    # Top arch crown
    for dx in range(-4, 5):
        world.set(px + dx, py + 10, pz, "polished_deepslate", Z_PORTAL)
    world.set(px - 2, py + 11, pz, "prismarine_bricks", Z_PORTAL)
    world.set(px + 2, py + 11, pz, "prismarine_bricks", Z_PORTAL)
    world.set(px, py + 11, pz, "sea_lantern", Z_PORTAL)
    world.set(px, py + 12, pz, "end_rod", Z_PORTAL)
    # Glowing portal vortex panes inside arch
    for hy in range(2, 10):
        for dx in range(-3, 4):
            v = "purple_stained_glass_pane" if (dx + hy) % 2 == 0 else "cyan_stained_glass_pane"
            world.set(px + dx, py + hy, pz, v, Z_PORTAL)
    world.lantern(px - 4, py + 5, pz - 1, soul=True, hanging=True, zone=Z_PORTAL)
    world.lantern(px + 4, py + 5, pz - 1, soul=True, hanging=True, zone=Z_PORTAL)

    # Moored Fishing Sailboat at (+39, 12, +28)
    bx, by, bz = 39, 12, 28
    for dx in range(-7, 8):
        t = abs(dx) / 7.5
        hw = max(0, int(round(3.0 * (1.0 - t * t))))
        for dz in range(-hw, hw + 1):
            if abs(dz) == hw:
                world.set(bx + dx, by, bz + dz, "dark_oak_planks", Z_PORTAL)
                world.set(bx + dx, by + 1, bz + dz, "spruce_planks", Z_PORTAL)
            else:
                world.set(bx + dx, by, bz + dz, "spruce_planks", Z_PORTAL)
    # Deck barrels & tall mast with billowing white sail
    world.set(bx - 3, by + 1, bz - 1, "barrel", Z_PORTAL)
    world.set(bx - 2, by + 1, bz + 1, "chest[facing=north]", Z_PORTAL)
    for my in range(1, 13):
        world.log(bx, by + my, bz, "spruce", "y", Z_PORTAL)
    for sy in range(4, 11):
        curve_x = 1 if 5 <= sy <= 9 else 0
        for sz in range(-4, 5):
            if abs(sz) <= 4 - (1 if sy in (4, 10) else 0):
                world.set(bx + curve_x, by + sy, bz + sz, "white_wool", Z_PORTAL)
    world.lantern(bx + 7, by + 2, bz, soul=False, hanging=False, zone=Z_PORTAL)
    world.lantern(bx - 7, by + 2, bz, soul=False, hanging=False, zone=Z_PORTAL)

    # AFK Fishing Gazebo at (-8, 13, +35) with footbridge from Leaderboard Plaza
    build_arch_bridge(world, -6, 21, -8, 29, base_y=13, width=3, arch_h=1, style="wood", zone=Z_PORTAL)
    ax, ay, az = -8, 13, 35
    world.cylinder(ax, ay, ay, az, 6.4, "spruce_planks", Z_PORTAL)
    for deg in range(0, 360, 45):
        px = int(round(ax + math.cos(math.radians(deg)) * 5.6))
        pz = int(round(az + math.sin(math.radians(deg)) * 5.6))
        for sy in range(5, ay + 1):
            world.log(px, sy, pz, "dark_oak", "y", Z_PORTAL)
        for hy in range(1, 5):
            world.log(px, ay + hy, pz, "dark_oak", "y", Z_PORTAL)
    # Center glowing water-well fishing hole!
    for dz in (-1, 0, 1):
        for dx in (-1, 0, 1):
            world.set(ax + dx, ay, az + dz, "water[level=0]", Z_PORTAL)
    world.set(ax, ay - 1, az, "sea_lantern", Z_PORTAL)
    # Octagonal pitched roof
    for ry in range(5):
        world.cylinder(ax, ay + 5 + ry, ay + 5 + ry, az, max(0.8, 6.8 - ry * 1.45), "deepslate_tiles" if ry % 2 == 0 else "deepslate_bricks", Z_PORTAL)
    world.lantern(ax, ay + 4, az, soul=True, hanging=True, zone=Z_PORTAL)


# ---------------------------------------------------------------------------
# 8. Trees, Street Lamps & Coastal Foliage Decor
# ---------------------------------------------------------------------------

def build_trees_and_decor(world: VoxelWorld) -> None:
    tree_placements = [
        # (x, z, style, scale, seed) — vibrant 5-color palette from Screenshot 2026-04-05
        (-18, -9, "cherry", 1.15, 101),
        (-11, 4, "teal", 1.05, 102),
        (10, -8, "amber", 1.00, 103),
        (11, 9, "crimson", 1.05, 104),
        (-38, -1, "amethyst", 1.10, 105),
        (-37, 13, "cherry", 0.95, 106),
        (-22, 18, "teal", 0.90, 107),
        (29, -9, "cherry", 1.15, 108),
        (41, -10, "amber", 1.05, 109),
        (42, 10, "amethyst", 1.10, 110),
        (28, 9, "crimson", 0.95, 111),
        (23, -36, "amber", 0.78, 112),
        (37, -30, "cherry", 0.85, 113),
        (-45, -20, "teal", 0.82, 114),
        (-4, -10, "cherry", 0.85, 115),
        (7, 16, "teal", 0.90, 116),
    ]
    for tx, tz, style, scale, seed in tree_placements:
        # Find top ground Y
        ground_y = WATER_Y
        for y in range(25, 10, -1):
            b = world.get(tx, y, tz)
            if b and ("grass" in b or "moss" in b or "dirt" in b or "stone" in b or "sand" in b):
                ground_y = y
                break
        if ground_y >= WATER_Y + 1:
            build_fantasy_tree(world, tx, ground_y + 1, tz, style=style, scale=scale, seed=seed, zone=Z_DECOR)

    # Diorite/birch soul-lantern street lamps along roads & plazas
    lamp_positions = [
        (-4, 15, -11, "east"),
        (4, 15, -11, "west"),
        (-13, 15, -3, "south"),
        (-20, 15, -3, "south"),
        (-13, 15, 3, "north"),
        (12, 15, -3, "south"),
        (12, 15, 3, "north"),
        (28, 16, -3, "south"),
        (28, 16, 3, "north"),
        (-5, 15, 10, "east"),
        (5, 15, 10, "west"),
        (11, 15, 12, "west"),
        (15, 13, 25, "east"),
        (27, 13, 25, "west"),
    ]
    for lx, ly, lz, facing in lamp_positions:
        build_lamp_post(world, lx, ly + 1, lz, facing=facing, soul=True, zone=Z_DECOR)

    # Coastal flowers & short grass tufts on open grass blocks
    rng = random.Random(777)
    flowers = ["pink_tulip", "blue_orchid", "poppy", "dandelion", "short_grass", "short_grass"]
    for z in range(-48, 49, 2):
        for x in range(-48, 49, 2):
            if rng.random() > 0.22:
                continue
            for y in range(20, 12, -1):
                below = world.get(x, y, z)
                above = world.get(x, y + 1, z)
                if below and ("grass_block" in below or "moss_block" in below) and above is None:
                    world.set(x, y + 1, z, rng.choice(flowers), Z_DECOR)
                    break


# ---------------------------------------------------------------------------
# Main Build & Verification Entrypoint
# ---------------------------------------------------------------------------

def main() -> int:
    t0 = time.perf_counter()
    out_dir = os.path.join(SCRIPT_DIR, "output")
    os.makedirs(out_dir, exist_ok=True)

    world = VoxelWorld()
    build_terrain_and_ocean(world)
    build_spawn_plaza(world)
    build_harbor_piers_and_lighthouse(world)
    build_shop_district(world)
    crate_coords, crates_center = build_crates_shrine(world)
    build_rng_orbs_and_pools(world)
    build_portal_dock_and_afk(world)
    build_trees_and_decor(world)

    flat = world.to_flat_dict()
    by_zone = world.by_zone()
    dt_gen = time.perf_counter() - t0
    print(f"[GEN] Built {len(flat):,} blocks across {len(by_zone)} zones in {dt_gen:.2f}s")

    # Export Sponge .schem v2
    schem_path = os.path.join(out_dir, "fishing_rng_spawn.schem")
    schem_info = write_sponge_schem(flat, schem_path, spawn_offset=SPAWN_POS, data_version=3955)
    schem_check = verify_schem(schem_path)
    assert schem_check["non_air_count"] == len(flat), "Sponge .schem non-air count mismatch!"
    print(f"[SCHEM] OK {schem_check['width']}x{schem_check['height']}x{schem_check['length']} | palette={schem_check['palette_size']} | blocks={schem_check['non_air_count']:,} | {schem_info['bytes']:,} B")

    # Export Litematica v6
    lite_path = os.path.join(out_dir, "fishing_rng_spawn.litematic")
    lite_info = write_litematic(flat, lite_path, data_version=3955)
    lite_check = verify_litematic(lite_path)
    assert lite_check["non_air_count"] == len(flat), "Litematica non-air count mismatch!"
    print(f"[LITEMATIC] OK {lite_check['width']}x{lite_check['height']}x{lite_check['length']} | palette={lite_check['palette_size']} | bits={lite_check['bits_per_block']} | blocks={lite_check['non_air_count']:,} | {lite_info['bytes']:,} B")

    # Save compact gzipped zone JSON for Blender builder
    palette_strs = sorted(set(flat.values()))
    pal_idx = {b: i for i, b in enumerate(palette_strs)}
    zone_payload: Dict[str, List[List[int]]] = {}
    for zname, zdict in by_zone.items():
        zone_payload[zname] = [[x, y, z, pal_idx[b]] for (x, y, z), b in zdict.items()]
    voxels_json_gz = os.path.join(out_dir, "spawn_voxels.json.gz")
    with gzip.open(voxels_json_gz, "wt", encoding="utf-8", compresslevel=5) as f:
        json.dump(
            {
                "spawn_pos": list(SPAWN_POS),
                "water_y": WATER_Y,
                "palette": palette_strs,
                "zones": zone_payload,
            },
            f,
        )
    print(f"[JSON.GZ] Saved {voxels_json_gz} ({os.path.getsize(voxels_json_gz):,} B)")

    # Write server setup coordinates guide
    coord_md = os.path.join(out_dir, "map_coordinates.md")
    lines = [
        "# Fishing RNG Harbor Spawn — Minecraft Coordinates Guide",
        "",
        "Paste `fishing_rng_spawn.schem` with WorldEdit/FAWE (`//schem load fishing_rng_spawn` -> `//paste`) or load `fishing_rng_spawn.litematic` in Litematica.",
        "`WEOffset` is centered directly on `/setworldspawn` (`0, 16, 0`), facing North (`-Z`) toward the Main Fishing Pier, Lighthouse, Abyssal Orb & Coral Orb.",
        "",
        f"- **Dimensions**: `{schem_check['width']} × {schem_check['height']} × {schem_check['length']}` blocks",
        f"- **Total Non-Air Blocks**: `{len(flat):,}` (`{schem_check['palette_size']}` unique blockstates)",
        f"- **Water Level**: `Y = {WATER_Y}`",
        "",
        "## Key Landmarks & Plugin Setup",
        "",
        "| Area / Landmark | Minecraft Coordinates `(X, Y, Z)` | Notes |",
        "| :--- | :--- | :--- |",
        f"| **World Spawn** | `({SPAWN_POS[0]}, {SPAWN_POS[1]}, {SPAWN_POS[2]})` | Compass-rose plaza (`//paste` anchor) |",
        "| **Main Fishing Pier** | `(0, 14, -26)` | T-head casting deck overlooking bay |",
        "| **Leaderboards Podium** | `(0, 17, 13)` (#1 Gold) / `(-3, 17, 12)` (#2) / `(3, 17, 12)` (#3) | Faces North toward Spawn |",
        "| **Server Info & Rules Pavilion** | `(-14, 16, 12)` | Lectern & framed rules wall |",
        "| **Magic Tackle & Rod Forge (Shop A)** | `(-23, 16, -5)` | Entrance to rod/ring forge cottage |",
        "| **Witch-Spire Bait & Ring Boutique (Shop B)** | `(-23, 17, 12)` | Entrance to tall crimson spire shop |",
        "| **Fishmonger / Sell Stalls** | `(-13, 15, -18)`, `(-20, 15, -17)`, `(-27, 15, -15)` | 3 waterfront sell NPC stalls |",
        f"| **Crates Sanctuary Center** | `{crates_center}` | Cross stone-brick arch bridge East |",
        "| **Warp / Portal Dock** | `(22, 15, 36)` | Grand prismarine/deepslate archway |",
        "| **Moored Sailboat** | `(39, 13, 28)` | East of Portal Dock |",
        "| **AFK Fishing Gazebo** | `(-8, 14, 35)` | Over-water octagon w/ center fishing well |",
        "| **Coastal Lighthouse** | `(19, 16, -36)` | Beacon rises to `Y = 46` |",
        "| **Abyssal / Diamond Orb Pool** | `(-34, 13, -36)` | Orb centered at `(-34, 30, -36)` |",
        "| **Coral / Mythic Reef Orb Pool** | `(36, 13, -36)` | Orb centered at `(36, 29, -36)` |",
        "| **Void / Mutation Rift Orb Pool** | `(-36, 13, 36)` | Orb centered at `(-36, 28, 36)` |",
        "",
        "## `MopoCrates` Pedestal Locations (6 Rarity Crates)",
        "",
        "| Rarity | Crate Anchor `(X, Y, Z)` | Hologram Height (`Y + 2.55`) |",
        "| :--- | :--- | :--- |",
    ]
    for c in crate_coords:
        lines.append(f"| **{c['name']}** | `({c['x']}, {c['y']}, {c['z']})` | `{c['y'] + 2.55:.2f}` |")
    with open(coord_md, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print(f"[DOCS] Saved {coord_md}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
