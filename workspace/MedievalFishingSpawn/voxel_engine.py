"""Voxel world engine, medieval/fantasy MC 1.21+ block palette, noise math, and reusable builders."""
from __future__ import annotations

import math
import random
from typing import Any, Dict, List, Optional, Sequence, Tuple

# ---------------------------------------------------------------------------
# Vanilla MC 1.21+ / 26.3 Block Palette (visual + shape metadata)
# ---------------------------------------------------------------------------

def _b(rgb, rough=0.82, metal=0.0, emit=0.0, alpha=1.0, shape="full", opaque=True):
    return {
        "rgb": rgb,
        "roughness": rough,
        "metallic": metal,
        "emission": emit,
        "alpha": alpha,
        "shape": shape,
        "opaque": opaque,
    }


BLOCK_PALETTE: Dict[str, Dict[str, Any]] = {
    # Stone / Cliff / Cavern
    "bedrock": _b((0.18, 0.18, 0.20), 0.95),
    "stone": _b((0.49, 0.49, 0.50), 0.88),
    "cobblestone": _b((0.45, 0.45, 0.46), 0.92),
    "mossy_cobblestone": _b((0.37, 0.46, 0.34), 0.92),
    "andesite": _b((0.52, 0.53, 0.53), 0.86),
    "polished_andesite": _b((0.56, 0.58, 0.57), 0.65),
    "tuff": _b((0.41, 0.42, 0.39), 0.90),
    "polished_tuff": _b((0.44, 0.45, 0.42), 0.72),
    "tuff_bricks": _b((0.43, 0.44, 0.41), 0.78),
    "deepslate": _b((0.28, 0.29, 0.32), 0.88),
    "cobbled_deepslate": _b((0.26, 0.27, 0.30), 0.92),
    "polished_deepslate": _b((0.22, 0.23, 0.26), 0.65),
    "deepslate_bricks": _b((0.23, 0.24, 0.27), 0.76),
    "deepslate_tiles": _b((0.18, 0.19, 0.23), 0.70),
    "blackstone": _b((0.15, 0.13, 0.17), 0.88),
    "polished_blackstone": _b((0.17, 0.15, 0.20), 0.62),
    "polished_blackstone_bricks": _b((0.19, 0.17, 0.22), 0.70),
    "gilded_blackstone": _b((0.28, 0.22, 0.16), 0.55, metal=0.35),
    "basalt": _b((0.29, 0.29, 0.32), 0.88),
    "smooth_basalt": _b((0.25, 0.25, 0.29), 0.78),
    "dripstone_block": _b((0.52, 0.43, 0.36), 0.92),
    "pointed_dripstone": _b((0.55, 0.45, 0.37), 0.88, shape="dripstone", opaque=False),
    "stone_bricks": _b((0.48, 0.48, 0.49), 0.80),
    "mossy_stone_bricks": _b((0.39, 0.45, 0.36), 0.82),
    "cracked_stone_bricks": _b((0.42, 0.42, 0.43), 0.88),
    "chiseled_stone_bricks": _b((0.46, 0.46, 0.47), 0.76),
    "calcite": _b((0.88, 0.87, 0.84), 0.78),
    "diorite": _b((0.76, 0.75, 0.74), 0.82),
    "polished_diorite": _b((0.80, 0.80, 0.79), 0.58),
    "smooth_quartz": _b((0.91, 0.89, 0.85), 0.42),
    "quartz_pillar": _b((0.89, 0.87, 0.83), 0.48),
    "gravel": _b((0.51, 0.50, 0.48), 0.94),
    "sand": _b((0.84, 0.79, 0.60), 0.90),
    "clay": _b((0.61, 0.64, 0.69), 0.86),

    # Earth / Foliage
    "grass_block": _b((0.36, 0.56, 0.22), 0.88),
    "moss_block": _b((0.33, 0.47, 0.17), 0.92),
    "moss_carpet": _b((0.33, 0.47, 0.17), 0.92, shape="carpet", opaque=False),
    "dirt": _b((0.47, 0.33, 0.22), 0.95),
    "coarse_dirt": _b((0.43, 0.30, 0.19), 0.96),
    "podzol": _b((0.38, 0.26, 0.16), 0.94),
    "dirt_path": _b((0.60, 0.48, 0.29), 0.90),
    "packed_mud": _b((0.55, 0.42, 0.31), 0.92),
    "mud_bricks": _b((0.54, 0.41, 0.32), 0.84),
    "spruce_leaves": _b((0.17, 0.31, 0.18), 0.88),
    "oak_leaves": _b((0.25, 0.45, 0.14), 0.88),
    "dark_oak_leaves": _b((0.16, 0.34, 0.12), 0.88),
    "azalea_leaves": _b((0.33, 0.48, 0.16), 0.86),
    "flowering_azalea_leaves": _b((0.44, 0.40, 0.34), 0.86),
    "short_grass": _b((0.34, 0.54, 0.20), 0.88, shape="flower", opaque=False),
    "fern": _b((0.26, 0.46, 0.17), 0.88, shape="flower", opaque=False),
    "sugar_cane": _b((0.50, 0.68, 0.30), 0.80, shape="flower", opaque=False),
    "lily_pad": _b((0.14, 0.40, 0.15), 0.65, shape="lily", opaque=False),
    "glow_lichen": _b((0.56, 0.68, 0.58), 0.70, emit=1.5, shape="carpet", opaque=False),
    "poppy": _b((0.86, 0.18, 0.18), 0.75, shape="flower", opaque=False),
    "dandelion": _b((0.95, 0.84, 0.18), 0.75, shape="flower", opaque=False),
    "blue_orchid": _b((0.24, 0.70, 0.90), 0.75, shape="flower", opaque=False),
    "cornflower": _b((0.28, 0.44, 0.88), 0.75, shape="flower", opaque=False),
    "allium": _b((0.72, 0.44, 0.88), 0.75, shape="flower", opaque=False),
    "pitcher_plant": _b((0.45, 0.64, 0.78), 0.75, shape="flower", opaque=False),
    "seagrass": _b((0.26, 0.52, 0.22), 0.85, shape="flower", opaque=False),
    "kelp": _b((0.22, 0.44, 0.17), 0.85, shape="flower", opaque=False),

    # Woods / Terracotta / Wool / Metals
    "spruce_log": _b((0.24, 0.16, 0.09), 0.90),
    "stripped_spruce_log": _b((0.42, 0.30, 0.18), 0.82),
    "dark_oak_log": _b((0.21, 0.15, 0.09), 0.90),
    "stripped_dark_oak_log": _b((0.28, 0.21, 0.14), 0.82),
    "oak_log": _b((0.42, 0.33, 0.20), 0.90),
    "stripped_oak_log": _b((0.68, 0.55, 0.33), 0.80),
    "birch_log": _b((0.83, 0.82, 0.78), 0.82),
    "stripped_birch_log": _b((0.76, 0.68, 0.46), 0.80),
    "spruce_planks": _b((0.44, 0.32, 0.18), 0.78),
    "oak_planks": _b((0.63, 0.50, 0.30), 0.78),
    "dark_oak_planks": _b((0.26, 0.17, 0.09), 0.78),
    "birch_planks": _b((0.75, 0.68, 0.47), 0.76),
    "terracotta": _b((0.59, 0.36, 0.26), 0.86),
    "white_terracotta": _b((0.82, 0.70, 0.63), 0.84),
    "orange_terracotta": _b((0.63, 0.33, 0.15), 0.84),
    "red_terracotta": _b((0.56, 0.24, 0.18), 0.84),
    "brown_terracotta": _b((0.31, 0.21, 0.14), 0.86),
    "cyan_terracotta": _b((0.34, 0.36, 0.36), 0.84),
    "light_gray_terracotta": _b((0.53, 0.42, 0.38), 0.84),
    "white_wool": _b((0.91, 0.90, 0.87), 0.95),
    "red_wool": _b((0.64, 0.14, 0.14), 0.95),
    "yellow_wool": _b((0.94, 0.74, 0.14), 0.95),
    "blue_wool": _b((0.18, 0.22, 0.62), 0.95),
    "purple_wool": _b((0.46, 0.16, 0.68), 0.95),
    "green_wool": _b((0.26, 0.50, 0.14), 0.95),
    "lime_wool": _b((0.44, 0.72, 0.12), 0.95),
    "cyan_wool": _b((0.10, 0.52, 0.56), 0.95),
    "light_blue_wool": _b((0.24, 0.66, 0.86), 0.95),
    "orange_wool": _b((0.92, 0.46, 0.08), 0.95),
    "magenta_wool": _b((0.74, 0.24, 0.68), 0.95),
    "light_gray_wool": _b((0.58, 0.58, 0.57), 0.95),
    "gold_block": _b((0.96, 0.78, 0.18), 0.22, metal=0.92),
    "iron_block": _b((0.84, 0.85, 0.86), 0.28, metal=0.88),
    "copper_block": _b((0.76, 0.42, 0.31), 0.32, metal=0.85),
    "cut_copper": _b((0.74, 0.41, 0.30), 0.34, metal=0.82),
    "weathered_copper": _b((0.42, 0.58, 0.46), 0.46, metal=0.60),
    "oxidized_copper": _b((0.30, 0.62, 0.50), 0.50, metal=0.45),
    "emerald_block": _b((0.18, 0.78, 0.35), 0.28, metal=0.25),
    "diamond_block": _b((0.32, 0.86, 0.86), 0.20, metal=0.45),
    "lapis_block": _b((0.12, 0.26, 0.62), 0.42),

    # Water / Forge / Magic / Lighting
    "water": _b((0.11, 0.45, 0.80), 0.08, alpha=0.62, shape="water", opaque=False),
    "lava": _b((0.98, 0.40, 0.04), 0.25, emit=6.5, shape="lava", opaque=False),
    "magma_block": _b((0.56, 0.21, 0.08), 0.72, emit=2.6),
    "obsidian": _b((0.08, 0.06, 0.13), 0.38),
    "crying_obsidian": _b((0.28, 0.09, 0.52), 0.36, emit=2.8),
    "amethyst_block": _b((0.53, 0.32, 0.78), 0.26, emit=1.2),
    "budding_amethyst": _b((0.58, 0.36, 0.84), 0.24, emit=1.4),
    "amethyst_cluster": _b((0.72, 0.46, 0.96), 0.20, emit=2.4, shape="crystal", opaque=False),
    "prismarine": _b((0.34, 0.58, 0.54), 0.76),
    "prismarine_bricks": _b((0.31, 0.64, 0.58), 0.66),
    "dark_prismarine": _b((0.18, 0.34, 0.31), 0.68),
    "sea_lantern": _b((0.68, 0.94, 0.92), 0.22, emit=5.2),
    "glowstone": _b((0.98, 0.78, 0.34), 0.32, emit=5.0),
    "ochre_froglight": _b((0.98, 0.86, 0.54), 0.32, emit=4.8),
    "shroomlight": _b((0.96, 0.64, 0.28), 0.38, emit=4.6),
    "lantern": _b((0.98, 0.72, 0.26), 0.28, emit=5.8, shape="lantern", opaque=False),
    "soul_lantern": _b((0.34, 0.88, 0.96), 0.26, emit=6.0, shape="lantern", opaque=False),
    "torch": _b((0.98, 0.74, 0.24), 0.35, emit=5.2, shape="torch", opaque=False),
    "soul_torch": _b((0.34, 0.88, 0.98), 0.35, emit=5.5, shape="torch", opaque=False),
    "campfire": _b((0.96, 0.52, 0.14), 0.70, emit=5.2, shape="campfire", opaque=False),
    "soul_campfire": _b((0.28, 0.86, 0.96), 0.70, emit=5.6, shape="campfire", opaque=False),
    "chain": _b((0.22, 0.24, 0.28), 0.35, metal=0.85, shape="chain", opaque=False),
    "iron_bars": _b((0.46, 0.47, 0.50), 0.35, metal=0.85, shape="pane", opaque=False),
    "bell": _b((0.92, 0.76, 0.22), 0.24, metal=0.90, shape="bell", opaque=False),

    # Functional Props & Glass
    "anvil": _b((0.24, 0.24, 0.27), 0.40, metal=0.82, shape="anvil", opaque=False),
    "smithing_table": _b((0.26, 0.22, 0.26), 0.74),
    "grindstone": _b((0.56, 0.56, 0.56), 0.78, shape="anvil", opaque=False),
    "blast_furnace": _b((0.36, 0.36, 0.38), 0.65, metal=0.35),
    "furnace": _b((0.46, 0.46, 0.48), 0.82),
    "cauldron": _b((0.25, 0.25, 0.28), 0.45, metal=0.75, shape="cauldron", opaque=False),
    "water_cauldron": _b((0.25, 0.32, 0.42), 0.35, metal=0.50, shape="cauldron", opaque=False),
    "enchanting_table": _b((0.22, 0.16, 0.36), 0.42, emit=1.2, shape="slab_bottom", opaque=False),
    "bookshelf": _b((0.56, 0.42, 0.25), 0.84),
    "chiseled_bookshelf": _b((0.52, 0.38, 0.22), 0.82),
    "lectern": _b((0.64, 0.48, 0.28), 0.78, shape="lectern", opaque=False),
    "brewing_stand": _b((0.60, 0.48, 0.26), 0.50, metal=0.50, shape="torch", opaque=False),
    "barrel": _b((0.50, 0.37, 0.22), 0.82),
    "chest": _b((0.60, 0.40, 0.16), 0.72, shape="chest", opaque=False),
    "ender_chest": _b((0.12, 0.22, 0.22), 0.38, emit=1.2, shape="chest", opaque=False),
    "crafting_table": _b((0.55, 0.38, 0.21), 0.80),
    "hay_block": _b((0.72, 0.60, 0.18), 0.92),
    "decorated_pot": _b((0.62, 0.38, 0.28), 0.76, shape="flower", opaque=False),
    "lodestone": _b((0.55, 0.56, 0.58), 0.45, metal=0.60),
    "respawn_anchor": _b((0.28, 0.12, 0.42), 0.40, emit=2.2),
    "beacon": _b((0.55, 0.94, 0.92), 0.15, emit=5.8, opaque=False),
    "glass": _b((0.80, 0.90, 0.95), 0.08, alpha=0.35, opaque=False),
    "glass_pane": _b((0.80, 0.90, 0.95), 0.08, alpha=0.40, shape="pane", opaque=False),
    "yellow_stained_glass": _b((0.95, 0.78, 0.24), 0.10, alpha=0.52, emit=0.8, opaque=False),
    "yellow_stained_glass_pane": _b((0.95, 0.78, 0.24), 0.10, alpha=0.54, emit=0.6, shape="pane", opaque=False),
    "purple_stained_glass": _b((0.52, 0.20, 0.82), 0.08, alpha=0.58, emit=2.4, opaque=False),
    "purple_stained_glass_pane": _b((0.52, 0.22, 0.80), 0.08, alpha=0.55, emit=1.6, shape="pane", opaque=False),
    "magenta_stained_glass": _b((0.78, 0.26, 0.82), 0.08, alpha=0.58, emit=3.0, opaque=False),
    "light_blue_stained_glass_pane": _b((0.40, 0.72, 0.90), 0.08, alpha=0.48, emit=0.5, shape="pane", opaque=False),
    "white_stained_glass_pane": _b((0.92, 0.94, 0.96), 0.08, alpha=0.45, shape="pane", opaque=False),
    "white_stained_glass": _b((0.92, 0.95, 0.98), 0.12, alpha=0.42, opaque=False),
    "orange_stained_glass": _b((0.94, 0.50, 0.14), 0.10, alpha=0.52, emit=0.8, opaque=False),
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
    ("_door", "pane"),
)

