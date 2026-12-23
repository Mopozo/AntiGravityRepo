"""Compact local Java codebase reader: map, outline, slice, and find."""
from __future__ import annotations

import json
import re
import xml.etree.ElementTree as ET
from pathlib import Path

from .java_parser import JavaFileSummary, extract_slice, parse_java_file
from .paths import EXCLUDED_DIRS, WORKSPACE_DIR, rel, resolve_workspace_project

LINE_RANGE_RE = re.compile(r"^[lL]?(\d+)(?:\s*-\s*[lL]?(\d+))?$")
TEXT_EXTS = {".java", ".xml", ".gradle", ".properties", ".json", ".yml", ".yaml", ".md"}


def _iter_files(root: Path, exts: set[str] | None = None):
    for p in sorted(root.rglob("*")):
        if not p.is_file():
            continue
        try:
            parts = p.relative_to(root).parts
        except ValueError:
            parts = p.parts
        if any(part in EXCLUDED_DIRS for part in parts):
            continue
        if exts is None or p.suffix.lower() in exts:
            yield p


def _detect_project_kind(proj: Path) -> str:
    has_pom = (proj / "pom.xml").is_file()
    has_gradle = (proj / "build.gradle").is_file() or (proj / "build.gradle.kts").is_file()
    has_fabric = (proj / "src" / "main" / "resources" / "fabric.mod.json").is_file()
    has_plugin = (proj / "src" / "main" / "resources" / "plugin.yml").is_file()
    if (proj / "mod").is_dir() and (proj / "plugin").is_dir():
        return "Bridge (Mod+Plugin)"
    if has_fabric:
        return "Fabric Mod"
    if has_plugin and has_pom:
        return "Paper Maven"
    if has_plugin:
        return "Paper Plugin"
    if has_pom:
        return "Java/Maven"
    if has_gradle:
        return "Java/Gradle"
    if (proj / ".idea").is_dir() and not any(_iter_files(proj, {".java"})):
        return "IDEA-only (empty)"
    return "Other"


def _read_props(path: Path) -> dict[str, str]:
    props: dict[str, str] = {}
    if not path.is_file():
        return props
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        k, v = line.split("=", 1)
        props[k.strip()] = v.strip()
    return props


def _extract_project_metadata(proj: Path) -> list[str]:
    notes: list[str] = []
    pom = proj / "pom.xml"
    if pom.is_file():
        try:
            tree = ET.parse(pom)
            root = tree.getroot()
            ns = ""
            if root.tag.startswith("{"):
                ns = root.tag.split("}", 1)[0] + "}"
            gid = root.findtext(f"{ns}groupId", default="?")
            aid = root.findtext(f"{ns}artifactId", default="?")
            ver = root.findtext(f"{ns}version", default="?")
            deps = []
            for dep in root.findall(f".//{ns}dependency"):
                da = dep.findtext(f"{ns}artifactId", default="")
                dv = dep.findtext(f"{ns}version", default="")
                if da:
                    deps.append(f"{da}:{dv}" if dv else da)
            notes.append(f"Maven: {gid}:{aid}:{ver}" + (f" | deps: {', '.join(deps[:6])}" if deps else ""))
        except ET.ParseError:
            pass

    plugin_yml = proj / "src" / "main" / "resources" / "plugin.yml"
    if plugin_yml.is_file():
        info: list[str] = []
        for line in plugin_yml.read_text(encoding="utf-8", errors="replace").splitlines():
            for key in ("name:", "main:", "api-version:", "depend:", "softdepend:"):
                if line.strip().startswith(key):
                    info.append(line.strip())
        if info:
            notes.append("plugin.yml: " + " | ".join(info))

    gprops = _read_props(proj / "gradle.properties")
    if gprops:
        keys = ("minecraft_version", "loader_version", "fabric_api_version", "group", "version")
        parts = [f"{k}={gprops[k]}" for k in keys if k in gprops]
        if parts:
            notes.append("Gradle: " + ", ".join(parts))

    fmj = proj / "src" / "main" / "resources" / "fabric.mod.json"
    if fmj.is_file():
        try:
            data = json.loads(fmj.read_text(encoding="utf-8", errors="replace"))
            ep = data.get("entrypoints", {})
            ep_str = ", ".join(f"{k}={','.join(v) if isinstance(v, list) else v}" for k, v in ep.items())
            notes.append(f"fabric.mod.json: id={data.get('id', '?')} | name={data.get('name', '?')}" + (f" | entrypoints: {ep_str}" if ep_str else ""))
        except json.JSONDecodeError:
            pass

    for doc_name in ("ARCHITECTURE.md", "FEATURE_INDEX.md"):
        doc = proj / doc_name
        if doc.is_file():
            notes.append(f"Index doc: {rel(doc)}")
    return notes


