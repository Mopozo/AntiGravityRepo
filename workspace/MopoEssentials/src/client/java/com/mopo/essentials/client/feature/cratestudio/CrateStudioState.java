package com.mopo.essentials.client.feature.cratestudio;

import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Shared state for the active Crate Studio session.
 * Maintains client-side caches and dirty tracking so all editing happens locally
 * and only pushes to the server when explicitly saved.
 */
public class CrateStudioState {
	public String searchQuery = "";

	// Raw summaries from the server (never mutated by local edits)
	public List<CrateSummary> serverCrateSummaries = new ArrayList<>();
	public List<ModelSummary> serverModelSummaries = new ArrayList<>();
	public List<EffectSummary> serverEffectSummaries = new ArrayList<>();
	public List<AnimationSummary> serverAnimationSummaries = new ArrayList<>();

	// Merged display summaries (server + local drafts - deleted)
	public List<CrateSummary> crateSummaries = new ArrayList<>();
	public List<ModelSummary> modelSummaries = new ArrayList<>();
	public List<EffectSummary> effectSummaries = new ArrayList<>();
	public List<AnimationSummary> animationSummaries = new ArrayList<>();

	// Client-side object caches keyed by normalized lowercase id
	public Map<String, CrateData> cratesById = new LinkedHashMap<>();
	public Map<String, ModelData> modelsById = new LinkedHashMap<>();
	public Map<String, EffectData> effectsById = new LinkedHashMap<>();
	public Map<String, AnimationData> animationsById = new LinkedHashMap<>();

	// Dirty/pending change sets keyed by normalized lowercase id
	public Set<String> dirtyCrates = new LinkedHashSet<>();
	public Set<String> deletedCrates = new LinkedHashSet<>();
	public Set<String> dirtyModels = new LinkedHashSet<>();
	public Set<String> deletedModels = new LinkedHashSet<>();
	public Set<String> dirtyEffects = new LinkedHashSet<>();
	public Set<String> deletedEffects = new LinkedHashSet<>();
	public Set<String> dirtyAnimations = new LinkedHashSet<>();
	public Set<String> deletedAnimations = new LinkedHashSet<>();

	/** Null when browsing; non-null unlocks all crate-specific editing tabs. */
	public CrateData selectedCrate = null;
	public ModelData activeModel = createStarterModel();
	public EffectData activeEffect = createStarterEffect();
	public AnimationData activeAnimation = createStarterAnimation();

	public int selectedRewardIndex = 0;
	public int selectedPartIndex = 0;
	public int selectedLayerIndex = 0;
	public int selectedSoundIndex = 0;
	public int selectedKeyframeIndex = 0;
	public String effectSlot = "IDLE"; // IDLE, OPEN, WIN

	// 3D Preview camera orbit state
	public float previewYaw = 38.0f;
	public float previewPitch = 22.0f;
	public float previewZoom = 56.0f;
	public float previewPanX = 0.0f;
	public float previewPanY = 0.0f;

	// Blockbench-style Model Studio state
	public String gizmoTool = "MOVE"; // MOVE, SCALE, ROTATE
	public double gridSnap = 0.0625; // 1/16 block snap (0.0 = free)
	public Set<String> hiddenPartIds = new LinkedHashSet<>();
	public Set<String> lockedPartIds = new LinkedHashSet<>();
	public boolean animPreviewPlaying = false;
	public float animPreviewTick = 0.0f;
	public boolean animPreviewLoop = true;
	public boolean animPreviewShowFx = true;
	public boolean animPreviewShowReward = true;
	public String inspectorSubTab = "TRANSFORM"; // TRANSFORM, STYLE

	// Effect Studio live preview state
	public boolean effectPreviewPlaying = true;
	public boolean effectPreviewShowModel = true;
	public boolean effectPreviewShowHolo = true;
	public boolean effectPreviewSoloLayer = false;
	public boolean effectPreviewWithAnim = true;
	public String effectInspectorSubTab = "LAYER"; // LAYER, SOUND

