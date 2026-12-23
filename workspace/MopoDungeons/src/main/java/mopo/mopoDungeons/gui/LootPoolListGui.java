package mopo.mopoDungeons.gui;

import agent.agentLib.gui.PaginatedGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import mopo.mopoDungeons.MopoDungeons;
import mopo.mopoDungeons.model.LootPool;
import mopo.mopoDungeons.structure.StructureRepository;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class LootPoolListGui extends PaginatedGui<LootPool> {
    private final MopoDungeons plugin;

    public LootPoolListGui(MopoDungeons plugin) {
        super(54, "<yellow><bold>Loot Pools");
        this.plugin = plugin;
    }

    @Override
    protected List<LootPool> getEntries(Player player) {
        return new ArrayList<>(plugin.getStorage().getLootPools());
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
    protected ItemStack renderEntry(Player player, LootPool pool) {
        return CreateItem.createItem(
                Material.CHEST,
                pool.getDisplayName(),
                List.of(
                        "<dark_gray>ID: <white>" + pool.getId(),
                        "<gray>Items: <yellow>" + pool.getEntries().size(),
                        "<gray>Rolls: <white>" + pool.getMinRolls() + "-" + pool.getMaxRolls(),
                        "<gray>Vanilla Scatter: " + (pool.isVanillaScatter() ? "<green>ON" : "<red>OFF"),
                        "<gray>Stack Splitting: " + (pool.isSplitStacks() ? "<green>ON" : "<red>OFF"),
                        "",
                        "<yellow>Click to edit loot pool!"
                )
        );
    }

    @Override
    protected void onEntryClick(Player player, LootPool pool, InventoryClickEvent event) {
        new LootPoolEditorGui(plugin, pool).open(player);
    }

    @Override
    protected void buildControls(Player player) {
        setItem(45, GuiHelper.backButton(), e -> new MasterDungeonAdminGui(plugin).open(player));
        setItem(53, CreateItem.createItem(
                Material.EMERALD,
                "<green><bold>+ Create Loot Pool"
        ), e -> {
            player.closeInventory();
            plugin.getChatPromptManager().prompt(player, "<gold>Enter new loot pool ID:", input -> {
                String id = StructureRepository.sanitizeName(input);
                if (id.isEmpty() || plugin.getStorage().getLootPool(id) != null) {
                    Messages.send(player, "<red>Invalid or duplicate loot pool ID.");
                    new LootPoolListGui(plugin).open(player);
                    return;
                }
                LootPool pool = new LootPool(id, "<gold>" + id, 3, 6, true, true);
                plugin.getStorage().getLootPoolsMap().put(id, pool);
                plugin.getStorage().saveLootPools(false);
                new LootPoolEditorGui(plugin, pool).open(player);
            }, () -> new LootPoolListGui(plugin).open(player));
        });
    }
}
