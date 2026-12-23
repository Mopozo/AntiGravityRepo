package com.mopo.crates.storage;

import agent.agentLib.yml.AgentYaml;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * Async pre-login preload, dirty-tracked, atomic JSON storage for virtual crate keys and cooldowns.
 */
public class PlayerKeyStorage implements Listener {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static class PlayerData {
        public Map<String, Integer> keys = new HashMap<>();
        public Map<String, Long> cooldowns = new HashMap<>();
        public transient volatile boolean dirty = false;
    }

    private final Path playersDir;
    private final Logger logger;
    private final Map<UUID, PlayerData> preloaded = new ConcurrentHashMap<>();
    private final Map<UUID, PlayerData> online = new ConcurrentHashMap<>();

    public PlayerKeyStorage(Path dataFolder, Logger logger) {
        this.playersDir = dataFolder.resolve("players");
        this.logger = logger;
        try {
            Files.createDirectories(playersDir);
        } catch (IOException e) {
            logger.warning("Failed creating players directory: " + e.getMessage());
        }
    }

    @EventHandler
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        UUID uuid = event.getUniqueId();
        preloaded.put(uuid, loadFromDisk(uuid));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        PlayerData data = preloaded.remove(uuid);
        if (data == null) data = new PlayerData();
        online.put(uuid, data);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        PlayerData data = online.remove(uuid);
        preloaded.remove(uuid);
        if (data != null && data.dirty) {
            data.dirty = false;
            String json = GSON.toJson(data);
            Path file = playersDir.resolve(uuid + ".json");
            AgentYaml.executeIoAsync(() -> AgentYaml.writeAtomic(file, json));
        }
    }

    public PlayerData get(UUID uuid) {
        return online.computeIfAbsent(uuid, k -> loadFromDisk(k));
    }

    public int getKeys(UUID uuid, String crateId) {
        return get(uuid).keys.getOrDefault(norm(crateId), 0);
    }

    public void addKeys(UUID uuid, String crateId, int amount) {
        if (amount == 0) return;
        PlayerData d = get(uuid);
        String key = norm(crateId);
        int next = Math.max(0, d.keys.getOrDefault(key, 0) + amount);
        if (next == 0) d.keys.remove(key);
        else d.keys.put(key, next);
        d.dirty = true;
    }

    public boolean takeKeys(UUID uuid, String crateId, int amount) {
        if (amount <= 0) return true;
        PlayerData d = get(uuid);
        String key = norm(crateId);
        int have = d.keys.getOrDefault(key, 0);
        if (have < amount) return false;
        int next = have - amount;
        if (next == 0) d.keys.remove(key);
        else d.keys.put(key, next);
        d.dirty = true;
        return true;
    }

    public long getRemainingCooldownSeconds(UUID uuid, String crateId) {
        long until = get(uuid).cooldowns.getOrDefault(norm(crateId), 0L);
        long rem = until - System.currentTimeMillis();
        return rem > 0L ? (long) Math.ceil(rem / 1000.0) : 0L;
    }

    public void setCooldown(UUID uuid, String crateId, int seconds) {
        if (seconds <= 0) return;
        PlayerData d = get(uuid);
        d.cooldowns.put(norm(crateId), System.currentTimeMillis() + (seconds * 1000L));
        d.dirty = true;
    }

    public Map<String, Integer> getAllKeys(UUID uuid) {
        return new HashMap<>(get(uuid).keys);
    }

    public void saveAllDirtyAsync() {
        for (Map.Entry<UUID, PlayerData> entry : online.entrySet()) {
            PlayerData d = entry.getValue();
            if (d.dirty) {
                d.dirty = false;
                String json = GSON.toJson(d);
                Path file = playersDir.resolve(entry.getKey() + ".json");
                AgentYaml.executeIoAsync(() -> AgentYaml.writeAtomic(file, json));
            }
        }
    }

    public void saveAllDirtySync() {
        for (Map.Entry<UUID, PlayerData> entry : online.entrySet()) {
            PlayerData d = entry.getValue();
            if (d.dirty) {
                d.dirty = false;
                AgentYaml.writeAtomic(playersDir.resolve(entry.getKey() + ".json"), GSON.toJson(d));
            }
        }
    }

    private PlayerData loadFromDisk(UUID uuid) {
        Path file = playersDir.resolve(uuid + ".json");
        if (!Files.exists(file)) return new PlayerData();
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            PlayerData d = GSON.fromJson(raw, PlayerData.class);
            if (d == null) d = new PlayerData();
            if (d.keys == null) d.keys = new HashMap<>();
            if (d.cooldowns == null) d.cooldowns = new HashMap<>();
            return d;
        } catch (Exception e) {
            logger.warning("Failed loading player crate data for " + uuid + ": " + e.getMessage());
            return new PlayerData();
        }
    }

    private static String norm(String id) {
        return id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
    }
}
