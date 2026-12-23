package com.mopo.fabriclib.client.preset;

import com.mopo.fabriclib.MopoFabricLib;
import com.mopo.fabriclib.util.ItemSnbtHelper;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.serialization.DataResult;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public final class PresetManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static Path presetDir = FabricLoader.getInstance().getConfigDir().resolve("mopofabriclib").resolve("presets");

	public static void setPresetDir(Path dir) {
		if (dir != null) {
			presetDir = dir;
		}
	}

	public static class ItemPreset {
		public String fileId;
		public String name;
		public String itemSnbt;
		public long updatedAt;
	}

	private PresetManager() {
	}

	public static List<ItemPreset> listPresets() {
		List<ItemPreset> list = new ArrayList<>();
		try {
			Files.createDirectories(presetDir);
			try (Stream<Path> files = Files.list(presetDir)) {
				files.filter(p -> p.toString().endsWith(".json")).forEach(p -> {
					try {
						ItemPreset preset = GSON.fromJson(Files.readString(p, StandardCharsets.UTF_8), ItemPreset.class);
						if (preset != null && preset.itemSnbt != null) {
							if (preset.fileId == null || preset.fileId.isBlank()) {
								String fname = p.getFileName().toString();
								preset.fileId = fname.substring(0, fname.length() - 5);
							}
							if (preset.name == null || preset.name.isBlank()) {
								preset.name = preset.fileId;
							}
							list.add(preset);
						}
					} catch (Exception e) {
						MopoFabricLib.LOGGER.warn("Failed reading preset {}", p, e);
					}
				});
			}
		} catch (IOException e) {
			MopoFabricLib.LOGGER.warn("Failed listing presets", e);
		}
		list.sort(Comparator.comparingLong((ItemPreset p) -> p.updatedAt).reversed());
		return list;
	}

	public static boolean savePreset(String name, ItemStack stack, HolderLookup.Provider registries) {
		Optional<String> snbtOpt = ItemSnbtHelper.encodeItemStack(stack, registries);
		if (snbtOpt.isEmpty()) {
			return false;
		}
		String cleanName = (name == null || name.isBlank()) ? "Custom Item" : name.trim();
		String fileId = sanitizeFileName(cleanName);
		ItemPreset preset = new ItemPreset();
		preset.fileId = fileId;
		preset.name = cleanName;
		preset.itemSnbt = snbtOpt.get();
		preset.updatedAt = System.currentTimeMillis();

		try {
			Files.createDirectories(presetDir);
			Files.writeString(presetDir.resolve(fileId + ".json"), GSON.toJson(preset), StandardCharsets.UTF_8);
			return true;
		} catch (IOException e) {
			MopoFabricLib.LOGGER.warn("Failed saving preset {}", cleanName, e);
			return false;
		}
	}

	public static boolean deletePreset(String fileId) {
		if (fileId == null || fileId.isBlank()) return false;
		try {
			return Files.deleteIfExists(presetDir.resolve(fileId + ".json"));
		} catch (IOException e) {
			MopoFabricLib.LOGGER.warn("Failed deleting preset {}", fileId, e);
			return false;
		}
	}

	public static Optional<ItemStack> decodePreset(ItemPreset preset, HolderLookup.Provider registries) {
		if (preset == null || preset.itemSnbt == null) return Optional.empty();
		DataResult<ItemStack> res = ItemSnbtHelper.decodeItemStack(preset.itemSnbt, registries);
		return res.result();
	}

	private static String sanitizeFileName(String name) {
		String safe = name.toLowerCase().replaceAll("[^a-z0-9_-]+", "_").replaceAll("^_+|_+$", "");
		if (safe.isEmpty()) safe = "preset_" + System.currentTimeMillis();
		return safe;
	}
}
