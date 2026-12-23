package com.mopo.fabriclib.client.config;

import com.google.gson.reflect.TypeToken;
import com.mopo.fabriclib.MopoFabricLib;
import com.mopo.fabriclib.storage.JsonStorage;

import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ThemePresetManager {
	private static final Type LIST_TYPE = new TypeToken<List<CustomThemePreset>>() {}.getType();
	private static Path presetsPath = JsonStorage.modDataDir("mopofabriclib").resolve("theme-presets.json");

	public static class CustomThemePreset {
		public String id;
		public String name;
		public String style;
		public String buttonStyle;
		public String animationLevel;
		public String accentMode;
		public float panelOpacity = 0.90f;
		public ThemePalette palette;
		public long updatedAt;
	}

	private static List<CustomThemePreset> cached = null;

	private ThemePresetManager() {
	}

	public static synchronized void setPresetsPath(Path path) {
		if (path != null) {
			presetsPath = path;
			cached = null;
		}
	}

	public static synchronized List<CustomThemePreset> listPresets() {
		if (cached == null) {
			load();
		}
		return new ArrayList<>(cached);
	}

	public static synchronized void load() {
		cached = new ArrayList<>();
		if (!Files.exists(presetsPath)) {
			return;
		}
		try {
			List<CustomThemePreset> loaded = JsonStorage.GSON.fromJson(Files.readString(presetsPath), LIST_TYPE);
			if (loaded != null) {
				for (CustomThemePreset p : loaded) {
					if (p != null && p.name != null && p.palette != null) {
						if (p.id == null || p.id.isBlank()) {
							p.id = sanitizeId(p.name);
						}
						StudioThemeConfig.UiTheme style = parseStyle(p.style);
						p.palette.fillMissing(style.defaultPalette());
						cached.add(p);
					}
				}
			}
		} catch (Exception e) {
			MopoFabricLib.LOGGER.warn("Failed to load theme-presets.json", e);
		}
	}

	private static synchronized void write() {
		JsonStorage.save(presetsPath, cached);
	}

	public static synchronized CustomThemePreset savePreset(String name, StudioThemeConfig cfg) {
		if (cached == null) load();
		String cleanName = (name == null || name.isBlank()) ? "Theme " + (cached.size() + 1) : name.trim();
		String id = sanitizeId(cleanName);

		CustomThemePreset target = null;
		for (CustomThemePreset p : cached) {
			if (p.id.equals(id) || p.name.equalsIgnoreCase(cleanName)) {
				target = p;
				break;
			}
		}
		if (target == null) {
			target = new CustomThemePreset();
			target.id = id;
			cached.add(0, target);
		}
		target.name = cleanName;
		target.style = (cfg.uiTheme == null ? StudioThemeConfig.UiTheme.DARK_STUDIO : cfg.uiTheme).name();
		target.buttonStyle = (cfg.buttonStyle == null ? StudioThemeConfig.ButtonStyle.GLASS : cfg.buttonStyle).name();
		target.animationLevel = cfg.effectiveAnimationLevel().name();
		target.accentMode = (cfg.accentMode == null ? StudioThemeConfig.AccentMode.GRADIENT : cfg.accentMode).name();
		target.panelOpacity = cfg.panelOpacity;
		target.palette = cfg.activePalette().copy();
		target.updatedAt = System.currentTimeMillis();
		write();
		return target;
	}

	public static synchronized boolean renamePreset(String id, String newName) {
		if (cached == null) load();
		if (id == null || newName == null || newName.isBlank()) return false;
		for (CustomThemePreset p : cached) {
			if (p.id.equals(id)) {
				p.name = newName.trim();
				p.updatedAt = System.currentTimeMillis();
				write();
				return true;
			}
		}
		return false;
	}

	public static synchronized boolean deletePreset(String id) {
		if (cached == null) load();
		boolean removed = cached.removeIf(p -> p.id.equals(id));
		if (removed) write();
		return removed;
	}

	public static void applyPreset(CustomThemePreset preset, StudioThemeConfig cfg) {
		if (preset == null || cfg == null) return;
		StudioThemeConfig.UiTheme style = parseStyle(preset.style);
		cfg.uiTheme = style;
		if (preset.buttonStyle != null && !preset.buttonStyle.isBlank()) {
			cfg.buttonStyle = parseButtonStyle(preset.buttonStyle);
		}
		if (preset.animationLevel != null && !preset.animationLevel.isBlank()) {
			StudioThemeConfig.AnimationLevel lvl = parseAnimationLevel(preset.animationLevel);
			cfg.animationLevel = lvl;
			cfg.menuAnimations = lvl.enabled();
		}
		cfg.accentMode = parseAccentMode(preset.accentMode);
		cfg.panelOpacity = Math.clamp(preset.panelOpacity, 0.55f, 0.98f);
		if (preset.palette != null) {
			cfg.setPaletteForTheme(style, preset.palette);
		}
		StudioThemeConfig.save();
	}

	public static StudioThemeConfig.UiTheme parseStyle(String raw) {
		if (raw != null) {
			try {
				return StudioThemeConfig.UiTheme.valueOf(raw.trim().toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException ignored) {
			}
		}
		return StudioThemeConfig.UiTheme.DARK_STUDIO;
	}

	public static StudioThemeConfig.ButtonStyle parseButtonStyle(String raw) {
		if (raw != null) {
			try {
				return StudioThemeConfig.ButtonStyle.valueOf(raw.trim().toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException ignored) {
			}
		}
		return StudioThemeConfig.ButtonStyle.GLASS;
	}

	public static StudioThemeConfig.AnimationLevel parseAnimationLevel(String raw) {
		if (raw != null) {
			try {
				return StudioThemeConfig.AnimationLevel.valueOf(raw.trim().toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException ignored) {
			}
		}
		return StudioThemeConfig.AnimationLevel.FULL;
	}

	private static StudioThemeConfig.AccentMode parseAccentMode(String raw) {
		if (raw != null) {
			try {
				return StudioThemeConfig.AccentMode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException ignored) {
			}
		}
		return StudioThemeConfig.AccentMode.GRADIENT;
	}

	private static String sanitizeId(String name) {
		String s = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
		return s.isEmpty() ? "theme_" + System.currentTimeMillis() : s;
	}
}
