package com.example.scuffleclient.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

public class ScuffleConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path CONFIG_PATH = FabricLoader.getInstance()
		.getConfigDir()
		.resolve("scuffleclient.json");

	private static ScuffleConfig instance;

	public String accountUsername = "";
	public String accountUuid = "";
	public String backendUrl = "ws://localhost:4040";
	public String instanceName = "Default";
	public String accentColor = "#22c55e";
	public String secondaryColor = "#a855f7";
	public String uiTheme = "SKYGENS_BLEND";
	public boolean menuAnimations = true;
	public String preset = "scuffle";
	public String customTitle = "Scuffle Client";
	public boolean inGameHudEnabled = true;
	public boolean inGameCustomMenu = true;

	// HUD Modules
	public boolean showFpsHud = true;
	public boolean showCoordsHud = true;
	public boolean showPingHud = true;
	public boolean showFriendsHud = true;
	public boolean keystrokesHud = true;
	public boolean cpsCounterHud = true;
	public boolean armorHud = true;
	public boolean potionStatusHud = false;
	public boolean totemCounterHud = true;
	public boolean arrowCounterHud = false;
	public boolean memoryHud = false;
	public boolean biomeHud = false;
	public boolean dimensionHud = false;
	public boolean serverAddressHud = false;
	public boolean playerCountHud = false;
	public boolean realTimeHud = false;
	public boolean dayCounterHud = false;

	// Gameplay & PvP Modules
	public boolean toggleSprint = true;
	public boolean toggleSneak = false;
	public int zoomFov = 30;
	public boolean zoomEnabled = true;
	public boolean lowHealthWarning = true;
	public int lowHealthThreshold = 6;
	public boolean lowHealthVignette = true;
	public boolean armorBreakAlert = true;
	public int armorBreakPercent = 20;
	public boolean autoGg = false;
	public String autoGgMessage = "gg";

	// Visual & Optimization Modules
	public boolean noHurtTilt = false;
	public boolean noViewBobbing = false;
	public boolean fpsBoost = true;
	public boolean lowParticles = false;
	public boolean lowFire = true;
	public boolean clearWeather = false;
	public boolean fullbright = true;

	// Custom Crosshair
	public boolean customCrosshairEnabled = true;
	public String crosshairStyle = "cross";
	public String crosshairColor = "#22c55e";
	public int crosshairSize = 7;
	public int crosshairGap = 2;
	public int crosshairThickness = 2;

	// Draggable HUD positions
	public int hudStatsX = 8;
	public int hudStatsY = 8;
	public int hudKeystrokesX = 8;
	public int hudKeystrokesY = 114;
	public int hudArmorX = 8;
	public int hudArmorY = 210;
	public int hudPotionsX = 8;
	public int hudPotionsY = 242;
	public int hudCountersX = 170;
	public int hudCountersY = 8;

	// Favorites
	public Set<String> favoriteModules = new HashSet<>(Set.of("low_health", "toggle_sprint", "fps", "keystrokes"));

	public static ScuffleConfig get() {
		if (instance == null) {
			load();
		}
		return instance;
	}

	public static void load() {
		if (Files.exists(CONFIG_PATH)) {
			try {
				String json = Files.readString(CONFIG_PATH);
				ScuffleConfig parsed = GSON.fromJson(json, ScuffleConfig.class);
				if (parsed != null) {
					if (parsed.favoriteModules == null) {
						parsed.favoriteModules = new HashSet<>();
					}
					instance = parsed;
					return;
				}
			} catch (IOException ignored) {
			}
		}
		instance = new ScuffleConfig();
		save();
	}

	public static void save() {
		if (instance == null) return;
		try {
			Files.createDirectories(CONFIG_PATH.getParent());
			Files.writeString(CONFIG_PATH, GSON.toJson(instance));
		} catch (IOException ignored) {
		}
	}

	public int accentArgb() {
		return parseHexArgb(accentColor, 0xFF22C55E);
	}

	public int secondaryArgb() {
		return parseHexArgb(secondaryColor, 0xFFA855F7);
	}

	public int crosshairArgb() {
		return parseHexArgb(crosshairColor, 0xFF22C55E);
	}

	private static int parseHexArgb(String raw, int fallback) {
		try {
			if (raw == null) return fallback;
			String hex = raw.startsWith("#") ? raw.substring(1) : raw;
			int rgb = Integer.parseInt(hex, 16) & 0xFFFFFF;
			return 0xFF000000 | rgb;
		} catch (Exception e) {
			return fallback;
		}
	}
}
