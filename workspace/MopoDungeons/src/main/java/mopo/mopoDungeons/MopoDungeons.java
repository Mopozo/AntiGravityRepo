package mopo.mopoDungeons;

import agent.agentLib.input.ChatPromptManager;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import mopo.mopoDungeons.command.DungeonCommands;
import mopo.mopoDungeons.command.StructureCommands;
import mopo.mopoDungeons.generation.DungeonGenerator;
import mopo.mopoDungeons.instance.InstanceWorldManager;
import mopo.mopoDungeons.instance.RunListener;
import mopo.mopoDungeons.instance.RunManager;
import mopo.mopoDungeons.party.PartyManager;
import mopo.mopoDungeons.storage.ConfigManager;
import mopo.mopoDungeons.storage.DungeonStorage;
import mopo.mopoDungeons.structure.SelectionListener;
import mopo.mopoDungeons.structure.SelectionManager;
import mopo.mopoDungeons.structure.StructureRepository;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class MopoDungeons extends JavaPlugin {
    private ConfigManager configManager;
    private StructureRepository structureRepository;
    private DungeonStorage storage;
    private SelectionManager selectionManager;
    private PartyManager partyManager;
    private InstanceWorldManager instanceWorldManager;
    private DungeonGenerator dungeonGenerator;
    private RunManager runManager;
    private ChatPromptManager chatPromptManager;

    @Override
    public void onEnable() {
        this.configManager = new ConfigManager(this);
        this.configManager.load();

        this.structureRepository = new StructureRepository(this, configManager.getMaxStructureDimension());
        this.storage = new DungeonStorage(this, structureRepository);
        this.storage.loadAll();

        this.selectionManager = new SelectionManager();
        this.partyManager = new PartyManager();
        this.instanceWorldManager = new InstanceWorldManager(this, configManager.getInstanceWorldName(), configManager.getPlotSpacing());
        this.instanceWorldManager.getOrCreateWorld();

        this.dungeonGenerator = new DungeonGenerator(this, structureRepository, storage, configManager);
        this.runManager = new RunManager(this, instanceWorldManager, dungeonGenerator, partyManager, configManager);
        this.runManager.startTicker();

        this.chatPromptManager = new ChatPromptManager(this);

        // NOTE: Do NOT re-register AgentLib's GuiListener (already registered globally by AgentLib.onEnable()).
        var pm = getServer().getPluginManager();
        pm.registerEvents(chatPromptManager, this);
        pm.registerEvents(new SelectionListener(this, selectionManager), this);
        pm.registerEvents(new RunListener(this, runManager, instanceWorldManager, partyManager, storage, configManager), this);

        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            event.registrar().register(
                    DungeonCommands.build(this).build(),
                    "MopoDungeons main command",
                    List.of("dungeon", "dungeons", "md")
            );
            event.registrar().register(
                    StructureCommands.build(this, "structure").build(),
                    "Dungeon structure builder & marker tools",
                    List.of("dstructure", "mdstructure")
            );
        });

        getLogger().info("MopoDungeons enabled with " + storage.getDungeons().size()
                + " dungeon(s) and " + structureRepository.getAllKeys().size() + " structure key(s).");
    }

    @Override
    public void onDisable() {
        if (runManager != null) {
            runManager.stopAllRunsSync();
        }
        if (storage != null) {
            storage.saveAllSync();
        }
        getLogger().info("MopoDungeons disabled cleanly.");
    }

    public void reloadAll() {
        configManager.load();
        structureRepository.clearCache();
        storage.loadAll();
    }

    public ConfigManager getConfigManager() { return configManager; }
    public StructureRepository getStructureRepository() { return structureRepository; }
    public DungeonStorage getStorage() { return storage; }
    public SelectionManager getSelectionManager() { return selectionManager; }
    public PartyManager getPartyManager() { return partyManager; }
    public InstanceWorldManager getInstanceWorldManager() { return instanceWorldManager; }
    public DungeonGenerator getDungeonGenerator() { return dungeonGenerator; }
    public RunManager getRunManager() { return runManager; }
    public ChatPromptManager getChatPromptManager() { return chatPromptManager; }
}
