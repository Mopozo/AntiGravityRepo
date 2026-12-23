"""Zero-token local Blender/Minecraft asset inspection, build, validate, PvP audit, contact-sheet, and live-rebuild CLI.

@tool: mc_asset_loop
@scope: blender
@summary: Zero-token local MC Blender asset loop: AST inspect + ASCII/PvP/gen-symmetry audit, build+validate+render, 6-view contact sheet, README sync, watch mode, and compact live MCP rebuild
@usage: <inspect|run|sheet|watch|live-snippet> <asset_slug_or_dir> [--render] [--sync-readme] [--no-sheet] [--no-map]
@triggers: blender,skygen,minecraft,contact sheet,pvp audit,rebuild,watch,renders,voxel
"""
from __future__ import annotations

import argparse
import ast
import contextlib
import glob
import gzip
import importlib
import io
import json
import math
import os
import re
import shutil
import subprocess
import sys
import time
from pathlib import Path
from typing import Any, Dict, List, Optional, Sequence, Tuple

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
if hasattr(sys.stderr, "reconfigure"):
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")

SCRIPT_DIR = Path(__file__).resolve().parent
TOOLS_ROOT = SCRIPT_DIR.parent
REPO_ROOT = TOOLS_ROOT.parent.parent.parent
ASSETS_ROOT = REPO_ROOT / "workspace" / "BlenderAssets"
ASSETS_README = ASSETS_ROOT / "README.md"

_PASS_THROUGH_GROUND = {
    "short_grass", "tall_grass", "fern", "large_fern",
    "lily_of_the_valley", "allium", "poppy", "dandelion", "cornflower", "blue_orchid",
    "red_mushroom", "brown_mushroom", "moss_carpet",
    "pink_petals", "pink_tulip", "white_tulip", "peony", "cherry_sapling",
}
_CAM_ORDER = [
    "Cam_Hero_Front_34.png",
    "Cam_Front_East_34.png",
    "Cam_Top_Plan.png",
    "Cam_Side_Profile.png",
    "Cam_Rear_North_34.png",
    "Cam_Close_Focus.png",
]


def _base_name(blockstate: str) -> str:
    b = blockstate[10:] if blockstate.startswith("minecraft:") else blockstate
    return b.split("[", 1)[0] if "[" in b else b


def resolve_asset_dir(target: str) -> Path:
    """Resolve an asset slug, folder path, .blend path, or voxels.json.gz path to its project directory."""
    p = Path(target)
    if p.exists():
        if p.is_file():
            if p.parent.name == "renders" and p.parent.parent.name == "output":
                return p.parent.parent.parent.resolve()
            if p.parent.name == "output":
                return p.parent.parent.resolve()
            return p.parent.resolve()
        if p.name == "renders" and p.parent.name == "output":
            return p.parent.parent.resolve()
        if p.name == "output":
            return p.parent.resolve()
        return p.resolve()

    if ASSETS_ROOT.is_dir():
        for cat in ASSETS_ROOT.iterdir():
            cand = cat / target
            if cand.is_dir():
                return cand.resolve()
        for cand in ASSETS_ROOT.rglob(target):
            if cand.is_dir() and (cand / "voxel_core.py").is_file():
                return cand.resolve()
    raise FileNotFoundError(f"Could not resolve Blender asset directory for {target!r} under {ASSETS_ROOT}")


