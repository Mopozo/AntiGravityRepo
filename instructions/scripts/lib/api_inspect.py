"""Live workspace library + cached SQLite JAR API inspector (MC 26.3, Fabric API, Paper)."""
from __future__ import annotations

import os
import re
import sqlite3
import subprocess
import zipfile
from concurrent.futures import ThreadPoolExecutor, as_completed
from datetime import datetime, timezone
from pathlib import Path

from .java_parser import parse_java_file
from .paths import API_DB_PATH, CACHE_DIR, EXCLUDED_DIRS, SHARED_LIBS, WORKSPACE_DIR, find_javap, rel

NOISY_PACKAGES = (
    "java.lang.",
    "java.util.function.",
    "java.util.stream.",
    "java.util.",
    "java.nio.file.",
    "java.io.",
    "net.minecraft.network.chat.",
    "net.minecraft.world.item.",
    "net.minecraft.world.entity.",
    "net.minecraft.resources.",
    "net.minecraft.core.",
    "org.bukkit.entity.",
    "org.bukkit.inventory.",
    "org.bukkit.",
    "org.jetbrains.annotations.",
    "com.mojang.brigadier.",
)
SHORTEN_RE = re.compile(
    r"(?<![A-Za-z0-9_])(" + "|".join(re.escape(p) for p in NOISY_PACKAGES) + r")"
)
ANON_CLASS_RE = re.compile(r"\$\d+")
JAVAP_CLASS_HEADER_RE = re.compile(
    r"^(?:public\s+|protected\s+|abstract\s+|final\s+|sealed\s+|non-sealed\s+|static\s+|strictfp\s+)*"
    r"(?:class|interface|enum|record|@interface)\s+([A-Za-z0-9_.$]+)"
)

CACHE_SOURCES = ("mc26", "fabric-api", "paper")
ALL_SOURCES = (*SHARED_LIBS.keys(), *CACHE_SOURCES)


def shorten_sig(sig: str, full: bool = False) -> str:
    if full:
        return sig
    return SHORTEN_RE.sub("", sig)


def _init_db(conn: sqlite3.Connection) -> None:
    conn.executescript(
        """
        CREATE TABLE IF NOT EXISTS sources (
            source TEXT PRIMARY KEY,
            jar_paths TEXT NOT NULL,
            class_count INTEGER NOT NULL,
            built_at TEXT NOT NULL
        );
        CREATE TABLE IF NOT EXISTS classes (
            source TEXT NOT NULL,
            fqcn TEXT NOT NULL,
            simple_name TEXT NOT NULL,
            package TEXT NOT NULL,
            header TEXT NOT NULL,
            members TEXT NOT NULL,
            PRIMARY KEY (source, fqcn)
        );
        CREATE INDEX IF NOT EXISTS idx_classes_simple ON classes(simple_name COLLATE NOCASE);
        CREATE INDEX IF NOT EXISTS idx_classes_fqcn ON classes(fqcn COLLATE NOCASE);
        CREATE INDEX IF NOT EXISTS idx_classes_source ON classes(source);
        """
    )


def _open_db(create: bool = False) -> sqlite3.Connection | None:
    if not create and not API_DB_PATH.is_file():
        return None
    if create:
        CACHE_DIR.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(str(API_DB_PATH))
    if create:
        _init_db(conn)
    return conn


def _latest_jar(candidates: list[Path]) -> Path | None:
    valid = [
        p for p in candidates
        if p.is_file()
        and not any(s in p.name for s in ("-sources", "-javadoc", ".backup"))
    ]
    if not valid:
        return None
    valid.sort(key=lambda p: p.stat().st_mtime, reverse=True)
    return valid[0]


