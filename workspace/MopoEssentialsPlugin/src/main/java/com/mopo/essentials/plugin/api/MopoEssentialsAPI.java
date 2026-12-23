package com.mopo.essentials.plugin.api;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

/**
 * Public API exposed by MopoEssentials for other Paper plugins to query, save,
 * delete, and play Sound Studio tracks.
 */
public interface MopoEssentialsAPI {
	/** Returns all loaded track names. */
	Collection<String> getTrackNames();

	/** Finds a track by UUID or case-insensitive name. */
	Optional<SoundTrackData> getTrack(String nameOrId);

	/** Returns true if a track with the given name or ID exists. */
	boolean hasTrack(String nameOrId);

	/** Plays a saved track for a single player (enhanced bridge audio for modded clients, scheduled playSound for vanilla). */
	UUID playTrack(Player player, String nameOrId);

	/** Plays a saved track for a single player with volume and pitch multipliers. */
	UUID playTrack(Player player, String nameOrId, float volumeScale, float pitchScale);

	/** Plays a saved track at a world location for all players within {@code radius} blocks. */
	UUID playTrackAt(Location location, String nameOrId, double radius);

	/** Cancels an active playback session by its handle UUID. */
	void stopPlayback(UUID playbackId);

	/** Stops all active Sound Studio playbacks targeting the given player. */
	void stopAllFor(Player player);

	/** Saves (inserts or overwrites) a track asynchronously on disk and updates the in-memory cache. */
	boolean saveTrack(SoundTrackData track);

	/** Deletes a track by name or ID from cache and disk. */
	boolean deleteTrack(String nameOrId);
}
