"""Builds, validates, and exports all 20 Medieval Slate Houses (.json.gz, .schem, .litematic).

Usage:
    python3.15 workspace/BlenderAssets/buildings/medieval_slate_house_pack/build_pack.py
"""
from __future__ import annotations

import json
import os
import sys
import time
from typing import Any, Dict, List

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

SCHEM_IO_DIR = os.path.normpath(os.path.join(SCRIPT_DIR, "..", "..", "..", "MedievalFishingSpawn"))
if os.path.isdir(SCHEM_IO_DIR) and SCHEM_IO_DIR not in sys.path:
    sys.path.insert(0, SCHEM_IO_DIR)

from house_engine import build_house_from_spec, validate_house_hygiene
from house_specs import get_all_house_specs
from schematic_io import verify_litematic, verify_schem, write_litematic, write_sponge_schem
from voxel_core import run_six_conversion_checks


def main() -> int:
    t0 = time.perf_counter()
    out_root = os.path.join(SCRIPT_DIR, "output")
    vox_dir = os.path.join(out_root, "voxels")
    schem_dir = os.path.join(out_root, "schematics")
    os.makedirs(vox_dir, exist_ok=True)
    os.makedirs(schem_dir, exist_ok=True)

    specs = get_all_house_specs()
    manifest: List[Dict[str, Any]] = []
    failures: List[str] = []

    print(f"[PACK] Building & validating {len(specs)} Medieval Slate Houses...")
    for idx, spec in enumerate(specs, 1):
        w, meta = build_house_from_spec(spec)
        conv = run_six_conversion_checks(w)
        hyg = validate_house_hygiene(w, meta)
        ok = bool(conv["all_passed"] and hyg["all_passed"])

        flat = w.to_flat_dict()
        xs = [p[0] for p in flat]
        ys = [p[1] for p in flat]
        zs = [p[2] for p in flat]
        dims = (max(xs) - min(xs) + 1, max(ys) - min(ys) + 1, max(zs) - min(zs) + 1)

        vox_path = os.path.join(vox_dir, f"{spec.slug}.json.gz")
        w.save_json_gz(vox_path)

        schem_path = os.path.join(schem_dir, f"{spec.slug}.schem")
        lite_path = os.path.join(schem_dir, f"{spec.slug}.litematic")
        write_sponge_schem(flat, schem_path, origin=(0, 0, 0), spawn_offset=(0, 0, 0))
        write_litematic(
            flat,
            lite_path,
            name=spec.title,
            author="MedievalSlateHousePack",
            description=spec.description,
            region_name=spec.slug,
        )
        s_info = verify_schem(schem_path)
        l_info = verify_litematic(lite_path)

        entry = {
            "index": idx,
            "slug": spec.slug,
            "title": spec.title,
            "stories": spec.stories_label,
            "shape": spec.shape_label,
            "description": spec.description,
            "dimensions_whd": list(dims),
            "min_xyz": [min(xs), min(ys), min(zs)],
            "max_xyz": [max(xs), max(ys), max(zs)],
            "blocks": len(flat),
            "states": len(set(flat.values())),
            "conversion_ok": bool(conv["all_passed"]),
            "hygiene_ok": bool(hyg["all_passed"]),
            "voxel_file": f"voxels/{spec.slug}.json.gz",
            "schem_file": f"schematics/{spec.slug}.schem",
            "litematic_file": f"schematics/{spec.slug}.litematic",
            "schem_verified": bool(s_info.get("ok", True)),
            "litematic_verified": bool(l_info.get("ok", True)),
        }
        manifest.append(entry)

        status = "PASS" if ok else "FAIL"
        print(
            f"  [{status}] {idx:02d}. {spec.slug:<29} | {spec.stories_label:<9} | "
            f"{dims[0]:2d}x{dims[1]:2d}x{dims[2]:2d} | {len(flat):4d} blks | {len(set(flat.values())):2d} states"
        )
        if not ok:
            failures.append(spec.slug)
            for k, v in conv.items():
                if k != "all_passed" and not v["ok"]:
                    print(f"       CONV FAIL {k}: {v}")
            for k, v in hyg.items():
                if k != "all_passed" and not v["ok"]:
                    print(f"       HYG  FAIL {k}: {v}")

    manifest_path = os.path.join(out_root, "pack_manifest.json")
    with open(manifest_path, "w", encoding="utf-8") as mf:
        json.dump(
            {
                "pack": "medieval_slate_house_pack",
                "count": len(manifest),
                "all_passed": len(failures) == 0,
                "houses": manifest,
            },
            mf,
            indent=2,
        )

    elapsed = time.perf_counter() - t0
    print(f"[PACK] Finished {len(manifest)} houses in {elapsed:.2f}s | Failures: {len(failures)} -> {manifest_path}")
    return 0 if not failures else 1


if __name__ == "__main__":
    raise SystemExit(main())
