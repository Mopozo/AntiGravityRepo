# Dungeons — Master Project Guide & AI Collaboration Index

> **READ THIS FILE FIRST.** This `README.md` is the single source of truth for the entire `Dungeons` multi-module Paper 26.3 repository. It maps every file, class, command, permission, config path, and `AgentLib` utility so **both collaborators and their separate AI assistants** can jump directly to the exact file they need without wasting tokens searching the repository.

---

## 1. MANDATORY MULTI-AI COLLABORATION & NON-DELETION RULES

Multiple human developers and **separate AI coding assistants** work on this repository concurrently. Every AI MUST follow these rules without exception:

1. **NEVER DELETE, OVERWRITE, OR REMOVE OTHER AI/COLLABORATOR WORK**
   - Do **NOT** delete, remove, rename, refactor away, comment out, or "clean up" existing classes, methods, fields, event handlers, subcommands, modules, config keys, YAML fields, permissions, or `AgentLib` utilities unless the human explicitly names that exact item and asks to delete it.
   - If you see code, comments, or entries you did not create, **assume the other collaborator/AI owns it and keep it intact**.
2. **ADDITIVE, LOW-COLLISION ARCHITECTURE**
   - Never dump feature logic directly into `DungeonsPlugin.java`.
   - Place every new gameplay feature in its own isolated package: `mopo.dungeons.features.<feature_name>.*` implementing `DungeonModule`.
   - Place every new subcommand in its own class: `mopo.dungeons.command.subcommands.<Name>Subcommand.java` implementing `DungeonSubcommand`.
   - Append **only 1 registration line** inside the marked `// === MODULE REGISTRATION SLOT ===` or `// === SUBCOMMAND REGISTRATION SLOT ===` in `DungeonsPlugin.java`.
3. **PRESERVE SHARED PLAYER YAML & CONFIG KEYS**
   - `PlayerProfile` holds the live `AgentYaml` document. Store module-specific player data under `features.<feature_id>.*` via `profile.yaml()` and call `profile.markDirty()`. Never replace the whole YAML file or drop unknown keys.
   - Add new plugin config sections additively under `features.<feature_id>:` in `Dungeons/src/main/resources/config.yml`.
4. **UPDATE THIS `README.md` (APPEND-ONLY)**
   - Before finishing any task that adds files, classes, commands, permissions, PDC keys, or config sections, **append** them to the tables in Sections 2–4 below so the other AI instantly knows where they live.
   - Never delete another contributor's rows from this `README.md`.
5. **GIT HYGIENE**
   - Run `git status` and `git pull --rebase` before starting edits.
   - Never run `git push --force`, `git reset --hard`, or `git checkout -- .` on shared branches.
   - Keep commits scoped to your feature package + registration line + `README.md` update to avoid merge conflicts.

---

## 2. Repository Layout & Exact File Map

**Stack:** Java 25 · Maven Multi-Module Reactor · Paper API `26.3.build.277-stable` (`api-version: '26.3'`) · Bundled `AgentLib` (`agent:AgentLib:1.0-SNAPSHOT`)

### Root & AI Rules
| Path | Purpose |
| :--- | :--- |
| `pom.xml` | Root Maven aggregator (`mopo:dungeons-parent:1.0-SNAPSHOT`) building `AgentLib` and `Dungeons` together |
| `README.md` | **This file** — master architecture map, registry, and AI collaboration rules |
| `AGENTS.md` | Auto-loaded AI pointer (Antigravity, Codex, OpenCode, Zed) |
| `CLAUDE.md` | Auto-loaded AI pointer (Claude Code) |
| `.cursorrules` | Auto-loaded AI pointer (Cursor / Windsurf) |
| `.github/copilot-instructions.md` | Auto-loaded AI pointer (GitHub Copilot) |
| `.gitignore` | Ignores `**/target/`, `.idea/`, `**/*.iml`, `.vscode/`, OS/log files |
| `.gitattributes` | LF normalization (`CRLF` for `*.bat` / `*.cmd`) |