def discover_jars(source: str, mc_version: str = "26.3") -> list[Path]:
    jars: list[Path] = []
    if source == "mc26":
        preferred = WORKSPACE_DIR / "MopoFabricLib" / ".gradle" / "loom-cache" / "minecraftMaven" / "net" / "minecraft"
        if preferred.is_dir():
            for mod_dir in sorted(preferred.iterdir()):
                if not mod_dir.is_dir():
                    continue
                ver_dir = mod_dir / mc_version
                if ver_dir.is_dir():
                    j = _latest_jar(list(ver_dir.glob("*.jar")))
                    if j:
                        jars.append(j)
        if not jars and WORKSPACE_DIR.is_dir():
            for j in sorted(WORKSPACE_DIR.glob(f"*/.gradle/loom-cache/minecraftMaven/net/minecraft/*/{mc_version}/*.jar")):
                if not any(s in j.name for s in ("-sources", "-javadoc", ".backup")):
                    jars.append(j)
        if not jars:
            loom_home = Path.home() / ".gradle" / "caches" / "fabric-loom"
            try:
                if loom_home.is_dir():
                    for j in loom_home.rglob(f"*{mc_version}*.jar"):
                        if not any(s in j.name for s in ("-sources", "-javadoc", ".backup")):
                            jars.append(j)
            except PermissionError:
                pass
        return jars

    if source == "fabric-api":
        root = Path.home() / ".gradle" / "caches" / "modules-2" / "files-2.1" / "net.fabricmc.fabric-api"
        try:
            if root.is_dir():
                for mod_dir in sorted(root.iterdir()):
                    if not mod_dir.is_dir() or mod_dir.name == "fabric-api":
                        continue
                    cands = list(mod_dir.rglob(f"*+{mc_version}.jar"))
                    if not cands:
                        cands = list(mod_dir.rglob("*.jar"))
                    j = _latest_jar(cands)
                    if j:
                        jars.append(j)
        except PermissionError:
            pass
        return jars

    if source == "paper":
        m2 = Path.home() / ".m2" / "repository"
        try:
            paper_dir = m2 / "io" / "papermc" / "paper" / "paper-api"
            if paper_dir.is_dir():
                cands = list(paper_dir.rglob(f"paper-api-*{mc_version}*.jar"))
                if not cands:
                    cands = list(paper_dir.rglob("paper-api-*.jar"))
                j = _latest_jar(cands)
                if j:
                    jars.append(j)
            for rel_dir in (
                ("com", "mojang", "brigadier", "brigadier"),
                ("net", "kyori", "adventure-api"),
                ("net", "kyori", "adventure-text-minimessage"),
            ):
                sub = m2.joinpath(*rel_dir)
                if sub.is_dir():
                    j = _latest_jar(list(sub.rglob("*.jar")))
                    if j:
                        jars.append(j)
        except PermissionError:
            pass
        return jars

    raise ValueError(f"Unknown cache source: {source}")


def _list_classes_in_jars(jars: list[Path]) -> list[str]:
    classes: set[str] = set()
    for jar in jars:
        try:
            with zipfile.ZipFile(jar, "r") as zf:
                for entry in zf.namelist():
                    if not entry.endswith(".class"):
                        continue
                    if entry.endswith(("module-info.class", "package-info.class")):
                        continue
                    if ANON_CLASS_RE.search(entry):
                        continue
                    classes.add(entry[:-6].replace("/", "."))
        except (OSError, zipfile.BadZipFile):
            continue
    return sorted(classes)


def _parse_javap_output(source: str, output: str) -> list[tuple[str, str, str, str, str]]:
    records: list[tuple[str, str, str, str, str]] = []
    cur_fqcn = ""
    cur_header = ""
    cur_members: list[str] = []
    in_body = False

    def flush() -> None:
        nonlocal cur_fqcn, cur_header, cur_members, in_body
        if cur_fqcn:
            pkg, _, simple = cur_fqcn.rpartition(".")
            records.append((source, cur_fqcn, simple, pkg, cur_header, "\n".join(cur_members)))
        cur_fqcn = ""
        cur_header = ""
        cur_members = []
        in_body = False

    for raw_line in output.splitlines():
        line = raw_line.strip()
        if not line or line.startswith("Compiled from ") or line.startswith("Warning:"):
            continue
        if not in_body:
            m = JAVAP_CLASS_HEADER_RE.match(line)
            if m:
                flush()
                cur_fqcn = m.group(1)
                cur_header = line.rstrip("{").strip()
                if line.endswith("{"):
                    in_body = True
            continue
        if line == "}":
            flush()
            continue
        cur_members.append(line.rstrip(";").strip())

    flush()
    return records