def cmd_map(project: str | None = None, filter_pat: str | None = None) -> int:
    if project is None:
        if not WORKSPACE_DIR.is_dir():
            print("No workspace/ directory found.")
            return 1
        print(f"{'PROJECT':<24} {'KIND':<20} {'JAVA':>5} {'LOC':>7}")
        print("-" * 60)
        for child in sorted(WORKSPACE_DIR.iterdir()):
            if not child.is_dir():
                continue
            java_files = list(_iter_files(child, {".java"}))
            loc = 0
            for jf in java_files:
                try:
                    raw = jf.read_text(encoding="utf-8", errors="replace")
                    loc += raw.count("\n") + (1 if raw and not raw.endswith("\n") else 0)
                except OSError:
                    pass
            kind = _detect_project_kind(child)
            print(f"{child.name:<24} {kind:<20} {len(java_files):>5} {loc:>7}")
        return 0

    proj = resolve_workspace_project(project)
    print(f"PROJECT: {proj.name} ({_detect_project_kind(proj)}) | {rel(proj)}")
    for note in _extract_project_metadata(proj):
        print(f"  {note}")

    f_low = filter_pat.lower() if filter_pat else None
    java_files = list(_iter_files(proj, {".java"}))
    shown = 0
    for jf in java_files:
        r = rel(jf)
        if f_low and f_low not in r.lower():
            continue
        summary = parse_java_file(jf)
        top_types = [m for m in summary.members if m.kind == "type" and not m.owner]
        sig = top_types[0].signature if top_types else "(no top-level type)"
        print(f"  {r} ({summary.line_count}L) :: {sig}")
        shown += 1
    print(f"Total shown: {shown}/{len(java_files)} .java files")
    return 0


def _resolve_java_file(target: str, project: str | None = None) -> Path:
    p = Path(target)
    if p.is_file():
        return p.resolve()
    name = target if target.endswith(".java") else f"{target}.java"
    name_low = name.lower()
    stem_low = Path(name).stem.lower()
    search_roots = [resolve_workspace_project(project)] if project else [WORKSPACE_DIR]
    exact: list[Path] = []
    partial: list[Path] = []
    for root in search_roots:
        for jf in _iter_files(root, {".java"}):
            fn_low = jf.name.lower()
            if fn_low == name_low:
                exact.append(jf)
            elif stem_low in fn_low:
                partial.append(jf)
    hits = exact if exact else partial
    if len(hits) == 1:
        return hits[0]
    if not hits:
        raise FileNotFoundError(f"Java file '{target}' not found" + (f" in {project}." if project else " in workspace/."))
    opts = "\n".join(f"  - {rel(h)}" for h in hits[:15])
    raise ValueError(f"Multiple matches for '{target}':\n{opts}")


def cmd_outline(
    target: str,
    project: str | None = None,
    public_only: bool = False,
    include_fields: bool = False,
) -> int:
    jf = _resolve_java_file(target, project)
    summary = parse_java_file(jf)
    print(f"{rel(jf)} ({summary.line_count} lines) | pkg {summary.package or '(default)'}")
    for m in summary.members:
        if m.kind == "field" and not include_fields:
            continue
        if public_only and m.kind != "type" and not m.is_public_or_protected:
            continue
        indent = "  " if m.owner else ""
        if m.kind == "type":
            tag = ""
        elif m.kind == "enum_const":
            tag = "[enum] "
        elif m.kind == "ctor":
            tag = "[ctor] "
        elif m.kind == "field":
            tag = "[field] "
        else:
            tag = ""
        rng = f"L{m.start_line}" if m.start_line == m.end_line else f"L{m.start_line}-{m.end_line}"
        print(f"{indent}{rng:<11} {tag}{m.signature}")
    return 0