def _find_asset_files(asset_dir: Path) -> Dict[str, Optional[Path]]:
    out_dir = asset_dir / "output"
    slug = asset_dir.name
    builds = sorted(asset_dir.glob("build_*.py"))
    voxels = sorted(out_dir.glob("*_voxels.json.gz")) if out_dir.is_dir() else []
    blends = [out_dir / f"{slug}.blend"] if (out_dir / f"{slug}.blend").is_file() else (sorted(out_dir.glob("*.blend")) if out_dir.is_dir() else [])
    glbs = [out_dir / f"{slug}.glb"] if (out_dir / f"{slug}.glb").is_file() else (sorted(out_dir.glob("*.glb")) if out_dir.is_dir() else [])
    return {
        "build_py": builds[0] if builds else None,
        "scene_py": (asset_dir / "blender_scene_builder.py") if (asset_dir / "blender_scene_builder.py").is_file() else None,
        "voxel_core": (asset_dir / "voxel_core.py") if (asset_dir / "voxel_core.py").is_file() else None,
        "voxels_gz": voxels[0] if voxels else (out_dir / f"{slug}_voxels.json.gz"),
        "blend": blends[0] if blends else (out_dir / f"{slug}.blend"),
        "glb": glbs[0] if glbs else (out_dir / f"{slug}.glb"),
        "renders_dir": out_dir / "renders",
    }


def _extract_ast_constants(py_path: Path) -> Dict[str, Any]:
    """Safely parse literal top-level uppercase constants from voxel_core.py without executing it."""
    if not py_path.is_file():
        return {}
    tree = ast.parse(py_path.read_text(encoding="utf-8", errors="replace"))
    consts: Dict[str, Any] = {}
    for node in tree.body:
        if isinstance(node, ast.Assign) and len(node.targets) == 1 and isinstance(node.targets[0], ast.Name):
            name = node.targets[0].id
            if name.isupper() and not name.startswith("_"):
                try:
                    consts[name] = ast.literal_eval(node.value)
                except Exception:
                    pass
    return consts


def _summarize_modules(asset_dir: Path) -> List[str]:
    lines: List[str] = []
    for py in sorted(asset_dir.glob("*.py")):
        src = py.read_text(encoding="utf-8", errors="replace")
        nlines = src.count("\n") + 1
        try:
            tree = ast.parse(src)
            doc = (ast.get_docstring(tree) or "").splitlines()[0][:86]
            funcs = [n.name for n in tree.body if isinstance(n, ast.FunctionDef) and not n.name.startswith("_")]
            fstr = f" defs=[{', '.join(funcs[:6])}]" if funcs else ""
        except Exception:
            doc, fstr = "", ""
        lines.append(f"  {py.name:<32} {nlines:>4}L | {doc}{fstr}")
    return lines


def load_voxels(voxel_gz: Path) -> Tuple[Dict[Tuple[int, int, int], str], Dict[str, int], List[str]]:
    with gzip.open(voxel_gz, "rt", encoding="utf-8") as f:
        data = json.load(f)
    palette: List[str] = data["palette"]
    cells: Dict[Tuple[int, int, int], str] = {}
    zone_counts: Dict[str, int] = {}
    for zname, entries in data["zones"].items():
        zone_counts[zname] = len(entries)
        for x, y, z, pidx in entries:
            cells[(x, y, z)] = palette[pidx]
    return cells, zone_counts, palette


