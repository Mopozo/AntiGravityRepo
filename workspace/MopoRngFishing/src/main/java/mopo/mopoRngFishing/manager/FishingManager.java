package mopo.mopoRngFishing.manager;

import agent.agentLib.items.CreateItem;
import agent.agentLib.items.Items;
import agent.agentLib.messages.Messages;
import agent.agentLib.particles.ParticleAnimations;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.model.EffectiveStats;
import mopo.mopoRngFishing.model.FishingDrop;
import mopo.mopoRngFishing.model.Mutation;
import mopo.mopoRngFishing.model.PlayerData;
import mopo.mopoRngFishing.model.Rarity;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class FishingManager {

    public static final String KEY_DROP_ID = "drop_id";
    public static final String KEY_RARITY = "rarity";
    public static final String KEY_MUTATION = "mutation";

    private final MopoRngFishing plugin;
    private final LootPoolManager lootPoolManager;
    private final RarityManager rarityManager;
    private final MutationManager mutationManager;
    private final PlayerDataManager playerDataManager;
    private final StatsCalculator statsCalculator;
    private final EconomyManager economyManager;

    public FishingManager(MopoRngFishing plugin, LootPoolManager lootPoolManager, RarityManager rarityManager,
                          MutationManager mutationManager, PlayerDataManager playerDataManager,
                          StatsCalculator statsCalculator, EconomyManager economyManager) {
        this.plugin = plugin;
        this.lootPoolManager = lootPoolManager;
        this.rarityManager = rarityManager;
        this.mutationManager = mutationManager;
        this.playerDataManager = playerDataManager;
        this.statsCalculator = statsCalculator;
        this.economyManager = economyManager;
    }

    public record CatchResult(ItemStack item, FishingDrop drop, Rarity rarity, Mutation mutation,
                              double finalSellValue, double finalExp, boolean doubleCatch) {}

    public CatchResult rollCatch(Player player, ItemStack rod, Location particleOrigin) {
        EffectiveStats stats = statsCalculator.calculate(player, rod);
        FishingDrop drop = lootPoolManager.drawDrop(stats.poolLuck());
        if (drop == null) {
            return null;
        }

        Rarity rarity = rarityManager.getRarity(drop.getRarityId());
        Mutation mutation = drop.getForcedMutationId() != null
                ? mutationManager.getMutation(drop.getForcedMutationId())
                : mutationManager.rollMutation(stats.mutationLuck());

        double finalSellValue = Math.round(drop.getSellValue() * mutation.getSellMultiplier() * stats.sellMultiplier() * 100.0) / 100.0;
        double finalExp = Math.round(drop.getExpReward() * mutation.getExpMultiplier() * stats.expMultiplier() * 100.0) / 100.0;
        boolean doubleCatch = stats.doubleCatchChance() > 0 && ThreadLocalRandom.current().nextDouble() < stats.doubleCatchChance();

        ItemStack item = buildCaughtItem(drop, rarity, mutation, finalSellValue, finalExp);

        PlayerData data = playerDataManager.get(player);
        int count = doubleCatch ? 2 : 1;
        data.incrementTotalCatches();
        data.incrementDropCount(drop.getId(), count);
        playerDataManager.addExp(player, finalExp * count);

        if (rarityManager.shouldSpawnParticles(rarity) && particleOrigin != null) {
            ParticleAnimations.shootUpMultiColor(plugin, particleOrigin, player, rarity.getColors(), 3.2, 0.45, 22, 1.3f);
        }

        String mutLabel = mutation.isNone() ? "" : mutation.getDisplayName() + " ";
        String itemName = CreateItem.getItemNameMM(drop.getItem());
        String doubleTag = doubleCatch ? " <aqua><bold>(2x!)</bold></aqua>" : "";
        Messages.sendActionBar(player, "<gray>Caught " + rarity.getDisplayName() + " " + mutLabel + "<white>" + itemName + doubleTag
                + " <dark_gray>| <gold>" + economyManager.format(finalSellValue) + " <dark_gray>| <light_purple>+" + Messages.numberFormat(finalExp) + " EXP");

        if (rarityManager.shouldBroadcast(rarity)) {
            Bukkit.broadcast(Messages.simpleComponent(
                    "<dark_gray>[<aqua>Fishing</aqua>] <yellow>" + player.getName() + " <gray>caught " + rarity.getDisplayName()
                            + " " + mutLabel + "<white>" + itemName + "<gray>!"
            ));
        }

        return new CatchResult(item, drop, rarity, mutation, finalSellValue, finalExp, doubleCatch);
    }

    public ItemStack buildCaughtItem(FishingDrop drop, Rarity rarity, Mutation mutation, double finalSellValue, double finalExp) {
        ItemStack item = drop.getItem();
        item.setAmount(1);
        String baseName = CreateItem.getItemNameMM(item);
        String displayName = "<i:false>" + mutation.getPrefixTag() + baseName;
        item.setData(DataComponentTypes.CUSTOM_NAME, Messages.simpleComponent(displayName));

        List<Component> lore = new ArrayList<>();
        lore.add(Messages.simpleComponent("<i:false><gray>Rarity: " + rarity.getDisplayName()));
        if (!mutation.isNone()) {
            lore.add(Messages.simpleComponent("<i:false><gray>Mutation: " + mutation.getDisplayName()
                    + " <dark_gray>(" + Messages.numberFormat(mutation.getSellMultiplier()) + "x Value)"));
        }
        lore.add(Messages.simpleComponent("<i:false><gray>Sell Value: <gold>" + economyManager.format(finalSellValue)));
        lore.add(Messages.simpleComponent("<i:false><gray>EXP Reward: <light_purple>" + Messages.numberFormat(finalExp)));
        lore.add(Messages.simpleComponent("<i:false>"));
        lore.add(Messages.simpleComponent("<i:false><yellow>Use <white>/sellfish<yellow> to sell!"));
        item.setData(DataComponentTypes.LORE, ItemLore.lore(lore));

        if (mutation.isGlow()) {
            Items.glowItem(item, true);
        }

        Items.setDouble(item, plugin, EconomyManager.KEY_SELL_VALUE, finalSellValue);
        Items.setString(item, plugin, KEY_DROP_ID, drop.getId());
        Items.setString(item, plugin, KEY_RARITY, rarity.getId());
        Items.setString(item, plugin, KEY_MUTATION, mutation.getId());
        return item;
    }
}
