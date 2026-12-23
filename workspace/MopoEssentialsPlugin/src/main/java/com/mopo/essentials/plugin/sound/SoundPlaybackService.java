package com.mopo.essentials.plugin.sound;

import com.google.gson.JsonObject;
import com.mopo.essentials.plugin.api.SoundClipData;
import com.mopo.essentials.plugin.api.SoundTrackData;
import com.mopo.essentials.plugin.api.SoundTrackLaneData;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dual-mode playback engine: sends full-fidelity bridge JSON to modded MopoEssentials clients
 * and schedules vanilla {@code playSound} / {@code stopSound} ticks for unmodded clients.
 */
public final class SoundPlaybackService {
	private final JavaPlugin plugin;
	private final SoundTrackRepository repo;
	private final String bridgeChannel;

	private final Set<UUID> moddedPlayers = ConcurrentHashMap.newKeySet();
	private final Map<UUID, List<BukkitTask>> tasksByPlayback = new ConcurrentHashMap<>();
	private final Map<UUID, Set<UUID>> playbacksByPlayer = new ConcurrentHashMap<>();

	public SoundPlaybackService(JavaPlugin plugin, SoundTrackRepository repo, String bridgeChannel) {
		this.plugin = plugin;
		this.repo = repo;
		this.bridgeChannel = bridgeChannel;
	}

	public void markModded(Player player) {
		moddedPlayers.add(player.getUniqueId());
	}

	public void handleQuit(Player player) {
		UUID uid = player.getUniqueId();
		moddedPlayers.remove(uid);
		stopAllFor(player);
	}

	public UUID playForPlayer(Player player, SoundTrackData track, float volumeScale, float pitchScale) {
		UUID playbackId = UUID.randomUUID();
		UUID uid = player.getUniqueId();
		if (moddedPlayers.contains(uid)) {
			JsonObject msg = new JsonObject();
			msg.addProperty("action", "play_sound_track");
			msg.addProperty("track_json", repo.toJson(track));
			msg.addProperty("volume_scale", volumeScale);
			msg.addProperty("pitch_scale", pitchScale);
			player.sendPluginMessage(plugin, bridgeChannel, msg.toString().getBytes(StandardCharsets.UTF_8));
			return playbackId;
		}
		List<BukkitTask> tasks = scheduleVanilla(player, null, track, volumeScale, pitchScale);
		if (!tasks.isEmpty()) {
			tasksByPlayback.put(playbackId, tasks);
			playbacksByPlayer.computeIfAbsent(uid, k -> ConcurrentHashMap.newKeySet()).add(playbackId);
		}
		return playbackId;
	}

	public UUID playAtLocation(Location location, SoundTrackData track, double radius) {
		UUID playbackId = UUID.randomUUID();
		if (location == null || location.getWorld() == null) return playbackId;
		double rSq = radius * radius;
		List<BukkitTask> allTasks = new ArrayList<>();
		for (Player p : location.getWorld().getPlayers()) {
			if (p.getLocation().distanceSquared(location) > rSq) continue;
			if (moddedPlayers.contains(p.getUniqueId())) {
				float falloff = (float) Math.clamp(1.0 - (p.getLocation().distance(location) / Math.max(1.0, radius)), 0.1, 1.0);
				JsonObject msg = new JsonObject();
				msg.addProperty("action", "play_sound_track");
				msg.addProperty("track_json", repo.toJson(track));
				msg.addProperty("volume_scale", falloff);
				msg.addProperty("pitch_scale", 1.0f);
				p.sendPluginMessage(plugin, bridgeChannel, msg.toString().getBytes(StandardCharsets.UTF_8));
			} else {
				allTasks.addAll(scheduleVanilla(p, location, track, 1.0f, 1.0f));
			}
		}
		if (!allTasks.isEmpty()) {
			tasksByPlayback.put(playbackId, allTasks);
		}
		return playbackId;
	}

	public void stopPlayback(UUID playbackId) {
		List<BukkitTask> tasks = tasksByPlayback.remove(playbackId);
		if (tasks != null) {
			for (BukkitTask t : tasks) {
				t.cancel();
			}
		}
	}

	public void stopAllFor(Player player) {
		Set<UUID> set = playbacksByPlayer.remove(player.getUniqueId());
		if (set != null) {
			for (UUID pid : set) {
				stopPlayback(pid);
			}
		}
	}

	public void shutdown() {
		for (List<BukkitTask> list : tasksByPlayback.values()) {
			for (BukkitTask t : list) {
				t.cancel();
			}
		}
		tasksByPlayback.clear();
		playbacksByPlayer.clear();
		moddedPlayers.clear();
	}

	private List<BukkitTask> scheduleVanilla(Player player, Location fixedLoc, SoundTrackData track, float volScale, float pitchScale) {
		List<BukkitTask> tasks = new ArrayList<>();
		for (SoundClipData clip : track.clips) {
			if (!track.isTrackAudible(clip.trackIndex)) continue;
			SoundTrackLaneData lane = (clip.trackIndex >= 0 && clip.trackIndex < track.tracks.size())
					? track.tracks.get(clip.trackIndex) : null;
			float laneVol = lane != null ? lane.volume : 1.0f;
			float vol = Math.clamp(clip.volume * laneVol * volScale, 0.0f, 2.0f);
			float pitch = Math.clamp((clip.linkPitchSpeed ? clip.speed : clip.pitch) * pitchScale, 0.5f, 2.0f);
			long startTick = Math.max(0L, Math.round(clip.startSec * 20.0));
			String soundKey = clip.soundId;

			BukkitTask playTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
				if (!player.isOnline()) return;
				Location target = fixedLoc != null ? fixedLoc : player.getLocation();
				player.playSound(target, soundKey, SoundCategory.MASTER, vol, pitch);
			}, startTick);
			tasks.add(playTask);

			if (clip.trimEndSec > 0.0f && clip.trimEndSec < clip.sourceDurationSec) {
				long stopTick = startTick + Math.max(1L, Math.round(clip.effectiveDurationSec() * 20.0));
				BukkitTask stopTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
					if (!player.isOnline()) return;
					player.stopSound(soundKey, SoundCategory.MASTER);
				}, stopTick);
				tasks.add(stopTask);
			}
		}
		return tasks;
	}
}
