package mopo.mopoDungeons.gui;

import agent.agentLib.gui.AgentGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import mopo.mopoDungeons.MopoDungeons;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

public class MasterDungeonAdminGui extends AgentGui {
    private final MopoDungeons plugin;

    public MasterDungeonAdminGui(MopoDungeons plugin) {
        super(45, "<dark_red><bold>MopoDungeons Master Editor");
        this.plugin = plugin;
    }

    @Override
    public void build(Player player) {
        fillBorder(GuiHelper.borderGlass());

        setItem(11, CreateItem.createItem(
                Material.SPAWNER,
                "<gold><bold>Dungeons Manager",
                List.of(
                        "<gray>Create, edit, and manage dungeons,",
                        "<gray>floors, room pools, and presets.",
                        "",
                        "<dark_gray>Dungeons: <white>" + plugin.getStorage().getDungeons().size(),
                        "<yellow>Click to open!"
                )
        ), e -> new DungeonListAdminGui(plugin).open(player));

        setItem(13, CreateItem.createItem(
                Material.PAPER,
                "<aqua><bold>Schematics & Structures",
                List.of(
                        "<gray>Browse every custom <white>.nbt <gray>and vanilla",
                        "<gray>structure as pieces of paper.",
                        "<gray>Inspect jigsaws, paste, or register new keys.",
                        "",
                        "<dark_gray>Total Keys: <white>" + plugin.getStructureRepository().getAllKeys().size(),
                        "<yellow>Click to open!"
                )
        ), e -> new SchematicBrowserGui(plugin, null, null).open(player));

        setItem(15, CreateItem.createItem(
                Material.CHEST,
                "<yellow><bold>Loot Pools Editor",
                List.of(
                        "<gray>Configure chest/barrel loot tables",
                        "<gray>with vanilla-style scattered placement.",
                        "",
                        "<dark_gray>Loot Pools: <white>" + plugin.getStorage().getLootPools().size(),
                        "<yellow>Click to open!"
                )
        ), e -> new LootPoolListGui(plugin).open(player));

        setItem(29, CreateItem.createItem(
                Material.ZOMBIE_HEAD,
                "<red><bold>Custom Mobs & Pools",
                List.of(
                        "<gray>Create scaled custom mobs, equip gear,",
                        "<gray>configure bosses, and edit mob pools.",
                        "",
                        "<dark_gray>Mobs: <white>" + plugin.getStorage().getCustomMobs().size()
                                + " <dark_gray>| Pools: <white>" + plugin.getStorage().getMobPools().size(),
                        "<yellow>Click to open!"
                )
        ), e -> new MobHubGui(plugin).open(player));

        setItem(31, CreateItem.createItem(
                Material.COMPASS,
                "<green><bold>Active Runs Monitor",
                List.of(
                        "<gray>Inspect or force-end active dungeon runs.",
                        "",
                        "<dark_gray>Running now: <white>" + plugin.getRunManager().getActiveRuns().size(),
                        "<yellow>Click to open!"
                )
        ), e -> new ActiveRunsAdminGui(plugin).open(player));

        setItem(33, CreateItem.createItem(
                Material.LIME_DYE,
                "<green><bold>Reload Plugin",
                List.of(
                        "<gray>Reload config.yml, dungeons, loot pools,",
                        "<gray>mobs, and clear structure cache.",
                        "",
                        "<yellow>Click to reload!"
                )
        ), e -> {
            plugin.reloadAll();
            Messages.send(player, "<green>MopoDungeons reloaded successfully.");
            refresh(player);
        });

        setItem(40, CreateItem.createItem(
                Material.PLAYER_HEAD,
                "<aqua>Player Dungeon Selector",
                "<gray>Preview the player-facing dungeon menu."
        ), e -> new DungeonSelectorGui(plugin).open(player));
    }
}