def audit_pvp_and_layout(voxel_gz: Path, consts: Dict[str, Any]) -> Dict[str, Any]:
    """Compute PvP openness, headroom, hazard counts, gen symmetry/stagger, and compact ASCII top-down map."""
    cells, zone_counts, palette = load_voxels(voxel_gz)
    xs = [p[0] for p in cells]
    ys = [p[1] for p in cells]
    zs = [p[2] for p in cells]
    min_x, max_x = min(xs), max(xs)
    min_y, max_y = min(ys), max(ys)
    min_z, max_z = min(zs), max(zs)
    dims = [max_x - min_x + 1, max_y - min_y + 1, max_z - min_z + 1]

    footprint = {(x, z) for x, y, z in cells if y == min_y}
    open_flat = 0
    step_half = 0
    berry_count = sum(1 for b in cells.values() if _base_name(b) == "sweet_berry_bush")

    # Detect gen centers (from constants or emerald_ore/beacon sockets at y>=1)
    gens: List[Tuple[int, int, int]] = []
    for k, v in sorted(consts.items()):
        if k.startswith("GEN_") and k.endswith("_CENTER") and isinstance(v, (tuple, list)) and len(v) == 3:
            gens.append((int(v[0]), int(v[1]), int(v[2])))
    if not gens:
        for (x, y, z), b in sorted(cells.items()):
            if _base_name(b) in ("emerald_ore", "beacon", "lodestone"):
                gens.append((x, y, z))

    gen_xz = {(gx, gz) for gx, _, gz in gens}
    cx = float(consts.get("ISLAND_CX", (min_x + max_x) / 2.0))
    cz = float(consts.get("ISLAND_CZ", (min_z + max_z) / 2.0))

    grid_rows: List[str] = []
    for z in range(min_z, max_z + 1):
        row_chars: List[str] = []
        for x in range(min_x, max_x + 1):
            if (x, z) not in footprint:
                row_chars.append(" ")
                continue
            b1 = cells.get((x, 1, z))
            b2 = cells.get((x, 2, z))
            b3 = cells.get((x, 3, z))
            n1 = _base_name(b1) if b1 else ""
            n2 = _base_name(b2) if b2 else ""
            n3 = _base_name(b3) if b3 else ""
            headroom_clear = all((x, yy, z) not in cells for yy in (3, 4, 5))

            is_open = bool(b1) and (b2 is None or n2 in _PASS_THROUGH_GROUND) and headroom_clear
            is_half = bool(b1) and (n2.endswith("_slab") or n2.endswith("_stairs")) and headroom_clear
            if is_open:
                open_flat += 1
            elif is_half:
                step_half += 1

            if (x, z) in gen_xz:
                ch = "G"
            elif n2.endswith("_log") or n2.endswith("_wood") or n3.endswith("_log") or n3.endswith("_wood"):
                ch = "T"
            elif n2 == "lantern" or n3 == "lantern":
                ch = "L"
            elif n2 == "sweet_berry_bush":
                ch = "!"
            elif is_half:
                ch = "+"
            elif not is_open:
                ch = "#"
            elif n1 == "dirt_path":
                ch = "="
            elif b2 is not None and n2 in _PASS_THROUGH_GROUND:
                ch = "~"
            else:
                ch = "."
            row_chars.append(ch)
        grid_rows.append(f"{z:>3}| {''.join(row_chars)}")

    gen_report: Dict[str, Any] = {"spots": gens}
    if len(gens) == 2:
        (x1, _, z1), (x2, _, z2) = gens
        r1 = math.hypot(x1 - cx, z1 - cz)
        r2 = math.hypot(x2 - cx, z2 - cz)
        a1 = math.degrees(math.atan2(z1 - cz, x1 - cx))
        a2 = math.degrees(math.atan2(z2 - cz, x2 - cx))
        ang_diff = abs((a1 - a2 + 180.0) % 360.0 - 180.0)
        dist = math.hypot(x2 - x1, z2 - z1)
        z_stagger = abs(z2 - z1)
        x_stagger = abs(x2 - x1)
        is_straight_across = (z_stagger <= 1 or x_stagger <= 1)
        is_mirrored = is_straight_across and abs(r1 - r2) <= 0.75
        gen_report.update({
            "distance": round(dist, 2),
            "z_stagger": z_stagger,
            "x_stagger": x_stagger,
            "radii": [round(r1, 2), round(r2, 2)],
            "angle_sep_deg": round(ang_diff, 1),
            "straight_across_warning": is_straight_across,
            "mirrored_warning": is_mirrored,
        })

    foot_n = max(1, len(footprint))
    return {
        "total_blocks": len(cells),
        "unique_states": len(palette),
        "dimensions_whd": dims,
        "bounds": {"x": [min_x, max_x], "y": [min_y, max_y], "z": [min_z, max_z]},
        "zone_counts": zone_counts,
        "footprint_tiles": len(footprint),
        "pvp_open_tiles": open_flat,
        "pvp_open_pct": round(100.0 * open_flat / foot_n, 1),
        "pvp_half_step_tiles": step_half,
        "pvp_playable_pct": round(100.0 * (open_flat + step_half) / foot_n, 1),
        "berry_bushes": berry_count,
        "gens": gen_report,
        "ascii_map": grid_rows,
    }