### `Dungeons/` Module (`mopo:Dungeons:1.0-SNAPSHOT`)
| Path | Primary Class / Symbol | Responsibility |
| :--- | :--- | :--- |
| `Dungeons/pom.xml` | Maven module POM | Paper 26.3 API (`provided`) + `agent:AgentLib:1.0-SNAPSHOT` (`provided`) |
| `Dungeons/src/main/resources/plugin.yml` | Plugin descriptor | Main class, `api-version: '26.3'`, `depend: [AgentLib]`, permissions |
| `Dungeons/src/main/resources/config.yml` | Master config | `general.*`, `storage.*`, and additive `features.*` section |
| `Dungeons/src/main/java/mopo/dungeons/DungeonsPlugin.java` | `DungeonsPlugin` | Main `JavaPlugin`; lifecycle, `getInstance()`, module & subcommand registration slots |
| `Dungeons/src/main/java/mopo/dungeons/config/DungeonConfig.java` | `DungeonConfig` | Cached hot-path config primitives (`prefix`, `debug`, `autosaveIntervalSeconds`, `format(msg)`) |
| `Dungeons/src/main/java/mopo/dungeons/registry/DungeonModule.java` | `DungeonModule` | Interface: `id()`, `onEnable(plugin)`, `onReload(plugin)`, `onDisable(plugin)` |
| `Dungeons/src/main/java/mopo/dungeons/registry/ModuleRegistry.java` | `ModuleRegistry` | Ordered registry with exception-isolated enable/reload/disable (reverse order) |
| `Dungeons/src/main/java/mopo/dungeons/command/DungeonSubcommand.java` | `DungeonSubcommand` | Interface: `name()`, `permission()`, `usage()`, `build(plugin)` |
| `Dungeons/src/main/java/mopo/dungeons/command/DungeonCommands.java` | `DungeonCommands` | Root Brigadier `/dungeons` (alias `/dungeon`), help menu, `CommandFallbacks.invalidSubcommand` |
| `Dungeons/src/main/java/mopo/dungeons/command/subcommands/StatusSubcommand.java` | `StatusSubcommand` | `/dungeons status` — version, module list, active profile count |
| `Dungeons/src/main/java/mopo/dungeons/command/subcommands/ReloadSubcommand.java` | `ReloadSubcommand` | `/dungeons reload` — reloads config, modules, and autosave task |
| `Dungeons/src/main/java/mopo/dungeons/player/PlayerProfile.java` | `PlayerProfile` | Dirty-tracked player wrapper over live `AgentYaml` (preserves unknown keys on save) |
| `Dungeons/src/main/java/mopo/dungeons/player/PlayerDataManager.java` | `PlayerDataManager` | Off-thread pre-login staging, zero-I/O join promotion, async dirty quit/autosave, sync shutdown save |
| `Dungeons/src/main/java/mopo/dungeons/player/DungeonPlayerListener.java` | `DungeonPlayerListener` | `AsyncPlayerPreLoginEvent`, `PlayerJoinEvent`, `PlayerQuitEvent` + `PermissionUtil.invalidate` |

### Feature Modules Registry (`Dungeons/src/main/java/mopo/dungeons/features/`)
| Module ID | Package | Main Class | Description | Owner / Notes |
| :--- | :--- | :--- | :--- | :--- |
| *(none yet)* | — | — | Append new `DungeonModule` implementations here | — |

---

## 3. Commands, Permissions, PDC Keys & Config Schema

