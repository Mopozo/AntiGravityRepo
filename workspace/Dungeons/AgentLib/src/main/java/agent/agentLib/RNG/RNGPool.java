package agent.agentLib.RNG;

import agent.agentLib.AgentLib;
import agent.agentLib.yml.AgentYaml;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class RNGPool<type> {

    private static final class Snapshot {
        static final Snapshot EMPTY = new Snapshot(
                new Object[0][],
                new double[0],
                Collections.emptyMap(),
                0.0,
                0.0
        );

        final Object[][] tiers;
        final double[] cumChance;
        final Map<Object, Integer> tierIndexByKey;
        final double baseMaxWeight;
        final double positiveWeightSum;

        Snapshot(Object[][] tiers, double[] cumChance, Map<Object, Integer> tierIndexByKey,
                 double baseMaxWeight, double positiveWeightSum) {
            this.tiers = tiers;
            this.cumChance = cumChance;
            this.tierIndexByKey = tierIndexByKey;
            this.baseMaxWeight = baseMaxWeight;
            this.positiveWeightSum = positiveWeightSum;
        }
    }

    private UUID uuid;
    private String name;
    private final String typeID;
    private final Class<type> t;
    private final RNGCodec<type> customCodec;
    private final HashMap<type, Double> poolMap = new HashMap<>();
    private double luckThreshold = resolveDefaultLuckThreshold();
    private double luckScalingExponent = resolveDefaultLuckScalingExponent();
    private double luckPower = resolveDefaultLuckPower();
    private final File file;
    private volatile Snapshot snapshot = Snapshot.EMPTY;
    private volatile boolean dirty = true;

    private static double resolveDefaultLuckThreshold() {
        if (AgentLib.INSTANCE == null) {
            return 0.60;
        }
        double configured = AgentLib.INSTANCE.getConfig().getDouble("RngPool.LuckThreshold", 0.60);
        return configured > 0 ? configured : 0.60;
    }

    private static double resolveDefaultLuckScalingExponent() {
        if (AgentLib.INSTANCE == null) {
            return 4.0;
        }
        double configured = AgentLib.INSTANCE.getConfig().getDouble("RngPool.LuckScalingExponent", 4.0);
        return Double.isFinite(configured) && configured >= 0.0 ? configured : 4.0;
    }

    private static double resolveDefaultLuckPower() {
        if (AgentLib.INSTANCE == null) {
            return 1.0;
        }
        double configured = AgentLib.INSTANCE.getConfig().getDouble("RngPool.LuckPower", 1.0);
        return Double.isFinite(configured) && configured >= 0.0 ? configured : 1.0;
    }

    RNGPool(String name, Class<type> t, File folder, String typeID, RNGCodec<type> customCodec) {
        this.name = name.toLowerCase();
        this.uuid = UUID.randomUUID();
        this.t = t;
        this.typeID = typeID;
        this.customCodec = customCodec;
        this.file = new File(folder, this.name + "." + uuid + ".yml");
    }

    RNGPool(String name, Class<type> t, File file, UUID uuid, String typeID, RNGCodec<type> customCodec) {
        this.name = name.toLowerCase();
        this.uuid = uuid;
        this.t = t;
        this.typeID = typeID;
        this.customCodec = customCodec;
        this.file = file;
    }

    private Snapshot getSnapshot() {
        if (!dirty) {
            return snapshot;
        }
        synchronized (this) {
            if (!dirty) {
                return snapshot;
            }
            if (poolMap.isEmpty()) {
                snapshot = Snapshot.EMPTY;
                dirty = false;
                return snapshot;
            }
            TreeMap<Double, List<Object>> grouped = new TreeMap<>();
            double positiveSum = 0.0;
            for (Map.Entry<type, Double> entry : poolMap.entrySet()) {
                double w = entry.getValue();
                if (w > 0.0 && Double.isFinite(w)) {
                    grouped.computeIfAbsent(w, k -> new ArrayList<>()).add(entry.getKey());
                    positiveSum += w;
                }
            }
            if (grouped.isEmpty() || !Double.isFinite(positiveSum) || positiveSum <= 0.0) {
                snapshot = Snapshot.EMPTY;
                dirty = false;
                return snapshot;
            }

            int tierCount = grouped.size();
            Object[][] tiers = new Object[tierCount][];
            double[] cumChance = new double[tierCount];
            Map<Object, Integer> tierIndexByKey = new HashMap<>(poolMap.size());

            double running = 0.0;
            int g = 0;
            for (Map.Entry<Double, List<Object>> entry : grouped.entrySet()) {
                double tierItemWeight = entry.getKey();
                List<Object> items = entry.getValue();
                Object[] arr = items.toArray();
                tiers[g] = arr;
                for (Object item : arr) {
                    tierIndexByKey.put(item, g);
                }
                running += (tierItemWeight * arr.length) / positiveSum;
                cumChance[g] = (g == tierCount - 1) ? 1.0 : Math.min(1.0, running);
                g++;
            }

            snapshot = new Snapshot(tiers, cumChance, tierIndexByKey, positiveSum, positiveSum);
            dirty = false;
            return snapshot;
        }
    }

    private double effectiveRolls(double luck) {
        if (!Double.isFinite(luck)) {
            throw new IllegalArgumentException("Luck must be finite");
        }
        if (luck == 0.0 || luckPower == 0.0) {
            return 1.0;
        }
        if (luck > 0.0) {
            return 1.0 + luck * luckPower;
        }
        return 1.0 / (1.0 + (-luck) * luckPower);
    }

    private static double survival(double cumulativeChance, double n) {
        if (cumulativeChance <= 0.0) {
            return 1.0;
        }
        if (cumulativeChance >= 1.0) {
            return 0.0;
        }
        return Math.exp(n * Math.log1p(-cumulativeChance));
    }

    public synchronized void add(type key, Double weight) {
        validateWeight(weight);
        this.poolMap.put(key, weight);
        this.dirty = true;
    }

    public synchronized void remove(type key) {
        this.poolMap.remove(key);
        this.dirty = true;
    }

    public boolean contains(Object object) {
        return this.poolMap.containsKey(object);
    }

    public synchronized void setWeight(type key, double newWeight) {
        validateWeight(newWeight);
        if (poolMap.containsKey(key)) {
            poolMap.replace(key, newWeight);
        } else {
            poolMap.put(key, newWeight);
        }
        this.dirty = true;
    }

    public Double getWeight(type key) {
        return poolMap.get(key);
    }

    public Map<type, Double> getEntries() {
        return Collections.unmodifiableMap(poolMap);
    }

    public List<Map.Entry<type, Double>> getEntriesSortedByWeight() {
        List<Map.Entry<type, Double>> sorted = new ArrayList<>(poolMap.entrySet());
        sorted.sort(Comparator.comparingDouble(Map.Entry<type, Double>::getValue).reversed());
        return sorted;
    }

    public String getName() {
        return name;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Class<type> getType() {
        return t;
    }

    public String getTypeID() {
        return typeID;
    }

    public double getLuckThreshold() {
        return luckThreshold;
    }

    public synchronized void setLuckThreshold(double luckThreshold) {
        this.luckThreshold = luckThreshold;
        this.dirty = true;
    }

    public double getLuckScalingExponent() {
        return luckScalingExponent;
    }

    public synchronized void setLuckScalingExponent(double luckScalingExponent) {
        if (!Double.isFinite(luckScalingExponent) || luckScalingExponent < 0.0) {
            throw new IllegalArgumentException("Luck scaling exponent must be a finite, non-negative number");
        }
        this.luckScalingExponent = luckScalingExponent;
        this.dirty = true;
    }

    public double getLuckPower() {
        return luckPower;
    }

    public synchronized void setLuckPower(double luckPower) {
        if (!Double.isFinite(luckPower) || luckPower < 0.0) {
            throw new IllegalArgumentException("Luck power must be a finite, non-negative number");
        }
        this.luckPower = luckPower;
    }

    private void validateWeight(Double weight) {
        if (weight == null || !Double.isFinite(weight) || weight < 0) {
            throw new IllegalArgumentException("Weight must be a finite, non-negative number");
        }
    }

    public synchronized void clearPool() {
        poolMap.clear();
        this.dirty = true;
    }

    public double getMaxWeight(double luck) {
        if (!Double.isFinite(luck)) {
            throw new IllegalArgumentException("Luck must be finite");
        }
        return getSnapshot().baseMaxWeight;
    }

    public double getMaxWeight() {
        return getSnapshot().baseMaxWeight;
    }

    public double getPercentage(Object item) {
        Double weight = poolMap.get(item);
        if (weight == null) {
            return -1;
        }
        double maxWeight = getSnapshot().baseMaxWeight;
        if (maxWeight <= 0 || weight <= 0) {
            return 0;
        }
        return weight / maxWeight;
    }

    public double getPercentage(Object item, double luck) {
        double n = effectiveRolls(luck);
        if (!poolMap.containsKey(item)) {
            return -1;
        }
        Snapshot s = getSnapshot();
        if (s.tiers.length == 0) {
            return 0;
        }
        Integer tierIdxObj = s.tierIndexByKey.get(item);
        if (tierIdxObj == null) {
            return 0;
        }
        int tierIdx = tierIdxObj;
        double currC = s.cumChance[tierIdx];
        double tierProb;
        if (tierIdx == 0) {
            tierProb = currC >= 1.0 ? 1.0 : -Math.expm1(n * Math.log1p(-currC));
        } else {
            double prevC = s.cumChance[tierIdx - 1];
            tierProb = Math.max(0.0, survival(prevC, n) - survival(currC, n));
        }
        return tierProb / s.tiers[tierIdx].length;
    }

    @SuppressWarnings("unchecked")
    public type drawReward(double luck) {
        double n = effectiveRolls(luck);
        Snapshot s = getSnapshot();
        int tierCount = s.tiers.length;
        if (tierCount == 0) {
            return null;
        }
        double target;
        if (n == 1.0) {
            target = ThreadLocalRandom.current().nextDouble();
        } else {
            double u = ThreadLocalRandom.current().nextDouble();
            if (u <= 0.0) {
                u = Double.MIN_VALUE;
            }
            target = -Math.expm1(Math.log(u) / n);
        }
        int low = 0;
        int high = tierCount - 1;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (target < s.cumChance[mid]) {
                high = mid;
            } else {
                low = mid + 1;
            }
        }
        Object[] tierItems = s.tiers[low];
        if (tierItems.length == 1) {
            return (type) tierItems[0];
        }
        return (type) tierItems[ThreadLocalRandom.current().nextInt(tierItems.length)];
    }

    @SuppressWarnings("unchecked")
    public type drawReward() {
        Snapshot s = getSnapshot();
        int tierCount = s.tiers.length;
        if (tierCount == 0) {
            return null;
        }
        double target = ThreadLocalRandom.current().nextDouble();
        int low = 0;
        int high = tierCount - 1;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (target < s.cumChance[mid]) {
                high = mid;
            } else {
                low = mid + 1;
            }
        }
        Object[] tierItems = s.tiers[low];
        if (tierItems.length == 1) {
            return (type) tierItems[0];
        }
        return (type) tierItems[ThreadLocalRandom.current().nextInt(tierItems.length)];
    }

    public type drawRewardAndRemove(double luck) {
        type picked = drawReward(luck);
        if (picked != null) {
            remove(picked);
        }
        return picked;
    }

    public type drawRewardAndRemove() {
        type picked = drawReward();
        if (picked != null) {
            remove(picked);
        }
        return picked;
    }

    public void save() {
        AgentYaml yaml = buildSaveYaml();
        yaml.saveSync(file);
    }

    public void saveAsync() {
        AgentYaml yaml = buildSaveYaml();
        yaml.saveAsync(file);
    }

    public boolean deleteFile() {
        return file.exists() && file.delete();
    }

    private AgentYaml buildSaveYaml() {
        AgentYaml yaml = new AgentYaml();
        yaml.options().width(Integer.MAX_VALUE);
        yaml.set("name", name);
        yaml.set("uuid", uuid.toString());
        yaml.set("typeID", typeID);
        yaml.set("luckThreshold", luckThreshold);
        yaml.set("luckScalingExponent", luckScalingExponent);
        yaml.set("luckPower", luckPower);

        int count = 0;
        for (Map.Entry<type, Double> entry : poolMap.entrySet()) {
            String keyPath = "Hashmap." + count + ".Key";
            if (customCodec != null) {
                customCodec.write(yaml, keyPath, entry.getKey());
            } else if (t == ItemStack.class) {
                yaml.setItemStack(keyPath, (ItemStack) entry.getKey());
            } else {
                yaml.set(keyPath, entry.getKey());
            }
            yaml.set("Hashmap." + count + ".Value", entry.getValue());
            count++;
        }
        return yaml;
    }

    public synchronized void load() {
        AgentYaml yaml = AgentYaml.loadFromFile(file);
        name = yaml.isSet("name") ? yaml.getString("name") : yaml.getString("name:");
        String uuidPath = yaml.isSet("uuid") ? "uuid" : "uuid:";
        if (yaml.isSet(uuidPath)) {
            uuid = yaml.getUUID(uuidPath);
        }
        if (yaml.isSet("luckThreshold")) {
            luckThreshold = yaml.getDouble("luckThreshold", luckThreshold);
        }
        if (yaml.isSet("luckScalingExponent")) {
            double loaded = yaml.getDouble("luckScalingExponent", luckScalingExponent);
            if (Double.isFinite(loaded) && loaded >= 0.0) {
                luckScalingExponent = loaded;
            }
        }
        if (yaml.isSet("luckPower")) {
            double loaded = yaml.getDouble("luckPower", luckPower);
            if (Double.isFinite(loaded) && loaded >= 0.0) {
                luckPower = loaded;
            }
        }
        poolMap.clear();
        this.dirty = true;
        ConfigurationSection configurationSection = yaml.getConfigurationSection("Hashmap");
        if (configurationSection == null) {
            configurationSection = yaml.getConfigurationSection("Hashmap.");
        }
        if (configurationSection == null) {
            return;
        }
        for (String s : configurationSection.getKeys(false)) {
            String keyPath = "Hashmap." + s + ".Key";
            double weight = configurationSection.getDouble(s + ".Value");
            if (customCodec != null) {
                type value = customCodec.read(yaml, keyPath);
                if (value != null) {
                    add(value, weight);
                }
            } else if (typeID.equals("ITEMSTACK")) {
                ItemStack item = yaml.getSerializedItemStack(keyPath);
                if (item != null) {
                    add(t.cast(item), weight);
                }
            } else {
                Object key = switch (typeID) {
                    case "STRING" -> yaml.getString(keyPath);
                    case "BOOLEAN" -> yaml.getBoolean(keyPath);
                    case "INTEGER" -> yaml.getInt(keyPath);
                    case "DOUBLE" -> yaml.getDouble(keyPath);
                    default -> throw new IllegalStateException("Unsupported typeID: " + typeID);
                };
                if (key != null) {
                    add(t.cast(key), weight);
                }
            }
        }
    }
}