def make_contact_sheet(
    renders_dir: Path,
    out_path: Optional[Path] = None,
    cols: int = 3,
    tile_w: int = 480,
    header_text: str = "",
) -> Optional[Path]:
    """Stitch up to 6 camera PNGs into a single labeled contact sheet PNG (6x fewer vision reads)."""
    if not renders_dir.is_dir():
        return None
    out = out_path or (renders_dir / "contact_sheet.png")
    existing = {p.name: p for p in renders_dir.glob("*.png") if p.name != out.name}
    ordered: List[Path] = [existing[name] for name in _CAM_ORDER if name in existing]
    for name in sorted(existing):
        if name not in _CAM_ORDER:
            ordered.append(existing[name])
    if not ordered:
        return None

    from PIL import Image, ImageDraw, ImageFont

    imgs = []
    for p in ordered:
        im = Image.open(p).convert("RGB")
        tw = tile_w
        th = max(1, int(round(im.height * (tw / im.width))))
        imgs.append((p.stem, im.resize((tw, th), Image.Resampling.LANCZOS)))

    tw, th = imgs[0][1].size
    rows = math.ceil(len(imgs) / cols)
    pad = 8
    header_h = 30 if header_text else 0
    sheet_w = cols * tw + (cols + 1) * pad
    sheet_h = header_h + rows * th + (rows + 1) * pad

    canvas = Image.new("RGB", (sheet_w, sheet_h), (24, 27, 32))
    draw = ImageDraw.Draw(canvas)
    font = ImageFont.load_default()

    if header_text:
        draw.rectangle([0, 0, sheet_w, header_h], fill=(16, 18, 22))
        draw.text((pad, 9), header_text[:180], fill=(230, 236, 245), font=font)

    for idx, (label, im) in enumerate(imgs):
        r, c = divmod(idx, cols)
        x0 = pad + c * (tw + pad)
        y0 = header_h + pad + r * (th + pad)
        canvas.paste(im, (x0, y0))
        box_w = min(tw, len(label) * 7 + 16)
        draw.rectangle([x0, y0, x0 + box_w, y0 + 20], fill=(14, 16, 20))
        draw.text((x0 + 7, y0 + 5), label, fill=(240, 244, 250), font=font)

    canvas.save(out, format="PNG", optimize=True)
    return out


def sync_readme_stats(slug: str, audit: Dict[str, Any], all_passed: bool) -> bool:
    """Update footprint (WxHxD), total blocks, unique blockstates, and PASS status in workspace/BlenderAssets/README.md."""
    if not ASSETS_README.is_file():
        return False
    text = ASSETS_README.read_text(encoding="utf-8")
    lines = text.splitlines(keepends=True)
    updated = False
    w, h, d = audit["dimensions_whd"]
    blocks_s = f"{audit['total_blocks']:,}"
    states_s = str(audit["unique_states"])
    pass_s = "7/7 checks PASS" if all_passed else "checks FAIL"

    for i, line in enumerate(lines):
        if line.startswith(f"| `{slug}` |"):
            parts = line.split("|")
            if len(parts) >= 6:
                parts[4] = f" `{w}×{h}×{d}` "
                notes = parts[5]
                notes = re.sub(r"`[\d,]+` blocks", f"`{blocks_s}` blocks", notes)
                notes = re.sub(r"`\d+` blockstates", f"`{states_s}` blockstates", notes)
                notes = re.sub(r"\d/\d checks (?:PASS|FAIL)", pass_s, notes)
                parts[5] = notes
                new_line = "|".join(parts)
                if new_line != line:
                    lines[i] = new_line
                    updated = True
            break
    if updated:
        ASSETS_README.write_text("".join(lines), encoding="utf-8")
    return updated


