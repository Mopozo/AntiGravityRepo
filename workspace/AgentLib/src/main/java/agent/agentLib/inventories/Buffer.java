package agent.agentLib.inventories;

import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

public class Buffer {
    private final ConcurrentHashMap<Integer, ItemStack> inventoryMap = new ConcurrentHashMap<>();
    private final AtomicBoolean dirty = new AtomicBoolean(false);
    private final String bufferName;
    private final int size;

    Buffer(String bufferName, int size) {
        this.bufferName = bufferName;
        this.size = size;
    }

    public int size() {
        return size;
    }

    public String name() {
        return bufferName;
    }

    public boolean isDirty() {
        return dirty.get();
    }

    public void markDirty() {
        dirty.set(true);
    }

    public void clearDirty() {
        dirty.set(false);
    }

    public ItemStack getItem(int slot) {
        return inventoryMap.get(slot);
    }

    public void remove(int slot) {
        if (inventoryMap.remove(slot) != null) {
            dirty.set(true);
        }
    }

    public void setItem(ItemStack item, int slot) {
        if (item == null || item.getType().isAir()) {
            remove(slot);
        } else {
            inventoryMap.put(slot, item);
            dirty.set(true);
        }
    }

    void putLoadedItem(ItemStack item, int slot) {
        if (item != null && !item.getType().isAir()) {
            inventoryMap.put(slot, item);
        }
    }

    public void clear() {
        if (!inventoryMap.isEmpty()) {
            inventoryMap.clear();
            dirty.set(true);
        }
    }

    void clearWithoutDirty() {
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

    public Map<Integer, ItemStack> getInventoryMap() {
        return inventoryMap;
    }
}
