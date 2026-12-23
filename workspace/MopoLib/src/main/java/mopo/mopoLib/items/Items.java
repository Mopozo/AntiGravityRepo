package mopo.mopoLib.items;

import de.tr7zw.changeme.nbtapi.NBT;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.Base64;
import java.util.UUID;

public class Items {

    public static ItemStack createItem(Material material, String name, String lore, String nbtKey, Object nbtValue) {
        ItemStack item = ItemStack.of(material);

        item.setData(DataComponentTypes.CUSTOM_NAME, MiniMessage.miniMessage().deserialize(name));
        item.setData(DataComponentTypes.LORE, ItemLore.lore().addLine(MiniMessage.miniMessage().deserialize(lore)));
        NBT.modify(item, nbt -> {
            switch (nbtValue) {
                case String string -> nbt.setString(nbtKey,string);
                case Integer integer -> nbt.setInteger(nbtKey, integer) ;
                case Boolean bool -> nbt.setBoolean(nbtKey, bool);
                case Float f -> nbt.setFloat(nbtKey, f);
                case Long l -> nbt.setLong(nbtKey, l);
                case UUID uuid -> nbt.setUUID(nbtKey, uuid);
                case ItemStack itemStack -> nbt.setItemStack(nbtKey, itemStack);
                case Double d -> nbt.setDouble(nbtKey, d);
                case Enum enumerator -> nbt.setEnum(nbtKey, enumerator);
                case int[] ints -> nbt.setIntArray(nbtKey, ints);
                default -> {}
            }
        });

        return item;
    }

    public static ItemStack createItem(Material material, String name, String lore) {
        ItemStack item = ItemStack.of(material);

        item.setData(DataComponentTypes.CUSTOM_NAME, MiniMessage.miniMessage().deserialize(name));
        item.setData(DataComponentTypes.LORE, ItemLore.lore().addLine(MiniMessage.miniMessage().deserialize(lore)));

        return item;
    }

    public static ItemStack createItem(Material material, String name, String nbtKey, Object nbtValue) {
        ItemStack item = ItemStack.of(material);

        item.setData(DataComponentTypes.CUSTOM_NAME, MiniMessage.miniMessage().deserialize(name));
        NBT.modify(item, nbt -> {
            switch (nbtValue) {
                case String string -> nbt.setString(nbtKey,string);
                case Integer integer -> nbt.setInteger(nbtKey, integer) ;
                case Boolean bool -> nbt.setBoolean(nbtKey, bool);
                case Float f -> nbt.setFloat(nbtKey, f);
                case Long l -> nbt.setLong(nbtKey, l);
                case UUID uuid -> nbt.setUUID(nbtKey, uuid);
                case ItemStack itemStack -> nbt.setItemStack(nbtKey, itemStack);
                case Double d -> nbt.setDouble(nbtKey, d);
                case Enum enumerator -> nbt.setEnum(nbtKey, enumerator);
                case int[] ints -> nbt.setIntArray(nbtKey, ints);
                default -> {}
            }
        });

        return item;
    }

    public static ItemStack createItem(Material material, String nbtKey, Object nbtValue) {
        ItemStack item = ItemStack.of(material);

        NBT.modify(item, nbt -> {
            switch (nbtValue) {
                case String string -> nbt.setString(nbtKey,string);
                case Integer integer -> nbt.setInteger(nbtKey, integer) ;
                case Boolean bool -> nbt.setBoolean(nbtKey, bool);
                case Float f -> nbt.setFloat(nbtKey, f);
                case Long l -> nbt.setLong(nbtKey, l);
                case UUID uuid -> nbt.setUUID(nbtKey, uuid);
                case ItemStack itemStack -> nbt.setItemStack(nbtKey, itemStack);
                case Double d -> nbt.setDouble(nbtKey, d);
                case Enum enumerator -> nbt.setEnum(nbtKey, enumerator);
                case int[] ints -> nbt.setIntArray(nbtKey, ints);
                default -> {}
            }
        });

        return item;
    }

    public static ItemStack createItem(Material material, String name) {
        ItemStack item = ItemStack.of(material);

        item.setData(DataComponentTypes.CUSTOM_NAME, MiniMessage.miniMessage().deserialize(name));

        return item;
    }

    public static void glowItem(ItemStack itemStack, boolean glow) {
        itemStack.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, glow);
    }

    public static void glowItem(ItemStack itemStack) {
        itemStack.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
    }

    public static void emptyName(ItemStack item) {
        item.setData(DataComponentTypes.TOOLTIP_DISPLAY,TooltipDisplay.tooltipDisplay().hideTooltip(true));
    }

    public static ItemStack deserializeItem(String base64) {
        return ItemStack.deserializeBytes(Base64.getDecoder().decode(base64));
    }

    public static String serializeItem(ItemStack itemStack) {
        ItemStack item = itemStack.clone();
        return Base64.getEncoder().encodeToString(item.serializeAsBytes());
    }

}
