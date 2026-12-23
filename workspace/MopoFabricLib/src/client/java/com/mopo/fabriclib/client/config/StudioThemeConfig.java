package com.mopo.fabriclib.client.config;

import com.mopo.fabriclib.MopoFabricLib;
import com.mopo.fabriclib.storage.JsonStorage;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;

public class StudioThemeConfig {
	private static Path configPath = FabricLoader.getInstance().getConfigDir().resolve("mopofabriclib-theme.json");

	public enum AccentMode {
		SOLID("Solid"),
		GRADIENT("Gradient"),
		ANIMATED_GRADIENT("Animated Gradient");

		private final String label;

		AccentMode(String label) {
			this.label = label;
		}

		public String label() {
			return label;
		}

		public AccentMode next() {
			AccentMode[] vals = values();
			return vals[(ordinal() + 1) % vals.length];
		}
	}

	public enum GuiSize {
		COMPACT("Compact", 0.78f, 760, 430),
		LARGE("Normal", 0.88f, 940, 520),
		EXTRA_LARGE("Large", 0.95f, 1120, 620),
		MAXIMIZE("Max", 0.99f, 2400, 1400);

		private final String label;
		private final float coverage;
		private final int maxWidth;
		private final int maxHeight;

		GuiSize(String label, float coverage, int maxWidth, int maxHeight) {
			this.label = label;
			this.coverage = coverage;
			this.maxWidth = maxWidth;
			this.maxHeight = maxHeight;
		}

		public String label() {
			return label;
		}

		public float coverage() {
			return coverage;
		}

		public int maxWidth() {
			return maxWidth;
		}

		public int maxHeight() {
			return maxHeight;
		}

		public GuiSize next() {
			GuiSize[] vals = values();
			return vals[(ordinal() + 1) % vals.length];
		}
	}

	public enum ButtonStyle {
		THEME_AUTO("Theme Auto", "Auto", "Follows the active UI theme's signature button design"),
		GLASS("Glass Frosted", "Glass", "Layered frosted glass, specular top gloss & soft accent glow"),
		PILL("Pill Capsule", "Pill", "Rounded capsule silhouette with floating halo & sheen"),
		NEON_CYBER("Neon Cyber", "Neon", "Vivid dual-layer neon aura, pulsing corner brackets & sweep"),
		CHAMFERED("Chamfered Tech", "Tech", "45-degree cut-corner tactical plate with diagonal notches & LED ticks"),
		GRADIENT_BORDER("Gradient Ring", "Grad Ring", "Deep velvet core wrapped in a live-flowing gradient border"),
		BEVEL_3D("3D RPG Bevel", "3D Bevel", "Chiseled 3D tactile bevels that physically depress on click"),
		ROYAL_CREST("Gilded Crest", "Crest", "Double-framed ornate metallic border with corner finials"),
		SOFT_CARD("Soft Elevated", "Elevated", "Floating material card with soft drop shadow, hover lift & ink ripple"),
		MINIMAL_LINE("Minimal Line", "Minimal", "Clean frameless surface with center-outward expanding accent underline");

		private final String label;
		private final String shortLabel;
		private final String summary;

		ButtonStyle(String label, String shortLabel, String summary) {
			this.label = label;
			this.shortLabel = shortLabel;
			this.summary = summary;
		}

		public String label() {
			return label;
		}

		public String shortLabel() {
			return shortLabel;
		}

		public String summary() {
			return summary;
		}

		public ButtonStyle next() {
			ButtonStyle[] vals = values();
			return vals[(ordinal() + 1) % vals.length];
		}
	}

	public enum AnimationLevel {
		OFF("Off", 0.0f),
		SUBTLE("Subtle", 0.5f),
		FULL("Full", 1.0f),
		OVERDRIVE("Overdrive", 1.45f);

		private final String label;
		private final float intensity;

		AnimationLevel(String label, float intensity) {
			this.label = label;
			this.intensity = intensity;
		}

		public String label() {
			return label;
		}

		public float intensity() {
			return intensity;
		}

		public boolean enabled() {
			return intensity > 0.01f;
		}

		public AnimationLevel next() {
			AnimationLevel[] vals = values();
			return vals[(ordinal() + 1) % vals.length];
		}
	}