### Commands (Brigadier under `/dungeons`, alias `/dungeon`)
| Command | Permission | Class | Description |
| :--- | :--- | :--- | :--- |
| `/dungeons` / `/dungeons help` | `dungeons.use` | `DungeonCommands` | Lists available subcommands filtered by sender permission |
| `/dungeons status` | `dungeons.use` | `StatusSubcommand` | Shows plugin version, active modules, and loaded player profiles |
| `/dungeons reload` | `dungeons.admin` | `ReloadSubcommand` | Reloads `config.yml`, `DungeonConfig`, and all registered modules |

### Permissions
| Node | Default | Scope |
| :--- | :--- | :--- |
| `dungeons.use` | `true` | Base player access to `/dungeons` |
| `dungeons.admin` | `op` | Admin commands and `/dungeons reload` |

### Config Keys (`Dungeons/src/main/resources/config.yml`)
| Path | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `general.prefix` | `String` | `"<dark_gray>[<gold>Dungeons</gold>]</dark_gray> "` | MiniMessage chat prefix |
| `general.debug` | `boolean` | `false` | Debug logging toggle |
| `storage.autosave-interval-seconds` | `long` | `300` | Async dirty player save interval (minimum 10s) |
| `features.<feature_id>.*` | section | — | Per-feature additive config blocks |

### PDC Keys & Player YAML Namespace Convention
- **Item/Entity PDC keys:** Always prefix with `dungeons:<feature>_<key>` using `Items.cachedKey(plugin, "<key>")`.
- **Player YAML keys:** Always store module data under `features.<feature_id>.*` on `PlayerProfile.yaml()` and call `profile.markDirty()`.
- **Existing core player YAML keys:** `player.name` (`String`), `stats.dungeons-completed` (`int`).

---

## 4. Bundled `AgentLib` Utility Reference (`AgentLib/src/main/java/agent/agentLib/`)

> Reuse these classes instead of writing duplicates. `AgentLib` is bundled in this repo so builds work out-of-the-box with zero external local JARs.
> **CRITICAL:** `AgentLib.onEnable()` already registers `GuiListener` globally. **NEVER** call `registerEvents(new GuiListener(), plugin)` inside `Dungeons` (would fire every GUI click twice).

| Package / Class | Key Responsibility & Methods |
| :--- | :--- |
| `AgentLib` | Bundled library plugin entry point (`depend: [AgentLib]`, registers `GuiListener`) |
| `colors.ColorUtil` | Color formatting & conversion utilities |
| `commands.CommandFallbacks` | `usage(msg)`, `help(consumer)`, `invalidSubcommand(consumer)`, `requirePlayer(source)` |
| `economy.EconomyBridge` | Vault economy bridge with fallback |
| `gui.AgentGui` | Base `InventoryHolder` GUI with 1-tick deferred `open(...)` and click handler hygiene |
| `gui.PaginatedGui<T>` | Paginated GUI (`buildBackground(Player)` runs before pagination controls) |
| `gui.GuiListener` | Global GUI click listener (**registered by `AgentLib` — do NOT re-register**) |
| `input.ChatPromptManager` | Async/callback chat input prompts |
| `inventories.Buffer` | Dirty-tracked virtual inventory buffer |
| `inventories.BufferHolder` | `InventoryHolder` for `Buffer` |
| `inventories.BufferManager` | `preloadFromDiskAsync`, `unloadAndSaveAsync`, `saveAllDirtyAsync`, `saveAllDirtySync` |
| `items.CreateItem` | Fluent item builder (`DataComponentTypes.CUSTOM_NAME` support) |
| `items.Items` | Native Paper PDC helpers + `Items.cachedKey(...)` (no `item-nbt-api` needed) |
| `messages.Messages` | `send(sender, msg)`, `sendActionBar(player, msg)`, `essentialsToMinimessage`, `numberFormat*`, `timeToString*`, `toSmallCaps`, `convertToSeconds` |
| `particles.ParticleAnimations` | Pooled shared-ticker, viewer-capped particle animations (`shootUpMultiColor(...)`) |
| `permissions.PermissionUtil` | Short-TTL cached permission scanner (`invalidate(uuid)`, `getMaxDouble`, `getMaxInt`, `getMaxIntMatchingAny`, `getSumDouble`, `extractDoubleStats`, `getStatFromPermissions`) |
| `RNG.RNGCodec<T>` | Serialization codec interface for `RNGPool` |
| `RNG.RNGManager` | Manages named `RNGPool` instances |
| `RNG.RNGPool<T>` | O(log N) tie-grouped rarest-first power-roll snapshots (`setLuckPower`) |
| `tabComplete.TabComplete` | Brigadier `suggest(...)` & tab completion helpers |
| `yml.AgentYaml` | `loadFromFile(file, create)`, `saveAsync(file)`, `saveSync(file)`, `executeIoAsync(task)`, `writeAtomic(path, data)`, `shutdownIoExecutor()`, `getUUID`/`setUUID`, `getSerializedItemStack`/`setItemStack`, `getEntity`/`setEntity` |

