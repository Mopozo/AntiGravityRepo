package mopo.mopoDungeons.gui;

import agent.agentLib.gui.PaginatedGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import mopo.mopoDungeons.MopoDungeons;
import mopo.mopoDungeons.model.DungeonDefinition;
import mopo.mopoDungeons.model.FloorDefinition;
import mopo.mopoDungeons.model.RoomEntry;
import mopo.mopoDungeons.model.RoomRole;
import mopo.mopoDungeons.structure.ParsedStructureTemplate;
import mopo.mopoDungeons.structure.StructureRepository;
import org.bukkit.Material;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Displays every available custom .nbt and vanilla structure as Material.PAPER.
 * Supports both Browse Mode (paste/inspect/delete) and Add-to-Floor Mode.
 */
public class SchematicBrowserGui extends PaginatedGui<String> {
    public enum Filter { ALL, CUSTOM, VANILLA }

    private final MopoDungeons plugin;
    private final DungeonDefinition targetDungeon; // nullable = browse mode
    private final FloorDefinition targetFloor;     // nullable = browse mode
    private Filter filter = Filter.ALL;

    public SchematicBrowserGui(MopoDungeons plugin, DungeonDefinition targetDungeon, FloorDefinition targetFloor) {
        super(54, targetFloor != null ? "<gold>Add Schematic -> " + targetFloor.getId() : "<aqua><bold>Schematics & Structures");
        this.plugin = plugin;
        this.targetDungeon = targetDungeon;
        this.targetFloor = targetFloor;
    }

