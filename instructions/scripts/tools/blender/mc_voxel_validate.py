"""Run 7-point Minecraft voxel/schematic readiness & architectural hygiene checks (blockstates, pairs, structural support, 0.5-block slab/hanging gaps, fence/wall disconnects, blocked doors, cantilevered walls, orphans)

@tool: mc_voxel_validate
@scope: blender
@summary: Run 7-point Minecraft voxel/schematic readiness & architectural hygiene checks
@usage: <voxels.json.gz> [--json] [--allow-orphans] [--no-architectural]
@triggers: voxel,schematic,minecraft,validate,blender,floating
"""

"""Standalone 7-point Minecraft voxel/schematic readiness & architectural hygiene validator."""

import argparse
import gzip
import json
import os
import re
import sys
from collections import deque
from typing import Any, Dict, List, Optional, Set, Tuple

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")

_VALID_ID_RE = re.compile(r"^minecraft:[a-z0-9_]+$")
_VALID_FACING_4 = {"north", "south", "east", "west"}
_VALID_HALF = {"top", "bottom"}
_VALID_STAIR_SHAPE = {"straight", "inner_left", "inner_right", "outer_left", "outer_right"}
_VALID_BOOL = {"true", "false"}
_FACING_VEC = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}

GRAVITY_BLOCKS = {"sand", "red_sand", "gravel", "anvil", "chipped_anvil", "damaged_anvil"}
FLOWER_NAMES = {
    "short_grass", "tall_grass", "fern", "large_fern", "poppy", "dandelion",
    "cornflower", "blue_orchid", "allium", "oxeye_daisy", "lily_of_the_valley",
    "azure_bluet", "pink_tulip", "red_tulip", "orange_tulip", "white_tulip",
    "sugar_cane", "seagrass", "kelp", "lily_pad",
    "pink_petals", "peony", "cherry_sapling",
}


def _parse_blockstate(block: str) -> Tuple[str, Dict[str, str], Optional[str]]:
    if "[" in block:
        if not block.endswith("]"):
            return "", {}, f"Malformed brackets: {block}"
        name, rest = block.split("[", 1)
        props_s = rest[:-1]
        props: Dict[str, str] = {}
        if props_s:
            for pair in props_s.split(","):
                if "=" not in pair:
                    return name, {}, f"Malformed property pair {pair!r} in {block}"
                k, v = pair.split("=", 1)
                if not k or not v or " " in k or " " in v:
                    return name, {}, f"Invalid property {k}={v} in {block}"
                props[k] = v
        if list(props.keys()) != sorted(props.keys()):
            return name, props, f"Unsorted properties in {block}"
    else:
        name, props = block, {}
    if not _VALID_ID_RE.match(name):
        return name, props, f"Invalid block ID: {block}"
    return name, props, None


def _validate_props(name: str, props: Dict[str, str], block: str) -> Optional[str]:
    short = name[10:]
    if short.endswith("_stairs"):
        for k, v in props.items():
            if k not in {"facing", "half", "shape", "waterlogged"}:
                return f"Bad stair prop {k} in {block}"
            if k == "facing" and v not in _VALID_FACING_4:
                return f"Bad stair facing {v} in {block}"
            if k == "half" and v not in _VALID_HALF:
                return f"Bad stair half {v} in {block}"
            if k == "shape" and v not in _VALID_STAIR_SHAPE:
                return f"Bad stair shape {v} in {block}"
            if k == "waterlogged" and v not in _VALID_BOOL:
                return f"Bad waterlogged {v} in {block}"
    elif short.endswith("_slab"):
        for k, v in props.items():
            if k not in {"type", "waterlogged"}:
                return f"Bad slab prop {k} in {block}"
            if k == "type" and v not in {"top", "bottom", "double"}:
                return f"Bad slab type {v} in {block}"
    elif short.endswith("_door"):
        for k, v in props.items():
            if k not in {"facing", "half", "hinge", "open", "powered"}:
                return f"Bad door prop {k} in {block}"
            if k == "facing" and v not in _VALID_FACING_4:
                return f"Bad door facing {v} in {block}"
            if k == "half" and v not in {"lower", "upper"}:
                return f"Bad door half {v} in {block}"
            if k == "hinge" and v not in {"left", "right"}:
                return f"Bad door hinge {v} in {block}"
            if k in {"open", "powered"} and v not in _VALID_BOOL:
                return f"Bad door bool {v} in {block}"
    elif short.endswith("_bed"):
        for k, v in props.items():
            if k not in {"facing", "occupied", "part"}:
                return f"Bad bed prop {k} in {block}"
            if k == "facing" and v not in _VALID_FACING_4:
                return f"Bad bed facing {v} in {block}"
            if k == "part" and v not in {"head", "foot"}:
                return f"Bad bed part {v} in {block}"
    elif short.endswith("_trapdoor"):
        for k, v in props.items():
            if k not in {"facing", "half", "open", "powered", "waterlogged"}:
                return f"Bad trapdoor prop {k} in {block}"
    elif short.endswith("_log"):
        for k, v in props.items():
            if k != "axis" or v not in {"x", "y", "z"}:
                return f"Bad log prop {k}={v} in {block}"
    elif short in {"lantern", "soul_lantern"}:
        for k, v in props.items():
            if k not in {"hanging", "waterlogged"} or v not in _VALID_BOOL:
                return f"Bad lantern prop {k}={v} in {block}"
    return None


