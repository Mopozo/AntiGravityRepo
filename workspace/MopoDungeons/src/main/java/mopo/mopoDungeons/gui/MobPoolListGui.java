package mopo.mopoDungeons.gui;

import agent.agentLib.gui.PaginatedGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import mopo.mopoDungeons.MopoDungeons;
import mopo.mopoDungeons.model.MobPool;
import mopo.mopoDungeons.structure.StructureRepository;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class MobPoolListGui extends PaginatedGui<MobPool> {
    private final MopoDungeons plugin;

    public MobPoolListGui(MopoDungeons plugin) {
        super(54, "<gold><bold>Mob Pools");
        this.plugin = plugin;
    }

    @Override
    protected List<MobPool> getEntries(Player player) {
        return new ArrayList<>(plugin.getStorage().getMobPools());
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
    protected ItemStack renderEntry(Player player, MobPool pool) {
        return CreateItem.createItem(
                Material.SPAWNER,
                pool.getDisplayName(),
                List.of(
                        "<dark_gray>ID: <white>" + pool.getId(),
                        "<gray>Entries: <yellow>" + pool.getEntries().size(),
                        "",
                        "<yellow>Click to edit mob pool!"
                )
        );
    }

    @Override
    protected void onEntryClick(Player player, MobPool pool, InventoryClickEvent event) {
        new MobPoolEditorGui(plugin, pool).open(player);
    }

    @Override
    protected void buildControls(Player player) {
        setItem(45, GuiHelper.backButton(), e -> new MobHubGui(plugin).open(player));
        setItem(53, CreateItem.createItem(
                Material.EMERALD,
                "<green><bold>+ Create Mob Pool"
        ), e -> {
            player.closeInventory();
            plugin.getChatPromptManager().prompt(player, "<gold>Enter new mob pool ID:", input -> {
                String id = StructureRepository.sanitizeName(input);
                if (id.isEmpty() || plugin.getStorage().getMobPool(id) != null) {
                    Messages.send(player, "<red>Invalid or duplicate mob pool ID.");
                    new MobPoolListGui(plugin).open(player);
                    return;
                }
                MobPool pool = new MobPool(id, "<red>" + id);
                plugin.getStorage().getMobPoolsMap().put(id, pool);
                plugin.getStorage().saveMobPools(false);
                new MobPoolEditorGui(plugin, pool).open(player);
            }, () -> new MobPoolListGui(plugin).open(player));
        });
    }
}
