package com.mopo.essentials.plugin;

import com.mopo.essentials.plugin.api.MopoEssentials;
import com.mopo.essentials.plugin.api.MopoEssentialsAPI;
import com.mopo.essentials.plugin.api.SoundTrackData;
import com.mopo.essentials.plugin.bridge.PluginBridgeHandler;
import com.mopo.essentials.plugin.commands.MopoEssentialsCommands;
import com.mopo.essentials.plugin.sound.SoundPlaybackService;
import com.mopo.essentials.plugin.sound.SoundTrackRepository;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

/**
 * Main Paper plugin entrypoint for MopoEssentials.
 */
public final class MopoEssentialsPlugin extends JavaPlugin implements Listener, MopoEssentialsAPI {
	private SoundTrackRepository trackRepo;
	private SoundPlaybackService playbackService;
	private PluginBridgeHandler bridgeHandler;

	@Override
	public void onEnable() {
		saveDefaultConfig();
		trackRepo = new SoundTrackRepository(getDataFolder().toPath(), getLogger());
		trackRepo.loadAll();

		playbackService = new SoundPlaybackService(this, trackRepo, PluginBridgeHandler.CHANNEL);
		bridgeHandler = new PluginBridgeHandler(
				this,
				trackRepo,
				playbackService,
				getConfig().getInt("max-stack-size", 99),
				getConfig().getBoolean("allow-sound-uploads", true)
		);

		getServer().getMessenger().registerIncomingPluginChannel(this, PluginBridgeHandler.CHANNEL, bridgeHandler);
		getServer().getMessenger().registerOutgoingPluginChannel(this, PluginBridgeHandler.CHANNEL);
		getServer().getPluginManager().registerEvents(this, this);

		MopoEssentials.setAPI(this);
		Bukkit.getServicesManager().register(MopoEssentialsAPI.class, this, this, ServicePriority.Normal);

		getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
				MopoEssentialsCommands.register(event.registrar(), trackRepo, playbackService, this::reloadAll));

		getLogger().info("MopoEssentials plugin enabled with " + trackRepo.getTrackNames().size() + " sound tracks.");
	}

	@Override
	public void onDisable() {
		if (playbackService != null) {
			playbackService.shutdown();
		}
		MopoEssentials.setAPI(null);
	}

	private void reloadAll() {
		reloadConfig();
		trackRepo.loadAll();
		bridgeHandler.updateConfig(
				getConfig().getInt("max-stack-size", 99),
				getConfig().getBoolean("allow-sound-uploads", true)
		);
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent event) {
		playbackService.handleQuit(event.getPlayer());
	}

	@Override
	public Collection<String> getTrackNames() {
		return trackRepo.getTrackNames();
	}

	@Override
	public Optional<SoundTrackData> getTrack(String nameOrId) {
		return trackRepo.find(nameOrId);
	}

	@Override
	public boolean hasTrack(String nameOrId) {
		return trackRepo.find(nameOrId).isPresent();
	}

	@Override
	public UUID playTrack(Player player, String nameOrId) {
		return playTrack(player, nameOrId, 1.0f, 1.0f);
	}

	@Override
	public UUID playTrack(Player player, String nameOrId, float volumeScale, float pitchScale) {
		Optional<SoundTrackData> opt = trackRepo.find(nameOrId);
		if (opt.isEmpty() || player == null) return new UUID(0L, 0L);
		return playbackService.playForPlayer(player, opt.get(), volumeScale, pitchScale);
	}

	@Override
	public UUID playTrackAt(Location location, String nameOrId, double radius) {
		Optional<SoundTrackData> opt = trackRepo.find(nameOrId);
		if (opt.isEmpty() || location == null) return new UUID(0L, 0L);
		return playbackService.playAtLocation(location, opt.get(), radius);
	}

	@Override
	public void stopPlayback(UUID playbackId) {
		playbackService.stopPlayback(playbackId);
	}

	@Override
	public void stopAllFor(Player player) {
		playbackService.stopAllFor(player);
	}

	@Override
	public boolean saveTrack(SoundTrackData track) {
		return trackRepo.save(track);
	}

	@Override
	public boolean deleteTrack(String nameOrId) {
		return trackRepo.delete(nameOrId);
	}
}
