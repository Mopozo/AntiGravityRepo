package mopo.mopoRngFishing.manager;

import agent.agentLib.permissions.PermissionUtil;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.model.EffectiveStats;
import mopo.mopoRngFishing.model.PlayerData;
import mopo.mopoRngFishing.model.RingAttributes;
import mopo.mopoRngFishing.model.StatType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.EnumMap;

public class StatsCalculator {

    private static final String[] STAT_PERM_PREFIXES = {
            "moporngfishing.luck.",
            "moporngfishing.luckmult.",
            "moporngfishing.speed.",
            "moporngfishing.expmult.",
            "moporngfishing.sellmult.",
            "moporngfishing.mutationluck."
    };

    private final MopoRngFishing plugin;
    private final PlayerDataManager playerDataManager;
    private final RingManager ringManager;
    private final RodSkillManager rodSkillManager;
    private boolean sumMode = false;

    private double multiplierFlatBonusPerPoint = 1.0;
    private double multiplierScale = 1.0;
    private double minFinalLuck = -0.99;
    private double maxFinalLuck = -1.0;

    private double weightPlayerBase = 1.0;
    private double weightPermissions = 1.0;
    private double weightRings = 1.0;
    private double weightRodSkills = 1.0;

    public StatsCalculator(MopoRngFishing plugin, PlayerDataManager playerDataManager, RingManager ringManager, RodSkillManager rodSkillManager) {
        this.plugin = plugin;
        this.playerDataManager = playerDataManager;
        this.ringManager = ringManager;
        this.rodSkillManager = rodSkillManager;
        reloadConfigValues();
    }

    public void reloadConfigValues() {
        var cfg = plugin.getConfig();
        this.sumMode = "SUM".equalsIgnoreCase(cfg.getString("settings.permissionStatMode", "MAX"));
        this.multiplierFlatBonusPerPoint = cfg.getDouble("luck.multiplierFlatBonusPerPoint", 1.0);
        this.multiplierScale = cfg.getDouble("luck.multiplierScale", 1.0);
        this.minFinalLuck = Math.max(-0.99, cfg.getDouble("luck.minFinalLuck", -0.99));
        this.maxFinalLuck = cfg.getDouble("luck.maxFinalLuck", -1.0);

        this.weightPlayerBase = cfg.getDouble("luck.sourceWeights.playerBase", 1.0);
        this.weightPermissions = cfg.getDouble("luck.sourceWeights.permissions", 1.0);
        this.weightRings = cfg.getDouble("luck.sourceWeights.rings", 1.0);
        this.weightRodSkills = cfg.getDouble("luck.sourceWeights.rodSkills", 1.0);
    }

    public EffectiveStats calculate(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!rodSkillManager.isUsableFishingRod(hand)) {
            hand = player.getInventory().getItemInOffHand();
        }
        return calculate(player, hand);
    }

    public EffectiveStats calculate(Player player, ItemStack rod) {
        PlayerData data = playerDataManager.get(player);
        double[] permStats = PermissionUtil.extractDoubleStats(player, STAT_PERM_PREFIXES, sumMode);

        double permLuck = permStats[0];
        double permLuckMult = permStats[1];
        double permSpeed = permStats[2];
        double permExpMult = permStats[3];
        double permSellMult = permStats[4];
        double permMutationLuck = permStats[5];

        RingAttributes rings = ringManager.getTotalEquippedRingStats(player);
        EnumMap<StatType, Double> rodBonuses = rodSkillManager.getRodBonuses(rod);

        double rodLuck = rodBonuses.getOrDefault(StatType.LUCK, 0.0);
        double rodLuckMult = rodBonuses.getOrDefault(StatType.LUCK_MULTIPLIER, 0.0);
        double rodSpeed = rodBonuses.getOrDefault(StatType.FISHING_SPEED, 0.0);
        double rodMutationLuck = rodBonuses.getOrDefault(StatType.MUTATION_LUCK, 0.0);
        double rodExpMult = rodBonuses.getOrDefault(StatType.EXP_MULTIPLIER, 0.0);
        double rodSellMult = rodBonuses.getOrDefault(StatType.SELL_MULTIPLIER, 0.0);
        double doubleCatch = Math.min(1.0, Math.max(0.0, rodBonuses.getOrDefault(StatType.DOUBLE_CATCH, 0.0)));

        double weightedPlayerBase = data.getBaseLuck() * weightPlayerBase;
        double weightedPermLuck = permLuck * weightPermissions;
        double weightedRingLuck = rings.getLuck() * weightRings;
        double weightedRodLuck = rodLuck * weightRodSkills;
        double totalBaseLuck = weightedPlayerBase + weightedPermLuck + weightedRingLuck + weightedRodLuck;

        double totalLuckMult = Math.max(0.0, data.getBaseLuckMultiplier() + permLuckMult + rings.getLuckMultiplier() + rodLuckMult);
        double bonusMult = totalLuckMult - 1.0;
        double flatBonusFromMult = bonusMult * multiplierFlatBonusPerPoint;
        double effectiveMult = Math.max(0.0, 1.0 + bonusMult * multiplierScale);
        double rawFinalLuck = (totalBaseLuck + flatBonusFromMult) * effectiveMult;
        double finalLuck = Math.max(minFinalLuck, maxFinalLuck > 0.0 ? Math.min(maxFinalLuck, rawFinalLuck) : rawFinalLuck);

        double totalSpeed = data.getBaseFishingSpeed() + permSpeed + rings.getFishingSpeed() + rodSpeed;
        double totalMutationLuck = data.getBaseMutationLuck() + permMutationLuck + rings.getMutationLuck() + rodMutationLuck;
        double totalExpMult = Math.max(0.0, data.getBaseExpMultiplier() + permExpMult + rings.getExpMultiplier() + rodExpMult);
        double totalSellMult = Math.max(0.0, data.getBaseSellMultiplier() + permSellMult + rings.getSellMultiplier() + rodSellMult);

        return new EffectiveStats(
                finalLuck,
                totalBaseLuck,
                totalLuckMult,
                flatBonusFromMult,
                totalSpeed,
                totalMutationLuck,
                totalExpMult,
                totalSellMult,
                doubleCatch,
                weightedPlayerBase,
                weightedPermLuck,
                weightedRingLuck,
                weightedRodLuck,
                permSpeed,
                rings.getFishingSpeed(),
                rodSpeed
        );
    }
}
