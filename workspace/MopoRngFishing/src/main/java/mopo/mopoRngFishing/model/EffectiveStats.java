package mopo.mopoRngFishing.model;

public record EffectiveStats(
        double finalLuck,
        double totalBaseLuck,
        double luckMultiplier,
        double luckMultFlatBonus,
        double fishingSpeed,
        double mutationLuck,
        double expMultiplier,
        double sellMultiplier,
        double doubleCatchChance,
        double playerBaseLuck,
        double permLuck,
        double ringLuck,
        double rodLuck,
        double permSpeed,
        double ringSpeed,
        double rodSpeed
) {
    /**
     * Sum of all base luck sources (Player Base + Permissions + Rings + Rod Skills).
     */
    public double luck() {
        return totalBaseLuck;
    }

    /**
     * Final Luck passed into AgentLib's RNGPool.drawReward(finalLuck) and percentage previews.
     */
    public double poolLuck() {
        return finalLuck;
    }
}
