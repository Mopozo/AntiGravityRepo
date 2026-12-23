package com.mopo.essentials.client.config;

import com.mopo.fabriclib.storage.JsonStorage;

import java.nio.file.Path;

public class EditorConfig {
	private static final Path CONFIG_PATH = JsonStorage.configFile("MopoEssentials-client.json");

	public boolean showInventoryButton = true;
	public boolean autoResetItalic = true;
	public boolean armorPreviewUsePlayer = true;
	public String mineSkinApiKey = "";

	private static EditorConfig instance = new EditorConfig();

	public static EditorConfig get() {
		return instance;
	}

	public static void load() {
		EditorConfig loaded = JsonStorage.loadOrDefault(CONFIG_PATH, EditorConfig.class, EditorConfig::new);
		if (loaded.mineSkinApiKey == null) loaded.mineSkinApiKey = "";
		instance = loaded;
		save();
	}

	public static void save() {
		JsonStorage.save(CONFIG_PATH, instance);
	}
}
