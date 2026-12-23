package mopo.mopoDungeons.model;

public class MobPoolEntry {
    private String mobId;
    private double weight;
    private int minCount;
    private int maxCount;

    public MobPoolEntry(String mobId, double weight, int minCount, int maxCount) {
        this.mobId = mobId;
        this.weight = Math.max(0.1, weight);
        this.minCount = Math.max(1, minCount);
        this.maxCount = Math.max(this.minCount, maxCount);
    }

    public String getMobId() { return mobId; }
    public void setMobId(String mobId) { this.mobId = mobId; }

    public double getWeight() { return weight; }
    public void setWeight(double weight) { this.weight = Math.max(0.1, weight); }

    public int getMinCount() { return minCount; }
    public void setMinCount(int minCount) {
        this.minCount = Math.max(1, minCount);
        if (this.maxCount < this.minCount) this.maxCount = this.minCount;
    }

    public int getMaxCount() { return maxCount; }
    public void setMaxCount(int maxCount) { this.maxCount = Math.max(this.minCount, maxCount); }
}
