package mopo.mopoDungeons.gui;

import agent.agentLib.gui.AgentGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import mopo.mopoDungeons.MopoDungeons;
import mopo.mopoDungeons.model.CustomMobDefinition;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class CustomMobEditorGui extends AgentGui {
    private final MopoDungeons plugin;
    private final CustomMobDefinition mob;

    public CustomMobEditorGui(MopoDungeons plugin, CustomMobDefinition mob) {
        super(54, "<red>Edit Mob: <white>" + mob.getId());
        this.plugin = plugin;
        this.mob = mob;
    }

    @Override
    public void build(Player player) {
        fillBorder(GuiHelper.borderGlass());

        setItem(10, CreateItem.createItem(
                Material.NAME_TAG,
                "<yellow>Display Name",
                List.of("<gray>Current: " + mob.getDisplayName(), "<yellow>Click to edit.")
        ), e -> {
            player.closeInventory();
            plugin.getChatPromptManager().prompt(player, "<gold>Enter mob display name:", input -> {
                mob.setDisplayName(input);
                plugin.getStorage().saveCustomMobs(false);
                new CustomMobEditorGui(plugin, mob).open(player);
            }, () -> new CustomMobEditorGui(plugin, mob).open(player));
        });

        setItem(12, CreateItem.createItem(
                Material.EGG,
                "<yellow>EntityType: <white>" + mob.getEntityType().name(),
                "<gray>Click to enter EntityType name."
        ), e -> {
            player.closeInventory();
            plugin.getChatPromptManager().prompt(player, "<gold>Enter EntityType (e.g. ZOMBIE, SKELETON, BREEZE):", input -> {
                try {
                    EntityType t = EntityType.valueOf(input.trim().toUpperCase());
                    if (t.isAlive()) {
                        mob.setEntityType(t);
                        plugin.getStorage().saveCustomMobs(false);
                    } else {
                        Messages.send(player, "<red>EntityType must be a living entity.");
                    }
                } catch (IllegalArgumentException ignored) {
                    Messages.send(player, "<red>Unknown EntityType: " + input);
                }
                new CustomMobEditorGui(plugin, mob).open(player);
            }, () -> new CustomMobEditorGui(plugin, mob).open(player));
        });

        setItem(14, CreateItem.createItem(
                Material.RED_DYE,
                "<red>Max Health: <white>" + GuiHelper.FMT_1.format(mob.getMaxHealth()),
                List.of("<gray>Left/Right: +/-5", "<gray>Shift+Left/Right: +/-25")
        ), e -> {
            double step = e.isShiftClick() ? 25.0 : 5.0;
            mob.setMaxHealth(mob.getMaxHealth() + (e.isLeftClick() ? step : -step));
            plugin.getStorage().saveCustomMobs(false);
            refresh(player);
        });

        setItem(16, CreateItem.createItem(
                Material.IRON_SWORD,
                "<gold>Attack Damage: <white>" + GuiHelper.FMT_1.format(mob.getAttackDamage()),
                List.of("<gray>Left/Right: +/-1", "<gray>Shift+Left/Right: +/-5")
        ), e -> {
            double step = e.isShiftClick() ? 5.0 : 1.0;
            mob.setAttackDamage(mob.getAttackDamage() + (e.isLeftClick() ? step : -step));
            plugin.getStorage().saveCustomMobs(false);
            refresh(player);
        });

        setItem(19, CreateItem.createItem(
                mob.isBoss() ? Material.WITHER_SKELETON_SKULL : Material.SKELETON_SKULL,
                "<yellow>Boss Flag: " + (mob.isBoss() ? "<red>BOSS" : "<gray>Normal"),
                "<gray>Click to toggle boss flag."
        ), e -> {
            mob.setBoss(!mob.isBoss());
            plugin.getStorage().saveCustomMobs(false);
            refresh(player);
        });

        setItem(21, CreateItem.createItem(
                mob.isGlowing() ? Material.GLOWSTONE_DUST : Material.GUNPOWDER,
                "<yellow>Glowing: " + (mob.isGlowing() ? "<green>ON" : "<gray>OFF"),
                "<gray>Click to toggle glowing outline."
        ), e -> {
            mob.setGlowing(!mob.isGlowing());
            plugin.getStorage().saveCustomMobs(false);
            refresh(player);
        });

        setItem(23, CreateItem.createItem(
                Material.CHEST,
                "<gold>Drop Loot Pool: <white>" + (mob.getDropLootPoolId().isEmpty() ? "None" : mob.getDropLootPoolId()),
                "<gray>Click to cycle loot pools."
        ), e -> {
            List<String> ids = new ArrayList<>(plugin.getStorage().getLootPoolsMap().keySet());
            ids.addFirst("");
            int next = (ids.indexOf(mob.getDropLootPoolId()) + 1) % ids.size();
            mob.setDropLootPoolId(ids.get(next));
            plugin.getStorage().saveCustomMobs(false);
            refresh(player);
        });

        // Equipment slots (row 4) — click with item on cursor or click to clear
        setEquipSlot(29, mob.getHelmet(), "Helmet", mob::setHelmet, player);
        setEquipSlot(30, mob.getChestplate(), "Chestplate", mob::setChestplate, player);
        setEquipSlot(31, mob.getLeggings(), "Leggings", mob::setLeggings, player);
        setEquipSlot(32, mob.getBoots(), "Boots", mob::setBoots, player);
        setEquipSlot(33, mob.getMainHand(), "Main Hand", mob::setMainHand, player);
        setEquipSlot(34, mob.getOffHand(), "Off Hand", mob::setOffHand, player);

        setItem(45, GuiHelper.backButton(), e -> new CustomMobListGui(plugin).open(player));
        setItem(53, CreateItem.createItem(
                Material.TNT,
                "<red><bold>Delete Mob",
                "<gray>Shift-Click to delete."
        ), e -> {
            if (!e.isShiftClick()) {
                Messages.send(player, "<red>Hold Shift + Click to confirm deletion.");
                return;
            }
            plugin.getStorage().getCustomMobsMap().remove(mob.getId());
            plugin.getStorage().saveCustomMobs(false);
            new CustomMobListGui(plugin).open(player);
        });
    }

    private void setEquipSlot(
            int slot,
            ItemStack current,
            String label,
            java.util.function.Consumer<ItemStack> setter,
            Player player
    ) {
        ItemStack icon = current != null
                ? current.clone()
                : CreateItem.createItem(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "<gray>" + label + ": Empty",
                        List.of("<yellow>Hold item on cursor & click", "<gray>to equip (or Right-Click to clear)."));
        setItem(slot, icon, e -> {
            if (e.isRightClick()) {
                setter.accept(null);
            } else {
                ItemStack cursor = e.getCursor();
                if (cursor != null && !cursor.getType().isAir()) {
                    setter.accept(cursor.clone());
                } else {
                    Messages.send(player, "<gray>Pick up an item onto your cursor and click this slot to set <white>" + label + "<gray>.");
                    return;
                }
            }
            plugin.getStorage().saveCustomMobs(false);
            refresh(player);
        });
    }
}
