package mopo.mopoRngFishing.model;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class PlayerData {

    public record Snapshot(
            UUID uuid,
            String lastKnownName,
            double baseLuck,
            double baseLuckMultiplier,
            double baseFishingSpeed,
            double baseExpMultiplier,
            double baseSellMultiplier,
            double baseMutationLuck,
            int level,
            double exp,
            int rebirths,
            double fallbackBalance,
            int totalCatches,
            Map<String, Integer> caughtDrops
    ) {}

    private final UUID uuid;
    private String lastKnownName;

    private double baseLuck = 0.0;
    private double baseLuckMultiplier = 1.0;
    private double baseFishingSpeed = 0.0;
    private double baseExpMultiplier = 1.0;
    private double baseSellMultiplier = 1.0;
    private double baseMutationLuck = 0.0;

    private int level = 1;
    private double exp = 0.0;
    private int rebirths = 0;
    private double fallbackBalance = 0.0;
    private int totalCatches = 0;
    private final Map<String, Integer> caughtDrops = new HashMap<>();
    private volatile boolean dirty = false;

    public PlayerData(UUID uuid, String lastKnownName) {
        this.uuid = uuid;
        this.lastKnownName = lastKnownName;
    }

    public boolean isDirty() { return dirty; }
    public void markDirty() { this.dirty = true; }
    public void clearDirty() { this.dirty = false; }

    public Snapshot toSnapshot() {
        return new Snapshot(
                uuid,
                lastKnownName,
                baseLuck,
                baseLuckMultiplier,
                baseFishingSpeed,
                baseExpMultiplier,
                baseSellMultiplier,
                baseMutationLuck,
                level,
                exp,
                rebirths,
                fallbackBalance,
                totalCatches,
                Map.copyOf(caughtDrops)
        );
    }

    public double getStat(StatType stat) {
        return switch (stat) {
            case LUCK -> baseLuck;
            case LUCK_MULTIPLIER -> baseLuckMultiplier;
            case FISHING_SPEED -> baseFishingSpeed;
            case MUTATION_LUCK -> baseMutationLuck;
            case EXP_MULTIPLIER -> baseExpMultiplier;
            case SELL_MULTIPLIER -> baseSellMultiplier;
            case DOUBLE_CATCH -> 0.0;
        };
    }

    public void setStat(StatType stat, double value) {
        switch (stat) {
            case LUCK -> baseLuck = value;
            case LUCK_MULTIPLIER -> baseLuckMultiplier = Math.max(0.0, value);
            case FISHING_SPEED -> baseFishingSpeed = value;
            case MUTATION_LUCK -> baseMutationLuck = value;
            case EXP_MULTIPLIER -> baseExpMultiplier = Math.max(0.0, value);
            case SELL_MULTIPLIER -> baseSellMultiplier = Math.max(0.0, value);
            case DOUBLE_CATCH -> { return; }
        }
        this.dirty = true;
    }

    public void addStat(StatType stat, double delta) {
        setStat(stat, getStat(stat) + delta);
    }

    public void incrementDropCount(String dropId, int amount) {
        String key = dropId.toLowerCase();
        caughtDrops.put(key, caughtDrops.getOrDefault(key, 0) + amount);
        this.dirty = true;
    }

    public int getDropCount(String dropId) {
        return caughtDrops.getOrDefault(dropId.toLowerCase(), 0);
    }

    public void setDropCount(String dropId, int count) {
        String key = dropId.toLowerCase();
        if (count <= 0) {
            caughtDrops.remove(key);
        } else {
            caughtDrops.put(key, count);
        }
        this.dirty = true;
    }

    public void putLoadedDropCount(String dropId, int count) {
        if (count > 0) {
            caughtDrops.put(dropId.toLowerCase(), count);
        }
    }

    public void resetProgress() {
        baseLuck = 0.0;
        baseLuckMultiplier = 1.0;
        baseFishingSpeed = 0.0;
        baseExpMultiplier = 1.0;
        baseSellMultiplier = 1.0;
        baseMutationLuck = 0.0;
        level = 1;
        exp = 0.0;
        rebirths = 0;
        totalCatches = 0;
        caughtDrops.clear();
        this.dirty = true;
    }

    public UUID getUuid() { return uuid; }
    public String getLastKnownName() { return lastKnownName; }
    public void setLastKnownName(String lastKnownName) {
        if (lastKnownName != null && !lastKnownName.equals(this.lastKnownName)) {
            this.lastKnownName = lastKnownName;
            this.dirty = true;
        }
    }
    public double getBaseLuck() { return baseLuck; }
    public void setBaseLuck(double baseLuck) { this.baseLuck = baseLuck; this.dirty = true; }
    public double getBaseLuckMultiplier() { return baseLuckMultiplier; }
    public void setBaseLuckMultiplier(double baseLuckMultiplier) { this.baseLuckMultiplier = baseLuckMultiplier; this.dirty = true; }
    public double getBaseFishingSpeed() { return baseFishingSpeed; }
    public void setBaseFishingSpeed(double baseFishingSpeed) { this.baseFishingSpeed = baseFishingSpeed; this.dirty = true; }
    public double getBaseExpMultiplier() { return baseExpMultiplier; }
    public void setBaseExpMultiplier(double baseExpMultiplier) { this.baseExpMultiplier = baseExpMultiplier; this.dirty = true; }
    public double getBaseSellMultiplier() { return baseSellMultiplier; }
    public void setBaseSellMultiplier(double baseSellMultiplier) { this.baseSellMultiplier = baseSellMultiplier; this.dirty = true; }
    public double getBaseMutationLuck() { return baseMutationLuck; }
    public void setBaseMutationLuck(double baseMutationLuck) { this.baseMutationLuck = baseMutationLuck; this.dirty = true; }
    public int getLevel() { return level; }
    public void setLevel(int level) { this.level = Math.max(1, level); this.dirty = true; }
    public double getExp() { return exp; }
    public void setExp(double exp) { this.exp = Math.max(0.0, exp); this.dirty = true; }
    public int getRebirths() { return rebirths; }
    public void setRebirths(int rebirths) { this.rebirths = Math.max(0, rebirths); this.dirty = true; }
    public double getFallbackBalance() { return fallbackBalance; }
    public void setFallbackBalance(double fallbackBalance) { this.fallbackBalance = Math.max(0.0, fallbackBalance); this.dirty = true; }
    public int getTotalCatches() { return totalCatches; }
    public void setTotalCatches(int totalCatches) { this.totalCatches = Math.max(0, totalCatches); this.dirty = true; }
    public void incrementTotalCatches() { this.totalCatches++; this.dirty = true; }
    public Map<String, Integer> getCaughtDrops() { return caughtDrops; }
}
