package mopo.mopoDungeons.gui;

import agent.agentLib.gui.PaginatedGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import mopo.mopoDungeons.MopoDungeons;
import mopo.mopoDungeons.model.LootEntry;
import mopo.mopoDungeons.model.LootPool;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class LootPoolEditorGui extends PaginatedGui<LootEntry> {
    private final MopoDungeons plugin;
    private final LootPool pool;

    public LootPoolEditorGui(MopoDungeons plugin, LootPool pool) {
        super(54, "<yellow>Edit Loot: <white>" + pool.getId());
        this.plugin = plugin;
        this.pool = pool;
    }

    @Override
    protected List<LootEntry> getEntries(Player player) {
        return new ArrayList<>(pool.getEntries());
    }

    @Override
    protected int[] getContentSlots() {
        return GuiHelper.CONTENT_SLOTS_54;
    }

    @Override
    protected void buildBackground(Player player) {
        fillBorder(GuiHelper.borderGlass());
        onPlayerInventoryClick(e -> {
            ItemStack clicked = e.getCurrentItem();
            if (clicked == null || clicked.getType().isAir()) return;
            ItemStack clone = clicked.clone();
            int amt = Math.max(1, clone.getAmount());
            clone.setAmount(1);
            String entryId = "item_" + UUID.randomUUID().toString().substring(0, 6);
            pool.getEntries().add(new LootEntry(entryId, clone, 1, amt, 10.0, 1.0));
            plugin.getStorage().saveLootPools(false);
            Messages.send(player, "<green>Added <white>" + clicked.getType().name() + " <green>to loot pool <white>" + pool.getId() + "<green>.");
            refresh(player);
        });
    }

    @Override
    protected ItemStack renderEntry(Player player, LootEntry entry) {
        ItemStack display = entry.getItem();
        display.setAmount(Math.max(1, Math.min(display.getMaxStackSize(), entry.getMaxAmount())));
        ItemMeta meta = display.getItemMeta();
        if (meta != null) {
            double pct = pool.getTotalWeight() > 0 ? (entry.getWeight() / pool.getTotalWeight()) * 100.0 : 0.0;
            List<String> lore = List.of(
                    "<gray>Amount: <white>" + entry.getMinAmount() + " - " + entry.getMaxAmount(),
                    "<gray>Weight: <yellow>" + GuiHelper.FMT_1.format(entry.getWeight()) + " <dark_gray>(" + GuiHelper.FMT_1.format(pct) + "%)",
                    "<gray>Chance Gate: <aqua>" + Math.round(entry.getChance() * 100) + "%",
                    "",
                    "<yellow>Left/Right: <white>Weight +/-1 <dark_gray>(Shift: +/-5)",
                    "<yellow>Drop (Q): <white>Edit Max Amount",
                    "<red>Shift+Drop: <white>Remove Item"
            );
            meta.lore(CreateItem.stringListToComponent(lore));
            display.setItemMeta(meta);
        }
        return display;
    }

    @Override
    protected void onEntryClick(Player player, LootEntry entry, InventoryClickEvent event) {
        ClickType click = event.getClick();
        if (click == ClickType.CONTROL_DROP) {
            pool.getEntries().remove(entry);
            plugin.getStorage().saveLootPools(false);
            refresh(player);
            return;
        }
        if (click == ClickType.DROP) {
            player.closeInventory();
            plugin.getChatPromptManager().promptInt(player, "<gold>Enter max amount (1-" + entry.getItem().getMaxStackSize() + "):", val -> {
                entry.setMaxAmount(val);
                plugin.getStorage().saveLootPools(false);
                new LootPoolEditorGui(plugin, pool).open(player);
            }, () -> new LootPoolEditorGui(plugin, pool).open(player));
            return;
        }
        double step = event.isShiftClick() ? 5.0 : 1.0;
        entry.setWeight(entry.getWeight() + (event.isLeftClick() ? step : -step));
        plugin.getStorage().saveLootPools(false);
        refresh(player);
    }

    @Override
    protected void buildControls(Player player) {
        setItem(45, GuiHelper.backButton(), e -> new LootPoolListGui(plugin).open(player));

        setItem(4, CreateItem.createItem(
                Material.BOOK,
                "<green>Click ANY item in your inventory!",
                "<gray>It will be cloned into this loot pool."
        ));

        setItem(46, CreateItem.createItem(
                Material.EXPERIENCE_BOTTLE,
                "<aqua>Rolls: <white>" + pool.getMinRolls() + " - " + pool.getMaxRolls(),
                List.of("<gray>Left/Right: Min +/-1", "<gray>Shift+Left/Right: Max +/-1")
        ), e -> {
            int delta = e.isLeftClick() ? 1 : -1;
            if (e.isShiftClick()) pool.setMaxRolls(pool.getMaxRolls() + delta);
            else pool.setMinRolls(pool.getMinRolls() + delta);
            plugin.getStorage().saveLootPools(false);
            refresh(player);
        });

        setItem(47, CreateItem.createItem(
                pool.isVanillaScatter() ? Material.LIME_DYE : Material.GRAY_DYE,
                "<yellow>Vanilla Scatter: " + (pool.isVanillaScatter() ? "<green>ON" : "<red>OFF"),
                "<gray>Places items randomly across chest slots."
        ), e -> {
            pool.setVanillaScatter(!pool.isVanillaScatter());
            plugin.getStorage().saveLootPools(false);
            refresh(player);
        });

        setItem(52, CreateItem.createItem(
                pool.isSplitStacks() ? Material.LIME_DYE : Material.GRAY_DYE,
                "<yellow>Split Stacks: " + (pool.isSplitStacks() ? "<green>ON" : "<red>OFF"),
                "<gray>Splits rolled stacks organically like vanilla."
        ), e -> {
            pool.setSplitStacks(!pool.isSplitStacks());
            plugin.getStorage().saveLootPools(false);
            refresh(player);
        });

        setItem(53, CreateItem.createItem(
                Material.TNT,
                "<red><bold>Delete Pool",
                "<gray>Shift-Click to delete this loot pool."
        ), e -> {
            if (!e.isShiftClick()) {
                Messages.send(player, "<red>Hold Shift + Click to confirm deletion.");
                return;
            }
            plugin.getStorage().getLootPoolsMap().remove(pool.getId());
            plugin.getStorage().saveLootPools(false);
            new LootPoolListGui(plugin).open(player);
        });
    }
}