	// Animation timeline scrubber playhead
	public int scrubberTick = 0;

	public static String key(String id) {
		return id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
	}

	public boolean hasUnsavedChanges() {
		return !dirtyCrates.isEmpty() || !deletedCrates.isEmpty()
				|| !dirtyModels.isEmpty() || !deletedModels.isEmpty()
				|| !dirtyEffects.isEmpty() || !deletedEffects.isEmpty()
				|| !dirtyAnimations.isEmpty() || !deletedAnimations.isEmpty();
	}

	public String unsavedSummary() {
		List<String> parts = new ArrayList<>();
		int crateChanges = dirtyCrates.size() + deletedCrates.size();
		int modelChanges = dirtyModels.size() + deletedModels.size();
		int effectChanges = dirtyEffects.size() + deletedEffects.size();
		int animChanges = dirtyAnimations.size() + deletedAnimations.size();
		if (crateChanges > 0) parts.add(crateChanges + (crateChanges == 1 ? " crate" : " crates"));
		if (modelChanges > 0) parts.add(modelChanges + (modelChanges == 1 ? " model" : " models"));
		if (effectChanges > 0) parts.add(effectChanges + (effectChanges == 1 ? " effect" : " effects"));
		if (animChanges > 0) parts.add(animChanges + (animChanges == 1 ? " anim" : " anims"));
		return parts.isEmpty() ? "No changes" : String.join(", ", parts);
	}

	public void markCrateDirty(CrateData c) {
		if (c == null) return;
		String k = key(c.id);
		if (k.isEmpty()) return;
		cratesById.put(k, c);
		deletedCrates.remove(k);
		dirtyCrates.add(k);
		rebuildSummaries();
	}

	public void renameCrate(String oldId, CrateData c) {
		if (c == null) return;
		String oldKey = key(oldId);
		String newKey = key(c.id);
		if (!oldKey.isEmpty() && !oldKey.equals(newKey)) {
			cratesById.remove(oldKey);
			dirtyCrates.remove(oldKey);
			if (serverCrateSummaries.stream().anyMatch(s -> key(s.id()).equals(oldKey))) {
				deletedCrates.add(oldKey);
			}
		}
		if (!newKey.isEmpty()) {
			cratesById.put(newKey, c);
			deletedCrates.remove(newKey);
			dirtyCrates.add(newKey);
		}
		rebuildSummaries();
	}

	public void markCrateDeleted(String id) {
		String k = key(id);
		if (k.isEmpty()) return;
		cratesById.remove(k);
		dirtyCrates.remove(k);
		if (serverCrateSummaries.stream().anyMatch(s -> key(s.id()).equals(k))) {
			deletedCrates.add(k);
		}
		if (selectedCrate != null && key(selectedCrate.id).equals(k)) {
			selectedCrate = null;
		}
		rebuildSummaries();
	}

	public void markModelDirty(ModelData m) {
		if (m == null) return;
		String k = key(m.id);
		if (k.isEmpty()) return;
		modelsById.put(k, m);
		deletedModels.remove(k);
		dirtyModels.add(k);
		rebuildSummaries();
	}

	public void renameModel(String oldId, ModelData m) {
		if (m == null) return;
		String oldKey = key(oldId);
		String newKey = key(m.id);
		if (!oldKey.isEmpty() && !oldKey.equals(newKey)) {
			modelsById.remove(oldKey);
			dirtyModels.remove(oldKey);
			if (serverModelSummaries.stream().anyMatch(s -> key(s.id()).equals(oldKey))) {
				deletedModels.add(oldKey);
			}
			if (selectedCrate != null && key(selectedCrate.modelId).equals(oldKey)) {
				selectedCrate.modelId = m.id;
				markCrateDirty(selectedCrate);
			}
		}
		if (!newKey.isEmpty()) {
			modelsById.put(newKey, m);
			deletedModels.remove(newKey);
			dirtyModels.add(newKey);
		}
		rebuildSummaries();
	}

