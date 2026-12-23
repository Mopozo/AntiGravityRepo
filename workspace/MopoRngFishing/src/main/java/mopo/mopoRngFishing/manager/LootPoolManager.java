package mopo.mopoRngFishing.manager;

import agent.agentLib.RNG.RNGCodec;
import agent.agentLib.RNG.RNGManager;
import agent.agentLib.RNG.RNGPool;
import agent.agentLib.inventories.Buffer;
import agent.agentLib.inventories.BufferManager;
import agent.agentLib.items.CreateItem;
import agent.agentLib.yml.AgentYaml;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.model.FishingDrop;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class LootPoolManager {

    private static final String POOL_NAME = "fishing_loot";
    private static final String BUFFER_NAME = "fishing_loot_buffer";

    private final MopoRngFishing plugin;
    private final RNGManager rngManager;
    private final BufferManager bufferManager;
    private RNGPool<FishingDrop> pool;
    private Buffer lootBuffer;
    private final Map<String, FishingDrop> dropsById = new HashMap<>();
    private List<FishingDrop> cachedSortedDrops = List.of();
    private List<String> cachedDropIds = List.of();
    private volatile boolean dirty = false;

    public LootPoolManager(MopoRngFishing plugin, RNGManager rngManager, BufferManager bufferManager) {
        this.plugin = plugin;
        this.rngManager = rngManager;
        this.bufferManager = bufferManager;
        registerCodec();
    }

    private void registerCodec() {
        rngManager.registerCodec("FISHING_DROP", FishingDrop.class, new RNGCodec<>() {
            @Override
            public void write(AgentYaml yaml, String path, FishingDrop value) {
                yaml.set(path + ".id", value.getId());
                yaml.setItemStack(path + ".item", value.getItem());
                yaml.set(path + ".weight", value.getWeight());
                yaml.set(path + ".sellValue", value.getSellValue());
                yaml.set(path + ".expReward", value.getExpReward());
                yaml.set(path + ".rarityId", value.getRarityId());
                yaml.set(path + ".forcedMutationId", value.getForcedMutationId());
            }

            @Override
            public FishingDrop read(AgentYaml yaml, String path) {
                String id = yaml.getString(path + ".id");
                ItemStack item = yaml.getSerializedItemStack(path + ".item");
                if (id == null || item == null) {
                    return null;
                }
                return new FishingDrop(
                        id,
                        item,
                        yaml.getDouble(path + ".weight", 10.0),
                        yaml.getDouble(path + ".sellValue", 10.0),
                        yaml.getDouble(path + ".expReward", 10.0),
                        yaml.getString(path + ".rarityId", "common"),
                        yaml.getString(path + ".forcedMutationId", null)
                );
            }
        });
    }

    private void rebuildIndex() {
        dropsById.clear();
        List<FishingDrop> list = new ArrayList<>(pool.getEntries().keySet());
        list.sort(Comparator.comparingDouble(FishingDrop::getWeight).reversed());
        List<String> ids = new ArrayList<>(list.size());
        for (FishingDrop drop : list) {
            dropsById.put(drop.getId().toLowerCase(Locale.ROOT), drop);
            ids.add(drop.getId());
        }
        this.cachedSortedDrops = List.copyOf(list);
        this.cachedDropIds = List.copyOf(ids);
    }

    public void load() {
        pool = rngManager.getOrCreatePool(POOL_NAME, FishingDrop.class);
        pool.setLuckThreshold(plugin.getConfig().getDouble("settings.luckThreshold", 0.60));
        pool.setLuckPower(plugin.getConfig().getDouble("luck.poolLuckPower", 1.0));
        lootBuffer = bufferManager.createOrGetBuffer(BUFFER_NAME, 54);

        if (pool.getEntries().isEmpty()) {
            seedDefaults();
        }
        rebuildIndex();
        syncBuffer();
        dirty = false;
    }

    private void seedDefaults() {
        addDrop(new FishingDrop("cod", CreateItem.createItem(Material.COD, "<white>Fresh Cod"), 45.0, 15.0, 12.0, "common", null), false);
        addDrop(new FishingDrop("salmon", CreateItem.createItem(Material.SALMON, "<white>River Salmon"), 35.0, 22.0, 16.0, "common", null), false);
        addDrop(new FishingDrop("tropical_fish", CreateItem.createItem(Material.TROPICAL_FISH, "<#55FF55>Tropical Koi"), 22.0, 45.0, 28.0, "uncommon", null), false);
        addDrop(new FishingDrop("pufferfish", CreateItem.createItem(Material.PUFFERFISH, "<#55FF55>Spiny Pufferfish"), 18.0, 55.0, 32.0, "uncommon", null), false);
        addDrop(new FishingDrop("nautilus_shell", CreateItem.createItem(Material.NAUTILUS_SHELL, "<#55FFFF>Nautilus Shell"), 10.0, 140.0, 65.0, "rare", null), false);
        addDrop(new FishingDrop("prismarine_crystal", CreateItem.createItem(Material.PRISMARINE_CRYSTALS, "<#AA00FF>Prismarine Shard"), 5.0, 320.0, 120.0, "epic", null), false);
        addDrop(new FishingDrop("heart_of_the_sea", CreateItem.createItem(Material.HEART_OF_THE_SEA, "<#FFAA00><bold>Heart of the Sea"), 1.8, 950.0, 280.0, "legendary", null), false);
        addDrop(new FishingDrop("abyssal_trident", CreateItem.createItem(Material.TRIDENT, "<gradient:#FF2255:#FF8800:#FFFF55:#AA00FF><bold>Abyssal Trident"), 0.5, 3500.0, 750.0, "mythic", null), false);
        rebuildIndex();
        save();
    }

    public void syncBuffer() {
        if (lootBuffer == null) return;
        lootBuffer.clear();
        List<FishingDrop> drops = cachedSortedDrops;
        for (int i = 0; i < Math.min(drops.size(), lootBuffer.size()); i++) {
            lootBuffer.setItem(drops.get(i).getItem(), i);
        }
        bufferManager.saveBufferAsync(lootBuffer);
    }

    public void addDrop(FishingDrop drop) {
        addDrop(drop, true);
    }

    private void addDrop(FishingDrop drop, boolean saveNow) {
        pool.add(drop, drop.getWeight());
        dirty = true;
        rebuildIndex();
        if (saveNow) {
            saveAsync();
        }
    }

    public void updateDrop(FishingDrop drop) {
        pool.setWeight(drop, drop.getWeight());
        dirty = true;
        rebuildIndex();
        saveAsync();
    }

    public boolean removeDrop(String id) {
        FishingDrop drop = getDrop(id);
        if (drop == null) return false;
        pool.remove(drop);
        dirty = true;
        rebuildIndex();
        saveAsync();
        return true;
    }

    public boolean renameDrop(FishingDrop drop, String newId) {
        String clean = sanitizeId(newId);
        if (clean.isEmpty() || getDrop(clean) != null) {
            return false;
        }
        pool.remove(drop);
        drop.setId(clean);
        pool.add(drop, drop.getWeight());
        dirty = true;
        rebuildIndex();
        saveAsync();
        return true;
    }

    public FishingDrop getDrop(String id) {
        if (id == null) return null;
        return dropsById.get(id.toLowerCase(Locale.ROOT));
    }

    public List<FishingDrop> getAllDropsSorted() {
        return cachedSortedDrops;
    }

    public List<String> getDropIds() {
        return cachedDropIds;
    }

    public FishingDrop drawDrop(double effectivePoolLuck) {
        return pool.drawReward(effectivePoolLuck);
    }

    public double getChance(FishingDrop drop, double effectivePoolLuck) {
        return Math.max(0.0, pool.getPercentage(drop, effectivePoolLuck));
    }

    public double getBaseChance(FishingDrop drop) {
        return Math.max(0.0, pool.getPercentage(drop));
    }

    public double getTotalWeight() {
        return pool.getMaxWeight();
    }

    public double getLuckPower() {
        return pool.getLuckPower();
    }

    public double getScalingExponent() {
        return pool.getLuckPower();
    }

    public RNGPool<FishingDrop> getPool() {
        return pool;
    }

    public String generateUniqueId(ItemStack item) {
        String base = sanitizeId(item.getType().name().toLowerCase(Locale.ROOT));
        if (getDrop(base) == null) return base;
        int i = 2;
        while (getDrop(base + "_" + i) != null) {
            i++;
        }
        return base + "_" + i;
    }

    public static String sanitizeId(String raw) {
        if (raw == null) return "";
        return raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_").replaceAll("_+", "_");
    }

    public void saveIfDirtyAsync() {
        if (dirty) {
            saveAsync();
        }
    }

    public void saveIfDirtySync() {
        if (dirty) {
            save();
        }
    }

    public void save() {
        pool.save();
        syncBuffer();
        dirty = false;
    }

    public void saveAsync() {
        pool.saveAsync();
        syncBuffer();
        dirty = false;
    }
}
