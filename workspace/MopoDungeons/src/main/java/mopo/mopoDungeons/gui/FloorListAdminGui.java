package mopo.mopoDungeons.gui;

import agent.agentLib.gui.PaginatedGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import mopo.mopoDungeons.MopoDungeons;
import mopo.mopoDungeons.model.DungeonDefinition;
import mopo.mopoDungeons.model.FloorDefinition;
import mopo.mopoDungeons.structure.StructureRepository;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class FloorListAdminGui extends PaginatedGui<FloorDefinition> {
    private final MopoDungeons plugin;
    private final DungeonDefinition dungeon;

    public FloorListAdminGui(MopoDungeons plugin, DungeonDefinition dungeon) {
        super(54, "<aqua>Floors: <white>" + dungeon.getId());
        this.plugin = plugin;
        this.dungeon = dungeon;
    }

    @Override
    protected List<FloorDefinition> getEntries(Player player) {
        return new ArrayList<>(dungeon.getFloors().values());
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
    protected ItemStack renderEntry(Player player, FloorDefinition floor) {
        return CreateItem.createItem(
                floor.getIcon(),
                floor.getDisplayName(),
                List.of(
                        "<dark_gray>ID: <white>" + floor.getId(),
                        "<gray>Rooms: <yellow>" + floor.getMinRooms() + "-" + floor.getMaxRooms() + " <dark_gray>(depth " + floor.getMaxDepth() + ")",
                        "<gray>Room Pool: <aqua>" + floor.getRoomPool().size() + " schematics",
                        "<gray>Loot Pool: <gold>" + (floor.getDefaultLootPoolId().isEmpty() ? "None" : floor.getDefaultLootPoolId()),
                        "<gray>Mob Pool: <red>" + (floor.getDefaultMobPoolId().isEmpty() ? "None" : floor.getDefaultMobPoolId()),
                        "<gray>Boss: <dark_red>" + (floor.getBossMobId().isEmpty() ? "None" : floor.getBossMobId()),
                        "",
                        "<yellow>Click to edit floor!"
                )
        );
    }

    @Override
    protected void onEntryClick(Player player, FloorDefinition floor, InventoryClickEvent event) {
        new FloorEditorGui(plugin, dungeon, floor).open(player);
    }

    @Override
    protected void buildControls(Player player) {
        setItem(45, GuiHelper.backButton(), e -> new DungeonEditorGui(plugin, dungeon).open(player));
        setItem(53, CreateItem.createItem(
                Material.EMERALD,
                "<green><bold>+ Add Floor",
                "<gray>Create a new floor in this dungeon."
        ), e -> {
            player.closeInventory();
            plugin.getChatPromptManager().prompt(player, "<gold>Enter new floor ID (e.g. floor_3):", input -> {
                String id = StructureRepository.sanitizeName(input);
                if (id.isEmpty() || dungeon.getFloor(id) != null) {
                    Messages.send(player, "<red>Invalid or duplicate floor ID.");
                    new FloorListAdminGui(plugin, dungeon).open(player);
                    return;
                }
                int nextNum = dungeon.getFloors().size() + 1;
                FloorDefinition floor = new FloorDefinition(id, "<yellow>Floor " + nextNum, nextNum);
                dungeon.addFloor(floor);
                plugin.getStorage().saveDungeon(dungeon, false);
                new FloorEditorGui(plugin, dungeon, floor).open(player);
            }, () -> new FloorListAdminGui(plugin, dungeon).open(player));
        });
    }
}
