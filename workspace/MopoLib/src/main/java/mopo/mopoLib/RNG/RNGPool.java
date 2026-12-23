package mopo.mopoLib.RNG;

import mopo.mopoLib.MopoLib;
import mopo.mopoLib.yml.MopoYaml;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.*;
import java.util.random.RandomGenerator;

public class RNGPool<type> {

    private UUID uuid;
    private String name;
    private String typeID;
    private Class<type> t;
    private final HashMap<type, Double> poolMap = new HashMap<>();
    private double luckThreshold = resolveDefaultLuckThreshold();
    private final File file;

    private static double resolveDefaultLuckThreshold() {
        if (MopoLib.INSTANCE == null) {
            return 0.60;
        }
        double configured = MopoLib.INSTANCE.getConfig().getDouble("RngPool.LuckThreshold", 0.60);
        return configured > 0 ? configured : 0.60;
    }



    RNGPool(String name, Class<type> t) {
        this.name = name.toLowerCase();
        this.uuid = UUID.randomUUID();
        this.t = t;
        this.file = new File(MopoLib.INSTANCE.getRngFolder(), this.name + "." + uuid);

        if (t == ItemStack.class) typeID = "ITEMSTACK";
        if (t == String.class) typeID = "STRING";
        if (t == Integer.class) typeID = "INTEGER";
        if (t == Boolean.class) typeID = "BOOLEAN";
        if (t == Double.class) typeID = "DOUBLE";
        if (typeID == null) {
            throw new IllegalArgumentException("Unsupported pool type: " + t.getName());
        }
    }

    RNGPool(String name, Class<type> t, File file, UUID uuid) {
        this.name = name.toLowerCase();
        this.uuid = uuid;
        this.t = t;
        this.file = file;

        if (t == ItemStack.class) typeID = "ITEMSTACK";
        if (t == String.class) typeID = "STRING";
        if (t == Integer.class) typeID = "INTEGER";
        if (t == Boolean.class) typeID = "BOOLEAN";
        if (t == Double.class) typeID = "DOUBLE";
        if (typeID == null) {
            throw new IllegalArgumentException("Unsupported pool type: " + t.getName());
        }
    }


    public void add(type type, Double weight) {
        validateWeight(weight);
        this.poolMap.put(type,weight);
    }

    public void remove(type type) {
        this.poolMap.remove(type);
    }

    public boolean contains(Object object) {
        return this.poolMap.containsKey(object);
    }

    public void setWeight(type type, double newWeigth) {
        validateWeight(newWeigth);
        if (poolMap.containsKey(type)) {
            poolMap.replace(type, newWeigth);
        } else {
            poolMap.put(type, newWeigth);
        }
    }

    public Double getWeight(type type) {
        return poolMap.get(type);
    }

    public Map<type, Double> getEntries() {
        return Collections.unmodifiableMap(poolMap);
    }

    public String getName() {
        return name;
    }

    public Class<type> getType() {
        return t;
    }

    public double getLuckThreshold() {
        return luckThreshold;
    }

    public void setLuckThreshold(double luckThreshold) {
        this.luckThreshold = luckThreshold;
    }

    private void validateWeight(Double weight) {
        if (weight == null || !Double.isFinite(weight) || weight < 0) {
            throw new IllegalArgumentException("Weight must be a finite, non-negative number");
        }
    }

    public void clearPool() {
        poolMap.clear();
    }

    public double getMaxWeight(double luck) {
        if (!Double.isFinite(luck)) {
            throw new IllegalArgumentException("Luck must be finite");
        }
        double baseMaxWeight = getMaxWeight();
        if (baseMaxWeight <= 0) {
            return 0;
        }
        double luckMultiplier = Math.max(0, luck + 1);
        double maxWeight = 0;
        for (Double weight : poolMap.values()) {
            double percentage = weight / baseMaxWeight;
            if (percentage < luckThreshold) {
                maxWeight += weight * luckMultiplier;
            } else {
                maxWeight += weight;
            }
        }
        return maxWeight;
    }

    public double getMaxWeight() {
        double maxWeight = 0;
        for (Double weight : poolMap.values()) {
            maxWeight += weight;
        }
        return maxWeight;
    }

    public double getPercentage(Object item) {
        double maxWeight = getMaxWeight();
        if (!poolMap.containsKey(item)) {
            return -1;
        }
        if (maxWeight == 0) {
            return 0;
        }
        return poolMap.get(item) / maxWeight;
    }

    public double getPercentage(Object item, double luck) {
        if (!Double.isFinite(luck)) {
            throw new IllegalArgumentException("Luck must be finite");
        }
        if (!poolMap.containsKey(item)) {
            return -1;
        }
        double baseMaxWeight = getMaxWeight();
        if (baseMaxWeight == 0) {
            return 0;
        }
        double luckMultiplier = Math.max(0, luck + 1);
        double adjustedMaxWeight = 0;
        for (Double w : poolMap.values()) {
            adjustedMaxWeight += (w / baseMaxWeight) < luckThreshold ? w * luckMultiplier : w;
        }
        if (adjustedMaxWeight == 0) {
            return 0;
        }
        double itemWeight = poolMap.get(item);
        double effectiveWeight = (itemWeight / baseMaxWeight) < luckThreshold ? itemWeight * luckMultiplier : itemWeight;
        return effectiveWeight / adjustedMaxWeight;
    }