_EXACT_STEM_MAP = {
    "stone_brick": "stone_bricks",
    "mossy_stone_brick": "mossy_stone_bricks",
    "cracked_stone_brick": "cracked_stone_bricks",
    "deepslate_brick": "deepslate_bricks",
    "deepslate_tile": "deepslate_tiles",
    "cobbled_deepslate": "cobbled_deepslate",
    "polished_deepslate": "polished_deepslate",
    "tuff_brick": "tuff_bricks",
    "polished_tuff": "polished_tuff",
    "mud_brick": "mud_bricks",
    "polished_blackstone_brick": "polished_blackstone_bricks",
    "polished_blackstone": "polished_blackstone",
    "cut_copper": "cut_copper",
    "weathered_cut_copper": "weathered_copper",
    "oxidized_cut_copper": "oxidized_copper",
    "mossy_cobblestone": "mossy_cobblestone",
    "cobblestone": "cobblestone",
    "polished_andesite": "polished_andesite",
    "polished_diorite": "polished_diorite",
    "smooth_quartz": "smooth_quartz",
    "spruce": "spruce_planks",
    "oak": "oak_planks",
    "dark_oak": "dark_oak_planks",
    "birch": "birch_planks",
    "moss": "moss_block",
}


def base_block_name(blockstate: str) -> str:
    b = blockstate
    if b.startswith("minecraft:"):
        b = b[10:]
    if "[" in b:
        b = b.split("[", 1)[0]
    return b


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


