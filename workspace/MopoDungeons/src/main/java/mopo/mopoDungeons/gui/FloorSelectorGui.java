package mopo.mopoDungeons.gui;

import agent.agentLib.gui.PaginatedGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import mopo.mopoDungeons.MopoDungeons;
import mopo.mopoDungeons.model.DungeonDefinition;
import mopo.mopoDungeons.model.FloorDefinition;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class FloorSelectorGui extends PaginatedGui<FloorDefinition> {
    private final MopoDungeons plugin;
    private final DungeonDefinition dungeon;

    public FloorSelectorGui(MopoDungeons plugin, DungeonDefinition dungeon) {
        super(54, dungeon.getDisplayName() + " <gray>- Floors");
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
                        "<gray>Rooms: <aqua>" + floor.getMinRooms() + "-" + floor.getMaxRooms(),
                        "<gray>Max Party: <yellow>" + floor.getMaxPartySize(),
                        "<gray>Time Limit: <white>" + Messages.timeToStringShort(floor.getTimeLimitSeconds()),
                        "<gray>Mob Scaling: <red>" + GuiHelper.FMT_2.format(floor.getMobHealthMultiplier()) + "x HP",
                        "",
                        "<green>Click to enter this floor!"
                )
        );
    }

    @Override
    protected void onEntryClick(Player player, FloorDefinition floor, InventoryClickEvent event) {
        player.closeInventory();
        plugin.getRunManager().startRun(player, dungeon, floor);
    }

    @Override
    protected void buildControls(Player player) {
        setItem(45, GuiHelper.backButton(), e -> new DungeonSelectorGui(plugin).open(player));
    }
}