def run_validation(voxel_gz: Path, check_architectural: bool = True) -> Dict[str, Any]:
    if str(SCRIPT_DIR) not in sys.path:
        sys.path.insert(0, str(SCRIPT_DIR))
    import mc_voxel_validate
    return mc_voxel_validate.validate(str(voxel_gz), allow_orphans=False, check_architectural=check_architectural)


def run_build_script(build_py: Path) -> Tuple[int, str]:
    proc = subprocess.run(
        [sys.executable, str(build_py)],
        cwd=str(build_py.parent),
        capture_output=True,
        text=True,
        timeout=60,
    )
    out = (proc.stdout or "") + (proc.stderr or "")
    return proc.returncode, out.strip()


def run_headless_blender(asset_dir: Path, files: Dict[str, Optional[Path]]) -> Tuple[int, str]:
    blender_local = TOOLS_ROOT / "general" / "blender_local.py"
    scene_py = files["scene_py"]
    if not scene_py or not blender_local.is_file():
        return 1, "Missing blender_scene_builder.py or blender_local.py"
    cmd = [
        sys.executable, str(blender_local), str(scene_py),
        "--clear",
        "--save", str(files["blend"]),
        "--export", str(files["glb"]),
    ]
    proc = subprocess.run(cmd, cwd=str(REPO_ROOT), capture_output=True, text=True, timeout=180)
    out = (proc.stdout or "") + (proc.stderr or "")
    return proc.returncode, out.strip()


def _print_audit(slug: str, audit: Dict[str, Any], show_map: bool = True) -> None:
    w, h, d = audit["dimensions_whd"]
    print(
        f"[AUDIT] {slug}: {w}x{h}x{d} | {audit['total_blocks']:,} blocks | {audit['unique_states']} states | "
        f"PvP flat={audit['pvp_open_tiles']}/{audit['footprint_tiles']} ({audit['pvp_open_pct']}%) | "
        f"playable(+slabs)={audit['pvp_playable_pct']}% | berries={audit['berry_bushes']}"
    )
    g = audit["gens"]
    if len(g.get("spots", [])) == 2:
        flags = []
        if g.get("straight_across_warning"):
            flags.append("WARN:STRAIGHT_ACROSS")
        if g.get("mirrored_warning"):
            flags.append("WARN:MIRRORED")
        fstr = (" | " + ",".join(flags)) if flags else " | OK:asymmetric"
        print(
            f"[GENS]  {g['spots'][0]} & {g['spots'][1]} | dist={g['distance']} "
            f"dx={g['x_stagger']} dz={g['z_stagger']} r={g['radii']} angle={g['angle_sep_deg']}deg{fstr}"
        )
    elif g.get("spots"):
        print(f"[GENS]  {g['spots']}")
    if show_map:
        print("[MAP]   Legend: G=Gen T=Tree #=Solid ==Trail .=OpenPvP ~=PassThru +=StepSlab L=Lantern !=Berry")
        for row in audit["ascii_map"]:
            print(row)


def _find_external_python() -> Optional[str]:
    """Locate a host Python 3 executable with PIL when running inside Blender's bundled Python."""
    for name in ("python3.15", "python3", "python"):
        found = shutil.which(name)
        if found and "WindowsApps" not in found:
            return found
    home = Path.home()
    for pat in (
        str(home / "AppData/Local/Python/pythoncore-*/python.exe"),
        str(home / "AppData/Local/Programs/Python/Python3*/python.exe"),
    ):
        matches = sorted(glob.glob(pat), reverse=True)
        if matches:
            return matches[0]
    return None