def _is_roof_cover(short: str) -> bool:
    if short.endswith(("_stairs", "_slab")):
        return True
    if short in FLOWER_NAMES or short.startswith("potted_"):
        return False
    if short.endswith(("_carpet", "_pane", "_fence", "_fence_gate", "_wall", "_door", "_trapdoor", "_bed")):
        return False
    if short in {"lantern", "soul_lantern", "chain", "torch", "soul_torch", "campfire", "soul_campfire", "cobweb"}:
        return False
    return True


def _load_voxels(path: str) -> Tuple[List[str], Dict[str, List[List[Any]]], List[List[int]]]:
    opener = gzip.open if path.endswith(".gz") else open
    with opener(path, "rt", encoding="utf-8") as f:
        data = json.load(f)
    return data["palette"], data["zones"], data.get("interior_floor_pts", [])


def validate(path: str, allow_orphans: bool = False, check_architectural: bool = True) -> Dict[str, Any]:
    palette, zones, floor_pts = _load_voxels(path)
    flat: Dict[Tuple[int, int, int], str] = {}
    duplicates: List[Tuple[int, int, int]] = []
    grid_errors: List[Any] = []

    for zname, entries in zones.items():
        for entry in entries:
            x, y, z, pidx = entry[0], entry[1], entry[2], entry[3]
            if not (isinstance(x, int) and isinstance(y, int) and isinstance(z, int)):
                grid_errors.append((zname, x, y, z))
                continue
            pos = (x, y, z)
            if pos in flat:
                duplicates.append(pos)
            flat[pos] = palette[pidx]

    if not flat:
        raise ValueError(f"No voxels found in {path}")

    # 2. Blockstate syntax + door/bed pairs
    syntax_errors: List[str] = []
    parsed_cache: Dict[str, Tuple[str, Dict[str, str]]] = {}
    for b in sorted(set(flat.values())):
        name, props, err = _parse_blockstate(b)
        if err:
            syntax_errors.append(err)
            continue
        perr = _validate_props(name, props, b)
        if perr:
            syntax_errors.append(perr)
        parsed_cache[b] = (name[10:], props)

    pair_errors: List[str] = []
    for (x, y, z), b in flat.items():
        short, props = parsed_cache.get(b, ("", {}))
        if short.endswith("_door"):
            if props.get("half") == "lower":
                up = flat.get((x, y + 1, z), "")
                us, up_p = parsed_cache.get(up, ("", {}))
                if us != short or up_p.get("half") != "upper":
                    pair_errors.append(f"Door lower missing upper at {(x, y, z)}")
            elif props.get("half") == "upper":
                lo = flat.get((x, y - 1, z), "")
                ls, lo_p = parsed_cache.get(lo, ("", {}))
                if ls != short or lo_p.get("half") != "lower":
                    pair_errors.append(f"Door upper missing lower at {(x, y, z)}")
        elif short.endswith("_bed"):
            facing = props.get("facing", "north")
            dx, dz = _FACING_VEC.get(facing, (0, -1))
            if props.get("part") == "foot":
                hd = flat.get((x + dx, y, z + dz), "")
                hs, hd_p = parsed_cache.get(hd, ("", {}))
                if hs != short or hd_p.get("part") != "head":
                    pair_errors.append(f"Bed foot missing head at {(x, y, z)}")
            elif props.get("part") == "head":
                ft = flat.get((x - dx, y, z - dz), "")
                fs, ft_p = parsed_cache.get(ft, ("", {}))
                if fs != short or ft_p.get("part") != "foot":
                    pair_errors.append(f"Bed head missing foot at {(x, y, z)}")

    # 3. Occupancy + optional sky-hole check
    xs = [p[0] for p in flat]
    ys = [p[1] for p in flat]
    zs = [p[2] for p in flat]
    min_x, max_x = min(xs), max(xs)
    min_y, max_y = min(ys), max(ys)
    min_z, max_z = min(zs), max(zs)

    sky_holes: List[Tuple[int, int, int]] = []
    for pt in floor_pts:
        fx, fy, fz = int(pt[0]), int(pt[1]), int(pt[2])
        covered = False
        for cy in range(fy + 1, max_y + 1):
            nb = flat.get((fx, cy, fz))
            if nb is not None:
                ns, _ = parsed_cache.get(nb, ("", {}))
                if _is_roof_cover(ns):
                    covered = True
                    break
        if not covered:
            sky_holes.append((fx, fy, fz))

    # 4. Palette hygiene check
    invalid_palette = [b for b in sorted(set(flat.values())) if b not in parsed_cache]

    # 5. Structural integrity + 0.5-block floating bottom-slab check + 6-connected orphans
    gravity_issues: List[Tuple[int, int, int, str]] = []
    support_issues: List[str] = []
    floating_slab_gaps: List[Tuple[int, int, int]] = []

    for (x, y, z), b in flat.items():
        short, props = parsed_cache.get(b, ("", {}))
        if short in GRAVITY_BLOCKS and y > min_y and (x, y - 1, z) not in flat:
            gravity_issues.append((x, y, z, short))
        if short in {"lantern", "soul_lantern"}:
            if props.get("hanging") == "true":
                if (x, y + 1, z) not in flat:
                    support_issues.append(f"Hanging lantern unsupported above at {(x, y, z)}")
            elif (x, y - 1, z) not in flat:
                support_issues.append(f"Standing lantern unsupported below at {(x, y, z)}")
        elif short == "chain":
            if (x, y + 1, z) not in flat and (x, y - 1, z) not in flat:
                support_issues.append(f"Floating chain at {(x, y, z)}")
        elif short in FLOWER_NAMES or short.startswith("potted_") or short.endswith(("_carpet", "_bed")):
            if (x, y - 1, z) not in flat:
                support_issues.append(f"{short} unsupported below at {(x, y, z)}")
        elif short.endswith("_door") and props.get("half") == "lower":
            if (x, y - 1, z) not in flat:
                support_issues.append(f"{short} lower unsupported below at {(x, y, z)}")
        elif short.endswith("_slab") and props.get("type", "bottom") == "bottom":
            below = flat.get((x, y - 1, z))
            if below is not None:
                bs, bp = parsed_cache.get(below, ("", {}))
                if bs.endswith("_slab") and bp.get("type", "bottom") == "bottom":
                    floating_slab_gaps.append((x, y, z))

    seeds = [p for p in flat if p[1] == min_y]
    visited: Set[Tuple[int, int, int]] = set(seeds)
    q = deque(seeds)
    dirs_6 = ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1))
    while q:
        cx, cy, cz = q.popleft()
        for dx, dy, dz in dirs_6:
            np = (cx + dx, cy + dy, cz + dz)
            if np in flat and np not in visited:
                visited.add(np)
                q.append(np)
    orphans = sorted(set(flat.keys()) - visited)

    # 7. Architectural hygiene checks (fence/wall disconnects, blocked doors, hanging half-gaps, unsupported walls)
    if check_architectural:
        fence_wall_disconnects: List[str] = []
        blocked_doors: List[str] = []
        hanging_half_gaps: List[str] = []
        unsupported_walls: List[str] = []
        card_4 = ((1, 0), (-1, 0), (0, 1), (0, -1))

        for (x, y, z), b in sorted(flat.items()):
            short, props = parsed_cache.get(b, ("", {}))
            if short.endswith("_fence"):
                for dx, dz in card_4:
                    nb = flat.get((x + dx, y, z + dz))
                    if nb is not None:
                        ns, _ = parsed_cache.get(nb, ("", {}))
                        if ns.endswith("_wall"):
                            fence_wall_disconnects.append(f"Fence {(x, y, z)} adjacent to wall {nb}")
            elif short.endswith("_door"):
                facing = props.get("facing", "south")
                dx, dz = _FACING_VEC.get(facing, (0, 1))
                for side_label, nb in (
                    ("front", flat.get((x + dx, y, z + dz))),
                    ("back", flat.get((x - dx, y, z - dz))),
                ):
                    if nb is not None:
                        blocked_doors.append(f"Door {side_label} {(x, y, z)} blocked by {nb}")
            elif short == "chain" or (short in {"lantern", "soul_lantern"} and props.get("hanging") == "true"):
                above = flat.get((x, y + 1, z))
                if above is not None:
                    a_s, a_p = parsed_cache.get(above, ("", {}))
                    if (a_s.endswith("_slab") and a_p.get("type", "bottom") == "top") or (
                        a_s.endswith("_stairs") and a_p.get("half", "bottom") == "top"
                    ):
                        hanging_half_gaps.append(f"{b} at {(x, y, z)} below {above}")
            elif short.endswith("_wall"):
                if y > min_y and (x, y - 1, z) not in flat:
                    unsupported_walls.append(f"Wall {b} at {(x, y, z)} unsupported below")

        arch_check: Dict[str, Any] = {
            "ok": (
                len(fence_wall_disconnects) == 0
                and len(blocked_doors) == 0
                and len(hanging_half_gaps) == 0
                and len(unsupported_walls) == 0
            ),
            "fence_wall_disconnects": fence_wall_disconnects[:10],
            "blocked_doors": blocked_doors[:10],
            "hanging_half_gaps": hanging_half_gaps[:10],
            "unsupported_walls": unsupported_walls[:10],
        }
    else:
        arch_check = {"ok": True, "skipped": True}

    dims = [max_x - min_x + 1, max_y - min_y + 1, max_z - min_z + 1]
    report = {
        "file": os.path.abspath(path),
        "check_1_grid_alignment": {"ok": len(grid_errors) == 0, "errors": len(grid_errors)},
        "check_2_blockstates": {
            "ok": len(syntax_errors) == 0 and len(pair_errors) == 0,
            "unique_states": len(set(flat.values())),
            "syntax_errors": syntax_errors[:10],
            "pair_errors": pair_errors[:10],
        },
        "check_3_occupancy_and_roof": {
            "ok": len(duplicates) == 0 and len(sky_holes) == 0,
            "duplicates": len(duplicates),
            "interior_floor_pts": len(floor_pts),
            "sky_holes": sky_holes[:10],
        },
        "check_4_palette_hygiene": {
            "ok": len(invalid_palette) == 0,
            "palette_size": len(set(flat.values())),
            "invalid_entries": invalid_palette[:10],
        },
        "check_5_structural_integrity": {
            "ok": (
                len(gravity_issues) == 0
                and len(support_issues) == 0
                and len(floating_slab_gaps) == 0
                and (allow_orphans or len(orphans) == 0)
            ),
            "gravity_issues": gravity_issues[:10],
            "support_issues": support_issues[:10],
            "floating_slab_gaps": floating_slab_gaps[:10],
            "orphan_count": len(orphans),
            "orphan_sample": orphans[:10],
        },
        "check_6_bounds": {
            "ok": True,
            "total_blocks": len(flat),
            "zone_count": len(zones),
            "min_xyz": [min_x, min_y, min_z],
            "max_xyz": [max_x, max_y, max_z],
            "dimensions_whd": dims,
        },
        "check_7_architectural_hygiene": arch_check,
    }
    report["all_passed"] = all(report[k]["ok"] for k in report if k.startswith("check_"))
    return report