def _find_material_base(base: str) -> str:
    if base in BLOCK_PALETTE:
        return base
    for suffix, _ in _SUFFIX_SHAPES:
        if base.endswith(suffix):
            stem = base[: -len(suffix)]
            if stem in _EXACT_STEM_MAP:
                return _EXACT_STEM_MAP[stem]
            if stem in BLOCK_PALETTE:
                return stem
            if stem + "_planks" in BLOCK_PALETTE:
                return stem + "_planks"
            if stem + "_block" in BLOCK_PALETTE:
                return stem + "_block"
            if stem + "_wool" in BLOCK_PALETTE:
                return stem + "_wool"
            if stem + "s" in BLOCK_PALETTE:
                return stem + "s"
    return "stone"


def get_block_meta(blockstate: str) -> Dict[str, Any]:
    base = base_block_name(blockstate)
    shape = None
    opaque = True
    for suffix, sh in _SUFFIX_SHAPES:
        if base.endswith(suffix):
            shape = sh
            opaque = False
            break
    mat_key = _find_material_base(base)
    entry = dict(BLOCK_PALETTE[mat_key])
    entry["mat_key"] = mat_key
    if shape is not None:
        entry["shape"] = shape
        entry["opaque"] = opaque
    return entry


def closest_mc_block(rgb: Tuple[float, float, float], alpha: float = 1.0) -> str:
    if alpha < 0.8:
        return "minecraft:glass"
    best_k = "stone"
    best_d = 1e9
    r0, g0, b0 = rgb
    for k, m in BLOCK_PALETTE.items():
        if m["shape"] != "full" or not m["opaque"] or m["emit"] > 0.0:
            continue
        r1, g1, b1 = m["rgb"]
        d = (r0 - r1) ** 2 + (g0 - g1) ** 2 + (b0 - b1) ** 2
        if d < best_d:
            best_d = d
            best_k = k
    return f"minecraft:{best_k}"