	public void markModelDeleted(String id) {
		String k = key(id);
		if (k.isEmpty()) return;
		modelsById.remove(k);
		dirtyModels.remove(k);
		if (serverModelSummaries.stream().anyMatch(s -> key(s.id()).equals(k))) {
			deletedModels.add(k);
		}
		rebuildSummaries();
	}

	public void markEffectDirty(EffectData e) {
		if (e == null) return;
		String k = key(e.id);
		if (k.isEmpty()) return;
		effectsById.put(k, e);
		deletedEffects.remove(k);
		dirtyEffects.add(k);
		rebuildSummaries();
	}

	public void renameEffect(String oldId, EffectData e) {
		if (e == null) return;
		String oldKey = key(oldId);
		String newKey = key(e.id);
		if (!oldKey.isEmpty() && !oldKey.equals(newKey)) {
			effectsById.remove(oldKey);
			dirtyEffects.remove(oldKey);
			if (serverEffectSummaries.stream().anyMatch(s -> key(s.id()).equals(oldKey))) {
				deletedEffects.add(oldKey);
			}
			if (selectedCrate != null) {
				boolean changed = false;
				if (key(selectedCrate.idleEffectId).equals(oldKey)) { selectedCrate.idleEffectId = e.id; changed = true; }
				if (key(selectedCrate.openEffectId).equals(oldKey)) { selectedCrate.openEffectId = e.id; changed = true; }
				if (key(selectedCrate.winEffectId).equals(oldKey)) { selectedCrate.winEffectId = e.id; changed = true; }
				if (changed) markCrateDirty(selectedCrate);
			}
		}
		if (!newKey.isEmpty()) {
			effectsById.put(newKey, e);
			deletedEffects.remove(newKey);
			dirtyEffects.add(newKey);
		}
		rebuildSummaries();
	}

	public void markEffectDeleted(String id) {
		String k = key(id);
		if (k.isEmpty()) return;
		effectsById.remove(k);
		dirtyEffects.remove(k);
		if (serverEffectSummaries.stream().anyMatch(s -> key(s.id()).equals(k))) {
			deletedEffects.add(k);
		}
		rebuildSummaries();
	}

	public void markAnimationDirty(AnimationData a) {
		if (a == null) return;
		String k = key(a.id);
		if (k.isEmpty()) return;
		animationsById.put(k, a);
		deletedAnimations.remove(k);
		dirtyAnimations.add(k);
		rebuildSummaries();
	}

	public void renameAnimation(String oldId, AnimationData a) {
		if (a == null) return;
		String oldKey = key(oldId);
		String newKey = key(a.id);
		if (!oldKey.isEmpty() && !oldKey.equals(newKey)) {
			animationsById.remove(oldKey);
			dirtyAnimations.remove(oldKey);
			if (serverAnimationSummaries.stream().anyMatch(s -> key(s.id()).equals(oldKey))) {
				deletedAnimations.add(oldKey);
			}
			if (selectedCrate != null && key(selectedCrate.animationId).equals(oldKey)) {
				selectedCrate.animationId = a.id;
				markCrateDirty(selectedCrate);
			}
		}
		if (!newKey.isEmpty()) {
			animationsById.put(newKey, a);
			deletedAnimations.remove(newKey);
			dirtyAnimations.add(newKey);
		}
		rebuildSummaries();
	}

	public void markAnimationDeleted(String id) {
		String k = key(id);
		if (k.isEmpty()) return;
		animationsById.remove(k);
		dirtyAnimations.remove(k);
		if (serverAnimationSummaries.stream().anyMatch(s -> key(s.id()).equals(k))) {
			deletedAnimations.add(k);
		}
		rebuildSummaries();
	}

