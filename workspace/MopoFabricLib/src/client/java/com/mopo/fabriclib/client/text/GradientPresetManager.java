package com.mopo.fabriclib.client.text;

import com.mopo.fabriclib.MopoFabricLib;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class GradientPresetManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Path presetsPath = FabricLoader.getInstance()
			.getConfigDir()
			.resolve("mopofabriclib")
			.resolve("gradient-presets.json");

	public static synchronized void setPresetsPath(Path path) {
		if (path != null) {
			presetsPath = path;
			cached = null;
		}
	}
	private static final Type LIST_TYPE = new TypeToken<List<CustomGradientPreset>>() {}.getType();

	public static class CustomGradientPreset {
		public String id;
		public String name;
		public List<Integer> colors = new ArrayList<>();
		public String interpolation = GradientEngine.InterpolationMode.OKLAB.name();
		public String loopMode = GradientEngine.LoopMode.CLAMP.name();
		public double phase = 0.0;
		public int stepSize = 1;
		public boolean reverse = false;
		public boolean bold = false;
		public boolean italic = false;
		public boolean underlined = false;
		public boolean strikethrough = false;
		public boolean obfuscated = false;
		public long updatedAt;
	}

	private static List<CustomGradientPreset> cached = null;

	private GradientPresetManager() {
	}

	public static synchronized List<CustomGradientPreset> listPresets() {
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
			String raw = Files.readString(presetsPath);
			List<CustomGradientPreset> loaded = GSON.fromJson(raw, LIST_TYPE);
			if (loaded != null) {
				for (CustomGradientPreset p : loaded) {
					if (p != null && p.colors != null && !p.colors.isEmpty()) {
						if (p.id == null || p.id.isBlank()) {
							p.id = UUID.randomUUID().toString().substring(0, 8);
						}
						if (p.name == null || p.name.isBlank()) {
							p.name = "Custom";
						}
						List<Integer> cleanColors = new ArrayList<>();
						for (Integer c : p.colors) {
							if (c != null) cleanColors.add(c & 0xFFFFFF);
						}
						if (cleanColors.size() == 1) cleanColors.add(cleanColors.get(0));
						p.colors = cleanColors;
						if (!p.colors.isEmpty()) {
							cached.add(p);
						}
					}
				}
			}
		} catch (Exception e) {
			MopoFabricLib.LOGGER.warn("Failed to load custom gradient presets", e);
		}
	}

	private static synchronized void saveToDisk() {
		try {
			Files.createDirectories(presetsPath.getParent());
			Files.writeString(presetsPath, GSON.toJson(cached, LIST_TYPE));
		} catch (IOException e) {
			MopoFabricLib.LOGGER.warn("Failed to save custom gradient presets", e);
		}
	}

	public static synchronized CustomGradientPreset savePreset(String name, GradientEngine.GradientOptions opts) {
		if (cached == null) {
			load();
		}
		String cleanName = (name == null || name.isBlank()) ? "Custom " + (cached.size() + 1) : name.trim();
		CustomGradientPreset existing = null;
		for (CustomGradientPreset p : cached) {
			if (p.name != null && p.name.equalsIgnoreCase(cleanName)) {
				existing = p;
				break;
			}
		}
		CustomGradientPreset target = existing != null ? existing : new CustomGradientPreset();
		if (target.id == null || target.id.isBlank()) {
			target.id = UUID.randomUUID().toString().substring(0, 8);
		}
		target.name = cleanName;
		target.colors = new ArrayList<>(opts.colors.size() >= 2 ? opts.colors : List.of(0x084CFB, 0xADF3FD));
		target.interpolation = opts.interpolation.name();
		target.loopMode = opts.loopMode.name();
		target.phase = opts.phase;
		target.stepSize = opts.stepSize;
		target.reverse = opts.reverse;
		target.bold = opts.bold;
		target.italic = opts.italic;
		target.underlined = opts.underlined;
		target.strikethrough = opts.strikethrough;
		target.obfuscated = opts.obfuscated;
		target.updatedAt = System.currentTimeMillis();

		if (existing == null) {
			cached.add(0, target);
		}
		saveToDisk();
		return target;
	}

	public static synchronized boolean deletePreset(String id) {
		if (cached == null) {
			load();
		}
		if (id == null || id.isBlank()) {
			return false;
		}
		boolean removed = cached.removeIf(p -> id.equals(p.id));
		if (removed) {
			saveToDisk();
		}
		return removed;
	}

	public static void applyToOptions(CustomGradientPreset preset, GradientEngine.GradientOptions opts) {
		if (preset == null || preset.colors == null || preset.colors.isEmpty()) {
			return;
		}
		opts.colors = new ArrayList<>(preset.colors);
		if (opts.colors.size() == 1) {
			opts.colors.add(opts.colors.get(0));
		}
		opts.interpolation = parseEnum(GradientEngine.InterpolationMode.class, preset.interpolation, GradientEngine.InterpolationMode.OKLAB);
		opts.loopMode = parseEnum(GradientEngine.LoopMode.class, preset.loopMode, GradientEngine.LoopMode.CLAMP);
		opts.phase = Math.clamp(preset.phase, 0.0, 1.0);
		opts.stepSize = Math.clamp(preset.stepSize, 1, 6);
		opts.reverse = preset.reverse;
		opts.bold = preset.bold;
		opts.italic = preset.italic;
		opts.underlined = preset.underlined;
		opts.strikethrough = preset.strikethrough;
		opts.obfuscated = preset.obfuscated;
	}

	private static <E extends Enum<E>> E parseEnum(Class<E> cls, String raw, E fallback) {
		if (raw == null || raw.isBlank()) return fallback;
		try {
			return Enum.valueOf(cls, raw.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return fallback;
		}
	}
}
