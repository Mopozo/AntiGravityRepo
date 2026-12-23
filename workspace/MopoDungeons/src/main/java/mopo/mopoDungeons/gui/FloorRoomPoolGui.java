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
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Displays every schematic in a floor's room pool as Material.PAPER with live weight/chance controls.
 */
public class FloorRoomPoolGui extends PaginatedGui<RoomEntry> {
    private final MopoDungeons plugin;
    private final DungeonDefinition dungeon;
    private final FloorDefinition floor;

    public FloorRoomPoolGui(MopoDungeons plugin, DungeonDefinition dungeon, FloorDefinition floor) {
        super(54, "<gold>Room Pool: <white>" + floor.getId());
        this.plugin = plugin;
        this.dungeon = dungeon;
        this.floor = floor;
    }

    @Override
    protected List<RoomEntry> getEntries(Player player) {
        return new ArrayList<>(floor.getRoomPool());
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
    protected ItemStack renderEntry(Player player, RoomEntry entry) {
        double pct = floor.getSpawnChancePercent(entry);
        ParsedStructureTemplate tpl = plugin.getStructureRepository().loadTemplate(entry.getStructureKey());

        List<String> lore = new ArrayList<>();
        lore.add("<dark_gray>Key: <white>" + entry.getStructureKey());
        lore.add("<gray>Role: " + entry.getRole().getFormattedName());
        lore.add("<gray>Weight: <yellow>" + GuiHelper.FMT_1.format(entry.getWeight())
                + " <dark_gray>(" + GuiHelper.FMT_1.format(pct) + "% in role)");
        lore.add("<gray>Count: <white>" + entry.getMinCount() + " - " + (entry.getMaxCount() < 0 ? "∞" : entry.getMaxCount())
                + " <gray>| Rotate: " + (entry.isAllowRotation() ? "<green>Yes" : "<red>No"));
        if (tpl != null) {
            lore.add("<gray>Size: <white>" + tpl.getSize().getBlockX() + "x" + tpl.getSize().getBlockY() + "x" + tpl.getSize().getBlockZ()
                    + " <gray>| Doors: <aqua>" + tpl.getDoorJigsaws(plugin.getConfigManager().getDoorJigsawTags()).size());
            lore.add("<gray>Mob Markers: <red>" + tpl.countMatchingJigsaws(plugin.getConfigManager().getMobJigsawTags())
                    + " <gray>| Containers: <gold>" + tpl.getContainers().size());
        } else {
            lore.add("<red>⚠ Structure not found!");
        }
        if (entry.getCustomMobMarkerBlock() != null) {
            lore.add("<gray>Mob Marker Block: <white>" + entry.getCustomMobMarkerBlock().name());
        }
        lore.add("");
        lore.add("<yellow>Left/Right: <white>Weight +/-1 <dark_gray>(Shift: +/-10)");
        lore.add("<yellow>Middle / Drop (Q): <white>Full Room Editor");

        ItemStack paper = CreateItem.createItem(Material.PAPER, "<white><bold>" + entry.getDisplayName(), lore);
        if (entry.getRole() == RoomRole.BOSS || entry.getRole() == RoomRole.START) {
            CreateItem.glowItem(paper);
        }
        return paper;
    }

    @Override
    protected void onEntryClick(Player player, RoomEntry entry, InventoryClickEvent event) {
        ClickType click = event.getClick();
        if (click == ClickType.MIDDLE || click == ClickType.DROP || click == ClickType.CONTROL_DROP) {
            new RoomEntryEditorGui(plugin, dungeon, floor, entry).open(player);
            return;
        }
        double step = event.isShiftClick() ? 10.0 : 1.0;
        if (event.isLeftClick()) {
            entry.setWeight(entry.getWeight() + step);
        } else if (event.isRightClick()) {
            entry.setWeight(Math.max(0.5, entry.getWeight() - step));
        }
        plugin.getStorage().saveDungeon(dungeon, false);
        refresh(player);
    }

    @Override
    protected void buildControls(Player player) {
        setItem(45, GuiHelper.backButton(), e -> new FloorEditorGui(plugin, dungeon, floor).open(player));
        setItem(53, CreateItem.createItem(
                Material.EMERALD,
                "<green><bold>+ Add Schematic",
                "<gray>Open paper browser to add a structure."
        ), e -> new SchematicBrowserGui(plugin, dungeon, floor).open(player));
    }
}
