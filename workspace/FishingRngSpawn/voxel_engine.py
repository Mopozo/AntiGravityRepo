"""Voxel world engine, block palette metadata, 3D noise/Voronoi math, and reusable Minecraft builders."""
from __future__ import annotations

import math
import random
from typing import Any, Dict, List, Sequence, Tuple

# ---------------------------------------------------------------------------
# Comprehensive Vanilla MC 1.21+ Block Palette (visual + shape metadata)
# Keys are base block IDs without 'minecraft:' prefix or '[props]'.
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
    # Terrain / Stone
    "bedrock": _b((0.18, 0.18, 0.20), 0.95),
    "stone": _b((0.49, 0.49, 0.50), 0.88),
    "cobblestone": _b((0.46, 0.46, 0.47), 0.92),
    "mossy_cobblestone": _b((0.38, 0.46, 0.35), 0.92),
    "andesite": _b((0.53, 0.54, 0.54), 0.86),
    "polished_andesite": _b((0.56, 0.58, 0.57), 0.65),
    "diorite": _b((0.76, 0.76, 0.77), 0.82),
    "polished_diorite": _b((0.80, 0.81, 0.82), 0.58),
    "calcite": _b((0.88, 0.88, 0.86), 0.78),
    "tuff": _b((0.42, 0.43, 0.40), 0.90),
    "deepslate": _b((0.30, 0.31, 0.34), 0.88),
    "cobbled_deepslate": _b((0.28, 0.29, 0.32), 0.92),
    "polished_deepslate": _b((0.24, 0.25, 0.28), 0.65),
    "deepslate_bricks": _b((0.25, 0.26, 0.29), 0.75),
    "deepslate_tiles": _b((0.20, 0.21, 0.24), 0.72),
    "stone_bricks": _b((0.48, 0.48, 0.49), 0.80),
    "mossy_stone_bricks": _b((0.40, 0.46, 0.37), 0.82),
    "cracked_stone_bricks": _b((0.44, 0.44, 0.45), 0.88),
    "gravel": _b((0.51, 0.50, 0.49), 0.94),
    "sand": _b((0.84, 0.79, 0.60), 0.90),
    "sandstone": _b((0.82, 0.76, 0.56), 0.85),
    "clay": _b((0.61, 0.64, 0.69), 0.86),
    "dirt": _b((0.50, 0.36, 0.24), 0.95),
    "coarse_dirt": _b((0.45, 0.32, 0.21), 0.96),
    "grass_block": _b((0.37, 0.61, 0.26), 0.88),
    "moss_block": _b((0.34, 0.49, 0.19), 0.92),
    "mud": _b((0.24, 0.22, 0.23), 0.85),
    "smooth_stone": _b((0.62, 0.62, 0.63), 0.72),
    "quartz_block": _b((0.91, 0.89, 0.86), 0.45),
    "smooth_quartz": _b((0.92, 0.91, 0.88), 0.40),
    "quartz_pillar": _b((0.90, 0.88, 0.85), 0.48),

    # Prismarine & Ocean
    "prismarine": _b((0.36, 0.60, 0.56), 0.78),
    "prismarine_bricks": _b((0.32, 0.65, 0.59), 0.68),
    "dark_prismarine": _b((0.18, 0.35, 0.31), 0.70),
    "water": _b((0.11, 0.44, 0.78), 0.08, alpha=0.58, shape="water", opaque=False),
    "sea_lantern": _b((0.68, 0.93, 0.91), 0.25, emit=4.8),
    "glowstone": _b((0.97, 0.78, 0.36), 0.35, emit=4.5),
    "ochre_froglight": _b((0.98, 0.86, 0.56), 0.35, emit=4.2),
    "pearlescent_froglight": _b((0.93, 0.78, 0.92), 0.35, emit=4.2),
    "verdant_froglight": _b((0.68, 0.93, 0.70), 0.35, emit=4.2),
    "packed_ice": _b((0.55, 0.72, 0.96), 0.22),
    "blue_ice": _b((0.40, 0.64, 0.98), 0.14),
    "kelp": _b((0.25, 0.47, 0.19), 0.85, shape="flower", opaque=False),
    "seagrass": _b((0.28, 0.54, 0.22), 0.85, shape="flower", opaque=False),
    "lily_pad": _b((0.14, 0.42, 0.16), 0.65, shape="lily", opaque=False),
    "brain_coral_block": _b((0.79, 0.36, 0.60), 0.84),
    "bubble_coral_block": _b((0.65, 0.14, 0.64), 0.84),
    "fire_coral_block": _b((0.64, 0.15, 0.18), 0.84),
    "tube_coral_block": _b((0.20, 0.34, 0.82), 0.84),
    "horn_coral_block": _b((0.85, 0.78, 0.25), 0.84),

    # Woods
    "oak_log": _b((0.42, 0.33, 0.20), 0.90),
    "spruce_log": _b((0.25, 0.17, 0.10), 0.90),
    "dark_oak_log": _b((0.22, 0.16, 0.10), 0.90),
    "stripped_dark_oak_log": _b((0.29, 0.22, 0.15), 0.82),
    "stripped_spruce_log": _b((0.42, 0.30, 0.18), 0.82),
    "birch_log": _b((0.84, 0.83, 0.80), 0.82),
    "stripped_birch_log": _b((0.77, 0.69, 0.48), 0.80),
    "oak_planks": _b((0.64, 0.52, 0.31), 0.78),
    "spruce_planks": _b((0.45, 0.33, 0.19), 0.78),
    "dark_oak_planks": _b((0.28, 0.18, 0.10), 0.78),
    "birch_planks": _b((0.76, 0.70, 0.49), 0.76),
    "crimson_planks": _b((0.45, 0.20, 0.32), 0.78),
    "mangrove_planks": _b((0.46, 0.21, 0.19), 0.78),
    "warped_planks": _b((0.18, 0.45, 0.44), 0.78),
    "cherry_planks": _b((0.88, 0.68, 0.66), 0.76),

    # Concretes / Terracotta / Wool / Gems
    "white_concrete": _b((0.85, 0.86, 0.87), 0.70),
    "light_gray_concrete": _b((0.52, 0.52, 0.50), 0.72),
    "gray_concrete": _b((0.22, 0.24, 0.26), 0.74),
    "black_concrete": _b((0.06, 0.06, 0.08), 0.74),
    "blue_concrete": _b((0.17, 0.18, 0.56), 0.68),
    "light_blue_concrete": _b((0.16, 0.54, 0.78), 0.68),
    "cyan_concrete": _b((0.09, 0.47, 0.53), 0.68),
    "purple_concrete": _b((0.39, 0.12, 0.61), 0.68),
    "magenta_concrete": _b((0.66, 0.19, 0.62), 0.68),
    "pink_concrete": _b((0.84, 0.40, 0.56), 0.68),
    "red_concrete": _b((0.56, 0.13, 0.13), 0.70),
    "orange_concrete": _b((0.88, 0.38, 0.04), 0.70),
    "yellow_concrete": _b((0.94, 0.69, 0.09), 0.70),
    "lime_concrete": _b((0.37, 0.67, 0.10), 0.70),
    "green_concrete": _b((0.29, 0.36, 0.14), 0.72),

    "blue_terracotta": _b((0.28, 0.24, 0.36), 0.84),
    "cyan_terracotta": _b((0.34, 0.36, 0.36), 0.84),
    "pink_terracotta": _b((0.64, 0.31, 0.31), 0.84),
    "red_terracotta": _b((0.56, 0.24, 0.18), 0.84),
    "crimson_hyphae": _b((0.36, 0.10, 0.18), 0.84),
    "nether_wart_block": _b((0.46, 0.08, 0.10), 0.86),
    "warped_wart_block": _b((0.09, 0.48, 0.47), 0.84),
    "red_nether_bricks": _b((0.28, 0.03, 0.04), 0.82),
    "blackstone": _b((0.15, 0.13, 0.17), 0.88),
    "polished_blackstone": _b((0.18, 0.16, 0.20), 0.65),
    "obsidian": _b((0.09, 0.07, 0.14), 0.42),
    "crying_obsidian": _b((0.26, 0.10, 0.48), 0.38, emit=2.6),
    "amethyst_block": _b((0.52, 0.32, 0.76), 0.28, emit=1.1),
    "lapis_block": _b((0.12, 0.26, 0.62), 0.42),
    "emerald_block": _b((0.18, 0.80, 0.35), 0.28, metal=0.25),
    "diamond_block": _b((0.35, 0.88, 0.86), 0.20, metal=0.45),
    "gold_block": _b((0.96, 0.78, 0.18), 0.22, metal=0.92),
    "iron_block": _b((0.86, 0.86, 0.87), 0.28, metal=0.88),
    "copper_block": _b((0.76, 0.42, 0.31), 0.32, metal=0.85),
    "oxidized_copper": _b((0.32, 0.64, 0.52), 0.52, metal=0.45),

    # Wool
    "white_wool": _b((0.92, 0.92, 0.92), 0.95),
    "pink_wool": _b((0.94, 0.55, 0.67), 0.95),
    "lime_wool": _b((0.44, 0.73, 0.10), 0.95),
    "red_wool": _b((0.63, 0.15, 0.14), 0.95),
    "blue_wool": _b((0.20, 0.22, 0.62), 0.95),
    "cyan_wool": _b((0.08, 0.54, 0.57), 0.95),
    "yellow_wool": _b((0.96, 0.77, 0.16), 0.95),
    "purple_wool": _b((0.47, 0.16, 0.68), 0.95),
    "magenta_wool": _b((0.74, 0.26, 0.70), 0.95),
    "orange_wool": _b((0.94, 0.46, 0.08), 0.95),

    # Leaves (vibrant fantasy reference palettes)
    "cherry_leaves": _b((0.88, 0.56, 0.69), 0.84),
    "pink_glazed_terracotta": _b((0.85, 0.42, 0.62), 0.68),
    "azalea_leaves": _b((0.35, 0.50, 0.18), 0.86),
    "flowering_azalea_leaves": _b((0.48, 0.42, 0.36), 0.86),
    "oak_leaves": _b((0.25, 0.47, 0.14), 0.88),
    "spruce_leaves": _b((0.18, 0.32, 0.20), 0.88),
    "birch_leaves": _b((0.48, 0.56, 0.22), 0.88),

    # Functional / Props / Details
    "barrel": _b((0.52, 0.39, 0.23), 0.82),
    "chest": _b((0.62, 0.42, 0.16), 0.72, shape="chest", opaque=False),
    "crafting_table": _b((0.56, 0.39, 0.22), 0.80),
    "smithing_table": _b((0.26, 0.22, 0.26), 0.74),
    "anvil": _b((0.24, 0.24, 0.26), 0.42, metal=0.80, shape="anvil", opaque=False),
    "bookshelf": _b((0.58, 0.44, 0.27), 0.84),
    "lectern": _b((0.64, 0.48, 0.28), 0.78, shape="lectern", opaque=False),
    "enchanting_table": _b((0.22, 0.16, 0.36), 0.45, emit=0.8, shape="slab_bottom", opaque=False),
    "lodestone": _b((0.55, 0.56, 0.58), 0.45, metal=0.6),
    "respawn_anchor": _b((0.28, 0.12, 0.42), 0.40, emit=2.2),
    "beacon": _b((0.55, 0.92, 0.90), 0.15, emit=5.5, opaque=False),
    "ender_chest": _b((0.12, 0.22, 0.22), 0.40, emit=1.0, shape="chest", opaque=False),
    "hay_block": _b((0.72, 0.60, 0.18), 0.92),
    "glass": _b((0.78, 0.89, 0.94), 0.08, alpha=0.35, opaque=False),
    "light_blue_stained_glass": _b((0.40, 0.70, 0.88), 0.08, alpha=0.45, opaque=False),
    "cyan_stained_glass": _b((0.22, 0.62, 0.70), 0.08, alpha=0.48, opaque=False),
    "purple_stained_glass": _b((0.50, 0.24, 0.74), 0.08, alpha=0.52, opaque=False),
    "magenta_stained_glass": _b((0.74, 0.30, 0.74), 0.08, alpha=0.50, opaque=False),
    "white_stained_glass": _b((0.92, 0.94, 0.96), 0.08, alpha=0.40, opaque=False),
    "light_blue_stained_glass_pane": _b((0.40, 0.70, 0.88), 0.08, alpha=0.45, shape="pane", opaque=False),
    "purple_stained_glass_pane": _b((0.50, 0.24, 0.74), 0.08, alpha=0.52, shape="pane", opaque=False),
    "cyan_stained_glass_pane": _b((0.22, 0.62, 0.70), 0.08, alpha=0.48, shape="pane", opaque=False),
    "iron_bars": _b((0.45, 0.46, 0.48), 0.35, metal=0.85, shape="pane", opaque=False),
    "lantern": _b((0.98, 0.72, 0.28), 0.30, emit=5.5, shape="lantern", opaque=False),
    "soul_lantern": _b((0.36, 0.88, 0.96), 0.28, emit=5.8, shape="lantern", opaque=False),
    "end_rod": _b((0.92, 0.90, 0.86), 0.30, emit=3.8, shape="fence", opaque=False),
    "chain": _b((0.20, 0.22, 0.25), 0.35, metal=0.85, shape="fence", opaque=False),
    "pink_tulip": _b((0.92, 0.56, 0.70), 0.75, shape="flower", opaque=False),
    "blue_orchid": _b((0.26, 0.72, 0.92), 0.75, shape="flower", opaque=False),
    "poppy": _b((0.86, 0.18, 0.18), 0.75, shape="flower", opaque=False),
    "dandelion": _b((0.95, 0.84, 0.18), 0.75, shape="flower", opaque=False),
    "short_grass": _b((0.34, 0.56, 0.22), 0.88, shape="flower", opaque=False),
    "pitcher_plant": _b((0.48, 0.68, 0.72), 0.75, shape="flower", opaque=False),
}

