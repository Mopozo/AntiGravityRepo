"""Local search, probing, auto-routing, and safe upsert for instructions/rules and reference docs."""
from __future__ import annotations

import difflib
import io
import re
from contextlib import redirect_stdout
from dataclasses import dataclass, field
from pathlib import Path

from .paths import (
    AGENTS_MD_PATH,
    DOCS_DIR,
    INSTRUCTIONS_DIR,
    RULES_DIR,
    SHARED_LIBS,
    SKILLS_DIR,
    WORKSPACE_DIR,
    rel,
)

STATIC_ALIAS_OVERRIDES: dict[str, Path] = {
    "plugin-bridge": DOCS_DIR / "plugin-bridge-protocol.md",
}

HEADING_RE = re.compile(r"^##\s+(.+?)\s*$")
BULLET_TOPIC_RE = re.compile(r"^-\s+\*\*([^*]+)\*\*\s*:")
WORD_RE = re.compile(r"[a-z0-9_]+")
KEBAB_RE = re.compile(r"^[a-z0-9]+(?:-[a-z0-9]+)*$")
SCOPE_LINE_RE = re.compile(r"^>\s*\*\*Scope\*\*\s*:\s*(.+?)\s*$", re.MULTILINE)

STOPWORDS = {
    "the", "and", "for", "with", "that", "this", "from", "into", "when", "where",
    "your", "you", "are", "was", "were", "have", "has", "had", "not", "but", "can",
    "will", "use", "using", "used", "via", "always", "never", "only", "also", "then",
    "than", "more", "most", "less", "all", "any", "each", "both", "one", "two", "new",
    "run", "set", "get", "add", "keep", "make", "avoid", "prefer", "check", "call",
    "file", "files", "code", "rule", "rules", "note", "notes", "instead", "without",
    "after", "before", "over", "under", "its", "their", "them", "they", "it", "is",
    "in", "on", "at", "to", "of", "by", "as", "or", "an", "be", "if", "do", "no",
}


@dataclass
class Entry:
    start_line: int  # 1-based inclusive
    end_line: int  # 1-based inclusive
    topic: str | None
    text: str
    section: str


@dataclass
class Section:
    title: str
    heading_line: int  # 1-based line of '## Title'
    end_line: int  # 1-based inclusive last line of section
    entries: list[Entry] = field(default_factory=list)


def get_target_aliases() -> dict[str, Path]:
    """Dynamically discover all rule, doc, skill, and skill-reference target aliases."""
    aliases: dict[str, Path] = {}
    for key, path in STATIC_ALIAS_OVERRIDES.items():
        if path.is_file():
            aliases[key] = path

    if RULES_DIR.is_dir():
        for f in sorted(RULES_DIR.glob("*.md")):
            aliases[f.stem.lower()] = f

    if DOCS_DIR.is_dir():
        for f in sorted(DOCS_DIR.glob("*.md")):
            aliases.setdefault(f.stem.lower(), f)

    if SKILLS_DIR.is_dir():
        for skill_dir in sorted(SKILLS_DIR.iterdir()):
            if not skill_dir.is_dir():
                continue
            skill_name = skill_dir.name.lower()
            skill_md = skill_dir / "SKILL.md"
            if skill_md.is_file():
                aliases[f"skill:{skill_name}"] = skill_md
            refs_dir = skill_dir / "references"
            if refs_dir.is_dir():
                for ref_md in sorted(refs_dir.glob("*.md")):
                    ref_stem = ref_md.stem.lower()
                    aliases.setdefault(ref_stem, ref_md)
                    aliases[f"skill:{skill_name}/{ref_stem}"] = ref_md

    return aliases