# ---------------------------------------------------------------------------
# Fast Deterministic 2D / 3D Noise
# ---------------------------------------------------------------------------

def _hash2(ix: int, iz: int, seed: int) -> float:
    n = (ix * 374761393 + iz * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFFFF) / 0xFFFFFF


def _hash3(ix: int, iy: int, iz: int, seed: int) -> float:
    n = (ix * 374761393 + iy * 1274126177 + iz * 668265263 + seed * 1442695041) & 0xFFFFFFFF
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


def fbm_2d(x: float, z: float, octaves: int = 4, seed: int = 1) -> float:
    val = 0.0
    amp = 0.5
    freq = 1.0
    norm = 0.0
    for i in range(octaves):
        val += amp * value_noise_2d(x * freq, z * freq, seed + i * 31)
        norm += amp
        amp *= 0.5
        freq *= 2.03
    return val / norm if norm else 0.0


def ridged_2d(x: float, z: float, octaves: int = 3, seed: int = 11) -> float:
    val = 0.0
    amp = 0.5
    freq = 1.0
    norm = 0.0
    for i in range(octaves):
        n = value_noise_2d(x * freq, z * freq, seed + i * 53)
        r = 1.0 - abs(2.0 * n - 1.0)
        val += amp * (r * r)
        norm += amp
        amp *= 0.5
        freq *= 2.05
    return val / norm if norm else 0.0


def value_noise_3d(x: float, y: float, z: float, seed: int = 1) -> float:
    ix, iy, iz = math.floor(x), math.floor(y), math.floor(z)
    fx, fy, fz = _smooth(x - ix), _smooth(y - iy), _smooth(z - iz)
    c000 = _hash3(ix, iy, iz, seed)
    c100 = _hash3(ix + 1, iy, iz, seed)
    c010 = _hash3(ix, iy + 1, iz, seed)
    c110 = _hash3(ix + 1, iy + 1, iz, seed)
    c001 = _hash3(ix, iy, iz + 1, seed)
    c101 = _hash3(ix + 1, iy, iz + 1, seed)
    c011 = _hash3(ix, iy + 1, iz + 1, seed)
    c111 = _hash3(ix + 1, iy + 1, iz + 1, seed)
    x00 = c000 + (c100 - c000) * fx
    x10 = c010 + (c110 - c010) * fx
    x01 = c001 + (c101 - c001) * fx
    x11 = c011 + (c111 - c011) * fx
    y0 = x00 + (x10 - x00) * fy
    y1 = x01 + (x11 - x01) * fy
    return y0 + (y1 - y0) * fz


