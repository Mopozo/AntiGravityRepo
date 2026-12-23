package com.mopo.replace.config;

import com.mopo.fabriclib.storage.JsonStorage;

import java.nio.file.Path;

public final class ReplaceConfig {
	private static final String FILE_NAME = "moporeplace.json";
	private static ReplaceConfig instance = new ReplaceConfig();

	// Master state
	public boolean enabled = false;

	// Preview settings
	public boolean showGhostPreview = true;
	public double previewOpacity = 0.55;
	public double previewBrightness = 1.25;
	public boolean fullBrightPreview = true;
	public boolean showOutline = true;
	public double outlineAlpha = 0.85;
	public boolean matchBlockOrientation = true;

	// Behavior settings
	public int placeDelayTicks = 0;
	public int replaceCooldownTicks = 2;
	public boolean skipIdenticalBlock = true;
	public boolean protectBlockEntities = true;
	public boolean allowOffhandBlock = true;
	public boolean continuousReplace = true;
	public boolean survivalAutoMine = true;
	public boolean showActionBarFeedback = true;

	// Inventory UI settings
	public boolean showInventoryButton = true;
	public boolean showSettingsGearInInventory = true;
	public int inventoryOffsetX = 4;
	public int inventoryOffsetY = 4;

	public static ReplaceConfig get() {
		return instance;
	}

	private static Path configPath() {
		return JsonStorage.configFile(FILE_NAME);
	}

	public void load() {
		ReplaceConfig loaded = JsonStorage.loadOrDefault(configPath(), ReplaceConfig.class, ReplaceConfig::new);
		if (loaded == null) {
			loaded = new ReplaceConfig();
		}
		loaded.clamp();
		instance = loaded;
	}

	public void save() {
		clamp();
		JsonStorage.save(configPath(), this);
	}

	public void clamp() {
		previewOpacity = clampDouble(previewOpacity, 0.15, 0.95);
		previewBrightness = clampDouble(previewBrightness, 0.70, 1.50);
		outlineAlpha = clampDouble(outlineAlpha, 0.10, 1.00);
		placeDelayTicks = Math.max(0, Math.min(5, placeDelayTicks));
		replaceCooldownTicks = Math.max(0, Math.min(10, replaceCooldownTicks));
		inventoryOffsetX = Math.max(0, Math.min(40, inventoryOffsetX));
		inventoryOffsetY = Math.max(-20, Math.min(120, inventoryOffsetY));
	}

	public void resetDefaults() {
		boolean keepEnabled = this.enabled;
		ReplaceConfig fresh = new ReplaceConfig();
		fresh.enabled = keepEnabled;
		this.showGhostPreview = fresh.showGhostPreview;
		this.previewOpacity = fresh.previewOpacity;
		this.previewBrightness = fresh.previewBrightness;
		this.fullBrightPreview = fresh.fullBrightPreview;
		this.showOutline = fresh.showOutline;
		this.outlineAlpha = fresh.outlineAlpha;
		this.matchBlockOrientation = fresh.matchBlockOrientation;
		this.placeDelayTicks = fresh.placeDelayTicks;
		this.replaceCooldownTicks = fresh.replaceCooldownTicks;
		this.skipIdenticalBlock = fresh.skipIdenticalBlock;
		this.protectBlockEntities = fresh.protectBlockEntities;
		this.allowOffhandBlock = fresh.allowOffhandBlock;
		this.continuousReplace = fresh.continuousReplace;
		this.survivalAutoMine = fresh.survivalAutoMine;
		this.showActionBarFeedback = fresh.showActionBarFeedback;
		this.showInventoryButton = fresh.showInventoryButton;
		this.showSettingsGearInInventory = fresh.showSettingsGearInInventory;
		this.inventoryOffsetX = fresh.inventoryOffsetX;
		this.inventoryOffsetY = fresh.inventoryOffsetY;
		save();
	}

	private static double clampDouble(double v, double min, double max) {
		if (Double.isNaN(v) || Double.isInfinite(v)) return min;
		return Math.max(min, Math.min(max, v));
	}
}