# Shape overrides by suffix
_SUFFIX_SHAPES = (
    ("_stairs", "stair"),
    ("_slab", "slab"),
    ("_fence", "fence"),
    ("_wall", "wall"),
    ("_trapdoor", "trapdoor"),
    ("_carpet", "carpet"),
    ("_pane", "pane"),
    ("_door", "pane"),
)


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
            if stem in BLOCK_PALETTE:
                return stem
            if stem + "_planks" in BLOCK_PALETTE:
                return stem + "_planks"
            if stem + "_block" in BLOCK_PALETTE:
                return stem + "_block"
            if stem + "s" in BLOCK_PALETTE:
                return stem + "s"
            if stem == "stone_brick":
                return "stone_bricks"
            if stem == "mossy_stone_brick":
                return "mossy_stone_bricks"
            if stem == "deepslate_tile":
                return "deepslate_tiles"
            if stem == "deepslate_brick":
                return "deepslate_bricks"
            if stem == "red_nether_brick":
                return "red_nether_bricks"
            if stem == "prismarine_brick":
                return "prismarine_bricks"
            if stem == "cobbled_deepslate":
                return "cobbled_deepslate"
    return "stone"


def get_block_meta(blockstate: str) -> Dict[str, Any]:
    base = base_block_name(blockstate)
    shape = None
    opaque = True
    for suffix, sname in _SUFFIX_SHAPES:
        if base.endswith(suffix):
            shape = sname
            opaque = False
            break
    mat_key = _find_material_base(base)
    base_meta = BLOCK_PALETTE.get(mat_key, BLOCK_PALETTE["stone"])
    if shape is None:
        shape = base_meta["shape"]
        opaque = base_meta["opaque"]
    return {
        "rgb": base_meta["rgb"],
        "roughness": base_meta["roughness"],
        "metallic": base_meta["metallic"],
        "emission": base_meta["emission"],
        "alpha": base_meta["alpha"],
        "shape": shape,
        "opaque": opaque,
        "mat_key": mat_key,
    }