def fbm_3d(x: float, y: float, z: float, octaves: int = 3, seed: int = 1) -> float:
    val = 0.0
    amp = 0.5
    freq = 1.0
    norm = 0.0
    for i in range(octaves):
        val += amp * value_noise_3d(x * freq, y * freq, z * freq, seed + i * 41)
        norm += amp
        amp *= 0.5
        freq *= 2.02
    return val / norm if norm else 0.0


def grad_pick(palette: Sequence[str], val: float) -> str:
    t = max(0.0, min(0.9999, val))
    return palette[int(t * len(palette))]


def smoothstep(edge0: float, edge1: float, x: float) -> float:
    if edge1 == edge0:
        return 0.0
    t = max(0.0, min(1.0, (x - edge0) / (edge1 - edge0)))
    return t * t * (3.0 - 2.0 * t)


# ---------------------------------------------------------------------------
# VoxelWorld
# ---------------------------------------------------------------------------

def _mc(block: str) -> str:
    return block if ":" in block else f"minecraft:{block}"


class VoxelWorld:
    def __init__(self, bounds_x=(-80, 79), bounds_y=(0, 115), bounds_z=(-80, 79)):
        self.bounds_x = bounds_x
        self.bounds_y = bounds_y
        self.bounds_z = bounds_z
        self.cells: Dict[Tuple[int, int, int], Tuple[str, str]] = {}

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
        nb = _mc(block)
        if nb == "minecraft:air":
            self.cells.pop(pos, None)
            return
        if not overwrite and pos in self.cells:
            return
        self.cells[pos] = (nb, zone)

    def get(self, x: int, y: int, z: int) -> Optional[str]:
        entry = self.cells.get((int(round(x)), int(round(y)), int(round(z))))
        return entry[0] if entry else None

    def clear(self, x: int, y: int, z: int) -> None:
        self.cells.pop((int(round(x)), int(round(y)), int(round(z))), None)

    def fill(self, x0: int, y0: int, z0: int, x1: int, y1: int, z1: int, block: str, zone: str, overwrite: bool = True) -> None:
        if x0 > x1:
            x0, x1 = x1, x0
        if y0 > y1:
            y0, y1 = y1, y0
        if z0 > z1:
            z0, z1 = z1, z0
        nb = _mc(block)
        is_air = nb == "minecraft:air"
        for y in range(y0, y1 + 1):
            for z in range(z0, z1 + 1):
                for x in range(x0, x1 + 1):
                    pos = (x, y, z)
                    if not self.in_bounds(x, y, z):
                        continue
                    if is_air:
                        self.cells.pop(pos, None)
                    elif overwrite or pos not in self.cells:
                        self.cells[pos] = (nb, zone)

    def clear_box(self, x0: int, y0: int, z0: int, x1: int, y1: int, z1: int) -> None:
        self.fill(x0, y0, z0, x1, y1, z1, "air", "_clear")

    def cylinder(self, cx: int, y0: int, y1: int, cz: int, r: float, block: str, zone: str, hollow: bool = False) -> None:
        ir = int(math.ceil(r))
        r2 = r * r
        inner2 = max(0.0, (r - 1.05) ** 2)
        for y in range(y0, y1 + 1):
            for dz in range(-ir, ir + 1):
                for dx in range(-ir, ir + 1):
                    d2 = dx * dx + dz * dz
                    if d2 <= r2 and (not hollow or d2 >= inner2):
                        self.set(cx + dx, y, cz + dz, block, zone)

    def stair(self, x: int, y: int, z: int, base: str, facing: str, half: str = "bottom", zone: str = "04_Spawn_And_Leaderboards") -> None:
        self.set(x, y, z, f"{base}_stairs[facing={facing},half={half}]", zone)

    def slab(self, x: int, y: int, z: int, base: str, stype: str = "bottom", zone: str = "04_Spawn_And_Leaderboards") -> None:
        self.set(x, y, z, f"{base}_slab[type={stype}]", zone)

    def log(self, x: int, y: int, z: int, wood: str, axis: str = "y", zone: str = "07_Blacksmith_Forge_And_Waterwheel") -> None:
        self.set(x, y, z, f"{wood}_log[axis={axis}]", zone)

    def lantern(self, x: int, y: int, z: int, soul: bool = False, hanging: bool = False, zone: str = "11_Forest_And_Decor") -> None:
        name = "soul_lantern" if soul else "lantern"
        self.set(x, y, z, f"{name}[hanging={'true' if hanging else 'false'}]", zone)

    def chain(self, x: int, y0: int, y1: int, z: int, zone: str = "10_Dungeon_Cavern") -> None:
        if y0 > y1:
            y0, y1 = y1, y0
        for y in range(y0, y1 + 1):
            self.set(x, y, z, "chain[axis=y]", zone)

    def line(self, x0: int, y0: int, z0: int, x1: int, y1: int, z1: int, block: str, zone: str, thickness: int = 1) -> None:
        steps = max(abs(x1 - x0), abs(y1 - y0), abs(z1 - z0), 1)
        for i in range(steps + 1):
            t = i / steps
            x = int(round(x0 + (x1 - x0) * t))
            y = int(round(y0 + (y1 - y0) * t))
            z = int(round(z0 + (z1 - z0) * t))
            if thickness <= 1:
                self.set(x, y, z, block, zone)
            else:
                self.fill(x, y, z, x + thickness - 1, y + thickness - 1, z + thickness - 1, block, zone)

    def to_flat_dict(self) -> Dict[Tuple[int, int, int], str]:
        return {pos: b for pos, (b, _) in self.cells.items()}

    def by_zone(self) -> Dict[str, Dict[Tuple[int, int, int], str]]:
        out: Dict[str, Dict[Tuple[int, int, int], str]] = {}
        for pos, (b, z) in self.cells.items():
            out.setdefault(z, {})[pos] = b
        return out