def _unique_target_paths(rules_only: bool = False) -> list[tuple[str, Path]]:
    """Return deduplicated (preferred_alias, path) pairs in stable order."""
    seen: set[Path] = set()
    result: list[tuple[str, Path]] = []

    def add(alias: str, path: Path) -> None:
        resolved = path.resolve()
        if resolved not in seen and path.is_file():
            seen.add(resolved)
            result.append((alias, path))

    if RULES_DIR.is_dir():
        for f in sorted(RULES_DIR.glob("*.md")):
            add(f.stem.lower(), f)

    if rules_only:
        return result

    for alias, path in STATIC_ALIAS_OVERRIDES.items():
        add(alias, path)

    if DOCS_DIR.is_dir():
        for f in sorted(DOCS_DIR.glob("*.md")):
            add(f.stem.lower(), f)

    if SKILLS_DIR.is_dir():
        for skill_dir in sorted(SKILLS_DIR.iterdir()):
            if not skill_dir.is_dir():
                continue
            skill_name = skill_dir.name.lower()
            skill_md = skill_dir / "SKILL.md"
            if skill_md.is_file():
                add(f"skill:{skill_name}", skill_md)
            refs_dir = skill_dir / "references"
            if refs_dir.is_dir():
                for ref_md in sorted(refs_dir.glob("*.md")):
                    add(ref_md.stem.lower(), ref_md)

    return result


TARGET_ALIASES: dict[str, Path] = get_target_aliases()


def resolve_target(target: str) -> Path:
    aliases = get_target_aliases()
    key = target.strip().lower()
    if key.endswith(".md"):
        stem = Path(key).stem
        if stem in aliases:
            return aliases[stem]
    if key in aliases:
        return aliases[key]
    p = Path(target)
    if p.is_file():
        return p.resolve()
    cand = INSTRUCTIONS_DIR / target
    if cand.is_file():
        return cand.resolve()
    cand_rule = RULES_DIR / (target if target.endswith(".md") else f"{target}.md")
    if cand_rule.is_file():
        return cand_rule.resolve()
    valid = ", ".join(sorted(aliases))
    raise FileNotFoundError(f"Unknown target '{target}'. Valid aliases: {valid}")


def preferred_alias_for(path: Path) -> str:
    resolved = path.resolve()
    for alias, cand in _unique_target_paths(rules_only=False):
        if cand.resolve() == resolved:
            return alias
    return path.stem.lower()


def all_rule_files(category: str | None = None) -> list[Path]:
    if category:
        return [resolve_target(category)]
    files: list[Path] = []
    seen: set[Path] = set()

    def push(path: Path) -> None:
        r = path.resolve()
        if path.is_file() and r not in seen:
            seen.add(r)
            files.append(path)

    if RULES_DIR.is_dir():
        for f in sorted(RULES_DIR.glob("*.md")):
            push(f)
    if DOCS_DIR.is_dir():
        for f in sorted(DOCS_DIR.glob("*.md")):
            push(f)
    if SKILLS_DIR.is_dir():
        for skill_dir in sorted(SKILLS_DIR.iterdir()):
            if not skill_dir.is_dir():
                continue
            refs_dir = skill_dir / "references"
            if refs_dir.is_dir():
                for ref_md in sorted(refs_dir.glob("*.md")):
                    push(ref_md)
    return files


def parse_markdown_sections(path: Path) -> tuple[list[str], list[Section], str]:
    raw = path.read_text(encoding="utf-8", errors="replace")
    newline = "\r\n" if "\r\n" in raw else "\n"
    lines = raw.splitlines()
    sections: list[Section] = []
    cur: Section | None = None
    in_fence = False

    def flush_section_entries(sec: Section, raw_start_idx: int, raw_end_idx: int) -> None:
        i = raw_start_idx
        while i <= raw_end_idx:
            line = lines[i]
            if not line.strip():
                i += 1
                continue
            if line.startswith("```"):
                start = i
                i += 1
                while i <= raw_end_idx and not lines[i].startswith("```"):
                    i += 1
                end = min(i, raw_end_idx)
                text = "\n".join(lines[start : end + 1])
                sec.entries.append(Entry(start + 1, end + 1, None, text, sec.title))
                i += 1
                continue
            if line.startswith("- ") or line.startswith("* "):
                start = i
                m_topic = BULLET_TOPIC_RE.match(line)
                topic = m_topic.group(1).strip() if m_topic else None
                i += 1
                while i <= raw_end_idx and (lines[i].startswith("  ") or lines[i].startswith("\t")):
                    i += 1
                end = i - 1
                text = "\n".join(lines[start : end + 1])
                sec.entries.append(Entry(start + 1, end + 1, topic, text, sec.title))
                continue
            start = i
            i += 1
            while i <= raw_end_idx and lines[i].strip() and not lines[i].startswith(("- ", "* ", "```")):
                i += 1
            end = i - 1
            text = "\n".join(lines[start : end + 1])
            sec.entries.append(Entry(start + 1, end + 1, None, text, sec.title))

    for idx, line in enumerate(lines):
        if line.startswith("```"):
            in_fence = not in_fence
            continue
        if in_fence:
            continue
        m = HEADING_RE.match(line)
        if m:
            if cur is not None:
                cur.end_line = idx
                flush_section_entries(cur, cur.heading_line, idx - 1)
                sections.append(cur)
            cur = Section(title=m.group(1).strip(), heading_line=idx + 1, end_line=len(lines))

    if cur is not None:
        cur.end_line = len(lines)
        flush_section_entries(cur, cur.heading_line, len(lines) - 1)
        sections.append(cur)

    return lines, sections, newline


