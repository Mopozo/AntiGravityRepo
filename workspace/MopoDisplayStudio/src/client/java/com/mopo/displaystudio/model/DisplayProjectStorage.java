package com.mopo.displaystudio.model;

import com.google.gson.reflect.TypeToken;
import com.mopo.displaystudio.MopoDisplayStudio;
import com.mopo.fabriclib.storage.JsonStorage;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

public final class DisplayProjectStorage {
	private static final Type MODEL_LIST_TYPE = new TypeToken<List<DisplayModel>>() {}.getType();

	private DisplayProjectStorage() {
	}

	public static Path dataDir() {
		return JsonStorage.modDataDir(MopoDisplayStudio.MOD_ID);
	}

	public static Path modelsFile() {
		return dataDir().resolve("models.json");
	}

	public static Path blueprintsDir() {
		return dataDir().resolve("blueprints");
	}

	public static Path exportsDir() {
		return dataDir().resolve("exports");
	}

	public static List<DisplayModel> loadModels() {
		List<DisplayModel> list = JsonStorage.loadList(modelsFile(), MODEL_LIST_TYPE);
		if (list == null) return new ArrayList<>();
		for (DisplayModel m : list) {
			if (m.parts == null) m.parts = new ArrayList<>();
		}
		return new ArrayList<>(list);
	}

	public static boolean saveModels(List<DisplayModel> models) {
		return JsonStorage.save(modelsFile(), models);
	}

	public static void ensureStarterBlueprints() {
		try {
			Path dir = blueprintsDir();
			Files.createDirectories(dir);
			try (Stream<Path> s = Files.list(dir)) {
				if (s.anyMatch(p -> p.toString().endsWith(".json"))) {
					return;
				}
			}
			saveBlueprint(buildFloatingHoloSign());
			saveBlueprint(buildGlowingPedestal());
			saveBlueprint(buildMiniSwordStand());
		} catch (Exception e) {
			MopoDisplayStudio.LOGGER.warn("Failed to seed starter blueprints", e);
		}
	}

