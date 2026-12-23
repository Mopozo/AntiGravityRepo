"""Audit workspace rules health and detect high-token script candidates in transcripts.

@tool: learn_audit
@scope: skill:learn-router
@summary: Audit rules for dupes/bloat/leaks/broken links and scan transcripts for script candidates
@usage: [--rules] [--transcript <path> | --latest-transcript]
@triggers: /learn audit, rule hygiene, duplicate rules, high token, transcript scan, script candidate
"""
from __future__ import annotations

import argparse
import difflib
import json
import re
import sys
from collections import Counter
from pathlib import Path
from typing import Any

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
if hasattr(sys.stderr, "reconfigure"):
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")

_HERE = Path(__file__).resolve()
for _parent in _HERE.parents:
    _cand = _parent / "instructions" / "scripts"
    if (_cand / "lib").is_dir():
        if str(_cand) not in sys.path:
            sys.path.insert(0, str(_cand))
        break

from lib.paths import ROOT_DIR, RULES_DIR, rel  # noqa: E402
from lib.rules_learn import _find_project_name_leak, parse_markdown_sections  # noqa: E402

SCRIPT_PATH_RE = re.compile(r"(instructions/(?:scripts|skills)/[A-Za-z0-9_./-]+\.py)")
VERBOSE_BULLET_LIMIT = 260
REPEAT_CALL_THRESHOLD = 3
SINGLE_OUTPUT_CHAR_THRESHOLD = 6000
TOTAL_IO_CHAR_THRESHOLD = 24000


def audit_rules() -> int:
    if not RULES_DIR.is_dir():
        print("Error: rules directory not found.")
        return 1

    files = sorted(RULES_DIR.glob("*.md"))
    all_topics: list[tuple[str, Path, int, str]] = []
    issues: list[str] = []
    total_bullets = 0

    for f in files:
        _, sections, _ = parse_markdown_sections(f)
        for sec in sections:
            for entry in sec.entries:
                if not entry.text.startswith(("- ", "* ")):
                    continue
                total_bullets += 1
                one_line_len = len(entry.text.replace("\n", " "))
                if one_line_len > VERBOSE_BULLET_LIMIT:
                    label = entry.topic or entry.text[:32]
                    issues.append(f"VERBOSE {rel(f)}:L{entry.start_line} ({one_line_len} chars) {label}")

                leak = _find_project_name_leak(entry.text)
                if leak:
                    issues.append(f"LEAK    {rel(f)}:L{entry.start_line} mentions '{leak}'")

                for m in SCRIPT_PATH_RE.finditer(entry.text):
                    sp = m.group(1)
                    if "<" in sp or ">" in sp or "*" in sp:
                        continue
                    if not (ROOT_DIR / sp).is_file():
                        issues.append(f"BROKEN  {rel(f)}:L{entry.start_line} missing {sp}")

                if entry.topic:
                    all_topics.append((entry.topic.lower(), f, entry.start_line, entry.topic))

    # Cross-file near-duplicate topics
    seen_pairs: set[tuple[str, str]] = set()
    for i in range(len(all_topics)):
        t1, f1, l1, raw1 = all_topics[i]
        for j in range(i + 1, len(all_topics)):
            t2, f2, l2, raw2 = all_topics[j]
            if f1.resolve() == f2.resolve():
                continue
            ratio = difflib.SequenceMatcher(None, t1, t2).ratio()
            if t1 == t2 or ratio >= 0.75:
                key = tuple(sorted((f"{rel(f1)}:L{l1}", f"{rel(f2)}:L{l2}")))
                if key not in seen_pairs:
                    seen_pairs.add(key)
                    issues.append(
                        f"DUPE    {rel(f1)}:L{l1} '{raw1}' ~ {rel(f2)}:L{l2} '{raw2}' ({ratio:.2f})"
                    )

    if not issues:
        print(f"OK: {len(files)} files, {total_bullets} bullets, 0 issues")
        return 0

    for line in issues:
        print(line)
    print(f"Summary: {len(files)} files, {total_bullets} bullets, {len(issues)} issues")
    return 0


def _find_latest_transcript() -> Path | None:
    brain_dir = Path.home() / ".gemini" / "antigravity" / "brain"
    try:
        if not brain_dir.is_dir():
            return None
        candidates = list(brain_dir.glob("*/.system_generated/logs/transcript.jsonl"))
    except OSError:
        return None
    if not candidates:
        return None
    try:
        candidates.sort(key=lambda p: p.stat().st_mtime, reverse=True)
    except OSError:
        pass
    return candidates[0]


