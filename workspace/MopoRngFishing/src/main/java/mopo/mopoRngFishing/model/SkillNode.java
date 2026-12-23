package mopo.mopoRngFishing.model;

import org.bukkit.Material;

import java.util.List;

public class SkillNode {
    private final String id;
    private final String name;
    private final Material icon;
    private final int slot;
    private final StatType statType;
    private final int maxTier;
    private final double unlockCost;
    private final double baseUpgradeCost;
    private final double costMultiplier;
    private final double valuePerTier;
    private final List<String> prerequisites;
    private final List<String> description;

    public SkillNode(String id, String name, Material icon, int slot, StatType statType,
                     int maxTier, double unlockCost, double baseUpgradeCost, double costMultiplier,
                     double valuePerTier, List<String> prerequisites, List<String> description) {
        this.id = id.toLowerCase();
        this.name = name;
        this.icon = icon;
        this.slot = slot;
        this.statType = statType;
        this.maxTier = maxTier;
        this.unlockCost = unlockCost;
        this.baseUpgradeCost = baseUpgradeCost;
        this.costMultiplier = costMultiplier;
        this.valuePerTier = valuePerTier;
        this.prerequisites = List.copyOf(prerequisites);
        this.description = List.copyOf(description);
    }

    public double getCostForNextTier(int currentTier) {
        if (currentTier <= 0) {
            return unlockCost;
        }
        return baseUpgradeCost * Math.pow(costMultiplier, currentTier - 1);
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public Material getIcon() { return icon; }
    public int getSlot() { return slot; }
    public StatType getStatType() { return statType; }
    public int getMaxTier() { return maxTier; }
    public double getUnlockCost() { return unlockCost; }
    public double getBaseUpgradeCost() { return baseUpgradeCost; }
    public double getCostMultiplier() { return costMultiplier; }
    public double getValuePerTier() { return valuePerTier; }
    public List<String> getPrerequisites() { return prerequisites; }
    public List<String> getDescription() { return description; }
}
