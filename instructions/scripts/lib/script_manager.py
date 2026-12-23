"""Auto-placement, scaffolding, syntax check, smoke test, registry, and runner for learned Python tools."""
from __future__ import annotations

import ast
import json
import re
import subprocess
import sys
from pathlib import Path

from .paths import (
    DOCS_DIR,
    RULES_DIR,
    SKILLS_DIR,
    TOOLS_DIR,
    TOOLS_REGISTRY_PATH,
    rel,
    resolve_workspace_project,
)
from .rules_learn import (
    _tokenize,
    _score_file_for_profile,
    cmd_learn_apply,
    cmd_learn_upsert,
    get_target_aliases,
)

SLUG_RE = re.compile(r"^[a-z][a-z0-9_]*$")
META_RE = re.compile(r"^@(tool|scope|summary|usage|triggers):\s*(.+?)\s*$", re.MULTILINE)


def normalize_slug(name: str) -> str:
    """Normalize a script name into safe snake_case."""
    cleaned = name.strip()
    if not cleaned:
        raise ValueError("Script name cannot be empty.")
    if any(ch in cleaned for ch in ("/", "\\", "..")):
        raise ValueError(f"Script name must not contain path separators: '{name}'")
    if cleaned.endswith(".py"):
        cleaned = cleaned[:-3]
    cleaned = re.sub(r"[^a-zA-Z0-9]+", "_", cleaned).strip("_").lower()
    if not SLUG_RE.match(cleaned):
        raise ValueError(
            f"Invalid script name '{name}' (normalized: '{cleaned}'). Must start with a letter and use a-z, 0-9, _."
        )
    return cleaned


def _auto_detect_scope(summary: str, triggers: str) -> str:
    text = f"{summary} {triggers}".strip()
    tokens = set(_tokenize(text, drop_stopwords=True))
    if not tokens:
        return "general"

    profile = {tok: 2 for tok in tokens}
    best_scope = "general"
    best_score = 0

    # Check skills first (strong signal when skill name or SKILL.md matches)
    if SKILLS_DIR.is_dir():
        for skill_dir in sorted(SKILLS_DIR.iterdir()):
            skill_md = skill_dir / "SKILL.md"
            if not (skill_dir.is_dir() and skill_md.is_file()):
                continue
            s_name = skill_dir.name.lower()
            raw = skill_md.read_text(encoding="utf-8", errors="replace")
            name_toks = set(_tokenize(s_name.replace("-", " "), drop_stopwords=True))
            body_toks = set(_tokenize(raw, drop_stopwords=True))
            score = 0
            for tok in tokens:
                if tok in name_toks:
                    score += 8
                elif tok in body_toks:
                    score += 1
            if score > best_score and score >= 6:
                best_score = score
                best_scope = f"skill:{s_name}"

    # Check rule categories
    if RULES_DIR.is_dir():
        for rule_md in sorted(RULES_DIR.glob("*.md")):
            alias = rule_md.stem.lower()
            score = _score_file_for_profile(alias, rule_md, profile)
            if score > best_score and score >= 6:
                best_score = score
                best_scope = alias

    return best_scope


