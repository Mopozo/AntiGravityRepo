package com.mopo.essentials.plugin.sound;

import agent.agentLib.yml.AgentYaml;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mopo.essentials.plugin.api.SoundTrackData;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Thread-safe JSON repository for Sound Studio tracks stored under {@code plugins/MopoEssentials/tracks/}.
 * Uses {@link AgentYaml#executeIoAsync} for non-blocking writes.
 */
public final class SoundTrackRepository {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private final Path tracksDir;
	private final Logger logger;
	private final Map<String, SoundTrackData> byId = new ConcurrentHashMap<>();

	public SoundTrackRepository(Path dataFolder, Logger logger) {
		this.tracksDir = dataFolder.resolve("tracks");
		this.logger = logger;
	}

	public void loadAll() {
		byId.clear();
		try {
			Files.createDirectories(tracksDir);
		} catch (IOException e) {
			logger.warning("Failed to create tracks directory: " + e.getMessage());
			return;
		}
		try (Stream<Path> files = Files.list(tracksDir)) {
			files.filter(p -> p.getFileName().toString().endsWith(".json")).forEach(p -> {
				try {
					String json = Files.readString(p, StandardCharsets.UTF_8);
					SoundTrackData data = GSON.fromJson(json, SoundTrackData.class);
					if (data != null && data.id != null && !data.id.isBlank()) {
						byId.put(data.id, data);
					}
				} catch (Exception e) {
					logger.warning("Failed to load track " + p.getFileName() + ": " + e.getMessage());
				}
			});
		} catch (IOException e) {
			logger.warning("Failed to scan tracks directory: " + e.getMessage());
		}
	}

	public Collection<SoundTrackData> getAll() {
		return new ArrayList<>(byId.values());
	}

	public Collection<String> getTrackNames() {
		List<String> names = new ArrayList<>();
		for (SoundTrackData t : byId.values()) {
			names.add(t.name);
		}
		return names;
	}

	public Optional<SoundTrackData> find(String nameOrId) {
		if (nameOrId == null || nameOrId.isBlank()) return Optional.empty();
		SoundTrackData direct = byId.get(nameOrId);
		if (direct != null) return Optional.of(direct);
		for (SoundTrackData t : byId.values()) {
			if (nameOrId.equalsIgnoreCase(t.name)) {
				return Optional.of(t);
			}
		}
		return Optional.empty();
	}

	public boolean save(SoundTrackData track) {
		if (track == null) return false;
		if (track.id == null || track.id.isBlank()) {
			track.id = UUID.randomUUID().toString();
		}
		if (track.name == null || track.name.isBlank()) {
			track.name = "Untitled Track";
		}
		track.updatedAtMs = System.currentTimeMillis();
		byId.put(track.id, track);
		String safeName = track.id.replaceAll("[^a-zA-Z0-9_-]", "_");
		Path target = tracksDir.resolve(safeName + ".json");
		String json = GSON.toJson(track);
		AgentYaml.executeIoAsync(() -> {
			try {
				Files.createDirectories(tracksDir);
				Files.writeString(target, json, StandardCharsets.UTF_8);
			} catch (IOException e) {
				logger.warning("Failed to write track " + track.id + ": " + e.getMessage());
			}
		});
		return true;
	}

	public boolean delete(String nameOrId) {
		Optional<SoundTrackData> opt = find(nameOrId);
		if (opt.isEmpty()) return false;
		SoundTrackData removed = byId.remove(opt.get().id);
		if (removed == null) return false;
		String safeName = removed.id.replaceAll("[^a-zA-Z0-9_-]", "_");
		Path target = tracksDir.resolve(safeName + ".json");
		AgentYaml.executeIoAsync(() -> {
			try {
				Files.deleteIfExists(target);
			} catch (IOException e) {
				logger.warning("Failed to delete track " + removed.id + ": " + e.getMessage());
			}
		});
		return true;
	}

	public String toJson(SoundTrackData data) {
		return GSON.toJson(data);
	}

	public SoundTrackData fromJson(String json) {
		return GSON.fromJson(json, SoundTrackData.class);
	}
}
