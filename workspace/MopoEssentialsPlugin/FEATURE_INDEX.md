# MopoEssentials (Paper Plugin) — Feature Index

Companion Paper 26.3 plugin for `MopoEssentials` (`workspace/MopoEssentials`), built with Maven + Java 25 + `AgentLib` + Brigadier.

## Classes
| Class | Package | Purpose |
| :--- | :--- | :--- |
| `MopoEssentialsPlugin` | `com.mopo.essentials.plugin` | Plugin entrypoint, service registration, quit cleanup, `MopoEssentialsAPI` impl |
| `MopoEssentials` | `com.mopo.essentials.plugin.api` | Static `MopoEssentials.getAPI()` accessor for third-party plugins |
| `MopoEssentialsAPI` | `com.mopo.essentials.plugin.api` | Public interface to query, save, delete, and play Sound Studio tracks |
| `SoundTrackData` / `SoundTrackLaneData` / `SoundClipData` | `com.mopo.essentials.plugin.api` | JSON models matching the Fabric mod schema 1:1 |
| `SoundTrackRepository` | `com.mopo.essentials.plugin.sound` | Async JSON storage under `plugins/MopoEssentials/tracks/` with in-memory cache |
| `SoundPlaybackService` | `com.mopo.essentials.plugin.sound` | Dual-mode playback: bridge JSON for modded clients, scheduled `playSound`/`stopSound` for vanilla |
| `PluginBridgeHandler` | `com.mopo.essentials.plugin.bridge` | Raw UTF-8 JSON handler on `mopoessentials:plugin_bridge` |
| `MopoEssentialsCommands` | `com.mopo.essentials.plugin.commands` | Brigadier commands: `/mopoessentials sound <list\|play\|stop\|delete>` & `reload` |

## Permissions
- `Mopo.Essentials.Survival.VaultAdmin` — Required (or OP) to grab items from the Vault in Survival mode.
- `mopoessentials.use` — Apply item edits via the plugin bridge.
- `mopoessentials.sound.play` — Play saved Sound Studio tracks.
- `mopoessentials.sound.manage` — Upload, save, and delete Sound Studio tracks.
- `mopoessentials.admin` — Full admin access (includes all child nodes).

## Using the Public API from Another Paper Plugin
Add `depend: [MopoEssentials]` (or `softdepend: [MopoEssentials]`) in your plugin's `plugin.yml`:
```java
MopoEssentialsAPI api = MopoEssentials.getAPI();
if (api != null && api.hasTrack("BossIntro")) {
    api.playTrack(player, "BossIntro");
    // Or positional 3D playback:
    api.playTrackAt(location, "BossIntro", 32.0);
}
```