def main(argv: Optional[List[str]] = None) -> int:
    parser = argparse.ArgumentParser(
        description="Run 7-point Minecraft voxel/schematic readiness & architectural hygiene checks on a .json.gz or .json voxel export."
    )
    parser.add_argument("voxel_file", help="Path to voxel export (.json.gz or .json)")
    parser.add_argument("--json", action="store_true", help="Print JSON report output")
    parser.add_argument("--allow-orphans", action="store_true", help="Report orphan blocks without failing exit code")
    parser.add_argument(
        "--no-architectural",
        action="store_true",
        help="Skip architectural hygiene checks (useful for terrain-only exports)",
    )
    args = parser.parse_args(argv)

    if not os.path.isfile(args.voxel_file):
        print(f"[ERROR] File not found: {args.voxel_file}", file=sys.stderr)
        return 2

    report = validate(
        args.voxel_file,
        allow_orphans=args.allow_orphans,
        check_architectural=not args.no_architectural,
    )
    if args.json:
        print(json.dumps(report, indent=2))
    else:
        for k, v in report.items():
            if not k.startswith("check_"):
                continue
            status = "PASS" if v["ok"] else "FAIL"
            print(f"[{status}] {k}: {v}")
        print(f"ALL_PASSED={report['all_passed']}")
    return 0 if report["all_passed"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