	public static List<DisplayModel> loadBlueprints() {
		ensureStarterBlueprints();
		List<DisplayModel> out = new ArrayList<>();
		Path dir = blueprintsDir();
		if (!Files.isDirectory(dir)) return out;
		try (Stream<Path> s = Files.list(dir)) {
			List<Path> files = s.filter(p -> p.toString().endsWith(".json"))
					.sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)))
					.toList();
			for (Path f : files) {
				try {
					String json = Files.readString(f, StandardCharsets.UTF_8);
					DisplayModel model = JsonStorage.GSON.fromJson(json, DisplayModel.class);
					if (model != null) {
						if (model.parts == null) model.parts = new ArrayList<>();
						out.add(model);
					}
				} catch (Exception e) {
					MopoDisplayStudio.LOGGER.warn("Skipping invalid blueprint {}", f, e);
				}
			}
		} catch (IOException e) {
			MopoDisplayStudio.LOGGER.warn("Failed to list blueprints", e);
		}
		return out;
	}

	public static boolean saveBlueprint(DisplayModel model) {
		if (model == null) return false;
		String slug = sanitizeFileName(model.name);
		Path target = blueprintsDir().resolve(slug + ".json");
		return JsonStorage.save(target, model.copy());
	}

	public static boolean deleteBlueprint(DisplayModel model) {
		if (model == null) return false;
		String slug = sanitizeFileName(model.name);
		Path target = blueprintsDir().resolve(slug + ".json");
		try {
			return Files.deleteIfExists(target);
		} catch (IOException e) {
			MopoDisplayStudio.LOGGER.warn("Failed to delete blueprint {}", target, e);
			return false;
		}
	}

	public static Path saveExportFile(String baseName, String extension, String content) throws IOException {
		Path dir = exportsDir();
		Files.createDirectories(dir);
		String fileName = sanitizeFileName(baseName) + (extension.startsWith(".") ? extension : "." + extension);
		Path out = dir.resolve(fileName);
		Files.writeString(out, content, StandardCharsets.UTF_8);
		return out;
	}

	public static String sanitizeFileName(String name) {
		if (name == null || name.isBlank()) return "model";
		String s = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_\\-]+", "_");
		s = s.replaceAll("_+", "_").replaceAll("^_|_$", "");
		return s.isBlank() ? "model" : s;
	}

	private static DisplayModel buildFloatingHoloSign() {
		DisplayModel m = new DisplayModel("Floating Holo Sign", "", 0, 0, 0);

		DisplayPart base = DisplayPart.createBlock("Glow Base", "minecraft:sea_lantern");
		base.group = "Frame";
		base.offsetY = 0.0f;
		base.scaleX = 1.4f;
		base.scaleY = 0.12f;
		base.scaleZ = 0.45f;
		base.translationX = -0.7f;
		base.translationY = -0.06f;
		base.translationZ = -0.225f;
		base.brightnessOverride = true;
		base.blockLight = 15;
		base.skyLight = 15;
		m.parts.add(base);

		DisplayPart icon = DisplayPart.createItem("Star Emblem", "minecraft:nether_star");
		icon.group = "Header";
		icon.offsetY = 1.05f;
		icon.scaleX = 0.45f;
		icon.scaleY = 0.45f;
		icon.scaleZ = 0.45f;
		icon.billboard = "CENTER";
		icon.brightnessOverride = true;
		icon.glowing = true;
		icon.glowColorOverride = true;
		icon.glowColor = 0x4FC3F7;
		m.parts.add(icon);

		DisplayPart title = DisplayPart.createText("Title Text", "<gradient:#4FC3F7:#A78BFA>Mopo Display Studio</gradient>\\n&7Client-side Axiom Model Editor");
		title.group = "Header";
		title.offsetY = 0.55f;
		title.billboard = "CENTER";
		title.textShadow = true;
		title.backgroundColor = 0x550E1118;
		title.brightnessOverride = true;
		m.parts.add(title);

		return m;
	}

	private static DisplayModel buildGlowingPedestal() {
		DisplayModel m = new DisplayModel("Glowing Pedestal", "", 0, 0, 0);

		DisplayPart plinth = DisplayPart.createBlock("Plinth", "minecraft:deepslate_tiles");
		plinth.group = "Base";
		plinth.scaleX = 1.1f;
		plinth.scaleY = 0.25f;
		plinth.scaleZ = 1.1f;
		plinth.translationX = -0.55f;
		plinth.translationY = 0.0f;
		plinth.translationZ = -0.55f;
		m.parts.add(plinth);

		DisplayPart pillar = DisplayPart.createBlock("Pillar", "minecraft:quartz_pillar");
		pillar.group = "Base";
		pillar.offsetY = 0.25f;
		pillar.scaleX = 0.65f;
		pillar.scaleY = 0.85f;
		pillar.scaleZ = 0.65f;
		pillar.translationX = -0.325f;
		pillar.translationY = 0.0f;
		pillar.translationZ = -0.325f;
		m.parts.add(pillar);

		DisplayPart cap = DisplayPart.createBlock("Gold Cap", "minecraft:gilded_blackstone");
		cap.group = "Base";
		cap.offsetY = 1.1f;
		cap.scaleX = 0.85f;
		cap.scaleY = 0.16f;
		cap.scaleZ = 0.85f;
		cap.translationX = -0.425f;
		cap.translationY = 0.0f;
		cap.translationZ = -0.425f;
		m.parts.add(cap);

		DisplayPart relic = DisplayPart.createItem("Relic Gem", "minecraft:amethyst_cluster");
		relic.group = "Top";
		relic.offsetY = 1.68f;
		relic.scaleX = 0.65f;
		relic.scaleY = 0.65f;
		relic.scaleZ = 0.65f;
		relic.leftRotY = 45f;
		relic.glowing = true;
		relic.glowColorOverride = true;
		relic.glowColor = 0xC084FC;
		relic.brightnessOverride = true;
		m.parts.add(relic);

		return m;
	}

	private static DisplayModel buildMiniSwordStand() {
		DisplayModel m = new DisplayModel("Mini Sword Stand", "", 0, 0, 0);

		DisplayPart base = DisplayPart.createBlock("Stone Base", "minecraft:polished_andesite");
		base.group = "Stand";
		base.scaleX = 0.9f;
		base.scaleY = 0.18f;
		base.scaleZ = 0.55f;
		base.translationX = -0.45f;
		base.translationY = 0.0f;
		base.translationZ = -0.275f;
		m.parts.add(base);

		DisplayPart sword = DisplayPart.createItem("Blade", "minecraft:diamond_sword");
		sword.group = "Weapon";
		sword.offsetY = 0.68f;
		sword.scaleX = 1.0f;
		sword.scaleY = 1.0f;
		sword.scaleZ = 1.0f;
		sword.leftRotZ = -135f;
		sword.itemDisplayContext = "FIXED";
		sword.shadowRadius = 0.3f;
		sword.shadowStrength = 0.8f;
		m.parts.add(sword);

		DisplayPart label = DisplayPart.createText("Plaque", "&b&lExcalibur\\n&7Display Piece");
		label.group = "Stand";
		label.offsetY = 1.45f;
		label.billboard = "CENTER";
		label.scaleX = 0.6f;
		label.scaleY = 0.6f;
		label.scaleZ = 0.6f;
		label.textShadow = true;
		m.parts.add(label);

		return m;
	}
}