def resolve_script_destination(
    name: str,
    scope: str = "auto",
    summary: str = "",
    triggers: str = "",
) -> tuple[str, Path, str | None]:
    """Return (resolved_scope, destination_py_path, default_link_target)."""
    slug = normalize_slug(name)
    sc = (scope or "auto").strip().lower()
    if sc == "auto":
        sc = _auto_detect_scope(summary, triggers)

    if sc.startswith("skill:"):
        skill_name = sc.split(":", 1)[1].strip()
        skill_dir = SKILLS_DIR / skill_name
        if not (skill_dir / "SKILL.md").is_file():
            raise FileNotFoundError(f"Unknown skill '{skill_name}' (missing {rel(skill_dir / 'SKILL.md')}).")
        return f"skill:{skill_name}", skill_dir / "scripts" / f"{slug}.py", f"skill:{skill_name}"

    if sc.startswith("project:"):
        proj_name = scope.strip().split(":", 1)[1].strip()
        proj_dir = resolve_workspace_project(proj_name)
        return f"project:{proj_dir.name}", proj_dir / "scripts" / f"{slug}.py", None

    if sc == "general":
        return "general", TOOLS_DIR / "general" / f"{slug}.py", "build-tooling"

    aliases = get_target_aliases()
    if sc in aliases:
        target_path = aliases[sc]
        if target_path.parent.resolve() in (RULES_DIR.resolve(), DOCS_DIR.resolve()):
            return sc, TOOLS_DIR / sc / f"{slug}.py", sc
        # Reference doc inside a skill -> place in that skill's scripts dir
        for parent in target_path.parents:
            if parent.parent.resolve() == SKILLS_DIR.resolve():
                s_name = parent.name.lower()
                return f"skill:{s_name}", parent / "scripts" / f"{slug}.py", sc
        return sc, TOOLS_DIR / sc / f"{slug}.py", sc

    # Fallback check for explicit rule/doc stem
    if (RULES_DIR / f"{sc}.md").is_file() or (DOCS_DIR / f"{sc}.md").is_file():
        return sc, TOOLS_DIR / sc / f"{slug}.py", sc

    valid = sorted(k for k in aliases if not k.startswith("skill:") or "/" not in k)
    raise ValueError(
        f"Unknown scope '{scope}'. Use: auto, general, project:<Name>, skill:<name>, or one of: {', '.join(valid)}"
    )


def _format_header(slug: str, scope: str, summary: str, usage: str, triggers: str) -> str:
    sum_line = (summary.strip() or f"Helper tool: {slug}").replace('"""', "'\"\"'")
    lines = [
        f'"""{sum_line}',
        "",
        f"@tool: {slug}",
        f"@scope: {scope}",
        f"@summary: {sum_line}",
    ]
    if usage.strip():
        lines.append(f"@usage: {usage.strip()}")
    if triggers.strip():
        lines.append(f"@triggers: {triggers.strip()}")
    lines.append('"""')
    return "\n".join(lines)


def _bootstrap_snippet() -> str:
    return (
        "from __future__ import annotations\n\n"
        "import argparse\n"
        "import sys\n"
        "from pathlib import Path\n\n"
        'if hasattr(sys.stdout, "reconfigure"):\n'
        '    sys.stdout.reconfigure(encoding="utf-8", errors="replace")\n'
        'if hasattr(sys.stderr, "reconfigure"):\n'
        '    sys.stderr.reconfigure(encoding="utf-8", errors="replace")\n\n'
        "# Ensure instructions/scripts is importable regardless of script depth.\n"
        "_HERE = Path(__file__).resolve()\n"
        "for _parent in _HERE.parents:\n"
        '    _cand = _parent / "instructions" / "scripts"\n'
        '    if (_cand / "lib").is_dir():\n'
        "        if str(_cand) not in sys.path:\n"
        "            sys.path.insert(0, str(_cand))\n"
        "        break\n"
        '    if (_parent / "lib").is_dir() and _parent.name == "scripts":\n'
        "        if str(_parent) not in sys.path:\n"
        "            sys.path.insert(0, str(_parent))\n"
        "        break\n"
    )


