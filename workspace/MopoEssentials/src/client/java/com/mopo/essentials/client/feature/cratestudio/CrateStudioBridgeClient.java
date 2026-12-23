package com.mopo.essentials.client.feature.cratestudio;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.*;
import com.mopo.essentials.network.ItemEditPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Client-side plugin bridge adapter for {@code mopocrates:plugin_bridge}.
 */
public final class CrateStudioBridgeClient {
	private static final long LIST_COOLDOWN_MS = 300L;
	private static final long FORCE_LIST_GUARD_MS = 150L;

	private static boolean connected = false;
	private static boolean canEdit = false;
	private static long lastListRequestMs = 0L;
	private static long lastGiveKeyMs = 0L;
	private static final Set<String> inFlightRequests = new HashSet<>();

	private static Consumer<CrateData> onCrateLoaded;
	private static Consumer<ModelData> onModelLoaded;
	private static Consumer<EffectData> onEffectLoaded;
	private static Consumer<AnimationData> onAnimationLoaded;
	private static Runnable onListsUpdated;
	private static BiConsumer<String, Boolean> onStatus;
	private static CrateStudioState boundState;

	private CrateStudioBridgeClient() {
	}

	public static boolean isConnected() {
		return connected && ClientPlayNetworking.canSend(ItemEditPayloads.CrateBridgePayload.TYPE);
	}

	public static boolean canEdit() {
		return canEdit;
	}

	public static void reset() {
		connected = false;
		canEdit = false;
		lastListRequestMs = 0L;
		inFlightRequests.clear();
	}

	public static void clearInFlight() {
		inFlightRequests.clear();
	}

	public static void unbind() {
		boundState = null;
		onListsUpdated = null;
		onCrateLoaded = null;
		onModelLoaded = null;
		onEffectLoaded = null;
		onAnimationLoaded = null;
		onStatus = null;
		inFlightRequests.clear();
	}

	public static void bind(CrateStudioState state,
							Runnable listsUpdated,
							Consumer<CrateData> crateLoaded,
							Consumer<ModelData> modelLoaded,
							Consumer<EffectData> effectLoaded,
							Consumer<AnimationData> animLoaded,
							BiConsumer<String, Boolean> status) {
		boundState = state;
		onListsUpdated = listsUpdated;
		onCrateLoaded = crateLoaded;
		onModelLoaded = modelLoaded;
		onEffectLoaded = effectLoaded;
		onAnimationLoaded = animLoaded;
		onStatus = status;
	}

	public static void sendPing() {
		if (!ClientPlayNetworking.canSend(ItemEditPayloads.CrateBridgePayload.TYPE)) return;
		JsonObject o = new JsonObject();
		o.addProperty("action", "ping");
		ClientPlayNetworking.send(new ItemEditPayloads.CrateBridgePayload(o.toString()));
	}

	public static boolean requestListAll() {
		return requestListAll(false);
	}

	public static boolean requestListAll(boolean force) {
		long now = System.currentTimeMillis();
		long minInterval = force ? FORCE_LIST_GUARD_MS : LIST_COOLDOWN_MS;
		if (now - lastListRequestMs < minInterval) return false;
		boolean sent = sendAction("list_all", null);
		if (sent) {
			lastListRequestMs = now;
		}
		return sent;
	}

	public static boolean requestCrate(String id) {
		String reqKey = "crate:" + CrateStudioState.key(id);
		if (!inFlightRequests.add(reqKey)) return false;
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		boolean sent = sendAction("get_crate", o);
		if (!sent) inFlightRequests.remove(reqKey);
		return sent;
	}

	public static boolean saveCrate(CrateData data) {
		CrateStudioStorage.saveCrate(data);
		JsonObject o = new JsonObject();
		o.addProperty("json", CrateStudioStorage.GSON.toJson(data));
		return sendAction("save_crate", o);
	}

	public static boolean deleteCrate(String id) {
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		return sendAction("delete_crate", o);
	}

	public static boolean requestModel(String id) {
		String reqKey = "model:" + CrateStudioState.key(id);
		if (!inFlightRequests.add(reqKey)) return false;
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		boolean sent = sendAction("get_model", o);
		if (!sent) inFlightRequests.remove(reqKey);
		return sent;
	}

	public static boolean saveModel(ModelData data) {
		CrateStudioStorage.saveModel(data);
		JsonObject o = new JsonObject();
		o.addProperty("json", CrateStudioStorage.GSON.toJson(data));
		return sendAction("save_model", o);
	}

