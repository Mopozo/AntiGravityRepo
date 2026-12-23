package com.mopo.displaystudio.world;

import com.mojang.math.Transformation;
import com.mopo.displaystudio.MopoDisplayStudio;
import com.mopo.displaystudio.model.DisplayKind;
import com.mopo.displaystudio.model.DisplayModel;
import com.mopo.displaystudio.model.DisplayPart;
import com.mopo.displaystudio.model.DisplayProjectStorage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ClientDisplayWorldManager {
	private static final ClientDisplayWorldManager INSTANCE = new ClientDisplayWorldManager();
	private static final int MAX_UNDO = 64;
	private static final long AUTOSAVE_DELAY_MS = 500L;

	private final List<DisplayModel> models = new ArrayList<>();
	private final Map<String, Display> spawnedEntities = new HashMap<>();
	private final Map<String, DisplayKind> spawnedKinds = new HashMap<>();
	private final Deque<List<DisplayModel>> undoStack = new ArrayDeque<>();
	private final Deque<List<DisplayModel>> redoStack = new ArrayDeque<>();
	private final List<InterpPreviewTask> interpTasks = new ArrayList<>();

	private int nextClientEntityId = -2_000_000;
	private ClientLevel trackedLevel = null;

	private String selectedModelId = null;
	private String selectedPartId = null;
	private SelectionScope selectionScope = SelectionScope.PART;

	private boolean gizmosVisibleInWorld = true;
	private boolean allModelsVisible = true;
	private boolean loaded = false;
	private boolean dirty = false;
	private long lastMutatedMs = 0L;

	private static final class InterpPreviewTask {
		final String modelId;
		final String partId;
		int waitTicks;

		InterpPreviewTask(String modelId, String partId, int waitTicks) {
			this.modelId = modelId;
			this.partId = partId;
			this.waitTicks = waitTicks;
		}
	}

	private ClientDisplayWorldManager() {
	}

	public static ClientDisplayWorldManager get() {
		return INSTANCE;
	}

	public void ensureLoaded() {
		if (loaded) return;
		loaded = true;
		DisplayProjectStorage.ensureStarterBlueprints();
		models.clear();
		models.addAll(DisplayProjectStorage.loadModels());
		ensureValidSelection();
	}

	public List<DisplayModel> getModels() {
		ensureLoaded();
		return models;
	}

	public String getSelectedModelId() {
		return selectedModelId;
	}

	public String getSelectedPartId() {
		return selectedPartId;
	}

	public SelectionScope getSelectionScope() {
		return selectionScope;
	}

	public void setSelectionScope(SelectionScope scope) {
		this.selectionScope = scope != null ? scope : SelectionScope.PART;
	}

	public boolean isGizmosVisibleInWorld() {
		return gizmosVisibleInWorld;
	}

	public void setGizmosVisibleInWorld(boolean visible) {
		this.gizmosVisibleInWorld = visible;
	}

	public boolean isAllModelsVisible() {
		return allModelsVisible;
	}

	public void setAllModelsVisible(boolean visible) {
		this.allModelsVisible = visible;
		syncAllToCurrentLevel();
	}

	public DisplayModel getSelectedModel() {
		ensureLoaded();
		if (selectedModelId == null) return null;
		for (DisplayModel m : models) {
			if (selectedModelId.equals(m.id)) return m;
		}
		return null;
	}

	public DisplayPart getSelectedPart() {
		DisplayModel m = getSelectedModel();
		if (m == null) return null;
		if (selectedPartId != null) {
			DisplayPart p = m.findPart(selectedPartId);
			if (p != null) return p;
		}
		return m.parts.isEmpty() ? null : m.parts.get(0);
	}

	public void select(String modelId, String partId) {
		this.selectedModelId = modelId;
		this.selectedPartId = partId;
		ensureValidSelection();
	}

	public void selectModel(DisplayModel model) {
		if (model == null) {
			selectedModelId = null;
			selectedPartId = null;
			return;
		}
		selectedModelId = model.id;
		selectedPartId = model.parts.isEmpty() ? null : model.parts.get(0).id;
	}

	private void ensureValidSelection() {
		DisplayModel m = getSelectedModel();
		if (m == null && !models.isEmpty()) {
			m = models.get(0);
			selectedModelId = m.id;
		}
		if (m != null) {
			if (selectedPartId == null || m.findPart(selectedPartId) == null) {
				selectedPartId = m.parts.isEmpty() ? null : m.parts.get(0).id;
			}
		} else {
			selectedModelId = null;
			selectedPartId = null;
		}
	}

	public static String currentWorldKey(Minecraft mc) {
		if (mc == null || mc.level == null) return "";
		String dim = mc.level.dimension().identifier().toString();
		String host;
		if (mc.isLocalServer() && mc.getSingleplayerServer() != null) {
			host = "sp:" + mc.getSingleplayerServer().getWorldData().getLevelName();
		} else {
			ServerData server = mc.getCurrentServer();
			host = server != null ? "mp:" + server.ip : "mp:unknown";
		}
		return host + "|" + dim;
	}

	public boolean shouldShowInWorld(DisplayModel m, String activeWorldKey) {
		if (!allModelsVisible || !m.visible) return false;
		if (m.showInAllWorlds) return true;
		if (m.worldKey == null || m.worldKey.isBlank()) return true;
		return m.worldKey.equals(activeWorldKey);
	}

	public List<DisplayModel> getVisibleModelsInCurrentWorld(Minecraft mc) {
		ensureLoaded();
		String wk = currentWorldKey(mc);
		List<DisplayModel> out = new ArrayList<>();
		for (DisplayModel m : models) {
			if (shouldShowInWorld(m, wk)) {
				out.add(m);
			}
		}
		return out;
	}

	// ---- Undo / Redo ----

	private List<DisplayModel> snapshotModels() {
		List<DisplayModel> snap = new ArrayList<>(models.size());
		for (DisplayModel m : models) {
			snap.add(m.copy());
		}
		return snap;
	}

	public void pushUndoSnapshot() {
		ensureLoaded();
		undoStack.push(snapshotModels());
		while (undoStack.size() > MAX_UNDO) {
			undoStack.removeLast();
		}
		redoStack.clear();
	}

	public boolean canUndo() {
		return !undoStack.isEmpty();
	}

	public boolean canRedo() {
		return !redoStack.isEmpty();
	}

	public boolean undo() {
		if (undoStack.isEmpty()) return false;
		redoStack.push(snapshotModels());
		models.clear();
		models.addAll(undoStack.pop());
		ensureValidSelection();
		markDirty();
		syncAllToCurrentLevel();
		return true;
	}

	public boolean redo() {
		if (redoStack.isEmpty()) return false;
		undoStack.push(snapshotModels());
		models.clear();
		models.addAll(redoStack.pop());
		ensureValidSelection();
		markDirty();
		syncAllToCurrentLevel();
		return true;
	}

	// ---- Persistence ----

	public void markDirty() {
		dirty = true;
		lastMutatedMs = System.currentTimeMillis();
	}

	public void saveNow() {
		if (!loaded) return;
		dirty = false;
		DisplayProjectStorage.saveModels(models);
	}

	// ---- Lifecycle ----

	public void onClientTick(Minecraft mc) {
		ensureLoaded();
		if (mc.level != trackedLevel) {
			onLevelChange(mc, mc.level);
		}
		if (dirty && System.currentTimeMillis() - lastMutatedMs >= AUTOSAVE_DELAY_MS) {
			saveNow();
		}
		tickInterpolationPreviews(mc);
	}

	public void onLevelChange(Minecraft mc, ClientLevel newLevel) {
		spawnedEntities.clear();
		spawnedKinds.clear();
		interpTasks.clear();
		trackedLevel = newLevel;
		if (newLevel != null) {
			syncAllToLevel(newLevel, currentWorldKey(mc));
		}
	}

	public void onDisconnect() {
		saveNow();
		spawnedEntities.clear();
		spawnedKinds.clear();
		interpTasks.clear();
		trackedLevel = null;
	}

	// ---- Entity Sync ----

	public void syncAllToCurrentLevel() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null) return;
		syncAllToLevel(mc.level, currentWorldKey(mc));
	}

	public void syncAllToLevel(ClientLevel level, String activeWorldKey) {
		ensureLoaded();
		if (level == null) return;
		Set<String> keepKeys = new HashSet<>();
		for (DisplayModel m : models) {
			if (!shouldShowInWorld(m, activeWorldKey)) continue;
			for (DisplayPart p : m.parts) {
				if (!p.visible) continue;
				String key = entityKey(m.id, p.id);
				keepKeys.add(key);
				syncSingleEntity(level, m, p, key, true);
			}
		}

		Iterator<Map.Entry<String, Display>> it = spawnedEntities.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<String, Display> e = it.next();
			if (!keepKeys.contains(e.getKey())) {
				Display ent = e.getValue();
				if (ent != null) {
					level.removeEntity(ent.getId(), Entity.RemovalReason.DISCARDED);
				}
				spawnedKinds.remove(e.getKey());
				it.remove();
			}
		}
	}

	public void syncModel(DisplayModel model) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null || model == null) return;
		String wk = currentWorldKey(mc);
		boolean showModel = shouldShowInWorld(model, wk);
		Set<String> keepKeys = new HashSet<>();
		if (showModel) {
			for (DisplayPart p : model.parts) {
				if (!p.visible) continue;
				String key = entityKey(model.id, p.id);
				keepKeys.add(key);
				syncSingleEntity(mc.level, model, p, key, true);
			}
		}
		String prefix = model.id + ":";
		Iterator<Map.Entry<String, Display>> it = spawnedEntities.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<String, Display> e = it.next();
			if (e.getKey().startsWith(prefix) && !keepKeys.contains(e.getKey())) {
				mc.level.removeEntity(e.getValue().getId(), Entity.RemovalReason.DISCARDED);
				spawnedKinds.remove(e.getKey());
				it.remove();
			}
		}
	}

	public void syncPart(DisplayModel model, DisplayPart part, boolean instant) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null || model == null || part == null) return;
		String key = entityKey(model.id, part.id);
		if (!shouldShowInWorld(model, currentWorldKey(mc)) || !part.visible) {
			Display existing = spawnedEntities.remove(key);
			spawnedKinds.remove(key);
			if (existing != null) {
				mc.level.removeEntity(existing.getId(), Entity.RemovalReason.DISCARDED);
			}
			return;
		}
		syncSingleEntity(mc.level, model, part, key, instant);
	}

	private void syncSingleEntity(ClientLevel level, DisplayModel model, DisplayPart part, String key, boolean instant) {
		Display existing = spawnedEntities.get(key);
		DisplayKind existingKind = spawnedKinds.get(key);
		boolean needsRespawn = existing == null
				|| existingKind != part.kind
				|| existing.isRemoved()
				|| level.getEntity(existing.getId()) != existing;

		if (needsRespawn) {
			if (existing != null) {
				level.removeEntity(existing.getId(), Entity.RemovalReason.DISCARDED);
			}
			Display created = instantiateDisplay(level, part.kind);
			created.setId(nextClientEntityId--);
			created.setUUID(UUID.randomUUID());
			applyState(level, created, model, part, true);
			created.setOldPosAndRot();
			level.addEntity(created);
			created.tick();
			spawnedEntities.put(key, created);
			spawnedKinds.put(key, part.kind);
		} else {
			applyState(level, existing, model, part, instant);
			if (instant) {
				existing.setOldPosAndRot();
			}
			existing.tick();
		}
	}

	private Display instantiateDisplay(ClientLevel level, DisplayKind kind) {
		return switch (kind) {
			case BLOCK -> new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, level);
			case ITEM -> new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
			case TEXT -> new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, level);
		};
	}

	private void applyState(ClientLevel level, Display entity, DisplayModel model, DisplayPart part, boolean instant) {
		Vec3 wp = model.computePartWorldPos(part);
		entity.setPos(wp.x, wp.y, wp.z);
		entity.setYRot(part.yaw);
		entity.setXRot(part.pitch);

		entity.setTransformationInterpolationDuration(instant ? 0 : Math.max(0, part.interpolationDuration));
		entity.setTransformationInterpolationDelay(instant ? 0 : part.startInterpolation);
		entity.setPosRotInterpolationDuration(instant ? 0 : Math.max(0, part.teleportDuration));

		entity.setTransformation(model.computeEffectiveTransformation(part));
		entity.setBillboardConstraints(part.resolveBillboard());

		if (part.brightnessOverride) {
			entity.setBrightnessOverride(new Brightness(
					Math.clamp(part.blockLight, 0, 15),
					Math.clamp(part.skyLight, 0, 15)
			));
		} else {
			entity.setBrightnessOverride(null);
		}

		entity.setGlowingTag(part.glowing);
		entity.setGlowColorOverride(part.glowColorOverride ? (part.glowColor & 0xFFFFFF) : -1);
		entity.setShadowRadius(Math.max(0f, part.shadowRadius));
		entity.setShadowStrength(Math.max(0f, part.shadowStrength));
		entity.setViewRange(Math.max(0f, part.viewRange));
		entity.setWidth(Math.max(0f, part.cullWidth));
		entity.setHeight(Math.max(0f, part.cullHeight));

		switch (entity) {
			case Display.BlockDisplay bd -> bd.setBlockState(part.resolveBlockState());
			case Display.ItemDisplay id -> {
				id.setItemStack(part.resolveItemStack(level.registryAccess()));
				id.setItemTransform(part.resolveItemContext());
			}
			case Display.TextDisplay td -> {
				td.setText(part.resolveTextComponent());
				td.setLineWidth(Math.max(1, part.lineWidth));
				td.setBackgroundColor(part.backgroundColor);
				td.setTextOpacity(part.resolveTextOpacityByte());
				td.setFlags(part.buildTextFlagsByte());
			}
			default -> {
			}
		}
	}

	public void triggerInterpolationPreview(DisplayModel model, DisplayPart part) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null || model == null || part == null) return;
		if (part.interpolationDuration <= 0) return;

		String key = entityKey(model.id, part.id);
		Display entity = spawnedEntities.get(key);
		if (entity == null) {
			syncPart(model, part, true);
			entity = spawnedEntities.get(key);
		}
		if (entity == null) return;

		Transformation target = model.computeEffectiveTransformation(part);
		Transformation shrunk = new Transformation(
				new Vector3f(target.translation()).add(0f, 0.35f, 0f),
				target.leftRotation(),
				new Vector3f(target.scale()).mul(0.25f),
				target.rightRotation()
		);
		entity.setTransformationInterpolationDuration(0);
		entity.setTransformationInterpolationDelay(0);
		entity.setTransformation(shrunk);
		entity.tick();
		interpTasks.add(new InterpPreviewTask(model.id, part.id, 2));
	}

	private void tickInterpolationPreviews(Minecraft mc) {
		if (interpTasks.isEmpty() || mc.level == null) return;
		Iterator<InterpPreviewTask> it = interpTasks.iterator();
		while (it.hasNext()) {
			InterpPreviewTask task = it.next();
			task.waitTicks--;
			if (task.waitTicks <= 0) {
				DisplayModel m = findModel(task.modelId);
				DisplayPart p = m != null ? m.findPart(task.partId) : null;
				if (m != null && p != null) {
					syncPart(m, p, false);
				}
				it.remove();
			}
		}
	}

	public DisplayModel findModel(String modelId) {
		if (modelId == null) return null;
		for (DisplayModel m : models) {
			if (modelId.equals(m.id)) return m;
		}
		return null;
	}

	// ---- Editing Operations ----

	public static Vec3 computePlacementPoint(Minecraft mc, double fallbackDist) {
		if (mc == null || mc.player == null) return new Vec3(0, 64, 0);
		HitResult hit = mc.hitResult;
		if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
			return Vec3.atCenterOf(bhr.getBlockPos()).add(
					bhr.getDirection().getStepX() * 1.0,
					bhr.getDirection().getStepY() * 1.0,
					bhr.getDirection().getStepZ() * 1.0
			);
		}
		Vec3 eye = mc.player.getEyePosition();
		Vec3 look = mc.player.getLookAngle();
		return eye.add(look.scale(fallbackDist));
	}

	public DisplayModel createModelAtLook(Minecraft mc, String name) {
		ensureLoaded();
		pushUndoSnapshot();
		Vec3 pos = computePlacementPoint(mc, 3.5);
		double sx = Math.round(pos.x * 4.0) / 4.0;
		double sy = Math.round(pos.y * 4.0) / 4.0;
		double sz = Math.round(pos.z * 4.0) / 4.0;
		String finalName = name != null && !name.isBlank() ? name : "Model " + (models.size() + 1);
		DisplayModel model = new DisplayModel(finalName, currentWorldKey(mc), sx, sy, sz);
		model.parts.add(DisplayPart.createBlock("Block 1", "minecraft:quartz_block"));
		models.add(model);
		selectModel(model);
		markDirty();
		syncModel(model);
		return model;
	}

	public DisplayModel spawnBlueprintAtLook(Minecraft mc, DisplayModel blueprint, boolean atPlayer) {
		ensureLoaded();
		if (blueprint == null) return null;
		pushUndoSnapshot();
		Vec3 pos = atPlayer && mc.player != null
				? mc.player.position()
				: computePlacementPoint(mc, 3.5);
		double sx = Math.round(pos.x * 4.0) / 4.0;
		double sy = Math.round(pos.y * 4.0) / 4.0;
		double sz = Math.round(pos.z * 4.0) / 4.0;
		DisplayModel placed = blueprint.duplicateAsNewModel(blueprint.name, currentWorldKey(mc), sx, sy, sz);
		models.add(placed);
		selectModel(placed);
		markDirty();
		syncModel(placed);
		return placed;
	}

	public DisplayPart addPart(DisplayModel model, DisplayKind kind) {
		if (model == null) return null;
		pushUndoSnapshot();
		int idx = model.parts.size() + 1;
		DisplayPart part = switch (kind) {
			case BLOCK -> DisplayPart.createBlock("Block " + idx, "minecraft:quartz_block");
			case ITEM -> DisplayPart.createItem("Item " + idx, "minecraft:diamond_sword");
			case TEXT -> DisplayPart.createText("Text " + idx, "<gradient:#4FC3F7:#A78BFA>Display Text</gradient>");
		};
		model.parts.add(part);
		select(model.id, part.id);
		markDirty();
		syncPart(model, part, true);
		return part;
	}

	public DisplayPart addBlockPartFromCrosshair(Minecraft mc, DisplayModel model) {
		if (mc == null || mc.level == null || model == null) return null;
		if (mc.hitResult instanceof BlockHitResult bhr && mc.hitResult.getType() == HitResult.Type.BLOCK) {
			BlockState bs = mc.level.getBlockState(bhr.getBlockPos());
			Identifier id = BuiltInRegistries.BLOCK.getKey(bs.getBlock());
			pushUndoSnapshot();
			DisplayPart part = DisplayPart.createBlock("Block " + (model.parts.size() + 1), id.toString());
			part.syncBlockPropertiesFromState(bs);
			Vec3 blockPos = Vec3.atCenterOf(bhr.getBlockPos());
			part.offsetX = (float) (blockPos.x - model.x);
			part.offsetY = (float) (blockPos.y - model.y);
			part.offsetZ = (float) (blockPos.z - model.z);
			model.parts.add(part);
			select(model.id, part.id);
			markDirty();
			syncPart(model, part, true);
			return part;
		}
		return null;
	}

	public DisplayPart duplicateSelectedPart() {
		DisplayModel m = getSelectedModel();
		DisplayPart p = getSelectedPart();
		if (m == null || p == null) return null;
		pushUndoSnapshot();
		DisplayPart copy = p.duplicateWithNewId();
		copy.offsetX += 0.5f;
		m.parts.add(copy);
		select(m.id, copy.id);
		markDirty();
		syncPart(m, copy, true);
		return copy;
	}

	public DisplayModel duplicateSelectedModel() {
		DisplayModel m = getSelectedModel();
		if (m == null) return null;
		pushUndoSnapshot();
		DisplayModel copy = m.duplicateAsNewModel(m.name + " Copy", m.worldKey, m.x + 1.5, m.y, m.z);
		models.add(copy);
		selectModel(copy);
		markDirty();
		syncModel(copy);
		return copy;
	}

	public boolean deleteSelectedPart() {
		DisplayModel m = getSelectedModel();
		DisplayPart p = getSelectedPart();
		if (m == null || p == null) return false;
		pushUndoSnapshot();
		m.parts.remove(p);
		ensureValidSelection();
		markDirty();
		syncModel(m);
		return true;
	}

	public boolean deleteModel(DisplayModel model) {
		if (model == null) return false;
		pushUndoSnapshot();
		models.remove(model);
		ensureValidSelection();
		markDirty();
		syncAllToCurrentLevel();
		return true;
	}

	public boolean mirrorSelected(boolean mirrorX) {
		DisplayModel m = getSelectedModel();
		if (m == null) return false;
		pushUndoSnapshot();
		List<DisplayPart> targets;
		if (selectionScope == SelectionScope.MODEL) {
			targets = m.parts;
		} else if (selectionScope == SelectionScope.GROUP) {
			DisplayPart sel = getSelectedPart();
			targets = sel != null && !sel.group.isBlank() ? m.getPartsInGroup(sel.group) : (sel != null ? List.of(sel) : List.of());
		} else {
			DisplayPart sel = getSelectedPart();
			targets = sel != null ? List.of(sel) : List.of();
		}
		for (DisplayPart p : targets) {
			if (mirrorX) {
				p.offsetX = -p.offsetX;
				p.translationX = -p.translationX - (p.kind == DisplayKind.BLOCK ? p.scaleX : 0f);
				p.leftRotY = -p.leftRotY;
				p.leftRotZ = -p.leftRotZ;
			} else {
				p.offsetZ = -p.offsetZ;
				p.translationZ = -p.translationZ - (p.kind == DisplayKind.BLOCK ? p.scaleZ : 0f);
				p.leftRotX = -p.leftRotX;
				p.leftRotY = -p.leftRotY;
			}
		}
		markDirty();
		syncModel(m);
		return true;
	}

	public void centerModelOrigin(DisplayModel model) {
		if (model == null || model.parts.isEmpty()) return;
		pushUndoSnapshot();
		double sx = 0, sy = 0, sz = 0;
		for (DisplayPart p : model.parts) {
			sx += p.offsetX;
			sy += p.offsetY;
			sz += p.offsetZ;
		}
		float ax = (float) (sx / model.parts.size());
		float ay = (float) (sy / model.parts.size());
		float az = (float) (sz / model.parts.size());
		model.x += ax;
		model.y += ay;
		model.z += az;
		for (DisplayPart p : model.parts) {
			p.offsetX -= ax;
			p.offsetY -= ay;
			p.offsetZ -= az;
		}
		markDirty();
		syncModel(model);
	}

	private static String entityKey(String modelId, String partId) {
		return modelId + ":" + partId;
	}
}
