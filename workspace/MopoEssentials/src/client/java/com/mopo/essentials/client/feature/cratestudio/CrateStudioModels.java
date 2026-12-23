package com.mopo.essentials.client.feature.cratestudio;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Client-side JSON models matching MopoCrates' schema for seamless bridge & local editing.
 */
public final class CrateStudioModels {
	private CrateStudioModels() {
	}

	public record CrateSummary(String id, String displayName, String keyMode, int rewardsCount, String modelId, String animationId) {
	}

	public record ModelSummary(String id, String name, int partsCount, boolean baseBlockEnabled, String baseBlockMaterial) {
		public ModelSummary(String id, String name, int partsCount) {
			this(id, name, partsCount, false, "CHEST");
		}
	}

	public record EffectSummary(String id, String name, int layersCount) {
	}

	public record AnimationSummary(String id, String name, String style, int durationTicks) {
	}

	public static class CrateData {
		public String id = "new_crate";
		public String displayName = "<gold><bold>New Crate";
		public String description = "Customizable display-entity crate";
		public String keyMode = "BOTH";
		public int cooldownSeconds = 0;
		public String permission = "";
		public String keyMaterial = "TRIPWIRE_HOOK";
		public String keyDisplayName = "<gold>Crate Key";
		public List<String> keyLore = new ArrayList<>(List.of("<gray>Use this key at the crate!"));
		public boolean keyGlow = true;
		public boolean hologramEnabled = true;
		public double hologramOffsetY = 2.55;
		public List<String> hologramLines = new ArrayList<>(List.of("<gold><bold>CRATE", "<gray>Right-Click to Open"));
		public String modelId = "royal_chest";
		public String idleEffectId = "golden_aura";
		public String openEffectId = "arcane_helix";
		public String winEffectId = "celestial_burst";
		public String animationId = "classic_lift_spin";
		public List<RewardData> rewards = new ArrayList<>();

		public double totalWeight() {
			double sum = 0.0;
			if (rewards != null) {
				for (RewardData r : rewards) {
					if (r != null && r.weight > 0) sum += r.weight;
				}
			}
			return sum;
		}
	}

	public static class RewardData {
		public String id = "reward_1";
		public String displayName = "<yellow>Reward";
		public String material = "DIAMOND";
		public int amount = 1;
		public String itemBase64 = null;
		public String itemSnbt = null;
		public double weight = 10.0;
		public String rarityColor = "#FFD166";
		public boolean giveItem = true;
		public List<String> commands = new ArrayList<>();
		public boolean broadcast = false;
		public String broadcastMessage = "<gold>{player} <yellow>won {reward} <yellow>from {crate}!";
	}

	public static class ModelData {
		public String id = "royal_chest";
		public String name = "Royal Chest";
		public String description = "Display entity crate model";
		public boolean baseBlockEnabled = false;
		public String baseBlockMaterial = "CHEST";
		public boolean animateBaseBlock = true;
		public List<ModelPartData> parts = new ArrayList<>();
	}

	public static class ModelPartData {
		public String id = "part_1";
		public String name = "Part";
		public String type = "BLOCK_DISPLAY";
		public String material = "GOLD_BLOCK";
		public String text = "";
		public double x = 0.0;
		public double y = 0.0;
		public double z = 0.0;
		public double scaleX = 1.0;
		public double scaleY = 1.0;
		public double scaleZ = 1.0;
		public double rotX = 0.0;
		public double rotY = 0.0;
		public double rotZ = 0.0;
		public String billboard = "FIXED";
		public String itemDisplayTransform = "FIXED";
		public boolean glowing = false;
		public String glowColorHex = "#FFD166";
		public int brightnessBlock = 15;
		public int brightnessSky = 15;
		public int interpolationDuration = 2;

		public ModelPartData copy() {
			ModelPartData p = new ModelPartData();
			p.id = id + "_copy";
			p.name = name + " Copy";
			p.type = type;
			p.material = material;
			p.text = text;
			p.x = x;
			p.y = y + 0.25;
			p.z = z;
			p.scaleX = scaleX;
			p.scaleY = scaleY;
			p.scaleZ = scaleZ;
			p.rotX = rotX;
			p.rotY = rotY;
			p.rotZ = rotZ;
			p.billboard = billboard;
			p.itemDisplayTransform = itemDisplayTransform;
			p.glowing = glowing;
			p.glowColorHex = glowColorHex;
			p.brightnessBlock = brightnessBlock;
			p.brightnessSky = brightnessSky;
			p.interpolationDuration = interpolationDuration;
			return p;
		}
	}

	public static class EffectData {
		public String id = "golden_aura";
		public String name = "Golden Aura";
		public String description = "Custom particle & sound effect";
		public List<EffectLayerData> layers = new ArrayList<>();
		public List<EffectSoundData> sounds = new ArrayList<>();
	}

	public static class EffectLayerData {
		public String shape = "RING";
		public String particle = "DUST";
		public String colorHex = "#FFD166";
		public String colorEndHex = "#FF6B6B";
		public float dustSize = 0.7f;
		public double radius = 1.1;
		public double height = 2.0;
		public int count = 10;
		public double speed = 0.04;
		public double yOffset = 0.2;
		public int intervalTicks = 6;
	}

	public static class EffectSoundData {
		public String soundId = "ENTITY_EXPERIENCE_ORB_PICKUP";
		public float volume = 0.9f;
		public float pitch = 1.0f;
		public int delayTicks = 0;
	}

	public static class AnimationData {
		public String id = "classic_lift_spin";
		public String name = "Classic Lift & Spin";
		public String description = "Custom display-entity animation timeline";
		public String style = "CUSTOM_TIMELINE";
		public int durationTicks = 72;
		public int revealTick = 48;
		public boolean lockCrateWhileOpening = true;
		public boolean showRewardHologram = true;
		public List<KeyframeData> keyframes = new ArrayList<>();

		public void sortKeyframes() {
			if (keyframes != null) {
				keyframes.sort(Comparator.comparingInt(k -> k.tick));
			}
		}
	}

	public static class KeyframeData {
		public int tick = 0;
		public String partTarget = "*";
		public double offsetX = 0.0;
		public double offsetY = 0.0;
		public double offsetZ = 0.0;
		public double rotX = 0.0;
		public double rotY = 0.0;
		public double rotZ = 0.0;
		public double scale = 1.0;
		public String easing = "EASE_IN_OUT";
		public String triggerEffectId = "";
		public String soundId = "";
		public float volume = 1.0f;
		public float pitch = 1.0f;

		public KeyframeData copy() {
			KeyframeData k = new KeyframeData();
			k.tick = tick + 10;
			k.partTarget = partTarget;
			k.offsetX = offsetX;
			k.offsetY = offsetY;
			k.offsetZ = offsetZ;
			k.rotX = rotX;
			k.rotY = rotY;
			k.rotZ = rotZ;
			k.scale = scale;
			k.easing = easing;
			k.triggerEffectId = triggerEffectId;
			k.soundId = soundId;
			k.volume = volume;
			k.pitch = pitch;
			return k;
		}
	}
}
