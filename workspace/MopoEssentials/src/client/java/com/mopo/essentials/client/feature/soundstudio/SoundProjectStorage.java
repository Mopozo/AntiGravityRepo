package com.mopo.essentials.client.feature.soundstudio;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioModels.SoundProject;
import com.mopo.fabriclib.storage.JsonStorage;

import java.lang.reflect.Type;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Local JSON storage manager for saved Sound Studio projects.
 */
public final class SoundProjectStorage {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Type LIST_TYPE = new TypeToken<List<SoundProject>>() {}.getType();

	private static Path storagePath;
	private static List<SoundProject> cached = null;

	private SoundProjectStorage() {
	}

	/** Configures the JSON file path used to persist saved tracks. */
	public static void setStoragePath(Path path) {
		storagePath = path;
		cached = null;
	}

	/** Returns all saved sound projects (loaded lazily). */
	public static List<SoundProject> list() {
		if (cached == null) {
			cached = new ArrayList<>();
			if (storagePath != null) {
				List<SoundProject> loaded = JsonStorage.loadList(storagePath, LIST_TYPE);
				if (loaded != null) {
					cached.addAll(loaded);
				}
			}
		}
		return cached;
	}

	/** Finds a saved project by UUID. */
	public static SoundProject findById(String id) {
		if (id == null) return null;
		for (SoundProject p : list()) {
			if (id.equals(p.id)) return p;
		}
		return null;
	}

	/** Finds a saved project by name (case-insensitive). */
	public static SoundProject findByName(String name) {
		if (name == null) return null;
		for (SoundProject p : list()) {
			if (name.equalsIgnoreCase(p.name)) return p;
		}
		return null;
	}

	/** Saves (inserts or updates) a copy of the given project and flushes to disk. */
	public static void save(SoundProject project) {
		if (project == null) return;
		if (project.id == null || project.id.isBlank()) {
			project.id = UUID.randomUUID().toString();
		}
		project.updatedAtMs = System.currentTimeMillis();
		List<SoundProject> all = list();
		int idx = -1;
		for (int i = 0; i < all.size(); i++) {
			if (project.id.equals(all.get(i).id)) {
				idx = i;
				break;
			}
		}
		SoundProject copy = project.copy();
		if (idx >= 0) {
			all.set(idx, copy);
		} else {
			all.add(copy);
		}
		flush();
	}

	/** Deletes a saved project by ID. */
	public static boolean delete(String id) {
		if (id == null) return false;
		boolean removed = list().removeIf(p -> id.equals(p.id));
		if (removed) {
			flush();
		}
		return removed;
	}

	/** Duplicates an existing saved project with a new ID and {@code " Copy"} suffix. */
	public static SoundProject duplicate(String id) {
		SoundProject existing = findById(id);
		if (existing == null) return null;
		SoundProject copy = existing.copyWithNewId();
		copy.name = existing.name + " Copy";
		save(copy);
		return copy;
	}

	/** Serializes a project to compact JSON for clipboard or plugin bridge sync. */
	public static String toJson(SoundProject project) {
		return GSON.toJson(project);
	}

	/** Deserializes a project from JSON, returning {@code null} if invalid. */
	public static SoundProject fromJson(String json) {
		try {
			SoundProject p = GSON.fromJson(json, SoundProject.class);
			if (p == null) return null;
			if (p.id == null || p.id.isBlank()) p.id = UUID.randomUUID().toString();
			if (p.tracks == null) p.tracks = new ArrayList<>();
			if (p.tracks.isEmpty()) p.tracks.add(new SoundStudioModels.SoundTrackLane("Track 1", SoundStudioModels.TRACK_PALETTE[0]));
			if (p.clips == null) p.clips = new ArrayList<>();
			return p;
		} catch (Exception ignored) {
			return null;
		}
	}

	private static void flush() {
		if (storagePath != null && cached != null) {
			JsonStorage.save(storagePath, cached);
		}
	}
}