	public enum UiTheme {
		DARK_STUDIO("Dark Studio", "Dark Studio", "Sleek hairline glass frames & frosted buttons",
				new ThemePalette(
						0x12141B, 0x1A1D27, 0x0E1017, 0x0D0F15, 0x0D0F16,
						0x2B3040, 0x3E465E,
						0xF2F4F8, 0xA4ACC0, 0x6B738A,
						0x1A1E29, 0x22293A, 0x282E3F,
						0xE55365, 0x5CE08B,
						0x5B8CFF, 0xC05BFF
				)),
		ROYAL_NAVY("Royal Crest", "Royal Crest", "Deep sapphire gilded frames & ornate crest buttons",
				new ThemePalette(
						0x0F1526, 0x162038, 0x0B101E, 0x0A0F1C, 0x0B101F,
						0x2F3F66, 0xD4AF5A,
						0xF7F3E6, 0xB8C2DC, 0x7381A6,
						0x18233E, 0x243359, 0x283862,
						0xE05A6D, 0x5AD69A,
						0xE6B95C, 0x5B8EFF
				)),
		RETRO_FORGE("Retro RPG Forge", "RPG Forge", "Obsidian forge stone, copper bevels & hearth embers",
				new ThemePalette(
						0x191512, 0x241E19, 0x14110E, 0x120F0C, 0x120E0C,
						0x4A3A2E, 0xB87B46,
						0xF5ECE0, 0xC4B09A, 0x87725E,
						0x261F1A, 0x3B2E22, 0x3F3022,
						0xE0564A, 0x7AD975,
						0xE58A3C, 0xF2C14E
				)),
		ARCADE_QUEST("Arcade Quest", "Arcade", "Midnight synth grid, neon borders & pixel stars",
				new ThemePalette(
						0x0E0F1F, 0x151833, 0x0A0B18, 0x090A16, 0x0A0B17,
						0x2E356B, 0x58E1FF,
						0xF2F7FF, 0xA6B8E6, 0x6777A8,
						0x181C3A, 0x252759, 0x2B2F68,
						0xFF4D79, 0x4BFFB5,
						0x3BE8FF, 0xFF4FD8
				));

		private final String label;
		private final String shortLabel;
		private final String styleSummary;
		private final ThemePalette defaultPalette;

		UiTheme(String label, String shortLabel, String styleSummary, ThemePalette defaultPalette) {
			this.label = label;
			this.shortLabel = shortLabel;
			this.styleSummary = styleSummary;
			this.defaultPalette = defaultPalette;
		}

		public String label() {
			return label;
		}

		public String shortLabel() {
			return shortLabel;
		}

		public String styleSummary() {
			return styleSummary;
		}

		public ThemePalette defaultPalette() {
			return defaultPalette.copy();
		}

		public int defaultAccent1() {
			return defaultPalette.accent1;
		}

		public int defaultAccent2() {
			return defaultPalette.accent2;
		}

		public UiTheme next() {
			UiTheme[] vals = values();
			return vals[(ordinal() + 1) % vals.length];
		}
	}

	public UiTheme uiTheme = UiTheme.DARK_STUDIO;
	public ButtonStyle buttonStyle = ButtonStyle.GLASS;
	public AnimationLevel animationLevel = AnimationLevel.FULL;
	public AccentMode accentMode = AccentMode.GRADIENT;
	public GuiSize guiSize = GuiSize.LARGE;
	public int accentColor1 = 0x5B8CFF;
	public int accentColor2 = 0xC05BFF;
	public ThemePalette sharedPalette = UiTheme.DARK_STUDIO.defaultPalette();
	public Map<UiTheme, ThemePalette> themePalettes = new EnumMap<>(UiTheme.class);
	public float panelOpacity = 0.90f;
	public boolean menuAnimations = true;
	public boolean armorPreviewUsePlayer = true;
	public String colorPickerMode = "WHEEL";

	private static StudioThemeConfig instance = new StudioThemeConfig();

	public static StudioThemeConfig get() {
		return instance;
	}

	public static void setConfigPath(Path path) {
		if (path != null) {
			configPath = path;
		}
	}

