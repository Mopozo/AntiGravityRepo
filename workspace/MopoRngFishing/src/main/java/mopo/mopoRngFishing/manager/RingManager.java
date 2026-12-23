package mopo.mopoRngFishing.manager;

import agent.agentLib.inventories.Buffer;
import agent.agentLib.inventories.BufferManager;
import agent.agentLib.items.CreateItem;
import agent.agentLib.items.Items;
import agent.agentLib.messages.Messages;
import agent.agentLib.permissions.PermissionUtil;
import agent.agentLib.yml.AgentYaml;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.persistence.PersistentDataContainerView;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.model.RingAttributes;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class RingManager {

    public static final String KEY_IS_RING = "is_ring";
    public static final String KEY_RING_ID = "ring_id";
    public static final String KEY_LUCK = "ring_luck";
    public static final String KEY_LUCK_MULT = "ring_luck_mult";
    public static final String KEY_SPEED = "ring_speed";
    public static final String KEY_EXP_MULT = "ring_exp_mult";
    public static final String KEY_SELL_MULT = "ring_sell_mult";
    public static final String KEY_MUTATION_LUCK = "ring_mutation_luck";

    private record CachedRingTotal(int unlockedSlots, RingAttributes total) {}

    private final MopoRngFishing plugin;
    private final BufferManager bufferManager;
    private final File presetsFile;
    private final Map<String, ItemStack> presets = new LinkedHashMap<>();
    private final ConcurrentHashMap<UUID, CachedRingTotal> cachedRingTotals = new ConcurrentHashMap<>();

    private final NamespacedKey keyIsRing;
    private final NamespacedKey keyRingId;
    private final NamespacedKey keyLuck;
    private final NamespacedKey keyLuckMult;
    private final NamespacedKey keySpeed;
    private final NamespacedKey keyExpMult;
    private final NamespacedKey keySellMult;
    private final NamespacedKey keyMutationLuck;

    private int baseRingSlots = 1;
    private int maxRingSlots = 9;

    public RingManager(MopoRngFishing plugin, BufferManager bufferManager) {
        this.plugin = plugin;
        this.bufferManager = bufferManager;
        this.presetsFile = new File(plugin.getDataFolder(), "rings.yml");
        this.keyIsRing = Items.cachedKey(plugin, KEY_IS_RING);
        this.keyRingId = Items.cachedKey(plugin, KEY_RING_ID);
        this.keyLuck = Items.cachedKey(plugin, KEY_LUCK);
        this.keyLuckMult = Items.cachedKey(plugin, KEY_LUCK_MULT);
        this.keySpeed = Items.cachedKey(plugin, KEY_SPEED);
        this.keyExpMult = Items.cachedKey(plugin, KEY_EXP_MULT);
        this.keySellMult = Items.cachedKey(plugin, KEY_SELL_MULT);
        this.keyMutationLuck = Items.cachedKey(plugin, KEY_MUTATION_LUCK);
        reloadConfigValues();
        loadPresets();
    }

    public void reloadConfigValues() {
        this.baseRingSlots = Math.max(1, plugin.getConfig().getInt("settings.baseRingSlots", 1));
        this.maxRingSlots = Math.max(this.baseRingSlots, Math.min(27, plugin.getConfig().getInt("settings.maxRingSlots", 9)));
        clearAllCaches();
    }

    public void invalidateCache(UUID uuid) {
        if (uuid != null) {
            cachedRingTotals.remove(uuid);
        }
    }

    public void clearAllCaches() {
        cachedRingTotals.clear();
    }

    public int getBaseSlots() {
        return baseRingSlots;
    }

    public int getMaxSlots() {
        return maxRingSlots;
    }

    public int getUnlockedSlots(Player player) {
        int unlocked = PermissionUtil.getMaxIntMatchingAny(
                player,
                "moporngfishing.rings.slots.",
                "moporngfishing.rings.slot.",
                baseRingSlots
        );
        return Math.max(baseRingSlots, Math.min(maxRingSlots, unlocked));
    }

    private static String bufferName(UUID uuid) {
        return "rings_" + uuid;
    }

    public void preloadRingBufferAsync(UUID uuid) {
        bufferManager.preloadFromDiskAsync(bufferName(uuid));
    }

    public void onPlayerJoin(UUID uuid) {
        cachedRingTotals.remove(uuid);
        getRingBuffer(uuid);
    }

    public void unloadRingBuffer(UUID uuid) {
        cachedRingTotals.remove(uuid);
        bufferManager.unloadAndSaveAsync(bufferName(uuid));
    }

    public Buffer getRingBuffer(UUID uuid) {
        return bufferManager.createOrGetBuffer(bufferName(uuid), maxRingSlots);
    }

    public void saveRingBuffer(UUID uuid) {
        cachedRingTotals.remove(uuid);
        Buffer buffer = bufferManager.getBuffer(bufferName(uuid));
        if (buffer != null) {
            bufferManager.saveBufferAsync(buffer);
        }
    }

    public boolean isRing(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        Boolean val = item.getPersistentDataContainer().get(keyIsRing, PersistentDataType.BOOLEAN);
        return Boolean.TRUE.equals(val);
    }

    public RingAttributes readRing(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return null;
        }
        PersistentDataContainerView pdc = item.getPersistentDataContainer();
        Boolean isRing = pdc.get(keyIsRing, PersistentDataType.BOOLEAN);
        if (!Boolean.TRUE.equals(isRing)) {
            return null;
        }
        String id = pdc.get(keyRingId, PersistentDataType.STRING);
        String name = CreateItem.getItemNameMM(item);
        return new RingAttributes(
                id != null ? id : "custom_ring",
                name,
                getDoubleOrZero(pdc, keyLuck),
                getDoubleOrZero(pdc, keyLuckMult),
                getDoubleOrZero(pdc, keySpeed),
                getDoubleOrZero(pdc, keyExpMult),
                getDoubleOrZero(pdc, keySellMult),
                getDoubleOrZero(pdc, keyMutationLuck)
        );
    }

    private static double getDoubleOrZero(PersistentDataContainerView pdc, NamespacedKey key) {
        Double val = pdc.get(key, PersistentDataType.DOUBLE);
        return val != null ? val : 0.0;
    }

    public void applyRing(ItemStack item, RingAttributes attrs) {
        Items.setBoolean(item, plugin, KEY_IS_RING, true);
        Items.setString(item, plugin, KEY_RING_ID, attrs.getId());
        Items.setDouble(item, plugin, KEY_LUCK, attrs.getLuck());
        Items.setDouble(item, plugin, KEY_LUCK_MULT, attrs.getLuckMultiplier());
        Items.setDouble(item, plugin, KEY_SPEED, attrs.getFishingSpeed());
        Items.setDouble(item, plugin, KEY_EXP_MULT, attrs.getExpMultiplier());
        Items.setDouble(item, plugin, KEY_SELL_MULT, attrs.getSellMultiplier());
        Items.setDouble(item, plugin, KEY_MUTATION_LUCK, attrs.getMutationLuck());

        if (attrs.getDisplayName() != null && !attrs.getDisplayName().isBlank()) {
            item.setData(DataComponentTypes.CUSTOM_NAME, Messages.simpleComponent("<i:false>" + attrs.getDisplayName()));
        }
        refreshRingLore(item, attrs);
    }

    public void refreshRingLore(ItemStack item, RingAttributes attrs) {
        List<Component> lore = new ArrayList<>();
        lore.add(Messages.simpleComponent("<i:false><dark_gray>Fishing Ring"));
        lore.add(Messages.simpleComponent("<i:false><dark_gray>ID: <gray>" + attrs.getId()));
        lore.add(Messages.simpleComponent("<i:false>"));
        if (attrs.getLuck() != 0) lore.add(statLine("Luck", attrs.getLuck(), false));
        if (attrs.getLuckMultiplier() != 0) lore.add(statLine("Luck Multiplier", attrs.getLuckMultiplier(), true));
        if (attrs.getFishingSpeed() != 0) lore.add(statLine("Fishing Speed", attrs.getFishingSpeed(), false));
        if (attrs.getMutationLuck() != 0) lore.add(statLine("Mutation Luck", attrs.getMutationLuck(), false));
        if (attrs.getExpMultiplier() != 0) lore.add(statLine("EXP Multiplier", attrs.getExpMultiplier(), true));
        if (attrs.getSellMultiplier() != 0) lore.add(statLine("Sell Multiplier", attrs.getSellMultiplier(), true));
        if (attrs.isEmpty()) {
            lore.add(Messages.simpleComponent("<i:false><gray>No stat bonuses yet."));
        }
        lore.add(Messages.simpleComponent("<i:false>"));
        lore.add(Messages.simpleComponent("<i:false><yellow>Equip in <white>/rings<yellow> to activate!"));
        item.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
    }

    private Component statLine(String label, double value, boolean isMult) {
        String sign = value >= 0 ? "+" : "";
        String formatted = isMult ? sign + Messages.numberFormat(value) + "x" : sign + Messages.numberFormat(value);
        String color = value >= 0 ? "<green>" : "<red>";
        return Messages.simpleComponent("<i:false><gray>" + label + ": " + color + formatted);
    }

    public RingAttributes getTotalEquippedRingStats(Player player) {
        UUID uuid = player.getUniqueId();
        int unlocked = getUnlockedSlots(player);
        CachedRingTotal cached = cachedRingTotals.get(uuid);
        if (cached != null && cached.unlockedSlots() == unlocked) {
            return cached.total();
        }
        RingAttributes total = RingAttributes.empty();
        Buffer buffer = getRingBuffer(uuid);
        for (int i = 0; i < unlocked; i++) {
            ItemStack item = buffer.getItem(i);
            RingAttributes attrs = readRing(item);
            if (attrs != null) {
                total.add(attrs);
            }
        }
        cachedRingTotals.put(uuid, new CachedRingTotal(unlocked, total));
        return total;
    }

    public boolean hasPreset(String id) {
        return id != null && presets.containsKey(id.toLowerCase());
    }

    public ItemStack getPresetCopy(String id) {
        return createRingItem(id);
    }

    public ItemStack createNewRing(Material material, RingAttributes attrs) {
        Material mat = (material != null && material.isItem() && !material.isAir()) ? material : Material.AMETHYST_SHARD;
        ItemStack item = ItemStack.of(mat);
        applyRing(item, attrs);
        savePreset(attrs.getId(), item);
        return item;
    }

    public ItemStack rebuildRingWithMaterial(ItemStack existing, Material newMat) {
        RingAttributes attrs = readRing(existing);
        if (attrs == null || newMat == null || !newMat.isItem() || newMat.isAir()) {
            return null;
        }
        ItemStack rebuilt = ItemStack.of(newMat);
        Boolean glow = existing.getData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE);
        if (Boolean.TRUE.equals(glow)) {
            Items.glowItem(rebuilt, true);
        }
        applyRing(rebuilt, attrs);
        return rebuilt;
    }

    public void savePreset(String id, ItemStack ringItem) {
        String key = LootPoolManager.sanitizeId(id);
        presets.put(key, ringItem.clone());
        savePresets();
    }

    public ItemStack createRingItem(String id) {
        ItemStack template = presets.get(id.toLowerCase());
        return template == null ? null : template.clone();
    }

    public boolean deletePreset(String id) {
        boolean removed = presets.remove(id.toLowerCase()) != null;
        if (removed) {
            savePresets();
        }
        return removed;
    }

    public List<String> getPresetIds() {
        return new ArrayList<>(presets.keySet());
    }

    public void loadPresets() {
        presets.clear();
        if (!presetsFile.exists()) return;
        AgentYaml yaml = AgentYaml.loadFromFile(presetsFile);
        ConfigurationSection section = yaml.getConfigurationSection("rings");
        if (section == null) return;
        for (String key : section.getKeys(false)) {
            ItemStack item = yaml.getSerializedItemStack("rings." + key);
            if (item != null && !item.getType().isAir()) {
                presets.put(key.toLowerCase(), item);
            }
        }
    }

    public void savePresets() {
        AgentYaml yaml = new AgentYaml();
        for (Map.Entry<String, ItemStack> entry : presets.entrySet()) {
            yaml.setItemStack("rings." + entry.getKey(), entry.getValue());
        }
        yaml.saveAsync(presetsFile);
    }
}
