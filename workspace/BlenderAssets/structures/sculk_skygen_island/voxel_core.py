"""Core voxel engine, Sculk / Ancient City MC 1.21+ / 26.3 palette, and deterministic noise.

Coordinate convention:
- Minecraft: (+X East, +Y Up, +Z South)
- Blender:   (+X East, +Y North, +Z Up)   =>  (x, -z, y)
- Scale:     1 Blender unit = 1 Minecraft block
- Footprint: 20-block diameter circle centered at (-0.5, -0.5) => x in [-10..9], z in [-10..9]
- Top-only:  Flat bottom strictly at y = 0 (zero blocks at y < 0)
"""
from __future__ import annotations

import gzip
import json
import math
import os
from typing import Any, Dict, List, Optional, Sequence, Set, Tuple

ISLAND_CX = -0.5
ISLAND_CZ = -0.5
ISLAND_RADIUS = 10.0

GEN_WEST_CENTER = (-5, 2, 1)
GEN_EAST_CENTER = (4, 2, 1)


def _b(rgb, rough=0.80, metal=0.0, emit=0.0, alpha=1.0, shape="full", opaque=True, special=None):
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


# Palette RGB values calibrated for Blender 5.3 AgX readability (dark slates lifted to ~0.20-0.38)
BLOCK_PALETTE: Dict[str, Dict[str, Any]] = {
    # Deepslate / Ancient City Masonry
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
    "tuff": _b((0.40, 0.42, 0.40), 0.88),
    "tuff_bricks": _b((0.44, 0.46, 0.44), 0.78),
    "cyan_terracotta": _b((0.26, 0.39, 0.41), 0.80),
    "dark_prismarine": _b((0.22, 0.44, 0.41), 0.58),
    "prismarine_bricks": _b((0.29, 0.56, 0.53), 0.56),
    "gray_wool": _b((0.32, 0.34, 0.37), 0.96),
    "gray_carpet": _b((0.34, 0.36, 0.39), 0.96, shape="carpet", opaque=False),
    "cyan_carpet": _b((0.14, 0.50, 0.56), 0.94, shape="carpet", opaque=False),

    # Bone & Calcite (Ancient Fossils / Ribs)
    "bone_block": _b((0.84, 0.81, 0.72), 0.76),
    "calcite": _b((0.88, 0.86, 0.80), 0.78),

    # Sculk Family
    "sculk": _b((0.08, 0.24, 0.30), 0.54, emit=0.35, special="sculk"),
    "sculk_catalyst": _b((0.16, 0.36, 0.40), 0.48, emit=1.1, special="catalyst"),
    "sculk_vein": _b((0.09, 0.42, 0.48), 0.42, emit=0.95, shape="vein", opaque=False, special="sculk_vein"),
    "sculk_sensor": _b((0.10, 0.48, 0.56), 0.42, emit=1.8, shape="sensor", opaque=False, special="sensor"),
    "sculk_shrieker": _b((0.18, 0.42, 0.46), 0.46, emit=1.6, shape="shrieker", opaque=False, special="shrieker"),

    # Gen Spot / Conduit / Lights / Props
    "deepslate_diamond_ore": _b((0.28, 0.34, 0.40), 0.55, emit=1.6, special="diamond_ore"),
    "cyan_stained_glass": _b((0.12, 0.62, 0.72), 0.12, emit=0.35, alpha=0.58),
    "sea_lantern": _b((0.28, 0.80, 0.90), 0.24, emit=2.1),
    "soul_lantern": _b((0.36, 0.90, 0.98), 0.24, emit=5.2, shape="lantern", opaque=False),
    "soul_campfire": _b((0.32, 0.88, 0.96), 0.52, emit=5.0, shape="campfire", opaque=False),
    "cyan_candle": _b((0.20, 0.72, 0.78), 0.65, emit=2.8, shape="candle", opaque=False),
    "chain": _b((0.24, 0.27, 0.32), 0.35, metal=0.88, shape="chain", opaque=False),
    "iron_bars": _b((0.40, 0.43, 0.48), 0.35, metal=0.86, shape="pane", opaque=False),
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
    ("_candle", "candle"),
)

_EXACT_STEM_MAP = {
    "deepslate_brick": "deepslate_bricks",
    "deepslate_tile": "deepslate_tiles",
    "cobbled_deepslate": "cobbled_deepslate",
    "polished_deepslate": "polished_deepslate",
    "cracked_deepslate_brick": "cracked_deepslate_bricks",
    "cracked_deepslate_tile": "cracked_deepslate_tiles",
    "tuff_brick": "tuff_bricks",
    "tuff": "tuff",
    "dark_prismarine": "dark_prismarine",
    "prismarine_brick": "prismarine_bricks",
    "gray": "gray_wool",
    "cyan": "cyan_terracotta",
    "basalt": "basalt",
    "polished_basalt": "polished_basalt",
}

