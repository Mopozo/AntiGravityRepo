package mopo.mopoDungeons.instance;

import agent.agentLib.items.Items;
import mopo.mopoDungeons.generation.MobSpawner;
import mopo.mopoDungeons.generation.VanillaLootPlacer;
import mopo.mopoDungeons.model.CustomMobDefinition;
import mopo.mopoDungeons.model.LootPool;
import mopo.mopoDungeons.party.PartyManager;
import mopo.mopoDungeons.storage.ConfigManager;
import mopo.mopoDungeons.storage.DungeonStorage;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BlockVector;

import java.util.List;
import java.util.Random;
import java.util.UUID;

public class RunListener implements Listener {
    private final JavaPlugin plugin;
    private final RunManager runManager;
    private final InstanceWorldManager worldManager;
    private final PartyManager partyManager;
    private final DungeonStorage storage;
    private final ConfigManager config;
    private final Random random = new Random();

    public RunListener(
            JavaPlugin plugin,
            RunManager runManager,
            InstanceWorldManager worldManager,
            PartyManager partyManager,
            DungeonStorage storage,
            ConfigManager config
    ) {
        this.plugin = plugin;
        this.runManager = runManager;
        this.worldManager = worldManager;
        this.partyManager = partyManager;
        this.storage = storage;
        this.config = config;
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        String runIdStr = pdc.get(Items.cachedKey(plugin, MobSpawner.KEY_RUN_ID), PersistentDataType.STRING);
        if (runIdStr == null) return;

        UUID runId;
        try {
            runId = UUID.fromString(runIdStr);
        } catch (IllegalArgumentException ignored) {
            return;
        }
        DungeonRun run = runManager.getRunById(runId);
        if (run == null || run.isEnding()) return;

        // Custom mob drop pool
        String mobId = pdc.get(Items.cachedKey(plugin, MobSpawner.KEY_MOB_ID), PersistentDataType.STRING);
        if (mobId != null) {
            CustomMobDefinition mobDef = storage.getCustomMob(mobId);
            if (mobDef != null && mobDef.getDropLootPoolId() != null && !mobDef.getDropLootPoolId().isBlank()) {
                LootPool dropPool = storage.getLootPool(mobDef.getDropLootPoolId());
                if (dropPool != null) {
                    List<ItemStack> extras = VanillaLootPlacer.rollItems(dropPool, random);
                    event.getDrops().addAll(extras);
                }
            }
        }

        run.incrementKilledMobs();
        int isBoss = pdc.getOrDefault(Items.cachedKey(plugin, MobSpawner.KEY_IS_BOSS), PersistentDataType.INTEGER, 0);
        if (isBoss == 1) {
            run.setBossDefeated(true);
            runManager.completeRun(run);
            return;
        }

        if (!run.isBossSpawned() && run.getTotalMobs() > 0 && run.getKilledMobs() >= run.getTotalMobs()) {
            runManager.completeRun(run);
            return;
        }
        runManager.updateBossBar(run);
    }

    @EventHandler
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        DungeonRun run = runManager.getRun(player);
        if (run == null) return;

        InventoryHolder holder = event.getInventory().getHolder(false);
        if (holder instanceof Container container) {
            Block b = container.getBlock();
            if (run.markChestOpened(new BlockVector(b.getX(), b.getY(), b.getZ()))) {
                runManager.updateBossBar(run);
            }
        }
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (runManager.getRun(player) == null) return;
        if (config.isKeepInventoryInDungeon()) {
            event.setKeepInventory(true);
            event.setKeepLevel(true);
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
    }

    @EventHandler
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        DungeonRun run = runManager.getRun(event.getPlayer());
        if (run != null && run.getSpawnLocation() != null && !run.isEnding()) {
            event.setRespawnLocation(run.getSpawnLocation());
        }
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        if (!config.isProtectDungeonBlocks()) return;
        if (worldManager.isInstanceWorld(event.getBlock().getWorld())
                && !event.getPlayer().hasPermission("mopodungeons.admin")) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!config.isProtectDungeonBlocks()) return;
        if (worldManager.isInstanceWorld(event.getBlock().getWorld())
                && !event.getPlayer().hasPermission("mopodungeons.admin")) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        if (worldManager.isInstanceWorld(event.getLocation().getWorld())
                && event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.NATURAL) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        runManager.leaveRun(player);
        partyManager.handleQuit(player.getUniqueId());
    }
}