def cmd_slice(
    target: str,
    selector: str,
    project: str | None = None,
    context: int = 0,
) -> int:
    jf = _resolve_java_file(target, project)
    m_range = LINE_RANGE_RE.match(selector.strip())
    if m_range:
        start = int(m_range.group(1))
        end = int(m_range.group(2)) if m_range.group(2) else start
        print(f"{rel(jf)}:L{start}-{end}")
        print(extract_slice(jf, start, end, context=context))
        return 0

    summary: JavaFileSummary = parse_java_file(jf)
    sel = selector.strip()
    overload_idx = 0
    if "#" in sel:
        sel, idx_str = sel.rsplit("#", 1)
        overload_idx = max(1, int(idx_str))
    owner_filter: str | None = None
    name_query = sel
    if "." in sel:
        owner_filter, name_query = sel.rsplit(".", 1)
        owner_filter = owner_filter.lower()
    name_low = name_query.lower()

    exact = [
        m for m in summary.members
        if m.name.lower() == name_low
        and (owner_filter is None or m.owner.lower() == owner_filter)
    ]
    matches = exact if exact else [
        m for m in summary.members
        if name_low in m.name.lower()
        and (owner_filter is None or owner_filter in m.owner.lower())
    ]
    if not matches:
        print(f"No member matching '{selector}' in {rel(jf)}.")
        return 1

    if overload_idx > 0:
        if overload_idx > len(matches):
            print(f"Error: overload #{overload_idx} out of range (found {len(matches)}).")
            return 1
        matches = [matches[overload_idx - 1]]
    elif len(matches) > 3:
        print(f"Multiple matches for '{selector}' in {rel(jf)} (use name#N to select):")
        for i, m in enumerate(matches, 1):
            print(f"  #{i} L{m.start_line}-{m.end_line}: {m.signature}")
        return 0

    for m in matches:
        s = min(m.annot_start_line, m.start_line)
        print(f"{rel(jf)}:L{s}-{m.end_line} :: {m.signature}")
        print(extract_slice(jf, s, m.end_line, context=context))
    return 0


def cmd_find(project: str, query: str, kind: str = "decl", limit: int = 30) -> int:
    roots = (
        [WORKSPACE_DIR]
        if project.lower() == "all"
        else [resolve_workspace_project(project)]
    )
    q_low = query.lower()
    results: list[str] = []

    if kind == "text":
        for root in roots:
            for f in _iter_files(root, TEXT_EXTS):
                try:
                    lines = f.read_text(encoding="utf-8", errors="replace").splitlines()
                except OSError:
                    continue
                r = rel(f)
                for idx, line in enumerate(lines, 1):
                    if q_low in line.lower():
                        results.append(f"{r}:L{idx}  {line.strip()[:160]}")
                        if len(results) >= limit * 2:
                            break
    else:
        allowed_kinds = {
            "decl": {"type", "ctor", "method", "field", "enum_const"},
            "class": {"type"},
            "method": {"method", "ctor"},
            "field": {"field", "enum_const"},
        }.get(kind, {"type", "ctor", "method", "field", "enum_const"})
        for root in roots:
            for jf in _iter_files(root, {".java"}):
                summary = parse_java_file(jf)
                r = rel(jf)
                for m in summary.members:
                    if m.kind not in allowed_kinds:
                        continue
                    if q_low in m.name.lower() or q_low in m.signature.lower():
                        rng = f"L{m.start_line}" if m.start_line == m.end_line else f"L{m.start_line}-{m.end_line}"
                        results.append(f"{r}:{rng}  {m.signature}")

    if not results:
        print(f"No {kind} matches for '{query}' in {project}.")
        return 0
    for line in results[: max(1, limit)]:
        print(line)
    if len(results) > limit:
        print(f"... ({len(results) - limit} more matches; raise --limit or narrow query)")
    return 0
