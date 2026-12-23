# MopoFabricLib API Quick Reference (`com.mopo.fabriclib:mopofabriclib:1.0.0`)

Repo: `workspace/MopoFabricLib` | Maven Local: `repositories { mavenLocal() }` -> `implementation "com.mopo.fabriclib:mopofabriclib:1.0.0"` + `include "com.mopo.fabriclib:mopofabriclib:1.0.0"` (Jar-in-Jar auto-install)

## Main Source Set (`com.mopo.fabriclib`)
- `storage.JsonStorage`: `modDataDir(modId)`, `configFile(fileName)`, `loadOrDefault(path, Class<T>, fallback)`, `loadList(path, Type)`, `save(path, obj)`.
- `util.ItemSnbtHelper`: `encodeItemStack`, `decodeItemStack`, `encodeComponentValue`, `decodeComponentValue`, `buildGiveCommand`.
- `network.PluginBridgeCodec`: `rawUtf8(decoder, encoder)` — raw UTF-8 JSON `StreamCodec` without VarInt length prefix (Paper/Bukkit `PluginMessageListener` compatible).
- `config.ModPermissionHelper`: `hasPermission(ServerPlayer, opLevel, allowCreativeAlways, requireOp)`.

## Client Source Set (`com.mopo.fabriclib.client`)
- **Theme & Config (`client.config`)**:
  - `StudioThemeConfig`: 4 `UiTheme`s (`DARK_STUDIO`, `ROYAL_NAVY`, `RETRO_FORGE`, `ARCADE_QUEST`) with distinct default palettes, 10 `ButtonStyle`s (`THEME_AUTO`, `GLASS`, `PILL`, `NEON_CYBER`, `CHAMFERED`, `GRADIENT_BORDER`, `BEVEL_3D`, `ROYAL_CREST`, `SOFT_CARD`, `MINIMAL_LINE`), `AnimationLevel` (`OFF`, `SUBTLE`, `FULL`, `OVERDRIVE`), `AccentMode` (`SOLID`, `GRADIENT`, `ANIMATED_GRADIENT`), `GuiSize`, `effectiveButtonStyle()`, `effectiveAnimationLevel()`, `setAnimationLevel(...)`, `getAccentRgb(t)`, `getAccentArgb(t, a)`, `getPanelBgArgb()`, `getCardBgArgb()`, `load()`/`save()`.
  - `ThemePalette`: 17 `ColorRole` entries (`WINDOW_BG`..`ACCENT_2`).
  - `ThemePresetManager`: `setPresetsPath(Path)`, `listPresets()`, `savePreset(...)`, `applyPreset(...)`, `renamePreset(...)`, `deletePreset(...)` (persists `buttonStyle` & `animationLevel`).
- **Screen & Renderer (`client.gui`)**:
  - `TabbedStudioScreen`: Extend for instant 4-theme responsive Studio GUI with animated tab indicator, `Theme`/`GuiSize`/`X` toolbar, optional side dock (`hasSideDock()`), and status footer (`showStatus(...)`).
  - `StudioTab`: Base tab (`build(font, adder)`, `renderOverlay`, `tick`, `onMouseClickedOverlay`, `onMouseDragged`, `onMouseReleased`, `onKeyPressed`).
  - `ThemeCustomizerTab`: Drop-in `StudioTab` for editing all 17 theme colors, layouts, opacity, animations, and theme presets.
  - `StudioThemeRenderer`: `palette()`, `textPrimary()`, `textMuted()`, `drawWindowFrame`, `drawHeaderPlate`, `drawPanel`, `drawSectionHeader`, `drawSlotWell`, `drawButtonFrame` (with optional `styleOverride` + click ripple overload), `drawHoverSweep`, `drawAmbientEffects`, `drawEmbeddedTooltip`, `drawAccentOutline` — *Use `StudioThemeRenderer.textPrimary()`/`textMuted()`/`palette()`, not `StudioThemeConfig.palette`.*
  - `StudioAnimFx`: zero-allocation FX helpers — `animScale()`, `easeOutCubic`, `easeOutExpo`, `easeOutBack`, `pulse01`, `drawDropShadow`, `drawSoftGlow`, `drawFlowingGradientBorder`, `drawClickRipple`, `drawDiagonalSheen`, `drawScreenBackdrop`, `drawAmbientBackdrop`, `drawAnimatedFooterBar`, `drawItemShowcasePedestal`.
- **Widgets (`client.gui.widget`)**:
  - `StudioButton` (variants `DEFAULT`, `PRIMARY`, `GHOST`, `DANGER`, `CHIP`, `setStyleOverride(ButtonStyle)` for live preview, click ripples, micro-lift, auto-scaling, badges, gradients), `StudioToggle`, `StudioTextBox`.
  - `StudioSlider(x, y, w, h, label, min, max, value, step, isInt, Consumer<Double>)`.
  - `StudioListWidget<T>(x, y, w, h, rowH, Consumer<Entry<T>>)` with `setEntries(List<Entry<T>>)` and `Entry<T>(data, Component primary, String secondary, int accentRgb, boolean highlighted)` — *Read `entry.data()`, not `entry.value()`.*
  - `StudioColorPicker`: `Wheel` (HSV circle + value bar), `Chart` (`12x7` 84-color grid), and `Box` (SV + Hue) modes with persisted preferred mode.
  - `ArmorPreviewWidget`: 6-slot (`HEAD`, `CHEST`, `LEGS`, `FEET`, `MAINHAND`, `OFFHAND`) 3D preview (`ClientMannequin` / `ArmorStand`).
  - `ItemCatalogGridWidget`, `PlayerInventoryGridWidget`, `VaultTreeWidget`, `VaultGridWidget`, `Head3DPreviewWidget`, `HeadGridWidget`, `HeadPixelCanvasWidget`.
- **Text & Gradients (`client.text`)**:
  - `GradientEngine`: `parseFormattedText`, `toComponent`, `toMiniMessage`, `toLegacyAmpersandHex`, `toSpigotHex`, `toSectionHex`, `toComponentJson`, Oklab/HSV/RGB interpolation, `tryParseHex`, `formatHex`, `rgbToHsb`, `hsbToRgb`.
  - `GradientPresetManager`: `setPresetsPath(Path)`, save/load/apply/delete gradient presets.
- **Sync, Storage & Heads (`client.net`, `client.preset`, `client.head`)**:
  - `ClientItemSyncHelper`: `toCreativeContainerSlot(invSlot)`, `applyCreativeSlot(mc, invSlot, stack)`.
  - `VaultStorage` (`setVaultPath`), `PresetManager` (`setPresetDir`), `ArmorSetStorage` (`setSetsPath`, supports 4 armor + mainhand + offhand).
  - `HeadDatabaseService` (`setDataDir`, `TheSilentPro/heads` + Mojang lookup), `HeadSkinModel`, `HeadSkinUploadService` (MineSkin v2 `POST /v2/queue` + PNG fetch).
