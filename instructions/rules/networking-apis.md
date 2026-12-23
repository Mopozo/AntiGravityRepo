# Networking & External APIs
> **Scope**: Client↔Server sync protocols, fallback strategies, and external HTTP/REST APIs. | **Not here**: Paper listener implementation ([paper-plugins.md](paper-plugins.md)), full JSON schema ([plugin-bridge-protocol.md](../docs/plugin-bridge-protocol.md)).

## Client-Server Sync
- **Raw UTF-8 plugin bridge**: Encode Paper/Spigot plugin-messaging payloads via `PluginBridgeCodec.rawUtf8` (no VarInt length prefix) — *Full schema & Java listener example in [plugin-bridge-protocol.md](../docs/plugin-bridge-protocol.md).*
- **Unmodded server fallback**: Preserve Creative-mode fallback via `ClientItemSyncHelper` / `ServerboundSetCreativeModeSlotPacket` when no server mod or plugin bridge is present.
- **Default-deny client permission flags**: Initialize client-cached bridge permission booleans to `false`, reset them on `ClientPlayConnectionEvents.DISCONNECT`, and re-ping on join and when opening privileged screens — *Prevents stale or fail-open access across server switches and gamemode changes.*
- **Guard initial bridge fetches out of `Screen.init()`**: Never send plugin-bridge requests (e.g. `ping`, `list_all`) unconditionally inside `Screen.init()` — guard with a one-time `initialLoadTriggered` flag (plus client-side caching & in-flight deduplication) — *`Screen.rebuildWidgets()` re-runs `init()`, so wiring bridge responses to `rebuildWidgets()` creates an infinite packet loop that kicks the player.*

## External Web APIs
- **Minecraft Heads & Skins**: `minecraft-heads.com` v1 API is retired — *Use `TheSilentPro/heads` for head databases and MineSkin v2 (`POST https://api.mineskin.org/v2/queue` with user Bearer token) for skin uploads.*
