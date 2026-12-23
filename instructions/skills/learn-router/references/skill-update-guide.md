# Updating Skills, References & Skill Scripts

Route directly to the single matching target alias — never read sibling files in `references/`:

- **Fabric 26.3 mod template** → `fabric-mod-template`
- **Paper + AgentLib + Brigadier template** → `paper-agentlib-template`
- **MopoFabricLib API reference** → `mopo-fabric-lib`
- **Project scaffold / IntelliJ launch flow** → `skill:intellij-new-project`
- **Fabric mod workflow router** → `skill:mc26-fabric-dev`
- **Blender hybrid & MC map workflow** → `skill:blender-workflow`
- **Learn router** → `skill:learn-router`

## Steps
1. Probe locally if unsure of headings: `python3.15 instructions/scripts/ag.py learn probe --target <alias> --query "<kw>"`.
2. Update in 1 command: `python3.15 instructions/scripts/ag.py learn apply --target <alias> --section "<heading|auto>" --topic "<Topic>" --rule "<Actionable rule>" --why "<Why>"`.
3. For **skill-scoped Python helper scripts**, place them in `instructions/skills/<skill>/scripts/` via:
   `python3.15 instructions/scripts/ag.py script new --name <slug> --scope skill:<skill> --summary "<1-line>" --body-file <path>` (automatically smoke-tests, registers, and links under `## Scripts`).
4. Never re-read edited files; report the script's 1–2 line output.
