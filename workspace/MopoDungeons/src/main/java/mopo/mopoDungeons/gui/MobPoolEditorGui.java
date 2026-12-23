package mopo.mopoDungeons.gui;

import agent.agentLib.gui.PaginatedGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import mopo.mopoDungeons.MopoDungeons;
import mopo.mopoDungeons.model.MobPool;
import mopo.mopoDungeons.model.MobPoolEntry;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class MobPoolEditorGui extends PaginatedGui<MobPoolEntry> {
    private final MopoDungeons plugin;
    private final MobPool pool;

    public MobPoolEditorGui(MopoDungeons plugin, MobPool pool) {
        super(54, "<gold>Edit Mob Pool: <white>" + pool.getId());
        this.plugin = plugin;
        this.pool = pool;
    }

    @Override
    protected List<MobPoolEntry> getEntries(Player player) {
        return new ArrayList<>(pool.getEntries());
    }

    @Override
    protected int[] getContentSlots() {
        return GuiHelper.CONTENT_SLOTS_54;
    }

    @Override
    protected void buildBackground(Player player) {
        fillBorder(GuiHelper.borderGlass());
    }

    @Override
    protected ItemStack renderEntry(Player player, MobPoolEntry entry) {
        double pct = pool.getTotalWeight() > 0 ? (entry.getWeight() / pool.getTotalWeight()) * 100.0 : 0.0;
        return CreateItem.createItem(
                Material.ZOMBIE_SPAWN_EGG,
                "<red>" + entry.getMobId(),
                List.of(
                        "<gray>Weight: <yellow>" + GuiHelper.FMT_1.format(entry.getWeight()) + " <dark_gray>(" + GuiHelper.FMT_1.format(pct) + "%)",
                        "<gray>Count: <white>" + entry.getMinCount() + " - " + entry.getMaxCount(),
                        "",
                        "<yellow>Left/Right: <white>Weight +/-1 <dark_gray>(Shift: +/-5)",
                        "<yellow>Middle: <white>Max Count +1",
                        "<red>Shift+Drop: <white>Remove"
                )
        );
    }

    @Override
    protected void onEntryClick(Player player, MobPoolEntry entry, InventoryClickEvent event) {
        if (event.getClick() == ClickType.CONTROL_DROP) {
            pool.getEntries().remove(entry);
            plugin.getStorage().saveMobPools(false);
            refresh(player);
            return;
        }
        if (event.getClick() == ClickType.MIDDLE) {
            entry.setMaxCount(entry.getMaxCount() >= 5 ? 1 : entry.getMaxCount() + 1);
            plugin.getStorage().saveMobPools(false);
            refresh(player);
            return;
        }
        double step = event.isShiftClick() ? 5.0 : 1.0;
        entry.setWeight(entry.getWeight() + (event.isLeftClick() ? step : -step));
        plugin.getStorage().saveMobPools(false);
        refresh(player);
    }

    @Override
    protected void buildControls(Player player) {
        setItem(45, GuiHelper.backButton(), e -> new MobPoolListGui(plugin).open(player));
        setItem(52, CreateItem.createItem(
                Material.EMERALD,
                "<green><bold>+ Add Mob Entry",
                "<gray>Enter an existing custom mob ID."
        ), e -> {
            player.closeInventory();
            plugin.getChatPromptManager().prompt(player, "<gold>Enter custom mob ID to add:", input -> {
                String id = input.trim().toLowerCase();
                if (plugin.getStorage().getCustomMob(id) == null) {
                    Messages.send(player, "<red>Custom mob not found: " + id);
                } else {
                    pool.getEntries().add(new MobPoolEntry(id, 10.0, 1, 2));
                    plugin.getStorage().saveMobPools(false);
                }
                new MobPoolEditorGui(plugin, pool).open(player);
            }, () -> new MobPoolEditorGui(plugin, pool).open(player));
        });
        setItem(53, CreateItem.createItem(
                Material.TNT,
                "<red><bold>Delete Pool",
                "<gray>Shift-Click to delete."
        ), e -> {
            if (!e.isShiftClick()) {
                Messages.send(player, "<red>Hold Shift + Click to confirm deletion.");
                return;
            }
            plugin.getStorage().getMobPoolsMap().remove(pool.getId());
            plugin.getStorage().saveMobPools(false);
            new MobPoolListGui(plugin).open(player);
        });
    }
}