def closest_mc_block(rgb: Tuple[float, float, float], alpha: float = 1.0) -> str:
    """Map an arbitrary sRGB color (0..1) to the closest vanilla solid MC block."""
    r, g, b = rgb[0], rgb[1], rgb[2]
    if alpha < 0.7:
        if b > r and b > g:
            return "minecraft:light_blue_stained_glass"
        if r > g and b > g:
            return "minecraft:purple_stained_glass"
        return "minecraft:white_stained_glass"
    best_name = "stone"
    best_dist = 1e9
    for name, meta in BLOCK_PALETTE.items():
        if not meta["opaque"] or meta["shape"] != "full":
            continue
        cr, cg, cb = meta["rgb"]
        dr, dg, db = r - cr, g - cg, b - cb
        # Weighted perceptual distance
        d = 0.30 * dr * dr + 0.59 * dg * dg + 0.11 * db * db
        if d < best_dist:
            best_dist = d
            best_name = name
    return f"minecraft:{best_name}"


# ---------------------------------------------------------------------------
# Fast Deterministic Noise & 3D Voronoi
# ---------------------------------------------------------------------------

def _hash2(ix: int, iz: int, seed: int) -> float:
    n = (ix * 374761393 + iz * 668265263 + seed * 2147483647) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    n = n ^ (n >> 16)
    return n / 4294967295.0


