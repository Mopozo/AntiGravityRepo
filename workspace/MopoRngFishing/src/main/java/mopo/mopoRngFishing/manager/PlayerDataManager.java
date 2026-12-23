package mopo.mopoRngFishing.manager;

import agent.agentLib.messages.Messages;
import agent.agentLib.yml.AgentYaml;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.model.PlayerData;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerDataManager {

    private static final long PRELOGIN_TTL_MS = 60_000L;

    private record PreloadedEntry(PlayerData data, long loadedAtMs) {}

    private final MopoRngFishing plugin;
    private final File dataFolder;
    private final Map<UUID, PlayerData> cache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, PreloadedEntry> preLoginCache = new ConcurrentHashMap<>();
    private double baseExpRequired = 100.0;
    private double expGrowthMultiplier = 1.35;
    private double defaultBaseLuck = 0.0;
    private double defaultLuckMultiplier = 1.0;
    private double defaultFishingSpeed = 0.0;
    private double defaultMutationLuck = 0.0;
    private double defaultExpMultiplier = 1.0;
    private double defaultSellMultiplier = 1.0;

    public PlayerDataManager(MopoRngFishing plugin) {
        this.plugin = plugin;
        this.dataFolder = new File(plugin.getDataFolder(), "playerdata");
        if (!this.dataFolder.exists()) {
            this.dataFolder.mkdirs();
        }
        reloadConfigValues();
    }

    public void reloadConfigValues() {
        var cfg = plugin.getConfig();
        this.baseExpRequired = cfg.getDouble("settings.baseExpRequired", 100.0);
        this.expGrowthMultiplier = cfg.getDouble("settings.expGrowthMultiplier", 1.35);
        this.defaultBaseLuck = cfg.getDouble("luck.defaults.baseLuck", 0.0);
        this.defaultLuckMultiplier = cfg.getDouble("luck.defaults.luckMultiplier", 1.0);
        this.defaultFishingSpeed = cfg.getDouble("luck.defaults.fishingSpeed", 0.0);
        this.defaultMutationLuck = cfg.getDouble("luck.defaults.mutationLuck", 0.0);
        this.defaultExpMultiplier = cfg.getDouble("luck.defaults.expMultiplier", 1.0);
        this.defaultSellMultiplier = cfg.getDouble("luck.defaults.sellMultiplier", 1.0);
    }

    private void applyDefaults(PlayerData data) {
        data.setBaseLuck(defaultBaseLuck);
        data.setBaseLuckMultiplier(defaultLuckMultiplier);
        data.setBaseFishingSpeed(defaultFishingSpeed);
        data.setBaseMutationLuck(defaultMutationLuck);
        data.setBaseExpMultiplier(defaultExpMultiplier);
        data.setBaseSellMultiplier(defaultSellMultiplier);
        data.clearDirty();
    }

    private File getFile(UUID uuid) {
        return new File(dataFolder, uuid.toString() + ".yml");
    }

    public boolean isOnlineCached(UUID uuid) {
        return cache.containsKey(uuid);
    }

    /**
     * Reads player YAML off-thread during AsyncPlayerPreLoginEvent.
     */
    public void preloadAsync(UUID uuid, String name) {
        PlayerData loaded = readFromDisk(uuid, name == null ? uuid.toString() : name);
        preLoginCache.put(uuid, new PreloadedEntry(loaded, System.currentTimeMillis()));
    }

    public PlayerData onPlayerJoin(Player player) {
        UUID uuid = player.getUniqueId();
        PreloadedEntry preloaded = preLoginCache.remove(uuid);
        PlayerData data;
        if (preloaded != null) {
            data = preloaded.data();
            cache.put(uuid, data);
        } else {
            data = cache.computeIfAbsent(uuid, id -> readFromDisk(id, player.getName()));
        }
        data.setLastKnownName(player.getName());
        return data;
    }

    public PlayerData get(Player player) {
        return cache.computeIfAbsent(player.getUniqueId(), id -> readFromDisk(id, player.getName()));
    }

    public PlayerData getOrLoad(UUID uuid, String name) {
        return cache.computeIfAbsent(uuid, id -> readFromDisk(id, name == null ? id.toString() : name));
    }

    public PlayerData loadOfflineSnapshot(UUID uuid, String name) {
        PlayerData cached = cache.get(uuid);
        if (cached != null) {
            return cached;
        }
        return readFromDisk(uuid, name == null ? uuid.toString() : name);
    }

    public PlayerData load(UUID uuid, String name) {
        PlayerData data = readFromDisk(uuid, name);
        cache.put(uuid, data);
        return data;
    }

    private PlayerData readFromDisk(UUID uuid, String name) {
        File file = getFile(uuid);
        PlayerData data = new PlayerData(uuid, name);
        if (!file.exists()) {
            applyDefaults(data);
            return data;
        }
        AgentYaml yaml = AgentYaml.loadFromFile(file);
        data.setLastKnownName(yaml.getString("name", name));
        data.setBaseLuck(yaml.getDouble("stats.baseLuck", 0.0));
        data.setBaseLuckMultiplier(yaml.getDouble("stats.baseLuckMultiplier", 1.0));
        data.setBaseFishingSpeed(yaml.getDouble("stats.baseFishingSpeed", 0.0));
        data.setBaseExpMultiplier(yaml.getDouble("stats.baseExpMultiplier", 1.0));
        data.setBaseSellMultiplier(yaml.getDouble("stats.baseSellMultiplier", 1.0));
        data.setBaseMutationLuck(yaml.getDouble("stats.baseMutationLuck", 0.0));
        data.setLevel(yaml.getInt("progress.level", 1));
        data.setExp(yaml.getDouble("progress.exp", 0.0));
        data.setRebirths(yaml.getInt("progress.rebirths", 0));
        data.setFallbackBalance(yaml.getDouble("progress.fallbackBalance", 0.0));
        data.setTotalCatches(yaml.getInt("progress.totalCatches", 0));

        ConfigurationSection dropsSec = yaml.getConfigurationSection("caughtDrops");
        if (dropsSec != null) {
            for (String key : dropsSec.getKeys(false)) {
                data.putLoadedDropCount(key, dropsSec.getInt(key, 0));
            }
        }
        data.clearDirty();
        return data;
    }

    private String serializeSnapshot(PlayerData.Snapshot snap) {
        AgentYaml yaml = new AgentYaml();
        yaml.set("uuid", snap.uuid().toString());
        yaml.set("name", snap.lastKnownName());
        yaml.set("stats.baseLuck", snap.baseLuck());
        yaml.set("stats.baseLuckMultiplier", snap.baseLuckMultiplier());
        yaml.set("stats.baseFishingSpeed", snap.baseFishingSpeed());
        yaml.set("stats.baseExpMultiplier", snap.baseExpMultiplier());
        yaml.set("stats.baseSellMultiplier", snap.baseSellMultiplier());
        yaml.set("stats.baseMutationLuck", snap.baseMutationLuck());
        yaml.set("progress.level", snap.level());
        yaml.set("progress.exp", snap.exp());
        yaml.set("progress.rebirths", snap.rebirths());
        yaml.set("progress.fallbackBalance", snap.fallbackBalance());
        yaml.set("progress.totalCatches", snap.totalCatches());
        for (Map.Entry<String, Integer> entry : snap.caughtDrops().entrySet()) {
            yaml.set("caughtDrops." + entry.getKey(), entry.getValue());
        }
        return yaml.saveToString();
    }

    private void writeSnapshotSync(PlayerData.Snapshot snap) {
        AgentYaml.writeAtomic(getFile(snap.uuid()).toPath(), serializeSnapshot(snap));
    }

    public void saveAsync(PlayerData data) {
        PlayerData.Snapshot snap = data.toSnapshot();
        data.clearDirty();
        AgentYaml.executeIoAsync(() -> {
            try {
                writeSnapshotSync(snap);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Failed to save player data for " + snap.uuid() + ": " + ex.getMessage());
            }
        });
    }

    public void save(PlayerData data, boolean async) {
        if (async) {
            saveAsync(data);
        } else {
            writeSnapshotSync(data.toSnapshot());
            data.clearDirty();
        }
    }

    public void unload(UUID uuid) {
        preLoginCache.remove(uuid);
        PlayerData data = cache.remove(uuid);
        if (data != null && data.isDirty()) {
            saveAsync(data);
        }
    }

    public void saveAllDirtyAsync() {
        long cutoff = System.currentTimeMillis() - PRELOGIN_TTL_MS;
        preLoginCache.entrySet().removeIf(entry -> entry.getValue().loadedAtMs() < cutoff);

        List<PlayerData.Snapshot> snapshots = new ArrayList<>();
        for (PlayerData data : cache.values()) {
            if (data.isDirty()) {
                snapshots.add(data.toSnapshot());
                data.clearDirty();
            }
        }
        if (snapshots.isEmpty()) {
            return;
        }
        AgentYaml.executeIoAsync(() -> {
            for (PlayerData.Snapshot snap : snapshots) {
                try {
                    writeSnapshotSync(snap);
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("Failed to autosave player data for " + snap.uuid() + ": " + ex.getMessage());
                }
            }
        });
    }

    public void saveAllDirtySync() {
        for (PlayerData data : cache.values()) {
            if (data.isDirty()) {
                writeSnapshotSync(data.toSnapshot());
                data.clearDirty();
            }
        }
    }

    public void saveAll() {
        saveAllDirtySync();
    }

    public double getRequiredExp(int level) {
        return Math.round(baseExpRequired * Math.pow(expGrowthMultiplier, Math.max(0, level - 1)));
    }

    public void addExp(Player player, double amount) {
        if (amount <= 0) return;
        PlayerData data = get(player);
        double currentExp = data.getExp() + amount;
        int currentLevel = data.getLevel();

        int levelsGained = 0;
        double required = getRequiredExp(currentLevel);
        while (currentExp >= required) {
            currentExp -= required;
            currentLevel++;
            levelsGained++;
            required = getRequiredExp(currentLevel);
        }
        data.setExp(currentExp);
        if (levelsGained > 0) {
            data.setLevel(currentLevel);
            Messages.send(player, "<#55FFFF><bold>LEVEL UP!</bold> <gray>You reached Fishing Level <yellow>" + currentLevel + "<gray>!");
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.25f);
        }
    }
}
