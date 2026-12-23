"""Modular orchestrator for the Dark Oak Woodland Grove Skygen Island (01_*.py .. 06_*.py).

Usage:
  python3.15 build_dark_oak_skygen_island.py --terrain-only
  python3.15 build_dark_oak_skygen_island.py --up-to 2
  python3.15 build_dark_oak_skygen_island.py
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

from voxel_core import (
    GEN_EAST_CENTER,
    GEN_WEST_CENTER,
    ISLAND_CX,
    ISLAND_CZ,
    ISLAND_RADIUS,
    TRUNK_EAST,
    TRUNK_HERO,
    VoxelWorld,
)

OUT_DIR = os.path.join(SCRIPT_DIR, "output")
OUT_VOXELS = os.path.join(OUT_DIR, "dark_oak_skygen_island_voxels.json.gz")
OUT_COORDS = os.path.join(OUT_DIR, "island_coordinates.md")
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
    wx, wy, wz = GEN_WEST_CENTER
    ex, ey, ez = GEN_EAST_CENTER
    md = f"""# Dark Oak Woodland Grove Skygen Island — Coordinate Map

- **Theme**: Open PvP-ready Dark Oak Woodland Clearing — spacious flat glade, staggered non-symmetrical gen pedestals, rim-hugging high-canopy gnarled dark oak trees, and compact perimeter boulders/moss/mushrooms — zero enclosing shrub walls or berry bushes
- **Scale**: `1 Blender unit = 1 Minecraft block`
- **Coordinates**: MC `(+X East, +Y Up, +Z South)` <-> Blender `(+X East, +Y North, +Z Up)`
- **Base Circle**: Diameter `20` blocks (`R = {ISLAND_RADIUS}`), center `({ISLAND_CX}, {ISLAND_CZ})`
- **Flat Underside**: Strictly `y = {min(ys)}` (matching `sculk_skygen_island`)
- **Full Bounds**: `x in [{min(xs)}..{max(xs)}]`, `y in [{min(ys)}..{max(ys)}]`, `z in [{min(zs)}..{max(zs)}]`
- **Dimensions (WxHxD)**: `{dims[0]} x {dims[1]} x {dims[2]}`
- **Total Blocks**: `{len(coords)}` | **Unique Blockstates**: `{len(payload['palette'])}`

## Gen Spots (Staggered, asymmetric low step-up pedestals with open sky & wide PvP rings)

| Spot | 1x1 Gen Block (MC) | 3x3 Pedestal Footprint (X, Z) | Socket Block (`y=1`) | Placeholder Block (`y=2`) |
| :--- | :--- | :--- | :--- | :--- |
| **SW Glade Gen (`Gen_1`)** | `({wx}, {wy}, {wz})` | `x in [{wx-1}..{wx+1}], z in [{wz-1}..{wz+1}]` | `minecraft:chiseled_stone_bricks` | `minecraft:emerald_ore` |
| **NE Clearing Gen (`Gen_2`)** | `({ex}, {ey}, {ez})` | `x in [{ex-1}..{ex+1}], z in [{ez-1}..{ez+1}]` | `minecraft:chiseled_stone_bricks` | `minecraft:emerald_ore` |

- **South Arrival Spawn**: Wide-open South meadow entry (`x in [-3..2], z in [7..9]`, spawn `(0, 2, 8)` or `(-1, 2, 8)`) facing North (`-Z`) directly into the open PvP glade.
- **Rim-Hugging Trees**: Hero Ancient Dark Oak at `{TRUNK_HERO}` (NNW outer rim), East Leaning Dark Oak at `{TRUNK_EAST}` (ENE outer rim) — both with high vaulted canopies (`y >= 6..7` underneath) for unobstructed PvP headroom.

## Section Block Counts

| Zone / Collection | Blocks |
| :--- | ---: |
{rows}
"""
    os.makedirs(OUT_DIR, exist_ok=True)
    with open(OUT_COORDS, "w", encoding="utf-8") as f:
        f.write(md)


def main() -> int:
    parser = argparse.ArgumentParser(description="Build Dark Oak Woodland Skygen Island voxel export.")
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
    print(
        f"[DARK_OAK_ISLAND] Built {len(mods)} module(s) in {time.perf_counter() - t0:.2f}s | "
        f"{len(coords)} blocks | {len(payload['palette'])} states | "
        f"bounds x=[{min(xs)}..{max(xs)}] y=[{min(ys)}..{max(ys)}] z=[{min(zs)}..{max(zs)}]"
    )
    print(f"[OUT] {OUT_VOXELS}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