---

## 5. Paper 26.3 Engineering & Performance Checklist

- **Brigadier commands only:** Register under `LifecycleEvents.COMMANDS` using `io.papermc.paper.command.brigadier.Commands`. Call `.build()` on root nodes and attach `CommandFallbacks.usage/help/invalidSubcommand`.
- **Native Paper PDC:** Use `ItemStack.editPersistentDataContainer(...)` / `Items.*` in `AgentLib` — never shade `item-nbt-api`.
- **Snapshot-free holders:** Always call `Inventory.getHolder(false)` in inventory listeners.
- **Deferred GUI switches:** Never call `player.openInventory(...)` synchronously inside `InventoryClickEvent`; use `AgentGui.open(...)`.
- **Async I/O & quit cleanup:** Never do blocking disk I/O on the main thread during join/quit/gameplay; use `PlayerDataManager` / `AgentYaml.saveAsync` and evict caches on `PlayerQuitEvent`.
- **Viewer-capped particles:** Prefer `ParticleAnimations` over per-event `BukkitRunnable`s or hub-wide particle broadcasts.

---

## 6. How to Add a New Feature or Command

### Adding a Feature Module
1. Create package `Dungeons/src/main/java/mopo/dungeons/features/<feature_name>/`.
2. Create `<Feature>Module.java` implementing `mopo.dungeons.registry.DungeonModule`.
3. Register listeners/tasks inside `onEnable(DungeonsPlugin plugin)` and clean them up in `onDisable(DungeonsPlugin plugin)`.
4. Append **one line** in `DungeonsPlugin.registerModules()`:
   ```java
   moduleRegistry.register(new <Feature>Module());
   ```
5. Append config defaults under `features.<feature_name>:` in `Dungeons/src/main/resources/config.yml`.
6. Append a row to the **Feature Modules Registry** table in this `README.md`.

### Adding a Subcommand
1. Create `Dungeons/src/main/java/mopo/dungeons/command/subcommands/<Name>Subcommand.java` implementing `mopo.dungeons.command.DungeonSubcommand`.
2. Append **one line** in `DungeonsPlugin.registerSubcommands()`:
   ```java
   dungeonCommands.registerSubcommand(new <Name>Subcommand());
   ```
3. Append a row to the **Commands** table in this `README.md`.

---

## 7. Build, Deploy & Git Sharing

### Build Both JARs (from repo root)
Requires **JDK 25** and **Maven 3.9+**:
```bash
mvn clean package
```
Outputs (copy **both** JARs into your Paper 26.3 server's `plugins/` folder):
- `AgentLib/target/AgentLib-1.0-SNAPSHOT.jar`
- `Dungeons/target/Dungeons-1.0-SNAPSHOT.jar`

### Share via GitHub / Git Remote
```bash
git remote add origin <YOUR_REPO_URL>
git push -u origin main
```
For the second collaborator:
```bash
git clone <YOUR_REPO_URL>
cd Dungeons
mvn clean package
```
