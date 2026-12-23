"""Scaffold a reusable Minecraft Blender asset (unified voxel_core, Blender 5.3 scene builder, exporter, and modular orchestrator)

@tool: mc_asset_scaffold
@scope: blender
@summary: Scaffold a reusable Minecraft Blender asset (unified voxel_core, Blender 5.3 scene builder, exporter, and modular orchestrator)
@usage: <category> <slug> [--lighting daylight|deep_dark] [--bounds minx,maxx,miny,maxy,minz,maxz]
@triggers: blender,minecraft,scaffold,voxel,asset,island,building,structure
"""

"""Scaffold a reusable Minecraft Blender asset under workspace/BlenderAssets/<category>/<slug>/.

Generates 5 self-contained, portable files:
  1. voxel_core.py            (Unified Overworld + Sculk AgX palette, VoxelWorld, vein_auto, draw_6conn_curve, 2D noise)
  2. blender_scene_builder.py (Dual-mode Blender 5.3+ builder, all shaped geometries, Voronoi shaders, auto-framed 6-cam rig)
  3. export_schematic.py      (.schem v2 + .litematic v6 exporter reusing MedievalFishingSpawn/schematic_io.py)
  4. build_<slug>.py          (Modular orchestrator discovering 01_*.py..06_*.py, --terrain-only, coordinates.md)
  5. 01_terrain.py            (Minimal valid starter terrain module so --terrain-only passes immediately)
"""
import argparse
import os
import re
import sys
from typing import Tuple

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")

VALID_CATEGORIES = ("buildings", "structures", "trees", "decorations", "paths")
VALID_LIGHTING = ("daylight", "deep_dark")


def _slugify(name: str) -> str:
    s = re.sub(r"[^a-z0-9]+", "_", name.strip().lower()).strip("_")
    if not s:
        raise ValueError(f"Invalid asset slug: {name!r}")
    return s


def _parse_bounds(raw: str) -> Tuple[int, int, int, int, int, int]:
    parts = [p.strip() for p in raw.split(",")]
    if len(parts) != 6:
        raise ValueError(f"--bounds expects 6 ints (minx,maxx,miny,maxy,minz,maxz), got {raw!r}")
    vals = tuple(int(p) for p in parts)
    if vals[0] > vals[1] or vals[2] > vals[3] or vals[4] > vals[5]:
        raise ValueError(f"Invalid min>max ordering in --bounds: {vals}")
    return vals  # type: ignore[return-value]


def _find_repo_root() -> str:
    here = os.path.dirname(os.path.abspath(__file__))
    cur = here
    for _ in range(8):
        if os.path.isdir(os.path.join(cur, "workspace", "BlenderAssets")):
            return cur
        parent = os.path.dirname(cur)
        if parent == cur:
            break
        cur = parent
    return os.getcwd()


