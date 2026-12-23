package mopo.mopoDungeons.gui;

import agent.agentLib.gui.PaginatedGui;
import agent.agentLib.items.CreateItem;
import mopo.mopoDungeons.MopoDungeons;
import mopo.mopoDungeons.model.DungeonDefinition;
import mopo.mopoDungeons.model.FloorDefinition;
import mopo.mopoDungeons.model.RoomEntry;
import mopo.mopoDungeons.model.RoomRole;
import mopo.mopoDungeons.structure.ParsedStructureTemplate;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Displays every schematic across ALL floors of a dungeon as pieces of PAPER.
 */
public class DungeonSchematicsOverviewGui extends PaginatedGui<DungeonSchematicsOverviewGui.FloorRoomRef> {
    public record FloorRoomRef(FloorDefinition floor, RoomEntry entry) {}

    private final MopoDungeons plugin;
    private final DungeonDefinition dungeon;

    public DungeonSchematicsOverviewGui(MopoDungeons plugin, DungeonDefinition dungeon) {
        super(54, "<gold>All Schematics: <white>" + dungeon.getId());
        this.plugin = plugin;
        this.dungeon = dungeon;
    }

    @Override
    protected List<FloorRoomRef> getEntries(Player player) {
        List<FloorRoomRef> list = new ArrayList<>();
        for (FloorDefinition floor : dungeon.getFloors().values()) {
            for (RoomEntry entry : floor.getRoomPool()) {
                list.add(new FloorRoomRef(floor, entry));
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
    protected ItemStack renderEntry(Player player, FloorRoomRef ref) {
        FloorDefinition floor = ref.floor();
        RoomEntry entry = ref.entry();
        double pct = floor.getSpawnChancePercent(entry);
        ParsedStructureTemplate tpl = plugin.getStructureRepository().loadTemplate(entry.getStructureKey());

        List<String> lore = new ArrayList<>();
        lore.add("<dark_gray>Floor: " + floor.getDisplayName() + " <dark_gray>(" + floor.getId() + ")");
        lore.add("<dark_gray>Structure: <white>" + entry.getStructureKey());
        lore.add("<gray>Role: " + entry.getRole().getFormattedName());
        lore.add("<gray>Weight: <yellow>" + GuiHelper.FMT_1.format(entry.getWeight())
                + " <dark_gray>(" + GuiHelper.FMT_1.format(pct) + "% in role)");
        if (tpl != null) {
            lore.add("<gray>Size: <white>" + tpl.getSize().getBlockX() + "x" + tpl.getSize().getBlockY() + "x" + tpl.getSize().getBlockZ());
            lore.add("<gray>Doors: <aqua>" + tpl.getDoorJigsaws(plugin.getConfigManager().getDoorJigsawTags()).size()
                    + " <gray>| Containers: <gold>" + tpl.getContainers().size());
        } else {
            lore.add("<red>Warning: Structure failed to load!");
        }
        lore.add("");
        lore.add("<yellow>Click to edit this room entry!");

        ItemStack paper = CreateItem.createItem(Material.PAPER, "<white><bold>" + entry.getDisplayName(), lore);
        if (entry.getRole() == RoomRole.BOSS || entry.getRole() == RoomRole.START) {
            CreateItem.glowItem(paper);
        }
        return paper;
    }

    @Override
    protected void onEntryClick(Player player, FloorRoomRef ref, InventoryClickEvent event) {
        new RoomEntryEditorGui(plugin, dungeon, ref.floor(), ref.entry()).open(player);
    }

    @Override
    protected void buildControls(Player player) {
        setItem(45, GuiHelper.backButton(), e -> new DungeonEditorGui(plugin, dungeon).open(player));
    }
}
