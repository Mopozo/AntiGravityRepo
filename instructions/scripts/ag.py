"""Unified local CLI toolkit for rules/learn, Java code inspection, API lookups, and scaffolding.

Always invoke with `python3.15 instructions/scripts/ag.py ...` on Windows.
"""
from __future__ import annotations

import argparse
import importlib.util
import json
import sys
from pathlib import Path

# Reconfigure stdout/stderr to UTF-8 so PowerShell 5.1 cp1252 never crashes on Unicode symbols.
if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
if hasattr(sys.stderr, "reconfigure"):
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")

# Ensure sibling lib/ package is importable regardless of cwd.
_SCRIPT_DIR = Path(__file__).resolve().parent
if str(_SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(_SCRIPT_DIR))

from lib.api_inspect import (  # noqa: E402
    ALL_SOURCES,
    CACHE_SOURCES,
    cmd_api_index,
    cmd_api_lookup,
    cmd_api_search,
    cmd_api_status,
)
from lib.code_inspect import cmd_find, cmd_map, cmd_outline, cmd_slice  # noqa: E402
from lib.paths import SKILLS_DIR  # noqa: E402
from lib.rules_learn import (  # noqa: E402
    cmd_learn_apply,
    cmd_learn_batch,
    cmd_learn_map,
    cmd_learn_new_category,
    cmd_learn_probe,
    cmd_learn_upsert,
    cmd_rules,
)
from lib.scaffolder import cmd_open_idea, cmd_scaffold  # noqa: E402
from lib.script_manager import (  # noqa: E402
    cmd_script_locate,
    cmd_script_new,
    cmd_tool_list,
    cmd_tool_run,
    cmd_tool_sync,
)


