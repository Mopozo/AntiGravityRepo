package mopo.mopoDungeons.structure;

import agent.agentLib.items.Items;
import agent.agentLib.messages.Messages;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public class SelectionListener implements Listener {
    private final JavaPlugin plugin;
    private final SelectionManager selectionManager;

    public SelectionListener(JavaPlugin plugin, SelectionManager selectionManager) {
        this.plugin = plugin;
        this.selectionManager = selectionManager;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        ItemStack item = event.getItem();
        if (item == null || !Items.getBoolean(item, plugin, MarkerItemHelper.WAND_KEY, false)) return;

        Player player = event.getPlayer();
        if (!player.hasPermission("mopodungeons.structure") && !player.hasPermission("mopodungeons.admin")) {
            return;
        }

        Block block = event.getClickedBlock();
        if (block == null) return;

        event.setCancelled(true);
        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            selectionManager.setPos1(player.getUniqueId(), block.getLocation());
            SelectionManager.Selection sel = selectionManager.get(player.getUniqueId());
            Messages.sendActionBar(player, "<gold>Pos1 set: <white>" + block.getX() + ", " + block.getY() + ", " + block.getZ()
                    + (sel != null && sel.isComplete() ? " <gray>| " + sel.describeSize() : ""));
        } else if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            selectionManager.setPos2(player.getUniqueId(), block.getLocation());
            SelectionManager.Selection sel = selectionManager.get(player.getUniqueId());
            Messages.sendActionBar(player, "<gold>Pos2 set: <white>" + block.getX() + ", " + block.getY() + ", " + block.getZ()
                    + (sel != null && sel.isComplete() ? " <gray>| " + sel.describeSize() : ""));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        selectionManager.clear(event.getPlayer().getUniqueId());
    }
}
