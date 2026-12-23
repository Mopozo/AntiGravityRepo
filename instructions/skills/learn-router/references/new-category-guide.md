# Adding a New Category

Use this only when no existing rule file, skill, doc, or prompt folder fits the lesson.

## 1-Command Creation (Zero Manual Edits)

```powershell
python3.15 instructions/scripts/ag.py learn new-category --slug <kebab-case> --title "<Category Title>" --scope "<what belongs here>" --not-here "<neighboring categories>" --section "<First Section>" --topic "<Topic>" --rule "<Actionable rule>" --why "<Context/Why>"
```

This creates `instructions/rules/<slug>.md` and automatically inserts the row into `AGENTS.md`'s `## Instruction Index` (pass `--dry-run` to preview). All `ag.py learn` and `ag.py script` commands dynamically discover new rule files — no manual edits to `SKILL.md` or `rules_learn.py` are required.

## New Skill (`instructions/skills/<skill-name>/SKILL.md`)
- Place the new skill folder under `instructions/skills/`; it is auto-discovered via `.agents/skills.json`.
- Keep `SKILL.md` lean; put detailed docs in `references/` and skill-scoped Python helpers in `scripts/`.
