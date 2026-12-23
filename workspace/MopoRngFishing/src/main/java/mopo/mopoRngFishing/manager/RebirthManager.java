package mopo.mopoRngFishing.manager;

import agent.agentLib.messages.Messages;
import agent.agentLib.particles.ParticleAnimations;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.model.PlayerData;
import mopo.mopoRngFishing.model.RebirthTier;
import org.bukkit.Color;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class RebirthManager {

    private final MopoRngFishing plugin;
    private final PlayerDataManager playerDataManager;
    private final EconomyManager economyManager;
    private final Map<Integer, RebirthTier> tiers = new LinkedHashMap<>();

    public RebirthManager(MopoRngFishing plugin, PlayerDataManager playerDataManager, EconomyManager economyManager) {
        this.plugin = plugin;
        this.playerDataManager = playerDataManager;
        this.economyManager = economyManager;
        load();
    }

    public void load() {
        tiers.clear();
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("rebirths");
        if (section == null) return;
        for (String key : section.getKeys(false)) {
            int tierNum;
            try {
                tierNum = Integer.parseInt(key);
            } catch (NumberFormatException ex) {
                continue;
            }
            ConfigurationSection sub = section.getConfigurationSection(key);
            if (sub == null) continue;
            Map<String, Integer> reqDrops = new LinkedHashMap<>();
            ConfigurationSection dropsSec = sub.getConfigurationSection("requiredDrops");
            if (dropsSec != null) {
                for (String dropId : dropsSec.getKeys(false)) {
                    reqDrops.put(dropId.toLowerCase(), dropsSec.getInt(dropId, 1));
                }
            }
            ConfigurationSection rewards = sub.getConfigurationSection("rewards");
            RebirthTier tier = new RebirthTier(
                    tierNum,
                    sub.getInt("requiredLevel", 5 * tierNum),
                    sub.getDouble("requiredMoney", 2500.0 * tierNum),
                    sub.getInt("requiredTotalCatches", 0),
                    reqDrops,
                    sub.getString("requiredPermission", ""),
                    rewards != null ? rewards.getDouble("baseLuck", 0.25) : 0.25,
                    rewards != null ? rewards.getDouble("luckMultiplier", 0.1) : 0.1,
                    rewards != null ? rewards.getDouble("fishingSpeed", 0.5) : 0.5,
                    rewards != null ? rewards.getDouble("expMultiplier", 0.15) : 0.15,
                    rewards != null ? rewards.getDouble("sellMultiplier", 0.15) : 0.15
            );
            tiers.put(tierNum, tier);
        }
    }

    public RebirthTier getNextTier(PlayerData data) {
        int next = data.getRebirths() + 1;
        RebirthTier configured = tiers.get(next);
        if (configured != null) {
            return configured;
        }
        int extra = Math.max(1, next - tiers.size());
        return new RebirthTier(
                next,
                30 + extra * 8,
                250000.0 * Math.pow(1.6, extra),
                500 + extra * 200,
                Map.of(),
                "",
                1.0,
                0.30,
                1.5,
                0.40,
                0.50
        );
    }

    public List<String> getMissingRequirements(Player player, RebirthTier tier) {
        PlayerData data = playerDataManager.get(player);
        List<String> missing = new ArrayList<>();
        if (data.getLevel() < tier.requiredLevel()) {
            missing.add("Level " + data.getLevel() + "/" + tier.requiredLevel());
        }
        if (tier.requiredMoney() > 0 && !economyManager.has(player, tier.requiredMoney())) {
            missing.add("Money " + economyManager.format(economyManager.getBalance(player)) + "/" + economyManager.format(tier.requiredMoney()));
        }
        if (tier.requiredTotalCatches() > 0 && data.getTotalCatches() < tier.requiredTotalCatches()) {
            missing.add("Total Catches " + data.getTotalCatches() + "/" + tier.requiredTotalCatches());
        }
        for (Map.Entry<String, Integer> entry : tier.requiredDrops().entrySet()) {
            int owned = data.getDropCount(entry.getKey());
            if (owned < entry.getValue()) {
                missing.add("Drop '" + entry.getKey() + "' " + owned + "/" + entry.getValue());
            }
        }
        if (tier.requiredPermission() != null && !tier.requiredPermission().isBlank() && !player.hasPermission(tier.requiredPermission())) {
            missing.add("Permission: " + tier.requiredPermission());
        }
        return missing;
    }

    public boolean tryRebirth(Player player) {
        PlayerData data = playerDataManager.get(player);
        RebirthTier next = getNextTier(data);
        List<String> missing = getMissingRequirements(player, next);
        if (!missing.isEmpty()) {
            Messages.send(player, "<red>You do not meet all requirements for Rebirth #" + next.tier() + ":");
            for (String m : missing) {
                Messages.send(player, "<gray>• <red>" + m);
            }
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
            return false;
        }
        if (next.requiredMoney() > 0 && !economyManager.withdraw(player, next.requiredMoney())) {
            Messages.send(player, "<red>Failed to withdraw rebirth cost.");
            return false;
        }

        // Reset level & EXP only; rod skills, rings, and items are preserved.
        data.setLevel(1);
        data.setExp(0.0);
        data.setRebirths(next.tier());
        data.setBaseLuck(data.getBaseLuck() + next.rewardBaseLuck());
        data.setBaseLuckMultiplier(data.getBaseLuckMultiplier() + next.rewardLuckMultiplier());
        data.setBaseFishingSpeed(data.getBaseFishingSpeed() + next.rewardFishingSpeed());
        data.setBaseExpMultiplier(data.getBaseExpMultiplier() + next.rewardExpMultiplier());
        data.setBaseSellMultiplier(data.getBaseSellMultiplier() + next.rewardSellMultiplier());
        playerDataManager.save(data, true);

        Messages.send(player, "<gradient:#FFAA00:#FFFF55><bold>REBIRTH #" + next.tier() + "!</bold></gradient> <gray>Your fishing level & EXP reset, and you gained permanent stat bonuses!");
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.1f);
        ParticleAnimations.shootUpMultiColor(
                plugin,
                player.getLocation().add(0, 0.5, 0),
                player,
                List.of(Color.fromRGB(0xFFAA00), Color.fromRGB(0xFFFF55), Color.fromRGB(0xFF55FF)),
                3.5, 0.7, 25, 1.4f
        );
        return true;
    }
}