def _run_javap_batch(javap: Path, cp: str, batch: list[str]) -> str:
    proc = subprocess.run(
        [str(javap), "-public", "-cp", cp, *batch],
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    return proc.stdout


def cmd_api_index(source: str = "all", mc_version: str = "26.3") -> int:
    javap = find_javap()
    if javap is None:
        print("Error: javap.exe not found. Set JAVA_HOME or install JDK 25.")
        return 1

    targets = list(CACHE_SOURCES) if source == "all" else [source]
    conn = _open_db(create=True)
    assert conn is not None

    any_indexed = False
    for src in targets:
        jars = discover_jars(src, mc_version=mc_version)
        if not jars:
            if src in ("paper", "fabric-api"):
                print(
                    f"[{src}] No JARs found inside sandbox/cache. "
                    f"Run once with BypassSandbox: true: python3.15 instructions/scripts/ag.py api index --source {src}"
                )
            else:
                print(f"[{src}] No JARs found for MC {mc_version}.")
            continue

        classes = _list_classes_in_jars(jars)
        if not classes:
            print(f"[{src}] Found {len(jars)} JAR(s) but 0 indexable classes.")
            continue

        cp = os.pathsep.join(str(j) for j in jars)
        batches: list[list[str]] = []
        cur_batch: list[str] = []
        cur_len = 0
        for cls in classes:
            add_len = len(cls) + 1
            if cur_batch and (len(cur_batch) >= 200 or cur_len + add_len > 15000):
                batches.append(cur_batch)
                cur_batch = []
                cur_len = 0
            cur_batch.append(cls)
            cur_len += add_len
        if cur_batch:
            batches.append(cur_batch)

        records: list[tuple[str, str, str, str, str, str]] = []
        print(f"[{src}] Indexing {len(classes)} classes from {len(jars)} JAR(s) in {len(batches)} javap batches...")
        with ThreadPoolExecutor(max_workers=4) as pool:
            futs = [pool.submit(_run_javap_batch, javap, cp, b) for b in batches]
            for fut in as_completed(futs):
                out = fut.result()
                records.extend(_parse_javap_output(src, out))

        now = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
        with conn:
            conn.execute("DELETE FROM classes WHERE source = ?", (src,))
            conn.executemany(
                "INSERT OR REPLACE INTO classes(source, fqcn, simple_name, package, header, members) VALUES (?, ?, ?, ?, ?, ?)",
                records,
            )
            conn.execute(
                "INSERT OR REPLACE INTO sources(source, jar_paths, class_count, built_at) VALUES (?, ?, ?, ?)",
                (src, "\n".join(str(j) for j in jars), len(records), now),
            )
        print(f"[{src}] Cached {len(records)} classes -> {rel(API_DB_PATH)}")
        any_indexed = True

    conn.close()
    return 0 if any_indexed else 1


def _iter_lib_java(lib_root: Path):
    for p in sorted(lib_root.rglob("*.java")):
        if not p.is_file():
            continue
        try:
            parts = p.relative_to(lib_root).parts
        except ValueError:
            parts = p.parts
        if any(part in EXCLUDED_DIRS for part in parts):
            continue
        yield p


def _lookup_live_lib(
    src_name: str,
    query: str,
    member: str | None = None,
    full: bool = False,
) -> list[tuple[str, str, str, list[str]]]:
    """Return list of (source, fqcn, header, member_lines)."""
    lib_root = SHARED_LIBS.get(src_name)
    if not lib_root or not lib_root.is_dir():
        return []
    q_low = query.lower()
    m_low = member.lower() if member else None
    results: list[tuple[str, str, str, list[str]]] = []
    for jf in _iter_lib_java(lib_root):
        stem = jf.stem
        if q_low not in stem.lower() and q_low not in rel(jf).lower():
            continue
        summary = parse_java_file(jf)
        fqcn = f"{summary.package}.{stem}" if summary.package else stem
        top_types = [m for m in summary.members if m.kind == "type" and not m.owner]
        header = top_types[0].signature if top_types else f"class {stem}"
        lines: list[str] = []
        for m in summary.members:
            if m.kind == "type" and not m.owner:
                continue
            if not m.is_public_or_protected and m.kind != "enum_const":
                continue
            if m_low and m_low not in m.name.lower() and m_low not in m.signature.lower():
                continue
            rng = f"L{m.start_line}" if m.start_line == m.end_line else f"L{m.start_line}-{m.end_line}"
            lines.append(f"{rng:<9} {shorten_sig(m.signature, full=full)}")
        if m_low and not lines:
            continue
        results.append((src_name, f"{fqcn} ({rel(jf)})", shorten_sig(header, full=full), lines))
    return results


def _lookup_cached_db(
    sources: list[str],
    query: str,
    member: str | None = None,
    full: bool = False,
) -> tuple[list[tuple[str, str, str, list[str]]], set[str]]:
    conn = _open_db(create=False)
    if conn is None:
        return [], set()
    cached_sources = {
        row[0] for row in conn.execute("SELECT source FROM sources").fetchall()
    }
    use_sources = [s for s in sources if s in cached_sources]
    if not use_sources:
        conn.close()
        return [], cached_sources

    placeholders = ",".join("?" for _ in use_sources)
    # Exact simple_name or fqcn first
    rows = conn.execute(
        f"SELECT source, fqcn, header, members FROM classes "
        f"WHERE source IN ({placeholders}) AND (simple_name = ? COLLATE NOCASE OR fqcn = ? COLLATE NOCASE)",
        (*use_sources, query, query),
    ).fetchall()
    if not rows:
        like = f"%{query}%"
        rows = conn.execute(
            f"SELECT source, fqcn, header, members FROM classes "
            f"WHERE source IN ({placeholders}) AND (simple_name LIKE ? COLLATE NOCASE OR fqcn LIKE ? COLLATE NOCASE) "
            f"LIMIT 40",
            (*use_sources, like, like),
        ).fetchall()
    conn.close()

    m_low = member.lower() if member else None
    results: list[tuple[str, str, str, list[str]]] = []
    for src, fqcn, header, members_text in rows:
        lines = [shorten_sig(ln, full=full) for ln in members_text.splitlines() if ln.strip()]
        if m_low:
            lines = [ln for ln in lines if m_low in ln.lower()]
            if not lines:
                continue
        results.append((src, fqcn, shorten_sig(header, full=full), lines))
    return results, cached_sources


def _live_mc26_fallback(query: str, member: str | None = None, full: bool = False) -> list[tuple[str, str, str, list[str]]]:
    javap = find_javap()
    jars = discover_jars("mc26")
    if javap is None or not jars:
        return []
    q_low = query.lower()
    matched_classes: list[str] = []
    exact_classes: list[str] = []
    for cls in _list_classes_in_jars(jars):
        simple = cls.rsplit(".", 1)[-1]
        if simple.lower() == q_low or cls.lower() == q_low:
            exact_classes.append(cls)
        elif q_low in simple.lower():
            matched_classes.append(cls)
    pick = exact_classes if exact_classes else matched_classes[:3]
    if not pick:
        return []
    out = _run_javap_batch(javap, os.pathsep.join(str(j) for j in jars), pick)
    m_low = member.lower() if member else None
    results: list[tuple[str, str, str, list[str]]] = []
    for src, fqcn, _, _, header, members_text in _parse_javap_output("mc26", out):
        lines = [shorten_sig(ln, full=full) for ln in members_text.splitlines() if ln.strip()]
        if m_low:
            lines = [ln for ln in lines if m_low in ln.lower()]
            if not lines:
                continue
        results.append((src, fqcn, shorten_sig(header, full=full), lines))
    return results


def cmd_api_lookup(
    query: str,
    source: str = "all",
    member: str | None = None,
    full: bool = False,
    limit: int = 40,
) -> int:
    selected = list(ALL_SOURCES) if source == "all" else [source]
    hits: list[tuple[str, str, str, list[str]]] = []

    for lib_name in SHARED_LIBS:
        if lib_name in selected:
            hits.extend(_lookup_live_lib(lib_name, query, member=member, full=full))

    jar_sources = [s for s in selected if s in CACHE_SOURCES]
    cached_hits, cached_sources = _lookup_cached_db(jar_sources, query, member=member, full=full)
    hits.extend(cached_hits)

    if "mc26" in jar_sources and "mc26" not in cached_sources:
        hits.extend(_live_mc26_fallback(query, member=member, full=full))

    if not hits:
        print(f"No API class matching '{query}' (source={source}).")
        if jar_sources:
            missing = [s for s in jar_sources if s not in cached_sources]
            if missing:
                print(f"Tip: index missing sources with: python3.15 instructions/scripts/ag.py api index --source {missing[0]}")
        return 0

    if len(hits) > 3 and not member:
        print(f"Found {len(hits)} classes matching '{query}' (specify FQCN or --source):")
        for src, fqcn, _, _ in hits[: max(1, limit)]:
            print(f"  [{src}] {fqcn}")
        return 0

    for src, fqcn, header, lines in hits[:3]:
        print(f"[{src}] {fqcn}")
        print(f"  {header}")
        shown = lines[: max(1, limit)]
        for ln in shown:
            print(f"    {ln}")
        if len(lines) > limit:
            print(f"    ... ({len(lines) - limit} more members; use --member <name> or --limit)")
    return 0


def cmd_api_search(query: str, source: str = "all", limit: int = 25) -> int:
    selected = list(ALL_SOURCES) if source == "all" else [source]
    q_low = query.lower()
    hits: list[str] = []

    for lib_name in SHARED_LIBS:
        if lib_name not in selected:
            continue
        lib_root = SHARED_LIBS[lib_name]
        if not lib_root.is_dir():
            continue
        for jf in _iter_lib_java(lib_root):
            summary = parse_java_file(jf)
            for m in summary.members:
                if not m.is_public_or_protected and m.kind not in ("type", "enum_const"):
                    continue
                if q_low in m.name.lower() or q_low in m.signature.lower():
                    rng = f"L{m.start_line}" if m.start_line == m.end_line else f"L{m.start_line}-{m.end_line}"
                    hits.append(f"[{lib_name}] {jf.stem} ({rng}) :: {shorten_sig(m.signature)}")

    jar_sources = [s for s in selected if s in CACHE_SOURCES]
    conn = _open_db(create=False)
    if conn is not None and jar_sources:
        placeholders = ",".join("?" for _ in jar_sources)
        like = f"%{query}%"
        rows = conn.execute(
            f"SELECT source, simple_name, package, header, members FROM classes "
            f"WHERE source IN ({placeholders}) AND (simple_name LIKE ? COLLATE NOCASE OR members LIKE ? COLLATE NOCASE) "
            f"LIMIT 60",
            (*jar_sources, like, like),
        ).fetchall()
        conn.close()
        for src, simple, pkg, header, members_text in rows:
            matched_member = False
            for ln in members_text.splitlines():
                if q_low in ln.lower():
                    hits.append(f"[{src}] {simple} ({pkg}) :: {shorten_sig(ln)}")
                    matched_member = True
                    if len(hits) >= limit * 2:
                        break
            if not matched_member and q_low in simple.lower():
                hits.append(f"[{src}] {simple} ({pkg}) :: {shorten_sig(header)}")

    if not hits:
        print(f"No API matches for '{query}' (source={source}).")
        return 0
    for line in hits[: max(1, limit)]:
        print(line)
    if len(hits) > limit:
        print(f"... ({len(hits) - limit} more matches; raise --limit or narrow --source)")
    return 0


def cmd_api_status() -> int:
    print("LIVE WORKSPACE LIBRARIES (always fresh, sandboxed):")
    for name, root in SHARED_LIBS.items():
        if root.is_dir():
            count = sum(1 for _ in _iter_lib_java(root))
            print(f"  {name:<16} {count:>5} .java files | {rel(root)}")
        else:
            print(f"  {name:<16} missing")

    print(f"\nSQLITE JAR CACHE ({rel(API_DB_PATH)}):")
    conn = _open_db(create=False)
    if conn is None:
        print("  (not built yet — run: python3.15 instructions/scripts/ag.py api index --source mc26)")
        return 0
    rows = conn.execute("SELECT source, class_count, built_at FROM sources ORDER BY source").fetchall()
    conn.close()
    cached_map = {s: (c, t) for s, c, t in rows}
    for src in CACHE_SOURCES:
        if src in cached_map:
            c, t = cached_map[src]
            print(f"  {src:<16} {c:>6} classes | built {t}")
        else:
            print(f"  {src:<16} (not cached)")
    return 0
