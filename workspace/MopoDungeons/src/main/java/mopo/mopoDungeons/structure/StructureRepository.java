package mopo.mopoDungeons.structure;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.structure.Mirror;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.structure.Structure;
import org.bukkit.structure.StructureManager;
import org.bukkit.util.BlockVector;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class StructureRepository {
    public static final String CUSTOM_NAMESPACE = "mopodungeons:";

    private final JavaPlugin plugin;
    private final File structuresDir;
    private final int maxDimension;
    private final Set<String> knownVanillaKeys = new LinkedHashSet<>();
    private final Map<String, ParsedStructureTemplate> cache = new ConcurrentHashMap<>();

    public StructureRepository(JavaPlugin plugin, int maxDimension) {
        this.plugin = plugin;
        this.structuresDir = new File(plugin.getDataFolder(), "structures");
        this.maxDimension = Math.max(8, maxDimension);
        if (!structuresDir.exists()) {
            structuresDir.mkdirs();
        }
    }

    public Set<String> getKnownVanillaKeys() {
        return Collections.unmodifiableSet(knownVanillaKeys);
    }

    public void setKnownVanillaKeys(Iterable<String> keys) {
        knownVanillaKeys.clear();
        for (String key : keys) {
            if (key != null && !key.isBlank()) {
                knownVanillaKeys.add(normalizeKey(key));
            }
        }
    }

    public boolean addVanillaKey(String key) {
        String norm = normalizeKey(key);
        if (norm.startsWith(CUSTOM_NAMESPACE)) return false;
        ParsedStructureTemplate loaded = loadTemplate(norm);
        if (loaded == null) return false;
        return knownVanillaKeys.add(norm);
    }

    public boolean removeVanillaKey(String key) {
        return knownVanillaKeys.remove(normalizeKey(key));
    }

    public List<String> getCustomKeys() {
        List<String> keys = new ArrayList<>();
        File[] files = structuresDir.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".nbt"));
        if (files != null) {
            for (File file : files) {
                String base = file.getName().substring(0, file.getName().length() - 4).toLowerCase(Locale.ROOT);
                keys.add(CUSTOM_NAMESPACE + base);
            }
        }
        Collections.sort(keys);
        return keys;
    }

    public List<String> getVanillaKeys() {
        List<String> list = new ArrayList<>(knownVanillaKeys);
        Collections.sort(list);
        return list;
    }

    public List<String> getAllKeys() {
        List<String> all = new ArrayList<>(getCustomKeys());
        all.addAll(getVanillaKeys());
        return all;
    }

    public void clearCache() {
        cache.clear();
    }

    public ParsedStructureTemplate loadTemplate(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) return null;
        String key = normalizeKey(rawKey);
        ParsedStructureTemplate cached = cache.get(key);
        if (cached != null) return cached;

        StructureManager sm = Bukkit.getStructureManager();
        try {
            if (key.startsWith(CUSTOM_NAMESPACE)) {
                String name = key.substring(CUSTOM_NAMESPACE.length());
                File file = new File(structuresDir, name + ".nbt");
                if (!file.exists()) {
                    plugin.getLogger().warning("Custom structure file not found: " + file.getPath());
                    return null;
                }
                Structure bukkitStruct = sm.loadStructure(file);
                byte[] bytes = Files.readAllBytes(file.toPath());
                StructureNbtParser.ParsedRawStructure raw = StructureNbtParser.parse(bytes);
                ParsedStructureTemplate template = new ParsedStructureTemplate(
                        key, true, bukkitStruct, raw.size(),
                        raw.jigsaws(), raw.dataBlocks(), raw.containers(), raw.blocksByMaterial()
                );
                cache.put(key, template);
                return template;
            } else {
                NamespacedKey nsKey = NamespacedKey.fromString(key);
                if (nsKey == null) return null;
                Structure bukkitStruct = sm.loadStructure(nsKey, false);
                if (bukkitStruct == null) {
                    bukkitStruct = sm.loadStructure(nsKey);
                }
                if (bukkitStruct == null) {
                    plugin.getLogger().warning("Vanilla structure not found: " + key);
                    return null;
                }
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                sm.saveStructure(baos, bukkitStruct);
                StructureNbtParser.ParsedRawStructure raw = StructureNbtParser.parse(baos.toByteArray());
                ParsedStructureTemplate template = new ParsedStructureTemplate(
                        key, false, bukkitStruct, raw.size(),
                        raw.jigsaws(), raw.dataBlocks(), raw.containers(), raw.blocksByMaterial()
                );
                cache.put(key, template);
                return template;
            }
        } catch (IOException | RuntimeException ex) {
            plugin.getLogger().warning("Failed to load structure '" + key + "': " + ex.getMessage());
            return null;
        }
    }

    public ParsedStructureTemplate createCustomStructure(String rawName, Location pos1, Location pos2) throws IOException {
        if (pos1 == null || pos2 == null || pos1.getWorld() == null || !pos1.getWorld().equals(pos2.getWorld())) {
            throw new IllegalArgumentException("Both pos1 and pos2 must be set in the same world.");
        }
        String name = sanitizeName(rawName);
        if (name.isEmpty()) {
            throw new IllegalArgumentException("Invalid structure name.");
        }
        int minX = Math.min(pos1.getBlockX(), pos2.getBlockX());
        int minY = Math.min(pos1.getBlockY(), pos2.getBlockY());
        int minZ = Math.min(pos1.getBlockZ(), pos2.getBlockZ());
        int sizeX = Math.abs(pos1.getBlockX() - pos2.getBlockX()) + 1;
        int sizeY = Math.abs(pos1.getBlockY() - pos2.getBlockY()) + 1;
        int sizeZ = Math.abs(pos1.getBlockZ() - pos2.getBlockZ()) + 1;
        if (sizeX > maxDimension || sizeY > maxDimension || sizeZ > maxDimension) {
            throw new IllegalArgumentException("Selection (" + sizeX + "x" + sizeY + "x" + sizeZ
                    + ") exceeds max allowed dimension of " + maxDimension + ".");
        }

        StructureManager sm = Bukkit.getStructureManager();
        Structure structure = sm.createStructure();
        Location minLoc = new Location(pos1.getWorld(), minX, minY, minZ);
        structure.fill(minLoc, new BlockVector(sizeX, sizeY, sizeZ), true);

        File file = new File(structuresDir, name + ".nbt");
        if (!structuresDir.exists()) structuresDir.mkdirs();
        sm.saveStructure(file, structure);

        String key = CUSTOM_NAMESPACE + name;
        cache.remove(key);
        return loadTemplate(key);
    }

    public boolean deleteCustomStructure(String rawName) {
        String name = rawName.toLowerCase(Locale.ROOT);
        if (name.startsWith(CUSTOM_NAMESPACE)) {
            name = name.substring(CUSTOM_NAMESPACE.length());
        }
        name = sanitizeName(name);
        File file = new File(structuresDir, name + ".nbt");
        cache.remove(CUSTOM_NAMESPACE + name);
        return file.exists() && file.delete();
    }

    public boolean pasteStructure(String key, Location origin, StructureRotation rotation) {
        ParsedStructureTemplate template = loadTemplate(key);
        if (template == null) return false;
        template.getBukkitStructure().place(
                origin,
                false,
                rotation != null ? rotation : StructureRotation.NONE,
                Mirror.NONE,
                -1,
                1.0f,
                new Random()
        );
        return true;
    }

    public static String normalizeKey(String raw) {
        if (raw == null) return "";
        String k = raw.trim().toLowerCase(Locale.ROOT);
        if (!k.contains(":")) {
            return "minecraft:" + k;
        }
        return k;
    }

    public static String sanitizeName(String raw) {
        if (raw == null) return "";
        return raw.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_\\-]", "_");
    }
}
