package mopo.mopoDungeons.structure;

import agent.agentLib.items.CreateItem;
import agent.agentLib.items.Items;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Structure;
import org.bukkit.block.structure.UsageMode;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Locale;

public final class MarkerItemHelper {
    public static final String WAND_KEY = "selection_wand";

    private MarkerItemHelper() {}

    public static ItemStack createSelectionWand(JavaPlugin plugin) {
        ItemStack wand = CreateItem.createItem(
                Material.BLAZE_ROD,
                "<gold><bold>Dungeon Structure Wand",
                List.of(
                        "<gray>Left-Click block: <yellow>Set Pos1",
                        "<gray>Right-Click block: <yellow>Set Pos2",
                        "<dark_gray>Then run <white>/structure create <name>"
                )
        );
        CreateItem.glowItem(wand);
        Items.setBoolean(wand, plugin, WAND_KEY, true);
        return wand;
    }

    public static ItemStack createJigsawItem(String preset) {
        String key = preset == null ? "door" : preset.toLowerCase(Locale.ROOT);
        String nameTag;
        String targetTag;
        String title;
        String desc;

        switch (key) {
            case "vanilla_door" -> {
                nameTag = "minecraft:in_connector";
                targetTag = "minecraft:in_connector";
                title = "<aqua>Jigsaw: Vanilla Connector";
                desc = "Connects with vanilla Trial Chambers hallways/rooms.";
            }
            case "mob" -> {
                nameTag = "mopodungeons:mob_spawn";
                targetTag = "minecraft:empty";
                title = "<red>Jigsaw: Mob Spawn";
                desc = "Spawns a mob from the floor/room mob pool here.";
            }
            case "boss" -> {
                nameTag = "mopodungeons:boss_spawn";
                targetTag = "minecraft:empty";
                title = "<dark_red><bold>Jigsaw: Boss Spawn";
                desc = "Spawns the floor boss here (use in BOSS room).";
            }
            case "loot" -> {
                nameTag = "mopodungeons:loot";
                targetTag = "minecraft:empty";
                title = "<gold>Jigsaw: Loot Chest";
                desc = "Places a chest filled with vanilla-scattered loot.";
            }
            case "spawn" -> {
                nameTag = "mopodungeons:player_spawn";
                targetTag = "minecraft:empty";
                title = "<green>Jigsaw: Player Spawn";
                desc = "Sets the party start spawn point (use in START room).";
            }
            default -> {
                nameTag = "mopodungeons:door";
                targetTag = "mopodungeons:door";
                title = "<yellow>Jigsaw: Room Door";
                desc = "Room-to-room doorway connector (face outward!).";
            }
        }

        ItemStack item;
        try {
            String spec = "minecraft:jigsaw[minecraft:block_entity_data={id:\"minecraft:jigsaw\","
                    + "name:\"" + nameTag + "\","
                    + "target:\"" + targetTag + "\","
                    + "pool:\"minecraft:empty\","
                    + "final_state:\"minecraft:air\","
                    + "joint:\"rollable\"}]";
            item = Bukkit.getItemFactory().createItemStack(spec);
        } catch (IllegalArgumentException ignored) {
            item = new ItemStack(Material.JIGSAW);
        }

        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(agent.agentLib.messages.Messages.simpleComponent(title));
            meta.lore(CreateItem.stringListToComponent(List.of(
                    "<gray>" + desc,
                    "<dark_gray>name: <white>" + nameTag,
                    "<dark_gray>target: <white>" + targetTag
            )));
            item.setItemMeta(meta);
        }
        return item;
    }

    public static void placeDataStructureMarker(Block block, String metadata) {
        block.setType(Material.STRUCTURE_BLOCK, false);
        if (block.getState() instanceof Structure structureState) {
            structureState.setUsageMode(UsageMode.DATA);
            structureState.setMetadata(metadata);
            structureState.update(true, false);
        }
    }
}