def build_script_source(
    slug: str,
    scope: str,
    summary: str,
    usage: str = "",
    triggers: str = "",
    body: str | None = None,
) -> str:
    """Build valid Python source with @tool metadata header and UTF-8 / sys.path bootstrap."""
    header = _format_header(slug, scope, summary, usage, triggers)

    if body and body.strip():
        raw_body = body.strip("\r\n")
        if 'if __name__ == "__main__"' in raw_body or "if __name__ == '__main__'" in raw_body:
            # Inject metadata header only if not already annotated.
            if "@tool:" in raw_body:
                source = raw_body + "\n"
            else:
                lines = raw_body.splitlines()
                insert_idx = 0
                if lines and lines[0].startswith("#!"):
                    insert_idx = 1
                prefix = "\n".join(lines[:insert_idx])
                rest = "\n".join(lines[insert_idx:])
                if prefix:
                    source = f"{prefix}\n{header}\n\n{rest}\n"
                else:
                    source = f"{header}\n\n{rest}\n"
            ast.parse(source)
            return source

        indented = "\n".join(f"    {line}" if line.strip() else "" for line in raw_body.splitlines())
        source = (
            f"{header}\n"
            f"{_bootstrap_snippet()}\n\n"
            "def run(args: argparse.Namespace) -> int:\n"
            f"{indented}\n"
            "    return 0\n\n\n"
            "def main() -> int:\n"
            f'    parser = argparse.ArgumentParser(prog="{slug}", description={summary.strip()!r})\n'
            "    args = parser.parse_args()\n"
            "    return run(args)\n\n\n"
            'if __name__ == "__main__":\n'
            "    raise SystemExit(main())\n"
        )
        ast.parse(source)
        return source

    source = (
        f"{header}\n"
        f"{_bootstrap_snippet()}\n\n"
        "def run(args: argparse.Namespace) -> int:\n"
        f'    print("{slug}: ready (implement run() in {{}} )".format(Path(__file__).name))\n'
        "    return 0\n\n\n"
        "def main() -> int:\n"
        f'    parser = argparse.ArgumentParser(prog="{slug}", description={summary.strip()!r})\n'
        "    args = parser.parse_args()\n"
        "    return run(args)\n\n\n"
        'if __name__ == "__main__":\n'
        "    raise SystemExit(main())\n"
    )
    ast.parse(source)
    return source


def _parse_tool_metadata(path: Path, default_scope: str) -> dict[str, str]:
    text = path.read_text(encoding="utf-8", errors="replace")
    meta: dict[str, str] = {}
    for m in META_RE.finditer(text[:2000]):
        meta[m.group(1)] = m.group(2).strip()

    summary = meta.get("summary", "")
    if not summary:
        try:
            tree = ast.parse(text)
            doc = ast.get_docstring(tree) or ""
            summary = doc.splitlines()[0].strip() if doc.splitlines() else ""
        except SyntaxError:
            summary = ""

    return {
        "name": meta.get("tool", path.stem),
        "scope": meta.get("scope", default_scope),
        "path": rel(path),
        "summary": summary or path.stem,
        "usage": meta.get("usage", ""),
        "triggers": meta.get("triggers", ""),
    }


def _discover_tools_on_disk() -> dict[str, dict[str, str]]:
    tools: dict[str, dict[str, str]] = {}

    if TOOLS_DIR.is_dir():
        for py in sorted(TOOLS_DIR.glob("*/*.py")):
            if py.name == "__init__.py" or py.name.startswith("_"):
                continue
            scope = py.parent.name.lower()
            entry = _parse_tool_metadata(py, default_scope=scope)
            tools[entry["name"]] = entry

    if SKILLS_DIR.is_dir():
        for py in sorted(SKILLS_DIR.glob("*/scripts/*.py")):
            if py.name == "__init__.py" or py.name.startswith("_"):
                continue
            skill_name = py.parent.parent.name.lower()
            entry = _parse_tool_metadata(py, default_scope=f"skill:{skill_name}")
            tools[entry["name"]] = entry

    return dict(sorted(tools.items()))


def load_registry() -> dict[str, dict[str, str]]:
    if not TOOLS_REGISTRY_PATH.is_file():
        return sync_registry_data()
    try:
        data = json.loads(TOOLS_REGISTRY_PATH.read_text(encoding="utf-8"))
        tools = data.get("tools", {})
        if isinstance(tools, dict):
            return tools
    except (OSError, json.JSONDecodeError):
        pass
    return sync_registry_data()