# ---------------------------------------------------------------------------
# Reusable Medieval & Organic Builders
# ---------------------------------------------------------------------------

def build_medieval_pine(
    world: VoxelWorld,
    bx: int,
    by: int,
    bz: int,
    height: int = 14,
    seed: int = 1,
    zone: str = "11_Forest_And_Decor",
) -> None:
    """Tall layered medieval spruce/conifer pine matching e9b0c33e & 979ec9f6."""
    rng = random.Random(seed)
    h = max(8, height)
    # Root buttresses
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        if rng.random() < 0.7:
            world.set(bx + dx, by, bz + dz, "spruce_log[axis=y]", zone)
    # Tapered trunk
    for y in range(by, by + h):
        world.set(bx, y, bz, "spruce_log[axis=y]", zone)
    # Crown spire
    world.set(bx, by + h, bz, "spruce_leaves", zone)
    world.set(bx, by + h + 1, bz, "spruce_leaves", zone)

    # Irregular drooping tiered skirts
    start_y = by + max(2, int(h * 0.24))
    span = max(4, (by + h) - start_y)
    for y in range(start_y, by + h):
        t = (y - start_y) / span  # 0 at bottom skirt, 1 at top
        tier_wave = 1.0 if ((y - start_y) % 2 == 0) else 0.56
        base_r = (1.0 - t * 0.80) * (2.6 + h * 0.11) * tier_wave
        ir = int(math.ceil(base_r + 1.0))
        for dz in range(-ir, ir + 1):
            for dx in range(-ir, ir + 1):
                if dx == 0 and dz == 0 and y < by + h - 1:
                    continue
                d = math.hypot(dx, dz)
                jitter = (rng.random() - 0.5) * 0.85
                if d <= base_r + jitter:
                    leaf = "spruce_leaves" if rng.random() < 0.74 else "dark_oak_leaves"
                    world.set(bx + dx, y, bz + dz, leaf, zone, overwrite=False)
                    # Occasional drooping branch tips on wide lower skirts
                    if tier_wave > 0.9 and d > base_r - 0.7 and y > start_y and rng.random() < 0.42:
                        world.set(bx + dx, y - 1, bz + dz, leaf, zone, overwrite=False)


def build_gnarled_oak(
    world: VoxelWorld,
    bx: int,
    by: int,
    bz: int,
    scale: float = 1.0,
    seed: int = 1,
    zone: str = "11_Forest_And_Decor",
) -> None:
    """Organic medieval oak with root buttresses and layered mossy/azalea canopy."""
    rng = random.Random(seed)
    h = max(6, int(round(7.5 * scale + rng.uniform(-1, 1.5))))
    lx = rng.uniform(-1.2, 1.2) * scale
    lz = rng.uniform(-1.2, 1.2) * scale

    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        if rng.random() < 0.75:
            world.set(bx + dx, by, bz + dz, "oak_log[axis=y]", zone)
    cx, cz = bx, bz
    for i in range(h):
        t = i / max(1, h - 1)
        x = int(round(bx + lx * (t ** 1.3)))
        z = int(round(bz + lz * (t ** 1.3)))
        world.set(x, by + i, z, "oak_log[axis=y]", zone)
        if i == h - 1:
            cx, cz = x, z

    # 3-4 spreading boughs + leafy clouds
    palette = ["oak_leaves", "oak_leaves", "azalea_leaves", "flowering_azalea_leaves"]
    n_boughs = rng.randint(3, 4)
    for bi in range(n_boughs):
        ang = (bi / n_boughs) * math.tau + rng.uniform(-0.4, 0.4)
        blen = rng.uniform(2.0, 3.2) * scale
        ex = int(round(cx + math.cos(ang) * blen))
        ey = int(round(by + h - 1 + rng.uniform(0.5, 2.0) * scale))
        ez = int(round(cz + math.sin(ang) * blen))
        world.line(cx, by + h - 2, cz, ex, ey, ez, "oak_log[axis=y]", zone)
        cr = rng.uniform(2.1, 2.9) * scale
        icr = int(math.ceil(cr))
        for dy in range(-2, icr + 1):
            for dz in range(-icr, icr + 1):
                for dx in range(-icr, icr + 1):
                    nd = math.sqrt((dx / cr) ** 2 + (dy / (cr * 0.72)) ** 2 + (dz / cr) ** 2)
                    if nd <= 1.0 + (rng.random() - 0.5) * 0.32:
                        world.set(ex + dx, ey + dy, ez + dz, rng.choice(palette), zone, overwrite=False)

    # Top central tuft
    for dy in range(-1, 3):
        for dz in range(-2, 3):
            for dx in range(-2, 3):
                if dx * dx + dy * dy * 1.6 + dz * dz <= 5.5 + rng.random() * 1.5:
                    world.set(cx + dx, by + h + dy, cz + dz, rng.choice(palette), zone, overwrite=False)


