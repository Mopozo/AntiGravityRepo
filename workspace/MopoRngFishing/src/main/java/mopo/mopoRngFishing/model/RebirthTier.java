package mopo.mopoRngFishing.model;

import java.util.Map;

public record RebirthTier(
        int tier,
        int requiredLevel,
        double requiredMoney,
        int requiredTotalCatches,
        Map<String, Integer> requiredDrops,
        String requiredPermission,
        double rewardBaseLuck,
        double rewardLuckMultiplier,
        double rewardFishingSpeed,
        double rewardExpMultiplier,
        double rewardSellMultiplier
) {}
