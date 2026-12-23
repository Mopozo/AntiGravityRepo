package agent.agentLib.RNG;

import agent.agentLib.AgentLib;
import agent.agentLib.yml.AgentYaml;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class RNGManager {

    private final HashMap<String, RNGPool<?>> rngPoolMap = new HashMap<>();
    private final Map<String, RegisteredCodec<?>> codecsById = new HashMap<>();
    private final Map<Class<?>, RegisteredCodec<?>> codecsByClass = new HashMap<>();
    private final File rngFolder;

    private record RegisteredCodec<T>(String typeId, Class<T> type, RNGCodec<T> codec) {}

    public RNGManager() {
        this.rngFolder = AgentLib.INSTANCE.getRngFolder();
    }

    public RNGManager(Plugin plugin) {
        this.rngFolder = new File(AgentLib.INSTANCE.getRngFolder(), plugin.getName());
        if (!this.rngFolder.exists()) {
            this.rngFolder.mkdirs();
        }
    }

    public File getRngFolder() {
        return rngFolder;
    }

    public <T> void registerCodec(String typeId, Class<T> type, RNGCodec<T> codec) {
        String normalizedId = typeId.toUpperCase();
        RegisteredCodec<T> registered = new RegisteredCodec<>(normalizedId, type, codec);
        codecsById.put(normalizedId, registered);
        codecsByClass.put(type, registered);
    }

    @SuppressWarnings("unchecked")
    <T> RegisteredCodec<T> getCodec(Class<T> type) {
        return (RegisteredCodec<T>) codecsByClass.get(type);
    }

    RegisteredCodec<?> getCodec(String typeId) {
        return codecsById.get(typeId.toUpperCase());
    }

    public <type> RNGPool<type> createPool(String name, Class<type> type) {
        RNGPool<type> rngPool = new RNGPool<>(name, type, rngFolder, resolveTypeId(type), resolveCodec(type));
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
        if (!rngFolder.exists()) {
            return;
        }
        File[] files = rngFolder.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            if (!f.isFile()) {
                continue;
            }
            AgentYaml yaml = AgentYaml.loadFromFile(f);
            String name = yaml.isSet("name") ? yaml.getString("name") : yaml.getString("name:");
            String typeID = yaml.isSet("typeID") ? yaml.getString("typeID") : yaml.getString("typeID:");
            String uuidPath = yaml.isSet("uuid") ? "uuid" : "uuid:";
            if (name == null || typeID == null || !yaml.isSet(uuidPath)) {
                continue;
            }
            UUID uuid = yaml.getUUID(uuidPath);
            RNGPool<?> rngPool = loadPoolByTypeId(name, typeID, f, uuid);
            if (rngPool != null) {
                rngPoolMap.put(name.toLowerCase(), rngPool);
            }
        }
    }

    private RNGPool<?> loadPoolByTypeId(String name, String typeID, File file, UUID uuid) {
        return switch (typeID.toUpperCase()) {
            case "ITEMSTACK" -> loadPool(name, ItemStack.class, file, uuid, "ITEMSTACK", null);
            case "STRING" -> loadPool(name, String.class, file, uuid, "STRING", null);
            case "BOOLEAN" -> loadPool(name, Boolean.class, file, uuid, "BOOLEAN", null);
            case "INTEGER" -> loadPool(name, Integer.class, file, uuid, "INTEGER", null);
            case "DOUBLE" -> loadPool(name, Double.class, file, uuid, "DOUBLE", null);
            default -> {
                RegisteredCodec<?> custom = codecsById.get(typeID.toUpperCase());
                if (custom == null) {
                    throw new IllegalStateException("Unsupported RNG pool typeID: " + typeID);
                }
                yield loadCustomPool(name, custom, file, uuid);
            }
        };
    }

    @SuppressWarnings("unchecked")
    private <T> RNGPool<T> loadCustomPool(String name, RegisteredCodec<T> registered, File file, UUID uuid) {
        return loadPool(name, registered.type(), file, uuid, registered.typeId(), registered.codec());
    }

    private <type> RNGPool<type> loadPool(String name, Class<type> type, File file, UUID uuid, String typeId, RNGCodec<type> codec) {
        RNGPool<type> rngPool = new RNGPool<>(name, type, file, uuid, typeId, codec);
        rngPool.load();
        return rngPool;
    }

    public void saveAll() {
        for (RNGPool<?> pool : rngPoolMap.values()) {
            pool.save();
        }
    }

    public boolean removePool(String name) {
        RNGPool<?> removed = rngPoolMap.remove(name.toLowerCase());
        if (removed != null) {
            removed.deleteFile();
            return true;
        }
        return false;
    }

    public boolean hasPool(String name) {
        return rngPoolMap.containsKey(name.toLowerCase());
    }

    private <T> String resolveTypeId(Class<T> type) {
        if (type == ItemStack.class) return "ITEMSTACK";
        if (type == String.class) return "STRING";
        if (type == Integer.class) return "INTEGER";
        if (type == Boolean.class) return "BOOLEAN";
        if (type == Double.class) return "DOUBLE";
        RegisteredCodec<T> codec = getCodec(type);
        if (codec != null) {
            return codec.typeId();
        }
        throw new IllegalArgumentException("Unsupported pool type (register an RNGCodec first): " + type.getName());
    }

    private <T> RNGCodec<T> resolveCodec(Class<T> type) {
        RegisteredCodec<T> registered = getCodec(type);
        return registered != null ? registered.codec() : null;
    }
}
