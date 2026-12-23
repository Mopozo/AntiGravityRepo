"""Run Blender 5.x locally via headless Python (`bpy`) scripts with compact, zero-bloat stdout/JSON output.

@tool: blender_local
@scope: general
@summary: Run headless Blender 5.x Python (`bpy`) scripts locally with log filtering, `.blend` persistence, `.glb`/`.obj`/`.fbx`/`.stl` export, render helpers, and compact scene inspection
@usage: [script.py | --code "<bpy>" | --inspect] [--blend scene.blend] [--save out.blend] [--export out.glb] [--render out.png] [--factory-startup] [--args ...]
@triggers: blender, bpy, .blend, 3d model, glb export, headless blender
"""
from __future__ import annotations

import argparse
import glob
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import time
from pathlib import Path

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
if hasattr(sys.stderr, "reconfigure"):
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")

STEAM_BLENDER = r"C:\Program Files (x86)\Steam\steamapps\common\Blender\blender.exe"
NOISE_RE = re.compile(
    r"^(Blender \d+\.\d+|Read prefs:|Read blend:|Saved: |Info: Saved as |Fra:\d+ |Time: \d+|AL lib:|Warning: property |INFO Draco is available|INFO MeshOptimizer is available|\d{2}:\d{2}:\d{2} \| INFO: )"
)


def find_blender(override: str | None = None) -> str:
    candidates: list[str] = []
    if override:
        candidates.append(override)
    for env_key in ("GEMCAD_BLENDER_BIN", "BLENDER_PATH"):
        val = os.environ.get(env_key, "").strip()
        if val:
            candidates.append(val)
    candidates.append(STEAM_BLENDER)
    for pat in (
        r"C:\Program Files\Blender Foundation\Blender*\blender.exe",
        r"C:\Tools\Blender*\blender.exe",
    ):
        candidates.extend(sorted(glob.glob(pat), reverse=True))
    which = shutil.which("blender")
    if which:
        candidates.append(which)
    local_link = Path.home() / ".local" / "bin" / "blender.exe"
    if local_link.exists():
        candidates.append(str(local_link))

    for cand in candidates:
        p = Path(cand)
        if p.is_file():
            return str(p)
    raise FileNotFoundError(
        "Blender executable not found. Pass --blender <path> or set GEMCAD_BLENDER_BIN."
    )


