package mopo.dungeons.player;

import agent.agentLib.yml.AgentYaml;
import mopo.dungeons.DungeonsPlugin;

import java.io.File;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * High-scale player profile manager (500+ players):
 * preloads off-thread on {@code AsyncPlayerPreLoginEvent}, promotes on {@code PlayerJoinEvent}
 * with zero main-thread disk I/O, and saves dirty profiles asynchronously on quit/autosave.
 */
public final class PlayerDataManager {
    private final File playersDir;
    private final ConcurrentHashMap<UUID, PlayerProfile> staging = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, PlayerProfile> active = new ConcurrentHashMap<>();

    public PlayerDataManager(DungeonsPlugin plugin) {
        this.playersDir = new File(plugin.getDataFolder(), "players");
        if (!playersDir.exists()) {
            playersDir.mkdirs();
        }
    }

    private File fileFor(UUID uuid) {
        return new File(playersDir, uuid + ".yml");
    }

    public void preloadAsync(UUID uuid) {
        AgentYaml yaml = AgentYaml.loadFromFile(fileFor(uuid), false);
        staging.put(uuid, new PlayerProfile(uuid, yaml));
    }

    public PlayerProfile promoteOnJoin(UUID uuid, String playerName) {
        PlayerProfile profile = staging.remove(uuid);
        if (profile == null) {
            profile = active.get(uuid);
        }
        if (profile == null) {
            AgentYaml yaml = AgentYaml.loadFromFile(fileFor(uuid), false);
            profile = new PlayerProfile(uuid, yaml);
        }
        profile.setLastKnownName(playerName);
        active.put(uuid, profile);
        return profile;
    }

    public void unloadAndSaveAsync(UUID uuid) {
        staging.remove(uuid);
        PlayerProfile profile = active.remove(uuid);
        if (profile != null && profile.isDirty()) {
            profile.saveAsync(fileFor(uuid));
        }
    }

    public Optional<PlayerProfile> get(UUID uuid) {
        return Optional.ofNullable(active.get(uuid));
    }

    public int activeCount() {
        return active.size();
    }

    public void saveAllDirtyAsync() {
        for (PlayerProfile profile : active.values()) {
            if (profile.isDirty()) {
                profile.saveAsync(fileFor(profile.getUuid()));
            }
        }
    }

    public void saveAllDirtySync() {
        for (PlayerProfile profile : active.values()) {
            if (profile.isDirty()) {
                profile.saveSync(fileFor(profile.getUuid()));
            }
        }
    }
}