def _tokenize(text: str, drop_stopwords: bool = False) -> list[str]:
    toks = WORD_RE.findall(text.lower())
    if not drop_stopwords:
        return toks
    return [t for t in toks if len(t) >= 2 and t not in STOPWORDS]


def _weighted_profile(topic: str, rule: str, why: str | None) -> dict[str, int]:
    profile: dict[str, int] = {}
    for text, weight in ((topic, 3), (rule, 2), (why or "", 1)):
        for tok in set(_tokenize(text, drop_stopwords=True)):
            profile[tok] = profile.get(tok, 0) + weight
    return profile


def _extract_scope_parts(raw: str) -> tuple[str, str]:
    m = SCOPE_LINE_RE.search(raw)
    if not m:
        return "", ""
    line = m.group(1)
    parts = re.split(r"\|\s*\*\*Not here\*\*\s*:", line, maxsplit=1, flags=re.IGNORECASE)
    scope_text = parts[0]
    not_here_text = parts[1] if len(parts) > 1 else ""
    return scope_text, not_here_text


def _score_file_for_profile(alias: str, path: Path, profile: dict[str, int]) -> int:
    raw = path.read_text(encoding="utf-8", errors="replace")
    _, sections, _ = parse_markdown_sections(path)
    scope_text, not_here_text = _extract_scope_parts(raw)

    alias_toks = set(_tokenize(alias.replace(":", " ").replace("/", " ").replace("-", " "), drop_stopwords=True))
    scope_toks = set(_tokenize(scope_text, drop_stopwords=True))
    not_here_toks = set(_tokenize(not_here_text, drop_stopwords=True))
    heading_toks: set[str] = set()
    topic_toks: set[str] = set()
    body_toks: set[str] = set()

    for sec in sections:
        heading_toks.update(_tokenize(sec.title, drop_stopwords=True))
        for entry in sec.entries:
            if entry.topic:
                topic_toks.update(_tokenize(entry.topic, drop_stopwords=True))
            body_toks.update(_tokenize(entry.text, drop_stopwords=True))

    score = 0
    for tok, w in profile.items():
        if tok in alias_toks:
            score += w * 4
        if tok in scope_toks:
            score += w * 3
        if tok in heading_toks:
            score += w * 2
        if tok in topic_toks:
            score += w * 2
        if tok in body_toks:
            score += w * 1
        if tok in not_here_toks and tok not in scope_toks and tok not in alias_toks:
            score -= w * 2

    # Slightly favor core rule files over longer reference docs on close ties
    if path.parent.resolve() == RULES_DIR.resolve() and score > 0:
        score += 1
    return score


def _score_section_for_profile(sec: Section, profile: dict[str, int]) -> int:
    heading_toks = set(_tokenize(sec.title, drop_stopwords=True))
    topic_toks: set[str] = set()
    body_toks: set[str] = set()
    for entry in sec.entries:
        if entry.topic:
            topic_toks.update(_tokenize(entry.topic, drop_stopwords=True))
        body_toks.update(_tokenize(entry.text, drop_stopwords=True))

    score = 0
    for tok, w in profile.items():
        if tok in heading_toks:
            score += w * 3
        if tok in topic_toks:
            score += w * 2
        if tok in body_toks:
            score += w * 1
    return score


