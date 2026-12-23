package mopo.mopoDungeons.gui;

import agent.agentLib.gui.AgentGui;
import agent.agentLib.items.CreateItem;
import mopo.mopoDungeons.MopoDungeons;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

public class MobHubGui extends AgentGui {
    private final MopoDungeons plugin;

    public MobHubGui(MopoDungeons plugin) {
        super(27, "<red><bold>Custom Mobs & Pools");
        this.plugin = plugin;
    }

    @Override
    public void build(Player player) {
        fillBorder(GuiHelper.borderGlass());

        setItem(11, CreateItem.createItem(
                Material.ZOMBIE_HEAD,
                "<red><bold>Custom Mobs",
                List.of(
                        "<gray>Edit HP, damage, EntityType, gear,",
                        "<gray>boss status, and loot drops.",
                        "<dark_gray>Count: <white>" + plugin.getStorage().getCustomMobs().size()
                )
        ), e -> new CustomMobListGui(plugin).open(player));

        setItem(15, CreateItem.createItem(
                Material.SPAWNER,
                "<gold><bold>Mob Pools",
                List.of(
                        "<gray>Group custom mobs with weights",
                        "<gray>and spawn counts for dungeon rooms.",
                        "<dark_gray>Count: <white>" + plugin.getStorage().getMobPools().size()
                )
        ), e -> new MobPoolListGui(plugin).open(player));

        setItem(22, GuiHelper.backButton(), e -> new MasterDungeonAdminGui(plugin).open(player));
    }
}
