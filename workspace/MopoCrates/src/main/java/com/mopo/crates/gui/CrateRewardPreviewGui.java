package com.mopo.crates.gui;

import agent.agentLib.gui.PaginatedGui;
import agent.agentLib.items.CreateItem;
import com.mopo.crates.MopoCratesPlugin;
import com.mopo.crates.model.CrateDefinition;
import com.mopo.crates.model.CrateReward;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CrateRewardPreviewGui extends PaginatedGui<CrateReward> {
    private static final int[] SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34
    };

    private final MopoCratesPlugin plugin;
    private final CrateDefinition crate;

    public CrateRewardPreviewGui(MopoCratesPlugin plugin, CrateDefinition crate) {
        super(54, crate.displayName + " <dark_gray>• <gray>Preview");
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
    protected ItemStack renderEntry(Player player, CrateReward r) {
        ItemStack icon = plugin.openingService().buildRewardItem(r);
        double total = crate.totalWeight();
        double pct = total > 0 ? (r.weight / total) * 100.0 : 0.0;
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Chance: <yellow>" + String.format(Locale.US, "%.2f%%", pct));
        if (r.amount > 1) lore.add("<gray>Amount: <white>x" + r.amount);
        return CreateItem.createItem(icon.getType(), Math.max(1, Math.min(64, r.amount)), r.displayName, lore);
    }

    @Override
    protected void onEntryClick(Player player, CrateReward entry, InventoryClickEvent event) {
        // Preview only
    }
}
