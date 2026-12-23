---
name: intellij-new-project
description: >-
  Create and scaffold a new Java/Minecraft project in workspace/<ProjectName> by
  automatically picking the matching template (Fabric 26.3 Mod, Paper Maven + AgentLib +
  Brigadier Plugin, or Fabric Mod + Companion Paper Plugin Bridge), verifying the build,
  and opening it in IntelliJ IDEA. Use whenever the user asks to create, start, or
  scaffold a new project, mod, plugin, or IntelliJ project.
---

# New Project in IntelliJ IDEA

1. **Scaffold Locally in 1 Command** (only use `ask_question` if project name or target platform is ambiguous — no need to read template docs for standard projects):
   - `python3.15 instructions/scripts/ag.py scaffold --type <fabric|paper|bridge> --name <ProjectName> [--vault] [--shade] [--package <pkg>] [--mod-id <id>] [--cmd <cmd>]`
   - Automatically generates `workspace/<ProjectName>` (or `mod/` + `plugin/` for `bridge`), copies Gradle wrapper from `MopoFabricLib` for Fabric mods, configures Paper 26.3 + `AgentLib` + Brigadier (`CommandFallbacks`) for Paper plugins, and wires `<modid>:plugin_bridge` for `bridge` projects. Never place AI instruction files (`.agents/`, `AGENTS.md`) inside the project folder.
   - Reference docs (only for custom deviations): [fabric-mod-template.md](./references/fabric-mod-template.md), [paper-agentlib-template.md](./references/paper-agentlib-template.md), [plugin-bridge-protocol.md](../../docs/plugin-bridge-protocol.md).

2. **Verify Build** (see [build-tooling.md](../../rules/build-tooling.md)):
   - **Fabric mod**: `.\gradlew.bat build --no-daemon --console=plain` (`BypassSandbox: true`).
   - **Paper plugin**: ensure `AgentLib` is installed in `~/.m2` (`mvn clean install` in `workspace/AgentLib` with JDK 25 + IntelliJ's bundled `mvn.cmd` if needed), then run `mvn clean package` (`BypassSandbox: true`).

3. **Open in IntelliJ IDEA** (`BypassSandbox: true`, non-blocking):
   - `python3.15 instructions/scripts/ag.py open-idea <ProjectName>` (prefers Toolbox `idea.cmd`, falls back to IntelliJ `idea64.exe`).
