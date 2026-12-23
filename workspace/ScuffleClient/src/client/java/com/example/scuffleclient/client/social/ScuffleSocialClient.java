package com.example.scuffleclient.client.social;

import com.example.scuffleclient.client.config.ScuffleConfig;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public class ScuffleSocialClient {
	private static final Gson GSON = new Gson();
	private static final ScuffleSocialClient INSTANCE = new ScuffleSocialClient();

	public record FriendEntry(String username, String status, String currentInstance) {}
	public record RequestEntry(String from, long timestamp) {}
	public record DirectMessage(String id, String from, String to, String text, long timestamp) {}

	private final List<FriendEntry> friends = new CopyOnWriteArrayList<>();
	private final List<RequestEntry> incomingRequests = new CopyOnWriteArrayList<>();
	private final Map<String, List<DirectMessage>> messagesByPeer = new ConcurrentHashMap<>();
	private final StringBuilder frameBuffer = new StringBuilder();

	private volatile WebSocket webSocket;
	private volatile boolean connected;
	private volatile String statusNotice = "Disconnected";

	public static ScuffleSocialClient get() {
		return INSTANCE;
	}

	public boolean isConnected() {
		return connected;
	}

	public String getStatusNotice() {
		return statusNotice;
	}

	public List<FriendEntry> getFriends() {
		return friends;
	}

	public List<RequestEntry> getIncomingRequests() {
		return incomingRequests;
	}

	public List<DirectMessage> getMessages(String peer) {
		return messagesByPeer.getOrDefault(peer, List.of());
	}

	public int getOnlineFriendsCount() {
		int count = 0;
		for (FriendEntry f : friends) {
			if (!"offline".equalsIgnoreCase(f.status())) {
				count++;
			}
		}
		return count;
	}

	public String getActiveUsername() {
		ScuffleConfig cfg = ScuffleConfig.get();
		if (cfg.accountUsername != null && !cfg.accountUsername.isBlank()) {
			return cfg.accountUsername;
		}
		return Minecraft.getInstance().getUser().getName();
	}

	public void connect() {
		disconnect();
		ScuffleConfig cfg = ScuffleConfig.get();
		String url = (cfg.backendUrl == null || cfg.backendUrl.isBlank())
			? "ws://localhost:4040"
			: cfg.backendUrl;

		statusNotice = "Connecting...";
		try {
			HttpClient client = HttpClient.newHttpClient();
			client.newWebSocketBuilder()
				.buildAsync(URI.create(url), new WebSocket.Listener() {
					@Override
					public void onOpen(WebSocket ws) {
						webSocket = ws;
						connected = true;
						statusNotice = "Connected";
						JsonObject auth = new JsonObject();
						auth.addProperty("type", "auth");
						auth.addProperty("username", getActiveUsername());
						String uuid = (cfg.accountUuid != null && !cfg.accountUuid.isBlank())
							? cfg.accountUuid
							: Minecraft.getInstance().getUser().getProfileId().toString();
						auth.addProperty("uuid", uuid);
						auth.addProperty("client", "ingame");
						auth.addProperty("instanceName", cfg.instanceName);
						sendJson(auth);
						ws.request(1);
					}

					@Override
					public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
						frameBuffer.append(data);
						if (last) {
							String full = frameBuffer.toString();
							frameBuffer.setLength(0);
							handleMessage(full);
						}
						ws.request(1);
						return CompletableFuture.completedFuture(null);
					}

					@Override
					public CompletionStage<?> onClose(WebSocket ws, int statusCode, String reason) {
						connected = false;
						webSocket = null;
						statusNotice = "Disconnected";
						return CompletableFuture.completedFuture(null);
					}

					@Override
					public void onError(WebSocket ws, Throwable error) {
						connected = false;
						webSocket = null;
						statusNotice = "Offline (" + error.getClass().getSimpleName() + ")";
					}
				});
		} catch (Exception e) {
			connected = false;
			statusNotice = "Invalid server URL";
		}
	}

	public void disconnect() {
		WebSocket ws = webSocket;
		webSocket = null;
		connected = false;
		if (ws != null) {
			try {
				ws.sendClose(WebSocket.NORMAL_CLOSURE, "bye");
			} catch (Exception ignored) {
			}
		}
	}

	public void sendFriendRequest(String targetUsername) {
		JsonObject obj = new JsonObject();
		obj.addProperty("type", "friend_request");
		obj.addProperty("targetUsername", targetUsername);
		sendJson(obj);
	}

	public void acceptFriendRequest(String fromUsername) {
		JsonObject obj = new JsonObject();
		obj.addProperty("type", "friend_accept");
		obj.addProperty("fromUsername", fromUsername);
		sendJson(obj);
	}

	public void fetchHistory(String withUser) {
		JsonObject obj = new JsonObject();
		obj.addProperty("type", "get_history");
		obj.addProperty("withUser", withUser);
		sendJson(obj);
	}

	public void sendDirectMessage(String to, String text) {
		JsonObject obj = new JsonObject();
		obj.addProperty("type", "dm");
		obj.addProperty("to", to);
		obj.addProperty("text", text);
		sendJson(obj);
	}

	private void sendJson(JsonObject obj) {
		WebSocket ws = webSocket;
		if (ws != null && connected) {
			ws.sendText(GSON.toJson(obj), true);
		}
	}

	private void handleMessage(String raw) {
		try {
			JsonObject obj = GSON.fromJson(raw, JsonObject.class);
			if (obj == null || !obj.has("type")) return;
			String type = obj.get("type").getAsString();

			switch (type) {
				case "friends_sync" -> {
					friends.clear();
					JsonArray arr = obj.getAsJsonArray("friends");
					if (arr != null) {
						for (JsonElement el : arr) {
							JsonObject f = el.getAsJsonObject();
							friends.add(new FriendEntry(
								f.get("username").getAsString(),
								f.get("status").getAsString(),
								f.has("currentInstance") && !f.get("currentInstance").isJsonNull()
									? f.get("currentInstance").getAsString()
									: ""
							));
						}
					}
					incomingRequests.clear();
					JsonArray reqs = obj.getAsJsonArray("requests");
					if (reqs != null) {
						for (JsonElement el : reqs) {
							JsonObject r = el.getAsJsonObject();
							incomingRequests.add(new RequestEntry(
								r.get("from").getAsString(),
								r.get("timestamp").getAsLong()
							));
						}
					}
				}
				case "history" -> {
					String withUser = obj.get("withUser").getAsString();
					List<DirectMessage> list = new CopyOnWriteArrayList<>();
					JsonArray arr = obj.getAsJsonArray("messages");
					if (arr != null) {
						for (JsonElement el : arr) {
							list.add(parseDm(el.getAsJsonObject()));
						}
					}
					messagesByPeer.put(withUser, list);
				}
				case "dm" -> {
					DirectMessage dm = parseDm(obj.getAsJsonObject("message"));
					String me = getActiveUsername();
					String peer = dm.from().equalsIgnoreCase(me) ? dm.to() : dm.from();
					messagesByPeer.computeIfAbsent(peer, k -> new CopyOnWriteArrayList<>()).add(dm);
				}
				case "error" -> statusNotice = obj.get("message").getAsString();
				default -> {}
			}
		} catch (Exception ignored) {
		}
	}

	private static DirectMessage parseDm(JsonObject m) {
		return new DirectMessage(
			m.get("id").getAsString(),
			m.get("from").getAsString(),
			m.get("to").getAsString(),
			m.get("text").getAsString(),
			m.get("timestamp").getAsLong()
		);
	}
}
