package mopo.mopoLib.RNG;

import mopo.mopoLib.MopoLib;
import mopo.mopoLib.yml.MopoYaml;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.UUID;

public class RNGManager {

    private final HashMap<String, RNGPool<?>> rngPoolMap = new HashMap<>();

    public <type> RNGPool<type> createPool(String name, Class<type> type) {
        RNGPool<type> rngPool = new RNGPool<>(name, type);
        rngPoolMap.put(name.toLowerCase(), rngPool);
        return rngPool;
    }

    public <type> RNGPool<type> getOrCreatePool(String name, Class<type> type) {
        RNGPool<?> existing = rngPoolMap.get(name.toLowerCase());
        if (existing != null) {
            if (!existing.getType().equals(type)) {
                throw new IllegalStateException("Pool " + name + " has type " + existing.getType().getName() + ", expected " + type.getName());
            }
            @SuppressWarnings("unchecked")
            RNGPool<type> typed = (RNGPool<type>) existing;
            return typed;
        }
        return createPool(name, type);
    }

    public RNGPool<?> getPool(String name) {
        return rngPoolMap.get(name.toLowerCase());
    }

    @SuppressWarnings("unchecked")
    public <type> RNGPool<type> getPool(String name, Class<type> type) {
        RNGPool<?> pool = rngPoolMap.get(name.toLowerCase());
        if (pool == null) {
            return null;
        }
        if (!pool.getType().equals(type)) {
            throw new IllegalStateException("Pool " + name + " has type " + pool.getType().getName() + ", expected " + type.getName());
        }
        return (RNGPool<type>) pool;
    }

    public Collection<RNGPool<?>> getPools() {
        return Collections.unmodifiableCollection(rngPoolMap.values());
    }

    public void loadAll() {
        File rngFolder = MopoLib.INSTANCE.getRngFolder();
        if (rngFolder.exists()) {
            File[] files = rngFolder.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (!f.isFile()) {
                        continue;
                    }
                    MopoYaml mopoYaml = MopoYaml.loadFromFile(f);
                    String name = mopoYaml.isSet("name:") ? mopoYaml.getString("name:") : mopoYaml.getString("name");
                    String typeID = mopoYaml.isSet("typeID:") ? mopoYaml.getString("typeID:") : mopoYaml.getString("typeID");
                    String uuidPath = mopoYaml.isSet("uuid:") ? "uuid:" : "uuid";
                    if (name == null || typeID == null || !mopoYaml.isSet(uuidPath)) {
                        continue;
                    }
                    UUID uuid = mopoYaml.getUUID(uuidPath);
                    Class<?> keyClass = switch (typeID) {
                        case "ITEMSTACK" -> ItemStack.class;
                        case "STRING" -> String.class;
                        case "BOOLEAN" -> Boolean.class;
                        case "INTEGER" -> Integer.class;
                        case "DOUBLE" -> Double.class;
                        default -> throw new IllegalStateException("Unsupported type" + typeID);
                    };
                    RNGPool<?> rngPool = loadPool(name, keyClass, f, uuid);
                    rngPoolMap.put(name.toLowerCase(), rngPool);
                }
            }
        }
    }

    public void saveAll() {
        for (RNGPool<?> pool : rngPoolMap.values()) {
            pool.save();
        }
    }

    private <type> RNGPool<type> loadPool(String name, Class<type> type, File file, UUID uuid) {
        RNGPool<type> rngPool = new RNGPool<>(name, type, file, uuid);
        rngPool.load();
        return rngPool;
    }

    public boolean removePool(String name) {
        return rngPoolMap.remove(name.toLowerCase()) != null;
    }

    public boolean hasPool(String name) {
        return rngPoolMap.containsKey(name.toLowerCase());
    }
}