VOXEL_CORE_TEMPLATE = r'''"""Unified voxel engine, Overworld + Sculk MC 1.21+/26.3 palette, noise, and 6-connected helpers.

Coordinate convention:
- Minecraft: (+X East, +Y Up, +Z South)
- Blender:   (+X East, +Y North, +Z Up)   =>  (x, -z, y)
- Scale:     1 Blender unit = 1 Minecraft block
"""
from __future__ import annotations

import gzip
import json
import math
import os
from typing import Any, Dict, List, Optional, Sequence, Set, Tuple


def _b(rgb, rough=0.82, metal=0.0, emit=0.0, alpha=1.0, shape="full", opaque=True, special=None):
    return {
        "rgb": rgb,
        "roughness": rough,
        "metallic": metal,
        "emission": emit,
        "alpha": alpha,
        "shape": shape,
        "opaque": opaque,
        "special": special,
    }


# AgX-calibrated RGB values (dark stone/wood lifted to ~0.20-0.38 so details remain readable)
BLOCK_PALETTE: Dict[str, Dict[str, Any]] = {
    # Stone / Slate / Ancient City Masonry
    "stone": _b((0.49, 0.49, 0.50), 0.88),
    "cobblestone": _b((0.45, 0.45, 0.46), 0.92),
    "mossy_cobblestone": _b((0.36, 0.46, 0.32), 0.90, special="mossy_stone"),
    "andesite": _b((0.54, 0.55, 0.55), 0.84),
    "polished_andesite": _b((0.62, 0.63, 0.62), 0.62),
    "tuff": _b((0.41, 0.42, 0.40), 0.88),
    "polished_tuff": _b((0.46, 0.47, 0.44), 0.72),
    "tuff_bricks": _b((0.44, 0.46, 0.44), 0.78),
    "stone_bricks": _b((0.56, 0.56, 0.55), 0.78),
    "mossy_stone_bricks": _b((0.40, 0.49, 0.35), 0.82, special="mossy_stone"),
    "cracked_stone_bricks": _b((0.46, 0.46, 0.45), 0.88),
    "chiseled_stone_bricks": _b((0.53, 0.53, 0.52), 0.74),
    "emerald_ore": _b((0.46, 0.48, 0.47), 0.64, emit=1.6, special="emerald_ore"),
    "deepslate": _b((0.28, 0.30, 0.35), 0.86),
    "cobbled_deepslate": _b((0.25, 0.28, 0.33), 0.90),
    "polished_deepslate": _b((0.30, 0.33, 0.39), 0.56),
    "deepslate_bricks": _b((0.26, 0.29, 0.35), 0.68),
    "cracked_deepslate_bricks": _b((0.23, 0.25, 0.30), 0.82),
    "deepslate_tiles": _b((0.22, 0.25, 0.31), 0.60),
    "cracked_deepslate_tiles": _b((0.20, 0.22, 0.27), 0.78),
    "chiseled_deepslate": _b((0.34, 0.37, 0.43), 0.64),
    "reinforced_deepslate": _b((0.38, 0.44, 0.46), 0.54, metal=0.18),
    "basalt": _b((0.29, 0.30, 0.33), 0.88),
    "polished_basalt": _b((0.35, 0.37, 0.41), 0.66),
    "diorite": _b((0.76, 0.75, 0.74), 0.80),
    "polished_diorite": _b((0.82, 0.81, 0.80), 0.56),
    "calcite": _b((0.88, 0.86, 0.80), 0.78),
    "bone_block": _b((0.84, 0.81, 0.72), 0.76),
    "sandstone": _b((0.82, 0.75, 0.58), 0.84),
    "smooth_sandstone": _b((0.84, 0.78, 0.63), 0.76),
    "gravel": _b((0.51, 0.50, 0.48), 0.94),
    "sand": _b((0.84, 0.79, 0.60), 0.90),
    "clay": _b((0.61, 0.64, 0.69), 0.86),
    "dark_prismarine": _b((0.20, 0.42, 0.39), 0.56, special="prismarine"),
    "prismarine_bricks": _b((0.28, 0.58, 0.54), 0.54, special="prismarine"),
    "prismarine": _b((0.32, 0.62, 0.57), 0.62, special="prismarine"),
    "oxidized_copper": _b((0.27, 0.58, 0.52), 0.58, metal=0.62, special="oxidized_copper"),
    "oxidized_cut_copper": _b((0.29, 0.60, 0.54), 0.54, metal=0.64, special="oxidized_copper"),
    "oxidized_copper_grate": _b((0.26, 0.56, 0.50), 0.48, metal=0.72, shape="grate", opaque=False),
    "oxidized_copper_bulb": _b((0.30, 0.68, 0.62), 0.42, metal=0.60, emit=2.2),
    "weathered_copper": _b((0.36, 0.56, 0.48), 0.56, metal=0.68, special="oxidized_copper"),
    "weathered_cut_copper": _b((0.38, 0.58, 0.49), 0.52, metal=0.68, special="oxidized_copper"),
    "smooth_quartz": _b((0.92, 0.90, 0.87), 0.46),
    "quartz_pillar": _b((0.90, 0.89, 0.86), 0.48),
    "chiseled_quartz_block": _b((0.89, 0.87, 0.84), 0.50),
    "beacon": _b((0.40, 0.92, 0.96), 0.16, emit=3.2, shape="beacon", opaque=False),
    "lodestone": _b((0.48, 0.50, 0.53), 0.48, metal=0.45),
    "end_rod": _b((0.94, 0.92, 0.88), 0.25, emit=2.4, shape="end_rod", opaque=False),
    "tube_coral_block": _b((0.22, 0.36, 0.84), 0.82),
    "brain_coral_block": _b((0.84, 0.34, 0.62), 0.82),
    "bubble_coral_block": _b((0.64, 0.20, 0.72), 0.82),
    "horn_coral_block": _b((0.88, 0.76, 0.24), 0.82),
    "tube_coral": _b((0.24, 0.42, 0.90), 0.74, shape="coral", opaque=False),
    "brain_coral": _b((0.88, 0.38, 0.66), 0.74, shape="coral", opaque=False),
    "bubble_coral": _b((0.68, 0.24, 0.76), 0.74, shape="coral", opaque=False),
    "horn_coral": _b((0.92, 0.80, 0.26), 0.74, shape="coral", opaque=False),
    "tube_coral_fan": _b((0.26, 0.46, 0.92), 0.72, shape="coral_fan", opaque=False),
    "brain_coral_fan": _b((0.90, 0.42, 0.70), 0.72, shape="coral_fan", opaque=False),
    "tube_coral_wall_fan": _b((0.26, 0.46, 0.92), 0.72, shape="coral_wall_fan", opaque=False),
    "brain_coral_wall_fan": _b((0.90, 0.42, 0.70), 0.72, shape="coral_wall_fan", opaque=False),
    "sea_pickle": _b((0.44, 0.68, 0.30), 0.46, emit=1.6, shape="sea_pickle", opaque=False),
    "structure_void": _b((0.24, 0.82, 0.94), 0.10, emit=0.22, alpha=0.32, shape="void", opaque=False, special="structure_void"),

    # Earth / Garden / Foliage
    "grass_block": _b((0.30, 0.50, 0.19), 0.88, special="grass_block"),
    "moss_block": _b((0.32, 0.49, 0.17), 0.92),
    "moss_carpet": _b((0.33, 0.50, 0.18), 0.92, shape="carpet", opaque=False),
    "dirt": _b((0.46, 0.32, 0.21), 0.95),
    "coarse_dirt": _b((0.41, 0.28, 0.18), 0.96),
    "rooted_dirt": _b((0.47, 0.33, 0.22), 0.95),
    "podzol": _b((0.40, 0.27, 0.15), 0.94, special="podzol"),
    "dirt_path": _b((0.61, 0.49, 0.30), 0.90, special="dirt_path"),
    "oak_leaves": _b((0.23, 0.44, 0.14), 0.86, special="leaves"),
    "spruce_leaves": _b((0.14, 0.28, 0.15), 0.88, special="leaves"),
    "dark_oak_leaves": _b((0.16, 0.34, 0.12), 0.86, special="leaves"),
    "azalea_leaves": _b((0.31, 0.49, 0.17), 0.84, special="leaves"),
    "flowering_azalea_leaves": _b((0.32, 0.50, 0.18), 0.82, special="flowering_azalea"),
    "azalea": _b((0.31, 0.49, 0.17), 0.84, shape="azalea", opaque=False, special="leaves"),
    "flowering_azalea": _b((0.32, 0.50, 0.18), 0.82, shape="azalea", opaque=False, special="flowering_azalea"),
    "sweet_berry_bush": _b((0.19, 0.37, 0.14), 0.86, shape="berry_bush", opaque=False, special="berry_bush"),
    "short_grass": _b((0.31, 0.51, 0.19), 0.88, shape="fern", opaque=False),
    "tall_grass": _b((0.30, 0.50, 0.19), 0.88, shape="tall_fern", opaque=False),
    "fern": _b((0.22, 0.43, 0.15), 0.88, shape="fern", opaque=False),
    "large_fern": _b((0.21, 0.42, 0.15), 0.88, shape="tall_fern", opaque=False),
    "lily_of_the_valley": _b((0.92, 0.95, 0.89), 0.72, shape="flower", opaque=False),
    "brown_mushroom": _b((0.58, 0.43, 0.29), 0.80, shape="mushroom", opaque=False),
    "red_mushroom": _b((0.82, 0.18, 0.15), 0.78, shape="mushroom", opaque=False),
    "vine": _b((0.20, 0.41, 0.13), 0.88, shape="vein", opaque=False),
    "poppy": _b((0.86, 0.18, 0.18), 0.72, shape="flower", opaque=False),
    "dandelion": _b((0.95, 0.84, 0.18), 0.72, shape="flower", opaque=False),
    "cornflower": _b((0.28, 0.45, 0.88), 0.72, shape="flower", opaque=False),
    "blue_orchid": _b((0.24, 0.70, 0.90), 0.72, shape="flower", opaque=False),
    "allium": _b((0.76, 0.48, 0.90), 0.72, shape="flower", opaque=False),
    "potted_poppy": _b((0.84, 0.20, 0.20), 0.76, shape="potted", opaque=False),
    "potted_cornflower": _b((0.28, 0.45, 0.88), 0.76, shape="potted", opaque=False),
    "potted_fern": _b((0.24, 0.45, 0.17), 0.78, shape="potted", opaque=False),
    "potted_dandelion": _b((0.94, 0.82, 0.20), 0.76, shape="potted", opaque=False),
    "potted_allium": _b((0.72, 0.44, 0.88), 0.76, shape="potted", opaque=False),
    "potted_azalea_bush": _b((0.35, 0.52, 0.18), 0.78, shape="potted", opaque=False),
    "cherry_leaves": _b((0.94, 0.62, 0.78), 0.84, special="cherry_leaves"),
    "pink_petals": _b((0.97, 0.68, 0.83), 0.78, shape="pink_petals", opaque=False, special="cherry_leaves"),
    "spore_blossom": _b((0.92, 0.56, 0.76), 0.74, emit=0.25, shape="spore_blossom", opaque=False),
    "pink_tulip": _b((0.95, 0.56, 0.74), 0.72, shape="flower", opaque=False),
    "white_tulip": _b((0.94, 0.94, 0.92), 0.72, shape="flower", opaque=False),
    "peony": _b((0.94, 0.54, 0.75), 0.76, shape="tall_flower", opaque=False, special="cherry_leaves"),
    "potted_pink_tulip": _b((0.94, 0.56, 0.74), 0.76, shape="potted", opaque=False),
    "potted_cherry_sapling": _b((0.94, 0.62, 0.78), 0.76, shape="potted", opaque=False),
    "cherry_sapling": _b((0.94, 0.62, 0.78), 0.76, shape="flower", opaque=False),
    "amethyst_block": _b((0.62, 0.42, 0.82), 0.34, emit=0.30),
    "budding_amethyst": _b((0.68, 0.46, 0.88), 0.30, emit=0.45),

    # Woods / Plaster / Terracotta / Wool / Carpets / Beds
    "cherry_log": _b((0.30, 0.19, 0.22), 0.84, special="cherry_log"),
    "cherry_wood": _b((0.30, 0.19, 0.22), 0.84),
    "stripped_cherry_log": _b((0.84, 0.58, 0.55), 0.76),
    "stripped_cherry_wood": _b((0.84, 0.58, 0.55), 0.76),
    "cherry_planks": _b((0.89, 0.67, 0.65), 0.74),
    "cherry_trapdoor": _b((0.86, 0.63, 0.61), 0.76, shape="trapdoor", opaque=False),
    "cherry_door": _b((0.86, 0.63, 0.61), 0.76, shape="door", opaque=False),
    "pink_terracotta": _b((0.64, 0.36, 0.39), 0.84),
    "pink_wool": _b((0.94, 0.58, 0.72), 0.94),
    "pink_carpet": _b((0.94, 0.58, 0.72), 0.94, shape="carpet", opaque=False),
    "pink_stained_glass_pane": _b((0.96, 0.64, 0.78), 0.10, alpha=0.58, emit=0.35, shape="pane", opaque=False),
    "spruce_log": _b((0.25, 0.17, 0.10), 0.90),
    "spruce_wood": _b((0.25, 0.17, 0.10), 0.90),
    "stripped_spruce_log": _b((0.43, 0.31, 0.19), 0.82),
    "dark_oak_log": _b((0.32, 0.23, 0.15), 0.86, special="dark_oak_log"),
    "dark_oak_wood": _b((0.31, 0.22, 0.14), 0.86),
    "stripped_dark_oak_log": _b((0.43, 0.31, 0.20), 0.80),
    "stripped_dark_oak_wood": _b((0.43, 0.31, 0.20), 0.80),
    "oak_log": _b((0.42, 0.33, 0.20), 0.90),
    "stripped_oak_log": _b((0.68, 0.55, 0.33), 0.80),
    "spruce_planks": _b((0.44, 0.32, 0.18), 0.76),
    "oak_planks": _b((0.63, 0.50, 0.30), 0.76),
    "dark_oak_planks": _b((0.25, 0.16, 0.09), 0.76),
    "birch_planks": _b((0.75, 0.68, 0.47), 0.76),
    "spruce_trapdoor": _b((0.40, 0.28, 0.16), 0.78, shape="trapdoor", opaque=False),
    "oak_trapdoor": _b((0.58, 0.45, 0.26), 0.78, shape="trapdoor", opaque=False),
    "dark_oak_trapdoor": _b((0.22, 0.14, 0.08), 0.78, shape="trapdoor", opaque=False),
    "dark_oak_door": _b((0.24, 0.15, 0.08), 0.74, shape="door", opaque=False),
    "spruce_door": _b((0.39, 0.27, 0.15), 0.76, shape="door", opaque=False),
    "oak_door": _b((0.60, 0.46, 0.26), 0.76, shape="door", opaque=False),
    "white_terracotta": _b((0.82, 0.75, 0.68), 0.82),
    "terracotta": _b((0.59, 0.36, 0.26), 0.86),
    "brown_terracotta": _b((0.31, 0.21, 0.14), 0.86),
    "light_gray_terracotta": _b((0.56, 0.50, 0.46), 0.84),
    "cyan_terracotta": _b((0.26, 0.39, 0.41), 0.80),
    "white_wool": _b((0.91, 0.90, 0.87), 0.95),
    "gray_wool": _b((0.32, 0.34, 0.37), 0.96),
    "red_wool": _b((0.66, 0.16, 0.16), 0.95),
    "yellow_wool": _b((0.92, 0.73, 0.16), 0.95),
    "blue_wool": _b((0.20, 0.28, 0.64), 0.95),
    "brown_wool": _b((0.40, 0.26, 0.15), 0.95),
    "red_carpet": _b((0.66, 0.16, 0.16), 0.95, shape="carpet", opaque=False),
    "yellow_carpet": _b((0.92, 0.73, 0.16), 0.95, shape="carpet", opaque=False),
    "white_carpet": _b((0.91, 0.89, 0.85), 0.95, shape="carpet", opaque=False),
    "blue_carpet": _b((0.20, 0.28, 0.64), 0.95, shape="carpet", opaque=False),
    "brown_carpet": _b((0.40, 0.26, 0.15), 0.95, shape="carpet", opaque=False),
    "gray_carpet": _b((0.34, 0.36, 0.39), 0.96, shape="carpet", opaque=False),
    "cyan_carpet": _b((0.14, 0.50, 0.56), 0.94, shape="carpet", opaque=False),
    "red_bed": _b((0.70, 0.16, 0.16), 0.90, shape="bed", opaque=False),

    # Sculk Family (Deep Dark)
    "sculk": _b((0.08, 0.24, 0.30), 0.54, emit=0.35, special="sculk"),
    "sculk_catalyst": _b((0.16, 0.36, 0.40), 0.48, emit=0.55, special="catalyst"),
    "sculk_vein": _b((0.09, 0.42, 0.48), 0.42, emit=0.95, shape="vein", opaque=False, special="sculk_vein"),
    "sculk_sensor": _b((0.10, 0.48, 0.56), 0.42, emit=1.8, shape="sensor", opaque=False, special="sensor"),
    "sculk_shrieker": _b((0.18, 0.42, 0.46), 0.46, emit=1.6, shape="shrieker", opaque=False, special="shrieker"),
    "deepslate_diamond_ore": _b((0.28, 0.34, 0.40), 0.55, emit=1.6, special="diamond_ore"),

    # Lighting / Metal / Props / Glass
    "lantern": _b((0.99, 0.75, 0.28), 0.26, emit=5.8, shape="lantern", opaque=False),
    "soul_lantern": _b((0.36, 0.90, 0.98), 0.24, emit=5.2, shape="lantern", opaque=False),
    "campfire": _b((0.98, 0.50, 0.12), 0.70, emit=5.2, shape="campfire", opaque=False),
    "soul_campfire": _b((0.32, 0.88, 0.96), 0.52, emit=5.0, shape="campfire", opaque=False),
    "sea_lantern": _b((0.28, 0.80, 0.90), 0.24, emit=2.1),
    "cyan_candle": _b((0.20, 0.72, 0.78), 0.65, emit=2.8, shape="candle", opaque=False),
    "chain": _b((0.24, 0.27, 0.32), 0.35, metal=0.88, shape="chain", opaque=False),
    "iron_bars": _b((0.40, 0.43, 0.48), 0.35, metal=0.86, shape="pane", opaque=False),
    "furnace": _b((0.46, 0.46, 0.48), 0.82),
    "smoker": _b((0.42, 0.38, 0.34), 0.84),
    "cauldron": _b((0.24, 0.25, 0.28), 0.45, metal=0.75, shape="cauldron", opaque=False),
    "water_cauldron": _b((0.24, 0.36, 0.52), 0.32, metal=0.45, shape="cauldron", opaque=False),
    "bookshelf": _b((0.56, 0.40, 0.23), 0.82),
    "chiseled_bookshelf": _b((0.50, 0.36, 0.21), 0.82),
    "lectern": _b((0.64, 0.48, 0.28), 0.78, shape="lectern", opaque=False),
    "barrel": _b((0.49, 0.36, 0.21), 0.80),
    "chest": _b((0.58, 0.38, 0.15), 0.72, shape="chest", opaque=False),
    "crafting_table": _b((0.55, 0.38, 0.21), 0.80),
    "hay_block": _b((0.76, 0.62, 0.18), 0.92),
    "decorated_pot": _b((0.62, 0.38, 0.28), 0.76, shape="potted", opaque=False),
    "cobweb": _b((0.88, 0.88, 0.90), 0.95, alpha=0.45, shape="flower", opaque=False),
    "cyan_stained_glass": _b((0.12, 0.62, 0.72), 0.12, emit=0.35, alpha=0.58),
    "glass_pane": _b((0.82, 0.90, 0.95), 0.08, alpha=0.42, shape="pane", opaque=False),
    "white_stained_glass_pane": _b((0.94, 0.92, 0.88), 0.12, alpha=0.52, emit=0.55, shape="pane", opaque=False),
    "yellow_stained_glass_pane": _b((0.98, 0.80, 0.34), 0.10, alpha=0.68, emit=1.55, shape="pane", opaque=False),
    "orange_stained_glass_pane": _b((0.96, 0.60, 0.24), 0.10, alpha=0.66, emit=1.35, shape="pane", opaque=False),
}

_SUFFIX_SHAPES = (
    ("_stairs", "stair"),
    ("_slab", "slab"),
    ("_fence_gate", "fence"),
    ("_fence", "fence"),
    ("_wall", "wall"),
    ("_trapdoor", "trapdoor"),
    ("_carpet", "carpet"),
    ("_pane", "pane"),
    ("_door", "door"),
    ("_bed", "bed"),
    ("_candle", "candle"),
    ("_wall_fan", "coral_wall_fan"),
    ("_coral_fan", "coral_fan"),
    ("_coral", "coral"),
)

_EXACT_STEM_MAP = {
    "deepslate_tile": "deepslate_tiles",
    "deepslate_brick": "deepslate_bricks",
    "cobbled_deepslate": "cobbled_deepslate",
    "polished_deepslate": "polished_deepslate",
    "cracked_deepslate_brick": "cracked_deepslate_bricks",
    "cracked_deepslate_tile": "cracked_deepslate_tiles",
    "stone_brick": "stone_bricks",
    "mossy_stone_brick": "mossy_stone_bricks",
    "cracked_stone_brick": "cracked_stone_bricks",
    "tuff_brick": "tuff_bricks",
    "polished_tuff": "polished_tuff",
    "tuff": "tuff",
    "cobblestone": "cobblestone",
    "mossy_cobblestone": "mossy_cobblestone",
    "andesite": "andesite",
    "polished_andesite": "polished_andesite",
    "diorite": "diorite",
    "polished_diorite": "polished_diorite",
    "smooth_sandstone": "smooth_sandstone",
    "sandstone": "sandstone",
    "dark_prismarine": "dark_prismarine",
    "prismarine_brick": "prismarine_bricks",
    "prismarine": "prismarine",
    "oxidized_cut_copper": "oxidized_cut_copper",
    "weathered_cut_copper": "weathered_cut_copper",
    "smooth_quartz": "smooth_quartz",
    "basalt": "basalt",
    "polished_basalt": "polished_basalt",
    "spruce": "spruce_planks",
    "oak": "oak_planks",
    "dark_oak": "dark_oak_planks",
    "birch": "birch_planks",
    "cherry": "cherry_planks",
    "pink": "pink_wool",
    "red": "red_wool",
    "yellow": "yellow_wool",
    "white": "white_wool",
    "blue": "blue_wool",
    "brown": "brown_wool",
    "gray": "gray_wool",
    "cyan": "cyan_terracotta",
    "moss": "moss_block",
}

_FACING_VEC = {
    "north": (0, -1),
    "south": (0, 1),
    "east": (1, 0),
    "west": (-1, 0),
}


def base_block_name(blockstate: str) -> str:
    b = blockstate[10:] if blockstate.startswith("minecraft:") else blockstate
    return b.split("[", 1)[0] if "[" in b else b


def parse_props(blockstate: str) -> Dict[str, str]:
    if "[" not in blockstate or not blockstate.endswith("]"):
        return {}
    inner = blockstate.split("[", 1)[1][:-1].strip()
    props: Dict[str, str] = {}
    if inner:
        for pair in inner.split(","):
            k, v = pair.split("=", 1)
            props[k.strip()] = v.strip()
    return props


def format_blockstate(name: str, props: Optional[Dict[str, str]] = None) -> str:
    full = name if ":" in name else f"minecraft:{name}"
    if not props:
        return full
    items = ",".join(f"{k}={props[k]}" for k in sorted(props.keys()))
    return f"{full}[{items}]"


def _find_material_base(base: str) -> Tuple[str, bool]:
    if base in BLOCK_PALETTE:
        return base, True
    for suffix, _ in _SUFFIX_SHAPES:
        if base.endswith(suffix):
            stem = base[: -len(suffix)]
            if stem in _EXACT_STEM_MAP:
                return _EXACT_STEM_MAP[stem], True
            if stem in BLOCK_PALETTE:
                return stem, True
            for ext in ("_planks", "_bricks", "_block", "_wool", "s"):
                if stem + ext in BLOCK_PALETTE:
                    return stem + ext, True
    if base.startswith("potted_"):
        return "potted_fern", False
    return "stone", False


def get_block_meta(blockstate: str) -> Dict[str, Any]:
    base = base_block_name(blockstate)
    shape = None
    opaque = True
    if base.startswith("potted_"):
        shape, opaque = "potted", False
    else:
        for suffix, sh in _SUFFIX_SHAPES:
            if base.endswith(suffix):
                shape, opaque = sh, False
                break
    mat_key, matched = _find_material_base(base)
    entry = dict(BLOCK_PALETTE[mat_key])
    entry["mat_key"] = base if (base in BLOCK_PALETTE) else mat_key
    entry["palette_matched"] = matched
    if shape is not None:
        entry["shape"] = shape
        entry["opaque"] = opaque
    return entry


def closest_mc_block(rgb: Tuple[float, float, float], alpha: float = 1.0) -> str:
    if alpha < 0.8:
        return "minecraft:glass_pane"
    best_k, best_d = "stone", 1e9
    r0, g0, b0 = rgb
    for k, m in BLOCK_PALETTE.items():
        if m["shape"] != "full" or not m["opaque"] or m["emission"] > 0.5:
            continue
        r1, g1, b1 = m["rgb"]
        d = (r0 - r1) ** 2 + (g0 - g1) ** 2 + (b0 - b1) ** 2
        if d < best_d:
            best_d, best_k = d, k
    return f"minecraft:{best_k}"


# ---------------------------------------------------------------------------
# Deterministic 2D Noise
# ---------------------------------------------------------------------------

def _hash2(ix: int, iz: int, seed: int) -> float:
    n = (ix * 374761393 + iz * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFFFF) / 0xFFFFFF


def _smooth(t: float) -> float:
    return t * t * (3.0 - 2.0 * t)


def value_noise_2d(x: float, z: float, seed: int = 1) -> float:
    ix, iz = math.floor(x), math.floor(z)
    fx, fz = _smooth(x - ix), _smooth(z - iz)
    a = _hash2(ix, iz, seed)
    b = _hash2(ix + 1, iz, seed)
    c = _hash2(ix, iz + 1, seed)
    d = _hash2(ix + 1, iz + 1, seed)
    return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz


def fbm_2d(x: float, z: float, octaves: int = 3, seed: int = 1) -> float:
    val = norm = 0.0
    amp = 0.5
    freq = 1.0
    for i in range(octaves):
        val += amp * value_noise_2d(x * freq, z * freq, seed + i * 31)
        norm += amp
        amp *= 0.5
        freq *= 2.03
    return val / norm if norm else 0.0


# ---------------------------------------------------------------------------
# VoxelWorld
# ---------------------------------------------------------------------------

class VoxelWorld:
    def __init__(self, bounds_x=(__BX0__, __BX1__), bounds_y=(__BY0__, __BY1__), bounds_z=(__BZ0__, __BZ1__)):
        self.bounds_x = bounds_x
        self.bounds_y = bounds_y
        self.bounds_z = bounds_z
        self.cells: Dict[Tuple[int, int, int], Tuple[str, str]] = {}
        self.interior_floor_pts: Set[Tuple[int, int, int]] = set()

    def in_bounds(self, x: int, y: int, z: int) -> bool:
        return (
            self.bounds_x[0] <= x <= self.bounds_x[1]
            and self.bounds_y[0] <= y <= self.bounds_y[1]
            and self.bounds_z[0] <= z <= self.bounds_z[1]
        )

    def set(self, x: int, y: int, z: int, block: str, zone: str, overwrite: bool = True) -> None:
        pos = (int(round(x)), int(round(y)), int(round(z)))
        if not self.in_bounds(*pos):
            return
        nb = block if ":" in block else f"minecraft:{block}"
        if nb == "minecraft:air":
            self.cells.pop(pos, None)
            return
        if not overwrite and pos in self.cells:
            return
        self.cells[pos] = (nb, zone)

    def get(self, x: int, y: int, z: int) -> Optional[str]:
        entry = self.cells.get((int(round(x)), int(round(y)), int(round(z))))
        return entry[0] if entry else None

    def get_zone(self, x: int, y: int, z: int) -> Optional[str]:
        entry = self.cells.get((int(round(x)), int(round(y)), int(round(z))))
        return entry[1] if entry else None

    def is_full_opaque(self, x: int, y: int, z: int) -> bool:
        b = self.get(x, y, z)
        if not b:
            return False
        m = get_block_meta(b)
        return bool(m["opaque"] and m["shape"] == "full")

    def top_solid_y(self, x: int, z: int, max_y: int = 8) -> Optional[int]:
        for y in range(max_y, self.bounds_y[0] - 1, -1):
            if self.is_full_opaque(x, y, z):
                return y
        return None

    def clear(self, x: int, y: int, z: int) -> None:
        self.cells.pop((int(round(x)), int(round(y)), int(round(z))), None)

    def fill(
        self, x0: int, y0: int, z0: int, x1: int, y1: int, z1: int,
        block: str, zone: str, overwrite: bool = True
    ) -> None:
        if x0 > x1:
            x0, x1 = x1, x0
        if y0 > y1:
            y0, y1 = y1, y0
        if z0 > z1:
            z0, z1 = z1, z0
        nb = block if ":" in block else f"minecraft:{block}"
        is_air = nb == "minecraft:air"
        for y in range(y0, y1 + 1):
            for z in range(z0, z1 + 1):
                for x in range(x0, x1 + 1):
                    pos = (x, y, z)
                    if not self.in_bounds(*pos):
                        continue
                    if is_air:
                        self.cells.pop(pos, None)
                    elif overwrite or pos not in self.cells:
                        self.cells[pos] = (nb, zone)

    def clear_box(self, x0: int, y0: int, z0: int, x1: int, y1: int, z1: int) -> None:
        self.fill(x0, y0, z0, x1, y1, z1, "air", "_clear")

    def stair(self, x: int, y: int, z: int, base: str, facing: str, half: str = "bottom", zone: str = "01_Terrain", overwrite: bool = True) -> None:
        self.set(x, y, z, format_blockstate(f"{base}_stairs", {"facing": facing, "half": half}), zone, overwrite=overwrite)

    def slab(self, x: int, y: int, z: int, base: str, stype: str = "bottom", zone: str = "01_Terrain", overwrite: bool = True) -> None:
        self.set(x, y, z, format_blockstate(f"{base}_slab", {"type": stype}), zone, overwrite=overwrite)

    def wall(self, x: int, y: int, z: int, base: str, zone: str = "01_Terrain", overwrite: bool = True) -> None:
        self.set(x, y, z, f"minecraft:{base}_wall", zone, overwrite=overwrite)

    def door(self, x: int, y: int, z: int, wood: str = "dark_oak", facing: str = "south", hinge: str = "left", open_: bool = False, zone: str = "02_Structures") -> None:
        op = "true" if open_ else "false"
        self.set(x, y, z, format_blockstate(f"{wood}_door", {"facing": facing, "half": "lower", "hinge": hinge, "open": op}), zone)
        self.set(x, y + 1, z, format_blockstate(f"{wood}_door", {"facing": facing, "half": "upper", "hinge": hinge, "open": op}), zone)

    def bed(self, x: int, y: int, z: int, color: str = "red", facing: str = "north", zone: str = "03_Interior") -> None:
        dx, dz = _FACING_VEC[facing]
        self.set(x, y, z, format_blockstate(f"{color}_bed", {"facing": facing, "occupied": "false", "part": "foot"}), zone)
        self.set(x + dx, y, z + dz, format_blockstate(f"{color}_bed", {"facing": facing, "occupied": "false", "part": "head"}), zone)

    def trapdoor(self, x: int, y: int, z: int, wood: str, facing: str = "north", half: str = "bottom", open_: bool = False, zone: str = "02_Structures", overwrite: bool = True) -> None:
        self.set(x, y, z, format_blockstate(f"{wood}_trapdoor", {"facing": facing, "half": half, "open": "true" if open_ else "false"}), zone, overwrite=overwrite)

    def log(self, x: int, y: int, z: int, wood: str, axis: str = "y", zone: str = "02_Structures", overwrite: bool = True) -> None:
        self.set(x, y, z, format_blockstate(f"{wood}_log", {"axis": axis}), zone, overwrite=overwrite)

    def wood(self, x: int, y: int, z: int, wood: str = "dark_oak", axis: str = "y", zone: str = "03_Trees", overwrite: bool = True) -> None:
        self.set(x, y, z, format_blockstate(f"{wood}_wood", {"axis": axis}), zone, overwrite=overwrite)

    def leaf(self, x: int, y: int, z: int, kind: str = "dark_oak", zone: str = "03_Trees", overwrite: bool = False) -> None:
        self.set(x, y, z, format_blockstate(f"{kind}_leaves", {"persistent": "true"}), zone, overwrite=overwrite)

    def tall_plant(self, x: int, y: int, z: int, name: str, zone: str = "04_Undergrowth") -> bool:
        """Places a properly paired 2-block-tall plant (large_fern / tall_grass) if both cells are empty."""
        if self.get(x, y, z) is not None or self.get(x, y + 1, z) is not None:
            return False
        below = self.get(x, y - 1, z)
        if not below or base_block_name(below) not in ("grass_block", "moss_block", "podzol", "dirt", "coarse_dirt", "rooted_dirt"):
            return False
        self.set(x, y, z, format_blockstate(name, {"half": "lower"}), zone)
        self.set(x, y + 1, z, format_blockstate(name, {"half": "upper"}), zone)
        return True

    def draw_6conn_limb(
        self, pts: Sequence[Tuple[int, int, int]], block: str = "dark_oak_wood",
        zone: str = "03_Trees", overwrite: bool = True
    ) -> None:
        """Draws a strictly 6-way face-connected organic tree branch/root (zero diagonal jumps)."""
        for i, p in enumerate(pts):
            if i == 0:
                self.set(p[0], p[1], p[2], format_blockstate(block, {"axis": "y"}), zone, overwrite=overwrite)
                continue
            px, py, pz = pts[i - 1]
            cx, cy, cz = p
            while py != cy:
                py += 1 if cy > py else -1
                self.set(px, py, pz, format_blockstate(block, {"axis": "y"}), zone, overwrite=overwrite)
            while px != cx:
                px += 1 if cx > px else -1
                self.set(px, py, pz, format_blockstate(block, {"axis": "x"}), zone, overwrite=overwrite)
            while pz != cz:
                pz += 1 if cz > pz else -1
                self.set(px, py, pz, format_blockstate(block, {"axis": "z"}), zone, overwrite=overwrite)

    def vine_auto(
        self, x: int, y: int, z: int, zone: str = "03_Trees",
        allowed_faces: Optional[Sequence[str]] = None, overwrite: bool = False
    ) -> bool:
        """Places a vine strictly attached to real opaque side neighbor faces."""
        if not overwrite and self.get(x, y, z) is not None:
            return False
        face_offsets = {"north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0)}
        props: Dict[str, str] = {}
        for fname, (dx, dy, dz) in face_offsets.items():
            if allowed_faces is not None and fname not in allowed_faces:
                continue
            if self.is_full_opaque(x + dx, y + dy, z + dz):
                props[fname] = "true"
        if not props:
            return False
        self.set(x, y, z, format_blockstate("vine", props), zone, overwrite=overwrite)
        return True

    def bone(self, x: int, y: int, z: int, axis: str = "y", zone: str = "02_Structures", overwrite: bool = True) -> None:
        self.set(x, y, z, format_blockstate("bone_block", {"axis": axis}), zone, overwrite=overwrite)

    def pillar(self, x: int, y: int, z: int, block: str = "polished_basalt", axis: str = "y", zone: str = "02_Structures", overwrite: bool = True) -> None:
        self.set(x, y, z, format_blockstate(block, {"axis": axis}), zone, overwrite=overwrite)

    def lantern(self, x: int, y: int, z: int, soul: bool = False, hanging: bool = False, zone: str = "03_Props", overwrite: bool = True) -> None:
        name = "soul_lantern" if soul else "lantern"
        self.set(x, y, z, format_blockstate(name, {"hanging": "true" if hanging else "false"}), zone, overwrite=overwrite)

    def chain(self, x: int, y0: int, y1: int, z: int, zone: str = "03_Props", overwrite: bool = True) -> None:
        if y0 > y1:
            y0, y1 = y1, y0
        for y in range(y0, y1 + 1):
            self.set(x, y, z, "minecraft:chain[axis=y]", zone, overwrite=overwrite)

    def campfire(self, x: int, y: int, z: int, soul: bool = False, lit: bool = True, zone: str = "03_Props", overwrite: bool = True) -> None:
        name = "soul_campfire" if soul else "campfire"
        self.set(x, y, z, format_blockstate(name, {"lit": "true" if lit else "false"}), zone, overwrite=overwrite)

    def candle(self, x: int, y: int, z: int, color: str = "cyan", candles: int = 3, lit: bool = True, zone: str = "03_Props", overwrite: bool = True) -> None:
        self.set(
            x, y, z,
            format_blockstate(f"{color}_candle", {"candles": str(max(1, min(4, candles))), "lit": "true" if lit else "false", "waterlogged": "false"}),
            zone, overwrite=overwrite,
        )

    def draw_6conn_curve(
        self, pts: Sequence[Tuple[int, int, int]], block: str = "bone_block",
        root_block: Optional[str] = "calcite", zone: str = "02_Structures", use_axis: bool = True
    ) -> None:
        """Draws a strictly 6-way face-connected curve through integer points (zero diagonal gaps)."""
        for i, p in enumerate(pts):
            if i == 0:
                if root_block:
                    self.set(p[0], p[1], p[2], root_block, zone)
                else:
                    self.set(p[0], p[1], p[2], format_blockstate(block, {"axis": "y"}) if use_axis else block, zone)
                continue
            px, py, pz = pts[i - 1]
            cx, cy, cz = p
            while py != cy:
                py += 1 if cy > py else -1
                self.set(px, py, pz, format_blockstate(block, {"axis": "y"}) if use_axis else block, zone)
            while px != cx:
                px += 1 if cx > px else -1
                self.set(px, py, pz, format_blockstate(block, {"axis": "x"}) if use_axis else block, zone)
            while pz != cz:
                pz += 1 if cz > pz else -1
                self.set(px, py, pz, format_blockstate(block, {"axis": "z"}) if use_axis else block, zone)

    def vein_auto(
        self, x: int, y: int, z: int, zone: str = "03_Overgrowth",
        allowed_faces: Optional[Sequence[str]] = None, overwrite: bool = False
    ) -> bool:
        """Places a sculk_vein attached only to actually present opaque neighbor faces."""
        if not overwrite and self.get(x, y, z) is not None:
            return False
        face_offsets = {
            "down": (0, -1, 0), "up": (0, 1, 0),
            "north": (0, 0, -1), "south": (0, 0, 1),
            "west": (-1, 0, 0), "east": (1, 0, 0),
        }
        props: Dict[str, str] = {}
        for fname, (dx, dy, dz) in face_offsets.items():
            if allowed_faces is not None and fname not in allowed_faces:
                continue
            nb = self.get(x + dx, y + dy, z + dz)
            if nb is not None:
                m = get_block_meta(nb)
                if m["opaque"] and m["shape"] == "full" and base_block_name(nb) != "sculk":
                    props[fname] = "true"
        if not props:
            for fname, (dx, dy, dz) in face_offsets.items():
                if allowed_faces is not None and fname not in allowed_faces:
                    continue
                if self.is_full_opaque(x + dx, y + dy, z + dz):
                    props[fname] = "true"
        if not props:
            return False
        props["waterlogged"] = "false"
        self.set(x, y, z, format_blockstate("sculk_vein", props), zone, overwrite=overwrite)
        return True

    def to_zone_json(self) -> Dict[str, Any]:
        palette_map: Dict[str, int] = {}
        palette: List[str] = []
        zones: Dict[str, List[List[int]]] = {}
        for (x, y, z), (b, zone) in sorted(self.cells.items()):
            idx = palette_map.get(b)
            if idx is None:
                idx = len(palette)
                palette_map[b] = idx
                palette.append(b)
            zones.setdefault(zone, []).append([x, y, z, idx])
        return {
            "palette": palette,
            "zones": zones,
            "interior_floor_pts": sorted(list(p) for p in self.interior_floor_pts),
        }

    def save_json_gz(self, path: str) -> Dict[str, Any]:
        os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
        payload = self.to_zone_json()
        with gzip.open(path, "wt", encoding="utf-8") as f:
            json.dump(payload, f, separators=(",", ":"))
        return payload
'''

