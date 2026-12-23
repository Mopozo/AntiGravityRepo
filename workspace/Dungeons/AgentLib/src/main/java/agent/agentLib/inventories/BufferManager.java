package agent.agentLib.inventories;

import agent.agentLib.AgentLib;
import agent.agentLib.yml.AgentYaml;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class BufferManager {
    private final ConcurrentHashMap<String, Buffer> bufferMap = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AgentYaml> preloadedYaml = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Boolean> preloadedEmpty = new ConcurrentHashMap<>();
    private final String pluginName;
    private final File pluginBufferDir;

    public BufferManager(Plugin plugin) {
        this.pluginName = plugin.getName();
        this.pluginBufferDir = new File(AgentLib.INSTANCE.getBufferFolder(), this.pluginName);
        if (!this.pluginBufferDir.exists()) {
            this.pluginBufferDir.mkdirs();
        }
    }

    private static String sanitizeFileName(String raw) {
        int len = raw.length();
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            char c = raw.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '.' || c == '_' || c == '-') {
                sb.append(c);
            } else {
                sb.append('_');
            }
        }
        return sb.toString();
    }

    private File getBufferFile(String bufferName) {
        return new File(pluginBufferDir, sanitizeFileName(bufferName) + ".yml");
    }

    /**
     * Reads raw YAML off-thread during AsyncPlayerPreLoginEvent without deserializing ItemStacks.
     */
    public void preloadFromDiskAsync(String bufferName) {
        if (bufferMap.containsKey(bufferName)) {
            return;
        }
        File file = getBufferFile(bufferName);
        if (!file.exists()) {
            preloadedYaml.remove(bufferName);
            preloadedEmpty.put(bufferName, Boolean.TRUE);
            return;
        }
        AgentYaml yml = AgentYaml.loadFromFile(file);
        preloadedEmpty.remove(bufferName);
        preloadedYaml.put(bufferName, yml);
    }

    public void clearPreload(String bufferName) {
        preloadedYaml.remove(bufferName);
        preloadedEmpty.remove(bufferName);
    }

    public Buffer createBuffer(String bufferName, int size) {
        Buffer buffer = new Buffer(bufferName, size);
        bufferMap.put(bufferName, buffer);
        return buffer;
    }

    public Buffer createOrGetBuffer(String bufferName, int size) {
        Buffer existing = bufferMap.get(bufferName);
        if (existing != null) {
            return existing;
        }
        return loadOrCreateBuffer(bufferName, size);
    }

    public Buffer loadOrCreateBuffer(String bufferName, int size) {
        Buffer buffer = createBuffer(bufferName, size);
        if (preloadedEmpty.remove(bufferName) != null) {
            buffer.clearDirty();
            return buffer;
        }
        AgentYaml preloaded = preloadedYaml.remove(bufferName);
        if (preloaded != null) {
            loadBufferFromYaml(preloaded, buffer, "bufferMap");
            buffer.clearDirty();
            return buffer;
        }
        File file = getBufferFile(bufferName);
        if (file.exists()) {
            loadBufferFromFile(file, buffer);
            buffer.clearDirty();
        }
        return buffer;
    }

    public Buffer getBuffer(String bufferName) {
        return bufferMap.get(bufferName);
    }

    public boolean hasBuffer(String bufferName) {
        return bufferMap.containsKey(bufferName);
    }

    public Collection<String> getBufferNames() {
        return Collections.unmodifiableCollection(bufferMap.keySet());
    }

    public void unloadBuffer(String bufferName) {
        bufferMap.remove(bufferName);
        clearPreload(bufferName);
    }

    public void unloadAndSaveAsync(String bufferName) {
        clearPreload(bufferName);
        Buffer buffer = bufferMap.remove(bufferName);
        if (buffer != null && buffer.isDirty()) {
            saveBufferAsync(buffer);
        }
    }

    public boolean deleteBuffer(String bufferName) {
        bufferMap.remove(bufferName);
        clearPreload(bufferName);
        File file = getBufferFile(bufferName);
        return file.exists() && file.delete();
    }

    public void saveAll() {
        for (Buffer buffer : bufferMap.values()) {
            saveBuffer(buffer);
        }
    }

    public void saveAllDirtyAsync() {
        for (Buffer buffer : bufferMap.values()) {
            if (buffer.isDirty()) {
                saveBufferAsync(buffer);
            }
        }
    }

    public void saveAllDirtySync() {
        for (Buffer buffer : bufferMap.values()) {
            if (buffer.isDirty()) {
                saveBuffer(buffer);
            }
        }
    }

    public void saveInventoryToBuffer(Inventory inventory, Buffer buffer) {
        saveInventoryToBuffer(inventory, buffer, false);
    }

    public void saveInventoryToBufferAsync(Inventory inventory, Buffer buffer) {
        saveInventoryToBuffer(inventory, buffer, true);
    }

    public void saveInventoryToBuffer(String bufferName, Inventory inventory) {
        Buffer buffer = getBuffer(bufferName);
        if (buffer != null) {
            saveInventoryToBuffer(inventory, buffer, false);
        }
    }

    public void saveInventoryToBufferAsync(String bufferName, Inventory inventory) {
        Buffer buffer = getBuffer(bufferName);
        if (buffer != null) {
            saveInventoryToBuffer(inventory, buffer, true);
        }
    }

    private void saveInventoryToBuffer(Inventory inventory, Buffer buffer, boolean async) {
        if (buffer != null && inventory != null) {
            int limit = Math.min(inventory.getSize(), buffer.size());
            buffer.clear();
            for (int i = 0; i < limit; i++) {
                ItemStack item = inventory.getItem(i);
                if (item != null && !item.getType().isAir()) {
                    buffer.setItem(item.clone(), i);
                }
            }
            if (async) {
                saveBufferAsync(buffer);
            } else {
                saveBuffer(buffer);
            }
        }
    }

    public void loadInventoryFromBuffer(String bufferName, Inventory inventory) {
        Buffer buffer = getBuffer(bufferName);
        if (buffer != null && inventory != null) {
            int limit = Math.min(inventory.getSize(), buffer.size());
            for (int i = 0; i < limit; i++) {
                ItemStack item = buffer.getItem(i);
                inventory.setItem(i, item == null ? null : item.clone());
            }
        }
    }

    public void addItemToBuffer(Buffer buffer, ItemStack itemStack, int slot) {
        if (buffer != null) {
            buffer.setItem(itemStack, slot);
            saveBufferAsync(buffer);
        }
    }

    public boolean addItemToBuffer(Buffer buffer, ItemStack itemStack) {
        if (buffer != null) {
            int slot = buffer.nextOpenSlot();
            if (slot != -1) {
                buffer.setItem(itemStack, slot);
                saveBufferAsync(buffer);
                return true;
            }
        }
        return false;
    }

    public void removeItemFromBuffer(Buffer buffer, ItemStack item) {
        if (buffer != null && item != null) {
            boolean removed = false;
            Iterator<Map.Entry<Integer, ItemStack>> iterator = buffer.getInventoryMap().entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<Integer, ItemStack> entry = iterator.next();
                if (item.equals(entry.getValue())) {
                    iterator.remove();
                    removed = true;
                }
            }
            if (removed) {
                buffer.markDirty();
                saveBufferAsync(buffer);
            }
        }
    }

    public void removeItemFromBuffer(Buffer buffer, int slot) {
        if (buffer != null) {
            buffer.remove(slot);
            saveBufferAsync(buffer);
        }
    }

    public void saveBuffer(Buffer buffer) {
        if (buffer != null) {
            File file = getBufferFile(buffer.name());
            AgentYaml yml = buildBufferYaml(buffer);
            buffer.clearDirty();
            yml.saveSync(file);
        }
    }

    public void saveBufferAsync(Buffer buffer) {
        if (buffer != null) {
            File file = getBufferFile(buffer.name());
            AgentYaml yml = buildBufferYaml(buffer);
            buffer.clearDirty();
            yml.saveAsync(file);
        }
    }

    private AgentYaml buildBufferYaml(Buffer buffer) {
        AgentYaml yml = new AgentYaml();
        yml.options().width(Integer.MAX_VALUE);
        yml.set("name", buffer.name());
        yml.set("size", buffer.size());
        for (Map.Entry<Integer, ItemStack> entry : buffer.getInventoryMap().entrySet()) {
            if (entry.getValue() != null && !entry.getValue().getType().isAir()) {
                yml.setItemStack("bufferMap." + entry.getKey(), entry.getValue());
            }
        }
        return yml;
    }

    public Inventory formInventory(Buffer buffer, String inventoryName) {
        if (buffer != null) {
            BufferHolder holder = new BufferHolder(buffer);
            Inventory inventory = Bukkit.createInventory(holder, buffer.size(), MiniMessage.miniMessage().deserialize(inventoryName));
            holder.setInventory(inventory);
            for (Map.Entry<Integer, ItemStack> entry : buffer.getInventoryMap().entrySet()) {
                int slot = entry.getKey();
                if (slot >= 0 && slot < inventory.getSize() && entry.getValue() != null) {
                    inventory.setItem(slot, entry.getValue().clone());
                }
            }
            return inventory;
        }
        return null;
    }

    public void loadBuffers() {
        File[] files = pluginBufferDir.listFiles();
        if (files != null) {
            for (File file : files) {
                if (!file.isFile() || !file.getName().endsWith(".yml")) {
                    continue;
                }
                AgentYaml yml = AgentYaml.loadFromFile(file);
                String name = yml.getString("name");
                int size = yml.getInt("size", 27);
                if (name == null) {
                    continue;
                }
                Buffer buffer = bufferMap.get(name);
                if (buffer == null) {
                    buffer = createBuffer(name, size);
                }
                loadBufferFromYaml(yml, buffer, "bufferMap");
                buffer.clearDirty();
            }
        }
    }

    private void loadBufferFromFile(File file, Buffer buffer) {
        AgentYaml yml = AgentYaml.loadFromFile(file);
        loadBufferFromYaml(yml, buffer, "bufferMap");
    }

    private void loadBufferFromYaml(AgentYaml yml, Buffer buffer, String sectionPath) {
        ConfigurationSection configurationSection = yml.getConfigurationSection(sectionPath);
        if (configurationSection != null) {
            buffer.clearWithoutDirty();
            for (String slotString : configurationSection.getKeys(false)) {
                int slot = Integer.parseInt(slotString);
                ItemStack item = yml.getSerializedItemStack(sectionPath + "." + slotString);
                if (item != null && !item.getType().isAir()) {
                    buffer.putLoadedItem(item, slot);
                }
            }
        }
    }

    public List<ItemStack> getItemsAsList(Buffer buffer) {
        if (buffer != null) {
            return buffer.getInventoryMap().values().stream().toList();
        }
        return null;
    }
}
