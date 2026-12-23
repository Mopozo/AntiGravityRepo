package mopo.mopoLib.inventories;

import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;

public class Buffer {
    private HashMap<Integer, ItemStack> inventoryMap = new HashMap<>();
    private final String bufferName;
    private final int size;

    Buffer(String bufferName, int size) {
        this.bufferName = bufferName;
        this.size = size;
    }

    public int size() {return size;}

    public String name() {return bufferName;}

    public ItemStack getItem(int slot) {
        return inventoryMap.get(slot);
    }

    public void remove(int slot) {inventoryMap.remove(slot);}

    public void setItem(ItemStack item, int slot) {
        if (item == null || item.getType().isAir()) {
            inventoryMap.remove(slot);
        } else {
            inventoryMap.put(slot, item);
        }
    }

    public void clear() {
        inventoryMap.clear();
    }

    public int nextOpenSlot() {
        for (int i = 0; i < size; i++) {
            ItemStack item = inventoryMap.get(i);
            if (item == null || item.getType().isAir()) {
                return i;
            }
        }
        return -1;
    }

    public HashMap<Integer, ItemStack> getInventoryMap() {
        return inventoryMap;
    }

}
