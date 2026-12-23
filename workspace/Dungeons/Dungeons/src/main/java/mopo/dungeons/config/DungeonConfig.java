package mopo.dungeons.config;

import mopo.dungeons.DungeonsPlugin;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * Cached hot-path configuration primitives for Dungeons.
 * Refreshed whenever {@link #reload()} is invoked.
 */
public final class DungeonConfig {
    private final DungeonsPlugin plugin;

    private String prefix;
    private boolean debug;
    private long autosaveIntervalSeconds;

    public DungeonConfig(DungeonsPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        FileConfiguration cfg = plugin.getConfig();
        this.prefix = cfg.getString("general.prefix", "<dark_gray>[<gold>Dungeons</gold>]</dark_gray> ");
        this.debug = cfg.getBoolean("general.debug", false);
        this.autosaveIntervalSeconds = Math.max(10L, cfg.getLong("storage.autosave-interval-seconds", 300L));
    }

    public String getPrefix() {
        return prefix;
    }

    public boolean isDebug() {
        return debug;
    }

    public long getAutosaveIntervalSeconds() {
        return autosaveIntervalSeconds;
    }

    public String format(String message) {
        return prefix + message;
    }
}