SCENE_BUILDER_TEMPLATE = r'''"""Blender 5.3+ dual-mode scene builder for __SLUG__ (lighting preset: __LIGHTING__).

Auto-frames a 6-camera verification rig directly from the loaded voxel bounding box.
- Headless CLI: python3.15 instructions/scripts/ag.py tool run blender_local <this_file> --clear --save output/__SLUG__.blend --export output/__SLUG__.glb
- Live MCP GUI: build_into_current_scene(voxel_json_path, clear_collections=True, render_dir=None, save_blend_path=..., configure_viewport=True)
"""
from __future__ import annotations

import base64
import gzip
import json
import math
import os
import struct
import sys
import time
import zlib
from typing import Dict, List, Optional, Set, Tuple

import bpy
from mathutils import Vector

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from voxel_core import get_block_meta, parse_props

OUT_DIR = os.path.join(SCRIPT_DIR, "output")
DEFAULT_VOXEL_FILE = os.path.join(OUT_DIR, "__SLUG___voxels.json.gz")
DEFAULT_RENDERS_DIR = os.path.join(OUT_DIR, "renders")
LIGHTING_PRESET = "__LIGHTING__"


def mc_to_blender(x: float, y: float, z: float) -> Tuple[float, float, float]:
    return (x, -z, y)


def _add_box(verts: List, faces: List, x0, y0, z0, x1, y1, z1) -> None:
    base = len(verts)
    verts.extend([
        (x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0),
        (x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1),
    ])
    faces.extend([
        (base + 0, base + 3, base + 2, base + 1),
        (base + 4, base + 5, base + 6, base + 7),
        (base + 0, base + 1, base + 5, base + 4),
        (base + 2, base + 3, base + 7, base + 6),
        (base + 0, base + 4, base + 7, base + 3),
        (base + 1, base + 2, base + 6, base + 5),
    ])


_DIRS = [
    (1, 0, 0, ((1, 0, 0), (1, 1, 0), (1, 1, 1), (1, 0, 1))),
    (-1, 0, 0, ((0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1))),
    (0, 1, 0, ((0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1))),
    (0, -1, 0, ((0, 1, 0), (1, 1, 0), (1, 0, 0), (0, 0, 0))),
    (0, 0, -1, ((1, 1, 0), (0, 1, 0), (0, 1, 1), (1, 1, 1))),
    (0, 0, 1, ((0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1))),
]
_CARDINALS = [(1, 0, "east"), (-1, 0, "west"), (0, -1, "north"), (0, 1, "south")]
_DIR_VEC = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}
_DIR_LEFT = {"north": "west", "west": "south", "south": "east", "east": "north"}
_DIR_RIGHT = {"north": "east", "east": "south", "south": "west", "west": "north"}
_DIR_OPP = {"north": "south", "south": "north", "east": "west", "west": "east"}


def _should_connect(nb_state: Optional[str], shape: str, meta_cache: Dict[str, dict]) -> bool:
    if nb_state is None:
        return False
    m = meta_cache[nb_state]
    return bool(m["opaque"] and m["shape"] == "full") or m["shape"] == shape


def _compute_stair_shape(x: int, y: int, z: int, facing: str, half: str, all_block_at, meta_cache) -> str:
    fx, fz = _DIR_VEC[facing]
    fnb = all_block_at.get((x + fx, y, z + fz))
    if fnb and meta_cache[fnb]["shape"] == "stair":
        fp = parse_props(fnb)
        if fp.get("half", "bottom") == half:
            if fp.get("facing", facing) == _DIR_LEFT[facing]:
                return "outer_left"
            if fp.get("facing", facing) == _DIR_RIGHT[facing]:
                return "outer_right"
    bnb = all_block_at.get((x - fx, y, z - fz))
    if bnb and meta_cache[bnb]["shape"] == "stair":
        bp = parse_props(bnb)
        if bp.get("half", "bottom") == half:
            if bp.get("facing", facing) == _DIR_LEFT[facing]:
                return "inner_left"
            if bp.get("facing", facing) == _DIR_RIGHT[facing]:
                return "inner_right"
    return "straight"


def _add_stair_geometry(verts, faces, bx, by, bz, facing, half, sshape) -> None:
    if half == "top":
        _add_box(verts, faces, bx, by, bz + 0.5, bx + 1, by + 1, bz + 1)
        z0, z1 = bz, bz + 0.5
    else:
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.5)
        z0, z1 = bz + 0.5, bz + 1.0
    base_quads = {
        "north": {(0, 1), (1, 1)}, "south": {(0, 0), (1, 0)},
        "east": {(1, 0), (1, 1)}, "west": {(0, 0), (0, 1)},
    }
    qset = set(base_quads[facing])
    if sshape == "outer_left":
        qset &= base_quads[_DIR_LEFT[facing]]
    elif sshape == "outer_right":
        qset &= base_quads[_DIR_RIGHT[facing]]
    elif sshape == "inner_left":
        qset |= base_quads[_DIR_LEFT[facing]]
    elif sshape == "inner_right":
        qset |= base_quads[_DIR_RIGHT[facing]]
    for ix, iy in sorted(qset):
        _add_box(verts, faces, bx + ix * 0.5, by + iy * 0.5, z0, bx + (ix + 1) * 0.5, by + (iy + 1) * 0.5, z1)


def _add_shaped_voxel(verts, faces, x, y, z, shape, props, all_block_at, meta_cache) -> None:
    bx, by, bz = x - 0.5, -z - 0.5, y - 0.5
    if shape == "slab":
        st = props.get("type", "bottom")
        if st == "top":
            _add_box(verts, faces, bx, by, bz + 0.5, bx + 1, by + 1, bz + 1)
        elif st == "double":
            _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 1)
        else:
            _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.5)
    elif shape == "stair":
        half, facing = props.get("half", "bottom"), props.get("facing", "north")
        sshape = props.get("shape") or _compute_stair_shape(x, y, z, facing, half, all_block_at, meta_cache)
        _add_stair_geometry(verts, faces, bx, by, bz, facing, half, sshape)
    elif shape == "door":
        facing, is_open, hinge = props.get("facing", "south"), props.get("open", "false") == "true", props.get("hinge", "left")
        side = _DIR_OPP[facing] if not is_open else (_DIR_RIGHT[facing] if hinge == "left" else _DIR_LEFT[facing])
        t = 0.1875
        boxes = {
            "north": (bx, by + 1 - t, bz, bx + 1, by + 1, bz + 1),
            "south": (bx, by, bz, bx + 1, by + t, bz + 1),
            "east": (bx + 1 - t, by, bz, bx + 1, by + 1, bz + 1),
            "west": (bx, by, bz, bx + t, by + 1, bz + 1),
        }
        _add_box(verts, faces, *boxes[side])
    elif shape == "bed":
        _add_box(verts, faces, bx, by, bz + 0.19, bx + 1, by + 1, bz + 0.56)
        for lx in (0.0, 0.81):
            for ly in (0.0, 0.81):
                _add_box(verts, faces, bx + lx, by + ly, bz, bx + lx + 0.19, by + ly + 0.19, bz + 0.19)
        if props.get("part") == "head":
            f = props.get("facing", "west")
            hb = {"west": (bx, by, bz + 0.56, bx + 0.25, by + 1, bz + 0.72),
                  "east": (bx + 0.75, by, bz + 0.56, bx + 1, by + 1, bz + 0.72),
                  "north": (bx, by + 0.75, bz + 0.56, bx + 1, by + 1, bz + 0.72),
                  "south": (bx, by, bz + 0.56, bx + 1, by + 0.25, bz + 0.72)}
            _add_box(verts, faces, *hb[f])
    elif shape == "potted":
        _add_box(verts, faces, bx + 0.31, by + 0.31, bz, bx + 0.69, by + 0.69, bz + 0.38)
        _add_box(verts, faces, bx + 0.36, by + 0.36, bz + 0.38, bx + 0.64, by + 0.64, bz + 0.72)
    elif shape == "fence":
        _add_box(verts, faces, bx + 0.375, by + 0.375, bz, bx + 0.625, by + 0.625, bz + 1.0)
        for dx, dz, dirn in _CARDINALS:
            if _should_connect(all_block_at.get((x + dx, y, z + dz)), "fence", meta_cache):
                for z0, z1 in ((0.34, 0.46), (0.72, 0.84)):
                    if dirn == "east":
                        _add_box(verts, faces, bx + 0.625, by + 0.43, bz + z0, bx + 1.0, by + 0.57, bz + z1)
                    elif dirn == "west":
                        _add_box(verts, faces, bx, by + 0.43, bz + z0, bx + 0.375, by + 0.57, bz + z1)
                    elif dirn == "north":
                        _add_box(verts, faces, bx + 0.43, by + 0.625, bz + z0, bx + 0.57, by + 1.0, bz + z1)
                    else:
                        _add_box(verts, faces, bx + 0.43, by, bz + z0, bx + 0.57, by + 0.375, bz + z1)
    elif shape == "wall":
        _add_box(verts, faces, bx + 0.25, by + 0.25, bz, bx + 0.75, by + 0.75, bz + 1.0)
        for dx, dz, dirn in _CARDINALS:
            if _should_connect(all_block_at.get((x + dx, y, z + dz)), "wall", meta_cache):
                if dirn == "east":
                    _add_box(verts, faces, bx + 0.75, by + 0.31, bz, bx + 1.0, by + 0.69, bz + 0.875)
                elif dirn == "west":
                    _add_box(verts, faces, bx, by + 0.31, bz, bx + 0.25, by + 0.69, bz + 0.875)
                elif dirn == "north":
                    _add_box(verts, faces, bx + 0.31, by + 0.75, bz, bx + 0.69, by + 1.0, bz + 0.875)
                else:
                    _add_box(verts, faces, bx + 0.31, by, bz, bx + 0.69, by + 0.25, bz + 0.875)
    elif shape == "pane":
        _add_box(verts, faces, bx + 0.4375, by + 0.4375, bz, bx + 0.5625, by + 0.5625, bz + 1.0)
        conn = False
        for dx, dz, dirn in _CARDINALS:
            if _should_connect(all_block_at.get((x + dx, y, z + dz)), "pane", meta_cache):
                conn = True
                if dirn == "east":
                    _add_box(verts, faces, bx + 0.5625, by + 0.4375, bz, bx + 1.0, by + 0.5625, bz + 1.0)
                elif dirn == "west":
                    _add_box(verts, faces, bx, by + 0.4375, bz, bx + 0.4375, by + 0.5625, bz + 1.0)
                elif dirn == "north":
                    _add_box(verts, faces, bx + 0.4375, by + 0.5625, bz, bx + 0.5625, by + 1.0, bz + 1.0)
                else:
                    _add_box(verts, faces, bx + 0.4375, by, bz, bx + 0.5625, by + 0.4375, bz + 1.0)
        if not conn:
            _add_box(verts, faces, bx + 0.4375, by, bz, bx + 0.5625, by + 1.0, bz + 1.0)
    elif shape == "chain":
        _add_box(verts, faces, bx + 0.44, by + 0.44, bz, bx + 0.56, by + 0.56, bz + 1.0)
    elif shape == "trapdoor":
        is_open, half, facing = props.get("open", "false") == "true", props.get("half", "bottom"), props.get("facing", "north")
        if not is_open:
            _add_box(verts, faces, bx, by, bz + (0.81 if half == "top" else 0.0), bx + 1, by + 1, bz + (1.0 if half == "top" else 0.19))
        else:
            tb = {"north": (bx, by, bz, bx + 1, by + 0.19, bz + 1), "south": (bx, by + 0.81, bz, bx + 1, by + 1, bz + 1),
                  "east": (bx, by, bz, bx + 0.19, by + 1, bz + 1), "west": (bx + 0.81, by, bz, bx + 1, by + 1, bz + 1)}
            _add_box(verts, faces, *tb[facing])
    elif shape == "lantern":
        hanging = props.get("hanging", "false") == "true"
        zo = 0.22 if hanging else 0.0
        _add_box(verts, faces, bx + 0.31, by + 0.31, bz + zo, bx + 0.69, by + 0.69, bz + zo + 0.52)
        if hanging:
            _add_box(verts, faces, bx + 0.46, by + 0.46, bz + zo + 0.52, bx + 0.54, by + 0.54, bz + 1.0)
    elif shape == "campfire":
        _add_box(verts, faces, bx + 0.05, by + 0.12, bz, bx + 0.95, by + 0.32, bz + 0.22)
        _add_box(verts, faces, bx + 0.05, by + 0.68, bz, bx + 0.95, by + 0.88, bz + 0.22)
        _add_box(verts, faces, bx + 0.15, by + 0.15, bz + 0.12, bx + 0.85, by + 0.85, bz + 0.35)
        _add_box(verts, faces, bx + 0.30, by + 0.30, bz + 0.35, bx + 0.70, by + 0.70, bz + 0.88)
    elif shape == "cauldron":
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.25)
        _add_box(verts, faces, bx, by, bz, bx + 0.16, by + 1, bz + 1)
        _add_box(verts, faces, bx + 0.84, by, bz, bx + 1, by + 1, bz + 1)
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 0.16, bz + 1)
        _add_box(verts, faces, bx, by + 0.84, bz, bx + 1, by + 1, bz + 1)
    elif shape == "carpet":
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 0.08)
    elif shape == "chest":
        _add_box(verts, faces, bx + 0.06, by + 0.06, bz, bx + 0.94, by + 0.94, bz + 0.88)
    elif shape == "lectern":
        _add_box(verts, faces, bx + 0.25, by + 0.25, bz, bx + 0.75, by + 0.75, bz + 0.78)
        _add_box(verts, faces, bx + 0.12, by + 0.12, bz + 0.78, bx + 0.88, by + 0.88, bz + 0.96)
    elif shape == "azalea":
        _add_box(verts, faces, bx + 0.36, by + 0.36, bz, bx + 0.64, by + 0.64, bz + 0.40)
        _add_box(verts, faces, bx + 0.04, by + 0.04, bz + 0.34, bx + 0.96, by + 0.96, bz + 0.98)
        _add_box(verts, faces, bx + 0.14, by + 0.14, bz + 0.94, bx + 0.86, by + 0.86, bz + 1.02)
    elif shape == "berry_bush":
        age = int(props.get("age", "3"))
        pad = 0.22 if age <= 1 else (0.12 if age == 2 else 0.08)
        top = 0.56 if age <= 1 else (0.78 if age == 2 else 0.88)
        _add_box(verts, faces, bx + pad, by + pad, bz + 0.02, bx + 1.0 - pad, by + 1.0 - pad, bz + top)
        _add_box(verts, faces, bx + pad + 0.10, by + pad + 0.10, bz + top - 0.06, bx + 1.0 - pad - 0.10, by + 1.0 - pad - 0.10, bz + top + 0.08)
    elif shape == "fern":
        _add_box(verts, faces, bx + 0.08, by + 0.45, bz + 0.02, bx + 0.92, by + 0.55, bz + 0.34)
        _add_box(verts, faces, bx + 0.45, by + 0.08, bz + 0.02, bx + 0.55, by + 0.92, bz + 0.34)
        _add_box(verts, faces, bx + 0.18, by + 0.46, bz + 0.30, bx + 0.82, by + 0.54, bz + 0.54)
        _add_box(verts, faces, bx + 0.46, by + 0.18, bz + 0.30, bx + 0.54, by + 0.82, bz + 0.54)
    elif shape == "tall_fern":
        half = props.get("half", "lower")
        if half == "lower":
            _add_box(verts, faces, bx + 0.06, by + 0.45, bz, bx + 0.94, by + 0.55, bz + 0.65)
            _add_box(verts, faces, bx + 0.45, by + 0.06, bz, bx + 0.55, by + 0.94, bz + 0.65)
            _add_box(verts, faces, bx + 0.16, by + 0.46, bz + 0.60, bx + 0.84, by + 0.54, bz + 1.0)
            _add_box(verts, faces, bx + 0.46, by + 0.16, bz + 0.60, bx + 0.54, by + 0.84, bz + 1.0)
        else:
            _add_box(verts, faces, bx + 0.10, by + 0.46, bz, bx + 0.90, by + 0.54, bz + 0.36)
            _add_box(verts, faces, bx + 0.46, by + 0.10, bz, bx + 0.54, by + 0.90, bz + 0.36)
            _add_box(verts, faces, bx + 0.24, by + 0.46, bz + 0.32, bx + 0.76, by + 0.54, bz + 0.58)
            _add_box(verts, faces, bx + 0.46, by + 0.24, bz + 0.32, bx + 0.54, by + 0.76, bz + 0.58)
    elif shape == "mushroom":
        _add_box(verts, faces, bx + 0.42, by + 0.42, bz, bx + 0.58, by + 0.58, bz + 0.26)
        _add_box(verts, faces, bx + 0.24, by + 0.24, bz + 0.24, bx + 0.76, by + 0.76, bz + 0.44)
        _add_box(verts, faces, bx + 0.32, by + 0.32, bz + 0.44, bx + 0.68, by + 0.68, bz + 0.52)
    elif shape == "flower":
        _add_box(verts, faces, bx + 0.44, by + 0.44, bz, bx + 0.56, by + 0.56, bz + 0.38)
        _add_box(verts, faces, bx + 0.30, by + 0.30, bz + 0.36, bx + 0.70, by + 0.70, bz + 0.58)
    elif shape == "tall_flower":
        half = props.get("half", "lower")
        if half == "lower":
            _add_box(verts, faces, bx + 0.16, by + 0.16, bz, bx + 0.84, by + 0.84, bz + 0.92)
        else:
            _add_box(verts, faces, bx + 0.22, by + 0.22, bz, bx + 0.78, by + 0.78, bz + 0.62)
    elif shape == "pink_petals":
        amt = max(1, min(4, int(props.get("flower_amount", "3"))))
        for px, py, pw in ((0.14, 0.16, 0.28), (0.56, 0.20, 0.26), (0.22, 0.58, 0.26), (0.58, 0.56, 0.28))[:amt]:
            _add_box(verts, faces, bx + px, by + py, bz, bx + px + pw, by + py + pw, bz + 0.06)
    elif shape == "spore_blossom":
        _add_box(verts, faces, bx + 0.16, by + 0.16, bz + 0.74, bx + 0.84, by + 0.84, bz + 1.0)
        _add_box(verts, faces, bx + 0.30, by + 0.30, bz + 0.54, bx + 0.70, by + 0.70, bz + 0.76)
    elif shape == "vein":
        t, any_f = 0.06, False
        fboxes = {
            "down": (bx + 0.05, by + 0.05, bz, bx + 0.95, by + 0.95, bz + t),
            "up": (bx + 0.05, by + 0.05, bz + 1.0 - t, bx + 0.95, by + 0.95, bz + 1.0),
            "north": (bx + 0.05, by + 1.0 - t, bz + 0.05, bx + 0.95, by + 1.0, bz + 0.95),
            "south": (bx + 0.05, by, bz + 0.05, bx + 0.95, by + t, bz + 0.95),
            "east": (bx + 1.0 - t, by + 0.05, bz + 0.05, bx + 1.0, by + 0.95, bz + 0.95),
            "west": (bx, by + 0.05, bz + 0.05, bx + t, by + 0.95, bz + 0.95),
        }
        for k, bcoords in fboxes.items():
            if props.get(k) == "true":
                _add_box(verts, faces, *bcoords)
                any_f = True
        if not any_f:
            _add_box(verts, faces, bx + 0.1, by + 0.1, bz, bx + 0.9, by + 0.9, bz + t)
    elif shape == "sensor":
        _add_box(verts, faces, bx, by, bz, bx + 1.0, by + 1.0, bz + 0.50)
        for tx, ty in ((0.12, 0.12), (0.72, 0.12), (0.12, 0.72), (0.72, 0.72)):
            _add_box(verts, faces, bx + tx, by + ty, bz + 0.50, bx + tx + 0.16, by + ty + 0.16, bz + 0.90)
    elif shape == "shrieker":
        _add_box(verts, faces, bx, by, bz, bx + 1.0, by + 1.0, bz + 0.50)
        _add_box(verts, faces, bx + 0.22, by + 0.22, bz + 0.50, bx + 0.78, by + 0.78, bz + 0.66)
        for tx, ty in ((0.06, 0.06), (0.78, 0.06), (0.06, 0.78), (0.78, 0.78)):
            _add_box(verts, faces, bx + tx, by + ty, bz + 0.50, bx + tx + 0.16, by + ty + 0.16, bz + 0.96)
    elif shape == "candle":
        count = max(1, min(4, int(props.get("candles", "3"))))
        for cx, cy, ch in ((0.28, 0.34, 0.42), (0.56, 0.28, 0.54), (0.46, 0.58, 0.36), (0.24, 0.62, 0.48))[:count]:
            _add_box(verts, faces, bx + cx, by + cy, bz, bx + cx + 0.16, by + cy + 0.16, bz + ch)
            _add_box(verts, faces, bx + cx + 0.05, by + cy + 0.05, bz + ch, bx + cx + 0.11, by + cy + 0.11, bz + ch + 0.12)
    elif shape == "beacon":
        _add_box(verts, faces, bx + 0.06, by + 0.06, bz, bx + 0.94, by + 0.94, bz + 0.18)
        _add_box(verts, faces, bx + 0.18, by + 0.18, bz + 0.18, bx + 0.82, by + 0.82, bz + 0.84)
        _add_box(verts, faces, bx + 0.02, by + 0.02, bz + 0.02, bx + 0.98, by + 0.98, bz + 0.98)
    elif shape == "grate":
        t = 0.14
        for ax, ay in ((0.0, 0.0), (1.0 - t, 0.0), (0.0, 1.0 - t), (1.0 - t, 1.0 - t)):
            _add_box(verts, faces, bx + ax, by + ay, bz, bx + ax + t, by + ay + t, bz + 1.0)
        for cz0 in (0.0, 0.44, 1.0 - t):
            _add_box(verts, faces, bx, by, bz + cz0, bx + 1.0, by + t, bz + cz0 + t)
            _add_box(verts, faces, bx, by + 1.0 - t, bz + cz0, bx + 1.0, by + 1.0, bz + cz0 + t)
            _add_box(verts, faces, bx, by, bz + cz0, bx + t, by + 1.0, bz + cz0 + t)
            _add_box(verts, faces, bx + 1.0 - t, by, bz + cz0, bx + 1.0, by + 1.0, bz + cz0 + t)
    elif shape == "end_rod":
        _add_box(verts, faces, bx + 0.34, by + 0.34, bz, bx + 0.66, by + 0.66, bz + 0.14)
        _add_box(verts, faces, bx + 0.42, by + 0.42, bz + 0.14, bx + 0.58, by + 0.58, bz + 1.0)
    elif shape == "coral":
        _add_box(verts, faces, bx + 0.16, by + 0.44, bz, bx + 0.84, by + 0.56, bz + 0.64)
        _add_box(verts, faces, bx + 0.44, by + 0.16, bz, bx + 0.56, by + 0.84, bz + 0.64)
        _add_box(verts, faces, bx + 0.24, by + 0.24, bz + 0.44, bx + 0.76, by + 0.76, bz + 0.82)
    elif shape == "coral_fan":
        _add_box(verts, faces, bx + 0.12, by + 0.12, bz, bx + 0.88, by + 0.88, bz + 0.16)
        _add_box(verts, faces, bx + 0.28, by + 0.28, bz + 0.16, bx + 0.72, by + 0.72, bz + 0.28)
    elif shape == "coral_wall_fan":
        f = props.get("facing", "north")
        wb = {
            "north": (bx + 0.14, by + 0.36, bz + 0.36, bx + 0.86, by + 1.0, bz + 0.54),
            "south": (bx + 0.14, by, bz + 0.36, bx + 0.86, by + 0.64, bz + 0.54),
            "east": (bx + 0.36, by + 0.14, bz + 0.36, bx + 1.0, by + 0.86, bz + 0.54),
            "west": (bx, by + 0.14, bz + 0.36, bx + 0.64, by + 0.86, bz + 0.54),
        }
        _add_box(verts, faces, *wb.get(f, wb["north"]))
    elif shape == "sea_pickle":
        count = max(1, min(4, int(props.get("pickles", "2"))))
        for px, py, ph in ((0.26, 0.30, 0.40), (0.56, 0.24, 0.48), (0.44, 0.58, 0.34), (0.24, 0.60, 0.42))[:count]:
            _add_box(verts, faces, bx + px, by + py, bz, bx + px + 0.18, by + py + 0.18, bz + ph)
    elif shape == "void":
        _add_box(verts, faces, bx + 0.03, by + 0.03, bz + 0.02, bx + 0.97, by + 0.97, bz + 0.88)
    else:
        _add_box(verts, faces, bx, by, bz, bx + 1, by + 1, bz + 1)


def _get_or_create_material(mat_cache: Dict[str, bpy.types.Material], meta: dict) -> bpy.types.Material:
    mat_key = meta["mat_key"]
    if mat_key in mat_cache:
        return mat_cache[mat_key]
    mat = bpy.data.materials.new(name=f"MC_{mat_key}")
    mat["mc_block"] = f"minecraft:{mat_key}"
    r, g, b = meta["rgb"]
    lin_r, lin_g, lin_b = r ** 2.2, g ** 2.2, b ** 2.2
    mat.diffuse_color = (lin_r, lin_g, lin_b, meta["alpha"])
    mat.roughness = meta["roughness"]
    mat.metallic = meta["metallic"]

    nt = mat.node_tree
    bsdf = nt.nodes.get("Principled BSDF") or nt.nodes.new("ShaderNodeBsdfPrincipled")
    tex_coord = nt.nodes.new("ShaderNodeTexCoord")
    special = meta.get("special")

    if special == "sculk":
        vor = nt.nodes.new("ShaderNodeTexVoronoi")
        vor.inputs["Scale"].default_value = 4.6
        nt.links.new(tex_coord.outputs["Object"], vor.inputs["Vector"])
        ramp_e = nt.nodes.new("ShaderNodeValToRGB")
        ramp_e.color_ramp.elements[0].position, ramp_e.color_ramp.elements[0].color = 0.0, (0.14, 0.88, 0.96, 1.0)
        ramp_e.color_ramp.elements[1].position, ramp_e.color_ramp.elements[1].color = 0.30, (0.0, 0.0, 0.0, 1.0)
        nt.links.new(vor.outputs["Distance"], ramp_e.inputs["Fac"])
        noise = nt.nodes.new("ShaderNodeTexNoise")
        noise.inputs["Scale"].default_value = 2.8
        nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])
        mix_c = nt.nodes.new("ShaderNodeMix")
        mix_c.data_type = "RGBA"
        mix_c.inputs["A"].default_value = (0.012, 0.055, 0.075, 1.0)
        mix_c.inputs["B"].default_value = (0.032, 0.14, 0.19, 1.0)
        nt.links.new(noise.outputs["Fac"], mix_c.inputs["Factor"])
        nt.links.new(mix_c.outputs["Result"], bsdf.inputs["Base Color"])
        nt.links.new(ramp_e.outputs["Color"], bsdf.inputs["Emission Color"])
        bsdf.inputs["Emission Strength"].default_value = 2.6
    elif special == "sculk_vein":
        vor = nt.nodes.new("ShaderNodeTexVoronoi")
        vor.inputs["Scale"].default_value = 5.4
        nt.links.new(tex_coord.outputs["Object"], vor.inputs["Vector"])
        ramp_v = nt.nodes.new("ShaderNodeValToRGB")
        ramp_v.color_ramp.elements[0].position, ramp_v.color_ramp.elements[0].color = 0.0, (0.14, 0.86, 0.96, 1.0)
        ramp_v.color_ramp.elements[1].position, ramp_v.color_ramp.elements[1].color = 0.36, (0.015, 0.08, 0.11, 1.0)
        nt.links.new(vor.outputs["Distance"], ramp_v.inputs["Fac"])
        nt.links.new(ramp_v.outputs["Color"], bsdf.inputs["Base Color"])
        nt.links.new(ramp_v.outputs["Color"], bsdf.inputs["Emission Color"])
        bsdf.inputs["Emission Strength"].default_value = 1.65
    elif special == "diamond_ore":
        vor = nt.nodes.new("ShaderNodeTexVoronoi")
        vor.inputs["Scale"].default_value = 5.2
        nt.links.new(tex_coord.outputs["Object"], vor.inputs["Vector"])
        ramp_d = nt.nodes.new("ShaderNodeValToRGB")
        ramp_d.color_ramp.elements[0].position, ramp_d.color_ramp.elements[0].color = 0.0, (0.28, 0.96, 1.0, 1.0)
        ramp_d.color_ramp.elements[1].position, ramp_d.color_ramp.elements[1].color = 0.36, (0.0, 0.0, 0.0, 1.0)
        nt.links.new(vor.outputs["Distance"], ramp_d.inputs["Fac"])
        mix_c = nt.nodes.new("ShaderNodeMix")
        mix_c.data_type = "RGBA"
        mix_c.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
        mix_c.inputs["B"].default_value = (0.18, 0.94, 1.0, 1.0)
        nt.links.new(ramp_d.outputs["Color"], mix_c.inputs["Factor"])
        nt.links.new(mix_c.outputs["Result"], bsdf.inputs["Base Color"])
        nt.links.new(ramp_d.outputs["Color"], bsdf.inputs["Emission Color"])
        bsdf.inputs["Emission Strength"].default_value = 4.2
    elif special in ("prismarine", "oxidized_copper"):
        noise = nt.nodes.new("ShaderNodeTexNoise")
        noise.inputs["Scale"].default_value = 3.4 if special == "prismarine" else 4.8
        noise.inputs["Detail"].default_value = 5.0
        noise.inputs["Roughness"].default_value = 0.60
        nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])
        mix_c = nt.nodes.new("ShaderNodeMix")
        mix_c.data_type = "RGBA"
        if special == "prismarine":
            mix_c.inputs["A"].default_value = (lin_r * 1.10, lin_g * 1.12, lin_b * 1.10, 1.0)
            mix_c.inputs["B"].default_value = (lin_r * 0.66, lin_g * 0.78, lin_b * 0.84, 1.0)
        else:
            mix_c.inputs["A"].default_value = (lin_r * 1.08, lin_g * 1.08, lin_b * 1.06, 1.0)
            mix_c.inputs["B"].default_value = (lin_r * 0.72, lin_g * 0.80, lin_b * 0.74, 1.0)
        nt.links.new(noise.outputs["Fac"], mix_c.inputs["Factor"])
        ao = nt.nodes.new("ShaderNodeAmbientOcclusion")
        ao.samples = 8
        ao.inputs["Distance"].default_value = 1.6
        nt.links.new(mix_c.outputs["Result"], ao.inputs["Color"])
        mix_ao = nt.nodes.new("ShaderNodeMix")
        mix_ao.data_type = "RGBA"
        mix_ao.blend_type = "MULTIPLY"
        mix_ao.inputs["Factor"].default_value = 0.42
        nt.links.new(mix_c.outputs["Result"], mix_ao.inputs["A"])
        nt.links.new(ao.outputs["AO"], mix_ao.inputs["B"])
        nt.links.new(mix_ao.outputs["Result"], bsdf.inputs["Base Color"])
        bump = nt.nodes.new("ShaderNodeBump")
        bump.inputs["Strength"].default_value = 0.09
        bump.inputs["Distance"].default_value = 0.05
        nt.links.new(noise.outputs["Fac"], bump.inputs["Height"])
        nt.links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])
    elif special == "structure_void":
        bsdf.inputs["Base Color"].default_value = (lin_r, lin_g, lin_b, 1.0)
        bsdf.inputs["Emission Color"].default_value = (0.14, 0.78, 0.94, 1.0)
        bsdf.inputs["Emission Strength"].default_value = 0.25
        bsdf.inputs["Alpha"].default_value = 0.34
    elif special == "catalyst":
        noise = nt.nodes.new("ShaderNodeTexNoise")
        noise.inputs["Scale"].default_value = 5.2
        nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])
        ramp = nt.nodes.new("ShaderNodeValToRGB")
        ramp.color_ramp.elements[0].position, ramp.color_ramp.elements[0].color = 0.32, (0.04, 0.22, 0.26, 1.0)
        ramp.color_ramp.elements[1].position, ramp.color_ramp.elements[1].color = 0.64, (0.48, 0.50, 0.42, 1.0)
        nt.links.new(noise.outputs["Fac"], ramp.inputs["Fac"])
        nt.links.new(ramp.outputs["Color"], bsdf.inputs["Base Color"])
        bsdf.inputs["Emission Color"].default_value = (0.09, 0.58, 0.66, 1.0)
        bsdf.inputs["Emission Strength"].default_value = 0.55
    elif special in ("grass_block", "podzol", "dirt_path", "dark_oak_log", "cherry_log", "cherry_leaves", "flowering_azalea", "berry_bush", "emerald_ore", "mossy_stone", "leaves"):
        noise = nt.nodes.new("ShaderNodeTexNoise")
        noise.inputs["Scale"].default_value = 4.2
        noise.inputs["Detail"].default_value = 5.0
        noise.inputs["Roughness"].default_value = 0.62
        nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])
        if special in ("grass_block", "podzol", "dirt_path", "dark_oak_log", "cherry_log"):
            geom = nt.nodes.new("ShaderNodeNewGeometry")
            sep = nt.nodes.new("ShaderNodeSeparateXYZ")
            nt.links.new(geom.outputs["Normal"], sep.inputs["Vector"])
            ramp_top = nt.nodes.new("ShaderNodeValToRGB")
            lo_p, hi_p = (0.55, 0.65) if special in ("dark_oak_log", "cherry_log") else (0.45, 0.55)
            ramp_top.color_ramp.elements[0].position, ramp_top.color_ramp.elements[0].color = lo_p, (0.0, 0.0, 0.0, 1.0)
            ramp_top.color_ramp.elements[1].position, ramp_top.color_ramp.elements[1].color = hi_p, (1.0, 1.0, 1.0, 1.0)
            nt.links.new(sep.outputs["Z"], ramp_top.inputs["Fac"])
            a_mix = nt.nodes.new("ShaderNodeMix")
            a_mix.data_type = "RGBA"
            if special in ("dark_oak_log", "cherry_log"):
                a_mix.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
                a_mix.inputs["B"].default_value = (lin_r * 0.65, lin_g * 0.65, lin_b * 0.65, 1.0)
                nt.links.new(noise.outputs["Fac"], a_mix.inputs["Factor"])
                split = nt.nodes.new("ShaderNodeMix")
                split.data_type = "RGBA"
                nt.links.new(ramp_top.outputs["Color"], split.inputs["Factor"])
                nt.links.new(a_mix.outputs["Result"], split.inputs["A"])
                split.inputs["B"].default_value = (0.84 ** 2.2, 0.58 ** 2.2, 0.55 ** 2.2, 1.0) if special == "cherry_log" else (0.48 ** 2.2, 0.35 ** 2.2, 0.22 ** 2.2, 1.0)
            else:
                dirt_col = (0.45 ** 2.2, 0.31 ** 2.2, 0.20 ** 2.2, 1.0)
                a_mix.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
                a_mix.inputs["B"].default_value = (lin_r * 0.74, lin_g * 0.74, lin_b * 0.74, 1.0)
                nt.links.new(noise.outputs["Fac"], a_mix.inputs["Factor"])
                s_mix = nt.nodes.new("ShaderNodeMix")
                s_mix.data_type = "RGBA"
                s_mix.inputs["A"].default_value = dirt_col
                s_mix.inputs["B"].default_value = (dirt_col[0] * 0.75, dirt_col[1] * 0.75, dirt_col[2] * 0.75, 1.0)
                nt.links.new(noise.outputs["Fac"], s_mix.inputs["Factor"])
                split = nt.nodes.new("ShaderNodeMix")
                split.data_type = "RGBA"
                nt.links.new(ramp_top.outputs["Color"], split.inputs["Factor"])
                nt.links.new(s_mix.outputs["Result"], split.inputs["A"])
                nt.links.new(a_mix.outputs["Result"], split.inputs["B"])
            col_out = split.outputs["Result"]
        elif special in ("flowering_azalea", "berry_bush", "emerald_ore"):
            vor = nt.nodes.new("ShaderNodeTexVoronoi")
            vor.inputs["Scale"].default_value = 6.2 if special == "berry_bush" else 5.2
            nt.links.new(tex_coord.outputs["Object"], vor.inputs["Vector"])
            ramp_v = nt.nodes.new("ShaderNodeValToRGB")
            cut = 0.28 if special == "berry_bush" else (0.36 if special == "emerald_ore" else 0.34)
            col_hi = (0.12, 0.94, 0.42, 1.0) if special == "emerald_ore" else (1.0, 1.0, 1.0, 1.0)
            ramp_v.color_ramp.elements[0].position, ramp_v.color_ramp.elements[0].color = 0.0, col_hi
            ramp_v.color_ramp.elements[1].position, ramp_v.color_ramp.elements[1].color = cut, (0.0, 0.0, 0.0, 1.0)
            nt.links.new(vor.outputs["Distance"], ramp_v.inputs["Fac"])
            mix_c = nt.nodes.new("ShaderNodeMix")
            mix_c.data_type = "RGBA"
            mix_c.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
            mix_c.inputs["B"].default_value = (
                (0.10, 0.88, 0.38, 1.0) if special == "emerald_ore"
                else ((0.86 ** 2.2, 0.14 ** 2.2, 0.16 ** 2.2, 1.0) if special == "berry_bush" else (0.88 ** 2.2, 0.36 ** 2.2, 0.68 ** 2.2, 1.0))
            )
            nt.links.new(ramp_v.outputs["Color"], mix_c.inputs["Factor"])
            col_out = mix_c.outputs["Result"]
            if special == "emerald_ore":
                nt.links.new(col_out, bsdf.inputs["Base Color"])
                nt.links.new(ramp_v.outputs["Color"], bsdf.inputs["Emission Color"])
                bsdf.inputs["Emission Strength"].default_value = 3.2
                col_out = None
        else:
            mix_c = nt.nodes.new("ShaderNodeMix")
            mix_c.data_type = "RGBA"
            if special == "mossy_stone":
                mix_c.inputs["A"].default_value = (0.48 ** 2.2, 0.48 ** 2.2, 0.48 ** 2.2, 1.0)
                mix_c.inputs["B"].default_value = (0.28 ** 2.2, 0.46 ** 2.2, 0.20 ** 2.2, 1.0)
            elif special == "cherry_leaves":
                mix_c.inputs["A"].default_value = (0.98 ** 2.2, 0.72 ** 2.2, 0.85 ** 2.2, 1.0)
                mix_c.inputs["B"].default_value = (0.86 ** 2.2, 0.45 ** 2.2, 0.67 ** 2.2, 1.0)
            else:
                mix_c.inputs["A"].default_value = (lin_r * 1.12, lin_g * 1.12, lin_b * 1.08, 1.0)
                mix_c.inputs["B"].default_value = (lin_r * 0.62, lin_g * 0.65, lin_b * 0.62, 1.0)
            nt.links.new(noise.outputs["Fac"], mix_c.inputs["Factor"])
            col_out = mix_c.outputs["Result"]
        if col_out is not None:
            ao = nt.nodes.new("ShaderNodeAmbientOcclusion")
            ao.samples = 8
            ao.inputs["Distance"].default_value = 1.8
            nt.links.new(col_out, ao.inputs["Color"])
            mix_ao = nt.nodes.new("ShaderNodeMix")
            mix_ao.data_type = "RGBA"
            mix_ao.blend_type = "MULTIPLY"
            mix_ao.inputs["Factor"].default_value = 0.42
            nt.links.new(col_out, mix_ao.inputs["A"])
            nt.links.new(ao.outputs["AO"], mix_ao.inputs["B"])
            nt.links.new(mix_ao.outputs["Result"], bsdf.inputs["Base Color"])
            bump = nt.nodes.new("ShaderNodeBump")
            bump.inputs["Strength"].default_value = 0.10
            bump.inputs["Distance"].default_value = 0.05
            nt.links.new(noise.outputs["Fac"], bump.inputs["Height"])
            nt.links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])
    else:
        noise = nt.nodes.new("ShaderNodeTexNoise")
        noise.inputs["Scale"].default_value = 3.8
        noise.inputs["Detail"].default_value = 5.0
        noise.inputs["Roughness"].default_value = 0.62
        nt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])
        mul = nt.nodes.new("ShaderNodeMath")
        mul.operation = "MULTIPLY"
        mul.inputs[1].default_value = 0.28 if meta["alpha"] >= 0.99 else 0.08
        nt.links.new(noise.outputs["Fac"], mul.inputs[0])
        mix_c = nt.nodes.new("ShaderNodeMix")
        mix_c.data_type = "RGBA"
        mix_c.inputs["A"].default_value = (lin_r, lin_g, lin_b, 1.0)
        mix_c.inputs["B"].default_value = (lin_r * 0.68, lin_g * 0.68, lin_b * 0.68, 1.0)
        nt.links.new(mul.outputs["Value"], mix_c.inputs["Factor"])
        if meta["alpha"] >= 0.99 and meta["emission"] <= 0.5:
            ao = nt.nodes.new("ShaderNodeAmbientOcclusion")
            ao.samples = 8
            ao.inputs["Distance"].default_value = 1.6
            nt.links.new(mix_c.outputs["Result"], ao.inputs["Color"])
            mix_ao = nt.nodes.new("ShaderNodeMix")
            mix_ao.data_type = "RGBA"
            mix_ao.blend_type = "MULTIPLY"
            mix_ao.inputs["Factor"].default_value = 0.45
            nt.links.new(mix_c.outputs["Result"], mix_ao.inputs["A"])
            nt.links.new(ao.outputs["AO"], mix_ao.inputs["B"])
            nt.links.new(mix_ao.outputs["Result"], bsdf.inputs["Base Color"])
            bump = nt.nodes.new("ShaderNodeBump")
            bump.inputs["Strength"].default_value = 0.08
            bump.inputs["Distance"].default_value = 0.05
            nt.links.new(noise.outputs["Fac"], bump.inputs["Height"])
            nt.links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])
        else:
            nt.links.new(mix_c.outputs["Result"], bsdf.inputs["Base Color"])
        if meta["emission"] > 0.0:
            bsdf.inputs["Emission Color"].default_value = (lin_r, lin_g, lin_b, 1.0)
            bsdf.inputs["Emission Strength"].default_value = meta["emission"] * 0.95

    bsdf.inputs["Roughness"].default_value = meta["roughness"]
    bsdf.inputs["Metallic"].default_value = meta["metallic"]
    if meta["alpha"] < 0.99:
        bsdf.inputs["Alpha"].default_value = meta["alpha"]
    mat_cache[mat_key] = mat
    return mat


def _pack_voxels_b64(coords: List[Tuple[int, int, int]]) -> str:
    buf = bytearray()
    for x, y, z in coords:
        buf.extend(struct.pack("<hhh", x, y, z))
    return base64.b64encode(zlib.compress(bytes(buf), level=6)).decode("ascii")


def _aim_camera(obj: bpy.types.Object, target: Tuple[float, float, float]) -> None:
    obj.rotation_euler = (Vector(target) - obj.location).to_track_quat("-Z", "Y").to_euler()


def _create_camera(name: str, loc_mc: Tuple[float, float, float], target_mc: Tuple[float, float, float], lens: float, col) -> bpy.types.Object:
    cd = bpy.data.cameras.new(name=name)
    cd.lens, cd.clip_end = lens, 400.0
    co = bpy.data.objects.new(name, cd)
    co.location = mc_to_blender(*loc_mc)
    _aim_camera(co, mc_to_blender(*target_mc))
    col.objects.link(co)
    return co


def setup_world_and_lighting(cam_col: bpy.types.Collection, center_mc: Tuple[float, float, float], span: float) -> None:
    scene = bpy.context.scene
    world = scene.world or bpy.data.worlds.new(f"{LIGHTING_PRESET}_Sky")
    scene.world = world
    nt = world.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputWorld")
    bg = nt.nodes.new("ShaderNodeBackground")
    tc = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    if LIGHTING_PRESET == "deep_dark":
        ramp.color_ramp.elements[0].position, ramp.color_ramp.elements[0].color = 0.0, (0.04, 0.12, 0.18, 1.0)
        ramp.color_ramp.elements[1].position, ramp.color_ramp.elements[1].color = 0.55, (0.08, 0.14, 0.28, 1.0)
        bg.inputs["Strength"].default_value = 0.88
        key_col, key_e, fill_col, fill_e, exp = (0.76, 0.88, 1.0), 3.0, (0.48, 0.82, 0.88), 1.5, 0.20
    else:
        ramp.color_ramp.elements[0].position, ramp.color_ramp.elements[0].color = 0.0, (0.64, 0.76, 0.90, 1.0)
        ramp.color_ramp.elements[1].position, ramp.color_ramp.elements[1].color = 0.48, (0.16, 0.36, 0.74, 1.0)
        bg.inputs["Strength"].default_value = 0.95
        key_col, key_e, fill_col, fill_e, exp = (1.0, 0.91, 0.76), 3.6, (0.72, 0.85, 1.0), 1.15, 0.05
    nt.links.new(tc.outputs["Generated"], sep.inputs["Vector"])
    nt.links.new(sep.outputs["Z"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], bg.inputs["Color"])
    nt.links.new(bg.outputs["Background"], out.inputs["Surface"])

    try:
        scene.view_settings.view_transform = "AgX"
        scene.view_settings.look = "AgX - Medium High Contrast"
    except Exception:
        scene.view_settings.view_transform = "Standard"
    scene.view_settings.exposure = exp

    cx, cy, cz = center_mc
    d = max(20.0, span * 1.4)
    for lname, loc, col, energy, ang in (
        ("Sun_Key", (cx - d, cy + d, cz + d), key_col, key_e, 1.8),
        ("Sun_Fill", (cx + d, cy + d * 0.75, cz - d * 0.9), fill_col, fill_e, 20.0),
    ):
        ld = bpy.data.lights.new(name=lname, type="SUN")
        ld.color, ld.energy, ld.angle = col, energy, math.radians(ang)
        lo = bpy.data.objects.new(lname, ld)
        lo.location = mc_to_blender(*loc)
        _aim_camera(lo, mc_to_blender(*center_mc))
        cam_col.objects.link(lo)


def configure_live_viewport(cam_obj: Optional[bpy.types.Object] = None) -> None:
    for screen in bpy.data.screens:
        for area in screen.areas:
            if area.type == "VIEW_3D":
                space = area.spaces.active
                if space and hasattr(space, "shading"):
                    space.shading.type = "MATERIAL"
                    space.shading.use_scene_lights = True
                    space.shading.use_scene_world = False
                    space.shading.show_cavity = True
                    space.clip_end = 500.0
                if cam_obj and space and space.region_3d:
                    space.region_3d.view_perspective = "CAMERA"


def build_into_current_scene(
    voxel_json_path: str = DEFAULT_VOXEL_FILE,
    clear_default_only: bool = True,
    clear_collections: bool = False,
    render_dir: Optional[str] = DEFAULT_RENDERS_DIR,
    save_blend_path: Optional[str] = None,
    export_glb_path: Optional[str] = None,
    configure_viewport: bool = False,
) -> dict:
    t0 = time.perf_counter()
    if clear_default_only:
        for name in ("Cube", "Camera", "Light"):
            obj = bpy.data.objects.get(name)
            if obj is not None:
                bpy.data.objects.remove(obj, do_unlink=True)
    if clear_collections:
        prefixes = ("01_", "02_", "03_", "04_", "05_", "06_", "07_")
        for col in [c for c in list(bpy.data.collections) if c.name.startswith(prefixes)]:
            for obj in list(col.objects):
                bpy.data.objects.remove(obj, do_unlink=True)
            bpy.data.collections.remove(col)
        for pool in (bpy.data.meshes, bpy.data.lights, bpy.data.cameras, bpy.data.materials):
            for db in list(pool):
                if db.users == 0:
                    pool.remove(db)

    with gzip.open(voxel_json_path, "rt", encoding="utf-8") as f:
        data = json.load(f)
    palette: List[str] = data["palette"]
    zones: Dict[str, List[List[int]]] = data["zones"]

    opaque_set: Set[Tuple[int, int, int]] = set()
    all_block_at: Dict[Tuple[int, int, int], str] = {}
    meta_cache: Dict[str, dict] = {b: get_block_meta(b) for b in palette}
    for entries in zones.values():
        for x, y, z, pidx in entries:
            b = palette[pidx]
            all_block_at[(x, y, z)] = b
            if meta_cache[b]["opaque"] and meta_cache[b]["shape"] == "full":
                opaque_set.add((x, y, z))

    xs = [p[0] for p in all_block_at]
    ys = [p[1] for p in all_block_at]
    zs = [p[2] for p in all_block_at]
    cx, cy, cz = (min(xs) + max(xs)) / 2.0, (min(ys) + max(ys)) / 2.0, (min(zs) + max(zs)) / 2.0
    span = max(8.0, float(max(max(xs) - min(xs) + 1, max(ys) - min(ys) + 1, max(zs) - min(zs) + 1)))

    mat_cache: Dict[str, bpy.types.Material] = {}
    root_col = bpy.context.scene.collection
    total_objs = total_verts = total_faces = 0

    for zname in sorted(zones.keys()):
        col = bpy.data.collections.new(zname)
        root_col.children.link(col)
        grouped: Dict[str, List[Tuple[int, int, int]]] = {}
        for x, y, z, pidx in zones[zname]:
            grouped.setdefault(palette[pidx], []).append((x, y, z))
        for bstate, coords in grouped.items():
            meta = meta_cache[bstate]
            shape, props = meta["shape"], parse_props(bstate)
            verts: List[Tuple[float, float, float]] = []
            faces: List[Tuple[int, int, int, int]] = []
            if shape == "full" and meta["opaque"]:
                for x, y, z in coords:
                    bx, by, bz = x - 0.5, -z - 0.5, y - 0.5
                    for dx, dy, dz, quad in _DIRS:
                        if (x + dx, y + dy, z + dz) not in opaque_set:
                            base = len(verts)
                            verts.extend((bx + qx, by + qy, bz + qz) for qx, qy, qz in quad)
                            faces.append((base, base + 1, base + 2, base + 3))
            else:
                for x, y, z in coords:
                    _add_shaped_voxel(verts, faces, x, y, z, shape, props, all_block_at, meta_cache)
            if not faces:
                continue
            safe = f"{zname[:2]}_{bstate.replace('minecraft:', '').replace('[', '_').replace(']', '').replace('=', '_').replace(',', '_')}"[:58]
            mesh = bpy.data.meshes.new(safe)
            mesh.from_pydata(verts, [], faces)
            mesh.update()
            obj = bpy.data.objects.new(safe, mesh)
            obj.data.materials.append(_get_or_create_material(mat_cache, meta))
            obj["mc_block"], obj["mc_zone"] = bstate, zname
            obj["mc_voxels_b64"] = _pack_voxels_b64(coords)
            obj["mc_orig_verts"] = len(verts)
            col.objects.link(obj)
            total_objs += 1
            total_verts += len(verts)
            total_faces += len(faces)

    cam_col = bpy.data.collections.new("07_Cameras_And_Lighting")
    root_col.children.link(cam_col)
    setup_world_and_lighting(cam_col, (cx, cy, cz), span)
    d = span * 1.18
    cameras = {
        "Cam_Hero_Front_34": _create_camera("Cam_Hero_Front_34", (cx - d * 0.85, cy + d * 0.52, cz + d * 1.05), (cx, cy * 0.85, cz), 30.0, cam_col),
        "Cam_Front_East_34": _create_camera("Cam_Front_East_34", (cx + d * 0.92, cy + d * 0.50, cz + d * 0.95), (cx, cy * 0.85, cz), 30.0, cam_col),
        "Cam_Top_Plan": _create_camera("Cam_Top_Plan", (cx, cy + d * 1.65, cz + 0.35), (cx, cy * 0.35, cz), 35.0, cam_col),
        "Cam_Side_Profile": _create_camera("Cam_Side_Profile", (cx + d * 1.48, cy + span * 0.08, cz), (cx, cy * 0.85, cz), 34.0, cam_col),
        "Cam_Rear_North_34": _create_camera("Cam_Rear_North_34", (cx + d * 0.85, cy + d * 0.50, cz - d * 1.0), (cx, cy * 0.85, cz), 30.0, cam_col),
        "Cam_Close_Focus": _create_camera("Cam_Close_Focus", (cx, cy + span * 0.30, cz + span * 0.62), (cx, cy * 0.65, cz), 26.0, cam_col),
    }

    scene = bpy.context.scene
    scene.camera = cameras["Cam_Hero_Front_34"]
    exporter_src = os.path.join(SCRIPT_DIR, "export_schematic.py")
    if os.path.isfile(exporter_src):
        if "Export_MC_Schematic.py" in bpy.data.texts:
            bpy.data.texts.remove(bpy.data.texts["Export_MC_Schematic.py"])
        with open(exporter_src, "r", encoding="utf-8") as ef:
            bpy.data.texts.new("Export_MC_Schematic.py").write(ef.read())

    elapsed = time.perf_counter() - t0
    print(f"[BLENDER] Built {total_objs} meshes | {total_verts:,} verts | {total_faces:,} faces in {elapsed:.2f}s")
    rendered: List[str] = []
    if render_dir:
        os.makedirs(render_dir, exist_ok=True)
        for eng in ("BLENDER_EEVEE", "BLENDER_EEVEE_NEXT"):
            try:
                scene.render.engine = eng
                break
            except TypeError:
                continue
        scene.render.resolution_x, scene.render.resolution_y = 1280, 720
        scene.render.image_settings.file_format = "PNG"
        if hasattr(scene, "eevee") and hasattr(scene.eevee, "taa_render_samples"):
            scene.eevee.taa_render_samples = 24
        for cname, cam_obj in cameras.items():
            scene.camera = cam_obj
            out_png = os.path.join(render_dir, f"{cname}.png")
            scene.render.filepath = out_png
            bpy.ops.render.render(write_still=True)
            rendered.append(out_png)
        scene.camera = cameras["Cam_Hero_Front_34"]
    if export_glb_path:
        os.makedirs(os.path.dirname(os.path.abspath(export_glb_path)), exist_ok=True)
        bpy.ops.export_scene.gltf(filepath=export_glb_path, export_format="GLB", export_image_format="AUTO")
    if save_blend_path:
        os.makedirs(os.path.dirname(os.path.abspath(save_blend_path)), exist_ok=True)
        bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(save_blend_path))
    if configure_viewport:
        configure_live_viewport(cameras["Cam_Hero_Front_34"])
    return {"meshes": total_objs, "verts": total_verts, "faces": total_faces, "renders": rendered, "save_blend_path": save_blend_path, "elapsed_s": round(elapsed, 2)}


def main() -> int:
    build_into_current_scene(voxel_json_path=DEFAULT_VOXEL_FILE, clear_default_only=True, render_dir=DEFAULT_RENDERS_DIR)
    return 0


if __name__ == "__main__":
    main()
'''