	public String uniqueAssetId(String prefix, Set<String> takenKeys) {
		int idx = 1;
		while (true) {
			String candidate = prefix + "_" + idx;
			if (!takenKeys.contains(key(candidate))) return candidate;
			idx++;
		}
	}

	public Set<String> allModelKeys() {
		Set<String> s = new LinkedHashSet<>(modelsById.keySet());
		for (ModelSummary ms : modelSummaries) s.add(key(ms.id()));
		return s;
	}

	public Set<String> allEffectKeys() {
		Set<String> s = new LinkedHashSet<>(effectsById.keySet());
		for (EffectSummary es : effectSummaries) s.add(key(es.id()));
		return s;
	}

	public Set<String> allAnimationKeys() {
		Set<String> s = new LinkedHashSet<>(animationsById.keySet());
		for (AnimationSummary as : animationSummaries) s.add(key(as.id()));
		return s;
	}

	public static ModelData cloneModel(ModelData src, String newId) {
		ModelData copy = CrateStudioStorage.GSON.fromJson(CrateStudioStorage.GSON.toJson(src), ModelData.class);
		copy.id = newId;
		copy.name = (src.name == null || src.name.isBlank() ? src.id : src.name) + " Copy";
		if (copy.parts == null) copy.parts = new ArrayList<>();
		return copy;
	}

	public static EffectData cloneEffect(EffectData src, String newId) {
		EffectData copy = CrateStudioStorage.GSON.fromJson(CrateStudioStorage.GSON.toJson(src), EffectData.class);
		copy.id = newId;
		copy.name = (src.name == null || src.name.isBlank() ? src.id : src.name) + " Copy";
		if (copy.layers == null) copy.layers = new ArrayList<>();
		if (copy.sounds == null) copy.sounds = new ArrayList<>();
		return copy;
	}

	public static AnimationData cloneAnimation(AnimationData src, String newId) {
		AnimationData copy = CrateStudioStorage.GSON.fromJson(CrateStudioStorage.GSON.toJson(src), AnimationData.class);
		copy.id = newId;
		copy.name = (src.name == null || src.name.isBlank() ? src.id : src.name) + " Copy";
		if (copy.keyframes == null) copy.keyframes = new ArrayList<>();
		return copy;
	}

	public void applyServerSummaries(List<CrateSummary> crates,
									 List<ModelSummary> models,
									 List<EffectSummary> effects,
									 List<AnimationSummary> anims) {
		this.serverCrateSummaries = crates == null ? new ArrayList<>() : new ArrayList<>(crates);
		this.serverModelSummaries = models == null ? new ArrayList<>() : new ArrayList<>(models);
		this.serverEffectSummaries = effects == null ? new ArrayList<>() : new ArrayList<>(effects);
		this.serverAnimationSummaries = anims == null ? new ArrayList<>() : new ArrayList<>(anims);
		rebuildSummaries();
	}

