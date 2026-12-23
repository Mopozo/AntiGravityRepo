package mopo.mopoRngFishing.model;

import org.bukkit.inventory.ItemStack;

import java.util.Objects;

public class FishingDrop {
    private String id;
    private ItemStack item;
    private double weight;
    private double sellValue;
    private double expReward;
    private String rarityId;
    private String forcedMutationId;

    public FishingDrop(String id, ItemStack item, double weight, double sellValue, double expReward, String rarityId, String forcedMutationId) {
        this.id = id.toLowerCase();
        this.item = item.clone();
        this.weight = weight;
        this.sellValue = sellValue;
        this.expReward = expReward;
        this.rarityId = rarityId.toLowerCase();
        this.forcedMutationId = (forcedMutationId == null || forcedMutationId.isBlank() || forcedMutationId.equalsIgnoreCase("random"))
                ? null : forcedMutationId.toLowerCase();
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id.toLowerCase();
    }

    public ItemStack getItem() {
        return item.clone();
    }

    public void setItem(ItemStack item) {
        this.item = item.clone();
    }

    public double getWeight() {
        return weight;
    }

    public void setWeight(double weight) {
        this.weight = Math.max(0.0, weight);
    }

    public double getSellValue() {
        return sellValue;
    }

    public void setSellValue(double sellValue) {
        this.sellValue = Math.max(0.0, sellValue);
    }

    public double getExpReward() {
        return expReward;
    }

    public void setExpReward(double expReward) {
        this.expReward = Math.max(0.0, expReward);
    }

    public String getRarityId() {
        return rarityId;
    }

    public void setRarityId(String rarityId) {
        this.rarityId = rarityId.toLowerCase();
    }

    public String getForcedMutationId() {
        return forcedMutationId;
    }

    public void setForcedMutationId(String forcedMutationId) {
        this.forcedMutationId = (forcedMutationId == null || forcedMutationId.isBlank() || forcedMutationId.equalsIgnoreCase("random"))
                ? null : forcedMutationId.toLowerCase();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof FishingDrop drop)) return false;
        return Objects.equals(id, drop.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