EXPORT_TEMPLATE = r'''"""Ready-to-run Blender -> Minecraft Schematic Exporter (.schem v2 + .litematic v6).

DO NOT run until the user approves __SLUG__ inside Blender!
Supports live GUI Text Editor (`Export_MC_Schematic.py`) or CLI via `blender_local`.
"""
from __future__ import annotations

import base64
import math
import os
import struct
import sys
import zlib
from typing import Dict, List, Tuple

import bpy
from mathutils import Vector
from mathutils.bvhtree import BVHTree

_THIS_DIR = os.path.dirname(os.path.abspath(__file__)) if "__file__" in globals() else ""
_CANDS = [_THIS_DIR]
if bpy.data.filepath:
    _bd = os.path.dirname(bpy.data.filepath)
    _CANDS.extend([_bd, os.path.dirname(_bd)])
for _c in list(_CANDS):
    if _c:
        _CANDS.append(os.path.normpath(os.path.join(_c, "..", "..", "..", "MedievalFishingSpawn")))
        _CANDS.append(os.path.normpath(os.path.join(_c, "..", "..", "..", "..", "MedievalFishingSpawn")))
for _d in _CANDS:
    if _d and os.path.isdir(_d) and _d not in sys.path:
        sys.path.insert(0, _d)

from schematic_io import format_blockstate, parse_blockstate, verify_litematic, verify_schem, write_litematic, write_sponge_schem
from voxel_core import closest_mc_block

_FACING_CYCLE = ["north", "east", "south", "west"]


def _rotate_blockstate(blockstate: str, z_rot_rad: float) -> str:
    steps = int(round((-z_rot_rad) / (math.pi / 2.0))) % 4
    if steps == 0:
        return blockstate
    name, props = parse_blockstate(blockstate)
    changed = False
    if "facing" in props and props["facing"] in _FACING_CYCLE:
        props["facing"] = _FACING_CYCLE[(_FACING_CYCLE.index(props["facing"]) + steps) % 4]
        changed = True
    if "axis" in props and props["axis"] in ("x", "z") and (steps % 2 == 1):
        props["axis"] = "z" if props["axis"] == "x" else "x"
        changed = True
    return format_blockstate(name, props) if changed else blockstate


def _get_object_mc_block(obj: bpy.types.Object) -> str:
    if "mc_block" in obj:
        return str(obj["mc_block"])
    if obj.data and obj.data.materials:
        mat = obj.data.materials[0]
        if mat and "mc_block" in mat:
            return str(mat["mc_block"])
        if mat and mat.node_tree:
            bsdf = mat.node_tree.nodes.get("Principled BSDF")
            if bsdf:
                c = bsdf.inputs["Base Color"].default_value
                return closest_mc_block((c[0], c[1], c[2]), bsdf.inputs["Alpha"].default_value)
    return "minecraft:stone"


def _unpack_voxels_b64(b64_str: str) -> List[Tuple[int, int, int]]:
    raw = zlib.decompress(base64.b64decode(b64_str.encode("ascii")))
    return [struct.unpack_from("<hhh", raw, i * 6) for i in range(len(raw) // 6)]


def _voxelize_mesh_object(obj: bpy.types.Object, blockstate: str, out_voxels: Dict[Tuple[int, int, int], str]) -> int:
    depsgraph = bpy.context.evaluated_depsgraph_get()
    eval_obj = obj.evaluated_get(depsgraph)
    mesh = eval_obj.to_mesh()
    if not mesh or not mesh.polygons:
        eval_obj.to_mesh_clear()
        return 0
    mesh.calc_loop_triangles()
    mw = obj.matrix_world
    wv = [mw @ v.co for v in mesh.vertices]
    tris = [(t.vertices[0], t.vertices[1], t.vertices[2]) for t in mesh.loop_triangles]
    bvh = BVHTree.FromPolygons(wv, tris)
    xs, ys, zs = [v.x for v in wv], [v.y for v in wv], [v.z for v in wv]
    added = 0
    for bx in range(math.floor(min(xs)), math.ceil(max(xs)) + 1):
        for by in range(math.floor(min(ys)), math.ceil(max(ys)) + 1):
            for bz in range(math.floor(min(zs)), math.ceil(max(zs)) + 1):
                loc, _, _, dist = bvh.find_nearest(Vector((bx, by, bz)))
                if loc is not None and dist <= 0.52:
                    out_voxels[(bx, bz, -by)] = blockstate
                    added += 1
    eval_obj.to_mesh_clear()
    return added


def collect_scene_voxels() -> Dict[Tuple[int, int, int], str]:
    out: Dict[Tuple[int, int, int], str] = {}
    for obj in bpy.data.objects:
        if obj.type != "MESH" or obj.hide_viewport or any(c.name.startswith("07_") for c in obj.users_collection):
            continue
        loc, z_rot = obj.matrix_world.translation, obj.matrix_world.to_euler().z
        dx, dy, dz = int(round(loc.x)), int(round(loc.z)), int(round(-loc.y))
        rot_state = _rotate_blockstate(_get_object_mc_block(obj), z_rot)
        if "mc_voxels_b64" in obj:
            steps = int(round((-z_rot) / (math.pi / 2.0))) % 4
            for x, y, z in _unpack_voxels_b64(str(obj["mc_voxels_b64"])):
                rx, rz = x, z
                for _ in range(steps):
                    rx, rz = -rz, rx
                out[(rx + dx, y + dy, rz + dz)] = rot_state
        else:
            _voxelize_mesh_object(obj, rot_state, out)
    return out


def export_both(out_prefix: str) -> None:
    voxels = collect_scene_voxels()
    if not voxels:
        raise RuntimeError("No voxels collected from current Blender scene.")
    sp, lp = f"{out_prefix}.schem", f"{out_prefix}.litematic"
    os.makedirs(os.path.dirname(os.path.abspath(sp)), exist_ok=True)
    write_sponge_schem(voxels, sp, origin=(0, 0, 0), spawn_offset=(0, 0, 0))
    write_litematic(voxels, lp, name="__SLUG__", author="BlenderAssets", region_name="__SLUG__")
    print("[EXPORT] .schem:", verify_schem(sp))
    print("[EXPORT] .litematic:", verify_litematic(lp))


if __name__ == "__main__":
    prefix = os.path.join(_THIS_DIR or os.getcwd(), "output", "__SLUG__")
    if "--" in sys.argv:
        args = sys.argv[sys.argv.index("--") + 1:]
        if "--out" in args:
            prefix = args[args.index("--out") + 1]
    export_both(prefix)
'''

