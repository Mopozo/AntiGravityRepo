package mopo.mopoDungeons.gui;

import agent.agentLib.gui.PaginatedGui;
import agent.agentLib.items.CreateItem;
import mopo.mopoDungeons.MopoDungeons;
import mopo.mopoDungeons.model.DungeonDefinition;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class DungeonSelectorGui extends PaginatedGui<DungeonDefinition> {
    private final MopoDungeons plugin;

    public DungeonSelectorGui(MopoDungeons plugin) {
        super(54, "<gold><bold>Select a Dungeon");
        this.plugin = plugin;
    }

    @Override
    protected List<DungeonDefinition> getEntries(Player player) {
        List<DungeonDefinition> list = new ArrayList<>();
        for (DungeonDefinition d : plugin.getStorage().getDungeons()) {
            if (d.isEnabled() || player.hasPermission("mopodungeons.admin")) {
                list.add(d);
            }
        }
        return list;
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
    protected ItemStack renderEntry(Player player, DungeonDefinition dungeon) {
        List<String> lore = new ArrayList<>(dungeon.getDescription());
        lore.add("");
        lore.add("<gray>Floors: <yellow>" + dungeon.getFloors().size());
        lore.add("<yellow>Click to choose a floor!");
        return CreateItem.createItem(dungeon.getIcon(), dungeon.getDisplayName(), lore);
    }

    @Override
    protected void onEntryClick(Player player, DungeonDefinition dungeon, InventoryClickEvent event) {
        new FloorSelectorGui(plugin, dungeon).open(player);
    }

    @Override
    protected void buildControls(Player player) {
        if (player.hasPermission("mopodungeons.admin")) {
            setItem(53, CreateItem.createItem(
                    Material.NETHER_STAR,
                    "<dark_red><bold>Admin Master Editor",
                    "<gray>Open the dungeon admin editor."
            ), e -> new MasterDungeonAdminGui(plugin).open(player));
        }
    }
}
