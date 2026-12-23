"""Unified voxel engine, Overworld + Sculk MC 1.21+/26.3 palette, noise, and 6-connected helpers.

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

    # Ice / Snow / Glacial / Aurora / Thermal / Crystal Additions
    "snow_block": _b((0.94, 0.96, 0.99), 0.86, special="snow_surface"),
    "powder_snow": _b((0.92, 0.95, 0.99), 0.90, special="snow_surface"),
    "snow": _b((0.95, 0.97, 1.00), 0.84, shape="snow_layer", opaque=False, special="snow_surface"),
    "ice": _b((0.56, 0.79, 0.98), 0.14, alpha=0.72, opaque=False, special="ice_crystal"),
    "packed_ice": _b((0.52, 0.74, 0.95), 0.30, special="ice_crystal"),
    "blue_ice": _b((0.30, 0.56, 0.94), 0.22, emit=0.14, special="ice_crystal"),
    "light_blue_stained_glass": _b((0.46, 0.80, 0.98), 0.10, emit=0.30, alpha=0.58, opaque=False, special="aurora_glass"),
    "blue_stained_glass": _b((0.20, 0.42, 0.90), 0.10, emit=0.28, alpha=0.62, opaque=False, special="aurora_glass"),
    "white_stained_glass": _b((0.94, 0.97, 1.00), 0.12, emit=0.22, alpha=0.54, opaque=False, special="aurora_glass"),
    "magenta_stained_glass": _b((0.84, 0.30, 0.82), 0.10, emit=0.75, alpha=0.64, opaque=False, special="aurora_glass"),
    "purple_stained_glass": _b((0.58, 0.24, 0.88), 0.10, emit=0.62, alpha=0.64, opaque=False, special="aurora_glass"),
    "lime_stained_glass": _b((0.36, 0.92, 0.54), 0.10, emit=0.80, alpha=0.62, opaque=False, special="aurora_glass"),
    "light_blue_stained_glass_pane": _b((0.52, 0.84, 0.99), 0.10, emit=0.28, alpha=0.58, shape="pane", opaque=False),
    "cyan_stained_glass_pane": _b((0.18, 0.76, 0.86), 0.10, emit=0.34, alpha=0.60, shape="pane", opaque=False),
    "purple_stained_glass_pane": _b((0.62, 0.28, 0.90), 0.10, emit=0.45, alpha=0.60, shape="pane", opaque=False),
    "budding_amethyst": _b((0.58, 0.34, 0.86), 0.28, emit=0.45, special="amethyst_crystal"),
    "amethyst_cluster": _b((0.74, 0.48, 0.96), 0.20, emit=0.85, shape="amethyst_cluster", opaque=False),
    "blackstone": _b((0.21, 0.20, 0.24), 0.86),
    "polished_blackstone": _b((0.25, 0.24, 0.28), 0.60),
    "polished_blackstone_bricks": _b((0.24, 0.23, 0.27), 0.66),
    "smooth_basalt": _b((0.27, 0.28, 0.32), 0.72),
    "crying_obsidian": _b((0.22, 0.16, 0.34), 0.38, emit=0.85, special="crying_obsidian"),
    "magma_block": _b((0.96, 0.42, 0.10), 0.60, emit=2.6, special="magma"),
    "birch_log": _b((0.84, 0.83, 0.79), 0.84),
    "stripped_birch_log": _b((0.80, 0.73, 0.56), 0.78),
    "pale_oak_log": _b((0.56, 0.54, 0.52), 0.86),
    "pale_oak_wood": _b((0.56, 0.54, 0.52), 0.86),
    "light_gray_wool": _b((0.68, 0.70, 0.73), 0.94),
    "light_blue_wool": _b((0.46, 0.76, 0.92), 0.94),
    "cyan_wool": _b((0.18, 0.58, 0.64), 0.94),
    "quartz_block": _b((0.91, 0.90, 0.87), 0.46),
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
    "blackstone": "blackstone",
    "polished_blackstone": "polished_blackstone",
    "polished_blackstone_brick": "polished_blackstone_bricks",
    "quartz": "quartz_block",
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
    def __init__(self, bounds_x=(-160, 170), bounds_y=(0, 38), bounds_z=(-115, 120)):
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

    def snow_layer(self, x: int, y: int, z: int, layers: int = 1, zone: str = "01_Terrain", overwrite: bool = True) -> None:
        lv = max(1, min(8, int(layers)))
        self.set(x, y, z, format_blockstate("snow", {"layers": str(lv)}), zone, overwrite=overwrite)

    def end_rod(self, x: int, y: int, z: int, facing: str = "up", zone: str = "03_Props", overwrite: bool = True) -> None:
        self.set(x, y, z, format_blockstate("end_rod", {"facing": facing}), zone, overwrite=overwrite)

    def amethyst_cluster(self, x: int, y: int, z: int, facing: str = "up", zone: str = "03_Props", overwrite: bool = True) -> None:
        self.set(x, y, z, format_blockstate("amethyst_cluster", {"facing": facing}), zone, overwrite=overwrite)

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
