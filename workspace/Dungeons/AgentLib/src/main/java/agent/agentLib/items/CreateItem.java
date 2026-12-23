package agent.agentLib.items;

import agent.agentLib.AgentLib;
import agent.agentLib.messages.Messages;
import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

public class CreateItem {

    public static ItemStack createItem(Material material, int amount, String miniMessageName, List<String> miniMessageLore, String pdcKey, Object pdcValue) {
        final ItemStack item = new ItemStack(material, amount);
        final ItemMeta meta = item.getItemMeta();

        if (miniMessageName != null) {
            meta.displayName(MiniMessage.miniMessage().deserialize(
                    Messages.essentialsToMinimessage("<i:false>" + miniMessageName)
            ));
        }

        if (miniMessageLore != null && !miniMessageLore.isEmpty()) {
            final List<Component> lore = miniMessageLore.stream()
                    .map(Messages::essentialsToMinimessage)
                    .map(m -> MiniMessage.miniMessage().deserialize("<i:false>" + m))
                    .toList();
            meta.lore(lore);
        }

        item.setItemMeta(meta);

        if (pdcKey != null && pdcValue != null) {
            Items.setPdcValue(item, AgentLib.INSTANCE, pdcKey, pdcValue);
        }
        return item;
    }

    public static ItemStack createItem(Material material, String miniMessageName, List<String> miniMessageLore, String pdcKey, Object pdcValue) {
        return createItem(material, 1, miniMessageName, miniMessageLore, pdcKey, pdcValue);
    }

    public static ItemStack createItem(Material material, String miniMessageName, String pdcKey, Object pdcValue, String... miniMessageLore) {
        return createItem(material, 1, miniMessageName, Arrays.stream(miniMessageLore).toList(), pdcKey, pdcValue);
    }

    public static ItemStack createItem(Material material, int amount, String miniMessageName, List<String> miniMessageLore) {
        return createItem(material, amount, miniMessageName, miniMessageLore, null, null);
    }

    public static ItemStack createItem(Material material, String miniMessageName, List<String> miniMessageLore) {
        return createItem(material, 1, miniMessageName, miniMessageLore, null, null);
    }

    public static ItemStack createItem(Material material, int amount, String miniMessageName, String... miniMessageLore) {
        return createItem(material, amount, miniMessageName, Arrays.stream(miniMessageLore).toList(), null, null);
    }

    public static ItemStack createItem(Material material, String miniMessageName, String... miniMessageLore) {
        return createItem(material, 1, miniMessageName, Arrays.stream(miniMessageLore).toList(), null, null);
    }

    public static ItemStack createItem(Material material, int amount, String miniMessageName) {
        return createItem(material, amount, miniMessageName, null, null, null);
    }

    public static ItemStack createItem(Material material, String miniMessageName) {
        return createItem(material, 1, miniMessageName, null, null, null);
    }

    public static void glowItem(ItemStack itemStack, boolean glow) {
        final ItemMeta meta = itemStack.getItemMeta();
        meta.setEnchantmentGlintOverride(glow);
        itemStack.setItemMeta(meta);
    }

    public static void glowItem(ItemStack itemStack) {
        glowItem(itemStack, true);
    }

    private static final ItemStack BLACK_GLASS_PROTOTYPE = emptyName(Material.BLACK_STAINED_GLASS_PANE);

    public static ItemStack blackGlass() {
        return BLACK_GLASS_PROTOTYPE.clone();
    }

    public static ItemStack emptyName(ItemStack itemStack) {
        final ItemMeta meta = itemStack.getItemMeta();
        meta.setHideTooltip(true);
        itemStack.setItemMeta(meta);
        return itemStack;
    }

    public static ItemStack emptyName(Material material) {
        return emptyName(new ItemStack(material, 1));
    }

    public static List<Component> stringListToComponent(List<String> list) {
        List<Component> tr = new ArrayList<>();
        for (String s : list) {
            tr.add(MiniMessage.miniMessage().deserialize("<i:false>" + Messages.essentialsToMinimessage(s)));
        }
        return tr;
    }

    public static void fillInventory(Inventory inventory, ItemStack itemStack) {
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, itemStack);
        }
    }

    public static void fillInventory(Inventory inventory, Material material) {
        fillInventory(inventory, new ItemStack(material, 1));
    }

    public static void fillInventory(Inventory inventory, Material material, String mmName) {
        ItemStack item = createItem(material, mmName);
        fillInventory(inventory, item);
    }

    public static Component getItemName(ItemStack item) {
        Component customName = item.getData(DataComponentTypes.CUSTOM_NAME);
        if (customName == null) {
            return Component.text(formatMaterialName(item.getType()));
        }
        return customName;
    }

    public static String getItemNameMM(ItemStack item) {
        Component customName = item.getData(DataComponentTypes.CUSTOM_NAME);
        if (customName == null) {
            return formatMaterialName(item.getType());
        }
        return MiniMessage.miniMessage().serialize(customName);
    }

    public static String formatMaterialName(Material material) {
        String[] parts = material.name().toLowerCase().split("_");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].isEmpty()) continue;
            if (i > 0) sb.append(' ');
            sb.append(Character.toUpperCase(parts[i].charAt(0))).append(parts[i].substring(1));
        }
        return sb.toString();
    }

    public static ItemStack deserializeItem(String base64) {
        return ItemStack.deserializeBytes(Base64.getDecoder().decode(base64));
    }

    public static String serializeItem(ItemStack itemStack) {
        return Items.serializeItem(itemStack);
    }
}
