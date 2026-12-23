package mopo.dungeons;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import mopo.dungeons.command.DungeonCommands;
import mopo.dungeons.command.subcommands.ReloadSubcommand;
import mopo.dungeons.command.subcommands.StatusSubcommand;
import mopo.dungeons.config.DungeonConfig;
import mopo.dungeons.player.DungeonPlayerListener;
import mopo.dungeons.player.PlayerDataManager;
import mopo.dungeons.registry.ModuleRegistry;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Main entry point for the Dungeons Paper 26.3 plugin.
 *
 * <p>MULTI-AI RULE: Do not add feature logic directly to this class.
 * Implement {@link mopo.dungeons.registry.DungeonModule} under {@code mopo.dungeons.features.<feature>}
 * or {@link mopo.dungeons.command.DungeonSubcommand} under {@code mopo.dungeons.command.subcommands},
 * and append a single registration line in the designated slot below.</p>
 */
public final class DungeonsPlugin extends JavaPlugin {
    private static DungeonsPlugin instance;

    private DungeonConfig dungeonConfig;
    private PlayerDataManager playerDataManager;
    private ModuleRegistry moduleRegistry;
    private DungeonCommands dungeonCommands;
    private BukkitTask autosaveTask;

    public static DungeonsPlugin getInstance() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        this.dungeonConfig = new DungeonConfig(this);
        this.playerDataManager = new PlayerDataManager(this);
        this.moduleRegistry = new ModuleRegistry();
        this.dungeonCommands = new DungeonCommands(this);

        getServer().getPluginManager().registerEvents(new DungeonPlayerListener(this, playerDataManager), this);

        registerModules();
        moduleRegistry.enableAll(this);

        registerSubcommands();
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
            dungeonCommands.register(event.registrar())
        );

        startAutosaveTask();
        getLogger().info("Dungeons v" + getPluginMeta().getVersion() + " enabled with " + moduleRegistry.size() + " module(s).");
    }

    private void registerModules() {
        // === MODULE REGISTRATION SLOT (append only; never delete existing modules) ===
        // Example: moduleRegistry.register(new MyFeatureModule());
    }

    private void registerSubcommands() {
        // === SUBCOMMAND REGISTRATION SLOT (append only; never delete existing subcommands) ===
        dungeonCommands.registerSubcommand(new StatusSubcommand());
        dungeonCommands.registerSubcommand(new ReloadSubcommand());
    }

    public void reloadPlugin() {
        reloadConfig();
        dungeonConfig.reload();
        moduleRegistry.reloadAll(this);
        startAutosaveTask();
    }

    private void startAutosaveTask() {
        if (autosaveTask != null) {
            autosaveTask.cancel();
            autosaveTask = null;
        }
        long intervalTicks = Math.max(20L, dungeonConfig.getAutosaveIntervalSeconds() * 20L);
        this.autosaveTask = Bukkit.getScheduler().runTaskTimer(
            this,
            playerDataManager::saveAllDirtyAsync,
            intervalTicks,
            intervalTicks
        );
    }

    @Override
    public void onDisable() {
        if (autosaveTask != null) {
            autosaveTask.cancel();
            autosaveTask = null;
        }
        if (moduleRegistry != null) {
            moduleRegistry.disableAll(this);
        }
        if (playerDataManager != null) {
            playerDataManager.saveAllDirtySync();
        }
        instance = null;
    }

    public DungeonConfig getDungeonConfig() {
        return dungeonConfig;
    }

    public PlayerDataManager getPlayerDataManager() {
        return playerDataManager;
    }

    public ModuleRegistry getModuleRegistry() {
        return moduleRegistry;
    }

    public DungeonCommands getDungeonCommands() {
        return dungeonCommands;
    }
}