def auto_route_target_and_section(
    topic: str,
    rule: str,
    why: str | None = None,
    target: str = "auto",
    section: str = "auto",
) -> tuple[Path, str, Section | None]:
    """Resolve target file and section, auto-routing when either is 'auto'."""
    profile = _weighted_profile(topic, rule, why)

    if target.strip().lower() != "auto":
        path = resolve_target(target)
        alias = preferred_alias_for(path)
    else:
        candidates: list[tuple[int, str, Path]] = []
        for f in all_rule_files():
            a = preferred_alias_for(f)
            s = _score_file_for_profile(a, f, profile)
            if s > 0:
                candidates.append((s, a, f))
        candidates.sort(key=lambda item: (-item[0], item[1]))
        if not candidates:
            raise ValueError(
                "Could not auto-route target (no matching category keywords). "
                "Specify --target <alias> (run `ag.py learn map` to list aliases)."
            )
        top_score, alias, path = candidates[0]
        second_score = candidates[1][0] if len(candidates) > 1 else 0
        confident = top_score >= 3 and (
            len(candidates) == 1
            or top_score >= second_score + 2
            or (second_score > 0 and top_score >= second_score * 1.35)
        )
        if not confident:
            preview = ", ".join(f"{a} ({s})" for s, a, _ in candidates[:3])
            raise ValueError(
                f"Ambiguous auto-route target. Top candidates: {preview}. "
                "Pass --target <alias>."
            )

    _, sections, _ = parse_markdown_sections(path)
    if section.strip().lower() != "auto":
        sec = _match_section(sections, section)
        return path, alias, sec

    if not sections:
        raise ValueError(f"Target '{alias}' has no ## sections. Pass --section <heading> --create-section.")

    sec_scores = [(_score_section_for_profile(sec, profile), sec) for sec in sections]
    sec_scores.sort(key=lambda item: (-item[0], item[1].heading_line))
    best_score, best_sec = sec_scores[0]
    if best_score <= 0:
        valid = ", ".join(f"'{s.title}'" for s in sections)
        raise ValueError(
            f"Could not auto-route section in '{alias}'. Pass --section <heading> from: {valid}"
        )
    return path, alias, best_sec


def cmd_learn_map(rules_only: bool = False) -> int:
    """Print a compact 1-line-per-file map of all targets and their ## headings."""
    items = _unique_target_paths(rules_only=rules_only)
    if not items:
        print("No target markdown files found.")
        return 0
    for alias, path in items:
        _, sections, _ = parse_markdown_sections(path)
        sec_str = " | ".join(sec.title for sec in sections) if sections else "(no ## headings)"
        print(f"{alias}: {sec_str}")
    return 0


def cmd_rules(
    query: str,
    category: str | None = None,
    headings_only: bool = False,
    limit: int = 8,
) -> int:
    files = all_rule_files(category)
    if headings_only:
        for f in files:
            _, sections, _ = parse_markdown_sections(f)
            r = rel(f)
            for sec in sections:
                print(f"{r} | L{sec.heading_line}-{sec.end_line} ## {sec.title}")
        return 0

    q_clean = query.strip().lower()
    tokens = _tokenize(q_clean)
    if not tokens:
        print("Error: Provide a query or use --headings.")
        return 1

    scored: list[tuple[int, Path, Entry]] = []
    for f in files:
        _, sections, _ = parse_markdown_sections(f)
        for sec in sections:
            sec_lower = sec.title.lower()
            for entry in sec.entries:
                topic_lower = (entry.topic or "").lower()
                text_lower = entry.text.lower()
                score = 0
                if q_clean in text_lower:
                    score += 5
                for tok in tokens:
                    if tok in topic_lower:
                        score += 4
                    if tok in sec_lower:
                        score += 2
                    if tok in text_lower:
                        score += 1
                if score > 0:
                    scored.append((score, f, entry))

    if not scored:
        print(f"No matches for '{query}'.")
        return 0

    scored.sort(key=lambda item: (-item[0], rel(item[1]), item[2].start_line))
    for _, f, entry in scored[: max(1, limit)]:
        print(f"[{rel(f)}:L{entry.start_line} | ## {entry.section}]")
        print(entry.text)
    if len(scored) > limit:
        print(f"... ({len(scored) - limit} more matches; refine query or raise --limit)")
    return 0


def _cross_file_topic_hits(target_path: Path, query_lower: str) -> list[tuple[Path, Entry]]:
    hits: list[tuple[Path, Entry]] = []
    if not RULES_DIR.is_dir():
        return hits
    target_resolved = target_path.resolve()
    for f in sorted(RULES_DIR.glob("*.md")):
        if f.resolve() == target_resolved:
            continue
        _, sections, _ = parse_markdown_sections(f)
        for sec in sections:
            for entry in sec.entries:
                if not entry.topic:
                    continue
                t_low = entry.topic.lower()
                ratio = difflib.SequenceMatcher(None, query_lower, t_low).ratio()
                if t_low == query_lower or query_lower in t_low or t_low in query_lower or ratio >= 0.72:
                    hits.append((f, entry))
    return hits


