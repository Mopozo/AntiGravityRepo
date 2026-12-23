package mopo.mopoDungeons.gui;

import agent.agentLib.gui.PaginatedGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import mopo.mopoDungeons.MopoDungeons;
import mopo.mopoDungeons.model.DungeonDefinition;
import mopo.mopoDungeons.structure.StructureRepository;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class DungeonListAdminGui extends PaginatedGui<DungeonDefinition> {
    private final MopoDungeons plugin;

    public DungeonListAdminGui(MopoDungeons plugin) {
        super(54, "<gold><bold>Dungeons Manager");
        this.plugin = plugin;
    }

    @Override
    protected List<DungeonDefinition> getEntries(Player player) {
        return new ArrayList<>(plugin.getStorage().getDungeons());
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
        List<String> lore = new ArrayList<>();
        lore.add("<dark_gray>ID: <white>" + dungeon.getId());
        lore.add("<gray>Status: " + (dungeon.isEnabled() ? "<green>Enabled" : "<red>Disabled"));
        lore.add("<gray>Floors: <yellow>" + dungeon.getFloors().size());
        lore.add("<gray>Total Room Entries: <aqua>" + dungeon.getTotalRoomEntries());
        lore.add("");
        lore.add("<yellow>Click to edit dungeon!");
        return CreateItem.createItem(dungeon.getIcon(), dungeon.getDisplayName(), lore);
    }

    @Override
    protected void onEntryClick(Player player, DungeonDefinition dungeon, InventoryClickEvent event) {
        new DungeonEditorGui(plugin, dungeon).open(player);
    }

    @Override
    protected void buildControls(Player player) {
        setItem(45, GuiHelper.backButton(), e -> new MasterDungeonAdminGui(plugin).open(player));
        setItem(53, CreateItem.createItem(
                Material.EMERALD,
                "<green><bold>+ Create Dungeon",
                "<gray>Create a new customizable dungeon."
        ), e -> {
            player.closeInventory();
            plugin.getChatPromptManager().prompt(player, "<gold>Enter new dungeon ID <gray>(or 'cancel'):", input -> {
                String id = StructureRepository.sanitizeName(input);
                if (id.isEmpty()) {
                    Messages.send(player, "<red>Invalid dungeon ID.");
                    new DungeonListAdminGui(plugin).open(player);
                    return;
                }
                if (plugin.getStorage().getDungeon(id) != null) {
                    Messages.send(player, "<red>A dungeon with ID '" + id + "' already exists.");
                    new DungeonListAdminGui(plugin).open(player);
                    return;
                }
                DungeonDefinition created = new DungeonDefinition(id, "<gold>" + id);
                plugin.getStorage().getDungeonsMap().put(id, created);
                plugin.getStorage().saveDungeon(created, false);
                Messages.send(player, "<green>Created dungeon <white>" + id + "<green>!");
                new DungeonEditorGui(plugin, created).open(player);
            }, () -> new DungeonListAdminGui(plugin).open(player));
        });
    }
}