def build_weeping_willow(
    world: VoxelWorld,
    bx: int,
    by: int,
    bz: int,
    seed: int = 1,
    zone: str = "11_Forest_And_Decor",
) -> None:
    """Waterside weeping willow with hanging vine-like leaf curtains."""
    rng = random.Random(seed)
    h = rng.randint(6, 8)
    lean_x = rng.choice([-1, 0, 1])
    lean_z = rng.choice([-1, 0, 1])
    for i in range(h):
        x = bx + (lean_x if i >= h // 2 else 0)
        z = bz + (lean_z if i >= h // 2 else 0)
        world.set(x, by + i, z, "oak_log[axis=y]", zone)
    cx = bx + lean_x
    cy = by + h
    cz = bz + lean_z
    for dy in range(-1, 3):
        for dz in range(-4, 5):
            for dx in range(-4, 5):
                d = math.sqrt((dx / 4.2) ** 2 + (dy / 2.4) ** 2 + (dz / 4.2) ** 2)
                if d <= 1.0 + rng.uniform(-0.12, 0.14):
                    leaf = "oak_leaves" if rng.random() < 0.55 else "azalea_leaves"
                    world.set(cx + dx, cy + dy, cz + dz, leaf, zone, overwrite=False)
                    if dy == -1 and math.hypot(dx, dz) >= 2.2 and rng.random() < 0.52:
                        drop = rng.randint(2, 5)
                        for k in range(1, drop + 1):
                            world.set(cx + dx, cy - 1 - k, cz + dz, leaf, zone, overwrite=False)


def build_lantern_post(
    world: VoxelWorld,
    x: int,
    y: int,
    z: int,
    soul: bool = False,
    facing: str = "north",
    zone: str = "11_Forest_And_Decor",
) -> None:
    """Medieval stone-base timber lamppost with hanging lantern."""
    world.set(x, y, z, "cobblestone_wall", zone)
    world.set(x, y + 1, z, "spruce_fence", zone)
    world.set(x, y + 2, z, "spruce_fence", zone)
    world.set(x, y + 3, z, "spruce_fence", zone)
    world.set(x, y + 4, z, "spruce_slab[type=bottom]", zone)
    offsets = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}
    dx, dz = offsets.get(facing, (0, -1))
    world.set(x + dx, y + 3, z + dz, "spruce_fence", zone)
    world.set(x + dx, y + 4, z + dz, "spruce_slab[type=bottom]", zone)
    world.lantern(x + dx, y + 2, z + dz, soul=soul, hanging=True, zone=zone)


def build_pennant_flag(
    world: VoxelWorld,
    x: int,
    y: int,
    z: int,
    color: str = "yellow_wool",
    direction: str = "east",
    length: int = 5,
    zone: str = "06_Hilltop_Citadel_Keep",
) -> None:
    """Tall wooden/iron flagpole with fluttering medieval pennant banner."""
    dx, dz = {"east": (1, 0), "west": (-1, 0), "north": (0, -1), "south": (0, 1)}.get(direction, (1, 0))
    pole_h = 5
    for i in range(pole_h):
        world.set(x, y + i, z, "spruce_fence" if i < pole_h - 1 else "gold_block", zone)
    for k in range(1, length + 1):
        px = x + dx * k
        pz = z + dz * k
        wave = 0 if (k % 2 == 1) else -1
        world.set(px, y + pole_h - 1 + (0 if k <= 3 else wave), pz, color, zone)
        if k <= length - 1:
            world.set(px, y + pole_h - 2 + (0 if k <= 2 else wave), pz, color, zone)


def build_market_stall(
    world: VoxelWorld,
    cx: int,
    by: int,
    cz: int,
    facing: str = "south",
    stripe_color: str = "red_wool",
    zone: str = "04_Spawn_And_Leaderboards",
) -> None:
    """Compact 5x4 medieval wooden market stall with striped wool awning."""
    if facing in ("north", "south"):
        # Runs along X (width 5), depth along Z (3)
        fz = 1 if facing == "south" else -1
        for ox in (-2, 2):
            for oz in (-fz, fz):
                for h in range(3):
                    world.set(cx + ox, by + h, cz + oz, "spruce_fence", zone)
            world.set(cx + ox, by + 3, cz + fz, "spruce_slab[type=bottom]", zone)
        # Counter
        for ox in (-2, -1, 0, 1, 2):
            world.set(cx + ox, by, cz + fz, "spruce_planks" if abs(ox) == 2 else "oak_slab[type=top]", zone)
            aw = stripe_color if ((ox + 2) % 2 == 0) else "white_wool"
            world.set(cx + ox, by + 3, cz - fz, aw, zone)
            world.set(cx + ox, by + 3, cz, aw, zone)
            world.set(cx + ox, by + 2, cz + fz, aw, zone)
        world.set(cx - 1, by, cz - fz, "barrel[facing=up]", zone)
        world.set(cx + 1, by, cz - fz, f"chest[facing={facing}]", zone)
        world.set(cx, by, cz - fz, "crafting_table", zone)
        world.lantern(cx, by + 2, cz, soul=False, hanging=True, zone=zone)
    else:
        fx = 1 if facing == "east" else -1
        for oz in (-2, 2):
            for ox in (-fx, fx):
                for h in range(3):
                    world.set(cx + ox, by + h, cz + oz, "spruce_fence", zone)
            world.set(cx + fx, by + 3, cz + oz, "spruce_slab[type=bottom]", zone)
        for oz in (-2, -1, 0, 1, 2):
            world.set(cx + fx, by, cz + oz, "spruce_planks" if abs(oz) == 2 else "oak_slab[type=top]", zone)
            aw = stripe_color if ((oz + 2) % 2 == 0) else "white_wool"
            world.set(cx - fx, by + 3, cz + oz, aw, zone)
            world.set(cx, by + 3, cz + oz, aw, zone)
            world.set(cx + fx, by + 2, cz + oz, aw, zone)
        world.set(cx - fx, by, cz - 1, "barrel[facing=up]", zone)
        world.set(cx - fx, by, cz + 1, f"chest[facing={facing}]", zone)
        world.set(cx - fx, by, cz, "crafting_table", zone)
        world.lantern(cx, by + 2, cz, soul=False, hanging=True, zone=zone)


def build_arched_stone_bridge(
    world: VoxelWorld,
    x0: int,
    z0: int,
    x1: int,
    z1: int,
    deck_y: int,
    arch_rise: int = 2,
    half_width: int = 2,
    zone: str = "03_Roads_And_Bridges",
) -> None:
    """Axis-aligned arched medieval cobblestone/stone-brick bridge with parapet & lanterns."""
    along_x = abs(x1 - x0) >= abs(z1 - z0)
    span = max(abs(x1 - x0), abs(z1 - z0), 1)
    rng = random.Random(x0 * 31 + z0 * 17 + deck_y)
    stone_mix = ["stone_bricks", "stone_bricks", "cobblestone", "mossy_stone_bricks", "andesite"]

    for i in range(span + 1):
        t = i / span
        arch_y = deck_y + int(round(arch_rise * math.sin(t * math.pi)))
        if along_x:
            cx = int(round(x0 + (x1 - x0) * t))
            cz = z0
        else:
            cx = x0
            cz = int(round(z0 + (z1 - z0) * t))

        for w in range(-half_width, half_width + 1):
            px = cx if along_x else cx + w
            pz = cz + w if along_x else cz
            block = rng.choice(stone_mix)
            world.set(px, arch_y, pz, block, zone)
            # Thick stone arch underside
            if i == 0 or i == span or abs(w) == half_width:
                world.set(px, arch_y - 1, pz, "stone_bricks", zone)
            # Clear headroom above deck
            for hy in range(1, 5):
                world.clear(px, arch_y + hy, pz)
            # Parapet walls
            if abs(w) == half_width:
                world.set(px, arch_y + 1, pz, "stone_brick_wall", zone)
                if i in (0, span, span // 2):
                    world.set(px, arch_y + 1, pz, "chiseled_stone_bricks", zone)
                    world.set(px, arch_y + 2, pz, "stone_brick_wall", zone)
                    if i == span // 2 or i in (0, span):
                        world.lantern(px, arch_y + 3, pz, soul=False, hanging=False, zone=zone)
        # Drop stone piers at abutments
        if i in (0, span):
            for w in (-half_width, half_width):
                px = cx if along_x else cx + w
                pz = cz + w if along_x else cz
                for py in range(arch_y - 7, arch_y):
                    world.set(px, py, pz, "mossy_stone_bricks" if py < arch_y - 3 else "stone_bricks", zone, overwrite=False)


def build_staircase_path(
    world: VoxelWorld,
    x0: int,
    y0: int,
    z0: int,
    x1: int,
    y1: int,
    z1: int,
    half_width: int = 2,
    zone: str = "03_Roads_And_Bridges",
    with_walls: bool = True,
) -> None:
    """Walkable stepped medieval stone path connecting any two (x, y, z) endpoints."""
    steps = max(abs(x1 - x0), abs(z1 - z0), abs(y1 - y0) * 2, 1)
    dx_total = x1 - x0
    dz_total = z1 - z0
    along_x = abs(dx_total) >= abs(dz_total)
    rng = random.Random(x0 * 73 + y0 * 19 + z0 * 41)
    palette = ["stone_bricks", "cobblestone", "andesite", "mossy_stone_bricks", "gravel"]

    for i in range(steps + 1):
        t = i / steps
        cx = int(round(x0 + dx_total * t))
        cy = int(round(y0 + (y1 - y0) * t))
        cz = int(round(z0 + dz_total * t))
        for w in range(-half_width, half_width + 1):
            px = cx if along_x else cx + w
            pz = cz + w if along_x else cz
            block = rng.choice(palette) if abs(w) < half_width else "stone_bricks"
            world.set(px, cy, pz, block, zone)
            # Support pillar downward so stairs never float awkwardly on cliffs
            for py in range(cy - 1, cy - 10, -1):
                if world.get(px, py, pz) is not None and not world.get(px, py, pz).endswith("water"):
                    break
                world.set(px, py, pz, "stone_bricks" if py > cy - 3 else "andesite", zone)
            # Clear headroom
            for hy in range(1, 5):
                world.clear(px, cy + hy, pz)
            # Optional edge curb wall + periodic lanterns
            if with_walls and abs(w) == half_width:
                world.set(px, cy + 1, pz, "cobblestone_wall", zone)
                if i % 8 == 4:
                    world.lantern(px, cy + 2, pz, soul=False, hanging=False, zone=zone)