def live_rebuild(
    target: str,
    build_voxels: bool = True,
    render: bool = True,
    contact_sheet: bool = True,
    sync_readme: bool = False,
    check_architectural: bool = True,
) -> Dict[str, Any]:
    """Compact helper meant to be called from live Blender MCP (`execute_blender_code`) in 2 lines.

    Rebuilds voxels, validates, reloads voxel_core + blender_scene_builder, updates live Blender collections
    safely (never calls read_factory_settings), renders, stitches contact_sheet.png, saves .blend & .glb,
    and returns a tiny <300-byte summary dict (eliminates 18 KB spilled JSON payloads).
    """
    t0 = time.perf_counter()
    asset_dir = resolve_asset_dir(target)
    files = _find_asset_files(asset_dir)
    slug = asset_dir.name

    if build_voxels and files["build_py"]:
        rc, bout = run_build_script(files["build_py"])
        if rc != 0:
            return {"status": "error", "stage": "build_voxels", "error": bout[-400:]}

    vpath = files["voxels_gz"]
    val = run_validation(vpath, check_architectural=check_architectural)
    consts = _extract_ast_constants(files["voxel_core"]) if files["voxel_core"] else {}
    audit = audit_pvp_and_layout(vpath, consts)

    if str(asset_dir) not in sys.path:
        sys.path.insert(0, str(asset_dir))
    import voxel_core
    importlib.reload(voxel_core)
    import blender_scene_builder
    importlib.reload(blender_scene_builder)

    with contextlib.redirect_stdout(io.StringIO()):
        res = blender_scene_builder.build_into_current_scene(
            voxel_json_path=str(vpath),
            clear_default_only=True,
            clear_collections=True,
            render_dir=str(files["renders_dir"]) if render else None,
            save_blend_path=str(files["blend"]),
            export_glb_path=str(files["glb"]),
            configure_viewport=True,
        )

    sheet_path: Optional[str] = None
    if contact_sheet and files["renders_dir"] and files["renders_dir"].is_dir():
        header = (
            f"{slug} | {'x'.join(map(str, audit['dimensions_whd']))} | "
            f"{audit['total_blocks']:,} blk | PvP {audit['pvp_open_pct']}% | "
            f"{'7/7 PASS' if val['all_passed'] else 'FAIL'}"
        )
        try:
            sp = make_contact_sheet(files["renders_dir"], header_text=header)
            sheet_path = str(sp) if sp else None
        except Exception:
            py_cli = _find_external_python()
            if py_cli:
                proc = subprocess.run(
                    [py_cli, str(Path(__file__).resolve()), "sheet", str(asset_dir), "--header", header],
                    capture_output=True, text=True, timeout=30,
                )
                if proc.returncode == 0:
                    sheet_path = str(files["renders_dir"] / "contact_sheet.png")

    readme_updated = sync_readme_stats(slug, audit, val["all_passed"]) if sync_readme else False
    failed_checks = [k for k, v in val.items() if k.startswith("check_") and not v["ok"]]
    return {
        "status": "ok" if val["all_passed"] else "validation_failed",
        "asset": slug,
        "all_passed": val["all_passed"],
        "failed_checks": failed_checks,
        "blocks": audit["total_blocks"],
        "states": audit["unique_states"],
        "dims": audit["dimensions_whd"],
        "pvp_open_pct": audit["pvp_open_pct"],
        "meshes": res.get("meshes"),
        "contact_sheet": sheet_path,
        "blend": str(files["blend"]),
        "readme_synced": readme_updated,
        "elapsed_s": round(time.perf_counter() - t0, 2),
    }


def _cmd_inspect(args: argparse.Namespace) -> int:
    asset_dir = resolve_asset_dir(args.asset)
    files = _find_asset_files(asset_dir)
    consts = _extract_ast_constants(files["voxel_core"]) if files["voxel_core"] else {}
    print(f"[ASSET] {asset_dir.name} -> {asset_dir}")
    if consts:
        cstr = " | ".join(f"{k}={v}" for k, v in sorted(consts.items()) if not isinstance(v, dict))
        print(f"[CONST] {cstr}")
    print("[FILES]")
    for line in _summarize_modules(asset_dir):
        print(line)
    if files["voxels_gz"] and files["voxels_gz"].is_file():
        audit = audit_pvp_and_layout(files["voxels_gz"], consts)
        _print_audit(asset_dir.name, audit, show_map=not args.no_map)
    return 0


