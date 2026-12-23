package com.mopo.fabriclib.client.head;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.properties.Property;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class HeadSkinUploadService {
	public record LoadSkinResult(boolean success, String message, byte[] pngBytes) {
	}

	public record MintResult(boolean success, String message, HeadDatabaseService.HeadEntry entry) {
	}

	private static final HttpClient HTTP = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(10))
			.followRedirects(HttpClient.Redirect.NORMAL)
			.build();

	private HeadSkinUploadService() {
	}

	public static CompletableFuture<LoadSkinResult> fetchPngFromStackOrEntry(ItemStack stack, HeadDatabaseService.HeadEntry entry) {
		return CompletableFuture.supplyAsync(() -> {
			try {
				String skinUrl = null;
				String playerName = null;
				UUID playerUuid = null;
				if (entry != null) {
					skinUrl = extractSkinUrlFromBase64(entry.resolvedBase64());
					if (skinUrl == null && entry.textureHash != null && !entry.textureHash.isBlank()) {
						String h = entry.textureHash.trim();
						skinUrl = h.startsWith("http") ? h : "https://textures.minecraft.net/texture/" + h;
					}
					playerName = entry.playerName;
				}
				if (skinUrl == null) {
					skinUrl = extractSkinUrlFromStack(stack);
				}
				if (skinUrl == null && stack != null && !stack.isEmpty()) {
					ResolvableProfile prof = stack.get(DataComponents.PROFILE);
					if (prof != null) {
						if (playerName == null || playerName.isBlank()) {
							playerName = prof.name().orElse(prof.partialProfile().name());
						}
						playerUuid = prof.partialProfile().id();
					}
				}
				if (skinUrl == null && playerName != null && !playerName.isBlank()) {
					var mojang = HeadDatabaseService.lookupMojangPlayer(playerName).join();
					if (mojang.success() && !mojang.entries().isEmpty()) {
						skinUrl = extractSkinUrlFromBase64(mojang.entries().getFirst().resolvedBase64());
					}
				}
				if (skinUrl == null && playerUuid != null) {
					skinUrl = fetchSkinUrlByUuid(playerUuid);
				}
				if (skinUrl == null || skinUrl.isBlank()) {
					return new LoadSkinResult(false, "No downloadable skin texture found on this head.", null);
				}

				String secureUrl = skinUrl.startsWith("http://")
						? "https://" + skinUrl.substring("http://".length())
						: skinUrl;

				HttpRequest req = HttpRequest.newBuilder()
						.uri(URI.create(secureUrl))
						.timeout(Duration.ofSeconds(10))
						.header("User-Agent", "MopoFabricLib/1.0")
						.GET()
						.build();
				HttpResponse<byte[]> res = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
				if (res.statusCode() != 200 || res.body() == null || res.body().length == 0) {
					return new LoadSkinResult(false, "Failed to download skin PNG (HTTP " + res.statusCode() + ").", null);
				}
				return new LoadSkinResult(true, "Loaded head skin texture.", res.body());
			} catch (Exception e) {
				return new LoadSkinResult(false, "Could not load head texture: " + e.getMessage(), null);
			}
		});
	}

	private static String fetchSkinUrlByUuid(UUID uuid) {
		try {
			String compact = uuid.toString().replace("-", "");
			HttpRequest req = HttpRequest.newBuilder()
					.uri(URI.create("https://sessionserver.mojang.com/session/minecraft/profiles/" + compact))
					.timeout(Duration.ofSeconds(8))
					.header("User-Agent", "MopoFabricLib/1.0")
					.GET()
					.build();
			HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
			if (res.statusCode() != 200) return null;
			JsonObject obj = JsonParser.parseString(res.body()).getAsJsonObject();
			if (obj.has("properties")) {
				for (var el : obj.getAsJsonArray("properties")) {
					JsonObject prop = el.getAsJsonObject();
					if ("textures".equals(prop.get("name").getAsString()) && prop.has("value")) {
						String url = extractSkinUrlFromBase64(prop.get("value").getAsString());
						if (url != null) return url;
					}
				}
			}
		} catch (Exception ignored) {
		}
		return null;
	}

	public static CompletableFuture<LoadSkinResult> fetchPngForUsername(String username) {
		if (username == null || username.isBlank()) {
			return CompletableFuture.completedFuture(new LoadSkinResult(false, "No player username available.", null));
		}
		return HeadDatabaseService.lookupMojangPlayer(username).thenCompose(res -> {
			if (!res.success() || res.entries().isEmpty()) {
				return CompletableFuture.completedFuture(new LoadSkinResult(false, res.message(), null));
			}
			return fetchPngFromStackOrEntry(ItemStack.EMPTY, res.entries().getFirst());
		});
	}

	public static CompletableFuture<MintResult> uploadToMineSkin(byte[] pngBytes, String skinName, String apiKey) {
		return CompletableFuture.supplyAsync(() -> {
			String cleanKey = apiKey == null ? "" : apiKey.trim();
			if (cleanKey.isEmpty()) {
				return new MintResult(false, "Enter a free MineSkin API key from account.mineskin.org/keys (or use Export PNG).", null);
			}
			String safeName = (skinName == null || skinName.isBlank()) ? "Custom Head" : skinName.trim();
			try {
				String boundary = "----MopoBoundary" + UUID.randomUUID().toString().replace("-", "");
				ByteArrayOutputStream body = new ByteArrayOutputStream();
				writeFormField(body, boundary, "name", safeName);
				writeFormField(body, boundary, "visibility", "public");
				writeFormField(body, boundary, "variant", "classic");
				writeFileField(body, boundary, "file", "head.png", pngBytes);
				body.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

				HttpRequest req = HttpRequest.newBuilder()
						.uri(URI.create("https://api.mineskin.org/v2/queue"))
						.timeout(Duration.ofSeconds(20))
						.header("Authorization", "Bearer " + cleanKey)
						.header("User-Agent", "MopoFabricLib/1.0")
						.header("MineSkin-User-Agent", "MopoFabricLib/1.0")
						.header("Content-Type", "multipart/form-data; boundary=" + boundary)
						.POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
						.build();

				HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
				if (res.statusCode() < 200 || res.statusCode() >= 300) {
					return new MintResult(false, "MineSkin rejected upload (HTTP " + res.statusCode() + "). Check API key.", null);
				}

				JsonObject json = JsonParser.parseString(res.body()).getAsJsonObject();
				MintResult immediate = tryExtractMint(json, safeName);
				if (immediate != null) {
					return immediate;
				}

				String jobId = extractJobId(json);
				if (jobId == null || jobId.isBlank()) {
					return new MintResult(false, "Unexpected MineSkin response (no skin or job id).", null);
				}

				for (int attempt = 0; attempt < 15; attempt++) {
					Thread.sleep(1000L);
					HttpRequest pollReq = HttpRequest.newBuilder()
							.uri(URI.create("https://api.mineskin.org/v2/queue/" + jobId))
							.timeout(Duration.ofSeconds(10))
							.header("Authorization", "Bearer " + cleanKey)
							.header("User-Agent", "MopoFabricLib/1.0")
							.header("MineSkin-User-Agent", "MopoFabricLib/1.0")
							.GET()
							.build();
					HttpResponse<String> pollRes = HTTP.send(pollReq, HttpResponse.BodyHandlers.ofString());
					if (pollRes.statusCode() >= 200 && pollRes.statusCode() < 300) {
						JsonObject pollJson = JsonParser.parseString(pollRes.body()).getAsJsonObject();
						MintResult done = tryExtractMint(pollJson, safeName);
						if (done != null) {
							return done;
						}
						if (pollJson.has("job") && pollJson.get("job").isJsonObject()) {
							JsonObject jobObj = pollJson.getAsJsonObject("job");
							if (jobObj.has("status") && "failed".equalsIgnoreCase(jobObj.get("status").getAsString())) {
								return new MintResult(false, "MineSkin skin generation job failed.", null);
							}
						}
					}
				}
				return new MintResult(false, "Timed out waiting for MineSkin job " + jobId + ".", null);
			} catch (Exception e) {
				return new MintResult(false, "MineSkin upload error: " + e.getMessage(), null);
			}
		});
	}

	private static String extractJobId(JsonObject root) {
		if (root.has("job") && root.get("job").isJsonObject()) {
			JsonObject j = root.getAsJsonObject("job");
			if (j.has("id") && !j.get("id").isJsonNull()) return j.get("id").getAsString();
		}
		if (root.has("id") && !root.get("id").isJsonNull()) return root.get("id").getAsString();
		return null;
	}

	private static MintResult tryExtractMint(JsonObject root, String name) {
		JsonObject skinObj = root.has("skin") && root.get("skin").isJsonObject()
				? root.getAsJsonObject("skin")
				: root;
		if (!skinObj.has("texture") || !skinObj.get("texture").isJsonObject()) {
			return null;
		}
		JsonObject tex = skinObj.getAsJsonObject("texture");
		if (!tex.has("data") || !tex.get("data").isJsonObject()) {
			return null;
		}
		JsonObject data = tex.getAsJsonObject("data");
		String value = data.has("value") && !data.get("value").isJsonNull() ? data.get("value").getAsString() : "";
		String sig = data.has("signature") && !data.get("signature").isJsonNull() ? data.get("signature").getAsString() : "";
		if (value.isBlank()) {
			return null;
		}
		HeadDatabaseService.HeadEntry entry = new HeadDatabaseService.HeadEntry(
				UUID.randomUUID().toString(),
				name,
				"Custom",
				"custom pixel skin",
				value,
				sig,
				"",
				false
		);
		return new MintResult(true, "Minted signed Player Head \"" + name + "\"!", entry);
	}

	private static String extractSkinUrlFromStack(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return null;
		ResolvableProfile prof = stack.get(DataComponents.PROFILE);
		if (prof == null) return null;
		for (Property prop : prof.partialProfile().properties().get("textures")) {
			if (prop.value() != null && !prop.value().isBlank()) {
				String url = extractSkinUrlFromBase64(prop.value());
				if (url != null) return url;
			}
		}
		return null;
	}

	private static String extractSkinUrlFromBase64(String base64) {
		if (base64 == null || base64.isBlank()) return null;
		try {
			String decoded = new String(Base64.getDecoder().decode(base64.trim()), StandardCharsets.UTF_8);
			JsonObject obj = JsonParser.parseString(decoded).getAsJsonObject();
			if (obj.has("textures") && obj.get("textures").isJsonObject()) {
				JsonObject textures = obj.getAsJsonObject("textures");
				if (textures.has("SKIN") && textures.get("SKIN").isJsonObject()) {
					JsonObject skin = textures.getAsJsonObject("SKIN");
					if (skin.has("url") && !skin.get("url").isJsonNull()) {
						return skin.get("url").getAsString();
					}
				}
			}
		} catch (Exception ignored) {
		}
		return null;
	}

	private static void writeFormField(ByteArrayOutputStream out, String boundary, String name, String value) throws Exception {
		out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
		out.write(("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
		out.write((value + "\r\n").getBytes(StandardCharsets.UTF_8));
	}

	private static void writeFileField(ByteArrayOutputStream out, String boundary, String name, String filename, byte[] bytes) throws Exception {
		out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
		out.write(("Content-Disposition: form-data; name=\"" + name + "\"; filename=\"" + filename + "\"\r\n").getBytes(StandardCharsets.UTF_8));
		out.write("Content-Type: image/png\r\n\r\n".getBytes(StandardCharsets.UTF_8));
		out.write(bytes);
		out.write("\r\n".getBytes(StandardCharsets.UTF_8));
	}
}