	public static boolean deleteModel(String id) {
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		return sendAction("delete_model", o);
	}

	public static boolean requestEffect(String id) {
		String reqKey = "effect:" + CrateStudioState.key(id);
		if (!inFlightRequests.add(reqKey)) return false;
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		boolean sent = sendAction("get_effect", o);
		if (!sent) inFlightRequests.remove(reqKey);
		return sent;
	}

	public static boolean saveEffect(EffectData data) {
		CrateStudioStorage.saveEffect(data);
		JsonObject o = new JsonObject();
		o.addProperty("json", CrateStudioStorage.GSON.toJson(data));
		return sendAction("save_effect", o);
	}

	public static boolean deleteEffect(String id) {
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		return sendAction("delete_effect", o);
	}

	public static boolean requestAnimation(String id) {
		String reqKey = "animation:" + CrateStudioState.key(id);
		if (!inFlightRequests.add(reqKey)) return false;
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		boolean sent = sendAction("get_animation", o);
		if (!sent) inFlightRequests.remove(reqKey);
		return sent;
	}

	public static boolean saveAnimation(AnimationData data) {
		CrateStudioStorage.saveAnimation(data);
		JsonObject o = new JsonObject();
		o.addProperty("json", CrateStudioStorage.GSON.toJson(data));
		return sendAction("save_animation", o);
	}

	public static boolean deleteAnimation(String id) {
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		return sendAction("delete_animation", o);
	}

	public static boolean previewModel(String id) {
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		return sendAction("preview_model", o);
	}

	public static boolean previewEffect(String id) {
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		return sendAction("preview_effect", o);
	}

	public static boolean previewAnimation(String modelId, String animId) {
		JsonObject o = new JsonObject();
		o.addProperty("modelId", modelId == null ? "" : modelId);
		o.addProperty("id", animId);
		return sendAction("preview_animation", o);
	}

	public static boolean giveKey(String crateId, int amount, boolean virtual) {
		long now = System.currentTimeMillis();
		if (now - lastGiveKeyMs < 150L) return true;
		lastGiveKeyMs = now;
		JsonObject o = new JsonObject();
		o.addProperty("id", crateId);
		o.addProperty("amount", amount);
		o.addProperty("virtual", virtual);
		return sendAction("give_key", o);
	}

	private static boolean sendAction(String action, JsonObject extra) {
		if (!ClientPlayNetworking.canSend(ItemEditPayloads.CrateBridgePayload.TYPE)) return false;
		JsonObject o = extra == null ? new JsonObject() : extra;
		o.addProperty("action", action);
		ClientPlayNetworking.send(new ItemEditPayloads.CrateBridgePayload(o.toString()));
		return true;
	}