	public void rebuildSummaries() {
		Map<String, CrateSummary> cMap = new LinkedHashMap<>();
		for (CrateSummary s : serverCrateSummaries) {
			String k = key(s.id());
			if (!deletedCrates.contains(k)) cMap.put(k, s);
		}
		for (String k : dirtyCrates) {
			CrateData c = cratesById.get(k);
			if (c != null && !deletedCrates.contains(k)) {
				cMap.put(k, new CrateSummary(c.id, c.displayName, c.keyMode,
						c.rewards == null ? 0 : c.rewards.size(), c.modelId, c.animationId));
			}
		}
		crateSummaries = new ArrayList<>(cMap.values());

		Map<String, ModelSummary> mMap = new LinkedHashMap<>();
		for (ModelSummary s : serverModelSummaries) {
			String k = key(s.id());
			if (!deletedModels.contains(k)) mMap.put(k, s);
		}
		for (String k : dirtyModels) {
			ModelData m = modelsById.get(k);
			if (m != null && !deletedModels.contains(k)) {
				mMap.put(k, new ModelSummary(m.id, m.name, m.parts == null ? 0 : m.parts.size(),
						m.baseBlockEnabled, m.baseBlockMaterial == null ? "CHEST" : m.baseBlockMaterial));
			}
		}
		modelSummaries = new ArrayList<>(mMap.values());

		Map<String, EffectSummary> eMap = new LinkedHashMap<>();
		for (EffectSummary s : serverEffectSummaries) {
			String k = key(s.id());
			if (!deletedEffects.contains(k)) eMap.put(k, s);
		}
		for (String k : dirtyEffects) {
			EffectData e = effectsById.get(k);
			if (e != null && !deletedEffects.contains(k)) {
				eMap.put(k, new EffectSummary(e.id, e.name, e.layers == null ? 0 : e.layers.size()));
			}
		}
		effectSummaries = new ArrayList<>(eMap.values());

		Map<String, AnimationSummary> aMap = new LinkedHashMap<>();
		for (AnimationSummary s : serverAnimationSummaries) {
			String k = key(s.id());
			if (!deletedAnimations.contains(k)) aMap.put(k, s);
		}
		for (String k : dirtyAnimations) {
			AnimationData a = animationsById.get(k);
			if (a != null && !deletedAnimations.contains(k)) {
				aMap.put(k, new AnimationSummary(a.id, a.name, a.style, a.durationTicks));
			}
		}
		animationSummaries = new ArrayList<>(aMap.values());
	}

	public boolean applyDraftSnapshot(CrateStudioStorage.DraftSnapshot snap) {
		if (snap == null) return false;
		boolean restoredAny = false;
		if (snap.crates != null) {
			for (var entry : snap.crates.entrySet()) {
				String k = key(entry.getKey());
				if (entry.getValue() != null && !k.isEmpty()) {
					cratesById.put(k, entry.getValue());
					dirtyCrates.add(k);
					restoredAny = true;
				}
			}
		}
		if (snap.deletedCrates != null) {
			for (String id : snap.deletedCrates) {
				String k = key(id);
				if (!k.isEmpty()) {
					deletedCrates.add(k);
					restoredAny = true;
				}
			}
		}
		if (snap.deletedModels != null) {
			for (String id : snap.deletedModels) {
				String k = key(id);
				if (!k.isEmpty()) {
					deletedModels.add(k);
					restoredAny = true;
				}
			}
		}
		if (snap.deletedEffects != null) {
			for (String id : snap.deletedEffects) {
				String k = key(id);
				if (!k.isEmpty()) {
					deletedEffects.add(k);
					restoredAny = true;
				}
			}
		}
		if (snap.deletedAnimations != null) {
			for (String id : snap.deletedAnimations) {
				String k = key(id);
				if (!k.isEmpty()) {
					deletedAnimations.add(k);
					restoredAny = true;
				}
			}
		}
		if (snap.models != null) {
			for (var entry : snap.models.entrySet()) {
				String k = key(entry.getKey());
				if (entry.getValue() != null && !k.isEmpty()) {
					modelsById.put(k, entry.getValue());
					dirtyModels.add(k);
					restoredAny = true;
				}
			}
		}
		if (snap.effects != null) {
			for (var entry : snap.effects.entrySet()) {
				String k = key(entry.getKey());
				if (entry.getValue() != null && !k.isEmpty()) {
					effectsById.put(k, entry.getValue());
					dirtyEffects.add(k);
					restoredAny = true;
				}
			}
		}
		if (snap.animations != null) {
			for (var entry : snap.animations.entrySet()) {
				String k = key(entry.getKey());
				if (entry.getValue() != null && !k.isEmpty()) {
					animationsById.put(k, entry.getValue());
					dirtyAnimations.add(k);
					restoredAny = true;
				}
			}
		}
		if (snap.selectedCrateId != null) {
			CrateData c = cratesById.get(key(snap.selectedCrateId));
			if (c != null && !deletedCrates.contains(key(snap.selectedCrateId))) selectedCrate = c;
		}
		if (snap.activeModelId != null) {
			ModelData m = modelsById.get(key(snap.activeModelId));
			if (m != null) activeModel = m;
		}
		if (snap.activeEffectId != null) {
			EffectData e = effectsById.get(key(snap.activeEffectId));
			if (e != null) activeEffect = e;
		}
		if (snap.activeAnimationId != null) {
			AnimationData a = animationsById.get(key(snap.activeAnimationId));
			if (a != null) activeAnimation = a;
		}
		rebuildSummaries();
		return restoredAny;
	}

