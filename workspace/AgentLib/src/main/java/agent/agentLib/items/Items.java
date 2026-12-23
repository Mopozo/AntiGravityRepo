package agent.agentLib.items;

import agent.agentLib.AgentLib;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class Items {

    private static final ConcurrentHashMap<String, NamespacedKey> KEY_CACHE = new ConcurrentHashMap<>();

    public static NamespacedKey cachedKey(Plugin plugin, String key) {
        Plugin owner = plugin != null ? plugin : AgentLib.INSTANCE;
        String lower = key.toLowerCase(Locale.ROOT);
        String cacheKey = owner.getName() + ":" + lower;
        return KEY_CACHE.computeIfAbsent(cacheKey, k -> new NamespacedKey(owner, lower));
    }

    private static NamespacedKey key(Plugin plugin, String key) {
        return cachedKey(plugin, key);
    }

    public static void setPdcValue(ItemStack item, Plugin plugin, String keyName, Object value) {
        if (item == null || keyName == null || value == null) {
            return;
        }
        NamespacedKey namespacedKey = key(plugin, keyName);
        item.editPersistentDataContainer(pdc -> {
            switch (value) {
                case String s -> pdc.set(namespacedKey, PersistentDataType.STRING, s);
                case Integer i -> pdc.set(namespacedKey, PersistentDataType.INTEGER, i);
                case Boolean b -> pdc.set(namespacedKey, PersistentDataType.BOOLEAN, b);
                case Float f -> pdc.set(namespacedKey, PersistentDataType.FLOAT, f);
                case Long l -> pdc.set(namespacedKey, PersistentDataType.LONG, l);
                case Double d -> pdc.set(namespacedKey, PersistentDataType.DOUBLE, d);
                case Byte bt -> pdc.set(namespacedKey, PersistentDataType.BYTE, bt);
                case UUID uuid -> pdc.set(namespacedKey, PersistentDataType.STRING, uuid.toString());
                case Enum<?> e -> pdc.set(namespacedKey, PersistentDataType.STRING, e.name());
                case int[] ints -> pdc.set(namespacedKey, PersistentDataType.INTEGER_ARRAY, ints);
                default -> {}
            }
        });
    }

    public static void setString(ItemStack item, Plugin plugin, String keyName, String value) {
        if (value == null) {
            removeKey(item, plugin, keyName);
            return;
        }
        NamespacedKey namespacedKey = key(plugin, keyName);
        item.editPersistentDataContainer(pdc -> pdc.set(namespacedKey, PersistentDataType.STRING, value));
    }

    public static void setString(ItemStack item, String keyName, String value) {
        setString(item, AgentLib.INSTANCE, keyName, value);
    }

    public static String getString(ItemStack item, Plugin plugin, String keyName) {
        if (item == null || item.getType().isAir()) {
            return null;
        }
        return item.getPersistentDataContainer().get(key(plugin, keyName), PersistentDataType.STRING);
    }

    public static String getString(ItemStack item, String keyName) {
        return getString(item, AgentLib.INSTANCE, keyName);
    }

    public static void setDouble(ItemStack item, Plugin plugin, String keyName, double value) {
        NamespacedKey namespacedKey = key(plugin, keyName);
        item.editPersistentDataContainer(pdc -> pdc.set(namespacedKey, PersistentDataType.DOUBLE, value));
    }

    public static void setDouble(ItemStack item, String keyName, double value) {
        setDouble(item, AgentLib.INSTANCE, keyName, value);
    }

    public static double getDouble(ItemStack item, Plugin plugin, String keyName, double defaultValue) {
        if (item == null || item.getType().isAir()) {
            return defaultValue;
        }
        Double val = item.getPersistentDataContainer().get(key(plugin, keyName), PersistentDataType.DOUBLE);
        return val != null ? val : defaultValue;
    }

    public static double getDouble(ItemStack item, String keyName, double defaultValue) {
        return getDouble(item, AgentLib.INSTANCE, keyName, defaultValue);
    }

    public static void setInt(ItemStack item, Plugin plugin, String keyName, int value) {
        NamespacedKey namespacedKey = key(plugin, keyName);
        item.editPersistentDataContainer(pdc -> pdc.set(namespacedKey, PersistentDataType.INTEGER, value));
    }

    public static void setInt(ItemStack item, String keyName, int value) {
        setInt(item, AgentLib.INSTANCE, keyName, value);
    }

    public static int getInt(ItemStack item, Plugin plugin, String keyName, int defaultValue) {
        if (item == null || item.getType().isAir()) {
            return defaultValue;
        }
        Integer val = item.getPersistentDataContainer().get(key(plugin, keyName), PersistentDataType.INTEGER);
        return val != null ? val : defaultValue;
    }

    public static int getInt(ItemStack item, String keyName, int defaultValue) {
        return getInt(item, AgentLib.INSTANCE, keyName, defaultValue);
    }

    public static void setBoolean(ItemStack item, Plugin plugin, String keyName, boolean value) {
        NamespacedKey namespacedKey = key(plugin, keyName);
        item.editPersistentDataContainer(pdc -> pdc.set(namespacedKey, PersistentDataType.BOOLEAN, value));
    }

    public static void setBoolean(ItemStack item, String keyName, boolean value) {
        setBoolean(item, AgentLib.INSTANCE, keyName, value);
    }

    public static boolean getBoolean(ItemStack item, Plugin plugin, String keyName, boolean defaultValue) {
        if (item == null || item.getType().isAir()) {
            return defaultValue;
        }
        Boolean val = item.getPersistentDataContainer().get(key(plugin, keyName), PersistentDataType.BOOLEAN);
        return val != null ? val : defaultValue;
    }

    public static boolean getBoolean(ItemStack item, String keyName, boolean defaultValue) {
        return getBoolean(item, AgentLib.INSTANCE, keyName, defaultValue);
    }

    public static boolean hasKey(ItemStack item, Plugin plugin, String keyName) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        return item.getPersistentDataContainer().has(key(plugin, keyName));
    }

    public static boolean hasKey(ItemStack item, String keyName) {
        return hasKey(item, AgentLib.INSTANCE, keyName);
    }

    public static void removeKey(ItemStack item, Plugin plugin, String keyName) {
        if (item == null || item.getType().isAir()) {
            return;
        }
        NamespacedKey namespacedKey = key(plugin, keyName);
        item.editPersistentDataContainer((PersistentDataContainer pdc) -> pdc.remove(namespacedKey));
    }

    public static void removeKey(ItemStack item, String keyName) {
        removeKey(item, AgentLib.INSTANCE, keyName);
    }

    public static ItemStack createItem(Material material, String name, String lore, String pdcKey, Object pdcValue) {
        ItemStack item = ItemStack.of(material);
        item.setData(DataComponentTypes.CUSTOM_NAME, MiniMessage.miniMessage().deserialize("<i:false>" + name));
        item.setData(DataComponentTypes.LORE, ItemLore.lore().addLine(MiniMessage.miniMessage().deserialize("<i:false>" + lore)));
        setPdcValue(item, AgentLib.INSTANCE, pdcKey, pdcValue);
        return item;
    }

    public static ItemStack createItem(Material material, String name, List<String> loreLines) {
        ItemStack item = ItemStack.of(material);
        item.setData(DataComponentTypes.CUSTOM_NAME, MiniMessage.miniMessage().deserialize("<i:false>" + name));
        if (loreLines != null && !loreLines.isEmpty()) {
            List<Component> lines = new ArrayList<>();
            for (String line : loreLines) {
                lines.add(MiniMessage.miniMessage().deserialize("<i:false>" + line));
            }
            item.setData(DataComponentTypes.LORE, ItemLore.lore(lines));
        }
        return item;
    }

    public static ItemStack createItem(Material material, String name, String lore) {
        return createItem(material, name, List.of(lore));
    }

    public static ItemStack createItem(Material material, String name, String pdcKey, Object pdcValue) {
        ItemStack item = ItemStack.of(material);
        item.setData(DataComponentTypes.CUSTOM_NAME, MiniMessage.miniMessage().deserialize("<i:false>" + name));
        setPdcValue(item, AgentLib.INSTANCE, pdcKey, pdcValue);
        return item;
    }

    public static ItemStack createItem(Material material, String pdcKey, Object pdcValue) {
        ItemStack item = ItemStack.of(material);
        setPdcValue(item, AgentLib.INSTANCE, pdcKey, pdcValue);
        return item;
    }

    public static ItemStack createItem(Material material, String name) {
        ItemStack item = ItemStack.of(material);
        item.setData(DataComponentTypes.CUSTOM_NAME, MiniMessage.miniMessage().deserialize("<i:false>" + name));
        return item;
    }

    public static void glowItem(ItemStack itemStack, boolean glow) {
        itemStack.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, glow);
    }

    public static void glowItem(ItemStack itemStack) {
        itemStack.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
    }

    public static void emptyName(ItemStack item) {
        item.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true));
    }

    public static ItemStack pane(Material material) {
        ItemStack item = ItemStack.of(material);
        emptyName(item);
        return item;
    }

    public static ItemStack blackGlass() {
        return pane(Material.BLACK_STAINED_GLASS_PANE);
    }

    public static ItemStack deserializeItem(String base64) {
        return ItemStack.deserializeBytes(Base64.getDecoder().decode(base64));
    }

    public static String serializeItem(ItemStack itemStack) {
        return Base64.getEncoder().encodeToString(itemStack.serializeAsBytes());
    }
}