BUILD_TEMPLATE = r'''"""Modular orchestrator for __SLUG__ (discovers 01_*.py .. 06_*.py).

Usage:
  python3.15 build___SLUG__.py --terrain-only
  python3.15 build___SLUG__.py
"""
from __future__ import annotations

import argparse
import importlib
import os
import re
import sys
import time

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from voxel_core import VoxelWorld

OUT_DIR = os.path.join(SCRIPT_DIR, "output")
OUT_VOXELS = os.path.join(OUT_DIR, "__SLUG___voxels.json.gz")
OUT_COORDS = os.path.join(OUT_DIR, "coordinates.md")
_MOD_RE = re.compile(r"^0([1-6])_.*\.py$")


def _discover_modules(up_to: int) -> list[str]:
    mods = []
    for f in sorted(os.listdir(SCRIPT_DIR)):
        m = _MOD_RE.match(f)
        if m and int(m.group(1)) <= up_to:
            mods.append(f[:-3])
    return mods


def _write_coords(world: VoxelWorld, payload: dict) -> None:
    coords = list(world.cells.keys())
    xs, ys, zs = [c[0] for c in coords], [c[1] for c in coords], [c[2] for c in coords]
    dims = (max(xs) - min(xs) + 1, max(ys) - min(ys) + 1, max(zs) - min(zs) + 1)
    rows = "\n".join(f"| `{k}` | {len(v)} |" for k, v in sorted(payload["zones"].items()))
    md = f"""# __SLUG__ — Coordinate Map

- **Bounds**: `x ∈ [{min(xs)}..{max(xs)}]`, `y ∈ [{min(ys)}..{max(ys)}]`, `z ∈ [{min(zs)}..{max(zs)}]`
- **Dimensions (W×H×D)**: `{dims[0]} × {dims[1]} × {dims[2]}`
- **Total Blocks**: `{len(coords)}` | **Unique Blockstates**: `{len(payload['palette'])}`

| Zone / Collection | Blocks |
| :--- | ---: |
{rows}
"""
    os.makedirs(OUT_DIR, exist_ok=True)
    with open(OUT_COORDS, "w", encoding="utf-8") as f:
        f.write(md)


def main() -> int:
    parser = argparse.ArgumentParser(description="Build __SLUG__ voxel export.")
    parser.add_argument("--terrain-only", action="store_true", help="Run only 01_*.py")
    parser.add_argument("--up-to", type=int, default=6, help="Run modules up to 0N_*.py")
    args = parser.parse_args()
    up_to = 1 if args.terrain_only else args.up_to
    t0 = time.perf_counter()
    world = VoxelWorld()
    mods = _discover_modules(up_to)
    for name in mods:
        mod = importlib.import_module(name)
        importlib.reload(mod)
        mod.build(world)
    payload = world.save_json_gz(OUT_VOXELS)
    if up_to >= 6:
        _write_coords(world, payload)
    coords = list(world.cells.keys())
    xs, ys, zs = [c[0] for c in coords], [c[1] for c in coords], [c[2] for c in coords]
    print(f"[__SLUG__] Built {len(mods)} module(s) in {time.perf_counter() - t0:.2f}s | {len(coords)} blocks | bounds x=[{min(xs)}..{max(xs)}] y=[{min(ys)}..{max(ys)}] z=[{min(zs)}..{max(zs)}]")
    print(f"[OUT] {OUT_VOXELS}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
'''

