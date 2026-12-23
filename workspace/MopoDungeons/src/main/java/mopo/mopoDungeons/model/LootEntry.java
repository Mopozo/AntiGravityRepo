package mopo.mopoDungeons.model;

import org.bukkit.inventory.ItemStack;

public class LootEntry {
    private final String id;
    private ItemStack item;
    private int minAmount;
    private int maxAmount;
    private double weight;
    private double chance; // 0.0 to 1.0 gate when rolled

    public LootEntry(String id, ItemStack item, int minAmount, int maxAmount, double weight, double chance) {
        this.id = id;
        this.item = item.clone();
        this.minAmount = Math.max(1, minAmount);
        this.maxAmount = Math.max(this.minAmount, Math.min(item.getMaxStackSize(), maxAmount));
        this.weight = Math.max(0.1, weight);
        this.chance = Math.max(0.0, Math.min(1.0, chance));
    }

    public String getId() { return id; }

    public ItemStack getItem() { return item.clone(); }
    public void setItem(ItemStack item) {
        this.item = item.clone();
        int maxStack = Math.max(1, this.item.getMaxStackSize());
        if (this.maxAmount > maxStack) this.maxAmount = maxStack;
        if (this.minAmount > this.maxAmount) this.minAmount = this.maxAmount;
    }

    public int getMinAmount() { return minAmount; }
    public void setMinAmount(int minAmount) {
        this.minAmount = Math.max(1, Math.min(item.getMaxStackSize(), minAmount));
        if (this.maxAmount < this.minAmount) this.maxAmount = this.minAmount;
    }

    public int getMaxAmount() { return maxAmount; }
    public void setMaxAmount(int maxAmount) {
        this.maxAmount = Math.max(this.minAmount, Math.min(item.getMaxStackSize(), maxAmount));
    }

    public double getWeight() { return weight; }
    public void setWeight(double weight) { this.weight = Math.max(0.1, weight); }

    public double getChance() { return chance; }
    public void setChance(double chance) { this.chance = Math.max(0.0, Math.min(1.0, chance)); }
}