    public type drawReward(double luck) {
        if (poolMap.isEmpty()) {
            return null;
        }
        if (!Double.isFinite(luck)) {
            throw new IllegalArgumentException("Luck must be finite");
        }
        double baseMaxWeight = getMaxWeight();
        if (!Double.isFinite(baseMaxWeight) || baseMaxWeight <= 0) {
            return null;
        }
        double luckMultiplier = Math.max(0, luck + 1);
        double adjustedMaxWeight = 0;
        for (Double weight : poolMap.values()) {
            adjustedMaxWeight += (weight / baseMaxWeight) < luckThreshold ? weight * luckMultiplier : weight;
        }
        if (!Double.isFinite(adjustedMaxWeight) || adjustedMaxWeight <= 0) {
            return null;
        }
        double drawingWeight = RandomGenerator.getDefault().nextDouble(0, adjustedMaxWeight);
        double cumulativeWeight = 0;
        for (Map.Entry<type, Double> entry : poolMap.entrySet()) {
            double weight = entry.getValue();
            cumulativeWeight += (weight / baseMaxWeight) < luckThreshold ? weight * luckMultiplier : weight;
            if (drawingWeight < cumulativeWeight) {
                return entry.getKey();
            }
        }
        return null;
    }

    public type drawReward() {
        if (poolMap.isEmpty()) {
            return null;
        }
        double maxWeight = getMaxWeight();
        if (!Double.isFinite(maxWeight) || maxWeight <= 0) {
            return null;
        }
        double drawingWeight = RandomGenerator.getDefault().nextDouble(0, maxWeight);
        double cumulativeWeight = 0;
        for (Map.Entry<type, Double> entry : poolMap.entrySet()) {
            cumulativeWeight += entry.getValue();
            if (drawingWeight < cumulativeWeight) {
                return entry.getKey();
            }
        }
        return null;
    }

    public type drawRewardAndRemove(double luck) {
        type picked = drawReward(luck);
        if (picked != null) {
            poolMap.remove(picked);
        }
        return picked;
    }

    public type drawRewardAndRemove() {
        type picked = drawReward();
        if (picked != null) {
            poolMap.remove(picked);
        }
        return picked;
    }

    public void save() {
        MopoYaml mopoYaml = buildSaveYaml();
        mopoYaml.saveSync(file);
    }

    public void saveAsync() {
        MopoYaml mopoYaml = buildSaveYaml();
        mopoYaml.saveAsync(file);
    }

    private MopoYaml buildSaveYaml() {
        MopoYaml mopoYaml = MopoYaml.loadFromFile(file, true);
        mopoYaml.set("Hashmap", null);
        mopoYaml.set("name:", name);
        mopoYaml.set("uuid:", uuid.toString());
        mopoYaml.set("typeID:", typeID);
        if (t == ItemStack.class) {
            int count = 0;
            for (Map.Entry<type, Double> entry : poolMap.entrySet()) {
                mopoYaml.setItemStack("Hashmap." + count + ".Key", (ItemStack) entry.getKey());
                mopoYaml.set("Hashmap." + count + ".Value", entry.getValue());
                count++;
            }
        } else {
            int count = 0;
            for (Map.Entry<type, Double> entry : poolMap.entrySet()) {
                mopoYaml.set("Hashmap." + count + ".Key", entry.getKey());
                mopoYaml.set("Hashmap." + count + ".Value", entry.getValue());
                count++;
            }
        }
        return mopoYaml;
    }

    public void load() {
        MopoYaml mopoYaml = MopoYaml.loadFromFile(file);
        name = mopoYaml.isSet("name:") ? mopoYaml.getString("name:") : mopoYaml.getString("name");
        String uuidPath = mopoYaml.isSet("uuid:") ? "uuid:" : "uuid";
        if (mopoYaml.isSet(uuidPath)) {
            uuid = mopoYaml.getUUID(uuidPath);
        }
        poolMap.clear();
        ConfigurationSection configurationSection = mopoYaml.getConfigurationSection("Hashmap");
        if (configurationSection == null) {
            configurationSection = mopoYaml.getConfigurationSection("Hashmap.");
        }
        if (configurationSection == null) {
            return;
        }
        if (typeID.equals("ITEMSTACK")) {
            for (String s : configurationSection.getKeys(false)) {
                ItemStack item = mopoYaml.getSerializedItemStack("Hashmap." + s + ".Key");
                double weight = configurationSection.getDouble(s + ".Value");
                add(t.cast(item), weight);
            }
        } else {
            for (String s : configurationSection.getKeys(false)) {
                String path = "Hashmap." + s + ".Key";
                Object key = switch (typeID) {
                    case "STRING" -> mopoYaml.getString(path);
                    case "BOOLEAN" -> mopoYaml.getBoolean(path);
                    case "INTEGER" -> mopoYaml.getInt(path);
                    case "DOUBLE" -> mopoYaml.getDouble(path);
                    default -> throw new IllegalStateException("Unsupported type" + typeID);
                };
                double weight = configurationSection.getDouble(s + ".Value");
                add(t.cast(key), weight);
            }
        }
    }

}
