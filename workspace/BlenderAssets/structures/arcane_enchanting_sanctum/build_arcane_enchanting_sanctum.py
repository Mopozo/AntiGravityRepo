"""Modular orchestrator for arcane_enchanting_sanctum (discovers 01_*.py .. 06_*.py).

Usage:
  python3.15 build_arcane_enchanting_sanctum.py --terrain-only
  python3.15 build_arcane_enchanting_sanctum.py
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
OUT_VOXELS = os.path.join(OUT_DIR, "arcane_enchanting_sanctum_voxels.json.gz")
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
    md = f"""# arcane_enchanting_sanctum — Coordinate Map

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
    parser = argparse.ArgumentParser(description="Build arcane_enchanting_sanctum voxel export.")
    parser.add_argument("--terrain-only", action="store_true", help="Run only 01_*.py")
    parser.add_argument("--up-to", type=int, default=6, help="Run modules up to 0N_*.py")
    args = parser.parse_args()
    up_to = 1 if args.terrain_only else args.up_to
    t0 = time.perf_counter()
    world = VoxelWorld(bounds_x=(-16, 16), bounds_y=(-2, 36), bounds_z=(-15, 15))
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
    print(f"[arcane_enchanting_sanctum] Built {len(mods)} module(s) in {time.perf_counter() - t0:.2f}s | {len(coords)} blocks | bounds x=[{min(xs)}..{max(xs)}] y=[{min(ys)}..{max(ys)}] z=[{min(zs)}..{max(zs)}]")
    print(f"[OUT] {OUT_VOXELS}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
