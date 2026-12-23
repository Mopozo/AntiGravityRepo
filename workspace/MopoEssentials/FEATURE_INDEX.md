# MopoEssentials (Fabric Mod) — Feature Index

Quick lookup table mapping every feature to its package, class, and key methods.

---

## 1. Entrypoints, Config & Networking
| Scope | Package / Class | Key Methods | Purpose |
| :--- | :--- | :--- | :--- |
| Server Init | `com.mopo.essentials.MopoEssentials` | `onInitialize`, `id` | Loads config, registers payloads, sync & commands |
| Migration | `com.mopo.essentials.config.LegacyDataMigrator` | `migrateServerConfig`, `migrateClientData` | One-time copy from legacy `mopoitemeditmod` configs & data dir |
| Server Sync | `com.mopo.essentials.server.ServerItemSyncHandler` | `registerReceivers`, `applyToPlayerSlot` | Handles `ApplyItemPayload` & `PluginBridgePayload` (`ping`, `apply_item`, `give_item`, `vault_grab`) |
| Server Cmds | `com.mopo.essentials.server.ServerItemEditCommands` | `registerCommands` | Registers `/mopoessentials reload\|requireop\|<status>` |
| Payloads | `com.mopo.essentials.network.ItemEditPayloads` | `registerTypes` | Wire payload definitions (`mopoessentials:*`) |
| Server Config | `com.mopo.essentials.config.ServerEditorConfig` | `load`, `save`, `canEdit`, `canGrabVault` | Server permissions (`Mopo.Essentials.Survival.VaultAdmin` / OP for Survival Vault grabs) |
| Client Init | `com.mopo.essentials.client.MopoEssentialsClient` | `onInitializeClient`, `registerClientTick`, `registerScreenHooks`, `registerClientReceivers` | Storage paths, keybinds, inventory buttons, bridge listeners, global sound tick |
| Client Cmds | `com.mopo.essentials.client.commands.ClientEssentialsCommands` | `registerClientCommands`, `suggestVaultPages`, `executeVaultAdd` | `/mopoessentials`, `/itemeditor`, `/ie`, `/soundstudio`, `/vault`, `/vault add <page>` |
| Client Sync | `com.mopo.essentials.client.net.ItemSyncService` | `getSyncMode`, `canGrabItems`, `canGrabFromVault`, `grabItem`, `applyItem`, `sendBridgePing`, `onBridgePingResponse`, `resetBridgePermissions` | Creative/Fabric/Paper bridge sync & strict Survival Vault permission check |
| Client Config | `com.mopo.essentials.client.config.EditorConfig` | `load`, `save`, `get` | Client toggles & MineSkin API key |

---

## 2. Sound Studio (`client.feature.soundstudio`)
| Class | Key Methods | Purpose |
| :--- | :--- | :--- |
| `SoundStudioModels` | `SoundClip`, `SoundTrackLane`, `SoundProject` | JSON-serializable multi-track models matching Paper plugin schema 1:1 |
| `SoundProjectStorage` | `setStoragePath`, `list`, `findById`, `findByName`, `save`, `delete`, `duplicate`, `toJson`, `fromJson` | Local track persistence in `sound-tracks.json` |
| `SoundDurationCache` | `getDurationSec`, `getWaveformPeaks`, `getDecodedPcm`, `requestDecode` | Async `.ogg` decoding (`JOrbisAudioStream`), 32-bin waveform peaks & LRU PCM cache |
| `SoundStudioAudioEngine` | `play`, `pause`, `stop`, `seek`, `previewClip`, `previewSound`, `playRemoteTrack`, `tickStudio`, `tickGlobal` | Low-latency PCM `SourceDataLine` playback (trim, speed, pitch) + vanilla fallback |
| `SoundStudioBridgeClient` | `isConnected`, `requestListTracks`, `uploadTrack`, `requestLoadTrack`, `deleteServerTrack`, `handleBridgeMessage` | Syncs tracks & remote play triggers over `mopoessentials:plugin_bridge` |
| `SoundStudioState` | `beatSec`, `snap` | Shared UI state (`SubView`, `EditEdgeMode`, `DragMode`, zoom, scroll, selection) |
| `SoundTimelineWidget` | `setBounds`, `render`, `mouseClicked`, `mouseDragged`, `mouseReleased`, `mouseScrolled` | FL Studio–style multi-track timeline, drag-to-stretch speed, edge trim, mute/solo |
| `SoundBrowserPanel` | `refreshCatalog`, `render`, `mouseClicked`, `mouseScrolled` | Searchable, categorized browser for all MC sound events |
| `SoundSavedTracksView` | `build` | Saved Tracks sub-tab: local save/load/copy/delete/import + server upload/pull |
| `SoundStudioTab` | `build`, `tick`, `onDeactivated`, `renderOverlay`, input handlers | Orchestrates Sound Studio inside `ItemEditorScreen` (expanded full width) |

---

## 3. Core Editor & Item / Vault Tabs
- `client.feature.editor`: `EditorTab` (now includes `SOUND_STUDIO`), `EditorContext`, `AbstractEditorTab`, `EditorSessionState`, `ItemEditorScreen`
- `client.feature.itemtabs`: `OverviewTab`, `NameLoreTab`, `EnchantmentsTab`, `AttributesTab`, `VisualsTab`, `RawComponentsTab`, `PresetsTab`
- `client.feature.rgb`: `RgbStudioTab`, `RgbPresetBrowser`
- `client.feature.headeditor`: `HeadEditorTab`, `HeadEditorState`, `HeadColorGroupController`, `HeadPickerView`, `HeadSkinIoService`
- `client.feature.armorset`: `ArmorSetTab`, `ArmorSetState`, `ArmorSetStyleView`, `ArmorSetGradientController`, `ArmorSetHeadSearchView`, `ArmorSetSavedSetsView`
- `client.feature.vault`: `VaultScreen`, `VaultTab`, `VaultState`, `VaultSlotController`, `VaultDragDropController`, `VaultContextMenuBuilder`, `VaultDialogViews`, `VaultTrashController` *(gated by `ItemSyncService.canGrabFromVault`)*
- `client.feature.settings`: `ThemeBridgeTab`, `ThemePresetsBridgeView`