def cmd_learn_probe(target: str, query: str | None = None) -> int:
    path = resolve_target(target)
    _, sections, _ = parse_markdown_sections(path)
    print(f"TARGET: {rel(path)}")
    print("SECTIONS:")
    for sec in sections:
        print(f"  L{sec.heading_line}-{sec.end_line:<4} ## {sec.title}")

    if query:
        q_low = query.strip().lower()
        q_tokens = _tokenize(q_low)
        matches: list[tuple[float, Entry]] = []
        for sec in sections:
            for entry in sec.entries:
                t_low = (entry.topic or "").lower()
                body_low = entry.text.lower()
                sim = difflib.SequenceMatcher(None, q_low, t_low).ratio() if t_low else 0.0
                if (
                    q_low in body_low
                    or (q_tokens and all(tok in body_low for tok in q_tokens))
                    or sim >= 0.65
                ):
                    matches.append((sim, entry))
        print(f"MATCHES ({len(matches)}):")
        for _, entry in sorted(matches, key=lambda x: (-x[0], x[1].start_line)):
            print(f"  [L{entry.start_line} | ## {entry.section}] {entry.text}")

        cross = _cross_file_topic_hits(path, q_low)
        if cross:
            print("CROSS-FILE SIMILAR TOPICS:")
            for cf, entry in cross:
                print(f"  [{rel(cf)}:L{entry.start_line} | ## {entry.section}] {entry.topic}")
    return 0


def _find_project_name_leak(text: str) -> str | None:
    if not WORKSPACE_DIR.is_dir():
        return None
    shared_lower = {k.lower() for k in SHARED_LIBS}
    for child in WORKSPACE_DIR.iterdir():
        if not child.is_dir():
            continue
        name = child.name
        if name.lower() in shared_lower:
            continue
        if re.search(rf"\b{re.escape(name)}\b", text, re.IGNORECASE):
            return name
    return None


def _match_section(sections: list[Section], section_query: str) -> Section | None:
    q = section_query.strip().lower()
    for sec in sections:
        if sec.title.lower() == q:
            return sec
    substr_matches = [sec for sec in sections if q in sec.title.lower()]
    if len(substr_matches) == 1:
        return substr_matches[0]
    if len(substr_matches) > 1:
        names = ", ".join(f"'{s.title}'" for s in substr_matches)
        raise ValueError(f"Ambiguous section '{section_query}'. Matches: {names}")
    return None


def _format_bullet(topic: str, rule: str, why: str | None) -> str:
    topic_clean = topic.strip()
    rule_clean = rule.strip()
    why_clean = why.strip() if why else ""
    if why_clean and "— *" not in rule_clean:
        return f"- **{topic_clean}**: {rule_clean} — *{why_clean}*"
    return f"- **{topic_clean}**: {rule_clean}"