_FACING_VEC = {
    "north": (0, -1),
    "south": (0, 1),
    "east": (1, 0),
    "west": (-1, 0),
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
            if stem + "_bricks" in BLOCK_PALETTE:
                return stem + "_bricks", True
            if stem + "_wool" in BLOCK_PALETTE:
                return stem + "_wool", True
            if stem + "s" in BLOCK_PALETTE:
                return stem + "s", True
    return "deepslate", False


def get_block_meta(blockstate: str) -> Dict[str, Any]:
    base = base_block_name(blockstate)
    shape = None
    opaque = True
    for suffix, sh in _SUFFIX_SHAPES:
        if base.endswith(suffix):
            shape = sh
            opaque = False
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
        return "minecraft:cyan_stained_glass"
    best_k = "deepslate"
    best_d = 1e9
    r0, g0, b0 = rgb
    for k, m in BLOCK_PALETTE.items():
        if m["shape"] != "full" or not m["opaque"] or m["emission"] > 0.5:
            continue
        r1, g1, b1 = m["rgb"]
        d = (r0 - r1) ** 2 + (g0 - g1) ** 2 + (b0 - b1) ** 2
        if d < best_d:
            best_d = d
            best_k = k
    return f"minecraft:{best_k}"


# ---------------------------------------------------------------------------
# Deterministic Noise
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


def dist_from_center(x: float, z: float) -> float:
    return math.hypot(x - ISLAND_CX, z - ISLAND_CZ)


def in_gen_clearance(x: int, z: int, margin: int = 1) -> bool:
    """True if (x, z) lies inside either 3x3 gen pedestal plus walking margin."""
    for gx, _, gz in (GEN_WEST_CENTER, GEN_EAST_CENTER):
        if abs(x - gx) <= 1 + margin and abs(z - gz) <= 1 + margin:
            return True
    return False


# ---------------------------------------------------------------------------
# VoxelWorld
# ---------------------------------------------------------------------------

class VoxelWorld:
    def __init__(self, bounds_x=(-13, 12), bounds_y=(0, 20), bounds_z=(-13, 12)):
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

    def stair(
        self, x: int, y: int, z: int, base: str, facing: str,
        half: str = "bottom", zone: str = "01_Terrain_Crust", overwrite: bool = True
    ) -> None:
        self.set(
            x, y, z,
            format_blockstate(f"{base}_stairs", {"facing": facing, "half": half}),
            zone, overwrite=overwrite,
        )

    def slab(
        self, x: int, y: int, z: int, base: str, stype: str = "bottom",
        zone: str = "01_Terrain_Crust", overwrite: bool = True
    ) -> None:
        self.set(
            x, y, z,
            format_blockstate(f"{base}_slab", {"type": stype}),
            zone, overwrite=overwrite,
        )

    def wall(
        self, x: int, y: int, z: int, base: str, zone: str = "01_Terrain_Crust",
        overwrite: bool = True
    ) -> None:
        self.set(x, y, z, f"minecraft:{base}_wall", zone, overwrite=overwrite)

    def bone(
        self, x: int, y: int, z: int, axis: str = "y",
        zone: str = "04_Ruined_Pillars_And_Ribs", overwrite: bool = True
    ) -> None:
        self.set(x, y, z, format_blockstate("bone_block", {"axis": axis}), zone, overwrite=overwrite)

    def pillar(
        self, x: int, y: int, z: int, block: str = "polished_basalt", axis: str = "y",
        zone: str = "04_Ruined_Pillars_And_Ribs", overwrite: bool = True
    ) -> None:
        self.set(x, y, z, format_blockstate(block, {"axis": axis}), zone, overwrite=overwrite)

    def lantern(
        self, x: int, y: int, z: int, soul: bool = True, hanging: bool = False,
        zone: str = "05_Sculk_Overgrowth_And_Props", overwrite: bool = True
    ) -> None:
        name = "soul_lantern" if soul else "lantern"
        self.set(
            x, y, z,
            format_blockstate(name, {"hanging": "true" if hanging else "false"}),
            zone, overwrite=overwrite,
        )

    def chain(
        self, x: int, y0: int, y1: int, z: int,
        zone: str = "03_Ancient_City_Arch", overwrite: bool = True
    ) -> None:
        if y0 > y1:
            y0, y1 = y1, y0
        for y in range(y0, y1 + 1):
            self.set(x, y, z, "minecraft:chain[axis=y]", zone, overwrite=overwrite)

    def campfire(
        self, x: int, y: int, z: int, soul: bool = True, lit: bool = True,
        zone: str = "03_Ancient_City_Arch", overwrite: bool = True
    ) -> None:
        name = "soul_campfire" if soul else "campfire"
        self.set(
            x, y, z,
            format_blockstate(name, {"lit": "true" if lit else "false"}),
            zone, overwrite=overwrite,
        )

    def candle(
        self, x: int, y: int, z: int, color: str = "cyan", candles: int = 3,
        lit: bool = True, zone: str = "05_Sculk_Overgrowth_And_Props", overwrite: bool = True
    ) -> None:
        self.set(
            x, y, z,
            format_blockstate(
                f"{color}_candle",
                {"candles": str(max(1, min(4, candles))), "lit": "true" if lit else "false", "waterlogged": "false"},
            ),
            zone, overwrite=overwrite,
        )

    def vein_auto(
        self, x: int, y: int, z: int, zone: str = "05_Sculk_Overgrowth_And_Props",
        allowed_faces: Optional[Sequence[str]] = None, overwrite: bool = False
    ) -> bool:
        """Places a sculk_vein attached only to actually present opaque neighbor faces."""
        if not overwrite and self.get(x, y, z) is not None:
            return False
        face_offsets = {
            "down": (0, -1, 0),
            "up": (0, 1, 0),
            "north": (0, 0, -1),
            "south": (0, 0, 1),
            "west": (-1, 0, 0),
            "east": (1, 0, 0),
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
            # Allow clinging onto sculk blocks if no stone neighbor exists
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