def _hash3(ix: int, iy: int, iz: int, seed: int) -> float:
    n = (ix * 374761393 + iy * 668265263 + iz * 2147483647 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    n = n ^ (n >> 16)
    return n / 4294967295.0


def _smooth(t: float) -> float:
    return t * t * (3.0 - 2.0 * t)


def value_noise_2d(x: float, z: float, seed: int = 1) -> float:
    ix = math.floor(x)
    iz = math.floor(z)
    fx = _smooth(x - ix)
    fz = _smooth(z - iz)
    v00 = _hash2(ix, iz, seed)
    v10 = _hash2(ix + 1, iz, seed)
    v01 = _hash2(ix, iz + 1, seed)
    v11 = _hash2(ix + 1, iz + 1, seed)
    vx0 = v00 + (v10 - v00) * fx
    vx1 = v01 + (v11 - v01) * fx
    return vx0 + (vx1 - vx0) * fz


def fbm_2d(x: float, z: float, octaves: int = 3, seed: int = 1) -> float:
    total = 0.0
    amp = 0.5
    freq = 1.0
    norm = 0.0
    for o in range(octaves):
        total += value_noise_2d(x * freq, z * freq, seed + o * 17) * amp
        norm += amp
        amp *= 0.5
        freq *= 2.03
    return total / norm


def value_noise_3d(x: float, y: float, z: float, seed: int = 1) -> float:
    ix = math.floor(x)
    iy = math.floor(y)
    iz = math.floor(z)
    fx = _smooth(x - ix)
    fy = _smooth(y - iy)
    fz = _smooth(z - iz)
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
    total = 0.0
    amp = 0.5
    freq = 1.0
    norm = 0.0
    for o in range(octaves):
        total += value_noise_3d(x * freq, y * freq, z * freq, seed + o * 31) * amp
        norm += amp
        amp *= 0.5
        freq *= 2.02
    return total / norm


def voronoi_3d(x: float, y: float, z: float, seed: int = 7) -> Tuple[float, float, float]:
    """Return (f1, f2, cell_hash) for crisp cellular Minecraft orb sculpting."""
    ix = math.floor(x)
    iy = math.floor(y)
    iz = math.floor(z)
    f1 = 1e9
    f2 = 1e9
    ch = 0.0
    for dx in (-1, 0, 1):
        cx = ix + dx
        for dy in (-1, 0, 1):
            cy = iy + dy
            for dz in (-1, 0, 1):
                cz = iz + dz
                px = cx + _hash3(cx, cy, cz, seed)
                py = cy + _hash3(cx, cy, cz, seed + 13)
                pz = cz + _hash3(cx, cy, cz, seed + 29)
                d2 = (px - x) ** 2 + (py - y) ** 2 + (pz - z) ** 2
                if d2 < f1:
                    f2 = f1
                    f1 = d2
                    ch = _hash3(cx, cy, cz, seed + 53)
                elif d2 < f2:
                    f2 = d2
    return math.sqrt(f1), math.sqrt(f2), ch


def grad_pick(palette: Sequence[str], val: float) -> str:
    idx = int(max(0.0, min(0.9999, val)) * len(palette))
    return palette[idx]


# ---------------------------------------------------------------------------
# VoxelWorld
# ---------------------------------------------------------------------------

def _mc(block: str) -> str:
    return block if ":" in block else f"minecraft:{block}"


class VoxelWorld:
    def __init__(self, bounds_x=(-62, 61), bounds_y=(0, 71), bounds_z=(-62, 61)):
        self.bounds_x = bounds_x
        self.bounds_y = bounds_y
        self.bounds_z = bounds_z
        # (x, y, z) -> (blockstate, zone_name)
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

    def get(self, x: int, y: int, z: int) -> str | None:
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
        for y in range(y0, y1 + 1):
            for z in range(z0, z1 + 1):
                for x in range(x0, x1 + 1):
                    self.set(x, y, z, block, zone, overwrite=overwrite)

    def cylinder(self, cx: int, y0: int, y1: int, cz: int, r: float, block: str, zone: str, hollow: bool = False) -> None:
        ir = int(math.ceil(r))
        r2 = r * r
        inner2 = max(0.0, (r - 1.0) ** 2)
        for y in range(y0, y1 + 1):
            for dz in range(-ir, ir + 1):
                for dx in range(-ir, ir + 1):
                    d2 = dx * dx + dz * dz
                    if d2 <= r2 and (not hollow or d2 >= inner2):
                        self.set(cx + dx, y, cz + dz, block, zone)

    def stair(self, x: int, y: int, z: int, base: str, facing: str, half: str = "bottom", zone: str = "02_Central_Spawn_Plaza") -> None:
        self.set(x, y, z, f"{base}_stairs[facing={facing},half={half}]", zone)

    def slab(self, x: int, y: int, z: int, base: str, stype: str = "bottom", zone: str = "02_Central_Spawn_Plaza") -> None:
        self.set(x, y, z, f"{base}_slab[type={stype}]", zone)

    def log(self, x: int, y: int, z: int, wood: str, axis: str = "y", zone: str = "04_Shop_District") -> None:
        self.set(x, y, z, f"{wood}_log[axis={axis}]", zone)

    def lantern(self, x: int, y: int, z: int, soul: bool = True, hanging: bool = False, zone: str = "08_Trees_And_Decor") -> None:
        name = "soul_lantern" if soul else "lantern"
        self.set(x, y, z, f"{name}[hanging={'true' if hanging else 'false'}]", zone)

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
# Reusable Architectural & Organic Builders
# ---------------------------------------------------------------------------

TREE_STYLES: Dict[str, List[str]] = {
    # Vibrant palettes directly matching Screenshot 2026-04-05 015905.png
    "cherry": ["cherry_leaves", "cherry_leaves", "pink_wool", "pink_concrete"],
    "teal": ["warped_wart_block", "warped_wart_block", "cyan_wool", "oxidized_copper"],
    "amber": ["birch_leaves", "yellow_concrete", "oak_leaves", "birch_leaves"],
    "crimson": ["nether_wart_block", "red_wool", "red_concrete", "nether_wart_block"],
    "amethyst": ["magenta_wool", "purple_wool", "magenta_concrete", "purple_concrete"],
}


def build_fantasy_tree(
    world: VoxelWorld,
    bx: int,
    by: int,
    bz: int,
    style: str = "cherry",
    scale: float = 1.0,
    seed: int = 1,
    zone: str = "08_Trees_And_Decor",
) -> None:
    rng = random.Random(seed)
    leaf_palette = TREE_STYLES.get(style, TREE_STYLES["cherry"])
    height = max(5, int(round(8.5 * scale + rng.uniform(-1.0, 2.0))))
    lean_x = rng.uniform(-1.8, 1.8) * scale
    lean_z = rng.uniform(-1.8, 1.8) * scale

    # Organic root buttresses (birch_log + diorite accents like Screenshot 2026-04-05)
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        if rng.random() < 0.78:
            world.set(bx + dx, by, bz + dz, "birch_log[axis=y]" if rng.random() < 0.65 else "diorite", zone)
            if rng.random() < 0.45:
                world.set(bx + dx, by + 1, bz + dz, "stripped_birch_log[axis=y]", zone)

    # Gently curved trunk
    pts = []
    for h in range(height):
        t = h / max(1, height - 1)
        curve = t * t
        tx = int(round(bx + lean_x * curve + math.sin(t * math.pi * 1.4 + seed) * 0.45 * scale))
        tz = int(round(bz + lean_z * curve + math.cos(t * math.pi * 1.2 + seed) * 0.45 * scale))
        ty = by + h
        pts.append((tx, ty, tz))
        world.set(tx, ty, tz, "birch_log[axis=y]" if h % 3 != 2 else "stripped_birch_log[axis=y]", zone)
        if h < 2 and scale >= 1.1:
            world.set(tx + 1, ty, tz, "birch_log[axis=y]", zone, overwrite=False)

    # 3-5 angled branches + multi-layer leaf cloud clusters
    n_branches = rng.randint(3, 5)
    canopy_centers: List[Tuple[int, int, int, float]] = [(pts[-1][0], pts[-1][1] + 1, pts[-1][2], 2.7 * scale)]
    for i in range(n_branches):
        start_idx = max(int(height * 0.48), height - 1 - rng.randint(0, max(1, int(height * 0.42))))
        sx, sy, sz = pts[start_idx]
        ang = (i / n_branches) * math.tau + rng.uniform(-0.35, 0.35)
        blen = rng.uniform(2.6, 4.4) * scale
        ex = int(round(sx + math.cos(ang) * blen))
        ey = int(round(sy + rng.uniform(1.4, 3.0) * scale))
        ez = int(round(sz + math.sin(ang) * blen))
        world.line(sx, sy, sz, ex, ey, ez, "stripped_birch_log[axis=y]", zone)
        canopy_centers.append((ex, ey, ez, rng.uniform(2.1, 3.0) * scale))

    for cx, cy, cz, rad in canopy_centers:
        ir = int(math.ceil(rad + 0.5))
        for dy in range(-ir + 1, ir + 1):
            for dz in range(-ir, ir + 1):
                for dx in range(-ir, ir + 1):
                    # Slightly flattened organic cloud shape
                    d = math.sqrt((dx / rad) ** 2 + (dy / (rad * 0.72)) ** 2 + (dz / rad) ** 2)
                    n = value_noise_3d((cx + dx) * 0.55, (cy + dy) * 0.55, (cz + dz) * 0.55, seed + 91)
                    if d < 0.78 + n * 0.42:
                        # Leave airy gaps around outer shell for realistic MC foliage
                        if d > 0.85 and rng.random() < 0.34:
                            continue
                        block = grad_pick(leaf_palette, (dy + ir) / (2.0 * ir) * 0.65 + n * 0.35)
                        world.set(cx + dx, cy + dy, cz + dz, block, zone, overwrite=False)
                        # Occasional hanging blossom/vine tip
                        if dy < 0 and d > 0.70 and rng.random() < 0.14:
                            world.set(cx + dx, cy + dy - 1, cz + dz, leaf_palette[0], zone, overwrite=False)


def build_lamp_post(world: VoxelWorld, x: int, y: int, z: int, facing: str = "north", soul: bool = True, zone: str = "08_Trees_And_Decor") -> None:
    """Diorite & birch soul-lantern lamp post matching Screenshot 2026-12-22 015323.png."""
    dx, dz = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}[facing]
    world.set(x, y, z, "diorite_wall", zone)
    world.set(x, y + 1, z, "birch_fence", zone)
    world.set(x, y + 2, z, "birch_fence", zone)
    world.set(x, y + 3, z, "birch_fence", zone)
    world.set(x, y + 4, z, "smooth_quartz_slab[type=bottom]", zone)
    world.set(x + dx, y + 4, z + dz, "smooth_quartz_slab[type=bottom]", zone)
    world.lantern(x + dx, y + 3, z + dz, soul=soul, hanging=True, zone=zone)