def cmd_learn_upsert(
    target: str,
    section: str,
    topic: str,
    rule: str,
    why: str | None = None,
    mode: str = "auto",
    create_section: bool = False,
    allow_project_name: bool = False,
    dry_run: bool = False,
) -> int:
    path = resolve_target(target)
    topic_clean = topic.strip()
    rule_clean = rule.strip()
    why_clean = why.strip() if why else ""

    if not allow_project_name:
        leak = _find_project_name_leak(f"{topic_clean} {rule_clean} {why_clean}")
        if leak:
            print(
                f"Guardrail blocked: mentions single-project name '{leak}'. "
                "Use a placeholder like <plugin>/<modid> or pass --allow-project-name."
            )
            return 2

    lines, sections, newline = parse_markdown_sections(path)
    cross = _cross_file_topic_hits(path, topic_clean.lower())
    exact_cross = [item for item in cross if item[1].topic and item[1].topic.lower() == topic_clean.lower()]
    if exact_cross:
        cf, entry = exact_cross[0]
        print(f"Note: similar topic exists in {rel(cf)}:L{entry.start_line} (## {entry.section}) — consider linking instead of duplicating.")

    bullet = _format_bullet(topic_clean, rule_clean, why_clean)

    sec = _match_section(sections, section)
    if sec is None:
        if not create_section:
            valid = ", ".join(f"'{s.title}'" for s in sections)
            print(f"Error: section '{section}' not found in {rel(path)}. Valid: {valid}")
            return 1
        insert_lines = []
        if lines and lines[-1].strip():
            insert_lines.append("")
        insert_lines.append(f"## {section.strip()}")
        insert_lines.append(bullet)
        action = "ADDED"
        target_sec_title = section.strip()
        target_line = len(lines) + len(insert_lines)
        new_lines = lines + insert_lines
    else:
        target_sec_title = sec.title
        existing: Entry | None = None
        for entry in sec.entries:
            if entry.topic and entry.topic.lower() == topic_clean.lower():
                existing = entry
                break
        if existing is not None:
            if mode == "add":
                print(
                    f"Error: topic '{topic_clean}' already exists at {rel(path)}:L{existing.start_line}. "
                    "Use --mode merge (or auto) to update it."
                )
                return 1
            action = "MERGED"
            target_line = existing.start_line
            new_lines = lines[: existing.start_line - 1] + [bullet] + lines[existing.end_line :]
        else:
            if mode == "merge":
                print(
                    f"Error: topic '{topic_clean}' not found in '## {sec.title}' to merge. "
                    "Use --mode add (or auto)."
                )
                return 1
            insert_at = sec.heading_line
            for idx in range(sec.end_line - 1, sec.heading_line - 1, -1):
                if lines[idx].strip():
                    insert_at = idx + 1
                    break
            action = "ADDED"
            target_line = insert_at + 1
            new_lines = lines[:insert_at] + [bullet] + lines[insert_at:]

    if dry_run:
        print(f"[DRY-RUN {action}] {rel(path)} :: ## {target_sec_title} (L{target_line})")
        print(bullet)
        return 0

    content = newline.join(new_lines) + newline
    path.write_text(content, encoding="utf-8", newline="")
    print(f"[{action}] {rel(path)} :: ## {target_sec_title} (L{target_line})")
    print(bullet)
    return 0