def _extract_tool_events(obj: Any, calls: list[tuple[str, str]], output_sizes: list[tuple[str, int]]) -> None:
    if isinstance(obj, dict):
        # Detect function/tool call style dicts
        fn_call = obj.get("functionCall")
        if isinstance(fn_call, dict):
            name = str(fn_call.get("name", "unknown"))
            args = fn_call.get("args", {})
            target = _summarize_args(args)
            calls.append((name, target))
            return

        name_key = None
        for k in ("tool_name", "toolName", "tool", "name"):
            v = obj.get(k)
            if isinstance(v, str) and v and len(v) < 64 and not v.startswith("{"):
                # Heuristic: ensure dict actually looks like a tool call/result
                if any(ak in obj for ak in ("args", "arguments", "parameters", "input", "CommandLine", "Path")):
                    name_key = v
                    break
        if name_key:
            arg_obj = obj.get("args") or obj.get("arguments") or obj.get("parameters") or obj.get("input") or obj
            calls.append((name_key, _summarize_args(arg_obj)))

        # Detect tool output/response payload sizes
        for k in ("functionResponse", "tool_result", "toolResult", "output", "response"):
            if k in obj and obj[k] is not None:
                val = obj[k]
                label = str(obj.get("name") or obj.get("tool_name") or obj.get("tool") or k)
                if isinstance(val, dict):
                    label = str(val.get("name") or label)
                size = len(json.dumps(val, ensure_ascii=False)) if not isinstance(val, str) else len(val)
                if size >= 120:
                    output_sizes.append((label, size))

        for v in obj.values():
            if isinstance(v, (dict, list)):
                _extract_tool_events(v, calls, output_sizes)
    elif isinstance(obj, list):
        for item in obj:
            _extract_tool_events(item, calls, output_sizes)


def _summarize_args(args: Any) -> str:
    if not isinstance(args, dict):
        return ""
    for k in ("CommandLine", "Path", "query", "Target", "Pattern"):
        v = args.get(k)
        if isinstance(v, str) and v.strip():
            s = v.strip().splitlines()[0]
            if k == "CommandLine":
                parts = s.split()
                return " ".join(parts[:3])[:60]
            return s[:60]
    return ""


def _suggest_scope(pattern: str) -> str:
    low = pattern.lower()
    if any(w in low for w in ("gradle", "mvn", "maven", "javap", "jdk")):
        return "build-tooling"
    if any(w in low for w in ("fabric", "loom", "mannequin", "mc26", "minecraft")):
        return "fabric-mods"
    if any(w in low for w in ("paper", "spigot", "bukkit", "brigadier")):
        return "paper-plugins"
    if any(w in low for w in ("gui", "screen", "render", "widget", "texture")):
        return "gui-rendering"
    if any(w in low for w in ("learn", "rules_learn", "skill")):
        return "skill:learn-router"
    return "general"


def audit_transcript(path: Path) -> int:
    try:
        raw_lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
    except PermissionError:
        print(f"Transcript inaccessible (PermissionError): {path}. Pass a readable --transcript <path>.")
        return 0
    except OSError as exc:
        print(f"Transcript unreadable: {path} ({exc}).")
        return 0

    calls: list[tuple[str, str]] = []
    output_sizes: list[tuple[str, int]] = []
    bad_lines = 0
    total_chars = 0

    for line in raw_lines:
        s = line.strip()
        if not s:
            continue
        total_chars += len(s)
        try:
            obj = json.loads(s)
        except json.JSONDecodeError:
            bad_lines += 1
            continue
        _extract_tool_events(obj, calls, output_sizes)

    tool_counts = Counter(name for name, _ in calls)
    pattern_counts = Counter(f"{name}:{target}" if target else name for name, target in calls)
    io_chars = sum(sz for _, sz in output_sizes)
    est_tokens = (io_chars if io_chars else total_chars) // 4

    print(f"Transcript: {path.name} | calls={len(calls)} | est_tokens={est_tokens} | io_chars={io_chars or total_chars}")
    if tool_counts:
        top_tools = ", ".join(f"{k}={v}" for k, v in tool_counts.most_common(5))
        print(f"Top tools: {top_tools}")
    if bad_lines:
        print(f"Skipped malformed lines: {bad_lines}")

    candidates: list[str] = []
    for pat, cnt in pattern_counts.most_common(5):
        if cnt >= REPEAT_CALL_THRESHOLD:
            candidates.append(f"SCRIPT CANDIDATE: repeated {cnt}x '{pat}' -> suggested --scope {_suggest_scope(pat)}")
    max_out = max(output_sizes, key=lambda x: x[1], default=None)
    if max_out and max_out[1] >= SINGLE_OUTPUT_CHAR_THRESHOLD:
        candidates.append(
            f"SCRIPT CANDIDATE: large output {max_out[1]} chars from '{max_out[0]}' -> suggested --scope {_suggest_scope(max_out[0])}"
        )
    if (io_chars or total_chars) >= TOTAL_IO_CHAR_THRESHOLD and not candidates:
        candidates.append(
            f"SCRIPT CANDIDATE: high total I/O ({io_chars or total_chars} chars) -> extract reusable helper via ag.py script new"
        )

    for line in candidates[:4]:
        print(line)
    if not candidates:
        print("No high-token script candidates flagged.")
    return 0


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(prog="learn_audit", description="Audit rules and scan transcripts for script candidates.")
    p.add_argument("--rules", action="store_true", help="Audit instructions/rules/*.md (default).")
    p.add_argument("--transcript", help="Path to a transcript.jsonl file to scan.")
    p.add_argument("--latest-transcript", action="store_true", help="Auto-find newest Antigravity transcript.jsonl.")
    return p


def main(argv: list[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    if args.transcript:
        return audit_transcript(Path(args.transcript))
    if args.latest_transcript:
        latest = _find_latest_transcript()
        if latest is None:
            print("No accessible transcript.jsonl found under ~/.gemini/antigravity/brain/. Pass --transcript <path>.")
            return 0
        return audit_transcript(latest)
    return audit_rules()


if __name__ == "__main__":
    raise SystemExit(main())