def _run_learn_audit(rules: bool, transcript: str | None, latest_transcript: bool) -> int:
    audit_path = SKILLS_DIR / "learn-router" / "scripts" / "learn_audit.py"
    if not audit_path.is_file():
        print(f"Error: learn_audit.py not found at {audit_path}", file=sys.stderr)
        return 1
    spec = importlib.util.spec_from_file_location("_learn_audit", audit_path)
    if spec is None or spec.loader is None:
        print(f"Error: could not load {audit_path}", file=sys.stderr)
        return 1
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    audit_args: list[str] = []
    if rules:
        audit_args.append("--rules")
    if transcript:
        audit_args.extend(["--transcript", transcript])
    if latest_transcript:
        audit_args.append("--latest-transcript")
    return int(mod.main(audit_args))


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        prog="ag.py",
        description="Local zero-token helper CLI for AntiGravity rules, Java code reading, API lookup, and scaffolding.",
    )
    sub = parser.add_subparsers(dest="command", required=True)

    # rules
    p_rules = sub.add_parser("rules", help="Search workspace rules/docs/templates or list ## headings.")
    p_rules.add_argument("query", nargs="*", help="Search query words.")
    p_rules.add_argument("--category", "-c", help="Target alias (e.g. build-tooling, fabric-mods, paper-plugins).")
    p_rules.add_argument("--headings", action="store_true", help="List ## headings with line ranges.")
    p_rules.add_argument("--limit", "-n", type=int, default=8, help="Max results (default 8).")

    # learn
    p_learn = sub.add_parser("learn", help="Probe or safely upsert bullets into rules/docs without reading full files.")
    learn_sub = p_learn.add_subparsers(dest="learn_cmd", required=True)

    p_lp = learn_sub.add_parser("probe", help="List ## sections and matching/similar bullets in target file.")
    p_lp.add_argument("--target", "-t", required=True, help="Category alias or path under instructions/.")
    p_lp.add_argument("--query", "-q", help="Optional keyword/topic to check for existing or similar rules.")

    p_lu = learn_sub.add_parser("upsert", help="Add or merge a rule bullet into a ## section with guardrails.")
    p_lu.add_argument("--target", "-t", required=True, help="Category alias or path under instructions/.")
    p_lu.add_argument("--section", "-s", required=True, help="Exact or unique substring of ## section heading.")
    p_lu.add_argument("--topic", required=True, help="Short bold topic label.")
    p_lu.add_argument("--rule", required=True, help="Actionable rule text.")
    p_lu.add_argument("--why", help="Short context/why appended as `— *why*`.")
    p_lu.add_argument("--mode", choices=("auto", "add", "merge"), default="auto", help="Insert mode (default auto).")
    p_lu.add_argument("--create-section", action="store_true", help="Create ## section if missing.")
    p_lu.add_argument("--allow-project-name", action="store_true", help="Override single-project-name guardrail.")
    p_lu.add_argument("--dry-run", action="store_true", help="Preview change without writing.")

    p_lm = learn_sub.add_parser("map", help="Print compact 1-line-per-file map of targets and ## headings.")
    p_lm.add_argument("--rules-only", action="store_true", help="Show only instructions/rules/*.md.")

    p_la = learn_sub.add_parser("apply", help="One-shot auto-routed rule upsert with full-file dedupe.")
    p_la.add_argument("--topic", required=True, help="Short bold topic label.")
    p_la.add_argument("--rule", required=True, help="Actionable rule text.")
    p_la.add_argument("--why", help="Short context/why appended as `— *why*`.")
    p_la.add_argument("--target", "-t", default="auto", help="Category alias or 'auto' (default auto).")
    p_la.add_argument("--section", "-s", default="auto", help="Section heading or 'auto' (default auto).")
    p_la.add_argument("--mode", choices=("auto", "add", "merge"), default="auto", help="Insert mode (default auto).")
    p_la.add_argument("--create-section", action="store_true", help="Create ## section if missing.")
    p_la.add_argument("--allow-project-name", action="store_true", help="Override single-project-name guardrail.")
    p_la.add_argument("--dry-run", action="store_true", help="Preview change without writing.")

    p_lb = learn_sub.add_parser("batch", help="Apply multiple JSON lesson objects in a single command.")
    p_lb.add_argument("--json", dest="json_str", help="Inline JSON list of lesson objects.")
    p_lb.add_argument("--file", dest="json_file", help="Path to JSON file containing lesson list.")
    p_lb.add_argument("--stdin", action="store_true", help="Read JSON lesson list from stdin.")
    p_lb.add_argument("--dry-run", action="store_true", help="Preview changes without writing.")

    p_ln = learn_sub.add_parser("new-category", help="Create rules/<slug>.md and add it to AGENTS.md.")
    p_ln.add_argument("--slug", required=True, help="Kebab-case filename slug (e.g. testing-qa).")
    p_ln.add_argument("--title", required=True, help="Category heading & AGENTS.md label.")
    p_ln.add_argument("--scope", required=True, help="Concise scope description.")
    p_ln.add_argument("--not-here", help="Optional neighboring categories excluded from this file.")
    p_ln.add_argument("--section", required=True, help="First ## section heading.")
    p_ln.add_argument("--topic", help="Optional initial rule topic.")
    p_ln.add_argument("--rule", help="Optional initial rule text.")
    p_ln.add_argument("--why", help="Optional initial rule context/why.")
    p_ln.add_argument("--allow-project-name", action="store_true", help="Override single-project-name guardrail.")
    p_ln.add_argument("--dry-run", action="store_true", help="Preview without writing.")

    p_lau = learn_sub.add_parser("audit", help="Audit rules hygiene or scan transcripts for high-token script candidates.")
    p_lau.add_argument("--rules", action="store_true", help="Audit instructions/rules/*.md (default).")
    p_lau.add_argument("--transcript", help="Path to transcript.jsonl to scan.")
    p_lau.add_argument("--latest-transcript", action="store_true", help="Auto-find newest Antigravity transcript.jsonl.")

    # script
    p_scr = sub.add_parser("script", help="Create or locate reusable Python scripts for high-token lessons.")
    scr_sub = p_scr.add_subparsers(dest="script_cmd", required=True)

    p_sn = scr_sub.add_parser("new", help="Create, syntax-check, smoke-test, register, and link a Python script.")
    p_sn.add_argument("--name", required=True, help="Script name (normalized to snake_case).")
    p_sn.add_argument("--scope", default="auto", help="auto | general | <category> | skill:<name> | project:<Name>")
    p_sn.add_argument("--summary", default="", help="One-line description of what the script automates.")
    p_sn.add_argument("--usage", default="", help="Usage arguments appended in auto-linked rule.")
    p_sn.add_argument("--triggers", default="", help="Comma-separated trigger keywords for discovery/auto-routing.")
    p_sn.add_argument("--body-file", help="Path to Python script/body to embed.")
    p_sn.add_argument("--code", help="Inline Python body/script.")
    p_sn.add_argument("--stdin", action="store_true", help="Read Python body/script from stdin.")
    p_sn.add_argument("--rule-target", help="Override target alias for rule auto-link.")
    p_sn.add_argument("--rule-section", default="auto", help="Override section heading for rule auto-link.")
    p_sn.add_argument("--rule-topic", help="Override bold topic for rule auto-link.")
    p_sn.add_argument("--why", help="Context/why for auto-linked rule.")
    p_sn.add_argument("--no-link", action="store_true", help="Do not link the script into rules/SKILL.md.")
    p_sn.add_argument("--overwrite", action="store_true", help="Overwrite existing script file.")
    p_sn.add_argument("--dry-run", action="store_true", help="Preview placement without writing.")

    p_sl = scr_sub.add_parser("locate", help="Preview the exact destination path for a learned Python script.")
    p_sl.add_argument("--name", required=True, help="Script name.")
    p_sl.add_argument("--scope", default="auto", help="auto | general | <category> | skill:<name> | project:<Name>")
    p_sl.add_argument("--summary", default="", help="Summary text used when scope=auto.")
    p_sl.add_argument("--triggers", default="", help="Trigger keywords used when scope=auto.")

    # tool
    p_tool = sub.add_parser("tool", help="List, run, or sync registered learned Python tools.")
    tool_sub = p_tool.add_subparsers(dest="tool_cmd", required=True)

    p_tl = tool_sub.add_parser("list", help="List registered Python helper tools.")
    p_tl.add_argument("--scope", help="Filter by scope substring.")
    p_tl.add_argument("--query", "-q", help="Filter by name, summary, or triggers.")

    p_tr = tool_sub.add_parser("run", help="Run a registered Python helper tool (forwards all trailing flags).")
    p_tr.add_argument("name", help="Tool name from `ag.py tool list`.")
    p_tr.add_argument("tool_args", nargs=argparse.REMAINDER, help="Arguments passed verbatim to the tool.")

    tool_sub.add_parser("sync", help="Rescan disk and rebuild instructions/scripts/tools/registry.json.")

    # map
    p_map = sub.add_parser("map", help="Summarize workspace/ projects or one project's Java structure + metadata.")
    p_map.add_argument("project", nargs="?", help="Project name under workspace/ (omit to list all).")
    p_map.add_argument("--filter", "-f", help="Substring filter for file paths.")

    # outline
    p_out = sub.add_parser("outline", help="Print compact class/method/ctor outline with line ranges.")
    p_out.add_argument("target", help="Java file path or class name.")
    p_out.add_argument("--project", "-p", help="Workspace project name to narrow search.")
    p_out.add_argument("--public-only", action="store_true", help="Show only public/protected members.")
    p_out.add_argument("--fields", action="store_true", help="Include field declarations.")

    # slice
    p_slice = sub.add_parser("slice", help="Extract only a method, owner.method, or line range from a Java file.")
    p_slice.add_argument("target", help="Java file path or class name.")
    p_slice.add_argument("selector", help="Method name, Owner.method, method#N, or line range (e.g. L45-90).")
    p_slice.add_argument("--project", "-p", help="Workspace project name to narrow search.")
    p_slice.add_argument("--context", "-C", type=int, default=0, help="Extra context lines around range.")

    # find
    p_find = sub.add_parser("find", help="Search Java declarations or text across a project (or 'all').")
    p_find.add_argument("project", help="Project name under workspace/ or 'all'.")
    p_find.add_argument("query", help="Substring query.")
    p_find.add_argument("--kind", "-k", choices=("decl", "class", "method", "field", "text"), default="decl")
    p_find.add_argument("--limit", "-n", type=int, default=30)

    # api
    p_api = sub.add_parser("api", help="Inspect live workspace libraries and cached MC/Fabric/Paper JAR APIs.")
    api_sub = p_api.add_subparsers(dest="api_cmd", required=True)

    p_al = api_sub.add_parser("lookup", help="Look up public signatures of a class.")
    p_al.add_argument("query", help="Simple class name, FQCN, or substring.")
    p_al.add_argument("--source", "-s", choices=("all", *ALL_SOURCES), default="all")
    p_al.add_argument("--member", "-m", help="Filter members by substring.")
    p_al.add_argument("--full", action="store_true", help="Keep full package names in signatures.")
    p_al.add_argument("--limit", "-n", type=int, default=40)

    p_as = api_sub.add_parser("search", help="Search across class names and member signatures.")
    p_as.add_argument("query", help="Substring to match.")
    p_as.add_argument("--source", "-s", choices=("all", *ALL_SOURCES), default="all")
    p_as.add_argument("--limit", "-n", type=int, default=25)

    p_ai = api_sub.add_parser("index", help="Build/refresh offline SQLite JAR signature cache via javap.")
    p_ai.add_argument("--source", "-s", choices=("all", *CACHE_SOURCES), default="all")
    p_ai.add_argument("--mc-version", default="26.3")

    api_sub.add_parser("status", help="Show live library counts and SQLite cache stats.")

    # scaffold
    p_sc = sub.add_parser("scaffold", help="Generate a Fabric 26.3 mod, Paper+AgentLib plugin, or Bridge pair.")
    p_sc.add_argument("--type", "-t", choices=("fabric", "paper", "bridge"), required=True)
    p_sc.add_argument("--name", required=True, help="Project name (e.g. MyMod).")
    p_sc.add_argument("--package", help="Override base Java package.")
    p_sc.add_argument("--mod-id", help="Override mod/permission ID.")
    p_sc.add_argument("--cmd", help="Override Paper root command literal.")
    p_sc.add_argument("--description", help="Override Fabric mod description.")
    p_sc.add_argument("--vault", action="store_true", help="Include VaultAPI repo/dependency & softdepend.")
    p_sc.add_argument("--shade", action="store_true", help="Include maven-shade-plugin in pom.xml.")
    p_sc.add_argument("--dest", help="Override destination directory (default workspace/<Name>).")
    p_sc.add_argument("--force", action="store_true", help="Allow writing into a non-empty directory.")
    p_sc.add_argument("--open-idea", action="store_true", help="Launch IntelliJ IDEA after scaffolding.")

    # open-idea
    p_idea = sub.add_parser("open-idea", help="Open a workspace project in IntelliJ IDEA (non-blocking).")
    p_idea.add_argument("target", help="Project name under workspace/ or explicit path.")

    return parser


