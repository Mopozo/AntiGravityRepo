package mopo.mopoDungeons.model;

import java.util.ArrayList;
import java.util.List;

public class LootPool {
    private final String id;
    private String displayName;
    private int minRolls;
    private int maxRolls;
    private boolean vanillaScatter;
    private boolean splitStacks;
    private final List<LootEntry> entries;

    public LootPool(String id, String displayName, int minRolls, int maxRolls, boolean vanillaScatter, boolean splitStacks) {
        this.id = id;
        this.displayName = displayName != null ? displayName : id;
        this.minRolls = Math.max(1, minRolls);
        this.maxRolls = Math.max(this.minRolls, maxRolls);
        this.vanillaScatter = vanillaScatter;
        this.splitStacks = splitStacks;
        this.entries = new ArrayList<>();
    }

    public double getTotalWeight() {
        double total = 0.0;
        for (LootEntry entry : entries) {
            total += entry.getWeight();
        }
        return total;
    }

    public String getId() { return id; }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public int getMinRolls() { return minRolls; }
    public void setMinRolls(int minRolls) {
        this.minRolls = Math.max(1, minRolls);
        if (this.maxRolls < this.minRolls) this.maxRolls = this.minRolls;
    }

    public int getMaxRolls() { return maxRolls; }
    public void setMaxRolls(int maxRolls) { this.maxRolls = Math.max(this.minRolls, maxRolls); }

    public boolean isVanillaScatter() { return vanillaScatter; }
    public void setVanillaScatter(boolean vanillaScatter) { this.vanillaScatter = vanillaScatter; }

    public boolean isSplitStacks() { return splitStacks; }
    public void setSplitStacks(boolean splitStacks) { this.splitStacks = splitStacks; }

    public List<LootEntry> getEntries() { return entries; }
}
