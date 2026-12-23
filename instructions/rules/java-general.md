# Java General
> **Scope**: Cross-project Java architecture, modular AI-searchable structure, configuration/data separation, concurrency, and testing/debugging. | **Not here**: Gradle/Loom ([build-tooling.md](build-tooling.md)), Fabric APIs ([fabric-mods.md](fabric-mods.md)), Paper APIs ([paper-plugins.md](paper-plugins.md)).

## Configuration & State Separation
- **User data vs UI config**: Keep cross-server/persistent user data files separate from client UI/theme configuration (e.g. `StudioThemeConfig`).
- **Shared library first**: Extend shared libraries (`AgentLib` for Paper plugins, `MopoFabricLib` for Fabric mods) instead of duplicating utility, UI, or storage classes across projects.
- **Versioned Built-In Preset Sync**: Track a PRESET_VERSION marker file alongside JSON data directories so upgrading built-in presets auto-refreshes default IDs once on version bump (preserving custom user IDs and future edits), paired with an explicit admin reset command — *Ensures existing installations receive upgraded presets without wiping subsequent user customizations.*

## Concurrency & Testing
- **Thread-safe formatters & precompiled regex**: Never share mutable `DecimalFormat` instances across threads or allocate `new DecimalFormat(...)` / `String.replaceAll(...)` in hot paths; use `ThreadLocal<DecimalFormat>` and `private static final Pattern` with fast-path character checks — *Prevents thread corruption and GC spikes under 500+ concurrent players.*
- **Per-path locked atomic file writes**: Serialize concurrent async writes to the same file with a per-normalized-path lock (`ConcurrentHashMap<Path, Object>`) and write to `<file>.tmp` before moving with `StandardCopyOption.REPLACE_EXISTING` (trying `ATOMIC_MOVE` with fallback for Windows file locks) — *Prevents corrupted YAML/JSON files when rapid async saves overlap.*

## Modularity & AI-Searchable Structure
- **Feature-first packages & small classes**: Organize new plugins/mods/features by domain (`command/`, `listener/`, `gui/`, `storage/`, `service/`, or `feature/<name>/`) and keep classes single-purpose (~150–400 lines); split large screens/managers into focused collaborators (e.g., layout, input/drag handler, context menus, forms) — *Lets AI locate and edit one small file without loading thousands of unrelated lines, with zero runtime overhead.*
- **Predictable naming & central wiring**: Use consistent searchable suffixes (`*Command`, `*Service`, `*Storage`, `*Manager`, `*Listener`, `*Screen`, `*Tab`, `*Gui`) and wire registrations in the main entrypoint or a thin registry class — *Makes every feature's entry points discoverable in a single lookup.*
- **Compact feature map**: In multi-feature projects, keep a brief `ARCHITECTURE.md` (10–30 lines) mapping each feature/command to its primary classes — *Eliminates exploratory directory/grep scans in future sessions while keeping runtime hot paths completely flat (no reflection or extra allocations).*