	public static void load() {
		Path source = configPath;
		if (!Files.exists(source)) {
			Path legacy = FabricLoader.getInstance().getConfigDir().resolve("mopoitemeditmod-client.json");
			if (Files.exists(legacy)) {
				source = legacy;
			}
		}
		if (Files.exists(source)) {
			try {
				StudioThemeConfig loaded = JsonStorage.GSON.fromJson(Files.readString(source), StudioThemeConfig.class);
				if (loaded != null) {
					if (loaded.uiTheme == null) loaded.uiTheme = UiTheme.DARK_STUDIO;
					if (loaded.buttonStyle == null) loaded.buttonStyle = ButtonStyle.GLASS;
					if (loaded.animationLevel == null) {
						loaded.animationLevel = loaded.menuAnimations ? AnimationLevel.FULL : AnimationLevel.OFF;
					}
					loaded.menuAnimations = loaded.animationLevel.enabled();
					if (loaded.accentMode == null) loaded.accentMode = AccentMode.GRADIENT;
					if (loaded.guiSize == null) loaded.guiSize = GuiSize.LARGE;
					if (loaded.themePalettes == null) loaded.themePalettes = new EnumMap<>(UiTheme.class);
					if (loaded.colorPickerMode == null || loaded.colorPickerMode.isBlank()) loaded.colorPickerMode = "WHEEL";
					loaded.panelOpacity = Math.clamp(loaded.panelOpacity, 0.55f, 0.98f);
					loaded.accentColor1 &= 0xFFFFFF;
					loaded.accentColor2 &= 0xFFFFFF;
					loaded.ensurePalettesInitialized();
					instance = loaded;
				}
			} catch (Exception e) {
				MopoFabricLib.LOGGER.warn("Failed to load studio theme config, using defaults", e);
			}
		}
		instance.ensurePalettesInitialized();
		save();
	}

	public static void save() {
		JsonStorage.save(configPath, instance);
	}

	private void ensurePalettesInitialized() {
		ThemePalette baseDefault = UiTheme.DARK_STUDIO.defaultPalette();
		if (sharedPalette == null) {
			// Migrate seamlessly from any existing Dark Studio palette or legacy accent fields
			ThemePalette migrated = (themePalettes != null && themePalettes.containsKey(UiTheme.DARK_STUDIO))
					? themePalettes.get(UiTheme.DARK_STUDIO).copy()
					: baseDefault.copy();
			migrated.fillMissing(baseDefault);
			if (themePalettes == null || !themePalettes.containsKey(UiTheme.DARK_STUDIO)) {
				migrated.accent1 = accentColor1 & 0xFFFFFF;
				migrated.accent2 = accentColor2 & 0xFFFFFF;
			}
			sharedPalette = migrated;
		} else {
			sharedPalette.fillMissing(baseDefault);
		}
		if (themePalettes == null) {
			themePalettes = new EnumMap<>(UiTheme.class);
		}
		for (UiTheme t : UiTheme.values()) {
			themePalettes.put(t, sharedPalette.copy());
		}
		this.accentColor1 = sharedPalette.accent1;
		this.accentColor2 = sharedPalette.accent2;
	}

	public ThemePalette activePalette() {
		if (uiTheme == null) uiTheme = UiTheme.DARK_STUDIO;
		if (sharedPalette == null) {
			ensurePalettesInitialized();
		}
		return sharedPalette;
	}

	public int getColor(ThemePalette.ColorRole role) {
		return activePalette().get(role) & 0xFFFFFF;
	}

	public void setColor(ThemePalette.ColorRole role, int rgb) {
		ThemePalette p = activePalette();
		p.set(role, rgb);
		if (role == ThemePalette.ColorRole.ACCENT_1) {
			this.accentColor1 = p.accent1;
		} else if (role == ThemePalette.ColorRole.ACCENT_2) {
			this.accentColor2 = p.accent2;
		}
	}

	public void setPaletteForTheme(UiTheme theme, ThemePalette palette) {
		if (palette == null) return;
		ThemePalette copy = palette.copy();
		copy.fillMissing(UiTheme.DARK_STUDIO.defaultPalette());
		this.sharedPalette = copy;
		this.accentColor1 = copy.accent1;
		this.accentColor2 = copy.accent2;
		if (themePalettes == null) themePalettes = new EnumMap<>(UiTheme.class);
		for (UiTheme t : UiTheme.values()) {
			themePalettes.put(t, copy.copy());
		}
	}