def build_arch_bridge(
    world: VoxelWorld,
    x0: int,
    z0: int,
    x1: int,
    z1: int,
    base_y: int,
    width: int = 5,
    arch_h: int = 2,
    style: str = "stone",
    zone: str = "02_Central_Spawn_Plaza",
) -> None:
    dx_total = x1 - x0
    dz_total = z1 - z0
    length = max(abs(dx_total), abs(dz_total))
    if length == 0:
        return
    along_x = abs(dx_total) >= abs(dz_total)
    half_w = width // 2

    for i in range(length + 1):
        t = i / length
        x = int(round(x0 + dx_total * t))
        z = int(round(z0 + dz_total * t))
        # Smooth walkable sine arch
        arch_y = base_y + int(round(math.sin(t * math.pi) * arch_h))
        # Support piers into seabed
        if i % 5 == 0 and 0 < i < length:
            for side in (-half_w, half_w):
                px = x if along_x else x + side
                pz = z + side if along_x else z
                for py in range(4, arch_y + 1):
                    world.set(px, py, pz, "deepslate_bricks" if style == "stone" else "dark_oak_log[axis=y]", zone)

        for side in range(-half_w, half_w + 1):
            px = x if along_x else x + side
            pz = z + side if along_x else z
            if abs(side) == half_w:
                edge_block = "stone_bricks" if style == "stone" else "dark_oak_planks"
                rail_block = "stone_brick_wall" if style == "stone" else "spruce_fence"
                world.set(px, arch_y, pz, edge_block, zone)
                world.set(px, arch_y + 1, pz, rail_block, zone)
                if i % 4 == 0:
                    world.lantern(px, arch_y + 2, pz, soul=True, hanging=False, zone=zone)
            else:
                deck = (
                    "polished_andesite" if (style == "stone" and (i + side) % 2 == 0)
                    else ("stone_bricks" if style == "stone" else ("spruce_planks" if (i + side) % 3 else "oak_planks"))
                )
                world.set(px, arch_y, pz, deck, zone)
                # Clear walking headroom above deck
                for cy in range(arch_y + 1, arch_y + 5):
                    world.clear(px, cy, pz)


