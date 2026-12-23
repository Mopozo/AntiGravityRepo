package mopo.mopoDungeons.gui;

import agent.agentLib.gui.AgentGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import mopo.mopoDungeons.MopoDungeons;
import mopo.mopoDungeons.model.DungeonDefinition;
import mopo.mopoDungeons.model.FloorDefinition;
import mopo.mopoDungeons.model.RoomEntry;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class RoomEntryEditorGui extends AgentGui {
    private final MopoDungeons plugin;
    private final DungeonDefinition dungeon;
    private final FloorDefinition floor;
    private final RoomEntry entry;

    public RoomEntryEditorGui(MopoDungeons plugin, DungeonDefinition dungeon, FloorDefinition floor, RoomEntry entry) {
        super(45, "<gold>Edit Room: <white>" + entry.getDisplayName());
        this.plugin = plugin;
        this.dungeon = dungeon;
        this.floor = floor;
        this.entry = entry;
    }

    @Override
    public void build(Player player) {
        fillBorder(GuiHelper.borderGlass());

        setItem(10, CreateItem.createItem(
                entry.getRole().getIcon(),
                "<yellow>Role: " + entry.getRole().getFormattedName(),
                "<gray>Click to cycle room role."
        ), e -> {
            entry.setRole(entry.getRole().next());
            plugin.getStorage().saveDungeon(dungeon, false);
            refresh(player);
        });

        setItem(12, CreateItem.createItem(
                Material.ANVIL,
                "<yellow>Weight: <white>" + GuiHelper.FMT_1.format(entry.getWeight()),
                List.of(
                        "<gray>Chance in role: <aqua>" + GuiHelper.FMT_1.format(floor.getSpawnChancePercent(entry)) + "%",
                        "<gray>Left: +1 | Right: -1 | Shift: enter exact"
                )
        ), e -> {
            if (e.isShiftClick()) {
                player.closeInventory();
                plugin.getChatPromptManager().promptDouble(player, "<gold>Enter exact weight:", val -> {
                    entry.setWeight(val);
                    plugin.getStorage().saveDungeon(dungeon, false);
                    new RoomEntryEditorGui(plugin, dungeon, floor, entry).open(player);
                }, () -> new RoomEntryEditorGui(plugin, dungeon, floor, entry).open(player));
                return;
            }
            entry.setWeight(entry.getWeight() + (e.isLeftClick() ? 1.0 : -1.0));
            plugin.getStorage().saveDungeon(dungeon, false);
            refresh(player);
        });

        setItem(14, CreateItem.createItem(
                entry.isAllowRotation() ? Material.LIME_DYE : Material.GRAY_DYE,
                "<yellow>Allow Rotation: " + (entry.isAllowRotation() ? "<green>YES" : "<red>NO"),
                "<gray>Click to toggle auto-rotation."
        ), e -> {
            entry.setAllowRotation(!entry.isAllowRotation());
            plugin.getStorage().saveDungeon(dungeon, false);
            refresh(player);
        });

        setItem(16, CreateItem.createItem(
                Material.REPEATER,
                "<yellow>Max Count: <white>" + (entry.getMaxCount() < 0 ? "Unlimited" : entry.getMaxCount()),
                List.of("<gray>Left: +1 | Right: -1 (below 0 = unlimited)")
        ), e -> {
            int next = entry.getMaxCount() + (e.isLeftClick() ? 1 : -1);
            entry.setMaxCount(next < 0 ? -1 : next);
            plugin.getStorage().saveDungeon(dungeon, false);
            refresh(player);
        });

        setItem(28, CreateItem.createItem(
                entry.getCustomMobMarkerBlock() != null ? entry.getCustomMobMarkerBlock() : Material.BARRIER,
                "<red>Custom Mob Marker Block: <white>" + (entry.getCustomMobMarkerBlock() != null ? entry.getCustomMobMarkerBlock().name() : "None"),
                List.of("<gray>Click to set a block Material that turns into", "<gray>a mob spawn point (type 'clear' to remove).")
        ), e -> {
            player.closeInventory();
            plugin.getChatPromptManager().prompt(player, "<gold>Enter marker block Material (or 'clear'):", input -> {
                if (input.equalsIgnoreCase("clear")) {
                    entry.setCustomMobMarkerBlock(null);
                } else {
                    Material m = Material.matchMaterial(input.trim().toUpperCase());
                    if (m != null && m.isBlock()) {
                        entry.setCustomMobMarkerBlock(m);
                    } else {
                        Messages.send(player, "<red>Invalid block material.");
                    }
                }
                plugin.getStorage().saveDungeon(dungeon, false);
                new RoomEntryEditorGui(plugin, dungeon, floor, entry).open(player);
            }, () -> new RoomEntryEditorGui(plugin, dungeon, floor, entry).open(player));
        });

        setItem(30, CreateItem.createItem(
                Material.CHEST,
                "<gold>Loot Pool Override: <white>" + (entry.getCustomLootPoolId() != null ? entry.getCustomLootPoolId() : "Inherit Floor"),
                "<gray>Click to cycle loot pools."
        ), e -> {
            List<String> ids = new ArrayList<>(plugin.getStorage().getLootPoolsMap().keySet());
            ids.addFirst("");
            String cur = entry.getCustomLootPoolId() == null ? "" : entry.getCustomLootPoolId();
            int next = (ids.indexOf(cur) + 1) % ids.size();
            entry.setCustomLootPoolId(ids.get(next));
            plugin.getStorage().saveDungeon(dungeon, false);
            refresh(player);
        });

        setItem(32, CreateItem.createItem(
                Material.ZOMBIE_SPAWN_EGG,
                "<red>Mob Pool Override: <white>" + (entry.getCustomMobPoolId() != null ? entry.getCustomMobPoolId() : "Inherit Floor"),
                "<gray>Click to cycle mob pools."
        ), e -> {
            List<String> ids = new ArrayList<>(plugin.getStorage().getMobPoolsMap().keySet());
            ids.addFirst("");
            String cur = entry.getCustomMobPoolId() == null ? "" : entry.getCustomMobPoolId();
            int next = (ids.indexOf(cur) + 1) % ids.size();
            entry.setCustomMobPoolId(ids.get(next));
            plugin.getStorage().saveDungeon(dungeon, false);
            refresh(player);
        });

        setItem(34, CreateItem.createItem(
                Material.TNT,
                "<red><bold>Remove from Floor",
                "<gray>Click to remove this room entry."
        ), e -> {
            floor.getRoomPool().remove(entry);
            plugin.getStorage().saveDungeon(dungeon, false);
            new FloorRoomPoolGui(plugin, dungeon, floor).open(player);
        });

        setItem(40, GuiHelper.backButton(), e -> new FloorRoomPoolGui(plugin, dungeon, floor).open(player));
    }
}
