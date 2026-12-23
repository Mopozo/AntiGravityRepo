package com.mopo.crates.gui;

import agent.agentLib.gui.PaginatedGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import com.mopo.crates.MopoCratesPlugin;
import com.mopo.crates.model.CrateDefinition;
import com.mopo.crates.model.CrateReward;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CrateRewardsGui extends PaginatedGui<CrateReward> {
    private static final int[] SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34
    };

    private final MopoCratesPlugin plugin;
    private final CrateDefinition crate;

    public CrateRewardsGui(MopoCratesPlugin plugin, CrateDefinition crate) {
        super(54, "<green><bold>Rewards <dark_gray>• <yellow>" + crate.id);
        this.plugin = plugin;
        this.crate = crate;
    }

    @Override
    protected List<CrateReward> getEntries(Player player) {
        return crate.rewards == null ? List.of() : crate.rewards;
    }

    @Override
    protected int[] getContentSlots() {
        return SLOTS;
    }

    @Override
    protected void buildBackground(Player player) {
        fillBorder(CreateItem.blackGlass());
    }

    @Override
    protected void buildControls(Player player) {
        setItem(45, CreateItem.createItem(Material.ARROW, "<yellow>← Back to Crate",
                "<gray>Return to crate settings."),
                e -> new CrateEditorGui(plugin, crate).open(player));

        setItem(52, CreateItem.createItem(Material.LIME_DYE, "<green><bold>+ Add Held Item",
                "<gray>Adds the item currently in your",
                "<gray>main hand as a new reward."), e -> {
            ItemStack hand = player.getInventory().getItemInMainHand();
            if (hand.getType().isAir()) {
                Messages.send(player, "<red>Hold an item in your main hand first!");
                return;
            }
            CrateReward r = new CrateReward();
            r.id = "reward_" + (crate.rewards.size() + 1) + "_" + (System.currentTimeMillis() % 1000);
            r.material = hand.getType().name();
            r.amount = hand.getAmount();
            r.displayName = CreateItem.getItemNameMM(hand);
            if (r.displayName == null || r.displayName.isBlank()) {
                r.displayName = "<yellow>" + CreateItem.formatMaterialName(hand.getType());
            }
            r.itemBase64 = CreateItem.serializeItem(hand);
            r.weight = 10.0;
            crate.rewards.add(r);
            plugin.dataStore().saveCrateAsync(crate);
            Messages.send(player, "<green>Added reward " + r.displayName + "<green>!");
            refresh(player);
        });
    }

    @Override
    protected ItemStack renderEntry(Player player, CrateReward r) {
        ItemStack icon = plugin.openingService().buildRewardItem(r);
        double total = crate.totalWeight();
        double pct = total > 0 ? (r.weight / total) * 100.0 : 0.0;
        List<String> lore = new ArrayList<>();
        lore.add("<dark_gray>ID: <gray>" + r.id);
        lore.add("<gray>Weight: <yellow>" + String.format(Locale.US, "%.2f", r.weight)
                + " <dark_gray>(" + String.format(Locale.US, "%.2f%%", pct) + ")");
        lore.add("<gray>Give Item: " + (r.giveItem ? "<green>YES" : "<red>NO"));
        lore.add("<gray>Broadcast: " + (r.broadcast ? "<green>YES" : "<red>NO"));
        lore.add("<gray>Commands: <aqua>" + (r.commands == null ? 0 : r.commands.size()));
        lore.add("");
        lore.add("<green>Left-Click <gray>to edit weight");
        lore.add("<yellow>Right-Click <gray>to toggle broadcast");
        lore.add("<red>Shift-Click <gray>to remove reward");
        return CreateItem.createItem(icon.getType(), Math.max(1, Math.min(64, r.amount)), r.displayName, lore);
    }

    @Override
    protected void onEntryClick(Player player, CrateReward r, InventoryClickEvent event) {
        if (event.isShiftClick()) {
            crate.rewards.remove(r);
            plugin.dataStore().saveCrateAsync(crate);
            Messages.send(player, "<red>Removed reward <yellow>" + r.id);
            refresh(player);
            return;
        }
        if (event.isRightClick()) {
            r.broadcast = !r.broadcast;
            plugin.dataStore().saveCrateAsync(crate);
            Messages.send(player, "<green>Broadcast for <yellow>" + r.id + "<green>: " + (r.broadcast ? "ON" : "OFF"));
            refresh(player);
            return;
        }
        player.closeInventory();
        plugin.chatPrompts().promptDouble(player, "<yellow>Enter new weight for <white>" + r.id + "<yellow>:", val -> {
            r.weight = Math.max(0.01, val);
            plugin.dataStore().saveCrateAsync(crate);
            Messages.send(player, "<green>Updated weight to <yellow>" + r.weight);
            new CrateRewardsGui(plugin, crate).open(player);
        }, () -> new CrateRewardsGui(plugin, crate).open(player));
    }
}
