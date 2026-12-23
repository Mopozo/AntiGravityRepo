package com.mopo.essentials.client.feature.cratestudio;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.*;
import com.mopo.fabriclib.storage.JsonStorage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Local fallback storage for Crate Studio so designers can build crates, models,
 * effects, and animations offline under {@code config/mopoessentials/crate-studio/}.
 */
public final class CrateStudioStorage {
	public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final String DRAFTS_FILE = "drafts.json";
	private static Path rootDir;

	public static class DraftSnapshot {
		public Map<String, CrateData> crates = new LinkedHashMap<>();
		public Set<String> deletedCrates = new LinkedHashSet<>();
		public Map<String, ModelData> models = new LinkedHashMap<>();
		public Set<String> deletedModels = new LinkedHashSet<>();
		public Map<String, EffectData> effects = new LinkedHashMap<>();
		public Set<String> deletedEffects = new LinkedHashSet<>();
		public Map<String, AnimationData> animations = new LinkedHashMap<>();
		public Set<String> deletedAnimations = new LinkedHashSet<>();
		public String selectedCrateId;
		public String activeModelId;
		public String activeEffectId;
		public String activeAnimationId;
	}

	private CrateStudioStorage() {
	}

	public static void setRootDir(Path dir) {
		rootDir = dir;
		try {
			Files.createDirectories(dir.resolve("crates"));
			Files.createDirectories(dir.resolve("models"));
			Files.createDirectories(dir.resolve("effects"));
			Files.createDirectories(dir.resolve("animations"));
		} catch (Exception ignored) {
		}
	}

	public static Path root() {
		return rootDir;
	}

	public static void saveDrafts(CrateStudioState state) {
		if (rootDir == null || state == null) return;
		DraftSnapshot snap = new DraftSnapshot();
		for (String id : state.dirtyCrates) {
			CrateData c = state.cratesById.get(id);
			if (c != null) snap.crates.put(id, c);
		}
		snap.deletedCrates.addAll(state.deletedCrates);
		snap.deletedModels.addAll(state.deletedModels);
		snap.deletedEffects.addAll(state.deletedEffects);
		snap.deletedAnimations.addAll(state.deletedAnimations);
		for (String id : state.dirtyModels) {
			ModelData m = state.modelsById.get(id);
			if (m != null) snap.models.put(id, m);
		}
		for (String id : state.dirtyEffects) {
			EffectData e = state.effectsById.get(id);
			if (e != null) snap.effects.put(id, e);
		}
		for (String id : state.dirtyAnimations) {
			AnimationData a = state.animationsById.get(id);
			if (a != null) snap.animations.put(id, a);
		}
		snap.selectedCrateId = state.selectedCrate != null ? CrateStudioState.key(state.selectedCrate.id) : null;
		snap.activeModelId = state.activeModel != null ? CrateStudioState.key(state.activeModel.id) : null;
		snap.activeEffectId = state.activeEffect != null ? CrateStudioState.key(state.activeEffect.id) : null;
		snap.activeAnimationId = state.activeAnimation != null ? CrateStudioState.key(state.activeAnimation.id) : null;
		JsonStorage.save(rootDir.resolve(DRAFTS_FILE), snap);
	}

	public static DraftSnapshot loadDrafts() {
		if (rootDir == null) return null;
		Path path = rootDir.resolve(DRAFTS_FILE);
		if (!Files.exists(path)) return null;
		return JsonStorage.loadOrDefault(path, DraftSnapshot.class, null);
	}

	public static void clearDrafts() {
		if (rootDir == null) return;
		try {
			Files.deleteIfExists(rootDir.resolve(DRAFTS_FILE));
		} catch (Exception ignored) {
		}
	}

	public static void saveCrate(CrateData data) {
		if (rootDir == null || data == null) return;
		JsonStorage.save(rootDir.resolve("crates").resolve(clean(data.id) + ".json"), data);
	}

	public static void saveModel(ModelData data) {
		if (rootDir == null || data == null) return;
		JsonStorage.save(rootDir.resolve("models").resolve(clean(data.id) + ".json"), data);
	}

	public static void saveEffect(EffectData data) {
		if (rootDir == null || data == null) return;
		JsonStorage.save(rootDir.resolve("effects").resolve(clean(data.id) + ".json"), data);
	}

	public static void saveAnimation(AnimationData data) {
		if (rootDir == null || data == null) return;
		JsonStorage.save(rootDir.resolve("animations").resolve(clean(data.id) + ".json"), data);
	}

	public static String clean(String id) {
		if (id == null || id.isBlank()) return "unnamed";
		return id.trim().toLowerCase().replaceAll("[^a-z0-9_\\-]", "_");
	}
}
