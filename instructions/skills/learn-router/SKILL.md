---
name: learn-router
description: >-
  Activate whenever `/learn` is run or the user asks to save, remember, or persist
  a reusable rule, pattern, fix, or workflow lesson. Routes by category first and
  drills down only into the matched file/section to minimize token usage.
---

# Ultra-Low-Token `/learn` Router

1. **Step 1 — Check High-Token Script Trigger**:
   - Did learning/solving this require **3+ tool calls**, repeated file/API/log reads, verbose output parsing, or repetitive boilerplate/verification?
   - Optional scan: `python3.15 instructions/scripts/ag.py learn audit --latest-transcript` (or `--transcript <path>`).

2. **Step 2 — If High-Token, Create & Place a Python Script in 1 Command**:
   - Run: `python3.15 instructions/scripts/ag.py script new --name <slug> --scope <scope> --summary "<1-line>" --usage "<args>" --triggers "<kw>" --rule-topic "<Topic>" --why "<Why>" --body-file <path>` (or `--stdin` / `--code`).
   - **Placement by `--scope`** (auto-resolved; preview with `ag.py script locate`):
     - `skill:<name>` → `instructions/skills/<name>/scripts/<slug>.py` (links into `SKILL.md` `## Scripts`)
     - `<category>` (rule/doc alias) → `instructions/scripts/tools/<category>/<slug>.py` (links into rule file)
     - `general` → `instructions/scripts/tools/general/<slug>.py` (links into `build-tooling`)
     - `project:<Name>` → `workspace/<Name>/scripts/<slug>.py` (not linked into global rules)
   - Automatically checks syntax (`ast.parse`), smoke-tests (`--help`), registers in `instructions/scripts/tools/registry.json`, and links a concise rule pointing to `ag.py tool run <slug>`.

3. **Step 3 — Persist Rule(s) in 1 Call (0 `read_file` / `edit_file` calls)**:
   - **Single rule** (auto-routes & dedupes): `python3.15 instructions/scripts/ag.py learn apply --topic "<Topic>" --rule "<Actionable rule>" --why "<Why>" [--target <alias|auto>] [--section <heading|auto>]`
   - **Multiple rules**: `python3.15 instructions/scripts/ag.py learn batch --json '[...]'` (or `--file <path>` / `--stdin`).
   - **New category**: `python3.15 instructions/scripts/ag.py learn new-category --slug <kebab> --title "<Title>" --scope "<Scope>" --section "<Heading>" [--topic ... --rule ... --why ...]` (see [references/new-category-guide.md](./references/new-category-guide.md)).
   - **Fallback only on ambiguity**: `python3.15 instructions/scripts/ag.py learn map` (1-line-per-file map) or `ag.py learn probe --target <alias> --query "<kw>"`.
   - **Skill markdown updates**: see [references/skill-update-guide.md](./references/skill-update-guide.md) only when editing a `SKILL.md`.

4. **Step 4 — Brief Confirmation**: Report the script's 1–2 line output (plus created script path & `ag.py tool run <slug>` if generated). Never re-read edited files.