	public static void handleBridgeMessage(JsonObject obj) {
		Minecraft.getInstance().execute(() -> {
			String action = obj.has("action") ? obj.get("action").getAsString() : "";
			boolean ok = !obj.has("ok") || obj.get("ok").getAsBoolean();
			String msg = obj.has("message") ? obj.get("message").getAsString() : "";

			switch (action) {
				case "pong" -> {
					connected = ok;
					canEdit = obj.has("can_edit") && obj.get("can_edit").getAsBoolean();
				}
				case "crate_list_all" -> {
					connected = true;
					if (boundState != null) {
						boundState.applyServerSummaries(
								parseCrates(obj.getAsJsonArray("crates")),
								parseModels(obj.getAsJsonArray("models")),
								parseEffects(obj.getAsJsonArray("effects")),
								parseAnims(obj.getAsJsonArray("animations"))
						);
					}
					if (onListsUpdated != null) onListsUpdated.run();
				}
				case "crate_data" -> {
					inFlightRequests.removeIf(k -> k.startsWith("crate:"));
					if (ok && obj.has("json")) {
						CrateData c = CrateStudioStorage.GSON.fromJson(obj.get("json").getAsString(), CrateData.class);
						if (c != null) {
							String k = CrateStudioState.key(c.id);
							boolean isLocalOverride = boundState != null
									&& (boundState.dirtyCrates.contains(k) || boundState.deletedCrates.contains(k));
							if (!isLocalOverride) {
								if (boundState != null) boundState.cratesById.put(k, c);
								if (onCrateLoaded != null) onCrateLoaded.accept(c);
							}
						}
					}
				}
				case "model_data" -> {
					inFlightRequests.removeIf(k -> k.startsWith("model:"));
					if (ok && obj.has("json")) {
						ModelData m = CrateStudioStorage.GSON.fromJson(obj.get("json").getAsString(), ModelData.class);
						if (m != null) {
							String k = CrateStudioState.key(m.id);
							boolean isLocalOverride = boundState != null && boundState.dirtyModels.contains(k);
							if (!isLocalOverride) {
								if (boundState != null) boundState.modelsById.put(k, m);
								if (onModelLoaded != null) onModelLoaded.accept(m);
							}
						}
					}
				}
				case "effect_data" -> {
					inFlightRequests.removeIf(k -> k.startsWith("effect:"));
					if (ok && obj.has("json")) {
						EffectData e = CrateStudioStorage.GSON.fromJson(obj.get("json").getAsString(), EffectData.class);
						if (e != null) {
							String k = CrateStudioState.key(e.id);
							boolean isLocalOverride = boundState != null && boundState.dirtyEffects.contains(k);
							if (!isLocalOverride) {
								if (boundState != null) boundState.effectsById.put(k, e);
								if (onEffectLoaded != null) onEffectLoaded.accept(e);
							}
						}
					}
				}
				case "animation_data" -> {
					inFlightRequests.removeIf(k -> k.startsWith("animation:"));
					if (ok && obj.has("json")) {
						AnimationData a = CrateStudioStorage.GSON.fromJson(obj.get("json").getAsString(), AnimationData.class);
						if (a != null) {
							String k = CrateStudioState.key(a.id);
							boolean isLocalOverride = boundState != null && boundState.dirtyAnimations.contains(k);
							if (!isLocalOverride) {
								if (boundState != null) boundState.animationsById.put(k, a);
								if (onAnimationLoaded != null) onAnimationLoaded.accept(a);
							}
						}
					}
				}
				default -> {
					if (!msg.isEmpty() && onStatus != null) {
						onStatus.accept(msg, !ok);
					}
				}
			}
		});
	}

	private static List<CrateSummary> parseCrates(JsonArray arr) {
		List<CrateSummary> out = new ArrayList<>();
		if (arr == null) return out;
		for (JsonElement el : arr) {
			if (!el.isJsonObject()) continue;
			JsonObject o = el.getAsJsonObject();
			out.add(new CrateSummary(
					s(o, "id"), s(o, "displayName"), s(o, "keyMode"),
					o.has("rewardsCount") ? o.get("rewardsCount").getAsInt() : 0,
					s(o, "modelId"), s(o, "animationId")
			));
		}
		return out;
	}

	private static List<ModelSummary> parseModels(JsonArray arr) {
		List<ModelSummary> out = new ArrayList<>();
		if (arr == null) return out;
		for (JsonElement el : arr) {
			if (!el.isJsonObject()) continue;
			JsonObject o = el.getAsJsonObject();
			out.add(new ModelSummary(
					s(o, "id"),
					s(o, "name"),
					o.has("partsCount") ? o.get("partsCount").getAsInt() : 0,
					o.has("baseBlockEnabled") && o.get("baseBlockEnabled").getAsBoolean(),
					o.has("baseBlockMaterial") ? s(o, "baseBlockMaterial") : "CHEST"
			));
		}
		return out;
	}

	private static List<EffectSummary> parseEffects(JsonArray arr) {
		List<EffectSummary> out = new ArrayList<>();
		if (arr == null) return out;
		for (JsonElement el : arr) {
			if (!el.isJsonObject()) continue;
			JsonObject o = el.getAsJsonObject();
			out.add(new EffectSummary(s(o, "id"), s(o, "name"), o.has("layersCount") ? o.get("layersCount").getAsInt() : 0));
		}
		return out;
	}

	private static List<AnimationSummary> parseAnims(JsonArray arr) {
		List<AnimationSummary> out = new ArrayList<>();
		if (arr == null) return out;
		for (JsonElement el : arr) {
			if (!el.isJsonObject()) continue;
			JsonObject o = el.getAsJsonObject();
			out.add(new AnimationSummary(s(o, "id"), s(o, "name"), s(o, "style"),
					o.has("durationTicks") ? o.get("durationTicks").getAsInt() : 70));
		}
		return out;
	}

	private static String s(JsonObject o, String key) {
		return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
	}
}