def main(argv: list[str] | None = None) -> int:
    raw_argv = list(sys.argv[1:] if argv is None else argv)
    # Forward all trailing flags verbatim for `ag.py tool run <name> ...` so argparse never swallows --help / -h.
    if len(raw_argv) >= 3 and raw_argv[0] == "tool" and raw_argv[1] == "run" and raw_argv[2] not in ("-h", "--help"):
        return cmd_tool_run(raw_argv[2], raw_argv[3:])

    parser = build_parser()
    args = parser.parse_args(raw_argv)
    try:
        if args.command == "rules":
            return cmd_rules(
                " ".join(args.query),
                category=args.category,
                headings_only=args.headings,
                limit=args.limit,
            )
        if args.command == "learn":
            if args.learn_cmd == "probe":
                return cmd_learn_probe(args.target, query=args.query)
            if args.learn_cmd == "upsert":
                return cmd_learn_upsert(
                    args.target,
                    args.section,
                    args.topic,
                    args.rule,
                    why=args.why,
                    mode=args.mode,
                    create_section=args.create_section,
                    allow_project_name=args.allow_project_name,
                    dry_run=args.dry_run,
                )
            if args.learn_cmd == "map":
                return cmd_learn_map(rules_only=args.rules_only)
            if args.learn_cmd == "apply":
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
            if args.learn_cmd == "batch":
                if args.json_str is not None:
                    raw = args.json_str
                elif args.json_file:
                    raw = Path(args.json_file).read_text(encoding="utf-8")
                elif args.stdin:
                    raw = sys.stdin.read()
                else:
                    raise ValueError("Provide --json, --file, or --stdin for `learn batch`.")
                lessons = json.loads(raw)
                return cmd_learn_batch(lessons, dry_run=args.dry_run)
            if args.learn_cmd == "new-category":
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
            if args.learn_cmd == "audit":
                return _run_learn_audit(args.rules, args.transcript, args.latest_transcript)
        if args.command == "script":
            if args.script_cmd == "new":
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
            if args.script_cmd == "locate":
                return cmd_script_locate(args.name, scope=args.scope, summary=args.summary, triggers=args.triggers)
        if args.command == "tool":
            if args.tool_cmd == "list":
                return cmd_tool_list(scope=args.scope, query=args.query)
            if args.tool_cmd == "run":
                return cmd_tool_run(args.name, list(args.tool_args))
            if args.tool_cmd == "sync":
                return cmd_tool_sync()
        if args.command == "map":
            return cmd_map(project=args.project, filter_pat=args.filter)
        if args.command == "outline":
            return cmd_outline(
                args.target,
                project=args.project,
                public_only=args.public_only,
                include_fields=args.fields,
            )
        if args.command == "slice":
            return cmd_slice(args.target, args.selector, project=args.project, context=args.context)
        if args.command == "find":
            return cmd_find(args.project, args.query, kind=args.kind, limit=args.limit)
        if args.command == "api":
            if args.api_cmd == "lookup":
                return cmd_api_lookup(
                    args.query,
                    source=args.source,
                    member=args.member,
                    full=args.full,
                    limit=args.limit,
                )
            if args.api_cmd == "search":
                return cmd_api_search(args.query, source=args.source, limit=args.limit)
            if args.api_cmd == "index":
                return cmd_api_index(source=args.source, mc_version=args.mc_version)
            if args.api_cmd == "status":
                return cmd_api_status()
        if args.command == "scaffold":
            return cmd_scaffold(
                args.type,
                args.name,
                package=args.package,
                mod_id=args.mod_id,
                cmd=args.cmd,
                description=args.description,
                vault=args.vault,
                shade=args.shade,
                dest=args.dest,
                force=args.force,
                open_idea=args.open_idea,
            )
        if args.command == "open-idea":
            return cmd_open_idea(args.target)
    except (FileNotFoundError, ValueError, json.JSONDecodeError) as exc:
        print(f"Error: {exc}", file=sys.stderr)
        return 1
    return 1


if __name__ == "__main__":
    raise SystemExit(main())
