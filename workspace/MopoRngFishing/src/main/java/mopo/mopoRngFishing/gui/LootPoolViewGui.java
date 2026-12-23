package mopo.mopoRngFishing.gui;

import agent.agentLib.gui.PaginatedGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.model.EffectiveStats;
import mopo.mopoRngFishing.model.FishingDrop;
import mopo.mopoRngFishing.model.Mutation;
import mopo.mopoRngFishing.model.Rarity;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class LootPoolViewGui extends PaginatedGui<FishingDrop> {

    private static final int[] CONTENT_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };

    private final MopoRngFishing plugin;
    private EffectiveStats viewerStats;

    public LootPoolViewGui(MopoRngFishing plugin) {
        super(54, "<aqua><bold>Fishing Loot Pool</bold></aqua>");
        this.plugin = plugin;
    }

    @Override
    protected List<FishingDrop> getEntries(Player player) {
        return plugin.getLootPoolManager().getAllDropsSorted();
    }

    @Override
    protected int[] getContentSlots() {
        return CONTENT_SLOTS;
    }

    @Override
    protected ItemStack renderEntry(Player player, FishingDrop drop) {
        EffectiveStats stats = viewerStats != null ? viewerStats : plugin.getStatsCalculator().calculate(player);
        Rarity rarity = plugin.getRarityManager().getRarity(drop.getRarityId());
        double baseChance = plugin.getLootPoolManager().getBaseChance(drop) * 100.0;
        double liveChance = plugin.getLootPoolManager().getChance(drop, stats.finalLuck()) * 100.0;

        ItemStack icon = drop.getItem();
        icon.setAmount(1);
        List<Component> lore = new ArrayList<>();
        lore.add(Messages.simpleComponent("<i:false><gray>Rarity: " + rarity.getDisplayName()));
        lore.add(Messages.simpleComponent("<i:false><gray>Base Chance: <white>" + String.format("%.2f%%", baseChance)));
        lore.add(Messages.simpleComponent("<i:false><gray>Your Chance: <green>" + String.format("%.2f%%", liveChance)));
        lore.add(Messages.simpleComponent("<i:false><gray>Sell Value: <gold>" + plugin.getEconomyManager().format(drop.getSellValue())));
        lore.add(Messages.simpleComponent("<i:false><gray>EXP Reward: <light_purple>" + Messages.numberFormat(drop.getExpReward())));
        if (drop.getForcedMutationId() != null) {
            Mutation mut = plugin.getMutationManager().getMutation(drop.getForcedMutationId());
            lore.add(Messages.simpleComponent("<i:false><gray>Mutation: " + mut.getDisplayName()));
        } else {
            lore.add(Messages.simpleComponent("<i:false><gray>Mutation: <aqua>Random Pool"));
        }
        lore.add(Messages.simpleComponent("<i:false><dark_gray>Caught: " + plugin.getPlayerDataManager().get(player).getDropCount(drop.getId())));
        icon.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
        return icon;
    }

    @Override
    protected void onEntryClick(Player player, FishingDrop entry, InventoryClickEvent event) {
        // View-only
    }

    @Override
    protected void buildBackground(Player player) {
        this.viewerStats = plugin.getStatsCalculator().calculate(player);
        fillBorder(CreateItem.blackGlass());
    }

    @Override
    protected void buildControls(Player player) {
        EffectiveStats stats = viewerStats != null ? viewerStats : plugin.getStatsCalculator().calculate(player);
        setItem(45, CreateItem.createItem(Material.BARRIER, "<red>Back to Hub"), e -> new FishingHubGui(plugin).open(player));
        setItem(49, CreateItem.createItem(
                Material.NETHER_STAR,
                "<aqua><bold>Your Final Luck: <white>" + Messages.numberFormat(stats.finalLuck()),
                List.of(
                        "<gray>Total Base Luck: <green>" + Messages.numberFormat(stats.totalBaseLuck()),
                        "<dark_gray>• Player: <white>" + Messages.numberFormat(stats.playerBaseLuck()),
                        "<dark_gray>• Perms: <white>" + Messages.numberFormat(stats.permLuck()),
                        "<dark_gray>• Rings: <white>" + Messages.numberFormat(stats.ringLuck()),
                        "<dark_gray>• Rod: <white>" + Messages.numberFormat(stats.rodLuck()),
                        "<gray>Luck Multiplier: <green>" + Messages.numberFormat(stats.luckMultiplier()) + "x <dark_gray>(+" + Messages.numberFormat(stats.luckMultFlatBonus()) + " flat)",
                        "<gray>Luck Power: <yellow>" + Messages.numberFormat(plugin.getLootPoolManager().getLuckPower()) + "x"
                )
        ));
    }
}