def _cmd_run(args: argparse.Namespace) -> int:
    t0 = time.perf_counter()
    asset_dir = resolve_asset_dir(args.asset)
    files = _find_asset_files(asset_dir)
    slug = asset_dir.name

    if not files["build_py"]:
        print(f"[ERROR] No build_*.py found in {asset_dir}", file=sys.stderr)
        return 2

    rc, bout = run_build_script(files["build_py"])
    if rc != 0:
        print(f"[BUILD FAIL]\n{bout}", file=sys.stderr)
        return rc
    for ln in bout.splitlines():
        print(ln)

    vpath = files["voxels_gz"]
    val = run_validation(vpath, check_architectural=not args.no_architectural)
    if val["all_passed"]:
        print(f"[VALIDATE] 7/7 PASS ({val['check_6_bounds']['total_blocks']} blocks, {val['check_2_blockstates']['unique_states']} states)")
    else:
        for k, v in val.items():
            if k.startswith("check_") and not v["ok"]:
                print(f"[FAIL] {k}: {v}", file=sys.stderr)

    consts = _extract_ast_constants(files["voxel_core"]) if files["voxel_core"] else {}
    audit = audit_pvp_and_layout(vpath, consts)
    _print_audit(slug, audit, show_map=not args.no_map)

    if args.render:
        brc, brout = run_headless_blender(asset_dir, files)
        if brc != 0:
            print(f"[BLENDER FAIL]\n{brout}", file=sys.stderr)
            return brc
        for ln in brout.splitlines():
            if ln.strip():
                print(ln)

    if not args.no_sheet and files["renders_dir"] and files["renders_dir"].is_dir():
        header = (
            f"{slug} | {'x'.join(map(str, audit['dimensions_whd']))} | "
            f"{audit['total_blocks']:,} blk | PvP {audit['pvp_open_pct']}% | "
            f"{'7/7 PASS' if val['all_passed'] else 'FAIL'}"
        )
        sp = make_contact_sheet(files["renders_dir"], header_text=header)
        if sp:
            print(f"[SHEET] {sp}")

    if args.sync_readme:
        changed = sync_readme_stats(slug, audit, val["all_passed"])
        print(f"[README] {'updated' if changed else 'already up-to-date'} ({ASSETS_README})")

    print(f"[DONE] {slug} in {time.perf_counter() - t0:.2f}s | ALL_PASSED={val['all_passed']}")
    return 0 if val["all_passed"] else 1


def _cmd_sheet(args: argparse.Namespace) -> int:
    p = Path(args.target)
    if p.is_dir() and any(p.glob("Cam_*.png")):
        rdir = p
        slug = p.parent.parent.name if p.parent.name == "output" else p.name
    else:
        asset_dir = resolve_asset_dir(args.target)
        rdir = asset_dir / "output" / "renders"
        slug = asset_dir.name
    out = Path(args.out) if args.out else (rdir / "contact_sheet.png")
    sp = make_contact_sheet(rdir, out_path=out, cols=args.cols, tile_w=args.tile_w, header_text=args.header or slug)
    if not sp:
        print(f"[ERROR] No render PNGs found in {rdir}", file=sys.stderr)
        return 1
    print(f"[SHEET] {sp} ({sp.stat().st_size:,} bytes)")
    return 0


def _cmd_watch(args: argparse.Namespace) -> int:
    asset_dir = resolve_asset_dir(args.asset)
    print(f"[WATCH] Watching {asset_dir} (*.py) every {args.interval}s — Ctrl+C to stop (0 LLM tokens!)")

    def _snap() -> Dict[str, float]:
        return {str(p): p.stat().st_mtime for p in asset_dir.glob("*.py")}

    prev = _snap()
    try:
        while True:
            time.sleep(args.interval)
            cur = _snap()
            if cur != prev:
                changed = [Path(k).name for k, v in cur.items() if prev.get(k) != v]
                prev = cur
                print(f"\n[WATCH] Changed: {', '.join(changed)} — rebuilding...")
                _cmd_run(args)
    except KeyboardInterrupt:
        print("\n[WATCH] Stopped.")
    return 0