HARNESS_CODE = r'''
import bpy
import json
import os
import sys
import traceback

cfg_path = os.environ["AG_BLENDER_CFG"]
with open(cfg_path, "r", encoding="utf-8") as _f:
    _cfg = json.load(_f)

script_args = _cfg.get("script_args", [])
sys.argv = [_cfg.get("script_label", "blender_task.py")] + script_args

try:
    if _cfg.get("clear_default"):
        for obj in list(bpy.data.objects):
            bpy.data.objects.remove(obj, do_unlink=True)

    user_script = _cfg.get("script_path")
    user_code = _cfg.get("inline_code")

    g_ns = {"__name__": "__main__", "bpy": bpy, "SCRIPT_ARGS": script_args}
    if user_script:
        g_ns["__file__"] = user_script
        with open(user_script, "r", encoding="utf-8") as _sf:
            _src = _sf.read()
        exec(compile(_src, user_script, "exec"), g_ns)
    elif user_code:
        exec(compile(user_code, "<inline_bpy>", "exec"), g_ns)

    export_path = _cfg.get("export_path")
    if export_path:
        os.makedirs(os.path.dirname(os.path.abspath(export_path)), exist_ok=True)
        ext = os.path.splitext(export_path)[1].lower()
        if ext in (".glb", ".gltf"):
            fmt = "GLB" if ext == ".glb" else "GLTF_SEPARATE"
            try:
                bpy.ops.export_scene.gltf(filepath=export_path, export_format=fmt, export_image_format="AUTO")
            except TypeError:
                bpy.ops.export_scene.gltf(filepath=export_path, export_format=fmt)
        elif ext == ".fbx":
            bpy.ops.export_scene.fbx(filepath=export_path)
        elif ext == ".obj":
            bpy.ops.wm.obj_export(filepath=export_path)
        elif ext == ".stl":
            if hasattr(bpy.ops.wm, "stl_export"):
                bpy.ops.wm.stl_export(filepath=export_path)
            else:
                bpy.ops.export_mesh.stl(filepath=export_path)
        elif ext in (".usd", ".usdc", ".usda"):
            bpy.ops.wm.usd_export(filepath=export_path)
        else:
            raise ValueError(f"Unsupported export extension: {ext}")

    save_path = _cfg.get("save_path")
    if save_path:
        os.makedirs(os.path.dirname(os.path.abspath(save_path)), exist_ok=True)
        bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(save_path))

    render_path = _cfg.get("render_path")
    if render_path:
        scene = bpy.context.scene
        os.makedirs(os.path.dirname(os.path.abspath(render_path)), exist_ok=True)
        engine = _cfg.get("engine")
        if engine:
            if engine.upper() == "EEVEE":
                for eng in ("BLENDER_EEVEE", "BLENDER_EEVEE_NEXT"):
                    try:
                        scene.render.engine = eng
                        break
                    except TypeError:
                        continue
            else:
                scene.render.engine = engine.upper()
        if _cfg.get("res_x"):
            scene.render.resolution_x = int(_cfg["res_x"])
        if _cfg.get("res_y"):
            scene.render.resolution_y = int(_cfg["res_y"])
        if _cfg.get("samples") and scene.render.engine == "CYCLES":
            scene.cycles.samples = int(_cfg["samples"])
        scene.render.filepath = os.path.abspath(render_path)
        bpy.ops.render.render(write_still=True)

    objs = []
    for o in list(bpy.data.objects)[:60]:
        entry = {
            "name": o.name,
            "type": o.type,
            "loc": [round(v, 4) for v in o.location],
            "dim": [round(v, 4) for v in o.dimensions],
        }
        if o.type == "MESH" and o.data is not None:
            entry["verts"] = len(o.data.vertices)
            entry["polys"] = len(o.data.polygons)
        objs.append(entry)

    summary = {
        "ok": True,
        "blender": bpy.app.version_string,
        "object_count": len(bpy.data.objects),
        "objects": objs,
    }
    if export_path:
        summary["exported"] = os.path.abspath(export_path)
    if save_path:
        summary["saved"] = os.path.abspath(save_path)
    if render_path:
        summary["rendered"] = os.path.abspath(render_path)

    with open(_cfg["result_path"], "w", encoding="utf-8") as _rf:
        json.dump(summary, _rf)
except Exception as exc:
    err_payload = {
        "ok": False,
        "error": f"{type(exc).__name__}: {exc}",
        "traceback": traceback.format_exc(limit=8),
    }
    with open(_cfg["result_path"], "w", encoding="utf-8") as _rf:
        json.dump(err_payload, _rf)
    sys.exit(1)
'''


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(
        prog="blender_local",
        description="Execute Blender 5.x Python (`bpy`) scripts locally with minimal token output.",
    )
    p.add_argument("script", nargs="?", help="Path to a local .py Blender script to execute.")
    p.add_argument("--code", "-c", help="Short inline Python (`bpy`) snippet (prefer a .py file for complex scripts).")
    p.add_argument("--inspect", action="store_true", help="Inspect scene objects without modifying anything.")
    p.add_argument("--version", action="store_true", help="Print detected Blender binary path and version.")
    p.add_argument("--blend", "-b", help="Input .blend file to open before running.")
    p.add_argument("--save", "-s", help="Save resulting .blend file to this path.")
    p.add_argument("--export", "-e", help="Export scene to .glb, .gltf, .fbx, .obj, .stl, or .usd.")
    p.add_argument("--render", "-r", help="Render still image to .png path.")
    p.add_argument("--engine", choices=["CYCLES", "EEVEE", "BLENDER_WORKBENCH"], help="Optional render engine override.")
    p.add_argument("--res", help="Optional render resolution WxH (e.g. 1280x960).")
    p.add_argument("--samples", type=int, help="Optional Cycles sample count.")
    p.add_argument("--clear", action="store_true", help="Clear default scene objects (Cube/Camera/Light) before running script.")
    p.add_argument("--no-factory", action="store_true", help="Load user preferences/addons instead of --factory-startup.")
    p.add_argument("--blender", help="Explicit path to blender.exe.")
    p.add_argument("--timeout", type=int, default=180, help="Subprocess timeout in seconds (default 180).")
    p.add_argument("--max-lines", type=int, default=35, help="Max filtered print/log lines returned (default 35).")
    p.add_argument("--json", action="store_true", help="Emit structured JSON summary.")
    p.add_argument("--args", nargs=argparse.REMAINDER, help="Extra arguments passed to script via SCRIPT_ARGS / sys.argv[1:].")
    return p


