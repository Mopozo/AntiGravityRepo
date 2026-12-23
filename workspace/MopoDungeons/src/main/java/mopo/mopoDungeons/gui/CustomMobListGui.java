package mopo.mopoDungeons.gui;

import agent.agentLib.gui.PaginatedGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import mopo.mopoDungeons.MopoDungeons;
import mopo.mopoDungeons.model.CustomMobDefinition;
import mopo.mopoDungeons.structure.StructureRepository;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class CustomMobListGui extends PaginatedGui<CustomMobDefinition> {
    private final MopoDungeons plugin;

    public CustomMobListGui(MopoDungeons plugin) {
        super(54, "<red><bold>Custom Mobs");
        this.plugin = plugin;
    }

    @Override
    protected List<CustomMobDefinition> getEntries(Player player) {
        return new ArrayList<>(plugin.getStorage().getCustomMobs());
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
    protected ItemStack renderEntry(Player player, CustomMobDefinition mob) {
        Material egg = mob.isBoss() ? Material.WITHER_SKELETON_SKULL : Material.ZOMBIE_SPAWN_EGG;
        return CreateItem.createItem(
                egg,
                mob.getDisplayName(),
                List.of(
                        "<dark_gray>ID: <white>" + mob.getId(),
                        "<gray>Type: <white>" + mob.getEntityType().name(),
                        "<gray>HP: <red>" + GuiHelper.FMT_1.format(mob.getMaxHealth())
                                + " <gray>| DMG: <gold>" + GuiHelper.FMT_1.format(mob.getAttackDamage()),
                        "<gray>Boss: " + (mob.isBoss() ? "<red>YES" : "<gray>No"),
                        "",
                        "<yellow>Click to edit!"
                )
        );
    }

    @Override
    protected void onEntryClick(Player player, CustomMobDefinition mob, InventoryClickEvent event) {
        new CustomMobEditorGui(plugin, mob).open(player);
    }

    @Override
    protected void buildControls(Player player) {
        setItem(45, GuiHelper.backButton(), e -> new MobHubGui(plugin).open(player));
        setItem(53, CreateItem.createItem(
                Material.EMERALD,
                "<green><bold>+ Create Custom Mob"
        ), e -> {
            player.closeInventory();
            plugin.getChatPromptManager().prompt(player, "<gold>Enter new custom mob ID:", input -> {
                String id = StructureRepository.sanitizeName(input);
                if (id.isEmpty() || plugin.getStorage().getCustomMob(id) != null) {
                    Messages.send(player, "<red>Invalid or duplicate mob ID.");
                    new CustomMobListGui(plugin).open(player);
                    return;
                }
                CustomMobDefinition mob = new CustomMobDefinition(id, "<red>" + id, EntityType.ZOMBIE, 30, 5);
                plugin.getStorage().getCustomMobsMap().put(id, mob);
                plugin.getStorage().saveCustomMobs(false);
                new CustomMobEditorGui(plugin, mob).open(player);
            }, () -> new CustomMobListGui(plugin).open(player));
        });
    }
}