	public void clearDirtyFlags() {
		dirtyCrates.clear();
		deletedCrates.clear();
		dirtyModels.clear();
		deletedModels.clear();
		dirtyEffects.clear();
		deletedEffects.clear();
		dirtyAnimations.clear();
		deletedAnimations.clear();
		rebuildSummaries();
	}

	public void clearAllCachesForReload() {
		cratesById.clear();
		modelsById.clear();
		effectsById.clear();
		animationsById.clear();
		dirtyCrates.clear();
		deletedCrates.clear();
		dirtyModels.clear();
		deletedModels.clear();
		dirtyEffects.clear();
		deletedEffects.clear();
		dirtyAnimations.clear();
		deletedAnimations.clear();
		serverCrateSummaries.clear();
		serverModelSummaries.clear();
		serverEffectSummaries.clear();
		serverAnimationSummaries.clear();
		crateSummaries.clear();
		modelSummaries.clear();
		effectSummaries.clear();
		animationSummaries.clear();
		selectedCrate = null;
		activeModel = createStarterModel();
		activeEffect = createStarterEffect();
		activeAnimation = createStarterAnimation();
		selectedRewardIndex = 0;
		selectedPartIndex = 0;
		selectedLayerIndex = 0;
		selectedSoundIndex = 0;
		selectedKeyframeIndex = 0;
	}

