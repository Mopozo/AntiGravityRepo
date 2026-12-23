package mopo.mopoRngFishing;

import agent.agentLib.RNG.RNGManager;
import agent.agentLib.commands.CommandFallbacks;
import agent.agentLib.inventories.BufferManager;
import agent.agentLib.messages.Messages;
import agent.agentLib.permissions.PermissionUtil;
import com.mojang.brigadier.Command;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import mopo.mopoRngFishing.command.FishingCommand;
import mopo.mopoRngFishing.command.SetRingCommand;
import mopo.mopoRngFishing.command.SetRodCommand;
import mopo.mopoRngFishing.gui.RebirthGui;
import mopo.mopoRngFishing.gui.RingsGui;
import mopo.mopoRngFishing.gui.SkillTreeGui;
import mopo.mopoRngFishing.listener.FishingListener;
import mopo.mopoRngFishing.listener.PlayerLifecycleListener;
import mopo.mopoRngFishing.manager.EconomyManager;
import mopo.mopoRngFishing.manager.FishingManager;
import mopo.mopoRngFishing.manager.LootPoolManager;
import mopo.mopoRngFishing.manager.MutationManager;
import mopo.mopoRngFishing.manager.PlayerDataManager;
import mopo.mopoRngFishing.manager.RarityManager;
import mopo.mopoRngFishing.manager.RebirthManager;
import mopo.mopoRngFishing.manager.RingManager;
import mopo.mopoRngFishing.manager.RodSkillManager;
import mopo.mopoRngFishing.manager.StatsCalculator;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class MopoRngFishing extends JavaPlugin {

    private static MopoRngFishing instance;

    private RNGManager rngManager;
    private BufferManager bufferManager;
    private RarityManager rarityManager;
    private MutationManager mutationManager;
    private LootPoolManager lootPoolManager;
    private PlayerDataManager playerDataManager;
    private EconomyManager economyManager;
    private RingManager ringManager;
    private RodSkillManager rodSkillManager;
    private StatsCalculator statsCalculator;
    private RebirthManager rebirthManager;
    private FishingManager fishingManager;
    private FishingListener fishingListener;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        rngManager = new RNGManager(this);
        bufferManager = new BufferManager(this);

        rarityManager = new RarityManager(this);
        mutationManager = new MutationManager(this, rngManager);
        lootPoolManager = new LootPoolManager(this, rngManager, bufferManager);

        // Register codecs first, then load existing pools from disk before seeding/loading.
        rngManager.loadAll();
        mutationManager.load();
        lootPoolManager.load();

        playerDataManager = new PlayerDataManager(this);
        economyManager = new EconomyManager(this, playerDataManager);
        ringManager = new RingManager(this, bufferManager);
        rodSkillManager = new RodSkillManager(this, economyManager);
        statsCalculator = new StatsCalculator(this, playerDataManager, ringManager, rodSkillManager);
        rebirthManager = new RebirthManager(this, playerDataManager, economyManager);
        fishingManager = new FishingManager(this, lootPoolManager, rarityManager, mutationManager, playerDataManager, statsCalculator, economyManager);

        fishingListener = new FishingListener(this);
        getServer().getPluginManager().registerEvents(fishingListener, this);
        getServer().getPluginManager().registerEvents(new PlayerLifecycleListener(this), this);

        for (Player online : Bukkit.getOnlinePlayers()) {
            playerDataManager.onPlayerJoin(online);
            ringManager.onPlayerJoin(online.getUniqueId());
        }

        registerCommands();

        long intervalTicks = Math.max(20L * 30L, getConfig().getLong("settings.autosaveIntervalSeconds", 300L) * 20L);
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            playerDataManager.saveAllDirtyAsync();
            bufferManager.saveAllDirtyAsync();
            lootPoolManager.saveIfDirtyAsync();
        }, intervalTicks, intervalTicks);

        getLogger().info("MopoRngFishing enabled (Vault hooked: " + economyManager.hasVault() + ").");
    }

    @Override
    public void onDisable() {
        if (playerDataManager != null) playerDataManager.saveAllDirtySync();
        if (bufferManager != null) bufferManager.saveAllDirtySync();
        if (lootPoolManager != null) lootPoolManager.saveIfDirtySync();
        getLogger().info("MopoRngFishing disabled.");
    }

    private void registerCommands() {
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            Commands commands = event.registrar();
            commands.register(FishingCommand.build(this), "Main MopoRngFishing command", List.of("fish", "mrf"));
            commands.register(SetRingCommand.build(this), "Create or edit custom Fishing Rings");
            commands.register(SetRodCommand.build(this), "Convert a fishing rod into a MopoRngFishing Rod");

            commands.register(
                    Commands.literal("rings")
                            .requires(src -> src.getSender().hasPermission("moporngfishing.rings"))
                            .executes(ctx -> {
                                Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                if (player != null) {
                                    new RingsGui(this, player.getUniqueId(), player.getName()).open(player);
                                }
                                return Command.SINGLE_SUCCESS;
                            })
                            .then(CommandFallbacks.invalidSubcommand(s -> Messages.send(s, "<red>Usage: <yellow>/rings")))
                            .build(),
                    "Open your Fishing Rings GUI"
            );

            commands.register(
                    Commands.literal("skills")
                            .requires(src -> src.getSender().hasPermission("moporngfishing.skills"))
                            .executes(ctx -> {
                                Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                if (player != null) {
                                    new SkillTreeGui(this).open(player);
                                }
                                return Command.SINGLE_SUCCESS;
                            })
                            .then(CommandFallbacks.invalidSubcommand(s -> Messages.send(s, "<red>Usage: <yellow>/skills")))
                            .build(),
                    "Open your held Fishing Rod Skill Tree",
                    List.of("skilltree")
            );

            commands.register(
                    Commands.literal("rebirth")
                            .requires(src -> src.getSender().hasPermission("moporngfishing.rebirth"))
                            .executes(ctx -> {
                                Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                if (player != null) {
                                    new RebirthGui(this).open(player);
                                }
                                return Command.SINGLE_SUCCESS;
                            })
                            .then(CommandFallbacks.invalidSubcommand(s -> Messages.send(s, "<red>Usage: <yellow>/rebirth")))
                            .build(),
                    "Open the Fishing Rebirth GUI"
            );

            commands.register(
                    Commands.literal("sellfish")
                            .requires(src -> src.getSender().hasPermission("moporngfishing.sell"))
                            .executes(ctx -> {
                                Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                if (player != null) {
                                    economyManager.sellAll(player);
                                }
                                return Command.SINGLE_SUCCESS;
                            })
                            .then(Commands.literal("hand").executes(ctx -> {
                                Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                if (player != null) {
                                    economyManager.sellHand(player);
                                }
                                return Command.SINGLE_SUCCESS;
                            }))
                            .then(Commands.literal("all").executes(ctx -> {
                                Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                if (player != null) {
                                    economyManager.sellAll(player);
                                }
                                return Command.SINGLE_SUCCESS;
                            }))
                            .then(CommandFallbacks.invalidSubcommand(s -> Messages.send(s, "<red>Usage: <yellow>/sellfish [hand|all]")))
                            .build(),
                    "Sell caught fishing drops"
            );
        });
    }

    public void reloadAll() {
        reloadConfig();
        PermissionUtil.clearCache();
        rarityManager.load();
        mutationManager.load();
        lootPoolManager.load();
        rodSkillManager.load();
        rebirthManager.load();
        playerDataManager.reloadConfigValues();
        ringManager.reloadConfigValues();
        ringManager.loadPresets();
        statsCalculator.reloadConfigValues();
        if (fishingListener != null) {
            fishingListener.reloadConfigValues();
        }
    }

    public static MopoRngFishing getInstance() { return instance; }
    public RNGManager getRngManager() { return rngManager; }
    public BufferManager getBufferManager() { return bufferManager; }
    public RarityManager getRarityManager() { return rarityManager; }
    public MutationManager getMutationManager() { return mutationManager; }
    public LootPoolManager getLootPoolManager() { return lootPoolManager; }
    public PlayerDataManager getPlayerDataManager() { return playerDataManager; }
    public EconomyManager getEconomyManager() { return economyManager; }
    public RingManager getRingManager() { return ringManager; }
    public RodSkillManager getRodSkillManager() { return rodSkillManager; }
    public StatsCalculator getStatsCalculator() { return statsCalculator; }
    public RebirthManager getRebirthManager() { return rebirthManager; }
    public FishingManager getFishingManager() { return fishingManager; }
}
