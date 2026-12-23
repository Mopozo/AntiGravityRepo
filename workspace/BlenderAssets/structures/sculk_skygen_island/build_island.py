"""Master generator for the Sculk Ancient City Skygen Island Top (20-block diameter circle, 2 gen spots).

Usage:
  python3.15 workspace/BlenderAssets/structures/sculk_skygen_island/build_island.py --terrain-only
  python3.15 workspace/BlenderAssets/structures/sculk_skygen_island/build_island.py
"""
from __future__ import annotations

import argparse
import importlib
import os
import sys
import time

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from voxel_core import (
    GEN_EAST_CENTER,
    GEN_WEST_CENTER,
    ISLAND_CX,
    ISLAND_CZ,
    ISLAND_RADIUS,
    VoxelWorld,
)

OUT_DIR = os.path.join(SCRIPT_DIR, "output")
OUT_VOXELS = os.path.join(OUT_DIR, "sculk_skygen_voxels.json.gz")
OUT_COORDS = os.path.join(OUT_DIR, "island_coordinates.md")

MODULES_ALL = [
    "01_terrain_crust",
    "02_gen_pedestals",
    "03_ancient_arch",
    "04_pillars_and_ribs",
    "05_sculk_overgrowth",
]


def _write_coordinates_md(world: VoxelWorld, payload: dict) -> None:
    coords = list(world.cells.keys())
    xs = [c[0] for c in coords]
    ys = [c[1] for c in coords]
    zs = [c[2] for c in coords]
    dims = (max(xs) - min(xs) + 1, max(ys) - min(ys) + 1, max(zs) - min(zs) + 1)

    zone_lines = []
    for zname in sorted(payload["zones"].keys()):
        zone_lines.append(f"| `{zname}` | {len(payload['zones'][zname])} |")

    md = f"""# Sculk Skygen Island — Coordinate Map

- **Theme**: Ancient City Ruin & Sculk Overgrowth (top-only flat-bottom crust)
- **Scale**: `1 Blender unit = 1 Minecraft block`
- **Coordinates**: MC `(+X East, +Y Up, +Z South)` ↔ Blender `(+X East, +Y North, +Z Up)`
- **Base Circle**: Diameter `20` blocks (`R = {ISLAND_RADIUS}`), center `({ISLAND_CX}, {ISLAND_CZ})` → `x ∈ [-10..9]`, `z ∈ [-10..9]`
- **Flat Underside**: Strictly `y = {min(ys)}` (zero blocks below `y = 0`)
- **Full Bounds (incl. buttresses & arches)**: `x ∈ [{min(xs)}..{max(xs)}]`, `y ∈ [{min(ys)}..{max(ys)}]`, `z ∈ [{min(zs)}..{max(zs)}]`
- **Dimensions (W×H×D)**: `{dims[0]} × {dims[1]} × {dims[2]}`
- **Total Blocks**: `{len(coords)}` | **Unique Blockstates**: `{len(payload['palette'])}`

## Gen Spots (Symmetric 3×3 Framed Pedestals)

| Spot | 1×1 Gen Block (MC) | 3×3 Pedestal Footprint (X, Z) | Socket Block (`y=1`) | Placeholder Block (`y=2`) |
| :--- | :--- | :--- | :--- | :--- |
| **West Gen (`Gen_1`)** | `({GEN_WEST_CENTER[0]}, {GEN_WEST_CENTER[1]}, {GEN_WEST_CENTER[2]})` | `x ∈ [-6..-4], z ∈ [0..2]` | `minecraft:reinforced_deepslate` | `minecraft:deepslate_diamond_ore` |
| **East Gen (`Gen_2`)** | `({GEN_EAST_CENTER[0]}, {GEN_EAST_CENTER[1]}, {GEN_EAST_CENTER[2]})` | `x ∈ [3..5], z ∈ [0..2]` | `minecraft:reinforced_deepslate` | `minecraft:deepslate_diamond_ore` |

- **South Arrival Spawn**: `(0, 2, 8)` or `(-1, 2, 8)` facing North (`-Z`) toward the glowing conduit, both gen pedestals, and the broken Ancient City portal arch.
- **Central Promenade**: 6 blocks wide (`x ∈ [-3..2]`) between the two 3×3 pedestals.

## Section Block Counts

| Zone / Collection | Blocks |
| :--- | ---: |
{chr(10).join(zone_lines)}
"""
    os.makedirs(OUT_DIR, exist_ok=True)
    with open(OUT_COORDS, "w", encoding="utf-8") as f:
        f.write(md)


def build_island(terrain_only: bool = False) -> dict:
    t0 = time.perf_counter()
    world = VoxelWorld(bounds_x=(-13, 12), bounds_y=(0, 20), bounds_z=(-13, 12))

    selected = [MODULES_ALL[0]] if terrain_only else [
        m for m in MODULES_ALL
        if os.path.isfile(os.path.join(SCRIPT_DIR, f"{m}.py"))
    ]

    for mod_name in selected:
        mod = importlib.import_module(mod_name)
        importlib.reload(mod)
        mod.build(world)

    payload = world.save_json_gz(OUT_VOXELS)
    coords = list(world.cells.keys())
    xs = [c[0] for c in coords]
    ys = [c[1] for c in coords]
    zs = [c[2] for c in coords]

    if not terrain_only:
        _write_coordinates_md(world, payload)

    elapsed = time.perf_counter() - t0
    print(
        f"[SCULK_ISLAND] Built {len(selected)} modules in {elapsed:.2f}s | "
        f"{len(coords)} blocks | {len(payload['palette'])} states | "
        f"bounds x=[{min(xs)}..{max(xs)}] y=[{min(ys)}..{max(ys)}] z=[{min(zs)}..{max(zs)}]"
    )
    print(f"[OUT] {OUT_VOXELS}")
    return payload


def main() -> int:
    parser = argparse.ArgumentParser(description="Build Sculk Skygen Island voxel export.")
    parser.add_argument("--terrain-only", action="store_true", help="Run only 01_terrain_crust.py")
    args = parser.parse_args()
    build_island(terrain_only=args.terrain_only)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