def build_voronoi_orb(
    world: VoxelWorld,
    cx: int,
    cy: int,
    cz: int,
    radius: float,
    theme: str = "abyssal",
    seed: int = 11,
    zone: str = "06_RNG_Orbs_And_Pools",
) -> None:
    """Sculpt one of the 3 signature Voronoi/FBM orbs matching Random reference screenshots."""
    ir = int(math.ceil(radius + 2.5))
    for dy in range(-ir, ir + 1):
        for dz in range(-ir, ir + 1):
            for dx in range(-ir, ir + 1):
                dist = math.sqrt(dx * dx + dy * dy + dz * dz)
                if dist > radius + 2.2:
                    continue
                nx = dx / radius
                ny = dy / radius
                nz = dz / radius

                if theme == "abyssal":
                    # Screenshot 2026-12-22 015501.png: swirling deep-blue/purple/prismarine/ice ridges
                    wx = fbm_3d(nx * 1.4, ny * 1.4, nz * 1.4, 2, seed) * 0.55
                    wz = fbm_3d(nx * 1.4 + 3.1, ny * 1.4 - 2.0, nz * 1.4, 2, seed + 5) * 0.55
                    f1, f2, _ = voronoi_3d((nx + wx) * 2.1, ny * 2.1, (nz + wz) * 2.1, seed)
                    ridge = f2 - f1
                    swirl = fbm_3d((nx + wx) * 2.6, ny * 2.2, (nz + wz) * 2.6, 3, seed + 19)
                    surf_r = radius * (0.86 + ridge * 0.24 + (swirl - 0.5) * 0.16)
                    if dist <= surf_r and dist >= surf_r - 2.6:
                        if ridge > 0.42:
                            block = "packed_ice" if swirl > 0.55 else "prismarine_bricks"
                        elif swirl > 0.68:
                            block = "sea_lantern" if (dx + dy + dz) % 5 == 0 else "blue_ice"
                        elif swirl < 0.32:
                            block = "purple_concrete" if (dx + dz) % 2 == 0 else "blue_terracotta"
                        elif f1 > 0.52:
                            block = "dark_prismarine"
                        else:
                            block = "blue_concrete" if (dx * 3 + dy + dz) % 3 else "lapis_block"
                        world.set(cx + dx, cy + dy, cz + dz, block, zone)

                elif theme == "coral":
                    # Screenshot 2026-12-22 015422.png: dramatic red/pink/white cellular crater ridges
                    f1, f2, _ = voronoi_3d(nx * 2.75, ny * 2.75, nz * 2.75, seed)
                    ridge = f2 - f1
                    # Crisp protruding walls between sunken cellular cavities
                    cell_bump = max(0.0, 0.32 - ridge) * 1.05
                    cavity = max(0.0, f1 - 0.22) * 0.42
                    surf_r = radius * (0.94 + cell_bump - cavity)
                    if dist <= surf_r and dist >= surf_r - 2.4:
                        if ridge < 0.085:
                            block = "white_concrete" if (dx + dy + dz) % 3 else "calcite"
                        elif ridge < 0.18:
                            block = "pink_wool" if (dx + dy) % 2 == 0 else "pink_concrete"
                        elif ridge < 0.27:
                            block = "brain_coral_block" if (dz + dy) % 2 == 0 else "pink_terracotta"
                        else:
                            block = "red_nether_bricks" if f1 > 0.48 else "nether_wart_block"
                        world.set(cx + dx, cy + dy, cz + dz, block, zone)

                elif theme == "void":
                    # Screenshot 2026-12-22 015445.png: hollowed blackstone/obsidian cracked open
                    # revealing glowing amethyst/purple + lime moss/concrete core
                    f1, f2, ch = voronoi_3d(nx * 2.45, ny * 2.45, nz * 2.45, seed)
                    n = fbm_3d(nx * 2.6, ny * 2.6, nz * 2.6, 2, seed + 31)
                    ridge = f2 - f1
                    outer_r = radius * (0.86 + n * 0.28 + max(0.0, 0.26 - ridge) * 0.55)
                    # Carve bold openings on the outer dark shell
                    is_crack = (ridge > 0.24 and n > 0.46) or (f1 < 0.26 and ch > 0.42)
                    if dist <= outer_r and dist >= radius * 0.58 and not is_crack:
                        if dist < radius * 0.72:
                            block = "crying_obsidian" if n > 0.58 else "amethyst_block"
                        elif (dx + dy + dz) % 4 == 0:
                            block = "obsidian"
                        else:
                            block = "blackstone" if n > 0.42 else "deepslate_tiles"
                        world.set(cx + dx, cy + dy, cz + dz, block, zone)
                    elif dist <= radius * 0.62 and dist >= radius * 0.28:
                        # Vibrant amethyst ring wrapping glowing lime inner core
                        if dist > radius * 0.47:
                            block = "amethyst_block" if (dx + dy) % 2 == 0 else "purple_concrete"
                            if n > 0.66:
                                block = "crying_obsidian"
                        else:
                            block = "lime_concrete" if n > 0.50 else ("moss_block" if n > 0.32 else "lime_wool")
                            if (dx * dy + dz) % 11 == 0:
                                block = "sea_lantern"
                        world.set(cx + dx, cy + dy, cz + dz, block, zone)