	public ButtonStyle effectiveButtonStyle() {
		ButtonStyle bs = buttonStyle == null ? ButtonStyle.GLASS : buttonStyle;
		if (bs == ButtonStyle.THEME_AUTO) {
			UiTheme t = uiTheme == null ? UiTheme.DARK_STUDIO : uiTheme;
			return switch (t) {
				case ROYAL_NAVY -> ButtonStyle.ROYAL_CREST;
				case RETRO_FORGE -> ButtonStyle.BEVEL_3D;
				case ARCADE_QUEST -> ButtonStyle.NEON_CYBER;
				default -> ButtonStyle.GLASS;
			};
		}
		return bs;
	}

	public AnimationLevel effectiveAnimationLevel() {
		if (animationLevel == null) {
			return menuAnimations ? AnimationLevel.FULL : AnimationLevel.OFF;
		}
		return animationLevel;
	}

	public void setAnimationLevel(AnimationLevel level) {
		this.animationLevel = level == null ? AnimationLevel.FULL : level;
		this.menuAnimations = this.animationLevel.enabled();
		save();
	}

	public void resetActivePalette() {
		UiTheme targetTheme = uiTheme == null ? UiTheme.DARK_STUDIO : uiTheme;
		ThemePalette def = targetTheme.defaultPalette();
		this.sharedPalette = def;
		this.accentColor1 = def.accent1;
		this.accentColor2 = def.accent2;
		if (themePalettes == null) themePalettes = new EnumMap<>(UiTheme.class);
		for (UiTheme t : UiTheme.values()) {
			themePalettes.put(t, def.copy());
		}
		save();
	}

	public void resetColorRole(ThemePalette.ColorRole role) {
		UiTheme targetTheme = uiTheme == null ? UiTheme.DARK_STUDIO : uiTheme;
		int defRgb = targetTheme.defaultPalette().get(role);
		setColor(role, defRgb);
		save();
	}

	public int getAccentRgb(float t) {
		t = Math.clamp(t, 0.0f, 1.0f);
		int c1 = activePalette().accent1;
		int c2 = activePalette().accent2;
		if (accentMode == AccentMode.SOLID) {
			return c1 & 0xFFFFFF;
		}
		if (accentMode == AccentMode.ANIMATED_GRADIENT && effectiveAnimationLevel().enabled()) {
			double speed = 4000.0 / Math.max(0.45f, effectiveAnimationLevel().intensity());
			double time = (System.currentTimeMillis() % (long) speed) / speed;
			double wave = Math.abs(((t + time) % 1.0) * 2.0 - 1.0);
			t = (float) wave;
		}
		return lerpRgb(c1, c2, t);
	}

	public int getAccentArgb(float t, int alpha) {
		return ((alpha & 0xFF) << 24) | (getAccentRgb(t) & 0xFFFFFF);
	}

	public int getPanelBgArgb() {
		int a = Math.clamp(Math.round(panelOpacity * 255.0f), 120, 252);
		return (a << 24) | (activePalette().windowBg & 0xFFFFFF);
	}

	public int getCardBgArgb() {
		int a = Math.clamp(Math.round(panelOpacity * 245.0f), 110, 248);
		return (a << 24) | (activePalette().cardBg & 0xFFFFFF);
	}

	public void applyUiTheme(UiTheme theme, boolean resetAccents) {
		this.uiTheme = theme == null ? UiTheme.DARK_STUDIO : theme;
		ensurePalettesInitialized();
		if (resetAccents) {
			ThemePalette p = activePalette();
			p.accent1 = UiTheme.DARK_STUDIO.defaultAccent1();
			p.accent2 = UiTheme.DARK_STUDIO.defaultAccent2();
		}
		ThemePalette active = activePalette();
		this.accentColor1 = active.accent1;
		this.accentColor2 = active.accent2;
		save();
	}

	public static int lerpRgb(int rgb1, int rgb2, float t) {
		int r1 = (rgb1 >> 16) & 0xFF;
		int g1 = (rgb1 >> 8) & 0xFF;
		int b1 = rgb1 & 0xFF;
		int r2 = (rgb2 >> 16) & 0xFF;
		int g2 = (rgb2 >> 8) & 0xFF;
		int b2 = rgb2 & 0xFF;
		int r = Math.round(r1 + (r2 - r1) * t);
		int g = Math.round(g1 + (g2 - g1) * t);
		int b = Math.round(b1 + (b2 - b1) * t);
		return ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
	}
}
