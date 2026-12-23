"""Standalone CLI wrapper to create, locate, list, and sync learned Python scripts.

@tool: script_scaffold
@scope: skill:learn-router
@summary: Scaffold, auto-place, syntax-check, smoke-test, and register reusable Python tools
@usage: <new|locate|list|sync> [flags]
@triggers: create script, high token script, place python script, tool registry
"""
from __future__ import annotations

import argparse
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

from lib.script_manager import (  # noqa: E402
    cmd_script_locate,
    cmd_script_new,
    cmd_tool_list,
    cmd_tool_sync,
)


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(prog="script_scaffold", description="Manage learned Python helper scripts.")
    sub = p.add_subparsers(dest="cmd", required=True)

    pn = sub.add_parser("new", help="Create, verify, register, and link a new Python script.")
    pn.add_argument("--name", required=True)
    pn.add_argument("--scope", default="auto")
    pn.add_argument("--summary", default="")
    pn.add_argument("--usage", default="")
    pn.add_argument("--triggers", default="")
    pn.add_argument("--body-file")
    pn.add_argument("--code")
    pn.add_argument("--stdin", action="store_true")
    pn.add_argument("--rule-target")
    pn.add_argument("--rule-section", default="auto")
    pn.add_argument("--rule-topic")
    pn.add_argument("--why")
    pn.add_argument("--no-link", action="store_true")
    pn.add_argument("--overwrite", action="store_true")
    pn.add_argument("--dry-run", action="store_true")

    pl = sub.add_parser("locate", help="Preview destination path for a script without writing.")
    pl.add_argument("--name", required=True)
    pl.add_argument("--scope", default="auto")
    pl.add_argument("--summary", default="")
    pl.add_argument("--triggers", default="")

    plist = sub.add_parser("list", help="List registered learned Python tools.")
    plist.add_argument("--scope")
    plist.add_argument("--query")

    sub.add_parser("sync", help="Rescan disk and refresh tools/registry.json.")
    return p


def main(argv: list[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    try:
        if args.cmd == "new":
            body: str | None = None
            if args.body_file:
                body = Path(args.body_file).read_text(encoding="utf-8")
            elif args.code is not None:
                body = args.code
            elif args.stdin:
                body = sys.stdin.read()
            return cmd_script_new(
                name=args.name,
                scope=args.scope,
                summary=args.summary,
                usage=args.usage,
                triggers=args.triggers,
                body=body,
                rule_target=args.rule_target,
                rule_section=args.rule_section,
                rule_topic=args.rule_topic,
                why=args.why,
                no_link=args.no_link,
                overwrite=args.overwrite,
                dry_run=args.dry_run,
            )
        if args.cmd == "locate":
            return cmd_script_locate(args.name, scope=args.scope, summary=args.summary, triggers=args.triggers)
        if args.cmd == "list":
            return cmd_tool_list(scope=args.scope, query=args.query)
        if args.cmd == "sync":
            return cmd_tool_sync()
    except (OSError, ValueError) as exc:
        print(f"Error: {exc}", file=sys.stderr)
        return 1
    return 1


if __name__ == "__main__":
    raise SystemExit(main())
