---
name: mc26-fabric-dev
description: >-
  Build, inspect, and scaffold Minecraft 26.3 Fabric mods fast using MopoFabricLib
  (mavenLocal), cached Loom/Fabric API jars, javap, and Gradle outside the Windows sandbox.
  Use when creating new Fabric 26.3 mods, compiling, debugging MC 26.3 API renames,
  building Dark Studio GUIs, handling SNBT/sync, or working with Entity/Head previews.
---

# Minecraft 26.3 & MopoFabricLib Workflow

1. **Use Local CLI First (0 full-file reads)**:
   - **API / Signature Lookup**: `python3.15 instructions/scripts/ag.py api lookup <Class> [--source all|mopofabriclib|agentlib|mc26|fabric-api|paper] [--member <name>]` or `ag.py api search <query>`.
   - **Project Inspection**: `python3.15 instructions/scripts/ag.py map [Project]`, `outline <Class> --project <Project>`, `slice <Class> <method|Lstart-end> --project <Project>`, `find <Project> <query>`.
   - **Rules Lookup**: `python3.15 instructions/scripts/ag.py rules <keywords> [--category <alias>]` instead of reading full `rules/*.md` files.
   - **Scaffold New Mod**: `python3.15 instructions/scripts/ag.py scaffold --type fabric --name <Name>` (depends on `com.mopo.fabriclib:mopofabriclib:1.0.0` via `mavenLocal()`, source at `workspace/MopoFabricLib`).
2. **Offline Index Warmup**: If `ag.py api status` shows missing JAR caches, run `python3.15 instructions/scripts/ag.py api index --source mc26` (sandboxed) or `--source fabric-api` / `--source paper` (`BypassSandbox: true`).
3. **Fallback Reference Docs** (only when deeper context or prose is needed):
   - Library overview → [references/mopo-fabric-lib.md](./references/mopo-fabric-lib.md)
   - Gradle, Loom, `mavenLocal`, & `javap` → [build-tooling.md](../../rules/build-tooling.md)
   - MC 26.3 / Fabric API renames, input, slots, & 3D previews → [fabric-mods.md](../../rules/fabric-mods.md)
   - Render-loop & GPU texture caching → [gui-rendering.md](../../rules/gui-rendering.md)
   - Plugin bridge & external head APIs → [networking-apis.md](../../rules/networking-apis.md)
