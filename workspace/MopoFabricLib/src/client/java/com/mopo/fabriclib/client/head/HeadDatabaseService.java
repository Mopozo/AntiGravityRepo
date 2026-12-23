package com.mopo.fabriclib.client.head;

import com.mopo.fabriclib.MopoFabricLib;
import com.google.common.collect.ImmutableMultimap;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class HeadDatabaseService {
	public static final List<String> HEADDB_CATEGORIES = List.of(
			"All",
			"Saved",
			"Decoration",
			"Humans",
			"Humanoid",
			"Monsters",
			"Animals",
			"Blocks",
			"Food & Drinks",
			"Plants",
			"Miscellaneous",
			"Alphabet"
	);

	private static final String HEADDB_JSON_URL = "https://raw.githubusercontent.com/TheSilentPro/heads/main/heads.json";
	private static final long CACHE_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L;
	private static final int MAX_RESULTS = 120;

	public static class HeadEntry {
		public String id;
		public String name;
		public String category;
		public String tags = "";
		public String textureHash = "";
		public String base64 = "";
		public String signature = "";
		public String playerName = "";
		public boolean saved;

		public HeadEntry() {
		}

		public HeadEntry(String id, String name, String category, String tags, String base64, String signature, String playerName, boolean saved) {
			this.id = id;
			this.name = name;
			this.category = category;
			this.tags = tags;
			this.base64 = base64;
			this.signature = signature;
			this.playerName = playerName;
			this.saved = saved;
		}

		public String resolvedBase64() {
			if (base64 != null && !base64.isBlank()) {
				return base64.trim();
			}
			if (textureHash != null && !textureHash.isBlank()) {
				String hash = textureHash.trim();
				if (hash.startsWith("eyJ")) {
					base64 = hash;
					return base64;
				}
				String url = hash.startsWith("http") ? hash : "https://textures.minecraft.net/texture/" + hash;
				String json = "{\"textures\":{\"SKIN\":{\"url\":\"" + url + "\"}}}";
				base64 = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
				return base64;
			}
			return "";
		}
	}

	public record SearchResult(boolean success, String message, List<HeadEntry> entries) {
	}

	private record IndexedHead(
			HeadEntry entry,
			String nameLower,
			String catLower,
			String tagsLower
	) {
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Type SAVED_LIST_TYPE = new TypeToken<List<HeadEntry>>() {}.getType();
	private static Path configDir = FabricLoader.getInstance()
			.getConfigDir()
			.resolve("mopofabriclib");
	private static Path savedPath = configDir.resolve("custom-heads.json");
	private static Path cachePath = configDir.resolve("headdb-cache.json");

	public static synchronized void setDataDir(Path dir) {
		if (dir != null) {
			configDir = dir;
			savedPath = dir.resolve("custom-heads.json");
			cachePath = dir.resolve("headdb-cache.json");
			savedHeads = null;
			remoteCatalog = null;
			loadingFuture = null;
		}
	}

	private static final HttpClient HTTP = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(10))
			.followRedirects(HttpClient.Redirect.NORMAL)
			.build();

	private static volatile List<IndexedHead> remoteCatalog = null;
	private static volatile CompletableFuture<Boolean> loadingFuture = null;
	private static List<HeadEntry> savedHeads = null;

	private static final List<HeadEntry> BUILTIN_STARTER_HEADS = List.of(
			new HeadEntry("starter_creeper", "Creeper (MHF)", "Monsters", "mob creeper green", "", "", "MHF_Creeper", false),
			new HeadEntry("starter_enderman", "Enderman (MHF)", "Monsters", "mob enderman end", "", "", "MHF_Enderman", false),
			new HeadEntry("starter_blaze", "Blaze (MHF)", "Monsters", "mob blaze fire nether", "", "", "MHF_Blaze", false),
			new HeadEntry("starter_golem", "Iron Golem (MHF)", "Monsters", "mob golem iron", "", "", "MHF_Golem", false),
			new HeadEntry("starter_skeleton", "Skeleton (MHF)", "Monsters", "mob skull skeleton", "", "", "MHF_Skeleton", false),
			new HeadEntry("starter_zombie", "Zombie (MHF)", "Monsters", "mob zombie undead", "", "", "MHF_Zombie", false),
			new HeadEntry("starter_chest", "Chest (MHF)", "Blocks", "block chest storage", "", "", "MHF_Chest", false),
			new HeadEntry("starter_tnt", "TNT (MHF)", "Blocks", "block tnt explosive red", "", "", "MHF_TNT", false),
			new HeadEntry("starter_melon", "Melon (MHF)", "Food & Drinks", "food melon green", "", "", "MHF_Melon", false),
			new HeadEntry("starter_herobrine", "Herobrine", "Humans", "classic player white eyes", "", "", "MHF_Herobrine", false),
			new HeadEntry("starter_notch", "Notch", "Humans", "classic player creator", "", "", "Notch", false)
	);

	private HeadDatabaseService() {
	}

	public static boolean isCatalogLoaded() {
		return remoteCatalog != null && !remoteCatalog.isEmpty();
	}

	public static int getCatalogSize() {
		return remoteCatalog == null ? 0 : remoteCatalog.size();
	}

	public static synchronized List<HeadEntry> getSavedHeads() {
		if (savedHeads == null) {
			loadSavedHeads();
		}
		return new ArrayList<>(savedHeads);
	}

	public static List<HeadEntry> getStarterHeads() {
		return BUILTIN_STARTER_HEADS;
	}

	private static synchronized void loadSavedHeads() {
		savedHeads = new ArrayList<>();
		if (!Files.exists(savedPath)) {
			return;
		}
		try {
			List<HeadEntry> loaded = GSON.fromJson(Files.readString(savedPath), SAVED_LIST_TYPE);
			if (loaded != null) {
				for (HeadEntry h : loaded) {
					if (h != null && h.name != null) {
						h.saved = true;
						if (h.id == null || h.id.isBlank()) h.id = UUID.randomUUID().toString().substring(0, 8);
						savedHeads.add(h);
					}
				}
			}
		} catch (Exception e) {
			MopoFabricLib.LOGGER.warn("Failed to load custom-heads.json", e);
		}
	}

	private static synchronized void writeSavedHeads() {
		try {
			Files.createDirectories(savedPath.getParent());
			Files.writeString(savedPath, GSON.toJson(savedHeads, SAVED_LIST_TYPE));
		} catch (IOException e) {
			MopoFabricLib.LOGGER.warn("Failed to save custom-heads.json", e);
		}
	}

	public static synchronized HeadEntry saveHead(HeadEntry entry) {
		if (savedHeads == null) {
			loadSavedHeads();
		}
		String b64 = entry.resolvedBase64();
		HeadEntry copy = new HeadEntry(
				UUID.randomUUID().toString().substring(0, 8),
				entry.name == null || entry.name.isBlank() ? "Custom Head" : entry.name.trim(),
				entry.category == null || entry.category.isBlank() ? "Saved" : entry.category.trim(),
				entry.tags == null ? "" : entry.tags,
				b64,
				entry.signature == null ? "" : entry.signature.trim(),
				entry.playerName == null ? "" : entry.playerName.trim(),
				true
		);
		copy.textureHash = entry.textureHash == null ? "" : entry.textureHash;
		savedHeads.removeIf(h -> h.name.equalsIgnoreCase(copy.name)
				&& h.resolvedBase64().equals(copy.resolvedBase64())
				&& h.playerName.equalsIgnoreCase(copy.playerName));
		savedHeads.add(0, copy);
		writeSavedHeads();
		return copy;
	}

	public static synchronized boolean deleteSavedHead(String id) {
		if (savedHeads == null) {
			loadSavedHeads();
		}
		boolean removed = savedHeads.removeIf(h -> id != null && id.equals(h.id));
		if (removed) {
			writeSavedHeads();
		}
		return removed;
	}

	public static ItemStack createHeadStack(HeadEntry entry) {
		if (entry == null) {
			return new ItemStack(Items.PLAYER_HEAD);
		}
		ItemStack stack = new ItemStack(Items.PLAYER_HEAD);
		String b64 = entry.resolvedBase64();
		if (!b64.isBlank()) {
			UUID uuid = tryParseUuid(entry.id);
			if (uuid == null) {
				uuid = UUID.nameUUIDFromBytes(b64.getBytes(StandardCharsets.UTF_8));
			}
			ImmutableMultimap.Builder<String, Property> props = ImmutableMultimap.builder();
			if (entry.signature != null && !entry.signature.isBlank()) {
				props.put("textures", new Property("textures", b64, entry.signature.trim()));
			} else {
				props.put("textures", new Property("textures", b64));
			}
			String safeProfileName = sanitizeProfileName(entry.playerName != null && !entry.playerName.isBlank() ? entry.playerName : entry.name);
			GameProfile profile = new GameProfile(uuid, safeProfileName, new PropertyMap(props.build()));
			stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(profile));
		} else if (entry.playerName != null && !entry.playerName.isBlank()) {
			stack.set(DataComponents.PROFILE, ResolvableProfile.createUnresolved(entry.playerName.trim()));
		}

		if (entry.name != null && !entry.name.isBlank()) {
			stack.set(DataComponents.CUSTOM_NAME, Component.literal(entry.name.trim()).withStyle(s -> s.withItalic(false)));
		}
		return stack;
	}

	public static HeadEntry fromManualInput(String displayName, String rawInput) {
		String input = rawInput == null ? "" : rawInput.trim();
		if (input.isEmpty()) {
			return null;
		}
		if (input.startsWith("http://") || input.startsWith("https://")) {
			JsonObject skin = new JsonObject();
			skin.addProperty("url", input);
			JsonObject textures = new JsonObject();
			textures.add("SKIN", skin);
			JsonObject root = new JsonObject();
			root.add("textures", textures);
			String b64 = Base64.getEncoder().encodeToString(root.toString().getBytes(StandardCharsets.UTF_8));
			String label = (displayName == null || displayName.isBlank()) ? "URL Head" : displayName.trim();
			return new HeadEntry(UUID.randomUUID().toString().substring(0, 8), label, "Custom", "url", b64, "", "", false);
		}
		if (input.length() > 32 && isLikelyBase64(input)) {
			String label = (displayName == null || displayName.isBlank()) ? "Custom Texture Head" : displayName.trim();
			return new HeadEntry(UUID.randomUUID().toString().substring(0, 8), label, "Custom", "base64", input, "", "", false);
		}
		if (input.matches("[0-9a-fA-F]{40,}")) {
			return fromManualInput(displayName, "https://textures.minecraft.net/texture/" + input);
		}
		String label = (displayName == null || displayName.isBlank()) ? input + "'s Head" : displayName.trim();
		return new HeadEntry(UUID.randomUUID().toString().substring(0, 8), label, "Player", "username", "", "", input, false);
	}

	/**
	 * Ensures the full HeadDB catalog is loaded from disk cache or downloaded asynchronously.
	 */
	public static CompletableFuture<Boolean> ensureCatalogLoaded(boolean forceRefresh) {
		if (!forceRefresh && isCatalogLoaded()) {
			return CompletableFuture.completedFuture(true);
		}
		CompletableFuture<Boolean> cur = loadingFuture;
		if (!forceRefresh && cur != null && !cur.isDone()) {
			return cur;
		}

		CompletableFuture<Boolean> next = CompletableFuture.supplyAsync(() -> {
			try {
				if (!forceRefresh && Files.exists(cachePath)) {
					long age = System.currentTimeMillis() - Files.getLastModifiedTime(cachePath).toMillis();
					if (age < CACHE_MAX_AGE_MS && Files.size(cachePath) > 10_000) {
						List<IndexedHead> cached = parseCatalogFile(cachePath);
						if (!cached.isEmpty()) {
							remoteCatalog = cached;
							return true;
						}
					}
				}

				Files.createDirectories(configDir);
				HttpRequest req = HttpRequest.newBuilder()
						.uri(URI.create(HEADDB_JSON_URL))
						.timeout(Duration.ofSeconds(25))
						.header("User-Agent", "MopoFabricLib/1.0")
						.GET()
						.build();
				Path tmp = configDir.resolve("headdb-cache.json.tmp");
				HttpResponse<Path> res = HTTP.send(req, HttpResponse.BodyHandlers.ofFile(tmp));
				if (res.statusCode() == 200 && Files.exists(tmp) && Files.size(tmp) > 10_000) {
					List<IndexedHead> downloaded = parseCatalogFile(tmp);
					if (!downloaded.isEmpty()) {
						Files.move(tmp, cachePath, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
						remoteCatalog = downloaded;
						return true;
					}
				}
				Files.deleteIfExists(tmp);
				// Fallback to stale cache if offline
				if (Files.exists(cachePath)) {
					List<IndexedHead> stale = parseCatalogFile(cachePath);
					if (!stale.isEmpty()) {
						remoteCatalog = stale;
						return true;
					}
				}
			} catch (Exception e) {
				MopoFabricLib.LOGGER.warn("Failed to load HeadDB catalog", e);
				try {
					if (Files.exists(cachePath)) {
						List<IndexedHead> stale = parseCatalogFile(cachePath);
						if (!stale.isEmpty()) {
							remoteCatalog = stale;
							return true;
						}
					}
				} catch (Exception ignored) {
				}
			}
			return false;
		});
		loadingFuture = next;
		return next;
	}

	private static List<IndexedHead> parseCatalogFile(Path jsonPath) throws IOException {
		List<IndexedHead> list = new ArrayList<>(40_000);
		try (BufferedReader br = Files.newBufferedReader(jsonPath, StandardCharsets.UTF_8);
		     JsonReader reader = new JsonReader(br)) {
			if (reader.peek() != JsonToken.BEGIN_ARRAY) {
				return list;
			}
			reader.beginArray();
			while (reader.hasNext()) {
				reader.beginObject();
				String id = "";
				String name = "Head";
				String texture = "";
				String category = "Miscellaneous";
				StringBuilder tags = new StringBuilder();
				while (reader.hasNext()) {
					String key = reader.nextName();
					switch (key) {
						case "id" -> {
							if (reader.peek() == JsonToken.NUMBER) id = Long.toString(reader.nextLong());
							else if (reader.peek() == JsonToken.STRING) id = reader.nextString();
							else reader.skipValue();
						}
						case "name" -> name = reader.peek() == JsonToken.STRING ? reader.nextString() : "Head";
						case "texture" -> texture = reader.peek() == JsonToken.STRING ? reader.nextString() : "";
						case "category" -> category = reader.peek() == JsonToken.STRING ? reader.nextString() : "Miscellaneous";
						case "tags" -> {
							if (reader.peek() == JsonToken.BEGIN_ARRAY) {
								reader.beginArray();
								while (reader.hasNext()) {
									if (reader.peek() == JsonToken.STRING) {
										if (!tags.isEmpty()) tags.append(' ');
										tags.append(reader.nextString());
									} else {
										reader.skipValue();
									}
								}
								reader.endArray();
							} else if (reader.peek() == JsonToken.STRING) {
								tags.append(reader.nextString());
							} else {
								reader.skipValue();
							}
						}
						default -> reader.skipValue();
					}
				}
				reader.endObject();

				if (!texture.isBlank()) {
					HeadEntry entry = new HeadEntry(
							"hdb_" + (id.isBlank() ? Integer.toHexString(texture.hashCode()) : id),
							name,
							category,
							tags.toString(),
							"",
							"",
							"",
							false
					);
					entry.textureHash = texture;
					list.add(new IndexedHead(
							entry,
							name.toLowerCase(Locale.ROOT),
							category.toLowerCase(Locale.ROOT),
							tags.toString().toLowerCase(Locale.ROOT)
					));
				}
			}
			reader.endArray();
		}
		return list;
	}

	/**
	 * Searches loaded HeadDB + Saved + Starter heads like /headdb search with relevance ranking.
	 */
	public static SearchResult searchCatalogSync(String categoryFilter, String rawQuery) {
		String cat = categoryFilter == null ? "All" : categoryFilter.trim();
		String catLower = cat.toLowerCase(Locale.ROOT);
		String q = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
		String[] tokens = q.isEmpty() ? new String[0] : q.split("\\s+");

		record Scored(HeadEntry entry, int score) {}
		List<Scored> matches = new ArrayList<>();
		Set<String> seenKeys = new LinkedHashSet<>();

		// 1. Always include matching Saved heads first if All or Saved
		if (cat.equalsIgnoreCase("All") || cat.equalsIgnoreCase("Saved")) {
			for (HeadEntry h : getSavedHeads()) {
				int score = scoreMatch(h.name.toLowerCase(Locale.ROOT), h.category.toLowerCase(Locale.ROOT),
						(h.tags + " " + h.playerName).toLowerCase(Locale.ROOT), q, tokens);
				if (score > 0) {
					seenKeys.add(dedupKey(h));
					matches.add(new Scored(h, score + 30)); // Slight boost for user's saved heads
				}
			}
		}

		// 2. Include starter heads if All or matching category
		if (!cat.equalsIgnoreCase("Saved")) {
			for (HeadEntry h : BUILTIN_STARTER_HEADS) {
				if (!cat.equalsIgnoreCase("All") && !h.category.equalsIgnoreCase(cat)) continue;
				int score = scoreMatch(h.name.toLowerCase(Locale.ROOT), h.category.toLowerCase(Locale.ROOT),
						(h.tags + " " + h.playerName).toLowerCase(Locale.ROOT), q, tokens);
				if (score > 0 && seenKeys.add(dedupKey(h))) {
					matches.add(new Scored(h, score));
				}
			}
		}

		// 3. Search full HeadDB catalog
		List<IndexedHead> catalog = remoteCatalog;
		if (catalog != null && !cat.equalsIgnoreCase("Saved")) {
			for (IndexedHead ih : catalog) {
				if (!cat.equalsIgnoreCase("All") && !ih.catLower().equals(catLower)) {
					continue;
				}
				int score = scoreMatch(ih.nameLower(), ih.catLower(), ih.tagsLower(), q, tokens);
				if (score > 0 && seenKeys.add(dedupKey(ih.entry()))) {
					matches.add(new Scored(ih.entry(), score));
					if (q.isEmpty() && matches.size() >= MAX_RESULTS) {
						break;
					}
				}
			}
		}

		if (!q.isEmpty()) {
			matches.sort(Comparator.<Scored>comparingInt(Scored::score).reversed()
					.thenComparing(s -> s.entry().name, String.CASE_INSENSITIVE_ORDER));
		}

		List<HeadEntry> out = new ArrayList<>(Math.min(MAX_RESULTS, matches.size()));
		for (int i = 0; i < Math.min(MAX_RESULTS, matches.size()); i++) {
			out.add(matches.get(i).entry());
		}

		String summary = matches.size() > MAX_RESULTS
				? "Showing top " + MAX_RESULTS + " of " + matches.size() + " matching heads"
				: "Found " + out.size() + " matching heads";
		return new SearchResult(true, summary, out);
	}

	private static int scoreMatch(String nameLower, String catLower, String tagsLower, String fullQuery, String[] tokens) {
		if (fullQuery.isEmpty() || tokens.length == 0) {
			return 1;
		}
		int score = 0;
		for (String tok : tokens) {
			boolean inName = nameLower.contains(tok);
			boolean inTags = tagsLower.contains(tok);
			boolean inCat = catLower.contains(tok);
			if (!inName && !inTags && !inCat) {
				return 0;
			}
			if (inName) score += 25;
			if (inTags) score += 12;
			if (inCat) score += 5;
		}
		if (nameLower.equals(fullQuery)) score += 120;
		else if (nameLower.startsWith(fullQuery)) score += 70;
		else if (nameLower.contains(" " + fullQuery)) score += 50;
		else if (nameLower.contains(fullQuery)) score += 35;
		return score;
	}

	private static String dedupKey(HeadEntry h) {
		if (h.textureHash != null && !h.textureHash.isBlank()) return "t:" + h.textureHash;
		if (h.base64 != null && !h.base64.isBlank()) return "b:" + h.base64;
		return "p:" + h.playerName + ":" + h.name;
	}

	public static CompletableFuture<SearchResult> lookupMojangPlayer(String username) {
		String clean = username == null ? "" : username.trim();
		if (clean.isEmpty() || clean.length() > 16) {
			return CompletableFuture.completedFuture(new SearchResult(false, "Enter a valid Minecraft username (1-16 chars).", List.of()));
		}
		return CompletableFuture.supplyAsync(() -> {
			try {
				String encoded = URLEncoder.encode(clean, StandardCharsets.UTF_8);
				HttpRequest profileReq = HttpRequest.newBuilder()
						.uri(URI.create("https://api.mojang.com/users/profiles/minecraft/" + encoded))
						.timeout(Duration.ofSeconds(8))
						.header("User-Agent", "MopoFabricLib/1.0")
						.GET()
						.build();
				HttpResponse<String> profileRes = HTTP.send(profileReq, HttpResponse.BodyHandlers.ofString());
				if (profileRes.statusCode() != 200) {
					return new SearchResult(false, "Mojang player not found (HTTP " + profileRes.statusCode() + ").", List.of());
				}
				JsonObject pJson = JsonParser.parseString(profileRes.body()).getAsJsonObject();
				String rawId = pJson.get("id").getAsString();
				String exactName = pJson.get("name").getAsString();
				String dashedUuid = rawId.replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5");

				HttpRequest sessionReq = HttpRequest.newBuilder()
						.uri(URI.create("https://sessionserver.mojang.com/session/minecraft/profiles/" + rawId + "?unsigned=false"))
						.timeout(Duration.ofSeconds(8))
						.header("User-Agent", "MopoFabricLib/1.0")
						.GET()
						.build();
				HttpResponse<String> sessionRes = HTTP.send(sessionReq, HttpResponse.BodyHandlers.ofString());
				if (sessionRes.statusCode() != 200) {
					return new SearchResult(false, "Mojang session lookup failed (HTTP " + sessionRes.statusCode() + ").", List.of());
				}
				JsonObject sJson = JsonParser.parseString(sessionRes.body()).getAsJsonObject();
				String value = "";
				String signature = "";
				if (sJson.has("properties")) {
					for (JsonElement el : sJson.getAsJsonArray("properties")) {
						JsonObject prop = el.getAsJsonObject();
						if ("textures".equals(prop.get("name").getAsString())) {
							value = prop.get("value").getAsString();
							signature = prop.has("signature") ? prop.get("signature").getAsString() : "";
							break;
						}
					}
				}
				HeadEntry entry = new HeadEntry(
						dashedUuid,
						exactName + "'s Head",
						"Player",
						"player " + exactName.toLowerCase(Locale.ROOT),
						value,
						signature,
						exactName,
						false
				);
				return new SearchResult(true, "Loaded Mojang skin for " + exactName, List.of(entry));
			} catch (Exception e) {
				return new SearchResult(false, "Mojang lookup error: " + e.getMessage(), List.of());
			}
		});
	}

	private static boolean isLikelyBase64(String s) {
		return s.matches("[A-Za-z0-9+/=_-]+");
	}

	private static UUID tryParseUuid(String raw) {
		if (raw == null || raw.isBlank()) return null;
		try {
			return UUID.fromString(raw.trim());
		} catch (Exception e) {
			return null;
		}
	}

	private static String sanitizeProfileName(String raw) {
		if (raw == null) return "CustomHead";
		String clean = raw.replaceAll("[^A-Za-z0-9_]", "");
		if (clean.isEmpty()) return "CustomHead";
		return clean.length() > 16 ? clean.substring(0, 16) : clean;
	}
}