def cmd_learn_apply(
    topic: str,
    rule: str,
    why: str | None = None,
    target: str = "auto",
    section: str = "auto",
    mode: str = "auto",
    create_section: bool = False,
    allow_project_name: bool = False,
    dry_run: bool = False,
    quiet: bool = False,
) -> int:
    """One-shot auto-routed learn upsert with file-wide deduplication and compact output."""
    topic_clean = topic.strip()
    rule_clean = rule.strip()
    why_clean = why.strip() if why else ""
    if not topic_clean or not rule_clean:
        print("Error: --topic and --rule are required.")
        return 1

    if not allow_project_name:
        leak = _find_project_name_leak(f"{topic_clean} {rule_clean} {why_clean}")
        if leak:
            print(
                f"Guardrail blocked: mentions single-project name '{leak}'. "
                "Use a placeholder like <plugin>/<modid> or pass --allow-project-name."
            )
            return 2

    try:
        path, _alias, sec = auto_route_target_and_section(
            topic_clean, rule_clean, why_clean, target=target, section=section
        )
    except (FileNotFoundError, ValueError) as exc:
        print(f"Error: {exc}")
        return 1

    lines, sections, newline = parse_markdown_sections(path)
    bullet = _format_bullet(topic_clean, rule_clean, why_clean)
    topic_low = topic_clean.lower()

    cross = _cross_file_topic_hits(path, topic_low)
    exact_cross = [item for item in cross if item[1].topic and item[1].topic.lower() == topic_low]
    if exact_cross and not quiet:
        cf, entry = exact_cross[0]
        print(f"Note: similar topic exists in {rel(cf)}:L{entry.start_line} (## {entry.section})")

    # Section missing (explicit --section provided)
    if sec is None:
        if not create_section:
            valid = ", ".join(f"'{s.title}'" for s in sections)
            print(f"Error: section '{section}' not found in {rel(path)}. Valid: {valid}")
            return 1
        insert_lines = []
        if lines and lines[-1].strip():
            insert_lines.append("")
        insert_lines.append(f"## {section.strip()}")
        insert_lines.append(bullet)
        action = "ADDED"
        target_sec_title = section.strip()
        target_line = len(lines) + len(insert_lines)
        new_lines = lines + insert_lines
    else:
        target_sec_title = sec.title
        # 1) Exact match in target section
        existing: Entry | None = None
        fuzzy_note: Entry | None = None
        best_fuzzy = 0.0
        for entry in sec.entries:
            if not entry.topic:
                continue
            t_low = entry.topic.lower()
            if t_low == topic_low:
                existing = entry
                break
            ratio = difflib.SequenceMatcher(None, topic_low, t_low).ratio()
            if ratio >= 0.85 and ratio > best_fuzzy:
                existing = entry
                best_fuzzy = ratio
            elif 0.70 <= ratio < 0.85 and fuzzy_note is None:
                fuzzy_note = entry

        # 2) Exact topic match in another section of the same file
        if existing is None:
            for other_sec in sections:
                if other_sec.heading_line == sec.heading_line:
                    continue
                for entry in other_sec.entries:
                    if entry.topic and entry.topic.lower() == topic_low:
                        existing = entry
                        target_sec_title = other_sec.title
                        break
                if existing is not None:
                    break

        if fuzzy_note is not None and existing is None and not quiet:
            print(
                f"Note: similar topic '{fuzzy_note.topic}' at {rel(path)}:L{fuzzy_note.start_line} "
                f"(## {fuzzy_note.section})"
            )

        if existing is not None:
            if mode == "add":
                print(
                    f"Error: topic '{existing.topic}' already exists at {rel(path)}:L{existing.start_line}. "
                    "Use --mode merge (or auto)."
                )
                return 1
            if existing.text.rstrip() == bullet.rstrip():
                prefix = "DRY-RUN UNCHANGED" if dry_run else "UNCHANGED"
                print(f"[{prefix}] {rel(path)}:L{existing.start_line} | ## {target_sec_title} | **{topic_clean}**")
                return 0
            action = "MERGED"
            target_line = existing.start_line
            new_lines = lines[: existing.start_line - 1] + [bullet] + lines[existing.end_line :]
        else:
            if mode == "merge":
                print(
                    f"Error: topic '{topic_clean}' not found in '{rel(path)}' to merge. "
                    "Use --mode add (or auto)."
                )
                return 1
            insert_at = sec.heading_line
            for idx in range(sec.end_line - 1, sec.heading_line - 1, -1):
                if lines[idx].strip():
                    insert_at = idx + 1
                    break
            action = "ADDED"
            target_line = insert_at + 1
            new_lines = lines[:insert_at] + [bullet] + lines[insert_at:]

    if dry_run:
        print(f"[DRY-RUN {action}] {rel(path)}:L{target_line} | ## {target_sec_title} | **{topic_clean}**")
        return 0

    content = newline.join(new_lines) + newline
    path.write_text(content, encoding="utf-8", newline="")
    print(f"[{action}] {rel(path)}:L{target_line} | ## {target_sec_title} | **{topic_clean}**")
    return 0


def cmd_learn_batch(lessons: list[dict], dry_run: bool = False) -> int:
    """Apply a list of lesson dicts in one command with compact summary."""
    if not isinstance(lessons, list) or not lessons:
        print("Error: batch payload must be a non-empty JSON list of lesson objects.")
        return 1

    counts = {"added": 0, "merged": 0, "unchanged": 0, "errors": 0}
    for idx, item in enumerate(lessons, start=1):
        if not isinstance(item, dict):
            print(f"[{idx}] Error: lesson entry must be a JSON object.")
            counts["errors"] += 1
            continue
        topic = str(item.get("topic", "")).strip()
        rule = str(item.get("rule", "")).strip()
        why = str(item["why"]).strip() if item.get("why") else None
        target = str(item.get("target", "auto")).strip() or "auto"
        section = str(item.get("section", "auto")).strip() or "auto"
        mode = str(item.get("mode", "auto")).strip() or "auto"
        create_section = bool(item.get("create_section", False))
        allow_project_name = bool(item.get("allow_project_name", False))

        buf = io.StringIO()
        with redirect_stdout(buf):
            rc = cmd_learn_apply(
                topic=topic,
                rule=rule,
                why=why,
                target=target,
                section=section,
                mode=mode,
                create_section=create_section,
                allow_project_name=allow_project_name,
                dry_run=dry_run,
                quiet=True,
            )
        out = buf.getvalue().strip()
        if out:
            print(out)
        if rc != 0:
            counts["errors"] += 1
        elif "UNCHANGED]" in out:
            counts["unchanged"] += 1
        elif "MERGED]" in out:
            counts["merged"] += 1
        else:
            counts["added"] += 1

    print(
        f"Batch: {counts['added']} added, {counts['merged']} merged, "
        f"{counts['unchanged']} unchanged, {counts['errors']} errors"
    )
    return 1 if counts["errors"] > 0 else 0


