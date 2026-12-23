# GitHub Copilot Instructions — Mandatory Multi-AI Rules for `Dungeons`

1. **Read `README.md` FIRST.** It is the master index mapping every file, class, command, permission, config key, PDC convention, and all 21 bundled `AgentLib` utilities. Jump straight to the exact file you need instead of scanning the repo.
2. **HARD RULE — NEVER DELETE OTHER AI / COLLABORATOR WORK.** Multiple humans and separate AIs work on this repo. Never delete, remove, rename, overwrite, comment out, or "clean up" existing classes, methods, fields, event handlers, modules, subcommands, config keys, player YAML keys, or `README.md` rows unless the human explicitly names that exact item and asks to delete it.
3. **Additive Modular Architecture.**
   - New features → `Dungeons/src/main/java/mopo/dungeons/features/<feature_name>.*` implementing `DungeonModule`, append 1 line in `DungeonsPlugin.registerModules()`.
   - New commands → `Dungeons/src/main/java/mopo/dungeons/command/subcommands/<Name>Subcommand.java` implementing `DungeonSubcommand`, append 1 line in `DungeonsPlugin.registerSubcommands()`.
   - Player data → store under `features.<feature_id>.*` on `PlayerProfile.yaml()` and call `profile.markDirty()`. Never wipe unknown keys.
   - Config → append under `features.<feature_id>:` in `Dungeons/src/main/resources/config.yml`.
4. **Reuse `AgentLib` & Paper 26.3 Rules.** Reuse `AgentLib` (`Messages`, `CommandFallbacks`, `Items`, `CreateItem`, `AgentGui`, `PaginatedGui`, `AgentYaml`, `PermissionUtil`, `ParticleAnimations`, `RNGPool`). Never re-register `GuiListener` (already registered by `AgentLib`). Use Paper Brigadier (`LifecycleEvents.COMMANDS`) and native PDC.
5. **Keep `README.md` Updated (Append-Only).** Before finishing, append any new files, modules, commands, permissions, PDC keys, or config keys to `README.md`.
6. **Git Hygiene.** Check `git status` / `git pull --rebase` before editing. Never force-push or hard-reset shared branches.
