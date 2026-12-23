"""Ultra-low-token /learn entrypoint (apply, batch, map, new-category).

@tool: learn_fast
@scope: skill:learn-router
@summary: One-shot auto-routed /learn apply, batch, map, and new-category CLI
@usage: <apply|batch|map|new-category> [flags]
@triggers: /learn, save rule, batch rules, new category, zero-read upsert
"""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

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

from lib.rules_learn import (  # noqa: E402
    cmd_learn_apply,
    cmd_learn_batch,
    cmd_learn_map,
    cmd_learn_new_category,
)


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(prog="learn_fast", description="Low-token /learn CLI wrapper.")
    sub = p.add_subparsers(dest="cmd", required=True)

    pm = sub.add_parser("map", help="Print compact 1-line-per-file target/section map.")
    pm.add_argument("--rules-only", action="store_true")

    pa = sub.add_parser("apply", help="One-shot auto-routed rule upsert.")
    pa.add_argument("--topic", required=True)
    pa.add_argument("--rule", required=True)
    pa.add_argument("--why")
    pa.add_argument("--target", "-t", default="auto")
    pa.add_argument("--section", "-s", default="auto")
    pa.add_argument("--mode", choices=("auto", "add", "merge"), default="auto")
    pa.add_argument("--create-section", action="store_true")
    pa.add_argument("--allow-project-name", action="store_true")
    pa.add_argument("--dry-run", action="store_true")

    pb = sub.add_parser("batch", help="Apply multiple JSON lesson objects in one call.")
    pb.add_argument("--json", dest="json_str", help="Inline JSON list of lesson objects.")
    pb.add_argument("--file", dest="json_file", help="Path to JSON file containing lesson list.")
    pb.add_argument("--stdin", action="store_true", help="Read JSON lesson list from stdin.")
    pb.add_argument("--dry-run", action="store_true")

    pn = sub.add_parser("new-category", help="Create a new rule category file and index it in AGENTS.md.")
    pn.add_argument("--slug", required=True)
    pn.add_argument("--title", required=True)
    pn.add_argument("--scope", required=True)
    pn.add_argument("--not-here")
    pn.add_argument("--section", required=True)
    pn.add_argument("--topic")
    pn.add_argument("--rule")
    pn.add_argument("--why")
    pn.add_argument("--allow-project-name", action="store_true")
    pn.add_argument("--dry-run", action="store_true")
    return p


def load_batch_payload(json_str: str | None, json_file: str | None, use_stdin: bool) -> list[dict]:
    if json_str is not None:
        raw = json_str
    elif json_file:
        raw = Path(json_file).read_text(encoding="utf-8")
    elif use_stdin:
        raw = sys.stdin.read()
    else:
        raise ValueError("Provide --json, --file, or --stdin for batch payload.")
    data = json.loads(raw)
    if not isinstance(data, list):
        raise ValueError("Batch JSON must be a list of lesson objects.")
    return data


def main(argv: list[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    try:
        if args.cmd == "map":
            return cmd_learn_map(rules_only=args.rules_only)
        if args.cmd == "apply":
            return cmd_learn_apply(
                topic=args.topic,
                rule=args.rule,
                why=args.why,
                target=args.target,
                section=args.section,
                mode=args.mode,
                create_section=args.create_section,
                allow_project_name=args.allow_project_name,
                dry_run=args.dry_run,
            )
        if args.cmd == "batch":
            lessons = load_batch_payload(args.json_str, args.json_file, args.stdin)
            return cmd_learn_batch(lessons, dry_run=args.dry_run)
        if args.cmd == "new-category":
            return cmd_learn_new_category(
                slug=args.slug,
                title=args.title,
                scope=args.scope,
                section=args.section,
                not_here=args.not_here,
                topic=args.topic,
                rule=args.rule,
                why=args.why,
                allow_project_name=args.allow_project_name,
                dry_run=args.dry_run,
            )
    except (OSError, ValueError, json.JSONDecodeError) as exc:
        print(f"Error: {exc}", file=sys.stderr)
        return 1
    return 1


if __name__ == "__main__":
    raise SystemExit(main())