def cmd_learn_new_category(
    slug: str,
    title: str,
    scope: str,
    section: str,
    not_here: str | None = None,
    topic: str | None = None,
    rule: str | None = None,
    why: str | None = None,
    allow_project_name: bool = False,
    dry_run: bool = False,
) -> int:
    """Create a new rules/<slug>.md file and register it in AGENTS.md Instruction Index."""
    slug_clean = slug.strip().lower()
    if not KEBAB_RE.match(slug_clean):
        print(f"Error: slug '{slug}' must be kebab-case (a-z, 0-9, hyphens).")
        return 1

    title_clean = title.strip()
    scope_clean = scope.strip().rstrip(".")
    section_clean = section.strip()
    not_here_clean = not_here.strip().rstrip(".") if not_here else ""

    if not title_clean or not scope_clean or not section_clean:
        print("Error: --title, --scope, and --section are required.")
        return 1

    dest = RULES_DIR / f"{slug_clean}.md"
    if dest.exists():
        print(f"Error: category file already exists: {rel(dest)}")
        return 1

    bullet_line: str | None = None
    if topic or rule:
        if not (topic and rule):
            print("Error: provide both --topic and --rule for the initial bullet.")
            return 1
        if not allow_project_name:
            leak = _find_project_name_leak(f"{topic} {rule} {why or ''}")
            if leak:
                print(
                    f"Guardrail blocked: mentions single-project name '{leak}'. "
                    "Use a placeholder like <plugin>/<modid> or pass --allow-project-name."
                )
                return 2
        bullet_line = _format_bullet(topic, rule, why)

    scope_line = f"> **Scope**: {scope_clean}."
    if not_here_clean:
        scope_line += f" | **Not here**: {not_here_clean}."

    md_lines = [
        f"# {title_clean}",
        scope_line,
        "",
        f"## {section_clean}",
    ]
    if bullet_line:
        md_lines.append(bullet_line)

    index_link = f"instructions/rules/{slug_clean}.md"
    index_row = f"| {title_clean} | [{slug_clean}.md]({index_link}) | {scope_clean} |"

    agents_update_msg = "skipped (AGENTS.md missing)"
    new_agents_content: str | None = None
    if AGENTS_MD_PATH.is_file():
        agents_raw = AGENTS_MD_PATH.read_text(encoding="utf-8", errors="replace")
        agents_nl = "\r\n" if "\r\n" in agents_raw else "\n"
        if index_link in agents_raw:
            agents_update_msg = "AGENTS.md already indexed"
        else:
            agents_lines = agents_raw.splitlines()
            in_index = False
            last_rule_idx = -1
            for i, line in enumerate(agents_lines):
                if line.strip().lower() == "## instruction index":
                    in_index = True
                    continue
                if in_index and line.startswith("## "):
                    break
                if in_index and "instructions/rules/" in line and line.lstrip().startswith("|"):
                    last_rule_idx = i
            if last_rule_idx >= 0:
                agents_lines.insert(last_rule_idx + 1, index_row)
                new_agents_content = agents_nl.join(agents_lines) + agents_nl
                agents_update_msg = f"AGENTS.md:L{last_rule_idx + 2}"
            else:
                agents_update_msg = "warning: could not locate Instruction Index rules row in AGENTS.md"

    if dry_run:
        print(f"[DRY-RUN CREATED] {rel(dest)} | ## {section_clean} | {agents_update_msg}")
        print(index_row)
        return 0

    RULES_DIR.mkdir(parents=True, exist_ok=True)
    dest.write_text("\n".join(md_lines) + "\n", encoding="utf-8", newline="")
    if new_agents_content is not None:
        AGENTS_MD_PATH.write_text(new_agents_content, encoding="utf-8", newline="")
    print(f"[CREATED] {rel(dest)} | ## {section_clean} | {agents_update_msg}")
    return 0