	public static ModelData createStarterModel() {
		ModelData m = new ModelData();
		m.id = "royal_chest";
		m.name = "Royal Gilded Chest";
		m.description = "Stepped marble dais, gilded royal chest, arched lid, and floating crown star";
		m.parts.add(starterBlock("base_plinth", "Blackstone Plinth", "POLISHED_BLACKSTONE_BRICKS", 0, 0.0, 0, 1.32, 0.14, 1.32));
		m.parts.add(starterBlock("base_marble", "Marble Dais", "QUARTZ_BLOCK", 0, 0.14, 0, 1.14, 0.14, 1.14));
		m.parts.add(starterBlock("base_trim", "Gilded Rim", "GOLD_BLOCK", 0, 0.25, 0, 1.18, 0.04, 1.18));
		m.parts.add(starterBlock("body_chest", "Chest Body", "DARK_OAK_PLANKS", 0, 0.28, 0, 0.90, 0.56, 0.78));
		m.parts.add(starterBlock("pillar_fl", "Gold Strap FL", "GOLD_BLOCK", -0.43, 0.28, 0.37, 0.10, 0.58, 0.10));
		m.parts.add(starterBlock("pillar_fr", "Gold Strap FR", "GOLD_BLOCK", 0.43, 0.28, 0.37, 0.10, 0.58, 0.10));
		m.parts.add(starterBlock("pillar_bl", "Gold Strap BL", "GOLD_BLOCK", -0.43, 0.28, -0.37, 0.10, 0.58, 0.10));
		m.parts.add(starterBlock("pillar_br", "Gold Strap BR", "GOLD_BLOCK", 0.43, 0.28, -0.37, 0.10, 0.58, 0.10));
		m.parts.add(starterBlock("trim_lock_f", "Lock Plate F", "IRON_BLOCK", 0, 0.56, 0.41, 0.22, 0.22, 0.07));
		m.parts.add(starterBlock("trim_lock_b", "Lock Plate B", "IRON_BLOCK", 0, 0.56, -0.41, 0.22, 0.22, 0.07));
		ModelPartData band = starterBlock("trim_band", "Royal Band", "GOLD_BLOCK", 0, 0.78, 0, 0.96, 0.08, 0.84);
		band.glowing = true;
		band.glowColorHex = "#FFD166";
		m.parts.add(band);
		m.parts.add(starterBlock("lid_lower", "Purpur Lid", "PURPUR_BLOCK", 0, 0.86, 0, 0.94, 0.18, 0.82));
		m.parts.add(starterBlock("lid_arch", "Arched Crest", "PURPUR_BLOCK", 0, 1.04, 0, 0.72, 0.14, 0.62));
		ModelPartData finial = starterBlock("lid_finial", "Gold Crest", "GOLD_BLOCK", 0, 1.16, 0, 0.32, 0.10, 0.32);
		finial.glowing = true;
		finial.glowColorHex = "#FFE066";
		m.parts.add(finial);
		ModelPartData gem = starterBlock("gem_crown", "Crown Star", "NETHER_STAR", 0, 1.56, 0, 0.52, 0.52, 0.52);
		gem.type = "ITEM_DISPLAY";
		gem.billboard = "CENTER";
		gem.glowing = true;
		gem.glowColorHex = "#FFE066";
		m.parts.add(gem);
		ModelPartData shardL = starterBlock("gem_l", "Royal Shard L", "AMETHYST_SHARD", -0.52, 1.32, 0, 0.28, 0.28, 0.28);
		shardL.type = "ITEM_DISPLAY";
		shardL.rotZ = 22;
		shardL.glowing = true;
		shardL.glowColorHex = "#C084FC";
		m.parts.add(shardL);
		ModelPartData shardR = starterBlock("gem_r", "Royal Shard R", "AMETHYST_SHARD", 0.52, 1.32, 0, 0.28, 0.28, 0.28);
		shardR.type = "ITEM_DISPLAY";
		shardR.rotZ = -22;
		shardR.glowing = true;
		shardR.glowColorHex = "#C084FC";
		m.parts.add(shardR);
		return m;
	}

	private static ModelPartData starterBlock(String id, String name, String mat,
											  double x, double y, double z,
											  double sx, double sy, double sz) {
		ModelPartData p = new ModelPartData();
		p.id = id;
		p.name = name;
		p.type = "BLOCK_DISPLAY";
		p.material = mat;
		p.x = x;
		p.y = y;
		p.z = z;
		p.scaleX = sx;
		p.scaleY = sy;
		p.scaleZ = sz;
		return p;
	}

	public static EffectData createStarterEffect() {
		EffectData e = new EffectData();
		e.id = "golden_aura";
		e.name = "Golden Aura";
		e.layers.add(new EffectLayerData());
		e.sounds.add(new EffectSoundData());
		return e;
	}

	public static AnimationData createStarterAnimation() {
		AnimationData a = new AnimationData();
		a.id = "classic_lift_spin";
		a.name = "Classic Lift & Spin";
		KeyframeData k0 = new KeyframeData();
		k0.tick = 0;
		k0.partTarget = "*";
		a.keyframes.add(k0);
		KeyframeData k1 = new KeyframeData();
		k1.tick = 24;
		k1.partTarget = "lid*";
		k1.offsetY = 0.6;
		k1.rotX = -40;
		a.keyframes.add(k1);
		KeyframeData k2 = new KeyframeData();
		k2.tick = 48;
		k2.partTarget = "gem*";
		k2.offsetY = 0.9;
		k2.rotY = 360;
		k2.scale = 1.35;
		k2.triggerEffectId = "celestial_burst";
		a.keyframes.add(k2);
		return a;
	}
}
