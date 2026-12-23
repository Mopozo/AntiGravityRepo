package mopo.mopoDungeons.generation;

import agent.agentLib.items.Items;
import agent.agentLib.messages.Messages;
import mopo.mopoDungeons.model.CustomMobDefinition;
import mopo.mopoDungeons.model.FloorDefinition;
import mopo.mopoDungeons.model.MobPool;
import mopo.mopoDungeons.model.MobPoolEntry;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Random;
import java.util.UUID;

public final class MobSpawner {
    public static final String KEY_RUN_ID = "run_id";
    public static final String KEY_MOB_ID = "mob_id";
    public static final String KEY_IS_BOSS = "is_boss";

    private MobSpawner() {}

    public static LivingEntity spawnMob(
            JavaPlugin plugin,
            Location location,
            CustomMobDefinition def,
            FloorDefinition floor,
            UUID runId,
            boolean forceBossFlag
    ) {
        if (location == null || location.getWorld() == null || def == null) return null;
        Entity entity = location.getWorld().spawnEntity(location, def.getEntityType());
        if (!(entity instanceof LivingEntity living)) {
            entity.remove();
            return null;
        }

        double hpScale = floor != null ? floor.getMobHealthMultiplier() : 1.0;
        double dmgScale = floor != null ? floor.getMobDamageMultiplier() : 1.0;

        AttributeInstance maxHpAttr = living.getAttribute(Attribute.MAX_HEALTH);
        if (maxHpAttr != null) {
            double scaledHp = Math.max(1.0, def.getMaxHealth() * hpScale);
            maxHpAttr.setBaseValue(scaledHp);
            living.setHealth(scaledHp);
        }

        AttributeInstance atkAttr = living.getAttribute(Attribute.ATTACK_DAMAGE);
        if (atkAttr != null && def.getAttackDamage() > 0.0) {
            atkAttr.setBaseValue(def.getAttackDamage() * dmgScale);
        }

        AttributeInstance spdAttr = living.getAttribute(Attribute.MOVEMENT_SPEED);
        if (spdAttr != null && def.getMovementSpeed() > 0.0) {
            spdAttr.setBaseValue(def.getMovementSpeed());
        }

        living.customName(Messages.simpleComponent(def.getDisplayName()));
        living.setCustomNameVisible(true);
        living.setGlowing(def.isGlowing());
        living.setRemoveWhenFarAway(false);

        EntityEquipment eq = living.getEquipment();
        if (eq != null) {
            if (def.getHelmet() != null) { eq.setHelmet(def.getHelmet()); eq.setHelmetDropChance(0.0f); }
            if (def.getChestplate() != null) { eq.setChestplate(def.getChestplate()); eq.setChestplateDropChance(0.0f); }
            if (def.getLeggings() != null) { eq.setLeggings(def.getLeggings()); eq.setLeggingsDropChance(0.0f); }
            if (def.getBoots() != null) { eq.setBoots(def.getBoots()); eq.setBootsDropChance(0.0f); }
            if (def.getMainHand() != null) { eq.setItemInMainHand(def.getMainHand()); eq.setItemInMainHandDropChance(0.0f); }
            if (def.getOffHand() != null) { eq.setItemInOffHand(def.getOffHand()); eq.setItemInOffHandDropChance(0.0f); }
        }

        PersistentDataContainer pdc = living.getPersistentDataContainer();
        pdc.set(Items.cachedKey(plugin, KEY_RUN_ID), PersistentDataType.STRING, runId.toString());
        pdc.set(Items.cachedKey(plugin, KEY_MOB_ID), PersistentDataType.STRING, def.getId());
        pdc.set(Items.cachedKey(plugin, KEY_IS_BOSS), PersistentDataType.INTEGER, (forceBossFlag || def.isBoss()) ? 1 : 0);

        return living;
    }

    public static MobPoolEntry pickFromPool(MobPool pool, Random random) {
        if (pool == null || pool.getEntries().isEmpty()) return null;
        double total = pool.getTotalWeight();
        if (total <= 0.0) return null;
        List<MobPoolEntry> entries = pool.getEntries();
        double roll = random.nextDouble() * total;
        double acc = 0.0;
        for (MobPoolEntry entry : entries) {
            acc += entry.getWeight();
            if (roll <= acc) return entry;
        }
        return entries.getLast();
    }
}
