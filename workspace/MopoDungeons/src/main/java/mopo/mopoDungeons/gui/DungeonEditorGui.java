package mopo.mopoDungeons.gui;

import agent.agentLib.gui.AgentGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import mopo.mopoDungeons.MopoDungeons;
import mopo.mopoDungeons.model.DungeonDefinition;
import mopo.mopoDungeons.model.FloorDefinition;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public class DungeonEditorGui extends AgentGui {
    private final MopoDungeons plugin;
    private final DungeonDefinition dungeon;

    public DungeonEditorGui(MopoDungeons plugin, DungeonDefinition dungeon) {
        super(45, "<gold>Edit Dungeon: <white>" + dungeon.getId());
        this.plugin = plugin;
        this.dungeon = dungeon;
    }

    @Override
    public void build(Player player) {
        fillBorder(GuiHelper.borderGlass());

        setItem(10, CreateItem.createItem(
                Material.NAME_TAG,
                "<yellow>Display Name",
                List.of("<gray>Current: " + dungeon.getDisplayName(), "", "<yellow>Click to change (MiniMessage).")
        ), e -> {
            player.closeInventory();
            plugin.getChatPromptManager().prompt(player, "<gold>Enter display name for <white>" + dungeon.getId() + ":", input -> {
                dungeon.setDisplayName(input);
                plugin.getStorage().saveDungeon(dungeon, false);
                new DungeonEditorGui(plugin, dungeon).open(player);
            }, () -> new DungeonEditorGui(plugin, dungeon).open(player));
        });

        setItem(12, CreateItem.createItem(
                dungeon.getIcon(),
                "<yellow>Dungeon Icon",
                List.of("<gray>Current: <white>" + dungeon.getIcon().name(), "", "<yellow>Click to enter a Material name.")
        ), e -> {
            player.closeInventory();
            plugin.getChatPromptManager().prompt(player, "<gold>Enter Material name for icon:", input -> {
                Material mat = Material.matchMaterial(input.trim().toUpperCase());
                if (mat != null && mat.isItem()) {
                    dungeon.setIcon(mat);
                    plugin.getStorage().saveDungeon(dungeon, false);
                } else {
                    Messages.send(player, "<red>Invalid item material: " + input);
                }
                new DungeonEditorGui(plugin, dungeon).open(player);
            }, () -> new DungeonEditorGui(plugin, dungeon).open(player));
        });

        setItem(14, CreateItem.createItem(
                dungeon.isEnabled() ? Material.LIME_WOOL : Material.RED_WOOL,
                "<yellow>Status: " + (dungeon.isEnabled() ? "<green>ENABLED" : "<red>DISABLED"),
                "<gray>Click to toggle player access."
        ), e -> {
            dungeon.setEnabled(!dungeon.isEnabled());
            plugin.getStorage().saveDungeon(dungeon, false);
            refresh(player);
        });

        setItem(16, CreateItem.createItem(
                Material.IRON_DOOR,
                "<aqua><bold>Floors Manager",
                List.of(
                        "<gray>Floors configured: <yellow>" + dungeon.getFloors().size(),
                        "<gray>Manage room pools, bosses, loot, and scaling.",
                        "",
                        "<yellow>Click to open!"
                )
        ), e -> new FloorListAdminGui(plugin, dungeon).open(player));

        setItem(29, CreateItem.createItem(
                Material.PAPER,
                "<gold><bold>View All Schematics (Paper GUI)",
                List.of(
                        "<gray>View every schematic across ALL floors",
                        "<gray>of this dungeon as pieces of paper.",
                        "<gray>Total entries: <white>" + dungeon.getTotalRoomEntries(),
                        "",
                        "<yellow>Click to open!"
                )
        ), e -> new DungeonSchematicsOverviewGui(plugin, dungeon).open(player));

        setItem(31, CreateItem.createItem(
                Material.DIAMOND_SWORD,
                "<green><bold>Quick Test Run (Floor 1)",
                "<gray>Start a test run of this dungeon's first floor."
        ), e -> {
            FloorDefinition first = dungeon.getFirstFloor();
            if (first == null) {
                Messages.send(player, "<red>This dungeon has no floors yet!");
                return;
            }
            player.closeInventory();
            plugin.getRunManager().startRun(player, dungeon, first);
        });

        setItem(33, CreateItem.createItem(
                Material.TNT,
                "<red><bold>Delete Dungeon",
                "<gray>Shift-Click to permanently delete this dungeon."
        ), e -> {
            if (!e.isShiftClick()) {
                Messages.send(player, "<red>Hold Shift + Click to confirm deletion.");
                return;
            }
            plugin.getStorage().deleteDungeon(dungeon.getId());
            Messages.send(player, "<red>Deleted dungeon <white>" + dungeon.getId() + "<red>.");
            new DungeonListAdminGui(plugin).open(player);
        });

        setItem(40, GuiHelper.backButton(), e -> new DungeonListAdminGui(plugin).open(player));
    }
}
