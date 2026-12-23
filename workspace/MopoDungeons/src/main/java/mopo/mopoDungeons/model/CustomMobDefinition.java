package mopo.mopoDungeons.model;

import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;

public class CustomMobDefinition {
    private final String id;
    private String displayName;
    private EntityType entityType;
    private double maxHealth;
    private double attackDamage;
    private double movementSpeed;
    private boolean boss;
    private boolean glowing;
    private ItemStack helmet;
    private ItemStack chestplate;
    private ItemStack leggings;
    private ItemStack boots;
    private ItemStack mainHand;
    private ItemStack offHand;
    private String dropLootPoolId;

    public CustomMobDefinition(String id, String displayName, EntityType entityType, double maxHealth, double attackDamage) {
        this.id = id;
        this.displayName = displayName != null ? displayName : id;
        this.entityType = entityType != null && entityType.isAlive() ? entityType : EntityType.ZOMBIE;
        this.maxHealth = Math.max(1.0, maxHealth);
        this.attackDamage = Math.max(0.0, attackDamage);
        this.movementSpeed = 0.0; // 0 = keep vanilla entity speed
        this.boss = false;
        this.glowing = false;
        this.dropLootPoolId = "";
    }

    private static ItemStack cloneOrNull(ItemStack item) {
        return item == null || item.getType().isAir() ? null : item.clone();
    }

    public String getId() { return id; }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public EntityType getEntityType() { return entityType; }
    public void setEntityType(EntityType entityType) {
        if (entityType != null && entityType.isAlive()) {
            this.entityType = entityType;
        }
    }

    public double getMaxHealth() { return maxHealth; }
    public void setMaxHealth(double maxHealth) { this.maxHealth = Math.max(1.0, maxHealth); }

    public double getAttackDamage() { return attackDamage; }
    public void setAttackDamage(double attackDamage) { this.attackDamage = Math.max(0.0, attackDamage); }

    public double getMovementSpeed() { return movementSpeed; }
    public void setMovementSpeed(double movementSpeed) { this.movementSpeed = Math.max(0.0, Math.min(2.0, movementSpeed)); }

    public boolean isBoss() { return boss; }
    public void setBoss(boolean boss) { this.boss = boss; }

    public boolean isGlowing() { return glowing; }
    public void setGlowing(boolean glowing) { this.glowing = glowing; }

    public ItemStack getHelmet() { return cloneOrNull(helmet); }
    public void setHelmet(ItemStack helmet) { this.helmet = cloneOrNull(helmet); }

    public ItemStack getChestplate() { return cloneOrNull(chestplate); }
    public void setChestplate(ItemStack chestplate) { this.chestplate = cloneOrNull(chestplate); }

    public ItemStack getLeggings() { return cloneOrNull(leggings); }
    public void setLeggings(ItemStack leggings) { this.leggings = cloneOrNull(leggings); }

    public ItemStack getBoots() { return cloneOrNull(boots); }
    public void setBoots(ItemStack boots) { this.boots = cloneOrNull(boots); }

    public ItemStack getMainHand() { return cloneOrNull(mainHand); }
    public void setMainHand(ItemStack mainHand) { this.mainHand = cloneOrNull(mainHand); }

    public ItemStack getOffHand() { return cloneOrNull(offHand); }
    public void setOffHand(ItemStack offHand) { this.offHand = cloneOrNull(offHand); }

    public String getDropLootPoolId() { return dropLootPoolId; }
    public void setDropLootPoolId(String dropLootPoolId) { this.dropLootPoolId = dropLootPoolId != null ? dropLootPoolId : ""; }
}