TERRAIN_TEMPLATE = r'''"""Section 01: Starter terrain pad for __SLUG__ (replace with your build geometry)."""
from __future__ import annotations

from voxel_core import VoxelWorld

ZONE = "01_Terrain"


def build(world: VoxelWorld) -> None:
    y0 = world.bounds_y[0]
    world.fill(-2, y0, -2, 2, y0, 2, "deepslate_bricks" if "__LIGHTING__" == "deep_dark" else "stone_bricks", ZONE)
'''


def _render_tpl(tpl: str, slug: str, lighting: str, bounds: Tuple[int, int, int, int, int, int]) -> str:
    return (
        tpl.replace("__SLUG__", slug)
        .replace("__LIGHTING__", lighting)
        .replace("__BX0__", str(bounds[0]))
        .replace("__BX1__", str(bounds[1]))
        .replace("__BY0__", str(bounds[2]))
        .replace("__BY1__", str(bounds[3]))
        .replace("__BZ0__", str(bounds[4]))
        .replace("__BZ1__", str(bounds[5]))
    )


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Scaffold a reusable Minecraft Blender asset under workspace/BlenderAssets/<category>/<slug>/."
    )
    parser.add_argument("category", choices=VALID_CATEGORIES, help="Asset category folder")
    parser.add_argument("slug", help="Asset folder name (normalized to snake_case)")
    parser.add_argument("--lighting", choices=VALID_LIGHTING, default="daylight", help="Lighting preset")
    parser.add_argument("--bounds", default="-16,16,0,28,-16,16", help="VoxelWorld bounds: minx,maxx,miny,maxy,minz,maxz")
    parser.add_argument("--overwrite", action="store_true", help="Overwrite existing files")
    parser.add_argument("--dry-run", action="store_true", help="Preview files without writing")
    args = parser.parse_args(argv)

    slug = _slugify(args.slug)
    bounds = _parse_bounds(args.bounds)
    root = _find_repo_root()
    target_dir = os.path.join(root, "workspace", "BlenderAssets", args.category, slug)

    files = {
        "voxel_core.py": _render_tpl(VOXEL_CORE_TEMPLATE, slug, args.lighting, bounds),
        "blender_scene_builder.py": _render_tpl(SCENE_BUILDER_TEMPLATE, slug, args.lighting, bounds),
        "export_schematic.py": _render_tpl(EXPORT_TEMPLATE, slug, args.lighting, bounds),
        f"build_{slug}.py": _render_tpl(BUILD_TEMPLATE, slug, args.lighting, bounds),
        "01_terrain.py": _render_tpl(TERRAIN_TEMPLATE, slug, args.lighting, bounds),
    }

    if args.dry_run:
        print(f"[DRY-RUN] Target: {target_dir} | lighting={args.lighting} | bounds={bounds}")
        for fname, content in files.items():
            print(f"  - {os.path.join(target_dir, fname)} ({len(content.splitlines())} lines)")
        return 0

    os.makedirs(target_dir, exist_ok=True)
    written = []
    skipped = []
    for fname, content in files.items():
        path = os.path.join(target_dir, fname)
        if os.path.isfile(path) and not args.overwrite:
            skipped.append(fname)
            continue
        with open(path, "w", encoding="utf-8") as f:
            f.write(content)
        written.append(fname)

    print(f"[SCAFFOLD] {target_dir} | lighting={args.lighting} | written={len(written)} | skipped={len(skipped)}")
    for fname in written:
        print(f"  + {fname}")
    for fname in skipped:
        print(f"  = {fname} (exists; pass --overwrite)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
