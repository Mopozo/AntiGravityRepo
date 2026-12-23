package mopo.mopoRngFishing.model;

public class RingAttributes {
    private String id;
    private String displayName;
    private double luck;
    private double luckMultiplier;
    private double fishingSpeed;
    private double expMultiplier;
    private double sellMultiplier;
    private double mutationLuck;

    public RingAttributes(String id, String displayName, double luck, double luckMultiplier, double fishingSpeed, double expMultiplier, double sellMultiplier, double mutationLuck) {
        this.id = id.toLowerCase();
        this.displayName = displayName;
        this.luck = luck;
        this.luckMultiplier = luckMultiplier;
        this.fishingSpeed = fishingSpeed;
        this.expMultiplier = expMultiplier;
        this.sellMultiplier = sellMultiplier;
        this.mutationLuck = mutationLuck;
    }

    public static RingAttributes empty() {
        return new RingAttributes("none", "Ring", 0, 0, 0, 0, 0, 0);
    }

    public void add(RingAttributes other) {
        if (other == null) return;
        this.luck += other.luck;
        this.luckMultiplier += other.luckMultiplier;
        this.fishingSpeed += other.fishingSpeed;
        this.expMultiplier += other.expMultiplier;
        this.sellMultiplier += other.sellMultiplier;
        this.mutationLuck += other.mutationLuck;
    }

    public boolean isEmpty() {
        return luck == 0 && luckMultiplier == 0 && fishingSpeed == 0
                && expMultiplier == 0 && sellMultiplier == 0 && mutationLuck == 0;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id.toLowerCase(); }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public double getLuck() { return luck; }
    public void setLuck(double luck) { this.luck = luck; }
    public double getLuckMultiplier() { return luckMultiplier; }
    public void setLuckMultiplier(double luckMultiplier) { this.luckMultiplier = luckMultiplier; }
    public double getFishingSpeed() { return fishingSpeed; }
    public void setFishingSpeed(double fishingSpeed) { this.fishingSpeed = fishingSpeed; }
    public double getExpMultiplier() { return expMultiplier; }
    public void setExpMultiplier(double expMultiplier) { this.expMultiplier = expMultiplier; }
    public double getSellMultiplier() { return sellMultiplier; }
    public void setSellMultiplier(double sellMultiplier) { this.sellMultiplier = sellMultiplier; }
    public double getMutationLuck() { return mutationLuck; }
    public void setMutationLuck(double mutationLuck) { this.mutationLuck = mutationLuck; }
}
