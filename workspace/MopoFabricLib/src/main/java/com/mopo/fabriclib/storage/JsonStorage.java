package com.mopo.fabriclib.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mopo.fabriclib.MopoFabricLib;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public final class JsonStorage {
	public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	private JsonStorage() {
	}

	public static Path modDataDir(String modId) {
		return FabricLoader.getInstance().getConfigDir().resolve(modId);
	}

	public static Path configFile(String fileName) {
		return FabricLoader.getInstance().getConfigDir().resolve(fileName);
	}

	public static <T> T loadOrDefault(Path path, Class<T> type, Supplier<T> fallback) {
		if (path != null && Files.exists(path)) {
			try {
				T loaded = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), type);
				if (loaded != null) {
					return loaded;
				}
			} catch (Exception e) {
				MopoFabricLib.LOGGER.warn("Failed to load JSON from {}", path, e);
			}
		}
		return fallback.get();
	}

	public static <T> List<T> loadList(Path path, Type listType) {
		List<T> out = new ArrayList<>();
		if (path != null && Files.exists(path)) {
			try {
				List<T> loaded = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), listType);
				if (loaded != null) {
					for (T item : loaded) {
						if (item != null) {
							out.add(item);
						}
					}
				}
			} catch (Exception e) {
				MopoFabricLib.LOGGER.warn("Failed to load JSON list from {}", path, e);
			}
		}
		return out;
	}

	public static boolean save(Path path, Object data) {
		if (path == null) return false;
		try {
			if (path.getParent() != null) {
				Files.createDirectories(path.getParent());
			}
			Files.writeString(path, GSON.toJson(data), StandardCharsets.UTF_8);
			return true;
		} catch (IOException e) {
			MopoFabricLib.LOGGER.warn("Failed to save JSON to {}", path, e);
			return false;
		}
	}
}