def _cmd_live_snippet(args: argparse.Namespace) -> int:
    asset_dir = resolve_asset_dir(args.asset)
    print(
        f'import sys, importlib; sys.path.insert(0, r"{SCRIPT_DIR}"); '
        f'import mc_asset_loop; importlib.reload(mc_asset_loop); '
        f'result = mc_asset_loop.live_rebuild(r"{asset_dir}", sync_readme={args.sync_readme})'
    )
    return 0


def main(argv: Optional[Sequence[str]] = None) -> int:
    parser = argparse.ArgumentParser(
        description="Zero-token local Minecraft Blender asset pipeline (inspect, build+validate+PvP audit, headless render, 6-view contact sheet, README sync, watch, live MCP rebuild)."
    )
    sub = parser.add_subparsers(dest="cmd", required=True)

    p_ins = sub.add_parser("inspect", help="Compact AST summary + PvP/gen-symmetry audit + ASCII layout map (replaces 10+ read_file calls)")
    p_ins.add_argument("asset", help="Asset slug or path")
    p_ins.add_argument("--no-map", action="store_true", help="Omit ASCII top-down map")
    p_ins.set_defaults(func=_cmd_inspect)

    p_run = sub.add_parser("run", help="Run build -> 7-point validate -> PvP audit -> optional headless Blender render -> contact sheet -> README sync")
    p_run.add_argument("asset", help="Asset slug or path")
    p_run.add_argument("--render", action="store_true", help="Also run headless Steam Blender to update .blend, .glb, and all 6 camera PNGs")
    p_run.add_argument("--no-sheet", action="store_true", help="Skip stitching contact_sheet.png")
    p_run.add_argument("--no-map", action="store_true", help="Omit ASCII top-down map")
    p_run.add_argument("--sync-readme", action="store_true", help="Sync stats row in workspace/BlenderAssets/README.md")
    p_run.add_argument("--no-architectural", action="store_true", help="Skip architectural checks in mc_voxel_validate")
    p_run.set_defaults(func=_cmd_run)

    p_sh = sub.add_parser("sheet", help="Stitch camera render PNGs into one labeled 3x2 contact sheet (6x fewer image reads)")
    p_sh.add_argument("target", help="Asset slug, asset dir, or renders dir")
    p_sh.add_argument("--out", help="Output PNG path (defaults to <renders_dir>/contact_sheet.png)")
    p_sh.add_argument("--cols", type=int, default=3, help="Grid columns (default: 3)")
    p_sh.add_argument("--tile-w", type=int, default=480, help="Width per tile in px (default: 480)")
    p_sh.add_argument("--header", default="", help="Optional header banner text")
    p_sh.set_defaults(func=_cmd_sheet)

    p_w = sub.add_parser("watch", help="Watch *.py in an asset dir and auto-run local build/validate/render/sheet at 0 tokens")
    p_w.add_argument("asset", help="Asset slug or path")
    p_w.add_argument("--render", action="store_true", help="Also headless-render on every save")
    p_w.add_argument("--no-sheet", action="store_true", help="Skip contact sheet")
    p_w.add_argument("--no-map", action="store_true", help="Omit ASCII map")
    p_w.add_argument("--sync-readme", action="store_true", help="Sync README stats on every save")
    p_w.add_argument("--no-architectural", action="store_true", help="Skip architectural checks")
    p_w.add_argument("--interval", type=float, default=1.0, help="Poll interval in seconds (default: 1.0)")
    p_w.set_defaults(func=_cmd_watch)

    p_ls = sub.add_parser("live-snippet", help="Print a 1-line live Blender MCP rebuild snippet")
    p_ls.add_argument("asset", help="Asset slug or path")
    p_ls.add_argument("--sync-readme", action="store_true")
    p_ls.set_defaults(func=_cmd_live_snippet)

    args = parser.parse_args(argv)
    return int(args.func(args))


if __name__ == "__main__":
    raise SystemExit(main())
