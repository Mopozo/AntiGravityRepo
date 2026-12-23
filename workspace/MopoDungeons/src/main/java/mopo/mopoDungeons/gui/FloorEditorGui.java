package mopo.mopoDungeons.gui;

import agent.agentLib.gui.AgentGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import mopo.mopoDungeons.MopoDungeons;
import mopo.mopoDungeons.model.DungeonDefinition;
import mopo.mopoDungeons.model.FloorDefinition;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class FloorEditorGui extends AgentGui {
    private final MopoDungeons plugin;
    private final DungeonDefinition dungeon;
    private final FloorDefinition floor;

    public FloorEditorGui(MopoDungeons plugin, DungeonDefinition dungeon, FloorDefinition floor) {
        super(54, "<aqua>Floor Editor: <white>" + floor.getId());
        this.plugin = plugin;
        this.dungeon = dungeon;
        this.floor = floor;
    }

    @Override
    public void build(Player player) {
        fillBorder(GuiHelper.borderGlass());

        setItem(10, CreateItem.createItem(
                Material.PAPER,
                "<gold><bold>Room Pool (Paper GUI)",
                List.of(
                        "<gray>View all schematics on this floor as paper.",
                        "<gray>Adjust spawn weights directly with clicks!",
                        "<gray>Count: <white>" + floor.getRoomPool().size(),
                        "",
                        "<yellow>Click to open!"
                )
        ), e -> new FloorRoomPoolGui(plugin, dungeon, floor).open(player));

        setItem(12, CreateItem.createItem(
                Material.WRITABLE_BOOK,
                "<green><bold>+ Add Schematic to Floor",
                List.of("<gray>Browse custom & vanilla structures", "<gray>as paper and add them to this floor.")
        ), e -> new SchematicBrowserGui(plugin, dungeon, floor).open(player));

        setItem(14, CreateItem.createItem(
                Material.NAME_TAG,
                "<yellow>Display Name",
                List.of("<gray>Current: " + floor.getDisplayName(), "", "<yellow>Click to edit.")
        ), e -> {
            player.closeInventory();
            plugin.getChatPromptManager().prompt(player, "<gold>Enter floor display name:", input -> {
                floor.setDisplayName(input);
                plugin.getStorage().saveDungeon(dungeon, false);
                new FloorEditorGui(plugin, dungeon, floor).open(player);
            }, () -> new FloorEditorGui(plugin, dungeon, floor).open(player));
        });

        setItem(16, CreateItem.createItem(
                Material.COMPASS,
                "<aqua>Min / Max Rooms: <white>" + floor.getMinRooms() + " - " + floor.getMaxRooms(),
                List.of("<gray>Left/Right: <yellow>Min +/- 1", "<gray>Shift+Left/Right: <yellow>Max +/- 1")
        ), e -> {
            int delta = e.isLeftClick() ? 1 : -1;
            if (e.isShiftClick()) floor.setMaxRooms(floor.getMaxRooms() + delta);
            else floor.setMinRooms(floor.getMinRooms() + delta);
            plugin.getStorage().saveDungeon(dungeon, false);
            refresh(player);
        });

        setItem(19, CreateItem.createItem(
                Material.LADDER,
                "<aqua>Max Depth: <white>" + floor.getMaxDepth(),
                List.of("<gray>Left: +1 | Right: -1")
        ), e -> {
            floor.setMaxDepth(floor.getMaxDepth() + (e.isLeftClick() ? 1 : -1));
            plugin.getStorage().saveDungeon(dungeon, false);
            refresh(player);
        });

        setItem(21, CreateItem.createItem(
                Material.PLAYER_HEAD,
                "<aqua>Max Party Size: <white>" + floor.getMaxPartySize(),
                List.of("<gray>Left: +1 | Right: -1")
        ), e -> {
            floor.setMaxPartySize(floor.getMaxPartySize() + (e.isLeftClick() ? 1 : -1));
            plugin.getStorage().saveDungeon(dungeon, false);
            refresh(player);
        });

        setItem(23, CreateItem.createItem(
                Material.CLOCK,
                "<yellow>Time Limit: <white>" + Messages.timeToStringShort(floor.getTimeLimitSeconds()),
                "<gray>Click to enter seconds."
        ), e -> {
            player.closeInventory();
            plugin.getChatPromptManager().promptInt(player, "<gold>Enter time limit in seconds:", val -> {
                floor.setTimeLimitSeconds(val);
                plugin.getStorage().saveDungeon(dungeon, false);
                new FloorEditorGui(plugin, dungeon, floor).open(player);
            }, () -> new FloorEditorGui(plugin, dungeon, floor).open(player));
        });

        setItem(25, CreateItem.createItem(
                floor.getSealBlock(),
                "<yellow>Door Seal Block: <white>" + floor.getSealBlock().name(),
                "<gray>Click to enter block Material."
        ), e -> {
            player.closeInventory();
            plugin.getChatPromptManager().prompt(player, "<gold>Enter seal block Material:", input -> {
                Material m = Material.matchMaterial(input.trim().toUpperCase());
                if (m != null && m.isBlock()) {
                    floor.setSealBlock(m);
                    plugin.getStorage().saveDungeon(dungeon, false);
                } else {
                    Messages.send(player, "<red>Invalid block material.");
                }
                new FloorEditorGui(plugin, dungeon, floor).open(player);
            }, () -> new FloorEditorGui(plugin, dungeon, floor).open(player));
        });

        setItem(28, CreateItem.createItem(
                Material.CHEST,
                "<gold>Default Loot Pool: <white>" + (floor.getDefaultLootPoolId().isEmpty() ? "None" : floor.getDefaultLootPoolId()),
                "<gray>Click to cycle available loot pools."
        ), e -> {
            List<String> ids = new ArrayList<>(plugin.getStorage().getLootPoolsMap().keySet());
            ids.addFirst("");
            int next = (ids.indexOf(floor.getDefaultLootPoolId()) + 1) % ids.size();
            floor.setDefaultLootPoolId(ids.get(next));
            plugin.getStorage().saveDungeon(dungeon, false);
            refresh(player);
        });

        setItem(30, CreateItem.createItem(
                Material.ZOMBIE_SPAWN_EGG,
                "<red>Default Mob Pool: <white>" + (floor.getDefaultMobPoolId().isEmpty() ? "None" : floor.getDefaultMobPoolId()),
                "<gray>Click to cycle available mob pools."
        ), e -> {
            List<String> ids = new ArrayList<>(plugin.getStorage().getMobPoolsMap().keySet());
            ids.addFirst("");
            int next = (ids.indexOf(floor.getDefaultMobPoolId()) + 1) % ids.size();
            floor.setDefaultMobPoolId(ids.get(next));
            plugin.getStorage().saveDungeon(dungeon, false);
            refresh(player);
        });

        setItem(32, CreateItem.createItem(
                Material.WITHER_SKELETON_SKULL,
                "<dark_red>Boss Mob: <white>" + (floor.getBossMobId().isEmpty() ? "None" : floor.getBossMobId()),
                "<gray>Click to cycle custom mobs."
        ), e -> {
            List<String> ids = new ArrayList<>(plugin.getStorage().getCustomMobsMap().keySet());
            ids.addFirst("");
            int next = (ids.indexOf(floor.getBossMobId()) + 1) % ids.size();
            floor.setBossMobId(ids.get(next));
            plugin.getStorage().saveDungeon(dungeon, false);
            refresh(player);
        });

        setItem(34, CreateItem.createItem(
                Material.BLAZE_POWDER,
                "<red>Mob Spawn & Scaling",
                List.of(
                        "<gray>Spawn Chance: <yellow>" + Math.round(floor.getMobSpawnChance() * 100) + "%",
                        "<gray>HP Multiplier: <red>" + GuiHelper.FMT_2.format(floor.getMobHealthMultiplier()) + "x",
                        "<gray>Damage Multiplier: <red>" + GuiHelper.FMT_2.format(floor.getMobDamageMultiplier()) + "x",
                        "",
                        "<yellow>Left/Right: Chance +/-5%",
                        "<yellow>Shift+Left/Right: HP/DMG +/-0.1x"
                )
        ), e -> {
            if (e.isShiftClick()) {
                double d = e.isLeftClick() ? 0.1 : -0.1;
                floor.setMobHealthMultiplier(floor.getMobHealthMultiplier() + d);
                floor.setMobDamageMultiplier(floor.getMobDamageMultiplier() + d);
            } else {
                floor.setMobSpawnChance(floor.getMobSpawnChance() + (e.isLeftClick() ? 0.05 : -0.05));
            }
            plugin.getStorage().saveDungeon(dungeon, false);
            refresh(player);
        });

        setItem(45, GuiHelper.backButton(), e -> new FloorListAdminGui(plugin, dungeon).open(player));
        setItem(49, CreateItem.createItem(
                Material.DIAMOND_SWORD,
                "<green><bold>Test Generate Floor",
                "<gray>Start a test run of this floor right now."
        ), e -> {
            player.closeInventory();
            plugin.getRunManager().startRun(player, dungeon, floor);
        });
        setItem(53, CreateItem.createItem(
                Material.TNT,
                "<red><bold>Delete Floor",
                "<gray>Shift-Click to delete this floor."
        ), e -> {
            if (!e.isShiftClick()) {
                Messages.send(player, "<red>Hold Shift + Click to confirm floor deletion.");
                return;
            }
            dungeon.removeFloor(floor.getId());
            plugin.getStorage().saveDungeon(dungeon, false);
            new FloorListAdminGui(plugin, dungeon).open(player);
        });
    }
}