    @Override
    protected List<String> getEntries(Player player) {
        StructureRepository repo = plugin.getStructureRepository();
        return switch (filter) {
            case CUSTOM -> repo.getCustomKeys();
            case VANILLA -> repo.getVanillaKeys();
            case ALL -> repo.getAllKeys();
        };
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
    protected ItemStack renderEntry(Player player, String key) {
        ParsedStructureTemplate tpl = plugin.getStructureRepository().loadTemplate(key);
        boolean isCustom = key.startsWith(StructureRepository.CUSTOM_NAMESPACE);
        List<String> lore = new ArrayList<>();
        lore.add("<dark_gray>Source: " + (isCustom ? "<green>Custom .nbt" : "<aqua>Vanilla Structure"));
        lore.add("<dark_gray>Key: <white>" + key);
        if (tpl != null) {
            lore.add("<gray>Size: <white>" + tpl.getSize().getBlockX() + "x" + tpl.getSize().getBlockY() + "x" + tpl.getSize().getBlockZ());
            lore.add("<gray>Door Jigsaws: <aqua>" + tpl.getDoorJigsaws(plugin.getConfigManager().getDoorJigsawTags()).size());
            lore.add("<gray>Mob Markers: <red>" + tpl.countMatchingJigsaws(plugin.getConfigManager().getMobJigsawTags())
                    + " <gray>| Containers: <gold>" + tpl.getContainers().size());
        } else {
            lore.add("<red>⚠ Could not load structure");
        }
        lore.add("");
        if (targetFloor != null) {
            lore.add("<green>Click to add to floor '" + targetFloor.getId() + "'!");
        } else {
            lore.add("<yellow>Left-Click: <white>Paste preview at feet");
            lore.add("<yellow>Right-Click: <white>Inspect markers in chat");
            if (isCustom) {
                lore.add("<red>Shift+Drop: <white>Delete custom .nbt");
            }
        }
        ItemStack paper = CreateItem.createItem(Material.PAPER, "<white><bold>" + RoomEntry.prettifyKey(key), lore);
        if (isCustom) CreateItem.glowItem(paper);
        return paper;
    }

    @Override
    protected void onEntryClick(Player player, String key, InventoryClickEvent event) {
        if (targetFloor != null && targetDungeon != null) {
            RoomRole defaultRole = guessRole(key);
            RoomEntry entry = new RoomEntry(key, RoomEntry.prettifyKey(key), defaultRole, 10.0);
            targetFloor.getRoomPool().add(entry);
            plugin.getStorage().saveDungeon(targetDungeon, false);
            Messages.send(player, "<green>Added <white>" + key + " <green>to floor <white>" + targetFloor.getId()
                    + " <gray>as " + defaultRole.getFormattedName() + "<gray>.");
            new FloorRoomPoolGui(plugin, targetDungeon, targetFloor).open(player);
            return;
        }

        if (event.getClick() == ClickType.CONTROL_DROP && key.startsWith(StructureRepository.CUSTOM_NAMESPACE)) {
            if (plugin.getStructureRepository().deleteCustomStructure(key)) {
                Messages.send(player, "<red>Deleted custom structure <white>" + key + "<red>.");
            }
            refresh(player);
            return;
        }

        if (event.isRightClick()) {
            ParsedStructureTemplate tpl = plugin.getStructureRepository().loadTemplate(key);
            if (tpl == null) {
                Messages.send(player, "<red>Failed to load structure: " + key);
                return;
            }
            Messages.send(player, "<aqua><bold>" + key + " <gray>(" + tpl.getSize().getBlockX() + "x" + tpl.getSize().getBlockY() + "x" + tpl.getSize().getBlockZ() + ")");
            Messages.send(player, "<gray>Jigsaws: <white>" + tpl.getJigsaws().size()
                    + " <gray>| Doors: <aqua>" + tpl.getDoorJigsaws(plugin.getConfigManager().getDoorJigsawTags()).size()
                    + " <gray>| DATA blocks: <yellow>" + tpl.getDataBlocks().size()
                    + " <gray>| Containers: <gold>" + tpl.getContainers().size());
        } else if (event.isLeftClick()) {
            player.closeInventory();
            boolean ok = plugin.getStructureRepository().pasteStructure(key, player.getLocation().toBlockLocation(), StructureRotation.NONE);
            Messages.send(player, ok ? "<green>Pasted <white>" + key + "<green> at your location." : "<red>Failed to paste " + key);
        }
    }

    @Override
    protected void buildControls(Player player) {
        setItem(45, GuiHelper.backButton(), e -> {
            if (targetFloor != null && targetDungeon != null) {
                new FloorRoomPoolGui(plugin, targetDungeon, targetFloor).open(player);
            } else {
                new MasterDungeonAdminGui(plugin).open(player);
            }
        });

        setItem(47, CreateItem.createItem(
                Material.HOPPER,
                "<yellow>Filter: <white>" + filter.name(),
                "<gray>Click to cycle ALL / CUSTOM / VANILLA."
        ), e -> {
            Filter[] vals = Filter.values();
            filter = vals[(filter.ordinal() + 1) % vals.length];
            page = 0;
            refresh(player);
        });

        setItem(53, CreateItem.createItem(
                Material.EMERALD,
                "<green><bold>+ Register Vanilla Key",
                List.of("<gray>Add any vanilla structure key", "<gray>(e.g. minecraft:trial_chambers/hallway/straight)")
        ), e -> {
            player.closeInventory();
            plugin.getChatPromptManager().prompt(player, "<gold>Enter vanilla structure key (e.g. minecraft:trial_chambers/hallway/straight):", input -> {
                if (plugin.getStructureRepository().addVanillaKey(input)) {
                    plugin.getStorage().saveStructuresIndex(false);
                    Messages.send(player, "<green>Registered vanilla structure key: <white>" + input);
                } else {
                    Messages.send(player, "<red>Could not load vanilla structure: " + input);
                }
                new SchematicBrowserGui(plugin, targetDungeon, targetFloor).open(player);
            }, () -> new SchematicBrowserGui(plugin, targetDungeon, targetFloor).open(player));
        });
    }

    private static RoomRole guessRole(String key) {
        String lower = key.toLowerCase(Locale.ROOT);
        if (lower.contains("entrance") || lower.contains("start")) return RoomRole.START;
        if (lower.contains("hallway") || lower.contains("corridor") || lower.contains("straight") || lower.contains("corner")) return RoomRole.CORRIDOR;
        if (lower.contains("cache") || lower.contains("loot") || lower.contains("reward")) return RoomRole.LOOT;
        if (lower.contains("boss") || lower.contains("assembly")) return RoomRole.BOSS;
        if (lower.contains("rubble") || lower.contains("end") || lower.contains("cap")) return RoomRole.DEAD_END;
        return RoomRole.NORMAL;
    }
}
