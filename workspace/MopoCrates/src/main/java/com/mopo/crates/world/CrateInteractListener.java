package com.mopo.crates.world;

import com.mopo.crates.MopoCratesPlugin;
import com.mopo.crates.gui.CrateRewardPreviewGui;
import com.mopo.crates.model.CrateDefinition;
import com.mopo.crates.model.CrateModelDef;
import com.mopo.crates.model.PlacedCrate;
import agent.agentLib.messages.Messages;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

public class CrateInteractListener implements Listener {
    private final MopoCratesPlugin plugin;

    public CrateInteractListener(MopoCratesPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Entity entity = event.getRightClicked();
        if (!(entity instanceof Interaction)) return;
        String placedId = entity.getPersistentDataContainer().get(plugin.renderer().placedIdKey(), PersistentDataType.STRING);
        if (placedId == null) return;
        event.setCancelled(true);

        DisplayModelRenderer.SpawnedCrateInstance inst = plugin.renderer().getInstance(placedId);
        if (inst == null) return;
        CrateDefinition crate = plugin.registry().getCrate(inst.placed.crateId).orElse(null);
        if (crate == null) return;
        plugin.openingService().tryOpenCrate(event.getPlayer(), crate, inst, false);
    }

    @EventHandler
    public void onLeftClick(EntityDamageByEntityEvent event) {
        Entity entity = event.getEntity();
        if (!(entity instanceof Interaction)) return;
        String placedId = entity.getPersistentDataContainer().get(plugin.renderer().placedIdKey(), PersistentDataType.STRING);
        if (placedId == null) return;
        event.setCancelled(true);
        if (!(event.getDamager() instanceof Player player)) return;

        DisplayModelRenderer.SpawnedCrateInstance inst = plugin.renderer().getInstance(placedId);
        if (inst == null) return;
        CrateDefinition crate = plugin.registry().getCrate(inst.placed.crateId).orElse(null);
        if (crate == null) return;
        new CrateRewardPreviewGui(plugin, crate).open(player);
    }

    private PlacedCrate findBaseBlockCrate(Block block) {
        if (block == null) return null;
        String wName = block.getWorld().getName();
        int bx = block.getX();
        int by = block.getY();
        int bz = block.getZ();
        for (PlacedCrate pc : plugin.registry().getPlacedCrates()) {
            if (!pc.isAtBlock(wName, bx, by, bz)) continue;
            CrateDefinition c = plugin.registry().getCrate(pc.crateId).orElse(null);
            if (c == null) continue;
            CrateModelDef m = plugin.registry().getModel(c.modelId).orElse(null);
            if (m != null && m.baseBlockEnabled) {
                return pc;
            }
        }
        return null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onBlockInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (block == null) return;
        PlacedCrate pc = findBaseBlockCrate(block);
        if (pc == null) return;

        event.setCancelled(true);
        event.setUseInteractedBlock(Event.Result.DENY);
        if (event.getHand() != EquipmentSlot.HAND) return;

        CrateDefinition crate = plugin.registry().getCrate(pc.crateId).orElse(null);
        if (crate == null) return;
        DisplayModelRenderer.SpawnedCrateInstance inst = plugin.renderer().getInstance(pc.id);
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            plugin.openingService().tryOpenCrate(event.getPlayer(), crate, inst, false);
        } else if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            new CrateRewardPreviewGui(plugin, crate).open(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        PlacedCrate pc = findBaseBlockCrate(event.getBlock());
        if (pc == null) return;
        event.setCancelled(true);
        if (event.getPlayer().hasPermission("mopocrates.admin")) {
            Messages.send(event.getPlayer(), "<yellow>Use <gold>/crates admin remove <yellow>to remove this crate.");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(b -> findBaseBlockCrate(b) != null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(b -> findBaseBlockCrate(b) != null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (containsCrateBlock(event.getBlocks())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (containsCrateBlock(event.getBlocks())) {
            event.setCancelled(true);
        }
    }

    private boolean containsCrateBlock(List<Block> blocks) {
        for (Block b : blocks) {
            if (findBaseBlockCrate(b) != null) return true;
        }
        return false;
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        plugin.renderer().spawnForChunk(event.getWorld(), event.getChunk().getX(), event.getChunk().getZ());
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) {
        plugin.renderer().despawnForChunk(event.getWorld(), event.getChunk().getX(), event.getChunk().getZ());
    }
}