def sync_registry_data() -> dict[str, dict[str, str]]:
    tools = _discover_tools_on_disk()
    TOOLS_DIR.mkdir(parents=True, exist_ok=True)
    payload = {"tools": tools}
    TOOLS_REGISTRY_PATH.write_text(json.dumps(payload, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    return tools


def register_tool(entry: dict[str, str]) -> None:
    tools = load_registry()
    tools[entry["name"]] = entry
    TOOLS_DIR.mkdir(parents=True, exist_ok=True)
    TOOLS_REGISTRY_PATH.write_text(
        json.dumps({"tools": dict(sorted(tools.items()))}, indent=2, sort_keys=True) + "\n",
        encoding="utf-8",
    )


def _smoke_test(script_path: Path) -> tuple[bool, str]:
    try:
        proc = subprocess.run(
            [sys.executable, str(script_path), "--help"],
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=10,
        )
    except subprocess.TimeoutExpired:
        return False, "smoke test timed out after 10s"
    except OSError as exc:
        return False, str(exc)

    if proc.returncode != 0:
        detail = (proc.stderr or proc.stdout).strip().splitlines()
        msg = detail[-1] if detail else f"exit {proc.returncode}"
        return False, f"--help exited {proc.returncode}: {msg}"
    return True, "ok"


def _link_tool_to_docs(
    slug: str,
    script_path: Path,
    link_target: str,
    summary: str,
    usage: str,
    rule_topic: str | None,
    rule_section: str,
    why: str | None,
    dry_run: bool,
) -> int:
    topic = (rule_topic or f"Helper `{slug}`").strip()
    run_cmd = f"python3.15 instructions/scripts/ag.py tool run {slug}"
    if usage.strip():
        run_cmd += f" {usage.strip()}"
    rule_text = f"Use `{run_cmd}` (`{rel(script_path)}`) — {summary.strip()}"
    why_text = (why or "Replaces high-token repeated steps with a local Python script.").strip()

    if link_target.startswith("skill:"):
        return cmd_learn_upsert(
            target=link_target,
            section="Scripts",
            topic=topic,
            rule=rule_text,
            why=why_text,
            mode="auto",
            create_section=True,
            dry_run=dry_run,
        )

    rc = cmd_learn_apply(
        topic=topic,
        rule=rule_text,
        why=why_text,
        target=link_target,
        section=rule_section,
        mode="auto",
        create_section=(rule_section.strip().lower() != "auto"),
        dry_run=dry_run,
    )
    if rc != 0 and rule_section.strip().lower() == "auto":
        # Fall back to creating a dedicated Helper Scripts section cleanly.
        return cmd_learn_upsert(
            target=link_target,
            section="Helper Scripts",
            topic=topic,
            rule=rule_text,
            why=why_text,
            mode="auto",
            create_section=True,
            dry_run=dry_run,
        )
    return rc


def cmd_script_locate(name: str, scope: str = "auto", summary: str = "", triggers: str = "") -> int:
    resolved_scope, dest, _ = resolve_script_destination(name, scope=scope, summary=summary, triggers=triggers)
    print(f"{resolved_scope} -> {rel(dest)}")
    return 0


def cmd_script_new(
    name: str,
    scope: str = "auto",
    summary: str = "",
    usage: str = "",
    triggers: str = "",
    body: str | None = None,
    rule_target: str | None = None,
    rule_section: str = "auto",
    rule_topic: str | None = None,
    why: str | None = None,
    no_link: bool = False,
    overwrite: bool = False,
    dry_run: bool = False,
) -> int:
    slug = normalize_slug(name)
    sum_clean = summary.strip() or f"Local helper script {slug}"
    resolved_scope, dest, default_link = resolve_script_destination(
        slug, scope=scope, summary=sum_clean, triggers=triggers
    )

    if dest.exists() and not overwrite and not dry_run:
        print(f"Error: script already exists at {rel(dest)} (pass --overwrite to replace).")
        return 1

    try:
        source = build_script_source(
            slug=slug,
            scope=resolved_scope,
            summary=sum_clean,
            usage=usage,
            triggers=triggers,
            body=body,
        )
    except SyntaxError as exc:
        print(f"Error: generated Python syntax invalid at L{exc.lineno}: {exc.msg}")
        return 1

    if dry_run:
        link_info = "no-link" if (no_link or resolved_scope.startswith("project:")) else (rule_target or default_link or "none")
        print(f"[DRY-RUN SCRIPT] {resolved_scope} -> {rel(dest)} | link={link_info}")
        return 0

    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_text(source, encoding="utf-8", newline="\n")

    ok, msg = _smoke_test(dest)
    if not ok:
        print(f"[WARN] {rel(dest)} written, but smoke test failed: {msg}")
        return 1

    is_project = resolved_scope.startswith("project:")
    if not is_project:
        entry = {
            "name": slug,
            "scope": resolved_scope,
            "path": rel(dest),
            "summary": sum_clean,
            "usage": usage.strip(),
            "triggers": triggers.strip(),
        }
        register_tool(entry)

    print(f"[SCRIPT] {rel(dest)} | scope={resolved_scope} | smoke={msg} | run: ag.py tool run {slug}")

    link_dest = None if (no_link or is_project) else (rule_target or default_link)
    if link_dest:
        _link_tool_to_docs(
            slug=slug,
            script_path=dest,
            link_target=link_dest,
            summary=sum_clean,
            usage=usage,
            rule_topic=rule_topic,
            rule_section=rule_section,
            why=why,
            dry_run=False,
        )
    return 0


def cmd_tool_sync() -> int:
    tools = sync_registry_data()
    print(f"[SYNC] {len(tools)} tools indexed -> {rel(TOOLS_REGISTRY_PATH)}")
    return 0


def cmd_tool_list(scope: str | None = None, query: str | None = None) -> int:
    tools = load_registry()
    if not tools:
        print("No registered tools found. Run `ag.py tool sync` or create one with `ag.py script new`.")
        return 0
    scope_low = scope.strip().lower() if scope else ""
    q_low = query.strip().lower() if query else ""
    shown = 0
    for name, entry in sorted(tools.items()):
        sc = entry.get("scope", "")
        summary = entry.get("summary", "")
        triggers = entry.get("triggers", "")
        if scope_low and scope_low not in sc.lower():
            continue
        if q_low and q_low not in f"{name} {sc} {summary} {triggers}".lower():
            continue
        print(f"[{sc}] {name} -> {entry.get('path', '')} | {summary}")
        shown += 1
    if shown == 0:
        print("No tools matched the filter.")
    return 0


def cmd_tool_run(name: str, forwarded_args: list[str]) -> int:
    tools = load_registry()
    key = name.strip()
    entry = tools.get(key)
    if entry is None:
        # Self-heal once by rescanning disk.
        tools = sync_registry_data()
        entry = tools.get(key)
    if entry is None:
        slug = key.lower().replace("-", "_")
        entry = tools.get(slug)
    if entry is None:
        print(f"Error: tool '{name}' not found. Run `ag.py tool list` to see available tools.", file=sys.stderr)
        return 1

    script_rel = entry.get("path", "")
    # Resolve relative to repo root via TOOLS_DIR (scripts/tools -> instructions/scripts -> root)
    root_dir = TOOLS_DIR.parent.parent.parent
    script_path = Path(script_rel)
    if not script_path.is_absolute():
        script_path = root_dir / script_rel
    if not script_path.is_file():
        print(f"Error: tool script missing on disk: {script_rel}. Run `ag.py tool sync`.", file=sys.stderr)
        return 1

    proc = subprocess.run([sys.executable, str(script_path), *forwarded_args])
    return proc.returncode
