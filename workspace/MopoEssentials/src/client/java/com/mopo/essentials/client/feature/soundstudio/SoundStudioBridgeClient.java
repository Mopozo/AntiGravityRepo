package com.mopo.essentials.client.feature.soundstudio;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioModels.SoundProject;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioState.ServerTrackSummary;
import com.mopo.essentials.client.net.ItemSyncService;
import com.mopo.essentials.network.ItemEditPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Client-side plugin bridge adapter for uploading, listing, fetching, deleting,
 * and playing Sound Studio tracks through the companion Paper plugin.
 */
public final class SoundStudioBridgeClient {
	private static Consumer<List<ServerTrackSummary>> listListener = null;
	private static Consumer<SoundProject> loadListener = null;

	private SoundStudioBridgeClient() {
	}

	public static boolean isConnected() {
		return ClientPlayNetworking.canSend(ItemEditPayloads.PluginBridgePayload.TYPE);
	}

	public static void setListeners(Consumer<List<ServerTrackSummary>> onList, Consumer<SoundProject> onLoad) {
		listListener = onList;
		loadListener = onLoad;
	}

	public static boolean requestListTracks() {
		if (!isConnected()) return false;
		JsonObject req = new JsonObject();
		req.addProperty("action", "list_sound_tracks");
		ClientPlayNetworking.send(new ItemEditPayloads.PluginBridgePayload(req.toString()));
		return true;
	}

	public static boolean uploadTrack(SoundProject project) {
		if (!isConnected() || project == null) return false;
		JsonObject req = new JsonObject();
		req.addProperty("action", "save_sound_track");
		req.addProperty("track_json", SoundProjectStorage.toJson(project));
		ClientPlayNetworking.send(new ItemEditPayloads.PluginBridgePayload(req.toString()));
		return true;
	}

	public static boolean requestLoadTrack(String idOrName) {
		if (!isConnected() || idOrName == null || idOrName.isBlank()) return false;
		JsonObject req = new JsonObject();
		req.addProperty("action", "get_sound_track");
		req.addProperty("track", idOrName);
		ClientPlayNetworking.send(new ItemEditPayloads.PluginBridgePayload(req.toString()));
		return true;
	}

	public static boolean deleteServerTrack(String idOrName) {
		if (!isConnected() || idOrName == null || idOrName.isBlank()) return false;
		JsonObject req = new JsonObject();
		req.addProperty("action", "delete_sound_track");
		req.addProperty("track", idOrName);
		ClientPlayNetworking.send(new ItemEditPayloads.PluginBridgePayload(req.toString()));
		return true;
	}

	/**
	 * Handles incoming sound-related JSON messages from {@code mopoessentials:plugin_bridge}.
	 * Returns {@code true} if the message was consumed as a sound studio event.
	 */
	public static boolean handleBridgeMessage(JsonObject obj) {
		if (!obj.has("action")) return false;
		String action = obj.get("action").getAsString();
		switch (action) {
			case "play_sound_track" -> {
				if (obj.has("track_json")) {
					SoundProject proj = SoundProjectStorage.fromJson(obj.get("track_json").getAsString());
					float vol = obj.has("volume_scale") ? obj.get("volume_scale").getAsFloat() : 1.0f;
					float pitch = obj.has("pitch_scale") ? obj.get("pitch_scale").getAsFloat() : 1.0f;
					if (proj != null) {
						SoundStudioAudioEngine.playRemoteTrack(proj, vol, pitch);
					}
				}
				return true;
			}
			case "sound_tracks_list" -> {
				List<ServerTrackSummary> list = new ArrayList<>();
				if (obj.has("tracks") && obj.get("tracks").isJsonArray()) {
					JsonArray arr = obj.getAsJsonArray("tracks");
					for (JsonElement el : arr) {
						if (!el.isJsonObject()) continue;
						JsonObject t = el.getAsJsonObject();
						list.add(new ServerTrackSummary(
								t.has("id") ? t.get("id").getAsString() : "",
								t.has("name") ? t.get("name").getAsString() : "Track",
								t.has("clips") ? t.get("clips").getAsInt() : 0,
								t.has("duration") ? t.get("duration").getAsDouble() : 0.0
						));
					}
				}
				if (listListener != null) {
					listListener.accept(list);
				}
				return true;
			}
			case "sound_track_data" -> {
				if (obj.has("track_json")) {
					SoundProject proj = SoundProjectStorage.fromJson(obj.get("track_json").getAsString());
					if (proj != null && loadListener != null) {
						loadListener.accept(proj);
					}
				} else if (obj.has("message")) {
					ItemSyncService.onRemoteStatus(obj.get("message").getAsString());
				}
				return true;
			}
			default -> {
				return false;
			}
		}
	}
}
