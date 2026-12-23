# Workspace Instructions & `/learn` Router

Read only the category file(s) needed for the current task.

## Feature Search & Token Efficiency

- **Local CLI first (zero-token reads)**: Before reading full Java files, library sources, or rule docs, run `python3.15 instructions/scripts/ag.py` (`map`, `outline`, `slice`, `find`, `api`, `rules`, `learn`, `tool`, `script`, `scaffold`, `open-idea`) — always use `python3.15` (bare `python`/`py` hit the blocked WindowsApps stub in sandbox).
- **Search only what is required**: When modifying a feature, locate and read only the files and targeted `StartLine`–`EndLine` ranges directly needed for that change; never full-read files >300 lines when targeted reads or `ag.py slice` suffice.
- **Auto-exclude non-relevant files**: Exclude unrelated packages, build/output folders, and large files whose internals are not being edited when running `Select-String` / `Get-ChildItem` searches — *Prevents bloated search outputs from filling context.*
- **Signature-first / `javap` inspection**: For `MopoFabricLib`, `AgentLib`, Minecraft, Fabric, or Paper APIs, check public signatures via `javap.exe` (see [build-tooling.md](instructions/rules/build-tooling.md)) or `Select-String` on `public ` declarations instead of reading full implementation files.
- **Prompt before broad exploration**: If targeted search does not find the relevant class or method, stop and ask the user whether to explore additional classes or where to look rather than scanning unrelated files.
- **Cancel hung commands immediately & retry cleanly**: Always set `NotificationTimeoutSeconds` (`15`–`30`s) on commands expected to terminate; if a command backgrounds with empty/stalled output or appears hung (sandbox `.gradle`/`.m2`/socket lock, interactive prompt, or stalled process), immediately kill it via `manage_task` (`Action: "kill"`) instead of waiting or polling, fix the invocation (e.g., `BypassSandbox: true` or non-interactive flags), and retry once — *Waiting or polling on hung tasks replays full conversation context and burns tokens.*

## Instruction Index

| Category | File | Scope |
| :--- | :--- | :--- |
| Local CLI Toolkit | [ag.py](instructions/scripts/ag.py) | Local Python 3.15 scripts for rules/learn, Java outline/slice/map, API/JAR lookup, & project scaffolding |
| Build & Tooling | [build-tooling.md](instructions/rules/build-tooling.md) | Gradle, JDK, Windows sandbox, Loom, `mavenLocal`, `javap` |
| Java General | [java-general.md](instructions/rules/java-general.md) | Cross-project Java architecture, config/data split, concurrency, testing |
| Fabric Mods | [fabric-mods.md](instructions/rules/fabric-mods.md) | MC 26.3+ Fabric API renames, input, permissions, slots, 3D previews, `NativeImage` |
| Paper Plugins | [paper-plugins.md](instructions/rules/paper-plugins.md) | Paper/Spigot/Purpur server APIs, permissions, listeners, lifecycle |
| GUI & Rendering | [gui-rendering.md](instructions/rules/gui-rendering.md) | GPU/render-loop caching, widgets, Studio UI & UX patterns |
| Networking & APIs | [networking-apis.md](instructions/rules/networking-apis.md) | Client↔Server sync, Creative fallback, external HTTP APIs |
| Blender & 3D Scripting | [blender.md](instructions/rules/blender.md) | Hybrid Python + Blender MCP workflow, section-by-section terrain-first MC maps, block-grid conversion, asset library, headless Blender 5.3 |
| Blender Workflow | [SKILL.md](instructions/skills/blender-workflow/SKILL.md) | 5-step Planner + Python + Blender MCP workflow, terrain-first map sections, MC conversion, & reusable asset library |
| Plugin Bridge Spec | [plugin-bridge-protocol.md](instructions/docs/plugin-bridge-protocol.md) | Full wire protocol & Paper `PluginMessageListener` reference |
| Fabric Mod Workflow | [SKILL.md](instructions/skills/mc26-fabric-dev/SKILL.md) | MC 26.3 mod workflow + [MopoFabricLib API](instructions/skills/mc26-fabric-dev/references/mopo-fabric-lib.md) |
| New Project (IntelliJ) | [SKILL.md](instructions/skills/intellij-new-project/SKILL.md) | Scaffold Fabric, Paper (Maven+AgentLib+Brigadier), or Bridge projects & open in IntelliJ |
| Prompts | [prompts/](instructions/prompts/README.md) | Reusable prompt templates |
| Learn Router | [SKILL.md](instructions/skills/learn-router/SKILL.md) | Progressive category-first `/learn` routing to minimize token usage |

## `/learn` Update Protocol

When `/learn` is run, activate the `learn-router` skill ([SKILL.md](instructions/skills/learn-router/SKILL.md)) — use `ag.py learn apply`/`batch` for 1-call zero-read updates, and run `ag.py script new` to auto-create and place a reusable Python script whenever a learned task took heavy tokens.