def main(argv: list[str] | None = None) -> int:
    parser = build_parser()
    ns = parser.parse_args(argv)

    try:
        blender_bin = find_blender(ns.blender)
    except FileNotFoundError as exc:
        print(f"[ERROR] {exc}", file=sys.stderr)
        return 1

    if ns.version:
        proc = subprocess.run([blender_bin, "--version"], capture_output=True, text=True, timeout=15)
        first_line = (proc.stdout or "").splitlines()[0] if proc.stdout else "unknown"
        print(f"{first_line} | {blender_bin}")
        return proc.returncode

    if not (ns.script or ns.code or ns.inspect or ns.export or ns.render or ns.save):
        parser.print_help()
        return 0

    script_path: str | None = None
    if ns.script:
        sp = Path(ns.script).resolve()
        if not sp.is_file():
            print(f"[ERROR] Script file not found: {sp}", file=sys.stderr)
            return 1
        script_path = str(sp)

    res_x = res_y = None
    if ns.res:
        m = re.match(r"^(\d+)x(\d+)$", ns.res.strip().lower())
        if not m:
            print(f"[ERROR] Invalid --res '{ns.res}' (expected WxH, e.g. 1280x960).", file=sys.stderr)
            return 1
        res_x, res_y = int(m.group(1)), int(m.group(2))

    with tempfile.TemporaryDirectory(prefix="ag_blender_") as tmp:
        tmp_dir = Path(tmp)
        harness_py = tmp_dir / "_harness.py"
        cfg_json = tmp_dir / "_cfg.json"
        res_json = tmp_dir / "_result.json"

        harness_py.write_text(HARNESS_CODE, encoding="utf-8")
        cfg = {
            "script_path": script_path,
            "script_label": Path(script_path).name if script_path else "inline_bpy.py",
            "inline_code": ns.code,
            "clear_default": bool(ns.clear),
            "save_path": str(Path(ns.save).resolve()) if ns.save else None,
            "export_path": str(Path(ns.export).resolve()) if ns.export else None,
            "render_path": str(Path(ns.render).resolve()) if ns.render else None,
            "engine": ns.engine,
            "res_x": res_x,
            "res_y": res_y,
            "samples": ns.samples,
            "script_args": ns.args or [],
            "result_path": str(res_json),
        }
        cfg_json.write_text(json.dumps(cfg), encoding="utf-8")

        cmd = [blender_bin, "--background"]
        if not ns.no_factory:
            cmd.append("--factory-startup")
        if ns.blend:
            bp = Path(ns.blend).resolve()
            if not bp.is_file():
                print(f"[ERROR] Input .blend file not found: {bp}", file=sys.stderr)
                return 1
            cmd.append(str(bp))
        cmd.extend(["--python-exit-code", "1", "--python", str(harness_py)])

        env = os.environ.copy()
        env["AG_BLENDER_CFG"] = str(cfg_json)

        t0 = time.perf_counter()
        try:
            proc = subprocess.run(
                cmd,
                capture_output=True,
                text=True,
                encoding="utf-8",
                errors="replace",
                env=env,
                timeout=ns.timeout,
            )
        except subprocess.TimeoutExpired:
            print(f"[ERROR] Blender timed out after {ns.timeout}s.", file=sys.stderr)
            return 124
        elapsed = round(time.perf_counter() - t0, 2)

        raw_lines = ((proc.stdout or "") + "\n" + (proc.stderr or "")).splitlines()
        clean_lines = [
            ln for ln in raw_lines
            if ln.strip() and not NOISE_RE.match(ln.strip()) and "Blender quit" not in ln
        ]
        if len(clean_lines) > ns.max_lines:
            clean_lines = clean_lines[: ns.max_lines] + [f"... ({len(clean_lines) - ns.max_lines} more lines truncated)"]

        result_data: dict = {}
        if res_json.is_file():
            try:
                result_data = json.loads(res_json.read_text(encoding="utf-8"))
            except Exception:
                result_data = {}

        result_data["elapsed_s"] = elapsed
        if clean_lines:
            result_data["logs"] = clean_lines

        if not result_data.get("ok", False) or proc.returncode != 0:
            if ns.json:
                print(json.dumps(result_data, indent=2))
            else:
                print(f"[BLENDER FAILED] exit={proc.returncode} ({elapsed}s)", file=sys.stderr)
                if result_data.get("traceback"):
                    print(result_data["traceback"].rstrip(), file=sys.stderr)
                elif clean_lines:
                    print("\n".join(clean_lines), file=sys.stderr)
            return proc.returncode or 1

        if ns.json:
            print(json.dumps(result_data, indent=2))
        else:
            parts = [
                f"[OK] Blender {result_data.get('blender', '')} ({elapsed}s)",
                f"objects={result_data.get('object_count', 0)}",
            ]
            for key in ("saved", "exported", "rendered"):
                if result_data.get(key):
                    parts.append(f"{key}={result_data[key]}")
            print(" | ".join(parts))
            for obj in result_data.get("objects", [])[:15]:
                mesh_info = f" ({obj['verts']}v/{obj['polys']}p)" if "verts" in obj else ""
                print(f"  - {obj['name']} [{obj['type']}]{mesh_info} dim={obj['dim']}")
            if clean_lines:
                print("--- script output ---")
                print("\n".join(clean_lines))
        return 0


if __name__ == "__main__":
    raise SystemExit(main())
