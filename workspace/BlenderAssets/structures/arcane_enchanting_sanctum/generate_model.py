"""One-click generator for arcane_enchanting_sanctum.

Run this script directly with Python to rebuild the entire model end-to-end:
  1. Generate voxel data (build_arcane_enchanting_sanctum.py)
  2. Build Blender scene (.blend + .glb) via Steam Blender headless
  3. Apply packed Minecraft 26.3 textures (apply_mc_textures.py)
  4. Export Minecraft schematics (.schem + .litematic) via export_schematic.py
  5. Open the finished .blend preview in Blender (pass --no-open to skip)

Usage:
  python generate_model.py              # full build + export + open preview
  python generate_model.py --no-open    # full build + export without opening GUI
  python generate_model.py --no-export  # preview only (.blend + .glb)
"""
from __future__ import annotations

import argparse
import os
import shutil
import subprocess
import sys

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
OUT_DIR = os.path.join(SCRIPT_DIR, "output")
BLEND_PATH = os.path.join(OUT_DIR, "arcane_enchanting_sanctum.blend")
OUT_PREFIX = os.path.join(OUT_DIR, "arcane_enchanting_sanctum")

DEFAULT_BLENDER_PATHS = [
    r"C:\Program Files (x86)\Steam\steamapps\common\Blender\blender.exe",
    r"C:\Program Files\Blender Foundation\Blender 5.3\blender.exe",
    r"C:\Program Files\Blender Foundation\Blender\blender.exe",
]


def _find_blender() -> str:
    env_path = os.environ.get("BLENDER_EXE")
    if env_path and os.path.isfile(env_path):
        return env_path
    for path in DEFAULT_BLENDER_PATHS:
        if os.path.isfile(path):
            return path
    found = shutil.which("blender")
    if found:
        return found
    raise FileNotFoundError(
        "Could not locate blender.exe. Set BLENDER_EXE environment variable or install Blender."
    )


def _run(cmd: list[str], step_name: str) -> None:
    print(f"\n[STEP] {step_name}")
    res = subprocess.run(cmd, cwd=SCRIPT_DIR)
    if res.returncode != 0:
        raise SystemExit(f"[ERROR] {step_name} failed with exit code {res.returncode}")


def main() -> int:
    parser = argparse.ArgumentParser(description="Rebuild arcane_enchanting_sanctum end-to-end.")
    parser.add_argument("--no-open", action="store_true", help="Do not launch Blender GUI preview at the end.")
    parser.add_argument("--no-export", action="store_true", help="Skip .schem and .litematic export.")
    args = parser.parse_args()

    blender = _find_blender()
    print(f"[INFO] Using Blender: {blender}")

    # 1. Build voxel JSON from modular scripts (01_*.py .. 05_*.py)
    _run(
        [sys.executable, os.path.join(SCRIPT_DIR, "build_arcane_enchanting_sanctum.py")],
        "Build voxel data (01..05)",
    )

    # 2. Build Blender scene (.blend + .glb) headlessly
    _run(
        [blender, "--background", "--python", os.path.join(SCRIPT_DIR, "blender_scene_builder.py")],
        "Build Blender scene (.blend + .glb)",
    )

    # 3. Apply & pack Minecraft 26.3 block textures
    _run(
        [blender, "--background", "--python", os.path.join(SCRIPT_DIR, "apply_mc_textures.py")],
        "Apply Minecraft textures",
    )

    # 4. Export .schem and .litematic directly from the generated .blend
    if not args.no_export:
        _run(
            [
                blender,
                "--background",
                BLEND_PATH,
                "--python",
                os.path.join(SCRIPT_DIR, "export_schematic.py"),
                "--",
                "--out",
                OUT_PREFIX,
            ],
            "Export .schem and .litematic",
        )

    print(f"\n[DONE] Outputs written to: {OUT_DIR}")

    # 5. Open live preview in Blender GUI unless --no-open was passed
    if not args.no_open:
        print(f"[OPEN] Launching Blender preview: {BLEND_PATH}")
        subprocess.Popen([blender, BLEND_PATH], cwd=SCRIPT_DIR)

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
