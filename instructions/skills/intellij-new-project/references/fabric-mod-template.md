# Fabric 26.3 Mod Template (`MopoFabricLib`)

## Source Template
Copy starter files from `workspace/MopoFabricLib/templates/starter-mod/` into `workspace/<ProjectName>`.

## Files to Customize
- `settings.gradle`: set `rootProject.name`
- `gradle.properties`: update `mod_id`, `maven_group`, `archives_base_name`, `mod_version`
- `build.gradle`: confirm `mavenLocal()` and `implementation` + `include` for `com.mopo.fabriclib:mopofabriclib:1.0.0`
- `src/main/resources/fabric.mod.json`: update `id`, `name`, `description`, `entrypoints`, and icon/assets paths
- Rename packages and main/client entrypoint classes under `src/main/java/` and `src/client/java/`

## Cross-References
- Build, Gradle & `javap` → [build-tooling.md](../../../rules/build-tooling.md)
- MC 26.3 / Fabric API quirks → [fabric-mods.md](../../../rules/fabric-mods.md)
- Render-loop & Studio UI caching → [gui-rendering.md](../../../rules/gui-rendering.md)
- `MopoFabricLib` API index → [mopo-fabric-lib.md](../../mc26-fabric-dev/references/mopo-fabric-lib.md)

## Bridge Pairing Note
When scaffolding a `fabric-paper-bridge` project, wire `<modid>:plugin_bridge` via `PluginBridgeCodec.rawUtf8` on the mod side and `PluginMessageListener` on the companion Paper plugin per [plugin-bridge-protocol.md](../../../docs/plugin-bridge-protocol.md).
